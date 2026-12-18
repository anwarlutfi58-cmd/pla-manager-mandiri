package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.*;

/** Beranda: kelompok menu sendiri-sendiri, mini player judul/Putar/Tutup. */
public class MainActivity extends Activity {
    TextView miniJudul;
    Button miniPutar;
    LinearLayout miniBar;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        mintaIzin();
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "PLA Manajer Mandiri");
        Ui.tombol(this, isi, "Menu Berkas", v -> buka(BerkasActivity.class));
        Ui.tombol(this, isi, "Menu Musik", v -> {
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("kategori", "audio"); startActivity(i);
        });
        Ui.tombol(this, isi, "Menu Editor Audio", v -> buka(EditorAudioActivity.class));
        Ui.tombol(this, isi, "Menu Pengubah Suara", v -> buka(PengubahSuaraActivity.class));
        if (Ui.prefs(this).getBoolean("tampil_equalizer", true))
            Ui.tombol(this, isi, "Menu Equalizer", v -> buka(EqualizerActivity.class));
        Ui.tombol(this, isi, "Menu Editor Foto", v -> buka(EditorFotoActivity.class));
        Ui.tombol(this, isi, "Menu Editor Video", v -> buka(EditorVideoActivity.class));
        Ui.tombol(this, isi, "Menu PDF", v -> buka(PdfActivity.class));
        Ui.tombol(this, isi, "Menu Editor Teks", v -> buka(TeksActivity.class));
        Ui.tombol(this, isi, "Menu ZIP", v -> buka(ZipActivity.class));
        Ui.tombol(this, isi, "Menu Aplikasi", v -> buka(AplikasiActivity.class));
        Ui.tombol(this, isi, "Menu Pengaturan", v -> buka(PengaturanActivity.class));

        miniBar = new LinearLayout(this);
        miniBar.setOrientation(LinearLayout.VERTICAL);
        miniJudul = Ui.teks(this, miniBar, "");
        miniJudul.setOnClickListener(v -> buka(PemutarActivity.class));
        miniPutar = Ui.tombol(this, miniBar, "Putar", v ->
                PemutarService.mulai(this, PemutarService.berbunyi ? "jeda" : "lanjut"));
        Ui.tombol(this, miniBar, "Tutup pemutar terakhir", v -> miniBar.setVisibility(android.view.View.GONE));
        isi.addView(miniBar);
        setContentView(Ui.layar(this, isi));
    }
    void buka(Class<?> kelas) { startActivity(new Intent(this, kelas)); }
    protected void onResume() {
        super.onResume();
        boolean tampil = Ui.prefs(this).getBoolean("mini_player", true)
                && !PemutarService.antrean.isEmpty();
        miniBar.setVisibility(tampil ? android.view.View.VISIBLE : android.view.View.GONE);
        if (tampil) {
            String label = "Pemutar terakhir: " + PemutarService.judul + ". Lagu "
                    + (PemutarService.posisi + 1) + " dari " + PemutarService.antrean.size()
                    + ". Ketuk untuk membuka pemutar.";
            miniJudul.setText(label);
            miniJudul.setContentDescription(label);
            miniPutar.setText(PemutarService.berbunyi ? "Jeda" : "Putar");
            miniPutar.setContentDescription(PemutarService.berbunyi ? "Jeda" : "Putar");
        }
    }
    void mintaIzin() {
        java.util.List<String> izin = new java.util.ArrayList<>();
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
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception ignored) {}
        }
    }
}
