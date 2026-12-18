package com.pla.manajermandiri.mesin;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Isi tabel Pages/Numbers IWA tulisan sendiri mengikuti skema
 * TST hasil rekayasa balik format: TableInfoArchive (6000)
 * field 2 menunjuk TableModelArchive (6001); model memberi
 * jumlah baris/kolom, nama, dan DataStore tertanam (field 4).
 * DataStore menunjuk TileStorage (field 3) berisi rujukan
 * Tile (6002), tabel string (field 4), tabel rumus
 * (field 6, FormulaArchive AST TSCE), dan tabel teks kaya
 * (field 17). Tile berisi TileRowInfo (field 5); bentuk
 * penyimpanan versi 5 memakai buffer sel (field 6) dan offset
 * kolom int16 little-endian (field 7, -1 berarti kosong,
 * field 8 menandai offset lebar dikali 4); buffer pra-BNC
 * versi lain di field 3/4 dicoba dengan tata letak masker
 * yang sama dan disebut apa adanya bila tidak terbaca.
 * Rekaman sel:
 * [versi][jenis][4 byte][petunjuk format u16][masker field
 * u32le][field menurut bit masker]. Angka memakai decimal128
 * khas iWork (tanda bit 7 byte 15, eksponen basis 10 bias
 * 0x1820, koefisien bilangan bulat 113 bit), tanggal detik
 * double sejak 2001-01-01 UTC, boolean/durasi double, string
 * dan teks kaya menurut kuncinya di TableDataList; sel
 * rumus menampilkan rumus AST-nya, nama fungsi berindeks
 * disebut nomornya karena tabel namanya tidak di berkas.
 */
final class MesinDokumenPagesTabel extends MesinDokumenPagesProtobuf {
    private MesinDokumenPagesTabel() {}

    // Bit masker field sel versi 5 dan lebar byte-nya, berurutan.
    private static final int[][] FIELD_SEL = {
            {0x00001, 16}, {0x00002, 8}, {0x00004, 8},
            {0x00008, 4}, {0x00010, 4}, {0x00020, 4},
            {0x00040, 4}, {0x00080, 4}, {0x00100, 4},
            {0x00200, 4}, {0x00400, 4}, {0x00800, 4},
            {0x01000, 4}, {0x02000, 4}, {0x04000, 4},
            {0x08000, 4}, {0x10000, 4}, {0x20000, 4},
            {0x40000, 4}};

    /**
     * Isi tabel sebagai baris bertab, atau null bila drawable
     * bukan tabel / modelnya tidak terbaca. Awalan newline agar
     * bisa ditempel sesudah keterangan objek tertanam.
     */
    static String isiTabel(Objek drawable, Map<Long, Objek> objek) {
        if (drawable == null || drawable.jenis != 6000) return null;
        Long idModel = rujukan(drawable, 2);
        Objek model = idModel == null ? null : objek.get(idModel);
        if (model == null || model.jenis != 6001) return null;
        long baris = varintBidang(model.bidang, 6, -1);
        long kolom = varintBidang(model.bidang, 7, -1);
        String nama = teksBidang(model.bidang, 8);
        List<Bidang> simpan = daftar(model.bidang, 4);
        if (simpan.isEmpty() || simpan.get(0).byteIsi == null)
            return keteranganKepala(nama, baris, kolom)
                    + "\n[isi tabel belum terbaca: DataStore tidak ada]";
        Map<Integer, List<Bidang>> dataStore = uraiBidang(
                simpan.get(0).byteIsi, 0, simpan.get(0).byteIsi.length);
        if (dataStore == null) return null;
        Map<Integer, String> string = tabelString(dataStore, 4, objek);
        Map<Integer, String> kaya = tabelTeksKaya(dataStore, objek);
        Map<Integer, String> rumus = MesinDokumenPagesRumus.tabelRumus(dataStore, objek);
        Map<Long, Map<Integer, String>> sel = new TreeMap<>();
        String catatan = bacaTile(dataStore, objek, string, kaya,
                rumus, sel);
        StringBuilder sb = new StringBuilder(
                keteranganKepala(nama, baris, kolom));
        if (catatan != null) sb.append('\n').append(catatan);
        long maksBaris = baris > 0 ? baris : 0;
        for (Long r : sel.keySet()) maksBaris = Math.max(maksBaris, r + 1);
        int maksKolom = kolom > 0 && kolom <= 10000 ? (int) kolom : 0;
        for (Map<Integer, String> isiBaris : sel.values())
            for (Integer c : isiBaris.keySet())
                maksKolom = Math.max(maksKolom, c + 1);
        for (long r = 0; r < maksBaris; r++) {
            Map<Integer, String> isiBaris = sel.getOrDefault(r,
                    Collections.emptyMap());
            sb.append('\n');
            for (int c = 0; c < maksKolom; c++) {
                if (c > 0) sb.append('\t');
                sb.append(isiBaris.getOrDefault(c, ""));
            }
        }
        return sb.toString();
    }

