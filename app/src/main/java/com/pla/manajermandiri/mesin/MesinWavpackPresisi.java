package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Presisi tambahan WavPack: integer di atas 24-bit dan float
 * 32-bit dipecah menjadi integer utama plus bit tambahan di
 * aliran WVX. Berkas ini membangunnya kembali, termasuk CRC
 * WVX-nya. Tanpa WVX (hibrida tanpa koreksi) hasilnya lossy
 * dan dibangun dari integer utamanya saja.
 */
final class MesinWavpackPresisi {
    private final byte[] b;
    private final int mulai, akhir;
    private int posisi;
    private final boolean bentukBaru;
    private final int crcTersimpan;
    private int crc = 0xFFFFFFFF;
    // Medan 5-bit bentuk WVX baru.
    private int lebarTerbesar, nolGeserMin, satuGeserMaks;

    MesinWavpackPresisi(byte[] b, int mulai, int panjang,
                        boolean bentukBaru, boolean apung)
            throws IOException {
        this.b = b;
        this.bentukBaru = bentukBaru;
        if (panjang < 4)
            throw new IOException("Aliran WVX WavPack terpotong");
        crcTersimpan = MesinDekodePcm.le32(b, mulai);
        this.mulai = mulai + 4;
        this.akhir = mulai + panjang;
        if (bentukBaru) {
            if (apung) {
                nolGeserMin = (int) bit(5);
                satuGeserMaks = (int) bit(5);
            } else {
                lebarTerbesar = (int) bit(5);
            }
        }
    }

    private int bit() throws IOException {
        int bytePos = mulai + posisi / 8;
        if (bytePos >= akhir)
            throw new IOException("Aliran WVX WavPack kehabisan data");
        int v = (b[bytePos] >> (posisi % 8)) & 1;
        posisi++;
        return v;
    }

    private long bit(int jumlah) throws IOException {
        long v = 0;
        for (int i = 0; i < jumlah; i++) v |= (long) bit() << i;
        return v;
    }

    void periksaCrc() throws IOException {
        if (crc != crcTersimpan)
            throw new IOException("Blok WavPack rusak (CRC WVX)");
    }

    /**
     * Bangun integer lebar dari integer utama x. info adalah
     * 4 byte ID_INT32_INFO; geserKepala diterapkan pemanggil.
     */
    int bangunInt32(int x, byte[] info, int infoMulai)
            throws IOException {
        int terkirim = info[infoMulai] & 0xFF;
        int nol = info[infoMulai + 1] & 0xFF;
        int satu = info[infoMulai + 2] & 0xFF;
        int salin = info[infoMulai + 3] & 0xFF;
        if (terkirim > 30)
            throw new IOException("Info int32 WavPack tidak masuk akal");
        int bitBaca = terkirim;
        if (bentukBaru && lebarTerbesar != 0) {
            int lebar = 32 - Integer.numberOfLeadingZeros(
                    x >= 0 ? x : ~x);
            if (lebar + terkirim > lebarTerbesar)
                bitBaca = Math.max(0, lebarTerbesar - lebar);
        }
        long bitTambahan = bitBaca == 0 ? 0 : bit(bitBaca);
        x = (x << terkirim) | (int) bitTambahan;
        if (nol != 0) x <<= nol;
        else if (satu != 0) x = ((x + 1) << satu) - 1;
        else if (salin != 0)
            x = ((x + (x & 1)) << salin) - (x & 1);
        crc = crc * 9 + (x & 0xFFFF) * 3 + ((x >> 16) & 0xFFFF);
        return x;
    }

    /** Tanpa WVX: bit terkirim hilang, semua medan jadi geser. */
    static int bangunInt32TanpaWvx(int x, byte[] info, int infoMulai,
                                   int[] geserKeluar) {
        int terkirim = info[infoMulai] & 0xFF;
        int nol = info[infoMulai + 1] & 0xFF;
        int satu = info[infoMulai + 2] & 0xFF;
        int salin = info[infoMulai + 3] & 0xFF;
        if (terkirim != 0) {
            geserKeluar[0] += terkirim + nol + satu + salin;
            return x;
        }
        if (nol != 0) return x << nol;
        if (satu != 0) return ((x + 1) << satu) - 1;
        if (salin != 0) return ((x + (x & 1)) << salin) - (x & 1);
        return x;
    }

