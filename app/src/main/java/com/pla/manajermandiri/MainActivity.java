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

/**
 * Beranda persis pla-Manager lama: PLA Manajer, Segarkan,
 * Penyimpanan (Memori Internal, Kartu SD "terpakai / total"
 * nominal), Kategori (Gambar, Audio, Video, Dokumen, Download,
 * Aplikasi), Fitur Utama, mini player pemutar terakhir
 * (judul/Putar-Jeda/Tutup pemutar terakhir, menempel bawah).
 *
 * Angka penyimpanan dan hitungan kategori dihitung pekerjaan latar
 * TERPISAH, pekerjaan lama dibatalkan, angka terakhir tetap tampil
 * saat onResume (tidak digambar ulang dari nol), pengecualian satu
 * bagian tidak membatalkan bagian lain. Izin persis lama: halaman
 * Izin Aplikasi sekali pada pemasangan baru; selain itu dialog
 * penjelasan sekali, lalu izin media + akses semua berkas; hitung
 * ulang sesudah izin kembali.
 */
public class MainActivity extends Activity {
    LinearLayout isi;
    Button btnSegarkan, btnInternal, btnSd, btnAplikasi;
    final Map<String, Button> btnKategori = new HashMap<>();
    LinearLayout miniBar;
    TextView miniJudul, miniAntrean;
    Button miniPutar;

    final ExecutorService latarPenyimpanan = Executors.newSingleThreadExecutor();
    final ExecutorService latarKategori = Executors.newSingleThreadExecutor();
    Future<?> tugasPenyimpanan;
    Future<?> tugasKategori;
    final AtomicInteger generasiPenyimpanan = new AtomicInteger();
    final AtomicInteger generasiKategori = new AtomicInteger();
    boolean segarkanBerjalan = false;

    // Mini ditutup untuk sesi ini: sembunyi sampai lagu lain diputar.
    static String miniDitutupJalur = "";
    String miniSembuhJalur = "";
    String miniSembuhSatuJalur = "";
    boolean penerimaTerdaftar = false;

    static final int KODE_IZIN_MEDIA = 61;
    static final int KODE_PILIH_GAMBAR = 62;
    static final int KODE_PILIH_AUDIO = 63;

    final BroadcastReceiver penerimaMini = new BroadcastReceiver() {
        public void onReceive(Context ctx, Intent intent) {
            if (intent == null) return;
            if (PemutarService.AKSI_KEADAAN.equals(intent.getAction())
                    || PemutarService.AKSI_SELESAI.equals(intent.getAction()))
                segarkanMini();
        }
    };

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
        isi.setPadding(24, 24, 24, 24);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        FrameLayout akar = new FrameLayout(this);
        akar.addView(gulir, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(akar);

        Ui.judul(this, isi, "PLA Manajer");
        btnSegarkan = Ui.tombol(this, isi, "Segarkan", v -> segarkanDariTombol());

        Ui.judul(this, isi, "Penyimpanan");
        btnInternal = Ui.tombol(this, isi, "Memori Internal, 0 GB / 0 GB", v ->
                bukaPenjelajah(Environment.getExternalStorageDirectory()
                        .getAbsolutePath()));
        btnSd = Ui.tombol(this, isi, "Kartu SD, 0 GB / 0 GB", v -> bukaKartuSd());

        Ui.judul(this, isi, "Kategori");
        kategori("Gambar", "gambar");
        kategori("Audio", "audio");
        kategori("Video", "video");
        kategori("Dokumen", "dokumen");
        Button unduhan = Ui.tombol(this, isi, "Download, 0 MB (0)", v ->
                bukaPenjelajah(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS).getAbsolutePath()));
        btnKategori.put("unduhan", unduhan);
        btnAplikasi = Ui.tombol(this, isi, "Aplikasi, Ketuk untuk lihat",
                v -> buka(AplikasiActivity.class));

