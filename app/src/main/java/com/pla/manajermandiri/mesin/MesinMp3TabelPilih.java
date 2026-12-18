package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/** Bagian MesinMp3: pemilih indeks bitrate/fs dan tabel Huffman.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinMp3, bukan layar/kelas tersendiri. */
abstract class MesinMp3TabelPilih extends MesinMp3Prototipe {
    static int indeksBitrate(int kbps) {
        int[] tabel = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        for (int i = 1; i < tabel.length; i++) if (tabel[i] == kbps) return i;
        throw new IllegalArgumentException("Bitrate MP3 tidak dikenal: " + kbps);
    }

    static int indeksFs(int fs) {
        if (fs == 44100) return 0;
        if (fs == 48000) return 1;
        if (fs == 32000) return 2;
        throw new IllegalArgumentException("Sample rate MP3 harus 32000, 44100, atau 48000");
    }

    static int linbitsTabel(int tabel) {
        int[] lin16 = {1, 2, 3, 4, 6, 8, 10, 13};
        int[] lin24 = {4, 5, 6, 7, 8, 9, 11, 13};
        if (tabel >= 16 && tabel <= 23) return lin16[tabel - 16];
        if (tabel >= 24 && tabel <= 31) return lin24[tabel - 24];
        return 0;
    }

    static int[] tabelHuffman(int tabel) {
        switch (tabel) {
            case 1: return HUFF1;
            case 2: return MesinMp3HuffmanTabelLain.HUFF2;
            case 5: return MesinMp3HuffmanTabelLain.HUFF5;
            case 7: return MesinMp3HuffmanTabelLain.HUFF7;
            case 8: return MesinMp3HuffmanTabelLain.HUFF8;
            case 10: return MesinMp3HuffmanTabelLain.HUFF10;
            case 11: return MesinMp3HuffmanTabelLain.HUFF11;
            case 13: return MesinMp3HuffmanTabelLain.HUFF13;
            case 3: return HUFF3;
            case 6: return HUFF6;
            case 9: return HUFF9;
            case 12: return HUFF12;
            case 15: return HUFF15;
            case 16: case 17: case 18: case 19:
            case 20: case 21: case 22: case 23: return HUFF16;
            default: return HUFF24; // 24..31
        }
    }
}
