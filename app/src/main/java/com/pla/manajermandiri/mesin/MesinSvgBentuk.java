package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Bentuk dasar SVG menjadi subpath: rect (sudut bulat),
 * circle, ellipse, line, polyline, polygon, path. */
final class MesinSvgBentuk {
    private MesinSvgBentuk() {}

    static List<MesinSvgJalur.Subpath> jalur(MesinSvg.Elemen e) {
        List<MesinSvgJalur.Subpath> hasil = new ArrayList<>();
        MesinSvgJalur.Subpath s = new MesinSvgJalur.Subpath();
        switch (e.nama) {
            case "rect": {
                double x = MesinSvg.panjang(e.atribut.get("x"), 0);
                double y = MesinSvg.panjang(e.atribut.get("y"), 0);
                double w = MesinSvg.panjang(e.atribut.get("width"), 0);
                double h = MesinSvg.panjang(e.atribut.get("height"), 0);
                double rx = MesinSvg.panjang(e.atribut.get("rx"),
                        MesinSvg.panjang(e.atribut.get("ry"), 0));
                double ry = MesinSvg.panjang(e.atribut.get("ry"), rx);
                if (w <= 0 || h <= 0) return hasil;
                if (rx <= 0 || ry <= 0) {
                    s.titik.add(new double[]{x, y});
                    s.titik.add(new double[]{x + w, y});
                    s.titik.add(new double[]{x + w, y + h});
                    s.titik.add(new double[]{x, y + h});
                } else {
                    rx = Math.min(rx, w / 2); ry = Math.min(ry, h / 2);
                    String d = "M" + (x + rx) + " " + y
                            + " H" + (x + w - rx)
                            + " A" + rx + " " + ry + " 0 0 1 "
                            + (x + w) + " " + (y + ry)
                            + " V" + (y + h - ry)
                            + " A" + rx + " " + ry + " 0 0 1 "
                            + (x + w - rx) + " " + (y + h)
                            + " H" + (x + rx)
                            + " A" + rx + " " + ry + " 0 0 1 "
                            + x + " " + (y + h - ry)
                            + " V" + (y + ry)
                            + " A" + rx + " " + ry + " 0 0 1 "
                            + (x + rx) + " " + y + " Z";
                    return MesinSvgJalur.uraiPath(d);
                }
                s.tertutup = true;
                hasil.add(s);
                return hasil;
            }
            case "circle": case "ellipse": {
                double cx = MesinSvg.panjang(e.atribut.get("cx"), 0);
                double cy = MesinSvg.panjang(e.atribut.get("cy"), 0);
                double rx = e.nama.equals("circle")
                        ? MesinSvg.panjang(e.atribut.get("r"), 0)
                        : MesinSvg.panjang(e.atribut.get("rx"), 0);
                double ry = e.nama.equals("circle") ? rx
                        : MesinSvg.panjang(e.atribut.get("ry"), 0);
                if (rx <= 0 || ry <= 0) return hasil;
                for (int i = 0; i < 72; i++) {
                    double t = i * 2 * Math.PI / 72;
                    s.titik.add(new double[]{cx + rx * Math.cos(t),
                            cy + ry * Math.sin(t)});
                }
                s.tertutup = true;
                hasil.add(s);
                return hasil;
            }
            case "line":
                s.titik.add(new double[]{MesinSvg.panjang(e.atribut.get("x1"), 0),
                        MesinSvg.panjang(e.atribut.get("y1"), 0)});
                s.titik.add(new double[]{MesinSvg.panjang(e.atribut.get("x2"), 0),
                        MesinSvg.panjang(e.atribut.get("y2"), 0)});
                hasil.add(s);
                return hasil;
            case "polyline": case "polygon": {
                double[] a = MesinSvgJalur.angka(
                        e.atribut.getOrDefault("points", ""));
                for (int i = 0; i + 1 < a.length; i += 2)
                    s.titik.add(new double[]{a[i], a[i + 1]});
                s.tertutup = e.nama.equals("polygon");
                hasil.add(s);
                return hasil;
            }
            case "path":
                return MesinSvgJalur.uraiPath(e.atribut.get("d"));
            default:
                return hasil;
        }
    }

}
