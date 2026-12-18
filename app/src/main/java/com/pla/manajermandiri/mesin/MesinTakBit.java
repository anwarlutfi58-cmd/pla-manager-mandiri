package com.pla.manajermandiri.mesin;

/**
 * Pembaca bit TAK tulisan sendiri: bit diambil LSB-dulu
 * dari tiap byte (aliran TAK little-endian), nilai dibaca
 * bit pertama sebagai bit terendah. CRC-24 TAK memakai
 * polinomial 0x864CFB dengan awal 0xB704CE; tiga byte CRC
 * tersimpan terbalik urutannya di berkas.
 */
final class MesinTakBit {
    final byte[] data;
    long bitPos;
    boolean galat;

    MesinTakBit(byte[] data, long bitPos) {
        this.data = data;
        this.bitPos = bitPos;
    }

    int bit() {
        long bytePos = bitPos / 8;
        int v = 0;
        if (bytePos < data.length) {
            v = (data[(int) bytePos] >> (int) (bitPos % 8)) & 1;
        } else {
            galat = true;
        }
        bitPos++;
        return v;
    }

    long bit(int jumlah) {
        long v = 0;
        for (int i = 0; i < jumlah; i++)
            v |= (long) bit() << i;
        return v;
    }

    int bitInt(int jumlah) {
        return (int) bit(jumlah);
    }

    int bitTanda(int jumlah) {
        int v = bitInt(jumlah);
        if (jumlah > 0 && (v & (1 << (jumlah - 1))) != 0)
            v -= 1 << jumlah;
        return v;
    }

    /** Unary berhenti di bit 1, paling banyak batas bit nol. */
    int unary(int batas) {
        int n = 0;
        while (n < batas && bit() == 0) n++;
        return n;
    }

    int esc4() {
        return bit() != 0 ? bitInt(4) + 1 : 0;
    }

    void sejajarByte() {
        bitPos = (bitPos + 7) / 8 * 8;
    }

    long posisiByte() {
        return bitPos / 8;
    }

    static int crc24(byte[] data, int mulai, int panjang) {
        int crc = 0xB704CE;
        for (int i = mulai; i < mulai + panjang; i++) {
            crc ^= (data[i] & 0xFF) << 16;
            for (int j = 0; j < 8; j++) {
                crc = (crc & 0x800000) != 0
                        ? ((crc << 1) ^ 0x864CFB) & 0xFFFFFF
                        : (crc << 1) & 0xFFFFFF;
            }
        }
        return crc;
    }

    /** Periksa CRC24 di akhir rentang (3 byte terakhir). */
    static boolean crcCocok(byte[] data, int mulai, int akhir) {
        if (akhir - mulai < 4 || akhir > data.length) return false;
        int hitung = crc24(data, mulai, akhir - mulai - 3);
        int simpan = (data[akhir - 3] & 0xFF)
                | ((data[akhir - 2] & 0xFF) << 8)
                | ((data[akhir - 1] & 0xFF) << 16);
        return hitung == simpan;
    }
}
