package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Uji TXT ke PDF berwatermark, gabung, kata sandi, dekripsi AES-128.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
/** Berkas ini hanya urutan uji PDF (jalankan); pembantu rakit PDF
 * mentah di UjiMesinPdfBantu. */
final class UjiMesinPdf extends UjiMesinPdfBantu {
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
        MesinPdf.Opsi opsiTanpaKepala = new MesinPdf.Opsi();
        opsiTanpaKepala.judulKepala = false;
        opsiTanpaKepala.nomorHalaman = false;
        String tanpaKepala = MesinBerkas.ekstrakTeksPdf(
                MesinPdf.buatPdfSatu("Judul Sembunyi", "Isi saja.",
                        opsiTanpaKepala));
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
        // ===== Nilai bawaan persis pengaturan lama (pdf_*) =====
        MesinPdf.Opsi bawaan = new MesinPdf.Opsi();
        cek(bawaan.ukuranKertas.equals("A4") && !bawaan.mendatar
                && bawaan.margin.equals("Sedang")
                && bawaan.perataan.equals("Kiri")
                && bawaan.jenisHuruf.equals("Biasa")
                && bawaan.ukuranHuruf == 12 && bawaan.spasiBaris == 1.4
                && bawaan.judulKepala && bawaan.nomorHalaman
                && !bawaan.tanggalKaki && bawaan.penulis.isEmpty()
                && bawaan.tandaAir.isEmpty() && bawaan.kataSandi.isEmpty(),
                "bawaan Opsi persis pdf_* lama");
        byte[] pdfBawaan = MesinPdf.buatPdfSatu("Judul Bawaan",
                "Isi dengan pengaturan bawaan.", bawaan);
        String teksBawaan = MesinBerkas.ekstrakTeksPdf(pdfBawaan);
        String mentahBawaan = new String(pdfBawaan, StandardCharsets.ISO_8859_1);
        cek(teksBawaan.contains("Judul Bawaan")
                && teksBawaan.contains("Isi dengan pengaturan bawaan")
                && teksBawaan.contains("Halaman 1 dari 1"),
                "PDF bawaan: kepala judul + isi + nomor kaki terbaca: "
                        + teksBawaan);
        cek(mentahBawaan.contains("/BaseFont /Helvetica")
                && mentahBawaan.contains("/BaseFont /Helvetica-Bold")
                && mentahBawaan.contains("/Title (Judul Bawaan)")
                && mentahBawaan.contains("/Author ()")
                && mentahBawaan.contains("/Creator (pla-Manager)")
                && mentahBawaan.contains("/Producer (pla-Manager)"),
                "metadata bawaan persis lama (penulis kosong tetap kosong)");

        // ===== TXT contoh panjang: buat lalu baca kembali =====
        StringBuilder txtContoh = new StringBuilder();
        for (int i = 1; i <= 120; i++)
            txtContoh.append("Baris ke-").append(i)
                    .append(" isi dokumen contoh untuk diuji.\n");
        java.util.List<MesinPdf.Dokumen> dokPanjang = java.util.Arrays.asList(
                new MesinPdf.Dokumen("Dokumen Panjang", txtContoh.toString()));
        byte[] pdfPanjang = MesinPdf.buatPdf(dokPanjang, new MesinPdf.Opsi());
        int halamanPanjang = MesinBerkas.jumlahHalamanPdf(pdfPanjang);
        java.util.List<String> halamanTeks =
                MesinBerkas.ekstrakTeksPdfPerHalaman(pdfPanjang);
        cek(halamanPanjang > 1
                && halamanPanjang == MesinPdf.hitungHalaman(
                        dokPanjang, new MesinPdf.Opsi())
                && halamanTeks.size() == halamanPanjang,
                "TXT panjang: hitung=jumlah=ekstrak per halaman="
                        + halamanPanjang);
        String semuaTeks = MesinBerkas.ekstrakTeksPdf(pdfPanjang);
        cek(semuaTeks.contains("Baris ke-1 ")
                && semuaTeks.contains("Baris ke-120 ")
                && halamanTeks.get(0).contains("Dokumen Panjang")
                && !halamanTeks.get(0).contains("Baris ke-120")
                && halamanTeks.get(halamanTeks.size() - 1)
                        .contains("Baris ke-120"),
                "TXT panjang terbaca kembali urut halaman pertama-terakhir");

