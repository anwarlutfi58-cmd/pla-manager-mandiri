package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * PLA Teks — editor teks bawaan, persis pla-Manager lama: Kembali,
 * nama berkas, Simpan, baris alat No. Baris / Bungkus Kata / A- / A+ /
 * Ke Baris / Cari, area sunting berlabel jelas. Pilihan tampilan
 * tersimpan di prefs. Nol pustaka.
 */
public class TeksActivity extends Activity {
    private static final String KUNCI_NO_BARIS = "teks_no_baris";
    private static final String KUNCI_BUNGKUS = "teks_bungkus_kata";
    private static final String KUNCI_UKURAN = "teks_ukuran_huruf";

    private EditText editor;
    private TextView tvNama, tvNoBaris;
    private Button btnNoBaris, btnBungkus;

    private File berkas;
    private Uri uriKonten;
    private String namaBerkas = "PLA Teks";
    private boolean berubah = false;
    private boolean memuat = false;
    private int indeksCariTerakhir = 0;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        tentukanSumber();

        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(16, 16, 16, 16);

        // Baris atas: Kembali | nama berkas | Simpan
        LinearLayout atas = new LinearLayout(this);
        atas.setOrientation(LinearLayout.HORIZONTAL);
        atas.setGravity(Gravity.CENTER_VERTICAL);
        Button btnKembali = new Button(this);
        btnKembali.setText("Kembali");
        btnKembali.setContentDescription("Kembali");
        btnKembali.setOnClickListener(v -> konfirmasiKeluar());
        atas.addView(btnKembali);
        tvNama = new TextView(this);
        tvNama.setText(namaBerkas);
        tvNama.setContentDescription(namaBerkas);
        tvNama.setTextSize(16);
        tvNama.setSingleLine(true);
        atas.addView(tvNama, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button btnSimpan = new Button(this);
        btnSimpan.setText("Simpan");
        btnSimpan.setContentDescription("Simpan");
        btnSimpan.setOnClickListener(v -> simpan(null));
        atas.addView(btnSimpan);
        isi.addView(atas);

        // Baris alat
        LinearLayout alat = new LinearLayout(this);
        alat.setOrientation(LinearLayout.HORIZONTAL);
        btnNoBaris = tombolAlat(alat, "No. Baris", v -> {
            SharedPreferences p = Ui.prefs(this);
            p.edit().putBoolean(KUNCI_NO_BARIS,
                    !p.getBoolean(KUNCI_NO_BARIS, true)).apply();
            terapkanPilihanTampilan();
        });
        btnBungkus = tombolAlat(alat, "Bungkus Kata", v -> {
            SharedPreferences p = Ui.prefs(this);
            p.edit().putBoolean(KUNCI_BUNGKUS,
                    !p.getBoolean(KUNCI_BUNGKUS, true)).apply();
            terapkanPilihanTampilan();
        });
        Button btnKecil = tombolAlat(alat, "A-", v -> ubahUkuranHuruf(-2));
        btnKecil.setContentDescription("Perkecil huruf");
        Button btnBesar = tombolAlat(alat, "A+", v -> ubahUkuranHuruf(2));
        btnBesar.setContentDescription("Perbesar huruf");
        Button btnKeBaris = tombolAlat(alat, "Ke Baris", v -> dialogKeBaris());
        btnKeBaris.setContentDescription("Lompat ke baris tertentu");
        Button btnCari = tombolAlat(alat, "Cari", v -> dialogCari());
        btnCari.setContentDescription("Cari teks");
        HorizontalScrollView gulirAlat = new HorizontalScrollView(this);
        gulirAlat.addView(alat);
        isi.addView(gulirAlat);

        // Area sunting dengan nomor baris di sisi kiri
        LinearLayout area = new LinearLayout(this);
        area.setOrientation(LinearLayout.HORIZONTAL);
        tvNoBaris = new TextView(this);
        tvNoBaris.setTypeface(Typeface.MONOSPACE);
        tvNoBaris.setGravity(Gravity.TOP | Gravity.END);
        tvNoBaris.setPadding(16, 24, 16, 24);
        tvNoBaris.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        area.addView(tvNoBaris, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        editor = new EditText(this);
        editor.setContentDescription("Area sunting teks");
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setPadding(24, 24, 24, 24);
        area.addView(editor, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        isi.addView(area, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        editor.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) {
                if (!memuat) berubah = true;
                perbaruiNoBaris();
            }
        });
        // Nomor baris mengikuti guliran area sunting.
        editor.setOnScrollChangeListener((v, x, y, lamaX, lamaY) ->
                tvNoBaris.setTranslationY(-y));

        setContentView(isi);
        muatIsi();
        terapkanPilihanTampilan();
    }

