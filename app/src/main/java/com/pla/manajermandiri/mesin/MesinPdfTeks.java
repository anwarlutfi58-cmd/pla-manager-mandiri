package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Ekstraksi teks PDF per halaman: urutan halaman, huruf/CMap, token aliran isi.
 * Ubah ekstraksi teks hanya di berkas ini. */
public final class MesinPdfTeks extends MesinPdfDasar {
    private MesinPdfTeks() {}
    /** Teks seluruh dokumen; PDF berkatasandi kosong dicoba dibuka. */
    public static String ekstrakTeksPdf(byte[] pdf) {
        try {
            return ekstrakTeksPdf(pdf, "");
        } catch (Exception e) {
            return "";
        }
    }

    /** Teks seluruh dokumen dengan kata sandi (boleh kosong). */
    public static String ekstrakTeksPdf(byte[] pdf, String kataSandi) throws IOException {
        List<String> perHalaman = ekstrakTeksPdfPerHalaman(pdf, kataSandi);
        StringBuilder sb = new StringBuilder();
        for (String halaman : perHalaman) {
            if (halaman.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(halaman);
        }
        return sb.toString().trim();
    }

    /** Teks tiap halaman, urut pohon /Pages (halaman kosong = ""). */
    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf) {
        try {
            return ekstrakTeksPdfPerHalaman(pdf, "");
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf, String kataSandi)
            throws IOException {
        byte[] terbuka = MesinPdfDekripsi.dekripsiPdf(pdf, kataSandi == null ? "" : kataSandi);
        Map<Integer, Objek> objek = parseObjek(terbuka);
        kembangkanObjStm(objek);
        List<Objek> halaman = urutanHalaman(terbuka, objek);
        List<String> hasil = new ArrayList<>();
        for (Objek h : halaman) hasil.add(teksSatuHalaman(objek, h));
        return hasil;
    }

    /** Jumlah halaman dari struktur PDF hasil (0 bila tidak terbaca). */
    public static int jumlahHalamanPdf(byte[] pdf) {
        return jumlahHalamanPdf(pdf, "");
    }

    public static int jumlahHalamanPdf(byte[] pdf, String kataSandi) {
        try {
            byte[] terbuka = MesinPdfDekripsi.dekripsiPdf(pdf, kataSandi == null ? "" : kataSandi);
            Map<Integer, Objek> objek = parseObjek(terbuka);
            kembangkanObjStm(objek);
            return urutanHalaman(terbuka, objek).size();
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------- urutan halaman & teks ----------

    static List<Objek> urutanHalaman(byte[] pdf, Map<Integer, Objek> objek) {
        List<Objek> hasil = new ArrayList<>();
        String trailer = kamusTrailer(pdf, objek);
        int[] rootRef = refDariKamus(trailer, "Root");
        Objek root = rootRef == null ? null : objek.get(rootRef[0]);
        if (root == null)
            for (Objek o : objek.values())
                if ("Catalog".equals(namaDariKamus(o.kamus, "Type"))) { root = o; break; }
        if (root != null) {
            int[] pagesRef = refDariKamus(root.kamus, "Pages");
            Objek pages = pagesRef == null ? null : objek.get(pagesRef[0]);
            if (pages != null)
                kumpulkanHalaman(objek, pages, null, hasil, new HashSet<>(), 0);
        }
        if (hasil.isEmpty()) {
            List<Objek> semua = new ArrayList<>(objek.values());
            semua.sort(Comparator.comparingInt(o -> o.nomor));
            for (Objek o : semua)
                if ("Page".equals(namaDariKamus(o.kamus, "Type"))) hasil.add(o);
        }
        return hasil;
    }

    static void kumpulkanHalaman(Map<Integer, Objek> objek, Objek simpul,
                                         String sumberDiturunkan, List<Objek> hasil,
                                         Set<Integer> dikunjungi, int dalam) {
        if (simpul == null || dalam > 40 || !dikunjungi.add(simpul.nomor)) return;
        String sumber = sumberDariKamus(objek, simpul.kamus);
        if (sumber == null) sumber = sumberDiturunkan;
        if ("Page".equals(namaDariKamus(simpul.kamus, "Type"))) {
            // Simpan sumber warisan di kamus salinan agar teks bisa memakai.
            if (sumber != null && sumberDariKamus(objek, simpul.kamus) == null) {
                Objek salinan = new Objek();
                salinan.nomor = simpul.nomor;
                salinan.generasi = simpul.generasi;
                salinan.kamus = simpul.kamus + " /Resources " + sumber;
                salinan.aliran = simpul.aliran;
                salinan.adaAliran = simpul.adaAliran;
                hasil.add(salinan);
            } else {
                hasil.add(simpul);
            }
            return;
        }
        int idxKids = simpul.kamus.indexOf("/Kids");
        if (idxKids < 0) {
            if (simpul.adaAliran || simpul.kamus.contains("/Contents")) hasil.add(simpul);
            return;
        }
        int buka = simpul.kamus.indexOf('[', idxKids);
        int tutup = buka < 0 ? -1 : simpul.kamus.indexOf(']', buka);
        if (buka < 0 || tutup < 0) return;
        Matcher m = Pattern.compile("(\\d+)\\s+(\\d+)\\s+R")
                .matcher(simpul.kamus.substring(buka, tutup));
        while (m.find()) {
            try {
                Objek anak = objek.get(Integer.parseInt(m.group(1)));
                kumpulkanHalaman(objek, anak, sumber, hasil, dikunjungi, dalam + 1);
            } catch (Exception ignored) {}
        }
    }

    /** Teks kamus /Resources (langsung atau lewat rujukan), atau null. */
    static String sumberDariKamus(Map<Integer, Objek> objek, String kamus) {
        int[] ref = refDariKamus(kamus, "Resources");
        if (ref != null) {
            Objek o = objek.get(ref[0]);
            return o == null ? null : o.kamus;
        }
        int idx = kamus.indexOf("/Resources");
        if (idx < 0) return null;
        int buka = kamus.indexOf("<<", idx);
        return buka < 0 ? null : potongKamus(kamus, buka);
    }

    static final class Huruf {
        Map<Integer, String> keUnicode; // ToUnicode, boleh null
        Map<Integer, String> beda;      // Differences, boleh null
        boolean duaByte;
    }

    static Map<String, Huruf> petaHuruf(Map<Integer, Objek> objek, Objek halaman) {
        Map<String, Huruf> hasil = new HashMap<>();
        String sumber = sumberDariKamus(objek, halaman.kamus);
        if (sumber == null) return hasil;
        String kamusHuruf = null;
        int[] refHuruf = refDariKamus(sumber, "Font");
        if (refHuruf != null) {
            Objek o = objek.get(refHuruf[0]);
            if (o != null) kamusHuruf = o.kamus;
        } else {
            int idx = sumber.indexOf("/Font");
            if (idx >= 0) {
                int buka = sumber.indexOf("<<", idx);
                if (buka >= 0) kamusHuruf = potongKamus(sumber, buka);
            }
        }
        if (kamusHuruf == null) return hasil;
        Matcher m = Pattern.compile("/([A-Za-z0-9_.\\-]+)\\s+(\\d+)\\s+(\\d+)\\s+R")
                .matcher(kamusHuruf);
        while (m.find()) {
            Objek font = objek.get(Integer.parseInt(m.group(2)));
            if (font != null) hasil.put(m.group(1), bacaHuruf(objek, font));
        }
        Matcher langsung = Pattern.compile("/([A-Za-z0-9_.\\-]+)\\s*<<").matcher(kamusHuruf);
        while (langsung.find()) {
            if (hasil.containsKey(langsung.group(1))) continue;
            Objek font = new Objek();
            font.kamus = potongKamus(kamusHuruf, langsung.end() - 2);
            hasil.put(langsung.group(1), bacaHuruf(objek, font));
        }
        return hasil;
    }

    static Huruf bacaHuruf(Map<Integer, Objek> objek, Objek font) {
        Huruf h = new Huruf();
        String sub = namaDariKamus(font.kamus, "Subtype");
        h.duaByte = sub.equals("Type0") || sub.equals("CIDFontType0")
                || sub.equals("CIDFontType2");
        int[] refUnicode = refDariKamus(font.kamus, "ToUnicode");
        if (refUnicode != null) {
            Objek cmap = objek.get(refUnicode[0]);
            if (cmap != null && cmap.adaAliran) {
                try {
                    h.keUnicode = parseCMap(new String(dekodeAliran(cmap),
                            StandardCharsets.ISO_8859_1));
                } catch (Exception ignored) {}
            }
        }
        h.beda = parseDifferences(font.kamus);
        return h;
    }

    static Map<Integer, String> parseCMap(String cmap) {
        Map<Integer, String> hasil = new HashMap<>();
        Matcher bfchar = Pattern.compile(
                "beginbfchar(.*?)endbfchar", Pattern.DOTALL).matcher(cmap);
        while (bfchar.find()) {
            Matcher pasangan = Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
                    .matcher(bfchar.group(1));
            while (pasangan.find())
                hasil.put(Integer.parseInt(pasangan.group(1), 16),
                        utf16DariHex(pasangan.group(2)));
        }
        Matcher bfrange = Pattern.compile(
                "beginbfrange(.*?)endbfrange", Pattern.DOTALL).matcher(cmap);
        while (bfrange.find()) {
            String isi = bfrange.group(1);
            Matcher daftar = Pattern.compile(
                    "<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^\\]]*)\\]")
                    .matcher(isi);
            while (daftar.find()) {
                int awal = Integer.parseInt(daftar.group(1), 16);
                Matcher nilai = Pattern.compile("<([0-9A-Fa-f]+)>").matcher(daftar.group(3));
                int kode = awal;
                while (nilai.find()) hasil.put(kode++, utf16DariHex(nilai.group(1)));
            }
            Matcher rentang = Pattern.compile(
                    "<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
                    .matcher(isi);
            while (rentang.find()) {
                int awal = Integer.parseInt(rentang.group(1), 16);
                int akhir = Integer.parseInt(rentang.group(2), 16);
                String dasar = utf16DariHex(rentang.group(3));
                if (dasar.length() == 1 && akhir - awal < 65536)
                    for (int kode = awal; kode <= akhir; kode++)
                        hasil.put(kode, String.valueOf((char) (dasar.charAt(0) + kode - awal)));
            }
        }
        return hasil;
    }

    static String utf16DariHex(String hex) {
        byte[] b = hexKeByte(hex);
        if (b.length % 2 == 1) return new String(b, StandardCharsets.ISO_8859_1);
        return new String(b, StandardCharsets.UTF_16BE);
    }

    static Map<Integer, String> parseDifferences(String kamusFont) {
        int idx = kamusFont.indexOf("/Differences");
        if (idx < 0) return null;
        int buka = kamusFont.indexOf('[', idx);
        int tutup = buka < 0 ? -1 : kamusFont.indexOf(']', buka);
        if (buka < 0 || tutup < 0) return null;
        Map<Integer, String> hasil = new HashMap<>();
        String[] token = kamusFont.substring(buka + 1, tutup).trim().split("\\s+");
        int kode = 0;
        for (String t : token) {
            if (t.startsWith("/")) {
                hasil.put(kode++, namaGlifKeTeks(t.substring(1)));
            } else {
                try { kode = Integer.parseInt(t); } catch (Exception ignored) {}
            }
        }
        return hasil.isEmpty() ? null : hasil;
    }

    static String namaGlifKeTeks(String nama) {
        if (nama.length() == 1) return nama;
        String dasar = nama;
        int titik = dasar.indexOf('.');
        if (titik > 0) dasar = dasar.substring(0, titik);
        switch (dasar) {
            case "space": return " ";
            case "exclam": return "!";
            case "quotedbl": return "\"";
            case "numbersign": return "#";
            case "dollar": return "$";
            case "percent": return "%";
            case "ampersand": return "&";
            case "quotesingle": case "quoteright": return "\u2019";
            case "quoteleft": return "\u2018";
            case "parenleft": return "(";
            case "parenright": return ")";
            case "asterisk": return "*";
            case "plus": return "+";
            case "comma": return ",";
            case "hyphen": case "minus": return "-";
            case "period": return ".";
            case "slash": return "/";
            case "colon": return ":";
            case "semicolon": return ";";
            case "less": return "<";
            case "equal": return "=";
            case "greater": return ">";
            case "question": return "?";
            case "at": return "@";
            case "bracketleft": return "[";
            case "backslash": return "\\";
            case "bracketright": return "]";
            case "asciicircum": return "^";
            case "underscore": return "_";
            case "grave": return "`";
            case "braceleft": return "{";
            case "bar": return "|";
            case "braceright": return "}";
            case "asciitilde": return "~";
            case "Euro": return "\u20AC";
            case "bullet": return "\u2022";
            case "endash": return "\u2013";
            case "emdash": return "\u2014";
            case "quotedblleft": return "\u201C";
            case "quotedblright": return "\u201D";
            case "ellipsis": return "\u2026";
            case "trademark": return "\u2122";
            case "copyright": return "\u00A9";
            case "registered": return "\u00AE";
            case "degree": return "\u00B0";
            case "plusminus": return "\u00B1";
            case "multiply": return "\u00D7";
            case "divide": return "\u00F7";
            case "fi": return "fi";
            case "fl": return "fl";
            case "ff": return "ff";
            case "ffi": return "ffi";
            case "ffl": return "ffl";
            case "zero": return "0";
            case "one": return "1";
            case "two": return "2";
            case "three": return "3";
            case "four": return "4";
            case "five": return "5";
            case "six": return "6";
            case "seven": return "7";
            case "eight": return "8";
            case "nine": return "9";
            default: break;
        }
        // Huruf beraksen: eacute, Ntilde, ccedilla, ...
        String[][] aksen = {
                {"acute", "\u0301"}, {"grave", "\u0300"}, {"dieresis", "\u0308"},
                {"circumflex", "\u0302"}, {"tilde", "\u0303"}, {"cedilla", "\u0327"},
                {"ring", "\u030A"}, {"ogonek", "\u0328"}, {"caron", "\u030C"},
                {"breve", "\u0306"}, {"macron", "\u0304"}, {"dotaccent", "\u0307"},
                {"hungarumlaut", "\u030B"}};
        for (String[] a : aksen) {
            if (dasar.endsWith(a[0]) && dasar.length() > a[0].length()) {
                String huruf = dasar.substring(0, dasar.length() - a[0].length());
                if (huruf.length() == 1)
                    return java.text.Normalizer.normalize(huruf + a[1],
                            java.text.Normalizer.Form.NFC);
            }
        }
        if (dasar.startsWith("uni") && dasar.length() == 7) {
            try {
                return String.valueOf((char) Integer.parseInt(dasar.substring(3), 16));
            } catch (Exception ignored) {}
        }
        return "";
    }

    static final char[] WINANSI_80_9F = {
            '\u20AC', '\uFFFD', '\u201A', '\u0192', '\u201E', '\u2026', '\u2020',
            '\u2021', '\u02C6', '\u2030', '\u0160', '\u2039', '\u0152', '\uFFFD',
            '\u017D', '\uFFFD', '\uFFFD', '\u2018', '\u2019', '\u201C', '\u201D',
            '\u2022', '\u2013', '\u2014', '\u02DC', '\u2122', '\u0161', '\u203A',
            '\u0153', '\uFFFD', '\u017E', '\u0178'};

    static String dekodeTeksHuruf(byte[] data, Huruf huruf) {
        StringBuilder sb = new StringBuilder();
        if (huruf != null && huruf.keUnicode != null && !huruf.keUnicode.isEmpty()) {
            int i = 0;
            while (i < data.length) {
                String cocok = null;
                int ambil = 0;
                if (i + 1 < data.length) {
                    int kode2 = ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF);
                    cocok = huruf.keUnicode.get(kode2);
                    if (cocok != null) ambil = 2;
                }
                if (cocok == null) {
                    cocok = huruf.keUnicode.get(data[i] & 0xFF);
                    if (cocok != null) ambil = 1;
                }
                if (cocok == null) {
                    ambil = huruf.duaByte && i + 1 < data.length ? 2 : 1;
                    int kode = ambil == 2
                            ? ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF)
                            : data[i] & 0xFF;
                    if (kode >= 32 && kode < 0xD800) sb.append((char) kode);
                } else {
                    sb.append(cocok);
                }
                i += ambil;
            }
            return sb.toString();
        }
        if (huruf != null && huruf.duaByte) {
            for (int i = 0; i + 1 < data.length; i += 2) {
                int kode = ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF);
                if (kode >= 32 && kode < 0xD800) sb.append((char) kode);
            }
            return sb.toString();
        }
        for (byte b : data) {
            int kode = b & 0xFF;
            if (huruf != null && huruf.beda != null && huruf.beda.containsKey(kode)) {
                sb.append(huruf.beda.get(kode));
            } else if (kode >= 0x80 && kode <= 0x9F) {
                char c = WINANSI_80_9F[kode - 0x80];
                if (c != '\uFFFD') sb.append(c);
            } else if (kode >= 32 || kode == '\t') {
                sb.append((char) kode);
            }
        }
        return sb.toString();
    }

    static String teksSatuHalaman(Map<Integer, Objek> objek, Objek halaman) {
        try {
            Map<String, Huruf> huruf = petaHuruf(objek, halaman);
            List<Objek> isi = new ArrayList<>();
            int[] refIsi = refDariKamus(halaman.kamus, "Contents");
            if (refIsi != null) {
                Objek o = objek.get(refIsi[0]);
                if (o != null) isi.add(o);
            } else {
                int idx = halaman.kamus.indexOf("/Contents");
                if (idx >= 0) {
                    int buka = halaman.kamus.indexOf('[', idx);
                    int tutup = buka < 0 ? -1 : halaman.kamus.indexOf(']', buka);
                    if (buka >= 0 && tutup > buka) {
                        Matcher m = Pattern.compile("(\\d+)\\s+(\\d+)\\s+R")
                                .matcher(halaman.kamus.substring(buka, tutup));
                        while (m.find()) {
                            Objek o = objek.get(Integer.parseInt(m.group(1)));
                            if (o != null) isi.add(o);
                        }
                    }
                }
            }
            StringBuilder hasil = new StringBuilder();
            for (Objek o : isi) {
                if (!o.adaAliran) continue;
                byte[] data;
                try {
                    data = dekodeAliran(o);
                } catch (Exception e) {
                    continue;
                }
                parseAliranIsi(data, huruf, hasil);
            }
            return rapikanTeks(hasil.toString());
        } catch (Exception e) {
            return "";
        }
    }

    static String rapikanTeks(String teks) {
        String[] baris = teks.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        int kosongBeruntun = 0;
        for (String b : baris) {
            String bersih = b.replaceAll("[ \\t]+$", "");
            if (bersih.trim().isEmpty()) {
                kosongBeruntun++;
                if (kosongBeruntun <= 1 && sb.length() > 0) sb.append('\n');
            } else {
                kosongBeruntun = 0;
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n')
                    sb.append('\n');
                sb.append(bersih);
                sb.append('\n');
            }
        }
        return sb.toString().trim();
    }

    /** Token aliran isi: byte[] string, String nama/operator, Double, List. */
    static void parseAliranIsi(byte[] data, Map<String, Huruf> petaHuruf,
                                       StringBuilder hasil) {
        String s = new String(data, StandardCharsets.ISO_8859_1);
        List<Object> tumpukan = new ArrayList<>();
        Huruf hurufKini = null;
        double yTerakhir = Double.NaN;
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c == '%') {
                while (i < s.length() && s.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '(') {
                int[] akhir = new int[1];
                tumpukan.add(bacaStringLiteral(s, i, akhir));
                i = akhir[0];
                continue;
            }
            if (c == '<' && i + 1 < s.length() && s.charAt(i + 1) == '<') {
                i = akhirKamus(s, i);
                tumpukan.add("<<kamus>>");
                continue;
            }
            if (c == '<') {
                int tutup = s.indexOf('>', i);
                if (tutup < 0) break;
                tumpukan.add(hexKeByte(s.substring(i + 1, tutup)));
                i = tutup + 1;
                continue;
            }
            if (c == '[') {
                int[] akhir = new int[1];
                tumpukan.add(bacaArray(s, i, akhir));
                i = akhir[0];
                continue;
            }
            if (c == '/') {
                int j = i + 1;
                while (j < s.length() && !Character.isWhitespace(s.charAt(j))
                        && "/<>[](){}".indexOf(s.charAt(j)) < 0) j++;
                tumpukan.add("/" + s.substring(i + 1, j));
                i = j;
                continue;
            }
            int j = i;
            while (j < s.length() && !Character.isWhitespace(s.charAt(j))
                    && "/<>[](){}".indexOf(s.charAt(j)) < 0) j++;
            if (j == i) { i++; continue; }
            String token = s.substring(i, j);
            i = j;
            Double angka = cobaAngka(token);
            if (angka != null) {
                tumpukan.add(angka);
                continue;
            }
            // Operator.
            switch (token) {
                case "Tf":
                    for (Object o : tumpukan)
                        if (o instanceof String && ((String) o).startsWith("/"))
                            hurufKini = petaHuruf.get(((String) o).substring(1));
                    break;
                case "Tj":
                case "'":
                case "\"": {
                    if (!token.equals("Tj")) tambahBarisBaru(hasil);
                    byte[] teks = stringTerakhir(tumpukan);
                    if (teks != null) hasil.append(dekodeTeksHuruf(teks, hurufKini));
                    break;
                }
                case "TJ": {
                    for (Object o : tumpukan) {
                        if (o instanceof List) {
                            for (Object bagian : (List<?>) o) {
                                if (bagian instanceof byte[]) {
                                    hasil.append(dekodeTeksHuruf((byte[]) bagian, hurufKini));
                                } else if (bagian instanceof Double
                                        && (Double) bagian <= -120
                                        && hasil.length() > 0) {
                                    char akhir = hasil.charAt(hasil.length() - 1);
                                    if (akhir != ' ' && akhir != '\n') hasil.append(' ');
                                }
                            }
                        }
                    }
                    break;
                }
                case "Td":
                case "TD": {
                    List<Double> angkaDaftar = angkaDiTumpukan(tumpukan);
                    if (angkaDaftar.size() >= 2 && angkaDaftar.get(1) != 0)
                        tambahBarisBaru(hasil);
                    break;
                }
                case "T*":
                    tambahBarisBaru(hasil);
                    break;
                case "Tm": {
                    List<Double> angkaDaftar = angkaDiTumpukan(tumpukan);
                    if (angkaDaftar.size() >= 6) {
                        double y = angkaDaftar.get(5);
                        if (!Double.isNaN(yTerakhir) && Math.abs(y - yTerakhir) > 1)
                            tambahBarisBaru(hasil);
                        yTerakhir = y;
                    }
                    break;
                }
                case "BT":
                    yTerakhir = Double.NaN;
                    break;
                default:
                    break;
            }
            tumpukan.clear();
        }
    }

