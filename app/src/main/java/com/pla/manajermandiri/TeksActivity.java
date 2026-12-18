package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * PLA Teks — editor teks persis lama: tanpa berkas langsung tutup,
 * bilah atas ikon Kembali | nama berkas | ikon Simpan, bilah alat
 * No. Baris/Bungkus Kata/A-/A+/Ke Baris/Cari, gutter nomor baris
 * terbaca, muat dan simpan sinkron (tanpa nada), dialog keluar
 * persis lama, Ke Baris baris visual, Cari persis lama.
 */
public class TeksActivity extends Activity {

    /** Ekstensi teks persis lama; dicatat untuk menu berkas. */
    public static final Set<String> EKSTENSI_TEKS = new HashSet<>(Arrays.asList(
            "txt", "text", "log", "md", "markdown", "csv", "tsv", "json",
            "xml", "html", "htm", "css", "ini", "cfg", "conf", "properties",
            "yml", "yaml", "srt", "vtt", "nfo", "readme"));

    private EditText editor;
    private TextView gutter, tvNama;
    private ScrollView gulungEditor;
    private HorizontalScrollView gulungMendatar;
    private Button btnNomorBaris, btnBungkus;
    private File berkas;
    private Uri uriSumber;
    private String namaBerkas = "";
    private boolean diubah;
    private boolean memuat;
    private boolean tampilNomor = true;
    private boolean bungkusKata = true;
    private int ukuranHuruf = 16;
    private int indeksCariTerakhir = -1;

