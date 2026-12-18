package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Pembaca dokumen kantor tulisan sendiri: DOCX/XLSX/PPTX dan keluarga
 * template/makro, ODT/ODS/ODP, serta EPUB. Tata letak dibuat terbaca
 * TalkBack: judul berlabel tingkat, daftar, tabel tab, gambar
 * tertanam disebut nama/format/ukuran/teks alternatif, formula sel
 * ditampilkan bersama hasil simpanan, nama lembar dan nomor slide
 * jadi kepala bagian, catatan diberi label.
 */
final class MesinDokumenKantor {
    private MesinDokumenKantor() {}

    static String baca(byte[] data, String ext) throws Exception {
        if (MesinDokumenUtil.kepalaOle(data))
            throw new Exception("dokumen " + ext.toUpperCase(Locale.US)
                    + " terkunci/berkatasandi (paket OLE terenkripsi); "
                    + "isi tidak bisa dibaca tanpa kata sandi");
        if (!MesinDokumenUtil.kepalaZip(data))
            throw new Exception("paket dokumen " + ext + " tidak terbaca");
        Map<String, byte[]> isi = MesinDokumenUtil.bacaZip(data);
        String hasil;
        if (ext.equals("epub")) hasil = MesinDokumenOdfEpub.bacaEpub(isi);
        else if (ext.startsWith("xls") || ext.startsWith("xlt"))
            hasil = MesinDokumenLembar.bacaXlsx(isi);
        else if (ext.startsWith("ppt") || ext.startsWith("pps")
                || ext.startsWith("pot")) hasil = MesinDokumenLembar.bacaPptx(isi);
        else if (ext.startsWith("od") || ext.startsWith("ot")
                || ext.equals("sxw")) hasil = MesinDokumenOdfEpub.bacaOdf(isi, ext);
        else hasil = bacaDocx(isi);
        hasil = MesinDokumenUtil.rapikan(hasil);
        if (hasil.isEmpty())
            throw new Exception("isi dokumen " + ext + " tidak ditemukan");
        return hasil;
    }

    // ===== Pengurai XML peristiwa sederhana =====

    interface Penangan {
        void mulai(String lokal, String tag, boolean kosong);
        void teks(String teks);
        void akhir(String lokal);
    }

    static void uraiXml(String xml, Penangan p) {
        int i = 0;
        while (i < xml.length()) {
            int lt = xml.indexOf('<', i);
            if (lt < 0) {
                p.teks(MesinDokumenUtil.entitas(xml.substring(i)));
                break;
            }
            if (lt > i)
                p.teks(MesinDokumenUtil.entitas(xml.substring(i, lt)));
            if (xml.startsWith("<!--", lt)) {
                int akhir = xml.indexOf("-->", lt);
                i = akhir < 0 ? xml.length() : akhir + 3;
                continue;
            }
            if (xml.startsWith("<![CDATA[", lt)) {
                int akhir = xml.indexOf("]]>", lt);
                if (akhir < 0) break;
                p.teks(xml.substring(lt + 9, akhir));
                i = akhir + 3;
                continue;
            }
            int gt = akhirTag(xml, lt);
            if (gt < 0) break;
            String tag = xml.substring(lt + 1, gt).trim();
            i = gt + 1;
            if (tag.startsWith("?") || tag.startsWith("!")) continue;
            boolean tutup = tag.startsWith("/");
            boolean kosong = tag.endsWith("/");
            String nama = tag.replaceFirst("^/", "").split("\\s")[0]
                    .replace("/", "");
            String lokal = MesinDokumenUtil.lokal(nama);
            if (tutup) p.akhir(lokal);
            else {
                p.mulai(lokal, tag, kosong);
                if (kosong) p.akhir(lokal);
            }
        }
    }

    private static int akhirTag(String xml, int lt) {
        char kutip = 0;
        for (int i = lt + 1; i < xml.length(); i++) {
            char c = xml.charAt(i);
            if (kutip != 0) {
                if (c == kutip) kutip = 0;
            } else if (c == '"' || c == '\'') kutip = c;
            else if (c == '>') return i;
        }
        return -1;
    }

