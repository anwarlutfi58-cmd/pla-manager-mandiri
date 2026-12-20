package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bagian PengaturanActivity: halaman Izin Aplikasi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanIzin extends PengaturanTeks {
    // ===== Izin Aplikasi =====
    void halamanIzin() {
        TextView judul = halaman("Izin Aplikasi", "izin");
        judul.setContentDescription("Izin Aplikasi");
        fabKembali.setContentDescription("Kembali");
        // Dibuka otomatis di awal: Selesai/Kembali menutup halaman
        // kembali ke Beranda (persis lama), bukan ke menu Pengaturan.
        // Dibuka dari Pengaturan: kembali ke menu Pengaturan.
        final boolean dariAwal = getIntent() != null
                && getIntent().getBooleanExtra("izin_awal", false);
        if (dariAwal) fabKembali.setOnClickListener(v -> finish());
        java.util.Set<String> daftar = new java.util.HashSet<>(
                java.util.Arrays.asList(com.pla.manajermandiri.mesin
                        .MesinKolomSaklar.daftarIzin(Build.VERSION.SDK_INT)));
        Ui.teks(this, isi, "Semua izin yang dibutuhkan PLA Manajer dikumpulkan di halaman ini, "
                + "supaya tidak ada permintaan izin yang muncul tiba-tiba di tengah pemakaian. "
                + "Berikan yang kamu mau sekarang, atau lewati dulu — izin yang dilewati tetap "
                + "bisa diminta oleh fiturnya saat dipakai. Halaman ini bisa dibuka lagi kapan "
                + "pun dari Pengaturan, menu Izin Aplikasi.");
        judulBagian("Izin lewat dialog sistem", null);
        butirIzin("Berkas Media",
                "Menampilkan gambar, audio, dan video di Beranda dan halaman kategori.",
                () -> {
                    if (Build.VERSION.SDK_INT >= 33)
                        return diberikan(Manifest.permission.READ_MEDIA_IMAGES)
                                && diberikan(Manifest.permission.READ_MEDIA_AUDIO)
                                && diberikan(Manifest.permission.READ_MEDIA_VIDEO);
                    if (Build.VERSION.SDK_INT >= 30)
                        return diberikan(Manifest.permission.READ_EXTERNAL_STORAGE);
                    return diberikan(Manifest.permission.READ_EXTERNAL_STORAGE)
                            && diberikan(Manifest.permission.WRITE_EXTERNAL_STORAGE);
                },
                () -> {
                    String[] izin;
                    if (Build.VERSION.SDK_INT >= 33)
                        izin = new String[]{Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_AUDIO,
                                Manifest.permission.READ_MEDIA_VIDEO};
                    else if (Build.VERSION.SDK_INT >= 30)
                        izin = new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
                    else
                        izin = new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE};
                    requestPermissions(izin, 41);
                });
        if (daftar.contains("notifikasi"))
            butirIzin("Notifikasi",
                    "Menampilkan notifikasi pemutar musik, kolom kode penyambungan ADB, dan layanan yang sedang berjalan.",
                    () -> diberikan(Manifest.permission.POST_NOTIFICATIONS),
                    () -> requestPermissions(
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42));
        if (daftar.contains("bluetooth"))
            butirIzin("Bluetooth",
                    "Menampilkan nama perangkat Bluetooth yang tersambung untuk keluaran suara pemutar dan Pemisah Suara.",
                    () -> diberikan(Manifest.permission.BLUETOOTH_CONNECT),
                    () -> requestPermissions(
                            new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 43));
        judulBagian("Izin lewat halaman Pengaturan", null);
        if (daftar.contains("semua_berkas"))
            butirIzin("Akses Semua Berkas",
                    "Membuka, memindah, menyalin, dan mengelola semua berkas di memori internal dan kartu SD.",
                    () -> Environment.isExternalStorageManager(),
                    () -> {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            try {
                                startActivity(new Intent(
                                        Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                            } catch (Exception ignored) {}
                        }
                    });
        if (daftar.contains("pasang_apk"))
            butirIzin("Pasang Aplikasi dari Berkas APK",
                    "Memasang aplikasi saat kamu membuka berkas APK dari pengelola berkas.",
                    () -> getPackageManager().canRequestPackageInstalls(),
                    () -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception ignored) {}
                    });
        if (daftar.contains("nada-dering")) butirIzin("Pasang Nada Dering",
                "Memasang hasil edit audio langsung sebagai nada dering utama HP.",
                () -> Settings.System.canWrite(this),
                () -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {}
                });
        Button selesai = Ui.tombol(this, isi, "Selesai",
                v -> { if (dariAwal) finish(); else menuUtama(); });
        selesai.setMinHeight(dp(56));
        selesai.setContentDescription("Selesai. Tutup halaman izin aplikasi.");
    }

    boolean diberikan(String izin) {
        return checkSelfPermission(izin) == PackageManager.PERMISSION_GRANTED;
    }

    void butirIzin(String nama, String tujuan, PemeriksaIzin pemeriksa, Runnable aksi) {
        TextView judul = Ui.teks(this, isi, nama);
        judul.setTypeface(judul.getTypeface(), Typeface.BOLD);
        Ui.teks(this, isi, tujuan);
        TextView status = Ui.teks(this, isi, "");
        Button tombol = Ui.tombol(this, isi, "Berikan Izin", v -> aksi.run());
        Runnable segarkan = () -> {
            boolean ok;
            try { ok = pemeriksa.sudah(); } catch (Exception e) { ok = false; }
            status.setText(ok ? "Status: sudah diberikan" : "Status: belum diberikan");
            tombol.setText(ok ? "Sudah Diberikan" : "Berikan Izin");
            tombol.setContentDescription(ok ? "Izin " + nama + " sudah diberikan"
                    : "Berikan izin " + nama + ". " + tujuan);
            tombol.setEnabled(!ok);
        };
        penyegarIzin.add(segarkan);
        segarkan.run();
    }

    public void onRequestPermissionsResult(int kode, String[] izin, int[] hasil) {
        super.onRequestPermissionsResult(kode, izin, hasil);
        for (Runnable r : penyegarIzin) r.run();
    }
}
