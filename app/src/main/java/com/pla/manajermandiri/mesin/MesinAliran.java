package com.pla.manajermandiri.mesin;

/** Pratinjau editor audio REAL TIME blok demi blok, seperti
 * Mastering Audio: lagu berbunyi seketika saat Putar ditekan
 * (tanpa render seluruh berkas lebih dulu), dan setiap kolom/
 * centang yang diubah saat berbunyi berlaku pada blok berikutnya
 * karena Parameter dibaca ulang tiap blok. Memori tetap kecil
 * berapa pun panjang lagu (blok 1024 frame + cincin nada), jadi
 * tidak ada lagi aplikasi keluar/terhenti karena salinan lagu
 * penuh bertumpuk tiap ketikan. Ekspor tetap rantai luring lama.
 *
 * Aliran: sumber -> alat pra (noise/dinamika) -> tahap nada/tempo
 * granular (hanya bila nada/tempo/chipmunk/deep/tape/autotune
 * aktif; selain itu langsung) -> alat pasca (vokal/spesial/EQ &
 * master/stereo/loudness/eko/gema/3D/crossover) -> fade ->
 * resample -> keluaran. */
public final class MesinAliran extends MesinAliranDasar {
    static final int BLOK = 1024;

    private final MesinSumberPcm.Sumber pcm;
    private final int fs;
    private final MesinAliranEfek efek;
    private final MesinAliranNadaMulti nada;
    private volatile Parameter parameter = new Parameter();

    private long posSumber = 0;        // frame sumber berikutnya dibaca
    private boolean modeNada = false;  // tahap granular sedang dipakai
    private boolean mulaiSudah = false;
    private long keluarSegmen = 0;     // frame keluaran sejak mulai segmen
    private long ekorSisa = 0;         // frame senyap ekor eko/gema
    private boolean sumberHabis = false;

    private final float[] blokPra = new float[BLOK * 2];
    private final float[] tengah = new float[BLOK * 2];
    private int tengahFrame = 0, tengahPos = 0;
    private double faseResample = 0;   // posisi baca di tengah (frame)
    private double faktorAutotune = 1;
    private long autotuneTerakhir = -8192;

    public MesinAliran(float[] pcm, int fs) {
        this(MesinSumberPcm.dariArray(pcm), fs);
    }

    /** Sumber bertahap (berkas mentah): lagu berapa pun panjang
     *  dirender blok demi blok tanpa salinan utuh di RAM. */
    public MesinAliran(MesinSumberPcm.Sumber pcm, int fs) {
        this.pcm = pcm == null ? MesinSumberPcm.dariArray(null) : pcm;
        this.fs = Math.max(8000, fs);
        this.efek = new MesinAliranEfek(this.fs);
        this.nada = new MesinAliranNadaMulti(this.fs);
    }

    /** Pasang potret parameter terbaru (utas layar); berlaku pada
     * blok berikutnya yang diambil utas suara. */
    public void aturParameter(Parameter p) {
        if (p != null) parameter = p;
    }

    public Parameter parameter() { return parameter; }

    /** Laju keluaran kini (target resample bila tab menyala). */
    public int fsKeluaran() {
        int target = parameter.targetFs;
        return target > 0 ? target : fs;
    }

    public long posisiSumberFrame() {
        return modeNada ? nada.posisiBaca() : posSumber;
    }

    public double posisiDetik() { return posisiSumberFrame() / (double) fs; }

    /** Mulai/ulang dari frame sumber tertentu, keadaan alat bersih. */
    public void mulaiDari(long frameSumber) {
        posSumber = Math.max(0, Math.min(frameSumber, pcm.totalFrame()));
        modeNada = false;
        mulaiSudah = false;
        keluarSegmen = 0;
        ekorSisa = 0;
        sumberHabis = false;
        tengahFrame = 0; tengahPos = 0; faseResample = 0;
        faktorAutotune = 1; autotuneTerakhir = -8192;
        efek.nolkan();
        nada.mulaiDari(posSumber);
    }

