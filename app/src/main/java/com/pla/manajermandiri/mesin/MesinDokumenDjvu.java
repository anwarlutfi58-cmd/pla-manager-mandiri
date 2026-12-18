package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Pembaca DjVu tulisan sendiri: wadah IFF (AT&T FORM:DJVU/DJVM),
 * info halaman, lapisan teks TXTa/TXTz (BZZ sendiri), anotasi
 * ANTa/ANTz, daftar isi NAVM, direktori DIRM (bundled/indirect,
 * judul halaman), berkas bersama INCL/FORM:DJVI, dan koordinat
 * zona teks. Lapisan gambar: JPEG (BGjp/FGjp), masker
 * MMR/G4 (Smmr), dan masker JB2 (Sjbz/Djbz) pikselnya
 * didekode mesin sendiri dengan statistik terukur; palet
 * FGbz dibaca warnanya dan penempatan tandanya dihitung
 * dari masker JB2; IW44/JPEG2000 disebut ukuran dan
 * jenisnya apa adanya selama pikselnya belum terdekode.
 * Tidak ada OCR
 * karangan bila halaman tidak punya lapisan teks.
 */
final class MesinDokumenDjvu {
    private MesinDokumenDjvu() {}

    private static final class Chunk {
        String id;
        int mulai, panjang;
    }

    private static final class Halaman {
        int lebar, tinggi, dpi;
        String teks;
        boolean adaGambar;
        final List<String> anotasi = new ArrayList<>();
        final List<String> zona = new ArrayList<>();
        final List<String> gambar = new ArrayList<>();
        final List<String> incl = new ArrayList<>();
        final List<String> chunk = new ArrayList<>();
        final MesinDokumenDjvuGambar.Lapisan lapisan =
                new MesinDokumenDjvuGambar.Lapisan();
    }

    static final class EntriDirm {
        String id, nama, judul;
        int jenis; // 0 bersama, 1 halaman, 2 kecil, 3 anotasi bersama
        boolean bundled;
    }

    static String baca(byte[] data) throws Exception {
        if (data == null || data.length < 16
                || data[0] != 'A' || data[1] != 'T' || data[2] != '&'
                || data[3] != 'T')
            throw new Exception("berkas DjVu tidak diawali AT&T");
        List<Halaman> halaman = new ArrayList<>();
        List<String> daftarIsi = new ArrayList<>();
        List<EntriDirm> direktori = new ArrayList<>();
        List<String> bersama = new ArrayList<>();
        String[] judul = new String[1];
        Map<String, List<MesinDokumenDjvuJb2.Simbol>> kamusBersama =
                pindaiKamusBersama(data);
        jalan(data, 4, data.length, halaman, daftarIsi, direktori, bersama,
                judul, kamusBersama);
        StringBuilder sb = new StringBuilder();
        if (judul[0] != null) sb.append("Judul: ").append(judul[0]).append('\n');
        if (!daftarIsi.isEmpty()) {
            sb.append("Daftar isi:\n");
            for (String s : daftarIsi) sb.append("- ").append(s).append('\n');
            sb.append('\n');
        }
        List<EntriDirm> entriHalaman = new ArrayList<>();
        for (EntriDirm e : direktori) if (e.jenis == 1) entriHalaman.add(e);
        int nomor = 0;
        for (Halaman h : halaman) {
            nomor++;
            sb.append("Halaman ").append(nomor);
            if (nomor - 1 < entriHalaman.size()) {
                EntriDirm e = entriHalaman.get(nomor - 1);
                if (e.judul != null && !e.judul.isEmpty())
                    sb.append(": ").append(e.judul);
                if (e.nama != null && !e.nama.isEmpty())
                    sb.append(" (").append(e.nama).append(')');
            }
            if (h.lebar > 0)
                sb.append(" (").append(h.lebar).append('×').append(h.tinggi)
                        .append(" piksel");
            if (h.dpi > 0) sb.append(", ").append(h.dpi).append(" dpi");
            if (h.lebar > 0) sb.append(')');
            sb.append(":\n");
            if (h.teks != null && !h.teks.trim().isEmpty())
                sb.append(h.teks.trim()).append('\n');
            else if (h.adaGambar)
                sb.append("[Halaman gambar pindaian tanpa lapisan teks; "
                        + "isi gambar tidak terbaca sebagai teks]\n");
            else
                sb.append("[Tidak ada lapisan teks pada halaman ini]\n");
            if (!h.zona.isEmpty()) {
                sb.append("Zona teks:\n");
                for (String z : h.zona) sb.append("- ").append(z).append('\n');
            }
            for (String g : h.gambar) sb.append(g).append('\n');
            for (String inc : h.incl)
                sb.append("[Berkas bersama (INCL): ").append(inc)
                        .append("]\n");
            for (String a : h.anotasi) sb.append(a).append('\n');
            sb.append('\n');
        }
        for (String b : bersama) sb.append(b).append('\n');
        boolean indirect = false;
        for (EntriDirm e : direktori) if (!e.bundled) indirect = true;
        if (indirect && halaman.isEmpty()) {
            sb.append("Dokumen DjVu tidak langsung (indirect): isi "
                    + "halaman berada di berkas terpisah yang tidak "
                    + "ikut terbaca:\n");
            int n = 0;
            for (EntriDirm e : direktori) {
                String nama = e.nama == null || e.nama.isEmpty()
                        ? e.id : e.nama;
                if (e.jenis == 1) {
                    n++;
                    sb.append("- Halaman ").append(n).append(": ")
                            .append(nama);
                    if (e.judul != null && !e.judul.isEmpty())
                        sb.append(" (").append(e.judul).append(')');
                    sb.append('\n');
                } else {
                    sb.append("- Berkas bersama: ").append(nama)
                            .append('\n');
                }
            }
        }
        String hasil = MesinDokumenUtil.rapikan(sb.toString());
        if (hasil.isEmpty())
            throw new Exception("isi DjVu tidak ditemukan");
        return hasil;
    }

