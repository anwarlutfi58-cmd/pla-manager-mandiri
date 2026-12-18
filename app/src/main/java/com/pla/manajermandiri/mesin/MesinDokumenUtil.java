package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/**
 * Pembantu bersama pembaca dokumen: paket ZIP, pengurai XML ringan
 * (tag/atribut/entitas), dan keterangan gambar tertanam. Ditulis
 * sendiri; hanya memakai pustaka platform Java/Android.
 */
final class MesinDokumenUtil {
    private MesinDokumenUtil() {}

    /** Baca seluruh entri paket ZIP (batas jumlah dan ukuran aman). */
    static Map<String, byte[]> bacaZip(byte[] data) throws Exception {
        Map<String, byte[]> isi = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(data))) {
            ZipEntry entri;
            byte[] buf = new byte[16384];
            while ((entri = zip.getNextEntry()) != null) {
                if (entri.isDirectory()) continue;
                ByteArrayOutputStream keluar = new ByteArrayOutputStream();
                int n;
                while ((n = zip.read(buf)) > 0) {
                    keluar.write(buf, 0, n);
                    if (keluar.size() > 64 * 1024 * 1024)
                        throw new Exception("entri paket dokumen terlalu besar");
                }
                isi.put(entri.getName(), keluar.toByteArray());
                if (isi.size() > 4000) break;
            }
        }
        if (isi.isEmpty()) throw new Exception("paket dokumen kosong");
        return isi;
    }

    static boolean kepalaZip(byte[] d) {
        return d != null && d.length >= 4 && d[0] == 'P' && d[1] == 'K';
    }

    static boolean kepalaOle(byte[] d) {
        return d != null && d.length >= 8
                && (d[0] & 0xFF) == 0xD0 && (d[1] & 0xFF) == 0xCF
                && (d[2] & 0xFF) == 0x11 && (d[3] & 0xFF) == 0xE0;
    }

    static String utf8(byte[] b) {
        return b == null ? "" : new String(b, StandardCharsets.UTF_8);
    }

    /** Nama lokal tag XML tanpa awalan namespace. */
    static String lokal(String tag) {
        String t = tag.startsWith("/") ? tag.substring(1) : tag;
        int titik = t.indexOf(':');
        return titik >= 0 ? t.substring(titik + 1) : t;
    }

    /** Nilai atribut pada teks tag (tanpa kurung sudut), null bila tidak ada. */
    static String atribut(String tag, String nama) {
        for (String pola : new String[]{nama + "=\"", nama + "='"}) {
            int i = tag.indexOf(pola);
            // Pastikan bukan akhir nama atribut lain (mis. xlink:href vs href
            // memang boleh cocok; yang dihindari hanya huruf/angka/-/_).
            while (i > 0 && (Character.isLetterOrDigit(tag.charAt(i - 1))
                    || tag.charAt(i - 1) == '-' || tag.charAt(i - 1) == '_'))
                i = tag.indexOf(pola, i + 1);
            if (i >= 0) {
                char kutip = pola.charAt(pola.length() - 1);
                int mulai = i + pola.length();
                int akhir = tag.indexOf(kutip, mulai);
                if (akhir >= 0) return entitas(tag.substring(mulai, akhir));
            }
        }
        return null;
    }

    /** Atribut apa pun yang nama lokalnya sama (mis. r:id, w:val). */
    static String atributLokal(String tag, String namaLokal) {
        int i = 0;
        while (i < tag.length()) {
            int sama = tag.indexOf('=', i);
            if (sama < 0) return null;
            int mulai = sama;
            while (mulai > 0 && !Character.isWhitespace(tag.charAt(mulai - 1)))
                mulai--;
            String nama = tag.substring(mulai, sama).trim();
            if (lokal(nama).equals(namaLokal) && sama + 1 < tag.length()
                    && (tag.charAt(sama + 1) == '"' || tag.charAt(sama + 1) == '\'')) {
                char kutip = tag.charAt(sama + 1);
                int akhir = tag.indexOf(kutip, sama + 2);
                if (akhir >= 0) return entitas(tag.substring(sama + 2, akhir));
            }
            i = sama + 1;
        }
        return null;
    }

    /** Uraikan entitas XML/HTML umum dan numerik. */
    static String entitas(String s) {
        if (s == null || s.indexOf('&') < 0) return s == null ? "" : s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '&') { sb.append(c); continue; }
            int titik = s.indexOf(';', i);
            if (titik < 0 || titik - i > 12) { sb.append(c); continue; }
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
                        int kode = nama.startsWith("#x") || nama.startsWith("#X")
                                ? Integer.parseInt(nama.substring(2), 16)
                                : nama.startsWith("#")
                                ? Integer.parseInt(nama.substring(1)) : -1;
                        if (kode > 0 && kode < 0x110000)
                            ganti = new String(Character.toChars(kode));
                    } catch (Exception abaikan) { }
            }
            if (ganti == null) sb.append(c);
            else { sb.append(ganti); i = titik; }
        }
        return sb.toString();
    }

    /** Rapikan spasi berlebih per baris, buang baris kosong beruntun. */
    static String rapikan(String s) {
        StringBuilder sb = new StringBuilder();
        boolean kosong = true;
        for (String baris : s.replace("\r\n", "\n").replace('\r', '\n')
                .split("\n", -1)) {
            String b = baris.replaceAll("[ ]+", " ").trim();
            // Tab tabel dipertahankan; spasi di sekitar tab dibuang.
            b = baris.replaceAll(" *\\t *", "\t").replaceAll("[ ]+", " ")
                    .replaceAll("^\t+|\t+$", "").trim();
            if (b.isEmpty()) {
                if (!kosong) sb.append('\n');
                kosong = true;
            } else {
                if (sb.length() > 0 && !kosong) sb.append('\n');
                else if (sb.length() > 0 && kosong
                        && sb.charAt(sb.length() - 1) != '\n') sb.append('\n');
                sb.append(b);
                kosong = false;
            }
        }
        return sb.toString().trim();
    }

    static void tambahBagian(StringBuilder sb, String bagian) {
        if (bagian == null) return;
        String b = bagian.trim();
        if (b.isEmpty()) return;
        if (sb.length() > 0) sb.append("\n\n");
        sb.append(b);
    }

    /** Nama entri berawalan, urut nomor alami di akhir nama. */
    static List<String> namaBerawalan(Map<String, byte[]> isi,
                                      String awalan, String akhiran) {
        List<String> hasil = new ArrayList<>();
        for (String nama : isi.keySet())
            if (nama.startsWith(awalan)
                    && (akhiran == null || nama.endsWith(akhiran)))
                hasil.add(nama);
        hasil.sort((a, b) -> {
            int na = nomorAkhir(a), nb = nomorAkhir(b);
            return na != nb ? Integer.compare(na, nb) : a.compareTo(b);
        });
        return hasil;
    }

    static int nomorAkhir(String nama) {
        int akhir = nama.length();
        while (akhir > 0 && !Character.isDigit(nama.charAt(akhir - 1))) akhir--;
        int mulai = akhir;
        while (mulai > 0 && Character.isDigit(nama.charAt(mulai - 1))) mulai--;
        if (mulai == akhir) return 0;
        try { return Integer.parseInt(nama.substring(mulai, akhir)); }
        catch (Exception e) { return 0; }
    }

    /**
     * Keterangan gambar tertanam untuk dibaca TalkBack: nama, format,
     * ukuran piksel bila kepala gambar dikenal, ukuran berkas, dan
     * teks alternatif bila ada.
     */
    static String keteranganGambar(String nama, byte[] data, String alt) {
        StringBuilder sb = new StringBuilder("[Gambar: ");
        sb.append(nama == null || nama.isEmpty() ? "tanpa nama" : nama);
        int[] ukuran = ukuranGambar(data);
        String format = formatGambar(nama, data);
        if (format != null) sb.append(", ").append(format);
        if (ukuran != null)
            sb.append(", ").append(ukuran[0]).append('×').append(ukuran[1])
                    .append(" piksel");
        if (data != null) sb.append(", ").append(data.length).append(" byte");
        if (alt != null && !alt.trim().isEmpty())
            sb.append(", teks alternatif: ").append(alt.trim());
        return sb.append(']').toString();
    }

    static String formatGambar(String nama, byte[] d) {
        if (d != null && d.length >= 4) {
            if ((d[0] & 0xFF) == 0x89 && d[1] == 'P') return "PNG";
            if ((d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8) return "JPEG";
            if (d[0] == 'G' && d[1] == 'I' && d[2] == 'F') return "GIF";
            if (d[0] == 'B' && d[1] == 'M') return "BMP";
            if (d[0] == 'R' && d[1] == 'I' && d.length >= 12
                    && d[8] == 'W' && d[9] == 'E') return "WebP";
        }
        if (nama != null) {
            int titik = nama.lastIndexOf('.');
            if (titik >= 0) return nama.substring(titik + 1).toUpperCase(Locale.US);
        }
        return null;
    }

    /** Lebar×tinggi dari kepala PNG/JPEG/GIF/BMP; null bila tidak dikenal. */
    static int[] ukuranGambar(byte[] d) {
        if (d == null) return null;
        try {
            if (d.length >= 24 && (d[0] & 0xFF) == 0x89 && d[1] == 'P')
                return new int[]{be32(d, 16), be32(d, 20)};
            if (d.length >= 10 && d[0] == 'G' && d[1] == 'I')
                return new int[]{le16(d, 6), le16(d, 8)};
            if (d.length >= 26 && d[0] == 'B' && d[1] == 'M')
                return new int[]{Math.abs(le32(d, 18)), Math.abs(le32(d, 22))};
            if (d.length >= 4 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8) {
                int i = 2;
                while (i + 9 < d.length) {
                    if ((d[i] & 0xFF) != 0xFF) { i++; continue; }
                    int penanda = d[i + 1] & 0xFF;
                    int panjang = be16(d, i + 2);
                    if (panjang < 2) break;
                    if ((penanda >= 0xC0 && penanda <= 0xCF)
                            && penanda != 0xC4 && penanda != 0xC8
                            && penanda != 0xCC)
                        return new int[]{be16(d, i + 7), be16(d, i + 5)};
                    i += 2 + panjang;
                }
            }
        } catch (Exception abaikan) { }
        return null;
    }

    static int be16(byte[] d, int o) {
        return ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }

    static int be32(byte[] d, int o) {
        return ((d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16)
                | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }

    static int le16(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8);
    }

    static int le32(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8)
                | ((d[o + 2] & 0xFF) << 16) | ((d[o + 3] & 0xFF) << 24);
    }

    /** Angka tanpa ".0" berlebih untuk nilai sel/formula. */
    static String angka(double v) {
        if (Double.isNaN(v)) return "#N/A";
        if (Double.isInfinite(v)) return v > 0 ? "#DIV/0!" : "-#DIV/0!";
        if (v == Math.rint(v) && Math.abs(v) < 1e15)
            return Long.toString((long) v);
        String s = Double.toString(v);
        return s;
    }
}
