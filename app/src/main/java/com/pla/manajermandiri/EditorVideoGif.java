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

/** Bagian EditorVideoActivity: GIF tulis sendiri dan LZW GIF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoGif extends EditorVideoAudioSfx {
    // ---------- GIF tulis sendiri ----------
    void tulisGif(PenyediaBingkai penyedia, File tujuan) throws Exception {
        try {
            int lebar = penyedia.lebar;
            int tinggi = penyedia.tinggi;
            try (OutputStream o = new java.io.BufferedOutputStream(
                    new FileOutputStream(tujuan))) {
                o.write("GIF89a".getBytes("US-ASCII"));
                tulisLe16(o, lebar); tulisLe16(o, tinggi);
                o.write(0xF7); o.write(0); o.write(0); // palet global 256 warna
                for (int i = 0; i < 256; i++) {
                    o.write(((i >> 5) & 7) * 255 / 7);
                    o.write(((i >> 2) & 7) * 255 / 7);
                    o.write((i & 3) * 255 / 3);
                }
                // NETSCAPE2.0: putar tanpa henti
                o.write(0x21); o.write(0xFF); o.write(11);
                o.write("NETSCAPE2.0".getBytes("US-ASCII"));
                o.write(3); o.write(1); tulisLe16(o, 0); o.write(0);
                int jeda = Math.max(2, 100 / penyedia.fps); // per seratus detik
                for (long f = 0; f < penyedia.totalBingkai; f++) {
                    Bitmap bmp = penyedia.bingkai(f);
                    if (bmp.getWidth() != lebar || bmp.getHeight() != tinggi)
                        bmp = Bitmap.createScaledBitmap(bmp, lebar, tinggi, true);
                    int[] px = new int[lebar * tinggi];
                    bmp.getPixels(px, 0, lebar, 0, 0, lebar, tinggi);
                    byte[] indeks = new byte[px.length];
                    for (int i = 0; i < px.length; i++)
                        indeks[i] = (byte) indeksPaletGif(px[i]);
                    o.write(0x21); o.write(0xF9); o.write(4); o.write(0);
                    tulisLe16(o, jeda); o.write(0); o.write(0);
                    o.write(0x2C);
                    tulisLe16(o, 0); tulisLe16(o, 0);
                    tulisLe16(o, lebar); tulisLe16(o, tinggi);
                    o.write(0);
                    o.write(8); // ukuran kode minimum LZW
                    lzwGif(indeks, o);
                    o.write(0); // penutup sub-blok
                }
                o.write(0x3B);
            }
        } finally {
            penyedia.tutup();
        }
    }

    static void tulisLe16(OutputStream o, int v) throws Exception {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }

    // MULAI-UJI-GIF (murni Java, diuji terpisah dari Android)
    static int indeksPaletGif(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return ((r >> 5) << 5) | ((g >> 5) << 2) | (b >> 6);
    }

    /** LZW GIF, kode minimum 8 bit, keluaran sub-blok maks 255 byte. */
    static void lzwGif(byte[] indeks, OutputStream o) throws Exception {
        final int clear = 256, eoi = 257;
        HashMap<Integer, Integer> tabel = new HashMap<>();
        int[] keadaan = {258, 9, 0, 0}; // kodeBerikut, ukuranKode, penampungBit, jumlahBit
        java.io.ByteArrayOutputStream blok = new java.io.ByteArrayOutputStream();
        // penyalur kode -> bit LSB -> sub-blok
        class Penulis {
            void tulis(int kode) throws Exception {
                keadaan[2] |= kode << keadaan[3];
                keadaan[3] += keadaan[1];
                while (keadaan[3] >= 8) {
                    blok.write(keadaan[2] & 0xFF);
                    keadaan[2] >>>= 8;
                    keadaan[3] -= 8;
                    if (blok.size() == 255) {
                        o.write(255);
                        blok.writeTo(o);
                        blok.reset();
                    }
                }
            }
            void pancarkan(int kode) throws Exception {
                tulis(kode);
                if (keadaan[0] > (1 << keadaan[1]) - 1 && keadaan[1] < 12)
                    keadaan[1]++;
            }
        }
        Penulis p = new Penulis();
        p.pancarkan(clear);
        int awalan = indeks.length > 0 ? indeks[0] & 0xFF : 0;
        for (int i = 1; i < indeks.length; i++) {
            int k = indeks[i] & 0xFF;
            int kunci = (awalan << 8) | k;
            Integer ada = tabel.get(kunci);
            if (ada != null) {
                awalan = ada;
            } else {
                p.pancarkan(awalan);
                if (keadaan[0] < 4096) {
                    tabel.put(kunci, keadaan[0]++);
                } else {
                    p.tulis(clear);
                    tabel.clear();
                    keadaan[0] = 258;
                    keadaan[1] = 9;
                }
                awalan = k;
            }
        }
        if (indeks.length > 0) p.pancarkan(awalan);
        p.tulis(eoi);
        if (keadaan[3] > 0) blok.write(keadaan[2] & 0xFF);
        if (blok.size() > 0) {
            o.write(blok.size());
            blok.writeTo(o);
        }
    }

    // SELESAI-UJI-GIF
}
