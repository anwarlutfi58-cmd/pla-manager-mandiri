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

/** Bagian AplikasiActivity: tab aplikasi dan dialog urut.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AplikasiActivity, bukan layar/kelas tersendiri. */
abstract class AplikasiTabUrut extends AplikasiLayar {
    void gambarTab() {
        barisTab.removeAllViews();
        tambahTab("SEMUA", 0);
        tambahTab("DIUNDUH", 1);
        if (Ui.prefs(this).getBoolean("tampil_buat_apk", false)) {
            Button buat = new Button(this);
            buat.setText("BUAT APK");
            buat.setAllCaps(false);
            buat.setContentDescription("BUAT APK");
            WarnaAksen.terapkan(this, buat);
            Ui.rapikanTombol(this, buat);
            buat.setOnClickListener(v -> {
                startActivity(new Intent(this, PembuatActivity.class));
                // Kembali ke tab SEMUA persis lama.
                tab = 0;
                gambarTab();
                tampilkanDaftar();
            });
            barisTab.addView(buat, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    void tambahTab(String label, int nilaiTab) {
        Button tombol = new Button(this);
        tombol.setText(label);
        tombol.setAllCaps(false);
        tombol.setContentDescription(label + (tab == nilaiTab ? ", dipilih" : ""));
        WarnaAksen.terapkan(this, tombol);
        Ui.rapikanTombol(this, tombol);
        tombol.setOnClickListener(v -> {
            tab = nilaiTab;
            gambarTab();
            tampilkanDaftar();
        });
        barisTab.addView(tombol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    void dialogUrut() {
        new AlertDialog.Builder(this)
                .setTitle("Urutkan Aplikasi")
                .setSingleChoiceItems(PILIHAN_URUT,
                        Math.max(0, Math.min(5, modeUrut())), (d, yang) -> {
                            Ui.prefs(this).edit().putInt("sort_mode", yang).apply();
                            d.dismiss();
                            urutkan(semua);
                            urutkan(diunduh);
                            tampilkanDaftar();
                        })
                .setNegativeButton("Batal", null)
                .show();
    }
}
