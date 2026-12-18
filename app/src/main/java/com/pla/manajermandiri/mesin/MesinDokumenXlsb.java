package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Pembaca XLSB (Excel biner BIFF12) tulisan sendiri: paket OPC,
 * workbook.bin, sharedStrings.bin, dan worksheet .bin. Sel angka,
 * teks, boolean, galat, dan formula (token Ptg diuraikan kembali
 * jadi teks formula) ditampilkan bersama hasil simpanan. Nama
 * terdefinisi (BrtName) ditampilkan dan dipakai menguraikan
 * PtgName, termasuk fungsi masa depan _xlfn. Gambar tertanam di
 * xl/media disebut apa adanya.
 */
final class MesinDokumenXlsb {
    private MesinDokumenXlsb() {}

    static final class Rekaman {
        int jenis, mulai, panjang;
    }

    static String baca(byte[] data) throws Exception {
        if (MesinDokumenUtil.kepalaOle(data))
            throw new Exception("dokumen XLSB terkunci/berkatasandi "
                    + "(paket OLE terenkripsi); isi tidak bisa dibaca "
                    + "tanpa kata sandi");
        if (!MesinDokumenUtil.kepalaZip(data))
            throw new Exception("paket XLSB tidak terbaca");
        Map<String, byte[]> isi = MesinDokumenUtil.bacaZip(data);
        List<String> bersama = stringBersama(isi.get("xl/sharedStrings.bin"));
        Map<String, String> rels = MesinDokumenKantor.relasi(isi,
                "xl/_rels/workbook.bin.rels", "xl/");
        List<String[]> lembar = new ArrayList<>();
        byte[] buku = isi.get("xl/workbook.bin");
        if (buku != null) {
            for (Rekaman r : rekaman(buku)) {
                if (r.jenis != 156) continue; // BrtBundleSh
                int p = r.mulai + 8;
                String idRel = bacaStringNullable(buku, p);
                p += 4 + (idRel == null ? 0 : idRel.length() * 2);
                String nama = bacaString(buku, p);
                String target = idRel == null ? null : rels.get(idRel);
                lembar.add(new String[]{nama == null ? "Lembar" : nama,
                        target});
            }
        }
        if (lembar.isEmpty())
            for (String nama : MesinDokumenUtil.namaBerawalan(isi,
                    "xl/worksheets/sheet", ".bin"))
                lembar.add(new String[]{nama, nama});
        List<String> namaLembar = new ArrayList<>();
        for (String[] l : lembar) namaLembar.add(l[0]);
        MesinDokumenXlsbLuar.Konteks luar =
                MesinDokumenXlsbLuar.bangun(isi, buku, rels, namaLembar);
        List<String[]> namaTerdefinisi = namaTerdefinisi(buku, luar);
        List<String> namaSaja = new ArrayList<>();
        for (String[] n : namaTerdefinisi) namaSaja.add(n[0]);
        StringBuilder sb = new StringBuilder();
        for (String[] l : lembar) {
            if (l[1] == null || !isi.containsKey(l[1])) continue;
            MesinDokumenUtil.tambahBagian(sb, "Lembar: " + l[0] + "\n"
                    + teksLembar(isi.get(l[1]), bersama, namaSaja, luar));
        }
        if (!namaTerdefinisi.isEmpty()) {
            StringBuilder daftar = new StringBuilder(
                    "Nama terdefinisi:\n");
            for (String[] n : namaTerdefinisi) {
                daftar.append("- ").append(n[0]);
                if (n[0].startsWith("_xlfn."))
                    daftar.append(" (fungsi masa depan ")
                            .append(n[0].substring(6)).append(')');
                if (n[1] != null) daftar.append(" = ").append(n[1]);
                daftar.append('\n');
            }
            MesinDokumenUtil.tambahBagian(sb, daftar.toString());
        }
        MesinDokumenKantor.daftarGambarSisa(sb, isi, "xl/media/",
                new HashSet<>());
        String hasil = MesinDokumenUtil.rapikan(sb.toString());
        if (hasil.isEmpty())
            throw new Exception("isi lembar XLSB tidak ditemukan");
        return hasil;
    }

