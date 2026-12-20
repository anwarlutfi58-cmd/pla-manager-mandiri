package com.pla.manajermandiri;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sampah persis pla-Manager lama: tanpa judul, tanpa teks kosong,
 * hanya daftar (nama + jalur asal + Pulihkan + Hapus), terbaru
 * dulu, Kembali menempel bawah. Berkas sampah di .pla-sampah akar
 * internal (catatan lama) dan filesDir/.trash (persis lama);
 * jalur asal dicatat di prefs "sampah_jalur" (nama -> jalur asal,
 * pemisah tab/baris) dan "sampah_waktu" (nama -> waktu hapus).
 * Toast lama: Dipulihkan / Dihapus permanen, keduanya berbunyi.
 */
public class SampahActivity extends Activity {
    LinearLayout isi;

    static File folderSampah() {
        return new File(Environment.getExternalStorageDirectory(), ".pla-sampah");
    }

    File folderSampahDalam() {
        return new File(getFilesDir(), ".trash");
    }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("PLA Sampah");
        isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        // Daftar lama padding bawah 100dp (ruang tombol Kembali
        // melayang), sisi 16dp.
        int padDaftar = Ui.dp(this, 16);
        isi.setPadding(padDaftar, padDaftar, padDaftar, Ui.dp(this, 100));
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        FrameLayout akar = new FrameLayout(this);
        akar.addView(gulir, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        Button kembali = new Button(this);
        kembali.setText("Kembali");
        kembali.setContentDescription("Kembali");
        WarnaAksen.terapkan(this, kembali);
        Ui.rapikanTombol(this, kembali);
        kembali.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        int marginKembali = Ui.dp(this, 16);
        lp.setMargins(marginKembali, marginKembali,
                marginKembali, marginKembali);
        akar.addView(kembali, lp);
        setContentView(akar);
        tampil();
    }

    Map<String, String> petaJalur() {
        Set<String> mentah = Ui.prefs(this)
                .getStringSet("sampah_jalur", new HashSet<>());
        Map<String, String> peta = new HashMap<>();
        for (String baris : mentah) {
            int pisah = Math.max(baris.indexOf('\n'), baris.indexOf('\t'));
            if (pisah > 0) peta.put(baris.substring(0, pisah),
                    baris.substring(pisah + 1));
        }
        return peta;
    }

    Map<String, Long> petaWaktu() {
        Set<String> mentah = Ui.prefs(this)
                .getStringSet("sampah_waktu", new HashSet<>());
        Map<String, Long> peta = new HashMap<>();
        for (String baris : mentah) {
            int pisah = baris.indexOf('\t');
            if (pisah > 0) {
                try {
                    peta.put(baris.substring(0, pisah),
                            Long.parseLong(baris.substring(pisah + 1)));
                } catch (Exception ignored) {}
            }
        }
        return peta;
    }

    void simpanPeta(Map<String, String> peta) {
        Set<String> mentah = new HashSet<>();
        for (Map.Entry<String, String> e : peta.entrySet())
            mentah.add(e.getKey() + "\t" + e.getValue());
        Ui.prefs(this).edit().putStringSet("sampah_jalur", mentah).apply();
    }

    void hapusCatatan(String namaSampah) {
        Map<String, String> p = petaJalur();
        p.remove(namaSampah);
        simpanPeta(p);
        Set<String> w = new HashSet<>(Ui.prefs(this)
                .getStringSet("sampah_waktu", new HashSet<>()));
        w.removeIf(baris -> baris.startsWith(namaSampah + "\t"));
        Ui.prefs(this).edit().putStringSet("sampah_waktu", w).apply();
    }

    /** Nama tampil: buang awalan "<waktu>_" catatan lama bila ada. */
    static String namaTampil(String namaSampah, String jalurAsal) {
        if (jalurAsal != null) {
            String namaAsal = new File(jalurAsal).getName();
            if (!namaAsal.isEmpty()) return namaAsal;
        }
        int garis = namaSampah.indexOf('_');
        if (garis > 0) {
            try {
                Long.parseLong(namaSampah.substring(0, garis));
                return namaSampah.substring(garis + 1);
            } catch (Exception ignored) {}
        }
        return namaSampah;
    }

    void tampil() {
        isi.removeAllViews();
        Map<String, String> peta = petaJalur();
        Map<String, Long> waktu = petaWaktu();
        List<File> semua = new ArrayList<>();
        for (File folder : new File[]{folderSampah(), folderSampahDalam()}) {
            File[] anak = folder.listFiles();
            if (anak != null)
                for (File f : anak) semua.add(f);
        }
        // Terbaru dulu: waktu hapus tercatat, cadangan waktu berkas.
        semua.sort(Comparator.comparingLong((File f) ->
                waktu.getOrDefault(f.getName(), f.lastModified())).reversed());
        for (File f : semua) {
            String jalurAsal = peta.getOrDefault(f.getName(),
                    new File(Environment.getExternalStorageDirectory(),
                            namaTampil(f.getName(), null)).getAbsolutePath());
            String nama = namaTampil(f.getName(), jalurAsal);
            Ui.teks(this, isi, nama);
            Ui.teks(this, isi, jalurAsal);
            Button pulih = Ui.tombol(this, isi, "Pulihkan", v -> pulihkan(f));
            // Label TalkBack menyebut berkasnya: tiap butir tombolnya
            // sama, tanpa nama tidak bisa dibedakan.
            pulih.setContentDescription("Pulihkan " + nama);
            Button hapus = Ui.tombol(this, isi, "Hapus", v -> {
                new Thread(() -> {
                    hapusRekursif(f);
                    runOnUiThread(() -> {
                        hapusCatatan(f.getName());
                        Ui.toast(this, "Dihapus permanen");
                        Ui.nadaSelesai(this, Ui.NADA_HAPUS);
                        tampil();
                    });
                }).start();
            });
            hapus.setContentDescription("Hapus permanen " + nama);
        }
    }

    void pulihkan(File f) {
        Map<String, String> peta = petaJalur();
        String jalurAsal = peta.getOrDefault(f.getName(),
                new File(Environment.getExternalStorageDirectory(),
                        namaTampil(f.getName(), null)).getAbsolutePath());
        File tujuan = new File(jalurAsal);
        new Thread(() -> {
            try {
                if (tujuan.getParentFile() != null) tujuan.getParentFile().mkdirs();
                if (f.exists()) pindah(f, tujuan);
                runOnUiThread(() -> {
                    hapusCatatan(f.getName());
                    Ui.toast(this, "Dipulihkan");
                    Ui.nadaSelesai(this, Ui.NADA_SAMPAH);
                    tampil();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }

    /** Pindah berkas/folder, salin-lalu-hapus bila beda volume. */
    void pindah(File dari, File ke) throws Exception {
        if (ke.getParentFile() != null) ke.getParentFile().mkdirs();
        if (dari.renameTo(ke)) return;
        if (dari.isDirectory()) {
            ke.mkdirs();
            File[] anak = dari.listFiles();
            if (anak != null)
                for (File a : anak) pindah(a, new File(ke, a.getName()));
            dari.delete();
        } else {
            try (InputStream masuk = new FileInputStream(dari);
                 OutputStream keluar = new FileOutputStream(ke)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
            }
            dari.delete();
        }
    }

    void hapusRekursif(File f) {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) hapusRekursif(a);
        }
        f.delete();
    }
}
