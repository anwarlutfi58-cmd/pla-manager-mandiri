package com.pla.manajermandiri;

import android.app.*;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinDaftar;
import com.pla.manajermandiri.mesin.MesinPenyimpanan;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manajer berkas: memori telepon, kartu SD, kategori, cari, tandai,
 * salin/tempel/pindah/hapus/ubah nama, folder baru, sembunyikan,
 * segarkan, urut — persis pla-Manager lama.
 *
 * Perbaikan 2026-12-18 (sering terhenti membuka Beranda Audio,
 * kartu SD tidak terbaca): daftar dimuat di LATAR dan digambar
 * BERTAHAP 200 per halaman (dulu ribuan lagu dibuatkan tombolnya
 * sekaligus di utas utama sampai aplikasi terhenti); kartu SD dari
 * volume removable StorageManager lewat Penyimpanan, bukan tebakan
 * folder /storage. Kegagalan memuat ditampilkan sebabnya.
 */
public class BerkasActivity extends Activity {
    LinearLayout isi;
    File folder;
    String kategori;
    final Set<String> ditandai = new HashSet<>();
    static final List<String> papanSalin = new ArrayList<>();
    static boolean papanPindah = false;
    String cari = "";
    int urut = 0; // 0 nama 1 ukuran 2 tanggal
    List<File> daftarPenuh = new ArrayList<>();
    int halamanTampil = 1;
    final ExecutorService latar = Executors.newSingleThreadExecutor();
    volatile int generasi = 0;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        kategori = getIntent().getStringExtra("kategori");
        String pathAwal = getIntent().getStringExtra("path");
        folder = pathAwal != null ? new File(pathAwal)
                : Environment.getExternalStorageDirectory();
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        tampil();
    }
    protected void onDestroy() { generasi++; latar.shutdownNow(); super.onDestroy(); }
    public void onBackPressed() {
        if (kategori == null && folder != null && folder.getParentFile() != null
                && !folder.equals(Environment.getExternalStorageDirectory())
                && !folder.equals(Penyimpanan.akarSd(this))
                && folder.getAbsolutePath().startsWith("/storage")) {
            folder = folder.getParentFile(); tampil();
        } else super.onBackPressed();
    }

    /** Muat daftar di latar. Tidak pernah menahan utas utama. */
    List<File> daftar() {
        List<File> hasil = new ArrayList<>();
        boolean sembunyiTitik = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        Set<String> tersembunyi = Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
        if (kategori != null) {
            Uri uri;
            switch (kategori) {
                case "audio": uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; break;
                case "video": uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI; break;
                case "gambar": uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI; break;
                default: uri = MediaStore.Files.getContentUri("external");
            }
            String akarInternal = Environment.getExternalStorageDirectory().getAbsolutePath();
            File sd = Penyimpanan.akarSd(this);
            String akarSd = sd != null ? sd.getAbsolutePath() : null;
            try (Cursor c = getContentResolver().query(uri,
                    new String[]{MediaStore.MediaColumns.DATA,
                            MediaStore.MediaColumns.DISPLAY_NAME},
                    MediaStore.MediaColumns.SIZE + " > 0", null, null)) {
                if (c != null) while (c.moveToNext()) {
                    String p = c.getString(0);
                    if (p == null || MesinPenyimpanan.jalurAplikasiDikecualikan(p)) continue;
                    File f = new File(p);
                    if (!f.exists()) continue;
                    if (sembunyiTitik && MesinPenyimpanan.barisTersembunyi(c.getString(1), null, p))
                        continue;
                    if (tersembunyi.contains(p)) continue;
                    if (kategori.equals("dokumen")) {
                        String nama = c.getString(1);
                        String ext = "";
                        if (nama != null) {
                            int titik = nama.lastIndexOf('.');
                            if (titik >= 0) ext = nama.substring(titik + 1).toLowerCase(Locale.US);
                        }
                        if (!MainActivity.EKSTENSI_DOKUMEN.contains(ext)) continue;
                    }
                    if (kategori.equals("unduhan")
                            && !MainActivity.diFolderUnduhanAkar(p, akarInternal)
                            && !(akarSd != null && MainActivity.diFolderUnduhanAkar(p, akarSd)))
                        continue;
                    hasil.add(f);
                }
            } catch (Exception e) {
                throw new RuntimeException("Gagal memuat kategori " + kategori
                        + ": " + e.getMessage(), e);
            }
        } else {
            File[] anak = folder.listFiles();
            if (anak != null) hasil.addAll(Arrays.asList(anak));
            else if (!folder.canRead())
                throw new RuntimeException("Folder tidak bisa dibaca: "
                        + folder.getAbsolutePath()
                        + ". Periksa izin Akses Semua Berkas di Pengaturan > Izin Aplikasi.");
        }
        String cariKecil = cari.toLowerCase(Locale.US);
        hasil.removeIf(f -> (sembunyiTitik && f.getName().startsWith("."))
                || tersembunyi.contains(f.getAbsolutePath())
                || (!cariKecil.isEmpty()
                        && !f.getName().toLowerCase(Locale.US).contains(cariKecil)));
        // Kunci urut dihitung SEKALI per berkas, bukan tiap perbandingan.
        Map<File, Boolean> dirMap = new HashMap<>();
        Map<File, Long> kunciMap = new HashMap<>();
        for (File f : hasil) {
            dirMap.put(f, f.isDirectory());
            kunciMap.put(f, urut == 1 ? f.length() : urut == 2 ? f.lastModified() : 0L);
        }
        hasil.sort((a, b2) -> {
            boolean da = dirMap.get(a), db = dirMap.get(b2);
            if (da != db) return da ? -1 : 1;
            if (urut != 0) {
                int cmp = Long.compare(kunciMap.get(b2), kunciMap.get(a));
                if (cmp != 0) return cmp;
            }
            return a.getName().compareToIgnoreCase(b2.getName());
        });
        return hasil;
    }

    void tampil() {
        final int gen = ++generasi;
        halamanTampil = 1;
        isi.removeAllViews();
        Ui.judul(this, isi, kategori != null ? "Kategori " + kategori : folder.getAbsolutePath());
        Ui.teks(this, isi, "Memuat, tunggu sebentar");
        latar.execute(() -> {
            try {
                List<File> hasil = daftar();
                if (gen != generasi || isFinishing()) return;
                runOnUiThread(() -> {
                    if (gen != generasi || isFinishing()) return;
                    daftarPenuh = hasil;
                    gambar();
                });
            } catch (Exception e) {
                if (gen != generasi || isFinishing()) return;
                runOnUiThread(() -> {
                    if (gen != generasi || isFinishing()) return;
                    isi.removeAllViews();
                    Ui.judul(this, isi, kategori != null
                            ? "Kategori " + kategori : folder.getAbsolutePath());
                    Ui.teks(this, isi, e.getMessage());
                    Ui.tombol(this, isi, "Segarkan", v -> tampil());
                });
            }
        });
    }

    void gambar() {
        isi.removeAllViews();
        Ui.judul(this, isi, kategori != null ? "Kategori " + kategori : folder.getAbsolutePath());
        if (kategori == null) {
            Ui.tombol(this, isi, "Memori Telepon", v -> {
                folder = Environment.getExternalStorageDirectory(); tampil(); });
            Ui.tombol(this, isi, "Kartu SD", v -> {
                File sd = Penyimpanan.akarSd(this);
                if (sd != null) { folder = sd; tampil(); }
                else Ui.toast(this, "Kartu SD tidak ditemukan");
            });
            for (String k : new String[]{"audio", "video", "gambar", "dokumen", "unduhan"})
                Ui.tombol(this, isi, "Kategori " + k, v -> {
                    Intent i = new Intent(this, BerkasActivity.class);
                    i.putExtra("kategori", k); startActivity(i);
                });
        }
        EditText kolomCari = new EditText(this);
        kolomCari.setHint("Kolom pencarian");
        kolomCari.setContentDescription("Kolom pencarian");
        kolomCari.setText(cari);
        isi.addView(kolomCari);
        Ui.tombol(this, isi, "Cari", v -> { cari = kolomCari.getText().toString(); tampil(); });
        Ui.tombol(this, isi, "Segarkan", v -> { tampil(); Ui.toast(this, "Disegarkan"); });
        Ui.tombol(this, isi, "Urutkan: " + (urut == 0 ? "nama" : urut == 1 ? "ukuran" : "tanggal"),
                v -> { urut = (urut + 1) % 3; tampil(); });
        if (kategori == null)
            Ui.tombol(this, isi, "Buat Folder", v -> dialogTeks("Nama folder baru", nama -> {
                if (new File(folder, nama).mkdirs()) { Ui.nadaSelesai(this); tampil(); }
                else Ui.toast(this, "Gagal membuat folder");
            }));
        if (!papanSalin.isEmpty())
            Ui.tombol(this, isi, "Tempel (" + papanSalin.size() + " berkas)", v -> tempel());
        Ui.teks(this, isi, daftarPenuh.size() + " berkas");
        Ui.tombol(this, isi, "Tandai Semua", v -> {
            if (ditandai.size() == daftarPenuh.size()) ditandai.clear();
            else for (File f : daftarPenuh) ditandai.add(f.getAbsolutePath());
            gambar();
        });
        if (!ditandai.isEmpty()) {
            Ui.tombol(this, isi, "Salin yang ditandai (" + ditandai.size() + ")", v -> {
                papanSalin.clear(); papanSalin.addAll(ditandai); papanPindah = false;
                Ui.toast(this, ditandai.size() + " berkas disalin, buka folder tujuan lalu Tempel");
            });
            Ui.tombol(this, isi, "Pindah yang ditandai (" + ditandai.size() + ")", v -> {
                papanSalin.clear(); papanSalin.addAll(ditandai); papanPindah = true;
                Ui.toast(this, "Buka folder tujuan lalu Tempel");
            });
            Ui.tombol(this, isi, "Hapus yang ditandai (" + ditandai.size() + ")", v ->
                    konfirmasi("Hapus " + ditandai.size() + " berkas?", () -> {
                        for (String p : ditandai) hapusRekursif(new File(p));
                        ditandai.clear(); Ui.nadaSelesai(this); tampil();
                    }));
        }
        // Hanya halaman yang tampil yang digambar tombolnya.
        int tampilSampai = MesinDaftar.sudahTampil(daftarPenuh.size(), halamanTampil);
        for (int i = 0; i < tampilSampai; i++) {
            File f = daftarPenuh.get(i);
            String label = (f.isDirectory() ? "Folder " : "") + f.getName()
                    + (f.isFile() ? ", " + ukuran(f.length()) : "")
                    + (ditandai.contains(f.getAbsolutePath()) ? ", ditandai" : "");
            Button btn = Ui.tombol(this, isi, label, v -> ketuk(f));
            btn.setOnLongClickListener(v -> { menuBerkas(f); return true; });
        }
        if (MesinDaftar.masihAda(daftarPenuh.size(), halamanTampil)) {
            int sisa = daftarPenuh.size() - tampilSampai;
            Ui.tombol(this, isi, "Muat berikutnya, masih " + sisa + " berkas", v -> {
                halamanTampil++;
                gambar();
            });
        }
    }

    void ketuk(File f) {
        if (f.isDirectory()) { folder = f; kategori = null; tampil(); return; }
        String n = f.getName().toLowerCase(Locale.US);
        if (n.matches(".*\\.(mp3|wav|flac|ogg|m4a|aac)$")) {
            // Antrean penuh dari daftar penuh, lagu pertama yang diketuk.
            PemutarService.antrean.clear();
            int pos = 0;
            for (File d : daftarPenuh)
                if (d.getName().toLowerCase(Locale.US).matches(".*\\.(mp3|wav|flac|ogg|m4a|aac)$")) {
                    if (d.equals(f)) pos = PemutarService.antrean.size();
                    PemutarService.antrean.add(d.getAbsolutePath());
                }
            PemutarService.posisi = pos;
            PemutarService.mulai(this, "putar");
            startActivity(new Intent(this, PemutarActivity.class));
        } else if (n.endsWith(".txt")) {
            Intent i = new Intent(this, TeksActivity.class);
            i.putExtra("path", f.getAbsolutePath()); startActivity(i);
        } else if (n.endsWith(".pdf")) {
            Intent i = new Intent(this, PdfActivity.class);
            i.putExtra("path", f.getAbsolutePath()); startActivity(i);
        } else if (n.endsWith(".zip")) {
            Intent i = new Intent(this, ZipActivity.class);
            i.putExtra("path", f.getAbsolutePath()); startActivity(i);
        } else menuBerkas(f);
    }
    void menuBerkas(File f) {
        String[] menu = {"Tandai / lepas tanda", "Ubah nama", "Sembunyikan", "Hapus", "Bagikan"};
        new AlertDialog.Builder(this).setTitle(f.getName())
                .setItems(menu, (d, w) -> {
                    if (w == 0) {
                        if (!ditandai.remove(f.getAbsolutePath())) ditandai.add(f.getAbsolutePath());
                        gambar();
                    } else if (w == 1) dialogTeks("Nama baru", nama -> {
                        if (f.renameTo(new File(f.getParentFile(), nama))) {
                            Ui.nadaSelesai(this); tampil();
                        } else Ui.toast(this, "Gagal ubah nama");
                    });
                    else if (w == 2) {
                        Set<String> s = new HashSet<>(Ui.prefs(this)
                                .getStringSet("tersembunyi", new HashSet<>()));
                        s.add(f.getAbsolutePath());
                        Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
                        tampil();
                    } else if (w == 3) konfirmasi("Hapus " + f.getName() + "?", () -> {
                        hapusRekursif(f); Ui.nadaSelesai(this); tampil();
                    });
                    else {
                        Intent kirim = new Intent(Intent.ACTION_SEND);
                        kirim.setType("*/*");
                        kirim.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(f));
                        kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(kirim, "Bagikan"));
                        Ui.nadaSelesai(this);
                    }
                }).show();
    }
    void tempel() {
        new Thread(() -> {
            int ok = 0;
            for (String p : papanSalin) {
                File sumber = new File(p);
                File tujuan = new File(folder, sumber.getName());
                int i = 1;
                while (tujuan.exists()) {
                    String n = sumber.getName();
                    int titik = n.lastIndexOf('.');
                    tujuan = new File(folder, titik > 0
                            ? n.substring(0, titik) + " (" + i++ + ")" + n.substring(titik)
                            : n + " (" + i++ + ")");
                }
                try {
                    salinRekursif(sumber, tujuan);
                    if (papanPindah) hapusRekursif(sumber);
                    ok++;
                } catch (Exception ignored) {}
            }
            papanSalin.clear(); ditandai.clear();
            int hasil = ok;
            runOnUiThread(() -> {
                Ui.toast(this, hasil + " berkas ditempel");
                if (hasil > 0) Ui.nadaSelesai(this);
                tampil();
            });
        }).start();
    }
    static void salinRekursif(File s, File t) throws IOException {
        if (s.isDirectory()) {
            t.mkdirs();
            File[] anak = s.listFiles();
            if (anak != null) for (File a : anak) salinRekursif(a, new File(t, a.getName()));
        } else Files.copy(s.toPath(), t.toPath());
    }
    static void hapusRekursif(File f) {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) hapusRekursif(a);
        }
        f.delete();
    }
    void dialogTeks(String judul, java.util.function.Consumer<String> ok) {
        EditText e = new EditText(this);
        e.setContentDescription(judul);
        new AlertDialog.Builder(this).setTitle(judul).setView(e)
                .setPositiveButton("Simpan", (d, w) -> ok.accept(e.getText().toString().trim()))
                .setNegativeButton("Batal", null).show();
    }
    void konfirmasi(String pesan, Runnable ya) {
        new AlertDialog.Builder(this).setMessage(pesan)
                .setPositiveButton("Ya", (d, w) -> ya.run())
                .setNegativeButton("Batal", null).show();
    }
    static String ukuran(long b) {
        return MesinPenyimpanan.formatUkuran(b);
    }
}