    private static String keteranganKepala(String nama, long baris,
                                           long kolom) {
        StringBuilder sb = new StringBuilder("\nTabel");
        if (nama != null && !nama.trim().isEmpty())
            sb.append(" \"").append(nama.trim()).append('"');
        if (baris > 0 && kolom > 0)
            sb.append(" (").append(baris).append(" baris \u00d7 ")
                    .append(kolom).append(" kolom)");
        return sb.append(':').toString();
    }

    /** Baca semua Tile; kembalikan catatan versi tak terbaca. */
    private static String bacaTile(Map<Integer, List<Bidang>> dataStore,
                                   Map<Long, Objek> objek,
                                   Map<Integer, String> string,
                                   Map<Integer, String> kaya,
                                   Map<Integer, String> rumus,
                                   Map<Long, Map<Integer, String>> sel) {
        List<Bidang> wadah = daftar(dataStore, 3);
        if (wadah.isEmpty() || wadah.get(0).byteIsi == null)
            return "[isi tabel belum terbaca: TileStorage tidak ada]";
        Map<Integer, List<Bidang>> tileStorage = uraiBidang(
                wadah.get(0).byteIsi, 0, wadah.get(0).byteIsi.length);
        if (tileStorage == null) return "[isi tabel belum terbaca]";
        long ukuranTile = varintBidang(tileStorage, 2, 256);
        if (ukuranTile <= 0 || ukuranTile > 100000) ukuranTile = 256;
        Set<Integer> versiLain = new TreeSet<>();
        for (Bidang entri : daftar(tileStorage, 1)) {
            if (entri.byteIsi == null) continue;
            Map<Integer, List<Bidang>> e = uraiBidang(entri.byteIsi, 0,
                    entri.byteIsi.length);
            long idTile = varintBidang(e, 1, 0);
            List<Bidang> ref = daftar(e, 2);
            Long idObjek = ref.isEmpty() || ref.get(0).byteIsi == null
                    ? null : rujukanDariByte(ref.get(0).byteIsi);
            Objek tile = idObjek == null ? null : objek.get(idObjek);
            if (tile == null || tile.jenis != 6002) continue;
            for (Bidang info : daftar(tile.bidang, 5)) {
                if (info.byteIsi == null) continue;
                Map<Integer, List<Bidang>> r = uraiBidang(info.byteIsi,
                        0, info.byteIsi.length);
                long versi = varintBidang(r, 5, 0);
                long baris = idTile * ukuranTile
                        + varintBidang(r, 1, 0);
                byte[] buffer = byteBidang(r, versi == 5 ? 6 : 3);
                byte[] offset = byteBidang(r, versi == 5 ? 7 : 4);
                if (buffer == null || offset == null) {
                    if (versi != 5) versiLain.add((int) versi);
                    continue;
                }
                boolean lebar = varintBidang(r, 8, 0) != 0;
                Map<Integer, String> isiBaris = sel.computeIfAbsent(
                        baris, k -> new TreeMap<>());
                int terbaca = 0;
                for (int c = 0; c < offset.length / 2; c++) {
                    int o = (short) ((offset[c * 2] & 0xFF)
                            | ((offset[c * 2 + 1] & 0xFF) << 8));
                    if (o < 0) continue;
                    if (lebar) o *= 4;
                    String nilai = nilaiSel(buffer, o, (int) versi,
                            string, kaya, rumus);
                    if (nilai != null) {
                        isiBaris.put(c, nilai);
                        terbaca++;
                    }
                }
                if (versi != 5 && terbaca == 0)
                    versiLain.add((int) versi);
            }
        }
        return versiLain.isEmpty() ? null
                : "[sebagian isi tabel versi penyimpanan " + versiLain
                + " belum didekode; yang tampil yang terbaca saja]";
    }

