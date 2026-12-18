package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.MediaStore;
import android.provider.Settings;
import android.widget.*;
import java.io.File;
import java.util.*;

/**
 * Beranda persis pla-Manager lama: judul PLA Manajer, Segarkan,
 * Penyimpanan (Memori Internal, Kartu SD), Kategori (Gambar, Audio,
 * Video, Dokumen, Download, Aplikasi), Fitur Utama (Proyek, Favorit,
 * Sampah, Pengaturan, Cloud, PLA Buat APK, PLA Edit Foto, PLA Edit
 * Audio, PLA Edit Video, TXT ke PDF, Equalizer 32 Band, Pemisah
 * Suara), mini player judul/Putar/Tutup.
 * Kartu editor/TXT/Buat APK bawaan tersembunyi seperti lama,
 * diaktifkan pengguna di Pengaturan. Pemisah Suara hanya tampil bila
 * "Aktifkan Pemisah Suara" di Pengaturan menyala.
 */
public class MainActivity extends Activity {
    TextView miniJudul;
    Button miniPutar;
    LinearLayout miniBar;
    LinearLayout isi;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        mintaIzin();
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        tampil();
    }
    protected void onResume() { super.onResume(); tampil(); }

    void tampil() {
        if (isi == null) return;
        isi.removeAllViews();
        SharedPreferences p = Ui.prefs(this);
        Ui.judul(this, isi, "PLA Manajer");
        Ui.tombol(this, isi, "Segarkan", v -> { tampil(); Ui.toast(this, "Disegarkan"); });

        Ui.judul(this, isi, "Penyimpanan");
        tombolPenyimpanan("Memori Internal", Environment.getExternalStorageDirectory(), null);
        File sd = cariSd();
        tombolPenyimpanan("Kartu SD", sd, sd == null ? "tidak ditemukan" : null);

        Ui.judul(this, isi, "Kategori");
        kategori("Gambar", "gambar");
        kategori("Audio", "audio");
        kategori("Video", "video");
        kategori("Dokumen", "dokumen");
        kategori("Download", "unduhan");
        Button aplikasi = Ui.tombol(this, isi, "Aplikasi, Ketuk untuk lihat",
                v -> buka(AplikasiActivity.class));
        aplikasi.setContentDescription("Aplikasi, Ketuk untuk lihat");

        Ui.judul(this, isi, "Fitur Utama");
        if (p.getBoolean("tampil_proyek", true))
            Ui.tombol(this, isi, "Proyek", v -> buka(ProyekActivity.class));
        if (p.getBoolean("tampil_favorit", true))
            Ui.tombol(this, isi, "Favorit", v -> buka(FavoritActivity.class));
        if (p.getBoolean("tampil_sampah", true))
            Ui.tombol(this, isi, "Sampah", v -> buka(SampahActivity.class));
        Ui.tombol(this, isi, "Pengaturan", v -> buka(PengaturanActivity.class));
        if (p.getBoolean("tampil_cloud", true))
            Ui.tombol(this, isi, "Cloud", v -> buka(CloudActivity.class));
        if (p.getBoolean("tampil_buat_apk", false))
            Ui.tombol(this, isi, "PLA Buat APK", v -> buka(PembuatActivity.class));
        if (p.getBoolean("tampil_edit_foto", false))
            Ui.tombol(this, isi, "PLA Edit Foto", v -> buka(EditorFotoActivity.class));
        if (p.getBoolean("tampil_edit_audio", false))
            Ui.tombol(this, isi, "PLA Edit Audio", v -> buka(EditorAudioActivity.class));
        if (p.getBoolean("tampil_edit_video", false))
            Ui.tombol(this, isi, "PLA Edit Video", v -> buka(EditorVideoActivity.class));
        if (p.getBoolean("tampil_txt_pdf", false)) {
            Button b = Ui.tombol(this, isi, "TXT ke PDF", v -> buka(PdfActivity.class));
            b.setContentDescription("PLA TXT ke PDF");
        }
        if (p.getBoolean("tampil_equalizer", true))
            Ui.tombol(this, isi, "Equalizer 32 Band", v -> buka(EqualizerActivity.class));
        if (p.getBoolean("pemisah_aktif", false))
            Ui.tombol(this, isi, "Pemisah Suara", v -> buka(PemisahSuaraActivity.class));

        miniBar = new LinearLayout(this);
        miniBar.setOrientation(LinearLayout.VERTICAL);
        miniJudul = Ui.teks(this, miniBar, "");
        miniJudul.setOnClickListener(v -> buka(PemutarActivity.class));
        miniPutar = Ui.tombol(this, miniBar, "Putar", v ->
                PemutarService.mulai(this, PemutarService.berbunyi ? "jeda" : "lanjut"));
        Ui.tombol(this, miniBar, "Tutup pemutar terakhir",
                v -> miniBar.setVisibility(android.view.View.GONE));
        isi.addView(miniBar);
        boolean tampilMini = p.getBoolean("mini_player", true)
                && !PemutarService.antrean.isEmpty();
        miniBar.setVisibility(tampilMini ? android.view.View.VISIBLE : android.view.View.GONE);
        if (tampilMini) {
            String label = "Pemutar terakhir: " + PemutarService.judul + ". Lagu "
                    + (PemutarService.posisi + 1) + " dari " + PemutarService.antrean.size()
                    + ". Ketuk untuk membuka pemutar.";
            miniJudul.setText(label);
            miniJudul.setContentDescription(label);
            miniPutar.setText(PemutarService.berbunyi ? "Jeda" : "Putar");
            miniPutar.setContentDescription(PemutarService.berbunyi ? "Jeda" : "Putar");
        }
    }

    void tombolPenyimpanan(String nama, File folder, String keterangan) {
        String ukuran = keterangan != null ? keterangan : ukuranPenyimpanan(folder);
        Button b = Ui.tombol(this, isi, nama + ", " + ukuran, v -> {
            if (folder == null) { Ui.toast(this, nama + " tidak ditemukan"); return; }
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("path", folder.getAbsolutePath());
            startActivity(i);
        });
        b.setContentDescription(nama + ", " + ukuran);
    }
    String ukuranPenyimpanan(File folder) {
        try {
            StatFs s = new StatFs(folder.getAbsolutePath());
            long total = s.getTotalBytes(), bebas = s.getAvailableBytes();
            return formatGb(total - bebas) + " / " + formatGb(total);
        } catch (Exception e) { return "0 GB / 0 GB"; }
    }
    String formatGb(long bytee) {
        return String.format(Locale.US, "%.1f GB", bytee / 1073741824.0);
    }
    void kategori(String nama, String kunci) {
        String info = hitungKategori(kunci);
        Button b = Ui.tombol(this, isi, nama + ", " + info, v -> {
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("kategori", kunci);
            startActivity(i);
        });
        b.setContentDescription(nama + ", " + info);
    }
    String hitungKategori(String kunci) {
        Uri uri;
        switch (kunci) {
            case "audio": uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; break;
            case "video": uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI; break;
            case "gambar": uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI; break;
            default: uri = MediaStore.Files.getContentUri("external");
        }
        long jumlah = 0, ukuran = 0;
        try (Cursor c = getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE},
                null, null, null)) {
            if (c != null) while (c.moveToNext()) {
                String path = c.getString(0);
                if (path == null) continue;
                if (kunci.equals("dokumen")
                        && !path.matches("(?i).*\\.(pdf|txt|doc|docx|xls|xlsx|ppt|pptx)$")) continue;
                if (kunci.equals("unduhan") && !path.toLowerCase().contains("/download")) continue;
                jumlah++;
                ukuran += c.getLong(1);
            }
        } catch (Exception ignored) {}
        return String.format(Locale.US, "%.1f MB (%d)", ukuran / 1048576.0, jumlah);
    }
    File cariSd() {
        File[] akar = new File("/storage").listFiles();
        if (akar != null) for (File f : akar)
            if (f.isDirectory() && !f.getName().equals("emulated")
                    && !f.getName().equals("self") && f.canRead()) return f;
        return null;
    }
    void buka(Class<?> kelas) { startActivity(new Intent(this, kelas)); }
    void mintaIzin() {
        List<String> izin = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            izin.add(Manifest.permission.READ_MEDIA_AUDIO);
            izin.add(Manifest.permission.READ_MEDIA_VIDEO);
            izin.add(Manifest.permission.READ_MEDIA_IMAGES);
            izin.add(Manifest.permission.POST_NOTIFICATIONS);
        } else izin.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        izin.add(Manifest.permission.RECORD_AUDIO);
        requestPermissions(izin.toArray(new String[0]), 1);
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        }
    }
}