    /**
     * Bangun float dari integer utama x. info adalah 4 byte
     * ID_FLOAT_INFO. Hasil dinormalkan ke skala penuh ±1
     * menurut float_norm_exp.
     */
    float bangunFloat(int x, byte[] info, int infoMulai)
            throws IOException {
        int bendera = info[infoMulai] & 0xFF;
        int geser = info[infoMulai + 1] & 0xFF;
        int eksponenMaks = info[infoMulai + 2] & 0xFF;
        int eksponenNorm = info[infoMulai + 3] & 0xFF;
        int tanda = 0, eksponen = 0, mantissa = 0;
        if (x == 0) {
            if ((bendera & 0x08) != 0) { // FLOAT_ZEROS_SENT
                if (bit() == 1) {
                    mantissa = (int) bit(23);
                    eksponen = eksponenMaks >= 25 ? (int) bit(8) : 0;
                    tanda = bit();
                } else if ((bendera & 0x10) != 0) {
                    tanda = bit();
                }
            }
        } else {
            tanda = x < 0 ? 1 : 0;
            long mag = (long) Math.abs(x) << geser;
            if (mag == 0x1000000L) {
                eksponen = 255;
                mantissa = bit() == 1 ? (int) bit(23) : 0;
            } else {
                eksponen = eksponenMaks;
                int sc = 0;
                while ((mag & 0x800000L) == 0 && eksponen > 0
                        && sc < 31) {
                    mag <<= 1;
                    eksponen--;
                    sc++;
                }
                mantissa = (int) (mag & 0x7FFFFFL);
                if (sc != 0) {
                    if ((bendera & 0x01) != 0) {
                        mantissa |= (1 << sc) - 1;
                    } else if ((bendera & 0x02) != 0) {
                        if (bit() == 1) mantissa |= (1 << sc) - 1;
                    } else if ((bendera & 0x04) != 0) {
                        int z = 0;
                        if (bentukBaru) {
                            if (satuGeserMaks != 0 && sc > satuGeserMaks)
                                z = sc - satuGeserMaks;
                            if (nolGeserMin > z)
                                z = Math.min(nolGeserMin, sc);
                        }
                        mantissa |= (int) bit(sc - z) << z;
                    }
                }
            }
        }
        crc = crc * 27 + mantissa * 9 + eksponen * 3 + tanda;
        float nilai = Float.intBitsToFloat(
                (tanda << 31) | (eksponen << 23) | mantissa);
        return (float) (nilai * Math.pow(2.0, 127 - eksponenNorm));
    }

    /** Tanpa WVX: float dibangun dari integer utamanya saja. */
    static float bangunFloatTanpaWvx(int x, byte[] info, int infoMulai) {
        int bendera = info[infoMulai] & 0xFF;
        int geser = info[infoMulai + 1] & 0xFF;
        int eksponen = info[infoMulai + 2] & 0xFF;
        int eksponenNorm = info[infoMulai + 3] & 0xFF;
        if (x == 0) return 0f;
        int tanda = x < 0 ? 1 : 0;
        long mag = (long) Math.abs(x) << geser;
        while (mag >= 0x1000000L && (mag & 0xF000000L) != 0) {
            mag >>= 1;
            eksponen++;
        }
        int sc = 0;
        while ((mag & 0x800000L) == 0 && eksponen > 0 && sc < 31) {
            mag <<= 1;
            eksponen--;
            sc++;
        }
        int mantissa = (int) (mag & 0x7FFFFFL);
        if (sc != 0 && (bendera & 0x01) != 0)
            mantissa |= (1 << sc) - 1;
        float nilai = Float.intBitsToFloat(
                (tanda << 31) | (eksponen << 23) | mantissa);
        return (float) (nilai * Math.pow(2.0, 127 - eksponenNorm));
    }
}
