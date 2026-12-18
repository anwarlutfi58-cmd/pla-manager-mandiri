package com.pla.manajermandiri;

import android.app.Activity;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.*;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.util.Locale;

/** Bagian tampilan Ui: ukuran dp, prefs, layar/judul/teks/tombol/
 * centang/kolom nilai dan toast. Ukuran bawaan persis lama ada di sini;
 * ubah tampilan bersama hanya di berkas ini.
 * Kelas induk Ui, bukan kelas tersendiri. */
abstract class UiTampilan {
    /** dp menjadi piksel layar ini. */
    public static int dp(Context c, int nilai) {
        return Math.round(nilai * c.getResources().getDisplayMetrics().density);
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pla_mandiri", Context.MODE_PRIVATE);
    }
    public static ScrollView layar(Activity a, LinearLayout isi) {
        isi.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(a, 16);
        isi.setPadding(pad, pad, pad, pad);
        ScrollView s = new ScrollView(a);
        s.addView(isi);
        return s;
    }
    public static TextView judul(Activity a, LinearLayout isi, String teks) {
        TextView t = new TextView(a);
        t.setText(teks); t.setTextSize(18);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setContentDescription(teks);
        WarnaAksen.terapkanJudul(a, t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(a, 12);
        isi.addView(t, lp);
        return t;
    }
    public static TextView teks(Activity a, LinearLayout isi, String teks) {
        TextView t = new TextView(a);
        t.setText(teks); t.setTextSize(14);
        isi.addView(t);
        return t;
    }

    /**
     * Ukuran tombol persis lama untuk tombol yang dibuat langsung
     * oleh layar (bukan lewat tombol()): 14sp, tidak huruf kapital
     * semua (tema Material lama begitu; tema bawaan mandiri membuat
     * semua label kapital dan terlihat besar), tinggi minimum
     * 48dp, padding samping 16dp.
     */
    public static void rapikanTombol(Context c, Button b) {
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setMinHeight(dp(c, 48));
        b.setMinimumHeight(dp(c, 48));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
    }

    public static Button tombol(Activity a, LinearLayout isi, String label, View.OnClickListener klik) {
        Button b = new Button(a);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(a, b);
        rapikanTombol(a, b);
        b.setOnClickListener(klik);
        isi.addView(b, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }
    /**
     * Centang: contentDescription = label SAJA. TalkBack mengumumkan
     * keadaan tercentang/tidak dari keadaan widgetnya sendiri, jadi
     * menambah ", tercentang" membuat keadaan terbaca DOBEL.
     */
    public static CheckBox centang(Activity a, LinearLayout isi, String label) {
        CheckBox c = new CheckBox(a);
        c.setText(label);
        WarnaAksen.terapkan(a, c);
        c.setContentDescription(label);
        c.setChecked(false); // bawaan mati, pengguna yang mencentang
        isi.addView(c);
        return c;
    }
    /**
     * Kolom nilai: langsung berlaku saat diketik, tanpa Enter.
     * Label di atas kolom menyebut nama+satuan; contentDescription
     * kolom juga nama+satuan saja (tanpa awalan "Kolom" dan tanpa
     * nilai kini yang diulang-ulang), supaya nama tidak dobel saat
     * TalkBack menyapu label lalu kolomnya.
     */
    public static EditText kolom(Activity a, LinearLayout isi, String label, String nilaiAwal,
                                 String satuan, java.util.function.DoubleConsumer berubah) {
        teks(a, isi, label + " (" + satuan + ")");
        EditText e = new EditText(a);
        e.setText(nilaiAwal);
        // Kolom isian persis kolom cari lama: 14sp, padding 12dp,
        // tinggi 48dp (penggeser lama setinggi 48dp).
        e.setTextSize(14);
        e.setMinHeight(dp(a, 48));
        e.setPadding(dp(a, 12), dp(a, 8), dp(a, 12), dp(a, 8));
        WarnaAksen.terapkan(a, e);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setContentDescription(label + " (" + satuan + ")");
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                // Kosong/tidak sah (minus saja, NaN, Infinity, angka
                // raksasa) TIDAK diteruskan: nilai sah terakhir tetap
                // berlaku, pratinjau tidak kosong/crash di tengah ketik.
                Double v = com.pla.manajermandiri.mesin.MesinKolomSaklar
                        .parseKolom(s.toString());
                if (v != null && berubah != null) berubah.accept(v);
            }
        });
        isi.addView(e);
        return e;
    }
    public static double nilai(EditText e, double bawaan) {
        Double v = com.pla.manajermandiri.mesin.MesinKolomSaklar
                .parseKolom(e.getText().toString());
        return v != null ? v : bawaan;
    }
    public static void toast(Context c, String pesan) {
        Toast.makeText(c, pesan, Toast.LENGTH_SHORT).show();
    }
    public static void toastPanjang(Context c, String pesan) {
        Toast.makeText(c, pesan, Toast.LENGTH_LONG).show();
    }
}
