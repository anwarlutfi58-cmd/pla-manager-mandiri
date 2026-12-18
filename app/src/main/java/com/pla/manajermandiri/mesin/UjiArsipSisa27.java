package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

/**
 * Uji sisa arsip v1.0.27: arsip 7-Zip ZS asli LZ5/Lizard/
 * XChaCha20 (FixtureZsAsli), AES256CBC kunci mentah, penolakan
 * sifat LZHAM rusak yang jelas, kamus eksternal Zstandard, jarak salin
 * Zstandard di atas 8 MiB, dan DictID bukan nol LZ4/LZ5/Lizard
 * (frame buatan sendiri di sini, karena alat pembuatnya tidak
 * ada di VM; formatnya mengikuti spesifikasi frame masing-masing
 * dan checksum xxHash32 diperiksa dekoder).
 * Dijalankan UjiSisaArsip.main.
 */
final class UjiArsipSisa27 extends UjiSisaArsip {
    private UjiArsipSisa27() {}

    static void ujiSisa27(File kerja) throws IOException {
        ujiZsAsli(kerja);
        ujiAes256CbcDanLzham(kerja);
        ujiZstdKamus();
        ujiZstdJarakJauh(kerja);
        ujiDictId();
    }

    // ---------- arsip ZS asli ----------

    private static void ujiZsAsli(File kerja) throws IOException {
        byte[] teks = FixtureZsAsli.isiTeksZs();
        byte[] pola = FixtureZsAsli.isiPolaZs();
        String[][] daftar = {
                {"zs-lz5.7z", FixtureZsAsli.LZ5_7Z, "LZ5 ZS asli"},
                {"zs-lizard49.7z", FixtureZsAsli.LIZARD49_7Z,
                        "Lizard ZS asli level 49"},
                {"zs-lizard19.7z", FixtureZsAsli.LIZARD19_7Z,
                        "Lizard ZS asli level 19"},
        };
        for (String[] d : daftar) {
            File arsip = tulis(kerja, d[0], dariBase64(d[1]));
            File tujuan = new File(kerja, "keluar-" + d[0]);
            MesinArsipRar7z.ekstrak(arsip, tujuan);
            periksaIsi(tujuan, "teks.txt", teks, d[2]);
            if (!d[0].contains("19"))
                periksaIsi(tujuan, "pola.bin", pola, d[2]);
        }
        String[][] xchacha = {
                {"zs-xchacha.7z", FixtureZsAsli.XCHACHA_7Z,
                        "XChaCha20 ZS asli"},
                {"zs-xchacha-he.7z", FixtureZsAsli.XCHACHA_HE_7Z,
                        "XChaCha20 ZS asli kepala terenkripsi"},
        };
        for (String[] d : xchacha) {
            File arsip = tulis(kerja, d[0], dariBase64(d[1]));
            File tujuan = new File(kerja, "keluar-" + d[0]);
            MesinArsipRar7z.ekstrak(arsip, tujuan,
                    "SandiUji123".toCharArray());
            periksaIsi(tujuan, "teks.txt", teks, d[2]);
            periksaDitolakSandi(arsip, new File(kerja,
                    "keluar-salah-" + d[0]), null, "XChaCha20",
                    d[2] + " tanpa sandi");
            periksaDitolakSandi(arsip, new File(kerja,
                    "keluar-salah2-" + d[0]),
                    "SandiSalah".toCharArray(), "",
                    d[2] + " sandi salah");
        }
    }

    private static void periksaDitolakSandi(File arsip, File tujuan,
            char[] sandi, String potongan, String label) {
        try {
            MesinArsipRar7z.ekstrak(arsip, tujuan, sandi);
            periksa(false, label + " (seharusnya ditolak)");
        } catch (IOException e) {
            periksa(e.getMessage() != null
                    && e.getMessage().contains(potongan),
                    label + " ditolak: " + e.getMessage());
        }
    }

    // ---------- AES256CBC + LZHAM ----------

