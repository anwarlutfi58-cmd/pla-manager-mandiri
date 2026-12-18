package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Uji mandiri {@link MesinArsipRar7z}: main() membuat arsip uji
 * nyata lalu mengekstraknya dan memeriksa isi sama persis.
 * RAR4/RAR5 tersimpan dan 7z Copy dibangun byte demi byte sesuai
 * spesifikasi format; 7z LZMA/LZMA2 dan BCJ x86+LZMA2 memakai
 * fixture nyata yang ditulis py7zr (encoder liblzma) dari isi
 * berpola yang sama dengan pembuat isi di berkas ini, tertanam
 * sebagai Base64.
 * Bila argumen pertama adalah folder, semua *.7z/*.rar di folder
 * itu ikut diekstrak dan diperiksa terhadap manifest.txt bila ada
 * (baris: jalur TAB ukuran TAB crc32hex). Keluar dengan kode 1
 * bila ada uji gagal. Jalankan di VM:
 * javac -d /tmp/kelas MesinArsipRar7z.java UjiSisaArsip.java
 * java -Dfile.encoding=UTF-8 -cp /tmp/kelas \
 *   com.pla.manajermandiri.mesin.UjiSisaArsip [folder]
 */
public final class UjiSisaArsip {
    private static int lulus;
    private static int gagal;

    public static void main(String[] args) throws Exception {
        File kerja = Files.createTempDirectory("uji-sisa-arsip").toFile();
        ujiRar4(kerja);
        ujiRar5(kerja);
        uji7zSalin(kerja);
        uji7zFixture(kerja, "7z LZMA2 (fixture py7zr)", FIXTURE_LZMA2);
        uji7zFixture(kerja, "7z LZMA (fixture py7zr)", FIXTURE_LZMA1);
        uji7zBcjFixture(kerja);
        ujiBcjAliran();
        ujiVarianDitolak(kerja);
        ujiJalurBerbahaya(kerja);
        if (args.length > 0) ujiFolderEksternal(new File(args[0]), kerja);
        System.out.println("HASIL: " + lulus + " lulus, " + gagal + " gagal");
        if (gagal > 0) System.exit(1);
    }

    // ---------- isi berkas uji (sama dengan pembuat fixture) ----------

