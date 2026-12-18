package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/**
 * Efek SVG: clipPath, mask, filter (render elemen ke
 * penyangga sementara lalu terapkan), dan teks/tspan/
 * textPath memakai huruf garis MesinSvgTeks.
 */
final class MesinSvgEfek {
    private MesinSvgEfek() {}

    static MesinSvg.Elemen rujukan(MesinSvg svg, MesinSvg.Elemen e,
            String nama) {
        String nilai = MesinSvg.gayaDari(e, nama, e.atribut.get(nama));
        if (nilai == null) return null;
        int buka = nilai.indexOf('#');
        int tutup = nilai.indexOf(')', buka);
        if (buka < 0) return null;
        String id = tutup > buka ? nilai.substring(buka + 1, tutup)
                : nilai.substring(buka + 1);
        return svg.perId.get(id.trim());
    }

    static void gambarDenganEfek(MesinSvg svg, MesinSvg.Elemen e,
            double[] matriks, MesinSvg.Gaya gayaInduk, double[] m,
            MesinSvg.Gaya gaya) {
        int w = svg.lebarKanvas, h = svg.tinggiKanvas;
        int[] sementara = new int[w * h];
        int[] kanvasLama = svg.kanvas;
        svg.kanvas = sementara;
        svg.sedangEfek.add(e);
        try {
            svg.gambarElemen(e, matriks, gayaInduk, false);
        } finally {
            svg.sedangEfek.remove(e);
            svg.kanvas = kanvasLama;
        }
        double[] kotak = kotakAlfa(sementara, w, h);
        MesinSvg.Elemen klip = rujukan(svg, e, "clip-path");
        if (klip != null)
            terapkanKlip(svg, sementara, klip, m, kotak);
        MesinSvg.Elemen masker = rujukan(svg, e, "mask");
        if (masker != null)
            terapkanMasker(svg, sementara, masker, m, kotak);
        MesinSvg.Elemen filter = rujukan(svg, e, "filter");
        if (filter != null) {
            double skala = MesinSvgJalur.skalaRata(m);
            sementara = MesinSvgFilter.terapkan(filter, sementara,
                    w, h, skala, svg, m, kotak);
            batasiDaerahFilter(sementara, w, h, filter, m, kotak);
        }
        for (int i = 0; i < w * h; i++)
            if (sementara[i] != 0)
                MesinSvgRaster.campur(svg.kanvas, i, sementara[i], 1);
    }

    private static double[] kotakAlfa(int[] buf, int w, int h) {
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (((buf[y * w + x] >> 24) & 0xFF) > 0) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
        if (maxX < 0) return new double[]{0, 0, w, h};
        return new double[]{minX, minY, maxX - minX + 1,
                maxY - minY + 1};
    }

    private static int[] renderKePenyangga(MesinSvg svg,
            MesinSvg.Elemen wadah, double[] m, boolean putih) {
        int w = svg.lebarKanvas, h = svg.tinggiKanvas;
        int[] buf = new int[w * h];
        int[] lama = svg.kanvas;
        boolean putihLama = svg.paksaPutih;
        svg.kanvas = buf;
        svg.paksaPutih = putih;
        try {
            double[] mm = m;
            String transform = wadah.atribut.get("transform");
            if (transform != null)
                mm = MesinSvgJalur.kali(m,
                        MesinSvgJalur.uraiTransform(transform));
            for (MesinSvg.Elemen anak : wadah.anak)
                svg.gambarElemen(anak, mm, new MesinSvg.Gaya(), false);
        } finally {
            svg.kanvas = lama;
            svg.paksaPutih = putihLama;
        }
        return buf;
    }

    private static void terapkanKlip(MesinSvg svg, int[] buf,
            MesinSvg.Elemen klip, double[] m, double[] kotak) {
        double[] mm = m;
        if ("objectBoundingBox".equals(
                klip.atribut.get("clipPathUnits"))) {
            mm = new double[]{kotak[2], 0, 0, kotak[3],
                    kotak[0], kotak[1]};
        }
        int[] masker = renderKePenyangga(svg, klip, mm, true);
        for (int i = 0; i < buf.length; i++) {
            int aMasker = (masker[i] >> 24) & 0xFF;
            int a = ((buf[i] >> 24) & 0xFF) * aMasker / 255;
            buf[i] = (a << 24) | (buf[i] & 0xFFFFFF);
        }
    }

