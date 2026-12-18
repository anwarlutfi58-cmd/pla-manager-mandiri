package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Entropi dan filter APE (Monkey's Audio) tulisan sendiri:
 * range coder, kode Rice adaptif dua zaman (pivot 3.99 dan
 * k 3.93-3.98), filter NN adaptif, dan prediktor dua tahap.
 * Semua keadaan mulai dari nol di tiap bingkai.
 */
final class MesinApeFilter {
    // Tabel simbol range coder: awal kumulatif dan lebar.
    private static final int[] AWAL_3980 = {0, 19578, 36160, 48417,
            56323, 60899, 63265, 64435, 64971, 65232, 65351, 65416,
            65447, 65466, 65476, 65482, 65485, 65488, 65490, 65491,
            65492, 65493};
    private static final int[] LEBAR_3980 = {19578, 16582, 12257,
            7906, 4576, 2366, 1170, 536, 261, 119, 65, 31, 19, 10,
            6, 3, 3, 2, 1, 1, 1};
    private static final int[] AWAL_3970 = {0, 14824, 28224, 39348,
            47855, 53994, 58171, 60926, 62682, 63786, 64463, 64878,
            65126, 65276, 65365, 65419, 65450, 65469, 65480, 65487,
            65491, 65493};
    private static final int[] LEBAR_3970 = {14824, 13400, 11124,
            8507, 6139, 4177, 2755, 1756, 1104, 677, 415, 248, 150,
            89, 54, 31, 19, 11, 7, 4, 2};
    /**
     * Range coder: sisa kode 31-bit pertama dari aliran bit,
     * range mulai 2^31, dinormalkan sesudah tiap simbol
     * selama range <= 2^23 dengan menggeser 8 bit berikutnya.
     * Skala ini persis skala encodernya, jadi pembulatan
     * help-nya sama.
     */
    static final class Range {
        private final byte[] data;
        private int bitPos;
        private long low, range;

        Range(byte[] data, int pos) {
            this.data = data;
            bitPos = pos * 8;
            low = bit(31);
            range = 1L << 31;
        }

        long bit(int jumlah) {
            long v = 0;
            for (int i = 0; i < jumlah; i++) {
                int bytePos = bitPos / 8;
                int b = bytePos < data.length
                        ? data[bytePos] & 0xFF : 0;
                v = (v << 1) | ((b >> (7 - bitPos % 8)) & 1);
                bitPos++;
            }
            return v;
        }

        private void normalkan() {
            while (range <= (1L << 23)) {
                low = (low << 8) | bit(8);
                range <<= 8;
            }
        }

        /** Baca nilai seragam 0..tot-1. */
        long nilai(long tot) {
            long help = range / tot;
            if (help == 0) help = 1;
            long cum = low / help;
            if (cum >= tot) cum = tot - 1;
            low -= help * cum;
            range = help;
            normalkan();
            return cum;
        }

        /** Baca simbol overflow dari tabel kumulatif. */
        int simbol(boolean tabel3980) {
            int[] awal = tabel3980 ? AWAL_3980 : AWAL_3970;
            int[] lebar = tabel3980 ? LEBAR_3980 : LEBAR_3970;
            long help = range / 65536;
            long cum = low / help;
            int sym, lt, sy;
            if (cum > 65492) {
                sym = (int) (cum - 65535 + 63);
                lt = (int) cum;
                sy = 1;
            } else {
                sym = 0;
                while (awal[sym + 1] <= cum) sym++;
                lt = awal[sym];
                sy = lebar[sym];
            }
            low -= help * lt;
            range = help * sy;
            normalkan();
            return sym;
        }
    }

    /** Keadaan Rice satu aliran. */
    static final class Rice {
        private final Range range;
        private final int versi;
        private int k = 10;
        private long ksum = 16384;

        Rice(Range range, int versi) {
            this(range, versi, 16);
        }

        Rice(Range range, int versi, int bit) {
            this.range = range;
            this.versi = versi;
            // Sampel lebar: pivot awal diskalakan menurut bit
            // supaya residu pertama tidak lari ke escape raksasa.
            // bit dipakai pemanggil untuk konteks; keadaan awal
            // Rice sama untuk semua lebar sampel.
        }

        int dekode() throws IOException {
            long x;
            if (versi >= 3990) {
                long pivot = Math.max(1, ksum >> 5);
                long overflow = range.simbol(true);
                if (overflow == 63) {
                    long tinggi = range.nilai(65536);
                    long rendah = range.nilai(65536);
                    overflow = (tinggi << 16) | rendah;
                }
                long base;
                if (pivot >= 65536) {
                    // Pivot besar diperkecil ke 16 bit dengan
                    // menggeser, lalu base dibaca dua langkah:
                    // bagian tinggi dengan total pivot kecil + 1,
                    // kemudian bit rendahnya. Terbukti pada
                    // fixture resmi derau/24/32-bit (CRC cocok).
                    int geser = 0;
                    while ((pivot >> geser) >= 65536) geser++;
                    base = (range.nilai((pivot >> geser) + 1) << geser)
                            | range.nilai(1L << geser);
                } else {
                    base = range.nilai(pivot);
                }
                x = base + overflow * pivot;
            } else {
                long overflow = range.simbol(false);
                int tmpk;
                if (overflow == 63) {
                    tmpk = (int) range.nilai(32);
                    overflow = 0;
                } else {
                    tmpk = Math.max(0, k - 1);
                }
                long rendah;
                if (tmpk > 16) {
                    rendah = range.nilai(65536)
                            | (range.nilai(1L << (tmpk - 16)) << 16);
                } else {
                    rendah = tmpk == 0 ? 0 : range.nilai(1L << tmpk);
                }
                x = rendah + (overflow << tmpk);
            }
            if (x < 0 || x > 0x1FFFFFFFFL)
                throw new IOException("Aliran APE rusak (nilai besar)");
            long lim = k == 0 ? 0 : (1L << (k + 4));
            ksum += (x + 1) / 2 - ((ksum + 16) >> 5);
            if (ksum < lim) k--;
            else if (ksum >= (1L << (k + 5)) && k < 24) k++;
            long v = ((x >> 1) ^ ((x & 1) - 1)) + 1;
            return (int) v;
        }
    }

    /** Filter NN adaptif satu tahap. */
    static final class Nn {
        private final int order, frac, versi;
        private final short[] koef, hist, adapt;
        private long rata;

        Nn(int order, int frac, int versi) {
            this.order = order;
            this.frac = frac;
            this.versi = versi;
            koef = new short[order];
            hist = new short[order];
            adapt = new short[order];
        }

        int langkah(int v) {
            int dot = 0;
            for (int i = 0; i < order; i++)
                dot += koef[i] * hist[i];
            int out = v + ((dot + (1 << (frac - 1))) >> frac);
            if (v > 0) {
                for (int i = 0; i < order; i++)
                    koef[i] = (short) (koef[i] - adapt[i]);
            } else if (v < 0) {
                for (int i = 0; i < order; i++)
                    koef[i] = (short) (koef[i] + adapt[i]);
            }
            int baru;
            if (versi >= 3980) {
                if (out == 0) {
                    baru = 0;
                } else {
                    int mag = 8;
                    long a = Math.abs((long) out);
                    if (a > rata + rata / 3) mag = 16;
                    if (a > 3 * rata) mag = 32;
                    baru = out > 0 ? -mag : mag;
                }
                long a = Math.abs((long) out);
                rata += a >= rata ? (a - rata) / 16
                        : -((rata - a) / 16);
            } else {
                baru = out == 0 ? 0 : (out > 0 ? -4 : 4);
            }
            System.arraycopy(hist, 1, hist, 0, order - 1);
            System.arraycopy(adapt, 1, adapt, 0, order - 1);
            hist[order - 1] = (short) Math.max(-32768,
                    Math.min(32767, out));
            adapt[order - 1] = (short) baru;
            int[] geser = versi >= 3980
                    ? new int[]{1, 2, 8} : new int[]{4, 8};
            for (int off : geser)
                if (order > off) adapt[order - 1 - off] >>= 1;
            return out;
        }
    }

    /**
     * Prediktor satu aliran. lebar64 untuk sampel 32-bit dan
     * percobaan ulang interim 24-bit; selain itu bungkus 32-bit.
     */
    static final class Prediktor {
        private final int versi;
        private final boolean lebar64;
        private final int[] ma = {360, 317, -109, 98};
        private final int[] mb = new int[5];
        private long last, pa0, pa1, pa2;
        private long pb0, pb1, pb2, pb3, prevB, prevOut;
        private long h1, h2, h3;

        Prediktor(int versi, boolean lebar64) {
            this.versi = versi;
            this.lebar64 = lebar64;
        }

        private long bungkus(long x) {
            return lebar64 ? x : (int) x;
        }

        int langkah(int a, long b) {
            long result;
            if (versi < 3950) {
                long[] d = {last, last - h1, h1 - h2, h2 - h3};
                long suma = 0;
                for (int i = 0; i < 4; i++)
                    suma = bungkus(suma + bungkus(d[i] * ma[i]));
                result = bungkus(a + (suma >> 9));
                int s = a > 0 ? -1 : (a < 0 ? 1 : 0);
                for (int i = 0; i < 4; i++)
                    ma[i] += (d[i] < 0 ? 1 : -1) * s;
                h3 = h2;
                h2 = h1;
                h1 = last;
                last = result;
            } else {
                long[] A = {last, bungkus(last - pa0), pa1, pa2};
                long b0 = bungkus(b - (bungkus(prevB * 31) >> 5));
                long[] B = {b0, bungkus(b0 - pb0), pb1, pb2, pb3};
                long suma = 0, sumb = 0;
                for (int i = 0; i < 4; i++)
                    suma = bungkus(suma + bungkus(A[i] * ma[i]));
                for (int i = 0; i < 5; i++)
                    sumb = bungkus(sumb + bungkus(B[i] * mb[i]));
                result = bungkus(a
                        + (bungkus(suma + (sumb >> 1)) >> 10));
                int s = a > 0 ? -1 : (a < 0 ? 1 : 0);
                for (int i = 0; i < 4; i++)
                    ma[i] += tandaAdapt(A[i]) * s;
                for (int i = 0; i < 5; i++)
                    mb[i] += tandaAdapt(B[i]) * s;
                pa0 = A[0];
                pa1 = A[1];
                pa2 = A[2];
                pb0 = B[0];
                pb1 = B[1];
                pb2 = B[2];
                pb3 = B[3];
                prevB = b;
                last = result;
            }
            long out = bungkus(result
                    + (bungkus(prevOut * 31) >> 5));
            prevOut = out;
            return (int) out;
        }

        private static int tandaAdapt(long x) {
            return x > 0 ? -1 : (x < 0 ? 1 : 0);
        }
    }

    /** Tahap NN menurut level kompresi. */
    static int[][] tahapLevel(int level) {
        switch (level) {
            case 1000: return new int[0][];
            case 2000: return new int[][]{{16, 11}};
            case 3000: return new int[][]{{64, 11}};
            case 4000: return new int[][]{{32, 10}, {256, 13}};
            case 5000:
                return new int[][]{{16, 11}, {256, 13}, {1280, 15}};
            default: return null;
        }
    }
}
