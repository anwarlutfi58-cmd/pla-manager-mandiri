package com.pla.manajermandiri.mesin;

/**
 * xxHash32 (seed 0) bertahap tulisan sendiri, dipakai bersama
 * checksum kepala/blok/isi frame LZ4, LZ5, dan Lizard. Dulu tiap
 * mesin punya salinannya sendiri; salinan LZ5/Lizard sempat salah
 * (ronde gabung akumulator ala xxHash64) sehingga arsip 7-Zip ZS
 * asli gagal checksum isi. Satu salinan bersama mencegah beda lagi.
 */
final class XxHash32Arsip {
    private static final int P1 = 0x9E3779B1;
    private static final int P2 = 0x85EBCA77;
    private static final int P3 = 0xC2B2AE3D;
    private static final int P4 = 0x27D4EB2F;
    private static final int P5 = 0x165667B1;
    private int v1, v2, v3, v4, isiSisa;
    private final byte[] sisa = new byte[16];
    private long total;

    XxHash32Arsip() {
        aturUlang();
    }

    void aturUlang() {
        v1 = P1 + P2;
        v2 = P2;
        v3 = 0;
        v4 = -P1;
        isiSisa = 0;
        total = 0;
    }

    private static int putar(int x, int r) {
        return (x << r) | (x >>> (32 - r));
    }

    private static int u32(byte[] b, int i) {
        return (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8)
                | ((b[i + 2] & 0xFF) << 16) | (b[i + 3] << 24);
    }

    private void ronde16(byte[] b, int i) {
        v1 = putar(v1 + u32(b, i) * P2, 13) * P1;
        v2 = putar(v2 + u32(b, i + 4) * P2, 13) * P1;
        v3 = putar(v3 + u32(b, i + 8) * P2, 13) * P1;
        v4 = putar(v4 + u32(b, i + 12) * P2, 13) * P1;
    }

    void tambah(byte[] b, int awal, int panjang) {
        total += panjang;
        int i = awal;
        int akhir = awal + panjang;
        if (isiSisa > 0) {
            int ambil = Math.min(16 - isiSisa, panjang);
            System.arraycopy(b, i, sisa, isiSisa, ambil);
            isiSisa += ambil;
            i += ambil;
            if (isiSisa == 16) {
                ronde16(sisa, 0);
                isiSisa = 0;
            }
        }
        while (i + 16 <= akhir) {
            ronde16(b, i);
            i += 16;
        }
        if (i < akhir) {
            System.arraycopy(b, i, sisa, 0, akhir - i);
            isiSisa = akhir - i;
        }
    }

    void tambah(int satuByte) {
        sisa[isiSisa++] = (byte) satuByte;
        total++;
        if (isiSisa == 16) {
            ronde16(sisa, 0);
            isiSisa = 0;
        }
    }

    int nilai() {
        int h;
        if (total >= 16) {
            h = putar(v1, 1) + putar(v2, 7) + putar(v3, 12)
                    + putar(v4, 18);
        } else {
            h = P5;
        }
        h += (int) total;
        int i = 0;
        while (i + 4 <= isiSisa) {
            h = putar(h + u32(sisa, i) * P3, 17) * P4;
            i += 4;
        }
        while (i < isiSisa) {
            h = putar(h + (sisa[i++] & 0xFF) * P5, 11) * P1;
        }
        h ^= h >>> 15;
        h *= P2;
        h ^= h >>> 13;
        h *= P3;
        h ^= h >>> 16;
        return h;
    }

    static int hitung(byte[] b, int awal, int panjang) {
        XxHash32Arsip x = new XxHash32Arsip();
        x.tambah(b, awal, panjang);
        return x.nilai();
    }
}
