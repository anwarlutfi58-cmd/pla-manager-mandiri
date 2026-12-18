package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Pembantu rakit PDF mentah untuk uji pembaca di UjiMesinPdf.
 * Ubah pembantu uji PDF hanya di berkas ini.
 * Kelas induk UjiMesinPdf, bukan kelas tersendiri. */
abstract class UjiMesinPdfBantu extends UjiMesin {
    // ===== Pembantu PDF mentah untuk uji pembaca =====
    static byte[] bUji(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    static byte[] sambungUji(byte[]... bagian) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : bagian) o.write(b, 0, b.length);
        return o.toByteArray();
    }

    /** Badan objek aliran: kamus (tanpa >> penutup) + isi. */
    static byte[] aliranUji(String kamusTanpaTutup, byte[] isi) {
        return sambungUji(
                bUji(kamusTanpaTutup + " /Length " + isi.length
                        + " >>\nstream\n"),
                isi, bUji("\nendstream"));
    }

    static byte[] rakitUji(byte[][] objek) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] kepala = bUji("%PDF-1.4\n");
        o.write(kepala, 0, kepala.length);
        for (int i = 0; i < objek.length; i++) {
            byte[] awal = bUji((i + 1) + " 0 obj\n");
            o.write(awal, 0, awal.length);
            o.write(objek[i], 0, objek[i].length);
            byte[] akhir = bUji("\nendobj\n");
            o.write(akhir, 0, akhir.length);
        }
        byte[] ekor = bUji("trailer\n<< /Size " + (objek.length + 1)
                + " /Root 1 0 R >>\n%%EOF");
        o.write(ekor, 0, ekor.length);
        return o.toByteArray();
    }

    /** PDF satu halaman: isi aliran teks + sumber tambahan + objek 6. */
    static byte[] pdfUji(String isi, String sumberTambahan,
                                 byte[] objek6) {
        return pdfUjiAliran(aliranUji("<<", bUji(isi)), sumberTambahan, objek6);
    }

    static byte[] pdfUjiAliran(byte[] aliranIsi, String sumberTambahan) {
        return pdfUjiAliran(aliranIsi, sumberTambahan, null);
    }

    static byte[] pdfUjiAliran(byte[] aliranIsi, String sumberTambahan,
                                       byte[] objek6) {
        java.util.List<byte[]> objek = new java.util.ArrayList<>();
        objek.add(bUji("<< /Type /Catalog /Pages 2 0 R >>"));
        objek.add(bUji("<< /Type /Pages /Kids [3 0 R] /Count 1 >>"));
        objek.add(bUji("<< /Type /Page /Parent 2 0 R"
                + " /MediaBox [0 0 612 792]"
                + " /Resources << /Font << /F1 5 0 R >>"
                + sumberTambahan + " >> /Contents 4 0 R >>"));
        objek.add(aliranIsi);
        objek.add(bUji("<< /Type /Font /Subtype /Type1"
                + " /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"));
        if (objek6 != null) objek.add(objek6);
        return rakitUji(objek.toArray(new byte[0][]));
    }

}
