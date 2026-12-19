package com.pla.manajermandiri.mesin;

/** Efek audio: eko, gema, phaser, robot, stereo, karaoke, desis, de-esser, chorus, 8D. */
public final class MesinEfekAudio extends MesinAudioDasar {
    private MesinEfekAudio() {}
    /** Kuat ulangan pertama eko dari kolom Feedback 0-100.
     *  Satu sumber untuk ekspor dan pratinjau. */
    public static double basahEko(double feedbackPersen) {
        double fb = Math.max(0, Math.min(100, feedbackPersen)) / 100.0;
        return 0.12 + 0.55 * fb;
    }

    /** Umpan balik lingkaran eko: makin besar feedback makin
     *  banyak ulangan terpisah yang meluruh, tidak meledak. */
    public static double umpanEko(double feedbackPersen) {
        double fb = Math.max(0, Math.min(100, feedbackPersen)) / 100.0;
        return Math.min(0.85, 0.30 + 0.55 * fb);
    }

    /** Eko umpan-balik sungguhan: ulangan terpisah jelas meluruh
     *  terus sampai habis (dulu hanya 3 ketukan lalu berhenti, dan
     *  seluruh sinyal termasuk kering di-lowpass 8500 jadi kusam).
     *  Sekarang kering utuh, hanya lingkaran ulangan yang dilembutkan
     *  lowpass satu kutub 6800 Hz + highpass 110 Hz tiap putaran
     *  sehingga ulangan makin gelap alami. Silang kanal 12 persen
     *  simetris: ruang terasa, keseimbangan stereo tetap. Keluaran
     *  diperpanjang sampai ulangan habis (maksimum 2,75 detik,
     *  dipudarkan di ujung bila dipotong batas). Delay/feedback
     *  nol = tidak bekerja. */
    public static float[] ekoStudio(float[] in, int fs, int delayMs, double feedbackPersen) {
        if (delayMs <= 0 || feedbackPersen <= 0 || in.length < 2) return in;
        int dMs = Math.max(50, Math.min(2000, delayMs));
        int tunda = Math.max(1, (int) Math.round(dMs * (double) fs / 1000.0));
        double umpan = umpanEko(feedbackPersen);
        double basah = basahEko(feedbackPersen);
        int frames = in.length / 2;
        // Ulangan sampai -60 dB: umpan^n = 0,001.
        int ulangan = (int) Math.ceil(Math.log(0.001) / Math.log(umpan));
        int tambahan = Math.min(ulangan * tunda,
                (int) Math.round(MesinReverbKonvolusi.MAKS_TAMBAHAN_DETIK * fs));
        int framesOut = frames + tambahan;
        float[] garis = new float[tunda * 2];
        int pos = 0;
        double aLp = 1 - Math.exp(-2 * Math.PI * 6800 / fs);
        double aHp = Math.exp(-2 * Math.PI * 110 / fs);
        double lpL = 0, lpR = 0, hpL = 0, hpR = 0, hpInL = 0, hpInR = 0;
        float[] out = new float[framesOut * 2];
        int pudaran = ulangan * tunda > tambahan
                ? Math.min(tambahan, (int) (0.15 * fs)) : 0;
        for (int i = 0; i < framesOut; i++) {
            double l = i < frames ? in[i * 2] : 0;
            double r = i < frames ? in[i * 2 + 1] : 0;
            double el = garis[pos * 2], er = garis[pos * 2 + 1];
            double g = 1;
            if (pudaran > 0 && i >= framesOut - pudaran) {
                double x = (framesOut - i) / (double) pudaran;
                g = x * x * (3 - 2 * x);
            }
            out[i * 2] = (float) (l * 0.92 + el * basah * g);
            out[i * 2 + 1] = (float) (r * 0.92 + er * basah * g);
            // Lingkaran: saring, silang simetris, umpan balik.
            lpL += aLp * (el - lpL);
            lpR += aLp * (er - lpR);
            hpL = aHp * (hpL + lpL - hpInL); hpInL = lpL;
            hpR = aHp * (hpR + lpR - hpInR); hpInR = lpR;
            garis[pos * 2] = (float) (l + (hpL * 0.88 + hpR * 0.12) * umpan);
            garis[pos * 2 + 1] = (float) (r + (hpR * 0.88 + hpL * 0.12) * umpan);
            pos = (pos + 1) % tunda;
        }
        return MesinDinamika.limiterLangit(out,
                MesinReverbKonvolusi.LANGIT, 5, 50);
    }

