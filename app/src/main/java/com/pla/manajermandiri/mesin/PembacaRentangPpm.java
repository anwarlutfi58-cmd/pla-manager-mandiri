package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Range decoder untuk model PPM: bentuk 7z (byte pertama nol,
 * normalisasi range) dan bentuk RAR (carry-less Subbotin,
 * low ikut digeser). Byte dibaca dari sumber bersama supaya
 * aliran paket RAR tetap satu posisi dengan pembaca bit LZ.
 */
final class PembacaRentangPpm {
    interface SumberByte {
        /** Byte berikutnya 0-255, atau -1 bila aliran habis. */
        int baca() throws IOException;
    }

    private final SumberByte sumber;
    private final boolean rar;
    private long low;
    private long code;
    private long range = 0xFFFFFFFFL;

    PembacaRentangPpm(SumberByte sumber, boolean rar) throws IOException {
        this.sumber = sumber;
        this.rar = rar;
        if (!rar && byteBerikut() != 0)
            throw new IOException("Aliran PPMd 7z rusak "
                    + "(byte pertama range coder bukan nol).");
        for (int i = 0; i < 4; i++)
            code = ((code << 8) | byteBerikut()) & 0xFFFFFFFFL;
        if (!rar && code == 0xFFFFFFFFL)
            throw new IOException("Aliran PPMd 7z rusak "
                    + "(code awal range coder penuh).");
    }

    private int byteBerikut() throws IOException {
        int b = sumber.baca();
        return b < 0 ? 0 : b & 0xFF;
    }

    private void normalisasi() throws IOException {
        if (rar) {
            while (true) {
                if (range == 0)
                    throw new IOException("Aliran PPM RAR rusak "
                            + "(range coder nol).");
                if (((low ^ ((low + range) & 0xFFFFFFFFL))
                        & 0xFFFFFFFFL) >= (1L << 24)) {
                    if (range >= (1L << 15)) return;
                    range = (-low) & 0x7FFF;
                }
                code = ((code << 8) | byteBerikut()) & 0xFFFFFFFFL;
                range = (range << 8) & 0xFFFFFFFFL;
                low = (low << 8) & 0xFFFFFFFFL;
            }
        } else {
            while (range < (1L << 24)) {
                if (range == 0)
                    throw new IOException("Aliran PPMd 7z rusak "
                            + "(range coder nol).");
                code = ((code << 8) | byteBerikut()) & 0xFFFFFFFFL;
                low = (low << 8) & 0xFFFFFFFFL;
                range = (range << 8) & 0xFFFFFFFFL;
            }
        }
    }

    /** Ambang count dari total frekuensi; range dibagi total. */
    long ambang(int total) throws IOException {
        if (total <= 0 || range < total)
            throw new IOException("Aliran PPM rusak "
                    + "(total frekuensi melebihi range).");
        range /= total;
        return ((code - low) & 0xFFFFFFFFL) / range;
    }

    /** Dekode interval [mulai, mulai+ukuran) dari ambang terakhir. */
    void dekode(int mulai, int ukuran) throws IOException {
        low = (low + (long) mulai * range) & 0xFFFFFFFFL;
        range = (range * ukuran) & 0xFFFFFFFFL;
        normalisasi();
    }

    /**
     * Dekode biner konteks satu state: true bila simbol cocok
     * (interval bawah sebesar prob/16384), false bila escape.
     */
    boolean biner(int prob) throws IOException {
        long langkah = range >> 14;
        long batas = langkah * prob;
        if (((code - low) & 0xFFFFFFFFL) >= batas) {
            low = (low + batas) & 0xFFFFFFFFL;
            range = rar ? (langkah * (16384 - prob)) & 0xFFFFFFFFL
                    : (range - batas) & 0xFFFFFFFFL;
            normalisasi();
            return false;
        }
        range = batas;
        normalisasi();
        return true;
    }
}
