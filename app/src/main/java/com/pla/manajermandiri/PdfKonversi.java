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

/** Bagian PdfActivity: menjalankan konversi teks menjadi PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfActivity, bukan kelas tersendiri. */
abstract class PdfKonversi extends PdfBerkasPilihan {

    // ===== Konversi =====
    void mulaiUbah() {
        if (mengubah) return;
        if (daftarButir.isEmpty()) {
            toast("Pilih dulu berkas teksnya.");
            return;
        }
        if (batasi(prefInt("pdf_mode", "pdf_mode", 1), 0, 2) == 2) {
            EditText kolom = new EditText(this);
            kolom.setText(judulDasar(daftarButir.get(0).nama) + " Gabungan");
            kolom.setContentDescription("Nama dokumen gabungan");
            kolom.setSingleLine(true);
            new AlertDialog.Builder(this)
                    .setTitle("Nama Dokumen Gabungan")
                    .setMessage("Semua berkas akan digabung menjadi satu PDF"
                            + " dengan nama ini. Tiap berkas mulai di halaman"
                            + " baru dengan judul berkas sebagai kepala bagiannya.")
                    .setView(kolom)
                    .setPositiveButton("Gabung dan Ubah", (d, w) -> {
                        String nama = kolom.getText().toString().trim();
                        jalankanUbah(new ArrayList<>(daftarButir),
                                nama.isEmpty() ? "Dokumen Gabungan" : nama);
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        } else {
            jalankanUbah(new ArrayList<>(daftarButir), null);
        }
    }

    MesinPdf.Opsi bacaOpsi() {
        MesinPdf.Opsi o = new MesinPdf.Opsi();
        int kertas = batasi(prefInt("pdf_paper_size", "pdf_kertas", 0), 0, 2);
        o.ukuranKertas = kertas == 1 ? "Letter" : kertas == 2 ? "Legal/F4" : "A4";
        o.mendatar = prefBool("pdf_landscape", "pdf_rebah", false);
        int margin = batasi(prefInt("pdf_margin", "pdf_margin", 1), 0, 2);
        o.margin = margin == 0 ? "Kecil" : margin == 2 ? "Besar" : "Sedang";
        o.perataan = prefBool("pdf_justify", "pdf_rata", false) ? "Rata" : "Kiri";
        o.jenisHuruf = prefBool("pdf_mono_font", "pdf_mono", false) ? "Courier" : "Biasa";
        o.tebal = false;
        o.miring = false;
        o.ukuranHuruf = batasi(prefInt("pdf_font_size", "pdf_ukuran_huruf", 12), 9, 20);
        o.spasiBaris = batasi(prefInt("pdf_line_spacing", "pdf_spasi_baris", 140),
                100, 200) / 100.0;
        o.judulKepala = centangJudulKepala.isChecked();
        o.nomorHalaman = centangNomor.isChecked();
        o.tanggalKaki = centangTanggalKaki.isChecked();
        o.penulis = kolomPenulis.getText().toString().trim();
        o.tandaAir = kolomTandaAir.getText().toString().trim();
        o.kataSandi = kolomSandi.getText().toString();
        return o;
    }

    void jalankanUbah(List<Butir> sasaran, String namaGabungan) {
        if (mengubah || sasaran.isEmpty()) return;
        mengubah = true;
        btnUbah.setEnabled(false);
        final MesinPdf.Opsi opsiDasar = bacaOpsi();
        final boolean tanggalNama = centangTanggalNama.isChecked();
        new Thread(() -> {
            List<String> laporan = new ArrayList<>();
            List<Hasil> hasilBaru = new ArrayList<>();
            int berhasil = 0;
            try {
                File folder = folderHasil();
                if (namaGabungan != null) {
                    // Pengumuman sekali saja, persis lama.
                    runOnUiThread(() -> umumkan("Menggabungkan " + sasaran.size()
                            + " berkas menjadi satu PDF."));
                    List<MesinPdf.Dokumen> dokumen = new ArrayList<>();
                    for (int i = 0; i < sasaran.size(); i++) {
                        Butir butir = sasaran.get(i);
                        final int nomor = i + 1;
                        runOnUiThread(() -> kemajuan("Menyiapkan berkas " + nomor
                                + " dari " + sasaran.size() + ": " + butir.nama));
                        try {
                            dokumen.add(new MesinPdf.Dokumen(
                                    judulDasar(butir.nama), bacaTeks(butir.berkas)));
                        } catch (GalatPesan e) {
                            laporan.add("Dilewati: " + butir.nama + " — "
                                    + e.getMessage());
                        } catch (Throwable t) {
                            laporan.add("Dilewati: " + butir.nama
                                    + " — berkas tidak bisa dibaca.");
                        }
                    }
                    if (dokumen.isEmpty()) {
                        laporan.add("Tidak ada berkas yang bisa digabung.");
                    } else {
                        try {
                            MesinPdf.Opsi opsi = salinOpsi(opsiDasar);
                            opsi.judulDokumen = namaGabungan;
                            opsi.kepalaBagian = true;
                            File keluar = berkasHasil(folder, namaGabungan, tanggalNama);
                            int halaman = buatDanVerifikasi(dokumen, opsi, keluar);
                            daftarMediaStore(keluar);
                            hasilBaru.add(new Hasil(keluar, null, halaman));
                            berhasil = dokumen.size();
                            laporan.add("Berhasil: " + keluar.getName()
                                    + " — gabungan " + dokumen.size() + " berkas, "
                                    + halaman + " halaman.");
                        } catch (GalatPesan e) {
                            laporan.add("Tidak diubah: " + namaGabungan + " — "
                                    + e.getMessage());
                        } catch (Throwable t) {
                            laporan.add("Tidak diubah: " + namaGabungan
                                    + " — terjadi kesalahan tak terduga saat mengubah berkas ini.");
                        }
                    }
                } else {
                    for (int i = 0; i < sasaran.size(); i++) {
                        Butir butir = sasaran.get(i);
                        final int nomor = i + 1;
                        runOnUiThread(() -> kemajuan("Mengubah berkas " + nomor
                                + " dari " + sasaran.size() + ": " + butir.nama));
                        try {
                            String teks = bacaTeks(butir.berkas);
                            String judul = judulDasar(butir.nama);
                            MesinPdf.Opsi opsi = salinOpsi(opsiDasar);
                            opsi.judulDokumen = judul;
                            opsi.kepalaBagian = false;
                            File keluar = berkasHasil(folder, judul, tanggalNama);
                            int halaman = buatDanVerifikasi(
                                    Collections.singletonList(
                                            new MesinPdf.Dokumen(judul, teks)),
                                    opsi, keluar);
                            daftarMediaStore(keluar);
                            hasilBaru.add(new Hasil(keluar, butir.berkas, halaman));
                            berhasil++;
                            laporan.add("Berhasil: " + butir.nama + " menjadi "
                                    + keluar.getName() + " (" + halaman
                                    + " halaman).");
                        } catch (GalatPesan e) {
                            laporan.add("Tidak diubah: " + butir.nama + " — "
                                    + e.getMessage());
                        } catch (Throwable t) {
                            laporan.add("Tidak diubah: " + butir.nama
                                    + " — terjadi kesalahan tak terduga saat mengubah berkas ini.");
                        }
                    }
                }
            } finally {
                final int berhasilAkhir = berhasil;
                runOnUiThread(() -> {
                    mengubah = false;
                    btnUbah.setEnabled(true);
                    kolomSandi.setText("");
                    // Persis lama: tiap hasil masuk di urutan teratas,
                    // jadi berkas terakhir diubah tampil paling atas
                    // di Hasil Terakhir maupun Riwayat Hasil.
                    for (Hasil h : hasilBaru) {
                        daftarHasil.add(0, h);
                        tambahRiwayat(h);
                    }
                    tampilkanHasil();
                    tampilkanRiwayat();
                    String ringkasan = namaGabungan != null
                            ? (berhasilAkhir > 0
                                    ? "Selesai: dokumen gabungan terbuat dari "
                                            + berhasilAkhir + " berkas."
                                    : "Selesai: tidak ada berkas yang bisa digabung.")
                            : "Selesai: " + berhasilAkhir + " dari " + sasaran.size()
                                    + " berkas menjadi PDF.";
                    // kemajuan() sudah mengumumkan; jangan umumkan lagi.
                    kemajuan(ringkasan);
                    if (hancur) return;
                    if (berhasilAkhir > 0) Ui.nadaSelesai(this, Ui.NADA_PDF);
                    new AlertDialog.Builder(this)
                            .setTitle("Laporan Hasil")
                            .setMessage(String.join("\n", laporan))
                            .setPositiveButton("Tutup", null)
                            .show();
                });
            }
        }).start();
    }

    static MesinPdf.Opsi salinOpsi(MesinPdf.Opsi dari) {
        MesinPdf.Opsi o = new MesinPdf.Opsi();
        o.ukuranKertas = dari.ukuranKertas;
        o.mendatar = dari.mendatar;
        o.margin = dari.margin;
        o.perataan = dari.perataan;
        o.jenisHuruf = dari.jenisHuruf;
        o.tebal = dari.tebal;
        o.miring = dari.miring;
        o.ukuranHuruf = dari.ukuranHuruf;
        o.spasiBaris = dari.spasiBaris;
        o.judulKepala = dari.judulKepala;
        o.nomorHalaman = dari.nomorHalaman;
        o.tanggalKaki = dari.tanggalKaki;
        o.tanggalKakiTeks = dari.tanggalKakiTeks;
        o.penulis = dari.penulis;
        o.tandaAir = dari.tandaAir;
        o.kataSandi = dari.kataSandi;
        o.judulDokumen = dari.judulDokumen;
        o.kepalaBagian = dari.kepalaBagian;
        return o;
    }

    /**
     * Buat PDF, tulis, lalu verifikasi DARI BERKAS HASIL persis lama:
     * kepala "%PDF-" dan halaman dihitung dari PDF hasil (dibuka
     * dengan kata sandinya bila bersandi). Mengembalikan halaman.
     */
    int buatDanVerifikasi(List<MesinPdf.Dokumen> dokumen,
                                  MesinPdf.Opsi opsi, File keluar)
            throws GalatPesan {
        byte[] pdf;
        try {
            pdf = MesinPdf.buatPdf(dokumen, opsi);
        } catch (Throwable t) {
            throw new GalatPesan(
                    "Gagal membuat PDF — terjadi kesalahan tak terduga saat menyusun halaman.");
        }
        try {
            Files.write(keluar.toPath(), pdf);
        } catch (Exception e) {
            try { keluar.delete(); } catch (Exception ignored) {}
            throw new GalatPesan(
                    "Gagal menulis berkas PDF — penyimpanan mungkin penuh atau tidak bisa ditulis.");
        }
        byte[] hasil;
        try {
            hasil = Files.readAllBytes(keluar.toPath());
        } catch (Exception e) {
            throw new GalatPesan("Berkas hasil tidak terbaca.");
        }
        if (hasil.length < 5
                || !"%PDF-".equals(new String(hasil, 0, 5, StandardCharsets.US_ASCII)))
            throw new GalatPesan("Berkas hasil bukan PDF yang sah.");
        int halaman = MesinBerkas.jumlahHalamanPdf(hasil, opsi.kataSandi);
        if (halaman <= 0)
            throw new GalatPesan(
                    "PDF terbuat tetapi tidak bisa dibuka kembali untuk diperiksa.");
        return halaman;
    }

    /** Daftarkan PDF hasil ke MediaStore persis lama. */
    void daftarMediaStore(File berkasPdf) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues nilai = new ContentValues();
                nilai.put(MediaStore.Files.FileColumns.DISPLAY_NAME, berkasPdf.getName());
                nilai.put(MediaStore.Files.FileColumns.MIME_TYPE, "application/pdf");
                nilai.put(MediaStore.Files.FileColumns.RELATIVE_PATH,
                        "PlaProjects/TXT_ke_PDF");
                getContentResolver().insert(
                        MediaStore.Files.getContentUri("external"), nilai);
            }
            MediaScannerConnection.scanFile(this,
                    new String[]{berkasPdf.getAbsolutePath()},
                    new String[]{"application/pdf"}, null);
        } catch (Exception ignored) {}
    }

    static File folderHasil() {
        File folder = new File(Environment.getExternalStorageDirectory(),
                "PlaProjects/TXT_ke_PDF");
        folder.mkdirs();
        return folder;
    }

    /** Nama hasil dari judul asli; bentrok tidak menimpa diam-diam. */
    static File berkasHasil(File folder, String judul,
                                    boolean tanggalNama) {
        String bersih = judul.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (bersih.isEmpty()) bersih = "Dokumen";
        String tanggal = tanggalNama
                ? " " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date())
                : "";
        File tujuan = new File(folder, bersih + tanggal + ".pdf");
        if (!tujuan.exists()) return tujuan;
        return new File(folder, bersih + tanggal + " "
                + System.currentTimeMillis() + ".pdf");
    }

    /** Judul asal: nama tampilan tanpa akhiran, dari nama asli pengguna. */
    static String judulDasar(String namaTampil) {
        int titik = namaTampil.lastIndexOf('.');
        String dasar = titik > 0 ? namaTampil.substring(0, titik) : namaTampil;
        dasar = dasar.trim();
        return dasar.isEmpty() ? namaTampil : dasar;
    }

    static String bacaTeks(File berkas) throws GalatPesan {
        if (!berkas.exists())
            throw new GalatPesan("Berkas tidak ditemukan — mungkin sudah dipindah atau dihapus.");
        byte[] isi;
        try {
            isi = Files.readAllBytes(berkas.toPath());
        } catch (Exception e) {
            throw new GalatPesan("Berkas tidak bisa dibaca — periksa izin penyimpanan atau kondisi berkasnya.");
        }
        if (isi.length == 0)
            throw new GalatPesan("Berkas kosong — tidak ada teks untuk diubah menjadi PDF.");
        String teks = new String(isi, StandardCharsets.UTF_8);
        // Berkas teks lama sering Latin-1.
        if (teks.indexOf('\uFFFD') >= 0)
            teks = new String(isi, StandardCharsets.ISO_8859_1);
        if (teks.trim().isEmpty())
            throw new GalatPesan("Berkas kosong — tidak ada teks untuk diubah menjadi PDF.");
        return teks;
    }
}
