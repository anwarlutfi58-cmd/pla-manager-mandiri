package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/**
 * Encoder MP3 ditulis sendiri dari nol: MPEG-1 Audio Layer III.
 *
 * Rantai kerjanya: filterbank polyphase 32 subband dengan prototipe
 * rancangan sendiri (sinc berwindow Kaiser, parameternya disetel lewat
 * simulasi supaya cocok dengan sintesis dekoder baku), MDCT 36 titik
 * long block per subband, kompensasi invers alias-reduction dan
 * inversi frekuensi subband ganjil, kuantisasi non-linear pangkat 3/4
 * dengan global gain dan scalefactor per band, lalu pengkodean Huffman
 * big values (tiga region, pilihan tabel per region) dan count1.
 * Tanpa pustaka orang lain; yang baku dari spesifikasi MPEG hanyalah
 * konstanta tabel Huffman, batas band scalefactor, dan koefisien
 * alias-reduction, karena dekoder mana pun membaca angka itu.
 *
 * Batas jujur: long block saja (tanpa short block untuk transien),
 * stereo biasa (tanpa joint stereo), tanpa bit reservoir, dan tanpa
 * model psikoakustik penuh; scalefactor dipilih dari energi band dan
 * global gain dicari sampai bit Huffman muat di anggaran frame.
 * Kualitasnya MP3 sungguhan pada bitrate pilihan editor, tetapi
 * encoder profesional dengan psikoakustik penuh tetap lebih baik
 * pada materi sulit, terutama transien tajam di bitrate rendah.
 */
public final class MesinMp3 {
    private MesinMp3() {}

    // ------------------------------------------------------------------
    // Prototipe filterbank rancangan sendiri: sinc berwindow Kaiser.
    // Beta dan fc disetel (simulasi analisis -> sintesis baku) supaya
    // rekonstruksi nada dan noise paling bersih; gain keseluruhan 1.
    // ------------------------------------------------------------------
    static final double[] H = buatPrototipe();
    static double[] buatPrototipe() {
        int n = 512;
        double beta = 11.0, fc = 1.15 / 128.0;
        double[] h = new double[n];
        for (int i = 0; i < n; i++) {
            double m = i - (n - 1) / 2.0;
            double sinc = m == 0 ? 2 * fc : Math.sin(2 * Math.PI * fc * m) / (Math.PI * m);
            double t = 2.0 * i / (n - 1) - 1;
            double w = i0(beta * Math.sqrt(Math.max(0, 1 - t * t))) / i0(beta);
            h[i] = 2 * sinc * w;
        }
        return h;
    }
    static double i0(double x) {
        double s = 1, t = 1;
        for (int k = 1; k < 40; k++) { t *= (x / 2) * (x / 2) / (k * k); s += t; }
        return s;
    }

    // Matriks modulasi analisis: cos((2k+1)(i-16)pi/64).
    static final double[][] MATRIKS = new double[32][64];
    // Jendela dan kernel MDCT long block.
    static final double[] JENDELA = new double[36];
    static final double[][] KERNEL = new double[36][18];
    static {
        for (int k = 0; k < 32; k++)
            for (int i = 0; i < 64; i++)
                MATRIKS[k][i] = Math.cos((2 * k + 1) * (i - 16) * Math.PI / 64);
        for (int n = 0; n < 36; n++) {
            JENDELA[n] = Math.sin(Math.PI / 36 * (n + 0.5));
            for (int k = 0; k < 18; k++)
                KERNEL[n][k] = Math.cos(Math.PI / 18 * (n + 9.5) * (k + 0.5));
        }
    }

    /** Analisis polyphase: 32 sampel masuk, 32 sampel subband keluar. */
    static final class Analisis {
        final double[] buf = new double[512]; // buf[0] terbaru
        double[] blok(double[] x32) {
            System.arraycopy(buf, 0, buf, 32, 480);
            for (int i = 0; i < 32; i++) buf[i] = x32[31 - i];
            double[] y = new double[64];
            for (int i = 0; i < 64; i++) {
                double tot = 0;
                for (int j = 0; j < 8; j++)
                    tot += ((j % 2 == 0) ? 1 : -1) * H[64 * j + i] * buf[64 * j + i];
                y[i] = tot;
            }
            double[] s = new double[32];
            for (int k = 0; k < 32; k++) {
                double tot = 0;
                for (int i = 0; i < 64; i++) tot += MATRIKS[k][i] * y[i];
                s[k] = tot;
            }
            return s;
        }
    }

