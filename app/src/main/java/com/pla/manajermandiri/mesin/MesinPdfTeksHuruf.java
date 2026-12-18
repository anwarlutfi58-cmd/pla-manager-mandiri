package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Bagian MesinPdfTeks: peta huruf, CMap dan dekode teks huruf PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdfTeks, bukan kelas tersendiri. */
abstract class MesinPdfTeksHuruf extends MesinPdfTeksDasar {

    static Map<String, Huruf> petaHuruf(Map<Integer, Objek> objek, Objek halaman) {
        return petaHurufDariSumber(objek, sumberDariKamus(objek, halaman.kamus));
    }

    static Map<String, Huruf> petaHurufDariSumber(Map<Integer, Objek> objek,
                                                  String sumber) {
        Map<String, Huruf> hasil = new HashMap<>();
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
}
