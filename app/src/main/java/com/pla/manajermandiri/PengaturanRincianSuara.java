package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bagian PengaturanActivity: halaman Rincian Berkas dan Suara dan Equalizer.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanRincianSuara extends PengaturanDiagnostik {
    // ===== Rincian Berkas =====
    // Kunci "rincian_jam" yang sama dibaca daftar berkas (BerkasActivity):
    // menyala = pola "dd MMM yyyy HH:mm", mati = "dd MMM yyyy".
    void halamanRincian() {
        halaman("Rincian Berkas", "rincian");
        saklar("Tampilkan Jam & Menit di Rincian File", null, "rincian_jam", false);
        Ui.teks(this, isi, "Jika dimatikan, rincian hanya menampilkan Tanggal, Bulan, Tahun.");
        TextView label = Ui.teks(this, isi, "Folder Sampah:");
        label.setTextSize(13);
        // Folder sampah satu-satunya: filesDir/.trash, sama dengan
        // yang dipakai BerkasActivity dan SampahActivity.
        String jalur = new File(getFilesDir(), ".trash").getAbsolutePath();
        TextView t = Ui.teks(this, isi, jalur);
        t.setTextSize(12);
        t.setTypeface(Typeface.MONOSPACE);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
    }

    // ===== Suara dan Equalizer =====
    void halamanSuara() {
        halaman("Suara dan PLA Equalizer", "suara");
        // Saklar ini HANYA memunculkan/menghilangkan tombol
        // Equalizer di Beranda (kunci lama show_equalizer_on_home;
        // tampil_equalizer = migrasi mandiri). Ia tidak menyalakan/
        // mematikan efek dan tidak menghentikan layanan — efek
        // dinyalakan saklar "Aktifkan Equalizer" di menu Equalizer.
        // Migrasi persis lama: kunci tampil belum ada -> ikut
        // keadaan efek ("eq_enabled", bawaan mati).
        boolean bawaanEq = Ui.prefs(this).contains("show_equalizer_on_home")
                ? Ui.prefs(this).getBoolean("show_equalizer_on_home", false)
                : Ui.prefs(this).contains("tampil_equalizer")
                        ? Ui.prefs(this).getBoolean("tampil_equalizer", false)
                        : Ui.prefs(this).getBoolean("eq_enabled", false);
        saklarToast("Tampilkan Tombol PLA Equalizer di Beranda",
                "Tampilkan Tombol PLA Equalizer di Beranda",
                "show_equalizer_on_home", bawaanEq,
                "Tombol PLA Equalizer ditampilkan di Beranda.",
                "Tombol PLA Equalizer disembunyikan dari Beranda.", false);
        judulBagian("Suara Operasi Berkas", "Bagian Suara Operasi Berkas");
        saklarNadaSelesai();
        judulBagian("PLA Pemisah Suara", null);
        // Saklar ini HANYA memunculkan/menghilangkan tombol Pemisah
        // Suara di Beranda (show_pemisah_on_home, pola equalizer).
        // Ia tidak menyalakan/mematikan layanan — layanan dinyalakan
        // saklar "Pisahkan suara aplikasi" di menu Pemisah Suara,
        // dan mematikan layanan di sana tidak menghilangkan tombol.
        // Migrasi: kunci tampil belum ada -> ikut pemisah_aktif lama.
        boolean bawaanPisah = com.pla.manajermandiri.mesin
                .MesinKolomSaklar.tampilKartu(
                        Ui.prefs(this).contains("show_pemisah_on_home"),
                        Ui.prefs(this).getBoolean("show_pemisah_on_home", false),
                        false, false,
                        Ui.prefs(this).getBoolean("pemisah_aktif", false));
        saklarToast("Tampilkan Tombol PLA Pemisah Suara di Beranda",
                "Tampilkan Tombol PLA Pemisah Suara di Beranda",
                "show_pemisah_on_home", bawaanPisah,
                "Tombol PLA Pemisah Suara ditampilkan di Beranda.",
                "Tombol PLA Pemisah Suara disembunyikan dari Beranda.", false);
    }

    void saklarNadaSelesai() {
        Switch c = saklarMentah("Suara Selesai Operasi Berkas");
        c.setChecked(Ui.prefs(this).getBoolean("nada_selesai", true));
        c.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean("nada_selesai", on).apply();
            Ui.toast(this, on ? "Suara selesai operasi berkas AKTIF"
                    : "Suara selesai operasi berkas MATI");
            if (on) Ui.nadaSelesai(this); // contoh bunyi, satu-satunya bunyi di Pengaturan
        });
        Ui.teks(this, isi, "Bila aktif, ada nada selesai untuk aktivitas tertentu. "
                + "Bila mati, tidak ada suara.");
    }
}
