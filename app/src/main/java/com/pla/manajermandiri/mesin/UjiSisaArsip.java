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
 * javac -d /tmp/kelas *.java   (di folder mesin ini)
 * java -Dfile.encoding=UTF-8 -cp /tmp/kelas \
 *   com.pla.manajermandiri.mesin.UjiSisaArsip [folder]
 * Uji terpecah per kelompok di UjiArsip*.java dengan
 * fixture masing-masing (FixtureArsip*.java untuk fixture
 * besar); berkas ini penghitung, pembantu bersama, dan
 * urutan menjalankan uji yang sama seperti semula.
 */
public class UjiSisaArsip {
    private static int lulus;
    private static int gagal;

    protected UjiSisaArsip() {}

    public static void main(String[] args) throws Exception {
        File kerja = Files.createTempDirectory("uji-sisa-arsip").toFile();
        UjiArsipRar.ujiRar4(kerja);
        UjiArsipRar.ujiRar5(kerja);
        UjiArsip7z.uji7zSalin(kerja);
        UjiArsip7z.uji7zFixture(kerja, "7z LZMA2 (fixture py7zr)",
                UjiArsip7z.FIXTURE_LZMA2);
        UjiArsip7z.uji7zFixture(kerja, "7z LZMA (fixture py7zr)",
                UjiArsip7z.FIXTURE_LZMA1);
        UjiArsip7z.uji7zBcjFixture(kerja);
        UjiArsip7z.ujiBcjAliran();
        UjiArsipRar.ujiVarianRar(kerja);
        UjiArsip7zVarian.ujiVarian7z(kerja);
        UjiArsipEnkripsi.ujiRarEnkripsi(kerja);
        UjiArsipItaniumPpm.ujiPpmTerbukti(kerja);
        UjiArsipItaniumPpm.ujiRar4ItaniumPpm(kerja);
        UjiArsipRar.ujiJalurBerbahaya(kerja);
        UjiArsipVolume.ujiVolumeRar(kerja);
        UjiArsipVolumeEnkripsi.ujiVolumeEnkripsiRar(kerja);
        UjiArsipTambahan.ujiTambahan(kerja);
        UjiArsipSisa27.ujiSisa27(kerja);
        UjiArsipSisa28.ujiSisa28(kerja);
        UjiArsipSisa29.ujiSisa29(kerja);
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

    static byte[] dariBase64(String base64) {
        return Base64.getDecoder().decode(base64.replaceAll("\\s", ""));
    }

    static void periksaCrc(File folder, String jalur, long ukuran,
            long crc, String label) throws IOException {
        File f = new File(folder, jalur);
        boolean sama = f.isFile() && f.length() == ukuran
                && crc32(Files.readAllBytes(f.toPath())) == crc;
        periksa(sama, label + " isi " + jalur + " " + ukuran
                + " byte CRC32 " + Long.toHexString(crc));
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
}
