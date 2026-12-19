package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinAudio;
import java.util.Random;

/** Efek buatan sendiri editor audio: kompresor kolom, de-click, AGC,
 * doubler, whisper, vinyl, auto-tune dan kawan-kawan. */
abstract class EditorAudioEfekSendiri extends EditorAudioProses {
    float[] campur(float[] kering, float[] basah, double kuat) {
        int len = Math.min(kering.length, basah.length);
        float[] out = new float[len];
        for (int i = 0; i < len; i++)
            out[i] = (float) (kering[i] * (1 - kuat) + basah[i] * kuat);
        return out;
    }

    /** Widener mid/side seimbang: porsi RMS L/R dipertahankan
     * persis seperti asli, total energi = energi M/S yang
     * dikehendaki. Melebar seimbang kanan-kiri, tidak timpang. */
    float[] midSide(float[] in, double mid, double side) {
        float[] out = new float[in.length];
        int frame = in.length / 2;
        double eL = 0, eR = 0, eMid = 0, eSide = 0, oL = 0, oR = 0;
        for (int i = 0; i < frame; i++) {
            double l = in[i * 2], r = in[i * 2 + 1];
            double mAsli = (l + r) / 2.0, sAsli = (l - r) / 2.0;
            eL += l * l; eR += r * r;
            eMid += mAsli * mAsli; eSide += sAsli * sAsli;
            double m = mAsli * mid, s = sAsli * side;
            out[i * 2] = (float) (m + s);
            out[i * 2 + 1] = (float) (m - s);
            oL += (m + s) * (m + s); oR += (m - s) * (m - s);
        }
        double total = eL + eR;
        if (total > 1e-18 && frame > 0) {
            double energiMs = (mid * mid * eMid + side * side * eSide)
                    / frame;
            double gL = oL > 1e-18 ? Math.sqrt(
                    energiMs * 2 * eL / total / (oL / frame)) : 1;
            double gR = oR > 1e-18 ? Math.sqrt(
                    energiMs * 2 * eR / total / (oR / frame)) : 1;
            if (eL == 0) gL = 0;
            if (eR == 0) gR = 0;
            for (int i = 0; i < frame; i++) {
                out[i * 2] *= (float) gL;
                out[i * 2 + 1] *= (float) gR;
            }
        }
        return out;
    }

    float[] peakNormalize(float[] in, double targetDb) {
        double puncak = MesinAudio.puncak(in);
        if (puncak <= 0) return in;
        double g = Math.pow(10, targetDb / 20.0) / puncak;
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        return out;
    }

    /** Compressor sendiri dengan attack/release dari kolom. */
    float[] kompresorSendiri(float[] in, int fs, double ambangDb,
                                    double rasio, double attackMs, double releaseMs) {
        double ambang = Math.pow(10, ambangDb / 20.0);
        double koefSerang = Math.exp(-1.0 / (attackMs / 1000.0 * fs));
        double koefLepas = Math.exp(-1.0 / (releaseMs / 1000.0 * fs));
        float[] out = new float[in.length];
        double env = 0;
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = m > env ? koefSerang * env + (1 - koefSerang) * m
                    : koefLepas * env + (1 - koefLepas) * m;
            double g = 1;
            if (env > ambang && env > 0) {
                double lebihDb = 20 * Math.log10(env / ambang);
                g = Math.pow(10, (-lebihDb * (1 - 1.0 / rasio)) / 20.0);
            }
            out[i] = (float) (in[i] * g);
            out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }

    float[] deClick(float[] in) {
        float[] out = in.clone();
        for (int i = 2; i + 3 < in.length; i++) {
            double lompat = Math.abs(in[i] - in[i - 2]);
            double tetangga = Math.abs(in[i + 2] - in[i - 2]);
            if (lompat > 0.35 && lompat > tetangga * 3)
                out[i] = (in[i - 2] + in[i + 2]) / 2f;
        }
        return out;
    }

    float[] kurangiDengung(float[] in, int fs) {
        // Takik dengung listrik 50/100 Hz + penekan desis spektral -25.
        float[] cur = MesinAudio.notchFrek(in, fs, 50, 10);
        cur = MesinAudio.notchFrek(cur, fs, 100, 10);
        return MesinAudio.kurangiDesisSpektral(cur, fs, -25);
    }

    /** AGC ala dynaudnorm lama: ratakan keras per jendela berjalan. */
    float[] agc(float[] in, int fs) {
        float[] out = new float[in.length];
        double env = 0, g = 1;
        double koef = Math.exp(-1.0 / (0.150 * fs));
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = koef * env + (1 - koef) * m;
            double target = env > 1e-6
                    ? Math.max(0.25, Math.min(4.0, 0.45 / Math.max(env, 0.05))) : 1;
            g += (target - g) * 0.0005;
            out[i] = (float) (in[i] * g);
            out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }

