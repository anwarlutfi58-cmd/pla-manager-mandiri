package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bagian MesinPdfDekripsi: pintu masuk deteksi terkunci dan dekripsi PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdfDekripsi, bukan kelas tersendiri. */
abstract class MesinPdfDekripsiBuka extends MesinPdfDekripsiTulisUlang {

    /**
     * PDF terkunci sungguhan: trailer (atau kamus xref stream) memuat
     * /Encrypt yang menunjuk kamus enkripsi. Kata "/Encrypt" di dalam
     * isi stream/teks halaman tidak dihitung.
     */
    public static boolean pdfTerkunci(byte[] pdf) {
        if (pdf == null || pdf.length == 0) return false;
        try {
            Map<Integer, Objek> objek = parseObjek(pdf);
            return kamusEnkripsi(pdf, objek) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Buka kata sandi PDF: kembalikan byte PDF tanpa enkripsi yang
     * bisa digambar PdfRenderer dan diekstrak teksnya. PDF tanpa
     * enkripsi dikembalikan apa adanya. Kata sandi pengguna maupun
     * pemilik diterima (persis pembaca lama).
     *
     * @throws SandiSalahException bila kata sandi tidak cocok
     * @throws IOException bila berkas rusak / pengaman bukan Standard
     */
    public static byte[] dekripsiPdf(byte[] pdf, String kataSandi) throws IOException {
        if (pdf == null || pdf.length == 0)
            throw new IOException("Berkas PDF kosong.");
        Map<Integer, Objek> objek = parseObjek(pdf);
        String kamusEnc = kamusEnkripsi(pdf, objek);
        if (kamusEnc == null) return pdf;
        KonteksSandi ctx = bukaKunci(pdf, objek, kamusEnc,
                kataSandi == null ? "" : kataSandi);
        return tulisUlangTanpaEnkripsi(pdf, objek, ctx);
    }
}
