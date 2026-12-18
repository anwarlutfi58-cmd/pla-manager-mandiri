package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/** Bagian MesinMp3: prototipe polyphase dan Bessel I0.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinMp3, bukan layar/kelas tersendiri. */
abstract class MesinMp3Prototipe extends MesinMp3Dasar {
    static double[] buatPrototipe() {
        int n = 512;
        double beta = 11.0, fc = 1.15 / 128.0;
        double[] h = new double[n];
        for (int i = 0; i < n; i++) {
            double m = i - (n - 1) / 2.0;
            double sinc = m == 0 ? 2 * fc : Math.sin(2 * Math.PI * fc * m) / (Math.PI * m);
            double t = 2.0 * i / (n - 1) - 1;
            double w = i0(beta * Math.sqrt(Math.max(0, 1 - t * t))) / i0(beta);
            h[i] = 2 * sinc * w;
        }
        return h;
    }

    static double i0(double x) {
        double s = 1, t = 1;
        for (int k = 1; k < 40; k++) { t *= (x / 2) * (x / 2) / (k * k); s += t; }
        return s;
    }
}
