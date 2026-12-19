package com.pla.manajermandiri.mesin;

/**
 * Reverb konvolusi mandiri (nol pustaka) yang benar-benar MENGGEMA:
 * pantulan awal terpisah jelas, lalu ekor difusi halus yang meluruh
 * panjang dan tetap terang natural, bukan wash kusam seperti gua.
 *
 * <p>Sebab versi lama terdengar gua/teredam: jalur basah disaring
 * dobel 24 dB/oktav (sumber dibatasi 220-7200 Hz, IR di-lowpass lagi),
 * fundamental vokal di bawah 220 Hz dibuang dari basah, IR derau mulai
 * penuh seketika tanpa pantulan awal, predelay hanya 8-43 ms, ekor
 * bawaan 1,7 detik dengan basah 0,325 sehingga ekor sesudah suara
 * berhenti cepat tenggelam, dan ekor terpotong di ujung berkas.
 *
 * <p>IR sekarang dibuat sendiri tiga lapis per kanal (benih xorshift
 * berbeda kiri/kanan, deterministik): (1) enam pantulan awal diskret
 * 9-98 ms sesudah predelay dengan kuat meluruh, waktu kiri/kanan
 * berbeda; (2) ekor difusi derau tiga pita (rendah/tengah/tinggi dari
 * aliran derau sendiri) yang tumbuh ~35 ms lalu meluruh eksponensial,
 * pita tinggi meluruh lebih cepat dari tengah tetapi tidak mati
 * (terang meluruh alami, bukan kusam sejak awal); (3) hanya highpass
 * lembut 90 Hz pada sumber basah dan satu lowpass 12 dB/oktav pada IR
 * di {@code lpHz}. Energi ekor dinormalisasi, pantulan awal diskalakan
 * terpisah agar benar-benar terdengar sebagai pantulan.
 *
 * <p>Pemetaan kolom Ukuran Ruangan/Kelembutan Gema (0-100, bawaan 50)
 * ada di sini sebagai satu-satunya sumber, dipakai ekspor maupun
 * pratinjau real time supaya karakternya sama: ukuran 50 = ekor
 * RT60 2,3 detik, predelay 48 ms (suara asli terpisah dari gema),
 * basah 0,37; kelembutan 50 = lowpass ekor 9000 Hz.
 *
 * <p>Keluaran DIPERPANJANG sebesar predelay+ekor (maksimum 2,75 detik,
 * sesudah itu ekor basah dipudarkan 250 ms) supaya gema di ujung
 * berkas meluruh habis, tidak terpotong mendadak. Campuran kering
 * diturunkan sedikit mengikuti basah, ditutup limiter langit 0,95.
 * Konvolusi FFT overlap-add terpartisi seragam seperti sebelumnya.
 * PCM float stereo interleaved.
 */
public final class MesinReverbKonvolusi extends MesinAudioDasar {
    private MesinReverbKonvolusi() {}

    /** Langit limiter akhir campuran. */
    static final double LANGIT = 0.95;
    /** Perpanjangan ekor maksimum detik sesudah ujung masukan. */
    static final double MAKS_TAMBAHAN_DETIK = 2.75;

    // ===== Pemetaan kolom bersama ekspor + pratinjau =====
    private static double jepit100(double v) {
        return Math.max(0, Math.min(100, Double.isNaN(v) ? 50 : v));
    }

    /** Ukuran Ruangan 0-100 -> panjang ekor RT60 detik. */
    public static double ekorDariUkuran(double ukuran) {
        return 0.6 + jepit100(ukuran) / 100.0 * 3.4;
    }

    /** Ukuran Ruangan 0-100 -> predelay ms (jeda sebelum gema). */
    public static int predelayDariUkuran(double ukuran) {
        return (int) Math.round(16 + jepit100(ukuran) * 0.64);
    }

    /** Ukuran Ruangan 0-100 -> bobot basah campuran. */
    public static double basahDariUkuran(double ukuran) {
        return 0.18 + jepit100(ukuran) * 0.0038;
    }

    /** Kelembutan Gema 0-100 -> lowpass ekor Hz (makin lembut
     *  makin gelap, tetapi lantainya tetap terang natural). */
    public static double lpDariLembut(double lembut) {
        return 11500 - jepit100(lembut) * 50;
    }

