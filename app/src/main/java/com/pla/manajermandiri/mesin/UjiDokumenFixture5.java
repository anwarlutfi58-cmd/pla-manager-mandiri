package com.pla.manajermandiri.mesin;

/**
 * Fixture DjVu gambar nyata dari alat VM (DjVuLibre 3.5.28,
 * Pillow 10.2.0). Pola uji 64x48: masker kotak 8x8 + garis
 * (1554 piksel hitam dari 3072) dan gradien warna rata-rata
 * RGB asli 126.0/117.5/110.0. Perintah pembuat:
 * cjb2 mask.pbm mask_jb2.djvu; c44 warna.ppm warna_iw44.djvu;
 * djvumake bgjp.djvu INFO=64,48,100 BGjp=warna.jpg (kualitas
 * 92, subsampling 1 dan 2); Smmr dari strip TIFF Group4 PIL
 * dengan kepala MMR bendera 1 (ddjvu -format=pbm identik
 * dengan mask.pbm); FGbz=#FF0000; BG2k dari codestream
 * JPEG2000 Pillow. Byte berkas utuh disematkan base64.
 */
final class UjiDokumenFixture5 {
    private UjiDokumenFixture5() {}

    static byte[] djvuBgJpeg() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAASVREpWVUlORk8AAAAKAEAAMBgAZAAWAUJHanAAAAR3/9j/4AAQSkZJRgABAQAA" +
                "AQABAAD/2wBDAAMCAgICAgMCAgIDAwMDBAYEBAQEBAgGBgUGCQgKCgkICQkKDA8MCgsOCwkJDREN" +
                "Dg8QEBEQCgwSExIQEw8QEBD/2wBDAQMDAwQDBAgEBAgQCwkLEBAQEBAQEBAQEBAQEBAQEBAQEBAQ" +
                "EBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBD/wAARCAAwAEADASEAAhEBAxEB/8QAHwAAAQUB" +
                "AQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEG" +
                "E1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVW" +
                "V1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLD" +
                "xMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAA" +
                "AAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKR" +
                "obHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hp" +
                "anN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU" +
                "1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD81LLQunyfpW/ZaF0+T9KKdQ9D" +
                "Kcdtqb1loXT5K37LQunyV3U6h+nZTjttTestC6fJW9ZaF0+T9K7qdQ/Tspx22pv2WhdPkrestC6f" +
                "JXdTqH6flOO21Pm6y0Lp8lb1loXT5K+Hp1D/ADkynHbam/ZaF0+St6y0Lp8ld1Oofp2U47bU3rLQ" +
                "unyVv2WhdPkrup1D9OynHbam9ZaF0+St+y0Lp8ld1Oofp+U47bU+bbLQunyVv2WhdPk/Svh6dQ/z" +
                "jynHbam9ZaF0+T9K37LQunyV3U6h+n5TjttTestC6fJW9ZaF0+Su6nUP07Kcdtqb9loXT5P0rest" +
                "C6fJXdTqH6flOO21Pm6y0Lp8lb1loXT5K+Ip1D/OPKcdtqb9loXT5K3rLQunyV206h+n5TjttTes" +
                "tC6fJW/ZaF0+Su6nUP07Kcdsb1loXT5K37LQunyV3U6h+nZTjttT5tstC6fJW/ZaF0+Svh6dQ/zk" +
                "ynHbam9ZaF0+T9K37LQunyfpXdTqH6flOO21N6y0Lp8lb1loXT5K7qdQ/Tspx22pv2WhdPkrestC" +
                "6fJ+ld1Oofp2U47bU+brLQunyfpW9ZaF0+Svh6dQ/wA5Mpx22pv2WhdPkrestC6fJXdTqH6dlOO2" +
                "1N6y0Lp8lb9loXT5K7qdQ/T8px22pvWWhdPkrfstC6fJXdTqH6dlOO21P//Z");
    }

    static byte[] djvuBgJpeg420() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAQuREpWVUlORk8AAAAKAEAAMBgAZAAWAUJHanAAAAQQ/9j/4AAQSkZJRgABAQAA" +
                "AQABAAD/2wBDAAMCAgICAgMCAgIDAwMDBAYEBAQEBAgGBgUGCQgKCgkICQkKDA8MCgsOCwkJDREN" +
                "Dg8QEBEQCgwSExIQEw8QEBD/2wBDAQMDAwQDBAgEBAgQCwkLEBAQEBAQEBAQEBAQEBAQEBAQEBAQ" +
                "EBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBD/wAARCAAwAEADASIAAhEBAxEB/8QAHwAAAQUB" +
                "AQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEG" +
                "E1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVW" +
                "V1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLD" +
                "xMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAA" +
                "AAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKR" +
                "obHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hp" +
                "anN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU" +
                "1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD81LLQunyfpW/ZaF0+T9K6Wy0L" +
                "p8lb1loXT5Kwp4g58pzvbU5qy0Lp8lb9loXT5K6Wy0Lp8lb1loXT5K7qeIP07Kc721OastC6fJW9" +
                "ZaF0+T9K6Wy0Lp8lb9loXT5K7qeIP07Kc721OastC6fJW9ZaF0+SulstC6fJW/ZaF0+Su6niD9Py" +
                "nO9tT5tstC6fJW/ZaF0+T9K6Wy0Lp8lb1loXT5K/OaeIP8s8pzvbU5qy0Lp8n6Vv2WhdPkrpbLQu" +
                "nyVvWWhdPkrup4g/T8pzvbU5qy0Lp8lb1loXT5K6Wy0Lp8lb9loXT5K7qeIP07Kc721OastC6fJ+" +
                "lb1loXT5K6Wy0Lp8lb9loXT5K7qeIP0/Kc721Pm2y0Lp8lb9loXT5K6Wy0Lp8n6VvWWhdPkr85p4" +
                "g/yzynO9tTmrLQunyfpW/ZaF0+T9K6Wy0Lp8lb1loXT5K7qeIP07Kc721OastC6fJW9ZaF0+Suls" +
                "tC6fJW/ZaF0+Su6niD9PynO9tTmrLQunyVvWWhdPk/SulstC6fJW/ZaF0+Su6niD9OynO9tT/9k=");
    }

    static byte[] djvuSmmr() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAACCREpWVUlORk8AAAAKAEAAMBgALAEWAVNtbXIAAABkTU1SAQBAADAzFMxTMUzF" +
                "/////////yaimYpmKZi//////////+ZimYpmKZi/////////5NRREuXMxTMUL/////////MxTMUz" +
                "FMxf////////8mopmKZimYv//////////gAgAg==");
    }

    static byte[] djvuFgbz() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAB4REpWVUlORk8AAAAKAEAAMBgALAEWAVNqYnoAAAAtgfq6a1234m1Jnu4CzbSo" +
                "xL3//ipUvBZzyPUAT/9pf6COnZr8XK3Ulf2HLvmvAEZHYnoAAAAPgAABAAD/AAAB///8hJ2/AEJH" +
                "NDQAAAAMAGGBAgAGAAQAg8Uv");
    }

    static byte[] djvuIw44() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAACWREpWVUlORk8AAAAKAEAAMBgAZAAWAUJHNDQAAAA3AEoBAgBAADCK/MhPavG9" +
                "mGPl1bFH/oDRwnx5D6//3c26pMsw/eofFqkD0cr15GvB9I7IckT9PwBCRzQ0AAAAEQEP97U6y95K" +
                "uDDaNtJFE0KNAEJHNDQAAAAeAgr+oXL518PPtuyDDj4HmJvz8VTdg0za3ujMGpVU");
    }

    static byte[] djvuBg2k() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAAFkREpWVUlORk8AAAAKAEAAMBgAZAAWAUJHMmsAAAFG/0//UQAvAAAAAABAAAAA" +
                "MAAAAAAAAAAAAAAAQAAAADAAAAAAAAAAAAADBwEBBwEBBwEB/1IADAAAAAEABQQEAAH/XAATQEBI" +
                "SFBISFBISFBISFBISFD/ZAAlAAFDcmVhdGVkIGJ5IE9wZW5KUEVHIHZlcnNpb24gMi41LjD/kAAK" +
                "AAAAAADHAAH/k9+AIAlW77vfgCgGkVs5R9+AOAfQC+dg/3/H2gYADQIFoD4QgAh/w+oDgHQQDQIR" +
                "CMPqBAAb9KUPofUCAAy/MuvB84SD5wgb9KUPDL9QEcHzhgA2nSgfKH+g+cIAQI4BP8D5AsD5AwA2" +
                "nSgfP0COA2TXf8D5A4Bfp8VGQYSDoHyBQIykKT/7wHwiQHwigF+nxTiMpCk/78B8IoCLYgF9paA+" +
                "EYDVRkqd/b/AOiwDooCLYgF9f9VGSp37/9k=");
    }

    static byte[] djvuJb2() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAABLREpWVUlORk8AAAAKAEAAMBgALAEWAVNqYnoAAAAtgfq6a1234m1Jnu4CzbSo" +
                "xL3//ipUvBZzyPUAT/9pf6COnZr8XK3Ulf2HLvmv");
    }
    // Smmr bergaris (bendera 3, 16 baris/garis); ddjvu
    // -format=pbm identik byte-per-byte dengan mask.pbm.
    static byte[] djvuSmmrGaris() {
        return java.util.Base64.getDecoder().decode(
                "QVQmVEZPUk0AAACYREpWVUlORk8AAAAKAEAAMBgALAEWAVNtbXIAAAB6TU1SAwBAADAAEAAAACEz" +
                "FMxTMUzF/////////yaimYpmKZi//////////+ACACAAAAAiMxTMUzFMxf////////8mooiXLmYp" +
                "mKF/////////gAgAgAAAACEzFMxTMUzF/////////yaimYpmKZi//////////+ACACA=");
    }
    // ===== XLSB rujukan 3D dan buku luar (MS-XLSB) =====
    // LibreOffice VM tidak bisa mengekspor XLSB, jadi fixture
    // ini dibangun mengikuti MS-XLSB: BrtBeginExternals,
    // BrtSupSelf, BrtSupBookSrc, BrtExternSheet (XTI), bagian
    // externalLink dengan BrtBeginSupBook/BrtSupTabs/
    // BrtSupNameStart, dan token PtgRef3d/PtgArea3d/PtgNameX.
    private static byte[] gabung5(byte[]... bagian) throws Exception {
        java.io.ByteArrayOutputStream keluar =
                new java.io.ByteArrayOutputStream();
        for (byte[] b : bagian) keluar.write(b);
        return keluar.toByteArray();
    }
    private static byte[] le32x(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8), (byte) (v >>> 16),
                (byte) (v >>> 24)};
    }
    private static byte[] varintx(int v) {
        java.io.ByteArrayOutputStream keluar =
                new java.io.ByteArrayOutputStream();
        while (true) {
            int b = v & 0x7F;
            v >>>= 7;
            if (v != 0) keluar.write(b | 0x80);
            else { keluar.write(b); break; }
        }
        return keluar.toByteArray();
    }
    private static byte[] rekamanx(int jenis, byte[] payload)
            throws Exception {
        return gabung5(varintx(jenis), varintx(payload.length), payload);
    }

    private static byte[] xlStringx(String s) throws Exception {
        return gabung5(le32x(s.length()),
                s.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
    }

    private static byte[] selFormulax(int kolom, double nilai,
                                      byte[] token) throws Exception {
        java.io.ByteArrayOutputStream payload =
                new java.io.ByteArrayOutputStream();
        payload.write(gabung5(le32x(kolom), new byte[4]));
        long bit = Double.doubleToLongBits(nilai);
        for (int i = 0; i < 8; i++) payload.write((int) (bit >>> (8 * i)));
        payload.write(0);
        payload.write(0);
        payload.write(le32x(token.length));
        payload.write(token);
        payload.write(le32x(0));
        return rekamanx(9, payload.toByteArray());
    }

    private static byte[] ref3d(int ixti, int baris, int kolom)
            throws Exception {
        return gabung5(new byte[]{0x5A, (byte) ixti, 0},
                le32x(baris), le32x(kolom));
    }

    static byte[] xlsbLuar() throws Exception {
        java.io.ByteArrayOutputStream buku =
                new java.io.ByteArrayOutputStream();
        buku.write(rekamanx(131, new byte[0]));
        buku.write(rekamanx(143, new byte[0]));
        buku.write(rekamanx(156, gabung5(le32x(0), le32x(1),
                xlStringx("rId1"), xlStringx("Harga"))));
        buku.write(rekamanx(156, gabung5(le32x(0), le32x(2),
                xlStringx("rId2"), xlStringx("Cadangan"))));
        buku.write(rekamanx(144, new byte[0]));
        buku.write(rekamanx(353, new byte[0])); // BrtBeginExternals
        buku.write(rekamanx(357, new byte[0])); // BrtSupSelf
        buku.write(rekamanx(355, xlStringx("rId3"))); // BrtSupBookSrc
        // BrtExternSheet: XTI (sup, lembar pertama, lembar terakhir)
        buku.write(rekamanx(362, gabung5(le32x(3),
                le32x(0), le32x(0), le32x(1),
                le32x(0), le32x(1), le32x(1),
                le32x(1), le32x(0), le32x(0))));
        buku.write(rekamanx(354, new byte[0])); // BrtEndExternals
        buku.write(rekamanx(132, new byte[0]));

        java.io.ByteArrayOutputStream luar =
                new java.io.ByteArrayOutputStream();
        // BrtBeginSupBook: sbt 0, RelID berkas luar, string2 null
        luar.write(rekamanx(360, gabung5(new byte[]{0, 0},
                xlStringx("rId1"), le32x(-1))));
        luar.write(rekamanx(359, gabung5(le32x(1),
                xlStringx("DataLuar")))); // BrtSupTabs
        luar.write(rekamanx(577, xlStringx("NamaLuar")));
        luar.write(rekamanx(587, new byte[0])); // BrtSupNameEnd
        luar.write(rekamanx(588, new byte[0])); // BrtEndSupBook

        // =SUM(Harga:Cadangan!B2)
        byte[] tokJumlah3d = gabung5(ref3d(0, 1, 1),
                new byte[]{0x42, 1, 4, 0});
        // =Cadangan!B2
        byte[] tokCadangan = ref3d(1, 1, 1);
        // ='[luar.xlsx]DataLuar'!A1
        byte[] tokLuar = ref3d(2, 0, 0);
        // ='[luar.xlsx]'!NamaLuar (PtgNameX)
        byte[] tokNamaLuar = new byte[]{0x59, 2, 0, 1, 0, 0, 0};
        // =SUM('[luar.xlsx]DataLuar'!A1:B2) (PtgArea3d)
        byte[] tokAreaLuar = gabung5(new byte[]{0x5B, 2, 0},
                le32x(0), le32x(1), le32x(0), le32x(1),
                new byte[]{0x42, 1, 4, 0});
        // =Cadangan!#REF! (PtgRefErr3d)
        byte[] tokGalat3d = gabung5(new byte[]{0x5C, 1, 0},
                le32x(1), le32x(1));

        byte[][] token = {tokJumlah3d, tokCadangan, tokLuar,
                tokNamaLuar, tokAreaLuar, tokGalat3d};
        java.io.ByteArrayOutputStream lembar1 =
                new java.io.ByteArrayOutputStream();
        lembar1.write(rekamanx(129, new byte[0]));
        lembar1.write(rekamanx(145, new byte[0]));
        for (int i = 0; i < token.length; i++) {
            lembar1.write(rekamanx(0, gabung5(le32x(i), new byte[20])));
            lembar1.write(selFormulax(1, 8000, token[i]));
        }
        lembar1.write(rekamanx(146, new byte[0]));
        lembar1.write(rekamanx(130, new byte[0]));

        java.io.ByteArrayOutputStream lembar2 =
                new java.io.ByteArrayOutputStream();
        lembar2.write(rekamanx(129, new byte[0]));
        lembar2.write(rekamanx(145, new byte[0]));
        lembar2.write(rekamanx(0, gabung5(le32x(1), new byte[20])));
        lembar2.write(rekamanx(2, gabung5(le32x(1), new byte[4],
                le32x((3000 << 2) | 2))));
        lembar2.write(rekamanx(146, new byte[0]));
        lembar2.write(rekamanx(130, new byte[0]));

        String relsBuku = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId1\" "
                + "Target=\"worksheets/sheet1.bin\"/>"
                + "<Relationship Id=\"rId2\" "
                + "Target=\"worksheets/sheet2.bin\"/>"
                + "<Relationship Id=\"rId3\" "
                + "Target=\"externalLinks/externalLink1.bin\"/>"
                + "</Relationships>";
        String relsLuar = "<?xml version=\"1.0\"?>"
                + "<Relationships xmlns=\"urn:rels\">"
                + "<Relationship Id=\"rId1\" Target=\"../luar.xlsx\" "
                + "TargetMode=\"External\"/></Relationships>";
        return UjiDokumenFixture.zip(
                "xl/workbook.bin", buku.toByteArray(),
                "xl/_rels/workbook.bin.rels", relsBuku,
                "xl/worksheets/sheet1.bin", lembar1.toByteArray(),
                "xl/worksheets/sheet2.bin", lembar2.toByteArray(),
                "xl/externalLinks/externalLink1.bin", luar.toByteArray(),
                "xl/externalLinks/_rels/externalLink1.bin.rels", relsLuar);
    }

    // ===== MOBI KF8 skeleton/fragment INDX =====
    // Aliran 0 mentah: skeleton0, fragmentA, fragmentB,
    // skeleton1, fragmentC. Tanpa rekonstruksi, "Isi A/B"
    // tampil sesudah "Penutup satu"; posisi sisip INDX
    // menempatkannya sebelum penutup, dan posisi sisip
    // fragmentB memperhitungkan fragmentA yang sudah disisipkan.

    private static byte[] be32x(long v) {
        return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16),
                (byte) (v >>> 8), (byte) v};
    }

    private static byte[] be16x(int v) {
        return new byte[]{(byte) (v >>> 8), (byte) v};
    }

    private static byte[] vwi(long v) {
        java.util.List<Byte> byteList = new java.util.ArrayList<>();
        long sisa = v;
        do {
            byteList.add(0, (byte) (sisa & 0x7F));
            sisa >>>= 7;
        } while (sisa != 0);
        byte[] hasil = new byte[byteList.size()];
        for (int i = 0; i < hasil.length; i++) hasil[i] = byteList.get(i);
        hasil[hasil.length - 1] |= (byte) 0x80;
        return hasil;
    }

    private static byte[] entriIndx(String label, int kendali,
                                    long... nilai) throws Exception {
        java.io.ByteArrayOutputStream keluar =
                new java.io.ByteArrayOutputStream();
        byte[] labelByte = label.getBytes(
                java.nio.charset.StandardCharsets.UTF_8);
        keluar.write(labelByte.length);
        keluar.write(labelByte);
        keluar.write(kendali);
        for (long v : nilai) keluar.write(vwi(v));
        return keluar.toByteArray();
    }

    private static byte[] kepalaIndx(int jumlahData, int jumlahCncx,
                                     byte[][] tagDef) throws Exception {
        byte[] kepala = new byte[192];
        System.arraycopy("INDX".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, kepala, 0, 4);
        System.arraycopy(be32x(192), 0, kepala, 4, 4);
        System.arraycopy(be32x(jumlahData), 0, kepala, 24, 4);
        System.arraycopy(be32x(jumlahCncx), 0, kepala, 52, 4);
        java.io.ByteArrayOutputStream tagx =
                new java.io.ByteArrayOutputStream();
        tagx.write("TAGX".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        tagx.write(be32x(12 + tagDef.length * 4));
        tagx.write(be32x(1)); // satu byte kendali
        for (byte[] t : tagDef) tagx.write(t);
        return gabung5(kepala, tagx.toByteArray());
    }

    private static byte[] dataIndx(byte[]... entri) throws Exception {
        java.io.ByteArrayOutputStream isi =
                new java.io.ByteArrayOutputStream();
        int[] offsetEntri = new int[entri.length];
        for (int i = 0; i < entri.length; i++) {
            offsetEntri[i] = 192 + isi.size();
            isi.write(entri[i]);
        }
        int idxt = 192 + isi.size();
        byte[] kepala = new byte[192];
        System.arraycopy("INDX".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, kepala, 0, 4);
        System.arraycopy(be32x(192), 0, kepala, 4, 4);
        System.arraycopy(be32x(1), 0, kepala, 12, 4); // jenis data
        System.arraycopy(be32x(idxt), 0, kepala, 20, 4);
        System.arraycopy(be32x(entri.length), 0, kepala, 24, 4);
        java.io.ByteArrayOutputStream keluar =
                new java.io.ByteArrayOutputStream();
        keluar.write(kepala);
        keluar.write(isi.toByteArray());
        keluar.write("IDXT".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        for (int o : offsetEntri) keluar.write(be16x(o));
        keluar.write(be16x(0));
        return keluar.toByteArray();
    }


    static byte[] mobiKf8Indx() throws Exception {
        java.nio.charset.Charset utf8 =
                java.nio.charset.StandardCharsets.UTF_8;
        String skel0 = "<html><body><h1>Bab Satu</h1>"
                + "<p>Penutup satu.</p></body></html>";
        String fragA = "<p>Isi A sambel.</p>";
        String fragB = "<p>Isi B tempe.</p>";
        String skel1 = "<html><body><h1>Bab Dua</h1>"
                + "<p>Penutup dua.</p></body></html>";
        String fragC = "<p>Isi C kopi.</p>";
        String css = "p { margin: 2em; }";
        String aliran0 = skel0 + fragA + fragB + skel1 + fragC;
        byte[] aliran = (aliran0 + css).getBytes(utf8);
        int mulaiSkel1 = skel0.length() + fragA.length()
                + fragB.length();
        int sisipA = skel0.indexOf("<p>Penutup");
        int sisipB = sisipA + fragA.length();
        int sisipC = mulaiSkel1 + skel1.indexOf("<p>Penutup");

        byte[][] tagSkeleton = {{1, 1, 1, 0}, {6, 2, 2, 0},
                {0, 0, 0, 1}};
        byte[][] tagFragment = {{2, 1, 1, 0}, {3, 1, 2, 0},
                {4, 1, 4, 0}, {6, 2, 8, 0}, {0, 0, 0, 1}};
        byte[] indxSkelKepala = UjiDokumenFixture6.tambahOrdtLigt(kepalaIndx(1, 0, tagSkeleton));
        byte[] indxSkelData = dataIndx(
                entriIndx("SKEL0000000000", 3, 2, 0, skel0.length()),
                entriIndx("SKEL0000000001", 3, 1, mulaiSkel1,
                        skel1.length()));
        byte[] indxFragKepala = kepalaIndx(1, 1, tagFragment);
        int mulaiFragA = skel0.length();
        int mulaiFragB = mulaiFragA + fragA.length();
        int mulaiFragC = mulaiSkel1 + skel1.length();
        byte[] indxFragData = dataIndx(
                entriIndx(Integer.toString(sisipA), 15,
                        0, 0, 0, mulaiFragA, fragA.length()),
                entriIndx(Integer.toString(sisipB), 15,
                        0, 0, 1, mulaiFragB, fragB.length()),
                entriIndx(Integer.toString(sisipC), 15,
                        0, 1, 0, mulaiFragC, fragC.length()));
        // CNCX: string selector "p" (panjang VWI + UTF-8).
        byte[] cncx = gabung5(vwi(1), "p".getBytes(utf8));

        int panjangKepala = 264;
        byte[] rekaman0 = new byte[16 + panjangKepala + 64];
        System.arraycopy(be16x(1), 0, rekaman0, 0, 2);
        System.arraycopy(be32x(aliran.length), 0, rekaman0, 4, 4);
        System.arraycopy(be16x(1), 0, rekaman0, 8, 2);
        System.arraycopy(be16x(4096), 0, rekaman0, 10, 2);
        int m = 16;
        System.arraycopy("MOBI".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, rekaman0, m, 4);
        System.arraycopy(be32x(panjangKepala), 0, rekaman0, m + 4, 4);
        System.arraycopy(be32x(2), 0, rekaman0, m + 8, 4);
        System.arraycopy(be32x(65001), 0, rekaman0, m + 12, 4);
        System.arraycopy(be32x(8), 0, rekaman0, m + 20, 4);
        int offsetNama = 16 + panjangKepala;
        byte[] nama = "Buku INDX Bos".getBytes(utf8);
        System.arraycopy(be32x(offsetNama), 0, rekaman0, m + 68, 4);
        System.arraycopy(be32x(nama.length), 0, rekaman0, m + 72, 4);
        System.arraycopy(be32x(8), 0, rekaman0, m + 88, 4);
        System.arraycopy(nama, 0, rekaman0, offsetNama, nama.length);

        byte[] fdst = gabung5("FDST".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                be32x(12), be32x(2),
                be32x(0), be32x(aliran0.length()),
                be32x(aliran0.length()), be32x(aliran.length));
        byte[][] rekaman = {rekaman0, aliran, fdst,
                indxSkelKepala, indxSkelData,
                indxFragKepala, indxFragData, cncx};
        int kepalaPalm = 78 + rekaman.length * 8 + 2;
        java.io.ByteArrayOutputStream keluar =
                new java.io.ByteArrayOutputStream();
        byte[] kepala = new byte[kepalaPalm];
        byte[] namaBerkas = "Buku INDX Bos".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(namaBerkas, 0, kepala, 0, namaBerkas.length);
        System.arraycopy("BOOK".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, kepala, 60, 4);
        System.arraycopy("MOBI".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, kepala, 64, 4);
        System.arraycopy(be16x(rekaman.length), 0, kepala, 76, 2);
        int offset = kepalaPalm;
        for (int i = 0; i < rekaman.length; i++) {
            System.arraycopy(be32x(offset), 0, kepala, 78 + i * 8, 4);
            kepala[78 + i * 8 + 7] = (byte) i;
            offset += rekaman[i].length;
        }
        keluar.write(kepala);
        for (byte[] r : rekaman) keluar.write(r);
        return keluar.toByteArray();
    }
}