    /** Isi keluaran sampai frameMaks frame stereo pada fsKeluaran.
     * Mengembalikan frame terisi; 0 berarti lagu (dan ekor eko/
     * gema) benar-benar selesai. Tidak pernah melempar galat karena
     * nilai kolom: semua nilai dijepit aman, sampel NaN jadi 0. */
    public int isiBlok(float[] keluar, int frameMaks) {
        int terisi = 0;
        int jaga = 0;
        while (terisi < frameMaks && jaga++ < 8192) {
            if (tengahPos >= tengahFrame) {
                if (!isiTengah()) break;
            }
            int maju = resampleKe(keluar, terisi, frameMaks - terisi);
            terisi += maju;
            if (maju == 0 && tengahPos >= tengahFrame) continue;
            if (maju == 0) break;
        }
        return terisi;
    }

    // ---------- batas segmen potong/hening ----------
    private long batasMulai(Parameter p) {
        if (p.potongAktif && p.potongSelesaiDetik > 0)
            return Math.max(0, Math.round(
                    jepit(p.potongMulaiDetik, 0, 86400, 0) * fs));
        return 0;
    }

    private long batasAkhir(Parameter p) {
        long total = pcm.totalFrame();
        if (p.potongAktif && p.potongSelesaiDetik > 0)
            return Math.min(total, Math.round(
                    jepit(p.potongSelesaiDetik, 0, 86400, 0) * fs));
        return total;
    }

    private double faktorNada(Parameter p) {
        double f = Math.pow(2, jepit(p.nadaSemitone, -12, 12, 0) / 12.0);
        if (p.chipmunk) f *= 1.5;
        if (p.deep) f *= 0.8;
        if (p.autotunePersen > 0) f *= faktorAutotune;
        return jepit(f, 0.25, 4.0, 1.0);
    }

    private double tempoTotal(Parameter p) {
        double t = jepit(p.tempo, 0.1, 4.0, 1.0);
        if (p.tape) t *= 0.3;
        return jepit(t, 0.05, 4.0, 1.0);
    }

    /** Siapkan satu blok tengah (pasca-alat, fade, aman).
     * false = selesai seluruhnya. */
    private boolean isiTengah() {
        Parameter p = parameter;
        long mulai = batasMulai(p), akhir = batasAkhir(p);
        if (!mulaiSudah) {
            mulaiSudah = true;
            if (posSumber < mulai) lompat(mulai);
            if (p.hening) lompatLewatiHening(mulai, akhir);
        } else if (posisiSumberFrame() < mulai) {
            lompat(mulai);
        }
        double nadaF = faktorNada(p), tempo = tempoTotal(p);
        boolean perluNada = Math.abs(nadaF - 1) > 0.001
                || Math.abs(tempo - 1) > 0.001;
        if (perluNada && !modeNada) {
            modeNada = true;
            nada.mulaiDari(posSumber);
        } else if (!perluNada && modeNada) {
            modeNada = false;
            posSumber = Math.max(mulai, Math.min(akhir, nada.posisiBaca()));
            sumberHabis = posSumber >= akhir;
        }

        int frame;
        if (modeNada) {
            frame = isiTengahNada(p, akhir, nadaF, tempo);
        } else {
            frame = isiTengahLangsung(p, akhir);
        }
        if (frame <= 0) {
            // Ekor eko/gema/ruangan: senyap dialirkan lewat alat
            // pasca supaya ulangannya terdengar sampai habis.
            if (ekorSisa > 0) {
                frame = (int) Math.min(BLOK, ekorSisa);
                ekorSisa -= frame;
                java.util.Arrays.fill(tengah, 0, frame * 2, 0f);
                efek.pasca(tengah, frame, p);
                selesaiBlok(tengah, frame, p, akhir, tempo);
                tengahFrame = frame; tengahPos = 0; // fase resample diteruskan antar blok
                return true;
            }
            return false;
        }
        efek.pasca(tengah, frame, p);
        selesaiBlok(tengah, frame, p, akhir, tempo);
        tengahFrame = frame; tengahPos = 0; // fase resample diteruskan antar blok
        return true;
    }

    private void lompat(long frame) {
        posSumber = frame;
        sumberHabis = false;
        if (modeNada) nada.mulaiDari(frame);
    }

