package com.pla.manajermandiri.mesin;

import java.io.IOException;

/** Pembaca vint RAR5 / UINT64 7z dari larik byte. */
final class PembacaVintArsip {
    final byte[] b;
    int pos;
    final int akhir;

    PembacaVintArsip(byte[] b) { this(b, 0, b.length); }

    PembacaVintArsip(byte[] b, int pos, int akhir) {
        this.b = b; this.pos = pos; this.akhir = akhir;
    }

    int sisa() { return akhir - pos; }

    int byteBerikut() throws IOException {
        if (pos >= akhir)
            throw new IOException("Kepala arsip terpotong.");
        return b[pos++] & 0xFF;
    }

    byte[] ambil(int n) throws IOException {
        if (n < 0 || n > sisa())
            throw new IOException("Kepala arsip terpotong.");
        byte[] hasil = new byte[n];
        System.arraycopy(b, pos, hasil, 0, n);
        pos += n;
        return hasil;
    }

    /** Vint RAR5: 7 bit per byte, little-endian, bit tinggi = lanjut. */
    long vint() throws IOException {
        long nilai = 0;
        int geser = 0;
        while (true) {
            int c = byteBerikut();
            nilai |= (long) (c & 0x7F) << geser;
            if ((c & 0x80) == 0) return nilai;
            geser += 7;
            if (geser > 63)
                throw new IOException("Kepala arsip rusak (vint terlalu panjang).");
        }
    }

    /** UINT64 7z: bit tinggi byte pertama menandai byte tambahan. */
    long uint64() throws IOException {
        int pertama = byteBerikut();
        int topeng = 0x80;
        long nilai = 0;
        for (int i = 0; i < 8; i++) {
            if ((pertama & topeng) == 0) {
                nilai |= (long) (pertama & (topeng - 1)) << (8 * i);
                return nilai;
            }
            nilai |= (long) byteBerikut() << (8 * i);
            topeng >>= 1;
        }
        return nilai;
    }
}
