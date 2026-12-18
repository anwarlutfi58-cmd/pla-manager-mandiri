package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ContentValues;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinPdf;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Bagian PdfActivity: hasil konversi, riwayat dan tindakan atas PDF hasil.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfActivity, bukan kelas tersendiri. */
abstract class PdfRiwayat extends PdfKonversi {

    // ===== Hasil & riwayat =====
    void tampilkanHasil() {
        wadahHasil.removeAllViews();
        for (Hasil h : daftarHasil) {
            Button tombol = Ui.tombol(this, wadahHasil,
                    h.berkas.getName() + " (" + h.halaman + " halaman)",
                    v -> dialogTindakanPdf(h.berkas, h.sumber));
            tombol.setContentDescription(h.berkas.getName() + ", " + h.halaman
                    + " halaman. Ketuk untuk pilihan: buka, bagikan, edit isi,"
                    + " atau ubah lagi.");
        }
    }

    // Riwayat persis lama: JSON kunci pdf_history (name/path/source/
    // pages/time, maks 50). Format tab mandiri sebelumnya dibaca
    // sebagai cadangan.
    List<Riwayat> bacaRiwayat() {
        List<Riwayat> hasil = new ArrayList<>();
        String mentah = prefs().getString("pdf_history", null);
        if (mentah != null && !mentah.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(mentah);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    Riwayat r = new Riwayat();
                    r.nama = o.optString("name", "");
                    r.path = o.optString("path", "");
                    String sumber = o.optString("source", "");
                    r.sumber = sumber.isEmpty() ? null : sumber;
                    r.halaman = o.optInt("pages", 0);
                    r.waktu = o.optLong("time", 0);
                    if (!r.nama.isEmpty()) hasil.add(r);
                }
                return hasil;
            } catch (Exception ignored) {}
        }
        String lama = prefs().getString("pdf_riwayat_hasil", "");
        if (lama != null) {
            for (String baris : lama.split("\n")) {
                String[] b = baris.split("\t", -1);
                if (b.length != 5 || b[0].isEmpty()) continue;
                Riwayat r = new Riwayat();
                r.nama = b[0];
                r.path = b[1];
                r.sumber = b[2].isEmpty() ? null : b[2];
                try { r.halaman = Integer.parseInt(b[3]); } catch (Exception ignored) {}
                try { r.waktu = Long.parseLong(b[4]); } catch (Exception ignored) {}
                hasil.add(r);
            }
        }
        return hasil;
    }

    void tambahRiwayat(Hasil h) {
        List<Riwayat> daftar = bacaRiwayat();
        Riwayat r = new Riwayat();
        r.nama = h.berkas.getName();
        r.path = h.berkas.getAbsolutePath();
        r.sumber = h.sumber == null ? null : h.sumber.getAbsolutePath();
        r.halaman = h.halaman;
        r.waktu = System.currentTimeMillis();
        daftar.add(0, r);
        while (daftar.size() > 50) daftar.remove(daftar.size() - 1);
        try {
            JSONArray arr = new JSONArray();
            for (Riwayat satu : daftar) {
                JSONObject o = new JSONObject();
                o.put("name", satu.nama);
                o.put("path", satu.path);
                o.put("source", satu.sumber == null ? "" : satu.sumber);
                o.put("pages", satu.halaman);
                o.put("time", satu.waktu);
                arr.put(o);
            }
            prefs().edit().putString("pdf_history", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    void tampilkanRiwayat() {
        wadahRiwayat.removeAllViews();
        List<Riwayat> daftar = bacaRiwayat();
        tvKosongRiwayat.setVisibility(daftar.isEmpty()
                ? android.view.View.VISIBLE : android.view.View.GONE);
        SimpleDateFormat format = new SimpleDateFormat("d MMM yyyy, HH.mm",
                new Locale("id", "ID"));
        for (Riwayat r : daftar) {
            String waktu = r.waktu > 0 ? format.format(new Date(r.waktu)) : "";
            String label = waktu.isEmpty() ? r.nama : r.nama + " — " + waktu;
            Button tombol = Ui.tombol(this, wadahRiwayat, label,
                    v -> dialogTindakanPdf(new File(r.path),
                            r.sumber == null ? null : new File(r.sumber)));
            tombol.setContentDescription(r.nama
                    + (waktu.isEmpty() ? "" : ", dibuat " + waktu)
                    + ", " + r.halaman
                    + " halaman. Ketuk untuk pilihan: buka, bagikan, atau edit isi.");
        }
    }

    void dialogTindakanPdf(File berkasPdf, File sumber) {
        if (!berkasPdf.isFile()) {
            toast("Berkas PDF-nya sudah tidak ada (mungkin dipindah atau dihapus).");
            return;
        }
        List<String> pilihan = new ArrayList<>();
        pilihan.add("Buka di PLA PDF");
        pilihan.add("Buka dengan Aplikasi Lain");
        pilihan.add("Bagikan");
        pilihan.add("Edit Isi (Sunting Teksnya)");
        if (sumber != null && sumber.isFile())
            pilihan.add("Ubah Lagi dari Berkas Sumber");
        new AlertDialog.Builder(this)
                .setTitle(berkasPdf.getName())
                .setItems(pilihan.toArray(new String[0]), (d, yang) -> {
                    switch (pilihan.get(yang)) {
                        case "Buka di PLA PDF": {
                            Intent i = new Intent(this, PdfReaderActivity.class);
                            i.putExtra("path", berkasPdf.getAbsolutePath());
                            startActivity(i);
                            break;
                        }
                        case "Buka dengan Aplikasi Lain":
                            bukaDiAplikasiLain(berkasPdf);
                            break;
                        case "Bagikan":
                            bagikan(berkasPdf);
                            break;
                        case "Edit Isi (Sunting Teksnya)":
                            suntingIsiPdf(berkasPdf);
                            break;
                        case "Ubah Lagi dari Berkas Sumber":
                            jalankanUbah(Collections.singletonList(
                                    new Butir(sumber, sumber.getName())), null);
                            break;
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    void bagikan(File berkasPdf) {
        // Persis ShareHelper lama: penyedia berkas, "Bagikan File via",
        // nada selesai.
        PdfReaderActivity.bagikanBerkas(this, berkasPdf, "application/pdf");
    }

    void bukaDiAplikasiLain(File berkasPdf) {
        try {
            Intent buka = new Intent(Intent.ACTION_VIEW);
            buka.setDataAndType(
                    PdfReaderActivity.uriPenyedia(this, berkasPdf), "application/pdf");
            buka.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(buka, "Buka PDF dengan"));
        } catch (Exception e) {
            toast("Tidak ada aplikasi pembaca PDF lain di HP ini.");
        }
    }

    // ===== Sunting isi PDF: ekstrak teks, sunting di PLA Teks, buat ulang =====
    void suntingIsiPdf(File berkasPdf) {
        // Pesan persis lama untuk tiap keadaan.
        if (!berkasPdf.isFile()) {
            new AlertDialog.Builder(this)
                    .setTitle("Belum Bisa Disunting")
                    .setMessage("Berkas PDF tidak ditemukan.")
                    .setPositiveButton("Tutup", null)
                    .show();
            return;
        }
        kemajuan("Membaca isi teks " + berkasPdf.getName() + "...");
        new Thread(() -> {
            String galat = null;
            boolean galatToast = false;
            File berkasKerja = null;
            try {
                byte[] pdf = Files.readAllBytes(berkasPdf.toPath());
                // Kata sandi kosong dicoba dulu persis lama: PDF
                // berenkripsi tanpa kata sandi pengguna (hanya
                // pemilik) tetap terbuka untuk disunting. Sandi
                // yang benar-benar mengunci ditolak dengan pesan
                // lama; berkas rusak/bukan PDF dibedakan dari PDF
                // gambar yang memang tidak punya teks.
                java.util.List<String> perHalaman;
                try {
                    perHalaman = MesinBerkas.ekstrakTeksPdfPerHalaman(pdf, "");
                } catch (java.io.IOException e) {
                    // Sandi salah maupun pengaman rusak: pesan lama sama.
                    perHalaman = null;
                    galat = "PDF tidak bisa dibaca — berkasnya mungkin rusak atau berkunci kata sandi.";
                }
                if (perHalaman != null) {
                    if (perHalaman.isEmpty()) {
                        galat = "PDF tidak bisa dibaca — berkasnya mungkin rusak atau berkunci kata sandi.";
                    } else {
                        StringBuilder sb = new StringBuilder();
                        for (String halaman : perHalaman) {
                            if (halaman.isEmpty()) continue;
                            if (sb.length() > 0) sb.append('\n');
                            sb.append(halaman);
                        }
                        String teks = sb.toString();
                        if (teks.trim().isEmpty()) {
                            galat = "PDF ini tidak berisi teks yang bisa disunting — kemungkinan isinya gambar/pindaian, bukan teks.";
                        } else {
                            File folderSunting = new File(folderHasil(), "Sunting");
                            folderSunting.mkdirs();
                            berkasKerja = new File(folderSunting,
                                    judulDasar(berkasPdf.getName()) + ".txt");
                            Files.write(berkasKerja.toPath(),
                                    teks.getBytes(StandardCharsets.UTF_8));
                        }
                    }
                }
            } catch (Exception e) {
                galat = "Terjadi kesalahan saat membaca PDF ini.";
                galatToast = true;
            }
            final String galatAkhir = galat;
            final boolean toastAkhir = galatToast;
            final File kerjaAkhir = berkasKerja;
            runOnUiThread(() -> {
                if (hancur) return;
                tvKemajuan.setText("");
                if (galatAkhir != null || kerjaAkhir == null) {
                    if (toastAkhir) {
                        toast("Terjadi kesalahan saat membaca PDF ini.");
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("Belum Bisa Disunting")
                                .setMessage(galatAkhir == null
                                        ? "Terjadi kesalahan saat membaca PDF ini."
                                        : galatAkhir)
                                .setPositiveButton("Tutup", null)
                                .show();
                    }
                    return;
                }
                boolean sudahAda = false;
                for (Butir butir : daftarButir)
                    if (butir.berkas.getAbsolutePath()
                            .equals(kerjaAkhir.getAbsolutePath()))
                        sudahAda = true;
                if (!sudahAda) {
                    daftarButir.add(new Butir(kerjaAkhir, kerjaAkhir.getName()));
                    tampilkanButir();
                }
                toast("Teks dari " + berkasPdf.getName()
                        + " dibuka di PLA Teks. Setelah disimpan, kembali ke"
                        + " layar ini lalu ketuk Ubah ke PDF Sekarang untuk"
                        + " membuat ulang PDF-nya — berkas suntingannya sudah"
                        + " masuk daftar berkas.");
                Intent i = new Intent(this, TeksActivity.class);
                i.putExtra("path", kerjaAkhir.getAbsolutePath());
                startActivity(i);
            });
        }).start();
    }
}
