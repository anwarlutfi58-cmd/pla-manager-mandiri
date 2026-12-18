package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Bagian MesinFlac: CRC-8 dan CRC-16 frame FLAC.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinFlac, bukan kelas tersendiri. */
abstract class MesinFlacCrc extends MesinFlacDasar {

    // ---------- CRC FLAC ----------

    static final int[] TABEL_CRC8 = buatTabelCrc8();
    static int[] buatTabelCrc8() {
        int[] t = new int[256];
        for (int i = 0; i < 256; i++) {
            int c = i;
            for (int j = 0; j < 8; j++)
                c = (c & 0x80) != 0 ? ((c << 1) ^ 0x07) & 0xFF : (c << 1) & 0xFF;
            t[i] = c;
        }
        return t;
    }
    static int crc8(byte[] b, int panjang) {
        int c = 0;
        for (int i = 0; i < panjang; i++) c = TABEL_CRC8[c ^ (b[i] & 0xFF)];
        return c;
    }

    static final int[] TABEL_CRC16 = buatTabelCrc16();
    static int[] buatTabelCrc16() {
        int[] t = new int[256];
        for (int i = 0; i < 256; i++) {
            int c = i << 8;
            for (int j = 0; j < 8; j++)
                c = (c & 0x8000) != 0 ? ((c << 1) ^ 0x8005) & 0xFFFF : (c << 1) & 0xFFFF;
            t[i] = c;
        }
        return t;
    }
    static int crc16(byte[] b, int panjang) {
        int c = 0;
        for (int i = 0; i < panjang; i++)
            c = ((c << 8) ^ TABEL_CRC16[((c >> 8) ^ b[i]) & 0xFF]) & 0xFFFF;
        return c;
    }
}
