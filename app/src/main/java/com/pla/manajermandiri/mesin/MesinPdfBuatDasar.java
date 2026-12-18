package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Bagian dasar MesinPdf: opsi, tipe bersama dan penolong dasar pembuat PDF.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk MesinPdf, bukan kelas tersendiri. */
abstract class MesinPdfBuatDasar {

    /** Satu dokumen: judul + isi teks. */
    public static final class Dokumen {
        public String judul;
        public String teks;
        public Dokumen(String judul, String teks) {
            this.judul = judul == null ? "" : judul;
            this.teks = teks == null ? "" : teks;
        }
    }

    /** Pilihan pembuatan PDF. Nilai bawaan persis pengaturan lama
     * (Prefs pdf_*): kertas A4 tegak, margin Sedang, rata kiri, huruf
     * Biasa 12 poin, spasi 1,4, judul kepala dan nomor halaman NYALA,
     * tanggal kaki/tanda air/kata sandi kosong. */
    public static final class Opsi {
        /** "A4", "A5", "Letter", atau "Legal". */
        public String ukuranKertas = "A4";
        /** false = tegak, true = mendatar. */
        public boolean mendatar = false;
        /** "Kecil", "Sedang", atau "Besar". */
        public String margin = "Sedang";
        /** "Kiri", "Tengah", "Kanan", atau "Rata". */
        public String perataan = "Kiri";
        /** "Biasa", "Times", atau "Courier". */
        public String jenisHuruf = "Biasa";
        public boolean tebal = false;
        public boolean miring = false;
        /** Ukuran huruf dalam poin. */
        public double ukuranHuruf = 12;
        /** Spasi baris sebagai kelipatan ukuran huruf, misal 1,15. */
        public double spasiBaris = 1.4;
        /** Judul dokumen sebagai kepala halaman pertama tiap dokumen. */
        public boolean judulKepala = true;
        /** Nomor halaman di kaki: "Halaman X dari Y". */
        public boolean nomorHalaman = true;
        /** Tanggal pembuatan di kaki halaman. */
        public boolean tanggalKaki = false;
        /** Teks tanggal kaki; kosong = tanggal hari ini (Bahasa Indonesia). */
        public String tanggalKakiTeks = "";
        /** Nama penulis untuk metadata Author, boleh kosong. */
        public String penulis = "";
        /** Tanda air teks diagonal, boleh kosong. */
        public String tandaAir = "";
        /** Kata sandi PDF, boleh kosong, tidak disimpan di mana pun. */
        public String kataSandi = "";
        /**
         * Judul dokumen: kepala halaman pertama (bila judulKepala) dan
         * metadata Title. Kosong = judul dokumen pertama. Mode gabung
         * mengisi ini dengan nama dokumen gabungan.
         */
        public String judulDokumen = "";
        /**
         * Kepala bagian tiap dokumen (mode gabung): judul tiap berkas
         * dicetak tebal di awal bagiannya, tiap bagian mulai halaman
         * baru. Mati untuk satu berkas (persis lama).
         */
        public boolean kepalaBagian = false;
    }

    // ---------------- Tata letak ----------------

    static final class Baris {
        String teks; double x, y, ukuran, tw; boolean judul; boolean garis;
    }
    static final class Halaman {
        final List<Baris> baris = new ArrayList<>();
    }
    static final class BarisMentah {
        String teks; boolean akhirParagraf;
    }

    static double[] ukuranKertasPt(Opsi o) {
        String k = o.ukuranKertas == null ? "A4" : o.ukuranKertas.trim();
        double w, h;
        if (k.equalsIgnoreCase("A5")) { w = 419.53; h = 595.28; }
        else if (k.equalsIgnoreCase("Letter")) { w = 612; h = 792; }
        else if (k.equalsIgnoreCase("Legal") || k.equalsIgnoreCase("Legal/F4")
                || k.equalsIgnoreCase("F4")) { w = 612; h = 936; } // Legal/F4 persis lama
        else { w = 595.28; h = 841.89; } // A4 persis lama
        return o.mendatar ? new double[]{h, w} : new double[]{w, h};
    }

    static double marginPt(Opsi o) {
        String m = o.margin == null ? "Sedang" : o.margin.trim();
        if (m.equalsIgnoreCase("Kecil")) return 36;
        if (m.equalsIgnoreCase("Besar")) return 72;
        return 54; // Sedang
    }

    static double ukuranHuruf(Opsi o) {
        return Math.max(6, Math.min(48, o.ukuranHuruf));
    }

    static double spasiBaris(Opsi o) {
        return Math.max(0.8, Math.min(3.0, o.spasiBaris));
    }

    /**
     * Sanitasi persis lama ke aksara WinAnsi yang bisa digambar:
     * tab menjadi 4 spasi, euro dipertahankan, tanda baca pintar
     * dipetakan, emoji dan aksara lain di luar WinAnsi dibuang
     * (bukan menjadi '?'), baris baru dipertahankan.
     */
    static String bersih(String s) {
        if (s == null) return "";
        StringBuilder o = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\r': break;
                case '\n': o.append('\n'); break;
                case '\t': o.append("    "); break;
                case '\u2018': case '\u2019': o.append('\''); break;
                case '\u201C': case '\u201D': o.append('"'); break;
                case '\u2013': case '\u2014': case '\u2022': o.append('-'); break;
                case '\u2026': o.append("..."); break;
                case '\u20AC': o.append(c); break;
                default:
                    if (c >= 0x20 && c <= 0x7E) o.append(c);
                    else if (c >= 0xA0 && c <= 0xFF) o.append(c);
                    // selain itu dibuang: emoji, aksara non-WinAnsi, kontrol
            }
        }
        return o.toString();
    }

    // ---------------- Kata sandi: Standard Security V4 R4 AES-128 (AESV2) ----------------

    static final byte[] BANTALAN = {
            0x28, (byte) 0xBF, 0x4E, 0x5E, 0x4E, 0x75, (byte) 0x8A, 0x41,
            0x64, 0x00, 0x4E, 0x56, (byte) 0xFF, (byte) 0xFA, 0x01, 0x08,
            0x2E, 0x2E, 0x00, (byte) 0xB6, (byte) 0xD0, 0x68, 0x3E, (byte) 0x80,
            0x2F, 0x0C, (byte) 0xA9, (byte) 0xFE, 0x64, 0x53, 0x69, 0x7A};

    static final class Kunci {
        byte[] berkas; // kunci enkripsi berkas 16 byte
        byte[] o;      // nilai /O 32 byte
        byte[] u;      // nilai /U 32 byte
        int izin;      // nilai /P
    }

    static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    static void tulis(ByteArrayOutputStream o, byte[] b) {
        try {
            o.write(b);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte nilai : b)
            s.append(String.format(Locale.US, "%02X", nilai & 0xFF));
        return s.toString();
    }

    static String fmt(double v) {
        String s = String.format(Locale.US, "%.2f", v);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return s.equals("-0") ? "0" : s;
    }
}
