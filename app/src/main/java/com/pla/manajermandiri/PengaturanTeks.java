package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bagian PengaturanActivity: halaman Editor Teks dan Aksesibilitas.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanTeks extends PengaturanRincianSuara {
    void halamanTeks() {
        halaman("Editor Teks dan Aksesibilitas", "teks");
        // Kunci "ukuran_font_editor" yang sama dibaca editor teks:
        // SeekBar 0-30, bawaan 14, menggeser langsung menyimpan.
        int ukuran = Ui.prefs(this).getInt("ukuran_font_editor", 14);
        if (ukuran < 0) ukuran = 0;
        if (ukuran > 30) ukuran = 30;
        TextView labelFont = Ui.teks(this, isi, "Ukuran Font Editor: " + ukuran);
        SeekBar seek = new SeekBar(this);
        seek.setMax(30);
        seek.setProgress(ukuran);
        WarnaAksen.terapkan(this, seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                labelFont.setText("Ukuran Font Editor: " + p);
                Ui.prefs(PengaturanTeks.this).edit()
                        .putInt("ukuran_font_editor", p).apply();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        isi.addView(seek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        saklar("Tampilkan Petunjuk Screen Reader", null, "petunjuk_sr", true);
        TextView judulWarna = Ui.teks(this, isi, "Warna Aksen Aplikasi");
        judulWarna.setTextSize(16);
        judulWarna.setTypeface(judulWarna.getTypeface(), Typeface.BOLD);
        int terpilih = WarnaAksen.indeks(this);
        TextView kini = Ui.teks(this, isi, "Warna aksen sekarang: Nomor "
                + (terpilih + 1) + " — " + NAMA_WARNA[terpilih]);
        kini.setTextSize(14);
        kini.setContentDescription("Warna aksen sekarang: Nomor "
                + (terpilih + 1) + ", " + NAMA_WARNA[terpilih]);
        Ui.teks(this, isi, "Pilih satu dari 20 warna di bawah ini. Warna pilihan mewarnai "
                + "tombol utama, saklar yang aktif, dan sorotan pilihan di seluruh aplikasi. "
                + "Warna teks isi tidak berubah.");
        RadioGroup grup = new RadioGroup(this);
        grup.setOrientation(RadioGroup.VERTICAL);
        isi.addView(grup);
        RadioButton[] tombolWarna = new RadioButton[NAMA_WARNA.length];
        for (int i = 0; i < NAMA_WARNA.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText((i + 1) + ". " + NAMA_WARNA[i]);
            // Lingkaran tiap radio diwarnai warna pilihannya sendiri.
            rb.setButtonTintList(ColorStateList.valueOf(WarnaAksen.WARNA[i]));
            rb.setMinHeight(dp(48));
            rb.setContentDescription("Warna " + (i + 1) + ", " + NAMA_WARNA[i]
                    + (i == terpilih ? ", terpilih" : ""));
            grup.addView(rb, new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tombolWarna[i] = rb;
        }
        grup.check(tombolWarna[terpilih].getId());
        grup.setOnCheckedChangeListener((g, id) -> {
            int idx = -1;
            for (int i = 0; i < tombolWarna.length; i++)
                if (tombolWarna[i].getId() == id) idx = i;
            if (idx < 0 || idx == WarnaAksen.indeks(this)) return;
            Ui.prefs(this).edit().putInt("warna_aksen", idx).apply();
            kini.setText("Warna aksen sekarang: Nomor " + (idx + 1) + " — " + NAMA_WARNA[idx]);
            kini.setContentDescription("Warna aksen sekarang: Nomor "
                    + (idx + 1) + ", " + NAMA_WARNA[idx]);
            for (int i = 0; i < tombolWarna.length; i++)
                tombolWarna[i].setContentDescription("Warna " + (i + 1) + ", "
                        + NAMA_WARNA[i] + (i == idx ? ", terpilih" : ""));
            toastPanjang("Warna aksen diganti: Nomor " + (idx + 1) + " — "
                    + NAMA_WARNA[idx] + ". Warna baru berlaku di seluruh aplikasi.");
            recreate(); // halaman dibuat ulang agar warna baru langsung terlihat
        });
    }
}
