package com.pla.manajermandiri.mesin;

/**
 * Primitif feImage SVG tulisan sendiri: gambar data: URI
 * tertanam (png/jpeg/gif/bmp/svg lewat dekoder sendiri) atau
 * rujukan #id elemen, digambar ke daerah x/y/width/height
 * dengan preserveAspectRatio.
 */
final class MesinSvgFeImage {
    private MesinSvgFeImage() {}

    /** feImage: gambar data: URI atau elemen #id ke daerahnya. */
    static int[] gambar(MesinSvg.Elemen e, int w,
            int h, double skala, MesinSvg svg, double[] m,
            double[] kotak) {
        int[] hasil = new int[w * h];
        String href = e.atribut.getOrDefault("href",
                e.atribut.getOrDefault("xlink:href", ""));
        MesinGambarFormat.Gambar g = null;
        try {
            if (href.startsWith("#") && svg != null) {
                MesinSvg.Elemen target =
                        svg.perId.get(href.substring(1));
                if (target != null) {
                    int[] buf = new int[w * h];
                    int[] lama = svg.kanvas;
                    svg.kanvas = buf;
                    try {
                        svg.gambarElemen(target,
                                m == null
                                        ? MesinSvgJalur.identitas()
                                        : m,
                                new MesinSvg.Gaya(), false);
                    } finally {
                        svg.kanvas = lama;
                    }
                    g = new MesinGambarFormat.Gambar(w, h);
                    g.argb = buf;
                }
            } else if (href.startsWith("data:")
                    && href.contains("base64,")) {
                byte[] data = java.util.Base64.getMimeDecoder()
                        .decode(href.substring(
                                href.indexOf("base64,") + 7));
                g = MesinGambarFormat.dekode(data);
                if (g == null && MesinSvg.kenali(data))
                    g = MesinSvg.render(data, Math.max(w, h));
            } else if (href.startsWith("data:")
                    && href.contains(",")) {
                // SVG teks tertanam tanpa base64.
                String isi = java.net.URLDecoder.decode(
                        href.substring(href.indexOf(',') + 1),
                        java.nio.charset.StandardCharsets.UTF_8);
                byte[] data = isi.getBytes(
                        java.nio.charset.StandardCharsets.UTF_8);
                if (MesinSvg.kenali(data))
                    g = MesinSvg.render(data, Math.max(w, h));
            }
        } catch (Exception abaikan) {
            return hasil;
        }
        if (g == null) return hasil;
        // Daerah: x/y/width/height satuan pengguna bila ada,
        // selain itu kotak objek (atau seluruh kanvas).
        double x0, y0, x1, y1;
        boolean adaDaerah = e.atribut.containsKey("width")
                || e.atribut.containsKey("height")
                || e.atribut.containsKey("x")
                || e.atribut.containsKey("y");
        if (adaDaerah && m != null) {
            double ux = MesinSvg.panjang(e.atribut.get("x"), 0);
            double uy = MesinSvg.panjang(e.atribut.get("y"), 0);
            double uw = MesinSvg.panjang(e.atribut.get("width"),
                    g.lebar);
            double uh = MesinSvg.panjang(e.atribut.get("height"),
                    g.tinggi);
            double[] a = MesinSvgJalur.terapkan(m, ux, uy);
            double[] b = MesinSvgJalur.terapkan(m, ux + uw,
                    uy + uh);
            x0 = Math.min(a[0], b[0]); x1 = Math.max(a[0], b[0]);
            y0 = Math.min(a[1], b[1]); y1 = Math.max(a[1], b[1]);
        } else if (kotak != null) {
            x0 = kotak[0]; y0 = kotak[1];
            x1 = kotak[0] + kotak[2]; y1 = kotak[1] + kotak[3];
        } else {
            x0 = 0; y0 = 0; x1 = w; y1 = h;
        }
        // preserveAspectRatio bawaan xMidYMid meet.
        String par = e.atribut.getOrDefault(
                "preserveAspectRatio", "");
        double dw = Math.max(1, x1 - x0), dh = Math.max(1, y1 - y0);
        double sx = dw / g.lebar, sy = dh / g.tinggi;
        if (!par.contains("none")) {
            double s = par.contains("slice")
                    ? Math.max(sx, sy) : Math.min(sx, sy);
            double geserX = (dw - g.lebar * s) / 2;
            double geserY = (dh - g.tinggi * s) / 2;
            if (par.contains("xMin")) geserX = 0;
            if (par.contains("xMax")) geserX = dw - g.lebar * s;
            if (par.contains("yMin")) geserY = 0;
            if (par.contains("yMax")) geserY = dh - g.tinggi * s;
            x0 += geserX; y0 += geserY;
            x1 = x0 + g.lebar * s; y1 = y0 + g.tinggi * s;
        }
        int ix0 = (int) Math.round(x0), ix1 = (int) Math.round(x1);
        int iy0 = (int) Math.round(y0), iy1 = (int) Math.round(y1);
        for (int py = Math.max(0, iy0); py < Math.min(h, iy1); py++)
            for (int px = Math.max(0, ix0);
                    px < Math.min(w, ix1); px++) {
                int gx = (px - ix0) * g.lebar
                        / Math.max(1, ix1 - ix0);
                int gy = (py - iy0) * g.tinggi
                        / Math.max(1, iy1 - iy0);
                hasil[py * w + px] = g.argb[gy * g.lebar + gx];
            }
        return hasil;
    }

}
