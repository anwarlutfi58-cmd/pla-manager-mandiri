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
/** Berkas ini hanya nama publik TeksActivity, ekstensi teks dan
 * daur hidup layar (onCreate); isi lain terpisah per bagian:
 * TeksDasar, TeksTampilan, TeksBerkas.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public class TeksActivity extends TeksBerkas {
    /** Ekstensi teks persis lama; dicatat untuk menu berkas. */
    public static final Set<String> EKSTENSI_TEKS = new HashSet<>(Arrays.asList(
            "txt", "text", "log", "md", "markdown", "csv", "tsv", "json",
            "xml", "html", "htm", "css", "ini", "cfg", "conf", "properties",
            "yml", "yaml", "srt", "vtt", "nfo", "readme"));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String path = getIntent().getStringExtra("path");
        if (path == null) path = getIntent().getStringExtra("file_path");
        dokumenBaca = getIntent().getBooleanExtra("dokumen_baca", false);
        Uri data = getIntent().getData();
        if (data == null) {
            Object aliran = getIntent().getParcelableExtra(
                    Intent.EXTRA_STREAM);
            if (aliran instanceof Uri) data = (Uri) aliran;
        }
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
}
