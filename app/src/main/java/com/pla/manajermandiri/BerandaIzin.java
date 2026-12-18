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

/** Bagian MainActivity: izin penyimpanan dan halaman izin pemasangan baru.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaIzin extends BerandaKartuFitur {
    // ===== Izin persis lama =====

    boolean aksesPenyimpananLengkap() {
        boolean semuaBerkas = Build.VERSION.SDK_INT >= 30
                ? Environment.isExternalStorageManager()
                : checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                        == PackageManager.PERMISSION_GRANTED;
        boolean media = true;
        if (Build.VERSION.SDK_INT >= 33) {
            media = checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)
                            == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO)
                            == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)
                            == PackageManager.PERMISSION_GRANTED;
        }
        return semuaBerkas && media;
    }

    void mintaIzinPenyimpananPertama() {
        if (aksesPenyimpananLengkap()) return;
        SharedPreferences p = Ui.prefs(this);
        if (p.getBoolean("izin_penyimpanan_diminta", false)) return;
        p.edit().putBoolean("izin_penyimpanan_diminta", true).apply();
        new AlertDialog.Builder(this)
                .setTitle("Izin Penyimpanan")
                .setMessage("PLA Manajer perlu izin membaca memori telepon dan "
                        + "kartu SD agar bisa menampilkan berkas, gambar, audio, "
                        + "video, dokumen, dan unduhanmu. Izin ini diminta sekali "
                        + "di awal, supaya nanti membuka Memori Telepon atau "
                        + "Kartu SD langsung jalan tanpa ditanya lagi.")
                .setPositiveButton("Izinkan", (d, w) -> lakukanMintaIzin())
                .setNegativeButton("Nanti Saja", null)
                .show();
    }

    void lakukanMintaIzin() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_AUDIO,
                    Manifest.permission.READ_MEDIA_VIDEO}, KODE_IZIN_MEDIA);
        } else if (Build.VERSION.SDK_INT >= 30) {
            mungkinMintaAksesSemuaBerkas();
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, KODE_IZIN_MEDIA);
        }
    }

    void mungkinMintaAksesSemuaBerkas() {
        if (Build.VERSION.SDK_INT >= 30
                && !Environment.isExternalStorageManager()) {
            try {
                Intent i = new Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivityForResult(i, 64);
            } catch (Exception e) {
                try {
                    startActivityForResult(new Intent(
                            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), 64);
                } catch (Exception ignored) {}
            }
        }
    }

    public void onRequestPermissionsResult(int kode, String[] izin, int[] hasil) {
        super.onRequestPermissionsResult(kode, izin, hasil);
        if (kode == KODE_IZIN_MEDIA) {
            mungkinMintaAksesSemuaBerkas();
            // Hitung ulang sesudah izin: angka tidak lagi nol.
            segarkanPenyimpanan();
            muatStatistikKategori();
        }
    }

    /** Halaman Izin Aplikasi sekali pada pemasangan baru. */
    boolean mungkinTampilIzinPemasanganBaru() {
        SharedPreferences p = Ui.prefs(this);
        if (p.getBoolean("izin_awal_selesai", false)) return false;
        p.edit().putBoolean("izin_awal_selesai", true).apply();
        boolean pemasanganBaru;
        try {
            android.content.pm.PackageInfo info =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            pemasanganBaru = info.firstInstallTime == info.lastUpdateTime;
        } catch (Exception e) { pemasanganBaru = false; }
        if (!pemasanganBaru) return false;
        p.edit().putBoolean("izin_penyimpanan_diminta", true).apply();
        Intent i = new Intent(this, PengaturanActivity.class);
        i.putExtra("seksi", "izin");
        startActivity(i);
        return true;
    }
}
