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

/** Bagian EditorFotoActivity: terapkan warna/filter/efek/ukuran dan piksel foto dasar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorFotoActivity, bukan layar/kelas tersendiri. */
abstract class EditorFotoTerapkan extends EditorFotoPutarTeksGosok {
    // ---------- terapkan warna + filter + efek + ukuran ----------
    void terapkanEfek() {
        if (!adaFoto()) return;
        final Bitmap sumber = gambar;
        final double kecerahan = jepit(Ui.nilai(kKecerahan, 100), 0, 200);
        final double kontras = jepit(Ui.nilai(kKontras, 100), 0, 200);
        final double saturasi = jepit(Ui.nilai(kSaturasi, 100), 0, 200);
        final int fIdx = filterIdx, eIdx = efekIdx;
        // Terapkan SELALU mengubah ukuran ke spinner/preset, persis lama.
        final int lebarBaru = NILAI_UKURAN[lebarIdx];
        final int tinggiBaru;
        switch (presetIdx) {
            case 1: tinggiBaru = lebarBaru; break;
            case 2: tinggiBaru = lebarBaru * 4 / 3; break;
            case 3: tinggiBaru = lebarBaru * 6 / 4; break;
            case 4: tinggiBaru = lebarBaru * 9 / 16; break;
            default: tinggiBaru = NILAI_UKURAN[tinggiIdx]; break;
        }
        new Thread(() -> {
            try {
                int w = sumber.getWidth(), h = sumber.getHeight();
                int[] px = pikselDari(sumber);
                px = warnaLama(px, kecerahan, kontras, saturasi);
                px = EditorFotoFilterEfek.terapkanFilter(px, w, h, fIdx);
                px = EditorFotoFilterEfek.terapkanEfekFoto(px, w, h, eIdx);
                if (lebarBaru != w || tinggiBaru != h) {
                    px = MesinBerkas.ubahUkuran(px, w, h, lebarBaru, tinggiBaru);
                    w = lebarBaru; h = tinggiBaru;
                }
                final int[] hasilPx = px;
                final int hasilW = w, hasilH = h;
                // Pilihan warna/filter/efek/ukuran DIPERTAHANKAN, persis lama.
                runOnUiThread(() -> gantiGambar(hasilPx, hasilW, hasilH,
                        "Filter dan Efek Diterapkan!"));
            } catch (OutOfMemoryError e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Memori tidak cukup, perkecil ukuran foto dulu"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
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

    static double jepit(double v, double min, double maks) {
        return Math.max(min, Math.min(maks, v));
    }

    static int jepit255(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    static int[] petakan(int[] px, int w, int h, UbahPiksel u) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                out[y * w + x] = (p & 0xFF000000)
                        | (u.ubah((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF, x, y)
                                & 0xFFFFFF);
            }
        }
        return out;
    }

    static int rgb(double r, double g, double b) {
        return (jepit255(r) << 16) | (jepit255(g) << 8) | jepit255(b);
    }

    static double abu(int r, int g, int b) { return 0.299 * r + 0.587 * g + 0.114 * b; }

    static int[] saturasiPiksel(int[] px, double faktor) {
        int w = px.length; // w/h tidak penting untuk peta per piksel ini
        return petakan(px, w, 1, (r, g, b, x, y) -> {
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

    /** Blur kotak terpisah (horizontal lalu vertikal), radius piksel. */
    static int[] blurKotak(int[] px, int w, int h, int radius) {
        if (radius < 1) return px;
        int[] tmp = new int[px.length];
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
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
        }
        for (int y = 0; y < h; y++) {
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
        }
        return out;
    }

    static int[] konvolusi(int[] px, int w, int h, double[] kernel, double pembagi) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double sr = 0, sg = 0, sb = 0;
                int k = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++, k++) {
                        int xx = Math.max(0, Math.min(w - 1, x + dx));
                        int yy = Math.max(0, Math.min(h - 1, y + dy));
                        int p = px[yy * w + xx];
                        sr += ((p >> 16) & 0xFF) * kernel[k];
                        sg += ((p >> 8) & 0xFF) * kernel[k];
                        sb += (p & 0xFF) * kernel[k];
                    }
                }
                out[y * w + x] = (px[y * w + x] & 0xFF000000)
                        | rgb(sr / pembagi, sg / pembagi, sb / pembagi);
            }
        }
        return out;
    }

    static int[] grain(int[] px, int kuat) {
        Random acak = new Random();
        return petakan(px, px.length, 1, (r, g, b, x, y) -> {
            int n = acak.nextInt(kuat * 2 + 1) - kuat;
            return rgb(r + n, g + n, b + n);
        });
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

    static int[] tepiGelap(int[] px, int w, int h, double ambang) {
        int[] out = px.clone();
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int p = px[y * w + x];
                double a = abu((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF);
                int pk = px[y * w + x + 1], pb = px[(y + 1) * w + x];
                double ak = abu((pk >> 16) & 0xFF, (pk >> 8) & 0xFF, pk & 0xFF);
                double ab = abu((pb >> 16) & 0xFF, (pb >> 8) & 0xFF, pb & 0xFF);
                if (Math.abs(a - ak) + Math.abs(a - ab) > ambang)
                    out[y * w + x] = (p & 0xFF000000) | rgb(
                            ((p >> 16) & 0xFF) * 0.25, ((p >> 8) & 0xFF) * 0.25,
                            (p & 0xFF) * 0.25);
            }
        }
        return out;
    }
}
