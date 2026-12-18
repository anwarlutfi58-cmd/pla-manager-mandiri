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

/** Bagian EditorVideoActivity: pemilih berkas video/gambar/audio, info video dan putar hasil.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoBerkas extends EditorVideoPanel {
    // ---------- pemilih berkas ----------
    void pilih(int kode, String tipe, boolean banyak) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType(tipe);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (banyak) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, kode);
    }

    File salinUri(Uri uri, String namaCache) throws Exception {
        File tujuan = new File(getCacheDir(), namaCache);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream o = new FileOutputStream(tujuan)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
        return tujuan;
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        new Thread(() -> {
            try {
                if (req == 50 && data.getData() != null) {
                    sumber = salinUri(data.getData(), "video-sumber.mp4");
                    pakaiSlideshow = false;
                    runOnUiThread(this::segarkanInfoVideo);
                } else if (req == 51) {
                    List<Uri> daftar = new ArrayList<>();
                    ClipData clip = data.getClipData();
                    if (clip != null) {
                        for (int i = 0; i < clip.getItemCount(); i++)
                            daftar.add(clip.getItemAt(i).getUri());
                    } else if (data.getData() != null) daftar.add(data.getData());
                    gambarSlideshow.clear();
                    pakaiSlideshow = true;
                    for (int i = 0; i < daftar.size(); i++)
                        gambarSlideshow.add(salinUri(daftar.get(i),
                                "slideshow-" + i + ".img"));
                    runOnUiThread(() -> {
                        infoGambar.setText(gambarSlideshow.size()
                                + " gambar slideshow dipilih");
                        info.setText(gambarSlideshow.size()
                                + " gambar slideshow, siap diekspor jadi video");
                        Ui.toast(this, gambarSlideshow.size() + " gambar dipilih");
                    });
                } else if (req == 52 && data.getData() != null) {
                    String mime = getContentResolver().getType(data.getData());
                    String ext = mime != null && mime.contains("wav") ? ".wav"
                            : mime != null && mime.contains("mpeg") ? ".mp3" : ".m4a";
                    audioLatar = salinUri(data.getData(), "audio-latar" + ext);
                    String namaAudio = namaDariUri(data.getData());
                    runOnUiThread(() -> {
                        infoAudio.setText(namaAudio);
                        Ui.toast(this, "Audio latar dipilih: " + namaAudio);
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }

    String namaDariUri(Uri uri) {
        try (Cursor cur = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String nama = cur.getString(0);
                if (nama != null && !nama.isEmpty()) return nama;
            }
        } catch (Exception ignored) {}
        String seg = uri.getLastPathSegment();
        return seg != null ? seg : "audio";
    }

    void segarkanInfoVideo() {
        if (sumber == null) return;
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(sumber.getAbsolutePath());
            String dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            String w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            r.release();
            String ket = "Video " + sumber.getName() + ", " + w + " kali " + h
                    + ", " + (Long.parseLong(dur) / 1000) + " detik";
            info.setText(ket);
            infoVideo.setText(ket);
            pratinjau.setVideoPath(sumber.getAbsolutePath());
            pratinjau.setContentDescription("Pratinjau " + ket);
        } catch (Exception e) {
            // Wadah di luar retriever Android: keterangan dari
            // demuxer sendiri; pratinjau VideoView mungkin kosong,
            // tetapi ekspor tetap jalan lewat MediaCodec.
            com.pla.manajermandiri.mesin.MesinVideoWadah.Info cadangan =
                    VideoCadangan.info(sumber);
            if (cadangan != null && cadangan.lebar > 0) {
                String ket = "Video " + sumber.getName() + ", "
                        + cadangan.lebar + " kali " + cadangan.tinggi
                        + ", " + (cadangan.durasiUs / 1000000) + " detik";
                info.setText(ket);
                infoVideo.setText(ket);
                pratinjau.setContentDescription("Pratinjau " + ket);
            } else {
                info.setText("Video " + sumber.getName());
                infoVideo.setText("Video " + sumber.getName());
            }
            pratinjau.setVideoPath(sumber.getAbsolutePath());
            // Pratinjau gambar bingkai pertama untuk wadah yang
            // tidak bisa VideoView (avi/flv/ts/mpg/wmv/rm/mov):
            // dekoder sendiri atau MediaCodec lewat VideoCadangan.
            final File berkasPratinjau = sumber;
            new Thread(() -> {
                try {
                    Bitmap bmp = VideoCadangan
                            .bingkaiPratinjau(berkasPratinjau);
                    if (bmp != null) runOnUiThread(() -> {
                        if (berkasPratinjau.equals(sumber))
                            pratinjau.setBackground(
                                    new android.graphics.drawable
                                            .BitmapDrawable(
                                            getResources(), bmp));
                    });
                } catch (Exception ignored) {}
            }).start();
        }
    }

    boolean adaVideo() {
        if (sumber == null) { Ui.toast(this, "Pilih video dulu"); return false; }
        return true;
    }

    void putarHasil() {
        File putar = hasilTerakhir != null && hasilTerakhir.exists()
                ? hasilTerakhir : null;
        if (putar == null) {
            // Video mp4 terbaru di PlaProjects/Edit_Video.
            File folder = EditorVideoEkspor.folderHasil("Edit_Video");
            File[] daftar = folder.listFiles((d, n) -> n.endsWith(".mp4"));
            if (daftar != null) {
                for (File f : daftar)
                    if (putar == null || f.lastModified() > putar.lastModified())
                        putar = f;
            }
        }
        if (putar == null) {
            Ui.toast(this, "Belum ada video yang dibuat.");
            return;
        }
        pratinjau.setVideoPath(putar.getAbsolutePath());
        pratinjau.start();
        Ui.toast(this, "Memutar " + putar.getName());
    }
}
