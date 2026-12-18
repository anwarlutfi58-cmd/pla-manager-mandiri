package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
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
 * Mesin teks & dokumen tulisan sendiri.
 *
 * - Dekode teks dengan pengenalan BOM (UTF-8/16/32), deklarasi
 *   encoding XML (&lt;?xml encoding="..."?&gt;), UTF-8 ketat, dan
 *   cadangan Windows-1252 untuk txt lama dari Windows. Hasil simpan
 *   memakai charset+BOM yang sama, jadi berkas tidak berubah jenis.
 * - Baca isi dokumen kantor sebagai teks polos tanpa aplikasi lain:
 *   docx/docm/dotx, xlsx/xlsm/xltx, pptx/pptm/ppsx/potx,
 *   odt/ods/odp/ott/ots/otp/sxw, fodt/fods/fodp (XML datar), epub,
 *   fb2, abw, rtf, mobi (PalmDOC), dan dokumen biner lama
 *   doc/xls/ppt (ekstrak rentetan teks dasar dari wadah OLE).
 *   Ini kemampuan BACA; suntingan disimpan sebagai salinan .txt,
 *   bukan menimpa format kantornya (dijelaskan di layar PLA Teks).
 */
public final class MesinTeksDokumen {
    private MesinTeksDokumen() {}

    public static final class HasilTeks {
        public String teks = "";
        public String charset = "UTF-8";
        public boolean bom = false;
    }

    // ===== Dekode / enkode teks =====

