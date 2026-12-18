package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

/** Bagian PdfReaderActivity: daur hidup, bangun layar dan menentukan sumber PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfReaderActivity, bukan kelas tersendiri. */
abstract class PdfReaderLayar extends PdfReaderDasar {

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        isi.setPadding(pad, pad, pad, pad);

        tvJudul = new TextView(this);
        tvJudul.setText("PLA PDF");
        tvJudul.setTextSize(18);
        tvJudul.setTypeface(Typeface.DEFAULT_BOLD);
        isi.addView(tvJudul);

        tvInfo = new TextView(this);
        tvInfo.setText("");
        tvInfo.setTextSize(15);
        isi.addView(tvInfo);

        tvStatus = new TextView(this);
        tvStatus.setText("");
        tvStatus.setTextSize(13);
        isi.addView(tvStatus);

        ivHalaman = new ImageView(this);
        ivHalaman.setContentDescription("Halaman PDF");
        ivHalaman.setAdjustViewBounds(true);
        HorizontalScrollView gulirMendatar = new HorizontalScrollView(this);
        gulirMendatar.addView(ivHalaman);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(gulirMendatar);
        isi.addView(gulir, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout baris1 = barisTombol(isi);
        btnSebelumnya = tombolBaris(baris1, "Sebelumnya", "Halaman sebelumnya",
                v -> keHalaman(halamanKini - 1));
        btnBerikutnya = tombolBaris(baris1, "Berikutnya", "Halaman berikutnya",
                v -> keHalaman(halamanKini + 1));

        LinearLayout baris2 = barisTombol(isi);
        tombolBaris(baris2, "Perbesar", "Perbesar tampilan halaman", v -> {
            perbesaran = Math.min(3.5f, perbesaran * 1.5f);
            umumkan("Perbesaran " + formatPerbesaran() + " kali");
            gambarHalaman();
        });
        tombolBaris(baris2, "Perkecil", "Perkecil tampilan halaman", v -> {
            perbesaran = Math.max(0.7f, perbesaran / 1.5f);
            umumkan("Perbesaran " + formatPerbesaran() + " kali");
            gambarHalaman();
        });
        tombolBaris(baris2, "Putar", "Putar halaman 90 derajat", v -> {
            putaran = (putaran + 90) % 360;
            umumkan("Halaman diputar, arah sekarang " + putaran + " derajat");
            gambarHalaman();
        });
        tombolBaris(baris2, "Lompat", "Lompat ke halaman tertentu",
                v -> dialogLompat());

        LinearLayout baris3 = barisTombol(isi);
        tombolBaris(baris3, "Baca Teks Halaman Ini",
                "Baca teks halaman ini di PLA Teks", v -> bacaTeks(true));
        tombolBaris(baris3, "Baca Semua Teks",
                "Baca teks seluruh dokumen di PLA Teks", v -> bacaTeks(false));

        LinearLayout baris4 = barisTombol(isi);
        tombolBaris(baris4, "Bagikan", "Bagikan berkas PDF ini", v -> bagikan());
        tombolBaris(baris4, "Buka di Aplikasi Lain",
                "Buka PDF ini dengan aplikasi lain", v -> bukaDiAplikasiLain());
        tombolBaris(baris4, "Kembali", "Kembali, tutup pembaca PDF",
                v -> finish());

        setContentView(isi);
        tentukanSumber();
    }

    protected void onDestroy() {
        hancur = true;
        tokenRender++;
        synchronized (kunciRender) {
            try { if (renderer != null) renderer.close(); } catch (Exception ignored) {}
            renderer = null;
            try { if (deskriptor != null) deskriptor.close(); } catch (Exception ignored) {}
            deskriptor = null;
        }
        if (bitmapTampil != null) { bitmapTampil.recycle(); bitmapTampil = null; }
        super.onDestroy();
    }

    // ===== Sumber berkas: extra "path"/"file_path" atau intent.data =====
    void tentukanSumber() {
        String path = getIntent().getStringExtra("path");
        if (path == null) path = getIntent().getStringExtra("file_path");
        if (path != null && !path.trim().isEmpty()) {
            berkas = new File(path);
            namaBerkas = berkas.getName();
            tvJudul.setText(namaBerkas);
            muat("");
            return;
        }
        Uri uri = getIntent().getData();
        if (uri == null) {
            Object aliran = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
            if (aliran instanceof Uri) uri = (Uri) aliran;
        }
        if (uri != null) {
            final Uri sumber = uri;
            status("Menyiapkan berkas PDF...");
            new Thread(() -> {
                File salinan = salinUriKeCache(sumber);
                runOnUiThread(() -> {
                    if (hancur) return;
                    if (salinan == null) {
                        gagalDanTutup("Berkas PDF tidak bisa dibaca dari aplikasi pengirim.");
                        return;
                    }
                    berkas = salinan;
                    namaBerkas = salinan.getName().replaceFirst("^pla_pdf_", "");
                    tvJudul.setText(namaBerkas);
                    muat("");
                });
            }).start();
            return;
        }
        gagalDanTutup("Tidak ada berkas PDF yang diberikan untuk dibuka.");
    }

    File salinUriKeCache(Uri uri) {
        try {
            String nama = namaTampil(uri);
            if (nama == null || nama.isEmpty()) nama = "dokumen.pdf";
            String aman = nama.replaceAll("[\\\\/:*?\"<>|]", "_");
            File tujuan = new File(getCacheDir(), "pla_pdf_" + aman);
            try (InputStream masuk = getContentResolver().openInputStream(uri)) {
                if (masuk == null) return null;
                try (OutputStream keluar = new FileOutputStream(tujuan)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
                }
            }
            return tujuan;
        } catch (Exception e) {
            return null;
        }
    }

    String namaTampil(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {}
        return null;
    }
}
