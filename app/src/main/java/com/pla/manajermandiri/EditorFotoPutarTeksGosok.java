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

/** Bagian EditorFotoActivity: putar/balik, teks di foto dan gosok hapus watermark.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorFotoActivity, bukan layar/kelas tersendiri. */
abstract class EditorFotoPutarTeksGosok extends EditorFotoMuat {
    // ---------- putar / balik langsung ----------
    void putar(boolean kanan) {
        if (!adaFoto()) return;
        int w = gambar.getWidth(), h = gambar.getHeight();
        int[] px = pikselDari(gambar);
        // MesinBerkas.putar90 memutar searah jarum jam; kiri = tiga kali kanan.
        int[] hasil = MesinBerkas.putar90(px, w, h);
        if (!kanan) {
            hasil = MesinBerkas.putar90(hasil, h, w);
            hasil = MesinBerkas.putar90(hasil, w, h);
        }
        gantiGambar(hasil, h, w, null);
    }

    void balik() {
        if (!adaFoto()) return;
        int w = gambar.getWidth(), h = gambar.getHeight();
        int[] px = pikselDari(gambar);
        int[] hasil = new int[px.length];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) hasil[y * w + (w - 1 - x)] = px[y * w + x];
        gantiGambar(hasil, w, h, null);
    }

    // ---------- teks di tengah foto ----------
    void tambahTeks() {
        if (!adaFoto()) return;
        // Kolom teks di tab memang mati di lama; Tambah membuka dialog ini.
        EditText kolom = new EditText(this);
        kolom.setHint("Ketik teks di sini...");
        kolom.setContentDescription("Kolom teks");
        new AlertDialog.Builder(this)
                .setTitle("Tulis Teks & Pilih Warna")
                .setView(kolom)
                .setPositiveButton("Lanjut Pilih Warna", (d, w) -> {
                    String teks = kolom.getText().toString();
                    new AlertDialog.Builder(this).setTitle("Pilih Warna Teks")
                            .setItems(NAMA_WARNA, (d2, w2) -> gambarTeks(teks,
                                    NILAI_WARNA[w2], NAMA_WARNA[w2]))
                            .show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void gambarTeks(String teks, int warna, String namaWarna) {
        Bitmap hasil = gambar.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(hasil);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(warna);
        p.setTextSize(hasil.getWidth() / 15f);
        p.setShadowLayer(5, 5, 5, 0xFF000000);
        c.drawText(teks, 50, hasil.getHeight() / 2f, p);
        tampilkan(hasil, "hasil edit");
        Ui.toast(this, "Teks warna " + namaWarna + " ditambahkan");
    }

    // ---------- gosok hapus watermark ----------
    boolean sentuhPratinjau(MotionEvent e) {
        if (!modeGosok || gambar == null) return false;
        int aksi = e.getActionMasked();
        if (aksi != MotionEvent.ACTION_DOWN && aksi != MotionEvent.ACTION_MOVE
                && aksi != MotionEvent.ACTION_UP) return true;
        // Pemetaan sederhana persis lama.
        float bmpX = e.getX() * gambar.getWidth()
                / Math.max(1, pratinjau.getWidth());
        float bmpY = e.getY() * gambar.getHeight()
                / Math.max(1, pratinjau.getHeight());
        if (aksi == MotionEvent.ACTION_DOWN || gosokX < 0) {
            gosokX = bmpX; gosokY = bmpY;
        }
        if (!gambar.isMutable())
            gambar = gambar.copy(Bitmap.Config.ARGB_8888, true);
        Paint p = new Paint();
        p.setColor(0x00000000);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        p.setStrokeWidth(80);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setMaskFilter(new BlurMaskFilter(40, BlurMaskFilter.Blur.NORMAL));
        new Canvas(gambar).drawLine(gosokX, gosokY, bmpX, bmpY, p);
        gosokX = bmpX; gosokY = bmpY;
        pratinjau.setImageBitmap(gambar);
        if (aksi == MotionEvent.ACTION_UP) { gosokX = -1; gosokY = -1; }
        return true;
    }
}
