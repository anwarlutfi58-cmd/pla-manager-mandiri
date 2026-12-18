package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Uji sisa arsip gelombang LZHAM/XChaCha20-Poly1305/kamus
 * eksternal: arsip dan aliran LZHAM asli enkoder resmi
 * (FixtureSisa28), arsip XChaCha20-Poly1305 asli 7-Zip ZS
 * termasuk kepala terenkripsi dan sandi salah yang ketahuan
 * dari tag, serta folder 7z Zstandard/LZ4/LZ5/Lizard yang
 * frame-nya merujuk kamus eksternal: tanpa kamus harus
 * melempar PerluKamusException berformat dan ber-ID jelas,
 * dengan kamus pilihan isi terekstrak sama persis.
 * Dijalankan UjiSisaArsip.main.
 */
final class UjiArsipSisa28 extends UjiSisaArsip {
    private UjiArsipSisa28() {}

    static void ujiSisa28(File kerja) throws IOException {
        ujiLzham(kerja);
        ujiPoly1305(kerja);
        ujiKamusFolder7z(kerja);
    }

    // ---------- LZHAM ----------

    private static void ujiLzham(File kerja) throws IOException {
        File solid = tulis(kerja, "lzham-solid.7z",
                dariBase64(FixtureSisa28.LZHAM_SOLID_7Z));
        File tujuanSolid = new File(kerja, "keluar-lzham-solid");
        MesinArsipRar7z.ekstrak(solid, tujuanSolid);
        periksaIsi(tujuanSolid, "teks.txt", FixtureZsAsli.isiTeksZs(),
                "LZHAM 7z solid kamus 2^23 level 3");
        periksaIsi(tujuanSolid, "pola.bin", FixtureZsAsli.isiPolaZs(),
                "LZHAM 7z solid kamus 2^23 level 3");
        File acak = tulis(kerja, "lzham-acak.7z",
                dariBase64(FixtureSisa28.LZHAM_ACAK_7Z));
        File tujuanAcak = new File(kerja, "keluar-lzham-acak");
        MesinArsipRar7z.ekstrak(acak, tujuanAcak);
        periksaIsi(tujuanAcak, "acak.bin", FixtureSisa28.isiAcakKecil(),
                "LZHAM 7z blok mentah kamus 2^15 level 1");
        periksaAliranLzham(FixtureSisa28.LZHAM_TEKS, 18,
                FixtureZsAsli.isiTeksZs(), "LZHAM aliran teks 2^18");
        periksaAliranLzham(FixtureSisa28.LZHAM_KECIL, 20,
                FixtureSisa28.isiKecil(),
                "LZHAM aliran kecil deterministik");
        periksaAliranLzham(FixtureSisa28.LZHAM_KOSONG, 20,
                new byte[0], "LZHAM aliran kosong");
        periksaAliranLzham(FixtureSisa28.LZHAM_SATU, 26,
                FixtureSisa28.isiSatu(),
                "LZHAM match raksasa 100000 byte sama");
        periksaAliranLzham(FixtureSisa28.LZHAM_SINKRON, 18,
                FixtureSisa28.isiSinkron(),
                "LZHAM blok sinkronisasi sync/full flush");
        // Bentuk sifat penyandi 7z langsung.
        byte[] satu = dariBase64(FixtureSisa28.LZHAM_SATU);
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        MesinLzham.dekode(new ByteArrayInputStream(satu), satu.length,
                100000, keluar, new byte[]{0x10, 26, 4, 2, 0});
        periksa(Arrays.equals(FixtureSisa28.isiSatu(),
                keluar.toByteArray()),
                "LZHAM sifat penyandi 7z isi sama");
        // Sifat rusak ditolak jelas.
        periksaDitolakLzham(new byte[]{0x11, 23, 3, 0, 0},
                "versi", "LZHAM versi sifat asing");
        periksaDitolakLzham(new byte[]{0x10, 14, 3, 0, 0},
                "kamus", "LZHAM kamus 2^14");
        periksaDitolakLzham(new byte[]{0x10, 30, 3, 0, 0},
                "kamus", "LZHAM kamus 2^30");
    }

    private static void periksaAliranLzham(String base64, int dictLog2,
            byte[] harap, String label) throws IOException {
        byte[] masuk = dariBase64(base64);
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        MesinLzham.dekodeDict(new ByteArrayInputStream(masuk),
                masuk.length, harap.length, keluar, dictLog2);
        periksa(Arrays.equals(harap, keluar.toByteArray()),
                label + " isi sama (" + harap.length + " byte)");
    }

