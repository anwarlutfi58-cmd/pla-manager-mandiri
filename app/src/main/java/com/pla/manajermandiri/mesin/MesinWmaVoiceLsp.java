package com.pla.manajermandiri.mesin;

/**
 * Dekuantisasi LSP WMA Voice tulisan sendiri:
 * independen dan residual untuk 10 dan 16 LSP,
 * interpolasi dua bingkai pertama superbingkai dari
 * LSP sebelumnya, penambahan rata-rata LSF, dan
 * stabilisasi batas/jarak/urutan LSF. Tabelnya fakta
 * format di MesinWmaVoiceTabel.
 */
final class MesinWmaVoiceLsp {
    private MesinWmaVoiceLsp() {}

    // ===== LSP =====

    private static void dekuant(double[] lsps, int lspsOff,
            int jumlah, int[] nilai, int nilaiOff,
            int[] ukuran, int ukuranOff, int tahap,
            byte[] tabel, double[] kali, int kaliOff,
            double[] dasar, int dasarOff) {
        for (int i = 0; i < jumlah; i++) lsps[lspsOff + i] = 0;
        int tabelOff = 0;
        for (int t = 0; t < tahap; t++) {
            int sumber = tabelOff
                    + nilai[nilaiOff + t] * jumlah;
            double b = dasar[dasarOff + t];
            double m = kali[kaliOff + t];
            for (int i = 0; i < jumlah; i++)
                lsps[lspsOff + i] += b
                        + m * (tabel[sumber + i] & 0xFF);
            tabelOff += ukuran[ukuranOff + t] * jumlah;
        }
    }

    private static void lsp10i(MesinWmaVoice.PembacaBit gb,
            double[] lsps) {
        int[] v = {gb.ambil(8), gb.ambil(6), gb.ambil(5),
                gb.ambil(5)};
        dekuant(lsps, 0, 10, v, 0,
                new int[]{256, 64, 32, 32}, 0, 4,
                MesinWmaVoiceTabel.DQ_LSP10I,
                new double[]{5.2187144800e-3, 1.4626986422e-3,
                        9.6179549166e-4, 1.1325736225e-3}, 0,
                new double[]{Math.PI * -2.15522e-1,
                        Math.PI * -6.1646e-2,
                        Math.PI * -3.3486e-2,
                        Math.PI * -5.7408e-2}, 0);
    }

    private static void lsp16i(MesinWmaVoice.PembacaBit gb,
            double[] lsps) {
        int[] v = {gb.ambil(8), gb.ambil(6), gb.ambil(7),
                gb.ambil(6), gb.ambil(7)};
        int[] ukuran = {256, 64, 128, 64, 128};
        double[] kali = {3.3439586280e-3, 6.9908173703e-4,
                3.3216608306e-3, 1.0334960326e-3,
                3.1899104283e-3};
        double[] dasar = {Math.PI * -1.27576e-1,
                Math.PI * -2.4292e-2, Math.PI * -1.28094e-1,
                Math.PI * -3.2128e-2, Math.PI * -1.29816e-1};
        dekuant(lsps, 0, 5, v, 0, ukuran, 0, 2,
                MesinWmaVoiceTabel.DQ_LSP16I1, kali, 0,
                dasar, 0);
        dekuant(lsps, 5, 5, v, 2, ukuran, 2, 2,
                MesinWmaVoiceTabel.DQ_LSP16I2, kali, 2,
                dasar, 2);
        dekuant(lsps, 10, 6, v, 4, ukuran, 4, 1,
                MesinWmaVoiceTabel.DQ_LSP16I3, kali, 4,
                dasar, 4);
    }

    /** LSP independen satu bingkai, belum ditambah rata-rata. */
    static void lspIndependen(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, double[] lsps) {
        if (s.lsps == 10) lsp10i(gb, lsps);
        else lsp16i(gb, lsps);
    }