    /** Bobot kering mengikuti basah, sama ekspor dan pratinjau. */
    public static double keringDariBasah(double basah) {
        return 1.0 - 0.30 * Math.max(0, Math.min(0.8, basah));
    }

    // Pantulan awal: waktu ms dan kuat relatif per kanal.
    static final double[][] PANTUL_MS = {
            {9, 19, 31, 47, 67, 89}, {13, 24, 38, 55, 76, 98}};
    static final double[] PANTUL_KUAT = {0.55, 0.42, 0.33, 0.25, 0.18, 0.13};
    static final double[] PANTUL_TANDA = {1, -0.8, 0.9, 1, -0.85, 0.9};

    /**
     * Gema konvolusi menggema.
     *
     * @param in         PCM stereo interleaved
     * @param fs         laju sampel Hz
     * @param ekorDetik  RT60 ekor detik; &lt;= 0 = tidak bekerja
     * @param predelayMs jeda sebelum pantulan pertama, ms
     * @param lpHz       lowpass ekor Hz
     * @param basah      bobot jalur basah; &lt;= 0 = identik masukan
     * @return PCM stereo, diperpanjang ekor (maks 2,75 detik)
     */
    public static float[] gemaKonvolusi(float[] in, int fs, double ekorDetik,
                                        int predelayMs, double lpHz, double basah) {
        if (in.length < 2 || fs <= 0 || ekorDetik <= 0 || basah <= 0)
            return in.clone();
        int frames = in.length / 2;
        int pre = Math.max(0, (int) Math.round(predelayMs * (double) fs / 1000.0));
        int irLen = Math.max(1, (int) Math.round(ekorDetik * fs));
        int tambahan = Math.min(pre + irLen,
                (int) Math.round(MAKS_TAMBAHAN_DETIK * fs));
        int framesOut = frames + tambahan;

        float[] ir = buatIr(fs, irLen, lpHz);
        // Sumber basah hanya dibersihkan gemuruhnya; fundamental dan
        // terang vokal tetap masuk gema (dulu dibuang 220-7200 Hz).
        float[] sumber = MesinEqCrossover.highPassFrek(in, fs, 90);
        // Silang kanal simetris 15 persen: sumber kiri ikut
        // menggema di kanan dan sebaliknya (lebar, tetap seimbang),
        // sama seperti matriks pratinjau mencampur kedua kanal.
        for (int i = 0; i + 1 < sumber.length; i += 2) {
            float l = sumber[i], r = sumber[i + 1];
            sumber[i] = (float) (l * 0.85 + r * 0.15);
            sumber[i + 1] = (float) (r * 0.85 + l * 0.15);
        }
        float[] basahOut = konvolusiTerpartisi(sumber, frames, framesOut,
                pre, ir, irLen);

        double kering = keringDariBasah(basah);
        float[] out = new float[framesOut * 2];
        // Bila perpanjangan dipotong batas maksimum, pudarkan basah
        // 250 ms terakhir agar tidak berhenti mendadak.
        int pudaran = pre + irLen > tambahan
                ? Math.min(tambahan, (int) (0.25 * fs)) : 0;
        for (int i = 0; i < framesOut; i++) {
            double g = 1;
            if (pudaran > 0 && i >= framesOut - pudaran) {
                double x = (framesOut - i) / (double) pudaran;
                g = x * x * (3 - 2 * x);
            }
            double dryL = i < frames ? in[i * 2] * kering : 0;
            double dryR = i < frames ? in[i * 2 + 1] * kering : 0;
            out[i * 2] = (float) (dryL + basah * g * basahOut[i * 2]);
            out[i * 2 + 1] = (float) (dryR + basah * g * basahOut[i * 2 + 1]);
        }
        return MesinDinamika.limiterLangit(out, LANGIT, 5, 50);
    }