    /** Jalan rekursif chunk IFF; FORM membuka wadah di dalamnya. */
    private static void jalan(byte[] d, int mulai, int akhir,
                              List<Halaman> halaman, List<String> daftarIsi,
                              List<EntriDirm> direktori,
                              List<String> bersama, String[] judul,
                              Map<String, List<MesinDokumenDjvuJb2.Simbol>>
                                      kamusBersama)
            throws Exception {
        int i = mulai;
        Halaman kini = null;
        while (i + 8 <= akhir) {
            String id = new String(d, i, 4, StandardCharsets.US_ASCII);
            long panjang = MesinDokumenUtil.be32(d, i + 4) & 0xFFFFFFFFL;
            int isiMulai = i + 8;
            if (panjang > akhir - isiMulai)
                throw new Exception("chunk DjVu " + id + " terpotong");
            int isiAkhir = isiMulai + (int) panjang;
            switch (id) {
                case "FORM": {
                    String jenis = isiAkhir - isiMulai >= 4
                            ? new String(d, isiMulai, 4,
                            StandardCharsets.US_ASCII) : "";
                    if (jenis.equals("DJVU") || jenis.equals("DJVI")
                            || jenis.equals("THUM")) {
                        kini = new Halaman();
                        if (jenis.equals("DJVU")) halaman.add(kini);
                        jalanHalaman(d, isiMulai + 4, isiAkhir, kini,
                                daftarIsi, direktori, bersama, judul,
                                kamusBersama);
                        if (jenis.equals("DJVI")) {
                            // Berkas bersama (kamus/anotasi), bukan halaman.
                            bersama.add("[Berkas bersama DjVu: "
                                    + String.join(", ", kini.chunk) + "]");
                            bersama.addAll(kini.anotasi);
                        }
                    } else {
                        jalan(d, isiMulai + 4, isiAkhir, halaman, daftarIsi,
                                direktori, bersama, judul, kamusBersama);
                    }
                    break;
                }
                case "DIRM":
                    MesinDokumenDjvuNav.bacaDirm(d, isiMulai, (int) panjang, direktori);
                    break;
                case "NAVM":
                    MesinDokumenDjvuNav.bacaNavm(d, isiMulai, (int) panjang, daftarIsi);
                    break;
                default:
                    break;
            }
            i = isiAkhir + ((panjang & 1) == 1 ? 1 : 0);
        }
    }

