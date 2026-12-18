package com.pla.manajermandiri.mesin;

/**
 * xxHash64 (seed 0) ditulis dari nol untuk checksum bingkai Zstandard.
 * Streaming: data boleh masuk sedikit-sedikit, tidak ditampung seluruhnya.
 */
final class MesinXxHash64 {
    private static final long P1 = 0x9E3779B185EBCA87L;
    private static final long P2 = 0xC2B2AE3D27D4EB4FL;
    private static final long P3 = 0x165667B19E3779F9L;
    private static final long P4 = 0x85EBCA77C2B2AE63L;
    private static final long P5 = 0x27D4EB2F165667C5L;

    private long v1 = P1 + P2;
    private long v2 = P2;
    private long v3 = 0;
    private long v4 = -P1;
    private final byte[] sisa = new byte[32];
    private int sisaIsi = 0;
    private long total = 0;

    void reset() {
        v1 = P1 + P2;
        v2 = P2;
        v3 = 0;
        v4 = -P1;
        sisaIsi = 0;
        total = 0;
    }

    void perbarui(byte[] data, int awal, int panjang) {
        total += panjang;
        int i = awal;
        int akhir = awal + panjang;
        if (sisaIsi > 0) {
            int ambil = Math.min(32 - sisaIsi, panjang);
            System.arraycopy(data, i, sisa, sisaIsi, ambil);
            sisaIsi += ambil;
            i += ambil;
            if (sisaIsi == 32) {
                proses32(sisa, 0);
                sisaIsi = 0;
            }
        }
        while (akhir - i >= 32) {
            proses32(data, i);
            i += 32;
        }
        if (i < akhir) {
            sisaIsi = akhir - i;
            System.arraycopy(data, i, sisa, 0, sisaIsi);
        }
    }

    void perbaruiSatu(byte b) {
        sisa[sisaIsi++] = b;
        total++;
        if (sisaIsi == 32) {
            proses32(sisa, 0);
            sisaIsi = 0;
        }
    }

    private void proses32(byte[] d, int i) {
        v1 = putaran(v1, baca64(d, i));
        v2 = putaran(v2, baca64(d, i + 8));
        v3 = putaran(v3, baca64(d, i + 16));
        v4 = putaran(v4, baca64(d, i + 24));
    }

    private static long putaran(long v, long jalur) {
        v += jalur * P2;
        v = Long.rotateLeft(v, 31);
        return v * P1;
    }

    private static long gabung(long h, long v) {
        long k = putaran(0, v);
        h ^= k;
        return h * P1 + P4;
    }

    long hasil() {
        long h;
        if (total >= 32) {
            h = Long.rotateLeft(v1, 1) + Long.rotateLeft(v2, 7)
                    + Long.rotateLeft(v3, 12) + Long.rotateLeft(v4, 18);
            h = gabung(h, v1);
            h = gabung(h, v2);
            h = gabung(h, v3);
            h = gabung(h, v4);
        } else {
            h = P5;
        }
        h += total;
        int i = 0;
        while (sisaIsi - i >= 8) {
            long k = baca64(sisa, i) * P2;
            k = Long.rotateLeft(k, 31) * P1;
            h ^= k;
            h = Long.rotateLeft(h, 27) * P1 + P4;
            i += 8;
        }
        if (sisaIsi - i >= 4) {
            h ^= (baca32(sisa, i) & 0xFFFFFFFFL) * P1;
            h = Long.rotateLeft(h, 23) * P2 + P3;
            i += 4;
        }
        while (i < sisaIsi) {
            h ^= (sisa[i] & 0xFFL) * P5;
            h = Long.rotateLeft(h, 11) * P1;
            i++;
        }
        h ^= h >>> 33;
        h *= P2;
        h ^= h >>> 29;
        h *= P3;
        h ^= h >>> 32;
        return h;
    }

    private static long baca64(byte[] d, int i) {
        long v = 0;
        for (int j = 7; j >= 0; j--) {
            v = (v << 8) | (d[i + j] & 0xFFL);
        }
        return v;
    }

    private static int baca32(byte[] d, int i) {
        return (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8)
                | ((d[i + 2] & 0xFF) << 16) | ((d[i + 3] & 0xFF) << 24);
    }
}