        // ===== Kertas/orientasi/margin/huruf/spasi terukur =====
        MesinPdf.Opsi opsiLetter = new MesinPdf.Opsi();
        opsiLetter.ukuranKertas = "Letter";
        cek(new String(MesinPdf.buatPdfSatu("Letter", "Isi.", opsiLetter),
                StandardCharsets.ISO_8859_1)
                .contains("/MediaBox [0 0 612 792]"),
                "kertas Letter MediaBox 612x792");
        MesinPdf.Opsi opsiLegalF4 = new MesinPdf.Opsi();
        opsiLegalF4.ukuranKertas = "Legal/F4";
        cek(new String(MesinPdf.buatPdfSatu("F4", "Isi.", opsiLegalF4),
                StandardCharsets.ISO_8859_1)
                .contains("/MediaBox [0 0 612 936]"),
                "kertas Legal/F4 (nama dari layar) MediaBox 612x936");
        MesinPdf.Opsi opsiRebah = new MesinPdf.Opsi();
        opsiRebah.mendatar = true;
        cek(new String(MesinPdf.buatPdfSatu("Rebah", "Isi.", opsiRebah),
                StandardCharsets.ISO_8859_1)
                .contains("/MediaBox [0 0 841.89 595.28]"),
                "orientasi Rebah menukar lebar-tinggi A4");
        MesinPdf.Opsi opsiMarginKecil = new MesinPdf.Opsi();
        opsiMarginKecil.margin = "Kecil";
        MesinPdf.Opsi opsiMarginBesar = new MesinPdf.Opsi();
        opsiMarginBesar.margin = "Besar";
        cek(new String(MesinPdf.buatPdfSatu("M", "Isi margin.", opsiMarginKecil),
                StandardCharsets.ISO_8859_1).contains("1 0 0 1 36 ")
                && new String(MesinPdf.buatPdfSatu("M", "Isi margin.",
                        opsiMarginBesar), StandardCharsets.ISO_8859_1)
                        .contains("1 0 0 1 72 "),
                "margin Sempit x=36, Lebar x=72 terukur di aliran isi");
        StringBuilder txt180 = new StringBuilder();
        for (int i = 1; i <= 180; i++) txt180.append("Baris ").append(i).append("\n");
        java.util.List<MesinPdf.Dokumen> dok180 = java.util.Arrays.asList(
                new MesinPdf.Dokumen("M", txt180.toString()));
        MesinPdf.Opsi kecilTanpaKepala = new MesinPdf.Opsi();
        kecilTanpaKepala.margin = "Kecil";
        kecilTanpaKepala.judulKepala = false;
        kecilTanpaKepala.nomorHalaman = false;
        MesinPdf.Opsi besarTanpaKepala = new MesinPdf.Opsi();
        besarTanpaKepala.margin = "Besar";
        besarTanpaKepala.judulKepala = false;
        besarTanpaKepala.nomorHalaman = false;
        cek(MesinPdf.hitungHalaman(dok180, besarTanpaKepala)
                > MesinPdf.hitungHalaman(dok180, kecilTanpaKepala),
                "margin Lebar menghasilkan halaman lebih banyak dari Sempit");
        MesinPdf.Opsi huruf9 = new MesinPdf.Opsi();
        huruf9.ukuranHuruf = 9;
        MesinPdf.Opsi huruf20 = new MesinPdf.Opsi();
        huruf20.ukuranHuruf = 20;
        MesinPdf.Opsi spasi10 = new MesinPdf.Opsi();
        spasi10.spasiBaris = 1.0;
        MesinPdf.Opsi spasi20 = new MesinPdf.Opsi();
        spasi20.spasiBaris = 2.0;
        cek(MesinPdf.hitungHalaman(dok180, huruf20)
                > MesinPdf.hitungHalaman(dok180, huruf9)
                && MesinPdf.hitungHalaman(dok180, spasi20)
                > MesinPdf.hitungHalaman(dok180, spasi10),
                "ukuran huruf/spasi lebih besar = halaman lebih banyak");

