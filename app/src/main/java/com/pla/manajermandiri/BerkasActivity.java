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
    File akar;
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
        akar = folder;
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        tampil();
    }
    protected void onDestroy() { generasi++; latar.shutdownNow(); super.onDestroy(); }
    public void onBackPressed() {
        if (kategori == null && folder != null && akar != null
                && !folder.equals(akar) && folder.getParentFile() != null
                && folder.getAbsolutePath().startsWith(akar.getAbsolutePath())) {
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
            kunciMap.put(f, urut >= 4 ? f.length() : urut >= 2 ? f.lastModified() : 0L);
        }
        hasil.sort((a, b2) -> {
            boolean da = dirMap.get(a), db = dirMap.get(b2);
            if (da != db) return da ? -1 : 1;
            if (urut >= 2) {
                int cmp = (urut == 2 || urut == 4)
                        ? Long.compare(kunciMap.get(b2), kunciMap.get(a))
                        : Long.compare(kunciMap.get(a), kunciMap.get(b2));
                if (cmp != 0) return cmp;
            }
            int nama = a.getName().compareToIgnoreCase(b2.getName());
            return urut == 1 ? -nama : nama;
        });
        return hasil;
    }

    void tampil() {
        final int gen = ++generasi;
        halamanTampil = 1;
        isi.removeAllViews();
        kepala();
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
                    kepala();
                    Ui.teks(this, isi, e.getMessage());
                    Ui.tombol(this, isi, "Segarkan", v -> tampil());
                });
            }
        });
    }

    String namaAkar() {
        if (akar == null) return "Memori Telepon";
        if (akar.equals(Environment.getExternalStorageDirectory())) return "Memori Telepon";
        File sd = Penyimpanan.akarSd(this);
        if (sd != null && akar.equals(sd)) return "Kartu SD";
        return akar.getName();
    }
    String namaKategori() {
        if (kategori == null) return namaAkar();
        switch (kategori) {
            case "gambar": return "Gambar";
            case "audio": return "Audio";
            case "video": return "Video";
            case "dokumen": return "Dokumen";
            case "unduhan": return "Download";
            default: return kategori;
        }
    }
    /** Kepala persis lama: breadcrumb Beranda > akar > folder.
     *  Memori Telepon dibuka = khusus memori telepon, Kartu SD =
     *  khusus kartu SD, kategori = khusus kategori itu. Tidak ada
     *  tombol penyimpanan/kategori lain tercampur di dalamnya. */
    void kepala() {
        if (kategori != null) { Ui.judul(this, isi, namaKategori()); return; }
        Ui.tombol(this, isi, "Ke Beranda", v -> finish());
        // rantai dari akar ke folder sekarang
        List<File> rantai = new ArrayList<>();
        File f = folder;
        while (f != null && akar != null
                && f.getAbsolutePath().startsWith(akar.getAbsolutePath())) {
            rantai.add(0, f);
            if (f.equals(akar)) break;
            f = f.getParentFile();
        }
        if (rantai.isEmpty()) rantai.add(folder);
        for (int i = 0; i < rantai.size(); i++) {
            File tingkat = rantai.get(i);
            String label = i == 0 ? namaAkar() : tingkat.getName();
            if (i == rantai.size() - 1) {
                android.widget.TextView t = Ui.judul(this, isi, label);
                t.setContentDescription(label + ", folder saat ini");
            } else {
                Ui.tombol(this, isi, "Ke " + label, v -> { folder = tingkat; tampil(); });
            }
        }
    }
    void gambar() {
        isi.removeAllViews();
        kepala();
        EditText kolomCari = new EditText(this);
        kolomCari.setHint("Kolom pencarian");
        kolomCari.setContentDescription("Kolom pencarian");
        kolomCari.setText(cari);
        isi.addView(kolomCari);
        Ui.tombol(this, isi, "Cari", v -> { cari = kolomCari.getText().toString(); tampil(); });
        Ui.tombol(this, isi, "Segarkan", v -> { tampil(); Ui.toast(this, "Disegarkan"); });
        Ui.tombol(this, isi, "Sortir Berdasarkan", v -> {
            String[] opsi = {"Nama (A-Z)", "Nama (Z-A)", "Tanggal (Terbaru)",
                    "Tanggal (Terlama)", "Ukuran (Terbesar)", "Ukuran (Terkecil)"};
            new AlertDialog.Builder(this).setTitle("Sortir Berdasarkan")
                    .setSingleChoiceItems(opsi, urut, (d, w) -> { urut = w; d.dismiss(); tampil(); })
                    .setNegativeButton("Batal", null).show();
        });
        if (kategori == null)
            Ui.tombol(this, isi, "Buat Baru", v -> dialogTeks("Buat Baru", nama -> {
                if (new File(folder, nama).mkdirs()) { Ui.nadaSelesai(this); tampil(); }
                else Ui.toast(this, "Gagal membuat folder");
            }));
        if (!papanSalin.isEmpty() && kategori == null) {
            Ui.tombol(this, isi, "Tempel (" + papanSalin.size() + " berkas)", v -> tempel());
            Ui.tombol(this, isi, "Batalkan", v -> { papanSalin.clear(); gambar(); });
        }
        Ui.teks(this, isi, daftarPenuh.size() + " berkas");
        Ui.tombol(this, isi, "Tandai Semua (" + ditandai.size() + ")", v -> {
            if (ditandai.size() == daftarPenuh.size()) ditandai.clear();
            else for (File f : daftarPenuh) ditandai.add(f.getAbsolutePath());
            gambar();
        });
        if (!ditandai.isEmpty()) {
            Ui.tombol(this, isi, "Salin", v -> {
                papanSalin.clear(); papanSalin.addAll(ditandai); papanPindah = false;
                Ui.toast(this, ditandai.size() + " berkas disalin, buka folder tujuan lalu Tempel");
            });
            Ui.tombol(this, isi, "Pindahkan", v -> {
                papanSalin.clear(); papanSalin.addAll(ditandai); papanPindah = true;
                Ui.toast(this, "Buka folder tujuan lalu Tempel");
            });
            Ui.tombol(this, isi, "Hapus", v ->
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
        } else if (n.matches(".*\\.(jpg|jpeg|png|webp|gif|bmp)$")) {
            Intent i = new Intent(this, EditorFotoActivity.class);
            i.putExtra("path", f.getAbsolutePath()); startActivity(i);
        } else if (n.matches(".*\\.(mp4|mkv|webm|3gp|mov)$")) {
            Intent i = new Intent(this, EditorVideoActivity.class);
            i.putExtra("path", f.getAbsolutePath()); startActivity(i);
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
        String[] menu = {"Tandai", "Salin", "Pindahkan", "Ganti Nama", "Hapus", "Lainnya"};
        new AlertDialog.Builder(this).setTitle(f.getName())
                .setItems(menu, (d, w) -> {
                    if (w == 0) {
                        if (!ditandai.remove(f.getAbsolutePath())) ditandai.add(f.getAbsolutePath());
                        gambar();
                    } else if (w == 1) {
                        papanSalin.clear(); papanSalin.add(f.getAbsolutePath());
                        papanPindah = false; Ui.toast(this, "Disalin: " + f.getName()); gambar();
                    } else if (w == 2) {
                        papanSalin.clear(); papanSalin.add(f.getAbsolutePath());
                        papanPindah = true; Ui.toast(this, "Siap pindah: " + f.getName()); gambar();
                    } else if (w == 3) dialogTeks("Ganti Nama", nama -> {
                        if (f.renameTo(new File(f.getParentFile(), nama))) {
                            Ui.nadaSelesai(this); tampil();
                        } else Ui.toast(this, "Gagal ubah nama");
                    });
                    else if (w == 4) konfirmasi("Hapus " + f.getName() + "?", () -> {
                        hapusRekursif(f); Ui.nadaSelesai(this); tampil();
                    });
                    else if (w == 5) menuLainnya(f);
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
    void menuLainnya(File f) {
        String[] menu = {"Bagikan", "Sembunyikan", "Kompresikan (ZIP)", "Buka dengan"};
        new AlertDialog.Builder(this).setTitle(f.getName())
                .setItems(menu, (d, w) -> {
                    if (w == 0) {
                        Intent kirim = new Intent(Intent.ACTION_SEND);
                        kirim.setType("*/*");
                        kirim.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(f));
                        kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(kirim, "Bagikan"));
                        Ui.nadaSelesai(this);
                    } else if (w == 1) {
                        Set<String> s = new HashSet<>(Ui.prefs(this)
                                .getStringSet("tersembunyi", new HashSet<>()));
                        s.add(f.getAbsolutePath());
                        Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
                        tampil();
                    } else if (w == 2) {
                        new Thread(() -> {
                            try {
                                File zip = new File(f.getParentFile(), f.getName() + ".zip");
                                try (java.util.zip.ZipOutputStream z =
                                        new java.util.zip.ZipOutputStream(new FileOutputStream(zip))) {
                                    zipTambah(z, f, f.getName());
                                }
                                runOnUiThread(() -> { Ui.nadaSelesai(this); tampil(); });
                            } catch (Exception e) {
                                runOnUiThread(() -> Ui.toast(this, "Gagal ZIP: " + e.getMessage()));
                            }
                        }).start();
                    } else {
                        Intent buka = new Intent(Intent.ACTION_VIEW);
                        buka.setDataAndType(Uri.fromFile(f), "*/*");
                        buka.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try { startActivity(Intent.createChooser(buka, "Buka dengan")); }
                        catch (Exception e) { Ui.toast(this, "Tidak ada aplikasi untuk membuka file ini"); }
                    }
                }).show();
    }
    static void zipTambah(java.util.zip.ZipOutputStream z, File f, String nama) throws IOException {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) zipTambah(z, a, nama + "/" + a.getName());
        } else {
            z.putNextEntry(new java.util.zip.ZipEntry(nama));
            Files.copy(f.toPath(), z);
            z.closeEntry();
        }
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
