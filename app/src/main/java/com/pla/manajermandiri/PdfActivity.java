package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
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

/**
 * PLA TXT ke PDF — persis pla-Manager lama, nol pustaka: ubah berkas
 * teks menjadi PDF sungguhan memakai MesinPdf buatan sendiri. Bisa
 * satu berkas, banyak berkas jadi banyak PDF, atau banyak berkas
 * digabung jadi satu PDF. Hasil tersimpan di PlaProjects/TXT_ke_PDF.
 * Semua pilihan pengaturan tersimpan di prefs (kata sandi tidak).
 */
public class PdfActivity extends Activity {
    private static final int PILIH_TEKS = 40;
    private static final int PILIH_PDF = 41;

    private static final String[] NAMA_KERTAS = {"A4", "Letter", "Legal/F4"};
    private static final String[] NAMA_MARGIN = {"Sempit", "Sedang", "Lebar"};
    private static final String[] NAMA_MODE = {
            "Satu Berkas, Satu PDF",
            "Banyak Berkas, Banyak PDF",
            "Banyak Berkas Digabung Jadi Satu PDF"};

    private static final class Butir {
        final File berkas;
        final String nama;
        Butir(File berkas, String nama) { this.berkas = berkas; this.nama = nama; }
    }

    private static final class Hasil {
        final File berkas;
        final File sumber;
        final int halaman;
        Hasil(File berkas, File sumber, int halaman) {
            this.berkas = berkas; this.sumber = sumber; this.halaman = halaman;
        }
    }

    private static final class Riwayat {
        String nama, path, sumber;
        int halaman;
        long waktu;
    }

    private final List<Butir> daftarButir = new ArrayList<>();
    private final List<Hasil> daftarHasil = new ArrayList<>();
    private boolean mengubah = false;

