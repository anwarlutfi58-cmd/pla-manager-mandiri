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

/** Bagian dasar PLA Teks: field editor, prefs, tombol ikon dan
 * ikon gambar sendiri. Keadaan bersama di berkas ini.
 * Kelas induk TeksActivity, bukan kelas tersendiri. */
abstract class TeksDasar extends Activity {
    EditText editor;
    TextView gutter, tvNama;
    ScrollView gulungEditor;
    HorizontalScrollView gulungMendatar;
    Button btnNomorBaris, btnBungkus;
    File berkas;
    Uri uriSumber;
    String namaBerkas = "";
    boolean diubah;
    boolean memuat;
    // Charset+BOM berkas asal dipertahankan saat simpan
    // (MesinTeksDokumen); dokumenBaca = isi dokumen kantor dibaca
    // sebagai teks, simpan membuat salinan .txt di sampingnya.
    String charsetBerkas = "UTF-8";
    boolean bomBerkas = false;
    boolean dokumenBaca = false;
    boolean tampilNomor = true;
    boolean bungkusKata = true;
    int ukuranHuruf = 16;
    int indeksCariTerakhir = -1;

    int dp(float nilai) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, nilai, getResources().getDisplayMetrics()));
    }

    SharedPreferences prefs() { return Ui.prefs(this); }

    boolean prefBool(String kunci, String kunciLamaMandiri, boolean bawaan) {
        SharedPreferences p = prefs();
        if (p.contains(kunci)) return p.getBoolean(kunci, bawaan);
        return p.getBoolean(kunciLamaMandiri, bawaan);
    }

    ImageButton tombolIkon(Bitmap ikon, String deskripsi, int ukuranDp) {
        ImageButton tombol = new ImageButton(this);
        tombol.setImageDrawable(new BitmapDrawable(getResources(), ikon));
        tombol.setContentDescription(deskripsi);
        tombol.setBackground(null);
        tombol.setLayoutParams(new LinearLayout.LayoutParams(dp(ukuranDp), dp(ukuranDp)));
        return tombol;
    }

    Button tombolAlat(LinearLayout wadah, String label,
                              View.OnClickListener klik) {
        Button tombol = new Button(this);
        tombol.setText(label);
        tombol.setAllCaps(false);
        tombol.setContentDescription(label);
        tombol.setOnClickListener(klik);
        WarnaAksen.terapkan(this, tombol);
        wadah.addView(tombol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return tombol;
    }

    /** Ikon panah kembali digambar sendiri (nol pustaka). */
    Bitmap ikonPanahKembali() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStyle(Paint.Style.STROKE);
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        cat.setStrokeJoin(Paint.Join.ROUND);
        Path jalur = new Path();
        jalur.moveTo(ukuran * 0.62f, ukuran * 0.18f);
        jalur.lineTo(ukuran * 0.34f, ukuran * 0.5f);
        jalur.lineTo(ukuran * 0.62f, ukuran * 0.82f);
        kanvas.drawPath(jalur, cat);
        return bmp;
    }

    /** Ikon disket simpan digambar sendiri (nol pustaka). */
    Bitmap ikonDisket() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        float a = ukuran * 0.14f, b = ukuran * 0.86f;
        Path badan = new Path();
        badan.moveTo(a, a);
        badan.lineTo(b - ukuran * 0.22f, a);
        badan.lineTo(b, a + ukuran * 0.22f);
        badan.lineTo(b, b);
        badan.lineTo(a, b);
        badan.close();
        kanvas.drawPath(badan, cat);
        Paint lubang = new Paint(Paint.ANTI_ALIAS_FLAG);
        lubang.setColor(0xFFFFFFFF);
        kanvas.drawRect(ukuran * 0.3f, a, ukuran * 0.66f, ukuran * 0.42f, lubang);
        kanvas.drawRect(ukuran * 0.26f, ukuran * 0.56f, ukuran * 0.74f, b, lubang);
        return bmp;
    }
}
