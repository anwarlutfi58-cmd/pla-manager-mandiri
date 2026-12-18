package com.pla.manajermandiri.mesin;

import java.util.HashMap;
import java.util.Map;

/**
 * Primitif filter SVG tulisan sendiri di atas penyangga
 * ARGB: feGaussianBlur, feOffset, feColorMatrix, feFlood,
 * feComposite, feMerge, feDropShadow, feMorphology,
 * feConvolveMatrix, feDisplacementMap, feTurbulence, feTile,
 * feImage (data: URI tertanam atau rujukan #id elemen).
 * in/result dirantai seperti spesifikasi.
 */
final class MesinSvgFilter {
    private MesinSvgFilter() {}

    static int[] terapkan(MesinSvg.Elemen filter, int[] sumber,
            int w, int h, double skala) {
        return terapkan(filter, sumber, w, h, skala, null, null,
                null);
    }

    static int[] terapkan(MesinSvg.Elemen filter, int[] sumber,
            int w, int h, double skala, MesinSvg svg, double[] m,
            double[] kotak) {
        Map<String, int[]> hasil = new HashMap<>();
        hasil.put("SourceGraphic", sumber);
        int[] alfaSumber = new int[w * h];
        for (int i = 0; i < w * h; i++)
            alfaSumber[i] = sumber[i] & 0xFF000000;
        hasil.put("SourceAlpha", alfaSumber);
        int[] terakhir = sumber;
        for (MesinSvg.Elemen e : filter.anak) {
            int[] masuk = ambil(hasil, e.atribut.get("in"), terakhir);
            int[] keluar;
            switch (e.nama) {
                case "feGaussianBlur": {
                    double[] sd = MesinSvgJalur.angka(
                            e.atribut.getOrDefault("stdDeviation", "0"));
                    double sx = sd.length > 0 ? sd[0] * skala : 0;
                    double sy = sd.length > 1 ? sd[1] * skala : sx;
                    keluar = blur(masuk, w, h, sx, sy);
                    break;
                }
                case "feOffset": {
                    double dx = MesinSvg.panjang(
                            e.atribut.get("dx"), 0) * skala;
                    double dy = MesinSvg.panjang(
                            e.atribut.get("dy"), 0) * skala;
                    keluar = geser(masuk, w, h,
                            (int) Math.round(dx), (int) Math.round(dy));
                    break;
                }
                case "feColorMatrix":
                    keluar = matriksWarna(e, masuk);
                    break;
                case "feFlood": {
                    int warna = MesinSvgWarna.urai(e.atribut
                            .getOrDefault("flood-color", "#000000"));
                    double op = angka(e.atribut.get("flood-opacity"), 1);
                    int a = (int) Math.round(((warna >> 24) & 0xFF) * op);
                    keluar = new int[w * h];
                    java.util.Arrays.fill(keluar,
                            (a << 24) | (warna & 0xFFFFFF));
                    break;
                }
                case "feComposite": {
                    int[] masuk2 = ambil(hasil, e.atribut.get("in2"),
                            sumber);
                    keluar = komposit(e, masuk, masuk2);
                    break;
                }
                case "feMerge": {
                    keluar = new int[w * h];
                    for (MesinSvg.Elemen node : e.anak) {
                        int[] lapisan = ambil(hasil,
                                node.atribut.get("in"), terakhir);
                        keluar = diAtas(lapisan, keluar);
                    }
                    break;
                }
                case "feDropShadow": {
                    double sd = MesinSvg.panjang(
                            e.atribut.get("stdDeviation"), 0) * skala;
                    double dx = MesinSvg.panjang(
                            e.atribut.get("dx"), 0) * skala;
                    double dy = MesinSvg.panjang(
                            e.atribut.get("dy"), 0) * skala;
                    int warna = MesinSvgWarna.urai(e.atribut
                            .getOrDefault("flood-color", "#000000"));
                    double op = angka(e.atribut.get("flood-opacity"), 1);
                    int[] bayangan = new int[w * h];
                    for (int i = 0; i < w * h; i++) {
                        int a = (int) Math.round(
                                ((masuk[i] >> 24) & 0xFF) * op);
                        bayangan[i] = (a << 24) | (warna & 0xFFFFFF);
                    }
                    bayangan = geser(blur(bayangan, w, h, sd, sd), w, h,
                            (int) Math.round(dx), (int) Math.round(dy));
                    keluar = diAtas(masuk, bayangan);
                    break;
                }
                case "feMorphology": {
                    double[] radius = MesinSvgJalur.angka(
                            e.atribut.getOrDefault("radius", "0"));
                    int rx = radius.length > 0
                            ? (int) Math.round(radius[0] * skala) : 0;
                    int ry = radius.length > 1
                            ? (int) Math.round(radius[1] * skala) : rx;
                    keluar = MesinSvgFilterLanjut.morfologi(masuk, w, h, rx, ry,
                            "dilate".equals(e.atribut.get("operator")));
                    break;
                }
                case "feConvolveMatrix":
                    keluar = MesinSvgFilterLanjut.konvolusi(e, masuk, w, h);
                    break;
                case "feDisplacementMap": {
                    int[] peta = ambil(hasil, e.atribut.get("in2"),
                            sumber);
                    double skalaGeser = MesinSvg.panjang(
                            e.atribut.get("scale"), 0) * skala;
                    keluar = MesinSvgFilterLanjut.pindah(masuk, peta, w, h, skalaGeser,
                            kanal(e.atribut.get("xChannelSelector")),
                            kanal(e.atribut.get("yChannelSelector")));
                    break;
                }
                case "feTurbulence":
                    keluar = MesinSvgFilterLanjut.turbulensi(e, w, h, skala);
                    break;
                case "feTile":
                    keluar = masuk.clone();
                    break;
                case "feImage":
                    keluar = MesinSvgFeImage.gambar(e, w, h, skala, svg, m,
                            kotak);
                    break;
                default:
                    keluar = masuk;
                    break;
            }
            terakhir = keluar;
            String namaHasil = e.atribut.get("result");
            if (namaHasil != null) hasil.put(namaHasil, keluar);
        }
        return terakhir;
    }