    static byte[] isiTxt() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1500; i++)
            sb.append("Baris ").append(i)
                    .append(": pijat lutfi anwar di lamongan, harga enam "
                            + "puluh ribu.\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] lainTxt() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 300; i++)
            sb.append("Catatan lain nomor ").append(i)
                    .append(" untuk pengujian arsip mandiri.\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] dataBin() {
        byte[] b = new byte[8192 + 2000];
        for (int i = 0; i < 8192; i++) b[i] = (byte) ((i * 37 + 11) & 0xFF);
        System.arraycopy(b, 0, b, 8192, 2000);
        return b;
    }

    /** Biner acak semu (LCG) untuk fixture BCJ. */
    static byte[] isiAcakBcj() {
        byte[] b = new byte[2000];
        int s = 123456789;
        for (int i = 0; i < b.length; i++) {
            s = s * 1103515245 + 12345;
            b[i] = (byte) (s >> 16);
        }
        return b;
    }

    /**
     * Data mirip kode x86 untuk fixture BCJ: CALL/JMP rel32 rapat,
     * rantai 0xE8 tumpang tindih, operand berisi 0xE8/0xE9, dan
     * CALL yang operandnya menyeberangi batas 65536 byte (batas
     * siram buffer keluaran decoder LZMA), diakhiri 0xE8 terpotong.
     */
    static byte[] isiKodeBcj() {
        int[] tabelRel = {-50000, -1000, -100, -5, 0, 100, 1000, 50000};
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int s = 987654321;
        while (out.size() < 66000) {
            s = s * 1103515245 + 12345;
            int rel = tabelRel[(s >>> 8) % tabelRel.length];
            out.write(0x55); // push ebp
            out.write(0x8B); // mov ebp, esp
            out.write(0xEC);
            out.write(0xE8); // CALL rel32
            tulisU32le(out, rel);
            out.write(0xE9); // JMP rel32
            tulisU32le(out, -rel);
            out.write(0xE8); // rantai E8 tumpang tindih
            out.write(0xE8);
            out.write(0xE8);
            tulisU32le(out, rel);
            out.write(0xB8); // mov eax, imm32 kecil
            tulisU32le(out, s & 0xFF);
            out.write(0x00);
            out.write(0xFF);
            out.write(0xE8); // CALL sesudah byte 00/FF
            tulisU32le(out, rel);
            out.write(0x0F); // jnz rel32 (bukan E8/E9)
            out.write(0x85);
            tulisU32le(out, rel);
            out.write(0x83); // add esp, 16
            out.write(0xC4);
            out.write(0x10);
            out.write(0xC3); // ret
            for (int i = 0; i < 8; i++) out.write(0x90); // nop
        }
        byte[] b = java.util.Arrays.copyOf(out.toByteArray(), 66000);
        // CALL di 65533: operand menyeberangi batas 65536.
        b[65533] = (byte) 0xE8;
        b[65534] = 0x18;
        b[65535] = (byte) 0xFC;
        b[65536] = (byte) 0xFF;
        b[65537] = (byte) 0xFF;
        // Ekor terpotong: E8 dengan operand tidak lengkap.
        b[b.length - 3] = (byte) 0xE8;
        b[b.length - 2] = 0x01;
        b[b.length - 1] = 0x02;
        return b;
    }

    static byte[] isiKecilBcj() {
        return new byte[]{(byte) 0xE8, 0, 0, 0, 0, (byte) 0xE9,
                (byte) 0xFB, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF,
                (byte) 0x90, (byte) 0x90, (byte) 0xE8, 0x01};
    }

    // ---------- penolong pemeriksaan ----------

    static void periksa(boolean syarat, String label) {
        if (syarat) {
            lulus++;
            System.out.println("LULUS " + label);
        } else {
            gagal++;
            System.out.println("GAGAL " + label);
        }
    }

    static void periksaIsi(File folder, String jalur, byte[] diharapkan,
            String label) throws IOException {
        File f = new File(folder, jalur);
        boolean sama = f.isFile()
                && java.util.Arrays.equals(Files.readAllBytes(f.toPath()),
                        diharapkan);
        periksa(sama, label + " isi " + jalur + " sama persis ("
                + diharapkan.length + " byte)");
    }

    static void periksaDitolak(File arsip, File tujuan, String potonganPesan,
            String label) {
        try {
            MesinArsipRar7z.ekstrak(arsip, tujuan);
            periksa(false, label + " (seharusnya ditolak)");
        } catch (IOException e) {
            boolean cocok = e.getMessage() != null
                    && e.getMessage().contains(potonganPesan);
            periksa(cocok, label + " ditolak: " + e.getMessage());
        }
    }

    static File tulis(File folder, String nama, byte[] isi)
            throws IOException {
        File f = new File(folder, nama);
        Files.write(f.toPath(), isi);
        return f;
    }

    static long crc32(byte[] b) {
        CRC32 crc = new CRC32();
        crc.update(b);
        return crc.getValue();
    }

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
        tulisU32le(kepala, isi.length); // PACK_SIZE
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

    // ---------- 7z Copy buatan sendiri ----------

    static void uji7zSalin(File kerja) throws IOException {
        List<String[]> daftar = new ArrayList<>();
        daftar.add(new String[]{"catatan", null}); // folder
        daftar.add(new String[]{"catatan/isi.txt", "isi"});
        daftar.add(new String[]{"kosong.txt", ""}); // kosong tanpa aliran
        daftar.add(new String[]{"data.bin", "data"});
        File berkas = tulis(kerja, "uji-salin.7z",
                bangun7zSederhana(new byte[]{0x00}, null, daftar));
        File tujuan = new File(kerja, "keluar-7z-salin");
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 3, "7z Copy jumlah berkas 3 (dapat " + n + ")");
        periksaIsi(tujuan, "catatan/isi.txt", isiTxt(), "7z Copy");
        periksaIsi(tujuan, "kosong.txt", new byte[0], "7z Copy");
        periksaIsi(tujuan, "data.bin", dataBin(), "7z Copy");
    }

    /**
     * Bangun 7z satu folder satu penyandi, kepala polos. Entri
     * daftar: {nama, kunciIsi}; kunciIsi null = folder, "" = berkas
     * kosong tanpa aliran, "isi"/"data"/"lain" = isi berpola.
     * Data paket adalah gabungan isi beraliran (benar untuk Copy;
     * untuk penyandi lain hanya umpan penolakan).
     */
    static byte[] bangun7zSederhana(byte[] idPenyandi, byte[] sifat,
            List<String[]> daftar) throws IOException {
        ByteArrayOutputStream paket = new ByteArrayOutputStream();
        List<byte[]> isiBeraliran = new ArrayList<>();
        for (String[] entri : daftar) {
            if (entri[1] != null && !entri[1].isEmpty()) {
                byte[] isi = entri[1].equals("isi") ? isiTxt()
                        : entri[1].equals("data") ? dataBin() : lainTxt();
                isiBeraliran.add(isi);
                paket.write(isi);
            }
        }
        byte[] paketByte = paket.toByteArray();
        ByteArrayOutputStream kepala = new ByteArrayOutputStream();
        kepala.write(0x01); // kHeader
        kepala.write(0x04); // kMainStreamsInfo
        kepala.write(0x06); // kPackInfo
        kepala.write(uint64(0)); // PackPos
        kepala.write(uint64(1)); // NumPackStreams
        kepala.write(0x09); // kSize
        kepala.write(uint64(paketByte.length));
        kepala.write(0x00);
        kepala.write(0x07); // kUnpackInfo
        kepala.write(0x0B); // kFolder
        kepala.write(uint64(1)); // NumFolders
        kepala.write(0); // External
        kepala.write(uint64(1)); // NumCoders
        kepala.write(idPenyandi.length | (sifat != null ? 0x20 : 0));
        kepala.write(idPenyandi);
        if (sifat != null) {
            kepala.write(uint64(sifat.length));
            kepala.write(sifat);
        }
        kepala.write(0x0C); // kCodersUnpackSize
        kepala.write(uint64(paketByte.length));
        kepala.write(0x0A); // kCRC folder
        kepala.write(1); // AllAreDefined
        tulisU32le(kepala, crc32(paketByte));
        kepala.write(0x00);
        if (isiBeraliran.size() > 1) {
            kepala.write(0x08); // kSubStreamsInfo
            kepala.write(0x0D); // kNumUnpackStream
            kepala.write(uint64(isiBeraliran.size()));
            kepala.write(0x09); // kSize kecuali terakhir
            for (int i = 0; i < isiBeraliran.size() - 1; i++)
                kepala.write(uint64(isiBeraliran.get(i).length));
            kepala.write(0x0A); // kCRC
            kepala.write(1);
            for (byte[] isi : isiBeraliran) tulisU32le(kepala, crc32(isi));
            kepala.write(0x00);
        }
        kepala.write(0x00); // akhir StreamsInfo
        kepala.write(0x05); // kFilesInfo
        kepala.write(uint64(daftar.size()));
        // kEmptyStream + kEmptyFile bila ada entri tanpa aliran.
        boolean adaTanpaAliran = false;
        for (String[] e : daftar) if (e[1] == null || e[1].isEmpty())
            adaTanpaAliran = true;
        if (adaTanpaAliran) {
            byte[] bitAliran = bitset(daftar.size(), i ->
                    daftar.get(i)[1] == null || daftar.get(i)[1].isEmpty());
            kepala.write(0x0E);
            kepala.write(uint64(bitAliran.length));
            kepala.write(bitAliran);
            List<Integer> tanpa = new ArrayList<>();
            for (int i = 0; i < daftar.size(); i++)
                if (daftar.get(i)[1] == null || daftar.get(i)[1].isEmpty())
                    tanpa.add(i);
            byte[] bitBerkas = bitset(tanpa.size(), i ->
                    daftar.get(tanpa.get(i))[1] != null);
            kepala.write(0x0F);
            kepala.write(uint64(bitBerkas.length));
            kepala.write(bitBerkas);
        }
        ByteArrayOutputStream nama = new ByteArrayOutputStream();
        nama.write(0); // External
        for (String[] e : daftar) {
            for (char c : e[0].toCharArray()) {
                nama.write(c & 0xFF);
                nama.write((c >> 8) & 0xFF);
            }
            nama.write(0);
            nama.write(0);
        }
        kepala.write(0x11); // kName
        kepala.write(uint64(nama.size()));
        kepala.write(nama.toByteArray());
        kepala.write(0x00); // akhir FilesInfo
        kepala.write(0x00); // akhir Header
        byte[] kepalaByte = kepala.toByteArray();
        ByteArrayOutputStream arsip = new ByteArrayOutputStream();
        arsip.write(new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF,
                0x27, 0x1C, 0, 4});
        ByteArrayOutputStream kepalaAwal = new ByteArrayOutputStream();
        tulisU64le(kepalaAwal, paketByte.length); // NextHeaderOffset
        tulisU64le(kepalaAwal, kepalaByte.length); // NextHeaderSize
        tulisU32le(kepalaAwal, crc32(kepalaByte)); // NextHeaderCRC
        tulisU32le(arsip, crc32(kepalaAwal.toByteArray()));
        arsip.write(kepalaAwal.toByteArray());
        arsip.write(paketByte);
        arsip.write(kepalaByte);
        return arsip.toByteArray();
    }

    interface SyaratBit { boolean uji(int i); }

    static byte[] bitset(int n, SyaratBit syarat) {
        byte[] hasil = new byte[(n + 7) / 8];
        for (int i = 0; i < n; i++)
            if (syarat.uji(i)) hasil[i / 8] |= (byte) (0x80 >> (i % 8));
        return hasil;
    }

    static byte[] uint64(long nilai) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (nilai < 0x80) {
            out.write((int) nilai);
            return out.toByteArray();
        }
        int byteTambahan = 1;
        while (nilai >= (1L << (7 * byteTambahan + (7 - byteTambahan))))
            byteTambahan++;
        int pertama = 0;
        for (int i = 0; i < byteTambahan; i++) pertama |= 0x80 >> i;
        int bitPertama = 7 - byteTambahan;
        pertama |= (int) (nilai >> (8 * byteTambahan)) & ((1 << bitPertama) - 1);
        out.write(pertama);
        for (int i = 0; i < byteTambahan; i++)
            out.write((int) (nilai >> (8 * i)) & 0xFF);
        return out.toByteArray();
    }

    // ---------- fixture 7z nyata (py7zr/liblzma) ----------

    static void uji7zFixture(File kerja, String label, String base64)
            throws IOException {
        byte[] arsip = Base64.getDecoder().decode(
                base64.replaceAll("\\s", ""));
        File berkas = tulis(kerja, label.replaceAll("[^A-Za-z0-9]+", "-")
                + ".7z", arsip);
        File tujuan = new File(kerja, "keluar-" + berkas.getName());
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 4, label + " jumlah berkas 4 (dapat " + n + ")");
        periksaIsi(tujuan, "catatan/isi.txt", isiTxt(), label);
        periksaIsi(tujuan, "catatan/lain.txt", lainTxt(), label);
        periksaIsi(tujuan, "data.bin", dataBin(), label);
        periksaIsi(tujuan, "kosong.txt", new byte[0], label);
    }

    static void uji7zBcjFixture(File kerja) throws IOException {
        byte[] arsip = Base64.getDecoder().decode(
                FIXTURE_BCJ_LZMA2.replaceAll("\\s", ""));
        File berkas = tulis(kerja, "bcj-lzma2-fixture.7z", arsip);
        File tujuan = new File(kerja, "keluar-bcj-lzma2-fixture");
        int n = MesinArsipRar7z.ekstrak(berkas, tujuan);
        periksa(n == 3, "7z BCJ+LZMA2 (fixture py7zr) jumlah berkas 3"
                + " (dapat " + n + ")");
        periksaIsi(tujuan, "kode.bin", isiKodeBcj(),
                "7z BCJ+LZMA2 (fixture py7zr)");
        periksaIsi(tujuan, "acak.bin", isiAcakBcj(),
                "7z BCJ+LZMA2 (fixture py7zr)");
        periksaIsi(tujuan, "kecil.bin", isiKecilBcj(),
                "7z BCJ+LZMA2 (fixture py7zr)");
        periksa(crc32(isiKodeBcj()) == CRC_KODE_BCJ
                        && crc32(isiAcakBcj()) == CRC_ACAK_BCJ,
                "7z BCJ+LZMA2 CRC isi uji kode/acak sesuai fixture");
    }

    /**
     * Saringan BCJ harus memberi hasil sama berapa pun potongan
     * tulisnya (keadaan prevMask/prevPos dan ekor tertahan lintas
     * batas potongan), termasuk dengan offset awal bukan nol.
     */
    static void ujiBcjAliran() throws IOException {
        byte[] data = gabung(isiKodeBcj(), isiAcakBcj());
        byte[][] sifatDaftar = {null,
                new byte[]{0x00, 0x50, 0x34, 0x12}};
        for (byte[] sifat : sifatDaftar) {
            byte[] sekali = saringBcj(data, sifat, data.length);
            byte[] perByte = saringBcj(data, sifat, 1);
            byte[] perTujuh = saringBcj(data, sifat, 7);
            String label = sifat == null ? "offset 0" : "offset awal";
            periksa(java.util.Arrays.equals(sekali, perByte)
                            && java.util.Arrays.equals(sekali, perTujuh),
                    "BCJ aliran " + label
                            + " sama untuk potongan 1/7/sekali jalan ("
                            + data.length + " byte)");
        }
    }

    static byte[] saringBcj(byte[] data, byte[] sifat, int potong)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MesinArsipRar7z.SaringanBcjX86 s =
                new MesinArsipRar7z.SaringanBcjX86(out, sifat);
        for (int i = 0; i < data.length; i += potong)
            s.write(data, i, Math.min(potong, data.length - i));
        s.selesai();
        return out.toByteArray();
    }

    // ---------- varian ditolak & jalur berbahaya ----------

    static void ujiVarianDitolak(File kerja) throws IOException {
        // RAR4 terkompresi metode 0x33.
        ByteArrayOutputStream rar4 = new ByteArrayOutputStream();
        rar4.write(new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00});
        rar4.write(blokRar4(0x73, 0, new byte[6], null));
        rar4.write(berkasRar4("isi.txt", isiTxt(), 0x33, false, false));
        rar4.write(blokRar4(0x7B, 0, new byte[0], null));
        periksaDitolak(tulis(kerja, "kompresi.rar4", rar4.toByteArray()),
                new File(kerja, "tolak-rar4"), "RAR4 terkompresi (metode 0x33",
                "RAR4 terkompresi");
        // RAR5 terkompresi metode 3.
        ByteArrayOutputStream rar5 = new ByteArrayOutputStream();
        rar5.write(new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00});
        rar5.write(kepalaRar5(1, 0, vint(0), null, null));
        rar5.write(berkasRar5("isi.txt", isiTxt(), 3, false));
        rar5.write(kepalaRar5(5, 0, vint(0), null, null));
        periksaDitolak(tulis(kerja, "kompresi.rar5", rar5.toByteArray()),
                new File(kerja, "tolak-rar5"), "RAR5 terkompresi (metode 3",
                "RAR5 terkompresi");
        // 7z PPMd dan AES.
        List<String[]> satu = new ArrayList<>();
        satu.add(new String[]{"isi.txt", "isi"});
        periksaDitolak(tulis(kerja, "ppmd.7z", bangun7zSederhana(
                        new byte[]{0x03, 0x04, 0x01}, new byte[5], satu)),
                new File(kerja, "tolak-ppmd"), "penyandi PPMd", "7z PPMd");
        periksaDitolak(tulis(kerja, "aes.7z", bangun7zSederhana(
                        new byte[]{0x06, (byte) 0xF1, 0x07, 0x01},
                        new byte[18], satu)),
                new File(kerja, "tolak-aes"), "AES-256 terenkripsi sandi",
                "7z AES");
        periksaDitolak(tulis(kerja, "bcj2.7z", bangun7zSederhana(
                        new byte[]{0x03, 0x03, 0x01, 0x1B}, null, satu)),
                new File(kerja, "tolak-bcj2"), "penyandi BCJ2", "7z BCJ2");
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
        periksaDitolak(tulis(kerja, "jahat.7z", bangun7zSederhana(
                        new byte[]{0x00}, null, jahat)),
                new File(kerja, "aman-7z"), "jalur berbahaya",
                "7z jalur ../");
        periksa(!new File(kerja, "jahat2.txt").exists(),
                "7z jalur ../ tidak menulis di luar tujuan");
    }

    // ---------- folder eksternal (arsip nyata dari alat VM) ----------

    static void ujiFolderEksternal(File folder, File kerja)
            throws IOException {
        File manifest = new File(folder, "manifest.txt");
        List<String[]> barisManifest = new ArrayList<>();
        if (manifest.isFile()) {
            for (String baris : Files.readAllLines(manifest.toPath(),
                    StandardCharsets.UTF_8)) {
                if (!baris.trim().isEmpty())
                    barisManifest.add(baris.split("\t"));
            }
        }
        File[] daftar = folder.listFiles((d, nama) ->
                nama.endsWith(".7z") || nama.endsWith(".rar"));
        if (daftar == null) {
            periksa(false, "folder eksternal tidak terbaca: " + folder);
            return;
        }
        java.util.Arrays.sort(daftar);
        for (File arsip : daftar) {
            File tujuan = new File(kerja, "eksternal-" + arsip.getName());
            try {
                int n = MesinArsipRar7z.ekstrak(arsip, tujuan);
                System.out.println("EKSTERNAL " + arsip.getName()
                        + " -> " + n + " berkas");
                periksa(n > 0, "eksternal " + arsip.getName());
                for (String[] baris : barisManifest) {
                    File f = new File(tujuan, baris[0]);
                    boolean cocok = f.isFile()
                            && f.length() == Long.parseLong(baris[1])
                            && crc32(Files.readAllBytes(f.toPath()))
                                    == Long.parseLong(baris[2], 16);
                    periksa(cocok, "eksternal " + arsip.getName()
                            + " manifest " + baris[0]);
                }
            } catch (IOException e) {
                periksa(false, "eksternal " + arsip.getName()
                        + " gagal: " + e.getMessage());
            }
        }
    }

    // ---------- penolong byte ----------

    static byte[] gabung(byte[] a, byte[] b) {
        byte[] hasil = new byte[a.length + b.length];
        System.arraycopy(a, 0, hasil, 0, a.length);
        System.arraycopy(b, 0, hasil, a.length, b.length);
        return hasil;
    }

    static void tulisU16le(ByteArrayOutputStream out, int nilai) {
        out.write(nilai & 0xFF);
        out.write((nilai >> 8) & 0xFF);
    }

    static void tulisU32le(ByteArrayOutputStream out, long nilai) {
        for (int i = 0; i < 4; i++) out.write((int) (nilai >> (8 * i)) & 0xFF);
    }

    static void tulisU64le(ByteArrayOutputStream out, long nilai) {
        for (int i = 0; i < 8; i++) out.write((int) (nilai >> (8 * i)) & 0xFF);
    }

    // Fixture ditulis py7zr 1.1.4 (encoder liblzma), isi berpola sama
    // dengan isiTxt()/lainTxt()/dataBin()/kosong.txt di atas, struktur
    // catatan/isi.txt, catatan/lain.txt, data.bin, kosong.txt.
    private static final String FIXTURE_LZMA2 =
            "N3q8ryccAATR/EpPTQkAAAAAAAAXAAAAAAAAAIpGSbnh5QsIoF0AIRhKRquZPkE2"
            + "JVUj8bxMlSTNMcSAowBUDbZ+aN2d23cLhxo7gQ9dk2WKI6IUkRSRYycap1ZalUbI"
            + "yCXTf7BXfMK4M8b1ZoPiVeFajELSgBDPu/FoxHbKaSJmNyenpdTvDxdykeU7ldIV"
            + "5cuvhygI/W+qt1QJh8i06iK9NBXl+cfmivja37FWU+DIB+Wgv054DPpb0XCV2Va+"
            + "l5ZJ/9EPFb2VS6kDDGQh+6QOQo37OLyRCwnfGB90Fv1IdmdmziV6d9axewMPTKe4"
            + "Na4bqvL053B38PSkGuulpGZhuylFhkJ7nmWIAwJ9OXNBh6mK9eC/VqXQFXu8dSNx"
            + "OfrCS1HwhwPWePo06jTwN/7rezprSrKmEyJvqiiWxgrleEzbKyahyH26opM1yCRY"
            + "JRRAin8zy2Kxc8pq1xmBzUHchOd84HqNNGYk30KHpYJeH6v9Gmd5v2KL3MXgIquh"
            + "Lp7hJJbKOvQley047tkJdrqTpsssKnYNgpCh+h3DIApXq/PaJKTVR/GpvyLPOegV"
            + "qS8QWqAA8WMBny8H0KJH+EiHHS5jeyvzopHdvID9qNwVBexzg8cRw/o5K+O6/9/G"
            + "uOJQLMD5IML4QHBMGmwaKigiNmAmPQC1r721IrItfdxTLxJg60FcLz/W+nXv2QUS"
            + "ZmTCHozRnzHD3mz19QDsyhoG5DEdv+bZJbm4rlB7ohMnio7ra+PrVJeTzwzRNXLt"
            + "GRVudfL0+GQ7OgQknm4abQW3Su1yoU3THIQ2hYlwkFEBdK9NlITXzxIUIqtA0eRu"
            + "UQXLYMu6K5WmH74sUs2c2t2ckFbIoPkeA9CjEXvdXy5QIUWwKz8cm/Sa5n9A09mO"
            + "w/N/oSydxsfbEwIfqSQ+t217rfUjnLw2nYbmSed4FExFqxb520uxt29ASsjNwoNy"
            + "Q50H8RB/zGsUoBYnN97Wo+n8PB2B59MPakkT+sJ1UyB/cLHzmM2vGToIwi8FmjYP"
            + "ClEwccZNKk7oQBqqQz7l7YZOnC56m6X/1EY+IIYxnOLqS825zLYEQUVgNd3h2+Rh"
            + "3jWyOeGnxK2PFxlfGZHU0xYjRFM4BX3Vsp/uuOjVenFpqOQKmsvrh3+6P/1uF8K2"
            + "iJozOpjjH41fUwA9ppSWTFIUyXWzDKmqmLvgSaPLRl27r7ZoVr0aX7j6UM4aKIBL"
            + "YZzC/P1itwocOyctTcR17TIhuuI2n/8xSZDF49Ep5F1b/7z1oMsRm+dy8KRveDNG"
            + "Y+JO8NseJ05FnjETwl4Mz4FMq/5v9COfrOZxjIzou6mTHKbzyLEh9tbkQ7g/XY+m"
            + "HH1PIJHDdZM07/WT5ba3F1wDQJL6zxas4iCpF8flUHVKsu5id1aYDLHIcKFR67ND"
            + "UZIF7NMgz8yJWGr0j7byj9+y/8+jpFWaW17gCQ7Q3A9FSjrVNF7/lYBQmTKqRk0L"
            + "hyOLehacB5yv8Ny5FQ40V3uVzLJ5GKrf6XmzKgVhruPrPaJUl6WXfVHRSPXt0D2s"
            + "5j1AOVFVbt0SBwlNNNXSkZeQhK5u9jZh6xaOiXJSUEtJVvbHIenI+AGNCCTvzLMS"
            + "WeatowTLZul085Sy3dO7TpX7H+tKZgnOfGEdgQlvbJey6BgeEW2TBaS4ZqDfP1Hg"
            + "4Crs1CQpiUjZi6jYcXM1U70F9YW2kZ+ALnJ+AvgXbTPwIBTWATGPAWVbfrafOWZR"
            + "LccupL+Z3J0snNwPWOc+UNQF/Mi0zrRJnuAxz2cPGq7R6hsGeitCLSRzd8NYQ0tV"
            + "KVRMxIjEpV/oKQVKlpD3k5glUnmnB0aat5mKdq3tlx/TVpMtBM12lOOiRpO0SseF"
            + "xGqZ/pODfrYFYWXbIdQ8QaBH9Gwmh6SGz8lF5lXgPJNPYoxgGwpKPBHh/3OHJdEn"
            + "wRbAGnYFJEj3U56Apbz1NrtspDYNZaxGQMTirY+rLc2q//UdL4JT6l5Rphxzy+n/"
            + "q+6jYsGYz9RnpUpiDXz3lYyY8lL9LWUzTfIluE37G1kP3Wz4+50WS99mktNzxxq3"
            + "jMIXxxZWSfrelEWvwv86QFN7lid1yDbwaXKOsuz8lwCq+oE3Co3nL8xltYgVjzN9"
            + "XCyzSBgGhdob75YEAQE33IS2NYSKrc/7mPSnBL5YqT/OYjF6fbA6/OVuUiH5jB2D"
            + "rFzvMOjzfTOvbkcrRZFXt1O4hfPky8UWATJFOQK/15GImWqYTjyI7gYqxf1yGU1D"
            + "xvjjcrfXup9XJFz49+/nP8SByMQNYGlpCXALA7Ps8uQU9wxll61W8r8w82bG5Cgx"
            + "Q3FBbvRF3kB240c7ug2FJXUZ+au94w7Wc5GcoS3kfpE6AtpFCUoX02tPp0kEysNe"
            + "wLoXzYGr/yR80bh+iJDuILgBfR8kuJx5qHlTCbNcCjMyIX+DsMqx2xs23D+PTdi/"
            + "F+kfj/0U9M/d0y3lbIfrtencD6OpilXLAXgmkXEQc4oWUHhSEM7QBfk7IoPOrXXv"
            + "zyAt+3KhfnCAgZa+TzPnDIO+AmDaIR5b1n177BqRy8z29C5O/++0w5LFA6f6Akd0"
            + "ZOvyeMlAzouJMdUKGmw6oECc6Gze4mu+U050GYrYdPqbTkZmbt/KJwtuYFx5i4QD"
            + "wn2nWkvTU7Fl4qi7lsPTMewOBoWI5Vv15zT1HrqDQLs0HZvqsiaBmqtS6nu/4pkh"
            + "Z45sFivXNNLBP58b8Ydfz9o2A4kxShUOjiOgiE/7WsnRkKJ/3sscnBQUNpRl6FBI"
            + "MG1E9fpjuMlnTrUcZi8Q13mHvxCVScFDtIXphMgB2XX0/hDb/bn6+FTrrnKbYgbS"
            + "RQoG6u2JWdH0CYHpceAtSSre/w5bsBJlwa5tgEZgyoVZALbaOka5U6Ek9X0kbMm8"
            + "W6o2a8GHNl6e0YrcBjpwmv1Fbw27X1zGj3xC1wKXhD61gZxFL+MZq5G9jfXsM4GG"
            + "v2wJyM8O0odvdD1yzhwMwAwVvgrn6XciM5OLPuPWnaL0lb9bkiQAAOABEgCdXQAA"
            + "gTMHrg/ViI5bFyTT/rNwFrF92OENjY6qXVSOB3JHDcxu8r8rR9vbrR9RJt6sOv5G"
            + "Tf8LQ3Pkn/xggdR0vdOVaUqAjpwPaCIEadDaYQHScqa5a4NHWmvWRBWlm3lxOX39"
            + "/XzlFN65Dt4Tc2z8wcgANDgQnlxwiL2oeVoo6gXXMwgxNIvEDWINEtRnAz+MRSEI"
            + "iajFN+oRgCSQAAAAABcGiKgBCYClAAcLAQABISEBGAyBEwAA";
    private static final String FIXTURE_LZMA1 =
            "N3q8ryccAARoQ7HdUAkAAAAAAAAXAAAAAAAAAL9N/WUAIRhKRquZPkE2JVUj8bxM"
            + "lSTNMcSAowBUDbZ+aN2d23cLhxo7gQ9dk2WKI6IUkRSRYycap1ZalUbIyCXTf7BX"
            + "fMK4M8b1ZoPiVeFajELSgBDPu/FoxHbKaSJmNyenpdTvDxdykeU7ldIV5cuvhygI"
            + "/W+qt1QJh8i06iK9NBXl+cfmivja37FWU+DIB+Wgv054DPpb0XCV2Va+l5ZJ/9EP"
            + "Fb2VS6kDDGQh+6QOQo37OLyRCwnfGB90Fv1IdmdmziV6d9axewMPTKe4Na4bqvL0"
            + "53B38PSkGuulpGZhuylFhkJ7nmWIAwJ9OXNBh6mK9eC/VqXQFXu8dSNxOfrCS1Hw"
            + "hwPWePo06jTwN/7rezprSrKmEyJvqiiWxgrleEzbKyahyH26opM1yCRYJRRAin8z"
            + "y2Kxc8pq1xmBzUHchOd84HqNNGYk30KHpYJeH6v9Gmd5v2KL3MXgIquhLp7hJJbK"
            + "OvQley047tkJdrqTpsssKnYNgpCh+h3DIApXq/PaJKTVR/GpvyLPOegVqS8QWqAA"
            + "8WMBny8H0KJH+EiHHS5jeyvzopHdvID9qNwVBexzg8cRw/o5K+O6/9/GuOJQLMD5"
            + "IML4QHBMGmwaKigiNmAmPQC1r721IrItfdxTLxJg60FcLz/W+nXv2QUSZmTCHozR"
            + "nzHD3mz19QDsyhoG5DEdv+bZJbm4rlB7ohMnio7ra+PrVJeTzwzRNXLtGRVudfL0"
            + "+GQ7OgQknm4abQW3Su1yoU3THIQ2hYlwkFEBdK9NlITXzxIUIqtA0eRuUQXLYMu6"
            + "K5WmH74sUs2c2t2ckFbIoPkeA9CjEXvdXy5QIUWwKz8cm/Sa5n9A09mOw/N/oSyd"
            + "xsfbEwIfqSQ+t217rfUjnLw2nYbmSed4FExFqxb520uxt29ASsjNwoNyQ50H8RB/"
            + "zGsUoBYnN97Wo+n8PB2B59MPakkT+sJ1UyB/cLHzmM2vGToIwi8FmjYPClEwccZN"
            + "Kk7oQBqqQz7l7YZOnC56m6X/1EY+IIYxnOLqS825zLYEQUVgNd3h2+Rh3jWyOeGn"
            + "xK2PFxlfGZHU0xYjRFM4BX3Vsp/uuOjVenFpqOQKmsvrh3+6P/1uF8K2iJozOpjj"
            + "H41fUwA9ppSWTFIUyXWzDKmqmLvgSaPLRl27r7ZoVr0aX7j6UM4aKIBLYZzC/P1i"
            + "twocOyctTcR17TIhuuI2n/8xSZDF49Ep5F1b/7z1oMsRm+dy8KRveDNGY+JO8Nse"
            + "J05FnjETwl4Mz4FMq/5v9COfrOZxjIzou6mTHKbzyLEh9tbkQ7g/XY+mHH1PIJHD"
            + "dZM07/WT5ba3F1wDQJL6zxas4iCpF8flUHVKsu5id1aYDLHIcKFR67NDUZIF7NMg"
            + "z8yJWGr0j7byj9+y/8+jpFWaW17gCQ7Q3A9FSjrVNF7/lYBQmTKqRk0LhyOLehac"
            + "B5yv8Ny5FQ40V3uVzLJ5GKrf6XmzKgVhruPrPaJUl6WXfVHRSPXt0D2s5j1AOVFV"
            + "bt0SBwlNNNXSkZeQhK5u9jZh6xaOiXJSUEtJVvbHIenI+AGNCCTvzLMSWeatowTL"
            + "Zul085Sy3dO7TpX7H+tKZgnOfGEdgQlvbJey6BgeEW2TBaS4ZqDfP1Hg4Crs1CQp"
            + "iUjZi6jYcXM1U70F9YW2kZ+ALnJ+AvgXbTPwIBTWATGPAWVbfrafOWZRLccupL+Z"
            + "3J0snNwPWOc+UNQF/Mi0zrRJnuAxz2cPGq7R6hsGeitCLSRzd8NYQ0tVKVRMxIjE"
            + "pV/oKQVKlpD3k5glUnmnB0aat5mKdq3tlx/TVpMtBM12lOOiRpO0SseFxGqZ/pOD"
            + "frYFYWXbIdQ8QaBH9Gwmh6SGz8lF5lXgPJNPYoxgGwpKPBHh/3OHJdEnwRbAGnYF"
            + "JEj3U56Apbz1NrtspDYNZaxGQMTirY+rLc2q//UdL4JT6l5Rphxzy+n/q+6jYsGY"
            + "z9RnpUpiDXz3lYyY8lL9LWUzTfIluE37G1kP3Wz4+50WS99mktNzxxq3jMIXxxZW"
            + "SfrelEWvwv86QFN7lid1yDbwaXKOsuz8lwCq+oE3Co3nL8xltYgVjzN9XCyzSBgG"
            + "hdob75YEAQE33IS2NYSKrc/7mPSnBL5YqT/OYjF6fbA6/OVuUiH5jB2DrFzvMOjz"
            + "fTOvbkcrRZFXt1O4hfPky8UWATJFOQK/15GImWqYTjyI7gYqxf1yGU1DxvjjcrfX"
            + "up9XJFz49+/nP8SByMQNYGlpCXALA7Ps8uQU9wxll61W8r8w82bG5CgxQ3FBbvRF"
            + "3kB240c7ug2FJXUZ+au94w7Wc5GcoS3kfpE6AtpFCUoX02tPp0kEysNewLoXzYGr"
            + "/yR80bh+iJDuILgBfR8kuJx5qHlTCbNcCjMyIX+DsMqx2xs23D+PTdi/F+kfj/0U"
            + "9M/d0y3lbIfrtencD6OpilXLAXgmkXEQc4oWUHhSEM7QBfk7IoPOrXXvzyAt+3Kh"
            + "fnCAgZa+TzPnDIO+AmDaIR5b1n177BqRy8z29C5O/++0w5LFA6f6Akd0ZOvyeMlA"
            + "zouJMdUKGmw6oECc6Gze4mu+U050GYrYdPqbTkZmbt/KJwtuYFx5i4QDwn2nWkvT"
            + "U7Fl4qi7lsPTMewOBoWI5Vv15zT1HrqDQLs0HZvqsiaBmqtS6nu/4pkhZ45sFivX"
            + "NNLBP58b8Ydfz9o2A4kxShUOjiOgiE/7WsnRkKJ/3sscnBQUNpRl6FBIMG1E9fpj"
            + "uMlnTrUcZi8Q13mHvxCVScFDtIXphMgB2XX0/hDb/bn6+FTrrnKbYgbSRQoG6u2J"
            + "WdH0CYHpceAtSSre/w5bsBJlwa5tgEZgyoVZALbaOka5U6Ek9X0kbMm8W6o2a8GH"
            + "Nl6e0YrcBjpwmv1Fbw27X1zGj3xC1wKXhD61gZxFL+MZq5G9jfXsM4GGv2wJyM8O"
            + "0odvdD1yzhwMwAwVvgrn6XciM5OLPuPWnaL0lb9e30aBH//KBb5g4AEWAKFdAACB"
            + "MweuD9WIiK7XJNP+s34viZK+vjzamGU1MPoyh1ubdD7u5jmOaEpxEfnTre+P5sxK"
            + "/5OTIMZwdSUSCyFcvts/+Rq4YEK3ThXutINW1y7MP7tUF0jFRsHM5WUboI2heRV/"
            + "z4Q0W4mgRF+GcXYu/B0EXVRDJMCe8NBl/JW85pnFPoL0ZnjkxloYPfTwzS62Lxsk"
            + "l3BIqlckNc2+niHwAAAAABcGiKcBCYCpAAcLAQABISEBGAyBFwAA";

    // Fixture BCJ x86+LZMA2 ditulis py7zr 1.1.4 (encoder
    // liblzma, filter X86 lalu LZMA2 preset 6), isi sama
    // dengan isiKodeBcj()/isiAcakBcj()/isiKecilBcj() di atas,
    // struktur kode.bin, acak.bin, kecil.bin dalam satu folder.
    private static final long CRC_KODE_BCJ = 0x646A0946L;
    private static final long CRC_ACAK_BCJ = 0x5DF68B03L;
    private static final String FIXTURE_BCJ_LZMA2 =
            "N3q8ryccAAT/l5IqG0QAAAAAAAAYAAAAAAAAABIVURThCa1DiF0AKqLZjoED0JuD1yRSl73y"
            + "ACGepoTQ+W5fbnK0WiJI4q7XHARid6uuZHUYIHEgkiQmZeKRwWMPUxCRKhUDc47dvvvh3epD"
            + "EBFHKr5GHY4n5Z/ttbrd+vMYYL0RHKOn8D/clMVj+xR/JyZdg8daXBiQaeZi3EQMH2CqNDbT"
            + "zr4Um31kIwXpVD5iSyxLZOdWA4zM3kRRXSQppjUISqCepsX9WQpAwNZBRTnd9v44NEa49IhB"
            + "Bv8/paaxtkT30HXk7Mv/E+cSAElLI2QnbvEhU/L7kxeZQH0bcOe3v1xUTr6I7vo8mdhvDTgP"
            + "CQShsgMKv8W7vGYOOfPsASF7Q56MRChn6fPGj6+TMCOnyAQSyQyyHuVTVQfHnKrzEbtg+eAC"
            + "0QEH2goxNK7tFqHgDTdkug4ysDo82DTZGCJeKjDIVKPGZavofJpZqSSaJd9KIIZgQqE8R4FT"
            + "gd7HRuY2GCNm4rzE8OCa15YSwsPIqBtJA2kxsSglxAq3Ls1Zl3PEPzu3WYtwN927zSGPGedF"
            + "v1m593JdtWXtuBcDjHbIhPF87hs5qd+suGUEu3sUKeXyisLjIcVtuTv2o+ruXIVw6g870Mn7"
            + "EQan1/PQRiVXnTqup3idQ0R4CAajaCOkPAF1bY8uKz3nGgI/mKcpA8+GSpvzRWnuTwkJz8Tm"
            + "1OmIM1nL7OjTl6qkk1nqlLBZTQkRXzDMjHav9zj86D/LATrYQ7DJKW3Ae9eWb+fvX1zmvxjf"
            + "Fg2k18kOLCu6Y07dtl+yd61EafWIfUxrr5X/PbWx3EfeRysGfz08I8rU039F3Ncd+GCMb5j7"
            + "McLD3XhYNaFZ4p3KqQPOWRsxWxwnwN8kJjKK0flwxsEql5BOP7szUOrnoppS2mOnLkIQtnRx"
            + "QohaK2pCPcjUDpekkaQXlBGooBRKXNKVIxHI8Pb2GxADqiOh1VxIOOCLt//mZTBKxlHHjNg5"
            + "z9aOaVwEV6O2PXR0D29c2gxt1XSHLdg9MKlApqbyD0C1R9j+oTF2dW+MduoAuvpyDGSDgjmi"
            + "GRFRS+YGMQQJXNtSUW6S9YjT8wMi2tqGlu7/304Q8mQv2ZCtwy+AM7Y5T2s7VOGrJyJRdRqX"
            + "ozde55pVY4+MIZVqbEmW3+jpGf68KiHTezoF2Pdf4E5QTMFL6HrH8bdVhWJYlZI07zN8W3Vp"
            + "dZ6zmo8r9RdkpbGe2e3yJJ72TXdjVpdsk59fYCN/Bu9QRUvHfb4XoXfxmsx+BhVepZVJ/hbd"
            + "CeirJR2ZMDkeMJhNgnyWG4ye+tjvi7oVhwsvCbfJLfmKS/0PbKQWq4G5QkX3NO62hw98152S"
            + "M8ghY2dDH2Ho/osd5aIFi7L9vQHR4fPaQSuV92Y5P/fFfvkYksxX9k6I6Z30o9jC79WDWWZT"
            + "w1A1YP8y24025K4SGJfg1C2en+4qeZpoxE576aa0q0E77gQzZtl0MIzkIPmMeIvx+XkPlD47"
            + "Lve7VeVBAAtw+0VVW5cDYN7Q4TWd89ay/LYMA2NefLdqgiREmH9udvGytS1ni5kubs7nmYDR"
            + "n9XOHc/b+/fWVDztrPL+/qDe6sy/JNqdyUfhZcpS8vG8C14sIZXHo5WfSBxpToXymYPUluZ8"
            + "nhEzdu72/4f+NGhYRFgGS0LMmXql5DazCTX1km9Bw8FyNT9XRKyULljd59zp03jbHfC5ZcwE"
            + "N3NQRvK/i40G1+nNkCntIrOz9TZIAen13+vvp709FqIo6gI6ASFiQdCtFSToHg34j2XW92It"
            + "Dgh+wkOthmBlWWvMPBrJS5iY08f9D3b84psMlBuzI3Im7LwQQ25UkZkjl/bN3wOiePpMxdq6"
            + "FtPKCw9nejZpZ6Xo/UZ5/xuj9qbr/7LgXCoq1jceln0+VMiiCZvpwVSd68HulQTKLsdGFPfo"
            + "UHiyJfkCYGUxImek46ErV8ZENdlZcLYgbGRhI4bCqcIL3gtz4DjqXd8eBYY2PYG+FFnnmI+R"
            + "qFTbhC0uLB1eY8X2denB6DjCHhxUYcvHB7qnzcmTeo+2Ry1BNPTZcwF46gm93zJ5wZHdr05c"
            + "yfAYJHLIbSTloiOE9bqhNSHm8u6351d+rsWpnW5eOdPko3VhZBMRPTAWuAIB48F1+cEhBE8d"
            + "XTg84GUXFRGzrx3SeCLx9re2EbFI3B7AfdHni2YsplYaxerLzE2R9nlia6MV9vj14qZUsixI"
            + "oa/VKMeic+Rdmz+RxrcY6YNriYpak97JyukR2AwxQbrzG4fh5CT3/M0Q2tscJ49CXldFiBg5"
            + "XbAqHBf94avBz/OTXBx3jOxhD/5e3I93BLlLDq2jaFQkOrpLfdtEx7L5fvYB9S6D7PVJiQIO"
            + "X9LifG+aMtxEjdMjmMvhiwM5C2f8gxIWcDaCv8KKcqKU0pw77Uz553z6h0alckrcUymJvhLq"
            + "ql7ror9w5hcQflr3BllejMwDl9hvOIGZKw2bW7YzTPdvUuR9qBRz+p+1nbmlNT7+ZpZeS2DR"
            + "6z8j2w7wkxm83zXSYKqULNuyTKS/o5CRRHAU0PnuwqFnWhcrWEarMTM+bCRpDVLixtYr5W0j"
            + "FMnhs/Lp3/6RbGApCJ2NNX/KFxhLfIeD7HQJRMDVzwvna3R3O5G3vjF53CEgsBBlmWtbAz06"
            + "GnljTVDymKwxtEI3nsqm6B9tu7xFfdZVHtzRCyutaBG0zMqV6QPqZbnM3vey1p4VfC9FR71p"
            + "6TGp2J5cL3QxLRG7DtaVa6TLKMxK2MbmjRAnyJQEj37DZA/l4Qg09blo37hwQCFBwfBszntc"
            + "eE1z4JcHFelaU/VLp+iHQYV17NdL5+Ic1zaRSiKM6Xa5mcLo0j5JLYao+O5FdKbUtMyMBG9k"
            + "VFCP1Cp0ggf6WQGm/lMp7F9QuAMbtrrb9jkI/lLtpHgcCQbDl2JfXh4NhXmvUI0VkqfgpDDv"
            + "/6+rdpdo3RSpWvqx6KPEdqmO8PQ/000Fg4jzTphdCIfpr50k5p9sQhKDBtUREYZg0F8Ikz1r"
            + "WtNVX7Rs1ps5RkkChGOamGGFVAxEVDiLNMho942z8NcLoawD04+KYrc2BK6pocwoV275+62Y"
            + "2bIo7u+w3T0o+jL0Mtt51GqqdqvPDx8Qqx/inav4dIGHg+zouJuBA1h5HE41sFXDxmBUPHMJ"
            + "7ZStCKtcUX/aIwW4mBcjjNtRWZT9dL/g2bZdXnvo2AYulP/Os+cZlcwskI3HEdptEdVbM5dX"
            + "39xIhnJML5K9w8fmXJqbBBcEBe+GkJL5K6JlyM5w4VbAikF8gIztb9vLvkVbLvsG02coLfwQ"
            + "C0hLX4l1wvW18jS6uZY0I7h5aOlBeHCtDppO6DyZBNE8w078UCmis/tD6s7WJ225QAWlQMWo"
            + "N5GL9MqjMsHk40g7l985i0sa6YDXjdMtWbHBmWogmX/dWw9FYH7rc0kBwVVxpXg9SGQckgRW"
            + "IFLynDxHtm5Lu1aHpBygM/+WrnXL6hDUPsv6xCoPaAU92VhMDWdSOn5uR2u9OXhMkLCO+/10"
            + "mUJ0BJVU2lrL3/0xSSHnX1+/w2w/O5N7cLrw6yRsvNJnsxaUYlE972UXC5fIkcAthjaXb/Im"
            + "SGoZIdRTZShmNqy9n1rn2xvNP/qHQXQ0OBvBPXmlK2z5NjICO6TVUuIFgIVRKyRfDke/PRQv"
            + "pLLtUz3SElf5URu+SxOYx1DBHR93FsLk2tZAhBv/0gRY7kIDedoq8OmhEX/5/8cVOHhYgFok"
            + "mgBbpgTCup429Q+dAeok1NqDMkHSrb2a0cLWC+ngJNeD6sUtqWYTJE+phjHjjd9uKC5pDrU3"
            + "ixP49DAOv2K/9gh8RFS1+aIBbpQOaV9pRBgoRNwypbPIBXR6MTQhI6ny2vwEIqBGZ+60T+lH"
            + "N1nrr10M3oIyqpC7TEvzwnQl/xtxdsQSg3SU++uJXr6z9Iht3HpIoXw5/VYiWxqK+o0eg/TU"
            + "4sn5trU+7wnNxwaGnRuRMkVnEa1KuFbg3gKBVvSsfMD0DVk35dIQaRaCjvZo3paBKMrM+J+o"
            + "UkE1atTWrGbMlpWv3u94q814IfW6xasnd+EcsgMvhOqkTRxaVkxOMPyMCkKS+xx03skuRFXp"
            + "r9w782/XxlrAF4ZnAWCP6ct1Umltmr2S+klLguyEbYJ0sr8clDoozImDAzhUYi78gxRYzQ7B"
            + "vJ+FvcFWrNT6T/U1zJg3TzBHPKCsVLZnF8qZjHybipM023ATYHaPQ3tDDPmSsAwhjgzk6Uoe"
            + "TJBt6mtOId6yz9LorobPMVxn+41Pt/bBHFL1+iudranFOksW4Dn3N0ooIxDZptoVzRH3m25l"
            + "zu48HlFOQcMUbfNDI78e2ITcNew4KSjV7BAv8Bu8K5UzmkiZalgaB7i27NzEJguS9ZLLiT41"
            + "PDd35P/XFBGnvYv8LMhTmKBdMj7mrvz+dx+wfPlc27+TNB5oN0L7/vFsqyVqyp4cmMCCMKAD"
            + "RlXtan7lEkRW48Ef1g6km+qyfYhN0Zn7YZhVJj4j7PL5H19NYKPhSBsnXc1IU+Oq3f57KfGQ"
            + "edeRWgoftgVYDs3wwlIlwELaYBn9m+W3wJ81gybCe4F2rFPvBCan+3GMEHvQiwzLyCSK+3ve"
            + "jTZ4d6JOrpLUD2KxqkDFoDv4ea3LVDFzWyoKMEuhFR+nCk6WE3fS9SJwabmSc05m6sQ5TBGr"
            + "zNRxXhwLSp/rNXFhBO+lUbfBr/McQc0E/VUAoYj9A1+BVrQrfcWU86XJcstFv04XT2tx1rWF"
            + "WEMWsSZCSsdMauhWgF5AjdB/hAYipmdUIZTWLIaMHWFWcG9OVl4ePSv3G7/G+qFO40qK8yD5"
            + "q4mOQRuB5URK0nXa7+q+e6oQ041GXORhNzzgXY0SE7C6QtoHKmB7PeJbi+TMIB+dQWXz+bFR"
            + "FPInxzojasktORgzCpzlf9Sw5yVoq+taQWfZ4VzrZLO1X5dGarq3dxmGgMJJQF4IofrlrIRc"
            + "FLZk464aZCa8BmG/FQMNGjncej4+sJPMqOtGxTHu68e0DvKVWZgRi/RWGMLDUSkPRF9GX1kl"
            + "NTssX+2APW447j8tmju3satw9HOq7PWljgdnYRvHBPCvCh/Q0EXXfMT1A4EFEvx01zek6997"
            + "f9EYYNPR5qa0T7P3L0LTWPiYXEflbo1NjeFkc2+u9n1Z3d504PTlrjmm0OobdWCzmdgJdadK"
            + "H12i01lAJNG+t4OAFcD+sCDUf6w1O+9tjn4GSKxesILG0RIsWO6wn4N8OiEF8etiDvHob/9O"
            + "RF29XyRF6rbJLJ5VDMoXXsqEtiocwGPt7ZZ5/q5WxdqdB6AdFAHrAc9CLid6Y1QewsXKpcrO"
            + "lcC1BJbsia0uAalFR0rJ27nJ2MeJ2PoFxCUutq6lZzxSHAN1Y54nptN2Y8H+fr6n3iRfeI+D"
            + "bkXNGrvTaHiEX9/3e3cH4C/Qn9+DZ7NnDwVLi0/jYxiOilgvI31tDC7W8MPhpNVSrQFcjovy"
            + "WNDhLVkpOqqNIErCyKSKgWUsYq2kjJd2Av0h9wPafq5O1IsG+vFQsFcAAo+qvR1IXnjhicwe"
            + "KPWV+IBx0ZvjjE7YUMf1hpmJP1pJ2rk2gn8POSVKX4vWAmf/MEJwVCnm9NeWjE0oO/+APpJO"
            + "A7tRg3g8nHXW3Bqci1i8KNfbV9Bsi+LdR1BzV8thC3cvhhxe+Udq+9zXvzdSbzHXv0n6iPj0"
            + "OvVPobQFV++5Lj11dbo5DbiQ1QMTTyXfgUzNRekV+roOiM4ZzgLVpiKTezcp17i4qBiPlRXY"
            + "2oSdWv+lrz/z/eNXgtppuF9OFOkTbwEcmXMaiUI/PmcoVpZvI/l3pGcJkY7q55m/QIYi/reS"
            + "CtmBHqYEWRUJyZ8WIKHvr/fHguCH3u/lw1Q6yggKGDtGFtbKtO/QUDZZn8GgUBm6lJq05RYg"
            + "SyO7xxLsCFwIAsh7W9jJ35eKs/SrMkWwhFjvztPDmefCNi0e+nnIA6Hygtc62w7GLHKcHhJ8"
            + "geTh+H3Oe8Ojy6Lck9iu5vLQm8VitMp0HJIbtUW59kHQyPl7hPWik2J2yEcfxQIcmUjWonwR"
            + "LPIwcTa9KmbPdsdcMNEnM9uXpLmVMO+9rPcnHXtleh6TSiklRWcG+d+0M7/+8BU78QjcUA+J"
            + "ypTHZzpZ4IH71VssCe/ys8g7o23Wd1AVPkDi+zo5hScoqzzo0jL47uK4xqkdgVTlSNEGLySB"
            + "k3UfK04sgZomj7kF7Pbv1VWYuqMAqjglwusrxH25vXkkZmaNLg8tRgX7NO3j1k0cC1/Mf5lG"
            + "F9cKj26a/K6zNtUyKJ6YIQ+vVveRdG+8OMeJGS1cbcn0xVKPQS68/5MUd7HTL3SThm0eZs+a"
            + "/GvhUBrUwzu0kMOk1QvnnJGaefiP5Iux+A/Pz/lB+o0ZGpStgS+LEkm0wP2HcgZ6xa9zHhnQ"
            + "UocSvr6wEjHwW4Qo4evfZ0TMtkfQ01LF4gbEDO/9Ha9EP8XjCsB/UZExiFV/C4V9Do5pTSzo"
            + "kP/1nFnhCsjfDqj8wtz1/ZZF4qHnC5qisMT2Z5W/IwZmqIpfc1OiFB4aH/KOEkbLRNPSh3mz"
            + "E0MZ4mrryBgElUzjOf43gYaMPhEkNAfSFAL+vAA6c4Ihp7BOUPXm9RJK+PqmU1XijsJ6xgB3"
            + "i7bJW/f6sItJdgmPfKCFKZBS1cwBH5vtGlhmtKzDqAqGE4ThKNPywtH+DEHedczJBifP6tuO"
            + "vZ4VZJt0XWsOmNgMEMLtKbc82PHRTnaYFi71h3PTWRLMtOjpVBmzuj4vRdrDaZv8fquO0zm9"
            + "/9dYRebuZCUUCygLeF5txkqO6+BftRJ11w0XWMSsSLHRmU4G5FriLqgCCvlAhBsKFLkjNs2+"
            + "NyuNtopH9NGmAbCQTFiFjG7ofkYFGDSi7COqTufyS8u56mq+71t66w1xWqXu63V1H/pYH6VK"
            + "Yf5sv1cz3niIUGDHt7ntfF8WZ44Wo3EgZHoO7CFF+QRlow8HoZ9K+peLXVNzwIWogYvt6XkC"
            + "QwilwzUXj7tzbH0nSPTS5aJ4srqsdPhD1kJVPHEp4eLtsjmyD1l8DqzKS5D1IrOBq42h0Nl5"
            + "YR4x6L9bKCCKzgR2T5JJmgrmWKikecFHb/t3+HLi6IoFM4JmHZxnpJCjc3kHvQvHuqh+72EK"
            + "Adza3NiEZ+h+pDTiO6SR5d5EYbM2kzhkzGgcMwlA3ijPf2cVkfPr69zjppO6VdwU0ewXhx1d"
            + "qWfnVt/DgZMO8xZM7+MDeYz8Oetfta5Ev1o0Xki4ceyk/s51n0GpBhGhi5dTAYYCcIlC/N19"
            + "za6MTXNT4kWZ7W9dFYxisFTnvYoqrIdKUh6Ojxv4SjU5T9i0QGBgi9KJcDAbz8z+FSo4QbHW"
            + "aV/OzVLaufEzG0pjCydHIYNGyXnCeJHb/TOqvpn0KaFnRTKli+rHA48Ma0nIZs1++yCgoHte"
            + "XdwP433ACpnWGh68H0kn9QKj+RjjTx802+2LD2gbvO5vKxeKqLHeNKNhnNv0eR4ArqKIRsom"
            + "WzL3Prd2MtCZAQ9sfjgLVGatbEUShx6AVe6ujDVXqxZJKHMw1q92ZYD53I9osCc1OyVVHXST"
            + "YRPyZva0mvy5kZKQvFp3npAap4GPxwLd+KY+ZJwbd+eVXXUFc1W90mncg+KYMVgpJn+9ukzA"
            + "P6rjXQ41oblBHndofbSP+xJou0LL0ipJQXAihpasVdtMPTvIDAd8kg/rYWeKqUTvDs/qxjVX"
            + "xiU9mXc8XLXM/gQMc5x5SbFlX1ODKISnz3q7pJQgM7IdHOQbzxSwtKVnCF+26JCMMqSAjAru"
            + "M8DxqTAJsk1VaFaiEAmMcrpvqZ3M2RNNVH615/IM7c/Pny9q5EqWiD2SZ85gPNO8hR5ScaGJ"
            + "91FkdKrD4/NotE5YeSLwui1cz+gaRAKXkcyrlwaMan/HoQfdEd/wbxgMZvImGBFNprsQOCPQ"
            + "0ggkMUjKm9zKF26Hn+V4zjj0zEDKfGPcW/lqXaXVKNhw25i3a4dOhO/HEiOMQLJcbecUAEN+"
            + "t3rrHA5hWD28mXZwtivAbkyJMMoqei7WYdGZvB1dRpV1teLsE2dJdnjSrCEE90rhVovgOx4C"
            + "u4VnqCol7Ilaq//tdnn2fimsnY7/WYqnQWLCP5iPANbl6E+an+i8vaefc9rOECfvuNw+E2a3"
            + "dMC0a6SNICRHdIfop+3LKyN8YCJG4KBP4J1BSdHdARKmGmVNyuKcmo7WwBAsBaEvVVQsHOnN"
            + "0SuHsUbwU/KdsZkGW0GutUXqXOfVLbYtFancNr4RvCatHRr8zya8PXiCEpB7A5C8zrElE3Et"
            + "2XPM55Dgg/2PvaX8WmTw6lfEJvxLrHb25HKdsDW3PFBNNeAfKnQYyFt2Mb/D8H7TfjS+bbdy"
            + "HKr2zF0jAIqnljaV4u5ZQu3eBVn0BN9FtZlgZIqF+R5+AaswNwCepcDpDk+4xJ1AEuzy6z9b"
            + "YbzTFdoC8ITimqTGEDKK4NhAp/XFQHXQTJt3xxVFkpoIDd5Rrqt3HzCrAclleKG8OW7MmEwf"
            + "FyX0QmrqfWmK+nqmiFvTzBXVM2nrtWNsl7wPZewHPIhnaY5XkLcoq2DDE2yuZCb1TzrPhMt4"
            + "QMbVE0hqICLp+QEd+VeUzH9Y7H5foLg90OThZ8iFHDsfLVTQ5Uw+pp9zFz++ZAqG05erodU4"
            + "tJTsXBCnipuuJvqkTL2L+BBSbCUIl3j+646Ov6UU9dd+lTbmD9pQ/bLddf/Men1rGppg1y3Z"
            + "vd59sDUMR1uUb3RRh9bsDqzlCKqmAy4futmjdzvL1bFMJm80IrJhG1vGIVU59Ph4rSEc7TgH"
            + "BgvLk3CKmmraxnkm30Jbbfvm87rBd+HjjKZMja3js18FniJsdNiYJpVyd1lFsdMzb0TZAsuv"
            + "mBY39IDDj/5yb+OveVv5sfeksSF1XdifPDnmsFm401QXWl2WchPCAXRYY81h+Y1WQ1cLszzb"
            + "j3bZWOuYzaKvh+Hu+4WFGnKGSL2WI5QOHAsjh89zT7Zonf4ND6w/21nvaBr/bhU7mAMMSKfO"
            + "nZsMSiSgiN209bSg9wLqX4gi9/b9fzrZOgMYYnJmgVdjQm241ajPbnh9sDPoq5ll619/MH8o"
            + "/9ulLmkSl0MFU27iNaMjQzQkllqbRPaOgNpm1+21K2eEof+AWueBEHtE/AC1pRl0+yS1SAvk"
            + "2zGbzRwNcB1Zu7Bic6ajVQDAxikgaIjDJXrrw8xAMX22O4ZrEpf52FS5tzaR3BTqx2g77fUz"
            + "wSOu7hLz328VxCzT1Bw9yg2yCRCaQNvfg6RMWTcsBLn7ayIfEtMRRzUwMQY4N41T2/hZZrxL"
            + "otXiYhSYB2JZAAIhkuwlzDVr7nlVNCGU3u5eZz8DqHmLoE/JTEsFZG5+Z89cWaha5ngwjbyc"
            + "728OGV6rdOBVGlPGrSRezpid88XbbHNy6WNAcd9Mga+sOupekg+dZESc6vgytXSW8hr2UuyB"
            + "hmTT0Wu/wG88i8RgHHrIoO7qY5ISV0YUnUJv9xbRBP+EMLQOr26UIBHYliINLnim4Ra9W51m"
            + "iSb2FWRb5Wk0wTHqg3D6Ex24q2pChqs7fGMdnQVn8qI6oi0GPvOCNa92xo6IQCQ01VkgPAqO"
            + "g+Og81wvqo74471kfQoRJVUA6jDUKq2nuLm0VGDPmziH5PsDQD1vsg6xEhfRMb/UKzFj9VBg"
            + "HKSGqjhNm57kOLPMmmwsi5nhGswmz5g1BaT6pTvXoPPg/tpIX7FdVCtCjkLO2eWAkXYK+s2K"
            + "fdHLTjJ/30wHi5T+B9nBiEC64cI7jaNJsHiphD9Uxdd6urfG9xBKq1A3bbBbYj8bl7i8rYps"
            + "m2Y4WU3N+veZSv8Dr1a3RSIa22/dsZB2FjJ0sc8yJ4bcqXBW8bHkE+vXPu3jnkptj8p7K/FI"
            + "6/fyJC9UMg3rSV4Hsn5KDk/iMw6rTubH+WELrHMspaHhVqqVH2DVNUeRRA3jhAvplpLrylSr"
            + "uwllgdCS5XqYu1Q32OYCiFv4gUIKoag/gUusQwMka/QRSGSapSZFwVGm65u/2zzOmC3F8H7y"
            + "s67YzN10OGtJTIEYtd+ljJNCRiYaKlCwr23X1sDHHAOit4A906fpw4QU38G6FDpvFYL55Dcs"
            + "NcIIoaqB0G0ei1l04etYmqSW5z2TNAFHhiRlHu/QdpZcoRiHnWYuvJxtmCteQdtPDih3wQKE"
            + "sSH6I2lFmf3LtsktATrU6ZA+wKaA/OMGcGHxWAU7rMCfZBrM75feJlzLh2yAcAudLB4qkL89"
            + "j3Xej6+A3k0chAb7jLOaApDyU0DSpRhMRpPRY6EZ24XL2PwAVlFVdbFjx6s2dUJeS704HVzh"
            + "rZYJDT5HPTD0JFNq9r048pz0wzWd9S+7g86aWw855xWoVO++MyB4W2vQN1z5LF2jGlmn1jwx"
            + "n6iCOpd5eevpQlZLyVH4PRsm2cy1DshWhfiCYC7yRhsdi2VETi+/SJvO8iUQbcohuhwkKPyH"
            + "jnEqLdggdQylEdZn6qutJBWBFSamvAr9eiafwmJ98nJv39CCU7oKd44/vYu5GisvB0B1vOGD"
            + "3dQ6C6UtX5Q2uAuGd9Qdw/5t8FTj2NIhuN5xfPFC5FAzeRpAjo8sJ5SIneykDVtGbU7y649l"
            + "CyBk+a8+7Dnjd34fc1JnPYPlPT9QkxFwpcQnztyqJOI7o2/Yqn2tGtkOVDcRm9CFsMgn8vWl"
            + "pXG9wKatakcE1ynynz5JM92Z+DFHsMg9MiGAjK10TRKNu+qxz/01u/R0nLmtK5DmpO9b4M4t"
            + "ArYpDcxwmUWdFpViw468uM8lE6AZ4/ORu8cbKQqEbqvpl5l6tYiZFzFFhtQof9vY4eMFLjL/"
            + "HhWaqpeDu2rfciLXf0tumWlxNrzQvrJ158wWfUqNFtBHeLR1ISKYxgxL6mjn5sDJkY5oO8Ta"
            + "1uN7bWtfLcWTWgRIAkP6scIwZzgx4+Dobm+N2E3cbL38pmcRA1yGudZZu+tGP/b2iILeOmuG"
            + "Lb4b0K+J4HrZpoQk3vcc2AdSv76J1+DuU7KjhPq3xLV6PvVO3lAM2yeIXFiLse0b5b6iGDB9"
            + "vmgvZDe6rjIokf0KmzRKwYLuDuxGPARiZ/56+D09GI5rQvhLdnEn8SFq2wCmGP6I9f+xfHp/"
            + "laQA+idt+oDk6CR1uS9bLdYTx+Jf6JThXYNE6ahCHCNUdKa31a2Bw57KXNuzr3BOOPXB2L5V"
            + "tPD+vA8oG3cOJwJPqVmpI4bRW1G1wN2AdOGM/PbPvKaGCy2qUbUtwcYKJbVIeVwd8kqODg3h"
            + "ynRo5mI6Zg7fAaG1cBrLS3xNMDwliG+nOHywSQUKwomf/Rz24LqEx3t44LoKr/kunL6xbA1x"
            + "zBKZQ5C/qe/QjAF/1IrYH+pQTKef7p98oBoIE2OrVExBI4YXU/+D25y/P7/MjEAjngLwJ4eR"
            + "jSI6Qq0z6ZCVci2TGzhnBe1U49cMhsIFc0PtRrgkn6QztYNnyoNQHhRPeQsyXxT/5A9abGUx"
            + "EpAg/ps378GrQjj3zRTuBxXjdIvCYBgiAmqg8vQACq5ccvi6bT3fDgPpFMg/6K5B/ZPx8Jm4"
            + "fKdMMxYzTMAkxZtzsLbbBDvYUH7GFjpUMJdH1C1UpcmYO0K1tFUiN9V2nQ5CCPB+DAQX+L2u"
            + "4w/d1f+jT+etBcgazhY8Tq3Kow6ACJDHXxvb8uOUnkLToV+3LksWzTrmzBfiv6utFeK37AIf"
            + "1HRKgWybTimnJYaiTQHH7JkAo2SbEprgx+AF1TuUuym1iag0F4DHRRtve5c9+HMTJ9UpXoN6"
            + "krCoQOVvgaA4lQopMdE2d7VSu7ilo3hMWjaNXT7jDY/KBJZD/GdfTnWWRp2hXpPyH+LEbCY+"
            + "gYaR9qmY60tbnFRYqry6+0vjP1+af9IQ/dkeIVcs1F61C7hye17+ccX2CkOv1HU799suGMYe"
            + "eUQKifZXzdi8bRyVw28Zbt+7sDgRfiMyr2zvCl5eXh5w+vYGIlutxMpFAjJOKJB8UolP6Nip"
            + "BsGoVbNUrgtHGa7wz6GgtqFI/mrtr1czx5lhQl2pqiTvo/VlYMhv7ioDrt8IpuOssYcZNTqN"
            + "w0X2doABrdGazKLxBJnlJXitm2ur+CA8TMxHQ7dB+A9wQwvDd/QjaUcXVIfbdLWdjU0ePn/i"
            + "GvY1l8E+9C/18PItaufqld6Lr9BaPAFq1KP6kGafUmwkiXXkbrVLbr6aHbUcGt1q1eq+Cx3l"
            + "Pq0Htxq4H1+oyOXssn4GIIhOZNZMJUpWMBabzHzTZ0jaadNvWSS0M8GURjo441jwdh443X02"
            + "dkfZxEHrF+digw6Fi/3nQreXINz94hQGoYLG1ivBYqonZfuEvWZQjeit54ewHi/bFmU8sS3R"
            + "ZnuInO/j4Aopq4rJBzC+keOFvUd1UV4Rd/A/iiNIWnMszbCYdkBU9JncaiiSyDbtScmzINuz"
            + "7uDwU2OAAiE5BWhGyHLQMoolPy0L/GPhx3LEdfV7sFrdWv09kn7EiPzgLSLrjA619OLnBhUq"
            + "SmmCrEwoB+4YXSzVGKwAvHw0fNyyzHjklZ2M2ESggM4vE6fbreuGkMw38yGmeo0OnNNfpqn4"
            + "bAvfCw+IlVhhgzpMfzCBIWRVCQWB62jmslWjH1tg7WJf09bf5kxf+qX7uIepcsczaV9yM2JM"
            + "7IaI/BoGlr2hnkp/1Am4wP1mnH4dengKJU3aeyOPEyL2U9GVwWPzc4VrbaS+Y/xAhRJD4cdD"
            + "frbQ4Yj/+ywb1HfwLmJ9JKCwmFYVcORFlgUXrfZ3haN5QgcI6Omwb0lu4Vi8YQQA03JnObPp"
            + "/rSmkLFyKDEIQ3jZVHdbQSVgYnesGFBB91yCW+hotu716SXLpX6QurTNG0TkU1juUGsFvKa0"
            + "j9tir9PeOUTfpb4RMSldQuCKGh+JsPySGOQCRMGa1fm6lv0m8JA5e6COG7lujjwY8DRLIFtd"
            + "ehkjq8wF+TOcL+xe4DZ/laTwjPHnQpBBcru4/HQvw0GBIF/VTBlNwIV8A3i0jFoACQqy2+o5"
            + "8MO/O1zXNswQLTRARtTgdtiPRGH17RLAY92RhvcUMA8BTdlZ7nZGg+objO+zV52ogjsQRaHR"
            + "wG/FUQqfAJvnpEQM8iZHjzhSBjz3y79i1xesbU/GUEePz8mNFMUkAsfJBAkiu1vj42hbMDv/"
            + "RzeWOaZRlb44JGKnIaYdpDmwn59k53aKMEvN2Yq2vQYV9qaBq5wxhxUpf118337BsZyvzWQf"
            + "cBRMhOG5IEgO0RR2dijNlWiicQyG8ukoQjoW2KNJ7q5MCgFCeJyq4/lMfOaL1oAn0AfO29E/"
            + "1iQUDFulA65c2Envt3JwHJaTGk/fWNVcE/Z/lwhgKnuWaDL1Hb5UoPUyFf0wyEHQSUtCCIvV"
            + "f51fhPVkHSFjUguxJ2J2Ch7alNa2s3j+7EtUWlEWgT7UMfcdPfGqw8vb415KDkaJ11nwaubz"
            + "r/HgF6/choK2yckgWSXHGTujXjpdcQmx++zw4uSkjADaytmYmxzQwoTaU56kDojc7r6kDOpk"
            + "4/JvKYC1Ogez0NEMeMtgxHprFducQu0qfoKa9E845r5Zj8tEWx+i6cEsuW2/p8WNrdmP6jaj"
            + "rcnsR2xd5azzR94oAdM1x5qoShwdzfiswaydjcdEbP+qPt3rksrEHG4OuE0mhvmDSnkdqFmg"
            + "YgfFBHXPcL43CdrXdK+tc8eXVXazfbFQIecSqmOOG3F6tm2k43aO9LcOeQiV6ai/yoPW24Nc"
            + "fzCpT66uPulbx0Ij5yXg7iyuv8qWJ1AEin7nq2YCxrKA9y1gIUBnkaDg8Z8vU5drgYbLsozT"
            + "BMcEui5Ektv32riojvUXG2Y4Z7oj0yfqAWWu+PbEoa3kBrRI+3O23JYzl7Sa+E3vyCQ156eS"
            + "SGnShYoE/csIS8Z3zh5WIHGRpTGXRZo/wqxaDxO+2rVBQcTaZ6s73aCFgPYxf/r9L+8bQDZD"
            + "ArAK352wFJ455zcMWOzIlaeYAdGwYurHeGjzAqWNUlZDvr7VC6s6qmhzfimZ6Lpracgm4GTR"
            + "rnDUGijYkYYP3slBHA8w9FwWKurKnSdOf9oXI9hSoVoIto+tdapkfwVygBb28ZWibN7/mAHi"
            + "ctNpZC7h51zq7Oqw2K82dWs5sI72A79p6wUsa3Ww1A8VPFfGPbPbaeDr13DINt81+lhbQGKs"
            + "DJsXziWVAzJQ5qs19xZDiKTmsLm/N1oXnMgs0FJIKevVViFTd/rwifF2kwoJX6PrzNvbXdqH"
            + "4b4nPmifm706q6eNR8bEBUsRbubAbca4G9n/hRxEm4suKH7iUAUXgbrRAeC6FZ1V9lC/2G4y"
            + "+NOYbOYLS2reMxBoJdFWuOFivBz43Y1ZIc984r9tKclM1OSJsampkF+MjyoHBdgfos2fqvW7"
            + "c33VpmambOI0r5PpXPD61kYIPMh/Y+dG5NYcVnSxZ15vWOM7B53KuDO8tCKia7ROFnnX6PlP"
            + "TGbR+/+ZlmDXdB0oGuMduE5Z+BnlQwUY/0NuQjhHlYUHFNZZYc5fuCju+x+oQI7wGV1r6JWu"
            + "fQ08rdN2muuqL6nyrsLZ7x0SRgLfRJBEx0nyQI7QDq7DvAgvEeRlZjhT92dmoZiWoDKb8F2X"
            + "2PrECuamsARzJxKVFrjBrywLakO2ts26WeRD9Dc3VTxKi3nVQm+YDzVLr4tPAmBDkPqTZMcY"
            + "PoMHTGGjsHMlbNrhRjEB08Apkd3m3CqUrDMgHVTrBpkgi/c7wjC3P8tnXt0pQYExs6ZqFKl8"
            + "UCYdSCXbzfE/fU4TiOp758tP8YKtLgf7k/hnkdVLeKaOf4CAPVV1x68iJYJ0xVm00fwq1Rzz"
            + "6kLB54pWJObFCR8lHj9Aa1xEXDZyVv0ngvVP8Zg9/z2yf0BqLqunm+oW7Fn10aGXR9dNEiZw"
            + "/hKdB0VTdPwOHIog96xY1QFKGJpvXNhXCnPiUx3N4BIsgLGEcsdWqawAbE7WsnibysB6zSqd"
            + "bQi7NEOE1lCx96HXwdQUPAUaubEvi32grR+g3ukSlrMnDRfhcZs+lHVAPNNL94i0vvssBZAw"
            + "DNUsu2BovKvBuangbRZGA3hSr7UbDDzhc6JaF6zHCBqNw/Aw3hSOVjejUJQylVkDgvtiNR8Q"
            + "1UdAZGJI3fZ8APyWKtz7ZSrnaKDNhc8rSuSZMud6n63RIzyzYARQZXFuhePpKlyFPWaKUqq9"
            + "aLFLpx7HKXdczTxC1udLneD6IcomQcD43t+VeSQaDZ6TLXIr5sj7NVzNZ6sfuACTDb8mjygN"
            + "TcQ/FkoiAhODErv11Q6ZtwfIIKn9qofotus0mrSyOFq9I4jDszGDr91UWe6l3okYDrpHavkG"
            + "SrhBoNnBnAp/RfcsieI17OiuMQLXWMiDN0oB/1ivfktGR9cWvubZvf6vwB6LmpRDEYVtHJFq"
            + "dhQ2893szKmNpql4d7t3ucO4+Y/Tg5efBfmlaGFakC1qudytQI0RHIIQQXlz2B+9OOkGnyAm"
            + "QiAVtuZZbvHn2JmIcNWPKhxzybtbNmxGIfsq+GLgR2W2Y24vO9ktglazZeBeuyia2Ir8qPC4"
            + "699jmnbO/scx+6v7Yph2BhocVWRUSfmC+V43odg2km3hRO+MoRAvUr8jM1CIPtTztLZ+cU0w"
            + "T9kG0/BUI2CXa1ek+lMuJ9Ay/RXwjzEq7+uksk9VGohv9roASxJmJrBsQM1iedzXKAySMVmp"
            + "NP7isICQfWPq3l5WEPe2oR1Y4kh/w3SwZLcZAL7nEssfW/MPBAARDbdbQvq+f61O7hyhgrxq"
            + "x4B6wOA/tWMvOIP3oSCV5P16ffU2D0S3WYoUonNjBIFr5MM5wcHjyzyPbBq4R6XAR6NmjN1K"
            + "3N04O20p8/67aiTNU6097DFlaGLNKLfCYI6KFJGpXAwHrQVmm38by4RMTRINWuBFCYR4S6DI"
            + "yy6p02zI1V1RfEmP0YlKSTdakkEtLnEla68+bOPdYLGDiaWu6NcGhYSSECMIE9MvQqhVx2h+"
            + "tZ6CGjr93AxmkBeFbw6YomGNB4EeIazQ0aleOc11KsL/TrvYkGRF0KcVWTO3FK+sVisHvEv6"
            + "fH4aJ2k++6lrODrXRhO2BUUAJWVbMWnwSNlkz+lV/NgYR15KKOO32saw8twauzC2Pao/4cAE"
            + "aSClgdPGncuvS7mmcFe6AlMtmaD566kMUXS8ezJrJ9OCz6gIG+2OGuEdtEUrNeufgI2ooZyY"
            + "um5hMhc5hPjJ87/OfEs54nhDp9ZJG5qFFwgKNiCXCBswa9uD7OBtps6VrXYsUMYJcw4IOd8D"
            + "Gs+AxptPjbbbfwrpQG7lRO+/mWYaktMCtD9VNiM2w7y2HM0XFg4ICZPzzKr+bIbEQR5mqdTF"
            + "HhFknUoVx47/V+PC/XBYyNk6cz7EoTTDOel9j/gT7le1QkuDfynf7RUGm8XXoMC3u/z5HnbA"
            + "f4Mke95lWOndWPafkuBdB3dBUhKyLYNwHuQsEDeAGcXQhYkkWrlFZFqIMCk2+OVqSSD//cXf"
            + "rBl3jy7Mj+xeiRllZYRRqNcM5vgWeuMVxbugZu1lOh9LkXyr9iuKbDp7Vuef1fmWepIksdaS"
            + "KC90qIdzvrMyD7PcHXpthrGGOjYQXDKV+Iw2GCLnQStjF3AKxgSMfpoWiP6FTOQ7KYpnz9rs"
            + "ONUoSSEEBaiRVIdQPQO1ajLtU/1UAyRKotVyQ8aPLZAOPc9GKUXS8rrr+czh5a0Gke+pBVo8"
            + "QX6bBSsTlOvej0mLeResXLFLuruYK9Vs+lXU2ovdG+wSIL0xPpBLWCR9VTV8YcpqiB/aGda+"
            + "OrYq0raXzjKrHeZIv090zHlFWijFan0/j8xrG4E1lSPRfIyHWc5FzoirGzXEPepYHvRUA3j6"
            + "G44EaG+G+htURUMhcR5gb5qkRZ+n2npv4WiZM9Yf9m3xhkB2SVT/4mm9PlnV48llPilTkLme"
            + "p2WjYXvDLTve04kskT9Ceb6vzC6bHuTe1MSqiI3Eq53NwFZbt32EFl8sw9ErGoBdQSgR1/AG"
            + "H+1AoFUvZ4Ki/jbd9Xo3yXz1PBUlmuQDj/LwZCnoguN560G5vaWstaRHQBYAWQvaLRBb5u08"
            + "ingU51ekx/RiO+6L66/FYQdgl/z446CSTC4XJcFQH2RNca/NR+EU2cwU/pDCDAHtE+BksZ/D"
            + "7Vzxi8wGajSfKC2vQgTSsO4ioyrWPlQiXwOd0IcDPzxHeSw0r2rc2iPg39OnivopoCbw0Gh/"
            + "9JsIbtve47pZSa0ZvYDI+c4wko7v6addZxCUaqY793PRKWV3fgX6NKIc+z9d249PAoFr3MVp"
            + "ZV6CtfQET0aHJTOqlxTTwGbQA4CIeHvnHNkWnyYvj3SSF6ZzTW1EtDcxCIurdSuPZnPIW763"
            + "jyq5Qa/1tQ2/A0moBFZq3D3Bz2qze2bk57lAwGkr/+E538ehPNkmsrkb46xvK4xDWGssr0lS"
            + "VOLIHgoJtOQ2335+XdLUOnScUeKk++dWcYvxMRRKwfgDd5N+F+qiCLg6HWYOjVZiz5i5ueKh"
            + "VM8bYpu+7mBdkqOQ+8Qs+HnHDgJJc7awUkDMv5hrf9adG26Jvzu/1eJ9JQPdyBkmLfegmTwj"
            + "Uxyxn7IouMepFSQOXgXoSG4Pgo22gtLDY5XnchtwkFOqZX6ofX+N2G38hUFPInpe3lu+8fk4"
            + "8r5JFQLPTKEWujQ3d2g/13yeVujoRB9FULSOvqPAtUHwLGAG3kd4nAmAyMQ0jad2aM+UtUkR"
            + "ZlsXxwek8ZdQp2+f5bvK3sV6syBlhZwCwvvLkymDmQkqCK+C8qR68aIRbNCUbpBEjeCOd2+q"
            + "Q2aFdogn5tK+3RMi3hIEUEWwRwiDHBzZWVKPm2Qyp0kcSYDXH9IK3h15ZkD7gmiFrPrFOMMF"
            + "pqw7IpsGSh2+cBbHlE9g59QGIZ/jqkfm8v0C0JedpuoYNxXgU/wVwGYsWQNFusXDJ/RZ8E8R"
            + "C7PMEDnNkilYmvfs3Y8u6NCxQthwtKIyCHizjjPk59SJLhhoeC7upTFUr/71a3a8KH5M9Wq4"
            + "AM+N8q0sBW5RR3GV+pFH33vOBy+WUQ8ch3thCh39EvSUkDSP9VZrrigz069eUbBaop6eFUni"
            + "scnSENXVQq0pUn0JheB3mMovsyLT2aTLV+rStWuoh3GzJ3w9Wa5SCx7aIPvPCXuCaPS9cTq5"
            + "NPCfrBKeiwGHZ7/lyEEJvY4rnlcAK3MquC5OGfmvCAWdlfKBeb/fri+ddB9KEPqEQ2vZTcFC"
            + "zruArtd55H/yV9tfPp4YooEh1Rw+j1tGqqCqNHpp7bhlI72gko1b5eTwQabsNtFwDuf0QZMM"
            + "A0sySM+0ShxyyxZ8aJd8gqLMIWFRiFOUAULxDCnnp0cXRlKMFHT+plWA22vtxgAZPVw+rJB8"
            + "bsVzatcjZ2YxFeqo/OjmfUisCwrP1QBSfuYFn/2hCKP4e9ELO0tQ/eaEqVmYa6Ms/RCqyZf5"
            + "n5ZzQyBYFR4j+Jde0Qf77WFj6/r61XZm6xblbLszt/4jH3fHlGai5vrpKH/o53zcxMMiC0O/"
            + "vPZWIhe1J30YdgivqPH74VgYzSVxarmm9rGlPCC6fyau5cddgVVMcSrrtc0T2VweTLM6IKEw"
            + "/5WAKfawt/G1bFF2pQiSaIVzVz7hi0eLqJbhjduYUyq/b/QRm7YtmOsm8DfHpdfx24JTZJrL"
            + "oaiU+ja+Wno8En8ye3Fp2NJeJ3JaYA9g0d4GRoCwNgJ5lE72MkV40MKk8HNF5MFZ68UzZDEp"
            + "bpc4i8FwM1ZacyMxfHaCaZBMNO7xFL9IxzmlnFJcEb7yTMkNzV5hoq6P97BLYlFHPcSNa8Bx"
            + "tWR/mXUW/oDwBAg8hG2K8Z/IULRl9tGmCI7d8PrBwK3Hm4qz4RQrGR/Xpi0YQSzYIZFzzoVM"
            + "h1EtVUP7Ixs0HAMf7ah8dfZtpDpmRtL6SeDMdmgQbJ2OkIQfBQpIiW0xU2dE67EjrVeoW1u0"
            + "O+zUEWgMyE9JZHmtEQReeKdNGHnE7BzYV/LxdJ8WL3Lem8gs0U3BL919NMk8WgNrypZoMKdk"
            + "E1GmX/G2bkDXIg9sjEAcfDfj8b4zQYd2JQ3R3YIhgoVd1/NyFRva86GSAYjxqkCuC6AoO2RI"
            + "pyBPSBlVv4w+F0fkAxb56eOLK+Db3qtFCeeZczjdZr0KHG7K1IOAY6tSALWz50NpRx85/ciw"
            + "RXaVkjAQaeV8RqFxdoSt0E4GbcS9fT56rEKzQ24OqbxOuvKIvx9rEpefztWqJKeEuZYulSIN"
            + "TQ1PO+0N89vc4QH5cL7AtcQRGpjQYhsNK58iqXudzIM4AvI4A6/Sc9kl4ZVdIwi9orjno6ab"
            + "v2mTUuH3aMAppiliQrVTqaYFV2ThrQo2X+XP0F9vWpRrHHODrpW1LapOOBSLCeI8YbRMHSdg"
            + "dWbkgJKSYZCNV8rOpMK5PMESznNlF3ZvdYDby8d0JandYlyJYj8DMnaqZguH0qXmr0nlMkCd"
            + "7Uc4JXKI72+hQKtbAsetT2z6M/SAdljQZLVkSs6jc0+E2SVJ24vgNVP55vyTVVil7RFQPRPB"
            + "nRI6JYqiTo7V09NR7Yv2JX/Ipq2Oyk667MPcujTSiRBItosy+zbpHhTjcFu13rbdMUF88mVK"
            + "Hy9k9VlJ64lk5PURTFTTdVejh5QGxkiheAqyK/92BnumYwckfhWzS1zZO2xxSnzWVzPosMoF"
            + "HPA9Qgcwce980ilPlTmYCJ9960qLg2cQnkj4A5pKgCWMEYaagGm63vkXtAizgf/5dy8CUx6y"
            + "ATVwuBiHIWZOQOA5Irrl8M7z2VGEQXfQj2whEVxKJoFJjWISlnGuIcIKGli+gSG6lTMMrzot"
            + "gXnunROHwAbSfXWj6rQpnT5HiqGZaKYqvutBQY+wyVXkrmNFlIFeIYUarJNCmwZP8w/AFpS1"
            + "2mLz8qxu2purug4KBQAmnUg7PTvbinKFP2g9P1+MYrA0I3g1t0MQCE6FCbpbUi9IZIfdBX/v"
            + "xdR4eKwBZq62eAZzpt8DUVjyMTNa1B6oKGI92DVmhpSvbAzxG6XYEZetqxTNS9sOWFAig30f"
            + "Kz7ZRMzcZXcM0hQybSVdViWQgSUnXctz13ztshNn6G0jGAYBRPkMiYZE/l/A8A6bQIUWmDi3"
            + "LXLbN2o0hRiEeYYn8AnwNZJfFWB07kOPCCR1auXw19gkWloI1H3/rrxB0Nmt9FibgcQfORah"
            + "us2vgIAb3B2X4e15d9CdeKTy1ntQnDPJmt6ueGcUFllRGycyNzHw69/jDKzVTTky+/QOFaSu"
            + "T/33//Ww5LdikgsbkS4r3XvqsrbdQFJ/i2FkeyO4AYQlMD2/nzy+3Y8RiVTBQzIdEo5P1/GA"
            + "Da3cB58aKTupAPppjrzwu8aZnhCtZeNBP6agKJzpgENefj4t1/fTcE2l5SWHalKncBkiPCwv"
            + "bLKXCi76qH2iwYltj46pm2ANuOSuc1rX8tBFSYv0SjlE0TMaeGDp8HFluWqWOqtRFNFmE1Uj"
            + "F+1SNaADdY3YC97Rw+lTPkaintLXJ5ZoWqwiUgxcNRtrSzf7/6Q1Un4iTDFD7iZ64YdRkrZj"
            + "U/HW4ZYerwCQhc4FZyaWVLukAMeBx8ithTyrRX4yzNXFuNDUIU8ACUYlEiMcU1eKYUspfpKB"
            + "SViL7ZtxZm7hD948NMYCsGmboH5Rp5O3eqsglqMhlK2KRop4PRtBNT7CLV2KO94TiwMjXWxG"
            + "K/xlv7JDCHWIE7FqBafMsu21Y1WqdIMJpx9UJrub67rqknaRSFhtT/zHWQ9Dt/52RLjpOVv4"
            + "5b2M0L2clHK2TjcZ4TLkguQnpnDau66dzvPUyDaYpsRR7WpvbAWj5liW5goikVa2BcMsd5iS"
            + "huKdL6ZhEvXTvLW1n2SjvrwOlsfCUls2usyQjuIVMr9HuR90+8IDy+mBscj3BSBqoM+vFfyV"
            + "kvS22tqLxtrhVzPQfUa4d0k+X3Pfg+Sk6IZLn8kIgPDVlmBg/rgInZhKcV9axZKa12nUErbm"
            + "+IHzLnnkfLo5MYTfPyqSeoANMQES7cJBLLCBfkXLyzTPb5zdhHQonnd3gfA5zxv3hl+yr22t"
            + "saXrLdrUlDvkFsK800Zjr8+u4c5uCXhPsbyqmW8KYzsMgxEf5wzW2VQQSM6DPR9NVLbzv8KO"
            + "XjP6RUjkAEi78VPmlKkbjbc4RAkEvyGMdmKH5wUtZPurBU1dyR/ousNXaNBLcifynu5RpHnf"
            + "BorY1KzppN3QyVPpwZGqU8P8VORU6UPtSORxtSSZE0oW16JgR6Mz9empxYmxNEkyVyNPyu7S"
            + "qC2QUYrzgCg2kftA3IxVNeeUDaaetnJLuByo/R52XogByh7T+6kkmfL7nJXGXLgcymhi16mn"
            + "gmCQt0kYAV/gl1DdSbXAsKKz02tc0k/KeT5h4x49t+/shkh24hZhicWa8WguAEbdysd16urI"
            + "LzrVxe2Nic0fOz48TVWErSvd5y5RCZDb5qAzBZBQKwQL/UsKIh84FcaoStcbuzUgJRxJaLyS"
            + "bgWJgBwyHEXjSDwxzetMVrEwZ363qlVS0fK5rsU6mR3yDaeAyzdnjxc8hc7AjJHnn2FhRIY5"
            + "qrqZig022WGG7Lj/xa98DFTJMveIoE1zIMNWTj+/xOjFwgeCXoqq3d7tll38rWkYqGIa67oE"
            + "nV+EWK9cJ3neVcGeByGMz91mpJPUFWuOG7NUhg00r6Dpzrq74lpRtfKesSJTOd1Rs0TCPh/S"
            + "27cv93Be7BMDh8gQDCReNOnK4sh9ALlRkm+Etdf7bj/aqePiT5YTCdGTkm2aqXq7nHm4wPvX"
            + "Vias2fdJFzo1tQFQwL7cRFZf7KkxP2bVVxz4yKL20a8JVdNfiIVZySPu4Z/mznJem3el4Q54"
            + "lIgs17LvxHGXj3gHDhGTxznvHUbLSquuF4tCouUEPfKlXwxYl4eY1GAKldxCj1k3ap9jCAFx"
            + "ZLtk7YaT5Z9UlXoBjeeOxMeiGm6whrjSDhpj15NkPPIMKtgtOFnp2aK3E5ySIvv2qhza4tnu"
            + "pONmuNF2spS3sBuJ4ZW5orpvyuO3+0jXLSaRP1hAKF6rnhF27Qd9edmQvMTd+O2hKAemEdB0"
            + "PC9uL1k+cJ7aWfLPpEPrUvR0/G5WLAQr/0ABsLR1EAYKupp+7HHwmdhDotrlUXkuIzZM0Q+5"
            + "G9MyPPoeNyfo1KxT+ni+o4GLyKCg1j7rHledMf3Q4f3nPGkWFU17Fgx3yRbAPG8sAvILtRy2"
            + "j3cLBuSKq8JufbA7V5dIYUR+QZ5BVLSc2iT0FBT/630JZsr5aGNC8oPZ8+8QQ3kCGcmU2kAB"
            + "rv2zexBRDf9EozrJme+JzJp1k91/31TARRmktQGg7S3NgeHgvJZgVmoBgcQ+m+CKU2EOT/KW"
            + "noaCbiewcIlZNGu2/4Wu/s1MRRIS63wR+iyhFjXIel63D2cPX2XwNxgxRUU4v6rOsweA9XE/"
            + "MimgKibpQdNccF8sO9kVRme275+pDJXU0pA6O8XtdjrhyCo8TF9njoiPeX3EgZOoTwZtKfb7"
            + "jxm4mRV8FZJNxVFYNd/WBiemC7+MPMk4n6eAIofysTr1TFXFfM2XSSMPQrseJL6J67Pg0Ym2"
            + "BAjCSheAL6HRxnYuXlE9Lsa2KrOv9aaLjDvh9tbNSl5Xbxqr14O+vbH30tdLeyNKDWCplh/u"
            + "Rx8SKMu3Abel3Xoua8uUv5J60b0t5LGQHLkuCayVbWhAUedL9eE58vl1vj69RhCLWgq7RPWo"
            + "Vsxv3pN9OPdHuXYLdeRKcuykIbNZ+VwqsHoYv0yWBWfOXURW8mk26p0FWdLhLnOnaDd7stph"
            + "cpW4ffVb2O3sQBGWipqZ+UmwQxFTrgTgahjZMUp7qiYPqxZ9uG4FwZIzOD2yy4nvf+xXML73"
            + "icCdzPILXmFHrcPoK0knk1Vzlbn4t2CUC42OUbWN1rVEg1LnSmEl3DIHEq2R0jL3WJq4YYpF"
            + "NroBqWSit6vsbYlOnqVTMEObcyhHberEeTu4dNOAAiev1WYZA+CPVqzLU0/82nFttm+Lb0vT"
            + "/xM7xwiBboaGW3E4AAv198Cyer3sKb9OFch8s2k+1+2SsEHNDiQLuEFOU9GUE62TR0VAkwdV"
            + "ThxkuLU5SoSpu9T5qTyIxO96/3wmxWVaeOo4gj7vXRsi5llkAinMzJ187n/HbY0EPPF7EHCY"
            + "K3ypx/EgXJkRKUsdx0A15B24t+zY39vDFSoVdSM525UAf5hqyiPH743lFSN58AAA4ACoAINd"
            + "AACBMweuD9fwIv64fEjkOv9PcbI5+xLsSw/ZAdoqEQjV/IUQDdismX7AlWXGQDmxf0Kd6BZQ"
            + "pTdGZyAhRWjP8vSKOVj75eArcf18+T2Mh25E6EypmIpB9j3NPQY/UTLDbUZDKfEhowR4bm8u"
            + "LOYqFVo6A246gjTOfUQP1X0u0QvAAAAAABcGwJBDAQmAiwAHCwEAASEhARgMgKkAAA==";
}
