package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Fixture lanjutan yang dibangun mengikuti spesifikasi format:
 * XLSB nama terdefinisi/fungsi masa depan/token tak dikenal,
 * Pages IWA tabel+objek tertanam, MOBI KF8/AZW3 (EXTH+FDST),
 * dan aliran LZX dengan translasi E8 aktif (chmcmd tidak pernah
 * mengeluarkan E8, jadi aliran ini dibangun bit demi bit).
 */
final class UjiDokumenFixture4 {
    private UjiDokumenFixture4() {}

    private static byte[] gabung(byte[]... bagian) throws Exception {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        for (byte[] b : bagian) keluar.write(b);
        return keluar.toByteArray();
    }

    private static byte[] le32(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8), (byte) (v >>> 16),
                (byte) (v >>> 24)};
    }

    private static byte[] be32(long v) {
        return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16),
                (byte) (v >>> 8), (byte) v};
    }

    private static byte[] be16(int v) {
        return new byte[]{(byte) (v >>> 8), (byte) v};
    }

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

    // ===== XLSB nama terdefinisi dan Ptg tak dikenal =====

    private static byte[] rekaman(int jenis, byte[] payload)
            throws Exception {
        return gabung(varint(jenis), varint(payload.length), payload);
    }

    private static byte[] xlString(String s) throws Exception {
        return gabung(le32(s.length()),
                s.getBytes(StandardCharsets.UTF_16LE));
    }

    private static byte[] brtName(String nama, byte[] token)
            throws Exception {
        return rekaman(39, gabung(le32(0), new byte[1], le32(-1),
                xlString(nama), le32(token.length), token, le32(0),
                le32(-1), le32(-1), le32(-1), le32(-1), le32(-1)));
    }

    private static byte[] selFormula(int kolom, double nilai, byte[] token)
            throws Exception {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write(gabung(le32(kolom), new byte[4]));
        long bit = Double.doubleToLongBits(nilai);
        for (int i = 0; i < 8; i++) payload.write((int) (bit >>> (8 * i)));
        payload.write(0);
        payload.write(0);
        payload.write(le32(token.length));
        payload.write(token);
        payload.write(le32(0));
        return rekaman(9, payload.toByteArray());
    }

    static byte[] xlsbNama() throws Exception {
        String[] string = {"Barang", "Harga", "Tempe", "Sambel"};
        ByteArrayOutputStream sst = new ByteArrayOutputStream();
        sst.write(rekaman(159, gabung(le32(4), le32(4))));
        for (String s : string)
            sst.write(rekaman(19, gabung(new byte[1], xlString(s))));
        sst.write(rekaman(160, new byte[0]));

        byte[] tokenAngka = gabung(new byte[]{0x1F},
                java.nio.ByteBuffer.allocate(8)
                        .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                        .putDouble(5000).array());
        ByteArrayOutputStream buku = new ByteArrayOutputStream();
        buku.write(rekaman(131, new byte[0]));
        buku.write(rekaman(143, new byte[0]));
        buku.write(rekaman(156, gabung(le32(0), le32(1), xlString("rId1"),
                xlString("Harga"))));
        buku.write(rekaman(144, new byte[0]));
        buku.write(brtName("HargaTempe", tokenAngka));
        buku.write(brtName("_xlfn.XLOOKUP", tokenAngka));
        buku.write(rekaman(132, new byte[0]));

        // =HargaTempe*2
        byte[] tokNama = gabung(new byte[]{0x23}, le32(1),
                new byte[]{0x1E, 2, 0, 0x05});
        // =XLOOKUP(A2;A2:A3;B2:B3): PtgName _xlfn + 3 argumen,
        // PtgFuncVar id 255 jumlah 4.
        byte[] tokXlookup = gabung(new byte[]{0x23}, le32(2),
                new byte[]{0x44}, le32(1), le32(0),
                new byte[]{0x45}, le32(1), le32(2), le32(0), le32(0),
                new byte[]{0x45}, le32(1), le32(2), le32(1), le32(1),
                new byte[]{0x42, 4, (byte) 255, 0});
        // Fungsi id tak dikenal 999 dengan satu argumen B2.
        byte[] tokAsing = gabung(new byte[]{0x44}, le32(1), le32(1),
                new byte[]{0x42, 1, (byte) (999 & 0xFF), 999 >>> 8});
        // Token tak dikenal sesudah rujukan B2.
        byte[] tokAneh = gabung(new byte[]{0x44}, le32(1), le32(1),
                new byte[]{0x3F});

        ByteArrayOutputStream lembar = new ByteArrayOutputStream();
        lembar.write(rekaman(129, new byte[0]));
        lembar.write(rekaman(145, new byte[0]));
        lembar.write(rekaman(0, gabung(le32(0), new byte[20])));
        lembar.write(rekaman(7, gabung(le32(0), new byte[4], le32(0))));
        lembar.write(rekaman(7, gabung(le32(1), new byte[4], le32(1))));
        lembar.write(rekaman(0, gabung(le32(1), new byte[20])));
        lembar.write(rekaman(7, gabung(le32(0), new byte[4], le32(2))));
        lembar.write(rekaman(2, gabung(le32(1), new byte[4],
                le32((5000 << 2) | 2))));
        lembar.write(rekaman(0, gabung(le32(2), new byte[20])));
        lembar.write(rekaman(7, gabung(le32(0), new byte[4], le32(3))));
        lembar.write(rekaman(2, gabung(le32(1), new byte[4],
                le32((3000 << 2) | 2))));
        lembar.write(rekaman(0, gabung(le32(3), new byte[20])));
        lembar.write(selFormula(1, 10000, tokNama));
        lembar.write(rekaman(0, gabung(le32(4), new byte[20])));
        lembar.write(selFormula(1, 5000, tokXlookup));
        lembar.write(rekaman(0, gabung(le32(5), new byte[20])));
        lembar.write(selFormula(1, 5000, tokAsing));
        lembar.write(rekaman(0, gabung(le32(6), new byte[20])));
        lembar.write(selFormula(1, 5000, tokAneh));
        lembar.write(rekaman(146, new byte[0]));
        lembar.write(rekaman(130, new byte[0]));

        String rels = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId1\" "
                + "Target=\"worksheets/sheet1.bin\"/></Relationships>";
        return UjiDokumenFixture.zip("xl/workbook.bin", buku.toByteArray(),
                "xl/_rels/workbook.bin.rels", rels,
                "xl/sharedStrings.bin", sst.toByteArray(),
                "xl/worksheets/sheet1.bin", lembar.toByteArray());
    }

    // ===== Pages IWA tabel dan objek tertanam =====

    private static byte[] fieldString(int nomor, String s) throws Exception {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        return gabung(varint((nomor << 3) | 2), varint(b.length), b);
    }

    private static byte[] iwaDariString(String... string) throws Exception {
        ByteArrayOutputStream dalam = new ByteArrayOutputStream();
        for (int i = 0; i < string.length; i++)
            dalam.write(fieldString(i + 1, string[i]));
        byte[] arsip = gabung(varint((2 << 3) | 2),
                varint(dalam.size()), dalam.toByteArray());
        byte[] aliran = gabung(varint(arsip.length), arsip);
        ByteArrayOutputStream blok = new ByteArrayOutputStream();
        blok.write(varint(aliran.length));
        int n = aliran.length;
        if (n <= 60) {
            blok.write((n - 1) << 2);
        } else {
            blok.write(61 << 2);
            blok.write((n - 1) & 0xFF);
            blok.write(((n - 1) >>> 8) & 0xFF);
        }
        blok.write(aliran);
        byte[] isiBlok = blok.toByteArray();
        return gabung(new byte[]{0, (byte) isiBlok.length,
                (byte) (isiBlok.length >>> 8),
                (byte) (isiBlok.length >>> 16)}, isiBlok);
    }

    static byte[] pagesTabel() throws Exception {
        String storage = "Judul Pages Bos\n"
                + "Paragraf isi Pages sambel tempe.\n"
                + "\uFFFC\n"
                + "Nama\tHarga\n"
                + "Tempe\t5000\n"
                + "Paragraf isi Pages sambel tempe.\n"
                + "Penutup Pages.";
        return UjiDokumenFixture.zip(
                "Index/Document.iwa", iwaDariString("com.apple.iWork.Pages"),
                "Index/Storage.iwa", iwaDariString(storage),
                "Data/gambar.png", UjiDokumenFixture.pngMerah());
    }

    // ===== MOBI KF8/AZW3 =====

    private static byte[] exthCatatan(int jenis, byte[] nilai)
            throws Exception {
        int panjang = 8 + nilai.length;
        int bantal = (4 - panjang % 4) % 4;
        return gabung(be32(jenis), be32(panjang), nilai, new byte[bantal]);
    }

    static byte[] mobiKf8() throws Exception {
        String html = "<html><head><title>Buku KF8 Bos</title></head>"
                + "<body><h1>Judul KF8 Bos</h1>"
                + "<p aid=\"p1\">Paragraf KF8 sambel tempe.</p>"
                + "<p aid=\"p2\">Baris kedua KF8.</p></body></html>";
        String css = "p { margin: 1em; }";
        byte[] aliran = gabung(html.getBytes(StandardCharsets.UTF_8),
                css.getBytes(StandardCharsets.UTF_8));

        byte[] exthIsi = gabung(
                exthCatatan(100, "Lutfi Anwar"
                        .getBytes(StandardCharsets.UTF_8)),
                exthCatatan(101, "Penerbit Bos"
                        .getBytes(StandardCharsets.UTF_8)),
                exthCatatan(503, "Buku KF8 Bos"
                        .getBytes(StandardCharsets.UTF_8)),
                exthCatatan(121, be32(4)),
                exthCatatan(524, "id".getBytes(StandardCharsets.UTF_8)));
        byte[] exth = gabung("EXTH".getBytes(StandardCharsets.US_ASCII),
                be32(12 + exthIsi.length), be32(5), exthIsi);

        int panjangKepala = 264;
        byte[] rekaman0 = new byte[16 + panjangKepala + exth.length + 64];
        // PalmDOC: kompresi 1, panjang teks, 1 rekaman teks.
        System.arraycopy(be16(1), 0, rekaman0, 0, 2);
        System.arraycopy(be32(aliran.length), 0, rekaman0, 4, 4);
        System.arraycopy(be16(1), 0, rekaman0, 8, 2);
        System.arraycopy(be16(4096), 0, rekaman0, 10, 2);
        // Kepala MOBI versi 8.
        int m = 16;
        System.arraycopy("MOBI".getBytes(StandardCharsets.US_ASCII),
                0, rekaman0, m, 4);
        System.arraycopy(be32(panjangKepala), 0, rekaman0, m + 4, 4);
        System.arraycopy(be32(2), 0, rekaman0, m + 8, 4);
        System.arraycopy(be32(65001), 0, rekaman0, m + 12, 4);
        System.arraycopy(be32(8), 0, rekaman0, m + 20, 4); // versi
        for (int off : new int[]{24, 28, 32, 36, 40, 44, 48, 52, 56, 60})
            System.arraycopy(be32(0xFFFFFFFFL), 0, rekaman0, m + off, 4);
        int offsetNama = 16 + panjangKepala + exth.length;
        byte[] nama = "Buku KF8 Bos".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(be32(offsetNama), 0, rekaman0, m + 68, 4);
        System.arraycopy(be32(nama.length), 0, rekaman0, m + 72, 4);
        System.arraycopy(be32(8), 0, rekaman0, m + 88, 4); // versi min
        System.arraycopy(be32(0xFFFFFFFFL), 0, rekaman0, m + 92, 4);
        System.arraycopy(be32(0x40), 0, rekaman0, m + 112, 4); // EXTH
        System.arraycopy(exth, 0, rekaman0, 16 + panjangKepala,
                exth.length);
        System.arraycopy(nama, 0, rekaman0, offsetNama, nama.length);

        byte[] fdst = gabung("FDST".getBytes(StandardCharsets.US_ASCII),
                be32(12), be32(2),
                be32(0), be32(html.getBytes(StandardCharsets.UTF_8).length),
                be32(html.getBytes(StandardCharsets.UTF_8).length),
                be32(aliran.length));
        byte[] indx = gabung("INDX".getBytes(StandardCharsets.US_ASCII),
                new byte[60]);

        byte[][] rekaman = {rekaman0, aliran, fdst, indx};
        int kepalaPalm = 78 + rekaman.length * 8 + 2;
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        byte[] kepala = new byte[kepalaPalm];
        byte[] namaBerkas = "Buku KF8 Bos"
                .getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(namaBerkas, 0, kepala, 0, namaBerkas.length);
        System.arraycopy("BOOK".getBytes(StandardCharsets.US_ASCII),
                0, kepala, 60, 4);
        System.arraycopy("MOBI".getBytes(StandardCharsets.US_ASCII),
                0, kepala, 64, 4);
        System.arraycopy(be16(rekaman.length), 0, kepala, 76, 2);
        int offset = kepalaPalm;
        for (int i = 0; i < rekaman.length; i++) {
            System.arraycopy(be32(offset), 0, kepala, 78 + i * 8, 4);
            kepala[78 + i * 8 + 7] = (byte) i;
            offset += rekaman[i].length;
        }
        keluar.write(kepala);
        for (byte[] r : rekaman) keluar.write(r);
        return keluar.toByteArray();
    }

    // ===== Aliran LZX dengan E8 aktif =====

    /** Penulis bit LZX: kata 16-bit little-endian, bit MSB dulu. */
    private static final class PenulisBit {
        final ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int kata, sisa = 16;

        void tulis(int nilai, int jumlah) {
            for (int i = jumlah - 1; i >= 0; i--) {
                if (((nilai >>> i) & 1) != 0) kata |= 1 << (sisa - 1);
                if (--sisa == 0) {
                    keluar.write(kata & 0xFF);
                    keluar.write((kata >>> 8) & 0xFF);
                    kata = 0;
                    sisa = 16;
                }
            }
        }

        void luruskan() {
            if (sisa != 16) {
                keluar.write(kata & 0xFF);
                keluar.write((kata >>> 8) & 0xFF);
                kata = 0;
                sisa = 16;
            }
        }
    }

    /**
     * Payload "AB" + E8 + alamat mutlak 0x20 + "CD": sesudah
     * pembalikan E8, alamat relatifnya 0x20 - 2 = 0x1E.
     * Blok tak terkompresi (jenis 3) sesudah kepala E8.
     */
    static byte[] lzxE8() throws Exception {
        byte[] payload = {'A', 'B', (byte) 0xE8, 0x20, 0, 0, 0, 'C', 'D'};
        PenulisBit bit = new PenulisBit();
        bit.tulis(1, 1); // E8 aktif
        bit.tulis(4096 >>> 16, 16); // ukuran berkas E8
        bit.tulis(4096 & 0xFFFF, 16);
        bit.tulis(3, 3); // blok tak terkompresi
        bit.tulis(payload.length, 24);
        bit.luruskan();
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        keluar.write(bit.keluar.toByteArray());
        keluar.write(new byte[12]); // offset berulang R0/R1/R2
        keluar.write(payload);
        return keluar.toByteArray();
    }

    static int panjangPayloadE8() {
        return 9;
    }
}