    private int dp(float nilai) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, nilai, getResources().getDisplayMetrics()));
    }

    private SharedPreferences prefs() { return Ui.prefs(this); }

    private boolean prefBool(String kunci, String kunciLamaMandiri, boolean bawaan) {
        SharedPreferences p = prefs();
        if (p.contains(kunci)) return p.getBoolean(kunci, bawaan);
        return p.getBoolean(kunciLamaMandiri, bawaan);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String path = getIntent().getStringExtra("path");
        if (path == null) path = getIntent().getStringExtra("file_path");
        Uri data = getIntent().getData();
        if (path != null && !path.isEmpty()) {
            berkas = new File(path);
            namaBerkas = berkas.getName();
        } else if (data != null) {
            uriSumber = data;
            String segmen = data.getLastPathSegment();
            namaBerkas = segmen == null || segmen.isEmpty() ? "Berkas teks" : segmen;
        }
        if (berkas == null && uriSumber == null) {
            // Persis lama: jangan buat/timpa catatan apa pun.
            Toast.makeText(this, "Tidak ada berkas teks", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        tampilNomor = prefBool("text_show_line_numbers", "teks_no_baris", true);
        bungkusKata = prefBool("text_word_wrap", "teks_bungkus_kata", true);
        // Ukuran font editor dari Pengaturan: 0-30, bawaan 14.
        ukuranHuruf = Math.max(0, Math.min(30,
                prefs().getInt("ukuran_font_editor", 14)));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Bilah atas persis lama: ikon Kembali | nama | ikon Simpan.
        LinearLayout bilah = new LinearLayout(this);
        bilah.setOrientation(LinearLayout.HORIZONTAL);
        bilah.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton btnKembali = tombolIkon(ikonPanahKembali(), "Kembali", 48);
        btnKembali.setOnClickListener(v -> cobaKeluar());
        bilah.addView(btnKembali);
        tvNama = new TextView(this);
        tvNama.setText(namaBerkas);
        tvNama.setContentDescription(namaBerkas);
        tvNama.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvNama.setTypeface(Typeface.DEFAULT_BOLD);
        tvNama.setSingleLine(true);
        tvNama.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        bilah.addView(tvNama, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton btnSimpan = tombolIkon(ikonDisket(), "Simpan", 48);
        btnSimpan.setOnClickListener(v -> simpan());
        bilah.addView(btnSimpan);
        root.addView(bilah);

        // Bilah alat langsung persis lama.
        LinearLayout alat = new LinearLayout(this);
        alat.setOrientation(LinearLayout.HORIZONTAL);
        btnNomorBaris = tombolAlat(alat, "No. Baris", v -> {
            tampilNomor = !tampilNomor;
            prefs().edit().putBoolean("text_show_line_numbers", tampilNomor).apply();
            terapkanNomorBaris();
        });
        btnBungkus = tombolAlat(alat, "Bungkus Kata", v -> {
            bungkusKata = !bungkusKata;
            prefs().edit().putBoolean("text_word_wrap", bungkusKata).apply();
            terapkanBungkus();
        });
        Button btnKecil = tombolAlat(alat, "A-", v -> ubahUkuran(-2));
        btnKecil.setContentDescription("Perkecil huruf");
        Button btnBesar = tombolAlat(alat, "A+", v -> ubahUkuran(2));
        btnBesar.setContentDescription("Perbesar huruf");
        Button btnKeBaris = tombolAlat(alat, "Ke Baris", v -> dialogKeBaris());
        btnKeBaris.setContentDescription("Lompat ke baris tertentu");
        Button btnCari = tombolAlat(alat, "Cari", v -> dialogCari());
        btnCari.setContentDescription("Cari teks");
        root.addView(alat);

        // Area sunting: gutter terbaca + editor, gulung bersama.
        LinearLayout barisEditor = new LinearLayout(this);
        barisEditor.setOrientation(LinearLayout.HORIZONTAL);
        gutter = new TextView(this);
        gutter.setTypeface(Typeface.MONOSPACE);
        gutter.setTextSize(TypedValue.COMPLEX_UNIT_SP, ukuranHuruf);
        gutter.setBackgroundColor(0xFFEEEEEE);
        gutter.setTextColor(0xFF777777);
        gutter.setPadding(dp(8), dp(12), dp(8), dp(12));
        gutter.setGravity(Gravity.TOP | Gravity.END);
        gutter.setFocusable(true);
        barisEditor.addView(gutter, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        editor = new EditText(this);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, ukuranHuruf);
        editor.setPadding(dp(12), dp(12), dp(12), dp(12));
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setContentDescription("Area sunting teks");
        editor.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setSingleLine(false);
        editor.setVerticalScrollBarEnabled(true);
        editor.setHorizontalScrollBarEnabled(true);
        editor.setBackground(null);

        gulungMendatar = new HorizontalScrollView(this);
        gulungMendatar.addView(editor, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        barisEditor.addView(gulungMendatar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        gulungEditor = new ScrollView(this);
        gulungEditor.addView(barisEditor, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(gulungEditor, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        editor.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) {
                if (!memuat) diubah = true;
                segarkanGutter();
            }
        });

        setContentView(root);
        terapkanNomorBaris();
        terapkanBungkus();
        muat();
    }

    private ImageButton tombolIkon(Bitmap ikon, String deskripsi, int ukuranDp) {
        ImageButton tombol = new ImageButton(this);
        tombol.setImageDrawable(new BitmapDrawable(getResources(), ikon));
        tombol.setContentDescription(deskripsi);
        tombol.setBackground(null);
        tombol.setLayoutParams(new LinearLayout.LayoutParams(dp(ukuranDp), dp(ukuranDp)));
        return tombol;
    }

    private Button tombolAlat(LinearLayout wadah, String label,
                              View.OnClickListener klik) {
        Button tombol = new Button(this);
        tombol.setText(label);
        tombol.setAllCaps(false);
        tombol.setContentDescription(label);
        tombol.setOnClickListener(klik);
        WarnaAksen.terapkan(this, tombol);
        wadah.addView(tombol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return tombol;
    }

    /** Ikon panah kembali digambar sendiri (nol pustaka). */
    private Bitmap ikonPanahKembali() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStyle(Paint.Style.STROKE);
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        cat.setStrokeJoin(Paint.Join.ROUND);
        Path jalur = new Path();
        jalur.moveTo(ukuran * 0.62f, ukuran * 0.18f);
        jalur.lineTo(ukuran * 0.34f, ukuran * 0.5f);
        jalur.lineTo(ukuran * 0.62f, ukuran * 0.82f);
        kanvas.drawPath(jalur, cat);
        return bmp;
    }

    /** Ikon disket simpan digambar sendiri (nol pustaka). */
    private Bitmap ikonDisket() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        float a = ukuran * 0.14f, b = ukuran * 0.86f;
        Path badan = new Path();
        badan.moveTo(a, a);
        badan.lineTo(b - ukuran * 0.22f, a);
        badan.lineTo(b, a + ukuran * 0.22f);
        badan.lineTo(b, b);
        badan.lineTo(a, b);
        badan.close();
        kanvas.drawPath(badan, cat);
        Paint lubang = new Paint(Paint.ANTI_ALIAS_FLAG);
        lubang.setColor(0xFFFFFFFF);
        kanvas.drawRect(ukuran * 0.3f, a, ukuran * 0.66f, ukuran * 0.42f, lubang);
        kanvas.drawRect(ukuran * 0.26f, ukuran * 0.56f, ukuran * 0.74f, b, lubang);
        return bmp;
    }

    // ===== Muat & simpan sinkron persis lama =====
    private void muat() {
        memuat = true;
        try {
            byte[] isi;
            if (berkas != null) {
                try (InputStream masuk = new FileInputStream(berkas)) {
                    isi = bacaSemua(masuk);
                }
            } else {
                try (InputStream masuk = getContentResolver().openInputStream(uriSumber)) {
                    if (masuk == null) throw new java.io.IOException("tidak bisa dibuka");
                    isi = bacaSemua(masuk);
                }
            }
            editor.setText(new String(isi, StandardCharsets.UTF_8));
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membuka: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        } finally {
            memuat = false;
            diubah = false;
            segarkanGutter();
        }
    }

    private static byte[] bacaSemua(InputStream masuk) throws java.io.IOException {
        java.io.ByteArrayOutputStream keluar = new java.io.ByteArrayOutputStream();
        byte[] penyangga = new byte[8192];
        int n;
        while ((n = masuk.read(penyangga)) > 0) keluar.write(penyangga, 0, n);
        return keluar.toByteArray();
    }

    /** Simpan sinkron, tanpa nada, toast persis lama. */
    private boolean simpan() {
        try {
            byte[] isi = editor.getText().toString()
                    .getBytes(StandardCharsets.UTF_8);
            if (berkas != null) {
                try (OutputStream keluar = new FileOutputStream(berkas)) {
                    keluar.write(isi);
                }
            } else if (uriSumber != null) {
                OutputStream keluar = getContentResolver()
                        .openOutputStream(uriSumber, "wt");
                if (keluar == null)
                    throw new java.io.IOException("Tidak bisa menulis ke tujuan");
                try (OutputStream o = keluar) { o.write(isi); }
            } else {
                throw new java.io.IOException("Tidak ada tujuan simpan");
            }
            diubah = false;
            Toast.makeText(this, "Tersimpan", Toast.LENGTH_SHORT).show();
            return true;
        } catch (Exception e) {
            Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
            return false;
        }
    }

    // ===== Keluar persis lama =====
    private void cobaKeluar() {
        if (!diubah) { finish(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Perubahan belum disimpan")
                .setMessage("Berkas " + namaBerkas
                        + " sudah diubah tapi belum disimpan. Simpan dulu?")
                .setPositiveButton("Simpan", (d, w) -> { simpan(); finish(); })
                .setNegativeButton("Keluar tanpa menyimpan", (d, w) -> finish())
                .setNeutralButton("Batal", null)
                .show();
    }

    @Override
    public void onBackPressed() { cobaKeluar(); }

    // ===== Alat persis lama =====
    private void terapkanNomorBaris() {
        gutter.setVisibility(tampilNomor ? View.VISIBLE : View.GONE);
        btnNomorBaris.setContentDescription("Nomor baris, saat ini "
                + (tampilNomor ? "tampil" : "tersembunyi")
                + ". Ketuk untuk mengubah.");
        segarkanGutter();
    }

    private void terapkanBungkus() {
        btnBungkus.setContentDescription("Bungkus kata, saat ini "
                + (bungkusKata ? "nyala" : "mati") + ". Ketuk untuk mengubah.");
        editor.setHorizontallyScrolling(!bungkusKata);
        editor.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // Bungkus kata: lebar editor dikunci selebar wadahnya supaya
        // baris benar-benar membungkus; mati: lebar mengikuti isi.
        gulungMendatar.post(() -> {
            if (bungkusKata && gulungMendatar.getWidth() > 0)
                editor.setWidth(gulungMendatar.getWidth());
            else {
                editor.setMinWidth(0);
                editor.setMaxWidth(Integer.MAX_VALUE);
            }
            segarkanGutter();
        });
    }

    private void segarkanGutter() {
        if (editor == null || gutter == null) return;
        editor.post(() -> {
            int jumlah = Math.max(1, editor.getLineCount());
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i <= jumlah; i++) {
                if (i > 1) sb.append('\n');
                sb.append(i);
            }
            gutter.setText(sb.toString());
            gutter.setTextSize(TypedValue.COMPLEX_UNIT_SP, ukuranHuruf);
        });
    }

    private void ubahUkuran(int delta) {
        ukuranHuruf = Math.max(0, Math.min(30, ukuranHuruf + delta));
        prefs().edit().putInt("ukuran_font_editor", ukuranHuruf).apply();
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, ukuranHuruf);
        segarkanGutter();
    }

    private void dialogKeBaris() {
        EditText kolom = new EditText(this);
        kolom.setHint("Nomor baris");
        kolom.setContentDescription("Nomor baris tujuan");
        kolom.setInputType(InputType.TYPE_CLASS_NUMBER);
        kolom.setSingleLine(true);
        WarnaAksen.terapkan(this, kolom);
        new AlertDialog.Builder(this)
                .setTitle("Lompat ke Baris")
                .setView(kolom)
                .setPositiveButton("Pergi", (d, w) -> {
                    int tujuan;
                    try {
                        tujuan = Integer.parseInt(kolom.getText().toString().trim());
                    } catch (Exception e) {
                        return; // tak sah: diam persis lama
                    }
                    int jumlah = Math.max(1, editor.getLineCount());
                    int baris = Math.max(1, Math.min(jumlah, tujuan));
                    android.text.Layout tata = editor.getLayout();
                    if (tata == null) return;
                    int posisi = tata.getLineStart(baris - 1);
                    editor.requestFocus();
                    editor.setSelection(Math.min(posisi, editor.getText().length()));
                    int y = tata.getLineTop(baris - 1);
                    gulungEditor.smoothScrollTo(0, Math.max(0, y - dp(24)));
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void dialogCari() {
        EditText kolom = new EditText(this);
        kolom.setHint("Teks yang dicari");
        kolom.setContentDescription("Teks yang dicari");
        kolom.setSingleLine(true);
        WarnaAksen.terapkan(this, kolom);
        new AlertDialog.Builder(this)
                .setTitle("Cari Teks")
                .setView(kolom)
                .setPositiveButton("Cari berikutnya", (d, w) -> {
                    String q = kolom.getText().toString();
                    if (q.isEmpty()) return;
                    String isi = editor.getText().toString();
                    String isiKecil = isi.toLowerCase(java.util.Locale.US);
                    String qKecil = q.toLowerCase(java.util.Locale.US);
                    int mulai = Math.max(0, indeksCariTerakhir + 1);
                    int temu = isiKecil.indexOf(qKecil, mulai);
                    if (temu < 0) temu = isiKecil.indexOf(qKecil);
                    if (temu < 0) {
                        Toast.makeText(this, "Tidak ditemukan: " + q,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    indeksCariTerakhir = temu;
                    editor.requestFocus();
                    editor.setSelection(temu, temu + q.length());
                    android.text.Layout tata = editor.getLayout();
                    if (tata != null) {
                        int baris = tata.getLineForOffset(temu);
                        gulungEditor.smoothScrollTo(0,
                                Math.max(0, tata.getLineTop(baris) - dp(24)));
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }
}
