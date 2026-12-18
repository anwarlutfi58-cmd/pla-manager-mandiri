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

/**
 * Pengaturan persis pla-Manager lama: judul "Pengaturan Sistem",
 * daftar 7 menu, tiap menu halamannya sendiri berisi pengaturannya.
 * Tombol Kembali berupa FAB di kanan bawah (bukan butir daftar):
 * di daftar menu berlabel "Kembali", di halaman seksi berlabel
 * "Kembali ke daftar menu Pengaturan". Semua saklar bentuk Switch
 * dengan label TalkBack persis lama; toast panjang/pendek persis lama.
 */
public class PengaturanActivity extends Activity {
    LinearLayout isi;
    Button fabKembali;
    boolean diMenuUtama = true;
    String seksiKini = "";
    String hasilPeriksaTitik; // untuk tombol Salin Hasil Pemeriksaan
    final List<Runnable> penyegarIzin = new ArrayList<>();
    Runnable penyegarTersembunyi;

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
        setTitle("Pengaturan Sistem");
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
                "Buka menu Suara dan Equalizer. Tampilkan atau sembunyikan tombol Equalizer di Beranda; efek equalizer dinyalakan dari menu Equalizer, bukan dari Pengaturan.",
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

    // ===== Tampilan Beranda =====
    void halamanTampilan() {
        halaman("Tampilan Beranda", "tampilan");
        Ui.teks(this, isi, "Atur kartu apa saja yang tampil di Beranda sesuai keinginanmu. "
                + "Bawaan semuanya tampil; matikan saklar untuk menyembunyikan kartunya dari Beranda.");
        saklarToast("Tampilkan Kartu Cloud di Beranda",
                "Saklar tampilkan kartu Cloud di Beranda", "tampil_cloud", true,
                "Kartu Cloud DITAMPILKAN di Beranda.", "Kartu Cloud DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Kartu Sampah di Beranda",
                "Saklar tampilkan kartu Sampah di Beranda", "tampil_sampah", true,
                "Kartu Sampah DITAMPILKAN di Beranda.", "Kartu Sampah DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Kartu Favorit di Beranda",
                "Saklar tampilkan kartu Favorit di Beranda", "tampil_favorit", true,
                "Kartu Favorit DITAMPILKAN di Beranda.", "Kartu Favorit DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Kartu Proyek di Beranda",
                "Saklar tampilkan kartu Proyek di Beranda", "tampil_proyek", true,
                "Kartu Proyek DITAMPILKAN di Beranda.", "Kartu Proyek DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Pemutar Terakhir di Beranda",
                "Saklar tampilkan pemutar terakhir di Beranda", "mini_player", true,
                "Pemutar Terakhir DITAMPILKAN di Beranda (bila ada lagu yang terakhir diputar).",
                "Pemutar Terakhir DISEMBUNYIKAN dari Beranda.", false);
        Ui.teks(this, isi, "Bila saklar ini menyala dan ada lagu yang terakhir diputar, tombol "
                + "pemutar kecil muncul di bawah kanan Beranda sebagai pengingat. Dari tombol itu "
                + "putar bisa dilanjutkan dari posisi terakhir tanpa membuka berkasnya lagi; "
                + "mengetuk judulnya membuka pemutar penuh.");
    }

    // ===== Fitur dan Editor =====
    void halamanFitur() {
        halaman("Fitur dan Editor", "fitur");
        saklar("Tampilkan Menu Edit Gambar", null, "tampil_edit_foto", false);
        saklar("Tampilkan Menu Edit Audio", null, "tampil_edit_audio", false);
        saklar("Tampilkan Menu Pengubah Suara", null, "tampil_pengubah_suara", true);
        saklar("Tampilkan Menu Edit Video", null, "tampil_edit_video", false);
        saklar("Tampilkan Pembuat Aplikasi (PLA Buat APK) di Beranda & Manajer Aplikasi",
                null, "tampil_buat_apk", false);
        saklarToast("Tampilkan Menu PLA TXT ke PDF", null, "tampil_txt_pdf", false,
                "PLA TXT ke PDF AKTIF: kartunya tampil di Beranda dan pilihan Ubah ke PDF muncul di halaman berkas.",
                "PLA TXT ke PDF NONAKTIF: kartunya disembunyikan dari Beranda dan pilihan Ubah ke PDF tidak muncul di halaman berkas.",
                true);
        Ui.teks(this, isi, "NYALA = kartu PLA TXT ke PDF tampil di Beranda dan pilihan Ubah ke "
                + "PDF muncul di halaman berkas. MATI = keduanya disembunyikan.");
    }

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
                + "Unduhan, dan penjelajah Memori Telepon dan Kartu SD. MATI = semuanya tampil "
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

