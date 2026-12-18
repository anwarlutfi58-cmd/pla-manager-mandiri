package com.pla.manajermandiri;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
/** Editor teks mandiri. */
public class TeksActivity extends Activity {
    EditText editor;
    String path;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Editor Teks");
        path = getIntent().getStringExtra("path");
        editor = new EditText(this);
        editor.setContentDescription("Kolom isi teks");
        editor.setMinLines(12);
        editor.setGravity(android.view.Gravity.TOP);
        isi.addView(editor);
        if (path != null) new Thread(() -> {
            try {
                String teks = new String(Files.readAllBytes(new File(path).toPath()),
                        StandardCharsets.UTF_8);
                runOnUiThread(() -> editor.setText(teks));
            } catch (Exception ignored) {}
        }).start();
        Ui.tombol(this, isi, "Simpan", v -> simpan());
        Ui.tombol(this, isi, "Hitung baris dan kata", v -> {
            String t = editor.getText().toString();
            int baris = t.isEmpty() ? 0 : t.split("\n", -1).length;
            int kata = t.trim().isEmpty() ? 0 : t.trim().split("\\s+").length;
            Ui.toast(this, baris + " baris, " + kata + " kata, " + t.length() + " huruf");
        });
        Ui.tombol(this, isi, "Jadikan PDF", v -> {
            Intent i = new Intent(this, PdfActivity.class);
            i.putExtra("teks", editor.getText().toString());
            startActivity(i);
        });
        setContentView(Ui.layar(this, isi));
    }
    void simpan() {
        new Thread(() -> {
            try {
                File tujuan = path != null ? new File(path)
                        : new File(new File(Environment.getExternalStorageDirectory(), "PlaMandiri"),
                                "catatan.txt");
                if (tujuan.getParentFile() != null) tujuan.getParentFile().mkdirs();
                Files.write(tujuan.toPath(),
                        editor.getText().toString().getBytes(StandardCharsets.UTF_8));
                path = tujuan.getAbsolutePath();
                runOnUiThread(() -> { Ui.toast(this, "Tersimpan " + path); Ui.nadaSelesai(this); });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
}