    public static HasilTeks dekodeTeks(byte[] data) {
        HasilTeks h = new HasilTeks();
        if (data == null || data.length == 0) return h;
        // BOM menentukan charset dengan pasti.
        if (data.length >= 3 && (data[0] & 0xFF) == 0xEF
                && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            h.charset = "UTF-8"; h.bom = true;
            h.teks = new String(data, 3, data.length - 3, StandardCharsets.UTF_8);
            return h;
        }
        if (data.length >= 4 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xFE && data[2] == 0 && data[3] == 0) {
            h.charset = "UTF-32LE"; h.bom = true;
            h.teks = new String(data, 4, data.length - 4, charsetAman("UTF-32LE"));
            return h;
        }
        if (data.length >= 4 && data[0] == 0 && data[1] == 0
                && (data[2] & 0xFF) == 0xFE && (data[3] & 0xFF) == 0xFF) {
            h.charset = "UTF-32BE"; h.bom = true;
            h.teks = new String(data, 4, data.length - 4, charsetAman("UTF-32BE"));
            return h;
        }
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xFE) {
            h.charset = "UTF-16LE"; h.bom = true;
            h.teks = new String(data, 2, data.length - 2, StandardCharsets.UTF_16LE);
            return h;
        }
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFE
                && (data[1] & 0xFF) == 0xFF) {
            h.charset = "UTF-16BE"; h.bom = true;
            h.teks = new String(data, 2, data.length - 2, StandardCharsets.UTF_16BE);
            return h;
        }
        // XML tanpa BOM: deklarasi encoding di kepala berkas.
        String deklarasi = encodingDeklarasiXml(data);
        if (deklarasi != null) {
            Charset cs = charsetAman(deklarasi);
            if (cs != null) {
                h.charset = cs.name();
                h.teks = new String(data, cs);
                return h;
            }
        }
        // UTF-16 tanpa BOM: pola nol berselang yang kuat.
        String pola = polaUtf16(data);
        if (pola != null) {
            h.charset = pola;
            h.teks = new String(data, charsetAman(pola));
            return h;
        }
        // UTF-8 ketat; gagal berarti teks lama satu-byte.
        try {
            h.teks = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data)).toString();
            h.charset = "UTF-8";
        } catch (Exception e) {
            h.charset = "windows-1252";
            h.teks = new String(data, charsetAman("windows-1252"));
        }
        return h;
    }

    public static byte[] enkodeTeks(String teks, String charset, boolean bom) {
        Charset cs = charsetAman(charset == null ? "UTF-8" : charset);
        if (cs == null) cs = StandardCharsets.UTF_8;
        byte[] isi = (teks == null ? "" : teks).getBytes(cs);
        if (!bom) return isi;
        byte[] tanda;
        String nama = cs.name().toUpperCase(Locale.US);
        if (nama.equals("UTF-8")) tanda = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        else if (nama.equals("UTF-16LE")) tanda = new byte[]{(byte) 0xFF, (byte) 0xFE};
        else if (nama.equals("UTF-16BE")) tanda = new byte[]{(byte) 0xFE, (byte) 0xFF};
        else if (nama.equals("UTF-32LE")) tanda = new byte[]{(byte) 0xFF, (byte) 0xFE, 0, 0};
        else if (nama.equals("UTF-32BE")) tanda = new byte[]{0, 0, (byte) 0xFE, (byte) 0xFF};
        else return isi;
        byte[] hasil = new byte[tanda.length + isi.length];
        System.arraycopy(tanda, 0, hasil, 0, tanda.length);
        System.arraycopy(isi, 0, hasil, tanda.length, isi.length);
        return hasil;
    }

    private static Charset charsetAman(String nama) {
        try { return Charset.forName(nama); } catch (Exception e) { return null; }
    }

    private static String encodingDeklarasiXml(byte[] data) {
        int n = Math.min(data.length, 256);
        String kepala = new String(data, 0, n, StandardCharsets.US_ASCII);
        String rendah = kepala.toLowerCase(Locale.US);
        if (!rendah.contains("<?xml")) return null;
        int i = rendah.indexOf("encoding");
        if (i < 0) return null;
        int sama = kepala.indexOf('=', i);
        if (sama < 0) return null;
        int p = sama + 1;
        while (p < kepala.length() && Character.isWhitespace(kepala.charAt(p))) p++;
        if (p >= kepala.length()) return null;
        char kutip = kepala.charAt(p);
        if (kutip != '"' && kutip != '\'') return null;
        int akhir = kepala.indexOf(kutip, p + 1);
        if (akhir < 0) return null;
        return kepala.substring(p + 1, akhir).trim();
    }

    private static String polaUtf16(byte[] data) {
        int n = Math.min(data.length, 512);
        if (n < 8) return null;
        int nolGenap = 0, nolGanjil = 0, pasangan = 0;
        for (int i = 0; i + 1 < n; i += 2) {
            pasangan++;
            if (data[i] == 0 && data[i + 1] != 0) nolGenap++;
            if (data[i + 1] == 0 && data[i] != 0) nolGanjil++;
        }
        if (pasangan == 0) return null;
        if (nolGanjil > pasangan * 0.6) return "UTF-16LE";
        if (nolGenap > pasangan * 0.6) return "UTF-16BE";
        return null;
    }

    // ===== Baca dokumen sebagai teks =====

    /** true bila ekstensi dokumen yang bisa dibaca sendiri. */
    public static boolean dokumenBisaBaca(String ext) {
        return ext != null && DOKUMEN_BACA.contains(ext.toLowerCase(Locale.US));
    }

    private static final java.util.Set<String> DOKUMEN_BACA =
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "doc", "docx", "docm", "dotx", "dotm",
                    "xls", "xlsx", "xlsm", "xltx", "xltm",
                    "ppt", "pptx", "pptm", "ppsx", "ppsm", "potx", "potm",
                    "odt", "ods", "odp", "ott", "ots", "otp", "sxw",
                    "fodt", "fods", "fodp", "epub", "fb2", "abw",
                    "rtf", "mobi", "prc"));

    /**
     * Isi dokumen sebagai teks polos. Melempar Exception dengan pesan
     * Bahasa Indonesia bila formatnya tidak terbaca.
     */
    public static String ekstrakTeksDokumen(byte[] data, String ext)
            throws Exception {
        if (data == null || data.length == 0)
            throw new Exception("dokumen kosong");
        String e = ext == null ? "" : ext.toLowerCase(Locale.US);
        switch (e) {
            case "rtf":
                return teksRtf(new String(data, charsetAman("windows-1252")));
            case "fb2": case "abw": case "fodt": case "fods": case "fodp":
                return teksDariXml(dekodeTeks(data).teks);
            case "doc": case "xls": case "ppt":
                return teksDokumenBinerLama(data);
            case "mobi": case "prc":
                return teksMobi(data);
            default:
                if (data.length >= 4 && data[0] == 'P' && data[1] == 'K')
                    return teksPaketZip(data, e);
                // Cadangan: mungkin teks polos salah ekstensi.
                HasilTeks h = dekodeTeks(data);
                if (tampakTeks(h.teks)) return h.teks;
                throw new Exception("format dokumen " + e
                        + " tidak terbaca mesin sendiri");
        }
    }

    private static boolean tampakTeks(String s) {
        if (s.isEmpty()) return false;
        int baik = 0, n = Math.min(s.length(), 2000);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t' || c >= 0x20) baik++;
        }
        return baik > n * 0.95;
    }

    // ---- Paket ZIP+XML: docx/xlsx/pptx/odt/ods/odp/epub ----

    private static Map<String, byte[]> bacaZip(byte[] data) throws Exception {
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

    private static String teksPaketZip(byte[] data, String ext) throws Exception {
        Map<String, byte[]> isi = bacaZip(data);
        StringBuilder sb = new StringBuilder();
        if (ext.equals("epub")) {
            for (String nama : urutanEpub(isi)) {
                byte[] b = isi.get(nama);
                if (b != null) tambah(sb, teksDariXml(dekodeTeks(b).teks));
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
                tambah(sb, teksDariXml(new String(isi.get(nama),
                        StandardCharsets.UTF_8)));
            return wajib(sb, "isi slide tidak ditemukan");
        }
        if (ext.startsWith("od") || ext.startsWith("ot") || ext.equals("sxw")) {
            byte[] konten = isi.get("content.xml");
            if (konten == null) throw new Exception("content.xml tidak ada");
            return wajib(new StringBuilder(
                    teksDariXml(dekodeTeks(konten).teks)),
                    "isi dokumen tidak ditemukan");
        }
        // docx dan keluarga: dokumen utama + kepala/kaki/catatan kaki.
        String[] urutan = {"word/document.xml", "word/footnotes.xml",
                "word/endnotes.xml"};
        for (String nama : urutan) {
            byte[] b = isi.get(nama);
            if (b != null) tambah(sb, teksDariXml(
                    new String(b, StandardCharsets.UTF_8)));
        }
        for (String nama : namaBerawalan(isi, "word/header"))
            tambah(sb, teksDariXml(new String(isi.get(nama),
                    StandardCharsets.UTF_8)));
        for (String nama : namaBerawalan(isi, "word/footer"))
            tambah(sb, teksDariXml(new String(isi.get(nama),
                    StandardCharsets.UTF_8)));
        if (sb.length() == 0) {
            // Paket zip lain (fb2.zip dsb): ambil xml/html apa pun.
            for (String nama : namaBerawalan(isi, ""))
                if (nama.endsWith(".xml") || nama.endsWith(".html")
                        || nama.endsWith(".xhtml") || nama.endsWith(".fb2"))
                    tambah(sb, teksDariXml(dekodeTeks(isi.get(nama)).teks));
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
            hasil.add(teksDariXml(xml.substring(mulai, akhir)));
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
                if (nilai == null) nilai = teksDariXml(badan);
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
        return entitasXml(xml.substring(i + nama.length() + 2, akhir));
    }

    // ---- XML/HTML menjadi teks ----

    /**
     * Teks dari XML/HTML: isi elemen teks dipertahankan, batas
     * paragraf/baris/sel menjadi baris baru/tab. Elemen gaya/skrip
     * dibuang. Cukup untuk docx/pptx/odt/epub/fb2/abw.
     */
    public static String teksDariXml(String xml) {
        if (xml == null) return "";
        StringBuilder sb = new StringBuilder();
        int i = 0, n = xml.length();
        String lewati = null; // nama elemen yang sedang dibuang isinya
        while (i < n) {
            char c = xml.charAt(i);
            if (c == '<') {
                if (xml.startsWith("<!--", i)) {
                    int akhir = xml.indexOf("-->", i);
                    i = akhir < 0 ? n : akhir + 3;
                    continue;
                }
                if (xml.startsWith("<![CDATA[", i)) {
                    int akhir = xml.indexOf("]]>", i);
                    if (lewati == null)
                        sb.append(xml, i + 9, akhir < 0 ? n : akhir);
                    i = akhir < 0 ? n : akhir + 3;
                    continue;
                }
                int akhir = xml.indexOf('>', i);
                if (akhir < 0) break;
                String tag = xml.substring(i + 1, akhir).trim();
                boolean tutup = tag.startsWith("/");
                String nama = tag.replaceFirst("^/", "")
                        .split("[\\s/]")[0].toLowerCase(Locale.US);
                String lokal = nama.contains(":")
                        ? nama.substring(nama.indexOf(':') + 1) : nama;
                if (lewati != null) {
                    if (tutup && lokal.equals(lewati)) lewati = null;
                } else if (!tutup && (lokal.equals("style")
                        || lokal.equals("script") || lokal.equals("head")
                        || lokal.equals("properties")
                        || lokal.equals("font-face-decls")
                        || lokal.equals("styles")
                        || lokal.equals("automatic-styles")
                        || lokal.equals("meta") || lokal.equals("binary"))) {
                    if (!tag.endsWith("/")) lewati = lokal;
                } else if (tutup && (lokal.equals("p") || lokal.equals("h")
                        || lokal.matches("h[1-6]")
                        || lokal.equals("div") || lokal.equals("li")
                        || lokal.equals("tr") || lokal.equals("row")
                        || lokal.equals("title") || lokal.equals("subtitle")
                        || lokal.equals("section") || lokal.equals("si"))) {
                    sb.append('\n');
                } else if (tutup && (lokal.equals("tc") || lokal.equals("td")
                        || lokal.equals("th") || lokal.equals("cell"))) {
                    sb.append('\t');
                } else if (!tutup && (lokal.equals("br")
                        || lokal.equals("line-break"))) {
                    sb.append('\n');
                } else if (!tutup && (lokal.equals("tab")
                        || lokal.equals("s"))) {
                    sb.append(lokal.equals("tab") ? '\t' : ' ');
                }
                i = akhir + 1;
            } else {
                int berikut = xml.indexOf('<', i);
                if (berikut < 0) berikut = n;
                if (lewati == null)
                    sb.append(entitasXml(xml.substring(i, berikut)));
                i = berikut;
            }
        }
        // Rapikan: spasi di ujung baris dan baris kosong beruntun.
        String[] baris = sb.toString().replace('\u00A0', ' ').split("\n");
        StringBuilder hasil = new StringBuilder();
        int kosong = 0;
        for (String b : baris) {
            String t = b.replaceAll("[ \\t]+$", "").replaceAll("^[ \\t]+", "");
            if (t.isEmpty()) {
                if (++kosong <= 1 && hasil.length() > 0) hasil.append('\n');
            } else {
                kosong = 0;
                if (hasil.length() > 0
                        && hasil.charAt(hasil.length() - 1) != '\n')
                    hasil.append('\n');
                hasil.append(t);
            }
        }
        return hasil.toString().trim();
    }

    static String entitasXml(String s) {
        if (s == null || s.indexOf('&') < 0) return s == null ? "" : s;
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '&') {
                int titik = s.indexOf(';', i);
                if (titik > i && titik - i <= 10) {
                    String nama = s.substring(i + 1, titik);
                    String ganti = null;
                    switch (nama) {
                        case "amp": ganti = "&"; break;
                        case "lt": ganti = "<"; break;
                        case "gt": ganti = ">"; break;
                        case "quot": ganti = "\""; break;
                        case "apos": ganti = "'"; break;
                        case "nbsp": ganti = " "; break;
                        default:
                            try {
                                if (nama.startsWith("#x") || nama.startsWith("#X"))
                                    ganti = String.valueOf((char) Integer.parseInt(
                                            nama.substring(2), 16));
                                else if (nama.startsWith("#"))
                                    ganti = String.valueOf((char) Integer.parseInt(
                                            nama.substring(1)));
                            } catch (Exception ignored) {}
                    }
                    if (ganti != null) {
                        sb.append(ganti);
                        i = titik + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    // ---- RTF ----

    static String teksRtf(String rtf) {
        StringBuilder sb = new StringBuilder();
        int kedalamanLewati = -1;
        int kedalaman = 0;
        int i = 0, n = rtf.length();
        java.util.Set<String> tujuanLewati = new java.util.HashSet<>(
                java.util.Arrays.asList("fonttbl", "colortbl", "stylesheet",
                        "info", "pict", "object", "header", "footer",
                        "footnote", "annotation", "themedata", "colorschememapping",
                        "latentstyles", "datastore", "generator"));
        while (i < n) {
            char c = rtf.charAt(i);
            if (c == '{') { kedalaman++; i++; continue; }
            if (c == '}') {
                if (kedalamanLewati == kedalaman) kedalamanLewati = -1;
                kedalaman--; i++; continue;
            }
            if (c == '\\') {
                if (i + 1 >= n) break;
                char d = rtf.charAt(i + 1);
                if (d == '\'' && i + 3 < n) {
                    if (kedalamanLewati < 0) {
                        try {
                            int v = Integer.parseInt(
                                    rtf.substring(i + 2, i + 4), 16);
                            sb.append(new String(new byte[]{(byte) v},
                                    charsetAman("windows-1252")));
                        } catch (Exception ignored) {}
                    }
                    i += 4;
                    continue;
                }
                if (!Character.isLetter(d)) {
                    if (kedalamanLewati < 0
                            && (d == '\\' || d == '{' || d == '}'))
                        sb.append(d);
                    i += 2;
                    continue;
                }
                int j = i + 1;
                while (j < n && Character.isLetter(rtf.charAt(j))) j++;
                String kata = rtf.substring(i + 1, j);
                int k = j;
                if (k < n && (rtf.charAt(k) == '-')) k++;
                while (k < n && Character.isDigit(rtf.charAt(k))) k++;
                String angka = rtf.substring(j, k);
                if (k < n && rtf.charAt(k) == ' ') k++;
                if (tujuanLewati.contains(kata) && kedalamanLewati < 0)
                    kedalamanLewati = kedalaman;
                if (kedalamanLewati < 0) {
                    switch (kata) {
                        case "par": case "line": case "sect":
                            sb.append('\n'); break;
                        case "tab": sb.append('\t'); break;
                        case "u":
                            try {
                                int v = Integer.parseInt(angka);
                                if (v < 0) v += 65536;
                                sb.append((char) v);
                            } catch (Exception ignored) {}
                            // Lewati pengganti '?' sesudah kode uN.
                            if (k < n && rtf.charAt(k) == '?') k++;
                            break;
                        default: break;
                    }
                }
                i = k;
                continue;
            }
            if (kedalamanLewati < 0 && c != '\r' && c != '\n') sb.append(c);
            i++;
        }
        return sb.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    // ---- Dokumen biner lama (OLE doc/xls/ppt) ----

    /**
     * Ekstrak dasar: rentetan UTF-16LE dan ASCII yang tampak seperti
     * kalimat. Bukan pembaca OLE penuh; cukup supaya isi doc/xls/ppt
     * lama terbaca tanpa aplikasi lain, bukan untuk sunting balik.
     */
    static String teksDokumenBinerLama(byte[] data) throws Exception {
        // Dua paritas UTF-16LE dicoba; yang skor Latinnya lebih baik
        // menang (aliran Word bisa mulai di offset ganjil).
        List<String> terbaik = null;
        int skorTerbaik = -1;
        for (int paritas = 0; paritas < 2; paritas++) {
            List<String> potongan = new ArrayList<>();
            StringBuilder kini = new StringBuilder();
            for (int i = paritas; i + 1 < data.length; i += 2) {
                int lo = data[i] & 0xFF, hi = data[i + 1] & 0xFF;
                char c = (char) (lo | (hi << 8));
                if (c == '\r' || c == '\n' || c == '\t'
                        || (c >= 0x20 && c < 0x250)) {
                    kini.append(c == '\r' ? '\n' : c);
                } else {
                    simpanPotongan(potongan, kini);
                }
            }
            simpanPotongan(potongan, kini);
            int skor = 0;
            for (String p : potongan) skor += p.length();
            if (skor > skorTerbaik) { skorTerbaik = skor; terbaik = potongan; }
        }
        List<String> potongan = terbaik == null
                ? new ArrayList<>() : terbaik;
        if (potongan.size() < 3) {
            StringBuilder kini = new StringBuilder();
            for (byte b : data) {
                int v = b & 0xFF;
                if (v == '\r' || v == '\n' || v == '\t'
                        || (v >= 0x20 && v < 0x7F)) kini.append((char) v);
                else simpanPotongan(potongan, kini);
            }
            simpanPotongan(potongan, kini);
        }
        StringBuilder sb = new StringBuilder();
        String sebelumnya = "";
        for (String p : potongan) {
            if (p.equals(sebelumnya)) continue;
            sebelumnya = p;
            if (sb.length() > 0) sb.append('\n');
            sb.append(p);
        }
        String hasil = sb.toString().trim();
        if (hasil.length() < 4)
            throw new Exception("teks dokumen biner lama tidak ditemukan");
        return hasil;
    }

    private static void simpanPotongan(List<String> daftar, StringBuilder kini) {
        String s = kini.toString().trim();
        kini.setLength(0);
        if (s.length() < 4) return;
        int huruf = 0;
        for (int i = 0; i < s.length(); i++)
            if (Character.isLetter(s.charAt(i))) huruf++;
        // Buang sampah biner yang kebetulan lolos saringan rentang.
        if (huruf < s.length() * 0.5) return;
        if (s.matches("(?i).*(microsoft|worddocument|summaryinformation"
                + "|document summary|compobj|ole10native|root entry).*")
                && s.length() < 60) return;
        daftar.add(s.replaceAll("[ \\t]{2,}", " "));
    }

    // ---- MOBI (PalmDOC) ----

    static String teksMobi(byte[] data) throws Exception {
        if (data.length < 78) throw new Exception("berkas mobi terlalu kecil");
        int jumlahRekaman = u16be(data, 76);
        if (jumlahRekaman < 2 || 78 + jumlahRekaman * 8 > data.length)
            throw new Exception("kepala mobi tidak terbaca");
        int[] offset = new int[jumlahRekaman + 1];
        for (int i = 0; i < jumlahRekaman; i++)
            offset[i] = (int) u32be(data, 78 + i * 8);
        offset[jumlahRekaman] = data.length;
        int rekaman0 = offset[0];
        if (rekaman0 + 16 > data.length)
            throw new Exception("rekaman mobi tidak terbaca");
        int kompresi = u16be(data, rekaman0);
        long panjangTeks = u32be(data, rekaman0 + 4);
        int jumlahRekamanTeks = u16be(data, rekaman0 + 8);
        ByteArrayOutputStream teks = new ByteArrayOutputStream();
        for (int i = 1; i <= jumlahRekamanTeks && i < jumlahRekaman; i++) {
            int mulai = offset[i];
            int akhir = Math.min(offset[i + 1], data.length);
            if (mulai < 0 || akhir <= mulai) continue;
            byte[] rekaman = java.util.Arrays.copyOfRange(data, mulai, akhir);
            if (kompresi == 2) teks.write(dekompresiPalmDoc(rekaman));
            else if (kompresi == 1) teks.write(rekaman);
            else throw new Exception("kompresi mobi jenis " + kompresi
                    + " (HUFF/CDIC) belum didukung mesin sendiri");
            if (teks.size() >= panjangTeks && panjangTeks > 0) break;
        }
        byte[] mentah = teks.toByteArray();
        if (panjangTeks > 0 && mentah.length > panjangTeks)
            mentah = java.util.Arrays.copyOf(mentah, (int) panjangTeks);
        String html = dekodeTeks(mentah).teks;
        String hasil = teksDariXml(html);
        if (hasil.isEmpty()) throw new Exception("isi mobi tidak ditemukan");
        return hasil;
    }

    private static byte[] dekompresiPalmDoc(byte[] data) {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int i = 0;
        while (i < data.length) {
            int b = data[i++] & 0xFF;
            if (b == 0) {
                keluar.write(0);
            } else if (b >= 1 && b <= 8) {
                for (int k = 0; k < b && i < data.length; k++)
                    keluar.write(data[i++]);
            } else if (b <= 0x7F) {
                keluar.write(b);
            } else if (b <= 0xBF) {
                if (i >= data.length) break;
                int b2 = data[i++] & 0xFF;
                int jarak = ((b << 8) | b2) >> 3 & 0x7FF;
                int panjang = (b2 & 7) + 3;
                byte[] sejauhIni = keluar.toByteArray();
                for (int k = 0; k < panjang; k++) {
                    int idx = sejauhIni.length - jarak + k;
                    keluar.write(idx >= 0 && idx < sejauhIni.length
                            ? sejauhIni[idx] : ' ');
                    sejauhIni = keluar.toByteArray();
                }
            } else {
                keluar.write(' ');
                keluar.write(b ^ 0x80);
            }
        }
        return keluar.toByteArray();
    }

    private static int u16be(byte[] d, int o) {
        return ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }

    private static long u32be(byte[] d, int o) {
        return ((long) (d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16)
                | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }
}
