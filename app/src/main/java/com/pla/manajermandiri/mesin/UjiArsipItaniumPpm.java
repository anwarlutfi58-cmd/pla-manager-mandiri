package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** Uji RAR4 Itanium dan skenario PPM nyata serta PPMd 7z;
 *  dijalankan UjiSisaArsip.main. Fixture kecil di berkas
 *  ini, fixture besar di FixtureArsipItaniumPpm dan
 *  FixtureArsipPpmSolid. */
final class UjiArsipItaniumPpm extends UjiSisaArsip {
    private UjiArsipItaniumPpm() {}

    static void ujiPpmTerbukti(File kerja) throws IOException {
        // RAR4 blok PPM nyata (rar CLI): data/kecil.txt halo x10.
        File ppm = tulis(kerja, "ppm.rar4", dariBase64(FIXTURE_RAR4_PPM));
        File tujuanPpm = new File(kerja, "keluar-ppm");
        int nPpm = MesinArsipRar7z.ekstrak(ppm, tujuanPpm);
        StringBuilder halo = new StringBuilder();
        for (int i = 0; i < 10; i++) halo.append("halo dunia\n");
        periksa(nPpm == 1, "RAR4 PPM jumlah berkas 1 (dapat " + nPpm + ")");
        periksaIsi(tujuanPpm, "data/kecil.txt",
                halo.toString().getBytes(StandardCharsets.UTF_8),
                "RAR4 PPM");
        // 7z PPMd nyata (p7zip): teks-kecil.txt 2600 byte.
        File ppmd = tulis(kerja, "ppmd.7z", dariBase64(FIXTURE_PPMD));
        File tujuanPpmd = new File(kerja, "keluar-ppmd");
        int nPpmd = MesinArsipRar7z.ekstrak(ppmd, tujuanPpmd);
        periksa(nPpmd == 1, "7z PPMd jumlah berkas 1 (dapat "
                + nPpmd + ")");
        periksaCrc(tujuanPpmd, "teks-kecil.txt", 2600, 0x09E13329L,
                "7z PPMd");
        // 7z PPMd memori model 64K: restart model di tengah berkas
        // 53664 byte harus sama persis dengan encoder.
        File ppmdRestart = tulis(kerja, "ppmd-restart.7z",
                dariBase64(FIXTURE_PPMD_RESTART));
        File tujuanRestart = new File(kerja, "keluar-ppmd-restart");
        int nRestart = MesinArsipRar7z.ekstrak(ppmdRestart,
                tujuanRestart);
        periksa(nRestart == 1, "7z PPMd restart jumlah berkas 1 "
                + "(dapat " + nRestart + ")");
        periksaCrc(tujuanRestart, "isi/teks.txt", 53664, 0x2A8E71DAL,
                "7z PPMd restart mem64k");
    }

    // ---------- RAR4 Itanium + skenario PPM nyata ----------

    private static final String[] KATA_PPM = ("pijat lutfi anwar lamongan "
            + "babat kebalanpelang harga enam puluh ribu jam terapi capek "
            + "perut anak sehat badan ringan pelanggan datang rumah jalan "
            + "kenanga desa kecamatan kabupaten jawa timur indonesia pagi "
            + "sore malam hari terima kasih silakan hubungi nomor telepon "
            + "janji").split(" ");

