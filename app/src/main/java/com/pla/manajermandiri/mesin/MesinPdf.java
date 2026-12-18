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

/**
 * Mesin PDF ditulis sendiri, Java murni tanpa API Android dan tanpa pustaka
 * orang lain, supaya bisa diuji di CI dengan javac biasa.
 *
 * Kemampuan: ukuran kertas A4/A5/Letter/Legal, tegak/mendatar, margin
 * kecil/sedang/besar, perataan kiri/tengah/kanan/rata, huruf Biasa
 * (Helvetica)/Times/Courier + tebal/miring, ukuran huruf poin, spasi baris,
 * judul sebagai kepala halaman pertama, nomor halaman kaki
 * "Halaman X dari Y", tanggal di kaki, metadata Title/Author/Creator,
 * tanda air teks diagonal 46 poin abu-abu 0,85 di tiap halaman, dan kata
 * sandi PDF Standard Security V4 R4 AES-128 (AESV2, persis lama:
 * O/U/P, kunci berkas Algoritme 3.2/3.3/3.5, enkripsi string dan stream
 * per objek dengan kunci objek + "sAlT" dan IV acak; penurunan kunci
 * ditulis sendiri, primitif AES/MD5 dari platform). Hasilnya bisa
 * dibuka pembaca kita sendiri (MesinBerkas.dekripsiPdf).
 */
public final class MesinPdf {
    private MesinPdf() {}

    /** Satu dokumen: judul + isi teks. */
    public static final class Dokumen {
        public String judul;
        public String teks;
        public Dokumen(String judul, String teks) {
            this.judul = judul == null ? "" : judul;
            this.teks = teks == null ? "" : teks;
        }
    }

    /** Pilihan pembuatan PDF. Semua centang bawaan mati. */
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
        public double ukuranHuruf = 11;
        /** Spasi baris sebagai kelipatan ukuran huruf, misal 1,15. */
        public double spasiBaris = 1.15;
        /** Judul dokumen sebagai kepala halaman pertama tiap dokumen. */
        public boolean judulKepala = false;
        /** Nomor halaman di kaki: "Halaman X dari Y". */
        public boolean nomorHalaman = false;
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

    /** Gabung banyak dokumen menjadi satu PDF; tiap dokumen mulai halaman baru. */
    public static byte[] buatPdf(List<Dokumen> dokumen, Opsi opsi) {
        Opsi o = opsi == null ? new Opsi() : opsi;
        List<Dokumen> daftar = new ArrayList<>();
        if (dokumen != null)
            for (Dokumen d : dokumen) if (d != null) daftar.add(d);
        if (daftar.isEmpty()) daftar.add(new Dokumen("Dokumen", ""));
        List<Halaman> halaman = susunHalaman(daftar, o);
        return rakitPdf(daftar, halaman, o);
    }

    /** Satu dokumen menjadi satu PDF. */
    public static byte[] buatPdfSatu(String judul, String teks, Opsi opsi) {
        List<Dokumen> daftar = new ArrayList<>();
        daftar.add(new Dokumen(judul, teks));
        return buatPdf(daftar, opsi);
    }

    /** Jumlah halaman yang akan dihasilkan, tanpa membuat PDF-nya. */
    public static int hitungHalaman(List<Dokumen> dokumen, Opsi opsi) {
        Opsi o = opsi == null ? new Opsi() : opsi;
        List<Dokumen> daftar = new ArrayList<>();
        if (dokumen != null)
            for (Dokumen d : dokumen) if (d != null) daftar.add(d);
        if (daftar.isEmpty()) daftar.add(new Dokumen("Dokumen", ""));
        return susunHalaman(daftar, o).size();
    }

    // ---------------- Tata letak ----------------

    private static final class Baris {
        String teks; double x, y, ukuran, tw; boolean judul; boolean garis;
    }
    private static final class Halaman {
        final List<Baris> baris = new ArrayList<>();
    }
    private static final class BarisMentah {
        String teks; boolean akhirParagraf;
    }

    private static double[] ukuranKertasPt(Opsi o) {
        String k = o.ukuranKertas == null ? "A4" : o.ukuranKertas.trim();
        double w, h;
        if (k.equalsIgnoreCase("A5")) { w = 419.53; h = 595.28; }
        else if (k.equalsIgnoreCase("Letter")) { w = 612; h = 792; }
        else if (k.equalsIgnoreCase("Legal") || k.equalsIgnoreCase("Legal/F4")
                || k.equalsIgnoreCase("F4")) { w = 612; h = 936; } // Legal/F4 persis lama
        else { w = 595.28; h = 841.89; } // A4 persis lama
        return o.mendatar ? new double[]{h, w} : new double[]{w, h};
    }