        Ui.judul(this, isi, "Fitur Utama");
        // Kartu fitur dibuat sekali; tampil/sembunyi mengikuti saklar
        // di selaraskanKartu() tanpa menggambar ulang Beranda.
        kartuFitur("Proyek", "tampil_proyek", true,
                v -> buka(ProyekActivity.class));
        kartuFitur("Favorit", "tampil_favorit", true,
                v -> buka(FavoritActivity.class));
        kartuFitur("Sampah", "tampil_sampah", true,
                v -> buka(SampahActivity.class));
        Ui.tombol(this, isi, "Pengaturan", v -> buka(PengaturanActivity.class));
        kartuFitur("Cloud", "tampil_cloud", true,
                v -> buka(CloudActivity.class));
        kartuFitur("PLA Buat APK", "tampil_buat_apk", false,
                v -> buka(PembuatActivity.class));
        kartuFitur("PLA Edit Foto", "tampil_edit_foto", false, v -> pilihBerkas(
                "image/*", KODE_PILIH_GAMBAR));
        kartuFitur("PLA Edit Audio", "tampil_edit_audio", false, v -> pilihBerkas(
                "audio/*", KODE_PILIH_AUDIO));
        kartuFitur("Pengubah Suara", "tampil_pengubah_suara", true,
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
        kartuFitur("Pemisah Suara", "pemisah_aktif", false,
                v -> buka(PemisahSuaraActivity.class));

        // Mini player pemutar terakhir menempel dasar layar.
        miniBar = new LinearLayout(this);
        miniBar.setOrientation(LinearLayout.VERTICAL);
        miniBar.setPadding(16, 8, 16, 8);
        miniJudul = new TextView(this);
        miniJudul.setTextSize(16);
        miniJudul.setOnClickListener(v -> bukaPemutarPenuhDariBeranda());
        miniBar.addView(miniJudul);
        miniAntrean = new TextView(this);
        miniAntrean.setTextSize(14);
        miniAntrean.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        miniBar.addView(miniAntrean);
        miniPutar = Ui.tombol(this, miniBar, "Putar", v -> ketukPutarMini());
        Ui.tombol(this, miniBar, "Tutup pemutar terakhir", v -> {
            String kini = PemutarService.berkasKini;
            miniDitutupJalur = kini != null ? kini
                    : Ui.prefs(this).getString("terakhir_path", "");
            segarkanMini();
        });
        FrameLayout.LayoutParams lpMini = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpMini.gravity = Gravity.BOTTOM;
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

    final Map<String, Button> kartu = new HashMap<>();
    final Map<String, Boolean> kartuBawaan = new HashMap<>();

    /** bawaan null = ikut eq_enabled (migrasi saklar Equalizer lama). */
    Button kartuFitur(String label, String kunci, Boolean bawaan,
                      View.OnClickListener klik) {
        Button b = Ui.tombol(this, isi, label, klik);
        kartu.put(kunci, b);
        kartuBawaan.put(kunci, bawaan);
        return b;
    }

    void selaraskanKartu() {
        SharedPreferences p = Ui.prefs(this);
        for (Map.Entry<String, Button> e : kartu.entrySet()) {
            Boolean bawaan = kartuBawaan.get(e.getKey());
            boolean tampil;
            if (bawaan == null) {
                // Migrasi persis lama: kunci tampil belum ada ->
                // ikut eq_enabled; tampil_equalizer = kunci mandiri
                // sebelumnya, dibaca sebelum eq_enabled.
                tampil = p.contains(e.getKey())
                        ? p.getBoolean(e.getKey(), false)
                        : p.contains("tampil_equalizer")
                                ? p.getBoolean("tampil_equalizer", false)
                                : p.getBoolean("eq_enabled", false);
            } else {
                tampil = p.getBoolean(e.getKey(), bawaan);
            }
            e.getValue().setVisibility(tampil ? View.VISIBLE : View.GONE);
        }
    }

    void kategori(String nama, String kunci) {
        Button b = Ui.tombol(this, isi, nama + ", 0 MB (0)", v -> {
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("kategori", kunci);
            startActivity(i);
        });
        btnKategori.put(kunci, b);
    }

    void buka(Class<?> kelas) { startActivity(new Intent(this, kelas)); }

    void bukaPenjelajah(String path) {
        Intent i = new Intent(this, BerkasActivity.class);
        i.putExtra("initial_path", path);
        startActivity(i);
    }

    void bukaKartuSd() {
        File sd = Penyimpanan.akarSdLama(this);
        if (sd != null) bukaPenjelajah(sd.getAbsolutePath());
        else Ui.toast(this, "SD tidak ada");
    }

    /** PLA Edit Foto/Audio: pemilih sistem dulu, baru editor. */
    void pilihBerkas(String mime, int kode) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType(mime);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(i, kode); }
        catch (Exception e) { Ui.toast(this, "Gagal: " + e.getMessage()); }
    }

    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        if (hasil != RESULT_OK || data == null || data.getData() == null) {
            // Kembali dari halaman akses semua berkas: hitung ulang.
            segarkanPenyimpanan();
            muatStatistikKategori();
            segarkanMini();
            return;
        }
        Uri uri = data.getData();
        if (kode == KODE_PILIH_GAMBAR)
            tanganiBerkasPilihan(uri, EditorFotoActivity.class);
        else if (kode == KODE_PILIH_AUDIO)
            tanganiBerkasPilihan(uri, EditorAudioActivity.class);
    }

    void tanganiBerkasPilihan(Uri uri, Class<?> tujuan) {
        new Thread(() -> {
            try {
                String nama = "temp_file";
                Cursor c = null;
                try {
                    c = getContentResolver().query(uri, null, null, null, null);
                    if (c != null) {
                        int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (idx >= 0 && c.moveToFirst()) nama = c.getString(idx);
                    }
                } finally { if (c != null) c.close(); }
                File sementara = new File(getCacheDir(), nama);
                try (java.io.InputStream masuk =
                             getContentResolver().openInputStream(uri);
                     FileOutputStream keluar = new FileOutputStream(sementara)) {
                    if (masuk == null) throw new Exception("berkas kosong");
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
                }
                runOnUiThread(() -> {
                    Intent i = new Intent(this, tujuan);
                    i.putExtra("file_path", sementara.getAbsolutePath());
                    i.putExtra("path", sementara.getAbsolutePath());
                    startActivity(i);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }

    // ===== Izin persis lama =====

    boolean aksesPenyimpananLengkap() {
        boolean semuaBerkas = Build.VERSION.SDK_INT >= 30
                ? Environment.isExternalStorageManager()
                : checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                        == PackageManager.PERMISSION_GRANTED;
        boolean media = true;
        if (Build.VERSION.SDK_INT >= 33) {
            media = checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)
                            == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO)
                            == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)
                            == PackageManager.PERMISSION_GRANTED;
        }
        return semuaBerkas && media;
    }

    void mintaIzinPenyimpananPertama() {
        if (aksesPenyimpananLengkap()) return;
        SharedPreferences p = Ui.prefs(this);
        if (p.getBoolean("izin_penyimpanan_diminta", false)) return;
        p.edit().putBoolean("izin_penyimpanan_diminta", true).apply();
        new AlertDialog.Builder(this)
                .setTitle("Izin Penyimpanan")
                .setMessage("PLA Manajer perlu izin membaca memori telepon dan "
                        + "kartu SD agar bisa menampilkan berkas, gambar, audio, "
                        + "video, dokumen, dan unduhanmu. Izin ini diminta sekali "
                        + "di awal, supaya nanti membuka Memori Telepon atau "
                        + "Kartu SD langsung jalan tanpa ditanya lagi.")
                .setPositiveButton("Izinkan", (d, w) -> lakukanMintaIzin())
                .setNegativeButton("Nanti Saja", null)
                .show();
    }

    void lakukanMintaIzin() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_AUDIO,
                    Manifest.permission.READ_MEDIA_VIDEO}, KODE_IZIN_MEDIA);
        } else if (Build.VERSION.SDK_INT >= 30) {
            mungkinMintaAksesSemuaBerkas();
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, KODE_IZIN_MEDIA);
        }
    }

    void mungkinMintaAksesSemuaBerkas() {
        if (Build.VERSION.SDK_INT >= 30
                && !Environment.isExternalStorageManager()) {
            try {
                Intent i = new Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivityForResult(i, 64);
            } catch (Exception e) {
                try {
                    startActivityForResult(new Intent(
                            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), 64);
                } catch (Exception ignored) {}
            }
        }
    }

    public void onRequestPermissionsResult(int kode, String[] izin, int[] hasil) {
        super.onRequestPermissionsResult(kode, izin, hasil);
        if (kode == KODE_IZIN_MEDIA) {
            mungkinMintaAksesSemuaBerkas();
            // Hitung ulang sesudah izin: angka tidak lagi nol.
            segarkanPenyimpanan();
            muatStatistikKategori();
        }
    }

    /** Halaman Izin Aplikasi sekali pada pemasangan baru. */
    boolean mungkinTampilIzinPemasanganBaru() {
        SharedPreferences p = Ui.prefs(this);
        if (p.getBoolean("izin_awal_selesai", false)) return false;
        p.edit().putBoolean("izin_awal_selesai", true).apply();
        boolean pemasanganBaru;
        try {
            android.content.pm.PackageInfo info =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            pemasanganBaru = info.firstInstallTime == info.lastUpdateTime;
        } catch (Exception e) { pemasanganBaru = false; }
        if (!pemasanganBaru) return false;
        p.edit().putBoolean("izin_penyimpanan_diminta", true).apply();
        Intent i = new Intent(this, PengaturanActivity.class);
        i.putExtra("seksi", "izin");
        startActivity(i);
        return true;
    }

    // ===== Angka penyimpanan (pekerjaan latar terpisah) =====

    void segarkanPenyimpanan() {
        if (tugasPenyimpanan != null) tugasPenyimpanan.cancel(true);
        final int gen = generasiPenyimpanan.incrementAndGet();
        tugasPenyimpanan = latarPenyimpanan.submit(() -> {
            String internal;
            try { internal = Penyimpanan.infoInternal(this); }
            catch (Exception e) { internal = "Tidak tersedia"; }
            String sd;
            try { sd = Penyimpanan.infoSd(this); }
            catch (Exception e) { sd = "Tidak tersedia"; }
            if (gen != generasiPenyimpanan.get() || isFinishing()) return;
            String labelInternal = "Memori Internal, " + internal;
            String labelSd = "Kartu SD, " + sd;
            runOnUiThread(() -> {
                if (gen != generasiPenyimpanan.get() || isFinishing()) return;
                pasangLabel(btnInternal, labelInternal);
                pasangLabel(btnSd, labelSd);
            });
        });
    }

    void pasangLabel(Button b, String label) {
        if (b == null) return;
        b.setText(label);
        b.setContentDescription(label);
    }

    // ===== Hitungan kategori =====

    void muatStatistikKategori() {
        if (segarkanBerjalan) return;
        if (tugasKategori != null) tugasKategori.cancel(true);
        final int gen = generasiKategori.incrementAndGet();
        tugasKategori = latarKategori.submit(() -> {
            String keadaanSembunyiAwal = keadaanSembunyi();
            Map<String, long[]> semua = hitungSemuaKategori();
            if (!keadaanSembunyi().equals(keadaanSembunyiAwal))
                semua = hitungSemuaKategori();
            if (gen != generasiKategori.get() || isFinishing()) return;
            Map<String, long[]> hasil = semua;
            runOnUiThread(() -> {
                if (gen != generasiKategori.get() || isFinishing()) return;
                terapkanStatistik(hasil);
            });
        });
    }

    String keadaanSembunyi() {
        SharedPreferences p = Ui.prefs(this);
        Set<String> s = p.getStringSet("tersembunyi", new HashSet<>());
        return p.getBoolean("sembunyi_titik", true) + "|" + s.hashCode()
                + "|" + s.size();
    }

    void terapkanStatistik(Map<String, long[]> semua) {
        pasangKategori("gambar", "Gambar", semua.get("gambar"));
        pasangKategori("audio", "Audio", semua.get("audio"));
        pasangKategori("video", "Video", semua.get("video"));
        pasangKategori("dokumen", "Dokumen", semua.get("dokumen"));
        pasangKategori("unduhan", "Download", semua.get("unduhan"));
        pasangLabel(btnAplikasi, "Aplikasi, Ketuk untuk lihat");
    }

    void pasangKategori(String kunci, String nama, long[] stat) {
        long ukuran = stat != null ? stat[0] : 0;
        long jumlah = stat != null ? stat[1] : 0;
        pasangLabel(btnKategori.get(kunci), nama + ", "
                + MesinPenyimpanan.formatUkuran(ukuran) + " (" + jumlah + ")");
    }

    /**
     * Statistik per koleksi MediaStore persis lama; tiap bagian
     * pengecualiannya sendiri-sendiri. Nilai [ukuran, jumlah].
     */
    Map<String, long[]> hitungSemuaKategori() {
        Map<String, long[]> hasil = new HashMap<>();
        hasil.put("gambar", statistikKoleksi(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI));
        hasil.put("audio", statistikKoleksi(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI));
        hasil.put("video", statistikKoleksi(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI));
        long[][] dokUnduh = statistikBerkas();
        hasil.put("dokumen", dokUnduh[0]);
        hasil.put("unduhan", dokUnduh[1]);
        return hasil;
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

    long[] statistikKoleksi(Uri uri) {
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
                    }
                }
            }
        } catch (Exception ignored) { /* statistik kosong/parsial */ }
        return new long[]{ukuran, jumlah};
    }

    /** Satu lintasan MediaStore.Files: dokumen (ekstensi/MIME) + Download akar. */
    long[][] statistikBerkas() {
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

    // ===== Segarkan: pindai ulang media persis MediaRescanHelper lama =====

    void segarkanDariTombol() {
        if (segarkanBerjalan) return;
        segarkanBerjalan = true;
        btnSegarkan.setEnabled(false);
        if (tugasKategori != null) tugasKategori.cancel(true);
        final int gen = generasiKategori.incrementAndGet();
        tugasKategori = latarKategori.submit(() -> {
            try {
                long sebelum = totalJumlah(hitungSemuaKategori());
                pindaiUlangMedia();
                Map<String, long[]> sesudahMap = hitungSemuaKategori();
                long ditambah = totalJumlah(sesudahMap) - sebelum;
                if (gen != generasiKategori.get() || isFinishing()) return;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    terapkanStatistik(sesudahMap);
                    segarkanPenyimpanan();
                    Ui.toast(this, ditambah > 0
                            ? "Disegarkan — " + ditambah + " berkas baru ditemukan"
                            : "Disegarkan");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception ignored) {
            } finally {
                segarkanBerjalan = false;
                runOnUiThread(() -> btnSegarkan.setEnabled(true));
            }
        });
    }

    long totalJumlah(Map<String, long[]> semua) {
        long total = 0;
        for (long[] s : semua.values()) total += s[1];
        return total;
    }

    static final Set<String> EKSTENSI_PINDAI = new HashSet<>(java.util.Arrays.asList(
            "jpg", "jpeg", "png", "webp", "gif", "bmp",
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus", "amr", "mid",
            "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts",
            "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
            "csv", "epub", "rtf", "odt"));

    /**
     * Pendamaian dua arah: baris basi dihapus (volume terpasang),
     * berkas baru diserahkan ke pemindai per kelompok 400 dengan
     * batas waktu sendiri-sendiri.
     */
    void pindaiUlangMedia() {
        List<String> untukDipindai = damaiMedia();
        if (untukDipindai.isEmpty()) return;
        for (int mulai = 0; mulai < untukDipindai.size(); mulai += 400) {
            List<String> kelompok = untukDipindai.subList(mulai,
                    Math.min(untukDipindai.size(), mulai + 400));
            pindaiKelompok(kelompok.toArray(new String[0]));
        }
    }

    void pindaiKelompok(String[] jalur) {
        final java.util.concurrent.CountDownLatch selesai =
                new java.util.concurrent.CountDownLatch(jalur.length);
        try {
            MediaScannerConnection.scanFile(this, jalur, null,
                    (path, uri) -> selesai.countDown());
            selesai.await(30, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {}
    }

    List<String> damaiMedia() {
        List<String> jalurDisk = kumpulkanJalurDisk();
        Set<String> setDisk = new HashSet<>(jalurDisk);
        Map<String, Long> terindeks = new HashMap<>();
        Uri uriBerkas = MediaStore.Files.getContentUri("external");
        try (Cursor c = getContentResolver().query(uriBerkas,
                new String[]{MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DATA}, null, null, null)) {
            if (c != null) {
                int idxId = c.getColumnIndex(MediaStore.MediaColumns._ID);
                int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                while (c.moveToNext()) {
                    String path = idxData >= 0 ? c.getString(idxData) : null;
                    if (path != null && !path.isEmpty() && idxId >= 0)
                        terindeks.put(path, c.getLong(idxId));
                }
            }
        } catch (Exception ignored) {}

        List<String> untukDipindai = new ArrayList<>();
        if (!terindeks.isEmpty()) {
            for (Map.Entry<String, Long> e : terindeks.entrySet()) {
                String path = e.getKey();
                if (setDisk.contains(path)) continue;
                if (new File(path).exists()) continue;
                if (MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                if (!volumeTerpasang(path)) continue;
                try {
                    getContentResolver().delete(ContentUris.withAppendedId(
                            uriBerkas, e.getValue()), null, null);
                } catch (Exception ignored) {}
                untukDipindai.add(path);
            }
        }
        for (String path : jalurDisk)
            if (!terindeks.containsKey(path)) untukDipindai.add(path);
        return untukDipindai;
    }

    boolean volumeTerpasang(String path) {
        if (!path.startsWith("/storage/")) return false;
        String sisa = path.substring("/storage/".length());
        int garis = sisa.indexOf('/');
        String pertama = garis >= 0 ? sisa.substring(0, garis) : sisa;
        String akar;
        if (pertama.equals("emulated")) {
            String sisa2 = sisa.substring("emulated/".length());
            int garis2 = sisa2.indexOf('/');
            String kedua = garis2 >= 0 ? sisa2.substring(0, garis2) : sisa2;
            akar = "/storage/emulated/" + kedua;
        } else {
            akar = "/storage/" + pertama;
        }
        try { return new File(akar).isDirectory(); }
        catch (Exception e) { return false; }
    }

    List<String> kumpulkanJalurDisk() {
        List<String> hasil = new ArrayList<>();
        Set<String> terlihat = new HashSet<>();
        List<File> akarVolume = new ArrayList<>();
        try { akarVolume.add(Environment.getExternalStorageDirectory()); }
        catch (Exception ignored) {}
        File sd = Penyimpanan.akarSdLama(this);
        if (sd != null && !akarVolume.contains(sd)) akarVolume.add(sd);
        for (File akar : akarVolume) {
            File sendiri = new File(akar, "PlaProjects");
            if (sendiri.isDirectory()) telusuri(sendiri, hasil, terlihat);
        }
        for (File akar : akarVolume) telusuri(akar, hasil, terlihat);
        return hasil;
    }

    void telusuri(File mulai, List<String> hasil, Set<String> terlihat) {
        java.util.ArrayDeque<File> tumpukan = new java.util.ArrayDeque<>();
        tumpukan.addLast(mulai);
        while (!tumpukan.isEmpty() && hasil.size() < 200000) {
            File dir = tumpukan.removeLast();
            File[] anak;
            try { anak = dir.listFiles(); } catch (Exception e) { anak = null; }
            if (anak == null) continue;
            for (File anakBerkas : anak) {
                if (hasil.size() >= 200000) break;
                if (anakBerkas.isDirectory()) {
                    if (folderDilewati(anakBerkas)) continue;
                    tumpukan.addLast(anakBerkas);
                } else if (anakBerkas.isFile()) {
                    String ext = MesinDaftar.ekstensiNama(anakBerkas.getName());
                    if (EKSTENSI_PINDAI.contains(ext)
                            && terlihat.add(anakBerkas.getAbsolutePath()))
                        hasil.add(anakBerkas.getAbsolutePath());
                }
            }
        }
    }

    boolean folderDilewati(File dir) {
        String p = dir.getAbsolutePath();
        if (p.endsWith("/Android/data") || p.endsWith("/Android/obb")) return true;
        String nama = dir.getName();
        if (nama.length() > 1 && nama.startsWith(".")) return true;
        try { return new File(dir, ".nomedia").exists(); }
        catch (Exception e) { return false; }
    }

    // ===== Mini player pemutar terakhir =====

    void segarkanMini() {
        if (miniBar == null) return;
        SharedPreferences p = Ui.prefs(this);
        String pathKini = PemutarService.berkasKini;
        String pathSimpanan = p.getString("terakhir_path", "");
        File berkasSimpanan = pathSimpanan != null && !pathSimpanan.isEmpty()
                ? new File(pathSimpanan) : null;
        boolean adaSimpanan = berkasSimpanan != null && berkasSimpanan.exists();
        String pathTampil = pathKini != null ? pathKini : pathSimpanan;
        if (!miniDitutupJalur.isEmpty()
                && pathTampil != null && !pathTampil.equals(miniDitutupJalur))
            miniDitutupJalur = "";
        if (!p.getBoolean("mini_player", true)
                || (pathKini == null && !adaSimpanan)
                || (!miniDitutupJalur.isEmpty()
                        && miniDitutupJalur.equals(pathTampil))) {
            miniBar.setVisibility(View.GONE);
            return;
        }
        String judul = pathKini != null ? new File(pathKini).getName()
                : p.getString("terakhir_judul", "");
        if (judul == null || judul.isEmpty())
            judul = berkasSimpanan != null ? berkasSimpanan.getName() : "";
        boolean putar = pathKini != null && PemutarService.berbunyi;
        int total = p.getInt("antrean_total", 0);
        if (total <= 1 && pathTampil != null) sembuhkanAntreanMini(pathTampil);
        String barisAntrean = total > 0
                ? "Lagu " + (p.getInt("antrean_indeks", 0) + 1) + " dari " + total
                : "";
        miniBar.setVisibility(View.VISIBLE);
        miniJudul.setText(judul);
        miniAntrean.setText(barisAntrean);
        miniAntrean.setVisibility(barisAntrean.isEmpty() ? View.GONE : View.VISIBLE);
        miniJudul.setContentDescription("Pemutar terakhir: " + judul + "."
                + (barisAntrean.isEmpty() ? "" : " " + barisAntrean + ".")
                + " Ketuk untuk membuka pemutar.");
        String labelPutar = putar ? "Jeda" : "Putar";
        miniPutar.setText(labelPutar);
        miniPutar.setContentDescription(labelPutar);
    }

    void sembuhkanAntreanMini(String path) {
        if (path.isEmpty() || !new File(path).exists()) return;
        if (miniSembuhJalur.equals(path) || miniSembuhSatuJalur.equals(path))
            return;
        miniSembuhJalur = path;
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            PemutarService.HasilPulih hasil = pulih;
            runOnUiThread(() -> {
                miniSembuhJalur = "";
                if (hasil != null && hasil.antrean.size() > 1
                        && path.equals(PemutarService.berkasKini))
                    PemutarService.perbaruiAntrean(this, hasil.antrean, hasil.indeks);
                if (hasil == null || hasil.antrean.size() <= 1)
                    miniSembuhSatuJalur = path;
                else if (miniSembuhSatuJalur.equals(path))
                    miniSembuhSatuJalur = "";
                segarkanMini();
            });
        }).start();
    }

    void ketukPutarMini() {
        String pathKini = PemutarService.berkasKini;
        SharedPreferences p = Ui.prefs(this);
        if (pathKini != null
                && (PemutarService.berbunyi || p.getInt("antrean_total", 0) > 1)) {
            PemutarService.perintah(this, "putar_jeda");
            miniPutar.postDelayed(this::segarkanMini, 400);
            return;
        }
        String path = pathKini != null ? pathKini
                : p.getString("terakhir_path", "");
        if (path == null || path.isEmpty() || !new File(path).exists()) {
            segarkanMini();
            return;
        }
        int posisiAwal = pathKini != null ? PemutarService.posisiMs()
                : p.getInt("terakhir_posisi_ms", 0);
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            List<String> antrean = pulih != null ? pulih.antrean
                    : java.util.Collections.singletonList(path);
            int indeks = pulih != null ? pulih.indeks : 0;
            runOnUiThread(() -> {
                if (pathKini != null) {
                    PemutarService.perbaruiAntrean(this, antrean, indeks);
                    PemutarService.perintah(this, "lanjut");
                } else {
                    PemutarService.putarDaftar(this, antrean, indeks, posisiAwal);
                }
                miniPutar.postDelayed(this::segarkanMini, 400);
            });
        }).start();
    }

    void bukaPemutarPenuhDariBeranda() {
        String pathKini = PemutarService.berkasKini;
        SharedPreferences p = Ui.prefs(this);
        String path = pathKini != null ? pathKini
                : p.getString("terakhir_path", "");
        if (path == null || path.isEmpty() || !new File(path).exists()) {
            segarkanMini();
            return;
        }
        int posisiAwal = pathKini == null ? p.getInt("terakhir_posisi_ms", 0) : 0;
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            List<String> antrean = pulih != null ? pulih.antrean
                    : java.util.Collections.singletonList(path);
            int indeks = pulih != null ? pulih.indeks : 0;
            runOnUiThread(() -> {
                Intent i = new Intent(this, PemutarActivity.class);
                i.putStringArrayListExtra("file_paths", new ArrayList<>(antrean));
                i.putExtra("start_path", path);
                i.putExtra("start_index", indeks);
                if (pathKini == null) i.putExtra("start_position_ms", posisiAwal);
                startActivity(i);
            });
        }).start();
    }
}
