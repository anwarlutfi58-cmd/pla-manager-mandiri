package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;

/** Pembaca bit MSB-first untuk aliran terkompresi RAR4. */
final class PembacaBitRar4 {
    private final InputStream masuk;
    private long sisaPaket;
    private long penampung;
    private int jumlahBit;
    private long totalBitTerbaca;

    PembacaBitRar4(InputStream masuk, long ukuranPaket) {
        this.masuk = masuk;
        this.sisaPaket = ukuranPaket;
    }

    /** Pembaca lanjutan dengan sisa bit kepala blok yang sudah terbaca. */
    PembacaBitRar4(InputStream masuk, long ukuranPaket,
            int bitAwal, int jumlahBitAwal) {
        this.masuk = masuk;
        this.sisaPaket = ukuranPaket;
        this.penampung = bitAwal;
        this.jumlahBit = jumlahBitAwal;
    }

    InputStream aliran() {
        return masuk;
    }

    long sisaPaket() {
        return sisaPaket;
    }

    /**
     * Byte mentah berikutnya dari paket yang sama, untuk range
     * decoder PPM. Harus dipanggil saat sejajar byte.
     */
    int byteMentah() throws IOException {
        if (jumlahBit != 0)
            throw new IOException("Pembaca bit RAR tidak sejajar byte");
        if (sisaPaket <= 0) return -1;
        int b = masuk.read();
        if (b < 0) throw new IOException("Data RAR terpotong");
        sisaPaket--;
        return b;
    }

    int baca(int n) throws IOException {
        if (n == 0) return 0;
        while (jumlahBit < n) {
            int b = 0;
            if (sisaPaket > 0) {
                b = masuk.read();
                if (b < 0) throw new IOException("Data RAR terpotong");
                sisaPaket--;
            }
            penampung = (penampung << 8) | (b & 0xffL);
            jumlahBit += 8;
        }
        jumlahBit -= n;
        totalBitTerbaca += n;
        int nilai = (int) ((penampung >>> jumlahBit) & ((1L << n) - 1L));
        if (jumlahBit == 0) penampung = 0;
        else penampung &= (1L << jumlahBit) - 1L;
        return nilai;
    }

    void sejajarkanByte() throws IOException {
        int sisa = jumlahBit % 8;
        if (sisa != 0) baca(sisa);
    }

    long sisaBitPaket() {
        return sisaPaket * 8L + jumlahBit;
    }

    long totalBitTerbaca() {
        return totalBitTerbaca;
    }

    /** Buang sisa byte paket yang belum terbaca dari aliran masuk. */
    void buangSisa() throws IOException {
        byte[] buf = new byte[8192];
        while (sisaPaket > 0) {
            int n = masuk.read(buf, 0, (int) Math.min(buf.length, sisaPaket));
            if (n < 0) throw new IOException("Data RAR terpotong");
            sisaPaket -= n;
        }
        jumlahBit = 0;
        penampung = 0;
    }
}
