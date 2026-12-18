package com.pla.manajermandiri.mesin;

/**
 * Bagian LSF (MPEG-2/2.5) dekoder Layer III tulisan sendiri:
 * batas band scalefactor laju rendah (ISO/IEC 13818-3 Tabel
 * B.2; 11,025/12 kHz memakai band 16 kHz dan 8 kHz bandnya
 * sendiri, mengikuti pembacaan LAME/mpg123 karena MPEG-2.5
 * bukan standar ISO), pembacaan scalefactor empat partisi
 * dari scalefac_compress 9 bit (termasuk tabel khusus kanal
 * kanan intensitas dan preflag turunan), dan faktor stereo
 * intensitas LSF.
 */
class MesinDekodeMp3Lsf extends MesinMp3HuffmanKuantisasi {
    MesinDekodeMp3Lsf() {}

    /** Pembaca bit MSB-first untuk info samping dan data utama. */
    static final class PembacaBit {
        final byte[] b;
        int posBit;
        final int akhirBit;

        PembacaBit(byte[] b, int mulaiByte, int panjangByte) {
            this.b = b;
            posBit = mulaiByte * 8;
            akhirBit = (mulaiByte + panjangByte) * 8;
        }

        int baca(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                v <<= 1;
                if (posBit < akhirBit && posBit / 8 < b.length)
                    v |= (b[posBit / 8] >> (7 - posBit % 8)) & 1;
                posBit++;
            }
            return v;
        }
    }

    /** Satu granule Layer III: info samping, scalefactor, garis. */
    static final class Granul {
        int part23, bigValues, gain, kompresSf, jendela, tipeBlok;
        boolean campur;
        final int[] tabel = new int[3];
        final int[] subGain = new int[3];
        int region0, region1, preflag, skalaSf, count1Pilih;
        final int[] sfPanjang = new int[22];
        final int[][] sfPendek = new int[13][3];
        final int[] sfSlenPanjang = new int[22];
        final int[][] sfSlenPendek = new int[13][3];
        boolean lsf;
        final int[] is = new int[576];
        final double[] xr = new double[576];
    }

    // Batas band panjang LSF: 22050/16000/11025/12000, 24000, 8000.
    private static final int[] PANJANG_22050 = {0, 6, 12, 18, 24, 30,
            36, 44, 54, 66, 80, 96, 116, 140, 168, 200, 238, 284,
            336, 396, 464, 522, 576};
    private static final int[] PANJANG_24000 = {0, 6, 12, 18, 24, 30,
            36, 44, 54, 66, 80, 96, 114, 136, 162, 194, 232, 278,
            332, 394, 464, 540, 576};
    private static final int[] PANJANG_8000 = {0, 12, 24, 36, 48, 60,
            72, 88, 108, 132, 160, 192, 232, 280, 336, 400, 476,
            566, 568, 570, 572, 574, 576};
    // Batas band pendek LSF (per jendela, garis = batas x 3).
    private static final int[] PENDEK_22050 = {0, 4, 8, 12, 18, 24,
            32, 42, 56, 74, 100, 132, 174, 192};
    private static final int[] PENDEK_24000 = {0, 4, 8, 12, 18, 26,
            36, 48, 62, 80, 104, 136, 180, 192};
    private static final int[] PENDEK_16000 = {0, 4, 8, 12, 18, 26,
            36, 48, 62, 80, 104, 134, 174, 192};
    private static final int[] PENDEK_8000 = {0, 8, 16, 24, 36, 52,
            72, 96, 124, 160, 162, 164, 166, 192};

    static int[] batasPanjang(int fs) {
        switch (fs) {
            case 44100: return BATAS_BAND[0];
            case 48000: return BATAS_BAND[1];
            case 32000: return BATAS_BAND[2];
            case 24000: return PANJANG_24000;
            case 8000: return PANJANG_8000;
            default: return PANJANG_22050;
        }
    }

    static int[] batasPendek(int fs) {
        switch (fs) {
            case 44100: case 32000:
                return MesinDekodeMp3.BATAS_PENDEK[0];
            case 48000: return MesinDekodeMp3.BATAS_PENDEK[1];
            case 22050: return PENDEK_22050;
            case 24000: return PENDEK_24000;
            case 8000: return PENDEK_8000;
            default: return PENDEK_16000;
        }
    }

    /** Garis awal bagian pendek blok campuran: 36, di 8 kHz 72. */
    static int garisCampur(int fs) {
        return fs == 8000 ? 72 : 36;
    }

    // Jumlah scalefactor per partisi: [tabel][panjang/pendek/campur].
    private static final int[][][] PARTISI = {
            {{6, 5, 5, 5}, {9, 9, 9, 9}, {6, 9, 9, 9}},
            {{6, 5, 7, 3}, {9, 9, 12, 6}, {6, 9, 12, 6}},
            {{11, 10, 0, 0}, {18, 18, 0, 0}, {15, 18, 0, 0}},
            {{7, 7, 7, 0}, {12, 12, 12, 0}, {6, 15, 12, 0}},
            {{6, 6, 6, 3}, {12, 9, 9, 6}, {6, 12, 9, 6}},
            {{8, 8, 5, 0}, {15, 12, 9, 0}, {6, 18, 9, 0}}};

    /**
     * Baca scalefactor LSF satu granule. Kanal kanan stereo
     * intensitas memakai separuh scalefac_compress dan tabel
     * partisi 3-5; posisi intensitasnya tersimpan di tempat
     * scalefactor, dan lebar bitnya dicatat untuk mengenali
     * posisi terlarang (nilai terbesar yang muat).
     */
    static void bacaScalefactor(PembacaBit pb,
                                Granul g,
                                boolean kananIntensitas) {
        int c = g.kompresSf;
        int[] slen = new int[4];
        int tabel;
        g.preflag = 0;
        if (kananIntensitas) {
            int c2 = c / 2;
            if (c2 < 180) {
                slen[0] = c2 / 36;
                slen[1] = (c2 % 36) / 6;
                slen[2] = (c2 % 36) % 6;
                tabel = 3;
            } else if (c2 < 244) {
                int d = c2 - 180;
                slen[0] = d >> 4;
                slen[1] = (d % 16) >> 2;
                slen[2] = d % 4;
                tabel = 4;
            } else {
                int d = c2 - 244;
                slen[0] = d / 3;
                slen[1] = d % 3;
                tabel = 5;
            }
        } else if (c < 400) {
            slen[0] = (c >> 4) / 5;
            slen[1] = (c >> 4) % 5;
            slen[2] = (c % 16) >> 2;
            slen[3] = c % 4;
            tabel = 0;
        } else if (c < 500) {
            int d = c - 400;
            slen[0] = (d >> 2) / 5;
            slen[1] = (d >> 2) % 5;
            slen[2] = d % 4;
            tabel = 1;
        } else {
            int d = c - 500;
            slen[0] = d / 3;
            slen[1] = d % 3;
            tabel = 2;
            g.preflag = 1;
        }
        boolean pendek = g.jendela == 1 && g.tipeBlok == 2;
        if (pendek) g.preflag = 0;
        int jenis = !pendek ? 0 : g.campur ? 2 : 1;
        int[] jumlah = PARTISI[tabel][jenis];
        // Urutan nilai yang tersimpan: (band, jendela); jendela -1
        // berarti band panjang.
        int[][] urutan = new int[40][2];
        int n = 0;
        if (!pendek) {
            for (int sfb = 0; sfb < 21; sfb++) urutan[n++] =
                    new int[]{sfb, -1};
        } else if (g.campur) {
            for (int sfb = 0; sfb < 6; sfb++) urutan[n++] =
                    new int[]{sfb, -1};
            for (int sfb = 3; sfb < 12; sfb++)
                for (int w = 0; w < 3; w++) urutan[n++] =
                        new int[]{sfb, w};
        } else {
            for (int sfb = 0; sfb < 12; sfb++)
                for (int w = 0; w < 3; w++) urutan[n++] =
                        new int[]{sfb, w};
        }
        int idx = 0;
        for (int p = 0; p < 4; p++)
            for (int i = 0; i < jumlah[p] && idx < n; i++, idx++) {
                int sfb = urutan[idx][0], w = urutan[idx][1];
                int nilai = pb.baca(slen[p]);
                if (w < 0) {
                    g.sfPanjang[sfb] = nilai;
                    g.sfSlenPanjang[sfb] = slen[p];
                } else {
                    g.sfPendek[sfb][w] = nilai;
                    g.sfSlenPendek[sfb][w] = slen[p];
                }
            }
    }

    /**
     * Faktor kiri/kanan stereo intensitas LSF untuk satu posisi:
     * langkah 2^-1/4 atau 2^-1/2 menurut bit rendah
     * scalefac_compress kanal kanan; posisi genap melemahkan
     * kanan, posisi ganjil melemahkan kiri.
     */
    static double[] faktorIntensitas(int posisi, int kompresSfKanan) {
        double langkah = Math.pow(2,
                (kompresSfKanan & 1) == 0 ? -0.25 : -0.5);
        if ((posisi & 1) == 0)
            return new double[]{1.0,
                    Math.pow(langkah, posisi / 2.0)};
        return new double[]{Math.pow(langkah, (posisi + 1) / 2.0),
                1.0};
    }
}
