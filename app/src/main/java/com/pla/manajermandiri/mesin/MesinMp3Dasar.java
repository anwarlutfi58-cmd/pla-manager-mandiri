package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/** Bagian dasar MesinMp3: tabel prototipe/polyphase/Huffman, tipe analisis dan Info MP3.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk MesinMp3, bukan layar/kelas tersendiri. */
abstract class MesinMp3Dasar {
    // ------------------------------------------------------------------
    // Prototipe filterbank rancangan sendiri: sinc berwindow Kaiser.
    // Beta dan fc disetel (simulasi analisis -> sintesis baku) supaya
    // rekonstruksi nada dan noise paling bersih; gain keseluruhan 1.
    // ------------------------------------------------------------------
    static final double[] H = MesinMp3Prototipe.buatPrototipe();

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

    // Versi float untuk enkoder (dekoder tetap double di atas):
    // galat float ~1e-7 relatif, jauh di bawah derau kuantisasi.
    static final float[] H_F = new float[512];
    static final float[][] MATRIKS_F = new float[32][64];
    // Jendela*kernel MDCT long block dibagi gain sintesis IMDCT (9).
    static final float[][] WK = new float[36][18];

    static {
        for (int i = 0; i < 512; i++) H_F[i] = (float) H[i];
        for (int k = 0; k < 32; k++)
            for (int i = 0; i < 64; i++) MATRIKS_F[k][i] = (float) MATRIKS[k][i];
        for (int n = 0; n < 36; n++)
            for (int k = 0; k < 18; k++)
                WK[n][k] = (float) (JENDELA[n] * KERNEL[n][k] / 9.0);
    }

    /** Analisis polyphase: 32 sampel masuk, 32 sampel subband keluar.
     *  Penyangga dipakai ulang, tanpa alokasi per blok. */
    static final class Analisis {
        final float[] buf = new float[512]; // buf[0] terbaru
        final float[] y = new float[64];
        /** Baca 32 sampel sisip (stride 2, mulai off) dari pcm,
         *  tulis subband k ke keluar[k*18+t]. */
        void blok(float[] pcm, int off, float[] keluar, int t) {
            System.arraycopy(buf, 0, buf, 32, 480);
            for (int i = 0; i < 32; i++) buf[i] = pcm[off + (31 - i) * 2];
            for (int i = 0; i < 64; i++) {
                float tot = 0;
                for (int j = 0; j < 8; j++)
                    tot += ((j % 2 == 0) ? 1 : -1) * H_F[64 * j + i] * buf[64 * j + i];
                y[i] = tot;
            }
            // Simetri matriks: baris 31-k adalah baris k dengan
            // tanda bergantian, jadi 16 baris cukup untuk 32 subband.
            for (int k = 0; k < 16; k++) {
                float[] m = MATRIKS_F[k];
                float tot = 0, totAlt = 0;
                for (int i = 0; i < 64; i++) {
                    float my = m[i] * y[i];
                    tot += my;
                    totAlt += (i % 2 == 0) ? my : -my;
                }
                keluar[k * 18 + t] = tot;
                keluar[(31 - k) * 18 + t] = totAlt;
            }
        }
        /** Bentuk lama untuk MesinMp2: 32 sampel masuk, 32 subband keluar. */
        double[] blok(double[] x32) {
            float[] pcm = new float[64];
            for (int i = 0; i < 32; i++) pcm[i * 2] = (float) x32[i];
            float[] keluar = new float[32 * 18];
            blok(pcm, 0, keluar, 0);
            double[] s = new double[32];
            for (int k = 0; k < 32; k++) s[k] = keluar[k * 18];
            return s;
        }
    }

    /** Penulis bit ke penyangga byte tetap, dipakai ulang per frame. */
    static final class PenulisBit {
        byte[] buf = new byte[2048];
        int pos = 0;
        long acc = 0;
        int n = 0;
        long totalBit = 0;
        void reset() { pos = 0; acc = 0; n = 0; totalBit = 0; }
        void tulis(int nilai, int bit) {
            if (bit == 0) return;
            acc = (acc << bit) | (nilai & ((1L << bit) - 1));
            n += bit;
            totalBit += bit;
            while (n >= 8) {
                n -= 8;
                if (pos == buf.length) {
                    byte[] baru = new byte[buf.length * 2];
                    System.arraycopy(buf, 0, baru, 0, pos);
                    buf = baru;
                }
                buf[pos++] = (byte) (acc >> n);
            }
            acc &= (1L << n) - 1;
        }
        /** Isi nol sampai totalByte; kembalikan penyangga (tulis
         *  totalByte byte pertama). */
        byte[] selesai(int totalByte) {
            if (n > 0) {
                if (pos == buf.length) {
                    byte[] baru = new byte[buf.length * 2];
                    System.arraycopy(buf, 0, baru, 0, pos);
                    buf = baru;
                }
                buf[pos++] = (byte) (acc << (8 - n));
                acc = 0; n = 0;
            }
            while (pos < totalByte) {
                if (pos == buf.length) {
                    byte[] baru = new byte[buf.length * 2];
                    System.arraycopy(buf, 0, baru, 0, pos);
                    buf = baru;
                }
                buf[pos++] = 0;
            }
            return buf;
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

    // Panjang scalefactor per scalefac_compress (baku MPEG-1):
    // band 0..10 memakai slen1, band 11..20 slen2.
    static final int[][] SLEN = {{0, 0}, {0, 1}, {0, 2}, {0, 3},
            {3, 0}, {1, 1}, {1, 2}, {1, 3}, {2, 1}, {2, 2}, {2, 3},
            {3, 1}, {3, 2}, {3, 3}, {4, 2}, {4, 3}};

    // Tambahan preflag per band (baku MPEG-1).
    static final int[] PRETAB = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            1, 1, 1, 1, 2, 2, 3, 3, 3, 2, 0};

