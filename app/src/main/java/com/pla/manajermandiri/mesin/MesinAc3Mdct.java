package com.pla.manajermandiri.mesin;

/**
 * MDCT AC-3 512 titik jendela Kaiser-Bessel turunan alpha 5,
 * tulisan sendiri; dipisah dari MesinAc3Ekspor agar tiap berkas
 * di bawah 450 baris. Skala dikalibrasi ke dekoder ffmpeg.
 */
final class MesinAc3Mdct {
    private MesinAc3Mdct() {}

    static final double[] JENDELA = buatJendela();
    static final double[][] COS = buatCos();

    static double[][] buatCos() {
        double[][] c = new double[253][512];
        for (int k = 0; k < 253; k++)
            for (int n = 0; n < 512; n++)
                c[k][n] = Math.cos(Math.PI / 256
                        * (n + 0.5 + 128) * (k + 0.5));
        return c;
    }

    static double besselI0(double x) {
        double jumlah = 1, suku = 1;
        for (int k = 1; k < 40; k++) {
            suku *= (x / 2) * (x / 2) / ((double) k * k);
            jumlah += suku;
        }
        return jumlah;
    }

    /** Jendela Kaiser-Bessel turunan alpha 5, 256 nilai pertama. */
    static double[] buatJendela() {
        double beta = Math.PI * 5;
        double[] kaiser = new double[257];
        for (int i = 0; i <= 256; i++) {
            double r = (i - 128) / 128.0;
            kaiser[i] = besselI0(beta * Math.sqrt(Math.max(0, 1 - r * r)))
                    / besselI0(beta);
        }
        double total = 0;
        for (double v : kaiser) total += v;
        double[] w = new double[256];
        double jalan = 0;
        for (int i = 0; i < 256; i++) {
            jalan += kaiser[i];
            w[i] = Math.sqrt(jalan / total);
        }
        return w;
    }

    /** MDCT 512 -> 253 koefisien, skala dikalibrasi ke dekoder. */
    static void mdct(double[] x, double[] keluar) {
        double[] jw = new double[512];
        for (int i = 0; i < 256; i++) jw[i] = x[i] * JENDELA[i];
        for (int i = 256; i < 512; i++)
            jw[i] = x[i] * JENDELA[511 - i];
        for (int k = 0; k < 253; k++) {
            double jumlah = 0;
            double[] cos = COS[k];
            for (int n = 0; n < 512; n++) jumlah += jw[n] * cos[n];
            keluar[k] = jumlah / 256.0;
        }
    }
}