    static int akhirKamus(String s, int buka) {
        int dalam = 0;
        boolean dalamString = false;
        for (int i = buka; i + 1 < s.length(); i++) {
            char c = s.charAt(i), d = s.charAt(i + 1);
            if (dalamString) {
                if (c == '\\') i++;
                else if (c == ')') dalamString = false;
                continue;
            }
            if (c == '(') dalamString = true;
            else if (c == '<' && d == '<') { dalam++; i++; }
            else if (c == '>' && d == '>') {
                dalam--; i++;
                if (dalam == 0) return i + 1;
            }
        }
        return s.length();
    }

    static List<Object> bacaArray(String s, int mulai, int[] akhir) {
        List<Object> hasil = new ArrayList<>();
        int i = mulai + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c == ']') { i++; break; }
            if (c == '(') {
                int[] a = new int[1];
                hasil.add(bacaStringLiteral(s, i, a));
                i = a[0];
                continue;
            }
            if (c == '<' && !(i + 1 < s.length() && s.charAt(i + 1) == '<')) {
                int tutup = s.indexOf('>', i);
                if (tutup < 0) break;
                hasil.add(hexKeByte(s.substring(i + 1, tutup)));
                i = tutup + 1;
                continue;
            }
            int j = i;
            while (j < s.length() && !Character.isWhitespace(s.charAt(j))
                    && s.charAt(j) != ']' && s.charAt(j) != '[') j++;
            if (j == i) { i++; continue; }
            Double angka = cobaAngka(s.substring(i, j));
            if (angka != null) hasil.add(angka);
            i = j;
        }
        akhir[0] = i;
        return hasil;
    }

    static Double cobaAngka(String token) {
        if (token.isEmpty()) return null;
        char awal = token.charAt(0);
        if (!(Character.isDigit(awal) || awal == '-' || awal == '+' || awal == '.'))
            return null;
        try { return Double.parseDouble(token); } catch (Exception e) { return null; }
    }

    static byte[] stringTerakhir(List<Object> tumpukan) {
        for (int i = tumpukan.size() - 1; i >= 0; i--)
            if (tumpukan.get(i) instanceof byte[]) return (byte[]) tumpukan.get(i);
        return null;
    }

    static List<Double> angkaDiTumpukan(List<Object> tumpukan) {
        List<Double> hasil = new ArrayList<>();
        for (Object o : tumpukan) if (o instanceof Double) hasil.add((Double) o);
        return hasil;
    }

    static void tambahBarisBaru(StringBuilder hasil) {
        if (hasil.length() == 0) return;
        if (hasil.charAt(hasil.length() - 1) != '\n') hasil.append('\n');
    }
}
