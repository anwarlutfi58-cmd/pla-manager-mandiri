package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;

/** Pembaca bit LSB-dulu untuk aliran Brotli, terbatas ukuranMasuk. */
final class PembacaBitBrotli {
    private final InputStream masuk;
    private long sisaMasuk; // -1 bila tidak diketahui
    private final byte[] tampung = new byte[8192];
    private int posTampung;
    private int isiTampung;
    private long bitTampung;
    private int jumlahBit;
    private long totalBitDibaca;

    PembacaBitBrotli(InputStream masuk, long ukuranMasuk) {
        this.masuk = masuk;
        this.sisaMasuk = ukuranMasuk;
    }

    private int byteBerikut() throws IOException {
        if (posTampung >= isiTampung) {
            if (sisaMasuk == 0)
                throw new IOException("Aliran Brotli terpotong.");
            int mau = sisaMasuk > 0
                    ? (int) Math.min(tampung.length, sisaMasuk)
                    : tampung.length;
            isiTampung = masuk.read(tampung, 0, mau);
            if (isiTampung < 0)
                throw new IOException("Aliran Brotli terpotong.");
            if (sisaMasuk > 0) sisaMasuk -= isiTampung;
            posTampung = 0;
        }
        return tampung[posTampung++] & 0xFF;
    }

    /** Baca n bit (0..24) sebagai bilangan LSB-dulu. */
    int baca(int n) throws IOException {
        while (jumlahBit < n) {
            bitTampung |= (long) byteBerikut() << jumlahBit;
            jumlahBit += 8;
        }
        int hasil = n == 0 ? 0 : (int) (bitTampung & ((1L << n) - 1));
        bitTampung >>>= n;
        jumlahBit -= n;
        totalBitDibaca += n;
        return hasil;
    }

    int baca1() throws IOException {
        return baca(1);
    }

    /** Sejajarkan ke batas byte; bit pengisi harus nol. */
    void sejajarByte() throws IOException {
        int n = (int) ((8 - (totalBitDibaca & 7)) & 7);
        if (n > 0 && baca(n) != 0)
            throw new IOException("Bit pengisi Brotli bukan nol.");
    }

    /** Baca satu byte mentah; pemanggil harus sudah sejajar byte. */
    int bacaByteMentah() throws IOException {
        if (jumlahBit >= 8) {
            int hasil = (int) (bitTampung & 0xFF);
            bitTampung >>>= 8;
            jumlahBit -= 8;
            totalBitDibaca += 8;
            return hasil;
        }
        if (jumlahBit != 0)
            throw new IOException("Pembacaan byte Brotli tidak sejajar.");
        totalBitDibaca += 8;
        return byteBerikut();
    }

    void lewatiByte(long n) throws IOException {
        for (long i = 0; i < n; i++) bacaByteMentah();
    }
}
