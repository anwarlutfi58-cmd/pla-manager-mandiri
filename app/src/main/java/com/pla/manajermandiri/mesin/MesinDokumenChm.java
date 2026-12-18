package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Pembaca CHM (Microsoft Compiled HTML Help) tulisan sendiri:
 * kepala ITSF, direktori ITSP/PMGL/PMGI, bagian tak terkompresi,
 * dan bagian MSCompressed yang dibuka dekoder LZX sendiri.
 * Halaman HTML diubah jadi teks dengan judul, paragraf, tabel,
 * tautan, dan gambar yang disebut apa adanya.
 */
final class MesinDokumenChm {
    private MesinDokumenChm() {}

    private static final class Entri {
        String nama;
        int bagian;
        long offset, panjang;
    }

    static String baca(byte[] data) throws Exception {
        if (data == null || data.length < 0x60
                || !cocok(data, 0, "ITSF"))
            throw new Exception("berkas CHM tidak diawali ITSF");
        long bagian0Offset = le64(data, 0x58);
        long direktoriOffset = le64(data, 0x48);
        long direktoriPanjang = le64(data, 0x50);
        if (direktoriOffset < 0 || direktoriOffset + 0x54 > data.length)
            throw new Exception("direktori CHM di luar berkas");
        int dir = (int) direktoriOffset;
        if (!cocok(data, dir, "ITSP"))
            throw new Exception("direktori CHM tidak diawali ITSP");
        int ukuranChunk = MesinDokumenUtil.le32(data, dir + 0x10);
        int chunkPertama = MesinDokumenUtil.le32(data, dir + 0x20);
        int chunkTerakhir = MesinDokumenUtil.le32(data, dir + 0x24);
        int jumlahChunk = MesinDokumenUtil.le32(data, dir + 0x2C);
        if (ukuranChunk <= 0 || ukuranChunk > 0x100000)
            throw new Exception("ukuran chunk direktori CHM tidak masuk akal");
        List<Entri> entri = new ArrayList<>();
        for (int c = 0; c < jumlahChunk; c++) {
            int mulai = dir + 0x54 + c * ukuranChunk;
            if (mulai + 8 > data.length) break;
            if (cocok(data, mulai, "PMGL"))
                bacaPmgl(data, mulai, ukuranChunk, entri);
            // PMGI hanya indeks; entri aslinya ada di PMGL.
        }
        if (entri.isEmpty())
            throw new Exception("direktori CHM kosong");
        Map<String, Entri> menurutNama = new LinkedHashMap<>();
        for (Entri e : entri) menurutNama.put(e.nama.toLowerCase(Locale.US), e);

        // Bagian terkompresi dibuka sekali bila ada berkas memakainya.
        byte[] isiTerkompresi = null;
        boolean perluTerkompresi = false;
        for (Entri e : entri) if (e.bagian == 1) perluTerkompresi = true;
        if (perluTerkompresi)
            isiTerkompresi = bukaMsCompressed(data, bagian0Offset, menurutNama);

        String judul = null;
        String halamanAwal = null;
        Entri sistem = menurutNama.get("/#system");
        if (sistem != null) {
            byte[] isiSistem = isiEntri(data, bagian0Offset, isiTerkompresi,
                    sistem);
            String[] info = bacaSistem(isiSistem);
            judul = info[0];
            halamanAwal = info[1];
        }

        // Daftar isi (.hhc) menentukan urutan halaman bila ada;
        // tanpa .hhc, halaman awal dulu lalu menurut nama.
        List<MesinDokumenChmIsi.EntriIsi> daftarIsi = new ArrayList<>();
        for (Entri e : entri) {
            if (!e.nama.toLowerCase(Locale.US).endsWith(".hhc")) continue;
            String folder = e.nama.contains("/")
                    ? e.nama.substring(0, e.nama.lastIndexOf('/') + 1) : "";
            byte[] isiHhc = isiEntri(data, bagian0Offset, isiTerkompresi, e);
            daftarIsi.addAll(MesinDokumenChmIsi.uraikan(
                    dekodeHtml(isiHhc), folder));
            if (!daftarIsi.isEmpty()) break;
        }
        List<Entri> halaman = new ArrayList<>();
        for (Entri e : entri) {
            String n = e.nama.toLowerCase(Locale.US);
            if (n.endsWith(".htm") || n.endsWith(".html") || n.endsWith(".xhtml"))
                halaman.add(e);
        }
        halaman.sort(Comparator.comparing(e -> e.nama.toLowerCase(Locale.US)));
        if (!daftarIsi.isEmpty()) {
            Map<String, Entri> halamanMenurutNama = new LinkedHashMap<>();
            for (Entri e : halaman)
                halamanMenurutNama.put(
                        e.nama.toLowerCase(Locale.US), e);
            List<Entri> terurut = new ArrayList<>();
            Set<String> sudah = new HashSet<>();
            for (MesinDokumenChmIsi.EntriIsi isi : daftarIsi) {
                if (isi.lokal == null) continue;
                String kunci = isi.lokal.toLowerCase(Locale.US);
                Entri e = halamanMenurutNama.get(kunci);
                if (e != null && sudah.add(kunci)) terurut.add(e);
            }
            for (Entri e : halaman)
                if (sudah.add(e.nama.toLowerCase(Locale.US)))
                    terurut.add(e);
            halaman = terurut;
        } else if (halamanAwal != null) {
            String awal = ("/" + halamanAwal).toLowerCase(Locale.US);
            halaman.sort((a, b) -> Boolean.compare(
                    !a.nama.toLowerCase(Locale.US).equals(awal),
                    !b.nama.toLowerCase(Locale.US).equals(awal)));
        }
        StringBuilder sb = new StringBuilder();
        if (judul != null && !judul.isEmpty())
            sb.append("Judul: ").append(judul).append("\n\n");
        if (!daftarIsi.isEmpty()) {
            sb.append("Daftar isi:\n");
            for (MesinDokumenChmIsi.EntriIsi isi : daftarIsi) {
                for (int k = 0; k < isi.tingkat; k++) sb.append("> ");
                sb.append("- ").append(isi.nama);
                if (isi.lokal != null)
                    sb.append(" (").append(isi.lokal).append(')');
                sb.append('\n');
            }
            sb.append('\n');
        }
        Set<String> gambarDisebut = new HashSet<>();
        for (Entri e : halaman) {
            byte[] isi = isiEntri(data, bagian0Offset, isiTerkompresi, e);
            String html = dekodeHtml(isi);
            MesinDokumenUtil.tambahBagian(sb,
                    "Halaman: " + e.nama + "\n" + htmlKeTeks(html, menurutNama,
                            data, bagian0Offset, isiTerkompresi,
                            gambarDisebut));
        }
        // Gambar tertanam yang belum disebut dari halaman mana pun.
        StringBuilder gambar = new StringBuilder();
        for (Entri e : entri) {
            String n = e.nama.toLowerCase(Locale.US);
            if ((n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                    || n.endsWith(".gif") || n.endsWith(".bmp"))
                    && gambarDisebut.add(n)) {
                byte[] isi = isiEntri(data, bagian0Offset, isiTerkompresi, e);
                gambar.append(MesinDokumenUtil.keteranganGambar(
                        e.nama, isi, null)).append('\n');
            }
        }
        if (gambar.length() > 0)
            MesinDokumenUtil.tambahBagian(sb,
                    "Gambar tertanam:\n" + gambar.toString().trim());
        String hasil = MesinDokumenUtil.rapikan(sb.toString());
        if (hasil.isEmpty())
            throw new Exception("halaman CHM tidak ditemukan");
        return hasil;
    }

