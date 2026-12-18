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

/** Bagian EditorFotoActivity: 20 filter warna dan 7 efek foto.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorFotoActivity, bukan layar/kelas tersendiri. */
abstract class EditorFotoFilterEfek extends EditorFotoTerapkan {
    /** 20 filter warna, dihitung per piksel sungguhan (aproksimasi jujur). */
    static int[] terapkanFilter(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 0: return px; // Normal
            case 1: return petakan(px, w, h, (r, g, b, x, y) -> {
                int a = jepit255(abu(r, g, b)); return rgb(a, a, a);
            }); // Hitam Putih
            case 2: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.393 + g * 0.769 + b * 0.189,
                    r * 0.349 + g * 0.686 + b * 0.168,
                    r * 0.272 + g * 0.534 + b * 0.131)); // Sepia
            case 3: return petakan(px, w, h, (r, g, b, x, y) ->
                    rgb(255 - r, 255 - g, 255 - b)); // Invert
            case 4: { // Vintage: sepia ringan + pudar + vignette lembut
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        (r * 0.6 + g * 0.4) * 0.95 + 18,
                        (r * 0.3 + g * 0.6 + b * 0.1) * 0.9 + 12,
                        (g * 0.3 + b * 0.6) * 0.8 + 5));
                return vignette(s, w, h, 0.45);
            }
            case 5: { // HDR aproksimasi: kurva S + saturasi naik
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        kurvaS(r), kurvaS(g), kurvaS(b)));
                return saturasiPiksel(s, 1.35);
            }
            case 6: return konvolusi(px, w, h,
                    new double[]{0, -1, 0, -1, 5, -1, 0, -1, 0}, 1); // Sharpen
            case 7: return blurKotak(px, w, h, 3); // Blur
            case 8: return grain(px, 22); // Film Grain
            case 9: return saturasiPiksel(posterize(px, 6), 1.3); // Cartoon
            case 10: { // Glitch: kanal merah/biru digeser berlawanan per baris
                int[] out = new int[px.length];
                int geser = Math.max(2, w / 60);
                for (int y = 0; y < h; y++) {
                    int s = (y / 24) % 3 == 0 ? geser * 2 : geser;
                    for (int x = 0; x < w; x++) {
                        int p = px[y * w + x];
                        int pr = px[y * w + Math.min(w - 1, x + s)];
                        int pb = px[y * w + Math.max(0, x - s)];
                        out[y * w + x] = (p & 0xFF000000)
                                | (((pr >> 16) & 0xFF) << 16)
                                | (p & 0xFF00) | (pb & 0xFF);
                    }
                }
                return out;
            }
            case 11: { // Mirror
                int[] out = new int[px.length];
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        out[y * w + x] = px[y * w + (w - 1 - x)];
                return out;
            }
            case 12: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.85 + 32, g * 0.8 + 24, b * 0.7 + 28)); // Retro
            case 13: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.15 + b * 0.25, g * 0.75 + b * 0.2,
                    b * 1.25 + r * 0.2)); // Cyberpunk
            case 14: return saturasiPiksel(posterize(
                    MesinBerkas.terangKontras(px, 18, 1.15), 8), 1.7); // Neon
            case 15: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.88, g * 0.97, b * 1.18 + 8)); // Cold
            case 16: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.16 + 10, g * 1.02, b * 0.82)); // Warm
            case 17: { // Fade: hitam terangkat, warna melembut
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.78 + 42, g * 0.78 + 42, b * 0.78 + 42));
                return saturasiPiksel(s, 0.75);
            }
            case 18: { // Dramatic: kontras keras, warna ditahan
                int[] s = MesinBerkas.terangKontras(px, -28, 1.45);
                return saturasiPiksel(s, 0.8);
            }
            case 19: { // Pastel: terang, lembut, saturasi rendah
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.72 + 64, g * 0.72 + 64, b * 0.72 + 64));
                return saturasiPiksel(s, 0.65);
            }
            default: return px;
        }
    }

    static double kurvaS(int v) {
        double t = v / 255.0;
        return (t * t * (3 - 2 * t) * 0.6 + t * 0.4) * 255;
    }

    /** 7 efek foto. */
    static int[] terapkanEfekFoto(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 0: return px; // Normal
            case 1: { // Sketch: abu, tepi jadi garis pensil di kertas putih
                int[] out = new int[px.length];
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int p = px[y * w + x];
                        double a = abu((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF);
                        int pk = px[y * w + Math.min(w - 1, x + 1)];
                        int pb = px[Math.min(h - 1, y + 1) * w + x];
                        double ak = abu((pk >> 16) & 0xFF, (pk >> 8) & 0xFF, pk & 0xFF);
                        double ab = abu((pb >> 16) & 0xFF, (pb >> 8) & 0xFF, pb & 0xFF);
                        double tepi = Math.min(255,
                                (Math.abs(a - ak) + Math.abs(a - ab)) * 2.2);
                        int kertas = jepit255(248 - tepi - (255 - a) * 0.12);
                        out[y * w + x] = (p & 0xFF000000) | rgb(kertas, kertas, kertas);
                    }
                }
                return out;
            }
            case 2: // Cartoon: posterize + saturasi + tepi gelap
                return tepiGelap(saturasiPiksel(posterize(px, 5), 1.35), w, h, 42);
            case 3: // Oil Painting aproksimasi: blur + kuantisasi warna
                return posterize(blurKotak(px, w, h, 3), 7);
            case 4: { // Pixelate: blok rata-rata
                int blok = Math.max(6, Math.min(w, h) / 60);
                int[] out = new int[px.length];
                for (int by = 0; by < h; by += blok) {
                    for (int bx = 0; bx < w; bx += blok) {
                        long sr = 0, sg = 0, sb = 0;
                        int n = 0;
                        for (int y = by; y < Math.min(h, by + blok); y++)
                            for (int x = bx; x < Math.min(w, bx + blok); x++) {
                                int p = px[y * w + x];
                                sr += (p >> 16) & 0xFF; sg += (p >> 8) & 0xFF;
                                sb += p & 0xFF; n++;
                            }
                        int warna = rgb(sr / (double) n, sg / (double) n,
                                sb / (double) n);
                        for (int y = by; y < Math.min(h, by + blok); y++)
                            for (int x = bx; x < Math.min(w, bx + blok); x++)
                                out[y * w + x] = (px[y * w + x] & 0xFF000000) | warna;
                    }
                }
                return out;
            }
            case 5: return vignette(px, w, h, 0.75); // Vignette
            case 6: return grain(px, 26); // Film Grain
            default: return px;
        }
    }
}
