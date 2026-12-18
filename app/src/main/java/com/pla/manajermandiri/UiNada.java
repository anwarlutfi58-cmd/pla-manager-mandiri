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

/** Bagian nada Ui: nada selesai persis CompletionSound lama.
 * Ubah nada selesai hanya di berkas ini.
 * Kelas induk Ui, bukan kelas tersendiri. */
abstract class UiNada extends UiPindai {
    // ===== Nada selesai, persis CompletionSound lama =====
    // Lewat MediaPlayer (jalur MEDIA, volume media) dari berkas WAV
    // cache pla_selesai_v2.wav; bunyi baru MEMOTONG bunyi lama yang
    // masih berbunyi. Bukan AudioTrack USAGE_ASSISTANCE_SONIFICATION.

    private static volatile MediaPlayer pemutarNada;

    public static void nadaSelesai(Context c) {
        try {
            if (!prefs(c).getBoolean("nada_selesai", true)) return;
            File wav = pastikanWav(c);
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

    private static File pastikanWav(Context c) {
        // Nama diberi versi (v2) supaya cache bunyi lama tidak dipakai lagi.
        File out = new File(c.getCacheDir(), "pla_selesai_v2.wav");
        if (out.exists() && out.length() > 0) return out;
        try {
            short[] pcm = com.pla.manajermandiri.mesin.MesinSuara.pcmNadaSelesai();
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
