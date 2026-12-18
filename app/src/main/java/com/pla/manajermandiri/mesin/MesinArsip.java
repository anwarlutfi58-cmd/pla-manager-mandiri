package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipEntry;

/**
 * Ekstrak arsip buatan sendiri (nol pustaka orang): ZIP, TAR,
 * TAR.GZ/TGZ, GZ tunggal, dan berkas frame mandiri
 * .zst/.zstd/.lz4/.lz5/.liz di luar arsip (hasilnya berkas
 * tanpa ekstensi frame itu; kamus eksternal pilihan per
 * format diteruskan ke dekoder frame-nya, dan frame yang
 * merujuk kamus tanpa kamus pilihan melempar
 * MesinArsipRar7z.PerluKamusException) — menu "Ekstrak
 * Arsip" pla-Manager
 * lama untuk berkas .rar/.7z/.tar/.gz. TAR dibaca sendiri blok
 * 512 byte (ustar + awalan + nama panjang GNU 'L' + pax path).
 * Ekstrak menggabung ke folder tujuan dan menimpa berkas yang sudah
 * ada (persis lama, tanpa nama unik), tetapi jalur keluar folder
 * tujuan (../, zip-slip) ditolak demi keamanan. Nol berkas
 * terekstrak adalah galat, supaya pemanggil tidak membunyikan nada
 * sukses. RAR/7z asli (dikenali dari tanda tangannya) diteruskan
 * ke MesinArsipRar7z (termasuk terkompresi, multi-volume, dan
 * 7z AES berkunci sandi); berkas .rar/.7z yang ternyata ZIP
 * salah nama tetap
 * diekstrak sebagai ZIP.
 */
public final class MesinArsip {
    private MesinArsip() {}

    /** Ekstrak arsip ke folder tujuan. Mengembalikan jumlah berkas. */
    public static int ekstrak(File arsip, File tujuan) throws IOException {
        return ekstrak(arsip, tujuan, null);
    }

    /**
     * Ekstrak dengan kata sandi untuk 7z AES-256 (null = belum ada
     * sandi; lihat MesinArsipRar7z.PerluSandiException dan
     * SandiSalahException).
     */
    public static int ekstrak(File arsip, File tujuan, char[] sandi)
            throws IOException {
        return ekstrak(arsip, tujuan, sandi, null);
    }

    /**
     * Ekstrak dengan kata sandi dan berkas volume pilihan pengguna
     * untuk RAR multi-volume (lihat
     * MesinArsipRar7z.PerluVolumeBerikutnya).
     */
    public static int ekstrak(File arsip, File tujuan, char[] sandi,
            Map<String, File> volumePilihan) throws IOException {
        return ekstrak(arsip, tujuan, sandi, volumePilihan, null);
    }

    /**
     * Ekstrak dengan sandi, volume pilihan, dan kamus eksternal
     * pilihan pengguna per format (lihat
     * MesinArsipRar7z.PerluKamusException).
     */
    public static int ekstrak(File arsip, File tujuan, char[] sandi,
            Map<String, File> volumePilihan,
            Map<String, byte[]> kamusPilihan) throws IOException {
        String nama = arsip.getName().toLowerCase(java.util.Locale.US);
        tujuan.mkdirs();
        if (nama.endsWith(".tar.gz") || nama.endsWith(".tgz")) {
            try (InputStream in = new GZIPInputStream(new FileInputStream(arsip))) {
                int n = ekstrakTar(in, tujuan);
                if (n == 0)
                    throw new IOException("Arsip TAR tidak berisi berkas.");
                return n;
            }
        }
        if (nama.endsWith(".tar")) {
            try (InputStream in = new FileInputStream(arsip)) {
                int n = ekstrakTar(in, tujuan);
                if (n == 0)
                    throw new IOException("Arsip TAR tidak berisi berkas.");
                return n;
            }
        }
        if (nama.endsWith(".gz")) {
            String dasar = arsip.getName().substring(0, arsip.getName().length() - 3);
            if (dasar.isEmpty()) dasar = "hasil-ekstrak";
            File keluar = berkasAman(tujuan, dasar);
            try (InputStream in = new GZIPInputStream(new FileInputStream(arsip));
                 OutputStream out = new FileOutputStream(keluar)) {
                salin(in, out, -1);
            }
            return 1;
        }
        String formatFrame = formatFrame(nama);
        if (formatFrame != null)
            return ekstrakFrame(arsip, tujuan, formatFrame,
                    kamusPilihan);
        // RAR/7z asli: mesin RAR/7z mandiri (terkompresi + AES sandi).
        String jenisAsli = jenisRar7z(arsip);
        if (jenisAsli != null)
            return MesinArsipRar7z.ekstrak(arsip, tujuan, sandi,
                    volumePilihan, kamusPilihan);
        // ZIP, dan percobaan terakhir untuk .rar/.7z salah nama.
        int n = 0;
        try (ZipInputStream z = new ZipInputStream(new FileInputStream(arsip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory()) {
                    berkasAman(tujuan, e.getName()).mkdirs();
                    continue;
                }
                if (e.getName().isEmpty()) continue;
                File keluar = berkasAman(tujuan, e.getName());
                if (keluar.getCanonicalPath().equals(tujuan.getCanonicalPath()))
                    continue;
                keluar.getParentFile().mkdirs();
                try (OutputStream out = new FileOutputStream(keluar)) {
                    salin(z, out, -1);
                }
                n++;
            }
        }
        if (n == 0)
            throw new IOException("Arsip ini bukan ZIP/TAR/GZ/RAR/7z/"
                    + "Zstandard/LZ4/LZ5/Lizard yang bisa "
                    + "diekstrak mesin mandiri.");
        return n;
    }

