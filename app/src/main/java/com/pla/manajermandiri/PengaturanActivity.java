package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Pengaturan persis pla-Manager lama: judul "Pengaturan Sistem",
 * daftar 7 menu, tiap menu halamannya sendiri berisi pengaturannya
 * (judul kelompok + "Kembali ke daftar menu Pengaturan").
 * Tampilan Beranda; Fitur dan Editor; Berkas Tersembunyi; Rincian
 * Berkas; Suara dan Equalizer; Editor Teks dan Aksesibilitas;
 * Izin Aplikasi.
 */
public class PengaturanActivity extends Activity {
    LinearLayout isi;
    boolean diMenuUtama = true;
    String hasilPeriksaTitik; // untuk tombol Salin Hasil Pemeriksaan
    final List<Runnable> penyegarIzin = new ArrayList<>();

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        menuUtama();
    }

    protected void onResume() {
        super.onResume();
        for (Runnable r : penyegarIzin) r.run(); // status izin sesudah dari Pengaturan
    }

    public void onBackPressed() {
        if (!diMenuUtama) menuUtama(); else super.onBackPressed();
    }

    void menuUtama() {
        diMenuUtama = true;
        penyegarIzin.clear();
        isi.removeAllViews();
        Ui.judul(this, isi, "Pengaturan Sistem");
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
        menu("Suara dan Equalizer",
                "Buka menu Suara dan Equalizer. Nyalakan atau matikan Equalizer Global 32 pita.",
                this::halamanSuara);
        menu("Editor Teks dan Aksesibilitas",
                "Buka menu Editor Teks dan Aksesibilitas. Atur ukuran font editor, petunjuk screen reader, dan warna aksen aplikasi.",
                this::halamanTeks);
        menu("Izin Aplikasi",
                "Buka halaman Izin Aplikasi. Semua izin yang dibutuhkan aplikasi dikumpulkan di satu tempat: berkas media, notifikasi, Bluetooth, akses semua berkas, memasang APK, dan memasang nada dering.",
                this::halamanIzin);
        Ui.tombol(this, isi, "Kembali", v -> finish());
    }

    void menu(String label, String keterangan, Runnable buka) {
        Button b = Ui.tombol(this, isi, label, v -> buka.run());
        b.setContentDescription(keterangan);
    }

    void halaman(String judul) {
        diMenuUtama = false;
        penyegarIzin.clear();
        isi.removeAllViews();
        TextView t = Ui.judul(this, isi, judul);
        t.setContentDescription("Menu " + judul);
        Ui.tombol(this, isi, "Kembali ke daftar menu Pengaturan", v -> menuUtama());
    }

    // ===== Tampilan Beranda (urutan & kunci persis MainActivity) =====
    void halamanTampilan() {
        halaman("Tampilan Beranda");
        Ui.teks(this, isi, "Atur kartu apa saja yang tampil di Beranda sesuai keinginanmu. "
                + "Bawaan semuanya tampil; matikan saklar untuk menyembunyikan kartunya dari Beranda.");
        saklarToast("Tampilkan Kartu Cloud di Beranda", "tampil_cloud", true,
                "Kartu Cloud DITAMPILKAN di Beranda.", "Kartu Cloud DISEMBUNYIKAN dari Beranda.");
        saklarToast("Tampilkan Kartu Sampah di Beranda", "tampil_sampah", true,
                "Kartu Sampah DITAMPILKAN di Beranda.", "Kartu Sampah DISEMBUNYIKAN dari Beranda.");
        saklarToast("Tampilkan Kartu Favorit di Beranda", "tampil_favorit", true,
                "Kartu Favorit DITAMPILKAN di Beranda.", "Kartu Favorit DISEMBUNYIKAN dari Beranda.");
        saklarToast("Tampilkan Kartu Proyek di Beranda", "tampil_proyek", true,
                "Kartu Proyek DITAMPILKAN di Beranda.", "Kartu Proyek DISEMBUNYIKAN dari Beranda.");
        saklarToast("Tampilkan Pemutar Terakhir di Beranda", "mini_player", true,
                "Pemutar Terakhir DITAMPILKAN di Beranda (bila ada lagu yang terakhir diputar).",
                "Pemutar Terakhir DISEMBUNYIKAN dari Beranda.");
        Ui.teks(this, isi, "Bila saklar ini menyala dan ada lagu yang terakhir diputar, tombol "
                + "pemutar kecil muncul di bawah kanan Beranda sebagai pengingat. Dari tombol itu "
                + "putar bisa dilanjutkan dari posisi terakhir tanpa membuka berkasnya lagi; "
                + "mengetuk judulnya membuka pemutar penuh.");
    }

    // ===== Fitur dan Editor =====
    void halamanFitur() {
        halaman("Fitur dan Editor");
        saklar("Tampilkan Menu Edit Gambar", "tampil_edit_foto", false);
        saklar("Tampilkan Menu Edit Audio", "tampil_edit_audio", false);
        saklar("Tampilkan Menu Edit Video", "tampil_edit_video", false);
        saklar("Tampilkan Pembuat Aplikasi (PLA Buat APK) di Beranda & Manajer Aplikasi",
                "tampil_buat_apk", false);
        saklarToast("Tampilkan Menu PLA TXT ke PDF", "tampil_txt_pdf", false,
                "PLA TXT ke PDF AKTIF: kartunya tampil di Beranda dan pilihan Ubah ke PDF muncul di halaman berkas.",
                "PLA TXT ke PDF NONAKTIF: kartunya disembunyikan dari Beranda dan pilihan Ubah ke PDF tidak muncul di halaman berkas.");
        Ui.teks(this, isi, "NYALA = kartu PLA TXT ke PDF tampil di Beranda dan pilihan Ubah ke "
                + "PDF muncul di halaman berkas. MATI = keduanya disembunyikan.");
    }

    // ===== Berkas Tersembunyi =====
    void halamanTersembunyi() {
        halaman("Berkas Tersembunyi");
        CheckBox c = Ui.centang(this, isi, "Sembunyikan berkas dan folder berawalan titik");
        c.setChecked(Ui.prefs(this).getBoolean("sembunyi_titik", true));
        labelSembunyiTitik(c, c.isChecked());
        c.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean("sembunyi_titik", on).apply();
            labelSembunyiTitik(v, on);
            Ui.toast(this, on
                    ? "Sembunyikan berkas titik AKTIF: berkas dan folder berawalan titik sekarang MENGHILANG — tidak tampil dan tidak terhitung di Beranda, kategori, dan penjelajah."
                    : "Sembunyikan berkas titik NONAKTIF: semua berkas sekarang TAMPIL BERKUMPUL, termasuk berkas dan folder berawalan titik, dan ikut terhitung.");
        });
        Ui.teks(this, isi, "NYALA = berkas dan folder yang namanya diawali titik MENGHILANG: "
                + "tidak tampil dan tidak terhitung di Beranda, Gambar, Audio, Video, Dokumen, "
                + "Unduhan, dan penjelajah Memori Telepon dan Kartu SD. MATI = semuanya tampil "
                + "berkumpul, termasuk berkas dan folder berawalan titik, dan ikut terhitung. "
                + "Berkas di dalam folder Android/data dan folder bertanda .nomedia memang tidak "
                + "pernah diindeks Android, jadi tidak terpengaruh saklar ini.");

        TextView hasil = Ui.teks(this, isi, hasilPeriksaTitik != null
                ? hasilPeriksaTitik : "Hasil pemeriksaan akan tampil di sini.");
        Button periksa = Ui.tombol(this, isi, "Periksa Berkas Titik", v -> {
            v.setEnabled(false);
            hasil.setText("Sedang memeriksa berkas titik… tunggu sebentar.");
            new Thread(() -> {
                String teks = periksaBerkasTitik();
                runOnUiThread(() -> {
                    hasilPeriksaTitik = teks;
                    hasil.setText(teks);
                    hasil.setContentDescription(teks);
                    v.setEnabled(true);
                    Ui.toast(this, "Pemeriksaan selesai. Hasilnya tampil di bawah tombol "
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
        Button salin = Ui.tombol(this, isi, "Salin Hasil Pemeriksaan", v -> {
            if (hasilPeriksaTitik == null) {
                Ui.toast(this, "Belum ada hasil pemeriksaan. Ketuk Periksa Berkas Titik dulu.");
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText(
                    "Hasil Pemeriksaan Berkas Titik", hasilPeriksaTitik));
            Ui.toast(this, "Hasil pemeriksaan disalin. Tempelkan ke chat untuk dikirim ke Mawar.");
        });
        salin.setContentDescription("Salin Hasil Pemeriksaan Berkas Titik ke papan klip");

        Ui.judul(this, isi, "Berkas Tersembunyi oleh Tombol");
        Ui.teks(this, isi, "Ini daftar berkas dan folder yang Anda sembunyikan sendiri lewat "
                + "tombol Sembunyikan di menu tiap berkas/folder. Namanya tidak diubah sama "
                + "sekali — aplikasi hanya mencatat jalurnya. Ketuk Tampilkan Lagi agar berkas "
                + "atau folder itu muncul kembali dengan nama aslinya. Menyembunyikan folder "
                + "berarti seluruh isinya ikut tersembunyi.");
        Set<String> tersembunyi = Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
        if (tersembunyi.isEmpty()) {
            TextView kosong = Ui.teks(this, isi,
                    "Belum ada berkas atau folder yang disembunyikan dengan tombol.");
            kosong.setContentDescription(
                    "Belum ada berkas atau folder yang disembunyikan dengan tombol.");
        }
        for (String path : new TreeSet<>(tersembunyi)) {
            File f = new File(path);
            boolean ada = f.exists();
            String jenis = ada && f.isDirectory() ? "Folder" : "Berkas";
            String nama = f.getName().isEmpty() ? path : f.getName();
            TextView t = Ui.teks(this, isi, jenis + ": " + nama + "\n" + path
                    + (ada ? "" : "\n(berkas sudah tidak ada)"));
            t.setContentDescription(jenis + " " + nama + ". Jalur: " + path + ". "
                    + (ada ? "Sedang disembunyikan."
                           : "Berkas sudah tidak ada. Tombol Tampilkan Lagi akan menghapus catatan ini."));
            Button tampil = Ui.tombol(this, isi, "Tampilkan Lagi", v -> {
                Set<String> s = new HashSet<>(
                        Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>()));
                s.remove(path);
                Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
                Ui.toast(this, ada ? jenis + " " + nama + " ditampilkan lagi."
                        : "Catatan " + jenis + " " + nama + " dihapus.");
                halamanTersembunyi();
            });
            tampil.setContentDescription(ada ? "Tampilkan lagi " + jenis + " " + nama
                    : "Hapus catatan " + jenis + " " + nama + " yang sudah tidak ada");
        }
    }

    void labelSembunyiTitik(android.widget.CompoundButton c, boolean sembunyi) {
        c.setContentDescription(sembunyi
                ? "Sembunyikan berkas dan folder berawalan titik, aktif. Berkas titik sedang disembunyikan dan tidak terhitung."
                : "Sembunyikan berkas dan folder berawalan titik, nonaktif. Semua berkas ditampilkan, termasuk berkas titik, dan ikut terhitung.");
    }

    /** Hanya membaca: hitung butir berawalan titik di memori telepon. */
    String periksaBerkasTitik() {
        boolean sembunyi = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        StringBuilder sb = new StringBuilder();
        sb.append("Saklar Sembunyikan berkas titik: ").append(sembunyi ? "AKTIF" : "NONAKTIF");
        File akar = Environment.getExternalStorageDirectory();
        int[] hitung = new int[2]; // folder titik, berkas titik
        List<String> contoh = new ArrayList<>();
        hitungTitik(akar, 0, hitung, contoh);
        sb.append("\nMemori telepon: ").append(akar.getAbsolutePath());
        sb.append("\nFolder berawalan titik ditemukan: ").append(hitung[0]);
        sb.append("\nBerkas berawalan titik ditemukan: ").append(hitung[1]);
        if (!contoh.isEmpty()) {
            sb.append("\nContoh:");
            for (String p : contoh) sb.append("\n").append(p);
        }
        sb.append(sembunyi
                ? "\nKeadaan: butir di atas disembunyikan dari Beranda, kategori, dan penjelajah."
                : "\nKeadaan: butir di atas tampil berkumpul dan ikut terhitung.");
        return sb.toString();
    }

    void hitungTitik(File dir, int kedalaman, int[] hitung, List<String> contoh) {
        if (kedalaman > 2) return;
        File[] anak;
        try { anak = dir.listFiles(); } catch (Exception e) { return; }
        if (anak == null) return;
        for (File f : anak) {
            if (f.getName().startsWith(".")) {
                if (f.isDirectory()) hitung[0]++; else hitung[1]++;
                if (contoh.size() < 20) contoh.add(f.getAbsolutePath());
            } else if (f.isDirectory() && !f.getName().equals("Android")) {
                hitungTitik(f, kedalaman + 1, hitung, contoh);
            }
        }
    }

    // ===== Rincian Berkas =====
    void halamanRincian() {
        halaman("Rincian Berkas");
        saklar("Tampilkan Jam & Menit di Rincian File", "rincian_jam", false);
        Ui.teks(this, isi, "Jika dimatikan, rincian hanya menampilkan Tanggal, Bulan, Tahun.");
        String jalurSampah = new File(
                Environment.getExternalStorageDirectory(), ".pla-sampah").getAbsolutePath();
        TextView t = Ui.teks(this, isi, "Folder Sampah:\n" + jalurSampah);
        t.setContentDescription("Folder Sampah: " + jalurSampah);
    }

    // ===== Suara dan Equalizer =====
    void halamanSuara() {
        halaman("Suara dan Equalizer");
        saklarToast("Tampilkan Tombol Equalizer di Beranda", "tampil_equalizer", false,
                "Tombol Equalizer ditampilkan di Beranda.",
                "Tombol Equalizer disembunyikan dari Beranda.");
        TextView judulSuara = Ui.judul(this, isi, "Suara Operasi Berkas");
        judulSuara.setContentDescription("Bagian Suara Operasi Berkas");
        saklarNadaSelesai();
        Ui.judul(this, isi, "Pemisah Suara");
        saklarToast("Aktifkan Pemisah Suara", "pemisah_aktif", false,
                "Pemisah Suara diaktifkan.", "Pemisah Suara dimatikan.");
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

    // ===== Editor Teks dan Aksesibilitas =====
    // 20 nama warna persis lama, satu sumber di WarnaAksen.
    static final String[] NAMA_WARNA = WarnaAksen.NAMA;

    void halamanTeks() {
        halaman("Editor Teks dan Aksesibilitas");
        int ukuran = Ui.prefs(this).getInt("ukuran_font_editor", 14);
        Ui.kolom(this, isi, "Ukuran Font Editor", String.valueOf(ukuran), "pt", nilai -> {
            int aman = (int) Math.max(8, Math.min(40, Math.round(nilai)));
            Ui.prefs(this).edit().putInt("ukuran_font_editor", aman).apply();
        });
        saklar("Tampilkan Petunjuk Screen Reader", "petunjuk_sr", true);
        Ui.judul(this, isi, "Warna Aksen Aplikasi");
        int terpilih = Ui.prefs(this).getInt("warna_aksen", 0);
        if (terpilih < 0 || terpilih >= NAMA_WARNA.length) terpilih = 0;
        TextView kini = Ui.teks(this, isi, "Warna aksen sekarang: Nomor "
                + (terpilih + 1) + " — " + NAMA_WARNA[terpilih]);
        kini.setContentDescription("Warna aksen sekarang: Nomor "
                + (terpilih + 1) + ", " + NAMA_WARNA[terpilih]);
        Ui.teks(this, isi, "Pilih satu dari 20 warna di bawah ini. Warna pilihan mewarnai "
                + "tombol utama, saklar yang aktif, dan sorotan pilihan di seluruh aplikasi. "
                + "Warna teks isi tidak berubah.");
        RadioGroup grup = new RadioGroup(this);
        grup.setOrientation(RadioGroup.VERTICAL);
        isi.addView(grup);
        RadioButton[] tombolWarna = new RadioButton[NAMA_WARNA.length];
        for (int i = 0; i < NAMA_WARNA.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(android.view.View.generateViewId());
            rb.setText((i + 1) + ". " + NAMA_WARNA[i]);
            WarnaAksen.terapkan(this, rb);
            rb.setContentDescription("Warna " + (i + 1) + ", " + NAMA_WARNA[i]
                    + (i == terpilih ? ", terpilih" : ""));
            grup.addView(rb);
            tombolWarna[i] = rb;
        }
        grup.check(tombolWarna[terpilih].getId());
        grup.setOnCheckedChangeListener((g, id) -> {
            int idx = -1;
            for (int i = 0; i < tombolWarna.length; i++)
                if (tombolWarna[i].getId() == id) idx = i;
            if (idx < 0 || idx == Ui.prefs(this).getInt("warna_aksen", 0)) return;
            Ui.prefs(this).edit().putInt("warna_aksen", idx).apply();
            kini.setText("Warna aksen sekarang: Nomor " + (idx + 1) + " — " + NAMA_WARNA[idx]);
            kini.setContentDescription("Warna aksen sekarang: Nomor "
                    + (idx + 1) + ", " + NAMA_WARNA[idx]);
            for (int i = 0; i < tombolWarna.length; i++)
                tombolWarna[i].setContentDescription("Warna " + (i + 1) + ", "
                        + NAMA_WARNA[i] + (i == idx ? ", terpilih" : ""));
            // Terapkan SEKARANG ke layar ini; layar lain di tumpukan
            // dibuat ulang PlaAppMandiri saat kembali tampil.
            WarnaAksen.terapkanPohon(this, getWindow().getDecorView());
            Ui.toast(this, "Warna aksen diganti: Nomor " + (idx + 1) + " — "
                    + NAMA_WARNA[idx] + ". Warna baru berlaku di seluruh aplikasi.");
        });
    }

    // ===== Izin Aplikasi =====
    void halamanIzin() {
        halaman("Izin Aplikasi");
        Ui.teks(this, isi, "Semua izin yang dibutuhkan PLA Manajer dikumpulkan di halaman ini, "
                + "supaya tidak ada permintaan izin yang muncul tiba-tiba di tengah pemakaian. "
                + "Berikan yang kamu mau sekarang, atau lewati dulu — izin yang dilewati tetap "
                + "bisa diminta oleh fiturnya saat dipakai. Halaman ini bisa dibuka lagi kapan "
                + "pun dari Pengaturan, menu Izin Aplikasi.");
        Ui.judul(this, isi, "Izin lewat dialog sistem");
        butirIzin("Berkas Media",
                "Menampilkan gambar, audio, dan video di Beranda dan halaman kategori.",
                () -> {
                    if (Build.VERSION.SDK_INT >= 33)
                        return diberikan(Manifest.permission.READ_MEDIA_IMAGES)
                                && diberikan(Manifest.permission.READ_MEDIA_AUDIO)
                                && diberikan(Manifest.permission.READ_MEDIA_VIDEO);
                    if (Build.VERSION.SDK_INT >= 30)
                        return diberikan(Manifest.permission.READ_EXTERNAL_STORAGE);
                    return diberikan(Manifest.permission.READ_EXTERNAL_STORAGE)
                            && diberikan(Manifest.permission.WRITE_EXTERNAL_STORAGE);
                },
                () -> {
                    String[] izin;
                    if (Build.VERSION.SDK_INT >= 33)
                        izin = new String[]{Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_AUDIO,
                                Manifest.permission.READ_MEDIA_VIDEO};
                    else if (Build.VERSION.SDK_INT >= 30)
                        izin = new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
                    else
                        izin = new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE};
                    requestPermissions(izin, 41);
                });
        butirIzin("Notifikasi",
                "Menampilkan notifikasi pemutar musik, kolom kode penyambungan ADB, dan layanan yang sedang berjalan.",
                () -> Build.VERSION.SDK_INT < 33
                        || diberikan(Manifest.permission.POST_NOTIFICATIONS),
                () -> {
                    if (Build.VERSION.SDK_INT >= 33)
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42);
                });
        butirIzin("Bluetooth",
                "Menampilkan nama perangkat Bluetooth yang tersambung untuk keluaran suara pemutar dan Pemisah Suara.",
                () -> Build.VERSION.SDK_INT < 31
                        || diberikan(Manifest.permission.BLUETOOTH_CONNECT),
                () -> {
                    if (Build.VERSION.SDK_INT >= 31)
                        requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 43);
                });
        Ui.judul(this, isi, "Izin lewat halaman Pengaturan");
        butirIzin("Akses Semua Berkas",
                "Membuka, memindah, menyalin, dan mengelola semua berkas di memori telepon dan kartu SD.",
                () -> Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager(),
                () -> {
                    try {
                        startActivity(new Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                        } catch (Exception e2) {
                            Ui.toast(this, "Gagal membuka pengaturan izin");
                        }
                    }
                });
        butirIzin("Pasang Aplikasi dari Berkas APK",
                "Memasang aplikasi saat kamu membuka berkas APK dari pengelola berkas.",
                () -> Build.VERSION.SDK_INT < 26
                        || getPackageManager().canRequestPackageInstalls(),
                () -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        Ui.toast(this, "Gagal membuka pengaturan izin");
                    }
                });
        butirIzin("Pasang Nada Dering",
                "Memasang hasil edit audio langsung sebagai nada dering utama HP.",
                () -> Settings.System.canWrite(this),
                () -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        Ui.toast(this, "Gagal membuka pengaturan izin");
                    }
                });
        Button selesai = Ui.tombol(this, isi, "Selesai", v -> menuUtama());
        selesai.setContentDescription("Selesai. Tutup halaman izin aplikasi.");
    }

    boolean diberikan(String izin) {
        return checkSelfPermission(izin) == PackageManager.PERMISSION_GRANTED;
    }

    interface PemeriksaIzin { boolean sudah(); }

    void butirIzin(String nama, String tujuan, PemeriksaIzin pemeriksa, Runnable aksi) {
        Ui.judul(this, isi, nama);
        Ui.teks(this, isi, tujuan);
        TextView status = Ui.teks(this, isi, "");
        Button tombol = Ui.tombol(this, isi, "Berikan Izin", v -> aksi.run());
        Runnable segarkan = () -> {
            boolean ok;
            try { ok = pemeriksa.sudah(); } catch (Exception e) { ok = false; }
            status.setText(ok ? "Status: sudah diberikan" : "Status: belum diberikan");
            status.setContentDescription(status.getText());
            tombol.setText(ok ? "Sudah Diberikan" : "Berikan Izin");
            tombol.setContentDescription(ok ? "Izin " + nama + " sudah diberikan"
                    : "Berikan izin " + nama + ". " + tujuan);
            tombol.setEnabled(!ok);
        };
        penyegarIzin.add(segarkan);
        segarkan.run();
    }

    public void onRequestPermissionsResult(int kode, String[] izin, int[] hasil) {
        super.onRequestPermissionsResult(kode, izin, hasil);
        for (Runnable r : penyegarIzin) r.run();
    }

    // ===== Saklar bersama =====
    void saklar(String label, String kunci, boolean bawaan) {
        saklarToast(label, kunci, bawaan, null, null);
    }

    void saklarToast(String label, String kunci, boolean bawaan,
                     String toastNyala, String toastMati) {
        CheckBox c = Ui.centang(this, isi, label);
        c.setChecked(Ui.prefs(this).getBoolean(kunci, bawaan));
        c.setContentDescription(label + (c.isChecked() ? ", tercentang" : ", tidak tercentang"));
        c.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean(kunci, on).apply();
            v.setContentDescription(label + (on ? ", tercentang" : ", tidak tercentang"));
            if (on && toastNyala != null) Ui.toast(this, toastNyala);
            if (!on && toastMati != null) Ui.toast(this, toastMati);
        });
    }
}