    private static void periksaDitolakLzham(byte[] sifat,
            String potongan, String label) {
        try {
            MesinLzham.dekode(new ByteArrayInputStream(new byte[0]),
                    0, 0, new ByteArrayOutputStream(), sifat);
            periksa(false, label + " (seharusnya ditolak)");
        } catch (IOException e) {
            periksa(e.getMessage() != null
                    && e.getMessage().contains("LZHAM")
                    && e.getMessage().contains(potongan),
                    label + " ditolak: " + e.getMessage());
        }
    }

    // ---------- XChaCha20-Poly1305 ----------

    private static void ujiPoly1305(File kerja) throws IOException {
        String[][] daftar = {
                {"zs-poly.7z", FixtureSisa28.POLY_7Z,
                        "XChaCha20-Poly1305 ZS asli"},
                {"zs-poly-he.7z", FixtureSisa28.POLY_HE_7Z,
                        "XChaCha20-Poly1305 ZS asli kepala "
                                + "terenkripsi"},
        };
        for (String[] d : daftar) {
            File arsip = tulis(kerja, d[0], dariBase64(d[1]));
            File tujuan = new File(kerja, "keluar-" + d[0]);
            MesinArsipRar7z.ekstrak(arsip, tujuan,
                    "SandiUji123".toCharArray());
            periksaIsi(tujuan, "teks.txt",
                    FixtureZsAsli.isiTeksZs(), d[2]);
            // Tanpa sandi: minta sandi menyebut Poly1305.
            try {
                MesinArsipRar7z.ekstrak(arsip, new File(kerja,
                        "keluar-tanpa-sandi-" + d[0]));
                periksa(false, d[2] + " tanpa sandi "
                        + "(seharusnya ditolak)");
            } catch (MesinArsipRar7z.PerluSandiException e) {
                periksa(e.getMessage().contains("Poly1305"),
                        d[2] + " tanpa sandi ditolak: "
                                + e.getMessage());
            }
            // Sandi salah: ketahuan dari tag autentikasi, dan
            // plaintext tidak diteruskan ke berkas tujuan.
            File tujuanSalah = new File(kerja,
                    "keluar-sandi-salah-" + d[0]);
            try {
                MesinArsipRar7z.ekstrak(arsip, tujuanSalah,
                        "SandiSalah".toCharArray());
                periksa(false, d[2] + " sandi salah "
                        + "(seharusnya ditolak)");
            } catch (MesinArsipRar7z.SandiSalahException e) {
                periksa(e.getMessage().contains("tag autentikasi")
                        && !new File(tujuanSalah, "teks.txt")
                                .exists(),
                        d[2] + " sandi salah ditolak tag, tanpa "
                                + "plaintext: " + e.getMessage());
            }
        }
    }

    // ---------- kamus eksternal folder 7z ----------

    private static void periksaPerluKamus(File arsip, File tujuan,
            String format, long idKamus, String label) {
        try {
            MesinArsipRar7z.ekstrak(arsip, tujuan);
            periksa(false, label + " tanpa kamus "
                    + "(seharusnya minta kamus)");
        } catch (MesinArsipRar7z.PerluKamusException e) {
            periksa(format.equals(e.format) && e.idKamus == idKamus
                    && e.getMessage().contains(format)
                    && e.getMessage().contains(
                            String.valueOf(idKamus)),
                    label + " minta kamus jelas: " + e.getMessage());
        } catch (IOException e) {
            periksa(false, label + " tanpa kamus melempar "
                    + e.getClass().getSimpleName() + ": "
                    + e.getMessage());
        }
    }

    private static void ujiKamusFolder7z(File kerja)
            throws IOException {
        // Zstandard: frame dan kamus terformat dari zstd CLI.
        byte[] harapZstd = FixtureZstdKamus.isiKecil();
        File arsipZstd = tulis(kerja, "kamus-zstd.7z",
                UjiArsipSisa27.bangun7zSatu(
                        new byte[]{0x04, (byte) 0xF7, 0x11, 0x01},
                        new byte[]{1, 0, 0},
                        dariBase64(FixtureZstdKamus.KECIL_DICT_ZST),
                        harapZstd.length, crc32(harapZstd),
                        "kecil.txt"));
        periksaPerluKamus(arsipZstd,
                new File(kerja, "keluar-kamus-zstd-tanpa"),
                "Zstandard", 2136885997L, "7z Zstandard kamus");
        Map<String, byte[]> kamusZstd = new HashMap<>();
        kamusZstd.put("Zstandard",
                dariBase64(FixtureZstdKamus.KAMUS_ZSTD));
        File tujuanZstd = new File(kerja, "keluar-kamus-zstd");
        MesinArsipRar7z.ekstrak(arsipZstd, tujuanZstd, null, null,
                kamusZstd);
        periksaIsi(tujuanZstd, "kecil.txt", harapZstd,
                "7z Zstandard dengan kamus pilihan");
        // Kamus salah pilih: minta kamus lagi, bukan gagal diam.
        Map<String, byte[]> kamusSalah = new HashMap<>();
        kamusSalah.put("Zstandard",
                dariBase64(FixtureZstdKamus.KAMUS_MENTAH));
        try {
            MesinArsipRar7z.ekstrak(arsipZstd,
                    new File(kerja, "keluar-kamus-zstd-salah"),
                    null, null, kamusSalah);
            periksa(false, "7z Zstandard kamus salah "
                    + "(seharusnya minta kamus lagi)");
        } catch (MesinArsipRar7z.PerluKamusException e) {
            periksa("Zstandard".equals(e.format)
                    && e.getMessage().contains("tidak cocok"),
                    "7z Zstandard kamus salah minta lagi: "
                            + e.getMessage());
        }
        ujiKamusLz(kerja);
    }