    /** Nilai satu rekaman sel pada offset buffer. */
    private static String nilaiSel(byte[] buffer, int o, int versi,
                                   Map<Integer, String> string,
                                   Map<Integer, String> kaya,
                                   Map<Integer, String> rumusPeta) {
        if (o < 0 || o + 12 > buffer.length
                || (buffer[o] & 0xFF) != versi)
            return null;
        int jenis = buffer[o + 1] & 0xFF;
        int masker = MesinDokumenUtil.le32(buffer, o + 8);
        int p = o + 12;
        String angka = null, tanggal = null, teks = null;
        Double ganda = null;
        String rumus = null;
        for (int[] field : FIELD_SEL) {
            if ((masker & field[0]) == 0) continue;
            if (p + field[1] > buffer.length) return null;
            switch (field[0]) {
                case 0x00001:
                    angka = decimal128(buffer, p);
                    break;
                case 0x00002:
                    ganda = Double.longBitsToDouble(le64(buffer, p));
                    break;
                case 0x00004:
                    tanggal = tanggal(Double.longBitsToDouble(
                            le64(buffer, p)));
                    break;
                case 0x00008:
                    teks = string.get(MesinDokumenUtil.le32(buffer, p));
                    break;
                case 0x00010:
                    teks = kaya.get(MesinDokumenUtil.le32(buffer, p));
                    break;
                case 0x00200:
                    rumus = rumusPeta.get(
                            MesinDokumenUtil.le32(buffer, p));
                    if (rumus == null) rumus = "[sel rumus]";
                    break;
                default:
                    break;
            }
            p += field[1];
        }
        String hasil = null;
        if (teks != null) hasil = teks;
        else if (angka != null) hasil = angka;
        else if (tanggal != null) hasil = tanggal;
        else if (ganda != null) {
            if (jenis == 6) hasil = ganda > 0 ? "TRUE" : "FALSE";
            else if (jenis == 7) hasil = durasi(ganda);
            else hasil = angkaGanda(ganda);
        } else if (jenis == 8) hasil = "[galat sel]";
        if (rumus != null && rumus.startsWith("="))
            return hasil == null ? rumus
                    : rumus + " (hasil: " + hasil + ")";
        if (hasil != null) return hasil;
        return rumus;
    }

    /** Decimal128 iWork: koefisien bulat kali 10 pangkat eksponen. */
    private static String decimal128(byte[] b, int o) {
        int byte14 = b[o + 14] & 0xFF;
        int byte15 = b[o + 15] & 0xFF;
        int eksponen = (((byte15 & 0x7F) << 7) | (byte14 >> 1)) - 0x1820;
        byte[] koefisien = new byte[15];
        koefisien[0] = (byte) (byte14 & 1);
        for (int i = 0; i < 14; i++) koefisien[1 + i] = b[o + 13 - i];
        BigInteger nilai = new BigInteger(1, koefisien);
        if (nilai.signum() == 0) return "0";
        BigDecimal hasil = new BigDecimal(nilai)
                .scaleByPowerOfTen(eksponen);
        if ((byte15 & 0x80) != 0) hasil = hasil.negate();
        return hasil.stripTrailingZeros().toPlainString();
    }

