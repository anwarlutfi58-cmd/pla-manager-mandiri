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

/** Bagian PdfActivity: label dan dialog pilihan pengaturan konversi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PdfActivity, bukan kelas tersendiri. */
abstract class PdfPilihan extends PdfLayar {

    void segarkanLabelPengaturan() {
        aturLabel(btnMode, "Mode Konversi: "
                + NAMA_MODE[batasi(prefInt("pdf_mode", "pdf_mode", 1), 0, 2)]);
        aturLabel(btnKertas, "Ukuran Kertas: "
                + NAMA_KERTAS[batasi(prefInt("pdf_paper_size", "pdf_kertas", 0), 0, 2)]);
        aturLabel(btnOrientasi, "Orientasi: "
                + (prefBool("pdf_landscape", "pdf_rebah", false) ? "Rebah" : "Tegak"));
        aturLabel(btnMargin, "Margin: "
                + NAMA_MARGIN[batasi(prefInt("pdf_margin", "pdf_margin", 1), 0, 2)]);
        aturLabel(btnPerataan, "Perataan Teks: "
                + (prefBool("pdf_justify", "pdf_rata", false) ? "Rata Kanan-Kiri" : "Kiri"));
        aturLabel(btnJenisHuruf, "Jenis Huruf: "
                + (prefBool("pdf_mono_font", "pdf_mono", false)
                        ? "Monospace (untuk kode)" : "Biasa"));
        int ukuran = batasi(prefInt("pdf_font_size", "pdf_ukuran_huruf", 12), 9, 20);
        tvUkuranHuruf.setText("Ukuran Huruf: " + ukuran + " poin");
        seekUkuran.setContentDescription("Ukuran huruf PDF, " + ukuran + " poin");
        int spasi = batasi(prefInt("pdf_line_spacing", "pdf_spasi_baris", 140), 100, 200);
        tvSpasiBaris.setText("Spasi Baris: " + formatSpasi(spasi) + " kali");
        seekSpasi.setContentDescription(
                "Spasi baris PDF, " + formatSpasi(spasi) + " kali");
    }

    void dialogPilihan(String judul, String[] pilihan, int kini,
                               java.util.function.IntConsumer dipilih) {
        new AlertDialog.Builder(this)
                .setTitle(judul)
                .setSingleChoiceItems(pilihan, batasi(kini, 0, pilihan.length - 1),
                        (d, yang) -> { dipilih.accept(yang); d.dismiss(); })
                .setNegativeButton("Batal", null)
                .show();
    }

    CheckBox centangTersimpan(LinearLayout wadah, String label,
                                      String kunci, String kunciLamaMandiri,
                                      boolean bawaan) {
        CheckBox centang = Ui.centang(this, wadah, label);
        // Label persis lama; keadaan tercentang diumumkan TalkBack
        // sendiri, tidak ditulis ulang di deskripsi (anti dobel).
        centang.setContentDescription(label);
        centang.setChecked(prefBool(kunci, kunciLamaMandiri, bawaan));
        centang.setOnCheckedChangeListener((v, nyala) -> {
            v.setContentDescription(label);
            prefs().edit().putBoolean(kunci, nyala).apply();
        });
        return centang;
    }

    EditText kolomTeksTersimpan(LinearLayout wadah, String label,
                                        String petunjuk, String deskripsi,
                                        String kunci, String kunciLamaMandiri) {
        Ui.teks(this, wadah, label);
        EditText kolom = new EditText(this);
        kolom.setHint(petunjuk);
        kolom.setContentDescription(deskripsi);
        kolom.setInputType(kunci.equals("pdf_author")
                ? InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                : InputType.TYPE_CLASS_TEXT);
        kolom.setSingleLine(true);
        kolom.setText(prefTeks(kunci, kunciLamaMandiri));
        kolom.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) {
                prefs().edit().putString(kunci, s.toString().trim()).apply();
            }
        });
        wadah.addView(kolom);
        return kolom;
    }
}