    /** Format frame mandiri dari ekstensi berkas, atau null. */
    static String formatFrame(String namaKecil) {
        if (namaKecil.endsWith(".zst")
                || namaKecil.endsWith(".zstd")) return "Zstandard";
        if (namaKecil.endsWith(".lz4")) return "LZ4";
        if (namaKecil.endsWith(".lz5")) return "LZ5";
        if (namaKecil.endsWith(".liz")) return "Lizard";
        return null;
    }

    /**
     * Ekstrak berkas frame mandiri menjadi satu berkas hasil
     * bernama sama tanpa ekstensi frame (mis. data.txt.zst
     * menjadi data.txt; nama yang hanya ekstensi menjadi
     * "hasil-ekstrak"). Kamus eksternal pilihan format itu
     * diteruskan; tanpa kamus, frame yang merujuk kamus
     * melempar PerluKamusException dari dekodernya.
     */
    private static int ekstrakFrame(File arsip, File tujuan,
            String format, Map<String, byte[]> kamusPilihan)
            throws IOException {
        String nama = arsip.getName();
        int titik = nama.lastIndexOf('.');
        String dasar = titik > 0 ? nama.substring(0, titik) : "";
        if (dasar.isEmpty()) dasar = "hasil-ekstrak";
        File keluar = berkasAman(tujuan, dasar);
        byte[] kamus = kamusPilihan == null ? null
                : kamusPilihan.get(format);
        long ukuran = arsip.length();
        try (InputStream in = new java.io.BufferedInputStream(
                new FileInputStream(arsip), 65536);
             OutputStream out = new java.io.BufferedOutputStream(
                     new FileOutputStream(keluar), 65536)) {
            switch (format) {
                case "Zstandard":
                    MesinZstd.dekode(in, ukuran, -1, out, kamus);
                    break;
                case "LZ4":
                    MesinLz4.dekode(in, ukuran, -1, out, kamus);
                    break;
                case "LZ5":
                    MesinLz5.dekode(in, ukuran, -1, out, kamus);
                    break;
                default:
                    MesinLizard.dekode(in, ukuran, -1, out, kamus);
                    break;
            }
        } catch (IOException e) {
            // Hasil separuh jalan tidak ditinggalkan, supaya
            // ekstrak ulangan sesudah memilih kamus bersih.
            keluar.delete();
            throw e;
        }
        return 1;
    }

    /** "RAR"/"7z" bila tanda tangan berkas memang format itu, else null. */
    static String jenisRar7z(File arsip) {
        byte[] kepala = new byte[8];
        int baca = 0;
        try (InputStream in = new FileInputStream(arsip)) {
            int n;
            while (baca < kepala.length && (n = in.read(kepala, baca,
                    kepala.length - baca)) > 0) baca += n;
        } catch (IOException e) {
            return null;
        }
        // RAR: 52 61 72 21 1A 07 00 / 01 00
        if (baca >= 7 && kepala[0] == 0x52 && kepala[1] == 0x61
                && kepala[2] == 0x72 && kepala[3] == 0x21
                && kepala[4] == 0x1A && kepala[5] == 0x07) return "RAR";
        // 7z: 37 7A BC AF 27 1C
        if (baca >= 6 && kepala[0] == 0x37 && kepala[1] == 0x7A
                && kepala[2] == (byte) 0xBC && kepala[3] == (byte) 0xAF
                && kepala[4] == 0x27 && kepala[5] == 0x1C) return "7z";
        return null;
    }