    /**
     * LSP residual satu superbingkai: bingkai ketiga
     * independen, dua bingkai pertama interpolasi dari
     * LSP superbingkai lalu dikurangi residu terkode.
     * Hasil ketiga bingkai sudah ditambah rata-rata LSF
     * dan distabilkan.
     */
    static void lspResidual(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, double[][] lsps,
            double[] rata, int rataOff) {
        int n = s.lsps;
        double[] lama = new double[n];
        for (int i = 0; i < n; i++)
            lama[i] = s.prevLsps[i] - rata[rataOff + i];
        double[] a1 = new double[2 * n];
        double[] a2 = new double[2 * n];
        if (n == 10) {
            lsp10i(gb, lsps[2]);
            int interpol = gb.ambil(5);
            int[] v = {gb.ambil(7), gb.ambil(6),
                    gb.ambil(6)};
            float[] tab = s.lspQMode
                    ? MesinWmaVoiceTabel.INTER_LSP10_B
                    : MesinWmaVoiceTabel.INTER_LSP10_A;
            for (int i = 0; i < n; i++) {
                double delta = lama[i] - lsps[2][i];
                a1[i] = tab[interpol * 20 + i] * delta
                        + lsps[2][i];
                a1[n + i] = tab[interpol * 20 + 10 + i]
                        * delta + lsps[2][i];
            }
            dekuant(a2, 0, 20, v, 0,
                    new int[]{128, 64, 64}, 0, 3,
                    MesinWmaVoiceTabel.DQ_LSP10R,
                    new double[]{2.5807601174e-3,
                            1.2354460219e-3,
                            1.1763821673e-3}, 0,
                    new double[]{Math.PI * -1.07448e-1,
                            Math.PI * -5.2706e-2,
                            Math.PI * -5.1634e-2}, 0);
        } else {
            lsp16i(gb, lsps[2]);
            int interpol = gb.ambil(5);
            int[] v = {gb.ambil(7), gb.ambil(7),
                    gb.ambil(7)};
            float[] tab = s.lspQMode
                    ? MesinWmaVoiceTabel.INTER_LSP16_B
                    : MesinWmaVoiceTabel.INTER_LSP16_A;
            for (int i = 0; i < n; i++) {
                double delta = lama[i] - lsps[2][i];
                a1[i] = tab[interpol * 32 + i] * delta
                        + lsps[2][i];
                a1[n + i] = tab[interpol * 32 + 16 + i]
                        * delta + lsps[2][i];
            }
            double[] kali = {1.2232979501e-3,
                    1.4062241527e-3, 1.6114744851e-3};
            double[] dasar = {Math.PI * -5.5830e-2,
                    Math.PI * -5.2908e-2,
                    Math.PI * -5.4776e-2};
            int[] ukuran = {128, 128, 128};
            dekuant(a2, 0, 10, v, 0, ukuran, 0, 1,
                    MesinWmaVoiceTabel.DQ_LSP16R1, kali, 0,
                    dasar, 0);
            dekuant(a2, 10, 10, v, 1, ukuran, 1, 1,
                    MesinWmaVoiceTabel.DQ_LSP16R2, kali, 1,
                    dasar, 1);
            dekuant(a2, 20, 12, v, 2, ukuran, 2, 1,
                    MesinWmaVoiceTabel.DQ_LSP16R3, kali, 2,
                    dasar, 2);
        }
        for (int i = 0; i < n; i++) {
            lsps[0][i] = rata[rataOff + i]
                    + (a1[i] - a2[i * 2]);
            lsps[1][i] = rata[rataOff + i]
                    + (a1[n + i] - a2[i * 2 + 1]);
            lsps[2][i] += rata[rataOff + i];
        }
        for (int f = 0; f < 3; f++) stabilkan(lsps[f], n);
    }

    /** Batas, jarak minimum, dan urutan LSF. */
    static void stabilkan(double[] lsps, int jumlah) {
        lsps[0] = Math.max(lsps[0], 0.0015 * Math.PI);
        for (int i = 1; i < jumlah; i++)
            lsps[i] = Math.max(lsps[i],
                    lsps[i - 1] + 0.0125 * Math.PI);
        lsps[jumlah - 1] = Math.min(lsps[jumlah - 1],
                0.9985 * Math.PI);
        for (int i = 1; i < jumlah; i++) {
            double tmp = lsps[i];
            int j = i - 1;
            while (j >= 0 && lsps[j] > tmp) {
                lsps[j + 1] = lsps[j];
                j--;
            }
            lsps[j + 1] = tmp;
        }
    }

}
