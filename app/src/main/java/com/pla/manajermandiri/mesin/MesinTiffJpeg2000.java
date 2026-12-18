package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/** TIFF JPEG2000: codestream strip/ubin ke sampel mentah. */
final class MesinTiffJpeg2000 {
    private MesinTiffJpeg2000() {}

    static byte[] buka(byte[] data, int w, int h, int sampel,
            int bit, boolean le) throws Exception {
        // JPEG2000: strip/ubin berisi codestream/JP2.
        MesinJpeg2000.Hasil hj =
                MesinJpeg2000.dekodeKomponen(data);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int bitTulis = Math.max(1, bit);
        long penampung = 0;
        int bitIsi = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                for (int c = 0; c < sampel; c++) {
                    int v = 0;
                    if (c < hj.komponen.length
                            && x < hj.lebar && y < hj.tinggi)
                        v = hj.komponen[c][y * hj.lebar + x];
                    if (bitTulis == 8) {
                        o.write(v & 0xFF);
                    } else if (bitTulis == 16) {
                        if (le) {
                            o.write(v & 0xFF);
                            o.write((v >> 8) & 0xFF);
                        } else {
                            o.write((v >> 8) & 0xFF);
                            o.write(v & 0xFF);
                        }
                    } else if (bitTulis == 32) {
                        for (int k = 0; k < 4; k++)
                            o.write(le ? (v >> (k * 8)) & 0xFF
                                    : (v >> ((3 - k) * 8))
                                    & 0xFF);
                    } else {
                        long mask = bitTulis >= 64 ? -1L
                                : (1L << bitTulis) - 1;
                        penampung = (penampung << bitTulis)
                                | (v & mask);
                        bitIsi += bitTulis;
                        while (bitIsi >= 8) {
                            bitIsi -= 8;
                            o.write((int) (penampung
                                    >> bitIsi) & 0xFF);
                        }
                    }
                }
        if (bitIsi > 0)
            o.write((int) (penampung << (8 - bitIsi)) & 0xFF);
        return o.toByteArray();
            
    }
}
