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

/** Bagian berkas PLA Teks: muat dan simpan sinkron, dialog keluar.
 * Ubah muat/simpan hanya di berkas ini.
 * Kelas induk TeksActivity, bukan kelas tersendiri. */
abstract class TeksBerkas extends TeksTampilan {
    // ===== Muat & simpan sinkron persis lama =====
    void muat() {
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
    boolean simpan() {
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
    void cobaKeluar() {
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
}
