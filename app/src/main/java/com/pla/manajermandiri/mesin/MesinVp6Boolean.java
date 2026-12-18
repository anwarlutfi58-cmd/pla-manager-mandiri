package com.pla.manajermandiri.mesin;

/**
 * Pembaca boolean/range VP6 tulisan sendiri: probabilitas
 * 1..255 adalah peluang bit 0 (dibagi 256), bit polos peluang
 * setengah. Renormalisasi menggeser rentang sampai >= 128 dan
 * mengisi ulang kata kode 16 bit dari aliran.
 */
final class MesinVp6Boolean {
    private byte[] buf;
    private int pos;
    private int akhir;
    private int tinggi;
    private int bit; // negatif: sisa bit kata kode
    private long kata; // kata kode 32 bit tak bertanda

    void mulai(byte[] data, int awal, int panjang) {
        buf = data;
        pos = awal;
        akhir = awal + Math.max(0, panjang);
        tinggi = 255;
        bit = -16;
        kata = 0;
        for (int i = 0; i < 3; i++)
            kata = (kata << 8) | bacaByte();
    }

    private int bacaByte() {
        int v = pos < akhir && pos < buf.length ? buf[pos] & 0xFF : 0;
        pos++;
        return v;
    }

    boolean habis() {
        return pos >= akhir && bit >= 0;
    }

    private void normal() {
        int geser = 0;
        while ((tinggi << geser) < 128) geser++;
        tinggi <<= geser;
        kata = (kata << geser) & 0xFFFFFFFFL;
        bit += geser;
        if (bit >= 0 && pos < akhir) {
            int dua = (bacaByte() << 8) | bacaByte();
            kata = (kata | ((long) dua << bit)) & 0xFFFFFFFFL;
            bit -= 16;
        }
    }

    /** Bit dengan probabilitas peluang-nol p/256. */
    int prob(int p) {
        normal();
        int rendah = 1 + (((tinggi - 1) * p) >> 8);
        long batas = (long) rendah << 16;
        if (kata >= batas) {
            tinggi -= rendah;
            kata -= batas;
            return 1;
        }
        tinggi = rendah;
        return 0;
    }

    /** Bit polos peluang setengah. */
    int bit() {
        normal();
        int rendah = (tinggi + 1) >> 1;
        long batas = (long) rendah << 16;
        if (kata >= batas) {
            tinggi -= rendah;
            kata -= batas;
            return 1;
        }
        tinggi = rendah;
        return 0;
    }

    int bitN(int n) {
        int v = 0;
        while (n-- > 0) v = (v << 1) | bit();
        return v;
    }

    /** Nilai probabilitas baru: 7 bit digeser kiri, nol jadi 1. */
    int probBaru() {
        int v = bitN(7) << 1;
        return v + (v == 0 ? 1 : 0);
    }

    /**
     * Pohon keputusan VP56: simpul {lompat, indeksProb}, daun
     * nilai <= 0 berarti simbol -nilai. Bit 1 melompat sejauh
     * lompat, bit 0 maju satu simpul.
     */
    int pohon(int[][] pohon, int[] prob, int geserProb) {
        int i = 0;
        while (pohon[i][0] > 0) {
            if (prob(prob[geserProb + pohon[i][1]]) != 0)
                i += pohon[i][0];
            else
                i++;
        }
        return -pohon[i][0];
    }
}

/** Pembaca bit biasa MSB-pertama untuk koefisien Huffman VP6. */
final class MesinVp6Bit {
    private byte[] buf;
    private int posBit;
    private int akhirBit;

    void mulai(byte[] data, int awal, int panjang) {
        buf = data;
        posBit = awal * 8;
        akhirBit = (awal + Math.max(0, panjang)) * 8;
    }

    int sisa() {
        return akhirBit - posBit;
    }

    int bit() {
        int v = 0;
        if (posBit < akhirBit && posBit / 8 < buf.length)
            v = (buf[posBit / 8] >> (7 - (posBit & 7))) & 1;
        posBit++;
        return v;
    }

    int bitN(int n) {
        int v = 0;
        while (n-- > 0) v = (v << 1) | bit();
        return v;
    }
}
