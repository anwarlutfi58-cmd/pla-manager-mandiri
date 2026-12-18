package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ContentValues;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinPdf;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Bagian PdfActivity: daftar berkas teks terpilih dan hasil pemilih berkas.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfActivity, bukan kelas tersendiri. */
abstract class PdfBerkasPilihan extends PdfPilihan {

    // ===== Daftar berkas =====
    void tampilkanButir() {
        wadahBerkas.removeAllViews();
        tvKosongBerkas.setVisibility(
                daftarButir.isEmpty() ? android.view.View.VISIBLE
                        : android.view.View.GONE);
        for (int i = 0; i < daftarButir.size(); i++) {
            final int indeks = i;
            Butir butir = daftarButir.get(i);
            Button tombol = Ui.tombol(this, wadahBerkas,
                    (i + 1) + ". " + butir.nama,
                    v -> dialogButir(indeks));
            tombol.setContentDescription(butir.nama
                    + ". Ketuk untuk pilihan: sunting di PLA Teks, ubah berkas"
                    + " ini saja, geser urutan, atau keluarkan dari daftar.");
        }
    }

    void dialogButir(int indeks) {
        if (indeks < 0 || indeks >= daftarButir.size()) return;
        Butir butir = daftarButir.get(indeks);
        List<String> pilihan = new ArrayList<>();
        pilihan.add("Sunting di PLA Teks");
        pilihan.add("Ubah Berkas Ini Saja ke PDF");
        if (indeks > 0) pilihan.add("Geser ke Atas");
        if (indeks < daftarButir.size() - 1) pilihan.add("Geser ke Bawah");
        pilihan.add("Keluarkan dari Daftar");
        new AlertDialog.Builder(this)
                .setTitle(butir.nama)
                .setItems(pilihan.toArray(new String[0]), (d, yang) -> {
                    switch (pilihan.get(yang)) {
                        case "Sunting di PLA Teks": {
                            Intent i = new Intent(this, TeksActivity.class);
                            i.putExtra("path", butir.berkas.getAbsolutePath());
                            startActivity(i);
                            break;
                        }
                        case "Ubah Berkas Ini Saja ke PDF":
                            jalankanUbah(Collections.singletonList(butir), null);
                            break;
                        case "Geser ke Atas":
                            Collections.swap(daftarButir, indeks, indeks - 1);
                            tampilkanButir();
                            break;
                        case "Geser ke Bawah":
                            Collections.swap(daftarButir, indeks, indeks + 1);
                            tampilkanButir();
                            break;
                        case "Keluarkan dari Daftar":
                            daftarButir.remove(indeks);
                            tampilkanButir();
                            break;
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == PILIH_TEKS) {
            List<Uri> daftarUri = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    daftarUri.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                daftarUri.add(data.getData());
            }
            if (daftarUri.isEmpty()) return;
            new Thread(() -> {
                List<Butir> baru = new ArrayList<>();
                for (Uri uri : daftarUri) {
                    Butir butir = salinUriKeCache(uri);
                    if (butir != null) baru.add(butir);
                }
                runOnUiThread(() -> {
                    if (hancur) return;
                    daftarButir.addAll(baru);
                    tampilkanButir();
                    umumkan("Ditambahkan " + baru.size() + " berkas. Total "
                            + daftarButir.size() + " berkas siap diubah.");
                });
            }).start();
        } else if (req == PILIH_PDF && data.getData() != null) {
            Uri uri = data.getData();
            new Thread(() -> {
                Butir butir = salinUriKeCache(uri);
                runOnUiThread(() -> {
                    if (hancur) return;
                    if (butir == null) toast("Berkas PDF tidak bisa dibaca.");
                    else suntingIsiPdf(butir.berkas);
                });
            }).start();
        }
    }

    Butir salinUriKeCache(Uri uri) {
        try {
            String nama = namaTampil(uri);
            if (nama == null || nama.isEmpty())
                nama = "teks_" + System.currentTimeMillis() + ".txt";
            String aman = nama.replaceAll("[\\\\/:*?\"<>|]", "_");
            File tujuan = new File(getCacheDir(), "txtpdf_" + aman);
            // Dua berkas bernama sama dari folder berbeda tidak boleh
            // saling menimpa di cache: yang kedua dapat nama unik,
            // nama tampilannya tetap nama asli.
            if (tujuan.exists())
                tujuan = new File(getCacheDir(), "txtpdf_"
                        + System.currentTimeMillis() + "_" + aman);
            try (InputStream masuk = getContentResolver().openInputStream(uri)) {
                if (masuk == null) return null;
                try (OutputStream keluar = new FileOutputStream(tujuan)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
                }
            }
            return new Butir(tujuan, nama);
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
