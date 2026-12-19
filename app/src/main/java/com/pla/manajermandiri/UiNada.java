package com.pla.manajermandiri;

import android.app.Activity;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.*;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.util.Locale;

/** Bagian nada Ui: nada selesai berbeda-beda per aktivitas
 * (melodinya di mesin/MesinSuara; jenis UMUM persis
 * CompletionSound lama). Saklarnya tetap satu, prefs nada_selesai.
 * Ubah pemutaran nada selesai hanya di berkas ini.
 * Kelas induk Ui, bukan kelas tersendiri. */
abstract class UiNada extends UiPindai {
    // ===== Nada selesai per aktivitas =====
    // Lewat MediaPlayer (jalur MEDIA, volume media) dari berkas WAV
    // cache pla_selesai_v3_<jenis>.wav; bunyi baru MEMOTONG bunyi
    // lama yang masih berbunyi. Bukan AudioTrack
    // USAGE_ASSISTANCE_SONIFICATION. Saklar tetap satu untuk semua
    // jenis: prefs nada_selesai.

    // Jenis nada, diteruskan dari MesinSuara supaya pemanggil cukup
    // menulis Ui.NADA_SALIN dan seterusnya.
    public static final String NADA_UMUM =
            com.pla.manajermandiri.mesin.MesinSuara.UMUM;
    public static final String NADA_SALIN =
            com.pla.manajermandiri.mesin.MesinSuara.SALIN;
    public static final String NADA_PINDAH =
            com.pla.manajermandiri.mesin.MesinSuara.PINDAH;
    public static final String NADA_GANTI_NAMA =
            com.pla.manajermandiri.mesin.MesinSuara.GANTI_NAMA;
    public static final String NADA_HAPUS =
            com.pla.manajermandiri.mesin.MesinSuara.HAPUS;
    public static final String NADA_KIRIM =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM;
    public static final String NADA_BUAT =
            com.pla.manajermandiri.mesin.MesinSuara.BUAT;
    public static final String NADA_EKSTRAK =
            com.pla.manajermandiri.mesin.MesinSuara.EKSTRAK;
    public static final String NADA_ZIP =
            com.pla.manajermandiri.mesin.MesinSuara.ZIP;
    public static final String NADA_EDITOR_AUDIO =
            com.pla.manajermandiri.mesin.MesinSuara.EDITOR_AUDIO;
    public static final String NADA_EDITOR_FOTO =
            com.pla.manajermandiri.mesin.MesinSuara.EDITOR_FOTO;
    public static final String NADA_EDITOR_VIDEO =
            com.pla.manajermandiri.mesin.MesinSuara.EDITOR_VIDEO;
    public static final String NADA_PDF =
            com.pla.manajermandiri.mesin.MesinSuara.PDF;
    public static final String NADA_SEGARKAN =
            com.pla.manajermandiri.mesin.MesinSuara.SEGARKAN;
    public static final String NADA_PEMISAH =
            com.pla.manajermandiri.mesin.MesinSuara.PEMISAH;
    public static final String NADA_APLIKASI =
            com.pla.manajermandiri.mesin.MesinSuara.APLIKASI;
    public static final String NADA_SAMPAH =
            com.pla.manajermandiri.mesin.MesinSuara.SAMPAH;
    public static final String NADA_REPO_UNDUH =
            com.pla.manajermandiri.mesin.MesinSuara.REPO_UNDUH;
    public static final String NADA_REPO_UNGGAH =
            com.pla.manajermandiri.mesin.MesinSuara.REPO_UNGGAH;
    public static final String NADA_KIRIM_AUDIO =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM_AUDIO;
    public static final String NADA_KIRIM_APK =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM_APK;
    public static final String NADA_KIRIM_FOTO =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM_FOTO;
    public static final String NADA_KIRIM_VIDEO =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM_VIDEO;
    public static final String NADA_KIRIM_DOKUMEN =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM_DOKUMEN;
    public static final String NADA_KIRIM_ARSIP =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM_ARSIP;
    public static final String NADA_KIRIM_LAINNYA =
            com.pla.manajermandiri.mesin.MesinSuara.KIRIM_LAINNYA;

