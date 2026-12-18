package com.pla.manajermandiri.mesin;

/**
 * Kode Huffman sampel subband DTS untuk SEL di bawah
 * maksimum, hasil probe dekoder ffmpeg: pohon kode
 * dijelajahi bit demi bit, daun dikenali dari gelombang
 * yang sama persis dengan templat kode blok/polos untuk
 * q yang sama. Simbol adalah level bertanda q; langkah
 * kuantisasi sama dengan kode blok/polos ABITS yang sama.
 * ABITS7 hanya punya SEL maksimum (kode blok). Bila ada
 * SEL di bawah maksimum, dekoder membaca 2 bit tambahan
 * per pasangan kanal/ABITS sesudah bagian SEL (terbukti
 * probe; nilai nol dipakai). Tabel diindeks [abits][sel]
 * lalu q+qm; tiap entri dikemas kode<<5|panjang.
 */
final class MesinDtsHuffman {
    private MesinDtsHuffman() {}

    private static final int[][] T1 = {
        {98,1,66},
    };
    private static final int[][] T2 = {
        {484,195,1,66,452},
        {227,34,66,2,195},
        {227,163,1,131,195},
    };
    private static final int[][] T3 = {
        {965,452,163,1,195,131,997},
        {645,356,2,98,34,131,677},
        {4,68,34,98,66,100,36},
    };
    private static final int[][] T4 = {
        {1542,805,292,163,1,227,420,260,1574},
        {773,837,67,227,66,2,99,869,805},
        {902,485,67,227,66,2,195,196,934},
    };
    private static final int[][] T5 = {
        {3591,1478,1830,933,388,484,1,131,420,324,709,1510,
         3623},
        {1798,517,933,228,484,163,2,195,67,292,196,549,
         1830},
        {133,837,100,452,3,99,163,131,67,484,388,869,
         165},
    };
    private static final int[][] T6 = {
        {10892,5483,1385,359,101,324,35,195,34,227,131,356,
         4,134,648,2698,10924},
        {3976,2023,806,421,901,260,484,163,2,195,67,292,
         933,453,966,774,4008},
        {1415,742,165,901,100,324,484,99,195,131,3,356,
         132,933,325,133,1447},
        {8201,8265,4168,2119,1094,581,324,195,1,227,356,613,
         1126,2151,4200,8297,8233},
        {7432,7880,3751,1670,1894,869,997,131,1,163,388,901,
         1926,1702,3911,7912,7464},
        {136,103,966,37,36,452,35,131,195,163,67,484,
         196,453,998,6,168},
        {3080,4040,1575,806,421,132,3,195,66,227,35,164,
         453,966,1991,4072,3112},
    };
    private static final int[][] T8 = {
        {176141,176205,88140,44107,22090,11209,5544,2695,902,1926,485,997,
         260,356,420,3,67,35,452,388,292,196,645,1958,
         934,2727,5576,11241,22122,44139,88172,176237},
        {24970,12521,3496,1287,1767,3271,678,1574,5,357,581,837,
         36,228,324,452,35,484,356,260,132,869,613,389,
         37,1606,838,3303,3079,1319,6216,3464},
        {6537,3304,167,3591,102,838,1830,2022,325,581,773,933,
         36,100,228,324,420,356,260,132,68,965,805,613,
         357,5,1990,870,774,3623,1607,135},
        {483086,483150,241613,120716,60299,30090,14985,4744,647,2407,358,1894,
         613,100,484,163,34,195,3,260,901,133,1158,3719,
         679,4776,15017,30122,60331,120748,241645,483182},
        {14601,15561,3208,7240,7336,1543,1639,3687,3911,838,1862,69,
         837,997,228,35,66,67,388,4,869,101,1894,870,
         3943,3847,3591,1575,7752,7272,3240,15593},
        {58507,29290,14793,7336,1415,262,742,1990,165,645,933,4,
         100,196,260,356,420,388,292,228,132,36,965,677,
         325,2022,1798,294,1447,7368,14825,14601},
        {20618,2121,10249,10345,1992,6088,551,2599,294,1318,165,677,
         4,260,452,67,195,99,484,292,36,709,197,1478,
         454,3015,967,6120,2024,1032,10281,2153},
    };

    /** q terbesar (magnitudo positif) per ABITS Huffman. */
    static int qMaksHuff(int abits) {
        switch (abits) {
            case 1: return 1;
            case 2: return 2;
            case 3: return 3;
            case 4: return 4;
            case 5: return 6;
            case 6: return 8;
            case 8: return 15;
            default: return 0;
        }
    }

    /** Jumlah SEL Huffman (di bawah maksimum) per ABITS. */
    static int jumlahSel(int abits) {
        switch (abits) {
            case 1: return 1;
            case 2: case 3: case 4: case 5: return 3;
            case 6: case 8: return 7;
            default: return 0;
        }
    }

    /** Kode Huffman dikemas kode<<5|panjang untuk q. */
    static int kode(int abits, int sel, int q) {
        int[][] t;
        switch (abits) {
            case 1: t = T1; break;
            case 2: t = T2; break;
            case 3: t = T3; break;
            case 4: t = T4; break;
            case 5: t = T5; break;
            case 6: t = T6; break;
            case 8: t = T8; break;
            default: return -1;
        }
        int idx = abits == 8 ? q + 16 : q + qMaksHuff(abits);
        return t[sel][idx];
    }
}
