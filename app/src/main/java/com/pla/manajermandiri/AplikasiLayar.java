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

/** Bagian AplikasiActivity: daur hidup layar aplikasi dan ikon urut/segarkan.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AplikasiActivity, bukan layar/kelas tersendiri. */
abstract class AplikasiLayar extends AplikasiDasar {
    int dp(float nilai) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, nilai, getResources().getDisplayMetrics()));
    }

    int modeUrut() {
        SharedPreferences p = Ui.prefs(this);
        if (p.contains("sort_mode")) return p.getInt("sort_mode", 0);
        return p.getInt("urut_aplikasi", 0);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Kepala: hitungan | ikon Urutkan | ikon Segarkan.
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        kepala.setPadding(dp(12), dp(8), dp(12), dp(8));
        tvHitungan = new TextView(this);
        tvHitungan.setText("0 aplikasi");
        tvHitungan.setContentDescription("0 aplikasi");
        tvHitungan.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvHitungan.setTypeface(Typeface.DEFAULT_BOLD);
        kepala.addView(tvHitungan, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton btnUrut = tombolIkon(ikonUrut(), "Urutkan Aplikasi", 40);
        btnUrut.setOnClickListener(v -> dialogUrut());
        kepala.addView(btnUrut);
        btnSegarkan = tombolIkon(ikonSegarkan(), "Segarkan", 40);
        btnSegarkan.setOnClickListener(v -> muat(true));
        kepala.addView(btnSegarkan);
        root.addView(kepala);

        barisTab = new LinearLayout(this);
        barisTab.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(barisTab);

        ScrollView gulung = new ScrollView(this);
        wadahDaftar = new LinearLayout(this);
        wadahDaftar.setOrientation(LinearLayout.VERTICAL);
        gulung.addView(wadahDaftar);
        root.addView(gulung, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Kembali menempel di bawah, bukan sesudah ratusan aplikasi.
        Button btnKembali = new Button(this);
        btnKembali.setText("Kembali");
        btnKembali.setAllCaps(false);
        btnKembali.setContentDescription("Kembali");
        WarnaAksen.terapkan(this, btnKembali);
        Ui.rapikanTombol(this, btnKembali);
        btnKembali.setOnClickListener(v -> finish());
        root.addView(btnKembali, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        gambarTab();

        IntentFilter saring = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        saring.addDataScheme("package");
        if (android.os.Build.VERSION.SDK_INT >= 33)
            registerReceiver(penerimaHapus, saring, Context.RECEIVER_NOT_EXPORTED);
        else
            registerReceiver(penerimaHapus, saring);
        muat(false);
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(penerimaHapus); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pertamaResume) { pertamaResume = false; return; }
        // Gambar ulang hanya bila himpunan paket berubah.
        new Thread(() -> {
            Set<String> kini = new HashSet<>();
            try {
                for (ApplicationInfo a : getPackageManager()
                        .getInstalledApplications(0)) kini.add(a.packageName);
            } catch (Exception ignored) {}
            Set<String> lama = new HashSet<>();
            synchronized (semua) {
                for (ApplicationInfo a : semua) lama.add(a.packageName);
            }
            if (!kini.equals(lama)) runOnUiThread(() -> muat(false));
        }).start();
    }

    ImageButton tombolIkon(Bitmap ikon, String deskripsi, int ukuranDp) {
        ImageButton tombol = new ImageButton(this);
        tombol.setImageDrawable(new BitmapDrawable(getResources(), ikon));
        tombol.setContentDescription(deskripsi);
        tombol.setBackground(null);
        tombol.setLayoutParams(new LinearLayout.LayoutParams(dp(ukuranDp), dp(ukuranDp)));
        return tombol;
    }

    Bitmap ikonUrut() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        float[] lebar = {0.72f, 0.5f, 0.3f};
        for (int i = 0; i < 3; i++) {
            float y = ukuran * (0.26f + i * 0.24f);
            kanvas.drawLine(ukuran * 0.14f, y, ukuran * (0.14f + lebar[i]), y, cat);
        }
        return bmp;
    }

    Bitmap ikonSegarkan() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStyle(Paint.Style.STROKE);
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        float m = ukuran * 0.16f;
        kanvas.drawArc(m, m, ukuran - m, ukuran - m, -40, 290, false, cat);
        Path kepala = new Path();
        float cx = ukuran * 0.78f, cy = ukuran * 0.2f;
        kepala.moveTo(cx - dp(5), cy - dp(1));
        kepala.lineTo(cx + dp(2), cy - dp(6));
        kepala.lineTo(cx + dp(3), cy + dp(5));
        kepala.close();
        Paint isi = new Paint(Paint.ANTI_ALIAS_FLAG);
        isi.setColor(WarnaAksen.warna(this));
        kanvas.drawPath(kepala, isi);
        return bmp;
    }
}
