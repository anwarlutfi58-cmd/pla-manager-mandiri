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
 * Uji sisa arsip gelombang cascade/frame mandiri/LZHAM seed:
 * arsip cascade ZS asli AXP/AXA/XAA termasuk kepala
 * terenkripsi, tanpa sandi, dan sandi salah ketahuan tag
 * tanpa plaintext; berkas frame mandiri .zst/.lz4/.lz5/.liz
 * diekstrak MesinArsip termasuk kamus eksternal dan
 * PerluKamusException-nya; kamus Zstandard terformat ber-ID
 * tidak cocok melempar PerluKamusException; LZHAM seed/delta
 * dan table update-rate non-bawaan yang dinyatakan sifat.
 * Dijalankan UjiSisaArsip.main.
 */
final class UjiArsipSisa29 extends UjiSisaArsip {
    private UjiArsipSisa29() {}

    static void ujiSisa29(File kerja) throws IOException {
        ujiCascade(kerja);
        ujiFrameMandiri(kerja);
        ujiLzhamSeedRate(kerja);
    }

    // ---------- cascade ZS ----------

    private static void ujiCascade(File kerja) throws IOException {
        String[][] daftar = {
                {"zs-axp.7z", FixtureCascadeZs.AXP_7Z,
                        "AES+XChaCha20-Poly1305 ZS asli"},
                {"zs-axp-he.7z", FixtureCascadeZs.AXP_HE_7Z,
                        "AES+XChaCha20-Poly1305 ZS asli kepala "
                                + "terenkripsi"},
                {"zs-axa.7z", FixtureCascadeZs.AXA_7Z,
                        "AES+XChaCha20+Ascon ZS asli"},
                {"zs-axa-he.7z", FixtureCascadeZs.AXA_HE_7Z,
                        "AES+XChaCha20+Ascon ZS asli kepala "
                                + "terenkripsi"},
                {"zs-xaa.7z", FixtureCascadeZs.XAA_7Z,
                        "XChaCha20+AES+AEGIS ZS asli"},
                {"zs-xaa-he.7z", FixtureCascadeZs.XAA_HE_7Z,
                        "XChaCha20+AES+AEGIS ZS asli kepala "
                                + "terenkripsi"},
        };
        for (String[] d : daftar) {
            File arsip = tulis(kerja, d[0], dariBase64(d[1]));
            File tujuan = new File(kerja, "keluar-" + d[0]);
            MesinArsipRar7z.ekstrak(arsip, tujuan,
                    "SandiUji123".toCharArray());
            periksaIsi(tujuan, "masuk/teks.txt",
                    FixtureZsAsli.isiTeksZs(), d[2]);
            try {
                MesinArsipRar7z.ekstrak(arsip, new File(kerja,
                        "keluar-tanpa-sandi-" + d[0]));
                periksa(false, d[2] + " tanpa sandi "
                        + "(seharusnya ditolak)");
            } catch (MesinArsipRar7z.PerluSandiException e) {
                periksa(e.getMessage().contains("terenkripsi"),
                        d[2] + " tanpa sandi ditolak: "
                                + e.getMessage());
            }
            if (!d[0].contains("-he")) {
                File tujuanSalah = new File(kerja,
                        "keluar-sandi-salah-" + d[0]);
                try {
                    MesinArsipRar7z.ekstrak(arsip, tujuanSalah,
                            "SandiSalah".toCharArray());
                    periksa(false, d[2] + " sandi salah "
                            + "(seharusnya ditolak)");
                } catch (MesinArsipRar7z.SandiSalahException e) {
                    periksa(e.getMessage().contains(
                            "tag autentikasi")
                            && !new File(tujuanSalah,
                                    "masuk/teks.txt").exists(),
                            d[2] + " sandi salah ditolak tag, "
                                    + "tanpa plaintext: "
                                    + e.getMessage());
                }
            }
        }
    }

    // ---------- frame mandiri ----------