    /**
     * IR stereo: pantulan awal diskret + ekor difusi tiga pita.
     * Pita dari satu kutub sendiri: rendah LP350, tengah LP3200-rendah,
     * tinggi sisa di atas LP3200 dari aliran derau kedua. Tiap pita
     * selubungnya sendiri: tumbuh 35 ms, meluruh -60 dB dalam RT
     * pitanya (rendah 1,08x, tengah 1x, tinggi 0,55-0,85x ekor
     * mengikuti lpHz). Energi ekor per kanal dinormalisasi ke 0,80,
     * pantulan awal diskalakan ke energi 0,20 agar terdengar jelas
     * tanpa jadi eko diskret yang mengganggu ekor akhir.
     */
    private static float[] buatIr(int fs, int irLen, double lpHz) {
        double ekor = irLen / (double) fs;
        double faktorTerang = Math.max(0.45, Math.min(1.25, lpHz / 9000.0));
        double[] rtPita = {ekor * 1.08, ekor, ekor * (0.45 + 0.32 * faktorTerang)};
        double[] gainPita = {0.80, 1.0, 0.50};
        double aRendah = 1 - Math.exp(-2 * Math.PI * 350 / fs);
        double aTengah = 1 - Math.exp(-2 * Math.PI * 3200 / fs);
        float[] ir = new float[irLen * 2];
        long[] benih = {0x9E3779B97F4A7C15L, 0xC2B2AE3D27D4EB4FL,
                0x165667B19E3779F9L, 0x85EBCA77C2B2AE63L};
        for (int kanal = 0; kanal < 2; kanal++) {
            long sA = benih[kanal], sB = benih[kanal + 2];
            double lpR = 0, lpT = 0, lpB = 0;
            for (int i = 0; i < irLen; i++) {
                sA ^= sA >>> 12; sA ^= sA << 25; sA ^= sA >>> 27;
                double nA = ((sA * 0x2545F4914F6CDD1DL) >>> 11)
                        * (1.0 / 9007199254740992.0) * 2.0 - 1.0;
                sB ^= sB >>> 12; sB ^= sB << 25; sB ^= sB >>> 27;
                double nB = ((sB * 0x2545F4914F6CDD1DL) >>> 11)
                        * (1.0 / 9007199254740992.0) * 2.0 - 1.0;
                lpR += aRendah * (nA - lpR);
                lpT += aTengah * (nA - lpT);
                lpB += aTengah * (nB - lpB);
                double t = i / (double) fs;
                double tumbuh = 1 - Math.exp(-Math.max(0, t - 0.012) / 0.035);
                double v = 0;
                double[] pita = {lpR, lpT - lpR, nB - lpB};
                for (int b = 0; b < 3; b++)
                    v += gainPita[b] * pita[b] * tumbuh
                            * Math.exp(-6.907755278982137 * t / rtPita[b]);
                ir[i * 2 + kanal] = (float) v;
            }
        }
        // Satu lowpass 12 dB/oktav di lpHz (dulu 24 dB/oktav dobel
        // dengan sumber): kelembutan tetap terasa, terang tidak mati.
        double lp = Math.max(800, Math.min(lpHz, fs * 0.49));
        ir = satuLowPass(ir, fs, lp);
        // Normalisasi energi ekor per kanal ke 0,80.
        for (int kanal = 0; kanal < 2; kanal++) {
            double energi = 0;
            for (int i = 0; i < irLen; i++) {
                double v = ir[i * 2 + kanal];
                energi += v * v;
            }
            if (energi > 0) {
                double g = Math.sqrt(0.80 / energi);
                for (int i = 0; i < irLen; i++)
                    ir[i * 2 + kanal] = (float) (ir[i * 2 + kanal] * g);
            }
        }
        // Pantulan awal diskret sesudah normalisasi ekor: energi
        // total 0,20, tersebar 6 pantulan meluruh per kanal.
        double energiPantul = 0;
        for (double k : PANTUL_KUAT) energiPantul += k * k;
        double skalaPantul = Math.sqrt(0.20 / energiPantul);
        for (int kanal = 0; kanal < 2; kanal++) {
            for (int p = 0; p < PANTUL_KUAT.length; p++) {
                int pos = (int) Math.round(PANTUL_MS[kanal][p] * fs / 1000.0);
                if (pos >= irLen) continue;
                double amp = PANTUL_KUAT[p] * PANTUL_TANDA[p] * skalaPantul;
                // Sebar 3 sampel segitiga: pantulan jelas tetapi
                // tidak setajam klik satu sampel.
                ir[pos * 2 + kanal] += (float) (amp * 0.62);
                if (pos + 1 < irLen)
                    ir[(pos + 1) * 2 + kanal] += (float) (amp * 0.38);
                if (pos > 0)
                    ir[(pos - 1) * 2 + kanal] += (float) (amp * 0.20);
            }
        }
        return ir;
    }

