package com.pla.manajermandiri.mesin;

/** Bagian formant MesinNadaTempo: bingkai analisis STFT dan gain
 * warp amplop formant. Ubah formant hanya di berkas ini.
 * Kelas induk MesinNadaTempo, bukan kelas tersendiri. */
abstract class MesinNadaTempoFormant extends MesinAudioDasar {
    /** Satu bingkai analisis STFT stereo. */
    static final class BingkaiAnalisis {
        final double[][] mag, fase; // [kanal][bin]
        boolean transien;
        BingkaiAnalisis(int bins) {
            mag = new double[2][bins];
            fase = new double[2][bins];
        }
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