    private static double marginPt(Opsi o) {
        String m = o.margin == null ? "Sedang" : o.margin.trim();
        if (m.equalsIgnoreCase("Kecil")) return 36;
        if (m.equalsIgnoreCase("Besar")) return 72;
        return 54; // Sedang
    }

    private static double ukuranHuruf(Opsi o) {
        return Math.max(6, Math.min(48, o.ukuranHuruf));
    }

    private static double spasiBaris(Opsi o) {
        return Math.max(0.8, Math.min(3.0, o.spasiBaris));
    }

    /**
     * Tata letak persis TxtPdfHelper lama: kepala dokumen hanya di
     * halaman pertama, kiri, tebal, ukuran huruf+6, garis 0,8 di
     * bawahnya; kepala bagian (gabungan) tebal ukuran+3 di awal tiap
     * bagian yang selalu mulai halaman baru; baris isi turun sebesar
     * leading; halaman baru bila sisa ruang kurang dari kebutuhan.
     */
    private static List<Halaman> susunHalaman(List<Dokumen> daftar, Opsi o) {
        double[] kertas = ukuranKertasPt(o);
        double lebarKertas = kertas[0], tinggiKertas = kertas[1];
        double margin = marginPt(o);
        double lebarIsi = lebarKertas - 2 * margin;
        double ukuran = ukuranHuruf(o);
        double leading = ukuran * spasiBaris(o);
        double ukuranJudul = ukuran + 6;
        double ukuranKepala = ukuran + 3;
        String perataan = o.perataan == null ? "Kiri" : o.perataan.trim();
        String judulDokumen = o.judulDokumen != null
                && !bersih(o.judulDokumen).trim().isEmpty()
                ? bersih(o.judulDokumen).trim() : bersih(daftar.get(0).judul).trim();

        List<Halaman> semua = new ArrayList<>();
        Halaman kini = null;
        double y = 0;
        for (int d = 0; d < daftar.size(); d++) {
            Dokumen dok = daftar.get(d);
            if (d == 0) {
                kini = new Halaman();
                semua.add(kini);
                y = tinggiKertas - margin;
                if (o.judulKepala && !judulDokumen.isEmpty()) {
                    y -= ukuranJudul;
                    Baris b = new Baris();
                    b.teks = judulDokumen;
                    b.ukuran = ukuranJudul;
                    b.judul = true;
                    b.x = margin;
                    b.y = y;
                    kini.baris.add(b);
                    y -= 6;
                    Baris g = new Baris();
                    g.teks = "";
                    g.garis = true;
                    g.x = margin;
                    g.y = y;
                    kini.baris.add(g);
                    y -= 4;
                }
            } else {
                // Tiap bagian gabungan mulai di halaman baru.
                kini = new Halaman();
                semua.add(kini);
                y = tinggiKertas - margin;
            }

            if (o.kepalaBagian && !bersih(dok.judul).trim().isEmpty()) {
                if (y - (ukuranKepala + leading) < margin) {
                    kini = new Halaman();
                    semua.add(kini);
                    y = tinggiKertas - margin;
                }
                y -= ukuranKepala;
                Baris b = new Baris();
                b.teks = bersih(dok.judul).trim();
                b.ukuran = ukuranKepala;
                b.judul = true;
                b.x = margin;
                b.y = y;
                kini.baris.add(b);
                y -= leading * 0.6;
            }

            List<BarisMentah> barisIsi = bungkus(bersih(dok.teks), lebarIsi, o, ukuran, o.tebal);
            for (BarisMentah bm : barisIsi) {
                if (y - leading < margin) {
                    kini = new Halaman();
                    semua.add(kini);
                    y = tinggiKertas - margin;
                }
                y -= leading;
                if (bm.teks.isEmpty()) continue; // baris kosong: hanya jarak
                Baris b = new Baris();
                b.teks = bm.teks;
                b.ukuran = ukuran;
                b.y = y;
                double lebar = lebarTeks(b.teks, ukuran, o, o.tebal);
                if (perataan.equalsIgnoreCase("Tengah"))
                    b.x = margin + Math.max(0, (lebarIsi - lebar) / 2);
                else if (perataan.equalsIgnoreCase("Kanan"))
                    b.x = margin + Math.max(0, lebarIsi - lebar);
                else {
                    b.x = margin;
                    if (perataan.equalsIgnoreCase("Rata") && !bm.akhirParagraf) {
                        int spasi = 0;
                        for (char c : b.teks.toCharArray()) if (c == ' ') spasi++;
                        // Rata kanan-kiri penuh sampai tepi kanan.
                        if (spasi > 0 && lebar < lebarIsi)
                            b.tw = (lebarIsi - lebar) / spasi;
                    }
                }
                kini.baris.add(b);
            }
        }
        if (semua.isEmpty()) semua.add(new Halaman());
        return semua;
    }