    /**
     * Nama terdefinisi dari BrtName (39) di workbook.bin:
     * bendera u32, chKey u8, itab i32, nama XLWideString, lalu
     * CellParsedFormula. Kembalikan [nama, teks formula] berurutan;
     * indeks PtgName 1-based menunjuk urutan ini.
     */
    private static List<String[]> namaTerdefinisi(byte[] buku,
            MesinDokumenXlsbLuar.Konteks luar) {
        List<String[]> hasil = new ArrayList<>();
        if (buku == null) return hasil;
        List<String> namaSaja = new ArrayList<>();
        List<int[]> posisiFormula = new ArrayList<>();
        for (Rekaman r : rekaman(buku)) {
            if (r.jenis != 39 || r.panjang < 13) continue;
            int p = r.mulai + 4 + 1 + 4;
            String nama = bacaString(buku, p);
            if (nama == null || nama.isEmpty()) continue;
            p += 4 + nama.length() * 2;
            namaSaja.add(nama);
            hasil.add(new String[]{nama, null});
            posisiFormula.add(new int[]{p, r.mulai + r.panjang});
        }
        for (int i = 0; i < hasil.size(); i++) {
            int p = posisiFormula.get(i)[0];
            int akhir = posisiFormula.get(i)[1];
            if (p + 4 > akhir) continue;
            int panjangToken = MesinDokumenUtil.le32(buku, p);
            if (panjangToken > 0 && p + 4 + panjangToken <= akhir)
                hasil.get(i)[1] = MesinDokumenXlsbFormula.uraikanPtg(
                        buku, p + 4, panjangToken, 0, 0, namaSaja, luar);
        }
        return hasil;
    }

    /** Daftar rekaman BIFF12: jenis varint 7-bit, panjang varint 7-bit. */
    static List<Rekaman> rekaman(byte[] d) {
        List<Rekaman> hasil = new ArrayList<>();
        int i = 0;
        while (i < d.length) {
            int[] pos = {i};
            int jenis = varint(d, pos, 2);
            int panjang = varint(d, pos, 4);
            if (jenis < 0 || panjang < 0 || pos[0] + panjang > d.length)
                break;
            Rekaman r = new Rekaman();
            r.jenis = jenis;
            r.mulai = pos[0];
            r.panjang = panjang;
            hasil.add(r);
            i = pos[0] + panjang;
        }
        return hasil;
    }

    private static int varint(byte[] d, int[] pos, int maksByte) {
        int nilai = 0, geser = 0;
        for (int k = 0; k < maksByte; k++) {
            if (pos[0] >= d.length) return -1;
            int b = d[pos[0]++] & 0xFF;
            nilai |= (b & 0x7F) << geser;
            geser += 7;
            if ((b & 0x80) == 0) return nilai;
        }
        return nilai;
    }

    /** XLWideString: u32 jumlah karakter lalu UTF-16LE. */
    static String bacaString(byte[] d, int pos) {
        if (pos + 4 > d.length) return null;
        int jumlah = MesinDokumenUtil.le32(d, pos);
        if (jumlah < 0 || pos + 4 + jumlah * 2 > d.length) return null;
        return new String(d, pos + 4, jumlah * 2, StandardCharsets.UTF_16LE);
    }

    static String bacaStringNullable(byte[] d, int pos) {
        if (pos + 4 > d.length) return null;
        if (MesinDokumenUtil.le32(d, pos) == -1) return null;
        return bacaString(d, pos);
    }

    static int panjangString(byte[] d, int pos) {
        if (pos + 4 > d.length) return 4;
        int jumlah = MesinDokumenUtil.le32(d, pos);
        return jumlah < 0 ? 4 : 4 + jumlah * 2;
    }

    /** sharedStrings.bin: BrtSSTItem berisi RichStr. */
    private static List<String> stringBersama(byte[] d) {
        List<String> hasil = new ArrayList<>();
        if (d == null) return hasil;
        for (Rekaman r : rekaman(d)) {
            if (r.jenis != 19) continue;
            // RichStr: 1 byte bendera (bit1 = format kaya,
            // bit2 = fonetik), lalu XLWideString.
            String s = bacaString(d, r.mulai + 1);
            hasil.add(s == null ? "" : s);
        }
        return hasil;
    }

    private static String teksLembar(byte[] d, List<String> bersama,
                                     List<String> namaTerdefinisi,
                                     MesinDokumenXlsbLuar.Konteks luar) {
        StringBuilder sb = new StringBuilder();
        List<String> gabungan = new ArrayList<>();
        Map<Integer, String> selBaris = new TreeMap<>();
        int barisKini = -1;
        for (Rekaman r : rekaman(d)) {
            switch (r.jenis) {
                case 0: { // BrtRowHdr
                    tulisBaris(sb, selBaris);
                    selBaris.clear();
                    barisKini = MesinDokumenUtil.le32(d, r.mulai);
                    break;
                }
                case 176: { // BrtMergeCell: rfx
                    if (r.panjang >= 16) {
                        int rw1 = MesinDokumenUtil.le32(d, r.mulai);
                        int rw2 = MesinDokumenUtil.le32(d, r.mulai + 4);
                        int col1 = MesinDokumenUtil.le32(d, r.mulai + 8);
                        int col2 = MesinDokumenUtil.le32(d, r.mulai + 12);
                        gabungan.add(MesinDokumenLembar.namaKolom(col1)
                                + (rw1 + 1) + ":"
                                + MesinDokumenLembar.namaKolom(col2)
                                + (rw2 + 1));
                    }
                    break;
                }
                case 1: case 2: case 3: case 4: case 5: case 6: case 7:
                case 8: case 9: case 10: case 11: case 62: {
                    if (r.panjang < 8) break;
                    int kolom = MesinDokumenUtil.le32(d, r.mulai);
                    String tampil = nilaiSel(d, r, bersama, barisKini, kolom,
                            namaTerdefinisi, luar);
                    if (tampil != null && !tampil.isEmpty())
                        selBaris.put(kolom, tampil);
                    break;
                }
                default:
                    break;
            }
        }
        tulisBaris(sb, selBaris);
        if (!gabungan.isEmpty())
            sb.append("Sel gabungan: ")
                    .append(String.join(", ", gabungan)).append('\n');
        return sb.toString();
    }

