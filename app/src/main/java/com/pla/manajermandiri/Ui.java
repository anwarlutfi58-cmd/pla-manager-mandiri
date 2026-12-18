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
        b.setOnClickListener(klik);
        isi.addView(b, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }
    public static CheckBox centang(Activity a, LinearLayout isi, String label) {
        CheckBox c = new CheckBox(a);
        c.setText(label);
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
    /** Nada selesai disintesis sendiri. */
    public static void nadaSelesai(Context c) {
        if (!prefs(c).getBoolean("nada_selesai", true)) return;
        new Thread(() -> {
            try {
                int fs = 44100;
                double[] nada = {523.25, 659.25, 783.99, 1046.5};
                int per = fs * 13 / 100;
                short[] buf = new short[per * nada.length];
                for (int n = 0; n < nada.length; n++)
                    for (int i = 0; i < per; i++) {
                        double env = 1.0 - (double) i / per;
                        buf[n * per + i] = (short) (12000 * env
                                * Math.sin(2 * Math.PI * nada[n] * i / fs));
                    }
                AudioTrack t = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(fs)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(buf.length * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC).build();
                t.write(buf, 0, buf.length);
                t.play();
                Thread.sleep(700);
                t.release();
            } catch (Exception ignored) {}
        }).start();
    }
}