    private static void periksaPerluKamusFrame(File berkas,
            File tujuan, String format, long idKamus,
            String label) {
        try {
            MesinArsip.ekstrak(berkas, tujuan);
            periksa(false, label + " tanpa kamus "
                    + "(seharusnya minta kamus)");
        } catch (MesinArsipRar7z.PerluKamusException e) {
            periksa(format.equals(e.format)
                    && e.idKamus == idKamus
                    && e.getMessage().contains(format),
                    label + " minta kamus jelas: "
                            + e.getMessage());
        } catch (IOException e) {
            periksa(false, label + " tanpa kamus melempar "
                    + e.getClass().getSimpleName() + ": "
                    + e.getMessage());
        }
    }

    private static Map<String, byte[]> pilihan(String format,
            byte[] kamus) {
        Map<String, byte[]> peta = new HashMap<>();
        peta.put(format, kamus);
        return peta;
    }

    private static void ujiFrameMandiri(File kerja)
            throws IOException {
        byte[] kecil = FixtureZstdKamus.isiKecil();
        // .zst polos tanpa kamus.
        File zstPolos = tulis(kerja, "kecil.txt.zst",
                dariBase64(FixtureSisa29.KECIL_ZST));
        File tujuanPolos = new File(kerja, "keluar-zst-polos");
        periksa(MesinArsip.ekstrak(zstPolos, tujuanPolos) == 1,
                "frame .zst mandiri satu berkas hasil");
        periksaIsi(tujuanPolos, "kecil.txt", kecil,
                "frame .zst mandiri");
        // .zst berkamus: tanpa kamus minta kamus, kamus
        // terformat lain ID-nya tidak cocok minta lagi, kamus
        // yang benar terekstrak.
        File zstKamus = tulis(kerja, "kecil-kamus.txt.zst",
                dariBase64(FixtureZstdKamus.KECIL_DICT_ZST));
        periksaPerluKamusFrame(zstKamus,
                new File(kerja, "keluar-zst-kamus-tanpa"),
                "Zstandard", 2136885997L, "frame .zst kamus");
        try {
            MesinArsip.ekstrak(zstKamus,
                    new File(kerja, "keluar-zst-kamus-lain"),
                    null, null, pilihan("Zstandard",
                            dariBase64(
                                    FixtureSisa29.KAMUS_ZSTD_LAIN)));
            periksa(false, "frame .zst kamus terformat lain "
                    + "(seharusnya minta kamus lagi)");
        } catch (MesinArsipRar7z.PerluKamusException e) {
            periksa("Zstandard".equals(e.format)
                    && e.idKamus == 2136885997L
                    && e.getMessage().contains("tidak cocok")
                    && e.getMessage().contains("2098693520"),
                    "frame .zst kamus terformat ID tidak cocok "
                            + "minta lagi: " + e.getMessage());
        }
        File tujuanZst = new File(kerja, "keluar-zst-kamus");
        MesinArsip.ekstrak(zstKamus, tujuanZst, null, null,
                pilihan("Zstandard",
                        dariBase64(FixtureZstdKamus.KAMUS_ZSTD)));
        periksaIsi(tujuanZst, "kecil-kamus.txt", kecil,
                "frame .zst mandiri dengan kamus pilihan");
        ujiFrameLzMandiri(kerja);
    }