    // Nilai is terbesar tiap tabel Huffman (16..31: 15+linbits).
    static final int[] MAKS_TABEL = new int[32];

    // Band asli (0..21) tiap garis, per indeks fs.
    static final int[][] BAND_GARIS = new int[3][576];

    // Ambang mutlak dengar per band (energi garis X, acuan sinus
    // skala penuh 106 dB SPL supaya nada pelan tetap terjaga),
    // per indeks fs. Rumus ATH Terhardt di frekuensi tengah band.
    static final double[][] ATH_BAND = new double[3][22];

    // 2^(i/16) untuk faktor kuantisasi tanpa Math.pow berulang.
    static final float[] POW2_16 = new float[16];

    static {
        int[] maksDasar = {0, 1, 2, 2, 0, 3, 3, 5, 5, 5, 7, 7, 7, 15, 0, 15};
        System.arraycopy(maksDasar, 0, MAKS_TABEL, 0, 16);
        int[] lin16 = {1, 2, 3, 4, 6, 8, 10, 13};
        int[] lin24 = {4, 5, 6, 7, 8, 9, 11, 13};
        for (int i = 0; i < 8; i++) {
            MAKS_TABEL[16 + i] = 15 + (1 << lin16[i]) - 1;
            MAKS_TABEL[24 + i] = 15 + (1 << lin24[i]) - 1;
        }
        int[] fss = {44100, 48000, 32000};
        for (int idx = 0; idx < 3; idx++) {
            for (int band = 0; band < 22; band++) {
                for (int i = BATAS_BAND[idx][band];
                     i < BATAS_BAND[idx][band + 1]; i++)
                    BAND_GARIS[idx][i] = band;
                double f = (BATAS_BAND[idx][band]
                        + BATAS_BAND[idx][band + 1]) / 2.0
                        * fss[idx] / 1152.0;
                double fk = Math.max(0.02, f / 1000.0);
                double ath = 3.64 * Math.pow(fk, -0.8)
                        - 6.5 * Math.exp(-0.6 * (fk - 3.3) * (fk - 3.3))
                        + 0.001 * fk * fk * fk * fk;
                ATH_BAND[idx][band] = Math.pow(10, (ath - 106) / 10.0);
            }
        }
        for (int i = 0; i < 16; i++)
            POW2_16[i] = (float) Math.pow(2, i / 16.0);
    }

    /** 2^(e16/16) cepat dari tabel. */
    static float pow2per16(int e16) {
        return Math.scalb(POW2_16[e16 & 15], e16 >> 4);
    }

    // is^(4/3) untuk semua is yang bisa ditulis linbits.
    static final double[] PANGKAT43 = new double[8208];

    static {
        for (int i = 0; i < PANGKAT43.length; i++) PANGKAT43[i] = Math.pow(i, 4.0 / 3);
    }

    // Ambang pembulatan is dalam ranah q=is^(3/4): q di atas
    // AMBANG_Q[v] lebih dekat ke v+1 daripada v sesudah dekode.
    static final float[] AMBANG_Q = new float[8208];

    static {
        for (int v = 0; v < AMBANG_Q.length - 1; v++)
            AMBANG_Q[v] = (float) Math.pow(
                    (PANGKAT43[v] + PANGKAT43[v + 1]) / 2, 0.75);
        AMBANG_Q[AMBANG_Q.length - 1] = Float.MAX_VALUE;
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

    // ------------------------------------------------------------------
    // Kuantisasi satu granule satu kanal.
    // ------------------------------------------------------------------
    static final class HasilGranul {
        int[] is = new int[576];  // 576 nilai terkuantisasi bertanda
        int[] sf = new int[21];   // scalefactor band 0..20
        int globalGain;
        int kompresSf = KOMPRES_SF;
        int skalaSf;              // scalefac_scale 0/1
        int preflag;
        int bitSf = BIT_SF;       // bit scalefactor menurut kompresSf
        int bigValues;
        int count1Quad;
        int[] tabel = {1, 1, 1};  // table_select tiga region
        int count1Select;
        int bitHuffman;
        int part23() { return bitSf + bitHuffman; }
    }

    /** Info MP3 hasil enkode, untuk uji dan laporan. */
    public static final class Info {
        public int kbps, fs, byteFrame, jumlahFrame, layer;
        public double detik;
    }
}
