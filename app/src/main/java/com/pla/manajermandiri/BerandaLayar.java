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

/** Bagian MainActivity: daur hidup dan bangun layar Beranda.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MainActivity, bukan layar/kelas tersendiri. */
abstract class BerandaLayar extends BerandaDasar {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        bangunLayar();
        segarkanPenyimpanan();
        muatStatistikKategori();
        if (!mungkinTampilIzinPemasanganBaru()) mintaIzinPenyimpananPertama();
    }

    protected void onResume() {
        super.onResume();
        // Angka terakhir TETAP tampil; hanya saklar kartu + mini
        // diselaraskan, lalu hitungan latar menyusul.
        selaraskanKartu();
        segarkanMini();
        segarkanPenyimpanan();
        muatStatistikKategori();
    }

    protected void onDestroy() {
        if (penerimaTerdaftar) {
            try { unregisterReceiver(penerimaMini); } catch (Exception ignored) {}
            penerimaTerdaftar = false;
        }
        generasiPenyimpanan.incrementAndGet();
        generasiKategori.incrementAndGet();
        latarPenyimpanan.shutdownNow();
        latarKategori.shutdownNow();
        super.onDestroy();
    }

    void bangunLayar() {
        isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        // Padding Beranda lama 16dp; bawah ditambah ruang mini
        // player melayang (56dp + margin 16dp) supaya baris menu
        // terakhir tidak tertutup mini player.
        int padBeranda = Ui.dp(this, 16);
        isi.setPadding(padBeranda, padBeranda, padBeranda, Ui.dp(this, 88));
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        FrameLayout akar = new FrameLayout(this);
        akar.addView(gulir, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(akar);

        // Kepala Beranda lama: judul 20sp tebal di kiri, Segarkan
        // (tombol ikon 40dp) di kanan, satu baris.
        LinearLayout kepalaBeranda = new LinearLayout(this);
        kepalaBeranda.setOrientation(LinearLayout.HORIZONTAL);
        kepalaBeranda.setGravity(Gravity.CENTER_VERTICAL);
        TextView judulBeranda = new TextView(this);
        judulBeranda.setText("PLA Manajer");
        judulBeranda.setTextSize(20);
        judulBeranda.setTypeface(judulBeranda.getTypeface(),
                android.graphics.Typeface.BOLD);
        judulBeranda.setContentDescription("PLA Manajer");
        WarnaAksen.terapkanJudul(this, judulBeranda);
        kepalaBeranda.addView(judulBeranda, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // Tombol Segarkan persis lama: tombol ikon 40x40dp di kanan
        // judul, tanpa teks; label TalkBack tetap "Segarkan".
        btnSegarkan = new Button(this);
        btnSegarkan.setText("");
        btnSegarkan.setContentDescription("Segarkan");
        WarnaAksen.terapkan(this, btnSegarkan);
        btnSegarkan.setMinHeight(Ui.dp(this, 40));
        btnSegarkan.setMinimumHeight(Ui.dp(this, 40));
        btnSegarkan.setMinWidth(Ui.dp(this, 40));
        btnSegarkan.setMinimumWidth(Ui.dp(this, 40));
        btnSegarkan.setPadding(Ui.dp(this, 8), Ui.dp(this, 8),
                Ui.dp(this, 8), Ui.dp(this, 8));
        IkonGambar.pasangSegarkan(this, btnSegarkan);
        btnSegarkan.setOnClickListener(v -> segarkanDariTombol());
        kepalaBeranda.addView(btnSegarkan);
        LinearLayout.LayoutParams lpKepala = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpKepala.bottomMargin = Ui.dp(this, 8);
        isi.addView(kepalaBeranda, lpKepala);

        Ui.judul(this, isi, "Penyimpanan");
        mulaiGrid();
        btnInternal = tombolKartu("Memori Internal, 0 GB / 0 GB", v ->
                bukaPenjelajah(Environment.getExternalStorageDirectory()
                        .getAbsolutePath()));
        btnSd = tombolKartu("Kartu SD, 0 GB / 0 GB", v -> bukaKartuSd());

        Ui.judul(this, isi, "Kategori").setPadding(0, Ui.dp(this, 12), 0, 0);
        mulaiGrid();
        kategori("Gambar", "gambar");
        kategori("Audio", "audio");
        kategori("Video", "video");
        kategori("Dokumen", "dokumen");
        Button unduhan = tombolKartu("Download, 0 MB (0)", v ->
                bukaPenjelajah(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS).getAbsolutePath()));
        btnKategori.put("unduhan", unduhan);
        btnAplikasi = tombolKartu("Aplikasi, Ketuk untuk lihat",
                v -> buka(AplikasiActivity.class));

        Ui.judul(this, isi, "Fitur Utama").setPadding(0, Ui.dp(this, 12), 0, 0);
        mulaiGrid();
        // Kartu fitur dibuat sekali; tampil/sembunyi mengikuti saklar
        // di selaraskanKartu() tanpa menggambar ulang Beranda.
        kartuFitur("Proyek", "tampil_proyek", true,
                v -> buka(ProyekActivity.class));
        kartuFitur("Favorit", "tampil_favorit", true,
                v -> buka(FavoritActivity.class));
        kartuFitur("Sampah", "tampil_sampah", true,
                v -> buka(SampahActivity.class));
        tombolKartu("Pengaturan", v -> buka(PengaturanActivity.class));
        kartuFitur("Cloud", "tampil_cloud", true,
                v -> buka(CloudActivity.class));
        kartuFitur("PLA Buat APK", "tampil_buat_apk", false,
                v -> buka(PembuatActivity.class));
        kartuFitur("PLA Edit Foto", "tampil_edit_foto", false, v -> pilihBerkas(
                "image/*", KODE_PILIH_GAMBAR));
        kartuFitur("PLA Edit Audio", "tampil_edit_audio", false, v -> pilihBerkas(
                "audio/*", KODE_PILIH_AUDIO));
        // Pengubah Suara TIDAK tampil bawaan di Beranda (persis
        // lama: tidak ada menu Beranda Pengubah Suara; efek robot/
        // tupai/berat ada di editor audio tab Efek Spesial). Kartu
        // ini hanya muncul bila Bos menyalakan sendiri saklar
        // "Tampilkan Menu Pengubah Suara" di Pengaturan, Fitur dan
        // Editor. Jangan tertukar dengan Pemisah Suara di bawah.
        kartuFitur("Pengubah Suara", "tampil_pengubah_suara", false,
                v -> buka(PengubahSuaraActivity.class));
        kartuFitur("PLA Edit Video", "tampil_edit_video", false,
                v -> buka(EditorVideoActivity.class));
        Button txtPdf = kartuFitur("TXT ke PDF", "tampil_txt_pdf", false,
                v -> buka(PdfActivity.class));
        txtPdf.setContentDescription("PLA TXT ke PDF");
        // Tombol Equalizer mengikuti HANYA saklar Pengaturan
        // (show_equalizer_on_home); keadaan efek tidak menentukan
        // tampilnya, menyembunyikannya tidak menghentikan layanan.
        kartuFitur("Equalizer 32 Band", "show_equalizer_on_home", null,
                v -> buka(EqualizerActivity.class));
        // Tombol Pemisah Suara mengikuti HANYA saklar Pengaturan
        // (show_pemisah_on_home, pola equalizer); saklar di dalam
        // menu Pemisah Suara (pemisah_aktif) hanya menyalakan/
        // mematikan layanannya, tidak menghilangkan tombol ini.
        // Migrasi: kunci tampil belum ada -> ikut pemisah_aktif lama.
        kartuFitur("Pemisah Suara", "show_pemisah_on_home", null,
                v -> buka(PemisahSuaraActivity.class));

        // Mini player pemutar terakhir PERSIS lama: melayang di
        // BAWAH KANAN Beranda, lebar secukupnya, tinggi 56dp,
        // margin 16dp, padding 8dp; judul 14sp maks 130dp satu
        // baris di atas baris antrean 12sp, tombol Putar/Jeda dan
        // Tutup pemutar terakhir setinggi 44dp di kanan (lama
        // tombol ikon 44dp; teksnya tetap terlihat di sini).
        miniBar = new LinearLayout(this);
        miniBar.setOrientation(LinearLayout.HORIZONTAL);
        miniBar.setGravity(Gravity.CENTER_VERTICAL);
        int padMini = Ui.dp(this, 8);
        miniBar.setPadding(padMini, padMini, padMini, padMini);
        LinearLayout teksMini = new LinearLayout(this);
        teksMini.setOrientation(LinearLayout.VERTICAL);
        teksMini.setPadding(Ui.dp(this, 10), 0, 0, 0);
        miniJudul = new TextView(this);
        miniJudul.setTextSize(14);
        miniJudul.setMaxLines(1);
        miniJudul.setMaxWidth(Ui.dp(this, 130));
        miniJudul.setEllipsize(android.text.TextUtils.TruncateAt.END);
        miniJudul.setOnClickListener(v -> bukaPemutarPenuhDariBeranda());
        teksMini.addView(miniJudul);
        miniAntrean = new TextView(this);
        miniAntrean.setTextSize(12);
        miniAntrean.setMaxLines(1);
        miniAntrean.setMaxWidth(Ui.dp(this, 130));
        miniAntrean.setEllipsize(android.text.TextUtils.TruncateAt.END);
        miniAntrean.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        teksMini.addView(miniAntrean);
        miniBar.addView(teksMini);
        miniPutar = tombolMiniBeranda("Putar", v -> ketukPutarMini());
        tombolMiniBeranda("Tutup pemutar terakhir", v -> {
            String kini = PemutarService.berkasKini;
            miniDitutupJalur = kini != null ? kini
                    : Ui.prefs(this).getString("terakhir_path", "");
            segarkanMini();
        });
        FrameLayout.LayoutParams lpMini = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 56));
        lpMini.gravity = Gravity.BOTTOM | Gravity.END;
        int marginMini = Ui.dp(this, 16);
        lpMini.setMargins(marginMini, marginMini, marginMini, marginMini);
        akar.addView(miniBar, lpMini);
        miniBar.setVisibility(View.GONE);

        try {
            IntentFilter f = new IntentFilter();
            f.addAction(PemutarService.AKSI_KEADAAN);
            f.addAction(PemutarService.AKSI_SELESAI);
            if (Build.VERSION.SDK_INT >= 33)
                registerReceiver(penerimaMini, f, Context.RECEIVER_NOT_EXPORTED);
            else
                registerReceiver(penerimaMini, f);
            penerimaTerdaftar = true;
        } catch (Exception ignored) {}
        selaraskanKartu();
        segarkanMini();
    }
}
