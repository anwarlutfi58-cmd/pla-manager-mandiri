package com.pla.manajermandiri.mesin;

/** Loudness BS.1770: ukur LUFS/LRA/true-peak, normalisasi, mastering RMS. */
public final class MesinLoudness extends MesinAudioDasar {
    private MesinLoudness() {}
    /** Mastering: normalisasi RMS ke target + limiter langit-langit. */
    public static float[] mastering(float[] in, double targetRmsDb, double ceilingDb) {
        double sum = 0;
        for (float v : in) sum += (double) v * v;
        double rms = Math.sqrt(sum / Math.max(1, in.length));
        double target = Math.pow(10, targetRmsDb / 20);
        double g = rms > 0 ? target / rms : 1;
        double ceil = Math.pow(10, ceilingDb / 20);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        // Limiter sungguhan, bukan tanh (tanh menambah distorsi
        // harmonik ke seluruh sinyal). Sisa puncak di atas langit
        // diturunkan sebanding supaya langit tidak pernah terlampaui.
        if (puncak(out) > ceil) out = MesinDinamika.limiterLangit(out, ceil, 5, 50);
        double p = puncak(out);
        if (p > ceil) {
            double skala = ceil / p;
            for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] * skala);
        }
        return out;
    }

    /** Energi wilayah frekuensi via Goertzel pada kanal kiri. */
    public static double energiFrek(float[] in, int fs, double f) {
        double w = 2 * Math.PI * f / fs, cw = Math.cos(w), coeff = 2 * cw;
        double s0 = 0, s1 = 0, s2 = 0;
        int n = 0;
        for (int i = 0; i + 1 < in.length; i += 2) {
            s0 = in[i] + coeff * s1 - s2; s2 = s1; s1 = s0; n++;
        }
        double power = s1 * s1 + s2 * s2 - coeff * s1 * s2;
        return Math.sqrt(Math.max(0, power)) / Math.max(1, n);
    }

    /** Normalisasi loudness pendekatan RMS ke target dBFS. */
    public static float[] normalisasi(float[] in, double targetDb) {
        double r = rms(in);
        if (r <= 0) return in;
        double g = Math.pow(10, targetDb / 20.0) / r;
        double puncakBaru = puncak(in) * g;
        if (puncakBaru > 0.89) g *= 0.89 / puncakBaru;
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        return out;
    }

    public static double loudnessDb(float[] in) {
        double r = rms(in);
        return r <= 0 ? -70 : 20 * Math.log10(r);
    }

    // ===== Loudness BS.1770 (K-weighting) =====
    /** Ukur berkas: {LUFS terintegrasi bergating, LRA LU, True Peak dBFS}. */
    public static double[] ukurLoudness(float[] in, int fs) {
        int frames = in.length / 2;
        if (frames == 0) return new double[]{-70, 0, -70};
        // K-weighting: rak tinggi + highpass RLB (koefisien RBJ pendekatan).
        float[] k = jalankanBiquad(in, () -> Biquad.highShelf(fs, 1681, 4.0));
        k = jalankanBiquad(k, () -> Biquad.highPass(fs, 38, 0.5));
        int blok = Math.max(1, fs * 400 / 1000);
        int lompat = Math.max(1, fs * 100 / 1000);
        java.util.List<Double> energiBlok = new java.util.ArrayList<>();
        for (int mulai = 0; mulai + blok <= frames; mulai += lompat) {
            double jumlah = 0;
            for (int i = mulai; i < mulai + blok; i++)
                jumlah += (double) k[i * 2] * k[i * 2]
                        + (double) k[i * 2 + 1] * k[i * 2 + 1];
            energiBlok.add(jumlah / blok);
        }
        if (energiBlok.isEmpty()) {
            double jumlah = 0;
            for (float v : k) jumlah += (double) v * v;
            energiBlok.add(jumlah / Math.max(1, frames));
        }
        double lufs = gatedLufs(energiBlok);
        // LRA: loudness jangka pendek 3 detik, persentil 10..95 bergating.
        int blok3 = Math.max(1, fs * 3);
        java.util.List<Double> jangkaPendek = new java.util.ArrayList<>();
        if (frames >= blok3) {
            for (int mulai = 0; mulai + blok3 <= frames; mulai += lompat) {
                double jumlah = 0;
                for (int i = mulai; i < mulai + blok3; i++)
                    jumlah += (double) k[i * 2] * k[i * 2]
                            + (double) k[i * 2 + 1] * k[i * 2 + 1];
                double e = jumlah / blok3;
                if (e > 0) jangkaPendek.add(-0.691 + 10 * Math.log10(e));
            }
        }
        double lra = 0;
        if (jangkaPendek.size() >= 2) {
            java.util.Collections.sort(jangkaPendek);
            double bawah = jangkaPendek.get((int) (jangkaPendek.size() * 0.10));
            double atas = jangkaPendek.get(
                    Math.min(jangkaPendek.size() - 1, (int) (jangkaPendek.size() * 0.95)));
            lra = Math.max(0, atas - bawah);
        }
        // True peak: interpolasi 4x (Catmull-Rom) antar sampel.
        double puncak = 0;
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < frames; i++) {
                double p0 = in[Math.max(0, i - 1) * 2 + c];
                double p1 = in[i * 2 + c];
                double p2 = in[Math.min(frames - 1, i + 1) * 2 + c];
                double p3 = in[Math.min(frames - 1, i + 2) * 2 + c];
                for (int s = 0; s < 4; s++) {
                    double t = s / 4.0;
                    double v = 0.5 * ((2 * p1) + (-p0 + p2) * t
                            + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t
                            + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t);
                    puncak = Math.max(puncak, Math.abs(v));
                }
            }
        }
        double tpDb = puncak > 0 ? 20 * Math.log10(puncak) : -70;
        return new double[]{lufs, lra, tpDb};
    }

    static double gatedLufs(java.util.List<Double> energiBlok) {
        double jumlah = 0; int n = 0;
        for (double e : energiBlok) {
            double l = e > 0 ? -0.691 + 10 * Math.log10(e) : -70;
            if (l > -70) { jumlah += e; n++; }
        }
        if (n == 0) return -70;
        double awal = -0.691 + 10 * Math.log10(jumlah / n);
        double ambangRelatif = awal - 10;
        jumlah = 0; n = 0;
        for (double e : energiBlok) {
            double l = e > 0 ? -0.691 + 10 * Math.log10(e) : -70;
            if (l > -70 && l > ambangRelatif) { jumlah += e; n++; }
        }
        return n == 0 ? awal : -0.691 + 10 * Math.log10(jumlah / n);
    }

    /** Normalisasi ke target LUFS, langit true-peak dBTP (loudnorm lama). */
    public static float[] normalisasiLufs(float[] in, int fs,
                                          double targetLufs, double langitDbTp) {
        double[] ukur = ukurLoudness(in, fs);
        if (ukur[0] <= -69) return in;
        double gainDb = targetLufs - ukur[0];
        double g = Math.pow(10, gainDb / 20.0);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        double langit = Math.pow(10, langitDbTp / 20.0);
        if (puncak(out) > langit) out = MesinDinamika.limiterLangit(out, langit, 5, 50);
        return out;
    }
}
