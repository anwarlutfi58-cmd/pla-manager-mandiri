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

/** Bagian EditorVideoActivity: setelan ekspor dan penyedia bingkai (video/slideshow).
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoPenyedia extends EditorVideoEkspor {
    Setelan ambilSetelan() {
        Setelan s = new Setelan();
        s.kecerahan = EditorVideoOlahBingkai.jepit(Ui.nilai(kKecerahan, 100), 0, 200);
        s.kontras = EditorVideoOlahBingkai.jepit(Ui.nilai(kKontras, 100), 0, 200);
        s.saturasi = EditorVideoOlahBingkai.jepit(Ui.nilai(kSaturasi, 100), 0, 200);
        s.kecepatan = EditorVideoOlahBingkai.jepit(Ui.nilai(kKecepatan, 100), 0, 200) / 100.0;
        s.volume = EditorVideoOlahBingkai.jepit(Ui.nilai(kVolume, 100), 0, 200);
        s.durasiPerGambar = EditorVideoOlahBingkai.jepit(Ui.nilai(kDurasi, 3), 0.2, 60);
        s.teks = kTeks.getText().toString().trim();
        return s;
    }

    double kecepatanEfektif(Setelan s, boolean lengkap) {
        if (!lengkap) return 1.0;
        double k = Math.max(0.05, s.kecepatan);
        if (cepat2x) k *= 2.0;
        if (efekIdx == 14) k *= 0.5;      // Slow Motion setpts 2.0
        else if (efekIdx == 15) k *= 2.0; // Time-lapse setpts 0.5
        return Math.max(0.05, k);
    }

    PenyediaBingkai buatPenyedia(int lebar, int tinggi, int fps, boolean lengkap,
                                 boolean putar90, Setelan s) throws Exception {
        boolean slideshow = lengkap && pakaiSlideshow && !gambarSlideshow.isEmpty();
        if (slideshow) {
            final List<File> daftar = new ArrayList<>(gambarSlideshow);
            // Cache satu gambar saja: slideshow berapa pun
            // banyaknya tidak menampung semua bitmap di RAM.
            final Bitmap[] cache = new Bitmap[1];
            final int[] cacheGi = {-1};
            PenyediaBingkai p = new PenyediaBingkai() {
                Bitmap bingkai(long indeks) throws Exception {
                    double perGambar = s.durasiPerGambar;
                    double tKeluar = indeks / (double) fps;
                    int gi;
                    if (efekIdx == 16 && daftar.size() > 1) { // Boomerang
                        double total = daftar.size() * perGambar;
                        double t = tKeluar % (2 * total);
                        if (t > total) t = 2 * total - t;
                        gi = (int) Math.min(daftar.size() - 1, t / perGambar);
                    } else if (efekIdx == 18) { // Speed Ramping
                        double total = daftar.size() * perGambar;
                        double frac = Math.min(1, tKeluar / total);
                        gi = (int) Math.min(daftar.size() - 1,
                                frac * frac * daftar.size());
                    } else {
                        gi = (int) Math.min(daftar.size() - 1,
                                tKeluar / perGambar);
                    }
                    if (balikAktif) gi = daftar.size() - 1 - gi; // Reverse
                    if (cacheGi[0] != gi) {
                        Bitmap mentah = dekodeGambarBerkas(daftar.get(gi), 1600);
                        if (mentah == null) throw new Exception(
                                "gambar slideshow tidak terbaca");
                        Bitmap baru = olahBingkai(mentah, lebar, tinggi, true,
                                false, s);
                        if (cache[0] != null && cache[0] != baru)
                            cache[0].recycle();
                        cache[0] = baru;
                        cacheGi[0] = gi;
                    }
                    return cache[0];
                }
            };
            p.lebar = lebar; p.tinggi = tinggi; p.fps = fps;
            p.durasiKeluarDetik = daftar.size() * s.durasiPerGambar
                    * (efekIdx == 16 ? 2 : 1)
                    + (efekIdx == 17 ? 1 : 0); // Freeze +1 detik
            p.totalBingkai = Math.max(1, Math.round(p.durasiKeluarDetik * fps));
            return p;
        }
        if (sumber == null) throw new Exception("tidak ada video sumber");
        // Wadah yang tidak bisa retriever Android (avi/flv/ts/mpg/
        // wmv/mkv sebagian): demuxer sendiri + MediaCodec.
        try {
            return buatPenyediaRetriever(lebar, tinggi, fps, lengkap,
                    putar90, s);
        } catch (Exception gagalRetriever) {
            com.pla.manajermandiri.mesin.MesinVideoWadah.Info info =
                    VideoCadangan.info(sumber);
            if (!VideoCadangan.bisaVideo(info)) throw gagalRetriever;
            return buatPenyediaCadangan(info, lebar, tinggi, fps,
                    lengkap, putar90, s);
        }
    }

    PenyediaBingkai buatPenyediaCadangan(
            com.pla.manajermandiri.mesin.MesinVideoWadah.Info info,
            int lebar, int tinggi, int fps, boolean lengkap,
            boolean putar90, Setelan s) throws Exception {
        final VideoCadangan.DekoderBingkai dekoder =
                new VideoCadangan.DekoderBingkai(sumber, info);
        final long mulaiUs = lengkap ? (long) (trimMulaiDetik * 1000000) : 0;
        long akhirUs = info.durasiUs;
        if (lengkap && trimSelesaiDetik > 0)
            akhirUs = Math.min(akhirUs, (long) (trimSelesaiDetik * 1000000));
        if (akhirUs <= mulaiUs) {
            dekoder.tutup();
            throw new Exception("potongan video kosong");
        }
        final long akhirTetap = akhirUs;
        final double kecepatan = kecepatanEfektif(s, lengkap);
        final boolean balik = lengkap && balikAktif;
        final Bitmap[] terakhir = new Bitmap[1];
        PenyediaBingkai p = new PenyediaBingkai() {
            Bitmap bingkai(long indeks) throws Exception {
                double keluarDetik = indeks / (double) fps;
                double durasiSumber = (akhirTetap - mulaiUs) / 1000000.0;
                double posisiSumber;
                if (efekIdx == 16) {
                    double satuArah = durasiSumber / kecepatan;
                    double t = keluarDetik % (2 * satuArah);
                    if (t > satuArah) t = 2 * satuArah - t;
                    posisiSumber = t * kecepatan;
                } else if (efekIdx == 18) {
                    double total = durasiSumber / kecepatan;
                    double frac = Math.min(1, keluarDetik / total);
                    posisiSumber = frac * frac * durasiSumber;
                } else {
                    posisiSumber = keluarDetik * kecepatan;
                }
                long waktuSumberUs = balik
                        ? akhirTetap - (long) (posisiSumber * 1000000)
                        : mulaiUs + (long) (posisiSumber * 1000000);
                waktuSumberUs = Math.max(0,
                        Math.min(akhirTetap - 1, waktuSumberUs));
                Bitmap mentah;
                try {
                    mentah = dekoder.bingkaiPada(waktuSumberUs);
                } catch (Exception e) {
                    if (terakhir[0] != null) return terakhir[0];
                    throw e;
                }
                Bitmap hasil = olahBingkai(mentah, lebar, tinggi, lengkap,
                        putar90, s);
                if (terakhir[0] != null && terakhir[0] != hasil)
                    terakhir[0].recycle();
                terakhir[0] = hasil;
                return hasil;
            }
            void tutup() { dekoder.tutup(); }
        };
        p.lebar = lebar; p.tinggi = tinggi; p.fps = fps;
        p.durasiKeluarDetik = (akhirTetap - mulaiUs) / 1000000.0 / kecepatan
                * (efekIdx == 16 && lengkap ? 2 : 1)
                + (efekIdx == 17 && lengkap ? 1 : 0);
        p.totalBingkai = Math.max(1, Math.round(p.durasiKeluarDetik * fps));
        return p;
    }

    PenyediaBingkai buatPenyediaRetriever(int lebar, int tinggi, int fps,
            boolean lengkap, boolean putar90, Setelan s) throws Exception {
        final MediaMetadataRetriever r = new MediaMetadataRetriever();
        r.setDataSource(sumber.getAbsolutePath());
        long durasiMs = Long.parseLong(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION));
        final long mulaiUs = lengkap ? (long) (trimMulaiDetik * 1000000) : 0;
        long akhirUs = durasiMs * 1000;
        if (lengkap && trimSelesaiDetik > 0)
            akhirUs = Math.min(akhirUs, (long) (trimSelesaiDetik * 1000000));
        if (akhirUs <= mulaiUs) { r.release(); throw new Exception(
                "potongan video kosong"); }
        final long akhirTetap = akhirUs;
        final double kecepatan = kecepatanEfektif(s, lengkap);
        final boolean balik = lengkap && balikAktif;
        final Bitmap[] terakhir = new Bitmap[1];
        PenyediaBingkai p = new PenyediaBingkai() {
            Bitmap bingkai(long indeks) {
                double keluarDetik = indeks / (double) fps;
                double durasiSumber = (akhirTetap - mulaiUs) / 1000000.0;
                double posisiSumber;
                if (efekIdx == 16) { // Boomerang maju-mundur sungguhan
                    double satuArah = durasiSumber / kecepatan;
                    double t = keluarDetik % (2 * satuArah);
                    if (t > satuArah) t = 2 * satuArah - t;
                    posisiSumber = t * kecepatan;
                } else if (efekIdx == 18) { // Speed Ramping lambat ke cepat
                    double total = durasiSumber / kecepatan;
                    double frac = Math.min(1, keluarDetik / total);
                    posisiSumber = frac * frac * durasiSumber;
                } else {
                    posisiSumber = keluarDetik * kecepatan;
                }
                long waktuSumberUs = balik
                        ? akhirTetap - (long) (posisiSumber * 1000000)
                        : mulaiUs + (long) (posisiSumber * 1000000);
                waktuSumberUs = Math.max(0, Math.min(akhirTetap - 1, waktuSumberUs));
                Bitmap mentah = r.getFrameAtTime(waktuSumberUs,
                        MediaMetadataRetriever.OPTION_CLOSEST);
                if (mentah == null) {
                    if (terakhir[0] != null) return terakhir[0];
                    mentah = Bitmap.createBitmap(lebar, tinggi,
                            Bitmap.Config.ARGB_8888);
                    return mentah;
                }
                Bitmap hasil = olahBingkai(mentah, lebar, tinggi, lengkap,
                        putar90, s);
                if (terakhir[0] != null && terakhir[0] != hasil)
                    terakhir[0].recycle();
                terakhir[0] = hasil;
                return hasil;
            }
            void tutup() { try { r.release(); } catch (Exception ignored) {} }
        };
        p.lebar = lebar; p.tinggi = tinggi; p.fps = fps;
        p.durasiKeluarDetik = (akhirTetap - mulaiUs) / 1000000.0 / kecepatan
                * (efekIdx == 16 && lengkap ? 2 : 1)
                + (efekIdx == 17 && lengkap ? 1 : 0); // Freeze tpad 1 detik
        p.totalBingkai = Math.max(1, Math.round(p.durasiKeluarDetik * fps));
        return p;
    }

    static Bitmap dekodeGambarBerkas(File f, int maksSisi) {
        BitmapFactory.Options batas = new BitmapFactory.Options();
        batas.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), batas);
        if (batas.outWidth <= 0) return null;
        int sampel = 1;
        while (Math.max(batas.outWidth, batas.outHeight) / (sampel * 2) >= maksSisi)
            sampel *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sampel;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (bmp != null) return bmp;
        // Gambar slideshow format mesin sendiri (tiff/tga/pcx/dll).
        try {
            byte[] data = java.nio.file.Files.readAllBytes(f.toPath());
            return EditorFotoMuat.dekodeFoto(data, maksSisi);
        } catch (Exception e) {
            return null;
        }
    }
}
