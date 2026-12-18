package com.pla.manajermandiri;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.*;
/** Kompres dan ekstrak ZIP mandiri. */
public class ZipActivity extends Activity {
    TextView info;
    String path;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "ZIP");
        path = getIntent().getStringExtra("path");
        info = Ui.teks(this, isi, path != null ? path : "Pilih berkas ZIP untuk diekstrak");
        Ui.tombol(this, isi, "Pilih berkas ZIP", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 30);
        });
        Ui.tombol(this, isi, "Ekstrak ke folder PlaMandiri", v -> ekstrak());
        Ui.tombol(this, isi, "Kompres folder PlaMandiri jadi ZIP", v -> kompres());
        setContentView(Ui.layar(this, isi));
    }
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 30 || res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            try {
                File salin = new File(getCacheDir(), "pilihan.zip");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream o = new FileOutputStream(salin)) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                path = salin.getAbsolutePath();
                runOnUiThread(() -> info.setText("ZIP dipilih, ketuk Ekstrak"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    void ekstrak() {
        if (path == null) { Ui.toast(this, "Pilih ZIP dulu"); return; }
        new Thread(() -> {
            try {
                File tujuan = new File(Environment.getExternalStorageDirectory(), "PlaMandiri/ekstrak");
                tujuan.mkdirs();
                int n = MesinBerkas.ekstrakZip(new File(path), tujuan);
                runOnUiThread(() -> {
                    Ui.toast(this, n + " berkas diekstrak ke " + tujuan.getAbsolutePath());
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekstrak gagal: " + e.getMessage()));
            }
        }).start();
    }
    void kompres() {
        new Thread(() -> {
            try {
                File folder = new File(Environment.getExternalStorageDirectory(), "PlaMandiri");
                folder.mkdirs();
                File tujuan = new File(Environment.getExternalStorageDirectory(), "PlaMandiri.zip");
                MesinBerkas.kompresZip(folder, tujuan);
                runOnUiThread(() -> {
                    Ui.toast(this, "ZIP tersimpan " + tujuan.getAbsolutePath()
                            + ", " + tujuan.length() + " byte");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Kompres gagal: " + e.getMessage()));
            }
        }).start();
    }
}
