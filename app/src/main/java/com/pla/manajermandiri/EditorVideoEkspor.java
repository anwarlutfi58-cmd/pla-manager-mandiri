package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Bagian EditorVideoActivity: folder/nama hasil dan pintu masuk ekspor (kompres, putar 90, jalankan ekspor).
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoEkspor extends EditorVideoDialogEkspor {
    // ---------- folder & nama hasil ----------
    static File folderHasil(String sub) {
        File f = new File(new File(Environment.getExternalStorageDirectory(),
                "PlaProjects"), sub);
        f.mkdirs();
        return f;
    }

    static File berkasUnik(File folder, String awalan, String ekstensi) {
        String cap = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(new Date());
        File f = new File(folder, awalan + cap + "." + ekstensi);
        int i = 1;
        while (f.exists()) {
            f = new File(folder, awalan + cap + "_" + i + "." + ekstensi);
            i++;
        }
        return f;
    }

    // ---------- pintu masuk ekspor ----------
    void mulaiEksporUtama() {
        int tinggi = RESOLUSI_TINGGI[resolusiIdx];
        int lebar = (int) Math.round(tinggi * RASIO_NILAI[rasioIdx][0]
                / RASIO_NILAI[rasioIdx][1]);
        lebar = genap(lebar); tinggi = genap(tinggi);
        boolean slideshow = pakaiSlideshow && !gambarSlideshow.isEmpty();
        String awalan = slideshow ? "EDIT_" : "EDIT_VIDEO_";
        if (gifAktif) {
            // GIF memakai resolusi + FPS dialog, tanpa cap 480/30 detik.
            File tujuan = new File(folderHasil("Edit_Video"),
                    awalan + System.currentTimeMillis() + ".gif");
            jalankanEkspor(tujuan, lebar, tinggi, fpsEkspor, true, false, true, 0);
        } else {
            File tujuan = new File(folderHasil("Edit_Video"),
                    awalan + System.currentTimeMillis() + ".mp4");
            jalankanEkspor(tujuan, lebar, tinggi, fpsEkspor, true, false, false, 0);
        }
    }

    void kompresVideo() {
        if (!adaVideo()) return;
        int[] ukuran = ukuranSumber();
        int tinggi = 480;
        int lebar = genap(ukuran[0] * tinggi / Math.max(1, ukuran[1]));
        File tujuan = new File(folderHasil("Kompres_Video"),
                "KOMPRES_" + System.currentTimeMillis() + ".mp4");
        jalankanEkspor(tujuan, lebar, tinggi, 30, false, false, false, 1);
    }

    void putarVideo90() {
        if (!adaVideo()) return;
        int[] ukuran = ukuranSumber();
        // Ukuran tukar asli tanpa cap 1280.
        int lebar = genap(ukuran[1]);
        int tinggi = genap(ukuran[0]);
        File tujuan = new File(folderHasil("Putar_Video"),
                "PUTAR_" + System.currentTimeMillis() + ".mp4");
        jalankanEkspor(tujuan, lebar, tinggi, 30, false, true, false, 2);
    }

    int[] ukuranSumber() {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(sumber.getAbsolutePath());
            int w = Integer.parseInt(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = Integer.parseInt(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String rot = r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if ("90".equals(rot) || "270".equals(rot)) { int t = w; w = h; h = t; }
            return new int[]{Math.max(2, w), Math.max(2, h)};
        } catch (Exception e) {
            com.pla.manajermandiri.mesin.MesinVideoWadah.Info info =
                    VideoCadangan.info(sumber);
            if (info != null && info.lebar > 0 && info.tinggi > 0)
                return new int[]{Math.max(2, info.lebar),
                        Math.max(2, info.tinggi)};
            return new int[]{1280, 720};
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    static int genap(int v) { return Math.max(2, v / 2 * 2); }

    double durasiSumberDetik() {
        if (sumber == null) return 0;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(sumber.getAbsolutePath());
            return Long.parseLong(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION)) / 1000.0;
        } catch (Exception e) {
            com.pla.manajermandiri.mesin.MesinVideoWadah.Info info =
                    VideoCadangan.info(sumber);
            return info == null ? 0 : info.durasiUs / 1000000.0;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    /**
     * Ekspor satu pekerjaan: video sumber atau slideshow gambar.
     * lengkap=true memakai semua setelan panel (trim, kecepatan, balik,
     * mute, warna, filter, efek, teks, volume, SFX); lengkap=false
     * polos untuk Kompres dan Putar Video.
     */
    // mode: 0 ekspor utama/slideshow, 1 kompres, 2 putar 90
    void jalankanEkspor(File tujuan, int lebar, int tinggi, int fps,
                        boolean lengkap, boolean putar90, boolean gif, int mode) {
        Ui.toast(this, gif ? "Membuat GIF..." : "Mengekspor video...");
        final Setelan setelan = ambilSetelan(); // dibaca di utas tampilan
        new Thread(() -> {
            String catatan = null;
            try {
                PenyediaBingkai penyedia = buatPenyedia(lebar, tinggi, fps,
                        lengkap, putar90, setelan);
                if (gif) {
                    tulisGif(penyedia, tujuan);
                } else {
                    File videoTemp = new File(getCacheDir(), "ekspor-video.mp4");
                    encodeVideo(penyedia, videoTemp, fps);
                    EditorVideoAudioSfx.AudioMentah audio =
                            buatAudioMentah(
                            penyedia.durasiKeluarDetik, lengkap, setelan);
                    catatan = audio.catatan;
                    try {
                        if (audio.ada && audio.berkas != null) {
                            File audioTemp = new File(getCacheDir(),
                                    "ekspor-audio.m4a");
                            DekoderAudio.encodeM4a(audio.berkas, audio.fs,
                                    128000, audioTemp, null);
                            EditorVideoEnkode.gabungTrek(videoTemp,
                                    audioTemp, tujuan);
                        } else {
                            salinBerkas(videoTemp, tujuan);
                        }
                    } finally {
                        if (audio.berkas != null) {
                            audio.berkas.tutup();
                            if (audio.berkas.berkas().exists()
                                    && !audio.berkas.berkas().delete())
                                audio.berkas.berkas().deleteOnExit();
                        }
                    }
                }
                if (tujuan.length() <= 0) throw new Exception("hasil kosong");
                if (mode == 0) {
                    hasilTerakhir = tujuan;
                    daftarMediaStoreVideo(tujuan, gif);
                }
                final String cat = catatan;
                runOnUiThread(() -> {
                    if (mode == 0) {
                        Ui.toast(this, "\u2705 Berhasil! Tekan 'Putar Hasil Video'"
                                + (cat != null ? ". " + cat : ""));
                        Ui.nadaSelesai(this, Ui.NADA_EDITOR_VIDEO);
                        // Saklar reset sesudah ekspor sukses, persis lama.
                        balikAktif = false; muteAktif = false;
                        gifAktif = false; cepat2x = false;
                        trimMulaiDetik = 0; trimSelesaiDetik = -1;
                        segarkanSaklar();
                    } else if (mode == 1) {
                        Ui.toast(this, "Video terkompres tersimpan: "
                                + "PlaProjects/Kompres_Video/" + tujuan.getName());
                    } else {
                        Ui.toast(this, "Video terputar 90 derajat: "
                                + "PlaProjects/Putar_Video/" + tujuan.getName());
                    }
                    if (!gif) pratinjau.setVideoPath(tujuan.getAbsolutePath());
                });
            } catch (OutOfMemoryError e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Memori kerja aplikasi tidak cukup (bukan ruang "
                                + "penyimpanan); turunkan resolusi ekspor"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Ekspor gagal: " + e.getMessage()));
            }
        }).start();
    }

    void daftarMediaStoreVideo(File berkas, boolean gif) {
        try {
            ContentValues nilai = new ContentValues();
            nilai.put(MediaStore.Video.Media.DISPLAY_NAME, berkas.getName());
            nilai.put(MediaStore.Video.Media.MIME_TYPE,
                    gif ? "image/gif" : "video/mp4");
            if (Build.VERSION.SDK_INT >= 29) {
                nilai.put(MediaStore.Video.Media.RELATIVE_PATH,
                        "Movies/PlaProjects");
            } else {
                nilai.put(MediaStore.Video.Media.DATA, berkas.getAbsolutePath());
            }
            getContentResolver().insert(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, nilai);
        } catch (Exception ignored) {}
    }

    static void salinBerkas(File dari, File ke) throws Exception {
        try (InputStream in = new FileInputStream(dari);
             OutputStream o = new FileOutputStream(ke)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
    }
}