    private static void ujiFrameLzMandiri(File kerja)
            throws IOException {
        byte[] kamus = UjiArsipSisa27.kamusLz();
        byte[] data = UjiArsipSisa27.dataLz(kamus);
        String[][] format = {
                {"LZ4", "data.lz4"}, {"LZ5", "data.lz5"},
                {"Lizard", "data.liz"}};
        for (String[] f : format) {
            byte[] frame = frameKamusLz(f[0], kamus, data);
            File berkas = tulis(kerja, f[1], frame);
            periksaPerluKamusFrame(berkas,
                    new File(kerja, "keluar-frame-" + f[0]
                            + "-tanpa"),
                    f[0], 305419896L, "frame " + f[1] + " kamus");
            File tujuan = new File(kerja,
                    "keluar-frame-" + f[0]);
            MesinArsip.ekstrak(berkas, tujuan, null, null,
                    pilihan(f[0], kamus));
            periksaIsi(tujuan, "data", data,
                    "frame " + f[1] + " mandiri dengan kamus "
                            + "pilihan");
            // Blok tersimpan DictID sama tetap bisa tanpa kamus.
            File simpan = tulis(kerja, "simpan-" + f[1],
                    frameSimpanLz(f[0], data));
            File tujuanSimpan = new File(kerja,
                    "keluar-frame-simpan-" + f[0]);
            MesinArsip.ekstrak(simpan, tujuanSimpan);
            periksaIsi(tujuanSimpan, "simpan-data", data,
                    "frame " + f[1] + " mandiri blok tersimpan");
        }
    }

    /** Frame DictID merujuk kamus, bentuk token per format. */
    private static byte[] frameKamusLz(String format,
            byte[] kamus, byte[] data) throws IOException {
        ByteArrayOutputStream blok = new ByteArrayOutputStream();
        if (format.equals("LZ4")) {
            blok.write(0x0F);
            tulisU16le(blok, 132);
            blok.write(81);
            blok.write(0x6F);
            blok.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
            tulisU16le(blok, 228);
            blok.write(31);
            blok.write(0x00);
            return UjiArsipSisa27.frameDictId(
                    new byte[]{4, 0x22, 0x4D, 0x18}, 0x70,
                    blok.toByteArray(), false, data.length, data);
        }
        if (format.equals("LZ5")) {
            blok.write(0x07);
            tulisU16le(blok, 132);
            blok.write(90);
            blok.write(0x37);
            blok.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
            tulisU16le(blok, 228);
            blok.write(40);
            blok.write(0x00);
            return UjiArsipSisa27.frameDictId(
                    new byte[]{5, 0x22, 0x4D, 0x18}, 0x10,
                    blok.toByteArray(), false, data.length, data);
        }
        ByteArrayOutputStream literal =
                new ByteArrayOutputStream();
        tulisU16le(literal, 132);
        literal.write(81);
        literal.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
        tulisU16le(literal, 228);
        literal.write(31);
        blok.write(10);
        blok.write(0);
        UjiArsipSisa27.tulisAliranLizard(blok, new byte[0]);
        UjiArsipSisa27.tulisAliranLizard(blok, new byte[0]);
        UjiArsipSisa27.tulisAliranLizard(blok, new byte[0]);
        UjiArsipSisa27.tulisAliranLizard(blok,
                new byte[]{(byte) 0xF0, (byte) 0xF6});
        UjiArsipSisa27.tulisAliranLizard(blok,
                literal.toByteArray());
        return UjiArsipSisa27.frameDictId(
                new byte[]{6, 0x22, 0x4D, 0x18}, 0x10,
                blok.toByteArray(), false, data.length, data);
    }

    private static byte[] frameSimpanLz(String format,
            byte[] data) throws IOException {
        byte magic = format.equals("LZ4") ? (byte) 4
                : format.equals("LZ5") ? (byte) 5 : (byte) 6;
        int bd = format.equals("LZ4") ? 0x70 : 0x10;
        return UjiArsipSisa27.frameDictId(
                new byte[]{magic, 0x22, 0x4D, 0x18}, bd, data,
                true, data.length, data);
    }

    // ---------- LZHAM seed + update-rate ----------

