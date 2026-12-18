package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pembaca bitstream Zstandard yang dibaca mundur (FSE dan Huffman).
 *
 * Bit ditulis penyandi maju LSB-dulu, lalu satu bit 1 penanda akhir dan
 * nol pengisi sampai batas byte. Dekoder membaca bit dari yang terakhir
 * ditulis ke yang pertama. Nilai n-bit yang dibaca mundur tersusun dengan
 * bit pertama terbaca sebagai bit paling berarti, sehingga nilai aslinya
 * kembali utuh.
 */
final class ZstdBitTerbalik {
    private final byte[] data;
    private final int awal;
    private int indeksByte;   // byte yang sedang dibaca, bergerak mundur
    private int bitBerikut;   // posisi bit berikutnya di byte itu (7..0)
    private int sisaBit;

    ZstdBitTerbalik(byte[] data, int awal, int panjang) throws IOException {
        this.data = data;
        this.awal = awal;
        if (panjang <= 0) {
            indeksByte = awal - 1;
            bitBerikut = -1;
            sisaBit = 0;
            return;
        }
        int terakhir = data[awal + panjang - 1] & 0xFF;
        if (terakhir == 0) {
            throw new IOException("Bitstream Zstandard rusak: byte terakhir nol");
        }
        int bitPenanda = 31 - Integer.numberOfLeadingZeros(terakhir);
        indeksByte = awal + panjang - 1;
        bitBerikut = bitPenanda - 1;
        if (bitBerikut < 0 && indeksByte > awal) {
            indeksByte--;
            bitBerikut = 7;
        }
        sisaBit = (panjang - 1) * 8 + bitPenanda;
    }

    int sisaBit() {
        return sisaBit;
    }

    /** Baca satu bit; pemanggil memastikan sisaBit() > 0. */
    int bacaBit() {
        int bit = (data[indeksByte] >> bitBerikut) & 1;
        sisaBit--;
        bitBerikut--;
        if (bitBerikut < 0 && indeksByte > awal) {
            indeksByte--;
            bitBerikut = 7;
        }
        return bit;
    }

    /** Baca nilai n bit (0..31). Bit yang kurang dianggap rusak. */
    int baca(int n) throws IOException {
        if (n == 0) {
            return 0;
        }
        if (n > sisaBit) {
            throw new IOException("Bitstream Zstandard terpotong");
        }
        int nilai = 0;
        for (int i = 0; i < n; i++) {
            nilai = (nilai << 1) | bacaBit();
        }
        return nilai;
    }

    /** Seperti baca, tetapi untuk nilai sampai 31 bit dikembalikan long. */
    long bacaPanjang(int n) throws IOException {
        if (n == 0) {
            return 0;
        }
        if (n > sisaBit) {
            throw new IOException("Bitstream Zstandard terpotong");
        }
        long nilai = 0;
        for (int i = 0; i < n; i++) {
            nilai = (nilai << 1) | bacaBit();
        }
        return nilai;
    }

    /**
     * Intip n bit berikutnya tanpa menghabiskannya. Bila bit tersisa
     * kurang dari n, kekurangannya diisi nol di sisi bawah (untuk tabel
     * Huffman di ujung aliran).
     */
    int intip(int n) {
        int nilai = 0;
        int idx = indeksByte;
        int bit = bitBerikut;
        int sisa = sisaBit;
        for (int i = 0; i < n; i++) {
            nilai <<= 1;
            if (sisa > 0) {
                nilai |= (data[idx] >> bit) & 1;
                sisa--;
                bit--;
                if (bit < 0 && idx > awal) {
                    idx--;
                    bit = 7;
                }
            }
        }
        return nilai;
    }

    /** Buang n bit yang sudah diintip. */
    void buang(int n) throws IOException {
        if (n > sisaBit) {
            throw new IOException("Bitstream Zstandard terpotong");
        }
        for (int i = 0; i < n; i++) {
            bacaBit();
        }
    }
}
