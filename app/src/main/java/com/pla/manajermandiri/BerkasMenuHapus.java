package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bagian ganti nama dan hapus menu berkas layar Berkas:
 * dialog ganti nama penjelajah/kategori, hapus ke sampah
 * atau permanen. Ubah urusan itu hanya di berkas ini. */
abstract class BerkasMenuHapus extends BerkasMiniPemutar {
    // ===== Ganti nama =====

    void pindaiJalur(String... jalur) {
        try { MediaScannerConnection.scanFile(this, jalur, null, null); }
        catch (Exception ignored) {}
    }

    void dialogGantiNamaPenjelajah(File f) {
        EditText masukan = new EditText(this);
        masukan.setText(f.getName());
        new AlertDialog.Builder(this).setTitle("Ganti Nama").setView(masukan)
                .setPositiveButton("OK", (d, w) -> {
                    File tujuan = new File(f.getParentFile(),
                            masukan.getText().toString());
                    if (f.renameTo(tujuan)) {
                        pindaiJalur(f.getAbsolutePath(), tujuan.getAbsolutePath());
                        Ui.nadaSelesai(this, Ui.NADA_GANTI_NAMA);
                        muatFolder(folderKini);
                    } else Ui.toast(this, "Gagal rename");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void dialogGantiNamaKategori(File f) {
        EditText masukan = new EditText(this);
        masukan.setText(f.getName());
        new AlertDialog.Builder(this).setTitle("Ganti Nama").setView(masukan)
                .setPositiveButton("Simpan", (d, w) -> {
                    String namaBaru = masukan.getText().toString().trim();
                    File tujuan = new File(f.getParentFile(), namaBaru);
                    if (!namaBaru.isEmpty() && f.renameTo(tujuan)) {
                        pindaiJalur(f.getAbsolutePath(), tujuan.getAbsolutePath());
                        Ui.toast(this, "Berhasil diganti");
                        Ui.nadaSelesai(this, Ui.NADA_GANTI_NAMA);
                        segarkanKategori();
                    } else Ui.toast(this, "Gagal mengganti nama");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ===== Hapus =====

    void dialogHapusPenjelajah(List<File> berkas) {
        CheckBox centang = new CheckBox(this);
        centang.setText("Pindah ke Sampah?");
        centang.setChecked(true);
        centang.setPadding(50, 20, 50, 20);
        centang.setContentDescription("Pindah ke Sampah?");
        new AlertDialog.Builder(this)
                .setTitle("Hapus " + berkas.size() + " item?")
                .setView(centang)
                .setPositiveButton("Hapus", (d, w) -> {
                    // Baris dicabut seketika; pindah/hapus disk di
                    // latar antre sendiri, layar tidak menunggu.
                    cabutBarisDariDaftar(berkas);
                    tutupModeTandai();
                    if (centang.isChecked()) hapusKeSampah(berkas);
                    else hapusPermanenPenjelajah(berkas);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void hapusKeSampah(List<File> berkas) {
        notifBerkas("Menghapus", "Memindah ke Sampah...", 3000);
        latarHapus.execute(() -> {
            File folderSampah = new File(getFilesDir(), ".trash");
            folderSampah.mkdirs();
            Set<String> catatan = new HashSet<>(Ui.prefs(this)
                    .getStringSet("sampah_jalur", new HashSet<>()));
            Set<String> waktu = new HashSet<>(Ui.prefs(this)
                    .getStringSet("sampah_waktu", new HashSet<>()));
            int gagal = 0;
            for (File f : berkas) {
                long kini = System.currentTimeMillis();
                File tujuan = new File(folderSampah, kini + "_" + f.getName());
                pindahBerkas(f, tujuan);
                if (f.exists() || !tujuan.exists()) { gagal++; continue; }
                catatan.removeIf(s -> s.startsWith(tujuan.getName() + "\t"));
                catatan.add(tujuan.getName() + "\t" + f.getAbsolutePath());
                waktu.removeIf(s -> s.startsWith(tujuan.getName() + "\t"));
                waktu.add(tujuan.getName() + "\t" + kini);
            }
            final int gagalAkhir = gagal;
            Ui.prefs(this).edit()
                    .putStringSet("sampah_jalur", catatan)
                    .putStringSet("sampah_waktu", waktu)
                    .apply();
            runOnUiThread(() -> {
                // Sukses: baris sudah dicabut, tidak muat ulang
                // folder. Gagal sebagian: muat ulang supaya jujur.
                if (gagalAkhir > 0) {
                    muatFolder(folderKini);
                    Ui.toast(this, gagalAkhir
                            + " berkas gagal dipindah ke Sampah");
                } else {
                    notifBerkas("Selesai", "Dipindah ke Sampah", 3000);
                    Ui.nadaSelesai(this, Ui.NADA_HAPUS);
                }
            });
        });
    }

    void hapusPermanenPenjelajah(List<File> berkas) {
        notifBerkas("Menghapus", "Menghapus permanen...", 3000);
        latarHapus.execute(() -> {
            int gagal = 0;
            for (File f : berkas) {
                hapusRekursif(f);
                if (f.exists()) gagal++;
            }
            final int gagalAkhir = gagal;
            runOnUiThread(() -> {
                if (gagalAkhir > 0) {
                    muatFolder(folderKini);
                    Ui.toast(this, gagalAkhir + " berkas gagal dihapus");
                } else {
                    notifBerkas("Selesai", "Dihapus permanen", 3000);
                    Ui.nadaSelesai(this, Ui.NADA_HAPUS);
                }
            });
        });
    }

    void konfirmasiHapusKategori(List<File> berkas) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus " + berkas.size() + " file?")
                .setMessage("File akan dihapus permanen.")
                .setPositiveButton("HAPUS", (d, w) -> {
                    cabutBarisDariDaftar(berkas);
                    tutupModeTandai();
                    latarHapus.execute(() -> {
                        int gagal = 0;
                        for (File f : berkas) {
                            hapusRekursif(f);
                            if (f.exists()) gagal++;
                        }
                        final int gagalAkhir = gagal;
                        runOnUiThread(() -> {
                            if (gagalAkhir > 0) {
                                Ui.toast(this, gagalAkhir
                                        + " file gagal dihapus");
                                segarkanKategori();
                            } else {
                                Ui.toast(this, berkas.size() + " file dihapus");
                                Ui.nadaSelesai(this, Ui.NADA_HAPUS);
                            }
                        });
                    });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    static void hapusRekursif(File f) {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) hapusRekursif(a);
        }
        f.delete();
    }

    static void pindahBerkas(File dari, File ke) {
        if (ke.getParentFile() != null) ke.getParentFile().mkdirs();
        if (dari.renameTo(ke)) return;
        salinRekursif(dari, ke);
        hapusRekursif(dari);
    }

    static void salinRekursif(File dari, File ke) {
        if (dari.isDirectory()) {
            ke.mkdirs();
            File[] anak = dari.listFiles();
            if (anak != null) for (File a : anak) salinRekursif(a, new File(ke, a.getName()));
        } else {
            if (ke.getParentFile() != null) ke.getParentFile().mkdirs();
            try (InputStream masuk = new FileInputStream(dari);
                 OutputStream keluar = new FileOutputStream(ke)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
            } catch (Exception ignored) {}
        }
    }
}
