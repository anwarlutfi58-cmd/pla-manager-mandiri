package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;

/**
 * Pembaca bit aliran LZHAM tulisan sendiri: bit dibaca dari yang
 * paling berarti (MSB) lebih dulu, dan di aliran yang sama
 * berjalan arithmetic coder biner adaptif (probabilitas bit 0
 * berskala 2048, digeser 5 bit tiap simbol, renormalisasi per
 * byte bila panjang interval turun di bawah 2^24). Bit mentah,
 * kode Huffman, dan byte renormalisasi arithmetic semuanya
 * diambil berurutan dari satu aliran ini, persis urutan
 * penulisannya oleh enkoder LZHAM.
 */
final class LzhamBit {
    private final InputStream masuk;
    private long sisaMasuk; // -1 bila tidak diketahui
    private long penyanggaBit;
    private int jumlahBit;
    private int byteBantalan;
    private long nilaiArith;
    private long panjangArith;

    LzhamBit(InputStream masuk, long ukuranMasuk) {
        this.masuk = masuk;
        this.sisaMasuk = ukuranMasuk;
    }

    /** Satu byte aliran, atau bantalan nol terbatas di ujung. */
    private int byteBerikut() throws IOException {
        if (sisaMasuk == 0) return bantalan();
        int b = masuk.read();
        if (b < 0) return bantalan();
        if (sisaMasuk > 0) sisaMasuk--;
        return b;
    }

    private int bantalan() throws IOException {
        // Enkoder mengakhiri aliran dengan byte flush arithmetic,
        // jadi bantalan hanya boleh sedikit; lebih dari itu
        // berarti aliran terpotong/rusak.
        if (++byteBantalan > 8)
            throw new IOException("Aliran LZHAM terpotong "
                    + "(habis sebelum blok akhir).");
        return 0;
    }

    /** Ambil {@code n} bit (0..25) sebagai bilangan. */
    int ambil(int n) throws IOException {
        if (n == 0) return 0;
        while (jumlahBit < n) {
            penyanggaBit = (penyanggaBit << 8) | byteBerikut();
            jumlahBit += 8;
        }
        int geser = jumlahBit - n;
        int nilai = (int) ((penyanggaBit >>> geser)
                & ((1L << n) - 1));
        penyanggaBit &= geser == 0 ? 0 : (1L << geser) - 1;
        jumlahBit = geser;
        return nilai;
    }

    /**
     * Intip {@code n} bit berikutnya tanpa mengonsumsinya dan
     * tanpa bantalan: -1 bila aliran sungguhan tidak lagi
     * menyediakan sebanyak itu (bit yang sempat termuat tetap
     * di penyangga untuk dibaca biasa).
     */
    int intipTanpaBantalan(int n) throws IOException {
        while (jumlahBit < n) {
            if (sisaMasuk == 0) return -1;
            int b = masuk.read();
            if (b < 0) return -1;
            if (sisaMasuk > 0) sisaMasuk--;
            penyanggaBit = (penyanggaBit << 8) | b;
            jumlahBit += 8;
        }
        return (int) ((penyanggaBit >>> (jumlahBit - n))
                & ((1L << n) - 1));
    }

    /** Buang {@code n} bit yang sudah pasti ada di penyangga. */
    void buang(int n) {
        int geser = jumlahBit - n;
        penyanggaBit &= geser == 0 ? 0 : (1L << geser) - 1;
        jumlahBit = geser;
    }

    /** Buang bit sampai batas byte berikutnya. */
    void sejajarkanByte() throws IOException {
        int sisa = jumlahBit & 7;
        if (sisa != 0) ambil(sisa);
    }

    /**
     * Byte utuh yang masih tertahan di penyangga bit sesudah
     * sejajar byte, atau -1 bila tidak ada. Dipakai blok mentah:
     * byte-byte ini adalah awal isi bloknya.
     */
    int byteDariPenyangga() throws IOException {
        return jumlahBit >= 8 ? ambil(8) : -1;
    }

    /** Baca byte mentah langsung (penyangga bit harus kosong). */
    int bacaMentah(byte[] tujuan, int awal, int panjang)
            throws IOException {
        if (jumlahBit != 0)
            throw new IOException("Aliran LZHAM rusak (penyangga "
                    + "bit tidak kosong saat blok mentah).");
        int mau = panjang;
        if (sisaMasuk >= 0) mau = (int) Math.min(mau, sisaMasuk);
        if (mau <= 0) return -1;
        int n = masuk.read(tujuan, awal, mau);
        if (n > 0 && sisaMasuk > 0) sisaMasuk -= n;
        return n;
    }

    /** Byte aliran yang belum terbaca sama sekali. */
    long sisaBelumTerbaca() {
        return sisaMasuk;
    }

    /** Mulai arithmetic coder satu blok terkompresi. */
    void mulaiArith() throws IOException {
        nilaiArith = 0;
        for (int i = 0; i < 4; i++)
            nilaiArith = (nilaiArith << 8) | ambil(8);
        panjangArith = 0xFFFFFFFFL;
    }

    /**
     * Dekode satu bit dengan model adaptif {@code prob0[indeks]}
     * (probabilitas bit 0 dikali 2048), lalu perbarui modelnya.
     */
    int bitArith(int[] prob0, int indeks) throws IOException {
        while (panjangArith < 0x01000000L) {
            int c = ambil(8);
            nilaiArith = ((nilaiArith << 8) | c) & 0xFFFFFFFFL;
            panjangArith = (panjangArith << 8) & 0xFFFFFFFFL;
        }
        int prob = prob0[indeks];
        long batas = prob * (panjangArith >> 11);
        if (nilaiArith < batas) {
            prob0[indeks] = prob + ((2048 - prob) >> 5);
            panjangArith = batas;
            return 0;
        }
        prob0[indeks] = prob - (prob >> 5);
        nilaiArith -= batas;
        panjangArith -= batas;
        return 1;
    }
}