    private static boolean cocok(byte[] d, int o, String s) {
        if (o + s.length() > d.length) return false;
        for (int i = 0; i < s.length(); i++)
            if (d[o + i] != (byte) s.charAt(i)) return false;
        return true;
    }

    private static long le64(byte[] d, int o) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (d[o + i] & 0xFFL);
        return v;
    }

    private static void bacaPmgl(byte[] data, int mulai, int ukuranChunk,
                                 List<Entri> entri) {
        int bebas = MesinDokumenUtil.le32(data, mulai + 4);
        int i = mulai + 20;
        int akhir = mulai + ukuranChunk - bebas;
        if (akhir > data.length) akhir = data.length;
        while (i < akhir) {
            int panjangNama = data[i++] & 0xFF;
            if (panjangNama == 0 || i + panjangNama > akhir) break;
            Entri e = new Entri();
            e.nama = new String(data, i, panjangNama, StandardCharsets.UTF_8);
            i += panjangNama;
            long[] nilai = new long[3];
            for (int k = 0; k < 3; k++) {
                long v = 0;
                int b;
                do {
                    if (i >= akhir) break;
                    b = data[i++] & 0xFF;
                    v = (v << 7) | (b & 0x7F);
                } while ((b & 0x80) != 0);
                nilai[k] = v;
            }
            e.bagian = (int) nilai[0];
            e.offset = nilai[1];
            e.panjang = nilai[2];
            entri.add(e);
        }
    }

    private static byte[] isiEntri(byte[] data, long bagian0Offset,
                                   byte[] isiTerkompresi, Entri e)
            throws Exception {
        byte[] sumber;
        long dasar;
        if (e.bagian == 0) {
            sumber = data;
            dasar = bagian0Offset;
        } else if (e.bagian == 1 && isiTerkompresi != null) {
            sumber = isiTerkompresi;
            dasar = 0;
        } else {
            throw new Exception("bagian CHM " + e.bagian
                    + " tidak dikenal untuk " + e.nama);
        }
        long mulai = dasar + e.offset;
        if (mulai < 0 || mulai + e.panjang > sumber.length)
            throw new Exception("isi " + e.nama + " di luar berkas CHM");
        return Arrays.copyOfRange(sumber, (int) mulai,
                (int) (mulai + e.panjang));
    }

    /** Buka bagian MSCompressed memakai ControlData/SpanInfo/Content. */
    private static byte[] bukaMsCompressed(byte[] data, long bagian0Offset,
                                           Map<String, Entri> menurutNama)
            throws Exception {
        String awalan = "::dataspace/storage/mscompressed/";
        Entri kontrol = menurutNama.get(awalan + "controldata");
        Entri isi = menurutNama.get(awalan + "content");
        Entri rentang = menurutNama.get(awalan + "spaninfo");
        if (kontrol == null || isi == null)
            throw new Exception("data MSCompressed CHM tidak lengkap");
        byte[] kontrolByte = isiEntri(data, bagian0Offset, null, kontrol);
        if (kontrolByte.length < 24 || !cocok(kontrolByte, 4, "LZXC"))
            throw new Exception("ControlData CHM bukan LZX");
        int intervalResetBlok = MesinDokumenUtil.le32(kontrolByte, 12);
        int jendelaBlok = MesinDokumenUtil.le32(kontrolByte, 16);
        int bitJendela = 15;
        while ((1 << (bitJendela - 15)) < jendelaBlok && bitJendela < 21)
            bitJendela++;
        long ukuranHasil = -1;
        if (rentang != null) {
            byte[] rentangByte = isiEntri(data, bagian0Offset, null, rentang);
            if (rentangByte.length >= 8) ukuranHasil = le64(rentangByte, 0);
        }
        if (ukuranHasil <= 0 || ukuranHasil > 256 * 1024 * 1024)
            throw new Exception("ukuran isi CHM terkompresi tidak masuk akal");
        byte[] terkompresi = isiEntri(data, bagian0Offset, null, isi);
        long[] offsetReset = offsetReset(data, bagian0Offset, menurutNama,
                intervalResetBlok * 0x8000, terkompresi.length);
        return MesinLzx.dekompresi(terkompresi, bitJendela,
                intervalResetBlok * 0x8000, (int) ukuranHasil, offsetReset);
    }

    /**
     * ResetTable: kepala (versi, jumlah entri, ukuran entri, ukuran
     * kepala, ukuran hasil, ukuran terkompresi, ukuran blok), lalu
     * offset terkompresi tiap blok hasil. Kembalikan offset tiap
     * interval reset, atau null bila tabel tidak ada/tidak masuk akal.
     */
    private static long[] offsetReset(byte[] data, long bagian0Offset,
                                      Map<String, Entri> menurutNama,
                                      int intervalReset, int panjangIsi) {
        try {
            Entri tabel = null;
            for (Map.Entry<String, Entri> e : menurutNama.entrySet())
                if (e.getKey().endsWith("/resettable")) tabel = e.getValue();
            if (tabel == null || intervalReset <= 0) return null;
            byte[] b = isiEntri(data, bagian0Offset, null, tabel);
            if (b.length < 40) return null;
            int jumlahEntri = MesinDokumenUtil.le32(b, 4);
            int ukuranEntri = MesinDokumenUtil.le32(b, 8);
            int ukuranKepala = MesinDokumenUtil.le32(b, 12);
            long ukuranBlok = le64(b, 32);
            if (jumlahEntri <= 0 || ukuranEntri != 8
                    || ukuranKepala < 40 || ukuranBlok <= 0
                    || ukuranKepala + (long) jumlahEntri * 8 > b.length)
                return null;
            int langkah = (int) Math.max(1, intervalReset / ukuranBlok);
            int jumlahReset = (jumlahEntri + langkah - 1) / langkah;
            long[] hasil = new long[jumlahReset];
            for (int i = 0; i < jumlahReset; i++) {
                int entriKe = Math.min(i * langkah, jumlahEntri - 1);
                hasil[i] = le64(b, ukuranKepala + entriKe * 8);
                if (hasil[i] < 0 || hasil[i] >= panjangIsi) return null;
                if (i > 0 && hasil[i] <= hasil[i - 1]) return null;
            }
            return hasil;
        } catch (Exception abaikan) {
            return null;
        }
    }

    /** /#SYSTEM: catatan u16 kode, u16 panjang, data. */
    private static String[] bacaSistem(byte[] isi) {
        String judul = null, awal = null;
        if (isi == null || isi.length < 4) return new String[]{null, null};
        int i = 4; // versi
        while (i + 4 <= isi.length) {
            int kode = MesinDokumenUtil.le16(isi, i);
            int panjang = MesinDokumenUtil.le16(isi, i + 2);
            i += 4;
            if (i + panjang > isi.length) break;
            String nilai = new String(isi, i, panjang,
                    StandardCharsets.UTF_8).replace("\0", "").trim();
            if (kode == 3) judul = nilai;
            else if (kode == 2) awal = nilai;
            i += panjang;
        }
        return new String[]{judul, awal};
    }

    private static String dekodeHtml(byte[] isi) {
        if (isi.length >= 2 && (isi[0] & 0xFF) == 0xFF
                && (isi[1] & 0xFF) == 0xFE)
            return new String(isi, StandardCharsets.UTF_16LE);
        return new String(isi, StandardCharsets.UTF_8);
    }

    /** HTML ke teks: judul, paragraf, daftar, tabel, tautan, gambar. */
    static String htmlKeTeks(String html, Map<String, Entri> menurutNama,
                             byte[] data, long bagian0Offset,
                             byte[] isiTerkompresi,
                             Set<String> gambarDisebut) {
        StringBuilder sb = new StringBuilder();
        String lewati = null;
        String tautanHref = null;
        int tautanMulai = -1;
        int i = 0;
        while (i < html.length()) {
            int lt = html.indexOf('<', i);
            if (lt < 0) {
                if (lewati == null)
                    sb.append(MesinDokumenUtil.entitas(html.substring(i)));
                break;
            }
            if (lt > i && lewati == null)
                sb.append(MesinDokumenUtil.entitas(html.substring(i, lt)));
            if (html.startsWith("<!--", lt)) {
                int akhir = html.indexOf("-->", lt);
                i = akhir < 0 ? html.length() : akhir + 3;
                continue;
            }
            int gt = html.indexOf('>', lt);
            if (gt < 0) break;
            String tag = html.substring(lt + 1, gt).trim();
            i = gt + 1;
            boolean tutup = tag.startsWith("/");
            String namaTag = tag.replaceFirst("^/", "").split("\\s")[0]
                    .toLowerCase(Locale.US);
            if (lewati != null) {
                if (tutup && namaTag.equals(lewati)) lewati = null;
                continue;
            }
            switch (namaTag) {
                case "script": case "style":
                    if (!tutup) lewati = namaTag;
                    break;
                case "title":
                    if (!tutup) sb.append("Judul halaman: ");
                    else sb.append('\n');
                    break;
                case "h1": case "h2": case "h3": case "h4": case "h5":
                case "h6":
                    sb.append('\n');
                    if (!tutup) sb.append("Judul ").append(namaTag.charAt(1))
                            .append(": ");
                    break;
                case "p": case "div": case "li": case "tr": case "br":
                case "table": case "ul": case "ol": case "blockquote":
                    sb.append('\n');
                    if (!tutup && namaTag.equals("li")) sb.append("- ");
                    break;
                case "td": case "th":
                    if (tutup) sb.append('\t');
                    break;
                case "a":
                    if (!tutup) {
                        tautanHref = MesinDokumenUtil.atribut(tag, "href");
                        tautanMulai = sb.length();
                    } else if (tautanHref != null
                            && !tautanHref.startsWith("#")) {
                        String teks = sb.substring(tautanMulai).trim();
                        if (!teks.isEmpty() && !teks.equals(tautanHref))
                            sb.append(" [tautan: ").append(tautanHref)
                                    .append(']');
                        tautanHref = null;
                    }
                    break;
                case "img":
                    if (!tutup) {
                        String src = MesinDokumenUtil.atribut(tag, "src");
                        String alt = MesinDokumenUtil.atribut(tag, "alt");
                        sb.append('\n').append(keteranganGambarChm(src, alt,
                                menurutNama, data, bagian0Offset,
                                isiTerkompresi, gambarDisebut)).append('\n');
                    }
                    break;
                default:
                    break;
            }
        }
        return MesinDokumenUtil.rapikan(sb.toString());
    }

    private static String keteranganGambarChm(String src, String alt,
                                              Map<String, Entri> menurutNama,
                                              byte[] data, long bagian0Offset,
                                              byte[] isiTerkompresi,
                                              Set<String> gambarDisebut) {
        if (src == null) return "[Gambar tanpa nama]";
        String kunci = ("/" + src.replace('\\', '/'))
                .toLowerCase(Locale.US);
        Entri e = menurutNama.get(kunci);
        if (e == null) e = menurutNama.get(src.toLowerCase(Locale.US));
        if (e == null)
            return MesinDokumenUtil.keteranganGambar(src, null, alt);
        gambarDisebut.add(e.nama.toLowerCase(Locale.US));
        try {
            byte[] isi = isiEntri(data, bagian0Offset, isiTerkompresi, e);
            return MesinDokumenUtil.keteranganGambar(e.nama, isi, alt);
        } catch (Exception gagal) {
            return MesinDokumenUtil.keteranganGambar(e.nama, null, alt);
        }
    }
}