        // ===== Kop/kaki/tanggal/watermark/rata/mono =====
        MesinPdf.Opsi opsiKaki = new MesinPdf.Opsi();
        opsiKaki.tanggalKaki = true;
        opsiKaki.tanggalKakiTeks = "18 Desember 2026";
        opsiKaki.tandaAir = "ARSIP";
        byte[] pdfKaki = MesinPdf.buatPdfSatu("Kop Dokumen",
                "Isi berkaki lengkap.", opsiKaki);
        String teksKaki = MesinBerkas.ekstrakTeksPdf(pdfKaki);
        String mentahKaki = new String(pdfKaki, StandardCharsets.ISO_8859_1);
        cek(teksKaki.contains("Kop Dokumen")
                && teksKaki.contains("18 Desember 2026")
                && teksKaki.contains("Halaman 1 dari 1")
                && teksKaki.contains("ARSIP"),
                "kop+kaki tanggal+nomor+watermark terbaca: " + teksKaki);
        cek(mentahKaki.substring(mentahKaki.indexOf("0.85 g"))
                .contains("Tf 0 Tw"),
                "watermark abu-abu 0,85 dengan Tw direset");
        MesinPdf.Opsi opsiRata = new MesinPdf.Opsi();
        opsiRata.perataan = "Rata";
        String paragraf = "Kata demi kata disusun menjadi paragraf yang "
                + "cukup panjang untuk dibungkus menjadi beberapa baris "
                + "di dalam halaman A4 dengan margin sedang bawaan.";
        String mentahRata = new String(MesinPdf.buatPdfSatu("Rata",
                paragraf + " " + paragraf, opsiRata),
                StandardCharsets.ISO_8859_1);
        cek(java.util.regex.Pattern.compile("Tf [1-9][0-9.]* Tw")
                .matcher(mentahRata).find(),
                "rata kanan-kiri menulis Tw positif");
        MesinPdf.Opsi opsiMono = new MesinPdf.Opsi();
        opsiMono.jenisHuruf = "Courier";
        String mentahMono = new String(MesinPdf.buatPdfSatu("Kode",
                "int x = 1;", opsiMono), StandardCharsets.ISO_8859_1);
        cek(mentahMono.contains("/BaseFont /Courier")
                && mentahMono.contains("/BaseFont /Courier-Bold"),
                "jenis Monospace = Courier + Courier-Bold");

        // ===== Gabung tiga TXT urut per halaman =====
        MesinPdf.Opsi opsiGabung3 = new MesinPdf.Opsi();
        opsiGabung3.kepalaBagian = true;
        opsiGabung3.judulDokumen = "Tiga Gabungan";
        byte[] pdfGabung3 = MesinPdf.buatPdf(java.util.Arrays.asList(
                new MesinPdf.Dokumen("Satu", "Isi pertama."),
                new MesinPdf.Dokumen("Dua", "Isi kedua."),
                new MesinPdf.Dokumen("Tiga", "Isi ketiga.")), opsiGabung3);
        java.util.List<String> gabung3 =
                MesinBerkas.ekstrakTeksPdfPerHalaman(pdfGabung3);
        cek(gabung3.size() == 3
                && gabung3.get(0).contains("Tiga Gabungan")
                && gabung3.get(0).contains("Isi pertama")
                && gabung3.get(1).contains("Isi kedua")
                && gabung3.get(2).contains("Isi ketiga")
                && gabung3.get(2).contains("Halaman 3 dari 3"),
                "gabung tiga TXT urut, tiap bagian halaman baru: " + gabung3);

        // ===== Kata sandi: izin persis lama, kosong ditolak =====
        cek(mentahSandi.contains("/P -4 "),
                "izin PDF bersandi /P -4 persis AccessPermission lama");
        boolean kosongDitolak = false;
        try {
            MesinBerkas.ekstrakTeksPdfPerHalaman(pdfSandi, "");
        } catch (MesinBerkas.SandiSalahException e) {
            kosongDitolak = true;
        }
        cek(kosongDitolak,
                "ekstrak sandi kosong pada PDF terkunci SandiSalahException");
        cek(MesinBerkas.ekstrakTeksPdf(pdfTerbuka).contains("Rahasia")
                && MesinBerkas.ekstrakTeksPdf(pdfTerbuka)
                        .contains("Halaman 1 dari 1"),
                "hasil dekripsi memuat kop judul + nomor kaki");

        // ===== Kosong/rusak/bungkus persis lama =====
        boolean kosongDilempar = false;
        try {
            MesinPdf.buatPdf(new java.util.ArrayList<>(), new MesinPdf.Opsi());
        } catch (IllegalArgumentException e) {
            kosongDilempar = true;
        }
        cek(kosongDilempar
                && MesinPdf.hitungHalaman(new java.util.ArrayList<>(),
                        new MesinPdf.Opsi()) == 0,
                "daftar dokumen kosong ditolak, bukan PDF kosong palsu");
        java.util.List<String> halamanKosong = MesinBerkas
                .ekstrakTeksPdfPerHalaman(MesinPdf.buatPdfSatu(
                        "Kosong", "", opsiTanpaKepala));
        cek(halamanKosong.size() == 1 && halamanKosong.get(0).isEmpty(),
                "PDF satu halaman tanpa teks: per halaman [kosong]");
        cek(MesinBerkas.ekstrakTeksPdfPerHalaman(
                "ini bukan pdf".getBytes(StandardCharsets.ISO_8859_1), "")
                .isEmpty()
                && MesinBerkas.jumlahHalamanPdf(
                        "ini bukan pdf".getBytes(StandardCharsets.ISO_8859_1)) == 0,
                "berkas bukan PDF: nol halaman, bukan teks sampah");
        String teksBungkus = MesinBerkas.ekstrakTeksPdf(
                MesinPdf.buatPdfSatu("Bungkus",
                        "    Halo    dunia   lagi  \n\nBaris    kedua",
                        opsiTanpaKepala));
        cek(teksBungkus.contains("Halo dunia lagi")
                && teksBungkus.contains("Baris kedua")
                && !teksBungkus.contains("    Halo"),
                "bungkus persis lama: pangkas + satu spasi: " + teksBungkus);
        String teksSederhana = MesinBerkas.ekstrakTeksPdf(
                MesinBerkas.teksKePdf("Judul Sederhana", "Isi sederhana."));
        cek(teksSederhana.contains("Judul Sederhana")
                && teksSederhana.contains("Isi sederhana")
                && teksSederhana.contains("Halaman 1 dari 1"),
                "teksKePdf sama dengan layar TXT ke PDF: " + teksSederhana);

