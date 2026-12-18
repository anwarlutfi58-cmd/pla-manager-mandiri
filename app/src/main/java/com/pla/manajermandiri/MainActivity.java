package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinPenyimpanan;
import java.io.File;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Beranda persis pla-Manager lama: judul PLA Manajer, Segarkan,
 * Penyimpanan (Memori Internal, Kartu SD), Kategori (Gambar, Audio,
 * Video, Dokumen, Download, Aplikasi), Fitur Utama, mini player
 * judul/Putar/Tutup.
 *
 * Perbaikan 2026-12-18 (laporan Bos: sering terhenti membuka Beranda
 * Audio, memori tidak akurat, kartu SD tidak terbaca): seperti lama,
 * Beranda digambar SEGERA dan angka penyimpanan + hitungan kategori
 * dihitung di LATAR (dulu lima pemindaian MediaStore penuh berjalan
 * di utas utama setiap onCreate+onResume, ribuan lagu membuat
 * aplikasi terhenti). Memori nominal desimal dan SD volume removable
 * lewat Penyimpanan, persis StorageHelper lama. Hitungan kategori
 * per koleksi MediaStore, ukuran > 0, di luar Android/data|obb,
 * saringan titik + sembunyikan, dokumen dipersempit, Download hanya
 * akar volume — sama seperti MediaScannerHelper lama.
 */
