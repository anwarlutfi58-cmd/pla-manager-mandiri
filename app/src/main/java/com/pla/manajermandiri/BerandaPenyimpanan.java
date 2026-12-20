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

/** Bagian MainActivity: angka penyimpanan dan label kategori Beranda.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaPenyimpanan extends BerandaIzin {
    /** Daftar berkas per kategori dari pindai yang sama dengan
     * hitungan Beranda; disimpan ke cacheMedia supaya kategori
     * yang jumlahnya sudah tampil langsung terbuka tanpa
     * memindai ulang (seperti File Manager Plus). */
    final Map<String, List<File>> daftarKategoriTerakhir = new HashMap<>();
    // ===== Angka penyimpanan (pekerjaan latar terpisah) =====

    void segarkanPenyimpanan() {
        if (tugasPenyimpanan != null) tugasPenyimpanan.cancel(true);
        final int gen = generasiPenyimpanan.incrementAndGet();
        tugasPenyimpanan = latarPenyimpanan.submit(() -> {
            String internal;
            try { internal = Penyimpanan.infoInternal(this); }
            catch (Exception e) { internal = "Tidak tersedia"; }
            String sd;
            try { sd = Penyimpanan.infoSd(this); }
            catch (Exception e) { sd = "Tidak tersedia"; }
            if (gen != generasiPenyimpanan.get() || isFinishing()) return;
            String labelInternal = "Memori Internal, " + internal;
            String labelSd = "Kartu SD, " + sd;
            runOnUiThread(() -> {
                if (gen != generasiPenyimpanan.get() || isFinishing()) return;
                pasangLabel(btnInternal, labelInternal);
                pasangLabel(btnSd, labelSd);
            });
        });
    }

    void pasangLabel(Button b, String label) {
        if (b == null) return;
        b.setText(label);
        b.setContentDescription(label);
    }

    // ===== Hitungan kategori =====

    void muatStatistikKategori() {
        if (segarkanBerjalan) return;
        if (tugasKategori != null) tugasKategori.cancel(true);
        final int gen = generasiKategori.incrementAndGet();
        tugasKategori = latarKategori.submit(() -> {
            String keadaanSembunyiAwal = keadaanSembunyi();
            Map<String, long[]> semua = hitungSemuaKategori();
            if (!keadaanSembunyi().equals(keadaanSembunyiAwal))
                semua = hitungSemuaKategori();
            simpanCacheKategori();
            if (gen != generasiKategori.get() || isFinishing()) return;
            Map<String, long[]> hasil = semua;
            runOnUiThread(() -> {
                if (gen != generasiKategori.get() || isFinishing()) return;
                terapkanStatistik(hasil);
            });
        });
    }

    /** Cache daftar hasil pindai terakhir: jumlah yang tampil
     * dan daftar yang dibuka dari pindai yang sama, jadi ketuk
     * kategori langsung terbuka tanpa loading ulang. */
    void simpanCacheKategori() {
        SharedPreferences p = Ui.prefs(this);
        String akhirKunci = "|" + p.getBoolean("sembunyi_titik", true)
                + "|" + p.getStringSet("tersembunyi",
                        new HashSet<>()).hashCode();
        for (Map.Entry<String, List<File>> e
                : daftarKategoriTerakhir.entrySet())
            BerkasDasar.cacheMedia.put(e.getKey() + akhirKunci,
                    e.getValue());
    }

    String keadaanSembunyi() {
        SharedPreferences p = Ui.prefs(this);
        Set<String> s = p.getStringSet("tersembunyi", new HashSet<>());
        return p.getBoolean("sembunyi_titik", true) + "|" + s.hashCode()
                + "|" + s.size();
    }

    void terapkanStatistik(Map<String, long[]> semua) {
        pasangKategori("gambar", "Gambar", semua.get("gambar"));
        pasangKategori("audio", "Audio", semua.get("audio"));
        pasangKategori("video", "Video", semua.get("video"));
        pasangKategori("dokumen", "Dokumen", semua.get("dokumen"));
        pasangKategori("unduhan", "Download", semua.get("unduhan"));
        pasangLabel(btnAplikasi, "Aplikasi, Ketuk untuk lihat");
    }

    void pasangKategori(String kunci, String nama, long[] stat) {
        long ukuran = stat != null ? stat[0] : 0;
        long jumlah = stat != null ? stat[1] : 0;
        pasangLabel(btnKategori.get(kunci), nama + ", "
                + MesinPenyimpanan.formatUkuran(ukuran) + " (" + jumlah + ")");
    }
}