    private static String tanggal(double detik) {
        try {
            Instant saat = Instant.ofEpochSecond(978307200L
                    + (long) detik);
            return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    .withZone(ZoneOffset.UTC).format(saat) + " UTC";
        } catch (Exception e) {
            return "[tanggal " + detik + " detik sejak 2001]";
        }
    }

    private static String durasi(double detik) {
        long total = Math.round(detik);
        return String.format(Locale.US, "%d:%02d:%02d",
                total / 3600, (total % 3600) / 60, total % 60);
    }

    static String angkaGanda(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15)
            return Long.toString((long) v);
        return BigDecimal.valueOf(v).stripTrailingZeros()
                .toPlainString();
    }

    private static long le64(byte[] b, int o) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (b[o + i] & 0xFF);
        return v;
    }

    // ===== TableDataList string dan teks kaya =====

    /** Peta kunci ke string dari TableDataList pada field nomor. */
    private static Map<Integer, String> tabelString(
            Map<Integer, List<Bidang>> dataStore, int nomor,
            Map<Long, Objek> objek) {
        Map<Integer, String> hasil = new HashMap<>();
        Objek daftar = objekRujukan(dataStore, nomor, objek);
        if (daftar == null) return hasil;
        for (Bidang entri : daftar(daftar.bidang, 3)) {
            if (entri.byteIsi == null) continue;
            Map<Integer, List<Bidang>> e = uraiBidang(entri.byteIsi, 0,
                    entri.byteIsi.length);
            String s = teksBidang(e, 3);
            if (s != null)
                hasil.put((int) varintBidang(e, 1, -1), s);
        }
        return hasil;
    }

    /** Peta kunci teks kaya ke teks StorageArchive rujukannya. */
    private static Map<Integer, String> tabelTeksKaya(
            Map<Integer, List<Bidang>> dataStore,
            Map<Long, Objek> objek) {
        Map<Integer, String> hasil = new HashMap<>();
        Objek daftar = objekRujukan(dataStore, 17, objek);
        if (daftar == null) return hasil;
        for (Bidang entri : daftar(daftar.bidang, 3)) {
            if (entri.byteIsi == null) continue;
            Map<Integer, List<Bidang>> e = uraiBidang(entri.byteIsi, 0,
                    entri.byteIsi.length);
            Objek storage = objekRujukan(e, 9, objek);
            if (storage == null) storage = objekRujukan(e, 4, objek);
            if (storage == null || storage.jenis != 2001) continue;
            StringBuilder teks = new StringBuilder();
            for (Bidang b : daftar(storage.bidang, 3))
                if (b.byteIsi != null)
                    teks.append(new String(b.byteIsi,
                            StandardCharsets.UTF_8));
            hasil.put((int) varintBidang(e, 1, -1),
                    teks.toString().replace('\uFFFC', ' ').trim());
        }
        return hasil;
    }


    static Objek objekRujukan(
            Map<Integer, List<Bidang>> bidang, int nomor,
            Map<Long, Objek> objek) {
        List<Bidang> d = daftar(bidang, nomor);
        if (d.isEmpty() || d.get(0).byteIsi == null) return null;
        Long id = rujukanDariByte(d.get(0).byteIsi);
        return id == null ? null : objek.get(id);
    }

    static String teksBidang(Map<Integer, List<Bidang>> bidang,
                                     int nomor) {
        byte[] b = byteBidang(bidang, nomor);
        return b == null ? null : new String(b, StandardCharsets.UTF_8);
    }

    static byte[] byteBidang(Map<Integer, List<Bidang>> bidang,
                                     int nomor) {
        List<Bidang> d = daftar(bidang, nomor);
        return d.isEmpty() ? null : d.get(0).byteIsi;
    }
}