    /** Bangun 7z satu folder satu penyandi, satu berkas. */
    static byte[] bangun7zSatu(byte[] id, byte[] sifat,
            byte[] paket, long ukuranKeluar, long crcKeluar,
            String nama) throws IOException {
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        kepala.write(0x01);
        kepala.write(0x04);
        kepala.write(0x06);
        kepala.write(UjiArsip7z.uint64(0));
        kepala.write(UjiArsip7z.uint64(1));
        kepala.write(0x09);
        kepala.write(UjiArsip7z.uint64(paket.length));
        kepala.write(0x00);
        kepala.write(0x07);
        kepala.write(0x0B);
        kepala.write(UjiArsip7z.uint64(1));
        kepala.write(0);
        kepala.write(UjiArsip7z.uint64(1));
        kepala.write(id.length | (sifat != null ? 0x20 : 0));
        kepala.write(id);
        if (sifat != null) {
            kepala.write(UjiArsip7z.uint64(sifat.length));
            kepala.write(sifat);
        }
        kepala.write(0x0C);
        kepala.write(UjiArsip7z.uint64(ukuranKeluar));
        kepala.write(0x0A);
        kepala.write(1);
        tulisU32le(kepala, crcKeluar);
        kepala.write(0x00);
        kepala.write(0x00);
        kepala.write(0x05);
        kepala.write(UjiArsip7z.uint64(1));
        ByteArrayOutputStream namaByte = new ByteArrayOutputStream();
        namaByte.write(0);
        for (char c : nama.toCharArray()) {
            namaByte.write(c & 0xFF);
            namaByte.write((c >> 8) & 0xFF);
        }
        namaByte.write(0);
        namaByte.write(0);
        kepala.write(0x11);
        kepala.write(UjiArsip7z.uint64(namaByte.size()));
        kepala.write(namaByte.toByteArray());
        kepala.write(0x00);
        kepala.write(0x00);
        byte[] kepalaByte = kepala.toByteArray();
        ByteArrayOutputStream arsip = new ByteArrayOutputStream();
        arsip.write(new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF,
                0x27, 0x1C, 0, 4});
        ByteArrayOutputStream awal = new ByteArrayOutputStream();
        tulisU64le(awal, paket.length);
        tulisU64le(awal, kepalaByte.length);
        tulisU32le(awal, crc32(kepalaByte));
        tulisU32le(arsip, crc32(awal.toByteArray()));
        arsip.write(awal.toByteArray());
        arsip.write(paket);
        arsip.write(kepalaByte);
        return arsip.toByteArray();
    }

    private static void ujiAes256CbcDanLzham(File kerja)
            throws IOException {
        byte[] polos = FixtureAes256Cbc.isiPolos();
        byte[] cipher = dariBase64(FixtureAes256Cbc.AES_CIPHER);
        File arsip = tulis(kerja, "aes256cbc.7z", bangun7zSatu(
                new byte[]{0x06, (byte) 0xF0, 0x01, (byte) 0x81},
                FixtureAes256Cbc.sifatKunciIv(), cipher,
                polos.length, crc32(polos), "polos.bin"));
        File tujuan = new File(kerja, "keluar-aes256cbc");
        MesinArsipRar7z.ekstrak(arsip, tujuan);
        periksaIsi(tujuan, "polos.bin", polos,
                "AES256CBC kunci+IV (cipher openssl)");
        File rusak = tulis(kerja, "aes256cbc-rusak.7z",
                bangun7zSatu(new byte[]{0x06, (byte) 0xF0, 0x01,
                        (byte) 0x81}, new byte[16], cipher,
                        polos.length, crc32(polos), "polos.bin"));
        periksaDitolak(rusak, new File(kerja, "keluar-aes-rusak"),
                "AES256CBC", "AES256CBC sifat 16 byte");
        // LZHAM sifat rusak: penolakan harus menyebut namanya
        // dengan jelas, bukan id mentah. Arsip LZHAM sungguhan
        // diuji di UjiArsipSisa28.
        File lzham = tulis(kerja, "lzham-rusak.7z", bangun7zSatu(
                new byte[]{0x04, (byte) 0xF7, 0x10, 0x01},
                new byte[]{0x10, 0x17, 0x03, 0}, polos,
                polos.length, crc32(polos), "polos.bin"));
        periksaDitolak(lzham, new File(kerja, "keluar-lzham-rusak"),
                "LZHAM", "LZHAM sifat 4 byte");
    }

    // ---------- Zstandard kamus + jarak jauh ----------

    private static byte[] dekodeZstd(byte[] masuk, byte[] kamus)
            throws IOException {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        MesinZstd.dekode(new ByteArrayInputStream(masuk),
                masuk.length, -1, keluar, kamus);
        return keluar.toByteArray();
    }

    private static void ujiZstdKamus() throws IOException {
        byte[] harap = FixtureZstdKamus.isiKecil();
        byte[] kamus = dariBase64(FixtureZstdKamus.KAMUS_ZSTD);
        periksa(Arrays.equals(harap, dekodeZstd(
                dariBase64(FixtureZstdKamus.KECIL_DICT_ZST), kamus)),
                "Zstd kamus terformat zstd CLI isi sama ("
                        + harap.length + " byte)");
        periksa(Arrays.equals(harap, dekodeZstd(dariBase64(
                FixtureZstdKamus.KECIL_DICT_NOID_ZST), kamus)),
                "Zstd kamus terformat tanpa ID isi sama");
        periksa(Arrays.equals(harap, dekodeZstd(dariBase64(
                FixtureZstdKamus.KECIL_RAWDICT_ZST),
                dariBase64(FixtureZstdKamus.KAMUS_MENTAH))),
                "Zstd kamus mentah isi sama");
        try {
            dekodeZstd(dariBase64(FixtureZstdKamus.KECIL_DICT_ZST),
                    null);
            periksa(false, "Zstd tanpa kamus (seharusnya gagal)");
        } catch (IOException e) {
            periksa(e.getMessage().contains("2136885997"),
                    "Zstd tanpa kamus gagal menyebut ID: "
                            + e.getMessage());
        }
        try {
            dekodeZstd(dariBase64(FixtureZstdKamus.KECIL_DICT_ZST),
                    dariBase64(FixtureZstdKamus.KAMUS_MENTAH));
            periksa(false, "Zstd kamus salah (seharusnya gagal)");
        } catch (IOException e) {
            periksa(e.getMessage().contains("tidak cocok"),
                    "Zstd kamus salah gagal jelas: "
                            + e.getMessage());
        }
    }

    private static void ujiZstdJarakJauh(File kerja)
            throws IOException {
        byte[] masuk = dariBase64(FixtureZstdJarakJauh.JAUH_ZST);
        // Berkas sementara riwayat di folder kerja uji, bukan /tmp
        // yang bisa penuh; di HP ini folder cache aplikasi.
        String tmpLama = System.getProperty("java.io.tmpdir");
        System.setProperty("java.io.tmpdir",
                kerja.getAbsolutePath());
        try {
            CRC32 crc = new CRC32();
            long[] total = {0};
            OutputStream keluar = new OutputStream() {
                @Override public void write(int b) {
                    crc.update(b);
                    total[0]++;
                }

                @Override public void write(byte[] b, int off,
                        int len) {
                    crc.update(b, off, len);
                    total[0] += len;
                }
            };
            MesinZstd.dekode(new ByteArrayInputStream(masuk),
                    masuk.length, FixtureZstdJarakJauh.UKURAN_JAUH,
                    keluar);
            periksa(total[0] == FixtureZstdJarakJauh.UKURAN_JAUH
                    && crc.getValue()
                            == FixtureZstdJarakJauh.CRC_JAUH,
                    "Zstd jarak salin >8 MiB isi " + total[0]
                            + " byte CRC32 "
                            + Long.toHexString(crc.getValue()));
            periksa(Arrays.equals(FixtureZstdJarakJauh.isiJauh(),
                    dekodeZstd(masuk, null)),
                    "Zstd jarak salin >8 MiB isi sama persis");
        } finally {
            if (tmpLama != null)
                System.setProperty("java.io.tmpdir", tmpLama);
        }
    }

    // ---------- DictID LZ4/LZ5/Lizard ----------

    private interface DekodeFrame {
        void jalan(byte[] masuk, byte[] kamus,
                ByteArrayOutputStream keluar) throws IOException;
    }

    static byte[] kamusLz() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++)
            sb.append("pijat lutfi anwar babat lamongan ");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] dataLz(byte[] kamus) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(kamus, 0, 100);
        byte[] sehat = "SEHAT!".getBytes(StandardCharsets.UTF_8);
        out.write(sehat, 0, sehat.length);
        out.write(kamus, 10, 50);
        return out.toByteArray();
    }

    /** Frame DictID 0x12345678, checksum blok+isi, ukuran isi. */
    static byte[] frameDictId(byte[] magic, int bd,
            byte[] blok, boolean tersimpan, int ukuranData,
            byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(magic);
        ByteArrayOutputStream desc = new ByteArrayOutputStream();
        desc.write(0x7D); // versi, mandiri, checksum blok+isi,
                          // ukuran isi, DictID
        desc.write(bd);
        tulisU64le(desc, ukuranData);
        tulisU32le(desc, 0x12345678L);
        byte[] descByte = desc.toByteArray();
        out.write(descByte);
        out.write((XxHash32Arsip.hitung(descByte, 0,
                descByte.length) >>> 8) & 0xFF);
        tulisU32le(out, blok.length
                | (tersimpan ? 0x80000000L : 0));
        out.write(blok);
        tulisU32le(out, XxHash32Arsip.hitung(blok, 0, blok.length)
                & 0xFFFFFFFFL);
        tulisU32le(out, 0);
        tulisU32le(out, XxHash32Arsip.hitung(data, 0, data.length)
                & 0xFFFFFFFFL);
        return out.toByteArray();
    }

    private static void ujiDictIdSatu(String nama, byte[] frame,
            byte[] frameSimpan, byte[] kamus, byte[] harap,
            DekodeFrame dek) throws IOException {
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        dek.jalan(frame, kamus, keluar);
        periksa(Arrays.equals(harap, keluar.toByteArray()),
                nama + " DictID bukan nol dengan kamus isi sama ("
                        + harap.length + " byte)");
        try {
            dek.jalan(frame, null, new ByteArrayOutputStream());
            periksa(false, nama + " tanpa kamus (seharusnya gagal)");
        } catch (IOException e) {
            periksa(e.getMessage().contains("305419896"),
                    nama + " tanpa kamus gagal menyebut DictID: "
                            + e.getMessage());
        }
        keluar.reset();
        dek.jalan(frameSimpan, null, keluar);
        periksa(Arrays.equals(harap, keluar.toByteArray()),
                nama + " DictID bukan nol blok tersimpan tanpa "
                        + "kamus isi sama");
    }

    private static void ujiDictId() throws IOException {
        byte[] kamus = kamusLz();
        byte[] data = dataLz(kamus);
        // Blok merujuk kamus: match 100 jarak 132, literal SEHAT!,
        // match 50 jarak 228. Bentuk token tiap format beda.
        ByteArrayOutputStream b4 = new ByteArrayOutputStream();
        b4.write(0x0F);
        tulisU16le(b4, 132);
        b4.write(81);
        b4.write(0x6F);
        b4.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
        tulisU16le(b4, 228);
        b4.write(31);
        b4.write(0x00);
        ujiDictIdSatu("LZ4",
                frameDictId(new byte[]{4, 0x22, 0x4D, 0x18}, 0x70,
                        b4.toByteArray(), false, data.length, data),
                frameDictId(new byte[]{4, 0x22, 0x4D, 0x18}, 0x70,
                        data, true, data.length, data),
                kamus, data, (masuk, k, keluar) -> MesinLz4.dekode(
                        new ByteArrayInputStream(masuk), masuk.length,
                        -1, keluar, k));
        ByteArrayOutputStream b5 = new ByteArrayOutputStream();
        b5.write(0x07);
        tulisU16le(b5, 132);
        b5.write(90);
        b5.write(0x37);
        b5.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
        tulisU16le(b5, 228);
        b5.write(40);
        b5.write(0x00);
        ujiDictIdSatu("LZ5",
                frameDictId(new byte[]{5, 0x22, 0x4D, 0x18}, 0x10,
                        b5.toByteArray(), false, data.length, data),
                frameDictId(new byte[]{5, 0x22, 0x4D, 0x18}, 0x10,
                        data, true, data.length, data),
                kamus, data, (masuk, k, keluar) -> MesinLz5.dekode(
                        new ByteArrayInputStream(masuk), masuk.length,
                        -1, keluar, k));
        ByteArrayOutputStream literal = new ByteArrayOutputStream();
        tulisU16le(literal, 132);
        literal.write(81);
        literal.write("SEHAT!".getBytes(StandardCharsets.UTF_8));
        tulisU16le(literal, 228);
        literal.write(31);
        ByteArrayOutputStream bl = new ByteArrayOutputStream();
        bl.write(10); // level blok tipe LZ4
        bl.write(0); // subblok tanpa Huffman
        tulisAliranLizard(bl, new byte[0]);
        tulisAliranLizard(bl, new byte[0]);
        tulisAliranLizard(bl, new byte[0]);
        tulisAliranLizard(bl, new byte[]{(byte) 0xF0, (byte) 0xF6});
        tulisAliranLizard(bl, literal.toByteArray());
        ujiDictIdSatu("Lizard",
                frameDictId(new byte[]{6, 0x22, 0x4D, 0x18}, 0x10,
                        bl.toByteArray(), false, data.length, data),
                frameDictId(new byte[]{6, 0x22, 0x4D, 0x18}, 0x10,
                        data, true, data.length, data),
                kamus, data, (masuk, k, keluar) -> MesinLizard.dekode(
                        new ByteArrayInputStream(masuk), masuk.length,
                        -1, keluar, k));
    }

    static void tulisAliranLizard(ByteArrayOutputStream out,
            byte[] aliran) throws IOException {
        out.write(aliran.length & 0xFF);
        out.write((aliran.length >> 8) & 0xFF);
        out.write((aliran.length >> 16) & 0xFF);
        out.write(aliran);
    }
}