    /** Silence remover lama: hening awal/akhir saja (-50 dB, sisa 0,5 dtk). */
    float[] hapusHeningUjung(float[] in, int fs) {
        int frames = in.length / 2;
        double ambang = Math.pow(10, -50 / 20.0);
        int awal = 0;
        while (awal < frames
                && Math.max(Math.abs(in[awal * 2]), Math.abs(in[awal * 2 + 1])) < ambang)
            awal++;
        int akhir = frames;
        while (akhir > awal
                && Math.max(Math.abs(in[(akhir - 1) * 2]),
                        Math.abs(in[(akhir - 1) * 2 + 1])) < ambang)
            akhir--;
        int sisa = fs / 2;
        awal = Math.max(0, awal - sisa);
        akhir = Math.min(frames, akhir + sisa);
        if (akhir <= awal) return in;
        float[] out = new float[(akhir - awal) * 2];
        System.arraycopy(in, awal * 2, out, 0, out.length);
        return out;
    }

    float[] doubler(float[] in, int fs) {
        // aecho=0.85:0.35:28:0.30 persis lama.
        int tunda = Math.max(1, (int) (0.028 * fs)) * 2;
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            float d = i >= tunda ? in[i - tunda] : 0;
            out[i] = in[i] * 0.85f + d * 0.35f * 0.30f;
        }
        return out;
    }

    float[] whisper(float[] in, int fs) {
        // highpass 1200, lowpass 7500, volume 1,4 (diperkeras) persis lama.
        float[] cur = MesinAudio.bandpass(in, fs, 1200, 7500);
        return MesinAudio.volume(cur, 20 * Math.log10(1.4));
    }

    float[] vinyl(float[] in, int fs) {
        float[] out = new float[in.length];
        Random acak = new Random(12345);
        double klik = 0;
        for (int i = 0; i + 1 < in.length; i += 2) {
            if (acak.nextDouble() < 0.0004) klik = (acak.nextDouble() - 0.5) * 0.5;
            klik *= 0.82;
            double desis = (acak.nextDouble() - 0.5) * 0.012;
            out[i] = (float) (in[i] * 0.92 + klik + desis);
            out[i + 1] = (float) (in[i + 1] * 0.92 + klik * 0.8 + desis);
        }
        return out;
    }

    float[] naikTurun(float[] in, int fs, double hz) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            double g = 0.55 + 0.45 * Math.sin(2 * Math.PI * hz * t);
            out[i] = (float) (in[i] * g);
            out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }

    /**
     * Auto-tune ringan sendiri: deteksi nada dasar per bingkai dengan
     * autokorelasi (diturunkan 4x), geser ke nada terdekat sebatas persen.
     */
    float[] autoTune(float[] in, int fs, double persen) {
        int frames = in.length / 2;
        int bingkai = 8192;
        float[] out = in.clone();
        for (int awal = 0; awal + bingkai <= frames; awal += bingkai) {
            double f0 = deteksiNada(in, awal, bingkai, fs);
            if (f0 <= 0) continue;
            double midi = 69 + 12 * Math.log(f0 / 440.0) / Math.log(2);
            double selisih = Math.rint(midi) - midi;   // semitone ke nada terdekat
            double geser = selisih * persen / 100.0;
            if (Math.abs(geser) < 0.01) continue;
            float[] potong = new float[bingkai * 2];
            System.arraycopy(in, awal * 2, potong, 0, bingkai * 2);
            float[] digeser = MesinAudio.pitch(potong, fs, geser);
            System.arraycopy(digeser, 0, out, awal * 2, bingkai * 2);
        }
        return out;
    }

    static double deteksiNada(float[] in, int awalFrame, int bingkai, int fs) {
        int turun = 4;
        int n = bingkai / turun;
        double[] mono = new double[n];
        double energi = 0;
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int k = 0; k < turun; k++) {
                int idx = (awalFrame + i * turun + k) * 2;
                s += (in[idx] + in[idx + 1]) / 2.0;
            }
            mono[i] = s / turun;
            energi += mono[i] * mono[i];
        }
        if (energi / n < 1e-6) return -1;
        int fsTurun = fs / turun;
        int lagMin = Math.max(2, fsTurun / 400);
        int lagMax = Math.min(n - 1, fsTurun / 80);
        double terbaik = 0;
        int lagTerbaik = -1;
        for (int lag = lagMin; lag <= lagMax; lag++) {
            double kor = 0;
            for (int i = 0; i + lag < n; i++) kor += mono[i] * mono[i + lag];
            kor /= (n - lag);
            if (kor > terbaik) { terbaik = kor; lagTerbaik = lag; }
        }
        if (lagTerbaik < 0 || terbaik < energi / n * 0.3) return -1;
        return (double) fsTurun / lagTerbaik;
    }
}
