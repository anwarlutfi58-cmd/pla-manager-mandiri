package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pengurai daftar isi CHM (.hhc, sitemap HTML) tulisan sendiri.
 * Urutan entri dan tingkat sarang UL dipertahankan apa adanya,
 * supaya halaman dibaca menurut daftar isi, bukan menurut nama
 * berkas atau halaman awal saja.
 */
final class MesinDokumenChmIsi {
    private MesinDokumenChmIsi() {}

    /** Satu entri daftar isi: nama tampil, berkas lokal, tingkat. */
    static final class EntriIsi {
        String nama;
        String lokal;
        int tingkat;
    }

    /**
     * Uraikan .hhc: OBJECT type="text/sitemap" berisi param Name
     * dan Local; UL bersarang menaikkan tingkat. Entri tanpa Local
     * (judul kelompok) tetap dicatat sebagai label daftar isi.
     */
    static List<EntriIsi> uraikan(String hhc, String folderHhc) {
        List<EntriIsi> hasil = new ArrayList<>();
        if (hhc == null) return hasil;
        int tingkat = 0;
        String nama = null;
        String lokal = null;
        boolean dalamSitemap = false;
        int i = 0;
        while (i < hhc.length()) {
            int lt = hhc.indexOf('<', i);
            if (lt < 0) break;
            int gt = hhc.indexOf('>', lt);
            if (gt < 0) break;
            String tag = hhc.substring(lt + 1, gt).trim();
            i = gt + 1;
            boolean tutup = tag.startsWith("/");
            String namaTag = tag.replaceFirst("^/", "").split("\\s")[0]
                    .toLowerCase(Locale.US);
            switch (namaTag) {
                case "ul":
                    tingkat = tutup ? Math.max(0, tingkat - 1)
                            : tingkat + 1;
                    break;
                case "object":
                    if (!tutup) {
                        String jenis = MesinDokumenUtil.atribut(tag, "type");
                        dalamSitemap = jenis != null && jenis
                                .toLowerCase(Locale.US).contains("sitemap");
                        nama = null;
                        lokal = null;
                    } else if (dalamSitemap) {
                        dalamSitemap = false;
                        if (nama != null || lokal != null) {
                            EntriIsi e = new EntriIsi();
                            e.nama = nama == null ? lokal : nama;
                            e.lokal = selesaikanLokal(lokal, folderHhc);
                            e.tingkat = Math.max(0, tingkat - 1);
                            hasil.add(e);
                        }
                    }
                    break;
                case "param":
                    if (dalamSitemap && !tutup) {
                        String kunci = MesinDokumenUtil.atribut(tag, "name");
                        String nilai = MesinDokumenUtil.atribut(tag, "value");
                        if (kunci != null && nilai != null) {
                            if (kunci.equalsIgnoreCase("Name")) nama = nilai;
                            else if (kunci.equalsIgnoreCase("Local"))
                                lokal = nilai;
                        }
                    }
                    break;
                default:
                    break;
            }
        }
        return hasil;
    }

    /** Local relatif terhadap folder .hhc; jangkar dan %xx dibuang. */
    private static String selesaikanLokal(String lokal, String folderHhc) {
        if (lokal == null) return null;
        String s = lokal.trim().replace('\\', '/');
        int jangkar = s.indexOf('#');
        if (jangkar >= 0) s = s.substring(0, jangkar);
        s = persenDekode(s);
        if (s.isEmpty()) return null;
        if (s.startsWith("/")) return s;
        String folder = folderHhc == null ? "" : folderHhc;
        if (!folder.isEmpty() && !folder.endsWith("/")) folder += "/";
        // Selesaikan ../ dan ./ sederhana.
        String gabung = folder + s;
        List<String> bagian = new ArrayList<>();
        for (String p : gabung.split("/")) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.equals("..")) {
                if (!bagian.isEmpty()) bagian.remove(bagian.size() - 1);
            } else bagian.add(p);
        }
        return "/" + String.join("/", bagian);
    }

    private static String persenDekode(String s) {
        if (s.indexOf('%') < 0) return s;
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                try {
                    keluar.write(Integer.parseInt(
                            s.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (Exception abaikan) {
                    // persen bukan heksa: tulis apa adanya
                }
            }
            byte[] b = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
            keluar.write(b, 0, b.length);
        }
        return new String(keluar.toByteArray(), StandardCharsets.UTF_8);
    }
}
