package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder Brotli (RFC 7932) tulisan sendiri dari nol, termasuk kamus
 * statis bawaan lengkap. Tanpa pustaka orang lain.
 *
 * Catatan penyandi 7z: 7-Zip 23.01 di mesin uji tidak mempunyai
 * penyandi Brotli untuk arsip .7z (daftar codec `7z i` tidak memuat
 * Brotli; `-m0=brotli` dan `-m0=br` ditolak E_INVALIDARG), jadi
 * belum ada id penyandi .7z yang bisa dicatat dari 7z tersebut.
 * Dekoder ini untuk aliran Brotli mentah (mis. .br atau isi berkas
 * yang dikompresi Brotli oleh alat lain).
 */
public final class MesinBrotli {

    private MesinBrotli() {
    }

    /**
     * Dekode satu aliran Brotli utuh secara streaming.
     *
     * @param masuk aliran terkompresi
     * @param ukuranMasuk batas byte yang boleh dibaca dari masuk,
     *        atau -1 bila tidak diketahui (pembaca boleh menampung
     *        sebagian byte berikutnya dari aliran)
     * @param ukuranKeluar ukuran hasil yang diharapkan, atau -1 bila
     *        tidak diketahui; bila diisi, hasil diperiksa cocok
     * @param keluar tujuan hasil; tidak ditutup oleh metode ini
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar) throws IOException {
        DekoderBrotli.dekode(masuk, ukuranMasuk, ukuranKeluar, keluar,
                true);
    }
}