public class MainActivity extends Activity {
    TextView miniJudul;
    Button miniPutar;
    LinearLayout miniBar;
    LinearLayout isi;
    Button btnInternal, btnSd;
    final Map<String, Button> btnKategori = new HashMap<>();
    final ExecutorService latar = Executors.newSingleThreadExecutor();
    volatile int generasi = 0;
    boolean izinDiminta = false;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        mintaIzin();
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        tampil();
    }
    protected void onResume() { super.onResume(); tampil(); }
    protected void onDestroy() { generasi++; latar.shutdownNow(); super.onDestroy(); }

    void tampil() {
        if (isi == null) return;
        final int gen = ++generasi;
        isi.removeAllViews();
        btnKategori.clear();
        SharedPreferences p = Ui.prefs(this);
        Ui.judul(this, isi, "PLA Manajer");
        Ui.tombol(this, isi, "Segarkan", v -> {
            tampil();
            Ui.toast(this, "Disegarkan");
            Ui.nadaSelesai(this);
        });

        Ui.judul(this, isi, "Penyimpanan");
        btnInternal = tombolPenyimpanan("Memori Internal",
                Environment.getExternalStorageDirectory());
        btnSd = tombolPenyimpanan("Kartu SD", null);

        Ui.judul(this, isi, "Kategori");
        kategori("Gambar", "gambar");
        kategori("Audio", "audio");
        kategori("Video", "video");
        kategori("Dokumen", "dokumen");
        Button unduhan = Ui.tombol(this, isi, "Download", v -> {
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("path", Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS).getAbsolutePath());
            startActivity(i);
        });
        unduhan.setContentDescription("Download");
        btnKategori.put("unduhan", unduhan);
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
        if (p.getBoolean("tampil_equalizer", false))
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

        // Angka penyimpanan + kategori di latar, seperti lama.
        latar.execute(() -> {
            try {
                String internal = Penyimpanan.infoInternal(this);
                File sd = Penyimpanan.akarSd(this);
                String sdInfo = Penyimpanan.infoSd(this);
                Map<String, String> stats = hitungSemuaKategori();
                if (gen != generasi || isFinishing()) return;
                runOnUiThread(() -> {
                    if (gen != generasi || isFinishing()) return;
                    pasangLabel(btnInternal, "Memori Internal, " + internal);
                    pasangLabel(btnSd, "Kartu SD, " + sdInfo);
                    btnSd.setOnClickListener(v -> {
                        if (sd == null) { Ui.toast(this, "SD tidak ada"); return; }
                        Intent i = new Intent(this, BerkasActivity.class);
                        i.putExtra("path", sd.getAbsolutePath());
                        startActivity(i);
                    });
                    for (Map.Entry<String, String> e : stats.entrySet()) {
                        Button b = btnKategori.get(e.getKey());
                        if (b != null) pasangLabel(b, namaKategori(e.getKey()) + ", " + e.getValue());
                    }
                });
            } catch (Exception ignored) { /* Beranda tetap tampil */ }
        });
    }

    void pasangLabel(Button b, String label) {
        if (b == null) return;
        b.setText(label);
        b.setContentDescription(label);
    }
    String namaKategori(String kunci) {
        switch (kunci) {
            case "gambar": return "Gambar";
            case "audio": return "Audio";
            case "video": return "Video";
            case "dokumen": return "Dokumen";
            default: return "Download";
        }
    }
    Button tombolPenyimpanan(String nama, File folder) {
        String label = nama;
        Button b = Ui.tombol(this, isi, label, v -> {
            File tujuan = folder;
            if (tujuan == null) tujuan = Penyimpanan.akarSd(this);
            if (tujuan == null) { Ui.toast(this, nama + " tidak ditemukan"); return; }
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("path", tujuan.getAbsolutePath());
            startActivity(i);
        });
        b.setContentDescription(label);
        return b;
    }
    void kategori(String nama, String kunci) {
        String label = nama;
        Button b = Ui.tombol(this, isi, label, v -> {
            Intent i = new Intent(this, BerkasActivity.class);
            i.putExtra("kategori", kunci);
            startActivity(i);
        });
        b.setContentDescription(label);
        btnKategori.put(kunci, b);
    }

    static final Set<String> EKSTENSI_DOKUMEN = new HashSet<>(Arrays.asList(
            "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
            "csv", "epub", "rtf", "odt", "ods", "odp"));

    /** Hitungan kategori persis MediaScannerHelper lama. Di latar. */
    Map<String, String> hitungSemuaKategori() {
        Map<String, String> hasil = new HashMap<>();
        hasil.put("gambar", statistikKoleksi(MediaStore.Images.Media.EXTERNAL_CONTENT_URI));
        hasil.put("audio", statistikKoleksi(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI));
        hasil.put("video", statistikKoleksi(MediaStore.Video.Media.EXTERNAL_CONTENT_URI));
        long[] dok = new long[2], unduh = new long[2];
        boolean sembunyiTitik = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        Set<String> tersembunyi = Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
        String akarInternal = Environment.getExternalStorageDirectory().getAbsolutePath();
        File sd = Penyimpanan.akarSd(this);
        String akarSd = sd != null ? sd.getAbsolutePath() : null;
        try (Cursor c = getContentResolver().query(
                MediaStore.Files.getContentUri("external"),
                new String[]{MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DISPLAY_NAME},
                MediaStore.MediaColumns.SIZE + " > 0", null, null)) {
            if (c != null) while (c.moveToNext()) {
                String path = c.getString(0);
                if (path == null || MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                if (!new File(path).exists()) continue;
                if (sembunyiTitik && MesinPenyimpanan.barisTersembunyi(c.getString(2), null, path))
                    continue;
                if (tersembunyi.contains(path)) continue;
                long ukuran = c.getLong(1);
                String nama = c.getString(2);
                String ext = "";
                if (nama != null) {
                    int titik = nama.lastIndexOf('.');
                    if (titik >= 0) ext = nama.substring(titik + 1).toLowerCase(Locale.US);
                }
                if (EKSTENSI_DOKUMEN.contains(ext)) { dok[0] += ukuran; dok[1]++; }
                if (diFolderUnduhanAkar(path, akarInternal)
                        || (akarSd != null && diFolderUnduhanAkar(path, akarSd))) {
                    unduh[0] += ukuran; unduh[1]++;
                }
            }
        } catch (Exception ignored) {}
        hasil.put("dokumen", MesinPenyimpanan.formatUkuran(dok[0]) + " (" + dok[1] + ")");
        hasil.put("unduhan", MesinPenyimpanan.formatUkuran(unduh[0]) + " (" + unduh[1] + ")");
        return hasil;
    }
    static boolean diFolderUnduhanAkar(String path, String akar) {
        return path.startsWith(akar + "/Download/") || path.startsWith(akar + "/Downloads/");
    }
    String statistikKoleksi(Uri uri) {
        long jumlah = 0, ukuran = 0;
        boolean sembunyiTitik = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        Set<String> tersembunyi = Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
        try (Cursor c = getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DISPLAY_NAME},
                MediaStore.MediaColumns.SIZE + " > 0", null, null)) {
            if (c != null) while (c.moveToNext()) {
                String path = c.getString(0);
                if (path == null || MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                if (!new File(path).exists()) continue;
                if (sembunyiTitik && MesinPenyimpanan.barisTersembunyi(c.getString(2), null, path))
                    continue;
                if (tersembunyi.contains(path)) continue;
                jumlah++;
                ukuran += c.getLong(1);
            }
        } catch (Exception ignored) {}
        return MesinPenyimpanan.formatUkuran(ukuran) + " (" + jumlah + ")";
    }

    void buka(Class<?> kelas) { startActivity(new Intent(this, kelas)); }
    void mintaIzin() {
        if (izinDiminta) return;
        izinDiminta = true;
        List<String> perlu = new ArrayList<>();
        String[] calon = Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.READ_MEDIA_AUDIO,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.POST_NOTIFICATIONS,
                        Manifest.permission.RECORD_AUDIO}
                : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.RECORD_AUDIO};
        for (String izin : calon)
            if (checkSelfPermission(izin) != PackageManager.PERMISSION_GRANTED) perlu.add(izin);
        if (!perlu.isEmpty()) requestPermissions(perlu.toArray(new String[0]), 1);
        // Akses Semua Berkas TIDAK dibuka paksa tiap aplikasi dibuka;
        // tempatnya Pengaturan > Izin Aplikasi, seperti lama.
    }
}
