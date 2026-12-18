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

/** Bagian EditorVideoActivity: 24 filter video dan 19 efek visual.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoFilterEfek extends EditorVideoOlahBingkai {
    /** 24 filter termasuk 8 kecantikan, urutan persis lama. */
    static int[] filterVideo(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 0: return px; // Normal
            case 1: // Kulit Halus Pro: blur overlay 0,35 + unsharp 0,7
                return tajamkan(campurPiksel(px, blurKotak(px, w, h, 3), 0.35),
                        w, h, 0.7);
            case 2: // Wajah Cerah Natural: b0.08 c1.05 s1.1 gamma1.08
                return saturasiPiksel(petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        gamma((r * 1.05 + 0.08 * 255), 1.08),
                        gamma((g * 1.05 + 0.08 * 255), 1.08),
                        gamma((b * 1.05 + 0.08 * 255), 1.08))), 1.1);
            case 3: // Mata Tajam & Glowing: unsharp kuat + denoise ringan
                return tajamkan(campurPiksel(px, blurKotak(px, w, h, 1), 0.15),
                        w, h, 1.4);
            case 4: // Bibir Merah Alami: kanal merah dinaikkan
                return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 1.22 + g * 0.05, g * 0.96, b * 0.94));
            case 5: // Rona Pipi Soft: colorbalance + saturasi 1,08
                return saturasiPiksel(petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 1.08 + 8, g * 1.02 + 2, b * 0.98 - 2)), 1.08);
            case 6: // Anti-Keriput Halus: denoise + unsharp 0,4
                return tajamkan(campurPiksel(px, blurKotak(px, w, h, 2), 0.45),
                        w, h, 0.4);
            case 7: { // Ton Warna Sinematik: kontras sedang + colorbalance
                int[] s2 = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        (r - 128) * 1.12 + 128 + 6, (g - 128) * 1.12 + 128,
                        (b - 128) * 1.12 + 128 + 10));
                return saturasiPiksel(s2, 0.95);
            }
            case 8: // Glow Kulit Premium: blur screen 0,25 + saturasi 1,12
                return saturasiPiksel(campurPiksel(px, blurKotak(px, w, h, 4),
                        0.25), 1.12);
            case 9: return vintage(px, w, h);
            case 10: return sepia(px, w, h);
            case 11: return hitamPutih(px, w, h); // Black & White
            case 12: { // HDR aproksimasi
                int[] s2 = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        kurvaS(r), kurvaS(g), kurvaS(b)));
                return saturasiPiksel(s2, 1.35);
            }
            case 13: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.15 + b * 0.25, g * 0.75 + b * 0.2,
                    b * 1.25 + r * 0.2)); // Cyberpunk
            case 14: return saturasiPiksel(posterize(
                    MesinBerkas.terangKontras(px, 18, 1.15), 8), 1.7); // Neon
            case 15: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.85 + 32, g * 0.8 + 24, b * 0.7 + 28)); // Retro
            case 16: { // Cinematic: teal-oranye, kontras lembut
                int[] s2 = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 1.08 + 6, g * 1.0, b * 0.92 + 14));
                return vignette(saturasiPiksel(s2, 0.9), w, h, 0.35);
            }
            case 17: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.88, g * 0.97, b * 1.18 + 8)); // Cold
            case 18: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.16 + 10, g * 1.02, b * 0.82)); // Warm
            case 19: { // Fade
                int[] s2 = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.78 + 42, g * 0.78 + 42, b * 0.78 + 42));
                return saturasiPiksel(s2, 0.75);
            }
            case 20: return saturasiPiksel(
                    MesinBerkas.terangKontras(px, -28, 1.45), 0.8); // Dramatic
            case 21: { // Pastel
                int[] s2 = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.72 + 64, g * 0.72 + 64, b * 0.72 + 64));
                return saturasiPiksel(s2, 0.65);
            }
            case 22: { // Glitch
                int[] out = new int[px.length];
                int geser = Math.max(2, w / 60);
                for (int y = 0; y < h; y++) {
                    int s2 = (y / 24) % 3 == 0 ? geser * 2 : geser;
                    for (int x = 0; x < w; x++) {
                        int p = px[y * w + x];
                        int pr = px[y * w + Math.min(w - 1, x + s2)];
                        int pb = px[y * w + Math.max(0, x - s2)];
                        out[y * w + x] = (p & 0xFF000000)
                                | (((pr >> 16) & 0xFF) << 16)
                                | (p & 0xFF00) | (pb & 0xFF);
                    }
                }
                return out;
            }
            case 23: return invert(px, w, h);
            default: return px;
        }
    }

    static double gamma(double v, double g) {
        return Math.pow(Math.max(0, Math.min(255, v)) / 255.0, 1.0 / g) * 255;
    }

    static double kurvaS(int v) {
        double t = v / 255.0;
        return (t * t * (3 - 2 * t) * 0.6 + t * 0.4) * 255;
    }

    /** 19 efek visual urutan lama; 14-18 efek waktu di penyedia bingkai. */
    static int[] efekVideo(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 1: return hitamPutih(px, w, h);
            case 2: return sepia(px, w, h);
            case 3: return vintage(px, w, h);
            case 4: return invert(px, w, h);
            case 5: return vignette(px, w, h, 0.75);
            case 6: { // Glitch/VHS: geser kanal + garis pindai
                int[] out = new int[px.length];
                int geser = Math.max(2, w / 50);
                for (int y = 0; y < h; y++) {
                    double redup = (y % 3 == 0) ? 0.82 : 1.0;
                    for (int x = 0; x < w; x++) {
                        int p = px[y * w + x];
                        int pr = px[y * w + Math.min(w - 1, x + geser)];
                        int pb = px[y * w + Math.max(0, x - geser)];
                        out[y * w + x] = (p & 0xFF000000) | rgb(
                                ((pr >> 16) & 0xFF) * redup,
                                ((p >> 8) & 0xFF) * redup,
                                (pb & 0xFF) * redup);
                    }
                }
                return out;
            }
            case 7: { // Mirror
                int[] out = new int[px.length];
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        out[y * w + x] = px[y * w + (w - 1 - x)];
                return out;
            }
            case 8: // Cartoon: posterize + saturasi
                return saturasiPiksel(posterize(px, 5), 1.35);
            case 9: { // Sketch
                int[] out = new int[px.length];
                for (int y = 0; y < h; y++)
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
                return out;
            }
            case 10: // Oil Painting aproksimasi
                return posterize(blurKotak(px, w, h, 3), 7);
            case 11: { // Pixelate
                int blok = Math.max(6, Math.min(w, h) / 60);
                int[] out = new int[px.length];
                for (int by = 0; by < h; by += blok)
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
                                out[y * w + x] = (px[y * w + x] & 0xFF000000)
                                        | warna;
                    }
                return out;
            }
            case 12: // Blur Area: kabur wilayah tengah (lama mati, kini jalan)
                return blurWilayah(px, w, h, true);
            case 13: // Blur Background: kabur tepi, tengah tajam
                return blurWilayah(px, w, h, false);
            default: return px;
        }
    }

    static int[] blurWilayah(int[] px, int w, int h, boolean tengahKabur) {
        int[] kabur = blurKotak(px, w, h, Math.max(3, Math.min(w, h) / 80));
        int[] out = new int[px.length];
        double cx = w / 2.0, cy = h / 2.0;
        double rx = w * 0.32, ry = h * 0.32;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double d = Math.sqrt(Math.pow((x - cx) / rx, 2)
                        + Math.pow((y - cy) / ry, 2));
                double bobotKabur = tengahKabur
                        ? Math.max(0, Math.min(1, 1.4 - d))
                        : Math.max(0, Math.min(1, d - 0.6));
                int pa = px[y * w + x], pb = kabur[y * w + x];
                out[y * w + x] = (pa & 0xFF000000) | rgb(
                        ((pa >> 16) & 0xFF) * (1 - bobotKabur)
                                + ((pb >> 16) & 0xFF) * bobotKabur,
                        ((pa >> 8) & 0xFF) * (1 - bobotKabur)
                                + ((pb >> 8) & 0xFF) * bobotKabur,
                        (pa & 0xFF) * (1 - bobotKabur)
                                + (pb & 0xFF) * bobotKabur);
            }
        return out;
    }
}
