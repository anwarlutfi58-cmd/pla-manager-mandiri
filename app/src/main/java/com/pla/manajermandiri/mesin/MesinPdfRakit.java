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

/** Bagian MesinPdf: merakit berkas PDF dan pintu masuk buatPdf.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdf, bukan kelas tersendiri. */
abstract class MesinPdfRakit extends MesinPdfSandi {

    /** Gabung banyak dokumen menjadi satu PDF; tiap dokumen mulai halaman baru. */
    public static byte[] buatPdf(List<Dokumen> dokumen, Opsi opsi) {
        Opsi o = opsi == null ? new Opsi() : opsi;
        List<Dokumen> daftar = new ArrayList<>();
        if (dokumen != null)
            for (Dokumen d : dokumen) if (d != null) daftar.add(d);
        if (daftar.isEmpty())
            throw new IllegalArgumentException(
                    "Tidak ada isi untuk diubah menjadi PDF.");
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
        if (daftar.isEmpty()) return 0;
        return susunHalaman(daftar, o).size();
    }

    // ---------------- Perakitan PDF ----------------

    static byte[] rakitPdf(List<Dokumen> daftar, List<Halaman> halaman, Opsi o) {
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

    static byte[] objekInfo(List<Dokumen> daftar, Opsi o, Kunci kunci) {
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

    static byte[] isiHalaman(Halaman halaman, int indeks, int total, Opsi o,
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
            tulis(c, ascii("q 0.85 g BT /F2 " + fmt(ukuranAir) + " Tf 0 Tw "
                    + fmt(cos) + " " + fmt(sin) + " " + fmt(-sin) + " " + fmt(cos)
                    + " " + fmt(tx) + " " + fmt(ty) + " Tm "));
            tulis(c, stringPdf(tandaAir, 0, null));
            tulis(c, ascii(" Tj ET Q\n"));
        }
        return c.toByteArray();
    }

    static String namaHuruf(Opsi o, boolean tebal, boolean miring) {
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

    static String tanggalIndonesia() {
        String[] bulan = {"Januari", "Februari", "Maret", "April", "Mei", "Juni",
                "Juli", "Agustus", "September", "Oktober", "November", "Desember"};
        LocalDate kini = LocalDate.now();
        return kini.getDayOfMonth() + " " + bulan[kini.getMonthValue() - 1]
                + " " + kini.getYear();
    }

    static String tanggalPdf() {
        ZonedDateTime kini = ZonedDateTime.now();
        int geserMenit = kini.getOffset().getTotalSeconds() / 60;
        char tanda = geserMenit < 0 ? '-' : '+';
        int mutlak = Math.abs(geserMenit);
        return String.format(Locale.US, "D:%04d%02d%02d%02d%02d%02d%c%02d'%02d'",
                kini.getYear(), kini.getMonthValue(), kini.getDayOfMonth(),
                kini.getHour(), kini.getMinute(), kini.getSecond(),
                tanda, mutlak / 60, mutlak % 60);
    }
}