    private static void terapkanMasker(MesinSvg svg, int[] buf,
            MesinSvg.Elemen masker, double[] m, double[] kotak) {
        double[] mm = m;
        if ("objectBoundingBox".equals(
                masker.atribut.get("maskContentUnits"))) {
            mm = new double[]{kotak[2], 0, 0, kotak[3],
                    kotak[0], kotak[1]};
        }
        int[] isi = renderKePenyangga(svg, masker, mm, false);
        boolean alfaSaja = "alpha".equals(masker.atribut.get("mask-type"))
                || "alpha".equals(MesinSvg.gayaDari(masker,
                        "mask-type", ""));
        // Daerah masker (bawaan -10%..120% kotak objek).
        double[] daerah = daerahKotak(masker, kotak, -0.1, -0.1, 1.2, 1.2,
                "maskUnits");
        int w = svg.lebarKanvas, h = svg.tinggiKanvas;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                double faktor = 0;
                if (x >= daerah[0] && x < daerah[0] + daerah[2]
                        && y >= daerah[1] && y < daerah[1] + daerah[3]) {
                    int c = isi[i];
                    double a = ((c >> 24) & 0xFF) / 255.0;
                    if (alfaSaja) faktor = a;
                    else {
                        double lum = 0.2126 * ((c >> 16) & 0xFF)
                                + 0.7152 * ((c >> 8) & 0xFF)
                                + 0.0722 * (c & 0xFF);
                        faktor = a * lum / 255.0;
                    }
                }
                int a = (int) Math.round(
                        ((buf[i] >> 24) & 0xFF) * faktor);
                buf[i] = (a << 24) | (buf[i] & 0xFFFFFF);
            }
    }

    private static double[] daerahKotak(MesinSvg.Elemen e,
            double[] kotak, double dx, double dy, double dw,
            double dh, String atributUnit) {
        if ("userSpaceOnUse".equals(e.atribut.get(atributUnit)))
            return new double[]{0, 0, 1e9, 1e9};
        double x = MesinSvg.persen(e.atribut.get("x"), dx);
        double y = MesinSvg.persen(e.atribut.get("y"), dy);
        double w = MesinSvg.persen(e.atribut.get("width"), dw);
        double h = MesinSvg.persen(e.atribut.get("height"), dh);
        return new double[]{kotak[0] + x * kotak[2],
                kotak[1] + y * kotak[3], w * kotak[2], h * kotak[3]};
    }

    private static void batasiDaerahFilter(int[] buf, int w, int h,
            MesinSvg.Elemen filter, double[] m, double[] kotak) {
        if ("userSpaceOnUse".equals(
                filter.atribut.get("filterUnits"))) return;
        double[] daerah = daerahKotak(filter, kotak, -0.1, -0.1,
                1.2, 1.2, "filterUnits");
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (x < daerah[0] || x >= daerah[0] + daerah[2]
                        || y < daerah[1] || y >= daerah[1] + daerah[3])
                    buf[y * w + x] = 0;
    }

    // ===== Teks =====

    static void gambarTeks(MesinSvg svg, MesinSvg.Elemen e,
            double[] m, MesinSvg.Gaya gaya) {
        double[] xs = MesinSvgJalur.angka(
                e.atribut.getOrDefault("x", "0"));
        double[] ys = MesinSvgJalur.angka(
                e.atribut.getOrDefault("y", "0"));
        double x = xs.length > 0 ? xs[0] : 0;
        double y = ys.length > 0 ? ys[0] : 0;
        String garisDasar = MesinSvg.gayaDari(e, "dominant-baseline",
                e.atribut.getOrDefault("dominant-baseline", ""));
        if (garisDasar.equals("middle") || garisDasar.equals("central"))
            y += gaya.ukuranHuruf * 0.35;
        else if (garisDasar.equals("hanging"))
            y += gaya.ukuranHuruf * 0.8;
        // Kumpulkan potongan teks + tspan berurutan.
        List<Object[]> potongan = new ArrayList<>();
        kumpulkanTeks(e, gaya, potongan, true);
        double totalLebar = 0;
        for (Object[] p : potongan) {
            MesinSvg.Gaya g = (MesinSvg.Gaya) p[1];
            totalLebar += MesinSvgTeks.lebarTeks((String) p[0],
                    g.ukuranHuruf, g.jarakHuruf);
        }
        double kursor = x;
        if ("middle".equals(gaya.jangkarTeks)) kursor -= totalLebar / 2;
        else if ("end".equals(gaya.jangkarTeks)) kursor -= totalLebar;
        for (Object[] p : potongan) {
            String teks = (String) p[0];
            MesinSvg.Gaya g = (MesinSvg.Gaya) p[1];
            MesinSvg.Elemen sumber = (MesinSvg.Elemen) p[2];
            double[] dxs = MesinSvgJalur.angka(
                    sumber.atribut.getOrDefault("dx", ""));
            double[] dys = MesinSvgJalur.angka(
                    sumber.atribut.getOrDefault("dy", ""));
            if (dxs.length > 0) kursor += dxs[0];
            double yy = y + (dys.length > 0 ? dys[0] : 0);
            double[] sxs = MesinSvgJalur.angka(
                    sumber.atribut.getOrDefault("x", ""));
            double[] sys = MesinSvgJalur.angka(
                    sumber.atribut.getOrDefault("y", ""));
            if (sumber != e && sxs.length > 0) kursor = sxs[0];
            if (sumber != e && sys.length > 0) yy = sys[0];
            double[] putar = MesinSvgJalur.angka(
                    sumber.atribut.getOrDefault("rotate",
                            e.atribut.getOrDefault("rotate", "")));
            if (putar.length == 0 && sxs.length <= 1
                    && sys.length <= 1 && dxs.length <= 1
                    && dys.length <= 1) {
                List<MesinSvgJalur.Subpath> jalur =
                        MesinSvgTeks.jalur(teks, kursor, yy,
                                g.ukuranHuruf, g.jarakHuruf,
                                g.miringHuruf, "start");
                gambarJalurTeks(svg, jalur, m, g);
            } else {
                // Daftar x/y/dx/dy/rotate per huruf: nilai
                // terakhir berlaku untuk huruf berikutnya.
                double kx = kursor;
                for (int i = 0; i < teks.length(); i++) {
                    if (sumber != e && i < sxs.length)
                        kx = sxs[i];
                    double hy = sumber != e && i < sys.length
                            ? sys[i] : yy;
                    if (i < dxs.length && !(sumber == e && i == 0))
                        kx += dxs[i];
                    if (i < dys.length && !(sumber == e && i == 0))
                        hy += dys[i];
                    double derajat = putar.length == 0 ? 0
                            : putar[Math.min(i, putar.length - 1)];
                    gambarJalurTeks(svg, MesinSvgTeks.jalurHuruf(
                            teks.charAt(i), kx, hy,
                            g.ukuranHuruf, derajat,
                            g.miringHuruf), m, g);
                    kx += MesinSvgTeks.maju(teks.charAt(i),
                            g.ukuranHuruf, g.jarakHuruf);
                }
            }
            kursor += MesinSvgTeks.lebarTeks(teks, g.ukuranHuruf,
                    g.jarakHuruf);
        }
        // textPath di dalam text.
        for (MesinSvg.Elemen anak : e.anak)
            if (anak.nama.equals("textPath"))
                gambarTeksPath(svg, anak, m, gaya);
    }

    private static void kumpulkanTeks(MesinSvg.Elemen e,
            MesinSvg.Gaya gaya, List<Object[]> potongan,
            boolean akar) {
        String bersih = e.teks.replaceAll("\\s+", " ").trim();
        if (!bersih.isEmpty())
            potongan.add(new Object[]{bersih, gaya, e});
        for (MesinSvg.Elemen anak : e.anak) {
            if (anak.nama.equals("tspan")) {
                MesinSvg.Gaya g = gaya.salin();
                // Gaya tspan diterapkan lewat terapkanGaya privat:
                // salin atribut huruf yang umum di sini.
                String ukuran = anak.atribut.get("font-size");
                if (ukuran != null)
                    g.ukuranHuruf = MesinSvg.panjang(ukuran,
                            g.ukuranHuruf);
                String isi = anak.atribut.get("fill");
                if (isi != null) g.isi = isi;
                String tebal = anak.atribut.get("font-weight");
                if (tebal != null)
                    g.tebalHuruf = tebal.equals("bold");
                kumpulkanTeks(anak, g, potongan, false);
            }
        }
    }

    private static void gambarJalurTeks(MesinSvg svg,
            List<MesinSvgJalur.Subpath> jalur, double[] m,
            MesinSvg.Gaya gaya) {
        MesinSvg.Gaya g = gaya.salin();
        if (!"none".equalsIgnoreCase(g.isi)) {
            g.garis = g.isi;
            g.opasitasGaris = g.opasitasIsi;
        }
        g.isi = "none";
        g.lebarGaris = gaya.ukuranHuruf / 10.0
                * (gaya.tebalHuruf ? 1.7 : 1.05);
        g.dash = null;
        svg.gambarJalur(jalur, m, g);
    }

    private static void gambarTeksPath(MesinSvg svg,
            MesinSvg.Elemen e, double[] m, MesinSvg.Gaya gaya) {
        String href = e.atribut.getOrDefault("href",
                e.atribut.getOrDefault("xlink:href", ""));
        if (!href.startsWith("#")) return;
        MesinSvg.Elemen target = svg.perId.get(href.substring(1));
        if (target == null) return;
        List<MesinSvgJalur.Subpath> jalur =
                MesinSvgBentuk.jalur(target);
        if (jalur == null || jalur.isEmpty()) return;
        List<double[]> titik = jalur.get(0).titik;
        double mulai = MesinSvg.persen(
                e.atribut.get("startOffset"), 0);
        double totalPanjang = 0;
        for (int i = 1; i < titik.size(); i++)
            totalPanjang += Math.hypot(
                    titik.get(i)[0] - titik.get(i - 1)[0],
                    titik.get(i)[1] - titik.get(i - 1)[1]);
        if (mulai <= 1 && e.atribut.getOrDefault("startOffset", "")
                .contains("%"))
            mulai *= totalPanjang;
        String teks = e.teks.replaceAll("\\s+", " ").trim();
        double jarak = mulai;
        for (int i = 0; i < teks.length(); i++) {
            char c = teks.charAt(i);
            double maju = MesinSvgTeks.maju(c, gaya.ukuranHuruf,
                    gaya.jarakHuruf);
            double[] pos = titikPadaJarak(titik, jarak + maju / 2);
            if (pos == null) break;
            List<MesinSvgJalur.Subpath> huruf =
                    MesinSvgTeks.jalurHuruf(c,
                            pos[0] - maju / 2, pos[1],
                            gaya.ukuranHuruf, pos[2], gaya.miringHuruf);
            gambarJalurTeks(svg, huruf, m, gaya);
            jarak += maju;
        }
    }

    private static double[] titikPadaJarak(List<double[]> titik,
            double jarak) {
        double sisa = jarak;
        for (int i = 1; i < titik.size(); i++) {
            double[] a = titik.get(i - 1), b = titik.get(i);
            double panjang = Math.hypot(b[0] - a[0], b[1] - a[1]);
            if (sisa <= panjang) {
                double t = panjang <= 0 ? 0 : sisa / panjang;
                return new double[]{a[0] + (b[0] - a[0]) * t,
                        a[1] + (b[1] - a[1]) * t,
                        Math.toDegrees(Math.atan2(b[1] - a[1],
                                b[0] - a[0]))};
            }
            sisa -= panjang;
        }
        return null;
    }
}
