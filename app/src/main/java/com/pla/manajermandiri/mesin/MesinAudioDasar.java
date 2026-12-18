package com.pla.manajermandiri.mesin;

/** Fondasi bersama mesin audio: biquad, FFT, volume, ukur RMS/puncak.
 * Diwarisi semua mesin audio lain dan fasad MesinAudio. PCM float stereo interleaved. */
abstract class MesinAudioDasar {
    public static float[] volume(float[] in, double db) {
        double g = Math.pow(10, db / 20.0);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        return out;
    }

    /** Biquad peaking/shelf sederhana RBJ. */
    static final class Biquad {
        double b0, b1, b2, a1, a2;
        double x1, x2, y1, y2;
        float proses(float x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = x; y2 = y1; y1 = y;
            return (float) y;
        }
        static Biquad peaking(double fs, double f, double q, double db) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha / A;
            b.b0 = (1 + alpha * A) / a0; b.b1 = -2 * cw / a0; b.b2 = (1 - alpha * A) / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha / A) / a0;
            return b;
        }
        static Biquad lowShelf(double fs, double f, double db) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / 2 * Math.sqrt(2), cw = Math.cos(w);
            double sq = 2 * Math.sqrt(A) * alpha;
            Biquad b = new Biquad();
            double a0 = (A + 1) + (A - 1) * cw + sq;
            b.b0 = A * ((A + 1) - (A - 1) * cw + sq) / a0;
            b.b1 = 2 * A * ((A - 1) - (A + 1) * cw) / a0;
            b.b2 = A * ((A + 1) - (A - 1) * cw - sq) / a0;
            b.a1 = -2 * ((A - 1) + (A + 1) * cw) / a0;
            b.a2 = ((A + 1) + (A - 1) * cw - sq) / a0;
            return b;
        }
        static Biquad highShelf(double fs, double f, double db) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / 2 * Math.sqrt(2), cw = Math.cos(w);
            double sq = 2 * Math.sqrt(A) * alpha;
            Biquad b = new Biquad();
            double a0 = (A + 1) - (A - 1) * cw + sq;
            b.b0 = A * ((A + 1) + (A - 1) * cw + sq) / a0;
            b.b1 = -2 * A * ((A - 1) + (A + 1) * cw) / a0;
            b.b2 = A * ((A + 1) + (A - 1) * cw - sq) / a0;
            b.a1 = 2 * ((A - 1) - (A + 1) * cw) / a0;
            b.a2 = ((A + 1) - (A - 1) * cw - sq) / a0;
            return b;
        }
        static Biquad lowPass(double fs, double f, double q) {
            double w = 2 * Math.PI * Math.min(f, fs * 0.49) / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha;
            b.b0 = (1 - cw) / 2 / a0; b.b1 = (1 - cw) / a0; b.b2 = (1 - cw) / 2 / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha) / a0;
            return b;
        }
        static Biquad highPass(double fs, double f, double q) {
            double w = 2 * Math.PI * Math.max(5, Math.min(f, fs * 0.49)) / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha;
            b.b0 = (1 + cw) / 2 / a0; b.b1 = -(1 + cw) / a0; b.b2 = (1 + cw) / 2 / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha) / a0;
            return b;
        }
        static Biquad notch(double fs, double f, double q) {
            double w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha;
            b.b0 = 1 / a0; b.b1 = -2 * cw / a0; b.b2 = 1 / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha) / a0;
            return b;
        }
    }

    /** Jalankan satu biquad yang sama ke kedua kanal (keadaan terpisah). */
    static float[] jalankanBiquad(float[] in, java.util.function.Supplier<Biquad> buat) {
        Biquad l = buat.get(), r = buat.get();
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            out[i] = l.proses(in[i]); out[i + 1] = r.proses(in[i + 1]);
        }
        return out;
    }

    public static double rms(float[] in) {
        double s = 0; for (float v : in) s += (double) v * v;
        return Math.sqrt(s / Math.max(1, in.length));
    }

    public static double puncak(float[] in) {
        double p = 0; for (float v : in) p = Math.max(p, Math.abs(v));
        return p;
    }

    // ===== FFT + pengurang desis spektral =====
    static void fft(double[] re, double[] im, boolean invers) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double sudut = 2 * Math.PI / len * (invers ? 1 : -1);
            double wr = Math.cos(sudut), wi = Math.sin(sudut);
            for (int i = 0; i < n; i += len) {
                double cwr = 1, cwi = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = i + k + len / 2;
                    double vr = re[b] * cwr - im[b] * cwi;
                    double vi = re[b] * cwi + im[b] * cwr;
                    re[b] = re[a] - vr; im[b] = im[a] - vi;
                    re[a] += vr; im[a] += vi;
                    double nwr = cwr * wr - cwi * wi;
                    cwi = cwr * wi + cwi * wr; cwr = nwr;
                }
            }
        }
        if (invers) for (int i = 0; i < n; i++) { re[i] /= n; im[i] /= n; }
    }
}
