package com.pla.manajermandiri;

import android.app.*;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinDaftar;
import com.pla.manajermandiri.mesin.MesinPenyimpanan;
import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Manajer berkas persis pla-Manager lama.
 *
 * Kategori Gambar/Audio/Video/Dokumen: judul persis nama kategori,
 * daftar awal berkelompok per folder asal "<folder> (N)"; ketuk
 * folder asal hanya menampilkan berkas kategori di folder itu,
 * jejak Beranda > folder; Kembali dari isi folder ke daftar folder
 * lalu keluar. Ketuk lagu = mini player di bawah daftar, bukan
 * pemutar penuh. Hapus bertanya "Pindah ke Sampah?" (tercentang
 * bawaan): berkas pindah ke .pla-sampah di akar internal dan jalur
 * asalnya dicatat di prefs kunci "sampah_jalur" (StringSet berisi
 * "namaBerkasSampah\tjalurAsal") supaya SampahActivity bisa
 * memulihkan ke tempat semula; tidak dicentang = hapus permanen.
 * Pencarian tersembunyi sampai tombol Cari diketuk, menyaring
 * langsung saat mengetik. Daftar dimuat di LATAR dan digambar
 * BERTAHAP per halaman supaya Beranda Audio tidak terhenti.
 */
public class BerkasActivity extends Activity {
    LinearLayout isi, wadahKepala, wadahAtas, wadahDaftar, wadahBawah;
    File folder;
    File akar;
    String kategori;
    /** Folder asal yang sedang dibuka di dalam kategori; null = daftar folder. */
    String folderKategori;
    final Set<String> ditandai = new HashSet<>();
    static final List<String> papanSalin = new ArrayList<>();
    static boolean papanPindah = false;
    String cari = "";
    boolean cariTerbuka = false;
    int urut = 0; // 0 nama A-Z 1 nama Z-A 2 tanggal baru 3 tanggal lama 4 ukuran besar 5 ukuran kecil
    /** Semua berkas termuat (kategori utuh / isi folder), belum disaring cari. */
    List<File> daftarSemua = new ArrayList<>();
    /** Berkas yang sedang tampil (sesudah saring folder asal + cari). */
    List<File> daftarPenuh = new ArrayList<>();
    final Map<String, Integer> jumlahAnak = new HashMap<>();
    int halamanTampil = 1;
    boolean miniTampil = false;
    String miniJudul = "";
    final ExecutorService latar = Executors.newSingleThreadExecutor();
    volatile int generasi = 0;

