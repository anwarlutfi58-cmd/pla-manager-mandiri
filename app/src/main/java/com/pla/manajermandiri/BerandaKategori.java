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
        List<File> gambar = new ArrayList<>(), audio = new ArrayList<>(),
                video = new ArrayList<>(), dokumen = new ArrayList<>();
        hasil.put("gambar", statistikKoleksi(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, gambar));
        hasil.put("audio", statistikKoleksi(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audio));
        tambahAudioLainKeDaftar(audio);
        hasil.put("video", statistikKoleksi(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video));
        long[][] dokUnduh = statistikBerkas(dokumen);
        hasil.put("dokumen", dokUnduh[0]);
        // Hasil editor dari disk (PlaProjects/Edit_Audio dsb)
        // digabung ke daftar cache DAN hitungan Beranda, supaya
        // berkas baru langsung terhitung dan foldernya ada saat
        // kategori dibuka, walau MediaStore belum memindainya.
        gabungHasilEditor(hasil, "gambar", gambar,
                com.pla.manajermandiri.mesin.MesinFormat
                        .GAMBAR_BISA_EDIT);
        gabungHasilEditor(hasil, "audio", audio,
                com.pla.manajermandiri.mesin.MesinFormatAudio
                        .DIKENALI);
        gabungHasilEditor(hasil, "video", video,
                com.pla.manajermandiri.mesin.MesinFormat
                        .VIDEO_BISA_EDIT);
        gabungHasilEditor(hasil, "dokumen", dokumen,
                MesinDaftar.EKSTENSI_HALAMAN_DOKUMEN);
        hasil.put("unduhan", dokUnduh[1]);
        daftarKategoriTerakhir.clear();
        daftarKategoriTerakhir.put("gambar", gambar);
        daftarKategoriTerakhir.put("audio", audio);
        daftarKategoriTerakhir.put("video", video);
        daftarKategoriTerakhir.put("dokumen", dokumen);
        return hasil;
    }

    void gabungHasilEditor(Map<String, long[]> hasil, String kunci,
            List<File> daftar, Set<String> ekstensi) {
        SharedPreferences p = Ui.prefs(this);
        Set<String> sudahAda = new HashSet<>();
        for (File f : daftar) sudahAda.add(f.getAbsolutePath());
        long[] stat = hasil.get(kunci);
        for (File f : Ui.daftarHasilEditor(this, ekstensi,
                p.getBoolean("sembunyi_titik", true),
                p.getStringSet("tersembunyi", new HashSet<>()))) {
            if (!sudahAda.add(f.getAbsolutePath())) continue;
            daftar.add(f);
            if (stat != null) { stat[0] += f.length(); stat[1]++; }
        }
    }

    /** Format audio di luar tabel Audio (sama seperti kategori
     * Audio): masuk daftar cache, bukan hitungan jumlah lagu
     * Beranda yang tetap dari tabel Audio persis lama. */
    void tambahAudioLainKeDaftar(List<File> hasil) {
        try {
            Set<String> sudahAda = new HashSet<>();
            for (File f : hasil) sudahAda.add(f.getAbsolutePath());
            StringBuilder seleksi = new StringBuilder("(");
            boolean pertama = true;
            for (String ext : com.pla.manajermandiri.mesin
                    .MesinFormatAudio.DIKENALI) {
                if (com.pla.manajermandiri.mesin.MesinFormatAudio
                        .KATEGORI_LAMA.contains(ext)) continue;
                if (!pertama) seleksi.append(" OR ");
                pertama = false;
                seleksi.append(MediaStore.MediaColumns.DATA)
                        .append(" LIKE '%.").append(ext).append("'");
            }
            seleksi.append(")");
            SharedPreferences p = Ui.prefs(this);
            boolean titik = p.getBoolean("sembunyi_titik", true);
            Set<String> sembunyi = p.getStringSet(
                    "tersembunyi", new HashSet<>());
            try (Cursor c = getContentResolver().query(
                    MediaStore.Files.getContentUri("external"),
                    new String[]{MediaStore.MediaColumns.DATA,
                            MediaStore.MediaColumns.DISPLAY_NAME,
                            MediaStore.MediaColumns.SIZE},
                    seleksi.toString(), null, null)) {
                if (c == null) return;
                int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                int idxNama = c.getColumnIndex(
                        MediaStore.MediaColumns.DISPLAY_NAME);
                int idxUkuran = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
                while (c.moveToNext()) {
                    String path = idxData >= 0 ? c.getString(idxData) : null;
                    long ukuran = idxUkuran >= 0 ? c.getLong(idxUkuran) : 0;
                    if (path == null || path.isEmpty() || ukuran <= 0
                            || sudahAda.contains(path)) continue;
                    if (MesinPenyimpanan.jalurAplikasiDikecualikan(path))
                        continue;
                    String nama = idxNama >= 0 ? c.getString(idxNama) : "";
                    if (!com.pla.manajermandiri.mesin.MesinFormatAudio
                            .DIKENALI.contains(
                                    MesinDaftar.ekstensiNama(nama))) continue;
                    if (titik && MesinPenyimpanan.barisTersembunyi(
                            nama, null, path)) continue;
                    if (MesinDaftar.tersembunyiOlehPengguna(path, sembunyi))
                        continue;
                    File f = new File(path);
                    if (!f.exists()) continue;
                    hasil.add(f);
                    sudahAda.add(path);
                }
            }
        } catch (Exception ignored) {}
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

    long[] statistikKoleksi(Uri uri, List<File> kumpul) {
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
                        if (kumpul != null) kumpul.add(new File(path));
                    }
                }
            }
        } catch (Exception ignored) { /* statistik kosong/parsial */ }
        return new long[]{ukuran, jumlah};
    }

    /** Satu lintasan MediaStore.Files: dokumen (ekstensi/MIME) + Download akar. */
    long[][] statistikBerkas(List<File> kumpulDokumen) {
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
                        // Daftar kategori Dokumen memakai saringan
                        // ekstensi yang sama dengan layarnya.
                        if (kumpulDokumen != null && MesinDaftar
                                .EKSTENSI_HALAMAN_DOKUMEN.contains(
                                        MesinDaftar.ekstensiNama(nama)))
                            kumpulDokumen.add(new File(path));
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
