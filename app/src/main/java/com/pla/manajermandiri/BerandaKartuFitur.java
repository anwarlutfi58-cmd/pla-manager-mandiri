package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.pla.manajermandiri.mesin.MesinDaftar;
import com.pla.manajermandiri.mesin.MesinPenyimpanan;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** Bagian MainActivity: kartu fitur/kategori, buka layar dan pemilih berkas editor.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaKartuFitur extends BerandaLayar {
    void mulaiGrid() { barisGridKini = null; isiGridKini = 0; }

    Button tombolKartu(String label, View.OnClickListener klik) {
        if (barisGridKini == null || isiGridKini >= 3) {
            barisGridKini = new LinearLayout(this);
            barisGridKini.setOrientation(LinearLayout.HORIZONTAL);
            isi.addView(barisGridKini, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            isiGridKini = 0;
        }
        Button b = Ui.tombol(this, barisGridKini, label, klik);
        b.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        b.setTextSize(12);
        b.setMinHeight(Ui.dp(this, 72));
        b.setMinimumHeight(Ui.dp(this, 72));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        int padKartu = Ui.dp(this, 8);
        b.setPadding(padKartu, padKartu, padKartu, padKartu);
        // Ikon buatan sendiri di atas label, persis lama (40dp,
        // penyimpanan 48dp); label TalkBack tetap nama menunya.
        IkonGambar.pasangKartu(this, b, label);
        isiGridKini++;
        return b;
    }

    Button tombolMiniBeranda(String label, View.OnClickListener klik) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(this, b);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setMinHeight(Ui.dp(this, 44));
        b.setMinimumHeight(Ui.dp(this, 44));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        b.setOnClickListener(klik);
        miniBar.addView(b);
        return b;
    }

    Button kartuFitur(String label, String kunci, Boolean bawaan,
                      View.OnClickListener klik) {
        Button b = tombolKartu(label, klik);
        kartu.put(kunci, b);
        kartuBawaan.put(kunci, bawaan);
        return b;
    }

    void selaraskanKartu() {
        SharedPreferences p = Ui.prefs(this);
        for (Map.Entry<String, Button> e : kartu.entrySet()) {
            Boolean bawaan = kartuBawaan.get(e.getKey());
            boolean tampil;
            if (bawaan == null) {
                // Saklar tampil terpisah dari saklar layanan, pola
                // equalizer: Equalizer show_equalizer_on_home
                // (migrasi tampil_equalizer, lalu eq_enabled);
                // Pemisah Suara show_pemisah_on_home (migrasi ikut
                // pemisah_aktif lama supaya tombol tidak hilang
                // sendiri). Sesudah kunci tampil ada, mematikan
                // layanan di dalam menu tidak menghilangkan tombol.
                boolean pemisah = "show_pemisah_on_home".equals(e.getKey());
                String kunciLama = pemisah ? null : "tampil_equalizer";
                String kunciLayanan = pemisah ? "pemisah_aktif" : "eq_enabled";
                tampil = com.pla.manajermandiri.mesin.MesinKolomSaklar
                        .tampilKartu(p.contains(e.getKey()),
                                p.getBoolean(e.getKey(), false),
                                kunciLama != null && p.contains(kunciLama),
                                kunciLama != null
                                        && p.getBoolean(kunciLama, false),
                                p.getBoolean(kunciLayanan, false));
            } else {
                tampil = p.getBoolean(e.getKey(), bawaan);
            }
            e.getValue().setVisibility(tampil ? View.VISIBLE : View.GONE);
        }
    }

    void kategori(String nama, String kunci) {
        Button b = tombolKartu(nama + ", 0 MB (0)", v -> {
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("kategori", kunci);
            startActivity(i);
        });
        btnKategori.put(kunci, b);
    }

    void buka(Class<?> kelas) { startActivity(new Intent(this, kelas)); }

    void bukaPenjelajah(String path) {
        Intent i = new Intent(this, BerkasActivity.class);
        i.putExtra("initial_path", path);
        startActivity(i);
    }

    void bukaKartuSd() {
        File sd = Penyimpanan.akarSdLama(this);
        if (sd != null) bukaPenjelajah(sd.getAbsolutePath());
        else Ui.toast(this, "SD tidak ada");
    }

    /** PLA Edit Foto/Audio: pemilih sistem dulu, baru editor. */
    void pilihBerkas(String mime, int kode) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType(mime);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(i, kode); }
        catch (Exception e) { Ui.toast(this, "Gagal: " + e.getMessage()); }
    }

    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        if (hasil != RESULT_OK || data == null || data.getData() == null) {
            // Kembali dari halaman akses semua berkas: hitung ulang.
            segarkanPenyimpanan();
            muatStatistikKategori();
            segarkanMini();
            return;
        }
        Uri uri = data.getData();
        if (kode == KODE_PILIH_GAMBAR)
            tanganiBerkasPilihan(uri, EditorFotoActivity.class);
        else if (kode == KODE_PILIH_AUDIO)
            tanganiBerkasPilihan(uri, EditorAudioActivity.class);
    }

    void tanganiBerkasPilihan(Uri uri, Class<?> tujuan) {
        new Thread(() -> {
            try {
                String nama = "temp_file";
                Cursor c = null;
                try {
                    c = getContentResolver().query(uri, null, null, null, null);
                    if (c != null) {
                        int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (idx >= 0 && c.moveToFirst()) nama = c.getString(idx);
                    }
                } finally { if (c != null) c.close(); }
                File sementara = new File(getCacheDir(), nama);
                try (java.io.InputStream masuk =
                             getContentResolver().openInputStream(uri);
                     FileOutputStream keluar = new FileOutputStream(sementara)) {
                    if (masuk == null) throw new Exception("berkas kosong");
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
                }
                runOnUiThread(() -> {
                    Intent i = new Intent(this, tujuan);
                    i.putExtra("file_path", sementara.getAbsolutePath());
                    i.putExtra("path", sementara.getAbsolutePath());
                    startActivity(i);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
}
