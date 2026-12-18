package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

/**
 * Pembaca Apple Pages tulisan sendiri. Pages modern adalah paket ZIP
 * berisi Index/*.iwa (protobuf dibungkus Snappy dengan bingkai Apple),
 * Data/ gambar, dan kadang pratinjau PDF. Pages lama memakai
 * index.xml atau index.xml.gz. Bila pratinjau PDF ada, teksnya yang
 * dipakai karena paling lengkap; selain itu teks diekstrak dari IWA.
 * Dari IWA graf objeknya dibaca (MesinDokumenPagesIwa): urutan
 * dari body_storage dokumen, gaya judul paragraf, posisi/ukuran
 * objek tertanam dan melayang, storage lain berlabel jenisnya.
 * Bila graf tidak terbaca, ekstraksi string lama dipakai:
 * urutan Document/Storage, paragraf berulang dipertahankan,
 * U+FFFC disebut di tempatnya, baris bertab sebagai tabel.
 * Dokumen berpassword (.iwph) disebut terkunci apa adanya.
 */
final class MesinDokumenPages {
    private MesinDokumenPages() {}

    static String baca(byte[] data) throws Exception {
        if (MesinDokumenUtil.kepalaOle(data))
            throw new Exception("dokumen Pages terkunci/berkatasandi; "
                    + "isi tidak bisa dibaca tanpa kata sandi");
        if (!MesinDokumenUtil.kepalaZip(data))
            throw new Exception("paket Pages tidak terbaca");
        Map<String, byte[]> isi = MesinDokumenUtil.bacaZip(data);
        for (String nama : isi.keySet())
            if (nama.toLowerCase(Locale.ROOT).endsWith(".iwph"))
                throw new Exception("dokumen Pages terkunci/"
                        + "berkatasandi (kepala perlindungan .iwph); "
                        + "isi tidak bisa dibaca tanpa kata sandi");
        // Index.zip bersarang pada sebagian Pages.
        byte[] indexZip = isi.get("Index.zip");
        if (indexZip != null && MesinDokumenUtil.kepalaZip(indexZip))
            for (Map.Entry<String, byte[]> e
                    : MesinDokumenUtil.bacaZip(indexZip).entrySet())
                isi.putIfAbsent("Index/" + e.getKey(), e.getValue());

        StringBuilder sb = new StringBuilder();
        // Pratinjau PDF: snapshot lengkap dokumen.
        for (String nama : new String[]{"preview.pdf",
                "QuickLook/Preview.pdf", "QuickLook/preview.pdf"}) {
            byte[] pdf = isi.get(nama);
            if (pdf == null) continue;
            try {
                String teks = MesinBerkas.ekstrakTeksPdf(pdf);
                if (teks != null && !teks.trim().isEmpty()) {
                    sb.append(teks.trim()).append('\n');
                    break;
                }
            } catch (Exception abaikan) {
                // lanjut ke IWA
            }
        }
        if (sb.length() == 0) {
            String teksLama = teksIndexXml(isi);
            if (teksLama != null) sb.append(teksLama);
        }
        if (sb.length() == 0) {
            String teksIwa = teksIwa(isi);
            if (teksIwa != null) sb.append(teksIwa);
        }
        if (sb.length() == 0) {
            // Entri ada tetapi tidak terbaca: kemungkinan berkatasandi.
            boolean adaIwa = false;
            for (String nama : isi.keySet())
                if (nama.endsWith(".iwa")) adaIwa = true;
            if (adaIwa)
                throw new Exception("dokumen Pages kemungkinan "
                        + "terkunci/berkatasandi atau isi IWA tidak "
                        + "terbaca; teks tidak bisa dikeluarkan");
            throw new Exception("isi dokumen Pages tidak ditemukan");
        }
        // Gambar tertanam di Data/.
        Set<String> disebut = new HashSet<>();
        MesinDokumenKantor.daftarGambarSisa(sb, isi, "Data/", disebut);
        return MesinDokumenUtil.rapikan(sb.toString());
    }