    /** Lowpass biquad satu tingkat (12 dB/oktav) stereo. */
    private static float[] satuLowPass(float[] in, int fs, double f) {
        Biquad kiri = Biquad.lowPass(fs, f, 0.7071);
        Biquad kanan = Biquad.lowPass(fs, f, 0.7071);
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            out[i] = kiri.proses(in[i]);
            out[i + 1] = kanan.proses(in[i + 1]);
        }
        return out;
    }

    /**
     * Konvolusi stereo sumber (digeser predelay) dengan IR stereo,
     * FFT overlap-add terpartisi seragam. Keluaran framesOut frame
     * (boleh lebih panjang dari masukan untuk ekor ujung berkas).
     */
    private static float[] konvolusiTerpartisi(float[] sumber, int frames,
                                               int framesOut, int pre,
                                               float[] ir, int irLen) {
        int blok = 1024;
        while (blok < 32768 && blok * 8 < irLen) blok <<= 1;
        int n = blok * 2;
        int setengah = n / 2 + 1;
        int partisi = (irLen + blok - 1) / blok;

        double[][][] hRe = new double[2][partisi][setengah];
        double[][][] hIm = new double[2][partisi][setengah];
        double[] re = new double[n], im = new double[n];
        for (int kanal = 0; kanal < 2; kanal++) {
            for (int p = 0; p < partisi; p++) {
                java.util.Arrays.fill(re, 0);
                java.util.Arrays.fill(im, 0);
                int mulai = p * blok;
                int akhir = Math.min(irLen, mulai + blok);
                for (int i = mulai; i < akhir; i++)
                    re[i - mulai] = ir[i * 2 + kanal];
                fft(re, im, false);
                System.arraycopy(re, 0, hRe[kanal][p], 0, setengah);
                System.arraycopy(im, 0, hIm[kanal][p], 0, setengah);
            }
        }

        double[][][] fdlRe = new double[2][partisi][setengah];
        double[][][] fdlIm = new double[2][partisi][setengah];
        double[][] sisa = new double[2][blok];
        double[] yRe = new double[n], yIm = new double[n];
        float[] out = new float[framesOut * 2];
        int kepala = 0;
        for (int awal = 0; awal < framesOut; awal += blok) {
            for (int kanal = 0; kanal < 2; kanal++) {
                java.util.Arrays.fill(re, 0);
                java.util.Arrays.fill(im, 0);
                for (int j = 0; j < blok; j++) {
                    int idx = awal + j - pre;
                    if (idx >= 0 && idx < frames)
                        re[j] = sumber[idx * 2 + kanal];
                }
                fft(re, im, false);
                System.arraycopy(re, 0, fdlRe[kanal][kepala], 0, setengah);
                System.arraycopy(im, 0, fdlIm[kanal][kepala], 0, setengah);

                java.util.Arrays.fill(yRe, 0);
                java.util.Arrays.fill(yIm, 0);
                for (int p = 0; p < partisi; p++) {
                    int slot = kepala - p;
                    if (slot < 0) slot += partisi;
                    double[] xRe = fdlRe[kanal][slot], xIm = fdlIm[kanal][slot];
                    double[] pRe = hRe[kanal][p], pIm = hIm[kanal][p];
                    for (int k = 0; k < setengah; k++) {
                        yRe[k] += xRe[k] * pRe[k] - xIm[k] * pIm[k];
                        yIm[k] += xRe[k] * pIm[k] + xIm[k] * pRe[k];
                    }
                }
                for (int k = 1; k < n / 2; k++) {
                    yRe[n - k] = yRe[k];
                    yIm[n - k] = -yIm[k];
                }
                fft(yRe, yIm, true);
                for (int j = 0; j < blok; j++) {
                    int pos = awal + j;
                    if (pos < framesOut)
                        out[pos * 2 + kanal] = (float) (yRe[j] + sisa[kanal][j]);
                    sisa[kanal][j] = yRe[j + blok];
                }
            }
            kepala++;
            if (kepala == partisi) kepala = 0;
        }
        return out;
    }
}
