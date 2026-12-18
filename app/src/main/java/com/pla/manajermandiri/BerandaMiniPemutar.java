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

/** Bagian MainActivity: mini player pemutar terakhir di Beranda.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaMiniPemutar extends BerandaSegarkan {
    // ===== Mini player pemutar terakhir =====

    void segarkanMini() {
        if (miniBar == null) return;
        SharedPreferences p = Ui.prefs(this);
        String pathKini = PemutarService.berkasKini;
        String pathSimpanan = p.getString("terakhir_path", "");
        File berkasSimpanan = pathSimpanan != null && !pathSimpanan.isEmpty()
                ? new File(pathSimpanan) : null;
        boolean adaSimpanan = berkasSimpanan != null && berkasSimpanan.exists();
        String pathTampil = pathKini != null ? pathKini : pathSimpanan;
        if (!miniDitutupJalur.isEmpty()
                && pathTampil != null && !pathTampil.equals(miniDitutupJalur))
            miniDitutupJalur = "";
        if (!p.getBoolean("mini_player", true)
                || (pathKini == null && !adaSimpanan)
                || (!miniDitutupJalur.isEmpty()
                        && miniDitutupJalur.equals(pathTampil))) {
            miniBar.setVisibility(View.GONE);
            return;
        }
        String judul = pathKini != null ? new File(pathKini).getName()
                : p.getString("terakhir_judul", "");
        if (judul == null || judul.isEmpty())
            judul = berkasSimpanan != null ? berkasSimpanan.getName() : "";
        boolean putar = pathKini != null && PemutarService.berbunyi;
        int total = p.getInt("antrean_total", 0);
        if (total <= 1 && pathTampil != null) sembuhkanAntreanMini(pathTampil);
        String barisAntrean = total > 0
                ? "Lagu " + (p.getInt("antrean_indeks", 0) + 1) + " dari " + total
                : "";
        miniBar.setVisibility(View.VISIBLE);
        miniJudul.setText(judul);
        miniAntrean.setText(barisAntrean);
        miniAntrean.setVisibility(barisAntrean.isEmpty() ? View.GONE : View.VISIBLE);
        miniJudul.setContentDescription("Pemutar terakhir: " + judul + "."
                + (barisAntrean.isEmpty() ? "" : " " + barisAntrean + ".")
                + " Ketuk untuk membuka pemutar.");
        String labelPutar = putar ? "Jeda" : "Putar";
        miniPutar.setText(labelPutar);
        miniPutar.setContentDescription(labelPutar);
    }

    void sembuhkanAntreanMini(String path) {
        if (path.isEmpty() || !new File(path).exists()) return;
        if (miniSembuhJalur.equals(path) || miniSembuhSatuJalur.equals(path))
            return;
        miniSembuhJalur = path;
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            PemutarService.HasilPulih hasil = pulih;
            runOnUiThread(() -> {
                miniSembuhJalur = "";
                if (hasil != null && hasil.antrean.size() > 1
                        && path.equals(PemutarService.berkasKini))
                    PemutarService.perbaruiAntrean(this, hasil.antrean, hasil.indeks);
                if (hasil == null || hasil.antrean.size() <= 1)
                    miniSembuhSatuJalur = path;
                else if (miniSembuhSatuJalur.equals(path))
                    miniSembuhSatuJalur = "";
                segarkanMini();
            });
        }).start();
    }

    void ketukPutarMini() {
        String pathKini = PemutarService.berkasKini;
        SharedPreferences p = Ui.prefs(this);
        if (pathKini != null
                && (PemutarService.berbunyi || p.getInt("antrean_total", 0) > 1)) {
            PemutarService.perintah(this, "putar_jeda");
            miniPutar.postDelayed(this::segarkanMini, 400);
            return;
        }
        String path = pathKini != null ? pathKini
                : p.getString("terakhir_path", "");
        if (path == null || path.isEmpty() || !new File(path).exists()) {
            segarkanMini();
            return;
        }
        int posisiAwal = pathKini != null ? PemutarService.posisiMs()
                : p.getInt("terakhir_posisi_ms", 0);
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            List<String> antrean = pulih != null ? pulih.antrean
                    : java.util.Collections.singletonList(path);
            int indeks = pulih != null ? pulih.indeks : 0;
            runOnUiThread(() -> {
                if (pathKini != null) {
                    PemutarService.perbaruiAntrean(this, antrean, indeks);
                    PemutarService.perintah(this, "lanjut");
                } else {
                    PemutarService.putarDaftar(this, antrean, indeks, posisiAwal);
                }
                miniPutar.postDelayed(this::segarkanMini, 400);
            });
        }).start();
    }

    void bukaPemutarPenuhDariBeranda() {
        String pathKini = PemutarService.berkasKini;
        SharedPreferences p = Ui.prefs(this);
        String path = pathKini != null ? pathKini
                : p.getString("terakhir_path", "");
        if (path == null || path.isEmpty() || !new File(path).exists()) {
            segarkanMini();
            return;
        }
        int posisiAwal = pathKini == null ? p.getInt("terakhir_posisi_ms", 0) : 0;
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            List<String> antrean = pulih != null ? pulih.antrean
                    : java.util.Collections.singletonList(path);
            int indeks = pulih != null ? pulih.indeks : 0;
            runOnUiThread(() -> {
                Intent i = new Intent(this, PemutarActivity.class);
                i.putStringArrayListExtra("file_paths", new ArrayList<>(antrean));
                i.putExtra("start_path", path);
                i.putExtra("start_index", indeks);
                if (pathKini == null) i.putExtra("start_position_ms", posisiAwal);
                startActivity(i);
            });
        }).start();
    }
}