    private static void tulisBaris(StringBuilder sb,
                                   Map<Integer, String> selBaris) {
        if (selBaris.isEmpty()) return;
        int maks = 0;
        for (int k : selBaris.keySet()) maks = Math.max(maks, k);
        for (int k = 0; k <= maks; k++) {
            if (k > 0) sb.append('\t');
            sb.append(selBaris.getOrDefault(k, ""));
        }
        sb.append('\n');
    }

    private static String nilaiSel(byte[] d, Rekaman r, List<String> bersama,
                                   int baris, int kolom,
                                   List<String> namaTerdefinisi,
                                   MesinDokumenXlsbLuar.Konteks luar) {
        int p = r.mulai + 8;
        switch (r.jenis) {
            case 1:
                return "";
            case 2:
                return MesinDokumenUtil.angka(rkNumber(
                        MesinDokumenUtil.le32(d, p)));
            case 3:
            case 11:
                return namaGalat(d[p] & 0xFF);
            case 4:
                return d[p] != 0 ? "TRUE" : "FALSE";
            case 5:
                return MesinDokumenUtil.angka(Double.longBitsToDouble(
                        le64(d, p)));
            case 6: {
                String s = bacaString(d, p);
                return s == null ? "" : s;
            }
            case 7: {
                int indeks = MesinDokumenUtil.le32(d, p);
                return indeks >= 0 && indeks < bersama.size()
                        ? bersama.get(indeks) : "";
            }
            case 62: {
                // BrtCellRString: 1 byte bendera lalu string kaya.
                String s = bacaString(d, p + 1);
                return s == null ? "" : s;
            }
            case 8: { // BrtFmlaString
                String nilai = bacaString(d, p);
                int sesudah = p + panjangString(d, p) + 2;
                return gabungFormula(d, sesudah, r,
                        nilai == null ? "" : nilai, baris, kolom,
                        namaTerdefinisi, luar);
            }
            case 9: { // BrtFmlaNum
                String nilai = MesinDokumenUtil.angka(
                        Double.longBitsToDouble(le64(d, p)));
                return gabungFormula(d, p + 8 + 2, r, nilai, baris, kolom,
                        namaTerdefinisi, luar);
            }
            case 10: { // BrtFmlaBool: 1 byte nilai, 1 byte cadangan, bendera
                String nilai = d[p] != 0 ? "TRUE" : "FALSE";
                return gabungFormula(d, p + 2 + 2, r, nilai, baris, kolom,
                        namaTerdefinisi, luar);
            }
            default:
                return "";
        }
    }

    static long le64(byte[] d, int o) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (d[o + i] & 0xFFL);
        return v;
    }

    private static double rkNumber(int rk) {
        boolean bagi100 = (rk & 1) != 0;
        boolean bilanganBulat = (rk & 2) != 0;
        double nilai;
        if (bilanganBulat) {
            nilai = rk >> 2;
        } else {
            long bit = ((long) (rk & 0xFFFFFFFC)) << 32;
            nilai = Double.longBitsToDouble(bit);
        }
        return bagi100 ? nilai / 100.0 : nilai;
    }

    static String namaGalat(int kode) {
        switch (kode) {
            case 0: return "#NULL!";
            case 7: return "#DIV/0!";
            case 15: return "#VALUE!";
            case 23: return "#REF!";
            case 29: return "#NAME?";
            case 36: return "#NUM!";
            case 42: return "#N/A";
            case 43: return "#GETTING_DATA";
            default: return "#ERR" + kode;
        }
    }

    /** CellParsedFormula: u32 panjang token lalu token Ptg. */
    private static String gabungFormula(byte[] d, int pos, Rekaman r,
                                        String nilai, int baris, int kolom,
                                        List<String> namaTerdefinisi,
                                        MesinDokumenXlsbLuar.Konteks luar) {
        String formula = null;
        if (pos + 4 <= r.mulai + r.panjang) {
            int panjangToken = MesinDokumenUtil.le32(d, pos);
            if (panjangToken > 0
                    && pos + 4 + panjangToken <= r.mulai + r.panjang)
                formula = MesinDokumenXlsbFormula.uraikanPtg(d, pos + 4,
                        panjangToken, baris, kolom, namaTerdefinisi, luar);
        }
        if (formula == null) return nilai;
        return nilai.isEmpty() ? formula
                : formula + " (hasil: " + nilai + ")";
    }
}
