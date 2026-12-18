package com.pla.manajermandiri;
import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.*;
/** Editor foto mandiri: terang/kontras, putar, potong, ukuran, simpan. */
public class EditorFotoActivity extends Activity {
    Bitmap gambar;
    TextView info;
    EditText kTerang, kKontras, kLebar;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Editor Foto");
        info = Ui.teks(this, isi, "Belum ada foto");
        Ui.tombol(this, isi, "Pilih foto", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 20);
        });
        kTerang = Ui.kolom(this, isi, "Kecerahan", "0", "tingkat", null);
        kKontras = Ui.kolom(this, isi, "Kontras", "100", "persen", null);
        Ui.tombol(this, isi, "Terapkan terang dan kontras", v -> ubahPiksel(
                MesinBerkas.terangKontras(piksel(), Ui.nilai(kTerang, 0),
                        Ui.nilai(kKontras, 100) / 100), gambar.getWidth(), gambar.getHeight()));
        Ui.tombol(this, isi, "Putar 90 derajat", v -> {
            if (gambar == null) { Ui.toast(this, "Pilih foto dulu"); return; }
            ubahPiksel(MesinBerkas.putar90(piksel(), gambar.getWidth(), gambar.getHeight()),
                    gambar.getHeight(), gambar.getWidth());
        });
        Ui.tombol(this, isi, "Potong tengah 50 persen", v -> {
            if (gambar == null) { Ui.toast(this, "Pilih foto dulu"); return; }
            int nw = gambar.getWidth() / 2, nh = gambar.getHeight() / 2;
            ubahPiksel(MesinBerkas.potongTengah(piksel(), gambar.getWidth(), gambar.getHeight(), 50), nw, nh);
        });
        kLebar = Ui.kolom(this, isi, "Lebar baru", "800", "piksel", null);
        Ui.tombol(this, isi, "Ubah ukuran", v -> {
            if (gambar == null) { Ui.toast(this, "Pilih foto dulu"); return; }
            int nw = Math.max(1, (int) Ui.nilai(kLebar, 800));
            int nh = Math.max(1, gambar.getHeight() * nw / gambar.getWidth());
            ubahPiksel(MesinBerkas.ubahUkuran(piksel(), gambar.getWidth(), gambar.getHeight(), nw, nh), nw, nh);
        });
        Ui.tombol(this, isi, "Simpan JPEG", v -> simpan(Bitmap.CompressFormat.JPEG, "jpg"));
        Ui.tombol(this, isi, "Simpan PNG", v -> simpan(Bitmap.CompressFormat.PNG, "png"));
        setContentView(Ui.layar(this, isi));
    }
    int[] piksel() {
        int[] px = new int[gambar.getWidth() * gambar.getHeight()];
        gambar.getPixels(px, 0, gambar.getWidth(), 0, 0, gambar.getWidth(), gambar.getHeight());
        return px;
    }
    void ubahPiksel(int[] px, int w, int h) {
        if (gambar == null) { Ui.toast(this, "Pilih foto dulu"); return; }
        gambar = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        info.setText("Foto " + w + " kali " + h + " piksel");
    }
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 20 || res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                gambar = BitmapFactory.decodeStream(in);
                runOnUiThread(() -> info.setText(gambar == null ? "Foto gagal dibaca"
                        : "Foto " + gambar.getWidth() + " kali " + gambar.getHeight() + " piksel"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    void simpan(Bitmap.CompressFormat format, String ext) {
        if (gambar == null) { Ui.toast(this, "Pilih foto dulu"); return; }
        new Thread(() -> {
            try {
                File folder = new File(Environment.getExternalStorageDirectory(), "PlaMandiri");
                folder.mkdirs();
                File tujuan = new File(folder, "hasil-foto." + ext);
                try (OutputStream o = new FileOutputStream(tujuan)) {
                    gambar.compress(format, 92, o);
                }
                runOnUiThread(() -> {
                    Ui.toast(this, "Tersimpan " + tujuan.getAbsolutePath()
                            + ", " + tujuan.length() + " byte");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
}