    private Button tombolAlat(LinearLayout wadah, String label,
                              View.OnClickListener klik) {
        Button tombol = new Button(this);
        tombol.setText(label);
        tombol.setContentDescription(label);
        tombol.setOnClickListener(klik);
        wadah.addView(tombol);
        return tombol;
    }

    // ===== Sumber berkas: extra "path" atau Uri dari aplikasi lain =====
    private void tentukanSumber() {
        String path = getIntent().getStringExtra("path");
        if (path == null) path = getIntent().getStringExtra("file_path");
        if (path != null && !path.trim().isEmpty()) {
            berkas = new File(path);
            namaBerkas = berkas.getName();
            return;
        }
        Uri uri = getIntent().getData();
        if (uri == null) {
            Object aliran = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
            if (aliran instanceof Uri) uri = (Uri) aliran;
        }
        if (uri != null) {
            uriKonten = uri;
            String nama = namaTampil(uri);
            namaBerkas = nama == null || nama.isEmpty() ? "teks.txt" : nama;
        }
        // Tanpa berkas: dokumen baru, judul bawaan "PLA Teks".
    }

    private String namaTampil(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {}
        return null;
    }

    private void muatIsi() {
        memuat = true;
        new Thread(() -> {
            String teks = "";
            String galat = null;
            try {
                if (berkas != null && berkas.isFile()) {
                    teks = new String(Files.readAllBytes(berkas.toPath()),
                            StandardCharsets.UTF_8);
                } else if (uriKonten != null) {
                    try (InputStream masuk =
                                 getContentResolver().openInputStream(uriKonten)) {
                        if (masuk != null)
                            teks = new String(bacaSemua(masuk),
                                    StandardCharsets.UTF_8);
                    }
                }
            } catch (Exception e) {
                galat = e.getMessage();
            }
            final String hasil = teks;
            final String galatAkhir = galat;
            runOnUiThread(() -> {
                editor.setText(hasil);
                editor.setSelection(0);
                memuat = false;
                berubah = false;
                perbaruiNoBaris();
                if (galatAkhir != null)
                    Ui.toast(this, "Gagal membuka: " + galatAkhir);
            });
        }).start();
    }

    private static byte[] bacaSemua(InputStream masuk) throws Exception {
        java.io.ByteArrayOutputStream keluar = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
        return keluar.toByteArray();
    }

    // ===== Pilihan tampilan (tersimpan di prefs) =====
    private void terapkanPilihanTampilan() {
        SharedPreferences p = Ui.prefs(this);
        boolean noBaris = p.getBoolean(KUNCI_NO_BARIS, true);
        boolean bungkus = p.getBoolean(KUNCI_BUNGKUS, true);
        int ukuran = Math.max(10, Math.min(32, p.getInt(KUNCI_UKURAN, 16)));
        tvNoBaris.setVisibility(noBaris ? View.VISIBLE : View.GONE);
        editor.setTextSize(ukuran);
        tvNoBaris.setTextSize(ukuran);
        // Bungkus kata mati = baris panjang memanjang, digeser menyamping.
        editor.setHorizontallyScrolling(!bungkus);
        btnNoBaris.setContentDescription("Nomor baris, saat ini "
                + (noBaris ? "tampil" : "tersembunyi") + ". Ketuk untuk mengubah.");
        btnBungkus.setContentDescription("Bungkus kata, saat ini "
                + (bungkus ? "nyala" : "mati") + ". Ketuk untuk mengubah.");
        perbaruiNoBaris();
    }

    private void ubahUkuranHuruf(int selisih) {
        SharedPreferences p = Ui.prefs(this);
        int ukuran = Math.max(10, Math.min(32,
                p.getInt(KUNCI_UKURAN, 16) + selisih));
        p.edit().putInt(KUNCI_UKURAN, ukuran).apply();
        terapkanPilihanTampilan();
        try {
            editor.announceForAccessibility("Ukuran huruf " + ukuran);
        } catch (Exception ignored) {}
    }

