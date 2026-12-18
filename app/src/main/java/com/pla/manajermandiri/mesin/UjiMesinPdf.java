package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Uji TXT ke PDF berwatermark, gabung, kata sandi, dekripsi AES-128.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinPdf extends UjiMesin {
    private UjiMesinPdf() {}
    static void jalankan() throws Exception {
        // TXT ke PDF berwatermark + gabung + kata sandi
        MesinPdf.Opsi opsiPdf = new MesinPdf.Opsi();
        opsiPdf.tandaAir = "PIJAT LUTFI ANWAR";
        opsiPdf.nomorHalaman = true;
        opsiPdf.penulis = "Lutfi Anwar";
        byte[] pdfWm = MesinPdf.buatPdfSatu("Daftar Harga", "Pijat satu jam enam puluh ribu.", opsiPdf);
        String mentahPdf = new String(pdfWm, StandardCharsets.ISO_8859_1);
        cek(mentahPdf.contains("(PIJAT LUTFI ANWAR) Tj"), "tanda air diagonal tertulis");
        cek(mentahPdf.contains("(Halaman 1 dari 1)"), "footer Halaman X dari Y");
        cek(mentahPdf.contains("Lutfi Anwar"), "metadata penulis tertulis");
        java.util.List<MesinPdf.Dokumen> duaDok = java.util.Arrays.asList(
                new MesinPdf.Dokumen("Satu", "Isi dokumen satu."),
                new MesinPdf.Dokumen("Dua", "Isi dokumen dua."));
        cek(MesinPdf.hitungHalaman(duaDok, opsiPdf) == 2, "gabung dua dokumen dua halaman");
        MesinPdf.Opsi opsiSandi = new MesinPdf.Opsi();
        opsiSandi.kataSandi = "rahasia123";
        byte[] pdfSandi = MesinPdf.buatPdfSatu("Rahasia", "Isi rahasia.", opsiSandi);
        String mentahSandi = new String(pdfSandi, StandardCharsets.ISO_8859_1);
        cek(mentahSandi.contains("/Encrypt") && !mentahSandi.contains("Isi rahasia"),
                "PDF kata sandi terenkripsi, isi tidak terbaca mentah");
        cek(mentahSandi.contains("/V 4 /R 4 /Length 128")
                && mentahSandi.contains("/CFM /AESV2"),
                "PDF kata sandi Standard V4 R4 AES-128 AESV2");
        // Legal/F4 persis lama 612x936; A4 595,28x841,89
        MesinPdf.Opsi opsiLegal = new MesinPdf.Opsi();
        opsiLegal.ukuranKertas = "Legal";
        String mentahLegal = new String(
                MesinPdf.buatPdfSatu("Legal", "Isi legal.", opsiLegal),
                StandardCharsets.ISO_8859_1);
        cek(mentahLegal.contains("/MediaBox [0 0 612 936]"),
                "kertas Legal MediaBox 612x936");
        cek(new String(pdfWm, StandardCharsets.ISO_8859_1)
                .contains("/MediaBox [0 0 595.28 841.89]"),
                "kertas A4 MediaBox 595.28x841.89");
        // Kepala gabungan: judul dokumen + kepala tiap bagian,
        // tiap bagian halaman baru, ekstrak per halaman terpisah.
        MesinPdf.Opsi opsiGabung = new MesinPdf.Opsi();
        opsiGabung.judulKepala = true;
        opsiGabung.kepalaBagian = true;
        opsiGabung.judulDokumen = "Gabungan Uji";
        java.util.List<MesinPdf.Dokumen> bagian = java.util.Arrays.asList(
                new MesinPdf.Dokumen("Bagian Satu", "Isi bagian pertama."),
                new MesinPdf.Dokumen("Bagian Dua", "Isi bagian kedua."));
        byte[] pdfGabung = MesinPdf.buatPdf(bagian, opsiGabung);
        cek(MesinPdf.hitungHalaman(bagian, opsiGabung) == 2
                && MesinBerkas.jumlahHalamanPdf(pdfGabung) == 2,
                "gabungan kepala bagian dua halaman");
        java.util.List<String> perHalaman =
                MesinBerkas.ekstrakTeksPdfPerHalaman(pdfGabung);
        cek(perHalaman.size() == 2
                && perHalaman.get(0).contains("Gabungan Uji")
                && perHalaman.get(0).contains("Bagian Satu")
                && perHalaman.get(0).contains("Isi bagian pertama")
                && !perHalaman.get(0).contains("Bagian Dua")
                && perHalaman.get(1).contains("Bagian Dua")
                && perHalaman.get(1).contains("Isi bagian kedua")
                && !perHalaman.get(1).contains("Bagian Satu"),
                "ekstrak per halaman gabungan terpisah: " + perHalaman);
        // Tanpa kepala: judul tidak dicetak sebagai isi.
        String tanpaKepala = MesinBerkas.ekstrakTeksPdf(
                MesinPdf.buatPdfSatu("Judul Sembunyi", "Isi saja.",
                        new MesinPdf.Opsi()));
        cek(tanpaKepala.contains("Isi saja")
                && !tanpaKepala.contains("Judul Sembunyi"),
                "tanpa judulKepala judul tidak dicetak");
        // Dekripsi AES-128 MesinBerkas: sandi benar membuka, salah ditolak.
        cek(MesinBerkas.pdfTerkunci(pdfSandi), "PDF sandi terdeteksi terkunci");
        byte[] pdfTerbuka = MesinBerkas.dekripsiPdf(pdfSandi, "rahasia123");
        cek(!MesinBerkas.pdfTerkunci(pdfTerbuka)
                && MesinBerkas.ekstrakTeksPdf(pdfTerbuka).contains("Isi rahasia"),
                "dekripsi sandi benar membuka isi");
        cek(MesinBerkas.ekstrakTeksPdf(pdfSandi, "rahasia123")
                .contains("Isi rahasia")
                && MesinBerkas.jumlahHalamanPdf(pdfSandi, "rahasia123") == 1,
                "ekstrak langsung dengan sandi benar");
        java.util.List<String> halamanSandi =
                MesinBerkas.ekstrakTeksPdfPerHalaman(pdfSandi, "rahasia123");
        cek(halamanSandi.size() == 1
                && halamanSandi.get(0).contains("Isi rahasia"),
                "ekstrak per halaman dengan sandi benar");
        boolean sandiSalahDitolak = false;
        try {
            MesinBerkas.dekripsiPdf(pdfSandi, "salah123");
        } catch (MesinBerkas.SandiSalahException e) {
            sandiSalahDitolak = true;
        }
        cek(sandiSalahDitolak, "dekripsi sandi salah SandiSalahException");
        cek(MesinBerkas.jumlahHalamanPdf(pdfSandi, "salah123") == 0
                && MesinBerkas.ekstrakTeksPdf(pdfSandi).isEmpty(),
                "sandi salah/kosong tidak membocorkan isi");
    }
}