    /** Silence remover: lewati hening awal (sisa 0,5 detik persis
     * lama), tanpa memindai ulang tiap blok. */
    private void lompatLewatiHening(long mulai, long akhir) {
        double ambang = Math.pow(10, -50 / 20.0);
        long pos = Math.max(posSumber, mulai);
        while (pos < akhir
                && Math.max(Math.abs(pcm.sampel(pos * 2)),
                        Math.abs(pcm.sampel(pos * 2 + 1))) < ambang)
            pos++;
        long tujuan = Math.max(mulai, pos - fs / 2);
        if (tujuan > posSumber) lompat(tujuan);
    }

    private int isiTengahLangsung(Parameter p, long akhir) {
        if (posSumber >= akhir) { tandaiHabis(p); return 0; }
        int frame = (int) Math.min(BLOK, akhir - posSumber);
        pcm.baca(posSumber, tengah, frame);
        posSumber += frame;
        perbaruiAutotune(p);
        efek.pra(tengah, frame, p);
        if (posSumber >= akhir) tandaiHabis(p);
        return frame;
    }

    private int isiTengahNada(Parameter p, long akhir,
                               double nadaF, double tempo) {
        int jaga = 0;
        while (jaga++ < 32) {
            int dapat = nada.ambil(tengah, BLOK, nadaF, tempo);
            if (dapat > 0) return dapat;
            if (nada.tuntas()) { tandaiHabis(p); return 0; }
            long tulis = nada.posisiTulis();
            if (tulis >= akhir) {
                nada.habis();
                continue;
            }
            int frame = (int) Math.min(BLOK, akhir - tulis);
            pcm.baca(tulis, blokPra, frame);
            posSumber = tulis + frame;
            perbaruiAutotune(p);
            efek.pra(blokPra, frame, p);
            nada.tulis(blokPra, frame);
        }
        return 0;
    }

    private void tandaiHabis(Parameter p) {
        if (sumberHabis) return;
        sumberHabis = true;
        boolean adaEkor = p.ekoAktif || p.gemaAktif
                || (p.masteringPersen > 0 && p.ruanganIdx >= 1);
        // Ekor 5 detik: reverb ukuran 100 ekornya 4,0 detik,
        // ruangan mastering terbesar 3,8 detik; batas lama
        // 2 detik memotong gema di akhir lagu.
        ekorSisa = adaEkor ? fs * 5L : 0;
    }

    /** Fade masuk/keluar + langit aman, dihitung dari posisi
     * segmen kini (bukan render seluruh lagu). */
    private void selesaiBlok(float[] buf, int frame, Parameter p,
                             long akhir, double tempo) {
        double fadeIn = p.fadeAktif ? jepit(p.fadeInDetik, 0, 10, 0) * fs : 0;
        double fadeOut = p.fadeAktif ? jepit(p.fadeOutDetik, 0, 10, 0) * fs : 0;
        long sisaSumber = Math.max(0, akhir - posisiSumberFrame());
        double sisaKeluar = sisaSumber / Math.max(0.05, tempo);
        for (int i = 0; i < frame; i++) {
            double g = 1;
            long posKeluar = keluarSegmen + i;
            if (fadeIn > 0 && posKeluar < fadeIn) g = Math.min(g, posKeluar / fadeIn);
            double sisa = sisaKeluar + (frame - i);
            if (fadeOut > 0 && sisa < fadeOut) g = Math.min(g, Math.max(0, sisa / fadeOut));
            buf[i * 2] = aman((float) (buf[i * 2] * g));
            buf[i * 2 + 1] = aman((float) (buf[i * 2 + 1] * g));
        }
        keluarSegmen += frame;
    }

