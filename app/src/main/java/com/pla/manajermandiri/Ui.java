package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

/** Pembantu tampilan buatan sendiri: daftar vertikal, kolom nilai, label jelas. */
public final class Ui {
    private Ui() {}
    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pla_mandiri", Context.MODE_PRIVATE);
    }
    public static ScrollView layar(Activity a, LinearLayout isi) {
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 24, 24, 24);
        ScrollView s = new ScrollView(a);
        s.addView(isi);
        return s;
    }
    public static TextView judul(Activity a, LinearLayout isi, String teks) {
        TextView t = new TextView(a);
        t.setText(teks); t.setTextSize(20);
        t.setContentDescription(teks);
        WarnaAksen.terapkanJudul(a, t);
        isi.addView(t);
        return t;
    }
    public static TextView teks(Activity a, LinearLayout isi, String teks) {
        TextView t = new TextView(a);
        t.setText(teks); t.setTextSize(16);
        isi.addView(t);
        return t;
    }
    public static Button tombol(Activity a, LinearLayout isi, String label, View.OnClickListener klik) {
        Button b = new Button(a);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(a, b);
        b.setOnClickListener(klik);
        isi.addView(b, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }
    public static CheckBox centang(Activity a, LinearLayout isi, String label) {
        CheckBox c = new CheckBox(a);
        c.setText(label);
        WarnaAksen.terapkan(a, c);
        c.setContentDescription(label + ", tidak tercentang");
        c.setChecked(false); // bawaan mati, pengguna yang mencentang
        c.setOnCheckedChangeListener((v, on) ->
                v.setContentDescription(label + (on ? ", tercentang" : ", tidak tercentang")));
        isi.addView(c);
        return c;
    }
    /** Kolom nilai: langsung berlaku saat diketik, tanpa Enter. */
    public static EditText kolom(Activity a, LinearLayout isi, String label, String nilaiAwal,
                                 String satuan, java.util.function.DoubleConsumer berubah) {
        TextView t = teks(a, isi, label + " (" + satuan + ")");
        EditText e = new EditText(a);
        e.setText(nilaiAwal);
        WarnaAksen.terapkan(a, e);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setContentDescription("Kolom " + label + ", kini " + nilaiAwal + " " + satuan);
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                try {
                    double v = Double.parseDouble(s.toString().replace(',', '.'));
                    e.setContentDescription("Kolom " + label + ", kini " + s + " " + satuan);
                    if (berubah != null) berubah.accept(v);
                } catch (Exception ignored) {}
            }
        });
        isi.addView(e);
        return e;
    }
    public static double nilai(EditText e, double bawaan) {
        try { return Double.parseDouble(e.getText().toString().replace(',', '.')); }
        catch (Exception ex) { return bawaan; }
    }
    public static void toast(Context c, String pesan) {
        Toast.makeText(c, pesan, Toast.LENGTH_SHORT).show();
    }

    /**
     * Jalur berkas dari Intent aplikasi lain ("Buka dengan"/"Bagikan",
     * persis pla-Manager lama): extra "path"/"file_path" dipakai apa
     * adanya; data file:// dipakai jalurnya; data/EXTRA_STREAM
     * content:// disalin ke cache aplikasi (nama asli dipertahankan)
     * lalu jalurnya dikembalikan. Null bila tidak ada berkas masuk.
     */
    public static String pathDariIntent(Activity a, String namaCadangan) {
        try {
            android.content.Intent i = a.getIntent();
            if (i == null) return null;
            String p = i.getStringExtra("path");
            if (p == null || p.isEmpty()) p = i.getStringExtra("file_path");
            if (p != null && !p.isEmpty()) return p;
            android.net.Uri uri = i.getData();
            if (uri == null) {
                Object aliran = i.getParcelableExtra(android.content.Intent.EXTRA_STREAM);
                if (aliran instanceof android.net.Uri) uri = (android.net.Uri) aliran;
            }
            if (uri == null) return null;
            return pathDariUri(a, uri, namaCadangan);
        } catch (Exception e) { return null; }
    }

    /** Satu Uri masuk menjadi jalur berkas nyata (salin ke cache bila perlu). */
    public static String pathDariUri(Activity a, android.net.Uri uri, String namaCadangan) {
        try {
            if (uri == null) return null;
            if ("file".equals(uri.getScheme()) && uri.getPath() != null
                    && new java.io.File(uri.getPath()).exists())
                return uri.getPath();
            String nama = namaTampilan(a, uri);
            if (nama == null || nama.isEmpty()) nama = namaCadangan;
            nama = nama.replaceAll("[^A-Za-z0-9._-]", "_");
            java.io.File tujuan = new java.io.File(a.getCacheDir(), "masuk-" + nama);
            try (java.io.InputStream in = a.getContentResolver().openInputStream(uri);
                 java.io.OutputStream out = new java.io.FileOutputStream(tujuan)) {
                if (in == null) return null;
                byte[] buf = new byte[16384]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return tujuan.getAbsolutePath();
        } catch (Exception e) { return null; }
    }

    static String namaTampilan(Activity a, android.net.Uri uri) {
        android.database.Cursor c = null;
        try {
            c = a.getContentResolver().query(uri,
                    new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                    null, null, null);
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        } finally { if (c != null) c.close(); }
        String seg = uri.getLastPathSegment();
        return seg == null ? null : seg;
    }
    /**
     * Nada selesai SAMA PERSIS pla-Manager lama: arpeggio C mayor
     * C5-E5-G5-C6 + akord penutup, 1,05 detik, disintesis sendiri
     * (MesinSuara). Hanya bunyi saat operasi benar-benar berhasil
     * dan saklar "Suara Selesai Operasi Berkas" menyala (bawaan
     * menyala). Tidak pernah menggagalkan operasi.
     */
    public static void nadaSelesai(Context c) {
        try {
            if (!prefs(c).getBoolean("nada_selesai", true)) return;
        } catch (Exception e) { return; }
        new Thread(() -> {
            try {
                short[] buf = com.pla.manajermandiri.mesin.MesinSuara.pcmNadaSelesai();
                AudioTrack t = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setSampleRate(com.pla.manajermandiri.mesin.MesinSuara.SAMPLE_RATE)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(buf.length * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC).build();
                t.write(buf, 0, buf.length);
                t.play();
                Thread.sleep(1200);
                t.release();
            } catch (Exception ignored) {}
        }).start();
    }
}