    /** Gema ruangan ekspor: satu mesin konvolusi menggema yang
     *  sama untuk semua pemanggil (dulu ada Schroeder mono kusam
     *  terpisah di sini yang tidak dipakai rantai utama). */
    public static float[] gemaRuangan(float[] in, int fs, double ekorDetik,
                                      int predelayMs, double lpHz, double basah) {
        return MesinReverbKonvolusi.gemaKonvolusi(in, fs, ekorDetik,
                predelayMs, lpHz, basah);
    }

    /** Phaser untuk Robot Voice lama (aphaser in_gain=0.4). */
    public static float[] phaser(float[] in, int fs, double inGain) {
        float[] out = new float[in.length];
        double[] tahapL = new double[4], tahapR = new double[4];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            double frek = 400 + 350 * Math.sin(2 * Math.PI * 0.5 * t);
            double koef = (1 - Math.tan(Math.PI * frek / fs))
                    / (1 + Math.tan(Math.PI * frek / fs));
            double xl = in[i] * inGain, xr = in[i + 1] * inGain;
            for (int s = 0; s < 4; s++) {
                double yl = -koef * xl + tahapL[s];
                tahapL[s] = xl + koef * yl; xl = yl;
                double yr = -koef * xr + tahapR[s];
                tahapR[s] = xr + koef * yr; xr = yr;
            }
            out[i] = (float) (in[i] * 0.6 + xl * 0.8);
            out[i + 1] = (float) (in[i + 1] * 0.6 + xr * 0.8);
        }
        return out;
    }

    public static float[] gema(float[] in, int fs, int tundaMs, double umpanBalik, double campuran) {
        int d = Math.max(1, fs * tundaMs / 1000) * 2;
        float[] out = new float[in.length];
        float[] buf = new float[d];
        int pos = 0;
        for (int i = 0; i < in.length; i++) {
            float echo = buf[pos];
            out[i] = (float) (in[i] + echo * campuran);
            buf[pos] = (float) (in[i] + echo * umpanBalik);
            pos = (pos + 1) % d;
        }
        return out;
    }

    /** Pengubah suara robot: modulasi ring. */
    public static float[] robot(float[] in, int fs, double frekHz) {
        float[] out = new float[in.length];
        for (int i = 0; i < in.length / 2; i++) {
            double m = Math.sin(2 * Math.PI * frekHz * i / fs);
            out[i * 2] = (float) (in[i * 2] * m);
            out[i * 2 + 1] = (float) (in[i * 2 + 1] * m);
        }
        return out;
    }

    // ===== Alat-alat editor lama, mesin sendiri =====
    public static float[] panning(float[] in, double posisi) { // -100..100
        double p = Math.max(-1, Math.min(1, posisi / 100.0));
        double gl = Math.sqrt((1 - p) / 2) * Math.sqrt(2), gr = Math.sqrt((1 + p) / 2) * Math.sqrt(2);
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            out[i] = (float) (in[i] * Math.min(1, gl));
            out[i + 1] = (float) (in[i + 1] * Math.min(1, gr));
        }
        return out;
    }

    /** Pelebar stereo seimbang (sama karakter pratinjau): side
     * asli dikali (1+persen/100), ditambah side bangkitan Hilbert
     * 90 derajat dari mid ter-highpass untuk sumber hampir mono,
     * lalu tiap kanal diskalakan supaya porsi RMS L/R persis
     * seperti asli dan total energi = energi M/S yang
     * dikehendaki. Kiri kiri, kanan kanan, tengah tengah; tidak
     * timpang ke kiri. */
    public static float[] pelebaranStereo(float[] in, double persen) {
        double w = Math.max(0, Math.min(2, persen / 100.0));
        double k = 1 + w;
        double kGen = w > 0 ? 0.75 * w / (w + 0.75) : 0;
        int frame = in.length / 2;
        float[] out = new float[in.length];
        double[] koef = new double[255];
        for (int i = 0; i < 255; i++) {
            int d = i - 127;
            koef[i] = (d % 2 != 0 ? 2.0 / (Math.PI * d) : 0)
                    * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / 254.0));
        }
        float[] garis = new float[256];
        int idx = 0;
        double hpY = 0, hpX = 0;
        double eMasukL = 0, eMasukR = 0, eMid = 0, eSide = 0;
        double eKeluarL = 0, eKeluarR = 0;
        for (int i = 0; i < frame; i++) {
            double l = in[i * 2], r = in[i * 2 + 1];
            double m = (l + r) / 2.0, s = (l - r) / 2.0;
            eMasukL += l * l; eMasukR += r * r;
            eMid += m * m; eSide += s * s;
            double sBaru = s * k;
            if (kGen > 0) {
                // Highpass satu kutub ~150 Hz @44,1 kHz: bass tengah.
                double hp = 0.978 * (hpY + m - hpX);
                hpY = hp; hpX = m;
                garis[idx] = (float) hp;
                double y = 0;
                for (int t = 0; t < 255; t++)
                    if (koef[t] != 0)
                        y += koef[t] * garis[(idx - t + 512) % 256];
                idx = (idx + 1) % 256;
                sBaru += kGen * y;
            }
            double ol = m + sBaru, or = m - sBaru;
            out[i * 2] = (float) ol; out[i * 2 + 1] = (float) or;
            eKeluarL += ol * ol; eKeluarR += or * or;
        }
        double totalMasuk = eMasukL + eMasukR;
        double energiMs = (eMid + k * k * eSide) / Math.max(1, frame);
        if (totalMasuk > 1e-18 && frame > 0) {
            double targetL = energiMs * 2 * eMasukL / totalMasuk;
            double targetR = energiMs * 2 * eMasukR / totalMasuk;
            double gL = eKeluarL > 1e-18 ? Math.sqrt(
                    targetL / (eKeluarL / frame)) : 1;
            double gR = eKeluarR > 1e-18 ? Math.sqrt(
                    targetR / (eKeluarR / frame)) : 1;
            if (eMasukL == 0) gL = 0;
            if (eMasukR == 0) gR = 0;
            for (int i = 0; i < frame; i++) {
                out[i * 2] *= (float) gL;
                out[i * 2 + 1] *= (float) gR;
            }
        }
        return out;
    }

    public static float[] tukarKanal(float[] in) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) { out[i] = in[i + 1]; out[i + 1] = in[i]; }
        return out;
    }

    /** Karaoke: kurangi vokal tengah (selisih kanal). */
    public static float[] karaoke(float[] in) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            float d = (in[i] - in[i + 1]) / 2f;
            out[i] = d; out[i + 1] = -d;
        }
        return out;
    }

    /** Eko: ulangan terpisah dari gema ruangan, mesin yang sama
     *  dengan ekoStudio agar tidak ada dua karakter eko. */
    public static float[] eko(float[] in, int fs, int tundaMs, double umpanBalikPersen) {
        return ekoStudio(in, fs, tundaMs, umpanBalikPersen);
    }

    /** Kurangi desis spektral (afftdn nf=-20 lama): gerbang FFT per bin. */
    public static float[] kurangiDesis(float[] in, int fs) {
        return kurangiDesisSpektral(in, fs, -20);
    }

    /** De-esser DINAMIS (EQ dinamis): pita sibilan 5-8 kHz diturunkan
     *  hanya saat sibilan menonjol di atas badan suara (<4 kHz).
     *  Cara lama membandingkan sibilan hasil bandpass (tengah pita
     *  hanya ~0,51x) terhadap sinyal penuh yang ikut memuat sibilan
     *  itu sendiri, sehingga rasio hampir tak pernah melewati ambang
     *  dan penekanan cuma ~7%; pengurangan bandpass dari sinyal asli
     *  juga lemah di tepi pita karena geseran fasenya. Sekarang
     *  detektor sibilan dikalibrasi x1,9, badan diukur terpisah lewat
     *  lowpass 4 kHz, dan penekanan berupa peaking EQ 6,3 kHz Q0,9
     *  sampai -12 dB. dB dihaluskan (serang 1 ms, lepas 40 ms) agar
     *  tak ada artefak modulasi/zipper, dan kedua kanal memakai dB
     *  yang sama (detektor terhubung) agar citra stereo tak bergeser.
     *  Di bawah ambang rasio 0,5 sinyal lewat utuh (0 dB). */
    public static float[] deEsser(float[] in, int fs) {
        float[] sibilan = MesinEqCrossover.bandpass(in, fs, 5000, 8000);
        float[] badan = MesinEqCrossover.lowPassFrek(in, fs, 4000);
        float[] out = new float[in.length];
        double envS = 0, envB = 0, db = 0;
        double serang = Math.exp(-1.0 / (0.0007 * fs));
        double lepas = Math.exp(-1.0 / (0.030 * fs));
        double koefSerang = 1 - Math.exp(-1.0 / (0.001 * fs));
        double koefLepas = 1 - Math.exp(-1.0 / (0.040 * fs));
        // Koefisien peaking RBJ; hanya A yang berubah mengikuti dB.
        double pusat = Math.min(6300, fs * 0.40);
        double w = 2 * Math.PI * pusat / fs;
        double alpha = Math.sin(w) / (2 * 0.9), cw = Math.cos(w);
        Biquad kiri = new Biquad(), kanan = new Biquad();
        for (int i = 0; i + 1 < in.length; i += 2) {
            double ms = Math.max(Math.abs(sibilan[i]), Math.abs(sibilan[i + 1]));
            double mb = Math.max(Math.abs(badan[i]), Math.abs(badan[i + 1]));
            envS = ms > envS ? serang * envS + (1 - serang) * ms
                    : lepas * envS + (1 - lepas) * ms;
            envB = mb > envB ? serang * envB + (1 - serang) * mb
                    : lepas * envB + (1 - lepas) * mb;
            double sibKal = 1.9 * envS;
            double rasio = sibKal / Math.max(envB, 1e-4);
            double target = 0;
            if (rasio > 0.5) {
                double reduksi = Math.min(12,
                        1.2 * 20 * Math.log10(rasio / 0.5));
                // Gerbang halus: desis sangat pelan tidak dikejar.
                double faktor = Math.max(0,
                        Math.min(1, (sibKal - 0.01) / 0.02));
                target = -reduksi * faktor;
            }
            db += (target - db) * (target < db ? koefSerang : koefLepas);
            double a = Math.pow(10, db / 40), a0 = 1 + alpha / a;
            kiri.b0 = kanan.b0 = (1 + alpha * a) / a0;
            kiri.b1 = kanan.b1 = -2 * cw / a0;
            kiri.b2 = kanan.b2 = (1 - alpha * a) / a0;
            kiri.a1 = kanan.a1 = -2 * cw / a0;
            kiri.a2 = kanan.a2 = (1 - alpha / a) / a0;
            out[i] = kiri.proses(in[i]);
            out[i + 1] = kanan.proses(in[i + 1]);
        }
        if (in.length % 2 == 1) out[in.length - 1] = in[in.length - 1];
        return out;
    }

    /** Hapus hening panjang di awal/akhir dan tengah > 1 detik. */
    public static float[] hapusHening(float[] in, int fs) {
        int sampel = in.length / 2, blok = Math.max(1, fs / 10);
        java.util.List<Float> out = new java.util.ArrayList<>();
        int hening = 0;
        for (int b = 0; b * blok < sampel; b++) {
            double m = 0;
            int mulai = b * blok, akhir = Math.min(sampel, mulai + blok);
            for (int i = mulai; i < akhir; i++)
                m = Math.max(m, Math.max(Math.abs(in[i * 2]), Math.abs(in[i * 2 + 1])));
            if (m < 0.003) { hening++; if (hening > 10) continue; }
            else hening = 0;
            for (int i = mulai; i < akhir; i++) { out.add(in[i * 2]); out.add(in[i * 2 + 1]); }
        }
        float[] hasil = new float[out.size()];
        for (int i = 0; i < out.size(); i++) hasil[i] = out.get(i);
        return hasil;
    }

    /** 8D: suara berputar kiri-kanan. */
    public static float[] delapanD(float[] in, int fs, double hz) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            double p = Math.sin(2 * Math.PI * hz * t);
            out[i] = (float) (in[i] * (0.5 + 0.5 * (1 - p) / 1) * 0.9);
            out[i + 1] = (float) (in[i + 1] * (0.5 + 0.5 * (1 + p) / 1) * 0.9);
        }
        return out;
    }

    /** Chorus lembut: salinan tertunda berayun dicampur. */
    public static float[] chorus(float[] in, int fs) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            int tunda = (int) ((0.015 + 0.007 * Math.sin(2 * Math.PI * 0.8 * t)) * fs) * 2;
            float cl = i >= tunda ? in[i - tunda] : 0;
            float cr = i + 1 >= tunda ? in[i + 1 - tunda] : 0;
            out[i] = in[i] * 0.7f + cl * 0.3f;
            out[i + 1] = in[i + 1] * 0.7f + cr * 0.3f;
        }
        return out;
    }

    /** Gerbang spektral: bin di bawah lantai derau diturunkan lembut. */
    public static float[] kurangiDesisSpektral(float[] in, int fs, double lantaiDb) {
        int frames = in.length / 2;
        int n = 2048, hop = n / 2;
        float[] out = new float[in.length];
        double[] jendela = new double[n];
        for (int i = 0; i < n; i++)
            jendela[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1));
        double lantai = Math.pow(10, lantaiDb / 20.0);
        for (int kanal = 0; kanal < 2; kanal++) {
            double[] akumulasi = new double[frames];
            double[] bobotJendela = new double[frames];
            // Perkiraan derau per bin dari persentil rendah magnitudo.
            java.util.List<double[]> semuaMag = new java.util.ArrayList<>();
            for (int mulai = 0; mulai < frames; mulai += hop) {
                double[] re = new double[n], im = new double[n];
                for (int i = 0; i < n && mulai + i < frames; i++)
                    re[i] = in[(mulai + i) * 2 + kanal] * jendela[i];
                fft(re, im, false);
                double[] mag = new double[n / 2];
                for (int k = 0; k < n / 2; k++)
                    mag[k] = Math.hypot(re[k], im[k]);
                semuaMag.add(mag);
            }
            double[] derau = new double[n / 2];
            for (int k = 0; k < n / 2; k++) {
                double[] kolom = new double[semuaMag.size()];
                for (int b = 0; b < semuaMag.size(); b++) kolom[b] = semuaMag.get(b)[k];
                java.util.Arrays.sort(kolom);
                derau[k] = kolom.length == 0 ? 0
                        : kolom[Math.min(kolom.length - 1, kolom.length / 5)];
            }
            int blokKe = 0;
            for (int mulai = 0; mulai < frames; mulai += hop, blokKe++) {
                double[] re = new double[n], im = new double[n];
                for (int i = 0; i < n && mulai + i < frames; i++)
                    re[i] = in[(mulai + i) * 2 + kanal] * jendela[i];
                fft(re, im, false);
                for (int k = 0; k < n; k++) {
                    int kk = Math.min(k, n - k);
                    double mag = Math.hypot(re[k], im[k]);
                    double ambang = Math.max(derau[Math.min(kk, n / 2 - 1)] * 2.0,
                            lantai * n / 8);
                    double g = mag <= ambang ? 0.12
                            : Math.max(0.12, 1 - ambang / mag);
                    re[k] *= g; im[k] *= g;
                }
                fft(re, im, true);
                for (int i = 0; i < n && mulai + i < frames; i++) {
                    akumulasi[mulai + i] += re[i] * jendela[i];
                    bobotJendela[mulai + i] += jendela[i] * jendela[i];
                }
            }
            for (int i = 0; i < frames; i++)
                out[i * 2 + kanal] = bobotJendela[i] > 1e-6
                        ? (float) (akumulasi[i] / bobotJendela[i]) : in[i * 2 + kanal];
        }
        return out;
    }
}