    static final class PenulisBit {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int acc = 0, n = 0;
        long totalBit = 0;
        void tulis(int nilai, int bit) {
            for (int i = bit - 1; i >= 0; i--) {
                acc = (acc << 1) | ((nilai >> i) & 1);
                totalBit++;
                if (++n == 8) { out.write(acc); acc = 0; n = 0; }
            }
        }
        byte[] selesai(int totalByte) {
            while (out.size() < totalByte) {
                if (n > 0) { out.write(acc << (8 - n)); acc = 0; n = 0; }
                else out.write(0);
            }
            byte[] b = out.toByteArray();
            byte[] hasil = new byte[totalByte];
            System.arraycopy(b, 0, hasil, 0, totalByte);
            return hasil;
        }
    }

    // ------------------------------------------------------------------
    // Konstanta baku MPEG-1 Layer III.
    // ------------------------------------------------------------------
    // Batas band scalefactor long block, urutan indeks fs 44100/48000/32000.
    static final int[][] BATAS_BAND = {
        {0, 4, 8, 12, 16, 20, 24, 30, 36, 44, 52, 62, 74, 90, 110, 134, 162, 196, 238, 288, 342, 418, 576},
        {0, 4, 8, 12, 16, 20, 24, 30, 36, 42, 50, 60, 72, 88, 106, 128, 156, 190, 230, 276, 330, 384, 576},
        {0, 4, 8, 12, 16, 20, 24, 30, 36, 44, 54, 66, 82, 102, 126, 156, 194, 240, 296, 364, 448, 550, 576},
    };
    // Koefisien alias-reduction dekoder; enkoder memakai inversnya.
    static final double[] ALIAS_C = {-0.6, -0.535, -0.33, -0.185, -0.095, -0.041, -0.0142, -0.0037};
    // scalefac_compress 13: slen1 = slen2 = 3 bit, 21 scalefactor = 63 bit.
    static final int KOMPRES_SF = 13;
    static final int BIT_SF = 63;
    // is^(4/3) untuk semua is yang bisa ditulis linbits.
    static final double[] PANGKAT43 = new double[8208];
    static {
        for (int i = 0; i < PANGKAT43.length; i++) PANGKAT43[i] = Math.pow(i, 4.0 / 3);
    }

