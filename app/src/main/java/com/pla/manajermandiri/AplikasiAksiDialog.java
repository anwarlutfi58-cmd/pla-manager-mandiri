package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bagian AplikasiActivity: dialog aksi aplikasi dan ikon aksi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AplikasiActivity, bukan layar/kelas tersendiri. */
abstract class AplikasiAksiDialog extends AplikasiDaftar {
    // ===== Dialog aksi 4 kolom persis lama =====
    void dialogAksi(ApplicationInfo a) {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.HORIZONTAL);
        isi.setPadding(dp(8), dp(16), dp(8), dp(8));
        AlertDialog[] pegangan = new AlertDialog[1];
        isi.addView(kolomAksi("Buka", 0xFF4CAF50, () -> {
            buka(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        isi.addView(kolomAksi("Bagikan", 0xFF2196F3, () -> {
            bagikan(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        isi.addView(kolomAksi("Hapus", 0xFFF44336, () -> {
            hapus(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        isi.addView(kolomAksi("Cadangkan", 0xFFFF9800, () -> {
            cadangkan(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        pegangan[0] = new AlertDialog.Builder(this)
                .setTitle(nama(a))
                .setView(isi)
                .setNegativeButton("Tutup", null)
                .show();
    }

    LinearLayout kolomAksi(String label, int warna, Runnable aksi) {
        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        kolom.setGravity(Gravity.CENTER);
        kolom.setClickable(true);
        kolom.setFocusable(true);
        kolom.setContentDescription(label);
        kolom.setPadding(dp(4), dp(8), dp(4), dp(8));
        ImageView ikon = new ImageView(this);
        ikon.setImageDrawable(new BitmapDrawable(getResources(), ikonAksi(label, warna)));
        ikon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        kolom.addView(ikon, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView teks = new TextView(this);
        teks.setText(label);
        teks.setGravity(Gravity.CENTER);
        teks.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        kolom.addView(teks);
        kolom.setOnClickListener(v -> aksi.run());
        kolom.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return kolom;
    }

    Bitmap ikonAksi(String label, int warna) {
        int ukuran = dp(40);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(warna);
        kanvas.drawCircle(ukuran / 2f, ukuran / 2f, ukuran * 0.46f, cat);
        Paint putih = new Paint(Paint.ANTI_ALIAS_FLAG);
        putih.setColor(0xFFFFFFFF);
        putih.setStyle(Paint.Style.STROKE);
        putih.setStrokeWidth(dp(3));
        putih.setStrokeCap(Paint.Cap.ROUND);
        float c = ukuran / 2f, r = ukuran * 0.2f;
        switch (label) {
            case "Buka": {
                Path segitiga = new Path();
                segitiga.moveTo(c - r * 0.6f, c - r);
                segitiga.lineTo(c + r, c);
                segitiga.lineTo(c - r * 0.6f, c + r);
                segitiga.close();
                Paint isiPutih = new Paint(Paint.ANTI_ALIAS_FLAG);
                isiPutih.setColor(0xFFFFFFFF);
                kanvas.drawPath(segitiga, isiPutih);
                break;
            }
            case "Bagikan":
                kanvas.drawLine(c, c + r, c, c - r, putih);
                kanvas.drawLine(c - r * 0.7f, c - r * 0.3f, c, c - r, putih);
                kanvas.drawLine(c + r * 0.7f, c - r * 0.3f, c, c - r, putih);
                kanvas.drawLine(c - r, c + r, c + r, c + r, putih);
                break;
            case "Hapus":
                kanvas.drawLine(c - r, c - r, c + r, c + r, putih);
                kanvas.drawLine(c + r, c - r, c - r, c + r, putih);
                break;
            default: // Cadangkan: panah turun ke alas
                kanvas.drawLine(c, c - r, c, c + r * 0.6f, putih);
                kanvas.drawLine(c - r * 0.7f, c, c, c + r * 0.7f, putih);
                kanvas.drawLine(c + r * 0.7f, c, c, c + r * 0.7f, putih);
                kanvas.drawLine(c - r, c + r, c + r, c + r, putih);
        }
        return bmp;
    }
}