    /** Teks paragraf berulang bervariasi, isi fixture PPM solid. */
    static byte[] teksPpm(int berkas, int ulang) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < ulang; r++) {
            for (int baris = 0; baris < 10; baris++) {
                for (int j = 0; j < 12; j++) {
                    if (j > 0) sb.append(' ');
                    sb.append(KATA_PPM[(j * 7 + berkas * 11 + r + baris)
                            % KATA_PPM.length]);
                }
                sb.append(".\n");
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Teks bernomor baris, isi fixture PPM ganti LZ. */
    static byte[] teksBernomorPpm(int berkas, int baris) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < baris; i++) {
            sb.append("Berkas ").append(berkas).append(" baris ")
                    .append(i).append(": ");
            for (int j = 0; j < 10; j++) {
                if (j > 0) sb.append(' ');
                sb.append(KATA_PPM[(j * 7 + berkas * 11 + i / 100)
                        % KATA_PPM.length]);
            }
            sb.append(".\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Kode mirip x86 CALL/JMP rel32 rapat, isi fixture saringan PPM. */
    static byte[] kodeX86Ppm(int panjang) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int i = 0;
        while (out.size() < panjang) {
            out.write(0x55);
            out.write(0x8B);
            out.write(0xEC);
            out.write(0xE8);
            tulisU32le(out, 100000 - i * 13);
            out.write(0xE9);
            tulisU32le(out, -50000 + i * 7);
            out.write(0x83);
            out.write(0xC4);
            out.write(0x10);
            out.write(0x5D);
            out.write(0xC3);
            i++;
        }
        byte[] semua = out.toByteArray();
        byte[] hasil = new byte[panjang];
        System.arraycopy(semua, 0, hasil, 0, panjang);
        return hasil;
    }

    private static void tulisBitUji(byte[] data, int mulai, int jumlah,
                                    long nilai) {
        for (int i = 0; i < jumlah; i++) {
            int bit = mulai + i;
            if (((nilai >> i) & 1) != 0)
                data[bit >> 3] |= (byte) (1 << (bit & 7));
        }
    }

    /**
     * Kode mirip IA-64: bundel 16 byte template campuran, slot
     * cabang opcode 5 ke target tetap (relatif positif dan
     * negatif), varian qp/bit9/bit33-34, sesekali opcode 4 yang
     * tidak boleh dikonversi, ekor 13 byte bukan kelipatan 16.
     */
    static byte[] kodeIa64(int berkas, int bundel) {
        int[] template = {0, 8, 18, 0, 12, 16, 14, 22, 0, 8, 24, 28, 19, 23};
        int[] mask = new int[32];
        mask[16] = mask[17] = 4;
        mask[18] = mask[19] = 6;
        mask[22] = mask[23] = 7;
        mask[24] = mask[25] = 4;
        mask[28] = mask[29] = 4;
        int[] target = {0x40000, 0x80000, 0xC0000, 0x10000};
        long[] pola = {0, 0x123456789AL & ((1L << 41) - 1),
                (1L << 37) | 0xABCDE, (2L << 37) | 0x11111, 0x7F3D2};
        byte[] out = new byte[bundel * 16 + 13];
        for (int i = 0; i < bundel; i++) {
            int pos = i * 16;
            int t = template[(i + berkas) % template.length];
            tulisBitUji(out, pos * 8, 5, t);
            for (int slot = 0; slot < 3; slot++) {
                long instruksi;
                if ((mask[t] & (1 << slot)) != 0) {
                    long ekstra = ((i + slot) % 4)
                            | (((i + slot) % 2) << 9)
                            | (((long) ((i / 3 + slot) % 4)) << 33);
                    if ((i + slot) % 101 == 50) {
                        instruksi = (4L << 37) | (0x12345L << 13) | ekstra;
                    } else {
                        int rel = ((target[(i + slot + berkas) % 4] - pos)
                                / 16) & ((1 << 21) - 1);
                        instruksi = (5L << 37) | ((rel & 0xFFFFFL) << 13)
                                | (((rel >>> 20) & 1L) << 36) | ekstra;
                    }
                } else {
                    instruksi = pola[(i * 2 + slot + berkas) % pola.length];
                }
                tulisBitUji(out, pos * 8 + 5 + 41 * slot, 41, instruksi);
            }
        }
        for (int i = 0; i < 13; i++) out[bundel * 16 + i] = (byte) (i + 1);
        return out;
    }

    /**
     * Kode IA-64 tepi untuk fixture 7z: 1030 bundel pas tanpa
     * ekor, template campuran, slot opcode 5 (sesekali 4)
     * dengan qp/bit 6-8/bit 9-11/bit 12/bit 33-35 semua pola
     * dan pasangan tanda/imm20 tepi (termasuk rel negatif
     * dan limpahan imm20 ke tanda). Bundel terakhir template
     * 22: slot bit 9-11 nol, tujuh, dan rel -1, membuktikan
     * bundel penuh terakhir dikonversi penyandi 7z.
     */
    static byte[] kodeIa64Tepi7z() {
        int[] template = {22, 16, 18, 24, 28, 0, 23, 19, 17, 25, 29, 8};
        long[][] tepi = {{0, 0}, {0, 0xFFFFF}, {1, 0}, {1, 0xFFFFF},
                {0, 0xFFFF0}, {1, 1}, {0, 0x12345}, {1, 0xF0000}};
        int bundel = 1030;
        byte[] out = new byte[bundel * 16];
        for (int i = 0; i < bundel; i++) {
            int pos = i * 16;
            boolean terakhir = i == bundel - 1;
            tulisBitUji(out, pos * 8, 5,
                    terakhir ? 22 : template[i % template.length]);
            for (int slot = 0; slot < 3; slot++) {
                long instruksi;
                if (terakhir) {
                    long[][] akhir = {{1, 0, 0x12345, 0},
                            {2, 7, 0x23456, 0}, {3, 0, 0xFFFFF, 1}};
                    instruksi = (5L << 37) | akhir[slot][0]
                            | (akhir[slot][1] << 9)
                            | (akhir[slot][2] << 13)
                            | (akhir[slot][3] << 36);
                } else {
                    long[] e = tepi[(i + slot) % tepi.length];
                    instruksi = (((i + slot) % 101 == 50 ? 4L : 5L) << 37)
                            | ((i * 7 + slot * 13) % 64)
                            | (((i * 3 + slot) % 8L) << 6)
                            | (((i + slot) % 8L) << 9)
                            | (((i + slot) % 2L) << 12)
                            | (e[1] << 13)
                            | (((i / 3 + slot) % 8L) << 33)
                            | (e[0] << 36);
                }
                tulisBitUji(out, pos * 8 + 5 + 41 * slot, 41, instruksi);
            }
        }
        return out;
    }

    static byte[] ulangPpm() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8000; i++)
            sb.append("halo dunia pijat lutfi anwar lamongan\n");
        for (int i = 0; i < 60000; i++) sb.append('A');
        for (int i = 0; i < 8000; i++) sb.append("abcabcabcabc");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Semua nilai byte bergantian teks: EscChar harfiah di PPM. */
    static byte[] escCharPpm() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int r = 0; r < 150; r++) {
            for (int b = 0; b < 256; b++) out.write(b);
            out.write(teksPpm(r % 4, 2));
        }
        return out.toByteArray();
    }

    /**
     * Fixture nyata rar CLI: Itanium solid (rar 5.91 -ma4 -s
     * -mci+; rar >= 6.0 tidak lagi mengeluarkan saringan ini)
     * dan skenario PPM rar 6.24 -ma4: teks besar solid banyak
     * berkas (-s -mct+, model PPM persisten antarberkas),
     * ganti PPM ke LZ lalu kembali PPM di tengah berkas (-mct),
     * saringan E8/delta lewat escape PPM kode 3 (-md64k -mct+
     * -mce+), match/RLE PPM, dan EscChar harfiah. Isi asal
     * dibuat deterministik di atas dan diperiksa byte-per-byte
     * plus CRC32-nya.
     */
    static void ujiRar4ItaniumPpm(File kerja) throws IOException {
        File itanium = tulis(kerja, "itanium.rar4",
                dariBase64(FixtureArsipItaniumPpm.FIXTURE_RAR4_ITANIUM));
        File tujuanItanium = new File(kerja, "keluar-itanium");
        int nItanium = MesinArsipRar7z.ekstrak(itanium, tujuanItanium);
        periksa(nItanium == 2, "RAR4 Itanium solid jumlah berkas 2 (dapat "
                + nItanium + ")");
        periksaIsi(tujuanItanium, "ia0.bin", kodeIa64(0, 9000),
                "RAR4 Itanium");
        periksaCrc(tujuanItanium, "ia0.bin", 144013, 0xA52AAC70L,
                "RAR4 Itanium");
        periksaIsi(tujuanItanium, "ia1.bin", kodeIa64(1, 7000),
                "RAR4 Itanium");
        periksaCrc(tujuanItanium, "ia1.bin", 112013, 0x3BC18B06L,
                "RAR4 Itanium");

        File solid = tulis(kerja, "ppm-solid.rar4",
                dariBase64(FixtureArsipPpmSolid.FIXTURE_RAR4_PPM_SOLID));
        File tujuanSolid = new File(kerja, "keluar-ppm-solid");
        int nSolid = MesinArsipRar7z.ekstrak(solid, tujuanSolid);
        periksa(nSolid == 4, "RAR4 PPM solid jumlah berkas 4 (dapat "
                + nSolid + ")");
        long[] crcTeks = {0xC99435AFL, 0x6C169850L, 0x7B43B3AAL,
                0xF0B1B721L};
        for (int k = 0; k < 4; k++) {
            periksaIsi(tujuanSolid, "teks" + k + ".txt", teksPpm(k, 600),
                    "RAR4 PPM besar solid");
            periksaCrc(tujuanSolid, "teks" + k + ".txt", 490200,
                    crcTeks[k], "RAR4 PPM besar solid");
        }

        File ganti = tulis(kerja, "ppm-ganti-lz.rar4",
                dariBase64(FixtureArsipItaniumPpm.FIXTURE_RAR4_PPM_GANTI_LZ));
        File tujuanGanti = new File(kerja, "keluar-ppm-ganti-lz");
        int nGanti = MesinArsipRar7z.ekstrak(ganti, tujuanGanti);
        byte[] campuran = gabung(gabung(teksBernomorPpm(10, 2000),
                kodeX86Ppm(200000)), teksBernomorPpm(11, 2000));
        periksa(nGanti == 1, "RAR4 PPM ganti LZ jumlah berkas 1 (dapat "
                + nGanti + ")");
        periksaIsi(tujuanGanti, "campuran.bin", campuran,
                "RAR4 PPM ganti LZ tengah berkas");
        periksaCrc(tujuanGanti, "campuran.bin", 558080, 0x1E84FB15L,
                "RAR4 PPM ganti LZ tengah berkas");

        File saringan = tulis(kerja, "ppm-saringan.rar4",
                dariBase64(FixtureArsipPpmSolid.FIXTURE_RAR4_PPM_SARINGAN));
        File tujuanSaringan = new File(kerja, "keluar-ppm-saringan");
        int nSaringan = MesinArsipRar7z.ekstrak(saringan, tujuanSaringan);
        periksa(nSaringan == 1, "RAR4 saringan escape PPM jumlah berkas 1 "
                + "(dapat " + nSaringan + ")");
        periksaIsi(tujuanSaringan, "x86.bin", kodeX86Ppm(150000),
                "RAR4 saringan lewat escape PPM");
        periksaCrc(tujuanSaringan, "x86.bin", 150000, 0x871F4EE8L,
                "RAR4 saringan lewat escape PPM");

        File matchRle = tulis(kerja, "ppm-match-rle.rar4",
                dariBase64(FixtureArsipPpmSolid.FIXTURE_RAR4_PPM_MATCH_RLE));
        File tujuanMatch = new File(kerja, "keluar-ppm-match-rle");
        int nMatch = MesinArsipRar7z.ekstrak(matchRle, tujuanMatch);
        periksa(nMatch == 1, "RAR4 PPM match/RLE jumlah berkas 1 (dapat "
                + nMatch + ")");
        periksaIsi(tujuanMatch, "ulang.txt", ulangPpm(),
                "RAR4 PPM match dan RLE");
        periksaCrc(tujuanMatch, "ulang.txt", 460000, 0xF168BDA2L,
                "RAR4 PPM match dan RLE");

        File esc = tulis(kerja, "ppm-escchar.rar4",
                dariBase64(FixtureArsipItaniumPpm.FIXTURE_RAR4_PPM_ESCCHAR));
        File tujuanEsc = new File(kerja, "keluar-ppm-escchar");
        int nEsc = MesinArsipRar7z.ekstrak(esc, tujuanEsc);
        periksa(nEsc == 1, "RAR4 PPM EscChar jumlah berkas 1 (dapat "
                + nEsc + ")");
        periksaIsi(tujuanEsc, "escchar.bin", escCharPpm(),
                "RAR4 PPM EscChar harfiah");
        periksaCrc(tujuanEsc, "escchar.bin", 283447, 0x0657A1CCL,
                "RAR4 PPM EscChar harfiah");
    }

    // Fixture RAR4 blok PPM (rar CLI).
    private static final String FIXTURE_RAR4_PPM =
            "UmFyIRoHAM+QcwAADQAAAAAAAAAVznQgkDMAHwAAAG4AAAADTHdtvoM9kl0dNQ4A"
            + "sIEAAGRhdGFca2VjaWwudHh0ALDGOxPnF/9n95rgohNV29Fuv6T8SElkr0YQAAC/"
            + "iGf2qf/UxD17AEAHAA==";

    // Fixture 7z PPMd (p7zip).
    private static final String FIXTURE_PPMD =
            "N3q8ryccAASmh1eQSQAAAAAAAABqAAAAAAAAANSrKhcAUBs6lbyOlzUGQpsmEAD4"
            + "o0HHoDz9JwZNcsk8XOBH1asyxWUIBOn0XiTrk7eIqKz5AOq3hwAAAAAAAAAAAAAA"
            + "AAAAAAAAAAAAAQQGAAEJSQAHCwEAASMDBAEFBgAAAQAMiigACAoBKTPhCQAABQEZ"
            + "BQAAAAAAER8AdABlAGsAcwAtAGsAZQBjAGkAbAAuAHQAeAB0AAAAGQQAAAAAFAoB"
            + "ALg44JrNjt0BFQYBACCAsIEAAA==";

    // Fixture 7z PPMd mem64k restart: teks.txt 53664 byte CRC 2A8E71DA.
    private static final String FIXTURE_PPMD_RESTART =
            "N3q8ryccAARtRCfNYAkAAAAAAABiAAAAAAAAAErfuOwAQiFjSFFMal8HNNJpSOhY"
            + "alFtQICFTnWq54ybhTBq+oF2M8AAiohcuodok/7A3X7XQx/FS/uYhBR2xk5MyjpJ"
            + "hsIloJJ3L80M78dNfzeOHlmXFJJWgNTQYdsIp9ThKmTajOVSZFFHR2yC3uU32zam"
            + "s/ilV5VyltI96ksXmbXEsXv2OwEV77PnMZQJVAci/sqnPjJ94yEWcNOuTkT2PUr3"
            + "BshOVBBgRLOolcdDzOpRCewztqq3lZz3DvnIbA6rgd1mDhm/178eXhu2Zc0BpO7U"
            + "8Vnh3CrDwm+hvze/giAnODuwussBUQS3lQ9/MDtsAt5iz6Dv+4/Qnrg3esPHL4/k"
            + "YDPaiRoCpinlR6ORu9AmpLkFr1JTQr1SolIAKoPhWwKt5OV6qizi0CrnYggr4+ka"
            + "nZFp8/EWBAhgxEzMjxB8PZcZJWA9pCq7rt4e6XVvKs9T6KuIWF9Q/Spe8iBcj8rZ"
            + "FuNnAtbpCPK1PZp7uIzRNh1PYZV3iur2aloH5yGvckCbpgXouvyt49SoJgrdmAGQ"
            + "H5+mCKL7+VJlfHHdWTAkM1bBxFE2rY0gAo/URuY+VGJP1ZXDnNqPX8s8fGldsgUI"
            + "ALw9gW7rK/nGs3C4hRto8zTNApLWRDbyeRczPghbERW+E9AcSTqU1AqOliovhOKU"
            + "LKu2E8oayND69Qzj9p1DjshNWgadVJXeN9w89Q+xejvPS7ksk/z6Zt/e5zKs1wuH"
            + "hyvFvE/HNh24AhN8d6HV47Jllo0nUpRHNueJfGtZH+n7aFVc+b8Tn1gsoZiknNc2"
            + "6+nesz1ga6+r6cP1n2pafFSlgTVwHpfUGpnUeN2N+xqGPj0CbbTS1grcPSrpVYxf"
            + "Nj5jbZ4uOnL0FeGDhHbBqITvNePUoQm+1vuf4qI/wnV4EuwDuGlZbHevVQHFbVw2"
            + "oOhhB/RHxQfUqBufGMkKrVhcvft3Ui7Q0ga1zYRVyBdmFBpU/eJ4NSr43nzezBRK"
            + "py8Kk9BjR0FANltctBIbibqpeDtGh4Y4Zc0O7JgJ/JLsD7ylbcta84NmKYzUPgzp"
            + "5TWd9840OJnCbz7El6cHHXxDlhnUmDGFzTrrli+kCcayGJzAPi6UjlNKWdDYeRIg"
            + "Jy5cyRTqLYZFEZs5MqH4wej6bX8jfG0cajhmxlKiglWySphHxNpgaQcbyaGNzgAR"
            + "mvULPQWn2IeYGBWF/4+h+WxdDwU86ljUlbKP1JaBfUvO0N5/3SqWUUQNdnCOvWx5"
            + "R3n4VdBcRgdf2/11UbPUsf5R3pag0Uno4miJ9Llnk7yrWoJ4t/Ir95FAj4B/d9QE"
            + "slS0XLxOTK+SM8TCA4FcO/wiePkNv+6C7D1K19DUP5pUFY30pg7JPgCUDllfxpDr"
            + "18/sOe+DOOF4pb0aK6Y9viOKyz4GPjixlIuu6zsIzgecAIzkN3K9kSHJif8N8ADp"
            + "56wAoV9pmJAa4pKoA3OUwAvdlnwih6VnOAv3+8nZ/EyGd0arKccAKvVyJcIf+kXl"
            + "Tfp2SFJn5m5GG1CkZn7fHdguuDWZ+5TWnrBS2494MzSfV3k4ouxxcGi8Xlq/apRq"
            + "ID7WKOZXEA195EYWFrZV2SeerWwRPoj1X9UAIH3VmgbgsbsRc+vJ8oJIyzbRYDvD"
            + "uP1y1o6UbtVSUg6855TmlaSlc8H+5/onhqJBrFPeX5Vfccw5204Hi3TNqYBLfPRv"
            + "2hvzuo6pV8rhKNENZDt855TEi+fpKkzGR/PIAIr/SgrV7t5+dzTL0WPZmW4XXZYu"
            + "JboSyNzJYh+VXbu4oGQ2Q8hCQgl3bP1RYDqgh6E9S1QHqvVgA+NN0fetgjAF5E94"
            + "gs1tZsWZafoNbbwau0yLatycO8P4uJ/bnM8kIfws+ltKBkTgh9IxmGDamIazQ2BY"
            + "pkurwlbe0R0nLGd6roFx1BiSEJmG6bqEQCfVMq/4LZwwth2eKwCma+KasjCQZuxU"
            + "eoKpN19wqqBeg6hzNgG25YqxpyFMLFJEGc1tCcwllAzRe2eFx8+X2nkk0lpCUt6c"
            + "isd0c0FBXZkXgt82b/ynF0t0G257cYgVK9CQqp5/XmOKvZmHRbqsVmgivohUixjZ"
            + "NYNKJXNtqbIergQi5vDCYOpdcM+s0lpEgU8okQnp9E7a5AeI1phvPLXysEqcC07k"
            + "XRGNN9I/z1H3Pm0i9IAPcfwhVWhEE0Y6wkE5i3Z/YdeR1VSFMcG/CZDFPBZ+b6lP"
            + "jK6mqHW1hGwE9LQkG5nlaimDiKq0owzQf8N7wZfDbccw9au2snEJaB7+3SlhmvAE"
            + "8/R63eoKK4/D+VHyKhrzK48xi3TOx2VRxOa9eMk1oG6W5CDsECC7bPfi4tmHkJLV"
            + "YK5MdfDhcs5KtSvioF/UlTWSaxqxX3ZtrFUcZd7mpD2bmVEq6kDE0bG0DwW8YruR"
            + "pJbNnqwWLYg3kyyP87wzrwfkqq2dBsGHiFOprFZHmoof93//C4xfqUrqoXcUl71a"
            + "7lg+2semgilbsnam7KO2J75+enE2w0TSy36It0Z5h7vg2DL5XiX9jBw+vaUTfePr"
            + "fiR67AYazzRA58pzbOwG58uFjquEN25Lfncp05B7W0Mhie9M14I1wzQ9W327GOOb"
            + "5WkjT9pAGOBHgfZW0UTsM6en0vhINlB1nyBnAwHRnpwVAvJwn8eegtK5Ds/j8+Lm"
            + "Zzqb23a82jYd6+9cDHjVAYBB8wJkYCyDlYkK1fUDRCFD1DkOFr1zZvuNI0QgV3li"
            + "X2dM0MoRdBymR0sAchwgeOLPOb9oWSz9JA2d/tpHPkdfYyg0wg7tI9dceAcNx5Jn"
            + "WPDwPihU7LLuTnlSZqyy8PntLDSHpl/CG6xINoa9Vl46sBA0bXFVzPmSAR873Ixz"
            + "Q/jiVdCUuCk8yfR9Ipyu+AZydkuB/+BDq/Zp7WZgTxwLhFrlxK3Tnh+sh37h5hLu"
            + "PcSPBU+HniSuSPi44ma0HJC0a0xbiU9HpWQkkCaUSqsB5HMVsKQ1BgAa8eouWkd2"
            + "neAtkrvzQX6IMDj9/PZwGscLmZxWY1aOa4bAacYj51xA9lgNrjjjozXj+mqdpWN2"
            + "lZKvPqA9GwMH/h26vUjMBSbbrR2ooNUCukTMQJub/RJ5ysy0ixmiQDkT0JzXqrF8"
            + "KbD0Kx5vsVHDiSg/WQXYq/S98aNWQI53nC8TeMRO8f+R3cKDNHKrZS2uM7o6Z/0A"
            + "Mg7hCXyFUM0Ni5bTjr7WhOWHpPdkjAAs6zbVJJLTvgABBAYAAQmJYAAHCwEAASMD"
            + "BAEFBgAAAQAMwKDRAAgKAdpxjioAAAUBGQMAAAARGwBpAHMAaQAvAHQAZQBrAHMA"
            + "LgB0AHgAdAAAABkAFAoBAOF4t8jYjt0BFQYBACCAsIEAAA==";
}
