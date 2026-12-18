package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pembaca bit, pengurai mantissa berkelompok, dan IMDCT AC-3
 * tulisan sendiri. IMDCT mengikuti persamaan A/52 untuk blok
 * panjang 512 dan dua blok pendek 256, termasuk jendela dan
 * overlap-add.
 */
final class MesinAc3Sintesis {
    private MesinAc3Sintesis() {}

    static final class Bit {
        private final byte[] data;
        private final int akhirBit;
        private int posisiBit;

        Bit(byte[] data, int mulaiByte, int akhirByte) {
            this.data = data;
            this.posisiBit = mulaiByte * 8;
            this.akhirBit = akhirByte * 8;
        }

        int baca(int jumlah) throws IOException {
            if (jumlah < 0 || posisiBit + jumlah > akhirBit)
                throw new IOException("Bingkai AC-3 terpotong");
            int nilai = 0;
            for (int i = 0; i < jumlah; i++) {
                int bit = (data[posisiBit >> 3]
                        >> (7 - (posisiBit & 7))) & 1;
                nilai = (nilai << 1) | bit;
                posisiBit++;
            }
            return nilai;
        }

        void lewati(int jumlah) throws IOException {
            if (jumlah < 0 || posisiBit + jumlah > akhirBit)
                throw new IOException("Bingkai AC-3 terpotong");
            posisiBit += jumlah;
        }
    }

    /** Mantissa bap 1/2/4 berkelompok lintas set eksponen. */
    static final class Mantissa {
        private final double[] antre1 = new double[3];
        private final double[] antre2 = new double[3];
        private final double[] antre4 = new double[2];
        private int sisa1, sisa2, sisa4;
        private int posisi1, posisi2, posisi4;

        double baca(Bit bit, int bap) throws IOException {
            switch (bap) {
                case 0:
                    return 0;
                case 1:
                    if (sisa1 == 0) {
                        int kode = bit.baca(5);
                        if (kode > 26)
                            throw new IOException(
                                    "Grup mantissa AC-3 tidak sah");
                        antre1[0] = (kode / 9 - 1) * (2.0 / 3.0);
                        antre1[1] = ((kode % 9) / 3 - 1) * (2.0 / 3.0);
                        antre1[2] = (kode % 3 - 1) * (2.0 / 3.0);
                        sisa1 = 3;
                        posisi1 = 0;
                    }
                    sisa1--;
                    return antre1[posisi1++];
                case 2:
                    if (sisa2 == 0) {
                        int kode = bit.baca(7);
                        if (kode > 124)
                            throw new IOException(
                                    "Grup mantissa AC-3 tidak sah");
                        antre2[0] = (kode / 25 - 2) * (2.0 / 5.0);
                        antre2[1] = ((kode % 25) / 5 - 2) * (2.0 / 5.0);
                        antre2[2] = (kode % 5 - 2) * (2.0 / 5.0);
                        sisa2 = 3;
                        posisi2 = 0;
                    }
                    sisa2--;
                    return antre2[posisi2++];
                case 3:
                    return (bit.baca(3) - 3) * (2.0 / 7.0);
                case 4:
                    if (sisa4 == 0) {
                        int kode = bit.baca(7);
                        if (kode > 120)
                            throw new IOException(
                                    "Grup mantissa AC-3 tidak sah");
                        antre4[0] = (kode / 11 - 5) * (2.0 / 11.0);
                        antre4[1] = (kode % 11 - 5) * (2.0 / 11.0);
                        sisa4 = 2;
                        posisi4 = 0;
                    }
                    sisa4--;
                    return antre4[posisi4++];
                case 5:
                    return (bit.baca(4) - 7) * (2.0 / 15.0);
                default: {
                    int bitMantissa = bap == 14 ? 14
                            : bap == 15 ? 16 : bap - 1;
                    int kode = bit.baca(bitMantissa);
                    if (kode >= (1 << (bitMantissa - 1)))
                        kode -= 1 << bitMantissa;
                    return kode / (double) (1 << (bitMantissa - 1));
                }
            }
        }
    }

    private static final double[] COS_PANJANG = new double[512 * 256];
    private static final double[] COS_PENDEK = new double[256 * 128];

    static {
        for (int n = 0; n < 512; n++)
            for (int k = 0; k < 256; k++)
                COS_PANJANG[n * 256 + k] = Math.cos(
                        (2 * Math.PI / 512.0)
                                * (n + 128.5) * (k + 0.5));
        for (int n = 0; n < 256; n++)
            for (int k = 0; k < 128; k++)
                COS_PENDEK[n * 128 + k] = Math.cos(
                        (2 * Math.PI / 256.0)
                                * (n + 64.5) * (k + 0.5));
    }

    /**
     * Satu blok 256 koefisien menjadi 256 sampel PCM.
     * tunda[256] menyimpan paruh kedua blok sebelumnya.
     * Persamaan IMDCT A/52 dihitung langsung dengan tabel
     * cosinus yang dibuat sekali; tanda dan skala -2 untuk
     * blok panjang dan -4 untuk blok pendek dibuktikan
     * lawan keluaran ffmpeg (korelasi 1,000000).
     */
    static float[] imdct(double[] koef, boolean blokPendek,
                         double[] tunda) {
        double[] x = new double[512];
        float[] w = MesinAc3Tabel.JENDELA;
        if (!blokPendek) {
            for (int n = 0; n < 512; n++) {
                double jumlah = 0;
                int dasar = n * 256;
                for (int k = 0; k < 256; k++)
                    jumlah += koef[k] * COS_PANJANG[dasar + k];
                double jendela = n < 256 ? w[n] : w[511 - n];
                x[n] = -2.0 * jumlah * jendela;
            }
        } else {
            for (int half = 0; half < 2; half++) {
                for (int n = 0; n < 256; n++) {
                    double jumlah = 0;
                    int dasar = n * 128;
                    for (int k = 0; k < 128; k++)
                        jumlah += koef[half + 2 * k]
                                * COS_PENDEK[dasar + k];
                    double jendela = n < 128 ? w[2 * n]
                            : w[511 - 2 * n];
                    x[half * 256 + n] = -4.0 * jumlah * jendela;
                }
            }
        }
        float[] keluar = new float[256];
        for (int n = 0; n < 256; n++) {
            keluar[n] = (float) (x[n] + tunda[n]);
            tunda[n] = x[256 + n];
        }
        return keluar;
    }
}