    /** Relasi OPC: Id -> Target, diselesaikan terhadap folder sumber. */
    static Map<String, String> relasi(Map<String, byte[]> isi,
                                              String namaRels,
                                              String folder) {
        Map<String, String> hasil = new HashMap<>();
        byte[] b = isi.get(namaRels);
        if (b == null) return hasil;
        uraiXml(MesinDokumenUtil.utf8(b), new Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                if (!lokal.equals("Relationship")) return;
                String id = MesinDokumenUtil.atribut(tag, "Id");
                String target = MesinDokumenUtil.atribut(tag, "Target");
                if (id != null && target != null)
                    hasil.put(id, selesaikan(folder, target));
            }
            public void teks(String teks) {}
            public void akhir(String lokal) {}
        });
        return hasil;
    }

    static String selesaikan(String folder, String target) {
        if (target.startsWith("/")) return target.substring(1);
        if (target.contains("://") || target.startsWith("mailto:"))
            return target;
        Deque<String> bagian = new ArrayDeque<>();
        for (String s : (folder + target).split("/")) {
            if (s.equals("..")) bagian.pollLast();
            else if (!s.equals(".") && !s.isEmpty()) bagian.addLast(s);
        }
        return String.join("/", bagian);
    }

    static String keteranganGambarRelasi(
            Map<String, byte[]> isi, Map<String, String> rels, String id,
            String alt, Set<String> disebut) {
        String target = id == null ? null : rels.get(id);
        if (target == null)
            return MesinDokumenUtil.keteranganGambar(
                    id == null ? null : id, null, alt);
        disebut.add(target);
        return MesinDokumenUtil.keteranganGambar(target, isi.get(target), alt);
    }

    static void daftarGambarSisa(StringBuilder sb,
                                         Map<String, byte[]> isi,
                                         String awalan, Set<String> disebut) {
        StringBuilder gambar = new StringBuilder();
        for (String nama : MesinDokumenUtil.namaBerawalan(isi, awalan, null)) {
            String n = nama.toLowerCase(Locale.US);
            if ((n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                    || n.endsWith(".gif") || n.endsWith(".bmp")
                    || n.endsWith(".webp") || n.endsWith(".emf")
                    || n.endsWith(".wmf")) && !disebut.contains(nama))
                gambar.append(MesinDokumenUtil.keteranganGambar(
                        nama, isi.get(nama), null)).append('\n');
        }
        if (gambar.length() > 0)
            MesinDokumenUtil.tambahBagian(sb,
                    "Gambar tertanam:\n" + gambar.toString().trim());
    }

    // ===== DOCX =====

    private static String bacaDocx(Map<String, byte[]> isi) throws Exception {
        byte[] dokumen = isi.get("word/document.xml");
        if (dokumen == null)
            throw new Exception("word/document.xml tidak ada");
        Set<String> disebut = new HashSet<>();
        StringBuilder sb = new StringBuilder();
        MesinDokumenUtil.tambahBagian(sb, teksWord(isi, "word/document.xml",
                disebut));
        String[][] bagian = {
                {"word/footnotes.xml", "Catatan kaki"},
                {"word/endnotes.xml", "Catatan akhir"},
                {"word/comments.xml", "Komentar"}};
        for (String[] b : bagian)
            if (isi.containsKey(b[0]))
                MesinDokumenUtil.tambahBagian(sb, b[1] + ":\n"
                        + teksWord(isi, b[0], disebut));
        for (String nama : MesinDokumenUtil.namaBerawalan(isi, "word/header",
                ".xml"))
            MesinDokumenUtil.tambahBagian(sb, "Kepala halaman:\n"
                    + teksWord(isi, nama, disebut));
        for (String nama : MesinDokumenUtil.namaBerawalan(isi, "word/footer",
                ".xml"))
            MesinDokumenUtil.tambahBagian(sb, "Kaki halaman:\n"
                    + teksWord(isi, nama, disebut));
        daftarGambarSisa(sb, isi, "word/media/", disebut);
        return sb.toString();
    }

    /** Paragraf/judul/daftar/tabel/gambar/tautan satu bagian Word. */
    private static String teksWord(Map<String, byte[]> isi, String nama,
                                   Set<String> disebut) {
        Map<String, String> rels = relasi(isi,
                nama.replaceFirst("([^/]+)$", "_rels/$1.rels"), "word/");
        StringBuilder sb = new StringBuilder();
        StringBuilder paragraf = new StringBuilder();
        String[] gaya = {null};
        boolean[] daftar = {false};
        int[] tingkatDaftar = {0};
        int[] dalamTabel = {0};
        int[] dalamSel = {0};
        boolean[] selPertama = {true};
        String[] altGambar = {null};
        String[] tautan = {null};
        int[] tautanMulai = {-1};
        uraiXml(MesinDokumenUtil.utf8(isi.get(nama)), new Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                switch (lokal) {
                    case "p":
                        paragraf.setLength(0);
                        gaya[0] = null;
                        daftar[0] = false;
                        tingkatDaftar[0] = 0;
                        break;
                    case "pStyle":
                        gaya[0] = MesinDokumenUtil.atributLokal(tag, "val");
                        break;
                    case "numPr":
                        daftar[0] = true;
                        break;
                    case "ilvl": {
                        String v = MesinDokumenUtil.atributLokal(tag, "val");
                        if (v != null) tingkatDaftar[0] = parseIntAman(v);
                        break;
                    }
                    case "tbl":
                        dalamTabel[0]++;
                        sb.append('\n');
                        break;
                    case "tr":
                        selPertama[0] = true;
                        break;
                    case "tc":
                        dalamSel[0]++;
                        if (!selPertama[0]) sb.append('\t');
                        selPertama[0] = false;
                        break;
                    case "t":
                        teksTeks[0] = true;
                        break;
                    case "tab":
                        paragraf.append('\t');
                        break;
                    case "br": case "cr":
                        paragraf.append('\n');
                        break;
                    case "hyperlink": {
                        String id = MesinDokumenUtil.atributLokal(tag, "id");
                        tautan[0] = id == null ? null : rels.get(id);
                        tautanMulai[0] = paragraf.length();
                        break;
                    }
                    case "docPr": case "cNvPr": {
                        String descr = MesinDokumenUtil.atribut(tag, "descr");
                        if (descr != null) altGambar[0] = descr;
                        break;
                    }
                    case "blip": {
                        String id = MesinDokumenUtil.atributLokal(tag, "embed");
                        paragraf.append('\n').append(
                                keteranganGambarRelasi(isi, rels, id,
                                        altGambar[0], disebut)).append('\n');
                        altGambar[0] = null;
                        break;
                    }
                    default:
                        break;
                }
            }
            public void teks(String teks) {
                // Hanya teks run/matematika yang diambil lewat penanda
                // di bawah; teks mentah lain diabaikan oleh pemanggil
                // melalui tumpukan sederhana ini.
                if (teksTeks[0]) paragraf.append(teks);
            }
            private final boolean[] teksTeks = {false};
            public void akhir(String lokal) {
                switch (lokal) {
                    case "t":
                        teksTeks[0] = false;
                        break;
                    case "p": {
                        String isiParagraf = paragraf.toString().trim();
                        if (!isiParagraf.isEmpty()) {
                            String awalan = "";
                            if (gaya[0] != null
                                    && gaya[0].toLowerCase(Locale.US)
                                    .startsWith("heading"))
                                awalan = "Judul " + gaya[0].substring(7)
                                        .trim() + ": ";
                            else if (daftar[0] || (gaya[0] != null
                                    && gaya[0].toLowerCase(Locale.US)
                                    .contains("list")))
                                awalan = "- ";
                            if (dalamSel[0] > 0) {
                                if (sb.length() > 0
                                        && sb.charAt(sb.length() - 1) != '\t'
                                        && sb.charAt(sb.length() - 1) != '\n')
                                    sb.append(' ');
                                sb.append(awalan).append(isiParagraf);
                            } else {
                                sb.append(awalan).append(isiParagraf)
                                        .append('\n');
                            }
                        }
                        paragraf.setLength(0);
                        break;
                    }
                    case "tr":
                        sb.append('\n');
                        break;
                    case "tc":
                        dalamSel[0]--;
                        break;
                    case "tbl":
                        dalamTabel[0]--;
                        sb.append('\n');
                        break;
                    case "hyperlink":
                        if (tautan[0] != null && tautanMulai[0] >= 0) {
                            String teks = paragraf.substring(tautanMulai[0])
                                    .trim();
                            if (!teks.isEmpty() && !teks.equals(tautan[0]))
                                paragraf.append(" [tautan: ")
                                        .append(tautan[0]).append(']');
                        }
                        tautan[0] = null;
                        tautanMulai[0] = -1;
                        break;
                    default:
                        break;
                }
            }
        });
        return sb.toString();
    }

    static int parseIntAman(String s) {
        try { return Integer.parseInt(s.trim()); }
        catch (Exception e) { return 0; }
    }

    static String teksSederhanaXml(String xml, String tagTeks) {
        StringBuilder sb = new StringBuilder();
        boolean[] dalam = {false};
        uraiXml(xml, new Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                if (lokal.equals(tagTeks)) dalam[0] = true;
            }
            public void teks(String teks) {
                if (dalam[0]) sb.append(teks);
            }
            public void akhir(String lokal) {
                if (lokal.equals(tagTeks)) {
                    dalam[0] = false;
                    sb.append('\n');
                }
            }
        });
        return sb.toString();
    }
}