    /**
     * Bungkus teks per kata sesuai lebar pakai persis lama. Tab sudah
     * menjadi 4 spasi di bersih(); indentasi awal paragraf dan spasi
     * beruntun di dalam baris dipertahankan.
     */
    private static List<BarisMentah> bungkus(String teks, double lebarMaks, Opsi o,
                                             double ukuran, boolean tebal) {
        List<BarisMentah> hasil = new ArrayList<>();
        String[] paragraf = teks.split("\n", -1);
        for (String p : paragraf) {
            if (p.trim().isEmpty()) {
                BarisMentah kosong = new BarisMentah();
                kosong.teks = "";
                kosong.akhirParagraf = true;
                hasil.add(kosong);
                continue;
            }
            int indent = 0;
            while (indent < p.length() && p.charAt(indent) == ' ') indent++;
            String awalan = p.substring(0, indent);
            String isi = p.substring(indent).replaceAll(" +$", "");
            // Kata beserta spasi sesudahnya, agar spasi beruntun utuh.
            List<String> potongan = new ArrayList<>();
            int i = 0;
            while (i < isi.length()) {
                int j = i;
                while (j < isi.length() && isi.charAt(j) != ' ') j++;
                int k = j;
                while (k < isi.length() && isi.charAt(k) == ' ') k++;
                potongan.add(isi.substring(i, k));
                i = k;
            }
            String kini = awalan;
            boolean adaKata = false;
            for (String potong : potongan) {
                String kata = potong.trim();
                String spasiSesudah = potong.substring(kata.length());
                // Kata yang lebih lebar dari satu baris: potong per aksara.
                while (lebarTeks((adaKata ? "" : awalan) + kata, ukuran, o, tebal)
                        > lebarMaks && kata.length() > 1) {
                    int potongDi = kata.length() - 1;
                    while (potongDi > 1 && lebarTeks(
                            (adaKata ? "" : awalan) + kata.substring(0, potongDi),
                            ukuran, o, tebal) > lebarMaks) potongDi--;
                    if (adaKata) {
                        hasil.add(barisMentah(kini.replaceAll(" +$", ""), false));
                        kini = awalan;
                        adaKata = false;
                    }
                    hasil.add(barisMentah(awalan + kata.substring(0, potongDi), false));
                    kata = kata.substring(potongDi);
                }
                String calon = kini + kata + spasiSesudah;
                if (adaKata && lebarTeks(calon.replaceAll(" +$", ""), ukuran, o, tebal)
                        > lebarMaks) {
                    hasil.add(barisMentah(kini.replaceAll(" +$", ""), false));
                    kini = awalan + kata + spasiSesudah;
                } else {
                    kini = calon;
                }
                adaKata = true;
            }
            hasil.add(barisMentah(kini.replaceAll(" +$", ""), true));
        }
        while (!hasil.isEmpty() && hasil.get(hasil.size() - 1).teks.isEmpty())
            hasil.remove(hasil.size() - 1);
        return hasil;
    }

    private static BarisMentah barisMentah(String teks, boolean akhir) {
        BarisMentah b = new BarisMentah();
        b.teks = teks;
        b.akhirParagraf = akhir;
        return b;
    }

    /** Perkiraan lebar teks dalam poin untuk huruf bawaan PDF. */
    private static double lebarTeks(String s, double ukuran, Opsi o, boolean tebal) {
        String jenis = o.jenisHuruf == null ? "Biasa" : o.jenisHuruf.trim();
        if (jenis.equalsIgnoreCase("Courier"))
            return s.length() * 0.6 * ukuran;
        double jumlah = 0;
        for (char c : s.toCharArray()) jumlah += faktorHuruf(c);
        double lebar = jumlah * ukuran;
        if (jenis.equalsIgnoreCase("Times")) lebar *= 0.94;
        return lebar;
    }

