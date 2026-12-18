package com.pla.manajermandiri.mesin;

import java.io.IOException;

/** Tabel Huffman kanonik RAR3: kode urut menurut (panjang, simbol). */
final class TabelHuffmanRar4 {
    private final int[] panjang;
    private final int[] jumlahPerPanjang = new int[16];
    private final int[] kodeAwal = new int[16];
    private final int[] simbolUrut;
    private final int panjangMaks;

    TabelHuffmanRar4(int[] panjang, int awal, int jumlah) throws IOException {
        this.panjang = new int[jumlah];
        int maks = 0;
        long kraft = 0;
        for (int i = 0; i < jumlah; i++) {
            int l = panjang[awal + i];
            if (l < 0 || l > 15) throw new IOException("Panjang kode Huffman RAR rusak");
            this.panjang[i] = l;
            if (l > 0) {
                jumlahPerPanjang[l]++;
                if (l > maks) maks = l;
                kraft += 1L << (15 - l);
            }
        }
        if (kraft > (1L << 15)) throw new IOException("Tabel Huffman RAR rusak");
        panjangMaks = maks;
        simbolUrut = new int[jumlah];
        int[] posisi = new int[16];
        int total = 0;
        for (int l = 1; l <= 15; l++) {
            posisi[l] = total;
            total += jumlahPerPanjang[l];
        }
        for (int s = 0; s < jumlah; s++) {
            int l = this.panjang[s];
            if (l > 0) simbolUrut[posisi[l]++] = s;
        }
        int kode = 0;
        int indeks = 0;
        for (int l = 1; l <= 15; l++) {
            kodeAwal[l] = kode;
            kode = (kode + jumlahPerPanjang[l]) << 1;
            indeks += jumlahPerPanjang[l];
        }
        if (indeks != total) throw new IOException("Tabel Huffman RAR rusak");
    }

    int dekode(PembacaBitRar4 bit) throws IOException {
        if (panjangMaks == 0) throw new IOException("Tabel Huffman RAR kosong");
        int kode = 0;
        int indeks = 0;
        for (int l = 1; l <= panjangMaks; l++) {
            kode = (kode << 1) | bit.baca(1);
            int selisih = kode - kodeAwal[l];
            if (selisih >= 0 && selisih < jumlahPerPanjang[l]) {
                return simbolUrut[indeks + selisih];
            }
            indeks += jumlahPerPanjang[l];
        }
        throw new IOException("Kode Huffman RAR rusak");
    }

    int panjangSimbol(int simbol) {
        return panjang[simbol];
    }
}
