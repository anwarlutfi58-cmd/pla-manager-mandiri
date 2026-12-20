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

/** Bagian PengaturanActivity: daur hidup, menu utama dan kepala halaman pengaturan.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanMenu extends PengaturanDasar {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        isi.setPadding(pad, pad, pad, dp(96)); // ruang agar FAB tidak menutupi isi akhir
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        FrameLayout akar = new FrameLayout(this);
        akar.addView(gulir, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fabKembali = new Button(this);
        fabKembali.setText("Kembali");
        fabKembali.setTextSize(14);
        fabKembali.setAllCaps(false);
        fabKembali.setMinHeight(dp(56));
        WarnaAksen.terapkan(this, fabKembali);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.setMargins(dp(16), dp(16), dp(16), dp(16));
        akar.addView(fabKembali, lp);
        setContentView(akar);
        String seksi = b != null ? b.getString("seksi", "") : "";
        if (seksi == null || seksi.isEmpty())
            seksi = getIntent().getStringExtra("seksi");
        if (seksi == null) seksi = "";
        if ("tampilan".equals(seksi)) halamanTampilan();
        else if ("fitur".equals(seksi)) halamanFitur();
        else if ("tersembunyi".equals(seksi)) halamanTersembunyi();
        else if ("rincian".equals(seksi)) halamanRincian();
        else if ("suara".equals(seksi)) halamanSuara();
        else if ("teks".equals(seksi)) halamanTeks();
        else if ("izin".equals(seksi)) halamanIzin();
        else menuUtama();
    }

    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("seksi", seksiKini);
    }

    protected void onResume() {
        super.onResume();
        for (Runnable r : penyegarIzin) r.run(); // status izin sesudah dari Pengaturan
        if (penyegarTersembunyi != null) penyegarTersembunyi.run();
    }

    public void onBackPressed() {
        if (!diMenuUtama) menuUtama(); else super.onBackPressed();
    }

    int dp(int nilai) {
        return (int) (nilai * getResources().getDisplayMetrics().density + 0.5f);
    }

    void toastPanjang(String pesan) {
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }

    void menuUtama() {
        diMenuUtama = true;
        seksiKini = "";
        penyegarIzin.clear();
        penyegarTersembunyi = null;
        isi.removeAllViews();
        fabKembali.setContentDescription("Kembali");
        fabKembali.setOnClickListener(v -> finish());
        setTitle("PLA Pengaturan");
        Ui.judul(this, isi, "PLA Pengaturan");
        Ui.teks(this, isi, "Pilih menu. Setiap menu membuka halamannya sendiri berisi pengaturannya.");
        menu("Tampilan Beranda",
                "Buka menu Tampilan Beranda. Atur kartu Cloud, Sampah, Favorit, dan Proyek yang tampil di Beranda.",
                this::halamanTampilan);
        menu("Fitur dan Editor",
                "Buka menu Fitur dan Editor. Nyalakan atau matikan menu Edit Gambar, Edit Audio, Edit Video, Pembuat Aplikasi, dan PLA TXT ke PDF.",
                this::halamanFitur);
        menu("Berkas Tersembunyi",
                "Buka menu Berkas Tersembunyi. Atur apakah berkas dan folder berawalan titik disembunyikan atau ditampilkan.",
                this::halamanTersembunyi);
        menu("Rincian Berkas",
                "Buka menu Rincian Berkas. Atur jam dan menit pada rincian berkas, dan lihat lokasi folder Sampah.",
                this::halamanRincian);
        menu("Suara dan PLA Equalizer",
                "Buka menu Suara dan PLA Equalizer. Tampilkan atau sembunyikan tombol PLA Equalizer di Beranda; efek equalizer dinyalakan dari menu PLA Equalizer, bukan dari PLA Pengaturan.",
                this::halamanSuara);
        menu("Editor Teks dan Aksesibilitas",
                "Buka menu Editor Teks dan Aksesibilitas. Atur ukuran font editor, petunjuk screen reader, dan warna aksen aplikasi.",
                this::halamanTeks);
        menu("Izin Aplikasi",
                "Buka halaman Izin Aplikasi. Semua izin yang dibutuhkan aplikasi dikumpulkan di satu tempat: berkas media, notifikasi, Bluetooth, akses semua berkas, memasang APK, dan memasang nada dering.",
                this::halamanIzin);
    }

    void menu(String label, String keterangan, Runnable buka) {
        Button b = Ui.tombol(this, isi, label, v -> buka.run());
        b.setMinHeight(dp(56));
        b.setContentDescription(keterangan);
    }

    /** Kepala halaman seksi: judul saja; kembali lewat FAB bawah. */
    TextView halaman(String judul, String seksi) {
        diMenuUtama = false;
        seksiKini = seksi;
        penyegarIzin.clear();
        penyegarTersembunyi = null;
        isi.removeAllViews();
        fabKembali.setContentDescription("Kembali ke daftar menu Pengaturan");
        fabKembali.setOnClickListener(v -> menuUtama());
        setTitle(judul);
        TextView t = Ui.judul(this, isi, judul);
        t.setContentDescription("Menu " + judul);
        return t;
    }

    TextView judulBagian(String teks, String cd) {
        TextView t = Ui.teks(this, isi, teks);
        t.setTextSize(16);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        if (cd != null) t.setContentDescription(cd);
        return t;
    }
}
