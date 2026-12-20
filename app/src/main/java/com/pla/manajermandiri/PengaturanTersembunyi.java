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

/** Bagian PengaturanActivity: halaman Berkas Tersembunyi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanTersembunyi extends PengaturanTampilanFitur {
    // ===== Berkas Tersembunyi =====
    void halamanTersembunyi() {
        halaman("Berkas Tersembunyi", "tersembunyi");
        Switch c = saklarMentah("Sembunyikan berkas dan folder berawalan titik");
        c.setChecked(Ui.prefs(this).getBoolean("sembunyi_titik", true));
        labelSembunyiTitik(c, c.isChecked());
        c.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean("sembunyi_titik", on).apply();
            labelSembunyiTitik(v, on);
            toastPanjang(on
                    ? "Sembunyikan berkas titik AKTIF: berkas dan folder berawalan titik sekarang MENGHILANG — tidak tampil dan tidak terhitung di Beranda, kategori, dan penjelajah."
                    : "Sembunyikan berkas titik NONAKTIF: semua berkas sekarang TAMPIL BERKUMPUL, termasuk berkas dan folder berawalan titik, dan ikut terhitung.");
        });
        Ui.teks(this, isi, "NYALA = berkas dan folder yang namanya diawali titik MENGHILANG: "
                + "tidak tampil dan tidak terhitung di Beranda, Gambar, Audio, Video, Dokumen, "
                + "Unduhan, dan penjelajah Memori Internal dan Kartu SD. MATI = semuanya tampil "
                + "berkumpul, termasuk berkas dan folder berawalan titik, dan ikut terhitung. "
                + "Berkas di dalam folder Android/data dan folder bertanda .nomedia memang tidak "
                + "pernah diindeks Android, jadi tidak terpengaruh saklar ini.");

        // Urutan persis lama: tombol Periksa, keterangan, hasil, Salin.
        final Button[] salinRef = new Button[1];
        final TextView[] hasilRef = new TextView[1];
        Button periksa = Ui.tombol(this, isi, "Periksa Berkas Titik", v -> {
            v.setEnabled(false);
            if (salinRef[0] != null) salinRef[0].setEnabled(false);
            hasilRef[0].setText("Sedang memeriksa berkas titik… tunggu sebentar, "
                    + "pemeriksaan membaca seluruh daftar musik, gambar, dan video.");
            new Thread(() -> {
                String teks;
                try {
                    teks = periksaBerkasTitik();
                } catch (Exception e) {
                    teks = "Pemeriksaan gagal jalan: "
                            + (e.getMessage() != null ? e.getMessage() : "kesalahan tidak diketahui");
                }
                final String hasilAkhir = teks;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    hasilPeriksaTitik = hasilAkhir;
                    hasilRef[0].setText(hasilAkhir);
                    v.setEnabled(true);
                    if (salinRef[0] != null) salinRef[0].setEnabled(true);
                    toastPanjang("Pemeriksaan selesai. Hasilnya tampil di bawah tombol "
                            + "Periksa Berkas Titik — geser ke bawah untuk membacanya, atau "
                            + "ketuk Salin Hasil Pemeriksaan.");
                });
            }).start();
        });
        periksa.setContentDescription("Periksa Berkas Titik: menjalankan pemeriksaan kenapa "
                + "berkas titik tampil atau tersembunyi di HP ini");
        Ui.teks(this, isi, "Tombol di atas hanya MEMERIKSA dan menampilkan buktinya — tidak "
                + "mengubah saklar, saringan, atau angka apa pun. Hasilnya bisa disalin lalu "
                + "dikirim ke Mawar.");
        TextView hasil = Ui.teks(this, isi, hasilPeriksaTitik != null
                ? hasilPeriksaTitik : "Hasil pemeriksaan akan tampil di sini.");
        hasil.setTextSize(13);
        hasil.setFocusable(true);
        hasil.setTextIsSelectable(true);
        hasilRef[0] = hasil;
        Button salin = Ui.tombol(this, isi, "Salin Hasil Pemeriksaan", v -> {
            if (hasilPeriksaTitik == null) return;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText(
                    "Hasil Pemeriksaan Berkas Titik", hasilPeriksaTitik));
            toastPanjang("Hasil pemeriksaan disalin. Tempelkan ke chat untuk dikirim ke Mawar.");
        });
        salin.setContentDescription("Salin Hasil Pemeriksaan Berkas Titik ke papan klip");
        salin.setEnabled(hasilPeriksaTitik != null); // awalnya nonaktif, persis lama
        salinRef[0] = salin;

        TextView judulDaftar = Ui.teks(this, isi, "Berkas Tersembunyi oleh Tombol");
        judulDaftar.setTextSize(15);
        judulDaftar.setTypeface(judulDaftar.getTypeface(), Typeface.BOLD);
        Ui.teks(this, isi, "Ini daftar berkas dan folder yang Anda sembunyikan sendiri lewat "
                + "tombol Sembunyikan di menu tiap berkas/folder. Namanya tidak diubah sama "
                + "sekali — aplikasi hanya mencatat jalurnya. Ketuk Tampilkan Lagi agar berkas "
                + "atau folder itu muncul kembali dengan nama aslinya. Menyembunyikan folder "
                + "berarti seluruh isinya ikut tersembunyi.");
        LinearLayout daftar = new LinearLayout(this);
        daftar.setOrientation(LinearLayout.VERTICAL);
        isi.addView(daftar);
        penyegarTersembunyi = () -> segarkanDaftarTersembunyi(daftar);
        segarkanDaftarTersembunyi(daftar);
    }

    void segarkanDaftarTersembunyi(LinearLayout daftar) {
        daftar.removeAllViews();
        List<String> jalur = new ArrayList<>(
                Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>()));
        jalur.sort((x, y) -> x.toLowerCase(Locale.US).compareTo(y.toLowerCase(Locale.US)));
        if (jalur.isEmpty()) {
            TextView kosong = new TextView(this);
            kosong.setText("Belum ada berkas atau folder yang disembunyikan dengan tombol.");
            kosong.setTextSize(13);
            kosong.setContentDescription(
                    "Belum ada berkas atau folder yang disembunyikan dengan tombol.");
            daftar.addView(kosong);
            return;
        }
        for (String path : jalur) {
            File f = new File(path);
            boolean ada = f.exists();
            String jenis = ada && f.isDirectory() ? "Folder" : "Berkas";
            String nama = f.getName().isEmpty() ? path : f.getName();
            TextView t = new TextView(this);
            t.setText(jenis + ": " + nama + "\n" + path
                    + (ada ? "" : "\n(berkas sudah tidak ada)"));
            t.setTextSize(13);
            t.setPadding(0, dp(10), 0, dp(2));
            t.setContentDescription(jenis + " " + nama + ". Jalur: " + path + ". "
                    + (ada ? "Sedang disembunyikan."
                           : "Berkas sudah tidak ada. Tombol Tampilkan Lagi akan menghapus catatan ini."));
            daftar.addView(t);
            Button tampil = new Button(this);
            tampil.setText("Tampilkan Lagi");
            WarnaAksen.terapkan(this, tampil);
            Ui.rapikanTombol(this, tampil);
            tampil.setContentDescription(ada ? "Tampilkan lagi " + jenis + " " + nama
                    : "Hapus catatan " + jenis + " " + nama + " yang sudah tidak ada");
            tampil.setOnClickListener(v -> {
                Set<String> s = new HashSet<>(
                        Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>()));
                s.remove(path);
                Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
                Ui.toast(this, ada ? jenis + " " + nama + " ditampilkan lagi."
                        : "Catatan " + jenis + " " + nama + " dihapus.");
                segarkanDaftarTersembunyi(daftar); // hanya daftarnya, halaman tidak dibangun ulang
            });
            daftar.addView(tampil, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    void labelSembunyiTitik(View c, boolean sembunyi) {
        c.setContentDescription(sembunyi
                ? "Sembunyikan berkas dan folder berawalan titik, aktif. Berkas titik sedang disembunyikan dan tidak terhitung."
                : "Sembunyikan berkas dan folder berawalan titik, nonaktif. Semua berkas ditampilkan, termasuk berkas titik, dan ikut terhitung.");
    }
}
