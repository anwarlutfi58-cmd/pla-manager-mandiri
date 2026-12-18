package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Gradien linear/radial SVG (stop, sebar, transform). */
final class MesinSvgGradien {
    private MesinSvgGradien() {}

    static MesinSvgRaster.Pewarna pewarnaGradien(MesinSvg.Elemen grad,
            double opasitas, double[] m, double[] batas,
            java.util.Map<String, MesinSvg.Elemen> perId) {
        // Ikuti href rantai gradien untuk stop/atribut warisan.
        MesinSvg.Elemen sumberStop = grad;
        String href = grad.atribut.getOrDefault("href",
                grad.atribut.getOrDefault("xlink:href", ""));
        if (href.startsWith("#") && perId.containsKey(href.substring(1))
                && grad.anak.isEmpty())
            sumberStop = perId.get(href.substring(1));
        List<double[]> stop = new ArrayList<>(); // offset, argb
        for (MesinSvg.Elemen a : sumberStop.anak) {
            if (!a.nama.equals("stop")) continue;
            double offset = MesinSvg.persen(a.atribut.get("offset"), 0);
            String warnaTeks = MesinSvg.gayaDari(a, "stop-color",
                    a.atribut.getOrDefault("stop-color", "#000000"));
            double opStop = MesinSvg.angkaSederhana(MesinSvg.gayaDari(a, "stop-opacity",
                    a.atribut.getOrDefault("stop-opacity", "1")), 1);
            int warna = MesinSvgWarna.urai(warnaTeks);
            int alfa = (int) Math.round(((warna >> 24) & 0xFF)
                    * opStop * opasitas);
            stop.add(new double[]{Math.max(0, Math.min(1, offset)),
                    (alfa << 24) | (warna & 0xFFFFFF)});
        }
        if (stop.isEmpty()) return null;
        stop.sort((a, b) -> Double.compare(a[0], b[0]));
        boolean userSpace = "userSpaceOnUse".equals(
                grad.atribut.get("gradientUnits"));
        double[] gm = MesinSvgJalur.uraiTransform(
                grad.atribut.get("gradientTransform"));
        boolean radial = grad.nama.equals("radialGradient");
        double x1, y1, x2, y2, r;
        if (radial) {
            x1 = userSpace ? MesinSvg.panjang(grad.atribut.get("cx"), 0)
                    : MesinSvg.persen(grad.atribut.get("cx"), 0.5);
            y1 = userSpace ? MesinSvg.panjang(grad.atribut.get("cy"), 0)
                    : MesinSvg.persen(grad.atribut.get("cy"), 0.5);
            r = userSpace ? MesinSvg.panjang(grad.atribut.get("r"), 0)
                    : MesinSvg.persen(grad.atribut.get("r"), 0.5);
            x2 = x1; y2 = y1;
        } else {
            x1 = userSpace ? MesinSvg.panjang(grad.atribut.get("x1"), 0)
                    : MesinSvg.persen(grad.atribut.get("x1"), 0);
            y1 = userSpace ? MesinSvg.panjang(grad.atribut.get("y1"), 0)
                    : MesinSvg.persen(grad.atribut.get("y1"), 0);
            x2 = userSpace ? MesinSvg.panjang(grad.atribut.get("x2"), 0)
                    : MesinSvg.persen(grad.atribut.get("x2"), 1);
            y2 = userSpace ? MesinSvg.panjang(grad.atribut.get("y2"), 0)
                    : MesinSvg.persen(grad.atribut.get("y2"), 0);
            r = 0;
        }
        // Titik gradien dalam ruang pengguna -> kanvas.
        double[] p1 = titikGradien(x1, y1, userSpace, batas, gm, m);
        double[] p2 = titikGradien(x2, y2, userSpace, batas, gm, m);
        double radiusKanvas = radial
                ? Math.abs(r * (userSpace ? 1 : Math.max(batas[2], batas[3]))
                        * MesinSvgJalur.skalaRata(m)) : 0;
        String sebar = grad.atribut.getOrDefault("spreadMethod", "pad");
        return (x, y) -> {
            double t;
            if (radial) {
                t = radiusKanvas <= 0 ? 1
                        : Math.hypot(x - p1[0], y - p1[1]) / radiusKanvas;
            } else {
                double dx = p2[0] - p1[0], dy = p2[1] - p1[1];
                double len2 = dx * dx + dy * dy;
                t = len2 <= 0 ? 0
                        : ((x - p1[0]) * dx + (y - p1[1]) * dy) / len2;
            }
            if (sebar.equals("repeat")) t = t - Math.floor(t);
            else if (sebar.equals("reflect")) {
                double u = Math.abs(t) % 2;
                t = u > 1 ? 2 - u : u;
            } else t = Math.max(0, Math.min(1, t));
            return warnaStop(stop, t);
        };
    }

    private static double[] titikGradien(double x, double y, boolean userSpace,
            double[] batas, double[] gm, double[] m) {
        double ux = userSpace ? x : batas[0] + x * batas[2];
        double uy = userSpace ? y : batas[1] + y * batas[3];
        double[] p = MesinSvgJalur.terapkan(gm, ux, uy);
        return MesinSvgJalur.terapkan(m, p[0], p[1]);
    }

    private static int warnaStop(List<double[]> stop, double t) {
        if (t <= stop.get(0)[0]) return (int) stop.get(0)[1];
        for (int i = 1; i < stop.size(); i++) {
            if (t <= stop.get(i)[0]) {
                double o0 = stop.get(i - 1)[0], o1 = stop.get(i)[0];
                double f = o1 <= o0 ? 0 : (t - o0) / (o1 - o0);
                int c0 = (int) stop.get(i - 1)[1];
                int c1 = (int) stop.get(i)[1];
                int hasil = 0;
                for (int geser = 0; geser < 32; geser += 8) {
                    int v0 = (c0 >> geser) & 0xFF;
                    int v1 = (c1 >> geser) & 0xFF;
                    hasil |= (int) Math.round(v0 + (v1 - v0) * f) << geser;
                }
                return hasil;
            }
        }
        return (int) stop.get(stop.size() - 1)[1];
    }
}
