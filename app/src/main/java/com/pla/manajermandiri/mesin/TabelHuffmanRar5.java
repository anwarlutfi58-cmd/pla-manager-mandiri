package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pembaca bit MSB-first dan tabel Huffman kanonis untuk blok RAR5.
 * Ditulis dari spesifikasi format: 430 panjang kode (306 utama,
 * 64 slot jarak, 16 jarak rendah, 44 panjang ulangan) yang dikirim
 * melalui pra-kode 20 simbol.
 */
final class TabelHuffmanRar5 {

    /** Pembaca bit dari data satu blok terkompresi. */
    static final class PembacaBit {
        private final byte[] data;
        private final int batasBit;
        private int posisiBit;

        PembacaBit(byte[] data, int batasBit) {
            this.data = data;
            this.batasBit = batasBit;
        }

        int posisi() {
            return posisiBit;
        }

        int batas() {
            return batasBit;
        }

        int ambil(int jumlah) throws IOException {
            if (jumlah < 0 || jumlah > 32 || posisiBit + jumlah > batasBit) {
                throw new IOException("Data RAR5 rusak: bit blok habis sebelum waktunya");
            }
            int nilai = 0;
            for (int i = 0; i < jumlah; i++) {
                int b = data[posisiBit >>> 3] & 0xFF;
                int bit = (b >>> (7 - (posisiBit & 7))) & 1;
                nilai = (nilai << 1) | bit;
                posisiBit++;
            }
            return nilai;
        }
    }

    private final int[] jumlahPerPanjang = new int[16];
    private final int[] simbolUrut;
    private final int panjangMaks;

    TabelHuffmanRar5(int[] panjangKode, int awal, int jumlah) throws IOException {
        long kraft = 0;
        int maks = 0;
        int terisi = 0;
        for (int i = 0; i < jumlah; i++) {
            int p = panjangKode[awal + i];
            if (p < 0 || p > 15) {
                throw new IOException("Data RAR5 rusak: panjang kode Huffman tidak sah");
            }
            if (p > 0) {
                jumlahPerPanjang[p]++;
                kraft += 1L << (15 - p);
                if (p > maks) maks = p;
                terisi++;
            }
        }
        if (kraft > (1L << 15)) {
            throw new IOException("Data RAR5 rusak: tabel Huffman melebihi ruang kode");
        }
        panjangMaks = maks;
        simbolUrut = new int[terisi];
        int[] tempat = new int[16];
        int jalan = 0;
        for (int p = 1; p <= 15; p++) {
            tempat[p] = jalan;
            jalan += jumlahPerPanjang[p];
        }
        for (int i = 0; i < jumlah; i++) {
            int p = panjangKode[awal + i];
            if (p > 0) simbolUrut[tempat[p]++] = i;
        }
    }

    int dekode(PembacaBit bit) throws IOException {
        if (panjangMaks == 0) {
            throw new IOException("Data RAR5 rusak: tabel Huffman kosong dipakai");
        }
        int kode = 0;
        int kodePertama = 0;
        int indeks = 0;
        for (int p = 1; p <= panjangMaks; p++) {
            kode = (kode << 1) | bit.ambil(1);
            int jumlah = jumlahPerPanjang[p];
            if (kode - kodePertama < jumlah) {
                return simbolUrut[indeks + (kode - kodePertama)];
            }
            indeks += jumlah;
            kodePertama = (kodePertama + jumlah) << 1;
        }
        throw new IOException("Data RAR5 rusak: kode Huffman tidak dikenal");
    }

    /**
     * Membaca 430 panjang kode tabel blok. Setiap tabel baru berdiri
     * sendiri dari basis nol, tidak delta terhadap tabel sebelumnya.
     */
    static int[] bacaTabel(PembacaBit bit) throws IOException {
        int[] praPanjang = new int[20];
        int terisi = 0;
        while (terisi < 20) {
            int n = bit.ambil(4);
            if (n == 15) {
                int z = bit.ambil(4);
                if (z == 0) {
                    praPanjang[terisi++] = 15;
                } else {
                    int nol = z + 2;
                    while (nol-- > 0 && terisi < 20) praPanjang[terisi++] = 0;
                }
            } else {
                praPanjang[terisi++] = n;
            }
        }
        TabelHuffmanRar5 pra = new TabelHuffmanRar5(praPanjang, 0, 20);
        int[] tabel = new int[430];
        int i = 0;
        while (i < 430) {
            int s = pra.dekode(bit);
            if (s < 16) {
                tabel[i++] = s;
            } else {
                int jumlah;
                int nilai;
                if (s == 16) {
                    jumlah = bit.ambil(3) + 3;
                    nilai = i > 0 ? tabel[i - 1] : 0;
                } else if (s == 17) {
                    jumlah = bit.ambil(7) + 11;
                    nilai = i > 0 ? tabel[i - 1] : 0;
                } else if (s == 18) {
                    jumlah = bit.ambil(3) + 3;
                    nilai = 0;
                } else if (s == 19) {
                    jumlah = bit.ambil(7) + 11;
                    nilai = 0;
                } else {
                    throw new IOException("Data RAR5 rusak: simbol pra-kode tidak sah");
                }
                if (jumlah > 430 - i + 138) {
                    throw new IOException("Data RAR5 rusak: ulangan panjang kode terlalu besar");
                }
                while (jumlah-- > 0 && i < 430) tabel[i++] = nilai;
            }
        }
        return tabel;
    }
}