    private void perbaruiNoBaris() {
        if (tvNoBaris.getVisibility() != View.VISIBLE) return;
        int jumlah = Math.max(1, editor.getLineCount());
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= jumlah; i++) {
            if (i > 1) sb.append('\n');
            sb.append(i);
        }
        tvNoBaris.setText(sb.toString());
    }

    // ===== Simpan & keluar =====
    private void simpan(Runnable sesudah) {
        final String teks = editor.getText().toString();
        new Thread(() -> {
            String galat = null;
            File tujuanBaru = null;
            try {
                if (berkas != null) {
                    if (berkas.getParentFile() != null)
                        berkas.getParentFile().mkdirs();
                    Files.write(berkas.toPath(),
                            teks.getBytes(StandardCharsets.UTF_8));
                } else if (uriKonten != null) {
                    try (OutputStream keluar = getContentResolver()
                            .openOutputStream(uriKonten, "wt")) {
                        if (keluar == null)
                            throw new Exception("tidak bisa menulis ke tujuan");
                        keluar.write(teks.getBytes(StandardCharsets.UTF_8));
                    }
                } else {
                    File folder = new File(
                            Environment.getExternalStorageDirectory(), "PlaMandiri");
                    folder.mkdirs();
                    tujuanBaru = new File(folder, "catatan.txt");
                    Files.write(tujuanBaru.toPath(),
                            teks.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                galat = e.getMessage();
            }
            final String galatAkhir = galat;
            final File tujuanAkhir = tujuanBaru;
            runOnUiThread(() -> {
                if (galatAkhir != null) {
                    Ui.toast(this, "Gagal menyimpan: " + galatAkhir);
                    return;
                }
                if (tujuanAkhir != null) {
                    berkas = tujuanAkhir;
                    namaBerkas = tujuanAkhir.getName();
                    tvNama.setText(namaBerkas);
                    tvNama.setContentDescription(namaBerkas);
                }
                berubah = false;
                Ui.toast(this, "Tersimpan");
                Ui.nadaSelesai(this);
                if (sesudah != null) sesudah.run();
            });
        }).start();
    }

    private void konfirmasiKeluar() {
        if (!berubah) { finish(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Perubahan belum disimpan")
                .setMessage("Berkas " + namaBerkas
                        + " sudah diubah tapi belum disimpan. Simpan dulu?")
                .setPositiveButton("Simpan", (d, w) -> simpan(this::finish))
                .setNegativeButton("Keluar tanpa menyimpan", (d, w) -> finish())
                .setNeutralButton("Batal", null)
                .show();
    }

    public void onBackPressed() {
        konfirmasiKeluar();
    }

    // ===== Ke Baris & Cari =====
    private void dialogKeBaris() {
        EditText kolom = new EditText(this);
        kolom.setHint("Nomor baris");
        kolom.setContentDescription("Nomor baris tujuan");
        kolom.setInputType(InputType.TYPE_CLASS_NUMBER);
        kolom.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Lompat ke Baris")
                .setView(kolom)
                .setPositiveButton("Pergi", (d, w) -> {
                    try {
                        keBaris(Integer.parseInt(
                                kolom.getText().toString().trim()));
                    } catch (Exception e) {
                        Ui.toast(this, "Nomor barisnya tidak terbaca.");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void keBaris(int baris) {
        String teks = editor.getText().toString();
        int jumlahBaris = 1;
        for (int i = 0; i < teks.length(); i++)
            if (teks.charAt(i) == '\n') jumlahBaris++;
        int tujuan = Math.max(1, Math.min(jumlahBaris, baris));
        int offset = 0;
        int kini = 1;
        while (kini < tujuan && offset < teks.length()) {
            if (teks.charAt(offset) == '\n') kini++;
            offset++;
        }
        editor.requestFocus();
        editor.setSelection(offset);
        try {
            editor.announceForAccessibility("Baris " + tujuan);
        } catch (Exception ignored) {}
    }

    private void dialogCari() {
        EditText kolom = new EditText(this);
        kolom.setHint("Teks yang dicari");
        kolom.setContentDescription("Teks yang dicari");
        kolom.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Cari Teks")
                .setView(kolom)
                .setPositiveButton("Cari berikutnya", (d, w) -> {
                    String cari = kolom.getText().toString();
                    if (!cari.isEmpty()) cariBerikutnya(cari);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void cariBerikutnya(String cari) {
        String teks = editor.getText().toString();
        String teksKecil = teks.toLowerCase(java.util.Locale.ROOT);
        String cariKecil = cari.toLowerCase(java.util.Locale.ROOT);
        int idx = teksKecil.indexOf(cariKecil, indeksCariTerakhir);
        if (idx < 0) idx = teksKecil.indexOf(cariKecil, 0); // ulangi dari awal
        if (idx < 0) {
            Ui.toast(this, "Tidak ditemukan: " + cari);
            return;
        }
        indeksCariTerakhir = idx + cari.length();
        editor.requestFocus();
        editor.setSelection(idx, idx + cari.length());
    }
}
