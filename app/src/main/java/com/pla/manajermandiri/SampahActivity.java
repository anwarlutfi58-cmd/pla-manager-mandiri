package com.pla.manajermandiri;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.widget.Button;
import android.widget.LinearLayout;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Sampah persis pla-Manager lama: tanpa judul, tanpa teks kosong,
 * hanya daftar + Kembali. Berkas sampah tinggal di folder
 * .pla-sampah di akar memori internal; jalur asalnya dicatat di
 * prefs "sampah_jalur" (nama berkas sampah -> jalur asal) supaya
 * Pulihkan mengembalikan ke tempat semula. Butir: nama + jalur
 * asal + Pulihkan + Hapus. Toast lama: Dipulihkan / Dihapus
 * permanen.
 */
public class SampahActivity extends Activity {
    LinearLayout isi;

    static File folderSampah() {
        return new File(Environment.getExternalStorageDirectory(), ".pla-sampah");
    }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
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

    void simpanPeta(Map<String, String> peta) {
        Set<String> mentah = new HashSet<>();
        for (Map.Entry<String, String> e : peta.entrySet())
            mentah.add(e.getKey() + "\n" + e.getValue());
        Ui.prefs(this).edit().putStringSet("sampah_jalur", mentah).apply();
    }

    void tampil() {
        isi.removeAllViews();
        Map<String, String> peta = petaJalur();
        File[] anak = folderSampah().listFiles();
        if (anak != null) {
            Arrays.sort(anak, Comparator.comparing(File::getName,
                    String.CASE_INSENSITIVE_ORDER));
            for (File f : anak) {
                String jalurAsal = peta.getOrDefault(f.getName(),
                        new File(Environment.getExternalStorageDirectory(),
                                f.getName()).getAbsolutePath());
                Ui.teks(this, isi, f.getName());
                Ui.teks(this, isi, jalurAsal);
                Button pulih = Ui.tombol(this, isi, "Pulihkan", v -> pulihkan(f));
                pulih.setContentDescription("Pulihkan " + f.getName());
                Button hapus = Ui.tombol(this, isi, "Hapus", v -> {
                    hapusRekursif(f);
                    Map<String, String> p = petaJalur();
                    p.remove(f.getName());
                    simpanPeta(p);
                    Ui.toast(this, "Dihapus permanen");
                    Ui.nadaSelesai(this);
                    tampil();
                });
                hapus.setContentDescription("Hapus " + f.getName());
            }
        }
        Ui.tombol(this, isi, "Kembali", v -> finish());
    }

    void pulihkan(File f) {
        Map<String, String> peta = petaJalur();
        String jalurAsal = peta.getOrDefault(f.getName(),
                new File(Environment.getExternalStorageDirectory(),
                        f.getName()).getAbsolutePath());
        File tujuan = new File(jalurAsal);
        new Thread(() -> {
            try {
                if (tujuan.getParentFile() != null) tujuan.getParentFile().mkdirs();
                pindah(f, tujuan);
                runOnUiThread(() -> {
                    Map<String, String> p = petaJalur();
                    p.remove(f.getName());
                    simpanPeta(p);
                    Ui.toast(this, "Dipulihkan");
                    Ui.nadaSelesai(this);
                    tampil();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }

    /** Pindah berkas/folder, salin-lalu-hapus bila beda volume. */
    void pindah(File dari, File ke) throws Exception {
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