    /** Nada kirim sesuai jenis berkas (audio/APK/foto/video/
     *  dokumen berbeda bunyinya). */
    public static void nadaKirim(Context c, String namaBerkas) {
        nadaSelesai(c, com.pla.manajermandiri.mesin.MesinSuara
                .jenisKirim(namaBerkas));
    }

    private static volatile MediaPlayer pemutarNada;

    /** Nada selesai umum (arpeggio lama) untuk yang tak terklasifikasi. */
    public static void nadaSelesai(Context c) {
        nadaSelesai(c, NADA_UMUM);
    }

    /** Nada selesai khas satu aktivitas; jenis asing jatuh ke umum. */
    public static void nadaSelesai(Context c, String jenis) {
        try {
            if (!prefs(c).getBoolean("nada_selesai", true)) return;
            File wav = pastikanWav(c,
                    com.pla.manajermandiri.mesin.MesinSuara.jenisNada(jenis));
            if (wav == null) return;
            lepasPemutarNada();
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(wav.getAbsolutePath());
            mp.setOnCompletionListener(p -> { try { p.release(); } catch (Exception ignored) {} });
            mp.setOnErrorListener((p, what, extra) -> {
                try { p.release(); } catch (Exception ignored) {}
                return true;
            });
            mp.prepare();
            pemutarNada = mp;
            mp.start();
        } catch (Exception ignored) {
            // Suara penanda tidak boleh pernah menggagalkan operasi berkas.
        }
    }

    private static void lepasPemutarNada() {
        try { if (pemutarNada != null) pemutarNada.release(); } catch (Exception ignored) {}
        pemutarNada = null;
    }

    private static File pastikanWav(Context c, String jenis) {
        // Nama diberi versi (v3) dan jenis supaya cache bunyi lama
        // (satu nada untuk semua) tidak dipakai lagi dan tiap
        // aktivitas punya berkasnya sendiri.
        File out = new File(c.getCacheDir(),
                "pla_selesai_v3_" + jenis + ".wav");
        if (out.exists() && out.length() > 0) return out;
        try {
            short[] pcm = com.pla.manajermandiri.mesin.MesinSuara.pcmNada(jenis);
            int sampleRate = com.pla.manajermandiri.mesin.MesinSuara.SAMPLE_RATE;
            try (FileOutputStream fos = new FileOutputStream(out)) {
                tulisKepalaWav(fos, pcm.length * 2, sampleRate);
                byte[] bytes = new byte[pcm.length * 2];
                for (int i = 0; i < pcm.length; i++) {
                    bytes[i * 2] = (byte) (pcm[i] & 0xFF);
                    bytes[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xFF);
                }
                fos.write(bytes);
            }
            return out;
        } catch (Exception e) { return null; }
    }

    private static void tulisKepalaWav(FileOutputStream out, int dataSize,
                                       int sampleRate) throws Exception {
        int byteRate = sampleRate * 2;
        byte[] header = new byte[44];
        taruhStr(header, 0, "RIFF"); taruhInt(header, 4, 36 + dataSize);
        taruhStr(header, 8, "WAVE");
        taruhStr(header, 12, "fmt "); taruhInt(header, 16, 16);
        taruhShort(header, 20, 1); taruhShort(header, 22, 1);
        taruhInt(header, 24, sampleRate); taruhInt(header, 28, byteRate);
        taruhShort(header, 32, 2); taruhShort(header, 34, 16);
        taruhStr(header, 36, "data"); taruhInt(header, 40, dataSize);
        out.write(header);
    }
    private static void taruhStr(byte[] h, int off, String s) {
        byte[] b = s.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(b, 0, h, off, b.length);
    }
    private static void taruhInt(byte[] h, int off, int v) {
        h[off] = (byte) (v & 0xFF); h[off + 1] = (byte) ((v >> 8) & 0xFF);
        h[off + 2] = (byte) ((v >> 16) & 0xFF); h[off + 3] = (byte) ((v >> 24) & 0xFF);
    }
    private static void taruhShort(byte[] h, int off, int v) {
        h[off] = (byte) (v & 0xFF); h[off + 1] = (byte) ((v >> 8) & 0xFF);
    }
}
