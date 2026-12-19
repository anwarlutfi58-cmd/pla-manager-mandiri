package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.webkit.MimeTypeMap;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bagian penjelajah folder layar Berkas: muat folder, urutkan, segarkan,
 * buat baru, buka butir. Ubah penjelajah hanya di berkas ini. */
abstract class BerkasPenjelajah extends BerkasKepalaDaftar {
    // ===== Muat penjelajah =====

    void muatFolder(File dir) {
        if (!dir.exists()) dir.mkdirs();
        folderKini = dir;
        Ui.prefs(this).edit().putString("last_path", dir.getAbsolutePath()).apply();
        tutupModeTandai();
        halamanTampil = 1;
        gambarKepala();
        if (dir.getAbsolutePath().equals(cacheJalur) && !cacheButir.isEmpty()) {
            semuaBerkas = cacheButir;
            namaAnakTerakhir = new HashSet<>();
            for (File f : cacheButir) namaAnakTerakhir.add(f.getName());
            jumlahAnak.clear();
            jumlahAnak.putAll(cacheHitungan);
            segarkanDaftarPenjelajah();
        }
        final int gen = ++generasi;
        latar.execute(() -> {
            List<File> berkas = daftarIsiFolder(dir);
            if (gen != generasi || isFinishing() || !dir.equals(folderKini)) return;
            runOnUiThread(() -> {
                semuaBerkas = berkas;
                namaAnakTerakhir = new HashSet<>();
                for (File f : berkas) namaAnakTerakhir.add(f.getName());
                segarkanDaftarPenjelajah();
            });
            Map<String, Integer> hitungan = hitungIsiSubfolder(berkas);
            if (gen != generasi || isFinishing() || !dir.equals(folderKini)) return;
            runOnUiThread(() -> {
                jumlahAnak.clear();
                jumlahAnak.putAll(hitungan);
                cacheJalur = dir.getAbsolutePath();
                cacheButir = berkas;
                cacheHitungan = hitungan;
                segarkanDaftarPenjelajah();
            });
        });
    }

