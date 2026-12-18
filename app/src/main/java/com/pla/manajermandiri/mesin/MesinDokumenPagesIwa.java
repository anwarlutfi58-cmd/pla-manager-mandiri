package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Pembaca graf objek Pages IWA tulisan sendiri: ArchiveInfo/
 * MessageInfo diurai jadi peta identifier ke objek, lalu urutan
 * dibaca dari grafnya, bukan nama berkas. TP.DocumentArchive
 * (10000) menunjuk body_storage (field 4); TSWP.StorageArchive
 * (2001) memberi teks, tabel gaya paragraf (field 5), dan tabel
 * attachment (field 9) yang berjangkar pada U+FFFC. Nama gaya
 * dibaca dari ParagraphStyleArchive (2022) mengikuti parent-nya;
 * geometri objek tertanam dibaca dari rantai super DrawableArchive
 * (posisi/ukuran poin). Storage lain (kotak teks, kepala/kaki,
 * catatan kaki, sel) ditampilkan sesudah isi utama berlabel
 * jenisnya. Bila graf tidak terbaca, hasil null dan pemanggil
 * memakai ekstraksi string lama. Isi tabel dibaca lewat
 * TableModel/Tile (MesinDokumenPagesTabel) di tempat lampirannya.
 */
final class MesinDokumenPagesIwa
        extends MesinDokumenPagesProtobuf {
    private MesinDokumenPagesIwa() {}

    /** Teks dari graf IWA, atau null bila graf tidak terbaca. */
    static String baca(Map<String, byte[]> isi) {
        Map<Long, Objek> objek = new HashMap<>();
        List<String> namaIwa = new ArrayList<>();
        for (String nama : isi.keySet())
            if (nama.startsWith("Index/") && nama.endsWith(".iwa"))
                namaIwa.add(nama);
        Collections.sort(namaIwa);
        for (String nama : namaIwa) {
            try {
                bacaArsip(MesinDokumenPages.bukaIwa(isi.get(nama)), objek);
            } catch (Exception abaikan) {
                // Komponen rusak/LZFSE dilewati, sisanya tetap dibaca.
            }
        }
        Objek dokumen = null;
        for (Objek o : objek.values())
            if (o.jenis == 10000) { dokumen = o; break; }
        if (dokumen == null) return null;
        Long idIsi = rujukan(dokumen, 4);
        Objek isiUtama = idIsi == null ? null : objek.get(idIsi);
        if (isiUtama == null || isiUtama.jenis != 2001) return null;

        StringBuilder sb = new StringBuilder();
        String halaman = keteranganHalaman(dokumen);
        if (halaman != null) sb.append(halaman).append('\n');
        sb.append(teksStorage(isiUtama, objek));
        // Objek melayang menurut urutan rujukan floating/z-order.
        List<String> melayang = objekMelayang(dokumen, objek);
        if (!melayang.isEmpty()) {
            sb.append("Objek melayang:\n");
            for (String m : melayang) sb.append("- ").append(m)
                    .append('\n');
        }
        // Storage lain sesudah isi utama, berlabel jenisnya.
        List<Objek> lain = new ArrayList<>();
        for (Objek o : objek.values())
            if (o.jenis == 2001 && o.id != isiUtama.id) lain.add(o);
        lain.sort(Comparator
                .comparingInt((Objek o) -> urutanJenisStorage(o))
                .thenComparingLong(o -> o.id));
        for (Objek o : lain) {
            String teks = teksStorage(o, objek);
            if (teks.trim().isEmpty()) continue;
            sb.append('[').append(namaJenisStorage(o)).append("]\n")
                    .append(teks);
        }
        String hasil = sb.toString();
        return hasil.trim().isEmpty() ? null : hasil;
    }

    // ===== Arsip IWA =====

    private static void bacaArsip(byte[] aliran, Map<Long, Objek> objek) {
        int[] pos = {0};
        while (pos[0] < aliran.length) {
            long panjangInfo = varint(aliran, pos, aliran.length);
            if (panjangInfo <= 0 || pos[0] + panjangInfo > aliran.length)
                return;
            Map<Integer, List<Bidang>> info = uraiBidang(aliran, pos[0],
                    pos[0] + (int) panjangInfo);
            pos[0] += (int) panjangInfo;
            if (info == null) return;
            long id = varintBidang(info, 1, -1);
            for (Bidang infoPesan : daftar(info, 2)) {
                if (infoPesan.byteIsi == null) continue;
                Map<Integer, List<Bidang>> mi = uraiBidang(
                        infoPesan.byteIsi, 0, infoPesan.byteIsi.length);
                if (mi == null) continue;
                int jenis = (int) varintBidang(mi, 1, 0);
                int panjang = (int) varintBidang(mi, 3, 0);
                if (panjang < 0 || pos[0] + panjang > aliran.length)
                    return;
                if (id >= 0 && jenis != 0) {
                    Objek o = new Objek();
                    o.id = id;
                    o.jenis = jenis;
                    o.bidang = uraiBidang(aliran, pos[0],
                            pos[0] + panjang);
                    if (o.bidang != null) objek.put(id, o);
                }
                pos[0] += panjang;
            }
        }
    }

    // ===== Storage dan gaya =====

    private static String teksStorage(Objek storage,
                                      Map<Long, Objek> objek) {
        StringBuilder teks = new StringBuilder();
        for (Bidang b : daftar(storage.bidang, 3))
            if (b.byteIsi != null)
                teks.append(new String(b.byteIsi, StandardCharsets.UTF_8));
        String isi = teks.toString();
        Map<Integer, Long> gayaPada = tabelObjek(storage, 5);
        Map<Integer, Long> lampiranPada = tabelObjek(storage, 9);
        StringBuilder sb = new StringBuilder();
        boolean dalamTabel = false;
        int mulai = 0;
        while (mulai <= isi.length()) {
            int akhir = isi.indexOf('\n', mulai);
            if (akhir < 0) akhir = isi.length();
            String paragraf = isi.substring(mulai, akhir);
            String tampil = gantiJangkar(paragraf, mulai, lampiranPada,
                    objek).trim();
            if (!tampil.isEmpty()) {
                boolean barisTabel = tampil.contains("\t")
                        && !tampil.startsWith("[objek tertanam");
                if (barisTabel && !dalamTabel) {
                    sb.append("Tabel:\n");
                    dalamTabel = true;
                } else if (!barisTabel) {
                    dalamTabel = false;
                }
                String label = labelGaya(gayaPada, mulai, objek);
                if (label != null) sb.append(label).append(' ');
                sb.append(tampil).append('\n');
            }
            if (akhir >= isi.length()) break;
            mulai = akhir + 1;
        }
        return sb.toString();
    }

    /** Tabel atribut objek: indeks karakter ke identifier objek. */
    private static Map<Integer, Long> tabelObjek(Objek storage,
                                                 int nomorField) {
        Map<Integer, Long> hasil = new TreeMap<>();
        List<Bidang> tabel = daftar(storage.bidang, nomorField);
        if (tabel.isEmpty() || tabel.get(0).byteIsi == null) return hasil;
        Map<Integer, List<Bidang>> isiTabel = uraiBidang(
                tabel.get(0).byteIsi, 0, tabel.get(0).byteIsi.length);
        for (Bidang entri : daftar(isiTabel, 1)) {
            if (entri.byteIsi == null) continue;
            Map<Integer, List<Bidang>> e = uraiBidang(entri.byteIsi, 0,
                    entri.byteIsi.length);
            int indeks = (int) varintBidang(e, 1, -1);
            List<Bidang> ref = daftar(e, 2);
            if (indeks < 0) continue;
            hasil.put(indeks, ref.isEmpty() || ref.get(0).byteIsi == null
                    ? null : rujukanDariByte(ref.get(0).byteIsi));
        }
        return hasil;
    }

    /**
     * Label gaya paragraf pada posisi mulai. Entri tabel gaya
     * tanpa objek berarti gaya sama dengan paragraf sebelumnya,
     * jadi yang dipakai entri berobjek terakhir sampai posisi itu.
     */
    private static String labelGaya(Map<Integer, Long> gayaPada,
                                    int mulai, Map<Long, Objek> objek) {
        Long idGaya = null;
        for (Map.Entry<Integer, Long> e : gayaPada.entrySet()) {
            if (e.getKey() > mulai) break;
            if (e.getValue() != null) idGaya = e.getValue();
        }
        if (idGaya == null) return null;
        Objek gaya = objek.get(idGaya);
        if (gaya == null) return null;
        String nama = namaGaya(gaya, objek, 0);
        if (nama == null || nama.equalsIgnoreCase("Body")
                || nama.equalsIgnoreCase("Normal")) return null;
        String rata = rataParagraf(gaya);
        return "[Gaya: " + nama + (rata == null ? "" : ", " + rata) + "]";
    }

    /** Nama gaya dari super StyleArchive, mengikuti parent. */
    private static String namaGaya(Objek gaya, Map<Long, Objek> objek,
                                   int kedalaman) {
        if (gaya == null || kedalaman > 8) return null;
        List<Bidang> superBidang = daftar(gaya.bidang, 1);
        if (superBidang.isEmpty() || superBidang.get(0).byteIsi == null)
            return null;
        Map<Integer, List<Bidang>> inti = uraiBidang(
                superBidang.get(0).byteIsi, 0,
                superBidang.get(0).byteIsi.length);
        List<Bidang> nama = daftar(inti, 1);
        if (!nama.isEmpty() && nama.get(0).byteIsi != null) {
            String s = new String(nama.get(0).byteIsi,
                    StandardCharsets.UTF_8).trim();
            if (!s.isEmpty()) return s;
        }
        List<Bidang> parent = daftar(inti, 3);
        if (!parent.isEmpty() && parent.get(0).byteIsi != null) {
            Long idParent = rujukanDariByte(parent.get(0).byteIsi);
            if (idParent != null)
                return namaGaya(objek.get(idParent), objek, kedalaman + 1);
        }
        return null;
    }

    /** Perataan paragraf dari para_properties (field 12, alignment 1). */
    private static String rataParagraf(Objek gaya) {
        List<Bidang> sifat = daftar(gaya.bidang, 12);
        if (sifat.isEmpty() || sifat.get(0).byteIsi == null) return null;
        Map<Integer, List<Bidang>> isi = uraiBidang(sifat.get(0).byteIsi,
                0, sifat.get(0).byteIsi.length);
        long rata = varintBidang(isi, 1, -1);
        switch ((int) rata) {
            case 1: return "rata kanan";
            case 2: return "rata tengah";
            case 3: return "rata kiri-kanan";
            default: return null;
        }
    }

    /** Ganti U+FFFC/U+000E dengan keterangan objek di tempatnya. */
    private static String gantiJangkar(String paragraf, int mulai,
                                       Map<Integer, Long> lampiranPada,
                                       Map<Long, Objek> objek) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < paragraf.length(); i++) {
            char c = paragraf.charAt(i);
            if (c == '\uFFFC') {
                Long id = lampiranPada.get(mulai + i);
                sb.append(keteranganLampiran(
                        id == null ? null : objek.get(id), objek));
            } else if (c == '\u000E') {
                sb.append("[catatan kaki]");
            } else if (c == '\u2028' || c == '\u2029'
                    || c == '\u000B' || c == '\u000C') {
                sb.append('\n');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String keteranganLampiran(Objek lampiran,
                                             Map<Long, Objek> objek) {
        if (lampiran == null)
            return "[objek tertanam: tabel/gambar]";
        if (lampiran.jenis == 2004) { // TextualAttachmentArchive
            long jenis = varintBidang(lampiran.bidang, 2, -1);
            if (jenis == 0) return "[nomor halaman]";
            if (jenis == 1) return "[jumlah halaman]";
            if (jenis == 2) return "[tanda catatan kaki]";
            return "[lampiran teks]";
        }
        // DrawableAttachmentArchive { drawable = 1 } atau langsung
        // objek drawable/tabelnya.
        Objek drawable = lampiran;
        Long idDrawable = rujukan(lampiran, 1);
        if (idDrawable != null && objek.containsKey(idDrawable))
            drawable = objek.get(idDrawable);
        String jenis = drawable.jenis == 6000 ? "tabel"
                : "objek gambar/bentuk jenis " + drawable.jenis;
        String geometri = keteranganGeometri(drawable);
        String isi = MesinDokumenPagesTabel.isiTabel(drawable, objek);
        return "[objek tertanam: " + jenis
                + (geometri == null ? "" : ", " + geometri) + "]"
                + (isi == null ? "" : isi);
    }

    /**
     * Geometri dari rantai super field 1: DrawableArchive
     * geometry=1 { position=1 {x=1,y=2}, size=2 {width=1,height=2} }
     * dalam poin.
     */
    private static String keteranganGeometri(Objek drawable) {
        Map<Integer, List<Bidang>> kini = drawable.bidang;
        for (int kedalaman = 0; kedalaman < 5 && kini != null;
             kedalaman++) {
            List<Bidang> pertama = daftar(kini, 1);
            if (pertama.isEmpty() || pertama.get(0).byteIsi == null)
                return null;
            Map<Integer, List<Bidang>> dalam = uraiBidang(
                    pertama.get(0).byteIsi, 0,
                    pertama.get(0).byteIsi.length);
            Float[] posisi = titikAtauUkuran(dalam, 1);
            Float[] ukuran = titikAtauUkuran(dalam, 2);
            if (posisi != null && ukuran != null)
                return "posisi x " + angka(posisi[0]) + ", y "
                        + angka(posisi[1]) + " poin, ukuran "
                        + angka(ukuran[0]) + "\u00d7" + angka(ukuran[1])
                        + " poin";
            kini = dalam;
        }
        return null;
    }

    private static Float[] titikAtauUkuran(
            Map<Integer, List<Bidang>> bidang, int nomor) {
        List<Bidang> d = daftar(bidang, nomor);
        if (d.isEmpty() || d.get(0).byteIsi == null) return null;
        Map<Integer, List<Bidang>> isi = uraiBidang(d.get(0).byteIsi, 0,
                d.get(0).byteIsi.length);
        Float a = floatBidang(isi, 1);
        Float b = floatBidang(isi, 2);
        return a == null || b == null ? null : new Float[]{a, b};
    }

    private static String angka(float v) {
        return v == Math.rint(v) ? Integer.toString((int) v)
                : String.format(Locale.US, "%.1f", v);
    }

    // ===== Dokumen dan objek melayang =====

    private static String keteranganHalaman(Objek dokumen) {
        Float lebar = floatBidang(dokumen.bidang, 30);
        Float tinggi = floatBidang(dokumen.bidang, 31);
        if (lebar == null || tinggi == null) return null;
        StringBuilder sb = new StringBuilder("[Halaman: lebar ")
                .append(angka(lebar)).append(" poin, tinggi ")
                .append(angka(tinggi)).append(" poin");
        Float kiri = floatBidang(dokumen.bidang, 32);
        Float kanan = floatBidang(dokumen.bidang, 33);
        Float atas = floatBidang(dokumen.bidang, 34);
        Float bawah = floatBidang(dokumen.bidang, 35);
        if (kiri != null && kanan != null && atas != null
                && bawah != null)
            sb.append(", margin kiri ").append(angka(kiri))
                    .append(", kanan ").append(angka(kanan))
                    .append(", atas ").append(angka(atas))
                    .append(", bawah ").append(angka(bawah))
                    .append(" poin");
        return sb.append(']').toString();
    }

    /**
     * Objek melayang menurut urutan rujukan yang terbaca dari
     * floating_drawables (field 3) lalu drawables_zorder
     * (field 20); hanya yang geometrinya terbukti disebut.
     */
    private static List<String> objekMelayang(Objek dokumen,
                                              Map<Long, Objek> objek) {
        List<String> hasil = new ArrayList<>();
        Set<Long> sudah = new HashSet<>();
        for (int nomorField : new int[]{3, 20}) {
            Long id = rujukan(dokumen, nomorField);
            Objek wadah = id == null ? null : objek.get(id);
            if (wadah == null) continue;
            List<Long> rujukan = new ArrayList<>();
            kumpulkanRujukan(wadah.bidang, rujukan, 0);
            for (Long idObjek : rujukan) {
                if (!sudah.add(idObjek)) continue;
                Objek o = objek.get(idObjek);
                if (o == null || o.id == wadah.id) continue;
                String geometri = keteranganGeometri(o);
                if (geometri == null) continue;
                String jenis = o.jenis == 6000 ? "tabel"
                        : "objek gambar/bentuk jenis " + o.jenis;
                String isi = MesinDokumenPagesTabel.isiTabel(o, objek);
                hasil.add(jenis + ", " + geometri
                        + (isi == null ? "" : isi));
            }
        }
        return hasil;
    }

    /** Kumpulkan identifier rujukan dari pesan bersarang berurutan. */
    private static void kumpulkanRujukan(
            Map<Integer, List<Bidang>> bidang, List<Long> hasil,
            int kedalaman) {
        if (bidang == null || kedalaman > 6) return;
        List<Integer> nomor = new ArrayList<>(bidang.keySet());
        Collections.sort(nomor);
        for (int n : nomor) {
            for (Bidang b : bidang.get(n)) {
                if (b.byteIsi == null) continue;
                Long id = rujukanDariByte(b.byteIsi);
                Map<Integer, List<Bidang>> dalam = uraiBidang(b.byteIsi,
                        0, b.byteIsi.length);
                if (id != null && dalam != null && dalam.size() == 1
                        && dalam.containsKey(1)) {
                    hasil.add(id);
                } else {
                    kumpulkanRujukan(dalam, hasil, kedalaman + 1);
                }
            }
        }
    }

    private static int urutanJenisStorage(Objek o) {
        switch ((int) varintBidang(o.bidang, 1, 6)) {
            case 3: return 0; // kotak teks
            case 1: return 1; // kepala/kaki
            case 2: return 2; // catatan kaki
            case 4: return 3; // catatan
            case 5: return 4; // sel tabel
            case 7: return 5; // daftar isi
            default: return 6;
        }
    }

    private static String namaJenisStorage(Objek o) {
        switch ((int) varintBidang(o.bidang, 1, 6)) {
            case 0: return "Isi utama";
            case 1: return "Kepala/kaki halaman";
            case 2: return "Catatan kaki";
            case 3: return "Kotak teks";
            case 4: return "Catatan";
            case 5: return "Sel tabel";
            case 7: return "Daftar isi";
            default: return "Teks lain";
        }
    }
}
