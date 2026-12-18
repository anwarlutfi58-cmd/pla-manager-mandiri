package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pecahan MesinTeksDokumen: XML/HTML menjadi teks, RTF, dokumen
 * biner lama (OLE), dan MOBI PalmDOC lama. Dipindah apa adanya dari
 * MesinTeksDokumen supaya berkas pendek; perilaku tidak berubah.
 */
final class MesinTeksDokumenXml {
    private MesinTeksDokumenXml() {}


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
                                    MesinTeksDokumen.charsetAman("windows-1252")));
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
        String html = MesinTeksDokumen.dekodeTeks(mentah).teks;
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