    private static void ujiKamusLz(File kerja) throws IOException {
        byte[] kamus = UjiArsipSisa27.kamusLz();
        byte[] data = UjiArsipSisa27.dataLz(kamus);
        // Blok merujuk kamus, bentuk token sama dengan
        // UjiArsipSisa27.ujiDictId.
        ByteArrayOutputStream b4 = new ByteArrayOutputStream();
        b4.write(0x0F);
        tulisU16le(b4, 132);
        b4.write(81);
        b4.write(0x6F);
        b4.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
        tulisU16le(b4, 228);
        b4.write(31);
        b4.write(0x00);
        ujiKamusLzSatu(kerja, "LZ4",
                new byte[]{0x04, (byte) 0xF7, 0x11, 0x04},
                UjiArsipSisa27.frameDictId(
                        new byte[]{4, 0x22, 0x4D, 0x18}, 0x70,
                        b4.toByteArray(), false, data.length, data),
                kamus, data);
        ByteArrayOutputStream b5 = new ByteArrayOutputStream();
        b5.write(0x07);
        tulisU16le(b5, 132);
        b5.write(90);
        b5.write(0x37);
        b5.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
        tulisU16le(b5, 228);
        b5.write(40);
        b5.write(0x00);
        ujiKamusLzSatu(kerja, "LZ5",
                new byte[]{0x04, (byte) 0xF7, 0x11, 0x05},
                UjiArsipSisa27.frameDictId(
                        new byte[]{5, 0x22, 0x4D, 0x18}, 0x10,
                        b5.toByteArray(), false, data.length, data),
                kamus, data);
        ByteArrayOutputStream literal = new ByteArrayOutputStream();
        tulisU16le(literal, 132);
        literal.write(81);
        literal.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
        tulisU16le(literal, 228);
        literal.write(31);
        ByteArrayOutputStream bl = new ByteArrayOutputStream();
        bl.write(10);
        bl.write(0);
        UjiArsipSisa27.tulisAliranLizard(bl, new byte[0]);
        UjiArsipSisa27.tulisAliranLizard(bl, new byte[0]);
        UjiArsipSisa27.tulisAliranLizard(bl, new byte[0]);
        UjiArsipSisa27.tulisAliranLizard(bl,
                new byte[]{(byte) 0xF0, (byte) 0xF6});
        UjiArsipSisa27.tulisAliranLizard(bl, literal.toByteArray());
        ujiKamusLzSatu(kerja, "Lizard",
                new byte[]{0x04, (byte) 0xF7, 0x11, 0x06},
                UjiArsipSisa27.frameDictId(
                        new byte[]{6, 0x22, 0x4D, 0x18}, 0x10,
                        bl.toByteArray(), false, data.length, data),
                kamus, data);
    }

    private static void ujiKamusLzSatu(File kerja, String format,
            byte[] idPenyandi, byte[] frame, byte[] kamus,
            byte[] data) throws IOException {
        File arsip = tulis(kerja,
                "kamus-" + format.toLowerCase() + ".7z",
                UjiArsipSisa27.bangun7zSatu(idPenyandi,
                        new byte[]{1, 0, 0}, frame, data.length,
                        crc32(data), "data.bin"));
        periksaPerluKamus(arsip,
                new File(kerja, "keluar-kamus-" + format + "-tanpa"),
                format, 305419896L, "7z " + format + " kamus");
        Map<String, byte[]> pilihan = new HashMap<>();
        pilihan.put(format, kamus);
        File tujuan = new File(kerja, "keluar-kamus-" + format);
        MesinArsipRar7z.ekstrak(arsip, tujuan, null, null, pilihan);
        periksaIsi(tujuan, "data.bin", data,
                "7z " + format + " dengan kamus pilihan");
    }
}
