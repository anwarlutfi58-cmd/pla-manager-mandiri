package com.pla.manajermandiri.mesin;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Foto piksel ARGB: terang/kontras, putar, potong tengah, ubah ukuran. */
public final class MesinFotoPiksel {
    private MesinFotoPiksel() {}
    // ---------- Foto piksel ARGB ----------
    public static int[] terangKontras(int[] px, double terang, double kontras) {
        int[] out = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            int a = px[i] & 0xFF000000;
            int r = clamp(((px[i] >> 16) & 0xFF) * kontras + terang);
            int g = clamp(((px[i] >> 8) & 0xFF) * kontras + terang);
            int b = clamp((px[i] & 0xFF) * kontras + terang);
            out[i] = a | (r << 16) | (g << 8) | b;
        }
        return out;
    }

    static int clamp(double v) { return Math.max(0, Math.min(255, (int) Math.round(v))); }

    public static int[] putar90(int[] px, int w, int h) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
            out[x * h + (h - 1 - y)] = px[y * w + x];
        return out;
    }

    public static int[] potongTengah(int[] px, int w, int h, double persen) {
        int nw = Math.max(1, (int) (w * persen / 100)), nh = Math.max(1, (int) (h * persen / 100));
        int x0 = (w - nw) / 2, y0 = (h - nh) / 2;
        int[] out = new int[nw * nh];
        for (int y = 0; y < nh; y++) System.arraycopy(px, (y0 + y) * w + x0, out, y * nw, nw);
        return out;
    }

    public static int[] ubahUkuran(int[] px, int w, int h, int nw, int nh) {
        int[] out = new int[nw * nh];
        for (int y = 0; y < nh; y++) for (int x = 0; x < nw; x++)
            out[y * nw + x] = px[(y * h / nh) * w + (x * w / nw)];
        return out;
    }
}
