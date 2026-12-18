package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pembaca ODF (ODT/ODS/ODP) tulisan sendiri dengan tata letak
 * terbaca TalkBack: judul berlabel tingkat, daftar, tabel tab
 * menurut posisi kolom sebenarnya, gambar berlabel nama bingkai,
 * ukuran tampil, judul/deskripsi/keterangan, formula bersama
 * hasil simpanan, sel gabungan, baris/kolom berulang diringkas
 * apa adanya, dan nama/label terdefinisi disebut di akhir.
 * Dibuktikan terhadap ODS asli LibreOffice (sel berulang 16382,
 * draw:frame bernama, svg:desc, table:named-range).
 */
final class MesinDokumenOdf {
    private MesinDokumenOdf() {}

    private static final class Bingkai {
        String nama, lebar, tinggi, href, judul, deskripsi, keterangan;
    }

    private static final class Sel {
        int kolom;
        String teks;
    }

    static String baca(Map<String, byte[]> isi, String ext)
            throws Exception {
        byte[] konten = isi.get("content.xml");
        if (konten == null) throw new Exception("content.xml tidak ada");
        Set<String> disebut = new HashSet<>();
        StringBuilder sb = new StringBuilder();
        StringBuilder paragraf = new StringBuilder();
        String[] judulTingkat = {null};
        boolean[] daftar = {false};
        // Keadaan tabel/lembar.
        int[] dalamSel = {0};
        int[] kolomKini = {0};
        int[] barisKini = {0};
        int[] ulangBaris = {1};
        List<Sel> selBaris = new ArrayList<>();
        List<String> catatanBaris = new ArrayList<>();
        String[] formulaSel = {null};
        String[] nilaiSel = {null};
        int[] ulangSel = {1};
        int[] rentangKolom = {1};
        int[] rentangBaris = {1};
        boolean[] selTertutup = {false};
        StringBuilder sel = new StringBuilder();
        // Gambar dan anotasi.
        List<Bingkai> tumpukBingkai = new ArrayList<>();
        String[] tangkap = {null}; // "title"/"desc" di dalam bingkai
        StringBuilder tangkapTeks = new StringBuilder();
        boolean[] dalamAnotasi = {false};
        StringBuilder anotasi = new StringBuilder();
        List<String> namaLabel = new ArrayList<>();

        MesinDokumenKantor.uraiXml(MesinDokumenUtil.utf8(konten),
                new MesinDokumenKantor.Penangan() {
            public void mulai(String lokal, String tag, boolean kosong) {
                switch (lokal) {
                    case "h":
                        paragraf.setLength(0);
                        judulTingkat[0] = MesinDokumenUtil
                                .atributLokal(tag, "outline-level");
                        break;
                    case "p":
                        paragraf.setLength(0);
                        break;
                    case "list-item":
                        daftar[0] = true;
                        break;
                    case "table": {
                        String nama = MesinDokumenUtil
                                .atributLokal(tag, "name");
                        barisKini[0] = 0;
                        if (nama != null && (ext.startsWith("ods")
                                || ext.startsWith("ots")
                                || ext.startsWith("fods")))
                            sb.append("\nLembar: ").append(nama).append('\n');
                        break;
                    }
                    case "table-row":
                        kolomKini[0] = 0;
                        selBaris.clear();
                        catatanBaris.clear();
                        ulangBaris[0] = angkaAtribut(tag,
                                "number-rows-repeated", 1);
                        break;
                    case "table-cell":
                    case "covered-table-cell":
                        dalamSel[0]++;
                        sel.setLength(0);
                        selTertutup[0] = lokal.equals("covered-table-cell");
                        formulaSel[0] = MesinDokumenUtil
                                .atributLokal(tag, "formula");
                        nilaiSel[0] = MesinDokumenUtil
                                .atributLokal(tag, "value");
                        ulangSel[0] = angkaAtribut(tag,
                                "number-columns-repeated", 1);
                        rentangKolom[0] = angkaAtribut(tag,
                                "number-columns-spanned", 1);
                        rentangBaris[0] = angkaAtribut(tag,
                                "number-rows-spanned", 1);
                        break;
                    case "page": {
                        String nama = MesinDokumenUtil
                                .atributLokal(tag, "name");
                        sb.append("\nSlide: ")
                                .append(nama == null ? "" : nama)
                                .append('\n');
                        break;
                    }
                    case "frame": {
                        Bingkai b = new Bingkai();
                        b.nama = MesinDokumenUtil.atributLokal(tag, "name");
                        b.lebar = MesinDokumenUtil.atributLokal(tag, "width");
                        b.tinggi = MesinDokumenUtil
                                .atributLokal(tag, "height");
                        tumpukBingkai.add(b);
                        break;
                    }
                    case "image": {
                        String href = MesinDokumenUtil
                                .atributLokal(tag, "href");
                        if (href != null) {
                            disebut.add(href);
                            Bingkai b = bingkaiKini(tumpukBingkai);
                            if (b != null) b.href = href;
                            else catatanGambar(sb, catatanBaris, dalamSel,
                                    keteranganGambar(isi, null, href));
                        }
                        break;
                    }
                    case "title":
                    case "desc":
                        if (!tumpukBingkai.isEmpty()) {
                            tangkap[0] = lokal;
                            tangkapTeks.setLength(0);
                        }
                        break;
                    case "annotation":
                        dalamAnotasi[0] = true;
                        anotasi.setLength(0);
                        break;
                    case "named-range": {
                        String nama = MesinDokumenUtil
                                .atributLokal(tag, "name");
                        String alamat = MesinDokumenUtil
                                .atributLokal(tag, "cell-range-address");
                        if (nama != null)
                            namaLabel.add("- " + nama
                                    + (alamat == null ? ""
                                    : " = " + alamat));
                        break;
                    }
                    case "label-range": {
                        String label = MesinDokumenUtil.atributLokal(tag,
                                "label-cell-range-address");
                        String data = MesinDokumenUtil.atributLokal(tag,
                                "data-cell-range-address");
                        if (label != null)
                            namaLabel.add("- Label " + label
                                    + (data == null ? ""
                                    : " untuk data " + data));
                        break;
                    }
                    case "database-range": {
                        String nama = MesinDokumenUtil
                                .atributLokal(tag, "name");
                        String alamat = MesinDokumenUtil.atributLokal(tag,
                                "target-range-address");
                        if (nama != null)
                            namaLabel.add("- Rentang data " + nama
                                    + (alamat == null ? ""
                                    : " = " + alamat));
                        break;
                    }
                    case "line-break":
                        paragraf.append('\n');
                        break;
                    case "tab":
                        paragraf.append('\t');
                        break;
                    case "s":
                        paragraf.append(' ');
                        break;
                    default:
                        break;
                }
            }

            public void teks(String teks) {
                if (tangkap[0] != null) {
                    tangkapTeks.append(teks);
                    return;
                }
                if (dalamAnotasi[0]) {
                    anotasi.append(teks);
                    return;
                }
                paragraf.append(teks);
                Bingkai b = bingkaiKini(tumpukBingkai);
                if (dalamSel[0] > 0 && (b == null || b.href == null))
                    sel.append(teks);
            }

            public void akhir(String lokal) {
                switch (lokal) {
                    case "h": {
                        String t = paragraf.toString().trim();
                        if (!t.isEmpty())
                            sb.append("Judul ")
                                    .append(judulTingkat[0] == null ? "1"
                                            : judulTingkat[0])
                                    .append(": ").append(t).append('\n');
                        paragraf.setLength(0);
                        break;
                    }
                    case "p": {
                        String t = paragraf.toString().trim();
                        Bingkai b = bingkaiKini(tumpukBingkai);
                        if (!t.isEmpty() && b != null && b.href != null) {
                            // Keterangan gambar di dalam bingkai.
                            b.keterangan = b.keterangan == null ? t
                                    : b.keterangan + " " + t;
                        } else if (!t.isEmpty() && dalamSel[0] == 0
                                && !dalamAnotasi[0])
                            sb.append(daftar[0] ? "- " : "").append(t)
                                    .append('\n');
                        paragraf.setLength(0);
                        break;
                    }
                    case "list-item":
                        daftar[0] = false;
                        break;
                    case "frame": {
                        if (!tumpukBingkai.isEmpty()) {
                            Bingkai b = tumpukBingkai.remove(
                                    tumpukBingkai.size() - 1);
                            if (b.href != null)
                                catatanGambar(sb, catatanBaris, dalamSel,
                                        keteranganGambar(isi, b, b.href));
                        }
                        break;
                    }
                    case "title":
                    case "desc": {
                        Bingkai b = bingkaiKini(tumpukBingkai);
                        if (b != null && lokal.equals(tangkap[0])) {
                            String t = tangkapTeks.toString().trim();
                            if (lokal.equals("title")) b.judul = t;
                            else b.deskripsi = t;
                        }
                        tangkap[0] = null;
                        break;
                    }
                    case "annotation": {
                        dalamAnotasi[0] = false;
                        String t = anotasi.toString().trim()
                                .replaceAll(" +", " ");
                        if (!t.isEmpty())
                            catatanGambar(sb, catatanBaris, dalamSel,
                                    "[Komentar: " + t + "]");
                        break;
                    }
                    case "table-row": {
                        tulisBaris(sb, selBaris);
                        for (String c : catatanBaris)
                            sb.append(c).append('\n');
                        catatanBaris.clear();
                        if (ulangBaris[0] > 1 && !selBaris.isEmpty())
                            sb.append("[Baris di atas berulang ")
                                    .append(ulangBaris[0])
                                    .append(" kali]\n");
                        barisKini[0] += Math.max(1, ulangBaris[0]);
                        break;
                    }
                    case "table-cell":
                    case "covered-table-cell": {
                        String t = selTertutup[0] ? ""
                                : sel.toString().trim();
                        if (formulaSel[0] != null && !selTertutup[0]) {
                            String f = formulaSel[0];
                            int titikDua = f.indexOf(':');
                            if (titikDua >= 0) f = f.substring(titikDua + 1);
                            if (!f.startsWith("=")) f = "=" + f;
                            String hasil = nilaiSel[0] != null
                                    ? nilaiSel[0] : t;
                            t = hasil.isEmpty() ? f
                                    : f + " (hasil: " + hasil + ")";
                        }
                        if (!t.isEmpty()) {
                            Sel s = new Sel();
                            s.kolom = kolomKini[0];
                            s.teks = t;
                            selBaris.add(s);
                            if (rentangKolom[0] > 1
                                    || rentangBaris[0] > 1)
                                catatanBaris.add("[Sel gabungan: "
                                        + MesinDokumenLembar.namaKolom(
                                                kolomKini[0])
                                        + (barisKini[0] + 1) + ":"
                                        + MesinDokumenLembar.namaKolom(
                                                kolomKini[0]
                                                + rentangKolom[0] - 1)
                                        + (barisKini[0] + rentangBaris[0])
                                        + "]");
                        }
                        kolomKini[0] += Math.max(1, ulangSel[0]);
                        dalamSel[0]--;
                        formulaSel[0] = null;
                        nilaiSel[0] = null;
                        break;
                    }
                    default:
                        break;
                }
            }
        });
        if (!namaLabel.isEmpty()) {
            sb.append("\nNama dan label terdefinisi:\n");
            for (String n : namaLabel) sb.append(n).append('\n');
        }
        MesinDokumenKantor.daftarGambarSisa(sb, isi, "Pictures/", disebut);
        return sb.toString();
    }

