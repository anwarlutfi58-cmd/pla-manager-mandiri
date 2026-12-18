package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Pecahan MesinTeksDokumen: paket ZIP+XML cadangan (docx/xlsx/pptx/
 * odt/ods/odp/epub bentuk sederhana). Dipindah apa adanya dari
 * MesinTeksDokumen supaya berkas pendek; perilaku tidak berubah.
 */
final class MesinTeksDokumenZip {
    private MesinTeksDokumenZip() {}

    // ---- Paket ZIP+XML: docx/xlsx/pptx/odt/ods/odp/epub ----

    static Map<String, byte[]> bacaZip(byte[] data) throws Exception {
        Map<String, byte[]> isi = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(data))) {
            ZipEntry entri;
            byte[] buf = new byte[16384];
            while ((entri = zip.getNextEntry()) != null) {
                if (entri.isDirectory()) continue;
                ByteArrayOutputStream keluar = new ByteArrayOutputStream();
                int n;
                while ((n = zip.read(buf)) > 0) keluar.write(buf, 0, n);
                isi.put(entri.getName(), keluar.toByteArray());
                if (isi.size() > 4000) break;
            }
        }
        if (isi.isEmpty()) throw new Exception("paket dokumen kosong");
        return isi;
    }

    static String teksPaketZip(byte[] data, String ext) throws Exception {
        Map<String, byte[]> isi = bacaZip(data);
        StringBuilder sb = new StringBuilder();
        if (ext.equals("epub")) {
            for (String nama : urutanEpub(isi)) {
                byte[] b = isi.get(nama);
                if (b != null) tambah(sb, MesinTeksDokumen.teksDariXml(MesinTeksDokumen.dekodeTeks(b).teks));
            }
            if (sb.length() == 0) throw new Exception("isi epub tidak ditemukan");
            return sb.toString().trim();
        }
        if (ext.startsWith("xls") || ext.startsWith("xlt")) {
            List<String> bersama = stringBersamaXlsx(isi);
            List<String> lembar = namaBerawalan(isi, "xl/worksheets/sheet");
            for (String nama : lembar) {
                tambah(sb, teksLembarXlsx(
                        new String(isi.get(nama), StandardCharsets.UTF_8),
                        bersama));
            }
            if (sb.length() == 0 && !bersama.isEmpty())
                for (String s : bersama) tambah(sb, s);
            return wajib(sb, "isi lembar kerja tidak ditemukan");
        }
        if (ext.startsWith("ppt") || ext.startsWith("pps")
                || ext.startsWith("pot")) {
            for (String nama : namaBerawalan(isi, "ppt/slides/slide"))
                tambah(sb, MesinTeksDokumen.teksDariXml(new String(isi.get(nama),
                        StandardCharsets.UTF_8)));
            return wajib(sb, "isi slide tidak ditemukan");
        }
        if (ext.startsWith("od") || ext.startsWith("ot") || ext.equals("sxw")) {
            byte[] konten = isi.get("content.xml");
            if (konten == null) throw new Exception("content.xml tidak ada");
            return wajib(new StringBuilder(
                    MesinTeksDokumen.teksDariXml(MesinTeksDokumen.dekodeTeks(konten).teks)),
                    "isi dokumen tidak ditemukan");
        }
        // docx dan keluarga: dokumen utama + kepala/kaki/catatan kaki.
        String[] urutan = {"word/document.xml", "word/footnotes.xml",
                "word/endnotes.xml"};
        for (String nama : urutan) {
            byte[] b = isi.get(nama);
            if (b != null) tambah(sb, MesinTeksDokumen.teksDariXml(
                    new String(b, StandardCharsets.UTF_8)));
        }
        for (String nama : namaBerawalan(isi, "word/header"))
            tambah(sb, MesinTeksDokumen.teksDariXml(new String(isi.get(nama),
                    StandardCharsets.UTF_8)));
        for (String nama : namaBerawalan(isi, "word/footer"))
            tambah(sb, MesinTeksDokumen.teksDariXml(new String(isi.get(nama),
                    StandardCharsets.UTF_8)));
        if (sb.length() == 0) {
            // Paket zip lain (fb2.zip dsb): ambil xml/html apa pun.
            for (String nama : namaBerawalan(isi, ""))
                if (nama.endsWith(".xml") || nama.endsWith(".html")
                        || nama.endsWith(".xhtml") || nama.endsWith(".fb2"))
                    tambah(sb, MesinTeksDokumen.teksDariXml(MesinTeksDokumen.dekodeTeks(isi.get(nama)).teks));
        }
        return wajib(sb, "isi dokumen tidak ditemukan");
    }

    private static String wajib(StringBuilder sb, String pesan) throws Exception {
        String s = sb.toString().trim();
        if (s.isEmpty()) throw new Exception(pesan);
        return s;
    }

    private static void tambah(StringBuilder sb, String bagian) {
        if (bagian == null) return;
        String b = bagian.trim();
        if (b.isEmpty()) return;
        if (sb.length() > 0) sb.append("\n\n");
        sb.append(b);
    }

    /** Nama entri berawalan tertentu, urut nomor alami (slide2 < slide10). */
    private static List<String> namaBerawalan(Map<String, byte[]> isi,
                                              String awalan) {
        List<String> hasil = new ArrayList<>();
        for (String nama : isi.keySet())
            if (nama.startsWith(awalan) && nama.endsWith(".xml"))
                hasil.add(nama);
        Collections.sort(hasil, new Comparator<String>() {
            public int compare(String a, String b) {
                return Integer.compare(nomorAkhir(a), nomorAkhir(b)) != 0
                        ? Integer.compare(nomorAkhir(a), nomorAkhir(b))
                        : a.compareTo(b);
            }
        });
        return hasil;
    }

    private static int nomorAkhir(String nama) {
        String dasar = nama.replaceAll("\\.xml$", "");
        int i = dasar.length();
        while (i > 0 && Character.isDigit(dasar.charAt(i - 1))) i--;
        if (i == dasar.length()) return 0;
        try { return Integer.parseInt(dasar.substring(i)); }
        catch (Exception e) { return 0; }
    }

    private static List<String> urutanEpub(Map<String, byte[]> isi) {
        List<String> hasil = new ArrayList<>();
        try {
            byte[] wadah = isi.get("META-INF/container.xml");
            String opf = null;
            if (wadah != null) {
                String xml = new String(wadah, StandardCharsets.UTF_8);
                int i = xml.indexOf("full-path");
                if (i >= 0) {
                    int q1 = xml.indexOf('"', i);
                    int q2 = q1 < 0 ? -1 : xml.indexOf('"', q1 + 1);
                    if (q2 > q1) opf = xml.substring(q1 + 1, q2);
                }
            }
            if (opf != null && isi.containsKey(opf)) {
                String xml = new String(isi.get(opf), StandardCharsets.UTF_8);
                String folder = opf.contains("/")
                        ? opf.substring(0, opf.lastIndexOf('/') + 1) : "";
                Map<String, String> manifest = new HashMap<>();
                for (String tag : tagXml(xml, "item")) {
                    String id = atribut(tag, "id");
                    String href = atribut(tag, "href");
                    if (id != null && href != null)
                        manifest.put(id, folder + href);
                }
                for (String tag : tagXml(xml, "itemref")) {
                    String idref = atribut(tag, "idref");
                    String href = idref == null ? null : manifest.get(idref);
                    if (href != null && isi.containsKey(href)
                            && !hasil.contains(href)) hasil.add(href);
                }
            }
        } catch (Exception ignored) {}
        if (hasil.isEmpty()) {
            for (String nama : isi.keySet()) {
                String r = nama.toLowerCase(Locale.US);
                if (r.endsWith(".xhtml") || r.endsWith(".html")
                        || r.endsWith(".htm")) hasil.add(nama);
            }
            Collections.sort(hasil);
        }
        return hasil;
    }

    private static List<String> tagXml(String xml, String nama) {
        List<String> hasil = new ArrayList<>();
        String cari = "<" + nama;
        int i = 0;
        while ((i = xml.indexOf(cari, i)) >= 0) {
            int akhir = xml.indexOf('>', i);
            if (akhir < 0) break;
            hasil.add(xml.substring(i, akhir + 1));
            i = akhir + 1;
        }
        return hasil;
    }

    private static String atribut(String tag, String nama) {
        int i = tag.indexOf(nama + "=");
        if (i < 0) return null;
        int q1 = tag.indexOf('"', i);
        if (q1 < 0) q1 = tag.indexOf('\'', i);
        if (q1 < 0) return null;
        char q = tag.charAt(q1);
        int q2 = tag.indexOf(q, q1 + 1);
        return q2 < 0 ? null : tag.substring(q1 + 1, q2);
    }

    private static List<String> stringBersamaXlsx(Map<String, byte[]> isi) {
        List<String> hasil = new ArrayList<>();
        byte[] b = isi.get("xl/sharedStrings.xml");
        if (b == null) return hasil;
        String xml = new String(b, StandardCharsets.UTF_8);
        // Tiap <si> satu string; isinya bisa beberapa <t>.
        int i = 0;
        while (true) {
            int mulai = xml.indexOf("<si>", i);
            if (mulai < 0) mulai = xml.indexOf("<si ", i);
            if (mulai < 0) break;
            int akhir = xml.indexOf("</si>", mulai);
            if (akhir < 0) break;
            hasil.add(MesinTeksDokumen.teksDariXml(xml.substring(mulai, akhir)));
            i = akhir + 5;
        }
        return hasil;
    }

    private static String teksLembarXlsx(String xml, List<String> bersama) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (true) {
            int baris = xml.indexOf("<row", i);
            if (baris < 0) break;
            int akhirBaris = xml.indexOf("</row>", baris);
            if (akhirBaris < 0) break;
            String isiBaris = xml.substring(baris, akhirBaris);
            List<String> sel = new ArrayList<>();
            int j = 0;
            while (true) {
                int c = isiBaris.indexOf("<c ", j);
                if (c < 0) c = isiBaris.indexOf("<c>", j);
                if (c < 0) break;
                int akhirC = isiBaris.indexOf("</c>", c);
                if (akhirC < 0) break;
                String tagC = isiBaris.substring(c,
                        Math.min(isiBaris.length(), c + 200));
                String badan = isiBaris.substring(c, akhirC);
                String nilai = nilaiTag(badan, "v");
                if (nilai == null) nilai = MesinTeksDokumen.teksDariXml(badan);
                else if (tagC.contains("t=\"s\"")) {
                    try {
                        int idx = Integer.parseInt(nilai.trim());
                        nilai = idx >= 0 && idx < bersama.size()
                                ? bersama.get(idx) : nilai;
                    } catch (Exception ignored) {}
                }
                sel.add(nilai == null ? "" : nilai.trim());
                j = akhirC + 4;
            }
            String gabung = String.join("\t", sel).trim();
            if (!gabung.isEmpty()) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(gabung);
            }
            i = akhirBaris + 6;
        }
        return sb.toString();
    }

    private static String nilaiTag(String xml, String nama) {
        int i = xml.indexOf("<" + nama + ">");
        if (i < 0) return null;
        int akhir = xml.indexOf("</" + nama + ">", i);
        if (akhir < 0) return null;
        return MesinTeksDokumen.entitasXml(xml.substring(i + nama.length() + 2, akhir));
    }

    // ---- XML/HTML menjadi teks ----
}
