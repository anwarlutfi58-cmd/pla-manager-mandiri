package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Konteks rujukan luar XLSB tulisan sendiri (MS-XLSB): tabel XTI
 * dari BrtExternSheet dan buku pendukungnya (BrtSupSelf,
 * BrtSupSame, BrtSupAddin, BrtSupBookSrc) di workbook.bin.
 * Buku luar diikuti lewat relasi ke bagian externalLink, lalu
 * nama lembar (BrtSupTabs), nama luar (BrtSupNameStart), dan
 * berkas tujuannya dibaca dari sana. Dipakai menguraikan
 * PtgRef3d/PtgArea3d/PtgNameX jadi nama lembar/berkas yang
 * sebenarnya; yang tidak terbaca disebut indeksnya apa adanya.
 */
final class MesinDokumenXlsbLuar {
    private MesinDokumenXlsbLuar() {}

    /** Satu buku pendukung (supporting link). */
    private static final class Sup {
        String jenis = "asing"; // sendiri, sama, tambahan, buku
        String berkas;          // nama berkas luar, bila buku
        final List<String> tab = new ArrayList<>();
        final List<String> nama = new ArrayList<>();
    }

    /** Satu entri XTI: buku pendukung + rentang lembar. */
    private static final class Xti {
        int sup, pertama, terakhir;
    }

    static final class Konteks {
        final List<String> namaLembar = new ArrayList<>();
        final List<Sup> sup = new ArrayList<>();
        final List<Xti> xti = new ArrayList<>();
        final List<String> namaPenampung = new ArrayList<>();

        private Xti xti(int ixti) {
            return ixti >= 0 && ixti < xti.size() ? xti.get(ixti) : null;
        }

        private Sup supDari(Xti x) {
            return x != null && x.sup >= 0 && x.sup < sup.size()
                    ? sup.get(x.sup) : null;
        }

        /**
         * Awalan rujukan 3D untuk ixti, misalnya "Harga!",
         * "Harga:Cadangan!", "'[luar.xlsx]DataLuar'!". Kosong
         * bila buku pendukungnya lembar yang sama; null bila
         * ixti tidak terbaca.
         */
        String awalan(int ixti) {
            Xti x = xti(ixti);
            Sup s = supDari(x);
            if (x == null || s == null) return null;
            switch (s.jenis) {
                case "sama":
                    return "";
                case "sendiri": {
                    String a = lembar(namaLembar, x.pertama);
                    String b = lembar(namaLembar, x.terakhir);
                    if (a == null) return null;
                    return kutip(a.equals(b) ? a : a + ":" + b) + "!";
                }
                case "buku": {
                    String a = lembar(s.tab, x.pertama);
                    String b = lembar(s.tab, x.terakhir);
                    String buku = s.berkas == null ? "" : "[" + s.berkas + "]";
                    String dalam = buku + (a == null ? ""
                            : a.equals(b) ? a : a + ":" + b);
                    return dalam.isEmpty() ? null : "'" + dalam
                            .replace("'", "''") + "'!";
                }
                default:
                    return null;
            }
        }

        /**
         * Nama luar PtgNameX: "'[luar.xlsx]'!NamaLuar" untuk buku
         * luar, nama fungsi tambahan apa adanya, atau null bila
         * tidak terbaca. Indeks nama 1-based.
         */
        String namaLuar(int ixti, int indeks) {
            Xti x = xti(ixti);
            Sup s = supDari(x);
            if (x == null || s == null || indeks < 1) return null;
            String nama = indeks <= s.nama.size()
                    ? s.nama.get(indeks - 1) : null;
            if (nama == null && indeks <= namaPenampung.size())
                nama = namaPenampung.get(indeks - 1);
            if (nama == null || nama.isEmpty()) return null;
            if (s.jenis.equals("buku") && s.berkas != null)
                return "'[" + s.berkas.replace("'", "''") + "]'!" + nama;
            return nama;
        }

        private static String lembar(List<String> daftar, int indeks) {
            return indeks >= 0 && indeks < daftar.size()
                    ? daftar.get(indeks) : null;
        }

        /** Kutip nama lembar bila mengandung tanda khusus. */
        private static String kutip(String nama) {
            boolean perlu = nama.isEmpty();
            for (int i = 0; i < nama.length() && !perlu; i++) {
                char c = nama.charAt(i);
                perlu = !(Character.isLetterOrDigit(c) || c == '_'
                        || c == '.' || c == ':');
            }
            if (!perlu && Character.isDigit(nama.charAt(0))) perlu = true;
            return perlu ? "'" + nama.replace("'", "''") + "'" : nama;
        }
    }

