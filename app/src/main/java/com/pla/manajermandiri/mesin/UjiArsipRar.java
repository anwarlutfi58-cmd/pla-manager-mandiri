package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Uji RAR4/RAR5 tersimpan, RAR terkompresi fixture nyata,
 *  dan jalur berbahaya; dijalankan UjiSisaArsip.main.
 *  Fixture kompresi RAR ada di berkas ini. */
final class UjiArsipRar extends UjiSisaArsip {
    private UjiArsipRar() {}

    // ---------- RAR4 tersimpan ----------

    static void ujiRar4(File kerja) throws IOException {
        ByteArrayOutputStream arsip = new ByteArrayOutputStream();
        arsip.write(new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00});
        arsip.write(blokRar4(0x73, 0x0000, new byte[6], null));
        arsip.write(berkasRar4("catatan", new byte[0], 0x30, true, false));
        arsip.write(berkasRar4("catatan/isi.txt", isiTxt(), 0x30,
                false, false));
        arsip.write(berkasRar4("data.bin", dataBin(), 0x30, false, false));
        // Nama unicode "caf\u00e9.txt" dengan sandi unicode RAR.
        byte[] namaUnicode = gabung(
                "caf?.txt".getBytes(StandardCharsets.US_ASCII),
                new byte[]{0, 0, (byte) 0xEC, 3, (byte) 0xE9, 0, 4});
        arsip.write(berkasRar4Mentah(namaUnicode, lainTxt(), 0x30,
                0x8000 | 0x0200));
        arsip.write(blokRar4(0x7B, 0x0000, new byte[0], null));
        File berkas = tulis(kerja, "uji.rar4", arsip.toByteArray());
        File tujuan = new File(kerja, "keluar-rar4");
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 3, "RAR4 tersimpan jumlah berkas 3 (dapat " + n + ")");
        periksaIsi(tujuan, "catatan/isi.txt", isiTxt(), "RAR4");
        periksaIsi(tujuan, "data.bin", dataBin(), "RAR4");
        periksaIsi(tujuan, "caf\u00e9.txt", lainTxt(), "RAR4 nama unicode");
    }

    static byte[] berkasRar4(String nama, byte[] isi, int metode,
            boolean folder, boolean unicode) throws IOException {
        int bendera = 0x8000 | (folder ? 0xE000 : 0)
                | (unicode ? 0x0200 : 0);
        return berkasRar4Mentah(
                nama.getBytes(StandardCharsets.UTF_8), isi, metode, bendera);
    }

    static byte[] berkasRar4Mentah(byte[] nama, byte[] isi, int metode,
            int bendera) throws IOException {
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        // ADD_SIZE blok = PACK_SIZE; sisa kepala mulai UNP_SIZE.
        tulisU32le(kepala, isi.length); // UNP_SIZE
        kepala.write(2); // HOST_OS Unix
        tulisU32le(kepala, crc32(isi)); // FILE_CRC
        tulisU32le(kepala, 0); // FTIME
        kepala.write(20); // UNP_VER
        kepala.write(metode);
        tulisU16le(kepala, nama.length);
        tulisU32le(kepala, 0); // ATTR
        kepala.write(nama);
        return blokRar4(0x74, bendera, kepala.toByteArray(), isi);
    }

    /** Blok RAR4; data != null berarti ADD_SIZE = panjang data. */
    static byte[] blokRar4(int jenis, int bendera, byte[] sisaKepala,
            byte[] data) throws IOException {
        if (data != null) bendera |= 0x8000;
        int ukuranKepala = 7 + (data != null ? 4 : 0) + sisaKepala.length;
        ByteArrayOutputStream tanpaCrc = new ByteArrayOutputStream();
        tanpaCrc.write(jenis);
        tulisU16le(tanpaCrc, bendera);
        tulisU16le(tanpaCrc, ukuranKepala);
        if (data != null) tulisU32le(tanpaCrc, data.length);
        tanpaCrc.write(sisaKepala);
        byte[] isi = tanpaCrc.toByteArray();
        ByteArrayOutputStream blok = new ByteArrayOutputStream();
        tulisU16le(blok, (int) (crc32(isi) & 0xFFFF));
        blok.write(isi);
        if (data != null) blok.write(data);
        return blok.toByteArray();
    }

    // ---------- RAR5 tersimpan ----------

    static void ujiRar5(File kerja) throws IOException {
        ByteArrayOutputStream arsip = new ByteArrayOutputStream();
        arsip.write(new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00});
        arsip.write(kepalaRar5(1, 0, vint(0), null, null)); // utama
        // Kepala layanan komentar (CMT) harus dilewati.
        ByteArrayOutputStream layanan = new ByteArrayOutputStream();
        layanan.write(vint(3));
        layanan.write("CMT".getBytes(StandardCharsets.US_ASCII));
        arsip.write(kepalaRar5(3, 0, layanan.toByteArray(), null,
                "komentar uji".getBytes(StandardCharsets.UTF_8)));
        arsip.write(berkasRar5("catatan", new byte[0], 0, true));
        arsip.write(berkasRar5("catatan/isi.txt", isiTxt(), 0, false));
        arsip.write(berkasRar5("kosong.txt", new byte[0], 0, false));
        arsip.write(berkasRar5("data.bin", dataBin(), 0, false));
        arsip.write(kepalaRar5(5, 0, vint(0), null, null)); // akhir
        File berkas = tulis(kerja, "uji.rar5", arsip.toByteArray());
        File tujuan = new File(kerja, "keluar-rar5");
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 3, "RAR5 tersimpan jumlah berkas 3 (dapat " + n + ")");
        periksaIsi(tujuan, "catatan/isi.txt", isiTxt(), "RAR5");
        periksaIsi(tujuan, "kosong.txt", new byte[0], "RAR5");
        periksaIsi(tujuan, "data.bin", dataBin(), "RAR5");
    }

    static byte[] berkasRar5(String nama, byte[] isi, int metode,
            boolean folder) throws IOException {
        ByteArrayOutputStream ladang = new ByteArrayOutputStream();
        long benderaBerkas = (folder ? 0x01 : 0) | 0x04; // + CRC ada
        ladang.write(vint(benderaBerkas));
        ladang.write(vint(isi.length)); // ukuran asli
        ladang.write(vint(0)); // atribut
        tulisU32le(ladang, crc32(isi));
        ladang.write(vint((long) metode << 7)); // info kompresi
        ladang.write(vint(2)); // sistem operasi tuan rumah (Unix)
        byte[] namaByte = nama.getBytes(StandardCharsets.UTF_8);
        ladang.write(vint(namaByte.length));
        ladang.write(namaByte);
        // Area ekstra: rekaman waktu ubah (jenis 0x03) untuk diuji lewati.
        ByteArrayOutputStream ekstra = new ByteArrayOutputStream();
        ByteArrayOutputStream rekaman = new ByteArrayOutputStream();
        rekaman.write(vint(0x03));
        rekaman.write(0x01); // bendera waktu: Unix 4 byte
        tulisU32le(rekaman, 1700000000L);
        ekstra.write(vint(rekaman.size()));
        ekstra.write(rekaman.toByteArray());
        return kepalaRar5(2, 0, ladang.toByteArray(),
                ekstra.toByteArray(), folder ? null : isi);
    }

    /**
     * Kepala RAR5 lengkap. benderaKepala dasar ditambah bit ekstra/
     * data sesuai isi; CRC kepala dihitung atas vint ukuran + isi.
     */
    static byte[] kepalaRar5(int jenis, int benderaKepala, byte[] ladang,
            byte[] ekstra, byte[] data) throws IOException {
        if (ekstra != null) benderaKepala |= 0x0001;
        if (data != null) benderaKepala |= 0x0002;
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        isi.write(vint(jenis));
        isi.write(vint(benderaKepala));
        if (ekstra != null) isi.write(vint(ekstra.length));
        if (data != null) isi.write(vint(data.length));
        isi.write(ladang);
        if (ekstra != null) isi.write(ekstra);
        byte[] isiByte = isi.toByteArray();
        byte[] ukuranVint = vint(isiByte.length);
        ByteArrayOutputStream blok = new ByteArrayOutputStream();
        tulisU32le(blok, crc32(gabung(ukuranVint, isiByte)));
        blok.write(ukuranVint);
        blok.write(isiByte);
        if (data != null) blok.write(data);
        return blok.toByteArray();
    }

    static byte[] vint(long nilai) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        do {
            int b = (int) (nilai & 0x7F);
            nilai >>>= 7;
            out.write(nilai == 0 ? b : b | 0x80);
        } while (nilai != 0);
        return out.toByteArray();
    }

    /** RAR4/RAR5 terkompresi fixture arsip nyata
     *  (bagian RAR dari uji varian terkompresi). */
    static void ujiVarianRar(File kerja) throws IOException {
        // RAR4 terkompresi metode 0x31 (rar CLI): data/kecil.txt
        // "halo dunia\n" x10 + data/kosong.txt kosong.
        File rar4 = tulis(kerja, "fixture.rar4",
                dariBase64(FIXTURE_RAR4_KOMPRESI));
        File tujuanRar4 = new File(kerja, "keluar-fixture-rar4");
        int n4 = MesinArsipRar7z.ekstrak(rar4, tujuanRar4);
        StringBuilder halo = new StringBuilder();
        for (int i = 0; i < 10; i++) halo.append("halo dunia\n");
        periksa(n4 == 2, "RAR4 terkompresi jumlah berkas 2 (dapat " + n4 + ")");
        periksaIsi(tujuanRar4, "data/kecil.txt",
                halo.toString().getBytes(StandardCharsets.UTF_8),
                "RAR4 terkompresi");
        periksaIsi(tujuanRar4, "data/kosong.txt", new byte[0],
                "RAR4 terkompresi");

        // RAR5 terkompresi solid metode 3 (rar CLI): teks.txt +
        // audio.bin (delta kanal 2), CRC kepala diperiksa mesin.
        File rar5 = tulis(kerja, "fixture.rar5",
                dariBase64(FIXTURE_RAR5_KOMPRESI));
        File tujuanRar5 = new File(kerja, "keluar-fixture-rar5");
        int n5 = MesinArsipRar7z.ekstrak(rar5, tujuanRar5);
        StringBuilder teks5 = new StringBuilder();
        for (int i = 0; i < 200; i++)
            teks5.append("Halo dunia! Pijat Lutfi Anwar di Lamongan. ");
        periksa(n5 == 2, "RAR5 terkompresi solid jumlah berkas 2 (dapat "
                + n5 + ")");
        periksaIsi(tujuanRar5, "teks.txt",
                teks5.toString().getBytes(StandardCharsets.UTF_8),
                "RAR5 terkompresi solid");
        periksaCrc(tujuanRar5, "audio.bin", 20000, 0x72e6db98L,
                "RAR5 terkompresi solid");
    }

    static void ujiJalurBerbahaya(File kerja) throws IOException {
        ByteArrayOutputStream rar5 = new ByteArrayOutputStream();
        rar5.write(new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00});
        rar5.write(kepalaRar5(1, 0, vint(0), null, null));
        rar5.write(berkasRar5("../jahat.txt", isiTxt(), 0, false));
        rar5.write(kepalaRar5(5, 0, vint(0), null, null));
        File tujuanRar = new File(kerja, "aman-rar5");
        periksaDitolak(tulis(kerja, "jahat.rar5", rar5.toByteArray()),
                tujuanRar, "jalur berbahaya", "RAR5 jalur ../");
        periksa(!new File(kerja, "jahat.txt").exists(),
                "RAR5 jalur ../ tidak menulis di luar tujuan");
        List<String[]> jahat = new ArrayList<>();
        jahat.add(new String[]{"../jahat2.txt", "isi"});
        periksaDitolak(tulis(kerja, "jahat.7z", UjiArsip7z.bangun7zSederhana(
                        new byte[]{0x00}, null, jahat)),
                new File(kerja, "aman-7z"), "jalur berbahaya",
                "7z jalur ../");
        periksa(!new File(kerja, "jahat2.txt").exists(),
                "7z jalur ../ tidak menulis di luar tujuan");
    }

    // Fixture RAR4 terkompresi metode 0x31 (rar CLI).
    private static final String FIXTURE_RAR4_KOMPRESI =
            "UmFyIRoHAM+QcwAADQAAAAAAAABtEHQgkDMAHAAAAG4AAAADTHdtvoM9kl0dMQ4A"
            + "sIEAAGRhdGFca2VjaWwudHh0ALDGOxMMwMvsy/EULXSHASEDrP/JndXqtexvzR7B"
            + "DDJAbeF0IJA0AAAAAAAAAAAAAwAAAACDPZJdHTAPALCBAABkYXRhXGtvc29uZy50"
            + "eHQAsJAIE8Q9ewBABwA=";
    // Fixture RAR5 solid metode 3 (rar CLI 7.01).
    private static final String FIXTURE_RAR5_KOMPRESI =
            "UmFyIRoHAQBruzTMCwEFBwQGAQHiroAAMIdJsSkCAwvQrQAEoJwBsIMCmNvmcoAD"
            + "AQlhdWRpby5iaW4KAxNY7CRrLCRyA44c3BSAdVVmIWiIAEcGfQNgRUmCwMNCpYSJ"
            + "QqFRQsIpglIUrxhhMEwSJ9AzBUQqEpgoQpFCSoSKSJYBY1lYfDzx/81vnXVPPP3/"
            + "8/vS/XoHrfN9a381rm++/TXWua/O+973reua5z581re+c669Lf/gAQBOAbUkJCXe"
            + "b0pKqzi2XL5x4127g+nIzVP+UzCY7M6V/5fa9FRbL4vNWh2XF6ninq+5X1aZcy7a"
            + "7dcjndeRlpqe+FPV19jY2NhXVVLRTszKR/V5vE2z06NbFhE21VM33efvtZncgr3j"
            + "7++V6vH2Wiyy+qXX5+/yx3Q4u21ehzTTjsQr4G+p6YlJCPiTd02+KmEXGFmbnPT7"
            + "Pgc3ryntrLcoLTPntZwOhJTthdMCwt+l28JG+b4/dJwGJymc0uy3/Kie14PNOT9J"
            + "U1lfZI++19bU0dB6vN4O1E8nf7P+M5k1/AJP2+PljYTb6VvYcBdLCdkufwNZnmZa"
            + "ULdWeyU6/N4Gz0zm3MzCuYRUvadd0m7GSrwnX7Aq+Ix+UzWi1W34vQjvNRfS6qmK"
            + "y2i2XH6sr7/5vCvkc7rN/z+7N1NqTcKxNbpqn6A5vVj5SZnaKm+VdYArqun+M96Z"
            + "aR63P5G61rtmWVavtxr57xdPi7LQtS9e7ZUTPa5b/pcxjsImfmmmpHpwe61+kzuW"
            + "ZcWs4NSULwlpKRdklLvCgpYPD2l+9eGbpv6TMJj8xpn/l9uZqTI0VxupJ+6wuN9W"
            + "yvPNUVdcOWVhWjx+enTLsWFTf0DnBwwPH1eNstHlQ0Qmq0WZDgL8JdkoYztoOCGt"
            + "tygtszkb2AYm/Sv4xfBsx7YWf3/1hXsxPK3+yDf0n7/DyxvKf/4bgV/skefvxLbW"
            + "e3xA2Wnz4Va/3tNu6SQlJiffsDhsSTqxPebR7LjxYLyM9VTak4TbcSF6nclJn2UV"
            + "LVVtjYhqPgLx91rtHmMgtXwEn0+NsdC0idkytdzQW71zxnBb1eUtIR+9Jd5LM6JJ"
            + "TVOHMm9FRbb6L4gX5ayGZdteN+NmvFhZWFd8qWi9nnlI/qEap0yxNRNyHO3+rzmQ"
            + "V0z70Ur1ONstERdPnRebt9CANmsoInXhKuxKde7+SSTPVlvva0zOT3wOh3xMwDsm"
            + "SheByYoNBR1NaVqKSfnPKRyd/stLnGjE4BIN2BbnXzomSD7JTrcwltZmFbwipfCC"
            + "iffsArkOGi1e24wl2VMVl9Fs+PFyxkcfCbWm4XGtegetscKFbCvq6crzuRudc7N+"
            + "Qw99uAeKBdvlrp5ntQiNFFfTJdKCOEYrDiklchlg8npyU2M3HMExAOOG5X1byGZd"
            + "9duoEelpY9BvNqqJogjDG8fV4oVMHl7fPI0JOG/+BlhSu04EL1/Gcvi0zkREl7LG"
            + "6ics2BBpiCpeluxDf0n7fDyRvK27y34w3e6COPjNh1C21ZTZDT/Czb8boR4mLy2j"
            + "2fIi5X4fi8LBu8BOCSWVVahnwnpqV73X53HA3spyunpPpHMovXu10/n7VmP4TSzU"
            + "iDXDFFCpF3AqlHkbeMKMqQZXRbPjdSUNfgoHQD7jlfYH+8MRWTf1UTUgFlE6iATZ"
            + "CPxwvbskphK6Q6EETxltmz5u+HGt6NFIrxR/ylYDFZTOmOeHyhIR5uvtAyPN8QgJ"
            + "BuwZuYb/c6/1yPPRorPZLD3pA8R5nx4j727JZY05rRazb8WIj/N8A5c0sbJZ573/"
            + "Q73q+Q2AF99LVHEebJ9p7uTXCunvD04DYurSuh7MJt/4zGNVUz8U3pFzYcEVSLQM"
            + "jpO8g+pJTdQTmgRxr8HjgsRm7Emz4j5WoB5zOI/al0yzDhLygw++1WdZcKmfehBs"
            + "dE1L6nc/nQmOaEoQfCT3aGt98W2dy1oPbY3XBMWYHDhGBDtN/CAPTpB70ThGIF5I"
            + "MZf7nXTveNnQ1Zt+NUz+ldGcJ+t2v+Ky7sCX+H4vKxkUcfOfIk4YGrF9E77//7qy"
            + "lmGWt0bey4cp0uK+OrSuAmAt+NVS5S+mRiic5lWXFWh4pSEP5sAd+bp/7Dp9xze3"
            + "6am3Icyuj2fH6pRcyGad9du4Hn9iRlyaw+0JPTRXhC/3UTXc5291RF3+1FKEaHK4"
            + "lTudlReQz8NLEE8b3PUA7AzP63gdETGh7QEsOmO9sk9PJ893wGcj6/CX7HK2zy3M"
            + "BHrEyOHvVsrJ3/b95JhW1b/gZKJRwRXgiYIwBtpyIyW+H5vKxkiOh3pz5WtPwuON"
            + "t+JDdXueM9sThT0nThN7uFd7ZPpQD465RdULXTefso4+ZhiVbv+Kb0FHcVBQxTwa"
            + "0F52G75JyoMx5rT7kj5W6+4kjkdTx+6xud+W8jmihJ4ctHV+vzykcc2r055ZhVkJ"
            + "Dhwt3+1D47Nm1qxKldLKhKuoF5XCk/teCwjhE1wGjP63gkWV2wTFmdNueX2Zij/B"
            + "mnO6baF5+3Vle/2YmD32yeQKiR9fec2zy24xUJ5yOPmSWb1bKv2SfW5fA2JOMXBT"
            + "6sE6PVv4n1C7AlzLIYgFsTsNjmt11W3gIWLGFlMW7gDJh75b672+ERcBMBb8bg7v"
            + "+KX096KgtzZhkyEn+E54gj1COGm3XMjvT8rdfsRltHtCJ8hcEgRf/OrQnijupzEB"
            + "BvH6p/TIQwGQMoB1DY0Xk7XPRny0OZyeOXkTxTkMTi5hV1haG501CE91bcL4uHOF"
            + "EeAnGm7UxSElIQZ8v8dXUFTzNs+Iv92I64WC/3KunBMiGdAXNKW3kqXms2/HiO4K"
            + "1u20gYyW+P5TVhGK94PQkSE8OrG+87YoX2kw4NEcvdwrfb4YqAfNAa1U8xG8rbfw"
            + "3BpBNaKieJxJQEMazhZecMRuuZHk4k0XKT9lclE2wB15IJZ+wyPNqDGHKf0mes2y"
            + "4QyPRPPmhacSpXMg4/DEJZySJhGFXGJobtBp33gw3YlZ6uOIHC6PfnjY43MKYLFN"
            + "OeHaEvk2U3plQ0Htnlsxipcq3193nb3V5wFrF2OmcgIcUz4lpl6EagnqRgGDLu4J"
            + "cyzks+98GIkZyqtaeriw3VkDHtUXdwLb672eDpcQN6tVMZ5b2LB3f+aX0d6Kgd1r"
            + "XcVCnimq4dgPN7yep4BXDT7rmx00BfNyOr45+yuYdJr93BD4hCJOP6YmVIJhgMmF"
            + "S/tQSnTRx8asQpXOxI50A/PTqM/86sq3oSNlfdXW++rjQ5keA2DxqLNvM7cxSfhL"
            + "wOLK9IHroKRDCfV5AQe+2LyJ9PfL9fkvzw2sAJzvWY/mRWU+2VU74ozl75FeGw4Q"
            + "mpY3BK6+TrBPiFrN5DMxzoSU5VHWx11b+e+2zDI9phIzncbcvYFk8ioDYaDJrih+"
            + "gIDcxYNL/FISdypRAOH8zxHK6pv1ecMyZrUbrmx/pqrco4nLIEX46CxuaiunDvYk"
            + "pebRPGstOqfIfc/lWFVDHiYRL+qAQ0iS4Nq9aHMDqMd+Si9fRK8GTz+u4XR8IcdZ"
            + "s29rzkYITgjUQytF4JPN6FeOUUv14MjFh7psgJJxkIXC6cuyPNn9e3/jdHuef4fY"
            + "R9getL0f5TcOGIkfWBXxzac4sLFyHj9CHSPfPeg4ce9G3EW4PEAtm8xngJHdJdzL"
            + "CJ4nxNUFJWw7Bkcvnnl8PKkLgaaAv5Z2fRLoormSBvBiG13ypKL1lOEHGK14/qn9"
            + "Hcht49OJqCU6UBsDXKyoAEOpS//66tMTb6ieONZ2/QHkt7q64X1daHPXcKJ8E980"
            + "gXtgu4dOCKjg0v/l4+IkRB758ec2zYhUupHWM2MCncq31BzeRWE+1jXIRTQ7Zhkc"
            + "cUEj4/ZIwIvko/ynLLODomtopBfLGuOlDrcxgrZ0l0ya5ev1SzHY5L8XGEikDuBF"
            + "9BvAy9gIckAicEcQdyaqreo4nLhlaCyuakBGfKCL4elOXw30KqaPA4sisjfvxCqN"
            + "ysRNqLhcB/x1d/LeHC9lFeCMmHwi6jc80H5S8GLywTFoeP7kkqKP3HI1BeCFO7fS"
            + "iluvB7V4bMWqXGsnJAces5kA+uTi+Xvh6ljiSA4sL7G0uJzj9GQmKP6pOBYGx3fY"
            + "LreT4/0nGRoqIkkC9BR6sS8s+ef4GXjO7gRQDEmWweYLaxYJL+5kZ8ndxJOfuSS7"
            + "knCHwjwI6hN5V0V43cLHzVXb1FfOQIbooruScCYgYgEH3pEaglM/um9EfCgY8Ilf"
            + "WgkzaAZ2Qal1zLQMKlmYJhuzKz5R0D7vmkKoEYr0g41Z7TvqDJnflW15bNlXx5cW"
            + "ZeE6xlO41nq7tmP4T8hf4z7ZkRDy0dXgljEsjS4u2s3BxFeCdIajAzm6Ml66u2Xp"
            + "Xx5n8X2n995HdjOdxRFi924PDAtG8pnhuYcElfzSTPdiYHcvY+oQs/gRATVc27hT"
            + "XBRxRMZ46GyuikLBA8k1Pl5SUM7MScccfTuDvH9U3ojobdvTgyKyV9Z/xWbNuUIs"
            + "A8NBaMcu4bAXxPu4y+haAbUrcb6u5Rz1/DNjzvbmaX8XfB4tqcjp1DthVgJiBt1D"
            + "BbV4axJCH3g4yrCfaqr1+ED4QQqniQenWpwdnt/5AKM2MbHfawXXMnh4cR3/XVnM"
            + "e26HVv/Fhy7aOrLTmsJUAd+J4mvdGhbT/1SebsWbNpNGbca12zbUMSj29qSsFyBC"
            + "EfIzK4ak03VXBSX2t22pFDZXUo+Cl/J5ZDllWBVTP6ppmPhSGMMn0kaK0DSvKNxs"
            + "Z+X7MOdPL/aOrPcAe6l94cN2ZYK9k3QT6JJoUH5FfRhB9P48AUjSvWgn53bMUabk"
            + "IdDmbyCunIHhi4Qx1aLxDiieHSJn4/cOkB5QtGf15E6QsGJjBas+U3w9h6/vehbs"
            + "esqFtDwwLSf/ZyDftIT96SZkInkbl7EWC7ZhkenITq+GcPw44mkJqruClisu77WB"
            + "jJWh+ZxmcHgMaXllXj19DgxObvNQ4saqlfQHDIXr8aWIfXrQZjJ40U/cMS66jaiI"
            + "7ni7lCIoVEfzmxxRganJGTgu2i8Wh4lII44M66p3X50JLu14tSuNX6pBHHxxPJwL"
            + "5pc8OpB6WvYlH9krA4xtNSf2nLTO56/hRILcM4wJVApz++gPF3GsOEVnrJczUnms"
            + "2bW3GEUYTjiW/uSRNKtiIZb7lRfhnPlak1YZM3qd3DdybJaxyCCgEElKM5ZHlIbp"
            + "czgnz800zHQu71Djj1ZJBFDjoJPgPzUkMSJ43xCoRBzGg1IlBX3IOw4cVJgVgwpk"
            + "wQ50xDpJHu9Uud3gDpEYHFAmzanNsqunWr5evwB/hyaxFA5aSSELJ13N3fPRo7nj"
            + "C2PG1gyT8aC5w+j3wKCuxtuheyCSyysC7DcZ/EvQeibDg8ptIZJGPbs45VjCn/6v"
            + "F7U1VbIIJ9ZmVxet3DSE3V3ECLNsZLErxt6LPoeFiBp3JqLObu9Q4Maqk/T3A1+g"
            + "ya9friM1Dq3jSy+3/CrxL0+8SG7MuQorxuJFSc+Qxi039XdVEIjpOYnaClHTkv3+"
            + "wRsDy6fOhletAmuFXN9wDiJOA3oxVP9JzZ2J7syRgiH4il/tPWgxPfnay2qCwxtu"
            + "iIh4vulDljZHKYSLh+KjfttY1dQtoeFr3NnWk40FtdI2CecD+Nv3+ySJpd2O9hBE"
            + "5YZc2H1AxbWjj4R9LopmRnygyypQyppaArwTI/i/3nKY8PhA6ZRdDKgfUV4aDIhl"
            + "+3V2h42d+3VFeIftS1AU0Gv4nSAlKrG46kVMweMas+M8/7DKz3x6rP3ePmkcGZdU"
            + "rrZUMrGAy5qoVkV079HOrykDPH3/JJEFfZMq4u2tPf5SsEwh7AmTc9fxOj4J2stw"
            + "u4IKF0vXVtQCJLo8PXObPh0/+qMZgUn7B45LUDA/8dWpqy2wZJrctK+b6Ei5Ocqr"
            + "Unq+Qzep3kPITdZcVPFWbNvWQLqZxQeiD1e6jHzzAhOFtNRnilKDdahwxyqk/Of8"
            + "J3JkV8/LRsOi7+LEPScmQWXJRXml02AfqlKwkeFVF5hiP8kk+KJ4ySDsHjNAuhou"
            + "CfXfLr4lmP4y4ZO/VSTvRGBbVf8DJFeD67ve5B6BXgHmpP1elpoQInv+whZM9nCn"
            + "wK2bq/f7CYYzYdqwcLXZ8TyddGiivxme4DWDf+BkSg76EjAWsl6B6jYs0GLiBIOI"
            + "7I8LlYV7ZVpxZTtgzWPVUj5+4LmC4WHulo2GJb2hiXcMWEn5hjpziQ/alycRlNAD"
            + "xBZHBHHyPmachgyufRk45fTjvFMFEeaL3oCrgfHGQL67ZfFKNvq5oRkwybaqmc8A"
            + "Xlya8gwLSspWa8Wbq7ynqODJzbtrTyk+6XgmFuBG+Wl/V6WwxQLeoLDI3aF73As8"
            + "Xws24Vc0iKnA6xmvGYFI+/x88h0eO/vejNif2GRworLWMOaUVHXDWCndCwNbwCXo"
            + "fpdlNeZ3F5DG9/yeo7YIQp4Tu0ES/zSTPb5gMcFHontcOLl+uFeV1Ah7aOrTz69C"
            + "2IGnQbCA6UnQfVKwjG4o0VCx/oIVjalDnMKURRBPJGNDpM1kl1SufzoPHFmXzR8L"
            + "utS4A/QuwO4sH/V4WTrvrdxAxPembPaH5ibXl+5PY8xOTHOJE+AKyyN2iGelBr0I"
            + "TM+OQjIXiv+rOp9tq5ySiAMxviF3bGDApH2BEch/1js4DEw+qhbvwTomcDOVlxVM"
            + "W2PD9BdeWR/h9lN8gd/yzc+hleQewhsEjueIG5OYNI+c94YlGinMrKxsNwh3/oZF"
            + "j8GhEdQeKg+qWrMhoYN4VcYDaizqHlPR+6a8kj2IiBKqN0sgcg2JUbfVTXcRx8K+"
            + "oG8fHkb+5JC+bmBikD+UrBsTc8bbk9iYMuExXg9lbbr2M5wlmGSOwfINEglHVsxy"
            + "verYTwQLKd+SIF9d2spMSEQSUQT+LYM+blxkmOWw7qt6RW3JTYCIMN2U8QDY72DH"
            + "iAhJw+aYKWbmbnUZkTwBaF2+DroNQpbmSICH7XkHLmo4hq0D5AdKUIwgnc9FP/YX"
            + "M/OGXp9K7sK4XLKfBtHbLL6jbqqajymFHKgHJ3uwHn+SSKBLKPPwlKrC3PO25Mb5"
            + "qb9KC3k0cfCbfe1ljb9E97njQ/WEpz7ZhlKHIB/1YU8EiZyZsOm/mjlzOwfqLrNG"
            + "4tI8OFjac35CK8XpYyJScrbkqYttDLgVBN8ZE8an/HV1J7FIOeyhXtczdaYi7WRO"
            + "tFng7QhnETRieXX7ic7tkXNRxLS6vkB0/FQk5t63oqsAnqR3i86JTZ8BMGQyM09V"
            + "BkjO/9mjSPmR+AEkt/Wpalq3gwNsxqszKxWlqnHDxQY39jY7ZUySJFH4YwbihwPh"
            + "eawsu+WPgIJiR4p1BMfrVkKHDTMccRW4qq2oLkFEnmDcJ5dJ/eFy0evKytbUFyCj"
            + "Kkpg5+AUrtNRO9w1LUrfK9la+lk7Sou75qwsmOvxfW7ylrd87vilflTwD/bzpywS"
            + "dzAfUgt+b6UYbCHZL0gsbh6c8NoRHWS/bMSWWS9LmQw1guwMZ6ELKgXYqwVS2Pf2"
            + "+da/dVLbTrWgwlxjDH+5W9VCELECsi93jP+mKJMhqn0HbwFjGO8jFEMOj6auoFAT"
            + "i6ayXwzn5+fpgLsIMcGbxYeOYQcCGmRlC9+GmQ/5+dPXwXDl+ZBfvUFBcCCoDtrG"
            + "R5W8xoZ707m5/QCeZ7bvZTHTCXze8Gy7MQXZEu0PgOdjx8uSeJCOg/fX+rpluvu2"
            + "Pu4P4XOrJdTsJQXMB9SC36dMADrJSNhNw9ORXK3zGhEb3vNdr5tNUCeuWDHMg6gY"
            + "z0IExVgqGOcuS2fa/p5xy0x1oO8i93jYgMTUSiUAVB+URJITgDZ9taHB1FNDQ2tn"
            + "6RYjFJllNzgLgLgbg7hbhiTJJJscczd7R7lXt3uTMtvNQsTLkWOripl9n7p5r3t0"
            + "hDnMXGG46KKFhCgCAwungAAEmMMAsIMCILkd0MADAQh0ZWtzLnR4dAoDE1jsJGsw"
            + "X3ADRDokjGu0JzFILoSkqG8JDX0ECApxuCf8SDZaWkSvgkc6TJpMmkyYbGscKg4D"
            + "BrcAALcAAIAAAQJRT+LxpYoyANIuLjCHSbEpAgML0K0ABKCcAbCDApjb5nKAAwEJ"
            + "YXVkaW8uYmluCgMTWOwkaywkcgMdd1ZRAwUEAA==";
}
