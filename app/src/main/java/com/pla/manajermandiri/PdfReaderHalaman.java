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

/** Bagian PdfReaderActivity: navigasi dan gambar halaman PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfReaderActivity, bukan kelas tersendiri. */
abstract class PdfReaderHalaman extends PdfReaderSandi {

    // ===== Navigasi & gambar halaman =====
    void keHalaman(int indeks) {
        if (renderer == null || jumlahHalaman <= 0) return;
        int tujuan = Math.max(0, Math.min(jumlahHalaman - 1, indeks));
        if (tujuan == halamanKini) { perbaruiInfo(true); return; }
        halamanKini = tujuan;
        gambarHalaman();
    }

    void dialogLompat() {
        if (jumlahHalaman <= 0) return;
        EditText kolom = new EditText(this);
        kolom.setHint("Nomor halaman, 1 sampai " + jumlahHalaman);
        kolom.setContentDescription("Nomor halaman tujuan, 1 sampai " + jumlahHalaman);
        kolom.setInputType(InputType.TYPE_CLASS_NUMBER);
        kolom.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Lompat ke Halaman")
                .setMessage("Dokumen ini mempunyai " + jumlahHalaman
                        + " halaman. Sekarang halaman " + (halamanKini + 1) + ".")
                .setView(kolom)
                .setPositiveButton("Pergi", (d, w) -> {
                    try {
                        int n = Integer.parseInt(kolom.getText().toString().trim());
                        keHalaman(n - 1);
                    } catch (Exception e) {
                        toast("Nomor halamannya tidak terbaca.");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void perbaruiInfo(boolean umumkan) {
        String label = jumlahHalaman > 0
                ? "Halaman " + (halamanKini + 1) + " dari " + jumlahHalaman : "";
        tvInfo.setText(label);
        ivHalaman.setContentDescription(label.isEmpty() ? "Halaman PDF" : label);
        btnSebelumnya.setEnabled(halamanKini > 0);
        btnBerikutnya.setEnabled(halamanKini < jumlahHalaman - 1);
        if (umumkan && !label.isEmpty()) umumkan(label);
    }

    void gambarHalaman() {
        if (renderer == null || jumlahHalaman <= 0) return;
        final int token = ++tokenRender;
        final int indeks = halamanKini;
        final float zoom = perbesaran;
        final int rotasi = putaran;
        perbaruiInfo(true);
        status("Memuat halaman " + (indeks + 1) + "...");
        new Thread(() -> {
            Bitmap bmp = null;
            synchronized (kunciRender) {
                if (token == tokenRender && renderer != null && !hancur)
                    bmp = gambarSatuHalaman(indeks, zoom, rotasi);
            }
            final Bitmap hasil = bmp;
            runOnUiThread(() -> {
                if (hancur || token != tokenRender) {
                    if (hasil != null) hasil.recycle();
                    return;
                }
                status("");
                if (hasil == null) {
                    toast("Halaman ini tidak bisa digambar — coba perkecil perbesaran.");
                    return;
                }
                Bitmap lama = bitmapTampil;
                bitmapTampil = hasil;
                ivHalaman.setImageBitmap(hasil);
                if (lama != null && lama != hasil) lama.recycle();
            });
        }).start();
    }

    /** Gambar satu halaman selebar layar kali perbesaran (batas lama:
     * tinggi bitmap maks 4200, ketajaman diturunkan bila kehabisan memori). */
    Bitmap gambarSatuHalaman(int indeks, float zoom, int rotasi) {
        PdfRenderer.Page halaman = null;
        try {
            halaman = renderer.openPage(indeks);
            int lebarLayar = Math.max(320,
                    getResources().getDisplayMetrics().widthPixels);
            // dpi lama: lebarLayar*zoom / (lebarHalamanPt/72), dibatasi 36..300.
            double dpi = (lebarLayar * zoom) / (halaman.getWidth() / 72.0);
            double tinggiPx = halaman.getHeight() / 72.0 * dpi;
            if (tinggiPx > 4200) dpi *= 4200 / tinggiPx;
            dpi = Math.max(36, Math.min(300, dpi));
            int lebar = Math.max(64, (int) Math.round(halaman.getWidth() / 72.0 * dpi));
            int tinggi = Math.max(64, (int) Math.round(halaman.getHeight() / 72.0 * dpi));
            Bitmap bmp;
            try {
                bmp = Bitmap.createBitmap(lebar, tinggi, Bitmap.Config.ARGB_8888);
            } catch (OutOfMemoryError oom) {
                bmp = Bitmap.createBitmap(Math.max(64, (int) (lebar * 0.55f)),
                        Math.max(64, (int) (tinggi * 0.55f)), Bitmap.Config.ARGB_8888);
            }
            new Canvas(bmp).drawColor(Color.WHITE);
            halaman.render(bmp, null, null,
                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            if (rotasi != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotasi);
                Bitmap diputar = Bitmap.createBitmap(bmp, 0, 0,
                        bmp.getWidth(), bmp.getHeight(), m, true);
                if (diputar != bmp) bmp.recycle();
                bmp = diputar;
            }
            return bmp;
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (halaman != null) halaman.close(); } catch (Exception ignored) {}
        }
    }
}
