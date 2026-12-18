package com.pla.manajermandiri.mesin;

/** Nada dan tempo: phase vocoder STFT, formant, pitch/tempo satu lintasan.
 * Ubah nada/tempo hanya di berkas ini. */
public final class MesinNadaTempo extends MesinAudioDasar {
    private MesinNadaTempo() {}
    /** Geser nada menurut faktor (1,5 chipmunk / 0,8 deep persis lama:
     *  formant IKUT bergeser, rubberband formant=shifted). */
    public static float[] pitchFaktor(float[] in, int fs, double faktor) {
        if (faktor == 1.0) return in.clone();
        double f = Math.max(0.25, Math.min(4.0, faktor));
        return pitchMode(in, fs, 12 * Math.log(f) / Math.log(2), false);
    }

    // ===== Nada & tempo profesional buatan sendiri =====
    // Pengganti granular lama (bunyi kaset: wow/flutter + gema periodik).
    // Mesinnya phase vocoder STFT sekelas susunan rubberband lama
    // (window standard, smoothing off, transients crisp, formant
    // preserved, channels together):
    //  - jendela Hann 4096 @44,1 kHz, tumpang tindih 87,5% (hop 512);
    //  - identity phase locking per wilayah puncak (Laroche/Dolson):
    //    fase bin bukan puncak dikunci ke fase analisis relatif puncak,
    //    jadi tidak ada phasiness/echo periodik;
    //  - detektor transient majemuk (fluks spektral + fluks frekuensi
    //    tinggi + lonjakan energi): fase di-reset persis di transient,
    //    magnitudo tidak diinterpolasi menyeberangi transient dan
    //    dibatasi sebelum transient (anti pre-echo) — transients crisp;
    //  - formant dipertahankan: amplop spektral cepstral (liftering)
    //    di-warp berlawanan arah geseran, gain dinormalkan energinya
    //    per bingkai supaya level tidak loyo dan tidak naik;
    //  - geser nada = regang fase lalu resample sinc Kaiser bermutu
    //    (anti-alias) kembali ke durasi semula; tempo = regang fase
    //    saja. Nada+tempo digabung SATU lintasan (nadaTempo), bukan dua
    //    kali olah seperti rantai lama.
    // Puncak hasil tidak pernah melebihi puncak masukan (jagaPuncak):
    // alat ini tidak menaikkan level sampai clipping.

    /** Geser nada, durasi tetap, formant dipertahankan. semitone -12..12
     *  (editor memakai -5..5: slider 0-100 tengah 50, 10 poin = 1
     *  semitone, posisi 60 = +1 semitone). */
    public static float[] pitch(float[] in, int fs, double semitone) {
        return pitchMode(in, fs, semitone, true);
    }

    static float[] pitchMode(float[] in, int fs, double semitone,
                             boolean formantDipertahankan) {
        double semi = Math.max(-12, Math.min(12, semitone));
        if (semi == 0 || in.length == 0) return in.clone();
        double f = Math.pow(2, semi / 12.0);
        float[] regang = regangFase(in, fs, f, formantDipertahankan ? f : 1.0);
        float[] out = MesinResample.resampleLangkah(regang, f, in.length / 2);
        jagaPuncak(in, out);
        return out;
    }

    /** Nada dan tempo SEKALIGUS satu lintasan: semitone -12..12,
     *  tempoFaktor 0,5 = separuh kecepatan (durasi 2x), 1,5 = 1,5x. */
    public static float[] nadaTempo(float[] in, int fs, double semitone,
                                    double tempoFaktor) {
        double semi = Math.max(-12, Math.min(12, semitone));
        double tempo = Math.max(0.2, Math.min(4.0, tempoFaktor));
        if (in.length == 0 || (semi == 0 && tempo == 1.0)) return in.clone();
        if (semi == 0) {
            float[] out = regangFase(in, fs, 1.0 / tempo, 1.0);
            jagaPuncak(in, out);
            return out;
        }
        double f = Math.pow(2, semi / 12.0);
        float[] regang = regangFase(in, fs, f / tempo, f);
        float[] out = MesinResample.resampleLangkah(regang, f,
                (int) Math.round(in.length / 2 / tempo));
        jagaPuncak(in, out);
        return out;
    }

    /** Tempo tanpa mengubah nada: persen 50 = separuh kecepatan
     *  (durasi 2x), 100 = asli persis, 150 = 1,5x (durasi 0,67x). */
    public static float[] tempo(float[] in, int fs, double persen) {
        double p = Math.max(20, Math.min(400, persen));
        if (p == 100 || in.length == 0) return in.clone();
        float[] out = regangFase(in, fs, 100.0 / p, 1.0);
        jagaPuncak(in, out);
        return out;
    }