    /** Lebar relatif per huruf, metrik Helvetica (AFM) dalam em. */
    private static double faktorHuruf(char c) {
        switch (c) {
            case ' ': case '!': case 'I': case 'i': case 'j': case 'l':
                return 0.278;
            case '"': return 0.355;
            case '#': case '$': case '0': case '1': case '2': case '3':
            case '4': case '5': case '6': case '7': case '8': case '9':
                return 0.556;
            case '%': return 0.889;
            case '&': return 0.667;
            case '\'': return 0.222;
            case '(': case ')': return 0.333;
            case '*': return 0.389;
            case '+': case '<': case '=': case '>': return 0.584;
            case ',': case '.': case '/': case ':': case ';': case 'f':
            case 'r': case 't': case '[': case ']':
                return 0.278;
            case '-': return 0.333;
            case '?': return 0.556;
            case '@': return 1.015;
            case 'A': case 'B': case 'E': case 'K': case 'P': case 'S':
            case 'V': case 'X': case 'Y':
                return 0.667;
            case 'C': case 'D': case 'H': case 'N': case 'R': case 'U':
                return 0.722;
            case 'F': case 'T': case 'Z': return 0.611;
            case 'G': case 'O': case 'Q': return 0.778;
            case 'J': return 0.500;
            case 'L': return 0.556;
            case 'M': return 0.833;
            case 'W': return 0.944;
            case '\\': return 0.278;
            case '^': return 0.469;
            case '_': return 0.556;
            case '`': return 0.222;
            case 'a': case 'b': case 'd': case 'e': case 'g': case 'h':
            case 'n': case 'o': case 'p': case 'q': case 'u':
                return 0.556;
            case 'c': case 'k': case 's': case 'v': case 'x': case 'y':
            case 'z':
                return 0.500;
            case 'm': return 0.833;
            case 'w': return 0.722;
            case '{': case '}': return 0.334;
            case '|': return 0.260;
            case '~': return 0.584;
            case '\u20AC': return 0.556; // euro WinAnsi 0x80
            default:
                if (c >= 0xA0 && c <= 0xFF) return 0.556;
                return 0.556;
        }
    }

