package com.pla.manajermandiri.mesin;

/**
 * PDF tulis sederhana (teks ke PDF) untuk pemanggil lama. Isinya
 * MesinPdf yang sama dengan layar PLA TXT ke PDF — nilai bawaan
 * persis pengaturan lama (A4 tegak, margin Sedang, huruf Biasa
 * 12 poin, spasi 1,4, judul sebagai kepala halaman pertama, nomor
 * halaman di kaki) — bukan penulis kasar terpisah, supaya hasil
 * dari jalur mana pun sama persis pla-Manager lama.
 */
public final class MesinPdfTulis {
    private MesinPdfTulis() {}

    public static byte[] teksKePdf(String judul, String teks) {
        MesinPdf.Opsi opsi = new MesinPdf.Opsi();
        opsi.judulDokumen = judul == null ? "" : judul;
        return MesinPdf.buatPdfSatu(judul, teks, opsi);
    }
}
