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

/** Bagian EditorVideoActivity: dialog alat lanjutan, trim, ekspor, ambil suara dan ambil gambar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoDialogEkspor extends EditorVideoBerkas {
    // ---------- alat lanjutan & dialog ekspor ----------
    void dialogAlatLanjutan() {
        if (sumber == null) {
            Ui.toast(this, "Pilih video dulu lewat tombol \uD83C\uDFAC di baris alat!");
            return;
        }
        String[] alat = {"Potong Video (Trim)", "Hapus Suara (Mute)",
                "Percepat Video 2x", "Jadikan GIF"};
        new AlertDialog.Builder(this).setTitle("Alat Video Lanjutan")
                .setItems(alat, (d, w) -> {
                    if (w == 0) dialogTrim();
                    else if (w == 1) {
                        muteAktif = true; segarkanSaklar();
                        Ui.toast(this, "Suara akan dihapus saat ekspor");
                    } else if (w == 2) {
                        cepat2x = true;
                        Ui.toast(this, "Video akan dipercepat 2x saat ekspor");
                    } else {
                        gifAktif = true; segarkanSaklar();
                        Ui.toast(this, "Video akan diubah jadi GIF saat ekspor");
                    }
                }).show();
    }

    static String formatJam(double detik) {
        long s = Math.max(0, Math.round(detik));
        return String.format(Locale.US, "%02d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }

    static double parseJam(String teks) {
        if (teks == null) return -1;
        teks = teks.trim();
        if (teks.isEmpty()) return -1;
        String[] bagian = teks.split(":");
        double hasil = 0;
        for (String b : bagian) hasil = hasil * 60 + Double.parseDouble(b.trim());
        return hasil;
    }

    void dialogTrim() {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(48, 24, 48, 0);
        EditText eMulai = new EditText(this);
        eMulai.setHint("Mulai (contoh: 00:00:05)");
        eMulai.setContentDescription("Kolom mulai potong, contoh 00:00:05");
        isi.addView(eMulai);
        EditText eSelesai = new EditText(this);
        eSelesai.setHint("Selesai (contoh: 00:00:15)");
        eSelesai.setContentDescription("Kolom selesai potong, contoh 00:00:15");
        isi.addView(eSelesai);
        new AlertDialog.Builder(this).setTitle("Potong Video")
                .setView(isi)
                .setPositiveButton("Simpan", (d, w) -> {
                    // Hanya berlaku bila KEDUA kolom terisi, persis lama.
                    String a = eMulai.getText().toString().trim();
                    String b = eSelesai.getText().toString().trim();
                    if (a.isEmpty() || b.isEmpty()) return;
                    try {
                        trimMulaiDetik = Math.max(0, parseJam(a));
                        trimSelesaiDetik = parseJam(b);
                        Ui.toast(this, "Video akan dipotong saat ekspor");
                    } catch (Exception e) {
                        Ui.toast(this, "Format waktu salah, contoh 00:00:05");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void dialogEkspor() {
        if (sumber == null && gambarSlideshow.isEmpty()) {
            Ui.toast(this, "Pilih gambar atau video terlebih dahulu!");
            return;
        }
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(48, 24, 48, 0);
        Button bResolusi = new Button(this);
        bResolusi.setText("Resolusi: " + RESOLUSI[resolusiIdx]);
        bResolusi.setContentDescription("Resolusi, kini " + RESOLUSI[resolusiIdx]);
        bResolusi.setOnClickListener(v -> {
            resolusiIdx = (resolusiIdx + 1) % RESOLUSI.length;
            bResolusi.setText("Resolusi: " + RESOLUSI[resolusiIdx]);
            bResolusi.setContentDescription(
                    "Resolusi, kini " + RESOLUSI[resolusiIdx]);
        });
        isi.addView(bResolusi);
        TextView labelFps = new TextView(this);
        labelFps.setText("FPS (Kelancaran):");
        isi.addView(labelFps);
        Button bFps = new Button(this);
        bFps.setText(fpsEkspor + " FPS");
        bFps.setContentDescription("FPS, kini " + fpsEkspor + " FPS");
        bFps.setOnClickListener(v -> {
            fpsEkspor = fpsEkspor == 30 ? 60 : 30;
            bFps.setText(fpsEkspor + " FPS");
            bFps.setContentDescription("FPS, kini " + fpsEkspor + " FPS");
        });
        isi.addView(bFps);
        new AlertDialog.Builder(this).setTitle("Pengaturan Ekspor Video")
                .setView(isi)
                .setPositiveButton("Mulai Ekspor", (d, w) -> mulaiEksporUtama())
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------- ambil suara / gambar ----------
    void ambilSuara() {
        if (!adaVideo()) return;
        new Thread(() -> {
            try {
                DekoderAudio.Hasil h = DekoderAudio.dekode(sumber);
                int laju = h.fs == 32000 || h.fs == 44100 || h.fs == 48000
                        ? h.fs : 44100;
                float[] pcm = laju == h.fs ? h.pcm
                        : com.pla.manajermandiri.mesin.MesinAudio
                                .resampleBerkualitas(h.pcm, h.fs, laju);
                File tujuan = new File(EditorVideoEkspor.folderHasil("Ambil_Suara"),
                        "SUARA_" + System.currentTimeMillis() + ".mp3");
                try (OutputStream o = new FileOutputStream(tujuan)) {
                    o.write(MesinMp3.enkode(pcm, laju, 192));
                }
                runOnUiThread(() -> Ui.toast(this,
                        "Suara saja tersimpan: PlaProjects/Ambil_Suara/"
                                + tujuan.getName()));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Ambil suara gagal: " + e.getMessage()));
            }
        }).start();
    }

    void ambilGambar() {
        if (!adaVideo()) return;
        EditText e = new EditText(this);
        e.setText("1");
        e.setHint("Detik ke-berapa? (mis. 3)");
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setContentDescription("Kolom detik pengambilan gambar");
        new AlertDialog.Builder(this).setTitle("Ambil Gambar dari Video")
                .setView(e)
                .setPositiveButton("Ambil", (d, w) -> {
                    double detik;
                    try { detik = Double.parseDouble(
                            e.getText().toString().replace(',', '.')); }
                    catch (Exception ex) { detik = 0; }
                    final double dtk = Math.max(0, detik);
                    new Thread(() -> {
                        MediaMetadataRetriever r = new MediaMetadataRetriever();
                        try {
                            r.setDataSource(sumber.getAbsolutePath());
                            Bitmap bmp = r.getFrameAtTime((long) (dtk * 1000000),
                                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                            if (bmp == null) throw new Exception(
                                    "bingkai tidak ditemukan pada detik itu");
                            File tujuan = new File(EditorVideoEkspor.folderHasil("Ambil_Gambar"),
                                    "GAMBAR_" + System.currentTimeMillis() + ".jpg");
                            try (OutputStream o = new FileOutputStream(tujuan)) {
                                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 92, o))
                                    throw new Exception("gagal menulis JPG");
                            }
                            runOnUiThread(() -> Ui.toast(this,
                                    "Gambar tersimpan: PlaProjects/Ambil_Gambar/"
                                            + tujuan.getName()));
                        } catch (Exception ex) {
                            runOnUiThread(() -> Ui.toast(this,
                                    "Ambil gambar gagal: " + ex.getMessage()));
                        } finally {
                            try { r.release(); } catch (Exception ignored) {}
                        }
                    }).start();
                })
                .setNegativeButton("Batal", null)
                .show();
    }
}