    private static Bingkai bingkaiKini(List<Bingkai> tumpuk) {
        return tumpuk.isEmpty() ? null : tumpuk.get(tumpuk.size() - 1);
    }

    /** Gambar/komentar di dalam sel ditunda sampai baris selesai. */
    private static void catatanGambar(StringBuilder sb,
                                      List<String> catatanBaris,
                                      int[] dalamSel, String catatan) {
        if (dalamSel[0] > 0) catatanBaris.add(catatan);
        else sb.append('\n').append(catatan).append('\n');
    }

    private static String keteranganGambar(Map<String, byte[]> isi,
                                           Bingkai b, String href) {
        String alt = b == null ? null
                : b.judul != null && !b.judul.isEmpty() ? b.judul
                : b.deskripsi;
        String dasar = MesinDokumenUtil.keteranganGambar(href,
                isi.get(href), alt);
        if (b == null) return dasar;
        StringBuilder sb = new StringBuilder("[Gambar: ");
        if (b.nama != null && !b.nama.isEmpty())
            sb.append(b.nama).append(", ");
        sb.append(dasar.substring("[Gambar: ".length(),
                dasar.length() - 1));
        if (b.lebar != null && b.tinggi != null)
            sb.append(", ukuran tampil ").append(b.lebar)
                    .append('×').append(b.tinggi);
        if (b.deskripsi != null && !b.deskripsi.isEmpty()
                && !b.deskripsi.equals(alt))
            sb.append(", deskripsi: ").append(b.deskripsi);
        if (b.keterangan != null && !b.keterangan.isEmpty())
            sb.append(", keterangan: ").append(b.keterangan);
        return sb.append(']').toString();
    }

    private static void tulisBaris(StringBuilder sb, List<Sel> selBaris) {
        if (selBaris.isEmpty()) return;
        int maks = 0;
        for (Sel s : selBaris) maks = Math.max(maks, s.kolom);
        String[] kolom = new String[maks + 1];
        for (int i = 0; i < kolom.length; i++) kolom[i] = "";
        for (Sel s : selBaris) kolom[s.kolom] = s.teks;
        sb.append(String.join("\t", kolom)).append('\n');
    }

    private static int angkaAtribut(String tag, String nama, int bawaan) {
        String v = MesinDokumenUtil.atributLokal(tag, nama);
        if (v == null) return bawaan;
        try {
            return Math.max(1, Integer.parseInt(v.trim()));
        } catch (Exception e) {
            return bawaan;
        }
    }
}