        // ===== Pembaca: XObject/ActualText/celah Tm/LZW/ASCII85 =====
        byte[] pdfXObject = pdfUji(
                "q /Fm1 Do Q",
                " /XObject << /Fm1 6 0 R >>",
                aliranUji("<< /Type /XObject /Subtype /Form"
                        + " /BBox [0 0 612 792]"
                        + " /Resources << /Font << /F1 5 0 R >> >>",
                        bUji("BT /F1 12 Tf 72 720 Td"
                                + " (Teks dari XObject) Tj ET")));
        cek(MesinBerkas.ekstrakTeksPdf(pdfXObject)
                .contains("Teks dari XObject"),
                "Baca Teks membaca Form XObject (Do)");
        byte[] pdfAktual = pdfUji(
                "BT /F1 12 Tf 72 720 Td /Span"
                        + " << /ActualText (teks asli) >> BDC"
                        + " (xyz) Tj EMC ET", "", null);
        String teksAktual = MesinBerkas.ekstrakTeksPdf(pdfAktual);
        cek(teksAktual.contains("teks asli") && !teksAktual.contains("xyz"),
                "ActualText dibaca, glif asli ditekan: " + teksAktual);
        byte[] pdfCelah = pdfUji(
                "BT /F1 12 Tf 1 0 0 1 72 720 Tm (Halo) Tj"
                        + " 1 0 0 1 220 720 Tm (dunia) Tj ET", "", null);
        cek(MesinBerkas.ekstrakTeksPdf(pdfCelah).contains("Halo dunia"),
                "celah Tm sebaris menjadi spasi, kata tidak lengket");
        byte[] pdfLzw = pdfUjiAliran(
                aliranUji("<< /Filter /LZWDecode", hexKeByte(
                        "80108a820179186220188c84054330806f0a878c21664100"
                        + "a09061361bc404c2d15c40643a9b8d261101a2311a934664"
                        + "b2714c2cd42022952020")), "");
        cek(MesinBerkas.ekstrakTeksPdf(pdfLzw)
                .contains("Halo LZW dunia halo halo halo"),
                "aliran LZWDecode terbaca");
        byte[] pdfA85 = pdfUjiAliran(
                aliranUji("<< /Filter /ASCII85Decode", hexKeByte(
                        "3c7e363c23275c375051233f312a42502e2b3f292575325f"
                        + "6d27303c2b492b2238373f3d512b402f706e3850286d21"
                        + "2b436f5634426a6947353c2c2a4f453b757e3e")), "");
        cek(MesinBerkas.ekstrakTeksPdf(pdfA85)
                .contains("Halo ASCII85 dunia"),
                "aliran ASCII85Decode terbaca (aksara < > data utuh)");
        // Halaman bersama: objek halaman sama dua kali di Kids.
        byte[] pdfBersama = rakitUji(new byte[][]{
                bUji("<< /Type /Catalog /Pages 2 0 R >>"),
                bUji("<< /Type /Pages /Kids [3 0 R 3 0 R] /Count 2 >>"),
                bUji("<< /Type /Page /Parent 2 0 R"
                        + " /MediaBox [0 0 612 792]"
                        + " /Resources << /Font << /F1 5 0 R >> >>"
                        + " /Contents 4 0 R >>"),
                aliranUji("<<", bUji(
                        "BT /F1 12 Tf 72 720 Td (Halaman bersama) Tj ET")),
                bUji("<< /Type /Font /Subtype /Type1"
                        + " /BaseFont /Helvetica"
                        + " /Encoding /WinAnsiEncoding >>")});
        java.util.List<String> bersama =
                MesinBerkas.ekstrakTeksPdfPerHalaman(pdfBersama);
        cek(MesinBerkas.jumlahHalamanPdf(pdfBersama) == 2
                && bersama.size() == 2
                && bersama.get(0).contains("Halaman bersama")
                && bersama.get(1).contains("Halaman bersama"),
                "objek halaman bersama dihitung dua halaman");

    }
}