    private static void ujiLzhamSeedRate(File kerja)
            throws IOException {
        byte[] seed = FixtureSisa29.isiSeed();
        byte[] dataSeed = FixtureSisa29.isiDataSeed();
        byte[] aliranSeed = dariBase64(FixtureSisa29.LZHAM_SEED);
        ByteArrayOutputStream keluar =
                new ByteArrayOutputStream();
        MesinLzham.dekodeDict(new ByteArrayInputStream(
                aliranSeed), aliranSeed.length, dataSeed.length,
                keluar, 18, seed, 0);
        periksa(Arrays.equals(dataSeed, keluar.toByteArray()),
                "LZHAM seed/delta isi sama (" + dataSeed.length
                + " byte)");
        try {
            MesinLzham.dekodeDict(new ByteArrayInputStream(
                    aliranSeed), aliranSeed.length,
                    dataSeed.length, new ByteArrayOutputStream(),
                    18, null, 0);
            periksa(false, "LZHAM delta tanpa seed "
                    + "(seharusnya minta seed)");
        } catch (MesinArsipRar7z.PerluKamusException e) {
            periksa("LZHAM".equals(e.format)
                    && e.getMessage().contains("seed"),
                    "LZHAM delta tanpa seed minta seed: "
                            + e.getMessage());
        }
        // Lewat folder 7z: sifat menyatakan kamus 2^18,
        // seed dari kamus pilihan format LZHAM.
        File arsipSeed = tulis(kerja, "lzham-seed.7z",
                UjiArsipSisa27.bangun7zSatu(
                        new byte[]{0x04, (byte) 0xF7, 0x10, 0x01},
                        new byte[]{0x10, 18, 3, 0, 0},
                        aliranSeed, dataSeed.length,
                        crc32(dataSeed), "data.bin"));
        try {
            MesinArsipRar7z.ekstrak(arsipSeed,
                    new File(kerja, "keluar-lzham-seed-tanpa"));
            periksa(false, "7z LZHAM delta tanpa seed "
                    + "(seharusnya minta seed)");
        } catch (MesinArsipRar7z.PerluKamusException e) {
            periksa("LZHAM".equals(e.format),
                    "7z LZHAM delta tanpa seed minta seed: "
                            + e.getMessage());
        }
        File tujuanSeed = new File(kerja, "keluar-lzham-seed");
        MesinArsipRar7z.ekstrak(arsipSeed, tujuanSeed, null,
                null, pilihan("LZHAM", seed));
        periksaIsi(tujuanSeed, "data.bin", dataSeed,
                "7z LZHAM delta dengan seed pilihan");
        // Update-rate non-bawaan dinyatakan byte kelima sifat.
        byte[] teks = FixtureZsAsli.isiTeksZs();
        String[][] rate = {
                {FixtureSisa29.LZHAM_RATE2, "2"},
                {FixtureSisa29.LZHAM_RATE20, "20"}};
        for (String[] r : rate) {
            byte[] aliran = dariBase64(r[0]);
            int nilaiRate = Integer.parseInt(r[1]);
            keluar.reset();
            MesinLzham.dekode(new ByteArrayInputStream(aliran),
                    aliran.length, teks.length, keluar,
                    new byte[]{0x10, 18, 3, 0, (byte) nilaiRate});
            periksa(Arrays.equals(teks, keluar.toByteArray()),
                    "LZHAM update-rate " + r[1]
                            + " dinyatakan sifat isi sama");
            keluar.reset();
            MesinLzham.dekodeDict(new ByteArrayInputStream(
                    aliran), aliran.length, teks.length, keluar,
                    18, null, nilaiRate);
            periksa(Arrays.equals(teks, keluar.toByteArray()),
                    "LZHAM update-rate " + r[1] + " langsung "
                            + "isi sama");
        }
        try {
            MesinLzham.dekode(new ByteArrayInputStream(
                    new byte[0]), 0, 0,
                    new ByteArrayOutputStream(),
                    new byte[]{0x10, 18, 3, 0, 21});
            periksa(false, "LZHAM update-rate 21 "
                    + "(seharusnya ditolak)");
        } catch (IOException e) {
            periksa(e.getMessage().contains("update-rate"),
                    "LZHAM update-rate 21 ditolak: "
                            + e.getMessage());
        }
    }
}
