package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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
 * tanda air teks diagonal besar abu-abu di tiap halaman, dan kata sandi
 * PDF Standard Security V2 R3 RC4 128-bit (O/U/P, kunci berkas, enkripsi
 * string dan stream per objek; RC4 ditulis sendiri, MD5 dari MessageDigest
 * bawaan Java).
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
        String teks; double x, y, ukuran, tw; boolean judul;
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
        if (k.equalsIgnoreCase("A5")) { w = 420; h = 595; }
        else if (k.equalsIgnoreCase("Letter")) { w = 612; h = 792; }
        else if (k.equalsIgnoreCase("Legal")) { w = 612; h = 1008; }
        else { w = 595; h = 842; } // A4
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

    private static List<Halaman> susunHalaman(List<Dokumen> daftar, Opsi o) {
        double[] kertas = ukuranKertasPt(o);
        double lebarKertas = kertas[0], tinggiKertas = kertas[1];
        double margin = marginPt(o);
        double lebarIsi = lebarKertas - 2 * margin;
        double ukuran = ukuranHuruf(o);
        double tinggiBaris = ukuran * spasiBaris(o);
        String perataan = o.perataan == null ? "Kiri" : o.perataan.trim();

        List<Halaman> semua = new ArrayList<>();
        for (Dokumen dok : daftar) {
            Halaman kini = new Halaman();
            semua.add(kini);
            double y = tinggiKertas - margin;

            if (o.judulKepala && !bersih(dok.judul).trim().isEmpty()) {
                double ukuranJudul = ukuran + 5;
                List<BarisMentah> barisJudul = bungkus(bersih(dok.judul).trim(),
                        lebarIsi, o, ukuranJudul, true);
                for (int i = 0; i < barisJudul.size(); i++) {
                    y -= (i == 0 ? ukuranJudul : ukuranJudul * 1.25);
                    Baris b = new Baris();
                    b.teks = barisJudul.get(i).teks;
                    b.ukuran = ukuranJudul;
                    b.judul = true;
                    b.y = y;
                    b.x = margin + Math.max(0,
                            (lebarIsi - lebarTeks(b.teks, ukuranJudul, o, true)) / 2);
                    kini.baris.add(b);
                }
                y -= ukuran * 1.2;
            }

            List<BarisMentah> barisIsi = bungkus(bersih(dok.teks), lebarIsi, o, ukuran, o.tebal);
            for (BarisMentah bm : barisIsi) {
                if (y - tinggiBaris < margin + ukuran * 0.25) {
                    kini = new Halaman();
                    semua.add(kini);
                    y = tinggiKertas - margin;
                }
                y -= tinggiBaris;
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
                        if (spasi > 0 && lebar < lebarIsi)
                            b.tw = Math.min((lebarIsi - lebar) / spasi, ukuran * 0.8);
                    }
                }
                kini.baris.add(b);
            }
        }
        return semua;
    }

    /** Bungkus teks per kata sesuai lebar; kata terlalu panjang dipotong per huruf. */
    private static List<BarisMentah> bungkus(String teks, double lebarMaks, Opsi o,
                                             double ukuran, boolean tebal) {
        double batas = lebarMaks * 0.99;
        List<BarisMentah> hasil = new ArrayList<>();
        String[] paragraf = teks.split("\n", -1);
        for (String p : paragraf) {
            String rata = p.replace('\t', ' ').trim().replaceAll(" +", " ");
            if (rata.isEmpty()) {
                BarisMentah kosong = new BarisMentah();
                kosong.teks = "";
                kosong.akhirParagraf = true;
                hasil.add(kosong);
                continue;
            }
            String kini = "";
            for (String kata : rata.split(" ")) {
                String calon = kini.isEmpty() ? kata : kini + " " + kata;
                if (lebarTeks(calon, ukuran, o, tebal) <= batas) {
                    kini = calon;
                    continue;
                }
                if (!kini.isEmpty()) {
                    hasil.add(barisMentah(kini, false));
                    kini = "";
                }
                while (lebarTeks(kata, ukuran, o, tebal) > batas && kata.length() > 1) {
                    int potong = kata.length() - 1;
                    while (potong > 1
                            && lebarTeks(kata.substring(0, potong), ukuran, o, tebal) > batas)
                        potong--;
                    hasil.add(barisMentah(kata.substring(0, potong), false));
                    kata = kata.substring(potong);
                }
                kini = kata;
            }
            hasil.add(barisMentah(kini, true));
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
        if (tebal) lebar *= 1.02;
        return lebar;
    }

    /** Lebar relatif per huruf, perkiraan metrik Helvetica. */
    private static double faktorHuruf(char c) {
        switch (c) {
            case ' ': case 'i': case 'j': case 'l': case 'f': case 't':
            case '.': case ',': case ':': case ';': case '\'': case '!':
            case 'I': return 0.278;
            case '|': return 0.260;
            case 'r': case '(': case ')': case '[': case ']': case '-':
            case '{': case '}': return 0.333;
            case '"': return 0.355;
            case 'J': return 0.500;
            case 'm': return 0.833;
            case 'w': return 0.722;
            case 'M': return 0.833;
            case 'W': return 0.944;
            case '@': return 0.975;
            case '%': return 0.889;
            default:
                if (c >= '0' && c <= '9') return 0.556;
                if (c >= 'A' && c <= 'Z') return 0.667;
                return 0.528;
        }
    }

    /**
     * Teks Indonesia aman Latin-1 (WinAnsi): tanda baca pintar dijadikan
     * ASCII, huruf di luar Latin-1 menjadi '?', baris baru dipertahankan.
     */
    private static String bersih(String s) {
        if (s == null) return "";
        StringBuilder o = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\r': break;
                case '\n': case '\t': o.append(c); break;
                case '\u2018': case '\u2019': case '`': o.append('\''); break;
                case '\u201C': case '\u201D': o.append('"'); break;
                case '\u2013': case '\u2014': case '\u2022': o.append('-'); break;
                case '\u2026': o.append("..."); break;
                case '\u00A0': o.append(' '); break;
                default:
                    if (c < 32) o.append(' ');
                    else if (c <= 126 || (c >= 160 && c <= 255)) o.append(c);
                    else o.append('?');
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
        // 5 info/metadata, 6 encrypt (bila bersandi), lalu per halaman
        // page + content.
        int objekPertamaHalaman = bersandi ? 7 : 6;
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

        objek.add(objekInfo(daftar, o, kunci));
        if (bersandi)
            objek.add(ascii("<< /Filter /Standard /V 2 /R 3 /Length 128 /P "
                    + kunci.izin + " /O <" + hex(kunci.o) + "> /U <"
                    + hex(kunci.u) + "> >>"));

        for (int h = 0; h < halaman.size(); h++) {
            int idIsi = objekPertamaHalaman + h * 2 + 1;
            objek.add(ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "
                    + fmt(lebarKertas) + " " + fmt(tinggiKertas)
                    + "] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >>"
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
            .append(" /Root 1 0 R /Info 5 0 R");
        if (bersandi) ekor.append(" /Encrypt 6 0 R");
        ekor.append(" /ID [<").append(hex(idBerkas)).append("><")
            .append(hex(idBerkas)).append(">] >>\nstartxref\n")
            .append(xref).append("\n%%EOF");
        tulis(pdf, ascii(ekor.toString()));
        return pdf.toByteArray();
    }

    private static byte[] objekInfo(List<Dokumen> daftar, Opsi o, Kunci kunci) {
        String judul = bersih(daftar.get(0).judul).trim();
        if (judul.isEmpty()) judul = "Dokumen";
        String penulis = o.penulis == null ? "" : bersih(o.penulis).trim();
        String tanggal = tanggalPdf();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        tulis(b, ascii("<< /Title "));
        tulis(b, stringPdf(judul, 5, kunci));
        if (!penulis.isEmpty()) {
            tulis(b, ascii(" /Author "));
            tulis(b, stringPdf(penulis, 5, kunci));
        }
        tulis(b, ascii(" /Creator "));
        tulis(b, stringPdf("PLA Manajer Mandiri", 5, kunci));
        tulis(b, ascii(" /Producer "));
        tulis(b, stringPdf("PLA Manajer Mandiri", 5, kunci));
        tulis(b, ascii(" /CreationDate "));
        tulis(b, stringPdf(tanggal, 5, kunci));
        tulis(b, ascii(" /ModDate "));
        tulis(b, stringPdf(tanggal, 5, kunci));
        tulis(b, ascii(" >>"));
        return b.toByteArray();
    }

    private static byte[] isiHalaman(Halaman halaman, int indeks, int total, Opsi o,
                                     double lebarKertas, double tinggiKertas,
                                     double margin) {
        ByteArrayOutputStream c = new ByteArrayOutputStream();

        String tandaAir = o.tandaAir == null ? ""
                : bersih(o.tandaAir).replace('\n', ' ').trim();
        if (!tandaAir.isEmpty()) {
            double ukuranAir = Math.min(90, Math.max(28,
                    (Math.hypot(lebarKertas, tinggiKertas) * 0.62)
                            / Math.max(1, lebarTeks(tandaAir, 1, o, true))));
            double lebarAir = lebarTeks(tandaAir, ukuranAir, o, true);
            double sudut = Math.toRadians(45);
            double cos = Math.cos(sudut), sin = Math.sin(sudut);
            double cx = lebarKertas / 2, cy = tinggiKertas / 2;
            double tx = cx - (lebarAir / 2 * cos - ukuranAir * 0.35 * sin);
            double ty = cy - (lebarAir / 2 * sin + ukuranAir * 0.35 * cos);
            tulis(c, ascii("q 0.82 g BT /F2 " + fmt(ukuranAir) + " Tf "
                    + fmt(cos) + " " + fmt(sin) + " " + fmt(-sin) + " " + fmt(cos)
                    + " " + fmt(tx) + " " + fmt(ty) + " Tm "));
            tulis(c, stringPdf(tandaAir, 0, null));
            tulis(c, ascii(" Tj ET Q\n"));
        }

        tulis(c, ascii("0 g\n"));
        for (Baris b : halaman.baris) {
            tulis(c, ascii("BT /" + (b.judul ? "F2" : "F1") + " " + fmt(b.ukuran)
                    + " Tf " + fmt(b.tw) + " Tw 1 0 0 1 " + fmt(b.x) + " "
                    + fmt(b.y) + " Tm "));
            tulis(c, stringPdf(b.teks, 0, null));
            tulis(c, ascii(" Tj ET\n"));
        }

        if (o.nomorHalaman || o.tanggalKaki) {
            double ukuranKaki = Math.max(8, Math.min(12, ukuranHuruf(o) - 2));
            double yKaki = Math.max(18, margin * 0.45);
            if (o.tanggalKaki) {
                String tanggal = o.tanggalKakiTeks != null
                        && !o.tanggalKakiTeks.trim().isEmpty()
                        ? bersih(o.tanggalKakiTeks).trim() : tanggalIndonesia();
                tulis(c, ascii("BT /F1 " + fmt(ukuranKaki) + " Tf 0 Tw 1 0 0 1 "
                        + fmt(margin) + " " + fmt(yKaki) + " Tm "));
                tulis(c, stringPdf(tanggal, 0, null));
                tulis(c, ascii(" Tj ET\n"));
            }
            if (o.nomorHalaman) {
                String nomor = "Halaman " + (indeks + 1) + " dari " + total;
                double x = (lebarKertas
                        - lebarTeks(nomor, ukuranKaki, o, o.tebal)) / 2;
                tulis(c, ascii("BT /F1 " + fmt(ukuranKaki) + " Tf 0 Tw 1 0 0 1 "
                        + fmt(x) + " " + fmt(yKaki) + " Tm "));
                tulis(c, stringPdf(nomor, 0, null));
                tulis(c, ascii(" Tj ET\n"));
            }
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

    // ---------------- Kata sandi: Standard Security V2 R3 RC4 128-bit ----------------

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

    /** Enkripsi string/stream satu objek (Algoritme 3.1): kunci per objek. */
    private static byte[] enkripsiObjek(byte[] data, int nomorObjek, Kunci k) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulis(bahan, k.berkas);
        tulis(bahan, new byte[]{(byte) nomorObjek, (byte) (nomorObjek >> 8),
                (byte) (nomorObjek >> 16), 0, 0});
        byte[] kunciObjek = Arrays.copyOf(md5(bahan.toByteArray()), 16);
        return rc4(kunciObjek, data);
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
        byte[] mentah = bersih(teks).replace('\n', ' ')
                .getBytes(StandardCharsets.ISO_8859_1);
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
