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

    // ===== Loudness BS.1770 (K-weighting sungguhan) =====
    /**
     * Koefisien pre-filter BS.1770 (rak tinggi peniru kepala) untuk
     * laju sampel berapa pun: prototipe analog f0 = 1681,974450955533
     * Hz, G = +3,999843853973347 dB, Q = 0,7071752369554196, diubah ke
     * digital dengan transformasi bilinear eksak (K = tan(pi f0/fs),
     * Vh = 10^(G/20), Vb = Vh^0,4996667741545416). Bukan pendekatan
     * RBJ. Pada 48 kHz hasilnya persis tabel BS.1770:
     * b = {1,53512485958697; -2,69169618940638; 1,19839281085285},
     * a = {1; -1,69065929318241; 0,73248077421585}.
     *
     * @return {b0, b1, b2, a1, a2}
     */
    static double[] koefPreFilter(int fs) {
        double f0 = 1681.974450955533, g = 3.999843853973347;
        double q = 0.7071752369554196;
        double k = Math.tan(Math.PI * f0 / fs);
        double vh = Math.pow(10, g / 20.0);
        double vb = Math.pow(vh, 0.4996667741545416);
        double a0 = 1 + k / q + k * k;
        return new double[]{
                (vh + vb * k / q + k * k) / a0,
                2 * (k * k - vh) / a0,
                (vh - vb * k / q + k * k) / a0,
                2 * (k * k - 1) / a0,
                (1 - k / q + k * k) / a0};
    }

    /**
     * Koefisien highpass RLB BS.1770: prototipe analog f0 =
     * 38,13547087602444 Hz, Q = 0,5003270373238773, bilinear eksak.
     * Pembilangnya persis {1, -2, 1} seperti tabel BS.1770; pada
     * 48 kHz a = {1; -1,99004745483398; 0,99007225036621}.
     *
     * @return {b0, b1, b2, a1, a2}
     */
    static double[] koefRlb(int fs) {
        double f0 = 38.13547087602444, q = 0.5003270373238773;
        double k = Math.tan(Math.PI * f0 / fs);
        double a0 = 1 + k / q + k * k;
        return new double[]{1, -2, 1,
                2 * (k * k - 1) / a0,
                (1 - k / q + k * k) / a0};
    }

    /** Keadaan biquad berpresisi double (RLB 38 Hz peka di float). */
    private static final class KeadaanBiquad {
        double x1, x2, y1, y2;
        double proses(double[] c, double x) {
            double y = c[0] * x + c[1] * x1 + c[2] * x2 - c[3] * y1 - c[4] * y2;
            x2 = x1; x1 = x; y2 = y1; y1 = y;
            return y;
        }
    }

    /** K-weighting kedua kanal: pre-filter lalu RLB, satu lintasan. */
    private static float[] saringK(float[] in, int frames, int fs) {
        double[] pre = koefPreFilter(fs), rlb = koefRlb(fs);
        KeadaanBiquad[] tahapPre = {new KeadaanBiquad(), new KeadaanBiquad()};
        KeadaanBiquad[] tahapRlb = {new KeadaanBiquad(), new KeadaanBiquad()};
        float[] out = new float[frames * 2];
        for (int i = 0; i < frames; i++) {
            for (int kanal = 0; kanal < 2; kanal++) {
                double y = tahapPre[kanal].proses(pre, in[i * 2 + kanal]);
                out[i * 2 + kanal] = (float) tahapRlb[kanal].proses(rlb, y);
            }
        }
        return out;
    }

    /** Loudness satu blok dari energi rata-ratanya (kedua kanal, G=1). */
    private static double loudnessDariEnergi(double energi) {
        return energi > 0 ? -0.691 + 10 * Math.log10(energi)
                : Double.NEGATIVE_INFINITY;
    }

    /**
     * Ukur berkas: {LUFS terintegrasi bergating, LRA LU, True Peak dBFS}.
     * Terintegrasi BS.1770: blok 400 ms tumpang-tindih 75% (lompat
     * 100 ms), gerbang mutlak -70 LUFS lalu gerbang relatif -10 LU.
     * LRA EBU Tech 3342: loudness jangka pendek 3 detik lompat 100 ms,
     * gerbang mutlak -70 LUFS dan relatif -20 LU, selisih persentil
     * 95 dan 10. Hening penuh = {-70, 0, -70}.
     */
    public static double[] ukurLoudness(float[] in, int fs) {
        int frames = in.length / 2;
        if (frames == 0 || fs <= 0) return new double[]{-70, 0, -70};
        float[] k = saringK(in, frames, fs);
        // Jumlah awalan energi per frame: energi blok mana pun O(1),
        // lagu panjang tidak membayar blok x tumpang-tindih.
        double[] awalan = new double[frames + 1];
        for (int i = 0; i < frames; i++) {
            double l = k[i * 2], r = k[i * 2 + 1];
            awalan[i + 1] = awalan[i] + l * l + r * r;
        }
        int blok = Math.max(1, (int) Math.round(fs * 0.400));
        int lompat = Math.max(1, (int) Math.round(fs * 0.100));
        double[] energiBlok;
        if (frames >= blok) {
            energiBlok = new double[(frames - blok) / lompat + 1];
            for (int b = 0; b < energiBlok.length; b++) {
                int mulai = b * lompat;
                energiBlok[b] = (awalan[mulai + blok] - awalan[mulai]) / blok;
            }
        } else {
            // Lebih pendek dari 400 ms: satu blok sepanjang sinyal.
            energiBlok = new double[]{awalan[frames] / frames};
        }
        double lufs = gatedLufs(energiBlok);
        double lra = hitungLra(awalan, frames, fs, lompat);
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

    /**
     * LUFS terintegrasi bergating BS.1770 dari energi blok 400 ms:
     * gerbang mutlak -70 LUFS, lalu gerbang relatif 10 LU di bawah
     * loudness hasil gerbang mutlak. Tanpa blok yang lolos = -70.
     */
    static double gatedLufs(double[] energiBlok) {
        double jumlah = 0; int n = 0;
        for (double e : energiBlok)
            if (loudnessDariEnergi(e) > -70) { jumlah += e; n++; }
        if (n == 0) return -70;
        double ambangRelatif = loudnessDariEnergi(jumlah / n) - 10;
        jumlah = 0; n = 0;
        for (double e : energiBlok) {
            double l = loudnessDariEnergi(e);
            if (l > -70 && l > ambangRelatif) { jumlah += e; n++; }
        }
        return n == 0 ? -70 : loudnessDariEnergi(jumlah / n);
    }

    static double gatedLufs(java.util.List<Double> energiBlok) {
        double[] e = new double[energiBlok.size()];
        for (int i = 0; i < e.length; i++) e[i] = energiBlok.get(i);
        return gatedLufs(e);
    }

    /**
     * LRA (EBU Tech 3342) dari jumlah awalan energi K: loudness
     * jangka pendek jendela 3 detik lompat 100 ms, disaring gerbang
     * mutlak -70 LUFS dan gerbang relatif -20 LU di bawah loudness
     * rata-rata energi yang lolos gerbang mutlak, lalu persentil 95
     * dikurangi persentil 10 dari sisanya. Sinyal &lt; 3 detik atau
     * kurang dari dua nilai lolos = 0.
     */
    private static double hitungLra(double[] awalan, int frames,
                                    int fs, int lompat) {
        int blok3 = fs * 3;
        if (frames < blok3) return 0;
        int jumlahBlok = (frames - blok3) / lompat + 1;
        double[] energi = new double[jumlahBlok];
        for (int b = 0; b < jumlahBlok; b++) {
            int mulai = b * lompat;
            energi[b] = (awalan[mulai + blok3] - awalan[mulai]) / blok3;
        }
        double jumlah = 0; int n = 0;
        for (double e : energi)
            if (loudnessDariEnergi(e) > -70) { jumlah += e; n++; }
        if (n < 2) return 0;
        double ambangRelatif = loudnessDariEnergi(jumlah / n) - 20;
        double[] lolos = new double[n];
        int m = 0;
        for (double e : energi) {
            double l = loudnessDariEnergi(e);
            if (l > -70 && l > ambangRelatif) lolos[m++] = l;
        }
        if (m < 2) return 0;
        java.util.Arrays.sort(lolos, 0, m);
        return Math.max(0, persentil(lolos, m, 0.95) - persentil(lolos, m, 0.10));
    }

    /** Persentil interpolasi lurus dari larik terurut [0, n). */
    private static double persentil(double[] terurut, int n, double p) {
        double posisi = p * (n - 1);
        int bawah = (int) Math.floor(posisi);
        int atas = Math.min(n - 1, bawah + 1);
        return terurut[bawah]
                + (terurut[atas] - terurut[bawah]) * (posisi - bawah);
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