    /**
     * Bangun konteks dari workbook.bin dan paket OPC. namaLembar
     * adalah nama lembar buku ini berurutan (BrtBundleSh).
     */
    static Konteks bangun(Map<String, byte[]> isi, byte[] buku,
                          Map<String, String> relsBuku,
                          List<String> namaLembar) {
        Konteks k = new Konteks();
        k.namaLembar.addAll(namaLembar);
        if (buku == null) return k;
        for (MesinDokumenXlsb.Rekaman r : MesinDokumenXlsb.rekaman(buku)) {
            switch (r.jenis) {
                case 357: { // BrtSupSelf
                    Sup s = new Sup();
                    s.jenis = "sendiri";
                    k.sup.add(s);
                    break;
                }
                case 358: { // BrtSupSame
                    Sup s = new Sup();
                    s.jenis = "sama";
                    k.sup.add(s);
                    break;
                }
                case 667: { // BrtSupAddin
                    Sup s = new Sup();
                    s.jenis = "tambahan";
                    k.sup.add(s);
                    break;
                }
                case 355: { // BrtSupBookSrc: RelID bagian externalLink
                    Sup s = new Sup();
                    s.jenis = "buku";
                    String idRel = MesinDokumenXlsb.bacaString(buku,
                            r.mulai);
                    String bagian = idRel == null ? null
                            : relsBuku.get(idRel);
                    if (bagian != null && isi.containsKey(bagian))
                        bacaBagianLuar(isi, bagian, s);
                    k.sup.add(s);
                    break;
                }
                case 361: { // BrtPlaceholderName: nama fungsi tambahan
                    String nama = MesinDokumenXlsb.bacaString(buku,
                            r.mulai);
                    if (nama != null && !nama.isEmpty())
                        k.namaPenampung.add(nama);
                    break;
                }
                case 362: { // BrtExternSheet: cXti lalu XTI 12 byte
                    if (r.panjang < 4) break;
                    int jumlah = MesinDokumenUtil.le32(buku, r.mulai);
                    for (int i = 0; i < jumlah; i++) {
                        int p = r.mulai + 4 + i * 12;
                        if (p + 12 > r.mulai + r.panjang) break;
                        Xti x = new Xti();
                        x.sup = MesinDokumenUtil.le32(buku, p);
                        x.pertama = MesinDokumenUtil.le32(buku, p + 4);
                        x.terakhir = MesinDokumenUtil.le32(buku, p + 8);
                        k.xti.add(x);
                    }
                    break;
                }
                default:
                    break;
            }
        }
        return k;
    }

    /**
     * Bagian externalLink: BrtBeginSupBook (sbt u16, string1
     * RelID berkas luar, string2), BrtSupTabs nama lembar, dan
     * BrtSupNameStart nama luar berurutan.
     */
    private static void bacaBagianLuar(Map<String, byte[]> isi,
                                       String bagian, Sup s) {
        byte[] d = isi.get(bagian);
        int garis = bagian.lastIndexOf('/');
        String folder = garis < 0 ? "" : bagian.substring(0, garis + 1);
        String namaRels = folder + "_rels/"
                + bagian.substring(garis + 1) + ".rels";
        Map<String, String> rels = MesinDokumenKantor.relasi(isi,
                namaRels, folder);
        for (MesinDokumenXlsb.Rekaman r : MesinDokumenXlsb.rekaman(d)) {
            switch (r.jenis) {
                case 360: { // BrtBeginSupBook
                    if (r.panjang < 2) break;
                    int sbt = MesinDokumenUtil.le16(d, r.mulai);
                    String idRel = MesinDokumenXlsb.bacaStringNullable(
                            d, r.mulai + 2);
                    String target = idRel == null ? null
                            : rels.get(idRel);
                    if (target != null) s.berkas = namaBerkas(target);
                    else if (sbt != 0)
                        s.berkas = sbt == 1 ? "DDE" : "OLE";
                    break;
                }
                case 359: { // BrtSupTabs: cTab lalu XLWideString
                    if (r.panjang < 4) break;
                    int jumlah = MesinDokumenUtil.le32(d, r.mulai);
                    int p = r.mulai + 4;
                    for (int i = 0; i < jumlah && p < r.mulai + r.panjang;
                         i++) {
                        String nama = MesinDokumenXlsb.bacaString(d, p);
                        s.tab.add(nama == null ? "" : nama);
                        p += MesinDokumenXlsb.panjangString(d, p);
                    }
                    break;
                }
                case 577: { // BrtSupNameStart: XLNameWideString
                    String nama = MesinDokumenXlsb.bacaString(d, r.mulai);
                    if (nama != null) s.nama.add(nama);
                    break;
                }
                default:
                    break;
            }
        }
    }

    /** Nama berkas saja dari target relasi (boleh URL/path). */
    private static String namaBerkas(String target) {
        String t = target.replace('\\', '/');
        int garis = t.lastIndexOf('/');
        String nama = garis < 0 ? t : t.substring(garis + 1);
        try {
            nama = java.net.URLDecoder.decode(nama,
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception abaikan) {
            // Nama apa adanya bila persen-encoding rusak.
        }
        return nama;
    }
}