    // Tabel Huffman 1 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF1 = {
        33,35,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        34,3,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
    };
    // Tabel Huffman 3 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF3 = {
        98,66,38,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        35,34,37,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        101,69,6,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
    };
    // Tabel Huffman 6 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF6 = {
        227,99,165,39,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        195,66,100,69,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        164,132,133,38,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        102,101,70,7,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
    };
    // Tabel Huffman 9 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF9 = {
        227,163,293,454,488,233,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        195,131,164,165,198,232,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        228,196,261,262,263,168,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        486,197,294,327,167,40,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        359,230,295,199,136,41,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        456,135,200,72,201,9,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
    };
    // Tabel Huffman 12 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF12 = {
        292,195,517,1063,1320,1257,1225,841,-1,-1,-1,-1,-1,-1,-1,-1,
        227,163,196,293,743,519,840,360,-1,-1,-1,-1,-1,-1,-1,-1,
        549,228,357,454,679,968,327,232,-1,-1,-1,-1,-1,-1,-1,-1,
        550,325,486,390,583,904,456,168,-1,-1,-1,-1,-1,-1,-1,-1,
        1031,422,711,615,584,520,296,169,-1,-1,-1,-1,-1,-1,-1,-1,
        1288,551,1000,936,552,425,136,73,-1,-1,-1,-1,-1,-1,-1,-1,
        872,391,359,488,328,233,137,42,-1,-1,-1,-1,-1,-1,-1,-1,
        873,392,264,393,201,105,41,10,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
        -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,
    };
    // Tabel Huffman 15 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF15 = {
        227,388,581,1703,1511,2440,3977,3465,2857,3946,3466,3819,3435,2603,3916,2029,
        420,163,517,870,1479,1159,1960,1640,1352,2249,1673,2666,2090,1322,1899,1163,
        613,549,485,774,1319,1095,1896,1544,1288,2057,1609,2506,1994,2571,1803,1067,
        934,902,806,1383,1255,2024,1768,2985,2441,1897,2986,2314,1738,2411,1611,939,
        1671,710,1351,1287,2152,1832,3049,2537,2313,1833,2858,2218,1578,2123,1483,875,
        2472,1191,1127,2120,1864,1672,2921,2377,1993,1545,2538,2026,2891,1995,1291,1228,
        4009,1031,1928,1800,1608,2953,2505,2089,1769,2794,2282,1642,2347,1643,2252,972,
        3497,1704,1576,3017,2825,2409,2121,3914,2922,2346,1802,1354,2059,1419,683,812,
        2889,1384,1320,2473,2345,2025,1801,2954,2474,2122,1514,2155,1547,1708,1164,652,
        2281,1096,2153,1929,1865,1577,2826,2442,2154,3403,2283,1739,1227,1260,748,492,
        3498,1705,1641,1513,2890,2634,1866,1834,1546,2315,1835,1323,747,876,1997,300,
        2762,1353,1289,1193,2250,2058,1674,1386,2251,1771,1355,811,940,588,364,365,
        3787,2186,969,1770,1610,1482,2379,2091,1579,1259,779,523,716,428,461,237,
        2923,1418,1258,1226,1098,2027,1675,1451,1003,1676,908,620,460,268,301,109,
        3948,1931,1867,1707,1515,1387,1035,715,1196,780,556,396,493,333,76,45,
        2284,1195,1099,971,907,651,555,844,684,524,332,204,269,205,77,13,
    };
    // Tabel Huffman 16 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF16 = {
        33,164,454,1416,2377,2025,3530,2986,5515,4779,4427,7756,7212,6252,12045,553,
        99,132,390,647,1128,1993,1705,1513,2666,2410,2186,3819,6444,3435,6636,296,
        486,422,743,1224,2153,1865,3306,2890,5163,2314,4075,3755,3531,6700,6604,521,
        1448,679,1256,2217,2057,3658,3178,2794,5067,4491,8076,6796,6380,12397,11693,842,
        2409,1160,2185,2089,3690,3242,5739,5259,4971,8460,7884,7244,12653,12237,11597,297,
        2121,968,1897,1801,3274,5931,5547,8492,4555,8108,7436,12813,12429,12109,14254,522,
        3562,1737,1673,3210,5899,5707,5131,4267,8236,7820,7308,6956,12333,11725,22894,330,
        3146,1545,2922,2826,5291,5035,4747,8364,7948,13037,12717,11917,12173,28463,28303,266,
        2730,2698,2602,5099,5003,4587,8332,7980,13677,12845,12557,12269,23278,22830,22670,234,
        4939,2442,2346,4523,4203,8204,7852,13645,13005,12621,12301,23534,11501,22734,11277,363,
        4459,4139,2154,4011,7916,7468,7340,7020,12589,23790,23598,23054,28335,28239,14062,138,
        7788,3851,3787,3691,7276,7148,12685,23886,23758,23566,23086,22798,22606,7149,13966,203,
        6476,7180,7116,6988,6924,12461,12365,12205,11661,28431,14190,22638,14094,13998,55312,139,
        23918,6764,6732,6668,11853,12141,23502,23150,22862,55536,28271,28079,28047,110705,27695,75,
        12077,11821,3275,5996,23246,23118,11469,22766,22702,27727,55504,27887,110673,27855,13902,11,
        393,328,232,361,329,554,362,298,427,395,331,235,171,107,43,104,
    };
    // Tabel Huffman 24 (konstanta baku MPEG Table B.7), indeks x*16+y, nilai (kode<<5)|panjang
    static final int[] HUFF24 = {
        484,420,1478,2567,4680,8393,7945,13898,13642,21419,20907,20779,19883,16555,33036,2825,
        452,388,677,1222,2279,4168,3912,6921,6697,6345,10474,11050,10218,9514,8938,1352,
        1510,709,1318,2375,2183,4104,3848,7081,6633,6217,5833,10890,10090,9450,17323,583,
        2599,1254,2407,2247,4296,4008,3720,7049,6537,6089,5705,10410,9962,9386,8682,519,
        4712,2311,2215,4328,4072,3784,3592,6729,6409,6025,11274,10346,9802,9130,17291,455,
        8425,2119,4136,4040,3816,3656,6857,6473,6153,5769,10922,10154,9642,9002,8394,391,
        7977,3944,3880,3752,3624,6889,6601,6249,5929,11114,10570,9866,9322,8714,16651,327,
        13930,3688,3560,3496,6761,6505,6281,5993,11306,10634,10026,9546,9066,17003,12203,552,
        13674,6793,6665,6569,6441,6185,5961,5673,5417,10250,9706,9162,8586,16459,12075,520,
        10730,6377,6313,6121,6057,5801,5577,10666,10282,9770,9258,8810,16683,12139,11883,360,
        21387,5897,5865,5737,5609,11018,10602,10058,9738,9290,8874,16971,12267,11947,11723,328,
        20875,11082,5481,5385,5257,10186,9898,9578,9194,8842,8426,16427,12011,11787,11595,200,
        20747,10314,10122,9994,9834,9674,9354,9098,8618,8362,16395,12043,11851,11659,11499,136,
        19851,9610,9482,9418,9226,9034,8746,8522,16491,12171,11979,11819,11691,11563,11435,72,
        33068,8970,8906,8778,8554,8458,8298,12235,12107,11915,11755,11627,11531,11467,11403,8,
        1384,647,615,551,487,423,359,295,231,199,135,232,168,104,40,100,
    };

    // Count1 tabel A, indeks pola v*8+w*4+x*2+y, nilai (kode<<5)|panjang.
    // Tabel B adalah komplemen 4 bit dari pola, selalu 4 bit.
    static final int[] COUNT1_A = {
        (1 << 5) | 1, (5 << 5) | 4, (4 << 5) | 4, (5 << 5) | 5,
        (6 << 5) | 4, (5 << 5) | 6, (4 << 5) | 5, (4 << 5) | 6,
        (7 << 5) | 4, (3 << 5) | 5, (6 << 5) | 5, (0 << 5) | 6,
        (7 << 5) | 5, (2 << 5) | 6, (3 << 5) | 6, (1 << 5) | 6,
    };

    static int indeksBitrate(int kbps) {
        int[] tabel = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        for (int i = 1; i < tabel.length; i++) if (tabel[i] == kbps) return i;
        throw new IllegalArgumentException("Bitrate MP3 tidak dikenal: " + kbps);
    }
    static int indeksFs(int fs) {
        if (fs == 44100) return 0;
        if (fs == 48000) return 1;
        if (fs == 32000) return 2;
        throw new IllegalArgumentException("Sample rate MP3 harus 32000, 44100, atau 48000");
    }
    static int linbitsTabel(int tabel) {
        int[] lin16 = {1, 2, 3, 4, 6, 8, 10, 13};
        int[] lin24 = {4, 5, 6, 7, 8, 9, 11, 13};
        if (tabel >= 16 && tabel <= 23) return lin16[tabel - 16];
        if (tabel >= 24 && tabel <= 31) return lin24[tabel - 24];
        return 0;
    }
    static int[] tabelHuffman(int tabel) {
        switch (tabel) {
            case 1: return HUFF1;
            case 3: return HUFF3;
            case 6: return HUFF6;
            case 9: return HUFF9;
            case 12: return HUFF12;
            case 15: return HUFF15;
            case 16: case 17: case 18: case 19:
            case 20: case 21: case 22: case 23: return HUFF16;
            default: return HUFF24; // 24..31
        }
    }

    // ------------------------------------------------------------------
    // Kuantisasi satu granule satu kanal.
    // ------------------------------------------------------------------
    static final class HasilGranul {
        int[] is;                 // 576 nilai terkuantisasi bertanda
        int[] sf = new int[21];   // scalefactor band 0..20
        int globalGain;
        int bigValues;
        int count1Quad;
        int[] tabel = {1, 1, 1};  // table_select tiga region
        int count1Select;
        int bitHuffman;
        int part23() { return BIT_SF + bitHuffman; }
    }

    /** Rencana Huffman untuk nilai is tertentu: isi hasil, kembalikan bit. */
    static int rencanaHuffman(int[] is, int[] batas, HasilGranul hasil) {
        int terakhir = -1;
        for (int i = 575; i >= 0; i--) if (is[i] != 0) { terakhir = i; break; }
        if (terakhir < 0) {
            hasil.bigValues = 0;
            hasil.count1Quad = 0;
            hasil.tabel = new int[]{1, 1, 1};
            hasil.count1Select = 0;
            hasil.bitHuffman = 0;
            return 0;
        }
        int b0 = Math.min(288, (terakhir + 2) / 2);
        int batasRegion0 = batas[8] / 2;   // pasangan big values region 0
        int batasRegion1 = batas[16] / 2;  // pasangan sampai akhir region 1
        int bitTerbaik = Integer.MAX_VALUE;
        int bigTerbaik = b0, quadTerbaik = 0, selTerbaik = 0;
        int[] tabelTerbaik = {1, 1, 1};
        for (int big = b0; big >= Math.max(0, b0 - 32); big--) {
            // Garis sesudah big values harus -1/0/1 untuk count1.
            boolean sah = true;
            for (int i = 2 * big; i <= terakhir; i++)
                if (Math.abs(is[i]) > 1) { sah = false; break; }
            if (!sah) break;
            int quad = terakhir + 1 > 2 * big ? (terakhir + 1 - 2 * big + 3) / 4 : 0;
            if (2 * big + 4 * quad > 576) continue;
            int[] tabel = new int[3];
            int bit = 0;
            for (int region = 0; region < 3; region++) {
                int p0 = region == 0 ? 0 : region == 1 ? batasRegion0 : batasRegion1;
                int p1 = region == 0 ? batasRegion0 : region == 1 ? batasRegion1 : 288;
                p0 = Math.min(p0, big);
                p1 = Math.min(p1, big);
                if (p1 <= p0) { tabel[region] = 1; continue; }
                int maks = 0;
                for (int p = p0; p < p1; p++)
                    maks = Math.max(maks, Math.max(Math.abs(is[2 * p]), Math.abs(is[2 * p + 1])));
                if (maks == 0) { tabel[region] = 0; continue; } // tabel 0: tanpa bit
                // Calon tabel: kecil, 15, keluarga 16, keluarga 24.
                int[][] calon = {
                    {1, 1}, {3, 2}, {6, 3}, {9, 5}, {12, 7}, {15, 15},
                };
                int bitRegionTerbaik = Integer.MAX_VALUE, tabelRegionTerbaik = 15;
                for (int[] c : calon) {
                    if (maks > c[1]) continue;
                    int b = bitRegion(is, p0, p1, c[0]);
                    if (b < bitRegionTerbaik) { bitRegionTerbaik = b; tabelRegionTerbaik = c[0]; }
                }
                for (int keluarga = 0; keluarga < 2; keluarga++) {
                    int dasar = keluarga == 0 ? 16 : 24;
                    for (int t = dasar; t < dasar + 8; t++) {
                        int lin = linbitsTabel(t);
                        if (maks > 15 + (1 << lin) - 1) continue;
                        int b = bitRegion(is, p0, p1, t);
                        if (b < bitRegionTerbaik) { bitRegionTerbaik = b; tabelRegionTerbaik = t; }
                        break; // linbits terkecil yang cukup untuk keluarga ini
                    }
                }
                tabel[region] = tabelRegionTerbaik;
                bit += bitRegionTerbaik;
            }
            // Count1: pilih tabel A atau B yang lebih hemat.
            int bitA = 0, bitB = 0;
            for (int q = 0; q < quad; q++) {
                int pola = 0, tanda = 0;
                for (int j = 0; j < 4; j++) {
                    int idx = 2 * big + 4 * q + j;
                    int v = idx < 576 ? is[idx] : 0;
                    pola = (pola << 1) | (v != 0 ? 1 : 0);
                    if (v != 0) tanda++;
                }
                bitA += (COUNT1_A[pola] & 31) + tanda;
                bitB += 4 + tanda;
            }
            int sel = bitB < bitA ? 1 : 0;
            bit += Math.min(bitA, bitB);
            if (bit < bitTerbaik) {
                bitTerbaik = bit;
                bigTerbaik = big;
                quadTerbaik = quad;
                selTerbaik = sel;
                tabelTerbaik = tabel;
            }
        }
        hasil.bigValues = bigTerbaik;
        hasil.count1Quad = quadTerbaik;
        hasil.tabel = tabelTerbaik;
        hasil.count1Select = selTerbaik;
        hasil.bitHuffman = bitTerbaik;
        return bitTerbaik;
    }

    static int bitRegion(int[] is, int p0, int p1, int tabel) {
        int[] huff = tabelHuffman(tabel);
        int lin = linbitsTabel(tabel);
        int bit = 0;
        for (int p = p0; p < p1; p++) {
            int x = Math.abs(is[2 * p]), y = Math.abs(is[2 * p + 1]);
            bit += huff[Math.min(x, 15) * 16 + Math.min(y, 15)] & 31;
            if (x >= 15 && lin > 0) bit += lin;
            if (x != 0) bit++;
            if (y >= 15 && lin > 0) bit += lin;
            if (y != 0) bit++;
        }
        return bit;
    }

    /**
     * Kuantisasi garis MDCT X menjadi is dengan global gain dicari
     * (pencarian biner) supaya bit Huffman muat di anggaran.
     * Dekoder membalik: xr = tanda*|is|^(4/3) * 2^((gg-210)/4) * 2^(-sf/2),
     * jadi is = bulat((|X| * 2^(-(gg-210)/4) * 2^(sf/2))^(3/4)).
     */
    static HasilGranul kuantisasi(double[] X, int[] batas, int anggaranBit) {
        HasilGranul hasil = new HasilGranul();
        double[] maksBand = new double[22];
        double maks = 0;
        for (int band = 0; band < 22; band++)
            for (int i = batas[band]; i < batas[band + 1]; i++) {
                maksBand[band] = Math.max(maksBand[band], Math.abs(X[i]));
                maks = Math.max(maks, Math.abs(X[i]));
            }
        if (maks == 0) {
            hasil.is = new int[576];
            hasil.globalGain = 210;
            rencanaHuffman(hasil.is, batas, hasil);
            return hasil;
        }
        // Scalefactor per band: band lebih pelan dari band terkeras
        // mendapat langkah lebih halus supaya SNR relatifnya terjaga,
        // tetapi band di bawah lantai mutlak tidak diperkuat.
        for (int band = 0; band < 21; band++) {
            if (maksBand[band] < 0.002) { hasil.sf[band] = 0; continue; }
            double rasio = maksBand[band] / maks;
            int sf = (int) Math.round(-0.5 * (Math.log(rasio) / Math.log(2)));
            hasil.sf[band] = Math.max(0, Math.min(6, sf));
        }
        int[] bandGaris = new int[576];
        for (int band = 0; band < 22; band++)
            for (int i = batas[band]; i < batas[band + 1]; i++)
                bandGaris[i] = Math.min(band, 20); // band 21 memakai sf band 20
        int anggaranHuffman = Math.max(0, anggaranBit - BIT_SF);
        // Batas bawah global gain: nilai is terbesar ditargetkan tidak
        // melebihi kisaran yang masuk akal untuk anggaran ini. Tanpa
        // batas ini pencarian bit bisa turun terlalu halus sampai is
        // jenuh di batas linbits dan amplitudo hasil dekode runtuh.
        int bandMaks = 0;
        for (int band = 0; band < 22; band++)
            if (maksBand[band] == maks) { bandMaks = Math.min(band, 20); break; }
        double targetIs = Math.max(128, Math.min(1024, anggaranBit / 2.0));
        double ggMinHitung = 210 + 4 * (Math.log(maks) / Math.log(2)
                + hasil.sf[bandMaks] / 2.0 - (4.0 / 3) * Math.log(targetIs) / Math.log(2));
        int ggMin = Math.max(0, Math.min(255, (int) Math.ceil(ggMinHitung)));
        // Pencarian biner global gain terkecil yang muat, mulai ggMin.
        int lo = ggMin, hi = 255;
        HasilGranul terbaik = null;
        while (lo <= hi) {
            int gg = (lo + hi) / 2;
            HasilGranul coba = cobaGain(X, bandGaris, batas, hasil.sf, gg);
            if (coba.bitHuffman <= anggaranHuffman) {
                terbaik = coba;
                hi = gg - 1;
            } else {
                lo = gg + 1;
            }
        }
        if (terbaik == null) terbaik = cobaGain(X, bandGaris, batas, hasil.sf, 255);
        for (int i = 0; i < 24 && terbaik.bitHuffman > anggaranHuffman && terbaik.globalGain < 255; i++)
            terbaik = cobaGain(X, bandGaris, batas, hasil.sf, terbaik.globalGain + 1);
        return terbaik;
    }

    static HasilGranul cobaGain(double[] X, int[] bandGaris, int[] batas, int[] sf, int gg) {
        HasilGranul hasil = new HasilGranul();
        hasil.sf = sf;
        hasil.globalGain = gg;
        hasil.is = new int[576];
        double dasar = Math.pow(2, -(gg - 210) / 4.0);
        double[] penguat = new double[21];
        for (int band = 0; band < 21; band++) penguat[band] = dasar * Math.pow(2, sf[band] / 2.0);
        for (int i = 0; i < 576; i++) {
            double a = Math.abs(X[i]);
            if (a == 0) continue;
            double q = Math.pow(a * penguat[bandGaris[i]], 0.75);
            // Pilih is yang hasil dekodenya, is^(4/3), paling dekat ke
            // q^(4/3). Membulatkan q begitu saja menaikkan terlalu
            // banyak garis kecil ke 1 dan membengkakkan RMS materi padat.
            int v = (int) Math.floor(q);
            if (v < 8206) {
                double target = Math.pow(q, 4.0 / 3);
                if (Math.abs(PANGKAT43[v + 1] - target) < Math.abs(PANGKAT43[v] - target)) v++;
            }
            if (v > 8206) v = 8206;
            hasil.is[i] = X[i] < 0 ? -v : v;
        }
        rencanaHuffman(hasil.is, batas, hasil);
        return hasil;
    }

    /** Tulis scalefactor dan Huffman satu granule; kembalikan bit tertulis. */
    static long tulisGranul(PenulisBit bw, HasilGranul g, int[] batas) {
        long awal = bw.totalBit;
        for (int band = 0; band < 21; band++) bw.tulis(g.sf[band], 3);
        int batasRegion0 = batas[8] / 2;
        int batasRegion1 = batas[16] / 2;
        for (int p = 0; p < g.bigValues; p++) {
            int region = p < batasRegion0 ? 0 : p < batasRegion1 ? 1 : 2;
            int tabel = g.tabel[region];
            if (tabel == 0) continue; // pasangan nol tanpa bit
            int x = g.is[2 * p], y = g.is[2 * p + 1];
            int kode = tabelHuffman(tabel)[Math.min(Math.abs(x), 15) * 16 + Math.min(Math.abs(y), 15)];
            bw.tulis(kode >> 5, kode & 31);
            int lin = linbitsTabel(tabel);
            if (Math.abs(x) >= 15 && lin > 0) bw.tulis(Math.abs(x) - 15, lin);
            if (x != 0) bw.tulis(x < 0 ? 1 : 0, 1);
            if (Math.abs(y) >= 15 && lin > 0) bw.tulis(Math.abs(y) - 15, lin);
            if (y != 0) bw.tulis(y < 0 ? 1 : 0, 1);
        }
        for (int q = 0; q < g.count1Quad; q++) {
            int pola = 0;
            int[] v = new int[4];
            for (int j = 0; j < 4; j++) {
                int idx = 2 * g.bigValues + 4 * q + j;
                v[j] = idx < 576 ? g.is[idx] : 0;
                pola = (pola << 1) | (v[j] != 0 ? 1 : 0);
            }
            if (g.count1Select == 0) {
                int kode = COUNT1_A[pola];
                bw.tulis(kode >> 5, kode & 31);
            } else {
                bw.tulis(15 - pola, 4);
            }
            for (int j = 0; j < 4; j++)
                if (v[j] != 0) bw.tulis(v[j] < 0 ? 1 : 0, 1);
        }
        return bw.totalBit - awal;
    }

    // ------------------------------------------------------------------
    // Enkode utama.
    // ------------------------------------------------------------------
    /**
     * Enkode PCM stereo interleaved menjadi MP3 Layer III.
     * @param pcmStereo sampel -1..1, kiri/kanan bergantian
     * @param fs 32000/44100/48000
     * @param kbps 128/160/192/224/256/320 (pilihan editor)
     */
    public static byte[] enkode(float[] pcmStereo, int fs, int kbps) {
        int idxFs = indeksFs(fs);
        int idxBitrate = indeksBitrate(kbps);
        int[] batas = BATAS_BAND[idxFs];
        int jumlahSampel = pcmStereo.length / 2;
        if (jumlahSampel == 0) return new byte[0];
        int jumlahFrame = (jumlahSampel + 1151) / 1152;
        Analisis[] analisis = {new Analisis(), new Analisis()};
        // Sampel subband granule sebelumnya per kanal: [kanal][subband][18]
        double[][][] subSebelum = new double[2][32][18];
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        int sisaPad = 0;
        for (int frame = 0; frame < jumlahFrame; frame++) {
            // Padding supaya bitrate rata-rata persis.
            int dasar = 144 * kbps * 1000 / fs;
            sisaPad += (144 * kbps * 1000) % fs;
            int pad = 0;
            if (sisaPad >= fs) { pad = 1; sisaPad -= fs; }
            int byteFrame = dasar + pad;
            int kapasitasBit = (byteFrame - 36) * 8; // header 4 + side info 32

            // Dua granule, dua kanal: garis MDCT 576 per granule-kanal.
            double[][][] garis = new double[2][2][576];
            double[][] energi = new double[2][2];
            for (int gr = 0; gr < 2; gr++) {
                // Sampel subband granule ini: [kanal][subband][18]
                double[][][] sub = new double[2][32][18];
                for (int t = 0; t < 18; t++) {
                    double[][] x = new double[2][32];
                    for (int i = 0; i < 32; i++) {
                        int pos = frame * 1152 + gr * 576 + t * 32 + i;
                        if (pos < jumlahSampel) {
                            x[0][i] = pcmStereo[pos * 2];
                            x[1][i] = pcmStereo[pos * 2 + 1];
                        }
                    }
                    for (int ch = 0; ch < 2; ch++) {
                        double[] s = analisis[ch].blok(x[ch]);
                        for (int k = 0; k < 32; k++) sub[ch][k][t] = s[k];
                    }
                }
                for (int ch = 0; ch < 2; ch++) {
                    double[] X = garis[gr][ch];
                    for (int k = 0; k < 32; k++) {
                        double[] v = new double[36];
                        for (int n = 0; n < 18; n++) v[n] = subSebelum[ch][k][n];
                        for (int n = 0; n < 18; n++) v[18 + n] = sub[ch][k][n];
                        // Inversi frekuensi: dekoder menegasikan sampel
                        // ganjil subband ganjil, enkoder mendahuluinya.
                        if (k % 2 == 1)
                            for (int n = 1; n < 36; n += 2) v[n] = -v[n];
                        for (int line = 0; line < 18; line++) {
                            double tot = 0;
                            for (int n = 0; n < 36; n++)
                                tot += JENDELA[n] * v[n] * KERNEL[n][line];
                            // Bagi gain sintesis IMDCT dekoder (36/4 = 9).
                            X[k * 18 + line] = tot / 9.0;
                        }
                    }
                    // Kompensasi invers alias-reduction dekoder.
                    for (int sb = 0; sb < 31; sb++) {
                        for (int i = 0; i < 8; i++) {
                            double c = ALIAS_C[i];
                            double cs = 1 / Math.sqrt(1 + c * c);
                            double ca = c * cs;
                            int ia = sb * 18 + 17 - i, ib = (sb + 1) * 18 + i;
                            double a = X[ia], b = X[ib];
                            X[ia] = a * cs + b * ca;
                            X[ib] = b * cs - a * ca;
                        }
                    }
                    double e = 0;
                    for (double v : X) e += v * v;
                    energi[gr][ch] = e;
                }
                subSebelum = sub;
            }

            // Anggaran bit per granule-kanal menurut energi.
            int[][] anggaran = new int[2][2];
            double jumlahBobot = 0;
            double[][] bobot = new double[2][2];
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++) {
                    bobot[gr][ch] = Math.sqrt(energi[gr][ch]) + 1e-9;
                    jumlahBobot += bobot[gr][ch];
                }
            int dasarAnggaran = Math.min(90, kapasitasBit / 4);
            int sisaAnggaran = kapasitasBit - 4 * dasarAnggaran;
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    anggaran[gr][ch] = dasarAnggaran
                            + (int) (sisaAnggaran * bobot[gr][ch] / jumlahBobot);

            HasilGranul[][] granul = new HasilGranul[2][2];
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    granul[gr][ch] = kuantisasi(garis[gr][ch], batas, anggaran[gr][ch]);

            PenulisBit bw = new PenulisBit();
            int hdr = (0x7FF << 21) | (3 << 19) | (1 << 17) | (1 << 16)
                    | (idxBitrate << 12) | (idxFs << 10) | (pad << 9) | (1 << 2);
            bw.tulis(hdr, 32);
            // Side info MPEG-1 stereo, 32 byte, tanpa bit reservoir.
            bw.tulis(0, 9);  // main_data_begin
            bw.tulis(0, 3);  // private bits
            for (int ch = 0; ch < 2; ch++)
                for (int band = 0; band < 4; band++) bw.tulis(0, 1); // scfsi
            for (int gr = 0; gr < 2; gr++) {
                for (int ch = 0; ch < 2; ch++) {
                    HasilGranul g = granul[gr][ch];
                    bw.tulis(g.part23(), 12);
                    bw.tulis(g.bigValues, 9);
                    bw.tulis(g.globalGain, 8);
                    bw.tulis(KOMPRES_SF, 4);
                    bw.tulis(0, 1); // window_switching_flag: long block
                    bw.tulis(g.tabel[0], 5);
                    bw.tulis(g.tabel[1], 5);
                    bw.tulis(g.tabel[2], 5);
                    bw.tulis(7, 4); // region0_count: band 0..7
                    bw.tulis(7, 3); // region1_count: band 8..15
                    bw.tulis(0, 1); // preflag
                    bw.tulis(0, 1); // scalefac_scale
                    bw.tulis(g.count1Select, 1);
                }
            }
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    tulisGranul(bw, granul[gr][ch], batas);
            byte[] bingkai = bw.selesai(byteFrame);
            hasil.write(bingkai, 0, bingkai.length);
        }
        return hasil.toByteArray();
    }

    /** Info MP3 hasil enkode, untuk uji dan laporan. */
    public static final class Info {
        public int kbps, fs, byteFrame, jumlahFrame, layer;
        public double detik;
    }

    public static Info periksa(byte[] mp3) {
        if (mp3.length < 4) throw new IllegalArgumentException("MP3 kosong");
        Info info = new Info();
        int pos = 0;
        while (pos + 4 <= mp3.length) {
            int hdr = ((mp3[pos] & 0xFF) << 24) | ((mp3[pos + 1] & 0xFF) << 16)
                    | ((mp3[pos + 2] & 0xFF) << 8) | (mp3[pos + 3] & 0xFF);
            if ((hdr >>> 21) != 0x7FF) break;
            int bitLayer = (hdr >> 17) & 3;
            if (bitLayer == 0) break;
            int layer = 4 - bitLayer;
            int idxBitrate = (hdr >> 12) & 15;
            int idxFs = (hdr >> 10) & 3;
            int pad = (hdr >> 9) & 1;
            if (idxBitrate == 0 || idxBitrate == 15 || idxFs == 3) break;
            int[] tabelL1 = {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448};
            int[] tabelL2 = {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384};
            int[] tabelL3 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
            int kbps = layer == 1 ? tabelL1[idxBitrate]
                    : layer == 2 ? tabelL2[idxBitrate] : tabelL3[idxBitrate];
            int[] fss = {44100, 48000, 32000};
            int fs = fss[idxFs];
            int byteFrame = layer == 1
                    ? (12 * kbps * 1000 / fs + pad) * 4
                    : 144 * kbps * 1000 / fs + pad;
            if (info.jumlahFrame == 0) {
                info.kbps = kbps;
                info.fs = fs;
                info.byteFrame = byteFrame;
                info.layer = layer;
            }
            if (pos + byteFrame > mp3.length) break;
            info.jumlahFrame++;
            pos += byteFrame;
        }
        if (info.jumlahFrame == 0) throw new IllegalArgumentException("Bukan frame MP3");
        int sampelPerFrame = info.layer == 1 ? 384 : 1152;
        info.detik = info.jumlahFrame * (double) sampelPerFrame / info.fs;
        return info;
    }
}
