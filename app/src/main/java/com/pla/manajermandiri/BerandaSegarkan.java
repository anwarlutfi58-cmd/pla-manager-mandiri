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

/** Bagian MainActivity: segarkan dan pindai ulang media.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaSegarkan extends BerandaKategori {
    // ===== Segarkan: pindai ulang media persis MediaRescanHelper lama =====

    void segarkanDariTombol() {
        if (segarkanBerjalan) return;
        segarkanBerjalan = true;
        btnSegarkan.setEnabled(false);
        if (tugasKategori != null) tugasKategori.cancel(true);
        final int gen = generasiKategori.incrementAndGet();
        tugasKategori = latarKategori.submit(() -> {
            try {
                long sebelum = totalJumlah(hitungSemuaKategori());
                pindaiUlangMedia();
                Map<String, long[]> sesudahMap = hitungSemuaKategori();
                long ditambah = totalJumlah(sesudahMap) - sebelum;
                if (gen != generasiKategori.get() || isFinishing()) return;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    terapkanStatistik(sesudahMap);
                    segarkanPenyimpanan();
                    Ui.toast(this, ditambah > 0
                            ? "Disegarkan — " + ditambah + " berkas baru ditemukan"
                            : "Disegarkan");
                    Ui.nadaSelesai(this, Ui.NADA_SEGARKAN);
                });
            } catch (Exception ignored) {
            } finally {
                segarkanBerjalan = false;
                runOnUiThread(() -> btnSegarkan.setEnabled(true));
            }
        });
    }

    long totalJumlah(Map<String, long[]> semua) {
        long total = 0;
        for (long[] s : semua.values()) total += s[1];
        return total;
    }

    /**
     * Pendamaian dua arah: baris basi dihapus (volume terpasang),
     * berkas baru diserahkan ke pemindai per kelompok 400 dengan
     * batas waktu sendiri-sendiri.
     */
    void pindaiUlangMedia() {
        List<String> untukDipindai = damaiMedia();
        if (untukDipindai.isEmpty()) return;
        for (int mulai = 0; mulai < untukDipindai.size(); mulai += 400) {
            List<String> kelompok = untukDipindai.subList(mulai,
                    Math.min(untukDipindai.size(), mulai + 400));
            pindaiKelompok(kelompok.toArray(new String[0]));
        }
    }

    void pindaiKelompok(String[] jalur) {
        final java.util.concurrent.CountDownLatch selesai =
                new java.util.concurrent.CountDownLatch(jalur.length);
        try {
            MediaScannerConnection.scanFile(this, jalur, null,
                    (path, uri) -> selesai.countDown());
            selesai.await(30, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {}
    }

    List<String> damaiMedia() {
        List<String> jalurDisk = kumpulkanJalurDisk();
        Set<String> setDisk = new HashSet<>(jalurDisk);
        Map<String, Long> terindeks = new HashMap<>();
        Uri uriBerkas = MediaStore.Files.getContentUri("external");
        try (Cursor c = getContentResolver().query(uriBerkas,
                new String[]{MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DATA}, null, null, null)) {
            if (c != null) {
                int idxId = c.getColumnIndex(MediaStore.MediaColumns._ID);
                int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                while (c.moveToNext()) {
                    String path = idxData >= 0 ? c.getString(idxData) : null;
                    if (path != null && !path.isEmpty() && idxId >= 0)
                        terindeks.put(path, c.getLong(idxId));
                }
            }
        } catch (Exception ignored) {}

        List<String> untukDipindai = new ArrayList<>();
        if (!terindeks.isEmpty()) {
            for (Map.Entry<String, Long> e : terindeks.entrySet()) {
                String path = e.getKey();
                if (setDisk.contains(path)) continue;
                if (new File(path).exists()) continue;
                if (MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                if (!volumeTerpasang(path)) continue;
                try {
                    getContentResolver().delete(ContentUris.withAppendedId(
                            uriBerkas, e.getValue()), null, null);
                } catch (Exception ignored) {}
                untukDipindai.add(path);
            }
        }
        for (String path : jalurDisk)
            if (!terindeks.containsKey(path)) untukDipindai.add(path);
        return untukDipindai;
    }

    boolean volumeTerpasang(String path) {
        if (!path.startsWith("/storage/")) return false;
        String sisa = path.substring("/storage/".length());
        int garis = sisa.indexOf('/');
        String pertama = garis >= 0 ? sisa.substring(0, garis) : sisa;
        String akar;
        if (pertama.equals("emulated")) {
            String sisa2 = sisa.substring("emulated/".length());
            int garis2 = sisa2.indexOf('/');
            String kedua = garis2 >= 0 ? sisa2.substring(0, garis2) : sisa2;
            akar = "/storage/emulated/" + kedua;
        } else {
            akar = "/storage/" + pertama;
        }
        try { return new File(akar).isDirectory(); }
        catch (Exception e) { return false; }
    }

    List<String> kumpulkanJalurDisk() {
        List<String> hasil = new ArrayList<>();
        Set<String> terlihat = new HashSet<>();
        List<File> akarVolume = new ArrayList<>();
        try { akarVolume.add(Environment.getExternalStorageDirectory()); }
        catch (Exception ignored) {}
        File sd = Penyimpanan.akarSdLama(this);
        if (sd != null && !akarVolume.contains(sd)) akarVolume.add(sd);
        for (File akar : akarVolume) {
            File sendiri = new File(akar, "PlaProjects");
            if (sendiri.isDirectory()) telusuri(sendiri, hasil, terlihat);
        }
        for (File akar : akarVolume) telusuri(akar, hasil, terlihat);
        return hasil;
    }

    void telusuri(File mulai, List<String> hasil, Set<String> terlihat) {
        java.util.ArrayDeque<File> tumpukan = new java.util.ArrayDeque<>();
        tumpukan.addLast(mulai);
        while (!tumpukan.isEmpty() && hasil.size() < 200000) {
            File dir = tumpukan.removeLast();
            File[] anak;
            try { anak = dir.listFiles(); } catch (Exception e) { anak = null; }
            if (anak == null) continue;
            for (File anakBerkas : anak) {
                if (hasil.size() >= 200000) break;
                if (anakBerkas.isDirectory()) {
                    if (folderDilewati(anakBerkas)) continue;
                    tumpukan.addLast(anakBerkas);
                } else if (anakBerkas.isFile()) {
                    String ext = MesinDaftar.ekstensiNama(anakBerkas.getName());
                    if (EKSTENSI_PINDAI.contains(ext)
                            && terlihat.add(anakBerkas.getAbsolutePath()))
                        hasil.add(anakBerkas.getAbsolutePath());
                }
            }
        }
    }

    boolean folderDilewati(File dir) {
        String p = dir.getAbsolutePath();
        if (p.endsWith("/Android/data") || p.endsWith("/Android/obb")) return true;
        String nama = dir.getName();
        if (nama.length() > 1 && nama.startsWith(".")) return true;
        try { return new File(dir, ".nomedia").exists(); }
        catch (Exception e) { return false; }
    }
}