    private LinearLayout wadahBerkas, wadahHasil, wadahRiwayat;
    private TextView tvKosongBerkas, tvKosongRiwayat, tvKemajuan;
    private Button btnMode, btnKertas, btnOrientasi, btnMargin, btnPerataan,
            btnJenisHuruf, btnUbah;
    private EditText kolomUkuran, kolomSpasi, kolomPenulis, kolomTandaAir,
            kolomSandi;
    private CheckBox centangJudulKepala, centangNomor, centangTanggalKaki,
            centangTanggalNama;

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
                NAMA_MODE, prefs().getInt("pdf_mode", 1), pilihan -> {
                    prefs().edit().putInt("pdf_mode", pilihan).apply();
                    segarkanLabelPengaturan();
                }));

        // Pengaturan selalu terbuka, persis lama.
        Ui.teks(this, isi, "Pengaturan Halaman dan Teks");
        btnKertas = Ui.tombol(this, isi, "", v -> dialogPilihan("Ukuran Kertas",
                NAMA_KERTAS, prefs().getInt("pdf_kertas", 0), pilihan -> {
                    prefs().edit().putInt("pdf_kertas", pilihan).apply();
                    segarkanLabelPengaturan();
                }));
        btnOrientasi = Ui.tombol(this, isi, "", v -> dialogPilihan("Orientasi",
                new String[]{"Tegak", "Rebah"},
                prefs().getBoolean("pdf_rebah", false) ? 1 : 0, pilihan -> {
                    prefs().edit().putBoolean("pdf_rebah", pilihan == 1).apply();
                    segarkanLabelPengaturan();
                }));
        btnMargin = Ui.tombol(this, isi, "", v -> dialogPilihan("Margin",
                NAMA_MARGIN, prefs().getInt("pdf_margin", 1), pilihan -> {
                    prefs().edit().putInt("pdf_margin", pilihan).apply();
                    segarkanLabelPengaturan();
                }));
        btnPerataan = Ui.tombol(this, isi, "", v -> dialogPilihan("Perataan Teks",
                new String[]{"Kiri", "Rata Kanan-Kiri"},
                prefs().getBoolean("pdf_rata", false) ? 1 : 0, pilihan -> {
                    prefs().edit().putBoolean("pdf_rata", pilihan == 1).apply();
                    segarkanLabelPengaturan();
                }));
        btnJenisHuruf = Ui.tombol(this, isi, "", v -> dialogPilihan("Jenis Huruf",
                new String[]{"Biasa", "Monospace (untuk kode)"},
                prefs().getBoolean("pdf_mono", false) ? 1 : 0, pilihan -> {
                    prefs().edit().putBoolean("pdf_mono", pilihan == 1).apply();
                    segarkanLabelPengaturan();
                }));

        kolomUkuran = Ui.kolom(this, isi, "Ukuran Huruf",
                String.valueOf(prefs().getInt("pdf_ukuran_huruf", 12)), "poin",
                nilai -> prefs().edit().putInt("pdf_ukuran_huruf",
                        (int) Math.round(Math.max(9, Math.min(20, nilai)))).apply());
        kolomSpasi = Ui.kolom(this, isi, "Spasi Baris",
                formatSpasi(prefs().getInt("pdf_spasi_baris", 140)), "kali",
                nilai -> prefs().edit().putInt("pdf_spasi_baris",
                        (int) Math.round(Math.max(100,
                                Math.min(200, nilai * 100)))).apply());

        centangJudulKepala = centangTersimpan(isi,
                "Judul Dokumen sebagai Kepala Halaman Pertama",
                "pdf_judul_kepala", true);
        centangNomor = centangTersimpan(isi,
                "Nomor Halaman di Kaki (Halaman X dari Y)",
                "pdf_nomor_halaman", true);
        centangTanggalKaki = centangTersimpan(isi,
                "Tanggal Pembuatan di Kaki Halaman",
                "pdf_tanggal_kaki", false);
        centangTanggalNama = centangTersimpan(isi,
                "Tambahkan Tanggal pada Nama Hasil",
                "pdf_tanggal_nama", false);

        kolomPenulis = kolomTeksTersimpan(isi,
                "Nama Penulis (untuk data PDF, boleh kosong)",
                "Nama penulis", "Nama penulis untuk data PDF", "pdf_penulis");
        kolomTandaAir = kolomTeksTersimpan(isi,
                "Tanda Air Teks (boleh kosong)",
                "Contoh: nama atau organisasi",
                "Teks tanda air, boleh kosong", "pdf_tanda_air");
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

        // Berkas yang dikirim dari halaman berkas.
        ArrayList<String> paths = getIntent().getStringArrayListExtra("paths");
        if (paths != null) {
            for (String p : paths) {
                File f = new File(p);
                if (f.isFile()) daftarButir.add(new Butir(f, f.getName()));
            }
        }
        String path = getIntent().getStringExtra("path");
        File berkasPdfSunting = null;
        if (path != null) {
            File f = new File(path);
            if (f.isFile() && path.toLowerCase(Locale.US).endsWith(".pdf")) {
                berkasPdfSunting = f;
            } else if (f.isFile()) {
                daftarButir.add(new Butir(f, f.getName()));
            }
        }

        segarkanLabelPengaturan();
        tampilkanButir();
        tampilkanHasil();
        tampilkanRiwayat();
        if (!daftarButir.isEmpty())
            umumkan(daftarButir.size() + " berkas siap diubah menjadi PDF.");
        if (berkasPdfSunting != null) suntingIsiPdf(berkasPdfSunting);
    }

    private SharedPreferences prefs() {
        return Ui.prefs(this);
    }

    private static String formatSpasi(int persen) {
        return String.format(new Locale("id", "ID"), "%.1f", persen / 100f);
    }

    private void segarkanLabelPengaturan() {
        SharedPreferences p = prefs();
        aturLabel(btnMode, "Mode Konversi: "
                + NAMA_MODE[batasi(p.getInt("pdf_mode", 1), 0, 2)]);
        aturLabel(btnKertas, "Ukuran Kertas: "
                + NAMA_KERTAS[batasi(p.getInt("pdf_kertas", 0), 0, 2)]);
        aturLabel(btnOrientasi, "Orientasi: "
                + (p.getBoolean("pdf_rebah", false) ? "Rebah" : "Tegak"));
        aturLabel(btnMargin, "Margin: "
                + NAMA_MARGIN[batasi(p.getInt("pdf_margin", 1), 0, 2)]);
        aturLabel(btnPerataan, "Perataan Teks: "
                + (p.getBoolean("pdf_rata", false) ? "Rata Kanan-Kiri" : "Kiri"));
        aturLabel(btnJenisHuruf, "Jenis Huruf: "
                + (p.getBoolean("pdf_mono", false)
                        ? "Monospace (untuk kode)" : "Biasa"));
    }

    private static void aturLabel(Button tombol, String label) {
        tombol.setText(label);
        tombol.setContentDescription(label);
    }

    private static int batasi(int nilai, int min, int maks) {
        return Math.max(min, Math.min(maks, nilai));
    }

    private void dialogPilihan(String judul, String[] pilihan, int kini,
                               java.util.function.IntConsumer dipilih) {
        new AlertDialog.Builder(this)
                .setTitle(judul)
                .setSingleChoiceItems(pilihan, batasi(kini, 0, pilihan.length - 1),
                        (d, yang) -> { dipilih.accept(yang); d.dismiss(); })
                .setNegativeButton("Batal", null)
                .show();
    }

    private CheckBox centangTersimpan(LinearLayout wadah, String label,
                                      String kunci, boolean bawaan) {
        CheckBox centang = Ui.centang(this, wadah, label);
        centang.setChecked(prefs().getBoolean(kunci, bawaan));
        centang.setOnCheckedChangeListener((v, nyala) -> {
            v.setContentDescription(label + (nyala
                    ? ", tercentang" : ", tidak tercentang"));
            prefs().edit().putBoolean(kunci, nyala).apply();
        });
        centang.setContentDescription(label + (centang.isChecked()
                ? ", tercentang" : ", tidak tercentang"));
        return centang;
    }

    private EditText kolomTeksTersimpan(LinearLayout wadah, String label,
                                        String petunjuk, String deskripsi,
                                        String kunci) {
        Ui.teks(this, wadah, label);
        EditText kolom = new EditText(this);
        kolom.setHint(petunjuk);
        kolom.setContentDescription(deskripsi);
        kolom.setSingleLine(true);
        kolom.setText(prefs().getString(kunci, ""));
        kolom.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) {
                prefs().edit().putString(kunci, s.toString().trim()).apply();
            }
        });
        wadah.addView(kolom);
        return kolom;
    }

    // ===== Daftar berkas =====
    private void tampilkanButir() {
        wadahBerkas.removeAllViews();
        tvKosongBerkas.setVisibility(
                daftarButir.isEmpty() ? android.view.View.VISIBLE
                        : android.view.View.GONE);
        for (int i = 0; i < daftarButir.size(); i++) {
            final int indeks = i;
            Butir butir = daftarButir.get(i);
            Button tombol = Ui.tombol(this, wadahBerkas,
                    (i + 1) + ". " + butir.nama,
                    v -> dialogButir(indeks));
            tombol.setContentDescription(butir.nama
                    + ". Ketuk untuk pilihan: sunting di PLA Teks, ubah berkas"
                    + " ini saja, geser urutan, atau keluarkan dari daftar.");
        }
    }

    private void dialogButir(int indeks) {
        if (indeks < 0 || indeks >= daftarButir.size()) return;
        Butir butir = daftarButir.get(indeks);
        List<String> pilihan = new ArrayList<>();
        pilihan.add("Sunting di PLA Teks");
        pilihan.add("Ubah Berkas Ini Saja ke PDF");
        if (indeks > 0) pilihan.add("Geser ke Atas");
        if (indeks < daftarButir.size() - 1) pilihan.add("Geser ke Bawah");
        pilihan.add("Keluarkan dari Daftar");
        new AlertDialog.Builder(this)
                .setTitle(butir.nama)
                .setItems(pilihan.toArray(new String[0]), (d, yang) -> {
                    switch (pilihan.get(yang)) {
                        case "Sunting di PLA Teks": {
                            Intent i = new Intent(this, TeksActivity.class);
                            i.putExtra("path", butir.berkas.getAbsolutePath());
                            startActivity(i);
                            break;
                        }
                        case "Ubah Berkas Ini Saja ke PDF":
                            jalankanUbah(Collections.singletonList(butir), null);
                            break;
                        case "Geser ke Atas":
                            Collections.swap(daftarButir, indeks, indeks - 1);
                            tampilkanButir();
                            break;
                        case "Geser ke Bawah":
                            Collections.swap(daftarButir, indeks, indeks + 1);
                            tampilkanButir();
                            break;
                        case "Keluarkan dari Daftar":
                            daftarButir.remove(indeks);
                            tampilkanButir();
                            break;
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == PILIH_TEKS) {
            List<Uri> daftarUri = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    daftarUri.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                daftarUri.add(data.getData());
            }
            if (daftarUri.isEmpty()) return;
            new Thread(() -> {
                List<Butir> baru = new ArrayList<>();
                for (Uri uri : daftarUri) {
                    Butir butir = salinUriKeCache(uri);
                    if (butir != null) baru.add(butir);
                }
                runOnUiThread(() -> {
                    daftarButir.addAll(baru);
                    tampilkanButir();
                    umumkan("Ditambahkan " + baru.size() + " berkas. Total "
                            + daftarButir.size() + " berkas siap diubah.");
                });
            }).start();
        } else if (req == PILIH_PDF && data.getData() != null) {
            Uri uri = data.getData();
            new Thread(() -> {
                Butir butir = salinUriKeCache(uri);
                runOnUiThread(() -> {
                    if (butir == null) toast("Berkas PDF tidak bisa dibaca.");
                    else suntingIsiPdf(butir.berkas);
                });
            }).start();
        }
    }

    private Butir salinUriKeCache(Uri uri) {
        try {
            String nama = namaTampil(uri);
            if (nama == null || nama.isEmpty())
                nama = "teks_" + System.currentTimeMillis() + ".txt";
            String aman = nama.replaceAll("[\\\\/:*?\"<>|]", "_");
            File tujuan = new File(getCacheDir(), "txtpdf_" + aman);
            try (InputStream masuk = getContentResolver().openInputStream(uri);
                 OutputStream keluar = new FileOutputStream(tujuan)) {
                if (masuk == null) return null;
                byte[] buf = new byte[8192];
                int n;
                while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
            }
            return new Butir(tujuan, nama);
        } catch (Exception e) {
            return null;
        }
    }

    private String namaTampil(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {}
        return null;
    }

    // ===== Konversi =====
    private void mulaiUbah() {
        if (mengubah) return;
        if (daftarButir.isEmpty()) {
            toast("Pilih dulu berkas teksnya.");
            return;
        }
        if (prefs().getInt("pdf_mode", 1) == 2) {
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

    private MesinPdf.Opsi bacaOpsi() {
        SharedPreferences p = prefs();
        MesinPdf.Opsi o = new MesinPdf.Opsi();
        int kertas = batasi(p.getInt("pdf_kertas", 0), 0, 2);
        o.ukuranKertas = kertas == 1 ? "Letter" : kertas == 2 ? "Legal" : "A4";
        o.mendatar = p.getBoolean("pdf_rebah", false);
        int margin = batasi(p.getInt("pdf_margin", 1), 0, 2);
        o.margin = margin == 0 ? "Kecil" : margin == 2 ? "Besar" : "Sedang";
        o.perataan = p.getBoolean("pdf_rata", false) ? "Rata" : "Kiri";
        o.jenisHuruf = p.getBoolean("pdf_mono", false) ? "Courier" : "Biasa";
        o.tebal = false;
        o.miring = false;
        o.ukuranHuruf = Math.max(9, Math.min(20, Ui.nilai(kolomUkuran, 12)));
        o.spasiBaris = Math.max(1.0, Math.min(2.0, Ui.nilai(kolomSpasi, 1.4)));
        o.judulKepala = centangJudulKepala.isChecked();
        o.nomorHalaman = centangNomor.isChecked();
        o.tanggalKaki = centangTanggalKaki.isChecked();
        o.penulis = kolomPenulis.getText().toString().trim();
        o.tandaAir = kolomTandaAir.getText().toString().trim();
        o.kataSandi = kolomSandi.getText().toString();
        return o;
    }

    private void jalankanUbah(List<Butir> sasaran, String namaGabungan) {
        if (mengubah || sasaran.isEmpty()) return;
        mengubah = true;
        btnUbah.setEnabled(false);
        MesinPdf.Opsi opsi = bacaOpsi();
        boolean tanggalNama = centangTanggalNama.isChecked();
        new Thread(() -> {
            List<String> laporan = new ArrayList<>();
            List<Hasil> hasilBaru = new ArrayList<>();
            int berhasil = 0;
            try {
                File folder = folderHasil();
                if (namaGabungan != null) {
                    runOnUiThread(() -> {
                        kemajuan("Menggabungkan " + sasaran.size()
                                + " berkas menjadi satu PDF.");
                        umumkan("Menggabungkan " + sasaran.size()
                                + " berkas menjadi satu PDF.");
                    });
                    List<MesinPdf.Dokumen> dokumen = new ArrayList<>();
                    for (int i = 0; i < sasaran.size(); i++) {
                        Butir butir = sasaran.get(i);
                        final int nomor = i + 1;
                        runOnUiThread(() -> kemajuan("Menyiapkan berkas " + nomor
                                + " dari " + sasaran.size() + ": " + butir.nama));
                        try {
                            dokumen.add(new MesinPdf.Dokumen(
                                    judulDasar(butir.nama), bacaTeks(butir.berkas)));
                        } catch (Exception e) {
                            laporan.add("Dilewati: " + butir.nama + " — "
                                    + e.getMessage());
                        }
                    }
                    if (dokumen.isEmpty()) {
                        laporan.add("Tidak ada berkas yang bisa digabung.");
                    } else {
                        int halaman = MesinPdf.hitungHalaman(dokumen, opsi);
                        byte[] pdf = MesinPdf.buatPdf(dokumen, opsi);
                        File keluar = berkasHasil(folder, namaGabungan, tanggalNama);
                        Files.write(keluar.toPath(), pdf);
                        hasilBaru.add(new Hasil(keluar, null, halaman));
                        berhasil = dokumen.size();
                        laporan.add("Berhasil: " + keluar.getName()
                                + " — gabungan " + dokumen.size() + " berkas, "
                                + halaman + " halaman.");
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
                            List<MesinPdf.Dokumen> satu =
                                    Collections.singletonList(
                                            new MesinPdf.Dokumen(judul, teks));
                            int halaman = MesinPdf.hitungHalaman(satu, opsi);
                            byte[] pdf = MesinPdf.buatPdfSatu(judul, teks, opsi);
                            File keluar = berkasHasil(folder, judul, tanggalNama);
                            Files.write(keluar.toPath(), pdf);
                            hasilBaru.add(new Hasil(keluar, butir.berkas, halaman));
                            berhasil++;
                            laporan.add("Berhasil: " + butir.nama + " menjadi "
                                    + keluar.getName() + " (" + halaman
                                    + " halaman).");
                        } catch (Exception e) {
                            laporan.add("Tidak diubah: " + butir.nama + " — "
                                    + e.getMessage());
                        }
                    }
                }
            } catch (Exception e) {
                laporan.add("Tidak diubah: " + e.getMessage());
            }
            final int berhasilAkhir = berhasil;
            runOnUiThread(() -> {
                mengubah = false;
                btnUbah.setEnabled(true);
                kolomSandi.setText("");
                for (int i = hasilBaru.size() - 1; i >= 0; i--) {
                    Hasil h = hasilBaru.get(i);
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
                kemajuan(ringkasan);
                umumkan(ringkasan);
                if (berhasilAkhir > 0) Ui.nadaSelesai(this);
                new AlertDialog.Builder(this)
                        .setTitle("Laporan Hasil")
                        .setMessage(String.join("\n", laporan))
                        .setPositiveButton("Tutup", null)
                        .show();
            });
        }).start();
    }

    private static File folderHasil() throws Exception {
        File folder = new File(Environment.getExternalStorageDirectory(),
                "PlaProjects/TXT_ke_PDF");
        if (!folder.isDirectory() && !folder.mkdirs())
            throw new Exception("folder PlaProjects/TXT_ke_PDF tidak bisa dibuat.");
        return folder;
    }

    /** Nama hasil dari judul asli; bentrok tidak menimpa diam-diam. */
    private static File berkasHasil(File folder, String judul,
                                    boolean tanggalNama) {
        String bersih = judul.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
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
    private static String judulDasar(String namaTampil) {
        int titik = namaTampil.lastIndexOf('.');
        String dasar = titik > 0 ? namaTampil.substring(0, titik) : namaTampil;
        dasar = dasar.trim();
        return dasar.isEmpty() ? namaTampil : dasar;
    }

    private static String bacaTeks(File berkas) throws Exception {
        if (!berkas.isFile())
            throw new Exception("Berkas tidak ditemukan — mungkin sudah dipindah atau dihapus.");
        byte[] isi;
        try {
            isi = Files.readAllBytes(berkas.toPath());
        } catch (Exception e) {
            throw new Exception("Berkas tidak bisa dibaca — periksa izin penyimpanan atau kondisi berkasnya.");
        }
        if (isi.length == 0)
            throw new Exception("Berkas kosong — tidak ada teks untuk diubah menjadi PDF.");
        String teks = new String(isi, StandardCharsets.UTF_8);
        // Berkas teks lama sering Latin-1.
        if (teks.indexOf('\uFFFD') >= 0)
            teks = new String(isi, StandardCharsets.ISO_8859_1);
        if (teks.trim().isEmpty())
            throw new Exception("Berkas kosong — tidak ada teks untuk diubah menjadi PDF.");
        return teks;
    }

    // ===== Hasil & riwayat =====
    private void tampilkanHasil() {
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

    private List<Riwayat> bacaRiwayat() {
        List<Riwayat> hasil = new ArrayList<>();
        String mentah = prefs().getString("pdf_riwayat_hasil", "");
        if (mentah != null) {
            for (String baris : mentah.split("\n")) {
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

    private void tambahRiwayat(Hasil h) {
        List<Riwayat> daftar = bacaRiwayat();
        Riwayat r = new Riwayat();
        r.nama = h.berkas.getName();
        r.path = h.berkas.getAbsolutePath();
        r.sumber = h.sumber == null ? null : h.sumber.getAbsolutePath();
        r.halaman = h.halaman;
        r.waktu = System.currentTimeMillis();
        daftar.add(0, r);
        while (daftar.size() > 50) daftar.remove(daftar.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (Riwayat satu : daftar) {
            sb.append(amanTab(satu.nama)).append('\t')
                    .append(amanTab(satu.path)).append('\t')
                    .append(satu.sumber == null ? "" : amanTab(satu.sumber))
                    .append('\t').append(satu.halaman)
                    .append('\t').append(satu.waktu).append('\n');
        }
        prefs().edit().putString("pdf_riwayat_hasil", sb.toString()).apply();
    }

    private static String amanTab(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    private void tampilkanRiwayat() {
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

    private void dialogTindakanPdf(File berkasPdf, File sumber) {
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

    private void bagikan(File berkasPdf) {
        new Thread(() -> {
            Uri uri = PdfReaderActivity.uriKonten(this, berkasPdf);
            runOnUiThread(() -> {
                try {
                    Intent kirim = new Intent(Intent.ACTION_SEND);
                    kirim.setType("application/pdf");
                    kirim.putExtra(Intent.EXTRA_STREAM, uri);
                    kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(kirim, "Bagikan"));
                } catch (Exception e) {
                    toast("Tidak ada aplikasi untuk membagikan PDF ini.");
                }
            });
        }).start();
    }

    private void bukaDiAplikasiLain(File berkasPdf) {
        new Thread(() -> {
            Uri uri = PdfReaderActivity.uriKonten(this, berkasPdf);
            runOnUiThread(() -> {
                try {
                    Intent buka = new Intent(Intent.ACTION_VIEW);
                    buka.setDataAndType(uri, "application/pdf");
                    buka.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(buka, "Buka PDF dengan"));
                } catch (Exception e) {
                    toast("Tidak ada aplikasi pembaca PDF lain di HP ini.");
                }
            });
        }).start();
    }

    // ===== Sunting isi PDF: ekstrak teks, sunting di PLA Teks, buat ulang =====
    private void suntingIsiPdf(File berkasPdf) {
        kemajuan("Membaca isi teks " + berkasPdf.getName() + "...");
        new Thread(() -> {
            String teks = null;
            String galat = null;
            File berkasKerja = null;
            try {
                byte[] pdf = Files.readAllBytes(berkasPdf.toPath());
                String mentah = new String(pdf, StandardCharsets.ISO_8859_1);
                if (mentah.contains("/Encrypt")) {
                    galat = "PDF ini terkunci kata sandi, teksnya tidak bisa"
                            + " diambil untuk disunting.";
                } else {
                    String hasil = MesinBerkas.ekstrakTeksPdf(pdf);
                    StringBuilder bersih = new StringBuilder();
                    for (String baris : hasil.split("\n")) {
                        if (baris.trim().matches("Halaman \\d+ dari \\d+"))
                            continue;
                        bersih.append(baris).append('\n');
                    }
                    teks = bersih.toString().trim();
                    if (teks.isEmpty()) {
                        galat = "Tidak ada teks yang bisa diambil dari PDF ini"
                                + " — kemungkinan isinya gambar atau hasil"
                                + " pindaian (scan).";
                    } else {
                        File folderSunting = new File(folderHasil(), "Sunting");
                        folderSunting.mkdirs();
                        berkasKerja = new File(folderSunting,
                                judulDasar(berkasPdf.getName()) + ".txt");
                        Files.write(berkasKerja.toPath(),
                                teks.getBytes(StandardCharsets.UTF_8));
                    }
                }
            } catch (Exception e) {
                galat = "Terjadi kesalahan saat membaca PDF ini.";
            }
            final String galatAkhir = galat;
            final File kerjaAkhir = berkasKerja;
            runOnUiThread(() -> {
                kemajuan("");
                if (galatAkhir != null || kerjaAkhir == null) {
                    new AlertDialog.Builder(this)
                            .setTitle("Belum Bisa Disunting")
                            .setMessage(galatAkhir == null
                                    ? "Terjadi kesalahan saat membaca PDF ini."
                                    : galatAkhir)
                            .setPositiveButton("Tutup", null)
                            .show();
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

    // ===== Utilitas =====
    private void kemajuan(String pesan) {
        tvKemajuan.setText(pesan);
        if (!pesan.isEmpty()) umumkan(pesan);
    }

    private void umumkan(String pesan) {
        try { tvKemajuan.announceForAccessibility(pesan); }
        catch (Exception ignored) {}
    }

    private void toast(String pesan) {
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }
}
