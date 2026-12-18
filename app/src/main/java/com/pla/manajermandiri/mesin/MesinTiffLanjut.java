package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/**
 * Lanjutan TIFF: prediktor 3 (float) dan kompresi
 * ThunderScan 4-bit (32809).
 */
final class MesinTiffLanjut {
    private MesinTiffLanjut() {}

    /**
     * Prediktor 3: tiap baris byte dikumulatifkan dengan
     * langkah jumlah sampel, lalu bidang byte (paling
     * signifikan dulu) ditranspos kembali ke sampel.
     */
    static byte[] prediktor3(byte[] data, int w, int h, int sampel,
            int bytePerSampel, boolean le) {
        int wc = w * sampel;
        int byteBaris = wc * bytePerSampel;
        byte[] hasil = new byte[data.length];
        for (int y = 0; y < h; y++) {
            int awal = y * byteBaris;
            if (awal >= data.length) break;
            byte[] baris = Arrays.copyOfRange(data, awal,
                    Math.min(data.length, awal + byteBaris));
            for (int i = sampel; i < baris.length; i++)
                baris[i] = (byte) (baris[i] + baris[i - sampel]);
            for (int i = 0; i < wc; i++)
                for (int bidang = 0; bidang < bytePerSampel; bidang++) {
                    int sumber = bidang * wc + i;
                    if (sumber >= baris.length) continue;
                    int k = le ? bytePerSampel - 1 - bidang : bidang;
                    int tujuan = awal + i * bytePerSampel + k;
                    if (tujuan < hasil.length)
                        hasil[tujuan] = baris[sumber];
                }
        }
        return hasil;
    }

    private static final int[] DELTA2 = {0, 1, 0, -1};
    private static final int[] DELTA3 = {0, 1, 2, 3, 0, -3, -2, -1};

    /**
     * ThunderScan: byte = kode 2-bit + data 6-bit.
     * 00 run piksel terakhir, 01 tiga delta 2-bit,
     * 10 dua delta 3-bit, 11 piksel mentah 4-bit.
     * Kode delta 2 (2-bit) / 4 (3-bit) berarti lewati.
     * Hasil nibble kemas MSB dulu, sejajar per baris.
     */
    static byte[] thunderScan(byte[] data, int w, int h) {
        int byteBaris = (w + 1) / 2;
        byte[] hasil = new byte[byteBaris * h];
        int piksel = 0, maks = w * h, terakhir = 0;
        for (int i = 0; i < data.length && piksel < maks; i++) {
            int n = data[i] & 0xFF;
            switch (n & 0xC0) {
                case 0x00: { // run
                    int jumlah = n & 0x3F;
                    for (int k = 0; k < jumlah && piksel < maks; k++)
                        piksel = taruh(hasil, w, byteBaris, piksel,
                                terakhir);
                    break;
                }
                case 0x40: // tiga delta 2-bit
                    for (int geser = 4; geser >= 0; geser -= 2) {
                        int d = (n >> geser) & 3;
                        if (d == 2 || piksel >= maks) continue;
                        terakhir = (terakhir + DELTA2[d]) & 0xF;
                        piksel = taruh(hasil, w, byteBaris, piksel,
                                terakhir);
                    }
                    break;
                case 0x80: // dua delta 3-bit
                    for (int geser = 3; geser >= 0; geser -= 3) {
                        int d = (n >> geser) & 7;
                        if (d == 4 || piksel >= maks) continue;
                        terakhir = (terakhir + DELTA3[d]) & 0xF;
                        piksel = taruh(hasil, w, byteBaris, piksel,
                                terakhir);
                    }
                    break;
                default: // mentah
                    terakhir = n & 0xF;
                    piksel = taruh(hasil, w, byteBaris, piksel, terakhir);
                    break;
            }
        }
        return hasil;
    }

    private static int taruh(byte[] hasil, int w, int byteBaris,
            int piksel, int nilai) {
        int x = piksel % w, y = piksel / w;
        int idx = y * byteBaris + x / 2;
        if ((x & 1) == 0) hasil[idx] |= (byte) (nilai << 4);
        else hasil[idx] |= (byte) nilai;
        return piksel + 1;
    }
}