    static final Set<String> EKSTENSI_AUDIO = new HashSet<>(Arrays.asList(
            "mp3", "wav", "flac", "ogg", "m4a", "aac", "opus", "amr", "mid", "midi", "wma"));
    static final Set<String> EKSTENSI_GAMBAR = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif"));
    static final Set<String> EKSTENSI_VIDEO = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v", "ts", "flv"));
    static final Set<String> EKSTENSI_TEKS = new HashSet<>(Arrays.asList(
            "txt", "md", "log", "json", "xml", "html", "htm", "css", "js", "ts",
            "java", "kt", "kts", "py", "c", "cpp", "h", "hpp", "cs", "php",
            "rb", "go", "rs", "sh", "bat", "ini", "cfg", "conf", "properties",
            "gradle", "csv", "srt", "vtt", "yaml", "yml", "toml", "sql",
            "dart", "swift", "lua", "pl", "r", "asm", "smali", "gitignore"));

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        kategori = getIntent().getStringExtra("kategori");
        String pathAwal = getIntent().getStringExtra("path");
        if (pathAwal == null) pathAwal = getIntent().getStringExtra("initial_path");
        folder = pathAwal != null ? new File(pathAwal)
                : Environment.getExternalStorageDirectory();
        akar = folder;
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        tampil();
    }
    protected void onDestroy() { generasi++; latar.shutdownNow(); super.onDestroy(); }
    public void onBackPressed() {
        if (cariTerbuka) {
            cariTerbuka = false; cari = ""; halamanTampil = 1;
            gambarAtas(); gambarDaftar(); gambarBawah();
        } else if (kategoriBerkelompok() && folderKategori != null) {
            folderKategori = null; halamanTampil = 1;
            gambar();
        } else if (kategori == null && folder != null && akar != null
                && !folder.equals(akar) && folder.getParentFile() != null
                && folder.getAbsolutePath().startsWith(akar.getAbsolutePath())) {
            folder = folder.getParentFile(); tampil();
        } else super.onBackPressed();
    }

    boolean kategoriBerkelompok() {
        return "gambar".equals(kategori) || "audio".equals(kategori)
                || "video".equals(kategori) || "dokumen".equals(kategori);
    }
    /** Daftar folder asal sedang tampil (belum masuk folder, tidak mencari). */
    boolean modeKelompok() {
        return kategoriBerkelompok() && folderKategori == null && cari.isEmpty();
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
        hasil.removeIf(f -> (sembunyiTitik && f.getName().startsWith("."))
                || tersembunyi.contains(f.getAbsolutePath()));
        // Jumlah item folder dihitung di latar, bukan saat menggambar.
        jumlahAnak.clear();
        for (File f : hasil) if (f.isDirectory()) {
            String[] anak = f.list();
            jumlahAnak.put(f.getAbsolutePath(), anak == null ? 0 : anak.length);
        }
        sortir(hasil);
        return hasil;
    }

    void sortir(List<File> daftar) {
        // Kunci urut dihitung SEKALI per berkas, bukan tiap perbandingan.
        Map<File, Boolean> dirMap = new HashMap<>();
        Map<File, Long> kunciMap = new HashMap<>();
        for (File f : daftar) {
            dirMap.put(f, f.isDirectory());
            kunciMap.put(f, urut >= 4 ? f.length() : urut >= 2 ? f.lastModified() : 0L);
        }
        daftar.sort((a, b2) -> {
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
    }

    /** Kelompok folder asal: jalur folder -> berkas kategori di dalamnya. */
    Map<String, List<File>> kelompokFolder() {
        Map<String, List<File>> kelompok = new HashMap<>();
        for (File f : daftarSemua) {
            File induk = f.getParentFile();
            String kunci = induk != null ? induk.getAbsolutePath() : "";
            kelompok.computeIfAbsent(kunci, k -> new ArrayList<>()).add(f);
        }
        return kelompok;
    }
    List<String> urutanKelompok(Map<String, List<File>> kelompok) {
        List<String> kunci = new ArrayList<>(kelompok.keySet());
        kunci.sort((a, b2) -> {
            int cmp = namaFolder(a).compareToIgnoreCase(namaFolder(b2));
            if (cmp == 0) cmp = a.compareToIgnoreCase(b2);
            return urut == 1 ? -cmp : cmp;
        });
        return kunci;
    }
    static String namaFolder(String jalur) {
        if (jalur == null || jalur.isEmpty()) return "Memori Internal";
        String nama = new File(jalur).getName();
        return nama.isEmpty() ? jalur : nama;
    }

    /** Saring daftarSemua menjadi yang tampil: folder asal + pencarian. */
    void saringTampil() {
        daftarPenuh = new ArrayList<>();
        if (modeKelompok()) return;
        String cariKecil = cari.toLowerCase(Locale.US);
        for (File f : daftarSemua) {
            if (kategoriBerkelompok() && folderKategori != null) {
                File induk = f.getParentFile();
                if (induk == null || !induk.getAbsolutePath().equals(folderKategori))
                    continue;
            }
            if (!cariKecil.isEmpty()
                    && !f.getName().toLowerCase(Locale.US).contains(cariKecil))
                continue;
            daftarPenuh.add(f);
        }
    }

    void buatWadah() {
        isi.removeAllViews();
        wadahKepala = new LinearLayout(this);
        wadahKepala.setOrientation(LinearLayout.VERTICAL);
        wadahAtas = new LinearLayout(this);
        wadahAtas.setOrientation(LinearLayout.VERTICAL);
        wadahDaftar = new LinearLayout(this);
        wadahDaftar.setOrientation(LinearLayout.VERTICAL);
        wadahBawah = new LinearLayout(this);
        wadahBawah.setOrientation(LinearLayout.VERTICAL);
        isi.addView(wadahKepala);
        isi.addView(wadahAtas);
        isi.addView(wadahDaftar);
        isi.addView(wadahBawah);
    }

    void tampil() {
        final int gen = ++generasi;
        halamanTampil = 1;
        buatWadah();
        kepala();
        Ui.teks(this, wadahDaftar, "Memuat, tunggu sebentar");
        latar.execute(() -> {
            try {
                List<File> hasil = daftar();
                if (gen != generasi || isFinishing()) return;
                runOnUiThread(() -> {
                    if (gen != generasi || isFinishing()) return;
                    daftarSemua = hasil;
                    gambar();
                });
            } catch (Exception e) {
                if (gen != generasi || isFinishing()) return;
                runOnUiThread(() -> {
                    if (gen != generasi || isFinishing()) return;
                    buatWadah();
                    kepala();
                    Ui.teks(this, wadahDaftar, e.getMessage());
                    Ui.tombol(this, wadahDaftar, "Segarkan", v -> tampil());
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
    /** Kepala: kategori = judul persis nama kategori; di dalam folder
     *  asal jejaknya Beranda > folder; jelajah folder = Beranda >
     *  akar > ... > folder saat ini. */
    void kepala() {
        wadahKepala.removeAllViews();
        if (kategori != null) {
            if (kategoriBerkelompok() && folderKategori != null) {
                Ui.tombol(this, wadahKepala, "Ke Beranda", v -> finish());
                String nama = namaFolder(folderKategori);
                android.widget.TextView t = Ui.judul(this, wadahKepala, nama);
                t.setContentDescription(nama + ", folder saat ini");
            } else {
                Ui.judul(this, wadahKepala, namaKategori());
            }
            return;
        }
        Ui.tombol(this, wadahKepala, "Ke Beranda", v -> finish());
        try {
            java.io.File akarInfo = akar != null ? akar : folder;
            long total = akarInfo.getTotalSpace();
            if (total > 0) {
                long persen = Math.round(100.0 * (total - akarInfo.getUsableSpace()) / total);
                android.widget.TextView info = Ui.teks(this, wadahKepala,
                        persen + "% DIGUNAKAN");
                info.setContentDescription(persen + " persen penyimpanan digunakan");
            }
        } catch (Exception ignored) {}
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
                android.widget.TextView t = Ui.judul(this, wadahKepala, label);
                t.setContentDescription(label + ", folder saat ini");
            } else {
                Ui.tombol(this, wadahKepala, "Ke " + label, v -> { folder = tingkat; tampil(); });
            }
        }
    }

    void gambar() {
        buatWadah();
        kepala();
        gambarAtas();
        gambarDaftar();
        gambarBawah();
    }

    /** Baris atas persis lama: Cari, Urutkan, Segarkan, Buat Folder.
     *  Kolom pencarian hanya muncul sesudah Cari diketuk. */
    void gambarAtas() {
        wadahAtas.removeAllViews();
        if (cariTerbuka) {
            EditText kolomCari = new EditText(this);
            kolomCari.setHint("Cari berkas...");
            kolomCari.setContentDescription("Kolom pencarian");
            kolomCari.setText(cari);
            kolomCari.setSelection(kolomCari.getText().length());
            kolomCari.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
                public void onTextChanged(CharSequence s, int st, int b, int c) {}
                public void afterTextChanged(Editable s) {
                    // Saring langsung saat mengetik, tanpa menggambar
                    // ulang kolomnya supaya fokus/jari tidak hilang.
                    cari = s.toString().trim();
                    halamanTampil = 1;
                    gambarDaftar();
                    gambarBawah();
                }
            });
            wadahAtas.addView(kolomCari);
            Ui.tombol(this, wadahAtas, "Tutup Pencarian", v -> {
                cariTerbuka = false; cari = ""; halamanTampil = 1;
                gambarAtas(); gambarDaftar(); gambarBawah();
            });
        } else {
            Ui.tombol(this, wadahAtas, "Cari", v -> {
                cariTerbuka = true;
                gambarAtas();
            });
        }
        Ui.tombol(this, wadahAtas, "Urutkan", v -> {
            String[] opsi = {"Nama (A-Z)", "Nama (Z-A)", "Tanggal (Terbaru)",
                    "Tanggal (Terlama)", "Ukuran (Terbesar)", "Ukuran (Terkecil)"};
            new AlertDialog.Builder(this).setTitle("Sortir Berdasarkan")
                    .setSingleChoiceItems(opsi, urut, (d, w) -> {
                        urut = w; d.dismiss();
                        latar.execute(() -> {
                            sortir(daftarSemua);
                            runOnUiThread(() -> { gambarDaftar(); gambarBawah(); });
                        });
                    })
                    .setNegativeButton("Batal", null).show();
        });
        Ui.tombol(this, wadahAtas, "Segarkan", v -> { tampil(); Ui.toast(this, "Disegarkan"); });
        if (kategori == null)
            Ui.tombol(this, wadahAtas, "Buat Folder", v -> dialogBuatBaru());
    }

    void dialogBuatBaru() {
        EditText e = new EditText(this);
        e.setHint("Nama folder / file.kt");
        e.setContentDescription("Nama folder / file.kt");
        new AlertDialog.Builder(this).setTitle("Buat Baru").setView(e)
                .setPositiveButton("Buat", (d, w) -> {
                    String nama = e.getText().toString().trim();
                    if (nama.isEmpty()) { Ui.toast(this, "Nama masih kosong"); return; }
                    File tujuan = new File(folder, nama);
                    if (tujuan.exists()) { Ui.toast(this, "Sudah ada: " + nama); return; }
                    try {
                        // Ada ekstensi = buat berkas, tanpa ekstensi = folder.
                        if (!ekstensi(tujuan).isEmpty()) {
                            File induk = tujuan.getParentFile();
                            if (induk != null) induk.mkdirs();
                            if (!tujuan.createNewFile()) throw new IOException("gagal");
                            Ui.toast(this, "Dibuat: " + nama);
                        } else {
                            if (!tujuan.mkdirs()) throw new IOException("gagal");
                            Ui.toast(this, "Dibuat: " + nama);
                        }
                        Ui.nadaSelesai(this);
                        tampil();
                    } catch (Exception ex) {
                        Ui.toast(this, "Gagal membuat: " + nama);
                    }
                })
                .setNegativeButton("Batal", null).show();
    }

    void gambarDaftar() {
        saringTampil();
        wadahDaftar.removeAllViews();
        if (modeKelompok()) {
            Map<String, List<File>> kelompok = kelompokFolder();
            List<String> urutan = urutanKelompok(kelompok);
            Ui.teks(this, wadahDaftar,
                    urutan.size() + " folder, " + daftarSemua.size() + " berkas");
            int tampilSampai = MesinDaftar.sudahTampil(urutan.size(), halamanTampil);
            for (int i = 0; i < tampilSampai; i++) {
                String jalur = urutan.get(i);
                int n = kelompok.get(jalur).size();
                String label = namaFolder(jalur) + " (" + n + ")";
                Ui.tombol(this, wadahDaftar, label, v -> {
                    folderKategori = jalur;
                    halamanTampil = 1;
                    gambar();
                });
            }
            if (MesinDaftar.masihAda(urutan.size(), halamanTampil)) {
                int sisa = urutan.size() - tampilSampai;
                Ui.tombol(this, wadahDaftar, "Muat berikutnya, masih " + sisa + " folder", v -> {
                    halamanTampil++;
                    gambarDaftar();
                });
            }
            return;
        }
        Ui.teks(this, wadahDaftar, daftarPenuh.size() + " berkas");
        if (!papanSalin.isEmpty() && kategori == null) {
            String labelTempel = "Tempel (" + papanSalin.size() + " berkas)";
            Button btnTempel = Ui.tombol(this, wadahDaftar, labelTempel,
                    v -> tempelKe(folder, papanPindah, new ArrayList<>(papanSalin)));
            btnTempel.setContentDescription(labelTempel + " di folder ini");
            Button btnBatal = Ui.tombol(this, wadahDaftar, "Batalkan", v -> {
                papanSalin.clear();
                Ui.toast(this, "Salinan dibatalkan");
                gambarDaftar();
            });
            btnBatal.setContentDescription("Batalkan salinan yang menunggu");
        }
        String labelTandai = ditandai.isEmpty()
                ? "Tandai Semua" : "Tandai Semua (" + ditandai.size() + ")";
        Ui.tombol(this, wadahDaftar, labelTandai, v -> {
            boolean semuaDitandai = !daftarPenuh.isEmpty();
            for (File f : daftarPenuh)
                if (!ditandai.contains(f.getAbsolutePath())) { semuaDitandai = false; break; }
            if (semuaDitandai) {
                for (File f : daftarPenuh) ditandai.remove(f.getAbsolutePath());
            } else {
                for (File f : daftarPenuh) ditandai.add(f.getAbsolutePath());
            }
            gambarDaftar();
            gambarBawah();
        });
        // Hanya halaman yang tampil yang digambar tombolnya.
        int tampilSampai = MesinDaftar.sudahTampil(daftarPenuh.size(), halamanTampil);
        for (int i = 0; i < tampilSampai; i++) {
            File f = daftarPenuh.get(i);
            Button btn = Ui.tombol(this, wadahDaftar, labelButir(f), v -> ketuk(f));
            btn.setOnLongClickListener(v -> {
                if (!ditandai.remove(f.getAbsolutePath())) {
                    ditandai.add(f.getAbsolutePath());
                    Ui.toast(this, "Ditandai: " + f.getName());
                } else Ui.toast(this, "Tanda dibatalkan: " + f.getName());
                gambarDaftar();
                gambarBawah();
                return true;
            });
            Button opsi = Ui.tombol(this, wadahDaftar, "Opsi lainnya", v -> menuBerkas(f));
            opsi.setContentDescription("Opsi lainnya untuk " + f.getName());
        }
        if (MesinDaftar.masihAda(daftarPenuh.size(), halamanTampil)) {
            int sisa = daftarPenuh.size() - tampilSampai;
            Ui.tombol(this, wadahDaftar, "Muat berikutnya, masih " + sisa + " berkas", v -> {
                halamanTampil++;
                gambarDaftar();
            });
        }
    }

    /** Label lengkap persis lama. */
    String labelButir(File f) {
        String label;
        if (f.isDirectory()) {
            Integer n = jumlahAnak.get(f.getAbsolutePath());
            label = "Folder " + f.getName() + ", " + (n == null ? 0 : n) + " item";
        } else {
            String ext = ekstensi(f);
            String tanggal = new SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.US)
                    .format(new Date(f.lastModified()));
            label = "File " + f.getName() + ", " + ukuran(f.length())
                    + ", format " + (ext.isEmpty() ? "tanpa ekstensi"
                            : ext.toUpperCase(Locale.US))
                    + ", " + tanggal;
        }
        if (ditandai.contains(f.getAbsolutePath())) label += ", ditandai";
        return label;
    }

    /** Baris bawah: aksi mode tandai, lalu mini player paling bawah. */
    void gambarBawah() {
        wadahBawah.removeAllViews();
        if (!ditandai.isEmpty()) {
            Ui.tombol(this, wadahBawah, "Salin", v -> dialogTujuan(berkasDitandai(), false));
            Ui.tombol(this, wadahBawah, "Pindahkan", v -> dialogTujuan(berkasDitandai(), true));
            Ui.tombol(this, wadahBawah, "Ganti Nama", v -> dialogGantiNamaBanyak());
            Ui.tombol(this, wadahBawah, "Hapus", v -> dialogHapus(berkasDitandai()));
            Ui.tombol(this, wadahBawah, "Lainnya", v -> menuLainnyaBanyak());
        }
        if (miniTampil) {
            if (!PemutarService.judul.isEmpty()) miniJudul = PemutarService.judul;
            Button judul = Ui.tombol(this, wadahBawah, miniJudul,
                    v -> startActivity(new Intent(this, PemutarActivity.class)));
            judul.setContentDescription(miniJudul + ", ketuk untuk membuka pemutar");
            Ui.tombol(this, wadahBawah, "Putar atau Jeda", v ->
                    PemutarService.mulai(this, PemutarService.berbunyi ? "jeda" : "lanjut"));
            Ui.tombol(this, wadahBawah, "Tutup Pemutar", v -> {
                PemutarService.mulai(this, "tutup");
                miniTampil = false;
                gambarBawah();
            });
        }
    }

    List<File> berkasDitandai() {
        List<File> hasil = new ArrayList<>();
        for (String p : ditandai) {
            File f = new File(p);
            if (f.exists()) hasil.add(f);
        }
        hasil.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        return hasil;
    }

    static String ekstensi(File f) {
        String nama = f.getName();
        int titik = nama.lastIndexOf('.');
        if (titik <= 0 || titik == nama.length() - 1) return "";
        return nama.substring(titik + 1).toLowerCase(Locale.US);
    }
    String jenis(File f) {
        if (f.isDirectory()) return "folder";
        String ext = ekstensi(f);
        if (EKSTENSI_AUDIO.contains(ext)) return "audio";
        if (EKSTENSI_GAMBAR.contains(ext)) return "gambar";
        if (EKSTENSI_VIDEO.contains(ext)) return "video";
        if (ext.equals("zip")) return "zip";
        if (ext.equals("apk")) return "apk";
        if (ext.equals("pdf")) return "pdf";
        if (EKSTENSI_TEKS.contains(ext)) return "teks";
        return "lain";
    }

    void ketuk(File f) {
        switch (jenis(f)) {
            case "folder":
                folder = f; kategori = null; folderKategori = null;
                cari = ""; cariTerbuka = false;
                tampil();
                break;
            case "audio":
                putarDariDaftar(f);
                break;
            case "gambar":
                bukaEditor(EditorFotoActivity.class, f);
                break;
            case "video":
                bukaEditor(EditorVideoActivity.class, f);
                break;
            case "pdf": {
                Intent i = new Intent(this, PdfReaderActivity.class);
                i.putExtra("path", f.getAbsolutePath());
                startActivity(i);
                break;
            }
            case "teks":
                bukaEditor(TeksActivity.class, f);
                break;
            case "apk":
                instalApk(f);
                break;
            case "zip":
                menuBerkas(f);
                break;
            default:
                bukaDengan(f);
        }
    }
    void bukaEditor(Class<?> tujuan, File f) {
        Intent i = new Intent(this, tujuan);
        i.putExtra("path", f.getAbsolutePath());
        startActivity(i);
    }

    /** Ketuk lagu: antrean penuh dari daftar yang tampil, lagu yang
     *  diketuk diputar, mini player muncul di bawah daftar. */
    void putarDariDaftar(File f) {
        PemutarService.antrean.clear();
        int pos = 0;
        for (File d : daftarPenuh)
            if (jenis(d).equals("audio")) {
                if (d.equals(f)) pos = PemutarService.antrean.size();
                PemutarService.antrean.add(d.getAbsolutePath());
            }
        if (PemutarService.antrean.isEmpty())
            PemutarService.antrean.add(f.getAbsolutePath());
        PemutarService.posisi = pos;
        PemutarService.mulai(this, "putar");
        miniJudul = f.getName();
        miniTampil = true;
        gambarBawah();
    }

    /** Menu per jenis, urutan PERSIS FileMenuHelper lama: audio tanpa
     *  "Buka"; jenis lain Buka..Hapus lalu alat khusus jenisnya, lalu
     *  "Jadikan ZIP"; folder diakhiri "Buat Pintasan Layar Beranda";
     *  "Ubah ke PDF" hanya bila saklar PLA TXT ke PDF menyala. */
    void menuBerkas(File f) {
        List<String> menu = new ArrayList<>();
        String ext = ekstensi(f);
        if (f.isDirectory()) {
            menu.addAll(Arrays.asList("Buka", "Ganti Nama", "Salin", "Pindah",
                    "Sembunyikan", "Hapus", "Jadikan ZIP",
                    "Buat Pintasan Layar Beranda"));
        } else if (jenis(f).equals("audio")) {
            menu.addAll(Arrays.asList("Putar Musik", "Bagikan", "Edit Audio",
                    "Ganti Nama", "Salin", "Pindah", "Sembunyikan", "Hapus",
                    "Jadikan ZIP"));
        } else {
            menu.addAll(Arrays.asList("Buka", "Bagikan", "Ganti Nama", "Salin",
                    "Pindah", "Sembunyikan", "Hapus"));
            if (ext.equals("zip")) {
                menu.add("Ekstrak ZIP");
                menu.add("Lihat Isi ZIP");
            } else if (ext.equals("rar") || ext.equals("7z")
                    || ext.equals("tar") || ext.equals("gz")) {
                menu.add("Ekstrak Arsip");
            } else if (jenis(f).equals("gambar")) {
                menu.add("Edit Gambar");
            } else if (jenis(f).equals("video")) {
                menu.add("Edit Video");
            } else if (ext.equals("apk")) {
                menu.add("Instal APK");
            } else if (jenis(f).equals("teks")) {
                menu.add("Edit Kode/Teks");
            }
            if (Ui.prefs(this).getBoolean("tampil_txt_pdf", false)
                    && jenis(f).equals("teks"))
                menu.add("Ubah ke PDF");
            menu.add("Jadikan ZIP");
        }
        new AlertDialog.Builder(this).setTitle(f.getName())
                .setItems(menu.toArray(new String[0]),
                        (d, w) -> aksiMenu(f, menu.get(w)))
                .setNegativeButton("Tutup", null)
                .show();
    }

    void aksiMenu(File f, String aksi) {
        switch (aksi) {
            case "Buka":
                if (f.isDirectory()) ketuk(f);
                else if (jenis(f).equals("gambar")) bukaEditor(EditorFotoActivity.class, f);
                else if (jenis(f).equals("video")) bukaEditor(EditorVideoActivity.class, f);
                else if (jenis(f).equals("teks")) bukaEditor(TeksActivity.class, f);
                else if (jenis(f).equals("pdf")) ketuk(f);
                else bukaDengan(f);
                break;
            case "Putar Musik": putarDariDaftar(f); break;
            case "Bagikan": bagikan(Collections.singletonList(f)); break;
            case "Edit Audio": bukaEditor(EditorAudioActivity.class, f); break;
            case "Edit Gambar": bukaEditor(EditorFotoActivity.class, f); break;
            case "Edit Video": bukaEditor(EditorVideoActivity.class, f); break;
            case "Edit Kode/Teks": bukaEditor(TeksActivity.class, f); break;
            case "Ubah ke PDF": ubahKePdf(f); break;
            case "Instal APK": instalApk(f); break;
            case "Ekstrak ZIP": ekstrakZip(f); break;
            case "Ekstrak Arsip": ekstrakArsip(f); break;
            case "Buat Pintasan Layar Beranda": buatPintasan(f); break;
            case "Lihat Isi ZIP": lihatIsiZip(f); break;
            case "Ganti Nama": dialogGantiNama(f); break;
            case "Salin":
                // Persis lama: masuk papan salinan, ditempel di folder tujuan.
                papanSalin.clear();
                papanSalin.add(f.getAbsolutePath());
                papanPindah = false;
                Ui.toast(this, kategori == null ? "Disalin: " + f.getName()
                        : "Disalin: " + f.getName()
                                + ". Buka folder tujuan di Penjelajah Berkas, lalu ketuk Tempel.");
                gambarDaftar();
                break;
            case "Pindah":
                papanSalin.clear();
                papanSalin.add(f.getAbsolutePath());
                papanPindah = true;
                Ui.toast(this, kategori == null ? "Siap pindah: " + f.getName()
                        : "Siap pindah: " + f.getName()
                                + ". Buka folder tujuan di Penjelajah Berkas, lalu ketuk Tempel.");
                gambarDaftar();
                break;
            case "Sembunyikan": sembunyikan(Collections.singletonList(f)); break;
            case "Hapus": dialogHapus(Collections.singletonList(f)); break;
            case "Jadikan ZIP":
                jadikanZip(Collections.singletonList(f), f.getParentFile());
                break;
        }
    }

    void bagikan(List<File> berkas) {
        try {
            if (berkas.size() == 1) {
                Intent kirim = new Intent(Intent.ACTION_SEND);
                kirim.setType("*/*");
                kirim.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(berkas.get(0)));
                kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(kirim, "Bagikan via"));
            } else {
                ArrayList<Uri> uris = new ArrayList<>();
                for (File f : berkas) if (f.isFile()) uris.add(Uri.fromFile(f));
                Intent kirim = new Intent(Intent.ACTION_SEND_MULTIPLE);
                kirim.setType("*/*");
                kirim.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
                kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(kirim, "Bagikan via"));
            }
            Ui.nadaSelesai(this);
        } catch (Exception e) {
            Ui.toast(this, "Gagal membagikan: " + e.getMessage());
        }
    }
    void bukaDengan(File f) {
        Intent buka = new Intent(Intent.ACTION_VIEW);
        buka.setDataAndType(Uri.fromFile(f), "*/*");
        buka.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(buka, "Buka dengan")); }
        catch (Exception e) { Ui.toast(this, "Tidak ada aplikasi untuk membuka file ini"); }
    }
    void instalApk(File f) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(Uri.fromFile(f), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); }
        catch (Exception e) { Ui.toast(this, "Gagal memasang APK: " + e.getMessage()); }
    }
    void ubahKePdf(File f) {
        latar.execute(() -> {
            try {
                byte[] isiBerkas = Files.readAllBytes(f.toPath());
                if (isiBerkas.length > 512 * 1024)
                    isiBerkas = Arrays.copyOf(isiBerkas, 512 * 1024);
                String teks = new String(isiBerkas, "UTF-8");
                String nama = f.getName();
                int titik = nama.lastIndexOf('.');
                String judul = titik > 0 ? nama.substring(0, titik) : nama;
                runOnUiThread(() -> {
                    Intent i = new Intent(this, PdfActivity.class);
                    i.putExtra("judul", judul);
                    i.putExtra("teks", teks);
                    startActivity(i);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal membaca berkas: " + e.getMessage()));
            }
        });
    }
    void ekstrakZip(File f) {
        latar.execute(() -> {
            try {
                String nama = f.getName();
                int titik = nama.lastIndexOf('.');
                String dasar = titik > 0 ? nama.substring(0, titik) : nama;
                File tujuan = namaUnik(f.getParentFile(), dasar);
                tujuan.mkdirs();
                int n = MesinBerkas.ekstrakZip(f, tujuan);
                runOnUiThread(() -> {
                    Ui.toast(this, n + " berkas diekstrak ke " + tujuan.getName());
                    Ui.nadaSelesai(this);
                    tampil();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekstrak gagal: " + e.getMessage()));
            }
        });
    }
    void lihatIsiZip(File f) {
        latar.execute(() -> {
            List<String> isiZip = new ArrayList<>();
            String galat = null;
            try (ZipFile z = new ZipFile(f)) {
                Enumeration<? extends ZipEntry> entri = z.entries();
                while (entri.hasMoreElements()) isiZip.add(entri.nextElement().getName());
            } catch (Exception e) {
                galat = e.getMessage();
            }
            String pesanGalat = galat;
            runOnUiThread(() -> {
                if (pesanGalat != null) {
                    Ui.toast(this, "Gagal membaca ZIP: " + pesanGalat);
                    return;
                }
                if (isiZip.isEmpty()) isiZip.add("ZIP kosong");
                new AlertDialog.Builder(this).setTitle(f.getName())
                        .setItems(isiZip.toArray(new String[0]), null)
                        .setNegativeButton("Tutup", null)
                        .show();
            });
        });
    }
    void sembunyikan(List<File> berkas) {
        Set<String> s = new HashSet<>(Ui.prefs(this)
                .getStringSet("tersembunyi", new HashSet<>()));
        for (File f : berkas) {
            s.add(f.getAbsolutePath());
            ditandai.remove(f.getAbsolutePath());
            daftarSemua.remove(f);
        }
        Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
        Ui.toast(this, berkas.size() + " item disembunyikan");
        Ui.nadaSelesai(this);
        gambarDaftar();
        gambarBawah();
    }

    void dialogGantiNama(File f) {
        EditText e = new EditText(this);
        e.setText(f.getName());
        e.setSelection(e.getText().length());
        e.setContentDescription("Nama baru untuk " + f.getName());
        new AlertDialog.Builder(this).setTitle("Ganti Nama").setView(e)
                .setPositiveButton("OK", (d, w) -> {
                    String nama = e.getText().toString().trim();
                    if (nama.isEmpty() || nama.equals(f.getName())) return;
                    File tujuan = new File(f.getParentFile(), nama);
                    if (tujuan.exists()) { Ui.toast(this, "Sudah ada: " + nama); return; }
                    if (f.renameTo(tujuan)) {
                        ditandai.remove(f.getAbsolutePath());
                        Ui.nadaSelesai(this);
                        tampil();
                    } else Ui.toast(this, "Gagal rename");
                })
                .setNegativeButton("Batal", null).show();
    }
    void dialogGantiNamaBanyak() {
        List<File> berkas = berkasDitandai();
        if (berkas.isEmpty()) return;
        if (berkas.size() == 1) { dialogGantiNama(berkas.get(0)); return; }
        EditText e = new EditText(this);
        e.setHint("Nama dasar");
        e.setContentDescription("Nama dasar untuk " + berkas.size() + " item");
        new AlertDialog.Builder(this).setTitle("Ganti Nama").setView(e)
                .setPositiveButton("Simpan", (d, w) -> {
                    String dasar = e.getText().toString().trim();
                    if (dasar.isEmpty()) { Ui.toast(this, "Nama masih kosong"); return; }
                    latar.execute(() -> {
                        int ok = 0;
                        for (int i = 0; i < berkas.size(); i++) {
                            File f = berkas.get(i);
                            String ext = ekstensi(f);
                            String nama = dasar + " (" + (i + 1) + ")"
                                    + (ext.isEmpty() ? "" : "." + ext);
                            File tujuan = namaUnik(f.getParentFile(), nama);
                            if (f.renameTo(tujuan)) ok++;
                        }
                        int hasil = ok;
                        runOnUiThread(() -> {
                            ditandai.clear();
                            Ui.toast(this, hasil + " item diganti namanya");
                            if (hasil > 0) Ui.nadaSelesai(this);
                            tampil();
                        });
                    });
                })
                .setNegativeButton("Batal", null).show();
    }

    /** Lainnya untuk banyak item yang ditandai. */
    void menuLainnyaBanyak() {
        List<File> berkas = berkasDitandai();
        if (berkas.isEmpty()) return;
        List<String> menu = new ArrayList<>(Arrays.asList("Bagikan Semua",
                "Jadikan ZIP Bersama", "Sembunyikan Semua"));
        List<File> berkasTeks = new ArrayList<>();
        for (File f : berkas) if (f.isFile() && jenis(f).equals("teks")) berkasTeks.add(f);
        if (Ui.prefs(this).getBoolean("tampil_txt_pdf", false) && !berkasTeks.isEmpty())
            menu.add("Ubah ke PDF");
        menu.add("Batalkan Tanda");
        new AlertDialog.Builder(this)
                .setTitle("Opsi Lainnya (" + berkas.size() + " item)")
                .setItems(menu.toArray(new String[0]), (d, w) -> {
                    switch (menu.get(w)) {
                        case "Bagikan Semua": bagikan(berkas); break;
                        case "Jadikan ZIP Bersama":
                            jadikanZip(berkas, folderSaatIni(berkas)); break;
                        case "Sembunyikan Semua": sembunyikan(berkas); break;
                        case "Ubah ke PDF": {
                            ArrayList<String> jalur = new ArrayList<>();
                            for (File f : berkasTeks) jalur.add(f.getAbsolutePath());
                            Intent i = new Intent(this, PdfActivity.class);
                            i.putStringArrayListExtra("paths", jalur);
                            startActivity(i);
                            break;
                        }
                        default:
                            ditandai.clear();
                            gambarDaftar();
                            gambarBawah();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    File folderSaatIni(List<File> berkas) {
        if (kategori == null) return folder;
        if (folderKategori != null) return new File(folderKategori);
        if (!berkas.isEmpty() && berkas.get(0).getParentFile() != null)
            return berkas.get(0).getParentFile();
        return Environment.getExternalStorageDirectory();
    }

    /** Tujuan Salin/Pindahkan banyak item, persis lama: pilih
     *  Memori Internal/Kartu SD/Folder Saat Ini, lalu telusuri folder
     *  di dalamnya dan ketuk "Pilih folder ini" di tingkat mana pun. */
    void dialogTujuan(List<File> berkas, boolean pindah) {
        if (berkas.isEmpty()) return;
        String[] tujuan = {"Memori Internal", "Kartu SD", "Folder Saat Ini"};
        new AlertDialog.Builder(this)
                .setTitle((pindah ? "Pindah " : "Salin ") + berkas.size() + " item ke...")
                .setItems(tujuan, (d, w) -> {
                    File akarTujuan;
                    if (w == 0) akarTujuan = Environment.getExternalStorageDirectory();
                    else if (w == 1) {
                        akarTujuan = Penyimpanan.akarSd(this);
                        if (akarTujuan == null) {
                            Ui.toast(this, "Kartu SD tidak ditemukan");
                            return;
                        }
                    } else akarTujuan = folderSaatIni(berkas);
                    pilihFolderTujuan(berkas, pindah, akarTujuan);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void pilihFolderTujuan(List<File> berkas, boolean pindah, File dir) {
        latar.execute(() -> {
            List<File> sub = new ArrayList<>();
            File[] anak = dir.listFiles();
            if (anak != null) for (File a : anak)
                if (a.isDirectory() && !a.getName().startsWith(".")) sub.add(a);
            sub.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            runOnUiThread(() -> {
                List<String> pilihan = new ArrayList<>();
                pilihan.add("Pilih folder ini");
                for (File a : sub) pilihan.add("Folder " + a.getName());
                new AlertDialog.Builder(this)
                        .setTitle("Pilih Folder Tujuan: " + dir.getAbsolutePath())
                        .setItems(pilihan.toArray(new String[0]), (d, w) -> {
                            if (w == 0) {
                                List<String> jalur = new ArrayList<>();
                                for (File f : berkas) jalur.add(f.getAbsolutePath());
                                tempelKe(dir, pindah, jalur);
                            } else {
                                pilihFolderTujuan(berkas, pindah, sub.get(w - 1));
                            }
                        })
                        .setNegativeButton("Batal", null)
                        .show();
            });
        });
    }

    /** Pintasan folder di layar Beranda HP, persis lama. */
    void buatPintasan(File folderPintasan) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 26) {
                Ui.toast(this, "Pintasan layar Beranda butuh Android 8 ke atas");
                return;
            }
            Intent i = new Intent(this, BerkasActivity.class);
            i.setAction(Intent.ACTION_MAIN);
            i.putExtra("initial_path", folderPintasan.getAbsolutePath());
            android.content.pm.ShortcutManager sm =
                    getSystemService(android.content.pm.ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                Ui.toast(this, "Launcher HP ini tidak mendukung pintasan");
                return;
            }
            android.content.pm.ShortcutInfo info =
                    new android.content.pm.ShortcutInfo.Builder(this,
                            "shortcut_" + folderPintasan.getName() + "_"
                                    + System.currentTimeMillis())
                            .setShortLabel(folderPintasan.getName())
                            .setLongLabel("Buka folder " + folderPintasan.getName())
                            .setIcon(android.graphics.drawable.Icon.createWithResource(
                                    this, android.R.drawable.ic_menu_myplaces))
                            .setIntent(i)
                            .build();
            sm.requestPinShortcut(info, null);
            Ui.toast(this, "Pintasan '" + folderPintasan.getName() + "' ditambahkan");
        } catch (Exception e) {
            Ui.toast(this, "Gagal: " + e.getMessage());
        }
    }

    /** Ekstrak Arsip (.tar/.gz/.rar/.7z) lewat MesinArsip buatan sendiri. */
    void ekstrakArsip(File f) {
        latar.execute(() -> {
            try {
                String nama = f.getName();
                String dasar = nama;
                String kecil = nama.toLowerCase(Locale.US);
                if (kecil.endsWith(".tar.gz")) dasar = nama.substring(0, nama.length() - 7);
                else {
                    int titik = nama.lastIndexOf('.');
                    if (titik > 0) dasar = nama.substring(0, titik);
                }
                File tujuan = namaUnik(f.getParentFile(), dasar);
                tujuan.mkdirs();
                int n = com.pla.manajermandiri.mesin.MesinArsip.ekstrak(f, tujuan);
                runOnUiThread(() -> {
                    Ui.toast(this, n + " berkas diekstrak ke " + tujuan.getName());
                    Ui.nadaSelesai(this);
                    tampil();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekstrak gagal: " + e.getMessage()));
            }
        });
    }

    void tempelKe(File folderTujuan, boolean pindah, List<String> jalurSumber) {
        latar.execute(() -> {
            int ok = 0;
            for (String p : jalurSumber) {
                File sumber = new File(p);
                if (!sumber.exists()) continue;
                File induk = sumber.getParentFile();
                if (pindah && induk != null
                        && induk.getAbsolutePath().equals(folderTujuan.getAbsolutePath())) {
                    ok++; // sudah di folder tujuan
                    continue;
                }
                File tujuan = namaUnik(folderTujuan, sumber.getName());
                try {
                    salinRekursif(sumber, tujuan);
                    if (pindah) hapusRekursif(sumber);
                    ok++;
                } catch (Exception ignored) {}
            }
            int hasil = ok;
            runOnUiThread(() -> {
                if (pindah && hasil > 0) papanSalin.clear();
                ditandai.clear();
                Ui.toast(this, hasil + " item " + (pindah ? "dipindahkan" : "disalin")
                        + " ke " + namaFolder(folderTujuan.getAbsolutePath()));
                if (hasil > 0) Ui.nadaSelesai(this);
                tampil();
            });
        });
    }

    /** Hapus: centang "Pindah ke Sampah?" tercentang bawaan. */
    void dialogHapus(List<File> berkas) {
        if (berkas.isEmpty()) return;
        CheckBox centang = new CheckBox(this);
        centang.setText("Pindah ke Sampah?");
        centang.setChecked(true);
        centang.setContentDescription("Pindah ke Sampah?, tercentang");
        centang.setOnCheckedChangeListener((v, on) -> v.setContentDescription(
                "Pindah ke Sampah?" + (on ? ", tercentang" : ", tidak tercentang")));
        new AlertDialog.Builder(this)
                .setTitle("Hapus " + berkas.size() + " item?")
                .setView(centang)
                .setPositiveButton("Hapus", (d, w) -> hapusBerkas(berkas, centang.isChecked()))
                .setNegativeButton("Batal", null)
                .show();
    }

    void hapusBerkas(List<File> berkas, boolean keSampah) {
        latar.execute(() -> {
            int ok = 0;
            if (keSampah) {
                File sampah = new File(Environment.getExternalStorageDirectory(), ".pla-sampah");
                sampah.mkdirs();
                Set<String> catatan = new HashSet<>(Ui.prefs(this)
                        .getStringSet("sampah_jalur", new HashSet<>()));
                for (File f : berkas) {
                    if (!f.exists()) continue;
                    File tujuan = namaUnik(sampah, f.getName());
                    try {
                        if (!f.renameTo(tujuan)) {
                            salinRekursif(f, tujuan);
                            hapusRekursif(f);
                        }
                        // nama berkas sampah -> jalur asal, untuk dipulihkan.
                        catatan.removeIf(s -> s.startsWith(tujuan.getName() + "\t"));
                        catatan.add(tujuan.getName() + "\t" + f.getAbsolutePath());
                        ok++;
                    } catch (Exception ignored) {}
                }
                Ui.prefs(this).edit().putStringSet("sampah_jalur", catatan).apply();
            } else {
                for (File f : berkas) {
                    if (!f.exists()) continue;
                    hapusRekursif(f);
                    if (!f.exists()) ok++;
                }
            }
            int hasil = ok;
            runOnUiThread(() -> {
                ditandai.clear();
                Ui.toast(this, hasil + " item "
                        + (keSampah ? "dipindah ke Sampah" : "dihapus permanen"));
                if (hasil > 0) Ui.nadaSelesai(this);
                tampil();
            });
        });
    }

    void jadikanZip(List<File> berkas, File folderTujuan) {
        if (berkas.isEmpty() || folderTujuan == null) return;
        latar.execute(() -> {
            try {
                String dasar = berkas.size() == 1
                        ? berkas.get(0).getName() + ".zip"
                        : "PLA_" + System.currentTimeMillis() + ".zip";
                File zip = new File(folderTujuan, dasar);
                try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
                    for (File f : berkas) zipTambah(z, f, f.getName());
                }
                runOnUiThread(() -> {
                    ditandai.clear();
                    Ui.toast(this, "ZIP dibuat: " + zip.getName());
                    Ui.nadaSelesai(this);
                    tampil();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal ZIP: " + e.getMessage()));
            }
        });
    }
    static void zipTambah(ZipOutputStream z, File f, String nama) throws IOException {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) zipTambah(z, a, nama + "/" + a.getName());
        } else {
            z.putNextEntry(new ZipEntry(nama));
            Files.copy(f.toPath(), z);
            z.closeEntry();
        }
    }
    /** Nama yang belum dipakai di folder itu: "nama (1).ext" dan seterusnya. */
    static File namaUnik(File folderTujuan, String nama) {
        File tujuan = new File(folderTujuan, nama);
        int i = 1;
        while (tujuan.exists()) {
            int titik = nama.lastIndexOf('.');
            tujuan = new File(folderTujuan, titik > 0
                    ? nama.substring(0, titik) + " (" + i++ + ")" + nama.substring(titik)
                    : nama + " (" + i++ + ")");
        }
        return tujuan;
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
    static String ukuran(long b) {
        return MesinPenyimpanan.formatUkuran(b);
    }
}