    /**
     * Sanitasi persis lama ke aksara WinAnsi yang bisa digambar:
     * tab menjadi 4 spasi, euro dipertahankan, tanda baca pintar
     * dipetakan, emoji dan aksara lain di luar WinAnsi dibuang
     * (bukan menjadi '?'), baris baru dipertahankan.
     */
    private static String bersih(String s) {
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

    // ---------------- Perakitan PDF ----------------

    private static byte[] rakitPdf(List<Dokumen> daftar, List<Halaman> halaman, Opsi o) {
        double[] kertas = ukuranKertasPt(o);
        double lebarKertas = kertas[0], tinggiKertas = kertas[1];
        double margin = marginPt(o);
        boolean bersandi = o.kataSandi != null && !o.kataSandi.isEmpty();

        byte[] idBerkas = idBerkas(daftar, o);
        Kunci kunci = bersandi ? buatKunci(o.kataSandi, idBerkas) : null;

        // Nomor objek: 1 katalog, 2 pages, 3 huruf isi, 4 huruf tebal,
        // 5 huruf kaki Helvetica, 6 info/metadata, 7 encrypt (bila
        // bersandi), lalu per halaman page + content.
        int objekPertamaHalaman = bersandi ? 8 : 7;
        int jumlahObjek = objekPertamaHalaman - 1 + halaman.size() * 2;

        List<byte[]> objek = new ArrayList<>();
        objek.add(ascii("<< /Type /Catalog /Pages 2 0 R >>"));

        StringBuilder kids = new StringBuilder();
        for (int h = 0; h < halaman.size(); h++)
            kids.append(objekPertamaHalaman + h * 2).append(" 0 R ");
        objek.add(ascii("<< /Type /Pages /Kids [" + kids + "] /Count "
                + halaman.size() + " >>"));

        objek.add(ascii("<< /Type /Font /Subtype /Type1 /BaseFont /"
                + namaHuruf(o, o.tebal, o.miring)
                + " /Encoding /WinAnsiEncoding >>"));
        objek.add(ascii("<< /Type /Font /Subtype /Type1 /BaseFont /"
                + namaHuruf(o, true, o.miring)
                + " /Encoding /WinAnsiEncoding >>"));
        objek.add(ascii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica"
                + " /Encoding /WinAnsiEncoding >>"));

        objek.add(objekInfo(daftar, o, kunci));
        if (bersandi)
            objek.add(ascii("<< /Filter /Standard /V 4 /R 4 /Length 128"
                    + " /CF << /StdCF << /CFM /AESV2 /AuthEvent /DocOpen"
                    + " /Length 16 >> >> /StmF /StdCF /StrF /StdCF /P "
                    + kunci.izin + " /O <" + hex(kunci.o) + "> /U <"
                    + hex(kunci.u) + "> >>"));

        for (int h = 0; h < halaman.size(); h++) {
            int idIsi = objekPertamaHalaman + h * 2 + 1;
            objek.add(ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "
                    + fmt(lebarKertas) + " " + fmt(tinggiKertas)
                    + "] /Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >>"
                    + " /Contents " + idIsi + " 0 R >>"));
            byte[] isi = isiHalaman(halaman.get(h), h, halaman.size(), o,
                    lebarKertas, tinggiKertas, margin);
            if (kunci != null) isi = enkripsiObjek(isi, idIsi, kunci);
            ByteArrayOutputStream aliran = new ByteArrayOutputStream();
            tulis(aliran, ascii("<< /Length " + isi.length + " >>\nstream\n"));
            tulis(aliran, isi);
            tulis(aliran, ascii("\nendstream"));
            objek.add(aliran.toByteArray());
        }

        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        tulis(pdf, ascii("%PDF-1.4\n"));
        int[] offset = new int[jumlahObjek + 1];
        for (int i = 0; i < objek.size(); i++) {
            offset[i + 1] = pdf.size();
            tulis(pdf, ascii((i + 1) + " 0 obj\n"));
            tulis(pdf, objek.get(i));
            tulis(pdf, ascii("\nendobj\n"));
        }
        int xref = pdf.size();
        StringBuilder ekor = new StringBuilder();
        ekor.append("xref\n0 ").append(jumlahObjek + 1).append('\n');
        ekor.append("0000000000 65535 f \n");
        for (int i = 1; i <= jumlahObjek; i++)
            ekor.append(String.format(Locale.US, "%010d 00000 n \n", offset[i]));
        ekor.append("trailer\n<< /Size ").append(jumlahObjek + 1)
            .append(" /Root 1 0 R /Info 6 0 R");
        if (bersandi) ekor.append(" /Encrypt 7 0 R");
        ekor.append(" /ID [<").append(hex(idBerkas)).append("><")
            .append(hex(idBerkas)).append(">] >>\nstartxref\n")
            .append(xref).append("\n%%EOF");
        tulis(pdf, ascii(ekor.toString()));
        return pdf.toByteArray();
    }

    private static byte[] objekInfo(List<Dokumen> daftar, Opsi o, Kunci kunci) {
        String judul = o.judulDokumen != null
                && !bersih(o.judulDokumen).trim().isEmpty()
                ? bersih(o.judulDokumen).trim() : bersih(daftar.get(0).judul).trim();
        String penulis = o.penulis == null ? "" : bersih(o.penulis).trim();
        String tanggal = tanggalPdf();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        tulis(b, ascii("<< /Title "));
        tulis(b, stringPdf(judul, 6, kunci));
        tulis(b, ascii(" /Author "));
        tulis(b, stringPdf(penulis, 6, kunci));
        // Pembuat/penghasil persis lama: hanya nama aplikasi.
        tulis(b, ascii(" /Creator "));
        tulis(b, stringPdf("pla-Manager", 6, kunci));
        tulis(b, ascii(" /Producer "));
        tulis(b, stringPdf("pla-Manager", 6, kunci));
        tulis(b, ascii(" /CreationDate "));
        tulis(b, stringPdf(tanggal, 6, kunci));
        tulis(b, ascii(" /ModDate "));
        tulis(b, stringPdf(tanggal, 6, kunci));
        tulis(b, ascii(" >>"));
        return b.toByteArray();
    }

    private static byte[] isiHalaman(Halaman halaman, int indeks, int total, Opsi o,
                                     double lebarKertas, double tinggiKertas,
                                     double margin) {
        ByteArrayOutputStream c = new ByteArrayOutputStream();

        tulis(c, ascii("0 g\n"));
        for (Baris b : halaman.baris) {
            if (b.garis) {
                // Garis kepala halaman pertama, tebal 0,8 persis lama.
                tulis(c, ascii("0.8 w " + fmt(margin) + " " + fmt(b.y) + " m "
                        + fmt(lebarKertas - margin) + " " + fmt(b.y) + " l S\n"));
                continue;
            }
            tulis(c, ascii("BT /" + (b.judul ? "F2" : "F1") + " " + fmt(b.ukuran)
                    + " Tf " + fmt(b.tw) + " Tw 1 0 0 1 " + fmt(b.x) + " "
                    + fmt(b.y) + " Tm "));
            tulis(c, stringPdf(b.teks, 0, null));
            tulis(c, ascii(" Tj ET\n"));
        }

        // Kaki persis lama: Helvetica 9 poin di margin*0,55; tanggal di
        // kiri, nomor halaman di tengah.
        if (o.nomorHalaman || o.tanggalKaki) {
            double yKaki = margin * 0.55;
            if (o.tanggalKaki) {
                String tanggal = o.tanggalKakiTeks != null
                        && !o.tanggalKakiTeks.trim().isEmpty()
                        ? bersih(o.tanggalKakiTeks).trim() : tanggalIndonesia();
                tulis(c, ascii("BT /F3 9 Tf 0 Tw 1 0 0 1 "
                        + fmt(margin) + " " + fmt(yKaki) + " Tm "));
                tulis(c, stringPdf(tanggal, 0, null));
                tulis(c, ascii(" Tj ET\n"));
            }
            if (o.nomorHalaman) {
                String nomor = "Halaman " + (indeks + 1) + " dari " + total;
                Opsi helvetica = new Opsi();
                double x = (lebarKertas - lebarTeks(nomor, 9, helvetica, false)) / 2;
                tulis(c, ascii("BT /F3 9 Tf 0 Tw 1 0 0 1 "
                        + fmt(x) + " " + fmt(yKaki) + " Tm "));
                tulis(c, stringPdf(nomor, 0, null));
                tulis(c, ascii(" Tj ET\n"));
            }
        }

        // Tanda air persis lama, dicap sesudah isi: tebal 46 poin,
        // abu-abu 0,85, diputar 45 derajat di tengah halaman.
        String tandaAir = o.tandaAir == null ? ""
                : bersih(o.tandaAir).replace('\n', ' ').trim();
        if (!tandaAir.isEmpty()) {
            double ukuranAir = 46;
            double lebarAir = lebarTeks(tandaAir, ukuranAir, o, true);
            double sudut = Math.toRadians(45);
            double cos = Math.cos(sudut), sin = Math.sin(sudut);
            double cx = lebarKertas / 2, cy = tinggiKertas / 2;
            double tx = cx - (lebarAir / 2) * cos;
            double ty = cy - (lebarAir / 2) * sin;
            tulis(c, ascii("q 0.85 g BT /F2 " + fmt(ukuranAir) + " Tf "
                    + fmt(cos) + " " + fmt(sin) + " " + fmt(-sin) + " " + fmt(cos)
                    + " " + fmt(tx) + " " + fmt(ty) + " Tm "));
            tulis(c, stringPdf(tandaAir, 0, null));
            tulis(c, ascii(" Tj ET Q\n"));
        }
        return c.toByteArray();
    }

    private static String namaHuruf(Opsi o, boolean tebal, boolean miring) {
        String jenis = o.jenisHuruf == null ? "Biasa" : o.jenisHuruf.trim();
        if (jenis.equalsIgnoreCase("Times")) {
            if (tebal && miring) return "Times-BoldItalic";
            if (tebal) return "Times-Bold";
            if (miring) return "Times-Italic";
            return "Times-Roman";
        }
        if (jenis.equalsIgnoreCase("Courier")) {
            if (tebal && miring) return "Courier-BoldOblique";
            if (tebal) return "Courier-Bold";
            if (miring) return "Courier-Oblique";
            return "Courier";
        }
        if (tebal && miring) return "Helvetica-BoldOblique";
        if (tebal) return "Helvetica-Bold";
        if (miring) return "Helvetica-Oblique";
        return "Helvetica";
    }

    private static String tanggalIndonesia() {
        String[] bulan = {"Januari", "Februari", "Maret", "April", "Mei", "Juni",
                "Juli", "Agustus", "September", "Oktober", "November", "Desember"};
        LocalDate kini = LocalDate.now();
        return kini.getDayOfMonth() + " " + bulan[kini.getMonthValue() - 1]
                + " " + kini.getYear();
    }

    private static String tanggalPdf() {
        ZonedDateTime kini = ZonedDateTime.now();
        int geserMenit = kini.getOffset().getTotalSeconds() / 60;
        char tanda = geserMenit < 0 ? '-' : '+';
        int mutlak = Math.abs(geserMenit);
        return String.format(Locale.US, "D:%04d%02d%02d%02d%02d%02d%c%02d'%02d'",
                kini.getYear(), kini.getMonthValue(), kini.getDayOfMonth(),
                kini.getHour(), kini.getMinute(), kini.getSecond(),
                tanda, mutlak / 60, mutlak % 60);
    }

    // ---------------- Kata sandi: Standard Security V4 R4 AES-128 (AESV2) ----------------

    private static final byte[] BANTALAN = {
            0x28, (byte) 0xBF, 0x4E, 0x5E, 0x4E, 0x75, (byte) 0x8A, 0x41,
            0x64, 0x00, 0x4E, 0x56, (byte) 0xFF, (byte) 0xFA, 0x01, 0x08,
            0x2E, 0x2E, 0x00, (byte) 0xB6, (byte) 0xD0, 0x68, 0x3E, (byte) 0x80,
            0x2F, 0x0C, (byte) 0xA9, (byte) 0xFE, 0x64, 0x53, 0x69, 0x7A};

    private static final class Kunci {
        byte[] berkas; // kunci enkripsi berkas 16 byte
        byte[] o;      // nilai /O 32 byte
        byte[] u;      // nilai /U 32 byte
        int izin;      // nilai /P
    }

    private static Kunci buatKunci(String kataSandi, byte[] idBerkas) {
        // Kata sandi pemilik disamakan dengan kata sandi pengguna.
        byte[] sandi = kataSandi.getBytes(StandardCharsets.ISO_8859_1);
        Kunci k = new Kunci();
        // Izin: cetak, salin teks, aksesibilitas, cetak mutu tinggi.
        k.izin = 0xFFFFE0C0 | (1 << 2) | (1 << 4) | (1 << 9) | (1 << 11);

        // /O (Algoritme 3.3 R3): MD5 kata sandi pemilik + 50 putaran,
        // RC4 atas kata sandi pengguna terbantal, 19 putaran kunci XOR i.
        byte[] ringkas = md5(bantal(sandi));
        for (int i = 0; i < 50; i++) ringkas = md5(ringkas);
        byte[] dataO = bantal(sandi);
        for (int i = 0; i <= 19; i++)
            dataO = rc4(xorKunci(ringkas, i), dataO);
        k.o = dataO;

        // Kunci berkas (Algoritme 3.2 R3).
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulis(bahan, bantal(sandi));
        tulis(bahan, k.o);
        tulis(bahan, new byte[]{(byte) k.izin, (byte) (k.izin >> 8),
                (byte) (k.izin >> 16), (byte) (k.izin >> 24)});
        tulis(bahan, idBerkas);
        byte[] kunciBerkas = md5(bahan.toByteArray());
        for (int i = 0; i < 50; i++)
            kunciBerkas = md5(Arrays.copyOf(kunciBerkas, 16));
        k.berkas = Arrays.copyOf(kunciBerkas, 16);

        // /U (Algoritme 3.5 R3): RC4 atas MD5(bantalan + ID), 19 putaran,
        // lalu 16 byte bantalan sembarang.
        ByteArrayOutputStream bahanU = new ByteArrayOutputStream();
        tulis(bahanU, BANTALAN);
        tulis(bahanU, idBerkas);
        byte[] dataU = md5(bahanU.toByteArray());
        for (int i = 0; i <= 19; i++)
            dataU = rc4(xorKunci(k.berkas, i), dataU);
        k.u = new byte[32];
        System.arraycopy(dataU, 0, k.u, 0, 16);
        System.arraycopy(BANTALAN, 0, k.u, 16, 16);
        return k;
    }

    /**
     * Enkripsi string/stream satu objek AES-128 (AESV2): kunci objek
     * Algoritme 3.1 ditambah "sAlT", IV acak 16 byte di depan data,
     * bantalan PKCS7. Dibaca kembali oleh MesinBerkas.dekripsiPdf.
     */
    private static byte[] enkripsiObjek(byte[] data, int nomorObjek, Kunci k) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulis(bahan, k.berkas);
        tulis(bahan, new byte[]{(byte) nomorObjek, (byte) (nomorObjek >> 8),
                (byte) (nomorObjek >> 16), 0, 0});
        tulis(bahan, "sAlT".getBytes(StandardCharsets.US_ASCII));
        byte[] kunciObjek = Arrays.copyOf(md5(bahan.toByteArray()), 16);
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(kunciObjek, "AES"), new IvParameterSpec(iv));
            byte[] terenkripsi = cipher.doFinal(data);
            ByteArrayOutputStream hasil = new ByteArrayOutputStream();
            tulis(hasil, iv);
            tulis(hasil, terenkripsi);
            return hasil.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] bantal(byte[] sandi) {
        byte[] hasil = new byte[32];
        int ambil = Math.min(32, sandi.length);
        System.arraycopy(sandi, 0, hasil, 0, ambil);
        if (ambil < 32)
            System.arraycopy(BANTALAN, 0, hasil, ambil, 32 - ambil);
        return hasil;
    }

    private static byte[] xorKunci(byte[] kunci, int nilai) {
        byte[] hasil = new byte[16];
        for (int i = 0; i < 16; i++) hasil[i] = (byte) (kunci[i] ^ nilai);
        return hasil;
    }

    /** RC4 ditulis sendiri. */
    private static byte[] rc4(byte[] kunci, byte[] data) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (kunci[i % kunci.length] & 0xFF)) & 0xFF;
            int t = s[i]; s[i] = s[j]; s[j] = t;
        }
        byte[] hasil = new byte[data.length];
        int a = 0, b = 0;
        for (int n = 0; n < data.length; n++) {
            a = (a + 1) & 0xFF;
            b = (b + s[a]) & 0xFF;
            int t = s[a]; s[a] = s[b]; s[b] = t;
            hasil[n] = (byte) (data[n] ^ s[(s[a] + s[b]) & 0xFF]);
        }
        return hasil;
    }

    private static byte[] md5(byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] idBerkas(List<Dokumen> daftar, Opsi o) {
        StringBuilder bahan = new StringBuilder();
        for (Dokumen d : daftar)
            bahan.append(d.judul).append('\n').append(d.teks).append('\n');
        bahan.append(o.penulis == null ? "" : o.penulis);
        return md5(bahan.toString().getBytes(StandardCharsets.UTF_8));
    }

    // ---------------- Pembantu byte ----------------

    /**
     * String literal PDF "(...)": escape kurung dan garis miring terbalik,
     * byte di luar ASCII tercetak ditulis oktal. Bila kunci ada, string
     * dienkripsi dulu dengan kunci objeknya.
     */
    private static byte[] stringPdf(String teks, int nomorObjek, Kunci kunci) {
        // Byte WinAnsi: euro menjadi 0x80, sisanya Latin-1.
        String bersihTeks = bersih(teks).replace('\n', ' ');
        byte[] mentah = new byte[bersihTeks.length()];
        for (int i = 0; i < bersihTeks.length(); i++) {
            char ch = bersihTeks.charAt(i);
            mentah[i] = (byte) (ch == '\u20AC' ? 0x80 : ch & 0xFF);
        }
        if (kunci != null) mentah = enkripsiObjek(mentah, nomorObjek, kunci);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write('(');
        for (byte nilai : mentah) {
            int v = nilai & 0xFF;
            if (v == '(' || v == ')' || v == '\\') {
                b.write('\\');
                b.write(v);
            } else if (v < 32 || v > 126) {
                tulis(b, ascii(String.format(Locale.US, "\\%03o", v)));
            } else {
                b.write(v);
            }
        }
        b.write(')');
        return b.toByteArray();
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static void tulis(ByteArrayOutputStream o, byte[] b) {
        try {
            o.write(b);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte nilai : b)
            s.append(String.format(Locale.US, "%02X", nilai & 0xFF));
        return s.toString();
    }

    private static String fmt(double v) {
        String s = String.format(Locale.US, "%.2f", v);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return s.equals("-0") ? "0" : s;
    }
}