    /** Puncak keluaran tidak boleh melebihi puncak masukan: bila fase
     *  rekonstruksi menaikkan puncak, seluruh hasil diturunkan sebanding
     *  (tidak ada clipping baru, dinamika tidak diubah). */
    static void jagaPuncak(float[] in, float[] out) {
        double puncakIn = puncak(in), puncakOut = puncak(out);
        if (puncakIn > 0 && puncakOut > puncakIn) {
            double g = puncakIn / puncakOut;
            for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] * g);
        }
    }

    /** Satu bingkai analisis STFT stereo. */
    static final class BingkaiAnalisis {
        final double[][] mag, fase; // [kanal][bin]
        boolean transien;
        BingkaiAnalisis(int bins) {
            mag = new double[2][bins];
            fase = new double[2][bins];
        }
    }

    /** Regang waktu phase vocoder: durasi keluar = durasi masuk * R,
     *  nada tetap. faktorFormant != 1 me-warp amplop spektral untuk
     *  geseran nada sesudahnya (formant preserved). */
    static float[] regangFase(float[] in, int fs, double R,
                              double faktorFormant) {
        int frames = in.length / 2;
        if (frames == 0) return new float[0];
        if (R == 1.0 && faktorFormant == 1.0) return in.clone();
        int n = fs > 60000 ? 8192 : (fs >= 32000 ? 4096 : 2048);
        int hop = n / 8;                 // tumpang tindih 87,5%
        int bins = n / 2 + 1;
        double[] win = new double[n];
        for (int i = 0; i < n; i++)
            win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        // Bingkai analisis menutupi sinyal berlapis nol n di kedua ujung
        // (bingkai k mulai di sampel masuk k*hop - n).
        int jumlahBingkai = (frames + n) / hop + 1;
        int jumlahSintesis = (int) Math.floor((jumlahBingkai - 1) * R) + 1;
        int panjangKeluar = (jumlahSintesis - 1) * hop + n;
        float[] out = new float[panjangKeluar * 2];
        float[] bobot = new float[panjangKeluar];

        // Cincin bingkai: perlu k-2..k+3 (batas pre-transient + lihat
        // transient berikutnya). Bingkai dimuat urut naik satu kali.
        BingkaiAnalisis[] cincin = new BingkaiAnalisis[16];
        int dimuatSampai = -1;
        double[] magMidLalu = null;
        double[] magMidBuf = new double[bins];
        double energiLalu = 0, energiTinggiLalu = 0;
        int transientTerakhir = -100;
        int binTinggi = (int) (3000.0 * bins / (fs / 2.0));
        double[] re = new double[n], im = new double[n];

        double[][] faseSintesis = new double[2][bins];
        double[][] magI = new double[2][bins];
        double[] mid = new double[bins];
        double[] gainFormant = new double[bins];
        java.util.Arrays.fill(gainFormant, 1.0);
        boolean gainSiap = false;
        double[] harap = new double[bins]; // lompatan fase yang diharapkan
        for (int b = 0; b < bins; b++) harap[b] = 2 * Math.PI * hop * b / n;
        int[] puncakBin = new int[bins];
        double pLalu = -1e9;

        for (int m = 0; m < jumlahSintesis; m++) {
            double p = m / R;
            int k = Math.min((int) Math.floor(p), jumlahBingkai - 2);
            double frac = p - k;
            // Muat bingkai sampai k+3 (lihat ke depan untuk transient).
            int perlu = Math.min(jumlahBingkai - 1, k + 3);
            while (dimuatSampai < perlu) {
                int kk = ++dimuatSampai;
                // Pakai ulang slot cincin (bingkai kk-16 sudah tidak
                // diperlukan) supaya tidak mengalokasi per bingkai.
                BingkaiAnalisis bing = cincin[kk % cincin.length];
                if (bing == null) bing = new BingkaiAnalisis(bins);
                bing.transien = false;
                int mulai = kk * hop - n;
                for (int i = 0; i < n; i++) {
                    int s = mulai + i;
                    double l = 0, r = 0;
                    if (s >= 0 && s < frames) {
                        l = in[s * 2] * win[i];
                        r = in[s * 2 + 1] * win[i];
                    }
                    re[i] = l; im[i] = r; // kemas stereo: L + iR
                }
                fft(re, im, false);
                double[] magMid = magMidBuf;
                for (int b = 0; b < bins; b++) {
                    int cermin = (n - b) % n;
                    double zcRe = re[cermin], zcIm = -im[cermin];
                    double lRe = (re[b] + zcRe) / 2, lIm = (im[b] + zcIm) / 2;
                    double dRe = re[b] - zcRe, dIm = im[b] - zcIm;
                    double rRe = dIm / 2, rIm = -dRe / 2; // R = -i*(Z-conj)/2
                    bing.mag[0][b] = Math.hypot(lRe, lIm);
                    bing.fase[0][b] = Math.atan2(lIm, lRe);
                    bing.mag[1][b] = Math.hypot(rRe, rIm);
                    bing.fase[1][b] = Math.atan2(rIm, rRe);
                    magMid[b] = (bing.mag[0][b] + bing.mag[1][b]) / 2;
                }
                // Detektor transient majemuk (compound): fluks spektral
                // + lonjakan energi, atau fluks wilayah tinggi tajam.
                if (magMidLalu != null) {
                    double fluks = 0, jumlah = 0, fluksT = 0, jumlahT = 0;
                    double energi = 0, energiT = 0;
                    for (int b = 0; b < bins; b++) {
                        double naik = Math.max(0, magMid[b] - magMidLalu[b]);
                        fluks += naik; jumlah += magMid[b];
                        energi += magMid[b] * magMid[b];
                        if (b >= binTinggi) {
                            fluksT += naik; jumlahT += magMid[b];
                            energiT += magMid[b] * magMid[b];
                        }
                    }
                    fluks /= jumlah + 1e-12;
                    fluksT /= jumlahT + 1e-12;
                    double rasio = energi / (energiLalu + 1e-12);
                    double rasioT = energiT / (energiTinggiLalu + 1e-12);
                    boolean t = (fluks > 0.40 && rasio > 1.8)
                            || (fluksT > 0.60 && rasioT > 3.0 && rasio > 1.3);
                    if (t && kk - transientTerakhir >= 4 && energi > 1e-9) {
                        bing.transien = true;
                        transientTerakhir = kk;
                    }
                    energiLalu = energi; energiTinggiLalu = energiT;
                } else {
                    double energi = 0, energiT = 0;
                    for (int b = 0; b < bins; b++) {
                        energi += magMid[b] * magMid[b];
                        if (b >= binTinggi) energiT += magMid[b] * magMid[b];
                    }
                    energiLalu = energi; energiTinggiLalu = energiT;
                }
                // Tukar buffer: yang lama jadi buffer tulis berikutnya.
                double[] tukar = magMidLalu;
                magMidLalu = magMid;
                magMidBuf = tukar != null ? tukar : new double[bins];
                cincin[kk % cincin.length] = bing;
            }
            BingkaiAnalisis bA = cincin[k % cincin.length];
            BingkaiAnalisis bB = cincin[(k + 1) % cincin.length];

            boolean lewatiTransient = false;
            for (int t = (int) Math.floor(pLalu) + 1; t <= (int) Math.floor(p); t++)
                if (t >= 0 && t < jumlahBingkai
                        && cincin[t % cincin.length] != null
                        && cincin[t % cincin.length].transien)
                    lewatiTransient = true;
            boolean reset = m == 0 || lewatiTransient;
            double fracMag = frac;
            // Smoothing OFF menyeberangi transient: jangan interpolasi
            // magnitudo masuk ke bingkai transient (anti gema/pre-echo).
            if (bB.transien && frac > 0 && p < k + 1) fracMag = 0;
            if (reset && m > 0) {
                int dekat = Math.max(0, Math.min(jumlahBingkai - 1,
                        (int) Math.round(p)));
                BingkaiAnalisis bDekat = cincin[dekat % cincin.length];
                for (int ch = 0; ch < 2; ch++)
                    System.arraycopy(bDekat.fase[ch], 0,
                            faseSintesis[ch], 0, bins);
                if (dekat == k) fracMag = 0;
                else if (dekat == k + 1) fracMag = 1;
            }
            if (m == 0) {
                for (int ch = 0; ch < 2; ch++)
                    System.arraycopy(bA.fase[ch], 0, faseSintesis[ch], 0, bins);
            }
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < bins; b++)
                    magI[ch][b] = bA.mag[ch][b] * (1 - fracMag)
                            + bB.mag[ch][b] * fracMag;
            // Batas pre-transient: magnitudo sebelum transient tidak
            // boleh melebihi 1,5x bingkai sebelum serangan (jendela
            // analisis sudah menyentuh serangan lebih dulu; tanpa batas
            // ini bunyi bocor sebelum waktunya = pre-echo kaset).
            for (int t = k + 1; t <= k + 3 && t < jumlahBingkai; t++) {
                BingkaiAnalisis bT = cincin[t % cincin.length];
                if (bT != null && bT.transien && p < t) {
                    BingkaiAnalisis ref = t >= 3
                            ? cincin[(t - 3) % cincin.length] : null;
                    if (ref != null)
                        for (int ch = 0; ch < 2; ch++)
                            for (int b = 0; b < bins; b++)
                                magI[ch][b] = Math.min(magI[ch][b],
                                        ref.mag[ch][b] * 1.5 + 1e-9);
                    break;
                }
            }
            for (int b = 0; b < bins; b++)
                mid[b] = (magI[0][b] + magI[1][b]) / 2;

            // Formant preserved: warp amplop cepstral.
            if (faktorFormant != 1.0) {
                if (reset || !gainSiap || m % 2 == 0) {
                    double[] gainBaru = gainAmplopFormant(mid, fs, n,
                            faktorFormant);
                    if (reset || !gainSiap) {
                        gainFormant = gainBaru;
                        gainSiap = true;
                    } else {
                        for (int b = 0; b < bins; b++)
                            gainFormant[b] += 0.58 * (gainBaru[b] - gainFormant[b]);
                    }
                }
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < bins; b++)
                        magI[ch][b] *= gainFormant[b];
                for (int b = 0; b < bins; b++)
                    mid[b] = (magI[0][b] + magI[1][b]) / 2;
            }

            // Puncak spektral (bersama kedua kanal: channels together).
            double maksMid = 0;
            for (int b = 0; b < bins; b++) maksMid = Math.max(maksMid, mid[b]);
            int jumlahPuncak = 0;
            if (maksMid > 1e-12)
                for (int b = 1; b < bins - 1; b++)
                    if (mid[b] >= mid[b - 1] && mid[b] >= mid[b + 1]
                            && mid[b] > maksMid * 3e-5)
                        puncakBin[jumlahPuncak++] = b;
            if (!reset) {
                // Majukan fase puncak dengan frekuensi sejati bingkai ini.
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    for (int ch = 0; ch < 2; ch++) {
                        double d = bB.fase[ch][pk] - bA.fase[ch][pk] - harap[pk];
                        d -= 2 * Math.PI * Math.round(d / (2 * Math.PI));
                        faseSintesis[ch][pk] += harap[pk] + d;
                    }
                }
            }
            if (jumlahPuncak > 0) {
                // Identity phase locking: bin bukan puncak mengikuti fase
                // analisis relatif terhadap puncak wilayahnya.
                BingkaiAnalisis bFase = fracMag < 0.5 ? bA : bB;
                int batasKiri = 0;
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    int batasKanan = bins;
                    if (i + 1 < jumlahPuncak) {
                        int pk2 = puncakBin[i + 1];
                        int lembah = pk;
                        for (int b = pk; b <= pk2; b++)
                            if (mid[b] < mid[lembah]) lembah = b;
                        batasKanan = lembah;
                    }
                    for (int ch = 0; ch < 2; ch++) {
                        double dasar = faseSintesis[ch][pk] - bFase.fase[ch][pk];
                        for (int b = batasKiri; b < batasKanan; b++)
                            faseSintesis[ch][b] = dasar + bFase.fase[ch][b];
                    }
                    batasKiri = batasKanan;
                }
            }

            // Spektrum sintesis dikemas L + iR, satu IFFT untuk stereo.
            for (int b = 0; b < bins; b++) {
                double lRe = magI[0][b] * Math.cos(faseSintesis[0][b]);
                double lIm = magI[0][b] * Math.sin(faseSintesis[0][b]);
                double rRe = magI[1][b] * Math.cos(faseSintesis[1][b]);
                double rIm = magI[1][b] * Math.sin(faseSintesis[1][b]);
                re[b] = lRe - rIm;
                im[b] = lIm + rRe;
                if (b > 0 && b < bins - 1) {
                    re[n - b] = lRe + rIm;
                    im[n - b] = rRe - lIm;
                }
            }
            fft(re, im, true);
            int mulai = m * hop;
            for (int i = 0; i < n; i++) {
                out[(mulai + i) * 2] += (float) (re[i] * win[i]);
                out[(mulai + i) * 2 + 1] += (float) (im[i] * win[i]);
                bobot[mulai + i] += (float) (win[i] * win[i]);
            }
            pLalu = p;
        }
        for (int i = 0; i < panjangKeluar; i++)
            if (bobot[i] > 1e-8) {
                out[i * 2] /= bobot[i];
                out[i * 2 + 1] /= bobot[i];
            }
        // Penjajaran pusat jendela: bingkai sintesis m berpusat di
        // m*hop + n/2, padahal pusat analisisnya ter-regang R kali;
        // potong mulai n(R+1)/2 supaya serangan tepat pada waktunya
        // (tanpa ini tempo 0,5x bocor ~46 ms sebelum serangan).
        int mulaiPotong = (int) Math.round(n * (R + 1) / 2);
        int panjang = (int) Math.round(frames * R);
        float[] hasil = new float[panjang * 2];
        int salin = Math.min(panjang, panjangKeluar - mulaiPotong);
        if (salin > 0)
            System.arraycopy(out, mulaiPotong * 2, hasil, 0, salin * 2);
        // Fade tepi satu hop (raised cosine): bingkai analisis di tepi
        // terpotong lapis nol sehingga rekonstruksi di ujung melesat
        // di atas puncak asli (terukur sinus 440 Hz nada +2: 0,572
        // dari 0,5 di 65 sampel terakhir, 0,513 di awal) dan
        // jagaPuncak lalu menurunkan SELURUH sinyal (RMS tinggal
        // 0,87x). Fade anti-klik ini menahan lesatan tepi itu;
        // sesudahnya puncak sisa 0,513 dan RMS terjaga 0,97x, isi
        // tengah tidak tersentuh.
        int fade = Math.min(hop, panjang / 4);
        for (int i = 0; i < fade; i++) {
            double g = 0.5 - 0.5 * Math.cos(Math.PI * i / fade);
            hasil[i * 2] *= g;
            hasil[i * 2 + 1] *= g;
            int j = panjang - 1 - i;
            hasil[j * 2] *= g;
            hasil[j * 2 + 1] *= g;
        }
        return hasil;
    }

    /** Gain warp amplop formant dari magnitudo tengah satu bingkai.
     *  Amplop = cepstrum ter-lifter (log magnitudo disampel tiap 2 bin,
     *  FFT separuh ukuran). Gain bin b = amplop(f*b)/amplop(b) supaya
     *  sesudah resample nada amplop kembali ke tempat aslinya; gain
     *  dinormalkan energinya agar level bingkai tidak berubah. */
    static double[] gainAmplopFormant(double[] mid, int fs, int n,
                                      double faktorFormant) {
        int bins = mid.length;
        double[] gain = new double[bins];
        java.util.Arrays.fill(gain, 1.0);
        double maks = 0;
        for (double v : mid) maks = Math.max(maks, v);
        if (maks <= 1e-12) return gain;
        int nc = n / 2;                 // ukuran FFT cepstrum
        int setengah = nc / 2;          // bin log terakhir (Nyquist)
        double[] re = new double[nc], im = new double[nc];
        double eps = maks * 1e-6;
        for (int i = 0; i <= setengah; i++) {
            double lm = Math.log(mid[Math.min(bins - 1, 2 * i)] + eps);
            re[i] = lm;
            if (i > 0 && i < setengah) re[nc - i] = lm;
        }
        fft(re, im, true);              // cepstrum
        double lifter = Math.max(8, Math.round(30.0 * fs / 44100));
        for (int i = 0; i < nc; i++) {
            int q = Math.min(i, nc - i);
            double w = Math.max(0, Math.min(1, 1.5 - q / lifter));
            re[i] *= w; im[i] *= w;
        }
        fft(re, im, false);             // amplop log di re[0..setengah]
        for (int b = 0; b < bins; b++) {
            double envB = amplopDi(re, setengah, b);
            int bSumber = Math.min(bins - 1,
                    (int) Math.round(b * faktorFormant));
            double envS = amplopDi(re, setengah, bSumber);
            double g = Math.exp(0.9 * (envS - envB));
            g = Math.max(0.3, Math.min(3.3, g));
            double frek = (double) b * fs / n;
            double taper = 1;
            if (frek > 12000) taper = Math.max(0, 1 - (frek - 12000) / 6000);
            if (frek < 60) taper = frek / 60;
            gain[b] = 1 + (g - 1) * taper;
        }
        double e0 = 0, e1 = 0;
        for (int b = 0; b < bins; b++) {
            e0 += mid[b] * mid[b];
            double v = mid[b] * gain[b];
            e1 += v * v;
        }
        if (e1 > 1e-18 && e0 > 0) {
            double skala = Math.sqrt(e0 / e1);
            for (int b = 0; b < bins; b++) gain[b] *= skala;
        }
        return gain;
    }

    static double amplopDi(double[] env, int setengah, int bin) {
        double x = bin / 2.0;
        int i = Math.min(setengah - 1, (int) x);
        double t = x - i;
        return env[i] * (1 - t) + env[i + 1] * t;
    }
}