    private static void jalanHalaman(byte[] d, int mulai, int akhir,
                                     Halaman h, List<String> daftarIsi,
                                     List<EntriDirm> direktori,
                                     List<String> bersama,
                                     String[] judul,
                                     Map<String, List<MesinDokumenDjvuJb2.Simbol>>
                                             kamusBersama)
            throws Exception {
        int i = mulai;
        while (i + 8 <= akhir) {
            String id = new String(d, i, 4, StandardCharsets.US_ASCII);
            long panjang = MesinDokumenUtil.be32(d, i + 4) & 0xFFFFFFFFL;
            int isiMulai = i + 8;
            if (panjang > akhir - isiMulai)
                throw new Exception("chunk DjVu " + id + " terpotong");
            int isiAkhir = isiMulai + (int) panjang;
            h.chunk.add(id + " " + panjang + " byte");
            switch (id) {
                case "INFO":
                    if (panjang >= 10) {
                        h.lebar = MesinDokumenUtil.be16(d, isiMulai);
                        h.tinggi = MesinDokumenUtil.be16(d, isiMulai + 2);
                        h.dpi = MesinDokumenUtil.le16(d, isiMulai + 6);
                    }
                    break;
                case "TXTa": {
                    byte[] isi = salin(d, isiMulai, (int) panjang);
                    h.teks = teksLapisan(isi);
                    h.zona.addAll(MesinDokumenDjvuZona.keterangan(isi,
                            h.teks));
                    break;
                }
                case "TXTz": {
                    byte[] isi = MesinBzz.dekompresi(
                            salin(d, isiMulai, (int) panjang),
                            32 * 1024 * 1024);
                    h.teks = teksLapisan(isi);
                    h.zona.addAll(MesinDokumenDjvuZona.keterangan(isi,
                            h.teks));
                    break;
                }
                case "INCL": {
                    String namaIncl = new String(d, isiMulai,
                            (int) panjang, StandardCharsets.UTF_8)
                            .replace("\0", "").trim();
                    h.incl.add(namaIncl);
                    List<MesinDokumenDjvuJb2.Simbol> kamus =
                            kamusBersama.get(namaIncl);
                    if (kamus == null && kamusBersama.size() == 1)
                        kamus = kamusBersama.values().iterator().next();
                    if (kamus != null && !kamus.isEmpty()) {
                        h.lapisan.kamus.clear();
                        h.lapisan.kamus.addAll(kamus);
                    }
                    break;
                }
                case "ANTa":
                    bacaAnotasi(new String(d, isiMulai, (int) panjang,
                            StandardCharsets.UTF_8), h, judul);
                    break;
                case "ANTz":
                    bacaAnotasi(new String(MesinBzz.dekompresi(
                            salin(d, isiMulai, (int) panjang), 8 * 1024 * 1024),
                            StandardCharsets.UTF_8), h, judul);
                    break;
                case "NAVM":
                    MesinDokumenDjvuNav.bacaNavm(d, isiMulai, (int) panjang, daftarIsi);
                    break;
                case "DIRM":
                    MesinDokumenDjvuNav.bacaDirm(d, isiMulai, (int) panjang, direktori);
                    break;
                case "Sjbz": case "Djbz": case "FG44": case "BG44":
                case "FGbz": case "Smmr": case "BGjp": case "FGjp":
                case "BG2k": case "FG2k": {
                    h.adaGambar = true;
                    h.gambar.add(keteranganGambarDjvu(id, d, isiMulai,
                            (int) panjang, h));
                    break;
                }
                case "FORM":
                    // FORM bersarang di dalam halaman (jarang): telusuri.
                    jalan(d, i, isiAkhir, new ArrayList<>(), daftarIsi,
                            direktori, bersama, judul, kamusBersama);
                    break;
                default:
                    break;
            }
            i = isiAkhir + ((panjang & 1) == 1 ? 1 : 0);
        }
    }

    static byte[] salin(byte[] d, int mulai, int panjang) {
        return Arrays.copyOfRange(d, mulai, mulai + panjang);
    }

    /**
     * Isi lapisan teks: [u24be panjang teks][teks UTF-8][versi][zona].
     * Teks utama dipakai; zona memberi batas baris lewat penanda
     * baris baru yang memang tersimpan di teksnya.
     */

    /**
     * Pindai awal kamus Djbz di FORM:DJVI bersama agar halaman
     * yang menunjuknya lewat INCL bisa memakai simbolnya,
     * walaupun berkas bersama muncul sesudah halaman pertama.
     * Urutan DJVI dipasangkan dengan entri bersama DIRM;
     * kunci peta id dan nama berkas bersama itu.
     */
    private static Map<String, List<MesinDokumenDjvuJb2.Simbol>>
            pindaiKamusBersama(byte[] data) {
        Map<String, List<MesinDokumenDjvuJb2.Simbol>> hasil =
                new LinkedHashMap<>();
        List<byte[]> djbz = new ArrayList<>();
        List<EntriDirm> direktori = new ArrayList<>();
        try {
            pindaiChunk(data, 4, data.length, djbz, direktori, false);
        } catch (Exception abaikan) {
            return hasil;
        }
        List<EntriDirm> bersama = new ArrayList<>();
        for (EntriDirm e : direktori) if (e.jenis != 1) bersama.add(e);
        List<MesinDokumenDjvuJb2.Simbol> warisan = new ArrayList<>();
        for (int i = 0; i < djbz.size(); i++) {
            try {
                MesinDokumenDjvuJb2.Hasil h =
                        MesinDokumenDjvuJb2.dekode(djbz.get(i), warisan);
                warisan = h.pustaka;
                if (i < bersama.size()) {
                    EntriDirm e = bersama.get(i);
                    if (e.id != null) hasil.put(e.id, h.pustaka);
                    if (e.nama != null) hasil.put(e.nama, h.pustaka);
                } else {
                    hasil.put("", h.pustaka);
                }
            } catch (Exception abaikan) {
                // Kamus rusak disebut lewat jalur halaman biasa.
            }
        }
        return hasil;
    }

