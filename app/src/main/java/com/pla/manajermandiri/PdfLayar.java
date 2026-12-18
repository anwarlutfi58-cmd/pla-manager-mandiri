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

/** Bagian PdfActivity: daur hidup dan bangun layar PLA TXT ke PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfActivity, bukan kelas tersendiri. */
abstract class PdfLayar extends PdfDasar {

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "PLA TXT ke PDF");
        Ui.teks(this, isi, "Ubah berkas teks menjadi PDF sungguhan — bisa banyak"
                + " sekaligus, atau digabung jadi satu PDF untuk tugas kuliah"
                + " dan dokumen kerja. Hasil tersimpan di folder"
                + " PlaProjects/TXT_ke_PDF.");

        Button btnPilih = Ui.tombol(this, isi, "Pilih Berkas Teks (Bisa Banyak)",
                v -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.setType("*/*");
                    i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                            "text/*", "application/json", "application/xml"});
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, PILIH_TEKS);
                });
        btnPilih.setContentDescription("Pilih berkas teks, bisa banyak sekaligus");

        Ui.teks(this, isi, "Berkas yang Akan Diubah");
        tvKosongBerkas = Ui.teks(this, isi, "Belum ada berkas dipilih.");
        wadahBerkas = new LinearLayout(this);
        wadahBerkas.setOrientation(LinearLayout.VERTICAL);
        isi.addView(wadahBerkas);

        btnMode = Ui.tombol(this, isi, "", v -> dialogPilihan("Mode Konversi",
                NAMA_MODE, prefInt("pdf_mode", "pdf_mode", 1), pilihan -> {
                    prefs().edit().putInt("pdf_mode", pilihan).apply();
                    segarkanLabelPengaturan();
                }));

        // Pengaturan selalu terbuka, persis lama.
        Ui.teks(this, isi, "Pengaturan Halaman dan Teks");
        btnKertas = Ui.tombol(this, isi, "", v -> dialogPilihan("Ukuran Kertas",
                NAMA_KERTAS, prefInt("pdf_paper_size", "pdf_kertas", 0), pilihan -> {
                    prefs().edit().putInt("pdf_paper_size", pilihan).apply();
                    segarkanLabelPengaturan();
                }));
        btnOrientasi = Ui.tombol(this, isi, "", v -> dialogPilihan("Orientasi",
                new String[]{"Tegak", "Rebah"},
                prefBool("pdf_landscape", "pdf_rebah", false) ? 1 : 0, pilihan -> {
                    prefs().edit().putBoolean("pdf_landscape", pilihan == 1).apply();
                    segarkanLabelPengaturan();
                }));
        btnMargin = Ui.tombol(this, isi, "", v -> dialogPilihan("Margin",
                NAMA_MARGIN, prefInt("pdf_margin", "pdf_margin", 1), pilihan -> {
                    prefs().edit().putInt("pdf_margin", pilihan).apply();
                    segarkanLabelPengaturan();
                }));
        btnPerataan = Ui.tombol(this, isi, "", v -> dialogPilihan("Perataan Teks",
                new String[]{"Kiri", "Rata Kanan-Kiri"},
                prefBool("pdf_justify", "pdf_rata", false) ? 1 : 0, pilihan -> {
                    prefs().edit().putBoolean("pdf_justify", pilihan == 1).apply();
                    segarkanLabelPengaturan();
                }));
        btnJenisHuruf = Ui.tombol(this, isi, "", v -> dialogPilihan("Jenis Huruf",
                new String[]{"Biasa", "Monospace (untuk kode)"},
                prefBool("pdf_mono_font", "pdf_mono", false) ? 1 : 0, pilihan -> {
                    prefs().edit().putBoolean("pdf_mono_font", pilihan == 1).apply();
                    segarkanLabelPengaturan();
                }));

        // Penggeser persis lama: ukuran huruf 9..20 poin (max 11,
        // awal 12), spasi baris 1,0..2,0 kali (max 10, awal 1,4).
        tvUkuranHuruf = Ui.teks(this, isi, "Ukuran Huruf: 12 poin");
        seekUkuran = new SeekBar(this);
        seekUkuran.setMax(11);
        seekUkuran.setProgress(batasi(
                prefInt("pdf_font_size", "pdf_ukuran_huruf", 12), 9, 20) - 9);
        seekUkuran.setContentDescription("Ukuran huruf PDF");
        WarnaAksen.terapkan(this, seekUkuran);
        seekUkuran.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int nilai, boolean dariPengguna) {
                prefs().edit().putInt("pdf_font_size", nilai + 9).apply();
                segarkanLabelPengaturan();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        isi.addView(seekUkuran);

        tvSpasiBaris = Ui.teks(this, isi, "Spasi Baris: 1,4 kali");
        seekSpasi = new SeekBar(this);
        seekSpasi.setMax(10);
        seekSpasi.setProgress((batasi(
                prefInt("pdf_line_spacing", "pdf_spasi_baris", 140), 100, 200) - 100) / 10);
        seekSpasi.setContentDescription("Spasi baris PDF");
        WarnaAksen.terapkan(this, seekSpasi);
        seekSpasi.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int nilai, boolean dariPengguna) {
                prefs().edit().putInt("pdf_line_spacing", 100 + nilai * 10).apply();
                segarkanLabelPengaturan();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        isi.addView(seekSpasi);

        centangJudulKepala = centangTersimpan(isi,
                "Judul Dokumen sebagai Kepala Halaman Pertama",
                "pdf_show_title", "pdf_judul_kepala", true);
        centangNomor = centangTersimpan(isi,
                "Nomor Halaman di Kaki (Halaman X dari Y)",
                "pdf_page_numbers", "pdf_nomor_halaman", true);
        centangTanggalKaki = centangTersimpan(isi,
                "Tanggal Pembuatan di Kaki Halaman",
                "pdf_show_date", "pdf_tanggal_kaki", false);
        centangTanggalNama = centangTersimpan(isi,
                "Tambahkan Tanggal pada Nama Hasil",
                "pdf_name_with_date", "pdf_tanggal_nama", false);

        kolomPenulis = kolomTeksTersimpan(isi,
                "Nama Penulis (untuk data PDF, boleh kosong)",
                "Nama penulis", "Nama penulis untuk data PDF",
                "pdf_author", "pdf_penulis");
        kolomTandaAir = kolomTeksTersimpan(isi,
                "Tanda Air Teks (boleh kosong)",
                "Contoh: nama atau organisasi",
                "Teks tanda air, boleh kosong",
                "pdf_watermark", "pdf_tanda_air");
        Ui.teks(this, isi, "Kata Sandi PDF (boleh kosong, tidak disimpan)");
        kolomSandi = new EditText(this);
        kolomSandi.setHint("Kata sandi untuk membuka PDF hasil");
        kolomSandi.setContentDescription(
                "Kata sandi PDF hasil, boleh kosong, tidak disimpan");
        kolomSandi.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        kolomSandi.setSingleLine(true);
        isi.addView(kolomSandi);

        btnUbah = Ui.tombol(this, isi, "Ubah ke PDF Sekarang",
                v -> mulaiUbah());
        btnUbah.setContentDescription("Ubah ke PDF sekarang");
        tvKemajuan = Ui.teks(this, isi, "");

        Ui.teks(this, isi, "Hasil Terakhir");
        wadahHasil = new LinearLayout(this);
        wadahHasil.setOrientation(LinearLayout.VERTICAL);
        isi.addView(wadahHasil);

        Ui.teks(this, isi, "Riwayat Hasil");
        tvKosongRiwayat = Ui.teks(this, isi,
                "Belum ada riwayat. PDF yang dibuat fitur ini akan tercatat di sini.");
        wadahRiwayat = new LinearLayout(this);
        wadahRiwayat.setOrientation(LinearLayout.VERTICAL);
        isi.addView(wadahRiwayat);

        Ui.teks(this, isi, "Sunting PDF Hasil");
        Ui.teks(this, isi, "Pilih PDF yang dibuat fitur ini untuk menyunting isi"
                + " teksnya. Teksnya akan dibuka di PLA Teks; setelah disimpan,"
                + " buat ulang PDF-nya dari daftar berkas di atas. Yang"
                + " disunting adalah isi teksnya — tata letak PDF dibuat ulang"
                + " mengikuti teks hasil suntingan.");
        Button btnPilihPdf = Ui.tombol(this, isi,
                "Pilih PDF untuk Disunting Teksnya", v -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.setType("application/pdf");
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(i, PILIH_PDF);
                });
        btnPilihPdf.setContentDescription("Pilih PDF untuk disunting teksnya");

        Button btnKembali = Ui.tombol(this, isi, "Kembali", v -> finish());
        btnKembali.setContentDescription("Kembali");

        setContentView(Ui.layar(this, isi));

        // Berkas yang dikirim dari halaman berkas: hanya extra
        // "paths" persis lama (menu satu berkas pun mengirim paths).
        ArrayList<String> paths = getIntent().getStringArrayListExtra("paths");
        if (paths != null) {
            for (String p : paths) {
                File f = new File(p);
                if (f.isFile()) daftarButir.add(new Butir(f, f.getName()));
            }
        }

        segarkanLabelPengaturan();
        tampilkanButir();
        tampilkanHasil();
        tampilkanRiwayat();
        if (!daftarButir.isEmpty())
            umumkan(daftarButir.size() + " berkas siap diubah menjadi PDF.");
    }

    protected void onDestroy() {
        hancur = true;
        super.onDestroy();
    }
}
