package com.pla.manajermandiri.mesin;

/** Wavelet balik JPEG2000: 5/3 reversible dan 9/7. */
final class MesinJpeg2000Wavelet {
    private MesinJpeg2000Wavelet() {}

    static double[] gabung(double[] ll, int llW, int llH,
            double[] hl, int hlW, double[] lh, int lhW,
            double[] hh, int hhW,
            int x0, int y0, int x1, int y1, boolean reversible) {
        int w = x1 - x0, h = y1 - y0;
        double[] a = new double[Math.max(0, w * h)];
        sisip(a, w, h, ll, llW, llH, x0, y0, 0, 0);
        sisip(a, w, h, hl, hlW, hlW == 0 ? 0 : hl.length / hlW,
                x0, y0, 1, 0);
        sisip(a, w, h, lh, lhW, lhW == 0 ? 0 : lh.length / lhW,
                x0, y0, 0, 1);
        sisip(a, w, h, hh, hhW, hhW == 0 ? 0 : hh.length / hhW,
                x0, y0, 1, 1);
        double[] baris = new double[w];
        for (int y = 0; y < h; y++) {
            System.arraycopy(a, y * w, baris, 0, w);
            sintesis1d(baris, x0, reversible);
            System.arraycopy(baris, 0, a, y * w, w);
        }
        double[] kolom = new double[h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) kolom[y] = a[y * w + x];
            sintesis1d(kolom, y0, reversible);
            for (int y = 0; y < h; y++) a[y * w + x] = kolom[y];
        }
        return a;
    }

    private static void sisip(double[] a, int w, int h, double[] sub,
            int subW, int subH, int x0, int y0, int ox, int oy) {
        if (sub == null || subW <= 0) return;
        int mulaiX = ((x0 & 1) == ox) ? x0 : x0 + 1;
        int mulaiY = ((y0 & 1) == oy) ? y0 : y0 + 1;
        for (int j = 0; j < subH; j++) {
            int y = mulaiY + 2 * j - y0;
            if (y < 0 || y >= h) continue;
            for (int i = 0; i < subW; i++) {
                int x = mulaiX + 2 * i - x0;
                if (x < 0 || x >= w) continue;
                a[y * w + x] = sub[j * subW + i];
            }
        }
    }

    static void sintesis1d(double[] a, int awal, boolean reversible) {
        int n = a.length;
        if (n <= 1) return;
        if (reversible) {
            for (int i = 0; i < n; i++) {
                if (((awal + i) & 1) != 0) continue;
                a[i] -= Math.floor((tetangga(a, i - 1)
                        + tetangga(a, i + 1) + 2) / 4);
            }
            for (int i = 0; i < n; i++) {
                if (((awal + i) & 1) == 0) continue;
                a[i] += Math.floor((tetangga(a, i - 1)
                        + tetangga(a, i + 1)) / 2);
            }
            return;
        }
        double k = 1.230174104914001;
        for (int i = 0; i < n; i++)
            a[i] *= ((awal + i) & 1) == 0 ? k : 1.0 / k;
        langkah(a, awal, 0, -0.4435068520439712);
        langkah(a, awal, 1, -0.8829110745309345);
        langkah(a, awal, 0, 0.0529801185718856);
        langkah(a, awal, 1, 1.5861343420693648);
    }

    private static void langkah(double[] a, int awal, int paritas,
            double koef) {
        double[] salin = a.clone();
        for (int i = 0; i < a.length; i++) {
            if (((awal + i) & 1) != paritas) continue;
            a[i] = salin[i] + koef * (tetangga(salin, i - 1)
                    + tetangga(salin, i + 1));
        }
    }

    private static double tetangga(double[] a, int i) {
        if (i < 0) return a[Math.min(1, a.length - 1)];
        if (i >= a.length) return a[Math.max(0, a.length - 2)];
        return a[i];
    }
}
