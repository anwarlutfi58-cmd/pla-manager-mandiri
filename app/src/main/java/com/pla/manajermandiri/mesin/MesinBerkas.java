package com.pla.manajermandiri.mesin;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Mesin berkas murni buatan sendiri: fasad tipis.
 * Isi tiap alat di MesinWav, MesinPdfTulis, MesinPdfDekripsi,
 * MesinPdfTeks, MesinZip, MesinFotoPiksel (fondasi PDF di MesinPdfDasar).
 * Tipe Wav dan SandiSalahException tetap di sini supaya pemanggil
 * lama tidak berubah. */
public final class MesinBerkas {
    private MesinBerkas() {}
    /** Teruskan ke MesinWav. */
    public static byte[] tulisWav(float[] pcmStereo, int fs, int bit) {
        return MesinWav.tulisWav(pcmStereo, fs, bit);
    }

    public static final class Wav { public float[] pcm; public int fs; public int kanal; }

    /** Teruskan ke MesinWav. */
    public static Wav bacaWav(byte[] b) throws IOException {
        return MesinWav.bacaWav(b);
    }

    /** Teruskan ke MesinPdfTulis. */
    public static byte[] teksKePdf(String judul, String teks) {
        return MesinPdfTulis.teksKePdf(judul, teks);
    }

    // =====================================================================
    // PDF: struktur, kata sandi (Standard Security), ekstraksi teks
    // =====================================================================

    /** Kata sandi yang diberikan tidak membuka PDF ini. */
    public static final class SandiSalahException extends IOException {
        public SandiSalahException(String pesan) { super(pesan); }
    }

    /** Teruskan ke MesinPdfDekripsi. */
    public static boolean pdfTerkunci(byte[] pdf) {
        return MesinPdfDekripsi.pdfTerkunci(pdf);
    }

    /** Teruskan ke MesinPdfDekripsi. */
    public static byte[] dekripsiPdf(byte[] pdf, String kataSandi) throws IOException {
        return MesinPdfDekripsi.dekripsiPdf(pdf, kataSandi);
    }

    /** Teruskan ke MesinPdfTeks. */
    public static String ekstrakTeksPdf(byte[] pdf) {
        return MesinPdfTeks.ekstrakTeksPdf(pdf);
    }

    /** Teruskan ke MesinPdfTeks. */
    public static String ekstrakTeksPdf(byte[] pdf, String kataSandi) throws IOException {
        return MesinPdfTeks.ekstrakTeksPdf(pdf, kataSandi);
    }

    /** Teruskan ke MesinPdfTeks. */
    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf) {
        return MesinPdfTeks.ekstrakTeksPdfPerHalaman(pdf);
    }

    /** Teruskan ke MesinPdfTeks. */
    public static List<String> ekstrakTeksPdfPerHalaman(byte[] pdf, String kataSandi) throws IOException {
        return MesinPdfTeks.ekstrakTeksPdfPerHalaman(pdf, kataSandi);
    }

    /** Teruskan ke MesinPdfTeks. */
    public static int jumlahHalamanPdf(byte[] pdf) {
        return MesinPdfTeks.jumlahHalamanPdf(pdf);
    }

    /** Teruskan ke MesinPdfTeks. */
    public static int jumlahHalamanPdf(byte[] pdf, String kataSandi) {
        return MesinPdfTeks.jumlahHalamanPdf(pdf, kataSandi);
    }

    /** Teruskan ke MesinZip. */
    public static void kompresZip(File sumber, File tujuan) throws IOException {
        MesinZip.kompresZip(sumber, tujuan);
    }

    /** Teruskan ke MesinZip. */
    public static int ekstrakZip(File zip, File folderTujuan) throws IOException {
        return MesinZip.ekstrakZip(zip, folderTujuan);
    }

    /** Teruskan ke MesinFotoPiksel. */
    public static int[] terangKontras(int[] px, double terang, double kontras) {
        return MesinFotoPiksel.terangKontras(px, terang, kontras);
    }

    /** Teruskan ke MesinFotoPiksel. */
    public static int[] putar90(int[] px, int w, int h) {
        return MesinFotoPiksel.putar90(px, w, h);
    }

    /** Teruskan ke MesinFotoPiksel. */
    public static int[] potongTengah(int[] px, int w, int h, double persen) {
        return MesinFotoPiksel.potongTengah(px, w, h, persen);
    }

    /** Teruskan ke MesinFotoPiksel. */
    public static int[] ubahUkuran(int[] px, int w, int h, int nw, int nh) {
        return MesinFotoPiksel.ubahUkuran(px, w, h, nw, nh);
    }
}
