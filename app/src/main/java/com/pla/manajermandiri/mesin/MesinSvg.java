package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Perender SVG menjadi gambar tulisan sendiri: bentuk dasar,
 * path, grup, transform, use, gradien linear/radial, warna
 * nama/hex/rgb, opasitas, dash, teks (huruf garis sendiri),
 * filter, mask, dan clipPath. Ukuran keluaran dari
 * width/height/viewBox, dibatasi sisi maks pemanggil.
 */
public final class MesinSvg {
    private MesinSvg() {}

    static final class Elemen {
        String nama;
        final Map<String, String> atribut = new HashMap<>();
        final List<Elemen> anak = new ArrayList<>();
        String teks = "";
    }

    static final class Gaya {
        String isi = "#000000", garis = "none", aturanIsi = "nonzero";
        double lebarGaris = 1, opasitas = 1, opasitasIsi = 1;
        double opasitasGaris = 1;
        String dash;
        double ukuranHuruf = 16, jarakHuruf = 0;
        boolean tebalHuruf = false, miringHuruf = false;
        String jangkarTeks = "start";
        Gaya salin() {
            Gaya g = new Gaya();
            g.isi = isi; g.garis = garis; g.aturanIsi = aturanIsi;
            g.lebarGaris = lebarGaris; g.opasitas = opasitas;
            g.opasitasIsi = opasitasIsi; g.opasitasGaris = opasitasGaris;
            g.dash = dash;
            g.ukuranHuruf = ukuranHuruf; g.jarakHuruf = jarakHuruf;
            g.tebalHuruf = tebalHuruf; g.miringHuruf = miringHuruf;
            g.jangkarTeks = jangkarTeks;
            return g;
        }
    }