    // ===== Diagnostik MediaStore persis DotFileDiagnostics lama =====
    static boolean jalurTitik(String path) {
        if (path == null) return false;
        for (String seg : path.replace('\\', '/').split("/"))
            if (seg.length() > 1 && seg.startsWith(".")) return true;
        return false;
    }

    static boolean barisTitik(String nama, String rel, String data) {
        if (nama != null && !nama.isEmpty() && nama.startsWith(".")) return true;
        if (rel != null && !rel.isEmpty() && jalurTitik(rel)) return true;
        return data != null && !data.isEmpty() && jalurTitik(data);
    }

    String periksaBerkasTitik() {
        boolean sembunyi = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        boolean tampilSemua = !sembunyi;
        boolean adaRel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        StringBuilder sb = new StringBuilder();
        sb.append("HASIL PEMERIKSAAN BERKAS TITIK\n");
        sb.append("Waktu pemeriksaan: ").append(new SimpleDateFormat(
                "dd-MM-yyyy HH:mm:ss", Locale.US).format(new Date())).append("\n\n");
        sb.append("=== NILAI SAKLAR ===\n");
        sb.append("Nilai mentah showHiddenFiles (yang dibaca saringan): ")
                .append(tampilSemua).append("\n");
        sb.append(tampilSemua
                ? "Arti nilai mentah: saringan titik TIDAK bekerja — semua berkas ditampilkan.\n"
                : "Arti nilai mentah: saringan titik BEKERJA — berkas titik disembunyikan.\n");
        sb.append("Nilai hideDotFiles (yang ditampilkan saklar Sembunyikan): ")
                .append(sembunyi).append("\n");
        sb.append(sembunyi ? "Arti nilai saklar: saklar Sembunyikan NYALA.\n"
                : "Arti nilai saklar: saklar Sembunyikan MATI.\n");
        sb.append("Kedua nilai searah: ")
                .append(sembunyi == !tampilSemua ? "Ya" : "TIDAK — INI MASALAHNYA")
                .append(" (hideDotFiles harus selalu kebalikan showHiddenFiles).\n");
        if (tampilSemua)
            sb.append("Catatan: saklar sedang di posisi TAMPILKAN SEMUA, jadi pada pemeriksaan ini saringan titik memang tidak membuang baris apa pun. Untuk menguji penyembunyian, nyalakan saklar Sembunyikan dulu lalu periksa lagi.\n");
        sb.append("\n");
        rantaiKategori(sb, "AUDIO", MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                tampilSemua, adaRel, true);
        rantaiKategori(sb, "GAMBAR", MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                tampilSemua, adaRel, false);
        rantaiKategori(sb, "VIDEO", MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                tampilSemua, adaRel, false);
        sb.append("=== PEMINDAIAN DISK LANGSUNG — FOLDER MUSIK ===\n");
        File musikInternal = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_MUSIC);
        pindaiMusik(sb, musikInternal, "Memori telepon");
        File sd = Penyimpanan.akarSd(this);
        if (sd == null) sb.append("Kartu SD: tidak ada kartu SD yang terbaca.\n");
        else pindaiMusik(sb, new File(sd, "Music"), "Kartu SD");
        sb.append("\nSelesai. Salin seluruh teks ini dan kirimkan ke Mawar untuk dibaca hasilnya.\n");
        return sb.toString();
    }

    void rantaiKategori(StringBuilder sb, String label, Uri uri,
                        boolean tampilSemua, boolean adaRel, boolean contoh) {
        String[] proj = adaRel
                ? new String[]{MediaStore.MediaColumns.DATA,
                        MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.RELATIVE_PATH}
                : new String[]{MediaStore.MediaColumns.DATA,
                        MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE};
        int mentah = 0, namaTitik = 0, relTitik = 0, dataTitik = 0;
        List<String[]> contohBaris = new ArrayList<>();
        try (Cursor c = getContentResolver().query(uri, proj, null, null, null)) {
            if (c != null) {
                int iData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                int iNama = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
                int iRel = adaRel ? c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                while (c.moveToNext()) {
                    mentah++;
                    String nama = iNama >= 0 ? c.getString(iNama) : null;
                    String rel = iRel >= 0 ? c.getString(iRel) : null;
                    String data = iData >= 0 ? c.getString(iData) : null;
                    if (nama != null && !nama.isEmpty() && nama.startsWith(".")) namaTitik++;
                    if (rel != null && !rel.isEmpty() && jalurTitik(rel)) relTitik++;
                    if (data != null && !data.isEmpty() && jalurTitik(data)) dataTitik++;
                    if (contoh && contohBaris.size() < 5 && barisTitik(nama, rel, data))
                        contohBaris.add(new String[]{nama, rel, data,
                                String.valueOf(data != null && !data.isEmpty()
                                        && new File(data).exists())});
                }
            }
        } catch (Exception ignored) {}
        String pilihan = MediaStore.MediaColumns.SIZE + " > 0";
        if (!tampilSemua) {
            String nama = MediaStore.MediaColumns.DISPLAY_NAME;
            StringBuilder ex = new StringBuilder("(").append(nama)
                    .append(" IS NULL OR ").append(nama).append(" NOT LIKE '.%')");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                String rel = MediaStore.MediaColumns.RELATIVE_PATH;
                ex.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                        .append(" NOT LIKE '.%')");
                ex.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                        .append(" NOT LIKE '%/.%')");
            } else {
                String data = MediaStore.MediaColumns.DATA;
                ex.append(" AND (").append(data).append(" IS NULL OR ").append(data)
                        .append(" NOT LIKE '%/.%')");
            }
            pilihan += " AND (" + ex + ")";
        }
        int sesudahKueri = 0, buangAplikasi = 0, buangHilang = 0, buangTitik = 0, akhir = 0;
        try (Cursor c = getContentResolver().query(uri, proj, pilihan, null, null)) {
            if (c != null) {
                int iData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                int iNama = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
                int iRel = adaRel ? c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                while (c.moveToNext()) {
                    sesudahKueri++;
                    String data = iData >= 0 ? c.getString(iData) : null;
                    if (data == null) data = "";
                    if (data.contains("/Android/data/") || data.contains("/Android/obb/")) {
                        buangAplikasi++; continue;
                    }
                    if (data.isEmpty() || !new File(data).exists()) {
                        buangHilang++; continue;
                    }
                    String nama = iNama >= 0 ? c.getString(iNama) : null;
                    String rel = iRel >= 0 ? c.getString(iRel) : null;
                    if (!tampilSemua && barisTitik(nama, rel, data)) {
                        buangTitik++; continue;
                    }
                    akhir++;
                }
            }
        } catch (Exception ignored) {}
        sb.append("=== KATEGORI ").append(label).append(" (daftar sistem MediaStore) ===\n");
        sb.append("Jumlah baris TANPA saringan apa pun: ").append(mentah).append("\n");
        sb.append("Baris yang nama tampilannya diawali titik: ").append(namaTitik).append("\n");
        if (adaRel) sb.append("Baris yang jalur foldernya (jalur relatif) memuat folder titik: ")
                .append(relTitik).append("\n");
        else sb.append("Baris yang jalur foldernya (jalur relatif) memuat folder titik: "
                + "tidak tersedia di versi Android ini\n");
        sb.append("Baris yang alamat lengkapnya (DATA) memuat folder titik: ")
                .append(dataTitik).append("\n");
        sb.append("Jumlah sesudah saringan di tingkat kueri: ").append(sesudahKueri).append("\n");
        sb.append("Terbuang sesudah ambil karena folder aplikasi (Android/data atau Android/obb): ")
                .append(buangAplikasi).append("\n");
        sb.append("Terbuang sesudah ambil karena berkasnya sudah tidak ada di alamat DATA: ")
                .append(buangHilang).append("\n");
        sb.append("Terbuang sesudah ambil karena baris titik: ").append(buangTitik).append("\n");
        sb.append("Jumlah akhir sesudah semua saringan kode: ").append(akhir).append("\n");
        sb.append("Angka yang dipakai Beranda untuk ").append(label).append(": ")
                .append(angkaBeranda(uri)).append("\n\n");
        if (contoh) {
            sb.append("=== CONTOH BARIS TITIK DI ").append(label)
                    .append(" (paling banyak 5) ===\n");
            if (contohBaris.isEmpty())
                sb.append("Tidak ada baris titik yang ditemukan di kategori ")
                        .append(label).append(".\n");
            for (int i = 0; i < contohBaris.size(); i++) {
                String[] ex = contohBaris.get(i);
                sb.append("Contoh ").append(i + 1).append("\n");
                sb.append("Nama tampilan: ").append(ex[0] != null ? ex[0] : "(kosong)").append("\n");
                sb.append("Jalur relatif: ")
                        .append(ex[1] != null ? ex[1] : "(tidak tersedia)").append("\n");
                sb.append("Alamat DATA: ").append(ex[2] != null ? ex[2] : "(kosong)").append("\n");
                sb.append("Berkas masih ada di alamat DATA: ")
                        .append("true".equals(ex[3]) ? "Ya" : "Tidak").append("\n");
            }
            sb.append("\n");
        }
    }

    /** Angka kategori yang sama dengan hitungan Beranda (MainActivity). */
    int angkaBeranda(Uri uri) {
        boolean sembunyi = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        Set<String> tersembunyi = Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
        int jumlah = 0;
        try (Cursor c = getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DISPLAY_NAME},
                MediaStore.MediaColumns.SIZE + " > 0", null, null)) {
            if (c != null) while (c.moveToNext()) {
                String path = c.getString(0);
                if (path == null || path.contains("/Android/data/")
                        || path.contains("/Android/obb/")) continue;
                if (!new File(path).exists()) continue;
                if (sembunyi && barisTitik(c.getString(2), null, path)) continue;
                if (tersembunyi.contains(path)) continue;
                jumlah++;
            }
        } catch (Exception ignored) {}
        return jumlah;
    }

    void pindaiMusik(StringBuilder sb, File akar, String label) {
        sb.append(label).append(" (").append(akar.getAbsolutePath()).append("):\n");
        if (!akar.exists() || !akar.isDirectory()) {
            sb.append("Folder Musik tidak ditemukan di tempat ini.\n");
            return;
        }
        int folderTitik = 0, berkasTitik = 0, berkasDiTitik = 0, diperiksa = 0;
        String galat = null;
        try {
            ArrayDeque<Object[]> antre = new ArrayDeque<>();
            antre.add(new Object[]{akar, 0, false});
            while (!antre.isEmpty() && diperiksa < 4000) {
                Object[] butir = antre.removeFirst();
                File item = (File) butir[0];
                int dalam = (Integer) butir[1];
                boolean diDalamTitik = (Boolean) butir[2];
                File[] anak = item.listFiles();
                if (anak == null) continue;
                for (File f : anak) {
                    if (diperiksa >= 4000) break;
                    diperiksa++;
                    boolean titik = f.getName().length() > 1 && f.getName().startsWith(".");
                    if (f.isDirectory()) {
                        if (titik) folderTitik++;
                        if (dalam < 3) antre.add(new Object[]{f, dalam + 1, diDalamTitik || titik});
                    } else {
                        if (titik) berkasTitik++;
                        else if (diDalamTitik) berkasDiTitik++;
                    }
                }
            }
        } catch (Exception e) {
            galat = e.getMessage();
        }
        sb.append("Folder berawalan titik: ").append(folderTitik).append("\n");
        sb.append("Berkas berawalan titik: ").append(berkasTitik).append("\n");
        sb.append("Berkas biasa di dalam folder titik: ").append(berkasDiTitik).append("\n");
        sb.append("Jumlah entri yang diperiksa: ").append(diperiksa).append("\n");
        if (galat != null) sb.append("Catatan: pemindaian berhenti karena ").append(galat).append("\n");
    }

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
        halaman("Suara dan Equalizer", "suara");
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
        saklarToast("Tampilkan Tombol Equalizer di Beranda",
                "Tampilkan Tombol Equalizer di Beranda",
                "show_equalizer_on_home", bawaanEq,
                "Tombol Equalizer ditampilkan di Beranda.",
                "Tombol Equalizer disembunyikan dari Beranda.", false);
        judulBagian("Suara Operasi Berkas", "Bagian Suara Operasi Berkas");
        saklarNadaSelesai();
        judulBagian("Pemisah Suara", null);
        saklarToast("Aktifkan Pemisah Suara", null, "pemisah_aktif", false,
                "Pemisah Suara diaktifkan.", "Pemisah Suara dimatikan.", false);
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

    // ===== Editor Teks dan Aksesibilitas =====
    static final String[] NAMA_WARNA = WarnaAksen.NAMA;

    void halamanTeks() {
        halaman("Editor Teks dan Aksesibilitas", "teks");
        // Kunci "ukuran_font_editor" yang sama dibaca editor teks:
        // SeekBar 0-30, bawaan 14, menggeser langsung menyimpan.
        int ukuran = Ui.prefs(this).getInt("ukuran_font_editor", 14);
        if (ukuran < 0) ukuran = 0;
        if (ukuran > 30) ukuran = 30;
        TextView labelFont = Ui.teks(this, isi, "Ukuran Font Editor: " + ukuran);
        SeekBar seek = new SeekBar(this);
        seek.setMax(30);
        seek.setProgress(ukuran);
        WarnaAksen.terapkan(this, seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                labelFont.setText("Ukuran Font Editor: " + p);
                Ui.prefs(PengaturanActivity.this).edit()
                        .putInt("ukuran_font_editor", p).apply();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        isi.addView(seek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        saklar("Tampilkan Petunjuk Screen Reader", null, "petunjuk_sr", true);
        TextView judulWarna = Ui.teks(this, isi, "Warna Aksen Aplikasi");
        judulWarna.setTextSize(16);
        judulWarna.setTypeface(judulWarna.getTypeface(), Typeface.BOLD);
        int terpilih = WarnaAksen.indeks(this);
        TextView kini = Ui.teks(this, isi, "Warna aksen sekarang: Nomor "
                + (terpilih + 1) + " — " + NAMA_WARNA[terpilih]);
        kini.setTextSize(14);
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
            rb.setId(View.generateViewId());
            rb.setText((i + 1) + ". " + NAMA_WARNA[i]);
            // Lingkaran tiap radio diwarnai warna pilihannya sendiri.
            rb.setButtonTintList(ColorStateList.valueOf(WarnaAksen.WARNA[i]));
            rb.setMinHeight(dp(48));
            rb.setContentDescription("Warna " + (i + 1) + ", " + NAMA_WARNA[i]
                    + (i == terpilih ? ", terpilih" : ""));
            grup.addView(rb, new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tombolWarna[i] = rb;
        }
        grup.check(tombolWarna[terpilih].getId());
        grup.setOnCheckedChangeListener((g, id) -> {
            int idx = -1;
            for (int i = 0; i < tombolWarna.length; i++)
                if (tombolWarna[i].getId() == id) idx = i;
            if (idx < 0 || idx == WarnaAksen.indeks(this)) return;
            Ui.prefs(this).edit().putInt("warna_aksen", idx).apply();
            kini.setText("Warna aksen sekarang: Nomor " + (idx + 1) + " — " + NAMA_WARNA[idx]);
            kini.setContentDescription("Warna aksen sekarang: Nomor "
                    + (idx + 1) + ", " + NAMA_WARNA[idx]);
            for (int i = 0; i < tombolWarna.length; i++)
                tombolWarna[i].setContentDescription("Warna " + (i + 1) + ", "
                        + NAMA_WARNA[i] + (i == idx ? ", terpilih" : ""));
            toastPanjang("Warna aksen diganti: Nomor " + (idx + 1) + " — "
                    + NAMA_WARNA[idx] + ". Warna baru berlaku di seluruh aplikasi.");
            recreate(); // halaman dibuat ulang agar warna baru langsung terlihat
        });
    }

    // ===== Izin Aplikasi =====
    void halamanIzin() {
        TextView judul = halaman("Izin Aplikasi", "izin");
        judul.setContentDescription("Izin Aplikasi");
        fabKembali.setContentDescription("Kembali");
        Ui.teks(this, isi, "Semua izin yang dibutuhkan PLA Manajer dikumpulkan di halaman ini, "
                + "supaya tidak ada permintaan izin yang muncul tiba-tiba di tengah pemakaian. "
                + "Berikan yang kamu mau sekarang, atau lewati dulu — izin yang dilewati tetap "
                + "bisa diminta oleh fiturnya saat dipakai. Halaman ini bisa dibuka lagi kapan "
                + "pun dari Pengaturan, menu Izin Aplikasi.");
        judulBagian("Izin lewat dialog sistem", null);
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
        if (Build.VERSION.SDK_INT >= 33)
            butirIzin("Notifikasi",
                    "Menampilkan notifikasi pemutar musik, kolom kode penyambungan ADB, dan layanan yang sedang berjalan.",
                    () -> diberikan(Manifest.permission.POST_NOTIFICATIONS),
                    () -> requestPermissions(
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42));
        if (Build.VERSION.SDK_INT >= 31)
            butirIzin("Bluetooth",
                    "Menampilkan nama perangkat Bluetooth yang tersambung untuk keluaran suara pemutar dan Pemisah Suara.",
                    () -> diberikan(Manifest.permission.BLUETOOTH_CONNECT),
                    () -> requestPermissions(
                            new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 43));
        judulBagian("Izin lewat halaman Pengaturan", null);
        if (Build.VERSION.SDK_INT >= 30)
            butirIzin("Akses Semua Berkas",
                    "Membuka, memindah, menyalin, dan mengelola semua berkas di memori telepon dan kartu SD.",
                    () -> Environment.isExternalStorageManager(),
                    () -> {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            try {
                                startActivity(new Intent(
                                        Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                            } catch (Exception ignored) {}
                        }
                    });
        if (Build.VERSION.SDK_INT >= 26)
            butirIzin("Pasang Aplikasi dari Berkas APK",
                    "Memasang aplikasi saat kamu membuka berkas APK dari pengelola berkas.",
                    () -> getPackageManager().canRequestPackageInstalls(),
                    () -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception ignored) {}
                    });
        butirIzin("Pasang Nada Dering",
                "Memasang hasil edit audio langsung sebagai nada dering utama HP.",
                () -> Settings.System.canWrite(this),
                () -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {}
                });
        Button selesai = Ui.tombol(this, isi, "Selesai", v -> menuUtama());
        selesai.setMinHeight(dp(56));
        selesai.setContentDescription("Selesai. Tutup halaman izin aplikasi.");
    }

    boolean diberikan(String izin) {
        return checkSelfPermission(izin) == PackageManager.PERMISSION_GRANTED;
    }

    interface PemeriksaIzin { boolean sudah(); }

    void butirIzin(String nama, String tujuan, PemeriksaIzin pemeriksa, Runnable aksi) {
        TextView judul = Ui.teks(this, isi, nama);
        judul.setTypeface(judul.getTypeface(), Typeface.BOLD);
        Ui.teks(this, isi, tujuan);
        TextView status = Ui.teks(this, isi, "");
        Button tombol = Ui.tombol(this, isi, "Berikan Izin", v -> aksi.run());
        Runnable segarkan = () -> {
            boolean ok;
            try { ok = pemeriksa.sudah(); } catch (Exception e) { ok = false; }
            status.setText(ok ? "Status: sudah diberikan" : "Status: belum diberikan");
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

    // ===== Saklar bersama (bentuk Switch, CD persis lama) =====
    Switch saklarMentah(String label) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(14);
        s.setMinHeight(dp(48));
        WarnaAksen.terapkan(this, s);
        isi.addView(s, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    void saklar(String label, String cd, String kunci, boolean bawaan) {
        saklarToast(label, cd, kunci, bawaan, null, null, false);
    }

    void saklarToast(String label, String cd, String kunci, boolean bawaan,
                     String toastNyala, String toastMati, boolean panjang) {
        Switch s = saklarMentah(label);
        if (cd != null) s.setContentDescription(cd);
        s.setChecked(Ui.prefs(this).getBoolean(kunci, bawaan));
        s.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean(kunci, on).apply();
            String pesan = on ? toastNyala : toastMati;
            if (pesan != null) {
                if (panjang) toastPanjang(pesan); else Ui.toast(this, pesan);
            }
        });
    }
}
