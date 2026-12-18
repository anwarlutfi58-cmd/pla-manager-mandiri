package com.pla.manajermandiri.mesin;

import java.io.IOException;

/** Pembaca tabel Huffman dinamis blok LZ RAR3. */
final class PembacaTabelRar4 {
    static final class Hasil {
        final TabelHuffmanRar4[] tabel;
        final int[] panjangLama;
        Hasil(TabelHuffmanRar4[] tabel, int[] panjangLama) {
            this.tabel = tabel;
            this.panjangLama = panjangLama;
        }
    }

    /**
     * Baca tabel LZ dari aliran yang bit pertamanya (0 = LZ) sudah
     * terbaca atau belum. Bila {@code ujiSaja}, kembalikan null bila
     * Kraft tidak tepat 1, tanpa mengubah keadaan selain panjangLama
     * yang harus disimpan pemanggil.
     */
    static Hasil baca(PembacaBitRar4 b, boolean ujiSaja, int[] panjangLama)
            throws IOException {
        if (!ujiSaja) {
            // bit0 sudah dikonsumsi lewat AliranUlangBit; baca bit1 di sini
            // sebenarnya dilakukan di bawah sebagai bit pertama aliran ulang.
        }
        if (ujiSaja) b.baca(1); // bit0, belum terbaca pada uji
        int bit1 = b.baca(1);
        int[] bc = new int[20];
        int i = 0;
        while (i < 20) {
            int l = b.baca(4);
            if (l == 15) {
                int z = b.baca(4);
                if (z == 0) {
                    bc[i++] = 15;
                } else {
                    z += 2;
                    while (z-- > 0 && i < 20) bc[i++] = 0;
                }
            } else {
                bc[i++] = l;
            }
        }
        if (ujiSaja && !kraftTepat(bc, 0, 20)) return null;
        TabelHuffmanRar4 tabelBc = new TabelHuffmanRar4(bc, 0, 20);
        int[] panjang = new int[404];
        int terisi = 0;
        int sebelum = 0;
        while (terisi < 404) {
            int s = tabelBc.dekode(b);
            if (s < 16) {
                int v = bit1 == 1 ? (panjangLama[terisi] + s) & 15 : s;
                panjang[terisi++] = v;
                sebelum = v;
            } else if (s == 16) {
                int n = b.baca(3) + 3;
                for (int k = 0; k < n && terisi < 404; k++) panjang[terisi++] = sebelum;
            } else if (s == 17) {
                int n = b.baca(7) + 11;
                for (int k = 0; k < n && terisi < 404; k++) panjang[terisi++] = sebelum;
            } else if (s == 18) {
                int n = b.baca(3) + 3;
                for (int k = 0; k < n && terisi < 404; k++) panjang[terisi++] = 0;
            } else if (s == 19) {
                int n = b.baca(7) + 11;
                for (int k = 0; k < n && terisi < 404; k++) panjang[terisi++] = 0;
            } else {
                throw new IOException("Simbol panjang tabel RAR rusak");
            }
        }
        if (ujiSaja) {
            if (!kraftTepat(panjang, 0, 299) || !kraftTepat(panjang, 299, 60)
                    || !kraftTepat(panjang, 359, 17) || !kraftTepat(panjang, 376, 28)) {
                return null;
            }
            return new Hasil(new TabelHuffmanRar4[0], panjangLama);
        }
        return new Hasil(new TabelHuffmanRar4[]{
                new TabelHuffmanRar4(panjang, 0, 299),
                new TabelHuffmanRar4(panjang, 299, 60),
                new TabelHuffmanRar4(panjang, 359, 17),
                new TabelHuffmanRar4(panjang, 376, 28)}, panjang);
    }

    private static boolean kraftTepat(int[] panjang, int awal, int jumlah) {
        long kraft = 0;
        for (int i = 0; i < jumlah; i++) {
            int l = panjang[awal + i];
            if (l > 0) kraft += 1L << (15 - l);
        }
        return kraft == (1L << 15);
    }

}
