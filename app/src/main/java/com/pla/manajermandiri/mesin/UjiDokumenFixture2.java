package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

/**
 * Pembuat fixture XLSB biner, Pages (IWA + lama), dan MOBI
 * HUFF/CDIC untuk UjiDokumenBaru. Struktur mengikuti spesifikasi
 * format masing-masing; XLSB yang sama terbukti diimpor LibreOffice
 * dan pyxlsb, MOBI memakai frasa rekursif dan kode 9 bit.
 */
final class UjiDokumenFixture2 {
    private UjiDokumenFixture2() {}

    // ===== XLSB =====

    private static byte[] varint(int v) {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        while (true) {
            int b = v & 0x7F;
            v >>>= 7;
            if (v != 0) keluar.write(b | 0x80);
            else { keluar.write(b); break; }
        }
        return keluar.toByteArray();
    }

    private static byte[] rekaman(int jenis, byte[] payload)
            throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        keluar.write(varint(jenis));
        keluar.write(varint(payload.length));
        keluar.write(payload);
        return keluar.toByteArray();
    }

    private static byte[] le32(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8), (byte) (v >>> 16),
                (byte) (v >>> 24)};
    }

    private static byte[] gabung(byte[]... bagian) throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        for (byte[] b : bagian) keluar.write(b);
        return keluar.toByteArray();
    }

    private static byte[] xlString(String s) throws Exception {
        return gabung(le32(s.length()), s.getBytes(StandardCharsets.UTF_16LE));
    }

    private static byte[] sel(int kolom) throws Exception {
        return gabung(le32(kolom), new byte[4]);
    }

    private static byte[] baris(int r) throws Exception {
        return rekaman(0, gabung(le32(r), new byte[20]));
    }

    private static byte[] selString(int kolom, int indeks) throws Exception {
        return rekaman(7, gabung(sel(kolom), le32(indeks)));
    }

    private static byte[] selRk(int kolom, int nilai) throws Exception {
        return rekaman(2, gabung(sel(kolom), le32((nilai << 2) | 2)));
    }

    private static byte[] selFormula(int kolom, double nilai, byte[] token)
            throws Exception {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write(sel(kolom));
        long bit = Double.doubleToLongBits(nilai);
        for (int i = 0; i < 8; i++) payload.write((int) (bit >>> (8 * i)));
        payload.write(0); payload.write(0);
        payload.write(le32(token.length));
        payload.write(token);
        payload.write(le32(0));
        return rekaman(9, payload.toByteArray());
    }

    static byte[] xlsb() throws Exception {
        String[] string = {"Barang", "Harga", "Tempe", "Sambel", "Total",
                "Gabung sel", "Lembar kedua isi"};
        ByteArrayOutputStream sst = new ByteArrayOutputStream();
        sst.write(rekaman(159, gabung(le32(7), le32(7))));
        for (String s : string)
            sst.write(rekaman(19, gabung(new byte[1], xlString(s))));
        sst.write(rekaman(160, new byte[0]));

        ByteArrayOutputStream buku = new ByteArrayOutputStream();
        buku.write(rekaman(131, new byte[0]));
        buku.write(rekaman(128, new byte[16]));
        buku.write(rekaman(153, new byte[8]));
        buku.write(rekaman(135, new byte[0]));
        buku.write(rekaman(158, new byte[16]));
        buku.write(rekaman(136, new byte[0]));
        buku.write(rekaman(143, new byte[0]));
        buku.write(rekaman(156, gabung(le32(0), le32(1), xlString("rId1"),
                xlString("Harga"))));
        buku.write(rekaman(156, gabung(le32(0), le32(2), xlString("rId2"),
                xlString("Kedua"))));
        buku.write(rekaman(144, new byte[0]));
        buku.write(rekaman(157, gabung(le32(191029),
                new byte[]{1, 0, 0, 0})));
        buku.write(rekaman(132, new byte[0]));

        // =SUM(B2:B3): PtgArea + PtgAttrSum
        byte[] tokenSum = gabung(new byte[]{0x25}, le32(1), le32(2),
                le32(1), le32(1), new byte[]{0x19, 0x10, 0, 0});
        // =B2*2+100: PtgRef nilai + PtgInt + kali + PtgInt + tambah
        byte[] tokenKali = gabung(new byte[]{0x44}, le32(1), le32(1),
                new byte[]{0x1E, 2, 0, 0x05, 0x1E, 100, 0, 0x03});

        ByteArrayOutputStream lembar = new ByteArrayOutputStream();
        lembar.write(rekaman(129, new byte[0]));
        lembar.write(rekaman(147, new byte[23]));
        lembar.write(rekaman(148, gabung(le32(0), le32(5), le32(0),
                le32(1))));
        lembar.write(rekaman(145, new byte[0]));
        lembar.write(baris(0));
        lembar.write(selString(0, 0));
        lembar.write(selString(1, 1));
        lembar.write(baris(1));
        lembar.write(selString(0, 2));
        lembar.write(selRk(1, 5000));
        lembar.write(baris(2));
        lembar.write(selString(0, 3));
        lembar.write(selRk(1, 3000));
        lembar.write(baris(3));
        lembar.write(selString(0, 4));
        lembar.write(selFormula(1, 8000, tokenSum));
        lembar.write(baris(4));
        lembar.write(selFormula(1, 10100, tokenKali));
        lembar.write(baris(5));
        lembar.write(selString(0, 5));
        lembar.write(rekaman(146, new byte[0]));
        lembar.write(rekaman(177, le32(1)));
        lembar.write(rekaman(176, gabung(le32(5), le32(5), le32(0),
                le32(1))));
        lembar.write(rekaman(178, new byte[0]));
        lembar.write(rekaman(130, new byte[0]));

        ByteArrayOutputStream lembar2 = new ByteArrayOutputStream();
        lembar2.write(rekaman(129, new byte[0]));
        lembar2.write(rekaman(147, new byte[23]));
        lembar2.write(rekaman(148, gabung(le32(0), le32(0), le32(0),
                le32(0))));
        lembar2.write(rekaman(145, new byte[0]));
        lembar2.write(baris(0));
        lembar2.write(selString(0, 6));
        lembar2.write(rekaman(146, new byte[0]));
        lembar2.write(rekaman(130, new byte[0]));

        String rels = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId1\" Target=\"worksheets/sheet1.bin\"/>"
                + "<Relationship Id=\"rId2\" Target=\"worksheets/sheet2.bin\"/>"
                + "<Relationship Id=\"rId3\" Target=\"sharedStrings.bin\"/>"
                + "</Relationships>";
        return UjiDokumenFixture.zip("xl/workbook.bin", buku.toByteArray(),
                "xl/_rels/workbook.bin.rels", rels,
                "xl/sharedStrings.bin", sst.toByteArray(),
                "xl/worksheets/sheet1.bin", lembar.toByteArray(),
                "xl/worksheets/sheet2.bin", lembar2.toByteArray(),
                "xl/media/image1.png", UjiDokumenFixture.pngMerah());
    }

    // ===== Pages =====

    private static byte[] fieldString(int nomor, String s) throws Exception {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        return gabung(varint((nomor << 3) | 2), varint(b.length), b);
    }

    private static byte[] fieldPesan(int nomor, byte[] payload)
            throws Exception {
        return gabung(varint((nomor << 3) | 2), varint(payload.length),
                payload);
    }

    static byte[] pagesIwa() throws Exception {
        byte[] dalam = gabung(fieldString(1, "Judul Pages Bos"),
                fieldString(2, "Paragraf isi Pages sambel tempe."),
                fieldString(3, "com.apple.iWork.Pages"),
                fieldString(4, "Baris kedua Pages."));
        byte[] arsip = fieldPesan(2, dalam);
        byte[] aliran = gabung(varint(arsip.length), arsip);
        // Blok Snappy literal saja.
        ByteArrayOutputStream blok = new ByteArrayOutputStream();
        blok.write(varint(aliran.length));
        int n = aliran.length;
        if (n <= 60) {
            blok.write(((n - 1) << 2));
        } else {
            blok.write(61 << 2);
            blok.write((n - 1) & 0xFF);
            blok.write(((n - 1) >>> 8) & 0xFF);
        }
        blok.write(aliran);
        byte[] isiBlok = blok.toByteArray();
        byte[] iwa = gabung(new byte[]{0, (byte) isiBlok.length,
                (byte) (isiBlok.length >>> 8),
                (byte) (isiBlok.length >>> 16)}, isiBlok);
        return UjiDokumenFixture.zip("Index/Document.iwa", iwa,
                "Data/gambar.png", UjiDokumenFixture.pngMerah());
    }

    static byte[] pagesLama() throws Exception {
        String xml = "<?xml version=\"1.0\"?>"
                + "<sf:document xmlns:sf=\"urn:x\">"
                + "<sf:p>Judul Lama Bos</sf:p>"
                + "<sf:p>Isi lama tempe.</sf:p></sf:document>";
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(keluar)) {
            gz.write(xml.getBytes(StandardCharsets.UTF_8));
        }
        return UjiDokumenFixture.zip("index.xml.gz", keluar.toByteArray(),
                "Data/gambar.png", UjiDokumenFixture.pngMerah());
    }

    // ===== MOBI HUFF/CDIC =====

    private static final int[][] KODE = {
            {1, 2}, {0, 2}, {4, 3}, {10, 4}, {353, 9}, {352, 9}};

    private static byte[] kodekan(int... nomor) {
        StringBuilder bit = new StringBuilder();
        for (int n : nomor) {
            int kode = KODE[n][0], panjang = KODE[n][1];
            for (int k = panjang - 1; k >= 0; k--)
                bit.append(((kode >>> k) & 1) == 1 ? '1' : '0');
        }
        while (bit.length() % 8 != 0) bit.append('1');
        byte[] hasil = new byte[bit.length() / 8];
        for (int i = 0; i < hasil.length; i++)
            hasil[i] = (byte) Integer.parseInt(
                    bit.substring(i * 8, i * 8 + 8), 2);
        return hasil;
    }

    private static void be16(byte[] d, int o, int v) {
        d[o] = (byte) (v >>> 8);
        d[o + 1] = (byte) v;
    }

    private static void be32(byte[] d, int o, int v) {
        d[o] = (byte) (v >>> 24);
        d[o + 1] = (byte) (v >>> 16);
        d[o + 2] = (byte) (v >>> 8);
        d[o + 3] = (byte) v;
    }

    static byte[] mobiHuff(int enkripsi) throws Exception {
        byte[][] frasa = {
                "<p>Paragraf ".getBytes(StandardCharsets.UTF_8),
                "<html><body><h1>Judul MOBI Bos</h1>"
                        .getBytes(StandardCharsets.UTF_8),
                "sambel tempe.</p>".getBytes(StandardCharsets.UTF_8),
                kodekan(0, 2),
                "<p>Baris kedua MOBI.</p></body></html>"
                        .getBytes(StandardCharsets.UTF_8),
                "XYZ".getBytes(StandardCharsets.UTF_8)};
        boolean[] literal = {true, true, true, false, true, true};
        String polos = "<html><body><h1>Judul MOBI Bos</h1>"
                + "<p>Paragraf sambel tempe.</p>"
                + "<p>Baris kedua MOBI.</p></body></html>";
        byte[] teks = kodekan(1, 3, 4);

        int[] tabel1 = new int[256];
        java.util.Arrays.fill(tabel1, 8);
        int[][] minMaks = new int[33][];
        for (int nomor = 0; nomor < KODE.length; nomor++) {
            int kode = KODE[nomor][0], panjang = KODE[nomor][1];
            int maksKode = kode + nomor;
            if (panjang <= 8) {
                for (int akhiran = 0; akhiran < (1 << (8 - panjang));
                     akhiran++)
                    tabel1[(kode << (8 - panjang)) | akhiran] =
                            (maksKode << 8) | 0x80 | panjang;
            } else {
                tabel1[kode >>> (panjang - 8)] = 8;
            }
            if (minMaks[panjang] == null)
                minMaks[panjang] = new int[]{kode, maksKode};
            else {
                minMaks[panjang][0] = Math.min(minMaks[panjang][0], kode);
                minMaks[panjang][1] = Math.max(minMaks[panjang][1],
                        maksKode);
            }
        }
        ByteArrayOutputStream huff = new ByteArrayOutputStream();
        huff.write("HUFF".getBytes(StandardCharsets.US_ASCII));
        byte[] kepala = new byte[20];
        be32(kepala, 0, 24);
        be32(kepala, 4, 24);
        be32(kepala, 8, 1048);
        huff.write(kepala);
        for (int v : tabel1) {
            byte[] b = new byte[4];
            be32(b, 0, v);
            huff.write(b);
        }
        for (int panjang = 1; panjang <= 32; panjang++) {
            int min = minMaks[panjang] != null ? minMaks[panjang][0]
                    : (panjang < 32 ? (1 << panjang) - 1 : -1);
            int maks = minMaks[panjang] != null ? minMaks[panjang][1] : 0;
            byte[] b = new byte[8];
            be32(b, 0, min);
            be32(b, 4, maks);
            huff.write(b);
        }

        ByteArrayOutputStream cdic = new ByteArrayOutputStream();
        cdic.write("CDIC".getBytes(StandardCharsets.US_ASCII));
        byte[] kepalaCdic = new byte[12];
        be32(kepalaCdic, 0, 16);
        be32(kepalaCdic, 4, frasa.length);
        be32(kepalaCdic, 8, 3);
        cdic.write(kepalaCdic);
        int posisi = frasa.length * 2;
        for (byte[] f : frasa) {
            byte[] b = new byte[2];
            be16(b, 0, posisi);
            cdic.write(b);
            posisi += 2 + f.length;
        }
        for (int i = 0; i < frasa.length; i++) {
            byte[] b = new byte[2];
            be16(b, 0, frasa[i].length | (literal[i] ? 0x8000 : 0));
            cdic.write(b);
            cdic.write(frasa[i]);
        }

        byte[] rekaman0 = new byte[248];
        be16(rekaman0, 0, 17480);
        be32(rekaman0, 4, polos.getBytes(StandardCharsets.UTF_8).length);
        be16(rekaman0, 8, 1);
        be16(rekaman0, 10, 4096);
        be16(rekaman0, 12, enkripsi);
        System.arraycopy("MOBI".getBytes(StandardCharsets.US_ASCII), 0,
                rekaman0, 16, 4);
        be32(rekaman0, 20, 232);
        be32(rekaman0, 24, 2);
        be32(rekaman0, 28, 65001);
        be32(rekaman0, 108, 4);
        be32(rekaman0, 112, 2);
        be32(rekaman0, 116, 2);

        byte[][] rekaman = {rekaman0, teks, huff.toByteArray(),
                cdic.toByteArray(), UjiDokumenFixture.pngMerah()};
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        byte[] kepalaPdb = new byte[78];
        System.arraycopy("Uji MOBI".getBytes(StandardCharsets.US_ASCII), 0,
                kepalaPdb, 0, 8);
        System.arraycopy("BOOKMOBI".getBytes(StandardCharsets.US_ASCII), 0,
                kepalaPdb, 60, 8);
        be16(kepalaPdb, 76, rekaman.length);
        keluar.write(kepalaPdb);
        int offset = 78 + rekaman.length * 8 + 2;
        for (byte[] r : rekaman) {
            byte[] b = new byte[8];
            be32(b, 0, offset);
            keluar.write(b);
            offset += r.length;
        }
        keluar.write(new byte[2]);
        for (byte[] r : rekaman) keluar.write(r);
        return keluar.toByteArray();
    }
}
