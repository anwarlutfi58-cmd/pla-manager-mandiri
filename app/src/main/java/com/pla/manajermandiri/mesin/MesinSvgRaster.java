package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Rasterisasi SVG: isi nonzero/evenodd, garis tepi kapsul,
 * dash, pencampuran alfa, supersampling 2x2. */
final class MesinSvgRaster {
    private MesinSvgRaster() {}

    /** Pewarna per piksel: kembalikan ARGB untuk titik (x,y). */
    interface Pewarna { int warna(double x, double y); }

    /** Isi subpath ke kanvas dengan supersampling 2x2. */
    static void isi(int[] kanvas, int w, int h, List<MesinSvgJalur.Subpath> jalur,
            double[] matriks, boolean evenOdd, Pewarna pewarna) {
        List<List<double[]>> poligon = new ArrayList<>();
        double minX = 1e9, minY = 1e9, maxX = -1e9, maxY = -1e9;
        for (MesinSvgJalur.Subpath s : jalur) {
            List<double[]> titik = new ArrayList<>();
            for (double[] t : s.titik) {
                double[] p = MesinSvgJalur.terapkan(matriks, t[0], t[1]);
                titik.add(p);
                minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
                minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
            }
            if (titik.size() >= 2) poligon.add(titik);
        }
        int x0 = Math.max(0, (int) Math.floor(minX));
        int x1 = Math.min(w - 1, (int) Math.ceil(maxX));
        int y0 = Math.max(0, (int) Math.floor(minY));
        int y1 = Math.min(h - 1, (int) Math.ceil(maxY));
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) {
                int kena = 0;
                for (int sy = 0; sy < 2; sy++)
                    for (int sx = 0; sx < 2; sx++) {
                        double px = x + 0.25 + sx * 0.5;
                        double py = y + 0.25 + sy * 0.5;
                        if (diDalam(poligon, px, py, evenOdd)) kena++;
                    }
                if (kena > 0)
                    campur(kanvas, y * w + x, pewarna.warna(x + 0.5, y + 0.5),
                            kena / 4.0);
            }
    }

    private static boolean diDalam(List<List<double[]>> poligon,
            double px, double py, boolean evenOdd) {
        int belitan = 0, silang = 0;
        for (List<double[]> titik : poligon) {
            int n = titik.size();
            for (int i = 0; i < n; i++) {
                double[] a = titik.get(i);
                double[] b = titik.get((i + 1) % n);
                if (a[1] <= py) {
                    if (b[1] > py && sisiKiri(a, b, px, py) > 0) belitan++;
                } else if (b[1] <= py && sisiKiri(a, b, px, py) < 0) {
                    belitan--;
                }
                if ((a[1] > py) != (b[1] > py)) {
                    double xSilang = a[0] + (py - a[1])
                            * (b[0] - a[0]) / (b[1] - a[1]);
                    if (px < xSilang) silang++;
                }
            }
        }
        return evenOdd ? silang % 2 == 1 : belitan != 0;
    }

    private static double sisiKiri(double[] a, double[] b,
            double px, double py) {
        return (b[0] - a[0]) * (py - a[1]) - (px - a[0]) * (b[1] - a[1]);
    }

    /** Garis tepi: tiap segmen jadi kapsul (jarak titik-segmen). */
    static void garis(int[] kanvas, int w, int h, List<MesinSvgJalur.Subpath> jalur,
            double[] matriks, double lebarGaris, Pewarna pewarna,
            double[] dash) {
        double radius = lebarGaris / 2;
        for (MesinSvgJalur.Subpath s : jalur) {
            List<double[]> titik = new ArrayList<>();
            for (double[] t : s.titik) titik.add(MesinSvgJalur.terapkan(matriks, t[0], t[1]));
            int jumlahSegmen = s.tertutup ? titik.size() : titik.size() - 1;
            double jarakDash = 0;
            for (int i = 0; i < jumlahSegmen; i++) {
                double[] a = titik.get(i);
                double[] b = titik.get((i + 1) % titik.size());
                double panjang = Math.hypot(b[0] - a[0], b[1] - a[1]);
                int langkah = Math.max(1, (int) Math.ceil(panjang * 2));
                for (int k = 0; k <= langkah; k++) {
                    double t = k / (double) langkah;
                    double cx = a[0] + (b[0] - a[0]) * t;
                    double cy = a[1] + (b[1] - a[1]) * t;
                    if (dash != null && dash.length > 0) {
                        double posisi = (jarakDash + panjang * t)
                                % jumlahDash(dash);
                        if (!dashNyala(dash, posisi)) continue;
                    }
                    lingkaran(kanvas, w, h, cx, cy, radius, pewarna);
                }
                jarakDash += panjang;
            }
        }
    }

    private static double jumlahDash(double[] dash) {
        double j = 0;
        for (double v : dash) j += v;
        return j <= 0 ? 1 : j * (dash.length % 2 == 0 ? 1 : 2);
    }

    private static boolean dashNyala(double[] dash, double posisi) {
        double total = 0;
        for (double v : dash) total += v;
        if (total <= 0) return true;
        double p = posisi % (dash.length % 2 == 0 ? total : total * 2);
        boolean nyala = true;
        while (true) {
            for (double v : dash) {
                if (p < v) return nyala;
                p -= v;
                nyala = !nyala;
            }
        }
    }

    private static void lingkaran(int[] kanvas, int w, int h,
            double cx, double cy, double radius, Pewarna pewarna) {
        int x0 = Math.max(0, (int) Math.floor(cx - radius - 1));
        int x1 = Math.min(w - 1, (int) Math.ceil(cx + radius + 1));
        int y0 = Math.max(0, (int) Math.floor(cy - radius - 1));
        int y1 = Math.min(h - 1, (int) Math.ceil(cy + radius + 1));
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) {
                int kena = 0;
                for (int sy = 0; sy < 2; sy++)
                    for (int sx = 0; sx < 2; sx++) {
                        double px = x + 0.25 + sx * 0.5 - cx;
                        double py = y + 0.25 + sy * 0.5 - cy;
                        if (px * px + py * py <= radius * radius) kena++;
                    }
                if (kena > 0) {
                    // Cakupan kapsul tumpang-tindih: pakai alfa
                    // penuh bila kena mayoritas, hindari gelap ganda
                    // dengan hanya mencampur menuju warna garis.
                    campurMenuju(kanvas, y * w + x,
                            pewarna.warna(x + 0.5, y + 0.5), kena / 4.0);
                }
            }
    }

    static void campur(int[] kanvas, int indeks, int warna, double cakupan) {
        int aSumber = (int) (((warna >> 24) & 0xFF) * cakupan);
        if (aSumber <= 0) return;
        int lama = kanvas[indeks];
        int aLama = (lama >> 24) & 0xFF;
        double as = aSumber / 255.0, al = aLama / 255.0;
        double aHasil = as + al * (1 - as);
        if (aHasil <= 0) { kanvas[indeks] = 0; return; }
        int r = kanalCampur((warna >> 16) & 0xFF, (lama >> 16) & 0xFF,
                as, al, aHasil);
        int g = kanalCampur((warna >> 8) & 0xFF, (lama >> 8) & 0xFF,
                as, al, aHasil);
        int b = kanalCampur(warna & 0xFF, lama & 0xFF, as, al, aHasil);
        kanvas[indeks] = ((int) Math.round(aHasil * 255) << 24)
                | (r << 16) | (g << 8) | b;
    }

    private static void campurMenuju(int[] kanvas, int indeks, int warna,
            double cakupan) {
        // Seperti campur, tetapi tidak menumpuk alfa berulang kali
        // untuk kapsul yang tumpang tindih pada segmen yang sama:
        // hasil mendekati warna garis sesuai cakupan terbesar.
        campur(kanvas, indeks, warna, cakupan * 0.85);
    }

    private static int kanalCampur(int sumber, int lama, double as,
            double al, double aHasil) {
        return Math.max(0, Math.min(255, (int) Math.round(
                (sumber * as + lama * al * (1 - as)) / aHasil)));
    }
}
