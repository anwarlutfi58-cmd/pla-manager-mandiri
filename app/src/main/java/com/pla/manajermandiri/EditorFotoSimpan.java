package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.BlurMaskFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Bagian EditorFotoActivity: folder hasil, format dan simpan gambar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorFotoActivity, bukan layar/kelas tersendiri. */
abstract class EditorFotoSimpan extends EditorFotoFilterEfek {
    // ---------- simpan ----------
    static File folderHasil(String sub) {
        File f = new File(new File(Environment.getExternalStorageDirectory(),
                "PlaProjects"), sub);
        f.mkdirs();
        return f;
    }

    static String capWaktu() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
    }

    static File berkasUnik(File folder, String awalan, String ekstensi) {
        File f = new File(folder, awalan + capWaktu() + "." + ekstensi);
        int i = 1;
        while (f.exists()) {
            f = new File(folder, awalan + capWaktu() + "_" + i + "." + ekstensi);
            i++;
        }
        return f;
    }

    static Bitmap.CompressFormat formatKompres(int idx) {
        if (idx == 1) return Bitmap.CompressFormat.PNG;
        if (idx == 2) return Build.VERSION.SDK_INT >= 30
                ? Bitmap.CompressFormat.WEBP_LOSSLESS
                : Bitmap.CompressFormat.WEBP;
        return Bitmap.CompressFormat.JPEG;
    }

    /** Daftarkan hasil ke MediaStore, persis lama. */
    void daftarMediaStore(File berkas, String mime, String jalurRelatif) {
        try {
            ContentValues nilai = new ContentValues();
            nilai.put(MediaStore.Images.Media.DISPLAY_NAME, berkas.getName());
            nilai.put(MediaStore.Images.Media.MIME_TYPE, mime);
            if (Build.VERSION.SDK_INT >= 29) {
                nilai.put(MediaStore.Images.Media.RELATIVE_PATH, jalurRelatif);
            } else {
                nilai.put(MediaStore.Images.Media.DATA, berkas.getAbsolutePath());
            }
            getContentResolver().insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, nilai);
        } catch (Exception ignored) {}
    }

    static String ekstensiFormat(int idx) {
        switch (idx) {
            case 1: return "png";
            case 2: return "webp";
            case 3: return "bmp";
            case 4: return "gif";
            case 5: return "tiff";
            case 6: return "tga";
            case 7: return "ppm";
            default: return "jpg";
        }
    }

    static void tulisGambar(Bitmap bmp, File tujuan, int formatIdx, int mutu)
            throws Exception {
        if (formatIdx >= 3) {
            // Enkoder sendiri MesinGambarFormat: BMP/GIF/TIFF/TGA/PPM.
            int w = bmp.getWidth(), h = bmp.getHeight();
            int[] px = new int[w * h];
            bmp.getPixels(px, 0, w, 0, 0, w, h);
            byte[] data;
            switch (formatIdx) {
                case 3:
                    data = com.pla.manajermandiri.mesin.MesinGambarFormat
                            .enkodeBmp(px, w, h);
                    break;
                case 4:
                    data = com.pla.manajermandiri.mesin.MesinGambarFormat
                            .enkodeGif(px, w, h);
                    break;
                case 5:
                    data = com.pla.manajermandiri.mesin.MesinGambarFormat
                            .enkodeTiff(px, w, h);
                    break;
                case 6:
                    data = com.pla.manajermandiri.mesin.MesinGambarFormat
                            .enkodeTga(px, w, h);
                    break;
                default:
                    data = com.pla.manajermandiri.mesin.MesinGambarFormat
                            .enkodePpm(px, w, h);
                    break;
            }
            try (OutputStream o = new FileOutputStream(tujuan)) {
                o.write(data);
            }
        } else {
            try (OutputStream o = new FileOutputStream(tujuan)) {
                if (!bmp.compress(formatKompres(formatIdx), mutu, o))
                    throw new Exception("codec gambar menolak format "
                            + FORMAT[formatIdx]);
            }
        }
        if (tujuan.length() <= 0) throw new Exception("hasil kosong");
    }

    void simpanGambar() {
        if (!adaFoto()) return;
        final Bitmap sumber = gambar;
        final int fIdx = formatIdx;
        final int mutu = centangKompres.isChecked() ? 50 : 100;
        new Thread(() -> {
            try {
                String nama = "EDIT_" + System.currentTimeMillis()
                        + "." + ekstensiFormat(fIdx);
                File tujuan = new File(folderHasil("Edit_Gambar"), nama);
                tulisGambar(sumber, tujuan, fIdx, mutu);
                daftarMediaStore(tujuan,
                        com.pla.manajermandiri.mesin.MesinFormat
                                .mimeDariEkstensi(ekstensiFormat(fIdx)),
                        "PlaProjects/Edit_Gambar");
                runOnUiThread(() -> {
                    Ui.toast(this, "Gambar disimpan di PlaProjects/Edit_Gambar");
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Simpan gagal: " + e.getMessage()));
            }
        }).start();
    }
}