    List<File> daftarIsiFolder(File dir) {
        File[] anak = dir.listFiles();
        List<File> hasil = anak == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(anak));
        // Daftar awal penjelajah (termasuk Unduhan) langsung terurut
        // pilihan tersimpan sort_mode sejak dimuat, folder di depan
        // persis lama — bukan nama tetap.
        MesinDaftar.urutkan(hasil, modeUrut(), true);
        return hasil;
    }

    Map<String, Integer> hitungIsiSubfolder(List<File> berkas) {
        boolean titik = sembunyiTitik();
        Set<String> sembunyi = tersembunyi();
        Map<String, Integer> peta = new HashMap<>();
        for (File f : berkas) if (f.isDirectory()) {
            File[] anak = f.listFiles();
            int n = 0;
            if (anak != null) for (File a : anak) {
                if (titik && jalurBertitik(a.getAbsolutePath())) continue;
                if (MesinDaftar.tersembunyiOlehPengguna(a.getAbsolutePath(), sembunyi)) continue;
                n++;
            }
            peta.put(f.getAbsolutePath(), n);
        }
        return peta;
    }

    static boolean jalurBertitik(String path) {
        for (String seg : path.replace('\\', '/').split("/"))
            if (seg.length() > 1 && seg.startsWith(".")) return true;
        return false;
    }

    void segarkanDaftarPenjelajah() {
        String q = kolomCari.getText() == null ? ""
                : kolomCari.getText().toString().toLowerCase(Locale.US);
        boolean titik = sembunyiTitik();
        Set<String> sembunyi = tersembunyi();
        List<File> terlihat = new ArrayList<>();
        for (File f : semuaBerkas) {
            if (titik && jalurBertitik(f.getAbsolutePath())) continue;
            if (MesinDaftar.tersembunyiOlehPengguna(f.getAbsolutePath(), sembunyi)) continue;
            if (!q.isEmpty() && !f.getName().toLowerCase(Locale.US).contains(q)) continue;
            terlihat.add(f);
        }
        MesinDaftar.urutkan(terlihat, modeUrut(), true);
        berkasTerurutKini = terlihat;
        halamanTampil = 1;
        gambarDaftar();
    }

    // ===== Urutkan / Segarkan / Buat Baru =====

    void dialogUrutkan() {
        String[] opsi = {"Nama (A-Z)", "Nama (Z-A)", "Tanggal (Terbaru)",
                "Tanggal (Terlama)", "Ukuran (Terbesar)", "Ukuran (Terkecil)"};
        new AlertDialog.Builder(this)
                .setTitle(kategoriMode() ? "Urutkan" : "Sortir Berdasarkan")
                .setSingleChoiceItems(opsi, modeUrut(), (d, w) -> {
                    Ui.prefs(this).edit().putInt("sort_mode", w).apply();
                    if (kategoriMode()) terapkanSaringKategori();
                    else segarkanDaftarPenjelajah();
                    d.dismiss();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void segarkanDariTombol() {
        btnOpsiLainnya.setEnabled(false);
        tutupModeTandai();
        if (kategoriMode()) {
            latar.execute(() -> {
                try {
                    int sebelum = semuaMedia.size();
                    Ui.pindaiUlangMedia(this);
                    String awalan = kategori + "|";
                    cacheMedia.keySet().removeIf(k -> k.startsWith(awalan));
                    List<File> segar = kueriSemuaMedia();
                    cacheMedia.put(kunciCacheMedia(), segar);
                    runOnUiThread(() -> {
                        semuaMedia = segar;
                        if (folderKategori != null) muatFolderKategori(folderKategori);
                        else bangunAkarKategori();
                        int ditambah = segar.size() - sebelum;
                        Ui.toast(this, ditambah > 0
                                ? "Disegarkan — " + ditambah + " berkas baru ditemukan"
                                : "Disegarkan");
                        Ui.nadaSelesai(this, Ui.NADA_SEGARKAN);
                    });
                } finally {
                    runOnUiThread(() -> btnOpsiLainnya.setEnabled(true));
                }
            });
        } else {
            File dir = folderKini;
            latar.execute(() -> {
                try {
                    int sebelum = semuaBerkas.size();
                    Ui.pindaiUlangMedia(this);
                    cacheJalur = null;
                    cacheButir = new ArrayList<>();
                    cacheHitungan = new HashMap<>();
                    int jumlahSegar = daftarIsiFolder(dir).size();
                    runOnUiThread(() -> {
                        muatFolder(dir);
                        int ditambah = jumlahSegar - sebelum;
                        Ui.toast(this, ditambah > 0
                                ? "Disegarkan — " + ditambah + " berkas baru ditemukan"
                                : "Disegarkan");
                        Ui.nadaSelesai(this, Ui.NADA_SEGARKAN);
                    });
                } finally {
                    runOnUiThread(() -> btnOpsiLainnya.setEnabled(true));
                }
            });
        }
    }

    /** Buat Folder Baru (dari Opsi Lainnya): yang dibuat folder
     *  sungguhan di folder yang sedang dibuka, bukan berkas. */
    void dialogBuatFolderBaru() {
        EditText masukan = new EditText(this);
        masukan.setHint("Nama folder baru");
        masukan.setContentDescription("Nama folder baru");
        masukan.setTextSize(14);
        new AlertDialog.Builder(this).setTitle("Buat Folder Baru")
                .setView(masukan)
                .setPositiveButton("Buat", (d, w) -> {
                    String nama = masukan.getText().toString().trim();
                    if (nama.isEmpty()) return;
                    File induk = folderKini;
                    latar.execute(() -> {
                        boolean sudahAda = new File(induk, nama).exists();
                        // Garis miring akhir memaksa folder (termasuk
                        // folder bersarang "a/b"), bukan berkas.
                        File tujuan = buatJalurCerdas(induk, nama + "/");
                        boolean jadi = tujuan.isDirectory();
                        runOnUiThread(() -> {
                            muatFolder(induk);
                            Ui.toast(this, sudahAda
                                    ? "Folder sudah ada: " + nama
                                    : jadi ? "Folder dibuat: " + nama
                                    : "Gagal membuat folder: " + nama);
                            if (jadi && !sudahAda)
                                Ui.nadaSelesai(this, Ui.NADA_BUAT);
                        });
                    });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    static File buatJalurCerdas(File dasar, String path) {
        String bersih = path.trim();
        while (bersih.startsWith("/")) bersih = bersih.substring(1);
        while (bersih.endsWith("/")) bersih = bersih.substring(0, bersih.length() - 1);
        if (bersih.isEmpty()) return dasar;
        File tujuan = new File(dasar, bersih);
        if (tujuan.getParentFile() != null && !tujuan.getParentFile().exists())
            tujuan.getParentFile().mkdirs();
        if (!tujuan.exists()) {
            try {
                if (path.endsWith("/")) tujuan.mkdirs();
                else tujuan.createNewFile();
            } catch (Exception ignored) {}
        }
        return tujuan;
    }

    // ===== Buka butir =====

    void bukaButir(File f) {
        if (kategoriMode()) bukaKategori(f);
        else bukaPenjelajah(f);
    }

    void bukaPenjelajah(File f) {
        if (f.isDirectory()) {
            tumpukanNav.addLast(folderKini);
            tutupModeTandai();
            muatFolder(f);
            return;
        }
        String ext = ekstensi(f);
        if (ext.equals("pdf")) {
            startActivity(new Intent(this, PdfReaderActivity.class)
                    .putExtra("path", f.getAbsolutePath()));
        } else if (MesinFormat.teksBisaEdit(f.getName())) {
            startActivity(new Intent(this, TeksActivity.class)
                    .putExtra("path", f.getAbsolutePath()));
        } else if (audioBisaPutar(f)) {
            putarLewatMini(f);
        } else if (EXT_GAMBAR.contains(ext)) {
            bukaEditor(EditorFotoActivity.class, f);
        } else if (EXT_VIDEO.contains(ext)) {
            bukaEditor(EditorVideoActivity.class, f);
        } else if (MesinFormat.DOKUMEN_BISA_BACA.contains(ext)) {
            startActivity(new Intent(this, TeksActivity.class)
                    .putExtra("path", f.getAbsolutePath())
                    .putExtra("dokumen_baca", true));
        } else {
            bukaDenganPenjelajah(f);
        }
    }

    void bukaEditor(Class<?> tujuan, File f) {
        Intent i = new Intent(this, tujuan);
        i.putExtra("file_path", f.getAbsolutePath());
        i.putExtra("path", f.getAbsolutePath());
        startActivity(i);
    }

    void bukaDenganPenjelajah(File f) {
        try {
            Uri uri = Ui.uriBerkas(this, f);
            String mime = MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(ekstensi(f));
            if (mime == null) mime = "*/*";
            if (mime.equals("*/*") && ekstensi(f).equals("apk"))
                mime = "application/vnd.android.package-archive";
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Buka dengan"));
        } catch (Exception e) {
            Ui.toast(this, "Tidak ada aplikasi untuk membuka file ini");
        }
    }
}
