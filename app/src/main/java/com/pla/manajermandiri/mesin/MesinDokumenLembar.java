package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Pembaca lembar kerja dan presentasi kantor: XLSX dan PPTX.
 * Tata letak dibuat terbaca
 * TalkBack: judul berlabel tingkat, daftar, tabel tab, gambar
 * tertanam disebut nama/format/ukuran/teks alternatif, formula sel
 * ditampilkan bersama hasil simpanan, nama lembar dan nomor slide
 * jadi kepala bagian, catatan diberi label.
 */
final class MesinDokumenLembar {
    private MesinDokumenLembar() {}

    // ===== XLSX =====

    static String bacaXlsx(Map<String, byte[]> isi) throws Exception {
        List<String> bersama = stringBersama(isi);
        Map<String, String> rels = MesinDokumenKantor.relasi(isi, "xl/_rels/workbook.xml.rels",
                "xl/");
        List<String[]> lembar = new ArrayList<>(); // nama, target
        byte[] buku = isi.get("xl/workbook.xml");
        if (buku != null) {
            MesinDokumenKantor.uraiXml(MesinDokumenUtil.utf8(buku), new MesinDokumenKantor.Penangan() {
                public void mulai(String lokal, String tag, boolean kosong) {
                    if (!lokal.equals("sheet")) return;
                    String nama = MesinDokumenUtil.atribut(tag, "name");
                    String id = MesinDokumenUtil.atributLokal(tag, "id");
                    String target = id == null ? null : rels.get(id);
                    lembar.add(new String[]{nama == null ? "Lembar" : nama,
                            target});
                }
                public void teks(String teks) {}
                public void akhir(String lokal) {}
            });
        }
        if (lembar.isEmpty())
            for (String nama : MesinDokumenUtil.namaBerawalan(isi,
                    "xl/worksheets/sheet", ".xml"))
                lembar.add(new String[]{nama, nama});
        StringBuilder sb = new StringBuilder();
        Set<String> disebut = new HashSet<>();
        for (String[] l : lembar) {
            if (l[1] == null || !isi.containsKey(l[1])) continue;
            MesinDokumenUtil.tambahBagian(sb, "Lembar: " + l[0] + "\n"
                    + teksLembarXlsx(MesinDokumenUtil.utf8(isi.get(l[1])),
                    bersama));
        }
        for (String nama : MesinDokumenUtil.namaBerawalan(isi, "xl/comments",
                ".xml")) {
            String komentar = MesinDokumenKantor.teksSederhanaXml(
                    MesinDokumenUtil.utf8(isi.get(nama)), "t");
            if (!komentar.trim().isEmpty())
                MesinDokumenUtil.tambahBagian(sb,
                        "Komentar:\n" + komentar.trim());
        }
        MesinDokumenKantor.daftarGambarSisa(sb, isi, "xl/media/", disebut);
        return sb.toString();
    }

