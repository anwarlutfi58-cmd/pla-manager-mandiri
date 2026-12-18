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
    private TextView tvUkuranHuruf, tvSpasiBaris;
    private SeekBar seekUkuran, seekSpasi;
    private EditText kolomPenulis, kolomTandaAir, kolomSandi;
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

    private SharedPreferences prefs() {
        return Ui.prefs(this);
    }

    // Kunci pengaturan persis lama; kunci mandiri sebelumnya dibaca
    // sebagai cadangan supaya pengaturan pengguna tidak hilang.
    private int prefInt(String kunci, String kunciLamaMandiri, int bawaan) {
        SharedPreferences p = prefs();
        if (p.contains(kunci)) return p.getInt(kunci, bawaan);
        return p.getInt(kunciLamaMandiri, bawaan);
    }
    private boolean prefBool(String kunci, String kunciLamaMandiri, boolean bawaan) {
        SharedPreferences p = prefs();
        if (p.contains(kunci)) return p.getBoolean(kunci, bawaan);
        return p.getBoolean(kunciLamaMandiri, bawaan);
    }
    private String prefTeks(String kunci, String kunciLamaMandiri) {
        SharedPreferences p = prefs();
        String v = p.getString(kunci, null);
        if (v != null) return v;
        v = p.getString(kunciLamaMandiri, "");
        return v == null ? "" : v;
    }

    private static String formatSpasi(int persen) {
        return String.format(new Locale("id", "ID"), "%.1f", persen / 100f);
    }

    private void segarkanLabelPengaturan() {
        aturLabel(btnMode, "Mode Konversi: "
                + NAMA_MODE[batasi(prefInt("pdf_mode", "pdf_mode", 1), 0, 2)]);
        aturLabel(btnKertas, "Ukuran Kertas: "
                + NAMA_KERTAS[batasi(prefInt("pdf_paper_size", "pdf_kertas", 0), 0, 2)]);
        aturLabel(btnOrientasi, "Orientasi: "
                + (prefBool("pdf_landscape", "pdf_rebah", false) ? "Rebah" : "Tegak"));
        aturLabel(btnMargin, "Margin: "
                + NAMA_MARGIN[batasi(prefInt("pdf_margin", "pdf_margin", 1), 0, 2)]);
        aturLabel(btnPerataan, "Perataan Teks: "
                + (prefBool("pdf_justify", "pdf_rata", false) ? "Rata Kanan-Kiri" : "Kiri"));
        aturLabel(btnJenisHuruf, "Jenis Huruf: "
                + (prefBool("pdf_mono_font", "pdf_mono", false)
                        ? "Monospace (untuk kode)" : "Biasa"));
        int ukuran = batasi(prefInt("pdf_font_size", "pdf_ukuran_huruf", 12), 9, 20);
        tvUkuranHuruf.setText("Ukuran Huruf: " + ukuran + " poin");
        seekUkuran.setContentDescription("Ukuran huruf PDF, " + ukuran + " poin");
        int spasi = batasi(prefInt("pdf_line_spacing", "pdf_spasi_baris", 140), 100, 200);
        tvSpasiBaris.setText("Spasi Baris: " + formatSpasi(spasi) + " kali");
        seekSpasi.setContentDescription(
                "Spasi baris PDF, " + formatSpasi(spasi) + " kali");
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
                                      String kunci, String kunciLamaMandiri,
                                      boolean bawaan) {
        CheckBox centang = Ui.centang(this, wadah, label);
        // Label persis lama; keadaan tercentang diumumkan TalkBack
        // sendiri, tidak ditulis ulang di deskripsi (anti dobel).
        centang.setContentDescription(label);
        centang.setChecked(prefBool(kunci, kunciLamaMandiri, bawaan));
        centang.setOnCheckedChangeListener((v, nyala) -> {
            v.setContentDescription(label);
            prefs().edit().putBoolean(kunci, nyala).apply();
        });
        return centang;
    }

    private EditText kolomTeksTersimpan(LinearLayout wadah, String label,
                                        String petunjuk, String deskripsi,
                                        String kunci, String kunciLamaMandiri) {
        Ui.teks(this, wadah, label);
        EditText kolom = new EditText(this);
        kolom.setHint(petunjuk);
        kolom.setContentDescription(deskripsi);
        kolom.setSingleLine(true);
        kolom.setText(prefTeks(kunci, kunciLamaMandiri));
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

    /** Galat dengan pesan Bahasa Indonesia persis lama. */
    private static final class GalatPesan extends Exception {
        GalatPesan(String pesan) { super(pesan); }
    }

    private void jalankanUbah(List<Butir> sasaran, String namaGabungan) {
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
                    // kemajuan() sudah mengumumkan; jangan umumkan lagi.
                    kemajuan(ringkasan);
                    if (berhasilAkhir > 0) Ui.nadaSelesai(this);
                    new AlertDialog.Builder(this)
                            .setTitle("Laporan Hasil")
                            .setMessage(String.join("\n", laporan))
                            .setPositiveButton("Tutup", null)
                            .show();
                });
            }
        }).start();
    }

    private static MesinPdf.Opsi salinOpsi(MesinPdf.Opsi dari) {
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
    private int buatDanVerifikasi(List<MesinPdf.Dokumen> dokumen,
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
    private void daftarMediaStore(File berkasPdf) {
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

    private static File folderHasil() {
        File folder = new File(Environment.getExternalStorageDirectory(),
                "PlaProjects/TXT_ke_PDF");
        folder.mkdirs();
        return folder;
    }

    /** Nama hasil dari judul asli; bentrok tidak menimpa diam-diam. */
    private static File berkasHasil(File folder, String judul,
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
    private static String judulDasar(String namaTampil) {
        int titik = namaTampil.lastIndexOf('.');
        String dasar = titik > 0 ? namaTampil.substring(0, titik) : namaTampil;
        dasar = dasar.trim();
        return dasar.isEmpty() ? namaTampil : dasar;
    }

    private static String bacaTeks(File berkas) throws GalatPesan {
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

    // Riwayat persis lama: JSON kunci pdf_history (name/path/source/
    // pages/time, maks 50). Format tab mandiri sebelumnya dibaca
    // sebagai cadangan.
    private List<Riwayat> bacaRiwayat() {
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
        // Persis ShareHelper lama: penyedia berkas, "Bagikan File via",
        // nada selesai.
        PdfReaderActivity.bagikanBerkas(this, berkasPdf, "application/pdf");
    }

    private void bukaDiAplikasiLain(File berkasPdf) {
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
    private void suntingIsiPdf(File berkasPdf) {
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
                if (MesinBerkas.pdfTerkunci(pdf)) {
                    galat = "PDF tidak bisa dibaca — berkasnya mungkin rusak atau berkunci kata sandi.";
                } else {
                    String teks = MesinBerkas.ekstrakTeksPdf(pdf);
                    if (teks.trim().isEmpty()) {
                        galat = "PDF ini tidak berisi teks yang bisa disunting — kemungkinan isinya gambar/pindaian, bukan teks.";
                    } else {
                        File folderSunting = new File(folderHasil(), "Sunting");
                        folderSunting.mkdirs();
                        berkasKerja = new File(folderSunting,
                                judulDasar(berkasPdf.getName()) + ".txt");
                        // Teks apa adanya persis lama, tanpa dipangkas.
                        Files.write(berkasKerja.toPath(),
                                teks.getBytes(StandardCharsets.UTF_8));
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
