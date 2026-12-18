package com.pla.manajermandiri.mesin;

/**
 * Dasar bersama dekoder WMA Voice tulisan sendiri:
 * jenis codebook adaptif/tetap, tabel 17 jenis
 * bingkai (jumlah blok, log blok, jenis ACB/FCB,
 * pulsa ganda), pembaca bit MSB-dulu, dan penampung
 * sampel mono yang tumbuh.
 */
class MesinWmaVoiceDasar {
    static final int ACB_TIDAK_ADA = 0;
    static final int ACB_ASIMETRIS = 1;
    static final int ACB_HAMMING = 2;
    static final int FCB_SENYAP = 0;
    static final int FCB_BAKU = 1;
    static final int FCB_AW = 2;
    static final int FCB_EKSITASI = 3;

    static final int[] JUMLAH_BLOK = {
        1, 2, 2, 2, 2, 4, 4, 4, 2, 2, 2, 4, 4, 4, 8, 8, 8
    };
    static final int[] LOG_BLOK = {
        0, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1, 2, 2, 2, 3, 3, 3
    };
    static final int[] ACB_JENIS = {
        0, 0, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2
    };
    static final int[] FCB_JENIS = {
        0, 1, 2, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3
    };
    static final int[] DBL_PULSA = {
        0, 0, 0, 2, 5, 0, 2, 5, 0, 2, 5, 0, 2, 5, 0, 2, 5
    };

    /** Pembaca bit MSB-dulu; lewat akhir dibaca nol. */
    static final class PembacaBit {
        final boolean[] bit;
        int posisi;

        PembacaBit(boolean[] bit) { this.bit = bit; }

        int ambil(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                v = (v << 1) | (posisi < bit.length
                        && bit[posisi] ? 1 : 0);
                posisi++;
            }
            return v;
        }

        void lewati(int n) { posisi += n; }

        int sisa() { return bit.length - posisi; }
    }

    /** Penampung sampel mono yang tumbuh. */
    static final class Keluaran {
        float[] data = new float[8192];
        int panjang;

        void tambah(float[] sampel, int jumlah) {
            if (panjang + jumlah > data.length) {
                float[] baru = new float[Math.max(
                        data.length * 2, panjang + jumlah)];
                System.arraycopy(data, 0, baru, 0, panjang);
                data = baru;
            }
            System.arraycopy(sampel, 0, data, panjang,
                    jumlah);
            panjang += jumlah;
        }
    }

    MesinWmaVoiceDasar() {}
}
