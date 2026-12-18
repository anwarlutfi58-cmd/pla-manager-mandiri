package com.pla.manajermandiri.mesin;

/**
 * Tabel tetap ATRAC3: kode Huffman spektrum, batas subband,
 * faktor skala, jendela IMDCT, dan jendela QMF 48 tap. Nilai
 * konstanta format ini ditulis sebagai tabel aplikasi sendiri;
 * tidak ada pustaka dekoder orang lain yang dipakai.
 */
final class MesinAtrac3Tabel {
    private MesinAtrac3Tabel() {}

    // Pasangan {simbol, panjang kode}; nilai mantissa = simbol-31.
    static final int[][][] HUFF = {
            {{31, 1}, {32, 3}, {33, 3}, {34, 4}, {35, 4},
                    {36, 5}, {37, 5}, {38, 5}, {39, 5}},
            {{31, 1}, {32, 3}, {30, 3}, {33, 3}, {29, 3}},
            {{31, 1}, {32, 3}, {30, 3}, {33, 4},
                    {29, 4}, {34, 4}, {28, 4}},
            {{31, 1}, {32, 3}, {30, 3}, {33, 4}, {29, 4},
                    {34, 5}, {28, 5}, {35, 5}, {27, 5}},
            {{31, 2}, {32, 3}, {30, 3}, {33, 4}, {29, 4},
                    {34, 4}, {28, 4}, {38, 4}, {24, 4}, {35, 5},
                    {27, 5}, {36, 6}, {26, 6}, {37, 6}, {25, 6}},
            {{31, 3}, {32, 4}, {30, 4}, {33, 4}, {29, 4},
                    {34, 4}, {28, 4}, {46, 4}, {16, 4}, {35, 5},
                    {27, 5}, {36, 5}, {26, 5}, {37, 5}, {25, 5},
                    {38, 6}, {24, 6}, {39, 6}, {23, 6}, {40, 6},
                    {22, 6}, {41, 6}, {21, 6}, {42, 7}, {20, 7},
                    {43, 7}, {19, 7}, {44, 7}, {18, 7}, {45, 7},
                    {17, 7}},
            {{31, 3}, {62, 4}, {0, 4}, {32, 5}, {30, 5},
                    {33, 5}, {29, 5}, {34, 5}, {28, 5}, {35, 5},
                    {27, 5}, {36, 5}, {26, 5}, {37, 6}, {25, 6},
                    {38, 6}, {24, 6}, {39, 6}, {23, 6}, {40, 6},
                    {22, 6}, {41, 6}, {21, 6}, {42, 6}, {20, 6},
                    {43, 6}, {19, 6}, {44, 6}, {18, 6}, {45, 7},
                    {17, 7}, {46, 7}, {16, 7}, {47, 7}, {15, 7},
                    {48, 7}, {14, 7}, {49, 7}, {13, 7}, {50, 7},
                    {12, 7}, {51, 7}, {11, 7}, {52, 8}, {10, 8},
                    {53, 8}, {9, 8}, {54, 8}, {8, 8}, {55, 8},
                    {7, 8}, {56, 8}, {6, 8}, {57, 8}, {5, 8},
                    {58, 8}, {4, 8}, {59, 8}, {3, 8}, {60, 8},
                    {2, 8}, {61, 8}, {1, 8}}};

    static final int[] PANJANG_CLC = {0, 4, 3, 3, 4, 4, 5, 6};
    static final int[] MANTISSA_CLC = {0, 1, -2, -1};
    static final int[] MANTISSA_VLC = {
            0, 0, 0, 1, 0, -1, 1, 0, -1,
            0, 1, 1, 1, -1, -1, 1, -1, -1};
    static final double[] BALIK_KUANTISASI = {
            0, 1 / 1.5, 1 / 2.5, 1 / 3.5,
            1 / 4.5, 1 / 7.5, 1 / 15.5, 1 / 31.5};
    static final int[] SUBBAND = {
            0, 8, 16, 24, 32, 40, 48, 56,
            64, 80, 96, 112, 128, 144, 160, 176,
            192, 224, 256, 288, 320, 352, 384, 416,
            448, 480, 512, 576, 640, 704, 768, 896, 1024};
    static final double[] KOEF_MATRIKS = {
            0, 2, 2, 2, 0, 0, 1, 1};

    static final double[] FAKTOR_SKALA = buatFaktorSkala();
    static final double[] JENDELA_IMDCT = buatJendelaImdct();
    static final double[] JENDELA_QMF = buatJendelaQmf();

    private static double[] buatFaktorSkala() {
        double[] t = new double[64];
        for (int i = 0; i < t.length; i++)
            t[i] = Math.pow(2.0, (i - 15) / 3.0);
        return t;
    }

    private static double[] buatJendelaImdct() {
        double[] w = new double[512];
        for (int i = 0, j = 255; i < 128; i++, j--) {
            double wi = Math.sin(((i + 0.5) / 256.0 - 0.5)
                    * Math.PI) + 1.0;
            double wj = Math.sin(((j + 0.5) / 256.0 - 0.5)
                    * Math.PI) + 1.0;
            double penyebut = 0.5 * (wi * wi + wj * wj);
            w[i] = w[511 - i] = wi / penyebut;
            w[j] = w[511 - j] = wj / penyebut;
        }
        return w;
    }

    private static double[] buatJendelaQmf() {
        double[] separuh = {
                -0.00001461907, -0.00009205479, -0.000056157569,
                0.00030117269, 0.0002422519, -0.00085293897,
                -0.0005205574, 0.0020340169, 0.00078333891,
                -0.0042153862, -0.00075614988, 0.0078402944,
                -0.000061169922, -0.01344162, 0.0024626821,
                0.021736089, -0.007801671, -0.034090221,
                0.01880949, 0.054326009, -0.043596379,
                -0.099384367, 0.13207909, 0.46424159};
        double[] w = new double[48];
        for (int i = 0; i < separuh.length; i++)
            w[i] = w[47 - i] = separuh[i] * 2.0;
        return w;
    }
}