    final Map<String, Elemen> perId = new HashMap<>();
    int lebarKanvas, tinggiKanvas;
    int[] kanvas;
    boolean paksaPutih;
    final java.util.Set<Elemen> sedangEfek =
            java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<>());

    public static boolean kenali(byte[] d) {
        if (d == null || d.length < 10) return false;
        String kepala = new String(d, 0, Math.min(d.length, 4096),
                StandardCharsets.UTF_8);
        return kepala.contains("<svg");
    }

    public static MesinGambarFormat.Gambar render(byte[] d, int maksSisi)
            throws Exception {
        return new MesinSvg().jalankan(d, maksSisi);
    }

    private MesinGambarFormat.Gambar jalankan(byte[] d, int maksSisi)
            throws Exception {
        String teks = new String(d, StandardCharsets.UTF_8);
        Elemen akar = MesinSvgXml.urai(teks);
        if (akar == null || !akar.nama.equals("svg"))
            throw new Exception("bukan SVG");
        kumpulkanId(akar);
        double[] viewBox = MesinSvgJalur.angka(
                akar.atribut.getOrDefault("viewBox", ""));
        double lebarSvg = panjang(akar.atribut.get("width"), 0);
        double tinggiSvg = panjang(akar.atribut.get("height"), 0);
        double vbX = 0, vbY = 0, vbW, vbH;
        if (viewBox.length >= 4) {
            vbX = viewBox[0]; vbY = viewBox[1];
            vbW = viewBox[2]; vbH = viewBox[3];
        } else {
            vbW = lebarSvg > 0 ? lebarSvg : 300;
            vbH = tinggiSvg > 0 ? tinggiSvg : 150;
        }
        if (lebarSvg <= 0) lebarSvg = vbW;
        if (tinggiSvg <= 0) tinggiSvg = vbH;
        double skalaBatas = Math.min(1.0,
                maksSisi / Math.max(lebarSvg, tinggiSvg));
        if (Math.max(lebarSvg, tinggiSvg) < maksSisi
                && akar.atribut.get("width") == null)
            skalaBatas = maksSisi / Math.max(lebarSvg, tinggiSvg);
        lebarKanvas = Math.max(1, (int) Math.round(lebarSvg * skalaBatas));
        tinggiKanvas = Math.max(1, (int) Math.round(tinggiSvg * skalaBatas));
        kanvas = new int[lebarKanvas * tinggiKanvas];
        // Matriks viewBox -> kanvas, preserveAspectRatio meet tengah.
        double sx = lebarKanvas / vbW, sy = tinggiKanvas / vbH;
        String par = akar.atribut.getOrDefault("preserveAspectRatio", "");
        double[] matriks;
        if (par.contains("none")) {
            matriks = new double[]{sx, 0, 0, sy, -vbX * sx, -vbY * sy};
        } else {
            double s = par.contains("slice") ? Math.max(sx, sy)
                    : Math.min(sx, sy);
            double geserX = (lebarKanvas - vbW * s) / 2 - vbX * s;
            double geserY = (tinggiKanvas - vbH * s) / 2 - vbY * s;
            if (par.contains("xMin")) geserX = -vbX * s;
            if (par.contains("xMax")) geserX = lebarKanvas - vbW * s - vbX * s;
            if (par.contains("yMin")) geserY = -vbY * s;
            if (par.contains("yMax")) geserY = tinggiKanvas - vbH * s - vbY * s;
            matriks = new double[]{s, 0, 0, s, geserX, geserY};
        }
        gambarElemen(akar, matriks, new Gaya(), true);
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(
                lebarKanvas, tinggiKanvas);
        g.argb = kanvas;
        return g;
    }

    private void kumpulkanId(Elemen e) {
        String id = e.atribut.get("id");
        if (id != null) perId.put(id, e);
        for (Elemen a : e.anak) kumpulkanId(a);
    }

    void gambarElemen(Elemen e, double[] matriks, Gaya gayaInduk,
            boolean akar) {
        Gaya gaya = gayaInduk.salin();
        terapkanGaya(e, gaya);
        if ("none".equals(e.atribut.get("display"))
                || gayaDari(e, "display", "").equals("none")) return;
        double[] m = matriks;
        String transform = e.atribut.get("transform");
        if (transform != null && !akar)
            m = MesinSvgJalur.kali(m, MesinSvgJalur.uraiTransform(transform));
        if (!akar && !paksaPutih && !sedangEfek.contains(e)
                && (MesinSvgEfek.rujukan(this, e, "clip-path") != null
                        || MesinSvgEfek.rujukan(this, e, "mask") != null
                        || MesinSvgEfek.rujukan(this, e, "filter") != null)) {
            MesinSvgEfek.gambarDenganEfek(this, e, matriks, gayaInduk, m, gaya);
            return;
        }
        switch (e.nama) {
            case "svg": case "g": case "a": case "switch":
                for (Elemen a : e.anak) gambarElemen(a, m, gaya, false);
                return;
            case "defs": case "title": case "desc": case "metadata":
            case "style": case "linearGradient": case "radialGradient":
            case "clipPath": case "mask": case "filter": case "pattern":
                return;
            case "use": {
                String href = e.atribut.getOrDefault("href",
                        e.atribut.getOrDefault("xlink:href", ""));
                if (href.startsWith("#")) {
                    Elemen target = perId.get(href.substring(1));
                    if (target != null) {
                        double[] mu = m;
                        double ux = panjang(e.atribut.get("x"), 0);
                        double uy = panjang(e.atribut.get("y"), 0);
                        if (ux != 0 || uy != 0) {
                            double[] geser = MesinSvgJalur.identitas();
                            geser[4] = ux; geser[5] = uy;
                            mu = MesinSvgJalur.kali(mu, geser);
                        }
                        gambarElemen(target, mu, gaya, false);
                    }
                }
                return;
            }
            case "rect": case "circle": case "ellipse": case "line":
            case "polyline": case "polygon": case "path": {
                List<MesinSvgJalur.Subpath> jalur = MesinSvgBentuk.jalur(e);
                if (jalur == null || jalur.isEmpty()) return;
                gambarJalur(jalur, m, gaya);
                return;
            }
            case "text": {
                MesinSvgEfek.gambarTeks(this, e, m, gaya);
                return;
            }
            case "image": {
                // Gambar tertanam data: URI base64 png/jpeg.
                String href = e.atribut.getOrDefault("href",
                        e.atribut.getOrDefault("xlink:href", ""));
                gambarTertanam(e, href, m, gaya);
                return;
            }
            default:
                for (Elemen a : e.anak) gambarElemen(a, m, gaya, false);
        }
    }

    private void gambarTertanam(Elemen e, String href, double[] m,
            Gaya gaya) {
        try {
            if (!href.startsWith("data:") || !href.contains("base64,"))
                return;
            String b64 = href.substring(href.indexOf("base64,") + 7);
            byte[] data = java.util.Base64.getMimeDecoder().decode(b64);
            MesinGambarFormat.Gambar g = null;
            try { g = MesinPng.dekode(data); }
            catch (Exception ignored) {
                try { g = MesinJpeg.dekode(data); }
                catch (Exception ignored2) {}
            }
            if (g == null) return;
            double x = panjang(e.atribut.get("x"), 0);
            double y = panjang(e.atribut.get("y"), 0);
            double w = panjang(e.atribut.get("width"), g.lebar);
            double h = panjang(e.atribut.get("height"), g.tinggi);
            double[] sudut = MesinSvgJalur.terapkan(m, x, y);
            double[] sudut2 = MesinSvgJalur.terapkan(m, x + w, y + h);
            int x0 = (int) Math.round(Math.min(sudut[0], sudut2[0]));
            int x1 = (int) Math.round(Math.max(sudut[0], sudut2[0]));
            int y0 = (int) Math.round(Math.min(sudut[1], sudut2[1]));
            int y1 = (int) Math.round(Math.max(sudut[1], sudut2[1]));
            for (int py = Math.max(0, y0); py < Math.min(tinggiKanvas, y1);
                    py++)
                for (int px = Math.max(0, x0);
                        px < Math.min(lebarKanvas, x1); px++) {
                    int sx = (px - x0) * g.lebar / Math.max(1, x1 - x0);
                    int sy = (py - y0) * g.tinggi / Math.max(1, y1 - y0);
                    int warna = g.argb[sy * g.lebar + sx];
                    MesinSvgRaster.campur(kanvas, py * lebarKanvas + px,
                            warna, gaya.opasitas);
                }
        } catch (Exception ignored) {}
    }

    void gambarJalur(List<MesinSvgJalur.Subpath> jalur,
            double[] m, Gaya gaya) {
        if (paksaPutih) {
            MesinSvgRaster.isi(kanvas, lebarKanvas, tinggiKanvas,
                    jalur, m, "evenodd".equals(gaya.aturanIsi),
                    (x, y) -> 0xFFFFFFFF);
            return;
        }
        double[] batas = batasJalur(jalur);
        if (!"none".equalsIgnoreCase(gaya.isi)) {
            MesinSvgRaster.Pewarna pewarna = pewarna(gaya.isi,
                    gaya.opasitas * gaya.opasitasIsi, m, batas);
            if (pewarna != null)
                MesinSvgRaster.isi(kanvas, lebarKanvas, tinggiKanvas,
                        jalur, m, "evenodd".equals(gaya.aturanIsi), pewarna);
        }
        if (!"none".equalsIgnoreCase(gaya.garis) && gaya.lebarGaris > 0) {
            MesinSvgRaster.Pewarna pewarna = pewarna(gaya.garis,
                    gaya.opasitas * gaya.opasitasGaris, m, batas);
            double[] dash = null;
            if (gaya.dash != null && !gaya.dash.equals("none")) {
                dash = MesinSvgJalur.angka(gaya.dash);
                double skala = MesinSvgJalur.skalaRata(m);
                for (int i = 0; i < dash.length; i++) dash[i] *= skala;
            }
            if (pewarna != null)
                MesinSvgRaster.garis(kanvas, lebarKanvas, tinggiKanvas,
                        jalur, m,
                        gaya.lebarGaris * MesinSvgJalur.skalaRata(m),
                        pewarna, dash);
        }
    }

    private double[] batasJalur(List<MesinSvgJalur.Subpath> jalur) {
        double minX = 1e9, minY = 1e9, maxX = -1e9, maxY = -1e9;
        for (MesinSvgJalur.Subpath s : jalur)
            for (double[] t : s.titik) {
                minX = Math.min(minX, t[0]); maxX = Math.max(maxX, t[0]);
                minY = Math.min(minY, t[1]); maxY = Math.max(maxY, t[1]);
            }
        return new double[]{minX, minY, maxX - minX, maxY - minY};
    }

    private MesinSvgRaster.Pewarna pewarna(String nilai, double opasitas,
            double[] m, double[] batas) {
        if (nilai == null) return null;
        nilai = nilai.trim();
        if (nilai.startsWith("url(")) {
            int buka = nilai.indexOf('#');
            int tutup = nilai.indexOf(')', buka);
            if (buka < 0 || tutup < 0) return null;
            Elemen grad = perId.get(nilai.substring(buka + 1, tutup));
            if (grad == null) return null;
            return MesinSvgGradien.pewarnaGradien(grad, opasitas, m, batas, perId);
        }
        int warna = MesinSvgWarna.urai(nilai);
        int a = (int) Math.round(((warna >> 24) & 0xFF) * opasitas);
        int hasil = (a << 24) | (warna & 0xFFFFFF);
        return (x, y) -> hasil;
    }

    private void terapkanGaya(Elemen e, Gaya gaya) {
        String isi = gayaDari(e, "fill", e.atribut.get("fill"));
        if (isi != null) gaya.isi = isi;
        String garis = gayaDari(e, "stroke", e.atribut.get("stroke"));
        if (garis != null) gaya.garis = garis;
        String lebar = gayaDari(e, "stroke-width",
                e.atribut.get("stroke-width"));
        if (lebar != null) gaya.lebarGaris = panjang(lebar, gaya.lebarGaris);
        String op = gayaDari(e, "opacity", e.atribut.get("opacity"));
        if (op != null) gaya.opasitas *= angkaSederhana(op, 1);
        String opIsi = gayaDari(e, "fill-opacity",
                e.atribut.get("fill-opacity"));
        if (opIsi != null) gaya.opasitasIsi = angkaSederhana(opIsi, 1);
        String opGaris = gayaDari(e, "stroke-opacity",
                e.atribut.get("stroke-opacity"));
        if (opGaris != null) gaya.opasitasGaris = angkaSederhana(opGaris, 1);
        String aturan = gayaDari(e, "fill-rule",
                e.atribut.get("fill-rule"));
        if (aturan != null) gaya.aturanIsi = aturan;
        String dash = gayaDari(e, "stroke-dasharray",
                e.atribut.get("stroke-dasharray"));
        if (dash != null) gaya.dash = dash;
        String ukuran = gayaDari(e, "font-size",
                e.atribut.get("font-size"));
        if (ukuran != null)
            gaya.ukuranHuruf = panjang(ukuran, gaya.ukuranHuruf);
        String tebal = gayaDari(e, "font-weight",
                e.atribut.get("font-weight"));
        if (tebal != null)
            gaya.tebalHuruf = tebal.equals("bold")
                    || tebal.equals("bolder")
                    || angkaSederhana(tebal, 400) >= 600;
        String miring = gayaDari(e, "font-style",
                e.atribut.get("font-style"));
        if (miring != null)
            gaya.miringHuruf = miring.equals("italic")
                    || miring.equals("oblique");
        String jarak = gayaDari(e, "letter-spacing",
                e.atribut.get("letter-spacing"));
        if (jarak != null && !jarak.equals("normal"))
            gaya.jarakHuruf = panjang(jarak, 0);
        String jangkar = gayaDari(e, "text-anchor",
                e.atribut.get("text-anchor"));
        if (jangkar != null) gaya.jangkarTeks = jangkar;
        String aturanKlip = gayaDari(e, "clip-rule",
                e.atribut.get("clip-rule"));
        if (aturanKlip != null) gaya.aturanIsi = aturanKlip;
    }

    static String gayaDari(Elemen e, String nama, String bawaan) {
        String style = e.atribut.get("style");
        if (style != null) {
            for (String bagian : style.split(";")) {
                int titik = bagian.indexOf(':');
                if (titik > 0 && bagian.substring(0, titik).trim()
                        .equals(nama))
                    return bagian.substring(titik + 1).trim();
            }
        }
        return bawaan;
    }

    static double panjang(String s, double bawaan) {
        if (s == null) return bawaan;
        s = s.trim();
        double faktor = 1;
        if (s.endsWith("pt")) { faktor = 96 / 72.0; s = s.substring(0, s.length() - 2); }
        else if (s.endsWith("pc")) { faktor = 16; s = s.substring(0, s.length() - 2); }
        else if (s.endsWith("mm")) { faktor = 96 / 25.4; s = s.substring(0, s.length() - 2); }
        else if (s.endsWith("cm")) { faktor = 96 / 2.54; s = s.substring(0, s.length() - 2); }
        else if (s.endsWith("in")) { faktor = 96; s = s.substring(0, s.length() - 2); }
        else if (s.endsWith("px")) s = s.substring(0, s.length() - 2);
        else if (s.endsWith("%")) {
            try { return Double.parseDouble(s.substring(0, s.length() - 1)) / 100; }
            catch (Exception e) { return bawaan; }
        }
        try { return Double.parseDouble(s) * faktor; }
        catch (Exception e) { return bawaan; }
    }

    static double persen(String s, double bawaan) {
        if (s == null) return bawaan;
        s = s.trim();
        try {
            if (s.endsWith("%"))
                return Double.parseDouble(s.substring(0, s.length() - 1)) / 100;
            return Double.parseDouble(s);
        } catch (Exception e) { return bawaan; }
    }

    static double angkaSederhana(String s, double bawaan) {
        if (s == null) return bawaan;
        try {
            s = s.trim();
            if (s.endsWith("%"))
                return Double.parseDouble(s.substring(0, s.length() - 1)) / 100;
            return Double.parseDouble(s);
        } catch (Exception e) { return bawaan; }
    }

}
