package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Bagian EditorVideoActivity: olah bingkai, warna lama, watermark dan piksel video dasar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoOlahBingkai extends EditorVideoPenyedia {
    /** Potong tengah ke rasio tujuan / putar 90, lalu warna+filter+efek+teks. */
    Bitmap olahBingkai(Bitmap mentah, int lebar, int tinggi, boolean lengkap,
                       boolean putar90, Setelan s) {
        Bitmap keluar = Bitmap.createBitmap(lebar, tinggi, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(keluar);
        if (putar90) {
            Matrix m = new Matrix();
            m.postRotate(90);
            float skala = Math.max(lebar / (float) mentah.getHeight(),
                    tinggi / (float) mentah.getWidth());
            m.postScale(skala, skala);
            m.postTranslate(lebar / 2f, tinggi / 2f);
            // titik tengah sumber dipindah ke titik tengah tujuan
            Matrix geser = new Matrix();
            geser.postTranslate(-mentah.getWidth() / 2f, -mentah.getHeight() / 2f);
            geser.postConcat(m);
            c.drawBitmap(mentah, geser, new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            double rasioTujuan = lebar / (double) tinggi;
            double rasioSumber = mentah.getWidth() / (double) mentah.getHeight();
            Rect sumberRect;
            if (rasioSumber > rasioTujuan) {
                int w = (int) (mentah.getHeight() * rasioTujuan);
                int x = (mentah.getWidth() - w) / 2;
                sumberRect = new Rect(x, 0, x + w, mentah.getHeight());
            } else {
                int h = (int) (mentah.getWidth() / rasioTujuan);
                int y = (mentah.getHeight() - h) / 2;
                sumberRect = new Rect(0, y, mentah.getWidth(), y + h);
            }
            c.drawBitmap(mentah, sumberRect, new Rect(0, 0, lebar, tinggi),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
        }
        if (!lengkap) return keluar;
        boolean warnaBerubah = s.kecerahan != 100 || s.kontras != 100
                || s.saturasi != 100;
        if (warnaBerubah || filterIdx != 0 || (efekIdx >= 1 && efekIdx <= 13)) {
            int[] px = new int[lebar * tinggi];
            keluar.getPixels(px, 0, lebar, 0, 0, lebar, tinggi);
            if (warnaBerubah) px = warnaLama(px, s.kecerahan, s.kontras,
                    s.saturasi);
            px = EditorVideoFilterEfek.filterVideo(px, lebar, tinggi, filterIdx);
            px = EditorVideoFilterEfek.efekVideo(px, lebar, tinggi, efekIdx);
            keluar.setPixels(px, 0, lebar, 0, 0, lebar, tinggi);
        }
        if (!s.teks.isEmpty()) gambarWatermark(keluar, s.teks);
        return keluar;
    }

    /** Rumus warna lama: saturasi matrix dulu, lalu
     *  scale = brightness * contrast, translate = (-0.5*scale + 0.5)*255. */
    static int[] warnaLama(int[] px, double kecerahan, double kontras,
            double saturasi) {
        double sat = saturasi / 100.0;
        double scale = (kecerahan / 100.0) * (kontras / 100.0);
        double translate = (-0.5 * scale + 0.5) * 255;
        double inv = 1 - sat;
        double rR = 0.213 * inv + sat, rG = 0.715 * inv, rB = 0.072 * inv;
        double gR = 0.213 * inv, gG = 0.715 * inv + sat, gB = 0.072 * inv;
        double bR = 0.213 * inv, bG = 0.715 * inv, bB = 0.072 * inv + sat;
        return petakan(px, px.length, 1, (r, g, b, x, y) -> rgb(
                (rR * r + rG * g + rB * b) * scale + translate,
                (gR * r + gG * g + gB * b) * scale + translate,
                (bR * r + bG * g + bB * b) * scale + translate));
    }

    void gambarWatermark(Bitmap bmp, String teks) {
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(NILAI_WARNA_TEKS[warnaTeksIdx]);
        p.setTextSize(36);
        int kolom = posisiTeksIdx % 3, baris = posisiTeksIdx / 3;
        float lebarTeks = p.measureText(teks);
        float x = kolom == 0 ? 20
                : kolom == 1 ? (bmp.getWidth() - lebarTeks) / 2f
                : bmp.getWidth() - lebarTeks - 20;
        Paint.FontMetrics fm = p.getFontMetrics();
        float tinggiTeks = fm.descent - fm.ascent;
        float atas = baris == 0 ? 20
                : baris == 1 ? (bmp.getHeight() - tinggiTeks) / 2f
                : bmp.getHeight() - tinggiTeks - 20;
        Paint kotak = new Paint();
        kotak.setColor(0x80000000); // box hitam 0,5 persis lama
        c.drawRect(x - 8, atas - 4, x + lebarTeks + 8, atas + tinggiTeks + 4,
                kotak);
        c.drawText(teks, x, atas - fm.ascent, p);
    }

    // ---------- piksel video ----------
    static double jepit(double v, double min, double maks) {
        return Math.max(min, Math.min(maks, v));
    }

    static int jepit255(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    static int[] petakan(int[] px, int w, int h, UbahPiksel u) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                out[y * w + x] = (p & 0xFF000000)
                        | (u.ubah((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF, x, y)
                                & 0xFFFFFF);
            }
        return out;
    }

    static int rgb(double r, double g, double b) {
        return (jepit255(r) << 16) | (jepit255(g) << 8) | jepit255(b);
    }

    static double abu(int r, int g, int b) { return 0.299 * r + 0.587 * g + 0.114 * b; }

    static int[] saturasiPiksel(int[] px, double faktor) {
        return petakan(px, px.length, 1, (r, g, b, x, y) -> {
            double a = abu(r, g, b);
            return rgb(a + (r - a) * faktor, a + (g - a) * faktor,
                    a + (b - a) * faktor);
        });
    }

    static int[] posterize(int[] px, int tingkat) {
        return petakan(px, px.length, 1, (r, g, b, x, y) -> rgb(
                Math.round(r / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1),
                Math.round(g / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1),
                Math.round(b / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1)));
    }

    static int[] vignette(int[] px, int w, int h, double kuat) {
        double cx = w / 2.0, cy = h / 2.0;
        double maks = Math.sqrt(cx * cx + cy * cy);
        return petakan(px, w, h, (r, g, b, x, y) -> {
            double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy)) / maks;
            double f = 1 - kuat * d * d;
            return rgb(r * f, g * f, b * f);
        });
    }

    static int[] hitamPutih(int[] px, int w, int h) {
        return petakan(px, w, h, (r, g, b, x, y) -> {
            int a = jepit255(abu(r, g, b)); return rgb(a, a, a);
        });
    }

    static int[] sepia(int[] px, int w, int h) {
        return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                r * 0.393 + g * 0.769 + b * 0.189,
                r * 0.349 + g * 0.686 + b * 0.168,
                r * 0.272 + g * 0.534 + b * 0.131));
    }

    static int[] vintage(int[] px, int w, int h) {
        int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                (r * 0.6 + g * 0.4) * 0.95 + 18,
                (r * 0.3 + g * 0.6 + b * 0.1) * 0.9 + 12,
                (g * 0.3 + b * 0.6) * 0.8 + 5));
        return vignette(s, w, h, 0.45);
    }

    static int[] invert(int[] px, int w, int h) {
        return petakan(px, w, h, (r, g, b, x, y) -> rgb(255 - r, 255 - g, 255 - b));
    }

    static int[] blurKotak(int[] px, int w, int h, int radius) {
        if (radius < 1) return px;
        int[] tmp = new int[px.length];
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                long sr = 0, sg = 0, sb = 0;
                int n = 0;
                for (int dx = -radius; dx <= radius; dx++) {
                    int xx = Math.max(0, Math.min(w - 1, x + dx));
                    int p = px[y * w + xx];
                    sr += (p >> 16) & 0xFF; sg += (p >> 8) & 0xFF; sb += p & 0xFF;
                    n++;
                }
                tmp[y * w + x] = (px[y * w + x] & 0xFF000000)
                        | rgb(sr / (double) n, sg / (double) n, sb / (double) n);
            }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                long sr = 0, sg = 0, sb = 0;
                int n = 0;
                for (int dy = -radius; dy <= radius; dy++) {
                    int yy = Math.max(0, Math.min(h - 1, y + dy));
                    int p = tmp[yy * w + x];
                    sr += (p >> 16) & 0xFF; sg += (p >> 8) & 0xFF; sb += p & 0xFF;
                    n++;
                }
                out[y * w + x] = (tmp[y * w + x] & 0xFF000000)
                        | rgb(sr / (double) n, sg / (double) n, sb / (double) n);
            }
        return out;
    }

    static int[] campurPiksel(int[] a, int[] b, double bobotB) {
        int[] out = new int[a.length];
        for (int i = 0; i < a.length; i++) {
            int pa = a[i], pb = b[i];
            out[i] = (pa & 0xFF000000) | rgb(
                    ((pa >> 16) & 0xFF) * (1 - bobotB) + ((pb >> 16) & 0xFF) * bobotB,
                    ((pa >> 8) & 0xFF) * (1 - bobotB) + ((pb >> 8) & 0xFF) * bobotB,
                    (pa & 0xFF) * (1 - bobotB) + (pb & 0xFF) * bobotB);
        }
        return out;
    }

    static int[] tajamkan(int[] px, int w, int h, double kuat) {
        int[] kabur = blurKotak(px, w, h, 1);
        int[] out = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            int pa = px[i], pb = kabur[i];
            out[i] = (pa & 0xFF000000) | rgb(
                    ((pa >> 16) & 0xFF) + (((pa >> 16) & 0xFF) - ((pb >> 16) & 0xFF)) * kuat,
                    ((pa >> 8) & 0xFF) + (((pa >> 8) & 0xFF) - ((pb >> 8) & 0xFF)) * kuat,
                    (pa & 0xFF) + ((pa & 0xFF) - (pb & 0xFF)) * kuat);
        }
        return out;
    }
}
