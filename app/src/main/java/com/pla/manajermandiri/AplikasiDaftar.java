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

/** Bagian AplikasiActivity: muat, urutkan dan tampilkan daftar aplikasi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AplikasiActivity, bukan layar/kelas tersendiri. */
abstract class AplikasiDaftar extends AplikasiTabUrut {
    void muat(boolean dariSegarkan) {
        if (memuat) return;
        memuat = true;
        if (dariSegarkan) btnSegarkan.setEnabled(false);
        final int jumlahLama;
        synchronized (semua) { jumlahLama = semua.size(); }
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> hasilSemua = new ArrayList<>();
            List<ApplicationInfo> hasilDiunduh = new ArrayList<>();
            Map<String, String> nama = new HashMap<>();
            try {
                for (ApplicationInfo a : pm.getInstalledApplications(0)) {
                    hasilSemua.add(a);
                    if ((a.flags & ApplicationInfo.FLAG_SYSTEM) == 0)
                        hasilDiunduh.add(a);
                    CharSequence label = pm.getApplicationLabel(a);
                    nama.put(a.packageName, label == null ? a.packageName
                            : label.toString());
                }
            } catch (Exception ignored) {}
            synchronized (semua) {
                semua.clear(); semua.addAll(hasilSemua);
                diunduh.clear(); diunduh.addAll(hasilDiunduh);
                namaPaket.clear(); namaPaket.putAll(nama);
                urutkan(semua);
                urutkan(diunduh);
            }
            runOnUiThread(() -> {
                memuat = false;
                btnSegarkan.setEnabled(true);
                tampilkanDaftar();
                if (dariSegarkan) {
                    int baru = hasilSemua.size() - jumlahLama;
                    Toast.makeText(this, baru > 0
                                    ? "Disegarkan — " + baru + " aplikasi baru ditemukan"
                                    : "Disegarkan",
                            Toast.LENGTH_SHORT).show();
                    Ui.nadaSelesai(this, Ui.NADA_SEGARKAN);
                }
            });
        }).start();
    }

    String nama(ApplicationInfo a) {
        String n = namaPaket.get(a.packageName);
        return n == null ? a.packageName : n;
    }

    long waktuInstal(ApplicationInfo a) {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(a.packageName, 0);
            return pi.firstInstallTime;
        } catch (Exception e) { return 0; }
    }

    long ukuranApk(ApplicationInfo a) {
        try { return new File(a.sourceDir).length(); }
        catch (Exception e) { return 0; }
    }

    void urutkan(List<ApplicationInfo> daftar) {
        Comparator<ApplicationInfo> banding;
        switch (modeUrut()) {
            case 1:
                banding = (x, y) -> nama(y).compareToIgnoreCase(nama(x));
                break;
            case 2:
                banding = (x, y) -> Long.compare(waktuInstal(y), waktuInstal(x));
                break;
            case 3:
                banding = (x, y) -> Long.compare(waktuInstal(x), waktuInstal(y));
                break;
            case 4:
                banding = (x, y) -> Long.compare(ukuranApk(y), ukuranApk(x));
                break;
            case 5:
                banding = (x, y) -> Long.compare(ukuranApk(x), ukuranApk(y));
                break;
            default:
                banding = (x, y) -> nama(x).compareToIgnoreCase(nama(y));
        }
        daftar.sort(banding);
    }

    void tampilkanDaftar() {
        List<ApplicationInfo> daftar = tab == 1 ? diunduh : semua;
        tvHitungan.setText(daftar.size() + " aplikasi terinstal");
        tvHitungan.setContentDescription(tvHitungan.getText());
        wadahDaftar.removeAllViews();
        PackageManager pm = getPackageManager();
        for (ApplicationInfo a : daftar) {
            LinearLayout baris = new LinearLayout(this);
            baris.setOrientation(LinearLayout.HORIZONTAL);
            baris.setGravity(Gravity.CENTER_VERTICAL);
            baris.setPadding(dp(12), dp(12), dp(12), dp(12));
            baris.setClickable(true);
            baris.setFocusable(true);
            baris.setContentDescription(nama(a) + ", " + a.packageName);
            ImageView ikon = new ImageView(this);
            ikon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            baris.addView(ikon, new LinearLayout.LayoutParams(dp(48), dp(48)));
            // Ikon dimuat di latar supaya daftar ratusan aplikasi
            // tidak berat di utas utama.
            final String paket = a.packageName;
            new Thread(() -> {
                try {
                    Drawable gambar = pm.getApplicationIcon(paket);
                    runOnUiThread(() -> ikon.setImageDrawable(gambar));
                } catch (Exception ignored) {}
            }).start();
            LinearLayout teks = new LinearLayout(this);
            teks.setOrientation(LinearLayout.VERTICAL);
            teks.setPadding(dp(12), 0, 0, 0);
            teks.setImportantForAccessibility(
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            TextView tvNama = new TextView(this);
            tvNama.setText(nama(a));
            tvNama.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            tvNama.setTypeface(Typeface.DEFAULT_BOLD);
            teks.addView(tvNama);
            TextView tvPaket = new TextView(this);
            tvPaket.setText(a.packageName);
            tvPaket.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            teks.addView(tvPaket);
            baris.addView(teks, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            baris.setOnClickListener(v -> dialogAksi(a));
            wadahDaftar.addView(baris);
        }
    }
}
