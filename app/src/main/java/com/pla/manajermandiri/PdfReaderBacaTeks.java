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

/** Bagian PdfReaderActivity: Baca Teks halaman dan tindakan bagikan/buka PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfReaderActivity, bukan kelas tersendiri. */
abstract class PdfReaderBacaTeks extends PdfReaderHalaman {

    // ===== Baca teks: ekstrak per halaman, buka di PLA Teks =====
    void bacaTeks(boolean halamanIniSaja) {
        if (renderer == null || byteTerbuka == null) return;
        final int indeks = halamanKini;
        status(halamanIniSaja
                ? "Mengambil teks halaman " + (indeks + 1) + "..."
                : "Mengambil teks seluruh dokumen...");
        new Thread(() -> {
            String teks = null;
            boolean gagal = false;
            try {
                synchronized (kunciRender) {
                    List<String> perHalaman =
                            MesinBerkas.ekstrakTeksPdfPerHalaman(byteTerbuka);
                    if (halamanIniSaja) {
                        teks = indeks < perHalaman.size()
                                ? perHalaman.get(indeks) : "";
                    } else {
                        StringBuilder sb = new StringBuilder();
                        for (String halaman : perHalaman) {
                            if (halaman.isEmpty()) continue;
                            if (sb.length() > 0) sb.append('\n');
                            sb.append(halaman);
                        }
                        teks = sb.toString();
                    }
                }
            } catch (Throwable t) {
                gagal = true;
            }
            final String hasil = teks == null ? "" : teks;
            final boolean gagalAkhir = gagal;
            runOnUiThread(() -> {
                if (hancur) return;
                status("");
                if (gagalAkhir) {
                    toast("Teks PDF ini tidak bisa diambil.");
                    return;
                }
                if (hasil.trim().isEmpty()) {
                    new AlertDialog.Builder(this)
                            .setTitle("Tidak Ada Teks")
                            .setMessage(halamanIniSaja
                                    ? "Halaman ini tidak mempunyai teks yang bisa dibaca — kemungkinan isinya gambar atau hasil pindaian (scan). Halaman tetap bisa dilihat tampilannya di layar pembaca ini."
                                    : "Dokumen ini tidak mempunyai teks yang bisa dibaca — kemungkinan seluruh isinya gambar atau hasil pindaian (scan), bukan teks. Halaman-halamannya tetap bisa dilihat tampilannya di layar pembaca ini.")
                            .setPositiveButton("Tutup", null)
                            .show();
                    return;
                }
                try {
                    String dasar = namaBerkas;
                    if (dasar.endsWith(".pdf")) dasar = dasar.substring(0, dasar.length() - 4);
                    else if (dasar.endsWith(".PDF")) dasar = dasar.substring(0, dasar.length() - 4);
                    dasar = dasar.replaceAll("[\\\\/:*?\"<>|]", "_");
                    if (dasar.isEmpty()) dasar = "dokumen";
                    String akhiran = halamanIniSaja
                            ? "_halaman_" + (indeks + 1) : "_teks";
                    File berkasKerja = new File(getCacheDir(),
                            "pla_pdf_" + dasar + akhiran + ".txt");
                    Files.write(berkasKerja.toPath(),
                            hasil.getBytes(StandardCharsets.UTF_8));
                    umumkan("Teks dibuka di PLA Teks.");
                    Intent i = new Intent(this, TeksActivity.class);
                    i.putExtra("path", berkasKerja.getAbsolutePath());
                    startActivity(i);
                } catch (Throwable t) {
                    toast("Teks tidak bisa dibuka di PLA Teks.");
                }
            });
        }).start();
    }

    void bagikan() {
        if (berkas != null) bagikanBerkas(this, berkas, "application/pdf");
    }

    void bukaDiAplikasiLain() {
        if (berkas == null) return;
        try {
            Uri uri = uriPenyedia(this, berkas);
            Intent buka = new Intent(Intent.ACTION_VIEW);
            buka.setDataAndType(uri, "application/pdf");
            buka.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(buka, "Buka PDF dengan"));
        } catch (Exception e) {
            toast("Tidak ada aplikasi lain untuk membuka PDF ini.");
        }
    }
}
