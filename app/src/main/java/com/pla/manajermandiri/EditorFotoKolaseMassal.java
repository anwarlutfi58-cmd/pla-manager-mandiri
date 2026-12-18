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

/** Bagian EditorFotoActivity: alat tambahan: perjelas dokumen, kolase dan proses massal.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorFotoActivity, bukan layar/kelas tersendiri. */
abstract class EditorFotoKolaseMassal extends EditorFotoSimpan {
    // ---------- kolase, massal, dokumen ----------
    void dialogAlatTambahan() {
        String[] alat = {"Kolase Foto (2-4 foto jadi satu)",
                "Kompres & Ubah Ukuran Massal",
                "Ubah Format Massal (JPG/PNG/WebP/BMP/GIF/TIFF/TGA/PPM)",
                "Perjelas Dokumen (foto ini)"};
        new AlertDialog.Builder(this).setTitle("Alat Foto Tambahan")
                .setItems(alat, (d, w) -> {
                    if (w == 0) {
                        pilihGambar(21, true);
                    } else if (w == 1) {
                        Ui.toast(this, "Pilih banyak foto untuk dikompres massal");
                        pilihGambar(22, true);
                    } else if (w == 2) {
                        new AlertDialog.Builder(this)
                                .setTitle("Ubah Format Massal ke")
                                .setItems(FORMAT,
                                        (d2, w2) -> {
                                    formatMassalIdx = w2;
                                    Ui.toast(this, "Pilih banyak foto, diubah ke "
                                            + FORMAT[w2]);
                                    pilihGambar(23, true);
                                }).show();
                    } else perjelasDokumen();
                }).show();
    }

    void perjelasDokumen() {
        if (!adaFoto()) return;
        final Bitmap sumber = gambar;
        new Thread(() -> {
            int w = sumber.getWidth(), h = sumber.getHeight();
            // Matrix abu kontras lama: tiap kanal 0,6+0,6+0,6, geser -40.
            int[] px = petakan(pikselDari(sumber), w, h, (r, g, b, x, y) -> {
                int v = jepit255(0.6 * r + 0.6 * g + 0.6 * b - 40);
                return rgb(v, v, v);
            });
            runOnUiThread(() -> gantiGambar(px, w, h,
                    "Dokumen diperjelas (abu-abu kontras tinggi). "
                            + "Tinggal Simpan Gambar."));
        }).start();
    }

    void buatKolase(List<Uri> daftar) {
        new Thread(() -> {
            try {
                List<Bitmap> foto = new ArrayList<>();
                for (Uri uri : daftar) {
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        Bitmap bmp = dekodeFoto(bacaSemua(in), 1024);
                        if (bmp == null) throw new Exception("tidak terbaca");
                        foto.add(bmp);
                    }
                }
                int sel = 512;
                int kolom = 2;
                int baris = (foto.size() + kolom - 1) / kolom;
                Bitmap kolase = Bitmap.createBitmap(kolom * sel, baris * sel,
                        Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(kolase);
                c.drawColor(0xFFFFFFFF);
                for (int i = 0; i < foto.size(); i++) {
                    Bitmap skala = Bitmap.createScaledBitmap(foto.get(i),
                            sel, sel, true);
                    c.drawBitmap(skala, (i % kolom) * sel, (i / kolom) * sel, null);
                }
                final int n = foto.size();
                // Hasil jadi gambar editor, BELUM tersimpan sampai Simpan.
                runOnUiThread(() -> {
                    tampilkan(kolase, "kolase");
                    Ui.toast(this, "Kolase " + n
                            + " foto dibuat. Tinggal Simpan Gambar.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Foto tidak terbaca."));
            }
        }).start();
    }

    /** Massal persis lama: kompres sisi terpanjang maks 1280 mutu 80;
     *  ubah format ukuran asli mutu 80. Nama MASSAL_<millis>_<ok>. */
    void prosesMassal(List<Uri> daftar, boolean kompres) {
        final int fIdx = kompres ? formatIdx : formatMassalIdx;
        Ui.toast(this, "Memproses " + daftar.size() + " foto secara massal...");
        new Thread(() -> {
            int ok = 0;
            for (Uri uri : daftar) {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    Bitmap bmp = dekodeFoto(bacaSemua(in), kompres ? 1280 : 6000);
                    if (bmp == null) continue;
                    if (kompres) {
                        int w = bmp.getWidth(), h = bmp.getHeight();
                        int maks = Math.max(w, h);
                        if (maks > 1280) {
                            int nw = Math.max(1, w * 1280 / maks);
                            int nh = Math.max(1, h * 1280 / maks);
                            bmp = Bitmap.createScaledBitmap(bmp, nw, nh, true);
                        }
                    }
                    String nama = "MASSAL_" + System.currentTimeMillis() + "_" + ok
                            + "." + ekstensiFormat(fIdx);
                    File tujuan = new File(folderHasil("Massal"), nama);
                    tulisGambar(bmp, tujuan, fIdx, 80);
                    daftarMediaStore(tujuan,
                            com.pla.manajermandiri.mesin.MesinFormat
                                    .mimeDariEkstensi(ekstensiFormat(fIdx)),
                            "PlaProjects/Massal");
                    ok++;
                } catch (Exception ignored) {}
            }
            final int jumlah = ok;
            runOnUiThread(() -> {
                Ui.toast(this, "Selesai: " + jumlah + " dari " + daftar.size()
                        + " foto tersimpan di PlaProjects/Massal");
                if (jumlah > 0) Ui.nadaSelesai(this, Ui.NADA_EDITOR_FOTO);
            });
        }).start();
    }
}
