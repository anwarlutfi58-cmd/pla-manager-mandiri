package com.pla.manajermandiri.mesin;

/**
 * Bank saring QMF SBR tulisan sendiri: analisis 32 band dari
 * sinyal inti dan sintesis 64 band ke laju keluaran, dengan
 * jendela prototipe format (MesinSbrQmfTabel, 321 tap pertama
 * dan cerminnya dengan balik tanda di tap 384/512). Modulasi
 * eksponensial kompleks langsung per band; keadaan riwayat
 * dan tumpang-tindih disimpan per kanal.
 */
final class MesinSbrQmf {
    private MesinSbrQmf() {}

    /** Keadaan QMF satu kanal. */
    static final class Keadaan {
        final float[] riwayat = new float[320]; // inti, lama..baru
        final float[] tumpang = new float[640]; // sintesis OLA
        // Slot XLow bingkai sebelumnya untuk penyaring invers.
        float[][] xLamaNyata;
        float[][] xLamaKhayal;
        int indeksDerau;
        double faseSinus;
        float[] gainLama; // gain per band slot terakhir (smoothing)
    }

    private static final float[] JENDELA = buatJendela();
    private static final double[][] COS_ANA = new double[32][320];
    private static final double[][] SIN_ANA = new double[32][320];
    private static final double[][] COS_SIN = new double[640][64];
    private static final double[][] SIN_SIN = new double[640][64];

    static {
        for (int k = 0; k < 32; k++)
            for (int t = 0; t < 320; t++) {
                double sudut = Math.PI / 32 * (k + 0.5) * (t - 159.5);
                COS_ANA[k][t] = Math.cos(sudut);
                SIN_ANA[k][t] = Math.sin(sudut);
            }
        for (int t = 0; t < 640; t++)
            for (int k = 0; k < 64; k++) {
                double sudut = Math.PI / 64 * (k + 0.5) * (t - 319.5);
                COS_SIN[t][k] = Math.cos(sudut);
                SIN_SIN[t][k] = Math.sin(sudut);
            }
    }

    private static float[] buatJendela() {
        float[] c = new float[640];
        System.arraycopy(MesinSbrQmfTabel.JENDELA_QMF, 0, c, 0,
                MesinSbrQmfTabel.JENDELA_QMF.length);
        for (int n = MesinSbrQmfTabel.JENDELA_QMF.length; n < 640; n++) {
            float v = MesinSbrQmfTabel.JENDELA_QMF[640 - n];
            if (n == 384 || n == 512) v = -v;
            c[n] = v;
        }
        return c;
    }

    /**
     * Analisis 1024 sampel inti -> X[slot 32][band 32] kompleks
     * (nyata/khayal terpisah). Slot l memakai 320 sampel yang
     * berakhir di akhir blok 32 sampel ke-l.
     */
    static void analisis(Keadaan keadaan, float[] inti,
                         float[][] nyata, float[][] khayal) {
        for (int slot = 0; slot < 32; slot++) {
            System.arraycopy(keadaan.riwayat, 32,
                    keadaan.riwayat, 0, 288);
            System.arraycopy(inti, slot * 32,
                    keadaan.riwayat, 288, 32);
            for (int k = 0; k < 32; k++) {
                double re = 0, im = 0;
                double[] cos = COS_ANA[k], sin = SIN_ANA[k];
                for (int t = 0; t < 320; t++) {
                    double v = keadaan.riwayat[t] * JENDELA[2 * t];
                    re += v * cos[t];
                    im += v * sin[t];
                }
                nyata[slot][k] = (float) re;
                khayal[slot][k] = (float) im;
            }
        }
    }

    /**
     * Sintesis X[slot 32][band 64] -> 2048 sampel keluaran.
     * Skala 1/32 membuat band rendah merekonstruksi sinyal
     * inti ternaikkan lajunya; tumpang-tindih 640 sampel
     * disimpan antar-bingkai.
     */
    static float[] sintesis(Keadaan keadaan, float[][] nyata,
                            float[][] khayal) {
        float[] keluar = new float[2048];
        System.arraycopy(keadaan.tumpang, 0, keluar, 0, 640);
        java.util.Arrays.fill(keadaan.tumpang, 0);
        for (int slot = 0; slot < 32; slot++) {
            int dasar = slot * 64;
            for (int t = 0; t < 640; t++) {
                double jumlah = 0;
                double[] cos = COS_SIN[t], sin = SIN_SIN[t];
                float[] re = nyata[slot], im = khayal[slot];
                for (int k = 0; k < 64; k++)
                    jumlah += re[k] * cos[k] + im[k] * sin[k];
                double v = jumlah * JENDELA[t] / 32.0;
                int pos = dasar + t;
                if (pos < 2048) keluar[pos] += (float) v;
                else keadaan.tumpang[pos - 2048] += (float) v;
            }
        }
        return keluar;
    }
}
