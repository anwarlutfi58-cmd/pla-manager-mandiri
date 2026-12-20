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

/** Bagian MainActivity: pembaruan berkas otomatis Beranda.
 * Tanpa tombol Segarkan: setiap Beranda tampil lagi, berkas
 * baru/hasil editor didaftarkan ke MediaStore dan hitungan
 * kategori diperbarui sendiri di latar, tanpa restart.
 * Ubah bagian ini hanya di berkas ini.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaSegarkan extends BerandaKategori {
    void segarkanOtomatis() {
        if (segarkanBerjalan) return;
        long kini = System.currentTimeMillis();
        // Pindai penuh paling sering 20 detik sekali; di antara
        // itu hitungan cepat saja (hasil editor sudah langsung
        // terdaftar saat disimpan, jadi tetap muncul).
        if (kini - segarkanOtomatisTerakhir < 20000) {
            muatStatistikKategori();
            return;
        }
        segarkanOtomatisTerakhir = kini;
        segarkanBerjalan = true;
        if (tugasKategori != null) tugasKategori.cancel(true);
        final int gen = generasiKategori.incrementAndGet();
        tugasKategori = latarKategori.submit(() -> {
            try {
                Ui.pindaiUlangMedia(this);
                Map<String, long[]> sesudahMap = hitungSemuaKategori();
                simpanCacheKategori();
                if (gen != generasiKategori.get() || isFinishing()) return;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    terapkanStatistik(sesudahMap);
                    segarkanPenyimpanan();
                });
            } catch (Exception ignored) {
            } finally {
                segarkanBerjalan = false;
            }
        });
    }
}