    private static List<String> stringBersama(Map<String, byte[]> isi) {
        List<String> hasil = new ArrayList<>();
        byte[] b = isi.get("xl/sharedStrings.xml");
        if (b == null) return hasil;
        StringBuilder kini = new StringBuilder();
        boolean[] dalamSi = {false};
        boolean[] dalamT = {false};
        MesinDokumenKantor.uraiXml(MesinDokumenUtil.utf8(b), new MesinDokumenKantor.Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                if (lokal.equals("si")) {
                    dalamSi[0] = true;
                    kini.setLength(0);
                } else if (lokal.equals("t")) dalamT[0] = true;
            }
            public void teks(String teks) {
                if (dalamSi[0] && dalamT[0]) kini.append(teks);
            }
            public void akhir(String lokal) {
                if (lokal.equals("t")) dalamT[0] = false;
                else if (lokal.equals("si")) {
                    hasil.add(kini.toString());
                    dalamSi[0] = false;
                }
            }
        });
        return hasil;
    }

    private static String teksLembarXlsx(String xml, List<String> bersama) {
        StringBuilder sb = new StringBuilder();
        List<String> gabungan = new ArrayList<>();
        Map<Integer, String> selBaris = new TreeMap<>();
        int[] kolomBerikut = {0};
        String[] jenisSel = {null};
        int[] kolomSel = {0};
        StringBuilder nilai = new StringBuilder();
        StringBuilder formula = new StringBuilder();
        StringBuilder inline = new StringBuilder();
        boolean[] dalamV = {false};
        boolean[] dalamF = {false};
        boolean[] dalamT = {false};
        MesinDokumenKantor.uraiXml(xml, new MesinDokumenKantor.Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                switch (lokal) {
                    case "row":
                        selBaris.clear();
                        kolomBerikut[0] = 0;
                        break;
                    case "c": {
                        jenisSel[0] = MesinDokumenUtil.atribut(tag, "t");
                        String r = MesinDokumenUtil.atribut(tag, "r");
                        kolomSel[0] = r == null ? kolomBerikut[0]
                                : kolomDariRujukan(r);
                        kolomBerikut[0] = kolomSel[0] + 1;
                        nilai.setLength(0);
                        formula.setLength(0);
                        inline.setLength(0);
                        break;
                    }
                    case "v": dalamV[0] = true; break;
                    case "f": dalamF[0] = true; break;
                    case "t": dalamT[0] = true; break;
                    case "mergeCell": {
                        String ref = MesinDokumenUtil.atribut(tag, "ref");
                        if (ref != null) gabungan.add(ref);
                        break;
                    }
                    default: break;
                }
            }
            public void teks(String teks) {
                if (dalamV[0]) nilai.append(teks);
                else if (dalamF[0]) formula.append(teks);
                else if (dalamT[0]) inline.append(teks);
            }
            public void akhir(String lokal) {
                switch (lokal) {
                    case "v": dalamV[0] = false; break;
                    case "f": dalamF[0] = false; break;
                    case "t": dalamT[0] = false; break;
                    case "c": {
                        String tampil = nilaiSelXlsx(jenisSel[0],
                                nilai.toString(), inline.toString(), bersama);
                        if (formula.length() > 0) {
                            String f = formula.toString();
                            if (!f.startsWith("=")) f = "=" + f;
                            tampil = tampil.isEmpty() ? f
                                    : f + " (hasil: " + tampil + ")";
                        }
                        if (!tampil.isEmpty())
                            selBaris.put(kolomSel[0], tampil);
                        break;
                    }
                    case "row": {
                        if (!selBaris.isEmpty()) {
                            int maks = 0;
                            for (int k : selBaris.keySet())
                                maks = Math.max(maks, k);
                            for (int k = 0; k <= maks; k++) {
                                if (k > 0) sb.append('\t');
                                sb.append(selBaris.getOrDefault(k, ""));
                            }
                            sb.append('\n');
                        }
                        break;
                    }
                    default: break;
                }
            }
        });
        if (!gabungan.isEmpty())
            sb.append("Sel gabungan: ")
                    .append(String.join(", ", gabungan)).append('\n');
        return sb.toString();
    }

    private static String nilaiSelXlsx(String jenis, String nilai,
                                       String inline, List<String> bersama) {
        if ("s".equals(jenis)) {
            int indeks = MesinDokumenKantor.parseIntAman(nilai);
            return indeks >= 0 && indeks < bersama.size()
                    ? bersama.get(indeks) : "";
        }
        if ("inlineStr".equals(jenis)) return inline;
        if ("b".equals(jenis)) return "1".equals(nilai) ? "TRUE" : "FALSE";
        if ("e".equals(jenis) || "str".equals(jenis)) return nilai;
        if (nilai.isEmpty()) return inline;
        try {
            return MesinDokumenUtil.angka(Double.parseDouble(nilai));
        } catch (Exception e) {
            return nilai;
        }
    }

    static int kolomDariRujukan(String rujukan) {
        int kolom = 0;
        for (int i = 0; i < rujukan.length(); i++) {
            char c = Character.toUpperCase(rujukan.charAt(i));
            if (c < 'A' || c > 'Z') break;
            kolom = kolom * 26 + (c - 'A' + 1);
        }
        return Math.max(0, kolom - 1);
    }

    static String namaKolom(int kolom) {
        StringBuilder sb = new StringBuilder();
        int k = kolom + 1;
        while (k > 0) {
            int sisa = (k - 1) % 26;
            sb.insert(0, (char) ('A' + sisa));
            k = (k - 1) / 26;
        }
        return sb.toString();
    }

    // ===== PPTX =====

    static String bacaPptx(Map<String, byte[]> isi) throws Exception {
        Map<String, String> rels = MesinDokumenKantor.relasi(isi,
                "ppt/_rels/presentation.xml.rels", "ppt/");
        List<String> slide = new ArrayList<>();
        byte[] presentasi = isi.get("ppt/presentation.xml");
        if (presentasi != null) {
            MesinDokumenKantor.uraiXml(MesinDokumenUtil.utf8(presentasi), new MesinDokumenKantor.Penangan() {
                public void mulai(String lokal, String tag, boolean kosong) {
                    if (!lokal.equals("sldId")) return;
                    String id = MesinDokumenUtil.atributLokal(tag, "id");
                    String target = id == null ? null : rels.get(id);
                    if (target != null) slide.add(target);
                }
                public void teks(String teks) {}
                public void akhir(String lokal) {}
            });
        }
        if (slide.isEmpty())
            slide.addAll(MesinDokumenUtil.namaBerawalan(isi,
                    "ppt/slides/slide", ".xml"));
        StringBuilder sb = new StringBuilder();
        Set<String> disebut = new HashSet<>();
        int nomor = 0;
        for (String nama : slide) {
            if (!isi.containsKey(nama)) continue;
            nomor++;
            MesinDokumenUtil.tambahBagian(sb, "Slide " + nomor + ":\n"
                    + teksSlide(isi, nama, disebut));
            // Catatan pembicara lewat relasi slide.
            String namaRels = nama.replaceFirst("([^/]+)$", "_rels/$1.rels");
            Map<String, String> relsSlide = MesinDokumenKantor.relasi(isi, namaRels,
                    "ppt/slides/");
            for (String target : relsSlide.values())
                if (target.contains("notesSlide") && isi.containsKey(target)) {
                    String catatan = teksSlide(isi, target, disebut).trim();
                    // Buang nomor slide yang ikut terbaca di catatan.
                    if (!catatan.isEmpty())
                        MesinDokumenUtil.tambahBagian(sb,
                                "Catatan pembicara slide " + nomor + ":\n"
                                        + catatan);
                }
        }
        MesinDokumenKantor.daftarGambarSisa(sb, isi, "ppt/media/", disebut);
        return sb.toString();
    }

    private static String teksSlide(Map<String, byte[]> isi, String nama,
                                    Set<String> disebut) {
        String folder = nama.substring(0, nama.lastIndexOf('/') + 1);
        Map<String, String> rels = MesinDokumenKantor.relasi(isi,
                nama.replaceFirst("([^/]+)$", "_rels/$1.rels"), folder);
        StringBuilder sb = new StringBuilder();
        StringBuilder paragraf = new StringBuilder();
        boolean[] dalamT = {false};
        int[] dalamSel = {0};
        boolean[] selPertama = {true};
        String[] altGambar = {null};
        MesinDokumenKantor.uraiXml(MesinDokumenUtil.utf8(isi.get(nama)), new MesinDokumenKantor.Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                switch (lokal) {
                    case "p":
                        paragraf.setLength(0);
                        break;
                    case "t":
                        dalamT[0] = true;
                        break;
                    case "br":
                        paragraf.append('\n');
                        break;
                    case "tr":
                        selPertama[0] = true;
                        break;
                    case "tc":
                        dalamSel[0]++;
                        if (!selPertama[0]) sb.append('\t');
                        selPertama[0] = false;
                        break;
                    case "cNvPr": {
                        String descr = MesinDokumenUtil.atribut(tag, "descr");
                        String namaGambar = MesinDokumenUtil.atribut(tag,
                                "name");
                        altGambar[0] = descr != null ? descr : namaGambar;
                        break;
                    }
                    case "blip": {
                        String id = MesinDokumenUtil.atributLokal(tag, "embed");
                        sb.append('\n').append(MesinDokumenKantor.keteranganGambarRelasi(isi,
                                rels, id, altGambar[0], disebut)).append('\n');
                        altGambar[0] = null;
                        break;
                    }
                    default: break;
                }
            }
            public void teks(String teks) {
                if (dalamT[0]) paragraf.append(teks);
            }
            public void akhir(String lokal) {
                switch (lokal) {
                    case "t":
                        dalamT[0] = false;
                        break;
                    case "p": {
                        String isiParagraf = paragraf.toString().trim();
                        if (!isiParagraf.isEmpty()) {
                            if (dalamSel[0] > 0) {
                                if (sb.length() > 0
                                        && sb.charAt(sb.length() - 1) != '\t'
                                        && sb.charAt(sb.length() - 1) != '\n')
                                    sb.append(' ');
                                sb.append(isiParagraf);
                            } else {
                                sb.append(isiParagraf).append('\n');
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
                    default: break;
                }
            }
        });
        return sb.toString();
    }
}
