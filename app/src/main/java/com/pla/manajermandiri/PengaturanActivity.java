package com.pla.manajermandiri;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.*;
import java.util.*;

/**
 * Pengaturan persis pla-Manager lama: menu kelompok, tiap kelompok
 * halamannya sendiri. Tampilan Beranda; Fitur dan Editor; Berkas
 * Tersembunyi; Rincian Berkas; Suara dan Equalizer; Editor Teks dan
 * Aksesibilitas; Izin Aplikasi.
 */
public class PengaturanActivity extends Activity {
    LinearLayout isi;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        menuUtama();
    }
    public void onBackPressed() {
        if (!diMenuUtama) menuUtama(); else super.onBackPressed();
    }
    boolean diMenuUtama = true;
    void menuUtama() {
        diMenuUtama = true;
        isi.removeAllViews();
        Ui.judul(this, isi, "Pengaturan");
        Ui.tombol(this, isi, "Tampilan Beranda", v -> halamanTampilan());
        Ui.tombol(this, isi, "Fitur dan Editor", v -> halamanFitur());
        Ui.tombol(this, isi, "Berkas Tersembunyi", v -> halamanTersembunyi());
        Ui.tombol(this, isi, "Rincian Berkas", v -> halamanRincian());
        Ui.tombol(this, isi, "Suara dan Equalizer", v -> halamanSuara());
        Ui.tombol(this, isi, "Editor Teks dan Aksesibilitas", v -> halamanTeks());
        Ui.tombol(this, isi, "Izin Aplikasi", v -> halamanIzin());
    }
    void halaman(String judul) {
        diMenuUtama = false;
        isi.removeAllViews();
        Ui.judul(this, isi, judul);
    }
    void halamanTampilan() {
        halaman("Tampilan Beranda");
        saklar("Tampilkan Kartu Proyek di Beranda", "tampil_proyek", true);
        saklar("Tampilkan Kartu Favorit di Beranda", "tampil_favorit", true);
        saklar("Tampilkan Kartu Sampah di Beranda", "tampil_sampah", true);
        saklar("Tampilkan Kartu Cloud di Beranda", "tampil_cloud", true);
        saklar("Tampilkan Pemutar Terakhir di Beranda", "mini_player", true);
    }
    void halamanFitur() {
        halaman("Fitur dan Editor");
        saklar("Tampilkan Menu Edit Gambar", "tampil_edit_foto", false);
        saklar("Tampilkan Menu Edit Audio", "tampil_edit_audio", false);
        saklar("Tampilkan Menu Edit Video", "tampil_edit_video", false);
        saklar("Tampilkan Pembuat Aplikasi (PLA Buat APK) di Beranda & Manajer Aplikasi",
                "tampil_buat_apk", false);
        saklar("Tampilkan Menu PLA TXT ke PDF", "tampil_txt_pdf", false);
    }
    void halamanTersembunyi() {
        halaman("Berkas Tersembunyi");
        saklar("Sembunyikan berkas dan folder berawalan titik", "sembunyi_titik", true);
        Ui.judul(this, isi, "Berkas Tersembunyi oleh Tombol");
        Set<String> tersembunyi = Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
        if (tersembunyi.isEmpty()) Ui.teks(this, isi, "Tidak ada berkas tersembunyi oleh tombol");
        for (String path : new TreeSet<>(tersembunyi)) {
            Ui.teks(this, isi, path);
            Ui.tombol(this, isi, "Tampilkan Lagi: " + path, v -> {
                Set<String> s = new HashSet<>(
                        Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>()));
                s.remove(path);
                Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
                halamanTersembunyi();
            });
        }
    }
    void halamanRincian() {
        halaman("Rincian Berkas");
        saklar("Tampilkan Jam & Menit di Rincian File", "rincian_jam", true);
        saklar("Tampilkan Ukuran Berkas di Daftar", "rincian_ukuran", true);
    }
    void halamanSuara() {
        halaman("Suara dan Equalizer");
        saklar("Tampilkan Tombol Equalizer di Beranda", "tampil_equalizer", true);
        saklar("Aktifkan Equalizer", "eq_enabled", false);
        saklarNadaSelesai();
        Ui.judul(this, isi, "Pemisah Suara");
        saklar("Aktifkan Pemisah Suara", "pemisah_aktif", false);
    }
    void halamanTeks() {
        halaman("Editor Teks dan Aksesibilitas");
        int ukuran = Ui.prefs(this).getInt("ukuran_font_editor", 14);
        Button b = Ui.tombol(this, isi, "Ukuran Font Editor: " + ukuran, v -> {
            int kini = Ui.prefs(this).getInt("ukuran_font_editor", 14);
            int baru = kini >= 24 ? 12 : kini + 2;
            Ui.prefs(this).edit().putInt("ukuran_font_editor", baru).apply();
            halamanTeks();
        });
        b.setContentDescription("Ukuran Font Editor: " + ukuran);
        saklar("Tampilkan Petunjuk Screen Reader", "petunjuk_sr", true);
        saklar("Nomor Baris di Editor Teks", "nomor_baris", true);
        saklar("Bungkus Baris di Editor Teks", "bungkus_baris", true);
    }
    void halamanIzin() {
        halaman("Izin Aplikasi");
        Ui.teks(this, isi, "Akses Semua Berkas: "
                + (Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()
                        ? "diberikan" : "belum diberikan"));
        Ui.tombol(this, isi, "Berikan Izin Akses Semua Berkas", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) { Ui.toast(this, "Gagal membuka pengaturan izin"); }
        });
        Ui.tombol(this, isi, "Buka Pengaturan Aplikasi", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) { Ui.toast(this, "Gagal membuka pengaturan aplikasi"); }
        });
    }
    /** Saklar suara selesai persis lama: bawaan menyala, dinyalakan
     *  langsung terdengar contoh bunyinya. */
    void saklarNadaSelesai() {
        String label = "Suara Selesai Operasi Berkas";
        CheckBox c = Ui.centang(this, isi, label);
        c.setChecked(Ui.prefs(this).getBoolean("nada_selesai", true));
        c.setContentDescription(label + (c.isChecked() ? ", tercentang" : ", tidak tercentang"));
        c.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean("nada_selesai", on).apply();
            v.setContentDescription(label + (on ? ", tercentang" : ", tidak tercentang"));
            Ui.toast(this, on ? "Suara selesai operasi berkas AKTIF"
                    : "Suara selesai operasi berkas MATI");
            if (on) Ui.nadaSelesai(this);
        });
        Ui.teks(this, isi, "Bila aktif, ada nada selesai untuk aktivitas tertentu. "
                + "Bila mati, tidak ada suara.");
    }
    void saklar(String label, String kunci, boolean bawaan) {
        CheckBox c = Ui.centang(this, isi, label);
        c.setChecked(Ui.prefs(this).getBoolean(kunci, bawaan));
        c.setContentDescription(label + (c.isChecked() ? ", tercentang" : ", tidak tercentang"));
        c.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean(kunci, on).apply();
            v.setContentDescription(label + (on ? ", tercentang" : ", tidak tercentang"));
        });
    }
}
