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

/** Bagian alat tampilan PLA Teks: nomor baris/gutter, bungkus kata,
 * ukuran huruf, dialog Ke Baris dan Cari.
 * Ubah alat tampilan hanya di berkas ini.
 * Kelas induk TeksActivity, bukan kelas tersendiri. */
abstract class TeksTampilan extends TeksDasar {
    // ===== Alat persis lama =====
    void terapkanNomorBaris() {
        gutter.setVisibility(tampilNomor ? View.VISIBLE : View.GONE);
        btnNomorBaris.setContentDescription("Nomor baris, saat ini "
                + (tampilNomor ? "tampil" : "tersembunyi")
                + ". Ketuk untuk mengubah.");
        segarkanGutter();
    }

    void terapkanBungkus() {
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

    void segarkanGutter() {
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

    void ubahUkuran(int delta) {
        ukuranHuruf = Math.max(0, Math.min(30, ukuranHuruf + delta));
        prefs().edit().putInt("ukuran_font_editor", ukuranHuruf).apply();
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, ukuranHuruf);
        segarkanGutter();
    }

    void dialogKeBaris() {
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

    void dialogCari() {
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