    /** Pages lama: index.xml / index.xml.gz. */
    private static String teksIndexXml(Map<String, byte[]> isi) {
        byte[] xml = isi.get("index.xml");
        if (xml == null && isi.containsKey("index.xml.gz")) {
            try {
                ByteArrayOutputStream keluar = new ByteArrayOutputStream();
                try (GZIPInputStream gz = new GZIPInputStream(
                        new ByteArrayInputStream(isi.get("index.xml.gz")))) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = gz.read(buf)) > 0) keluar.write(buf, 0, n);
                }
                xml = keluar.toByteArray();
            } catch (IOException e) {
                return null;
            }
        }
        if (xml == null) return null;
        StringBuilder sb = new StringBuilder();
        MesinDokumenKantor.uraiXml(
                new String(xml, StandardCharsets.UTF_8),
                new MesinDokumenKantor.Penangan() {
                    public void mulai(String lokal, String tag,
                                      boolean kosong) {}
                    public void teks(String teks) {
                        sb.append(teks);
                    }
                    public void akhir(String lokal) {
                        if (lokal.equals("p") || lokal.equals("h")
                                || lokal.equals("li"))
                            sb.append('\n');
                    }
                });
        String teks = sb.toString();
        return teks.trim().isEmpty() ? null : teks;
    }

    /**
     * Ekstrak teks dari semua berkas Index/*.iwa. Urutan: Document,
     * lalu Storage (isi teks utama), lalu berkas lain menurut nama;
     * di dalam berkas, urutan string protobuf dipertahankan dan
     * paragraf yang sama berulang tidak dibuang.
     */
    private static String teksIwa(Map<String, byte[]> isi) {
        String graf = MesinDokumenPagesIwa.baca(isi);
        if (graf != null) return graf;
        List<String> namaIwa = new ArrayList<>();
        for (String nama : isi.keySet())
            if (nama.startsWith("Index/") && nama.endsWith(".iwa"))
                namaIwa.add(nama);
        Collections.sort(namaIwa, (a, b) -> {
            int pa = prioritasIwa(a), pb = prioritasIwa(b);
            return pa != pb ? Integer.compare(pa, pb) : a.compareTo(b);
        });
        List<String> baris = new ArrayList<>();
        for (String nama : namaIwa) {
            byte[] terbuka;
            try {
                terbuka = bukaIwa(isi.get(nama));
            } catch (Exception e) {
                continue;
            }
            List<String> string = new ArrayList<>();
            kumpulkanStringProtobuf(terbuka, 0, terbuka.length, 0, string);
            for (String s : string) tambahTeksIwa(baris, s);
        }
        if (baris.isEmpty()) return null;
        return String.join("\n", baris) + "\n";
    }

    private static int prioritasIwa(String nama) {
        String n = nama.toLowerCase(Locale.ROOT);
        if (n.contains("document")) return 0;
        if (n.contains("storage")) return 1;
        if (n.contains("table")) return 2;
        return 3;
    }

    /**
     * Satu string IWA bisa berisi banyak paragraf: pisah pada baris
     * baru/pemisah paragraf, penanda objek tertanam disebut di
     * tempatnya, dan baris bertab berkelompok diberi label tabel.
     */
    private static void tambahTeksIwa(List<String> baris, String s) {
        if (s == null) return;
        String[] potongan = s.split("[\n\r\u000b\u000c\u2028\u2029]", -1);
        boolean dalamTabel = false;
        for (String p : potongan) {
            String t = p.replace("\uFFFC",
                    "[objek tertanam: tabel/gambar]").trim();
            if (!tampakTeksDokumen(t) && !t.contains("[objek tertanam"))
                continue;
            boolean barisTabel = t.contains("\t");
            if (barisTabel && !dalamTabel) {
                baris.add("Tabel:");
                dalamTabel = true;
            } else if (!barisTabel) {
                dalamTabel = false;
            }
            baris.add(t);
        }
    }

    /** Saring string gaya/metadata/identifier dari protobuf IWA. */
    private static boolean tampakTeksDokumen(String s) {
        if (s.length() < 2) return false;
        int huruf = 0, spasi = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) huruf++;
            else if (c == ' ') spasi++;
            else if (c < 0x20 && c != '\n' && c != '\t' && c != '\r')
                return false;
        }
        if (huruf < 2) return false;
        // Identifier/gaya biasanya tanpa spasi dan penuh tanda hubung,
        // titik, atau garis bawah.
        if (spasi == 0 && (s.contains("-") || s.contains("_")
                || s.contains(".") || s.contains("/"))) return false;
        String rendah = s.toLowerCase(Locale.ROOT);
        for (String awalan : new String[]{"com.apple", "http://",
                "https://", "file://", "urn:", "uuid"})
            if (rendah.startsWith(awalan)) return false;
        return true;
    }

    /**
     * Bingkai IWA: [0x00][panjang payload 3 byte LE][blok
     * Snappy], [0x01][panjang][payload mentah], atau wadah
     * LZFSE utuh (magic bvx-/bvxn/bvx1/bvx2/bvx$) pada
     * komponen mode kolaborasi.
     */
    static byte[] bukaIwa(byte[] data) throws Exception {
        if (MesinDokumenPagesLzfse.apakahLzfse(data))
            return MesinDokumenPagesLzfse.buka(data);
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int i = 0;
        while (i + 4 <= data.length) {
            int tipe = data[i] & 0xFF;
            int panjang = (data[i + 1] & 0xFF)
                    | ((data[i + 2] & 0xFF) << 8)
                    | ((data[i + 3] & 0xFF) << 16);
            i += 4;
            if ((tipe != 0 && tipe != 1) || panjang < 0
                    || i + panjang > data.length)
                throw new Exception("bingkai IWA tidak terbaca");
            byte[] blok = Arrays.copyOfRange(data, i, i + panjang);
            i += panjang;
            byte[] hasil = tipe == 1 ? blok : bukaSnappy(blok);
            keluar.write(hasil, 0, hasil.length);
            if (keluar.size() > 128 * 1024 * 1024)
                throw new Exception("isi IWA terlalu besar");
        }
        return keluar.toByteArray();
    }

    /** Dekoder Snappy mentah tulisan sendiri. */
    static byte[] bukaSnappy(byte[] data) throws Exception {
        int[] pos = {0};
        long panjangHasil = varintProtobuf(data, pos, data.length);
        if (panjangHasil < 0 || panjangHasil > 128 * 1024 * 1024)
            throw new Exception("ukuran Snappy tidak masuk akal");
        byte[] hasil = new byte[(int) panjangHasil];
        int keluar = 0;
        while (pos[0] < data.length && keluar < hasil.length) {
            int tag = data[pos[0]++] & 0xFF;
            switch (tag & 3) {
                case 0: { // literal
                    int panjang = tag >>> 2;
                    if (panjang >= 60) {
                        int bytePanjang = panjang - 59;
                        if (pos[0] + bytePanjang > data.length)
                            throw new Exception("literal Snappy terpotong");
                        panjang = 0;
                        for (int k = 0; k < bytePanjang; k++)
                            panjang |= (data[pos[0]++] & 0xFF) << (8 * k);
                    }
                    panjang++;
                    if (pos[0] + panjang > data.length
                            || keluar + panjang > hasil.length)
                        throw new Exception("literal Snappy terpotong");
                    System.arraycopy(data, pos[0], hasil, keluar, panjang);
                    pos[0] += panjang;
                    keluar += panjang;
                    break;
                }
                case 1: { // salin offset 1 byte
                    if (pos[0] >= data.length)
                        throw new Exception("salinan Snappy terpotong");
                    int panjang = ((tag >>> 2) & 7) + 4;
                    int offset = ((tag & 0xE0) << 3) | (data[pos[0]++] & 0xFF);
                    keluar = salinSnappy(hasil, keluar, offset, panjang);
                    break;
                }
                case 2: { // salin offset 2 byte
                    if (pos[0] + 2 > data.length)
                        throw new Exception("salinan Snappy terpotong");
                    int panjang = (tag >>> 2) + 1;
                    int offset = MesinDokumenUtil.le16(data, pos[0]);
                    pos[0] += 2;
                    keluar = salinSnappy(hasil, keluar, offset, panjang);
                    break;
                }
                default: { // salin offset 4 byte
                    if (pos[0] + 4 > data.length)
                        throw new Exception("salinan Snappy terpotong");
                    int panjang = (tag >>> 2) + 1;
                    int offset = MesinDokumenUtil.le32(data, pos[0]);
                    pos[0] += 4;
                    keluar = salinSnappy(hasil, keluar, offset, panjang);
                    break;
                }
            }
        }
        if (keluar != hasil.length)
            throw new Exception("hasil Snappy tidak lengkap");
        return hasil;
    }

    private static int salinSnappy(byte[] hasil, int keluar, int offset,
                                   int panjang) throws Exception {
        if (offset <= 0 || offset > keluar
                || keluar + panjang > hasil.length)
            throw new Exception("offset Snappy tidak sah");
        for (int k = 0; k < panjang; k++) {
            hasil[keluar] = hasil[keluar - offset];
            keluar++;
        }
        return keluar;
    }

    private static long varintProtobuf(byte[] d, int[] pos, int akhir) {
        long nilai = 0;
        int geser = 0;
        while (pos[0] < akhir && geser < 64) {
            int b = d[pos[0]++] & 0xFF;
            nilai |= (long) (b & 0x7F) << geser;
            geser += 7;
            if ((b & 0x80) == 0) return nilai;
        }
        return -1;
    }

    /**
     * Jalan protobuf generik: kumpulkan field length-delimited yang
     * isinya UTF-8 sah; field yang bukan teks dicoba sebagai pesan
     * bersarang. ArchiveInfo diawali varint panjang pesan.
     */
    private static void kumpulkanStringProtobuf(byte[] d, int mulai,
                                                int akhir, int kedalaman,
                                                List<String> hasil) {
        if (kedalaman > 12 || hasil.size() > 20000) return;
        int[] pos = {mulai};
        // Lewati varint panjang ArchiveInfo di tingkat teratas bila ada.
        if (kedalaman == 0) {
            int simpan = pos[0];
            long panjang = varintProtobuf(d, pos, akhir);
            if (panjang <= 0 || pos[0] + panjang > akhir) pos[0] = simpan;
        }
        while (pos[0] < akhir) {
            long kunci = varintProtobuf(d, pos, akhir);
            if (kunci <= 0) return;
            int nomorField = (int) (kunci >>> 3);
            int jenisKawat = (int) (kunci & 7);
            if (nomorField == 0) return;
            switch (jenisKawat) {
                case 0: // varint
                    if (varintProtobuf(d, pos, akhir) < 0) return;
                    break;
                case 1: // 64-bit
                    pos[0] += 8;
                    break;
                case 5: // 32-bit
                    pos[0] += 4;
                    break;
                case 2: { // length-delimited
                    long panjang = varintProtobuf(d, pos, akhir);
                    if (panjang < 0 || pos[0] + panjang > akhir) return;
                    int awal = pos[0];
                    int ujung = awal + (int) panjang;
                    String teks = utf8Sah(d, awal, (int) panjang);
                    if (teks != null && tampakTeksDokumen(teks.trim()))
                        hasil.add(teks);
                    else
                        kumpulkanStringProtobuf(d, awal, ujung,
                                kedalaman + 1, hasil);
                    pos[0] = ujung;
                    break;
                }
                default:
                    return;
            }
            if (pos[0] > akhir) return;
        }
    }

    /** UTF-8 ketat; null bila bukan teks. */
    private static String utf8Sah(byte[] d, int mulai, int panjang) {
        if (panjang == 0) return null;
        try {
            java.nio.charset.CharsetDecoder dekoder =
                    StandardCharsets.UTF_8.newDecoder()
                            .onMalformedInput(
                                    java.nio.charset.CodingErrorAction.REPORT)
                            .onUnmappableCharacter(
                                    java.nio.charset.CodingErrorAction.REPORT);
            String s = dekoder.decode(
                    java.nio.ByteBuffer.wrap(d, mulai, panjang)).toString();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c < 0x20 && c != '\n' && c != '\t' && c != '\r')
                    return null;
            }
            return s;
        } catch (Exception e) {
            return null;
        }
    }
}
