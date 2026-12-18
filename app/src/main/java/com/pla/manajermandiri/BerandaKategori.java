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

/** Bagian MainActivity: hitungan kategori MediaStore Beranda.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaKategori extends BerandaPenyimpanan {
    /**
     * Statistik per koleksi MediaStore persis lama; tiap bagian
     * pengecualiannya sendiri-sendiri. Nilai [ukuran, jumlah].
     */
    Map<String, long[]> hitungSemuaKategori() {
        Map<String, long[]> hasil = new HashMap<>();
        hasil.put("gambar", statistikKoleksi(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI));
        hasil.put("audio", statistikKoleksi(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI));
        hasil.put("video", statistikKoleksi(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI));
        long[][] dokUnduh = statistikBerkas();
        hasil.put("dokumen", dokUnduh[0]);
        hasil.put("unduhan", dokUnduh[1]);
        return hasil;
    }

    String klausaSembunyiTitik(boolean sembunyiTitik) {
        if (!sembunyiTitik) return null;
        String nama = MediaStore.MediaColumns.DISPLAY_NAME;
        StringBuilder sb = new StringBuilder(
                "(" + nama + " IS NULL OR " + nama + " NOT LIKE '.%')");
        if (Build.VERSION.SDK_INT >= 29) {
            String rel = MediaStore.MediaColumns.RELATIVE_PATH;
            sb.append(" AND (").append(rel).append(" IS NULL OR ")
                    .append(rel).append(" NOT LIKE '.%')");
            sb.append(" AND (").append(rel).append(" IS NULL OR ")
                    .append(rel).append(" NOT LIKE '%/.%')");
        } else {
            String data = MediaStore.MediaColumns.DATA;
            sb.append(" AND (").append(data).append(" IS NULL OR ")
                    .append(data).append(" NOT LIKE '%/.%')");
        }
        return sb.toString();
    }

    long[] statistikKoleksi(Uri uri) {
        long ukuran = 0, jumlah = 0;
        try {
            SharedPreferences p = Ui.prefs(this);
            boolean sembunyiTitik = p.getBoolean("sembunyi_titik", true);
            Set<String> tersembunyi = p.getStringSet("tersembunyi", new HashSet<>());
            boolean adaRel = Build.VERSION.SDK_INT >= 29;
            List<String> proyeksi = new ArrayList<>(java.util.Arrays.asList(
                    MediaStore.MediaColumns.DATA,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DISPLAY_NAME));
            if (adaRel) proyeksi.add(MediaStore.MediaColumns.RELATIVE_PATH);
            String pengecualian = klausaSembunyiTitik(sembunyiTitik);
            String seleksi = pengecualian != null
                    ? MediaStore.MediaColumns.SIZE + " > 0 AND (" + pengecualian + ")"
                    : MediaStore.MediaColumns.SIZE + " > 0";
            try (Cursor c = getContentResolver().query(uri,
                    proyeksi.toArray(new String[0]), seleksi, null, null)) {
                if (c != null) {
                    int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                    int idxUkuran = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
                    int idxNama = c.getColumnIndex(
                            MediaStore.MediaColumns.DISPLAY_NAME);
                    int idxRel = adaRel ? c.getColumnIndex(
                            MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                    while (c.moveToNext()) {
                        String path = idxData >= 0 ? c.getString(idxData) : null;
                        if (path == null || path.isEmpty()) continue;
                        if (MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                        if (!new File(path).exists()) continue;
                        String nama = idxNama >= 0 ? c.getString(idxNama) : null;
                        String rel = idxRel >= 0 ? c.getString(idxRel) : null;
                        if (sembunyiTitik && MesinPenyimpanan.barisTersembunyi(
                                nama, rel, path)) continue;
                        if (MesinDaftar.tersembunyiOlehPengguna(path, tersembunyi))
                            continue;
                        ukuran += idxUkuran >= 0 ? c.getLong(idxUkuran) : 0;
                        jumlah++;
                    }
                }
            }
        } catch (Exception ignored) { /* statistik kosong/parsial */ }
        return new long[]{ukuran, jumlah};
    }

    /** Satu lintasan MediaStore.Files: dokumen (ekstensi/MIME) + Download akar. */
    long[][] statistikBerkas() {
        long[] dok = new long[2];
        long[] unduh = new long[2];
        try {
            SharedPreferences p = Ui.prefs(this);
            boolean sembunyiTitik = p.getBoolean("sembunyi_titik", true);
            Set<String> tersembunyi = p.getStringSet("tersembunyi", new HashSet<>());
            boolean adaRel = Build.VERSION.SDK_INT >= 29;
            List<String> proyeksi = new ArrayList<>(java.util.Arrays.asList(
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATA,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.Files.FileColumns.MEDIA_TYPE));
            if (adaRel) proyeksi.add(MediaStore.MediaColumns.RELATIVE_PATH);
            String pengecualian = klausaSembunyiTitik(sembunyiTitik);
            String seleksi = pengecualian != null
                    ? MediaStore.MediaColumns.SIZE + " > 0 AND (" + pengecualian + ")"
                    : MediaStore.MediaColumns.SIZE + " > 0";
            try (Cursor c = getContentResolver().query(
                    MediaStore.Files.getContentUri("external"),
                    proyeksi.toArray(new String[0]), seleksi, null, null)) {
                if (c != null) {
                    int idxUkuran = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
                    int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                    int idxNama = c.getColumnIndex(
                            MediaStore.MediaColumns.DISPLAY_NAME);
                    int idxMime = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE);
                    int idxRel = adaRel ? c.getColumnIndex(
                            MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                    while (c.moveToNext()) {
                        String path = idxData >= 0 ? c.getString(idxData) : null;
                        if (path == null || path.isEmpty()) continue;
                        if (MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                        if (!new File(path).exists()) continue;
                        String nama = idxNama >= 0 ? c.getString(idxNama) : null;
                        String rel = idxRel >= 0 ? c.getString(idxRel) : null;
                        if (sembunyiTitik && MesinPenyimpanan.barisTersembunyi(
                                nama, rel, path)) continue;
                        if (MesinDaftar.tersembunyiOlehPengguna(path, tersembunyi))
                            continue;
                        long ukuran = idxUkuran >= 0 ? c.getLong(idxUkuran) : 0;
                        String mime = idxMime >= 0 ? c.getString(idxMime) : null;
                        if (MesinDaftar.dokumenDari(nama, mime)) {
                            dok[0] += ukuran;
                            dok[1]++;
                        }
                        if (MesinDaftar.diFolderUnduhanAkar(path)) {
                            unduh[0] += ukuran;
                            unduh[1]++;
                        }
                    }
                }
            }
        } catch (Exception ignored) { /* statistik kosong/parsial */ }
        return new long[][]{dok, unduh};
    }
}
