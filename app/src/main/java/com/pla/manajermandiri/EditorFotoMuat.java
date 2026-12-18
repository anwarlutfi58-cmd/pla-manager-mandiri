package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.BlurMaskFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Bagian EditorFotoActivity: muat foto, dekode EXIF, tampilkan dan hasil pemilih gambar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorFotoActivity, bukan layar/kelas tersendiri. */
abstract class EditorFotoMuat extends EditorFotoPanel {
    // ---------- muat foto ----------
    void pilihGambar(int kode, boolean banyak) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (banyak) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, kode);
    }

    void muatDariBerkas(File f) {
        new Thread(() -> {
            try {
                byte[] data = bacaBerkas(f);
                muatDataFoto(data, f.getName());
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal memuat foto: " + e.getMessage()));
            }
        }).start();
    }

    /**
     * Muat foto dari data; DDS bermuka/mipmap banyak ditawarkan
     * semua mukanya lewat dialog pilihan berlabel jelas
     * (cubemap/array/volume + tiap tingkat mipmap), bukan
     * hanya muka pertama.
     */
    void muatDataFoto(byte[] data, String nama) throws Exception {
        if (com.pla.manajermandiri.mesin.MesinGambarFormat
                .adalahDds(data)) {
            java.util.List<com.pla.manajermandiri.mesin
                    .MesinGambarFormat.Gambar> semua =
                    com.pla.manajermandiri.mesin.MesinGambarFormat
                            .dekodeSemuaMukaDds(data);
            if (semua.size() > 1) {
                java.util.List<String> ket =
                        com.pla.manajermandiri.mesin
                                .MesinGambarFormat
                                .keteranganMukaDds(data);
                runOnUiThread(() -> pilihMukaDds(semua, ket, nama));
                return;
            }
        }
        Bitmap bmp = dekodeFoto(data, 2400);
        if (bmp == null) throw new Exception("foto tidak terbaca");
        runOnUiThread(() -> tampilkan(bmp, nama));
    }

    private void pilihMukaDds(
            java.util.List<com.pla.manajermandiri.mesin
                    .MesinGambarFormat.Gambar> semua,
            java.util.List<String> ket, String nama) {
        String[] label = new String[semua.size()];
        for (int i = 0; i < semua.size(); i++) {
            com.pla.manajermandiri.mesin.MesinGambarFormat.Gambar g =
                    semua.get(i);
            String k = i < ket.size() ? ket.get(i)
                    : "gambar " + (i + 1);
            label[i] = k + ", " + g.lebar + " kali " + g.tinggi
                    + " piksel";
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih muka DDS " + nama)
                .setItems(label, (dialog, pilihan) -> {
                    com.pla.manajermandiri.mesin
                            .MesinGambarFormat.Gambar g =
                            semua.get(pilihan);
                    Bitmap bmp = Bitmap.createBitmap(g.argb,
                            g.lebar, g.tinggi,
                            Bitmap.Config.ARGB_8888);
                    tampilkan(bmp, nama + " " + label[pilihan]);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    static byte[] bacaBerkas(File f) throws Exception {
        try (InputStream in = new java.io.FileInputStream(f)) {
            return bacaSemua(in);
        }
    }

    static byte[] bacaSemua(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        return o.toByteArray();
    }

    /** Dekode dengan batas sisi terpanjang + putar sesuai EXIF kamera.
     * BitmapFactory dulu (jpg/png/webp/gif/bmp/heic/heif/avif);
     * gagal, dekoder sendiri MesinGambarFormat (tiff/tga/pcx/ico/
     * dds/xbm/xpm/ppm/bmp/gif). */
    static Bitmap dekodeFoto(byte[] data, int maksSisi) {
        Bitmap hasilBawaan = dekodeFotoBawaan(data, maksSisi);
        if (hasilBawaan != null) return hasilBawaan;
        byte[] pngIco = com.pla.manajermandiri.mesin.MesinGambarFormat
                .pngDalamIco(data);
        if (pngIco != null) {
            Bitmap dariPng = dekodeFotoBawaan(pngIco, maksSisi);
            if (dariPng != null) return dariPng;
        }
        com.pla.manajermandiri.mesin.MesinGambarFormat.Gambar g =
                com.pla.manajermandiri.mesin.MesinGambarFormat.dekode(data);
        if (g == null) return null;
        Bitmap bmp = Bitmap.createBitmap(g.argb, g.lebar, g.tinggi,
                Bitmap.Config.ARGB_8888);
        int maks = Math.max(g.lebar, g.tinggi);
        if (maks > maksSisi) {
            int nw = Math.max(1, g.lebar * maksSisi / maks);
            int nh = Math.max(1, g.tinggi * maksSisi / maks);
            Bitmap kecil = Bitmap.createScaledBitmap(bmp, nw, nh, true);
            if (kecil != bmp) bmp.recycle();
            bmp = kecil;
        }
        return bmp;
    }

    static Bitmap dekodeFotoBawaan(byte[] data, int maksSisi) {
        BitmapFactory.Options batas = new BitmapFactory.Options();
        batas.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, batas);
        if (batas.outWidth <= 0 || batas.outHeight <= 0) return null;
        int sampel = 1;
        while (Math.max(batas.outWidth, batas.outHeight) / (sampel * 2) >= maksSisi)
            sampel *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sampel;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (bmp == null) return null;
        try {
            ExifInterface exif = new ExifInterface(new ByteArrayInputStream(data));
            int orientasi = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            Matrix m = new Matrix();
            switch (orientasi) {
                case ExifInterface.ORIENTATION_ROTATE_90: m.postRotate(90); break;
                case ExifInterface.ORIENTATION_ROTATE_180: m.postRotate(180); break;
                case ExifInterface.ORIENTATION_ROTATE_270: m.postRotate(270); break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: m.postScale(1, -1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE:
                    m.postRotate(90); m.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_TRANSVERSE:
                    m.postRotate(270); m.postScale(-1, 1); break;
                default: break;
            }
            if (!m.isIdentity()) {
                Bitmap hasil = Bitmap.createBitmap(bmp, 0, 0,
                        bmp.getWidth(), bmp.getHeight(), m, true);
                if (hasil != bmp) bmp.recycle();
                bmp = hasil;
            }
        } catch (Exception ignored) {}
        if (bmp.getConfig() != Bitmap.Config.ARGB_8888) {
            Bitmap salin = bmp.copy(Bitmap.Config.ARGB_8888, true);
            if (salin != null) { bmp.recycle(); bmp = salin; }
        }
        return bmp;
    }

    void tampilkan(Bitmap bmp, String nama) {
        gambar = bmp;
        pratinjau.setImageBitmap(bmp);
        String ket = "Foto " + nama + ", " + bmp.getWidth() + " kali "
                + bmp.getHeight() + " piksel";
        pratinjau.setContentDescription("Pratinjau " + ket);
    }

    boolean adaFoto() {
        if (gambar == null) { Ui.toast(this, "Pilih foto dulu"); return false; }
        return true;
    }

    static int[] pikselDari(Bitmap bmp) {
        int[] px = new int[bmp.getWidth() * bmp.getHeight()];
        bmp.getPixels(px, 0, bmp.getWidth(), 0, 0, bmp.getWidth(), bmp.getHeight());
        return px;
    }

    void gantiGambar(int[] px, int w, int h, String pesan) {
        Bitmap bmp = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        tampilkan(bmp, "hasil edit");
        if (pesan != null) Ui.toast(this, pesan);
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == 20) {
            Uri uri = data.getData();
            if (uri == null) return;
            new Thread(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    muatDataFoto(bacaSemua(in), "pilihan");
                } catch (Exception e) {
                    runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
                }
            }).start();
        } else if (req == 21) {
            List<Uri> daftar = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++)
                    daftar.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) daftar.add(data.getData());
            if (daftar.size() < 2) {
                Ui.toast(this, "Pilih minimal 2 foto untuk kolase.");
            } else {
                buatKolase(daftar.subList(0, Math.min(4, daftar.size())));
            }
        } else if (req == 22 || req == 23) {
            List<Uri> daftar = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++)
                    daftar.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) daftar.add(data.getData());
            if (!daftar.isEmpty()) prosesMassal(daftar, req == 22);
        }
    }
}