    private static int[] ambil(Map<String, int[]> hasil, String nama,
            int[] bawaan) {
        if (nama == null) return bawaan;
        int[] v = hasil.get(nama);
        return v != null ? v : bawaan;
    }

    private static double angka(String s, double bawaan) {
        if (s == null) return bawaan;
        try {
            s = s.trim();
            if (s.endsWith("%"))
                return Double.parseDouble(
                        s.substring(0, s.length() - 1)) / 100;
            return Double.parseDouble(s);
        } catch (Exception e) {
            return bawaan;
        }
    }

    private static int kanal(String s) {
        if ("R".equals(s)) return 16;
        if ("G".equals(s)) return 8;
        if ("B".equals(s)) return 0;
        return 24;
    }

    static int[] diAtas(int[] atas, int[] bawah) {
        int[] hasil = bawah.clone();
        for (int i = 0; i < hasil.length; i++)
            MesinSvgRaster.campur(hasil, i, atas[i], 1);
        return hasil;
    }

    private static int[] geser(int[] masuk, int w, int h,
            int dx, int dy) {
        int[] hasil = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int sx = x - dx, sy = y - dy;
                if (sx >= 0 && sx < w && sy >= 0 && sy < h)
                    hasil[y * w + x] = masuk[sy * w + sx];
            }
        return hasil;
    }

    /** Blur Gaussian terpisah, tepi diduplikasi. */
    static int[] blur(int[] masuk, int w, int h, double sx,
            double sy) {
        if (sx <= 0 && sy <= 0) return masuk.clone();
        int[] hasil = masuk;
        if (sx > 0) hasil = blurSatuArah(hasil, w, h, sx, true);
        if (sy > 0) hasil = blurSatuArah(hasil, w, h, sy, false);
        return hasil;
    }

    private static int[] blurSatuArah(int[] masuk, int w, int h,
            double sigma, boolean mendatar) {
        int radius = Math.max(1, (int) Math.ceil(sigma * 3));
        double[] inti = new double[radius * 2 + 1];
        double jumlah = 0;
        for (int i = -radius; i <= radius; i++) {
            inti[i + radius] = Math.exp(-i * i / (2 * sigma * sigma));
            jumlah += inti[i + radius];
        }
        for (int i = 0; i < inti.length; i++) inti[i] /= jumlah;
        int[] hasil = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double[] acc = new double[4];
                for (int k = -radius; k <= radius; k++) {
                    int sx = mendatar
                            ? Math.max(0, Math.min(w - 1, x + k)) : x;
                    int sy = mendatar ? y
                            : Math.max(0, Math.min(h - 1, y + k));
                    int c = masuk[sy * w + sx];
                    double bobot = inti[k + radius];
                    // Premultiplied agar tepi alfa benar.
                    double a = ((c >> 24) & 0xFF) / 255.0;
                    acc[0] += ((c >> 16) & 0xFF) * a * bobot;
                    acc[1] += ((c >> 8) & 0xFF) * a * bobot;
                    acc[2] += (c & 0xFF) * a * bobot;
                    acc[3] += ((c >> 24) & 0xFF) * bobot;
                }
                double a = acc[3] / 255.0;
                int r = a <= 0 ? 0 : jepit(acc[0] / a);
                int g = a <= 0 ? 0 : jepit(acc[1] / a);
                int b = a <= 0 ? 0 : jepit(acc[2] / a);
                hasil[y * w + x] = (jepit(acc[3]) << 24) | (r << 16)
                        | (g << 8) | b;
            }
        return hasil;
    }

    private static int jepit(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    private static int[] matriksWarna(MesinSvg.Elemen e, int[] masuk) {
        String jenis = e.atribut.getOrDefault("type", "matrix");
        double[] m = new double[20];
        if (jenis.equals("saturate")) {
            double s = angka(e.atribut.get("values"), 1);
            m = new double[]{
                0.213 + 0.787 * s, 0.715 - 0.715 * s, 0.072 - 0.072 * s, 0, 0,
                0.213 - 0.213 * s, 0.715 + 0.285 * s, 0.072 - 0.072 * s, 0, 0,
                0.213 - 0.213 * s, 0.715 - 0.715 * s, 0.072 + 0.928 * s, 0, 0,
                0, 0, 0, 1, 0};
        } else if (jenis.equals("hueRotate")) {
            double rad = Math.toRadians(angka(e.atribut.get("values"), 0));
            double c = Math.cos(rad), s = Math.sin(rad);
            m = new double[]{
                0.213 + c * 0.787 - s * 0.213, 0.715 - c * 0.715 - s * 0.715,
                0.072 - c * 0.072 + s * 0.928, 0, 0,
                0.213 - c * 0.213 + s * 0.143, 0.715 + c * 0.285 + s * 0.140,
                0.072 - c * 0.072 - s * 0.283, 0, 0,
                0.213 - c * 0.213 - s * 0.787, 0.715 - c * 0.715 + s * 0.715,
                0.072 + c * 0.928 + s * 0.072, 0, 0,
                0, 0, 0, 1, 0};
        } else if (jenis.equals("luminanceToAlpha")) {
            m = new double[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0.2126, 0.7152, 0.0722, 0, 0};
        } else {
            double[] nilai = MesinSvgJalur.angka(
                    e.atribut.getOrDefault("values", ""));
            for (int i = 0; i < Math.min(20, nilai.length); i++)
                m[i] = nilai[i];
            if (nilai.length < 20) { m[0] = m[6] = m[12] = m[18] = 1; }
        }
        int[] hasil = new int[masuk.length];
        for (int i = 0; i < masuk.length; i++) {
            int c = masuk[i];
            double[] v = {(c >> 16) & 0xFF, (c >> 8) & 0xFF,
                    c & 0xFF, (c >> 24) & 0xFF, 255};
            int[] o = new int[4];
            for (int baris = 0; baris < 4; baris++) {
                double total = 0;
                for (int k = 0; k < 5; k++)
                    total += m[baris * 5 + k] * v[k];
                o[baris] = jepit(total);
            }
            hasil[i] = (o[3] << 24) | (o[0] << 16) | (o[1] << 8) | o[2];
        }
        return hasil;
    }

    private static int[] komposit(MesinSvg.Elemen e, int[] a,
            int[] b) {
        String op = e.atribut.getOrDefault("operator", "over");
        double k1 = angka(e.atribut.get("k1"), 0);
        double k2 = angka(e.atribut.get("k2"), 0);
        double k3 = angka(e.atribut.get("k3"), 0);
        double k4 = angka(e.atribut.get("k4"), 0);
        int[] hasil = new int[a.length];
        for (int i = 0; i < a.length; i++) {
            double aa = ((a[i] >> 24) & 0xFF) / 255.0;
            double ab = ((b[i] >> 24) & 0xFF) / 255.0;
            double[] ca = kanalPremult(a[i]);
            double[] cb = kanalPremult(b[i]);
            double[] co = new double[4];
            switch (op) {
                case "in":
                    for (int k = 0; k < 3; k++) co[k] = ca[k] * ab;
                    co[3] = aa * ab * 255;
                    break;
                case "out":
                    for (int k = 0; k < 3; k++) co[k] = ca[k] * (1 - ab);
                    co[3] = aa * (1 - ab) * 255;
                    break;
                case "atop":
                    for (int k = 0; k < 3; k++)
                        co[k] = ca[k] * ab + cb[k] * (1 - aa);
                    co[3] = ab * 255;
                    break;
                case "xor":
                    for (int k = 0; k < 3; k++)
                        co[k] = ca[k] * (1 - ab) + cb[k] * (1 - aa);
                    co[3] = (aa + ab - 2 * aa * ab) * 255;
                    break;
                case "arithmetic":
                    for (int k = 0; k < 3; k++)
                        co[k] = k1 * ca[k] * cb[k] / 255 + k2 * ca[k]
                                + k3 * cb[k] + k4 * 255;
                    co[3] = k1 * aa * ab * 255 + k2 * aa * 255
                            + k3 * ab * 255 + k4 * 255;
                    break;
                default: // over
                    for (int k = 0; k < 3; k++)
                        co[k] = ca[k] + cb[k] * (1 - aa);
                    co[3] = (aa + ab * (1 - aa)) * 255;
                    break;
            }
            double ao = Math.max(0, Math.min(1, co[3] / 255.0));
            int r = ao <= 0 ? 0 : jepit(co[0] / ao);
            int g = ao <= 0 ? 0 : jepit(co[1] / ao);
            int bb = ao <= 0 ? 0 : jepit(co[2] / ao);
            hasil[i] = (jepit(co[3]) << 24) | (r << 16) | (g << 8) | bb;
        }
        return hasil;
    }

    private static double[] kanalPremult(int c) {
        double a = ((c >> 24) & 0xFF) / 255.0;
        return new double[]{((c >> 16) & 0xFF) * a,
                ((c >> 8) & 0xFF) * a, (c & 0xFF) * a};
    }

}
