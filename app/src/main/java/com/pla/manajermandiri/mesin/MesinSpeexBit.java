package com.pla.manajermandiri.mesin;

/**
 * Pembaca bit Speex: bit dibaca MSB dulu dari paket Ogg,
 * sesuai format Speex (spesifikasi terbuka). Membaca melewati
 * akhir paket menghasilkan bit 1 (bantalan paket Speex memang
 * bit 0 lalu bit-bit 1, yang terbaca sebagai terminator).
 */
final class MesinSpeexBit {
    private final byte[] data;
    private int posisiBit;

    MesinSpeexBit(byte[] data) {
        this.data = data;
    }

    int sisa() {
        return data.length * 8 - posisiBit;
    }

    /** Baca n bit (1..16) sebagai bilangan tak bertanda. */
    int baca(int n) {
        int v = 0;
        for (int i = 0; i < n; i++) {
            int bit = 1;
            int bytePos = posisiBit >> 3;
            if (bytePos < data.length)
                bit = (data[bytePos] >> (7 - (posisiBit & 7))) & 1;
            v = (v << 1) | bit;
            posisiBit++;
        }
        return v;
    }

    /** Intip n bit berikutnya tanpa menggeser posisi. */
    int intip(int n) {
        int simpan = posisiBit;
        int v = baca(n);
        posisiBit = simpan;
        return v;
    }

    void lewati(int n) {
        posisiBit += n;
    }
}