    private static void pindaiChunk(byte[] d, int mulai, int akhir,
                                    List<byte[]> djbz,
                                    List<EntriDirm> direktori,
                                    boolean dalamBersama)
            throws Exception {
        int i = mulai;
        while (i + 8 <= akhir) {
            String id = new String(d, i, 4, StandardCharsets.US_ASCII);
            long panjang = MesinDokumenUtil.be32(d, i + 4) & 0xFFFFFFFFL;
            int isiMulai = i + 8;
            if (panjang > akhir - isiMulai) return;
            int isiAkhir = isiMulai + (int) panjang;
            if (id.equals("FORM") && isiAkhir - isiMulai >= 4) {
                String jenis = new String(d, isiMulai, 4,
                        StandardCharsets.US_ASCII);
                pindaiChunk(d, isiMulai + 4, isiAkhir, djbz, direktori,
                        jenis.equals("DJVI"));
            } else if (id.equals("DIRM")) {
                MesinDokumenDjvuNav.bacaDirm(d, isiMulai,
                        (int) panjang, direktori);
            } else if (id.equals("Djbz") && dalamBersama) {
                djbz.add(salin(d, isiMulai, (int) panjang));
            }
            i = isiAkhir + ((panjang & 1) == 1 ? 1 : 0);
        }
    }

    static String teksLapisan(byte[] isi) {
        if (isi == null || isi.length < 3) return "";
        int panjang = ((isi[0] & 0xFF) << 16) | ((isi[1] & 0xFF) << 8)
                | (isi[2] & 0xFF);
        if (panjang < 0 || 3 + panjang > isi.length) {
            // Bentuk lama tanpa kepala panjang: seluruh isi teks.
            return new String(isi, StandardCharsets.UTF_8);
        }
        return new String(isi, 3, panjang, StandardCharsets.UTF_8);
    }

    /** Anotasi S-expression: metadata, tautan, dan catatan. */
    private static void bacaAnotasi(String s, Halaman h, String[] judul) {
        // (metadata (Title "...") ...) dan (maparea "url" "teks" ...)
        int i = 0;
        while ((i = s.indexOf("(metadata", i)) >= 0) {
            int akhir = akhirKurung(s, i);
            String bagian = s.substring(i, akhir);
            String t = nilaiMetadata(bagian, "Title");
            if (t != null && judul[0] == null) judul[0] = t;
            String penulis = nilaiMetadata(bagian, "Author");
            if (penulis != null) h.anotasi.add("Penulis: " + penulis);
            i = akhir;
        }
        i = 0;
        while ((i = s.indexOf("(maparea", i)) >= 0) {
            int akhir = akhirKurung(s, i);
            List<String> kata = kataTerkutip(s.substring(i, akhir));
            if (kata.size() >= 2)
                h.anotasi.add("[Tautan: " + kata.get(1) + " -> "
                        + kata.get(0) + "]");
            else if (kata.size() == 1)
                h.anotasi.add("[Tautan: " + kata.get(0) + "]");
            i = akhir;
        }
    }

    private static int akhirKurung(String s, int mulai) {
        int dalam = 0;
        boolean kutip = false;
        for (int i = mulai; i < s.length(); i++) {
            char c = s.charAt(i);
            if (kutip) {
                if (c == '\\') i++;
                else if (c == '"') kutip = false;
            } else if (c == '"') kutip = true;
            else if (c == '(') dalam++;
            else if (c == ')' && --dalam == 0) return i + 1;
        }
        return s.length();
    }

    private static String nilaiMetadata(String bagian, String kunci) {
        int i = bagian.indexOf("(" + kunci);
        if (i < 0) return null;
        List<String> kata = kataTerkutip(bagian.substring(i));
        return kata.isEmpty() ? null : kata.get(0);
    }

    private static List<String> kataTerkutip(String s) {
        List<String> hasil = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) != '"') continue;
            StringBuilder sb = new StringBuilder();
            for (i++; i < s.length() && s.charAt(i) != '"'; i++) {
                if (s.charAt(i) == '\\' && i + 1 < s.length()) i++;
                sb.append(s.charAt(i));
            }
            hasil.add(sb.toString());
        }
        return hasil;
    }
    /** Keterangan lapisan gambar halaman (MesinDokumenDjvuGambar). */
    private static String keteranganGambarDjvu(String id, byte[] d,
                                               int mulai, int panjang,
                                               Halaman h) {
        return h.lapisan.keterangan(id,
                salin(d, mulai, panjang), h.lebar, h.tinggi);
    }

}
