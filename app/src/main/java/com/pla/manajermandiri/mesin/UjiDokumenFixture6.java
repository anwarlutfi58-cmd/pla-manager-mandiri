package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Fixture graf objek Pages IWA mengikuti skema hasil rekayasa
 * balik format IWA: ArchiveInfo/MessageInfo, TP.DocumentArchive
 * (10000) menunjuk body_storage, TSWP.StorageArchive (2001)
 * dengan tabel gaya paragraf dan attachment U+FFFC,
 * ParagraphStyleArchive (2022), geometri drawable, kotak teks,
 * kepala halaman, dan tabel TST TableInfo (6000) ->
 * TableModel (6001) -> DataStore/Tile (6002) penyimpanan
 * versi 5 dengan sel string, decimal128, boolean, tanggal,
 * teks kaya, dan rumus. Urutan arsip sengaja diacak: kotak teks
 * dan gaya muncul sebelum isi utama, jadi urutan benar hanya
 * bisa datang dari graf rujukan, bukan urutan berkas/arsip.
 */
final class UjiDokumenFixture6 {
    private UjiDokumenFixture6() {}

    private static byte[] gabung(byte[]... bagian) throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        for (byte[] b : bagian) keluar.write(b);
        return keluar.toByteArray();
    }

    private static byte[] varint(long v) {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        while (true) {
            int b = (int) (v & 0x7F);
            v >>>= 7;
            if (v != 0) keluar.write(b | 0x80);
            else { keluar.write(b); break; }
        }
        return keluar.toByteArray();
    }

    private static byte[] fieldVarint(int nomor, long nilai)
            throws Exception {
        return gabung(varint((nomor << 3)), varint(nilai));
    }

    private static byte[] fieldByte(int nomor, byte[] isi)
            throws Exception {
        return gabung(varint((nomor << 3) | 2), varint(isi.length), isi);
    }

    private static byte[] fieldString(int nomor, String s)
            throws Exception {
        return fieldByte(nomor, s.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] fieldFloat(int nomor, float nilai)
            throws Exception {
        int bit = Float.floatToIntBits(nilai);
        return gabung(varint((nomor << 3) | 5),
                new byte[]{(byte) bit, (byte) (bit >>> 8),
                        (byte) (bit >>> 16), (byte) (bit >>> 24)});
    }

    private static byte[] fieldDouble(int nomor, double nilai)
            throws Exception {
        long bit = Double.doubleToLongBits(nilai);
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (bit >>> (8 * i));
        return gabung(varint((nomor << 3) | 1), b);
    }

    /** TSP.Reference { identifier = 1 } sebagai isi field nomor. */
    private static byte[] fieldRujukan(int nomor, long id)
            throws Exception {
        return fieldByte(nomor, fieldVarint(1, id));
    }

    /** Satu arsip IWA: ArchiveInfo lalu payload. */
    private static byte[] arsip(long id, int jenis, byte[] payload)
            throws Exception {
        byte[] infoPesan = gabung(fieldVarint(1, jenis),
                fieldVarint(3, payload.length));
        byte[] info = gabung(fieldVarint(1, id),
                fieldByte(2, infoPesan));
        return gabung(varint(info.length), info, payload);
    }

    /** Bingkai IWA Snappy literal saja. */
    private static byte[] iwa(byte[]... arsip) throws Exception {
        ByteArrayOutputStream aliran = new ByteArrayOutputStream();
        for (byte[] a : arsip) aliran.write(a);
        byte[] isi = aliran.toByteArray();
        ByteArrayOutputStream blok = new ByteArrayOutputStream();
        blok.write(varint(isi.length));
        int n = isi.length;
        if (n <= 60) {
            blok.write((n - 1) << 2);
        } else if (n <= 256) {
            blok.write(60 << 2);
            blok.write(n - 1);
        } else {
            blok.write(61 << 2);
            blok.write((n - 1) & 0xFF);
            blok.write(((n - 1) >>> 8) & 0xFF);
        }
        blok.write(isi);
        byte[] isiBlok = blok.toByteArray();
        return gabung(new byte[]{0, (byte) isiBlok.length,
                (byte) (isiBlok.length >>> 8),
                (byte) (isiBlok.length >>> 16)}, isiBlok);
    }

    /** Entri ObjectAttributeTable; idObjek -1 berarti tanpa objek. */
    private static byte[] entriTabel(int indeks, long idObjek)
            throws Exception {
        byte[] entri = fieldVarint(1, indeks);
        if (idObjek >= 0) entri = gabung(entri, fieldRujukan(2, idObjek));
        return fieldByte(1, entri);
    }

    private static byte[] gayaParagraf(String nama, long idParent,
                                       int rata) throws Exception {
        ByteArrayOutputStream inti = new ByteArrayOutputStream();
        if (nama != null) {
            inti.write(fieldString(1, nama));
            inti.write(fieldString(2, "paragraph-style-uji"));
        }
        if (idParent >= 0) inti.write(fieldRujukan(3, idParent));
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write(fieldByte(1, inti.toByteArray()));
        if (rata >= 0)
            payload.write(fieldByte(12, fieldVarint(1, rata)));
        return payload.toByteArray();
    }

    /** Drawable dengan geometri posisi/ukuran poin. */
    private static byte[] drawable(float x, float y, float lebar,
                                   float tinggi) throws Exception {
        byte[] posisi = gabung(fieldFloat(1, x), fieldFloat(2, y));
        byte[] ukuran = gabung(fieldFloat(1, lebar),
                fieldFloat(2, tinggi));
        byte[] geometri = gabung(fieldByte(1, posisi),
                fieldByte(2, ukuran));
        byte[] inti = fieldByte(1, geometri);
        return fieldByte(1, inti);
    }


    /** Rekaman sel versi 5: kepala 12 byte lalu payload. */
    private static byte[] sel(int jenis, int masker, byte[] payload)
            throws Exception {
        return selVersi(5, jenis, masker, payload);
    }

    private static byte[] selVersi(int versi, int jenis, int masker,
                                   byte[] payload) throws Exception {
        byte[] kepala = new byte[12];
        kepala[0] = (byte) versi;
        kepala[1] = (byte) jenis;
        kepala[8] = (byte) masker;
        kepala[9] = (byte) (masker >>> 8);
        kepala[10] = (byte) (masker >>> 16);
        kepala[11] = (byte) (masker >>> 24);
        return gabung(kepala, payload);
    }

    private static byte[] le32(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8),
                (byte) (v >>> 16), (byte) (v >>> 24)};
    }

    private static byte[] le64(long v) {
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (v >>> (8 * i));
        return b;
    }

    /** Decimal128 iWork untuk bilangan bulat 5000. */
    private static byte[] decimal1285000() {
        byte[] b = new byte[16];
        b[0] = (byte) (5000 & 0xFF);
        b[1] = (byte) (5000 >>> 8);
        int eksponenBias = 0x1820;
        b[14] = (byte) ((eksponenBias & 0x7F) << 1);
        b[15] = (byte) (eksponenBias >>> 7);
        return b;
    }

    /** TileRowInfo versi 5 dari rekaman sel per kolom. */
    private static byte[] barisTile(int indeks, byte[]... selKolom)
            throws Exception {
        return barisTileVersi(indeks, 5, selKolom);
    }

    private static byte[] barisTileVersi(int indeks, int versi,
                                         byte[]... selKolom)
            throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        ByteArrayOutputStream offset = new ByteArrayOutputStream();
        for (byte[] sel : selKolom) {
            int o = sel == null ? -1 : buffer.size();
            offset.write(o & 0xFF);
            offset.write((o >>> 8) & 0xFF);
            if (sel != null) buffer.write(sel);
        }
        return fieldByte(5, gabung(fieldVarint(1, indeks),
                fieldVarint(2, selKolom.length),
                fieldVarint(5, versi),
                fieldByte(versi == 5 ? 6 : 3, buffer.toByteArray()),
                fieldByte(versi == 5 ? 7 : 4, offset.toByteArray())));
    }

    /** Entri TableDataList string. */
    private static byte[] entriString(int kunci, String teks)
            throws Exception {
        return fieldByte(3, gabung(fieldVarint(1, kunci),
                fieldVarint(2, 1), fieldString(3, teks)));
    }

    static byte[] pagesGraf() throws Exception {
        String teksIsi = "Judul Bos\nParagraf isi sambel.\n\uFFFC\n"
                + "Penutup tempe.";
        int indeksParagraf = teksIsi.indexOf("Paragraf");
        int indeksLampiran = teksIsi.indexOf('\uFFFC');
        int indeksPenutup = teksIsi.indexOf("Penutup");

        // Identifier: 1 dokumen, 10 isi, 11 kotak teks, 12 kepala,
        // 20 gaya judul, 21 gaya isi, 22 gaya anonim, 30 lampiran,
        // 31 tabel, 40 wadah melayang, 41 objek melayang.
        byte[] tabelGaya = gabung(
                entriTabel(0, 20),
                entriTabel(indeksParagraf, 21),
                entriTabel(indeksLampiran, -1),
                entriTabel(indeksPenutup, 22));
        byte[] tabelLampiran = entriTabel(indeksLampiran, 30);
        byte[] isiUtama = gabung(fieldVarint(1, 0),
                fieldString(3, teksIsi),
                fieldByte(5, tabelGaya),
                fieldByte(9, tabelLampiran));
        byte[] kotakTeks = gabung(fieldVarint(1, 3),
                fieldString(3, "Kotak teks sambel."));
        byte[] kepala = gabung(fieldVarint(1, 1),
                fieldString(3, "Kepala halaman Bos"));
        byte[] dokumen = gabung(fieldRujukan(3, 40),
                fieldRujukan(4, 10),
                fieldFloat(30, 612), fieldFloat(31, 792),
                fieldFloat(32, 72), fieldFloat(33, 72),
                fieldFloat(34, 72), fieldFloat(35, 72));
        byte[] wadahMelayang = fieldRujukan(1, 41);
        byte[] lampiran = fieldRujukan(1, 31);
        // Tabel TST: model 50, tile 51, daftar string 52,
        // daftar teks kaya 53, storage teks kaya 54.
        double detikTanggal = 819288000.0; // 2026-12-18 12:00 UTC
        byte[] tile = gabung(
                barisTile(0, sel(3, 0x8, le32(1)),
                        sel(3, 0x8, le32(2)), sel(3, 0x8, le32(4))),
                barisTile(1, sel(3, 0x8, le32(3)),
                        sel(2, 0x1, decimal1285000()),
                        sel(3, 0x10, le32(7))),
                barisTile(2, sel(6, 0x2,
                                le64(Double.doubleToLongBits(1.0))),
                        sel(5, 0x4, le64(Double.doubleToLongBits(
                                detikTanggal))),
                        sel(4, 0x200, le32(9))),
                barisTileVersi(3, 4,
                        selVersi(4, 3, 0x8, le32(3)), null, null));
        byte[] daftarString = gabung(fieldVarint(1, 1),
                fieldVarint(2, 5), entriString(1, "Nama"),
                entriString(2, "Harga"), entriString(3, "Tempe"),
                entriString(4, "Catatan"));
        byte[] daftarKaya = gabung(fieldVarint(1, 8),
                fieldVarint(2, 8),
                fieldByte(3, gabung(fieldVarint(1, 7),
                        fieldVarint(2, 1), fieldRujukan(9, 54))));
        byte[] simpulAngka5000 = gabung(fieldVarint(1, 17),
                fieldDouble(4, 5000));
        byte[] simpulAngka2 = gabung(fieldVarint(1, 17),
                fieldDouble(4, 2));
        byte[] simpulKali = fieldVarint(1, 3);
        byte[] larikAst = gabung(fieldByte(1, simpulAngka5000),
                fieldByte(1, simpulAngka2), fieldByte(1, simpulKali));
        byte[] formula = gabung(fieldByte(1, larikAst),
                fieldVarint(2, 2), fieldVarint(3, 2));
        byte[] daftarRumus = gabung(fieldVarint(1, 3),
                fieldVarint(2, 10),
                fieldByte(3, gabung(fieldVarint(1, 9),
                        fieldVarint(2, 1), fieldByte(5, formula))));
        byte[] storageKaya = gabung(fieldVarint(1, 5),
                fieldString(3, "Sambel tempe"));
        byte[] tileStorage = gabung(
                fieldByte(1, gabung(fieldVarint(1, 0),
                        fieldRujukan(2, 51))),
                fieldVarint(2, 256));
        byte[] dataStore = gabung(fieldByte(3, tileStorage),
                fieldRujukan(4, 52), fieldRujukan(6, 55),
                fieldRujukan(17, 53));
        byte[] modelTabel = gabung(fieldByte(4, dataStore),
                fieldVarint(6, 4), fieldVarint(7, 3),
                fieldString(8, "Harga Bos"));
        byte[] tabelInfo = gabung(drawable(72, 144, 200, 100),
                fieldRujukan(2, 50));

        // Urutan arsip diacak di kedua berkas.
        byte[] documentIwa = iwa(
                arsip(11, 2001, kotakTeks),
                arsip(41, 6000, drawable(10, 20, 50, 60)),
                arsip(1, 10000, dokumen),
                arsip(40, 10001, wadahMelayang));
        byte[] storageIwa = iwa(
                arsip(22, 2022, gayaParagraf(null, 21, -1)),
                arsip(30, 2002, lampiran),
                arsip(54, 2001, storageKaya),
                arsip(52, 6005, daftarString),
                arsip(31, 6000, tabelInfo),
                arsip(50, 6001, modelTabel),
                arsip(53, 6005, daftarKaya),
                arsip(55, 6005, daftarRumus),
                arsip(51, 6002, tile),
                arsip(20, 2022, gayaParagraf("Heading 1", -1, 2)),
                arsip(12, 2001, kepala),
                arsip(21, 2022, gayaParagraf("Body", -1, -1)),
                arsip(10, 2001, isiUtama));
        return UjiDokumenFixture.zip(
                "Index/Document.iwa", documentIwa,
                "Index/Storage.iwa", storageIwa,
                "Data/gambar.png", UjiDokumenFixture.pngMerah());
    }


    private static byte[] le32byte(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8),
                (byte) (v >>> 16), (byte) (v >>> 24)};
    }

    /** Wadah LZFSE: blok mentah bvx- lalu akhir bvx$. */
    private static byte[] iwaLzfseMentah(byte[] isi) throws Exception {
        return gabung("bvx-".getBytes(StandardCharsets.US_ASCII),
                le32byte(isi.length), isi,
                "bvx$".getBytes(StandardCharsets.US_ASCII));
    }

    /**
     * Wadah LZFSE bvxn: LZVN literal besar + match sml_d
     * menyalin ulang awal aliran, lalu eos dan bvx$.
     * Isi harus diawali pola yang berulang pada jarak kecil.
     */
    private static byte[] iwaLzfseLzvn(byte[] isi) throws Exception {
        // Literal pertama 16 byte, lalu match 8 byte jarak 16
        // (sml_d L=0 M=8 D=16: opcode 0x28, byte D rendah 16),
        // sisanya literal besar/sedang.
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write(0xE0); payload.write(0); // lrg_l L=16
        payload.write(isi, 0, 16);
        payload.write(0x28); payload.write(16); // match 8, jarak 16
        int pos = 24;
        while (pos < isi.length) {
            int n = Math.min(271, isi.length - pos);
            if (n >= 16) {
                payload.write(0xE0); payload.write(n - 16);
            } else {
                payload.write(0xE0 | n);
            }
            payload.write(isi, pos, n);
            pos += n;
        }
        payload.write(new byte[]{0x06, 0, 0, 0, 0, 0, 0, 0});
        byte[] isiPayload = payload.toByteArray();
        return gabung("bvxn".getBytes(StandardCharsets.US_ASCII),
                le32byte(isiPayload.length), le32byte(isi.length),
                isiPayload,
                "bvx$".getBytes(StandardCharsets.US_ASCII));
    }

    /**
     * Pages mode kolaborasi: Document.iwa wadah LZFSE LZVN,
     * Storage.iwa wadah LZFSE mentah. Aliran Document diawali
     * pola berulang agar match LZVN sah.
     */
    static byte[] pagesLzfse() throws Exception {
        byte[] isiUtama = gabung(fieldVarint(1, 0),
                fieldString(3, "Judul LZFSE Bos\n"
                        + "Paragraf LZFSE sambel tempe."));
        byte[] dokumen = fieldRujukan(4, 10);
        byte[] aliranDokumen = gabung(
                arsip(1, 10000, dokumen),
                arsip(2, 10000, dokumen));
        // Samakan byte 16..23 dengan byte 0..7 agar match sah:
        // arsip kedua memang sama bentuknya kecuali id, jadi
        // bangun aliran dari dua arsip identik.
        byte[] satu = arsip(1, 10000, dokumen);
        aliranDokumen = gabung(satu, satu);
        byte[] aliranStorage = arsip(10, 2001, isiUtama);
        return UjiDokumenFixture.zip(
                "Index/Document.iwa", iwaLzfseLzvn(aliranDokumen),
                "Index/Storage.iwa", iwaLzfseMentah(aliranStorage));
    }


    /** Tambah ORDT identitas 256 + LIGT 1 ke kepala INDX. */
    static byte[] tambahOrdtLigt(byte[] dasar) throws Exception {
        int op1 = dasar.length, op2 = op1 + 260, ligt = op2 + 516;
        ByteArrayOutputStream k = new ByteArrayOutputStream();
        java.nio.charset.Charset ascii =
                java.nio.charset.StandardCharsets.US_ASCII;
        k.write(dasar); k.write("ORDT".getBytes(ascii));
        for (int i = 0; i < 256; i++) k.write(i);
        k.write("ORDT".getBytes(ascii));
        for (int i = 0; i < 256; i++) {
            k.write((i >>> 8) & 0xFF); k.write(i & 0xFF);
        }
        k.write("LIGT".getBytes(ascii));
        k.write(new byte[]{(byte) 0xFB, 2, 'f', 'i'});
        byte[] h = k.toByteArray();
        int[][] patch = {{0xA4, 1}, {0xA8, 256}, {0xAC, op1},
                {0xB0, op2}, {0xB4, 192}, {44, ligt}, {48, 1}};
        for (int[] e : patch) {
            h[e[0]] = (byte) (e[1] >>> 24);
            h[e[0] + 1] = (byte) (e[1] >>> 16);
            h[e[0] + 2] = (byte) (e[1] >>> 8);
            h[e[0] + 3] = (byte) e[1];
        }
        return h;
    }

    /** Pages berpassword: entri .iwph harus disebut terkunci. */
    static byte[] pagesTerkunci() throws Exception {
        return UjiDokumenFixture.zip(
                "Index/Document.iwph", new byte[]{1, 2, 3, 4},
                "Index/Document.iwa", iwa(arsip(1, 10000,
                        fieldRujukan(4, 10))));
    }
}
