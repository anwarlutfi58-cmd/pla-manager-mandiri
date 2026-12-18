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

/** Bagian PdfReaderActivity: membuka PDF, kata sandi dan renderer halaman.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfReaderActivity, bukan kelas tersendiri. */
abstract class PdfReaderSandi extends PdfReaderLayar {

    // ===== Buka dokumen (dengan jalur kata sandi sungguhan) =====
    void muat(String kataSandi) {
        if (berkas == null) return;
        status("Membuka " + namaBerkas + "...");
        new Thread(() -> {
            byte[] terbuka = null;
            boolean terkunci = false;
            String galat = null;
            try {
                byte[] mentah = Files.readAllBytes(berkas.toPath());
                terkunci = MesinBerkas.pdfTerkunci(mentah);
                terbuka = terkunci
                        ? MesinBerkas.dekripsiPdf(mentah, kataSandi) : mentah;
            } catch (MesinBerkas.SandiSalahException e) {
                galat = "sandi";
            } catch (Throwable t) {
                galat = "gagal";
            }
            final byte[] terbukaAkhir = terbuka;
            final boolean terkunciAkhir = terkunci;
            final String galatAkhir = galat;
            runOnUiThread(() -> {
                if (hancur) return;
                if ("sandi".equals(galatAkhir)) {
                    status("");
                    dialogKataSandi(kataSandiDitanyakan
                            ? "Kata sandi salah — PDF ini belum bisa dibuka. Coba lagi, atau batalkan."
                            : null);
                } else if (terbukaAkhir == null) {
                    gagalDanTutup("PDF tidak bisa dibuka — berkasnya mungkin rusak atau bukan PDF yang sah.");
                } else {
                    byteTerbuka = terbukaAkhir;
                    bukaRenderer(terbukaAkhir, terkunciAkhir);
                }
            });
        }).start();
    }

    void bukaRenderer(byte[] terbuka, boolean hasilDekripsi) {
        new Thread(() -> {
            PdfRenderer hasil = null;
            ParcelFileDescriptor pfd = null;
            String galat = null;
            try {
                File untukRenderer = berkas;
                if (hasilDekripsi && terbuka != null) {
                    // Hasil dekripsi: gambar dari salinan cache terbuka.
                    untukRenderer = new File(getCacheDir(),
                            "pla_pdf_terbuka_" + berkas.getName());
                    Files.write(untukRenderer.toPath(), terbuka);
                }
                pfd = ParcelFileDescriptor.open(untukRenderer,
                        ParcelFileDescriptor.MODE_READ_ONLY);
                hasil = new PdfRenderer(pfd);
                if (hasil.getPageCount() <= 0) {
                    galat = "kosong";
                    try { hasil.close(); } catch (Exception ignored) {}
                    try { pfd.close(); } catch (Exception ignored) {}
                    hasil = null; pfd = null;
                }
            } catch (Throwable t) {
                galat = "gagal";
                try { if (hasil != null) hasil.close(); } catch (Exception ignored) {}
                try { if (pfd != null) pfd.close(); } catch (Exception ignored) {}
                hasil = null; pfd = null;
            }
            final PdfRenderer rendererBaru = hasil;
            final ParcelFileDescriptor pfdBaru = pfd;
            final String galatAkhir = galat;
            runOnUiThread(() -> {
                if (hancur) {
                    try { if (rendererBaru != null) rendererBaru.close(); } catch (Exception ignored) {}
                    try { if (pfdBaru != null) pfdBaru.close(); } catch (Exception ignored) {}
                    return;
                }
                if (rendererBaru != null) {
                    renderer = rendererBaru;
                    deskriptor = pfdBaru;
                    jumlahHalaman = renderer.getPageCount();
                    halamanKini = 0;
                    status("");
                    umumkan("Terbuka " + namaBerkas + ", " + jumlahHalaman
                            + " halaman. Halaman 1 dari " + jumlahHalaman + ".");
                    gambarHalaman();
                } else if ("kosong".equals(galatAkhir)) {
                    gagalDanTutup("PDF ini tidak mempunyai halaman.");
                } else {
                    gagalDanTutup("PDF tidak bisa dibuka — berkasnya mungkin rusak atau bukan PDF yang sah.");
                }
            });
        }).start();
    }

    void dialogKataSandi(String pesanGalat) {
        kataSandiDitanyakan = true;
        EditText kolom = new EditText(this);
        kolom.setHint("Kata sandi PDF");
        kolom.setContentDescription("Kata sandi untuk membuka PDF ini");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        kolom.setSingleLine(true);
        AlertDialog.Builder pembangun = new AlertDialog.Builder(this)
                .setTitle("PDF Terkunci Kata Sandi")
                .setView(kolom)
                .setPositiveButton("Buka",
                        (d, w) -> muat(kolom.getText().toString()))
                .setNegativeButton("Batal", (d, w) -> {
                    if (renderer == null) finish();
                });
        if (pesanGalat != null) pembangun.setMessage(pesanGalat);
        pembangun.show();
    }
}