    static int ekstrakTar(InputStream in, File tujuan) throws IOException {
        int n = 0;
        byte[] blok = new byte[512];
        String namaPanjang = null;
        while (true) {
            int baca = bacaPenuh(in, blok);
            if (baca < 512) break;
            if (blokKosong(blok)) break;
            String nama = teks(blok, 0, 100);
            String awalan = teks(blok, 345, 155);
            if (!awalan.isEmpty()) nama = awalan + "/" + nama;
            long ukuran = oktal(blok, 124, 12);
            char jenis = (char) blok[156];
            if (jenis == 'L') { // nama panjang GNU: isi blok berikutnya
                namaPanjang = new String(bacaIsi(in, ukuran), StandardCharsets.UTF_8)
                        .replace("\0", "").trim();
                continue;
            }
            if (jenis == 'x' || jenis == 'g') { // pax: cari path=
                String isi = new String(bacaIsi(in, ukuran), StandardCharsets.UTF_8);
                int p = isi.indexOf(" path=");
                if (p >= 0) {
                    int akhir = isi.indexOf('\n', p);
                    namaPanjang = isi.substring(p + 6, akhir < 0 ? isi.length() : akhir).trim();
                }
                continue;
            }
            if (namaPanjang != null) { nama = namaPanjang; namaPanjang = null; }
            if (jenis == '5' || nama.endsWith("/")) { // folder
                berkasAman(tujuan, nama).mkdirs();
                lewati(in, ukuran);
                continue;
            }
            if (jenis == '0' || jenis == 0 || jenis == '7') { // berkas biasa
                File keluar = berkasAman(tujuan, nama);
                keluar.getParentFile().mkdirs();
                try (OutputStream out = new FileOutputStream(keluar)) {
                    salin(in, out, ukuran);
                }
                lewatiSisaBlok(in, ukuran);
                n++;
            } else {
                lewati(in, ukuran); // tautan/perangkat: lewati aman
            }
        }
        return n;
    }

    /** Berkas di dalam folder tujuan; jalur melarikan diri ditolak. */
    static File berkasAman(File tujuan, String nama) throws IOException {
        String bersih = nama.replace('\\', '/');
        while (bersih.startsWith("/")) bersih = bersih.substring(1);
        File keluar = new File(tujuan, bersih);
        String akar = tujuan.getCanonicalPath();
        String jalur = keluar.getCanonicalPath();
        if (!jalur.equals(akar) && !jalur.startsWith(akar + File.separator))
            throw new IOException("Arsip berisi jalur berbahaya: " + nama);
        return keluar;
    }

    static byte[] bacaIsi(InputStream in, long ukuran) throws IOException {
        if (ukuran < 0 || ukuran > 1024 * 1024)
            throw new IOException("Kepala arsip tidak wajar");
        byte[] isi = new byte[(int) ukuran];
        int off = 0;
        while (off < isi.length) {
            int r = in.read(isi, off, isi.length - off);
            if (r < 0) break;
            off += r;
        }
        lewatiSisaBlok(in, ukuran);
        return isi;
    }

    static void lewati(InputStream in, long ukuran) throws IOException {
        long sisa = ukuran + sisaBlok(ukuran);
        byte[] buf = new byte[8192];
        while (sisa > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, sisa));
            if (r < 0) break;
            sisa -= r;
        }
    }
    static void lewatiSisaBlok(InputStream in, long ukuran) throws IOException {
        long sisa = sisaBlok(ukuran);
        while (sisa > 0) {
            long r = in.skip(sisa);
            if (r <= 0) { if (in.read() < 0) break; sisa--; }
            else sisa -= r;
        }
    }
    static long sisaBlok(long ukuran) {
        long mod = ukuran % 512;
        return mod == 0 ? 0 : 512 - mod;
    }

    static void salin(InputStream in, OutputStream out, long batas) throws IOException {
        byte[] buf = new byte[16384];
        long sisa = batas;
        while (batas < 0 || sisa > 0) {
            int mau = batas < 0 ? buf.length : (int) Math.min(buf.length, sisa);
            int r = in.read(buf, 0, mau);
            if (r < 0) break;
            out.write(buf, 0, r);
            sisa -= r;
        }
    }

    static int bacaPenuh(InputStream in, byte[] blok) throws IOException {
        int off = 0;
        while (off < blok.length) {
            int r = in.read(blok, off, blok.length - off);
            if (r < 0) break;
            off += r;
        }
        return off;
    }
    static boolean blokKosong(byte[] blok) {
        for (byte b : blok) if (b != 0) return false;
        return true;
    }
    static String teks(byte[] blok, int off, int panjang) {
        int akhir = off;
        while (akhir < off + panjang && blok[akhir] != 0) akhir++;
        return new String(blok, off, akhir - off, StandardCharsets.UTF_8).trim();
    }
    static long oktal(byte[] blok, int off, int panjang) {
        // GNU base-256 untuk ukuran sangat besar: bit tertinggi menyala.
        if ((blok[off] & 0x80) != 0) {
            long v = blok[off] & 0x7F;
            for (int i = off + 1; i < off + panjang; i++) v = (v << 8) | (blok[i] & 0xFF);
            return v;
        }
        long v = 0;
        for (int i = off; i < off + panjang; i++) {
            byte b = blok[i];
            if (b >= '0' && b <= '7') v = v * 8 + (b - '0');
            else if (v > 0) break;
        }
        return v;
    }
}