    /** Resample tengah -> keluaran; fase dijaga antar blok, rasio
     * dibaca tiap blok (target diganti saat berbunyi langsung
     * berlaku, pemanggil mengganti laju AudioTrack mengikuti
     * fsKeluaran). SoX = interpolasi kubik, biasa = lurus. */
    private int resampleKe(float[] keluar, int offset, int frameMaks) {
        Parameter p = parameter;
        int target = p.targetFs > 0 ? p.targetFs : fs;
        double langkah = fs / (double) target;
        int terisi = 0;
        while (terisi < frameMaks) {
            double pos = tengahPos + faseResample;
            int utuh = (int) Math.floor(pos);
            if (utuh >= tengahFrame) break;
            double pecah = pos - utuh;
            for (int kanal = 0; kanal < 2; kanal++) {
                float a = tengah[utuh * 2 + kanal];
                float b = utuh + 1 < tengahFrame
                        ? tengah[(utuh + 1) * 2 + kanal] : a;
                double y;
                if (p.sox && utuh >= 1 && utuh + 2 < tengahFrame) {
                    double y0 = tengah[(utuh - 1) * 2 + kanal], y1 = a, y2 = b;
                    double y3 = tengah[(utuh + 2) * 2 + kanal];
                    double c1 = 0.5 * (y2 - y0);
                    double c2 = y0 - 2.5 * y1 + 2 * y2 - 0.5 * y3;
                    double c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2);
                    y = ((c3 * pecah + c2) * pecah + c1) * pecah + y1;
                } else {
                    y = a + (b - a) * pecah;
                }
                keluar[(offset + terisi) * 2 + kanal] = aman((float) y);
            }
            terisi++;
            faseResample += langkah;
            while (faseResample >= 1) { faseResample -= 1; tengahPos++; }
            if (tengahPos >= tengahFrame) break;
        }
        return terisi;
    }

    /** Auto-tune real time: deteksi nada dasar jendela terakhir
     * dari sumber (autokorelasi turun 4x persis lama), faktor
     * geser ke nada terdekat sebatas persen kolom, dihaluskan. */
    private void perbaruiAutotune(Parameter p) {
        if (p.autotunePersen <= 0) { faktorAutotune = 1; return; }
        long pos = posisiSumberFrame();
        if (pos - autotuneTerakhir < 4096 || pos < 8192) return;
        autotuneTerakhir = pos;
        int awal = (int) Math.min(pos - 8192, pcm.totalFrame() - 8192);
        if (awal < 0) return;
        double f0 = deteksiNada(awal, 8192);
        if (f0 <= 0) return;
        double midi = 69 + 12 * Math.log(f0 / 440.0) / Math.log(2);
        double geser = (Math.rint(midi) - midi)
                * jepit(p.autotunePersen, 0, 100, 0) / 100.0;
        double target = Math.pow(2, geser / 12.0);
        faktorAutotune += (target - faktorAutotune) * 0.5;
    }

    private double deteksiNada(int awalFrame, int bingkai) {
        int turun = 4, n = bingkai / turun;
        double[] mono = new double[n];
        double energi = 0;
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int k = 0; k < turun; k++) {
                long idx = (awalFrame + i * turun + k) * 2L;
                s += (pcm.sampel(idx) + pcm.sampel(idx + 1)) / 2.0;
            }
            mono[i] = s / turun;
            energi += mono[i] * mono[i];
        }
        if (energi / n < 1e-6) return -1;
        int fsTurun = fs / turun;
        int lagMin = Math.max(2, fsTurun / 400);
        int lagMax = Math.min(n - 1, fsTurun / 80);
        double[] korSemua = new double[lagMax + 2];
        double terbaik = 0;
        int lagTerbaik = -1;
        for (int lag = lagMin; lag <= lagMax; lag++) {
            double kor = 0;
            for (int i = 0; i + lag < n; i++) kor += mono[i] * mono[i + lag];
            kor /= (n - lag);
            korSemua[lag] = kor;
            if (kor > terbaik) { terbaik = kor; lagTerbaik = lag; }
        }
        if (lagTerbaik < 0 || terbaik < energi / n * 0.3) return -1;
        // Interpolasi parabolik: lag bulat terlalu kasar di nada
        // tinggi (455 Hz terbaca 459, geser autotune salah arah).
        double lagHalus = lagTerbaik;
        if (lagTerbaik > lagMin && lagTerbaik < lagMax) {
            double a = korSemua[lagTerbaik - 1], b = korSemua[lagTerbaik];
            double c = korSemua[lagTerbaik + 1];
            double penyebut = a - 2 * b + c;
            if (penyebut != 0) {
                double geser = 0.5 * (a - c) / penyebut;
                if (Math.abs(geser) <= 1) lagHalus += geser;
            }
        }
        return fsTurun / lagHalus;
    }
}
