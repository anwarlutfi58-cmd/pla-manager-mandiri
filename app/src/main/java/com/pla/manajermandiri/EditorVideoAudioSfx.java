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

/** Bagian EditorVideoActivity: audio ekspor dan SFX sintesis.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoAudioSfx extends EditorVideoEnkode {
    AudioHasil buatAudio(double durasiKeluarDetik, boolean lengkap, Setelan s) {
        AudioHasil hasil = new AudioHasil();
        boolean slideshow = lengkap && pakaiSlideshow && !gambarSlideshow.isEmpty();
        float[] dasar = null;
        try {
            if (lengkap && muteAktif) {
                dasar = null;
            } else if (slideshow) {
                if (audioLatar != null) {
                    DekoderAudio.Hasil h = DekoderAudio.dekode(audioLatar);
                    hasil.fs = h.fs;
                    int frameKeluar = (int) (durasiKeluarDetik * h.fs);
                    int frameSumber = Math.max(1, h.pcm.length / 2);
                    dasar = new float[frameKeluar * 2];
                    for (int i = 0; i < frameKeluar; i++) {
                        int j = (i % frameSumber) * 2;
                        dasar[i * 2] = h.pcm[j];
                        dasar[i * 2 + 1] = h.pcm[j + 1];
                    }
                }
            } else if (sumber != null) {
                DekoderAudio.Hasil h;
                try {
                    h = DekoderAudio.dekode(sumber);
                } catch (Exception gagalBawaan) {
                    // Trek audio wadah avi/flv/ts/mpg/wmv: demuxer
                    // sendiri + MediaCodec.
                    h = VideoCadangan.dekodeAudio(sumber,
                            VideoCadangan.info(sumber));
                }
                hasil.fs = h.fs;
                if (lengkap) {
                    int frameSumber = h.pcm.length / 2;
                    int mulai = (int) Math.min(frameSumber,
                            trimMulaiDetik * h.fs);
                    int akhir = trimSelesaiDetik > 0
                            ? (int) Math.min(frameSumber, trimSelesaiDetik * h.fs)
                            : frameSumber;
                    if (akhir < mulai) akhir = mulai;
                    double kecepatan = kecepatanEfektif(s, true);
                    int frameKeluar = Math.max(0,
                            (int) ((akhir - mulai) / kecepatan));
                    dasar = new float[frameKeluar * 2];
                    for (int i = 0; i < frameKeluar; i++) {
                        double posisi = balikAktif
                                ? akhir - 1 - i * kecepatan
                                : mulai + i * kecepatan;
                        int j = (int) Math.max(0, Math.min(frameSumber - 1, posisi));
                        int j2 = Math.min(frameSumber - 1, j + 1);
                        double frac = posisi - Math.floor(posisi);
                        for (int c = 0; c < 2; c++)
                            dasar[i * 2 + c] = (float) (h.pcm[j * 2 + c] * (1 - frac)
                                    + h.pcm[j2 * 2 + c] * frac);
                    }
                } else {
                    dasar = h.pcm;
                }
            }
        } catch (Exception e) {
            hasil.catatan = "Audio sumber tidak terbaca, hasil tanpa suara";
            dasar = null;
        }
        if (dasar != null && lengkap && efekIdx == 16) {
            // Boomerang: audio maju lalu mundur.
            float[] gabung = new float[dasar.length * 2];
            System.arraycopy(dasar, 0, gabung, 0, dasar.length);
            int frame = dasar.length / 2;
            for (int i = 0; i < frame; i++) {
                gabung[dasar.length + i * 2] = dasar[(frame - 1 - i) * 2];
                gabung[dasar.length + i * 2 + 1] = dasar[(frame - 1 - i) * 2 + 1];
            }
            dasar = gabung;
        }
        if (dasar != null && lengkap && efekIdx == 17) {
            // Freeze Frame: tambah 1 detik hening di akhir.
            float[] gabung = new float[dasar.length + hasil.fs * 2];
            System.arraycopy(dasar, 0, gabung, 0, dasar.length);
            dasar = gabung;
        }
        if (dasar != null && lengkap) {
            double volume = s.volume / 100.0;
            if (volume != 1.0)
                for (int i = 0; i < dasar.length; i++)
                    dasar[i] = (float) jepit(dasar[i] * volume, -1, 1);
        }
        if (lengkap && sfxIdx > 0) {
            int frameKeluar = (int) (durasiKeluarDetik * hasil.fs);
            float[] sfx = buatSfx(sfxIdx, hasil.fs, frameKeluar);
            if (dasar == null) {
                dasar = sfx;
            } else {
                int frameDasar = dasar.length / 2;
                int frameTotal = Math.max(frameDasar, frameKeluar);
                float[] campur = new float[frameTotal * 2];
                System.arraycopy(dasar, 0, campur, 0, dasar.length);
                for (int i = 0; i < Math.min(frameTotal, frameKeluar) * 2; i++)
                    campur[i] = (float) jepit(campur[i] + sfx[i], -1, 1);
                dasar = campur;
            }
        }
        hasil.pcm = dasar;
        return hasil;
    }

    /** SFX disintesis sendiri dari nol, stereo. */
    static float[] buatSfx(int idx, int fs, int frame) {
        float[] out = new float[frame * 2];
        boolean samaKeduaKanal = idx != 2 && idx != 3 && idx != 10;
        float[] kiri = sfxMono(idx, fs, frame, 12345);
        float[] kanan = samaKeduaKanal ? kiri : sfxMono(idx, fs, frame, 67890);
        for (int i = 0; i < frame; i++) {
            out[i * 2] = kiri[i];
            out[i * 2 + 1] = kanan[i];
        }
        return out;
    }

    static float[] sfxMono(int idx, int fs, int frame, long benih) {
        float[] out = new float[frame];
        Random acak = new Random(benih);
        double rendah = 0, rendah2 = 0, fase = 0;
        for (int i = 0; i < frame; i++) {
            double t = i / (double) fs;
            double derau = acak.nextDouble() * 2 - 1;
            double v = 0;
            switch (idx) {
                case 1: { // Tepuk Tangan: letupan derau berulang
                    double dalam = t % 0.45;
                    rendah += 0.45 * (derau - rendah);
                    v = (derau - rendah) * Math.exp(-dalam * 22) * 0.7;
                    break;
                }
                case 2: // Hujan: derau lolos-rendah tetap
                    rendah += 0.22 * (derau - rendah);
                    v = rendah * 0.55;
                    break;
                case 3: // Angin: derau sangat rendah, gain bergelombang lambat
                    rendah += 0.03 * (derau - rendah);
                    rendah2 += 0.03 * (rendah - rendah2);
                    v = rendah2 * (2.2 + 1.6 * Math.sin(2 * Math.PI * 0.13 * t));
                    break;
                case 5: { // Petir: gemuruh rendah meledak lalu meluruh
                    double dalam = t % 7.0;
                    rendah += 0.012 * (derau - rendah);
                    v = rendah * 6.0 * Math.exp(-dalam * 1.1)
                            + derau * 0.25 * Math.exp(-dalam * 9);
                    break;
                }
                case 6: // Sorak Sorai: derau pita tengah bergelombang
                    rendah += 0.35 * (derau - rendah);
                    rendah2 += 0.05 * (derau - rendah2);
                    v = (rendah - rendah2)
                            * (0.55 + 0.45 * Math.sin(2 * Math.PI * 4.7 * t)) * 0.8;
                    break;
                case 7: { // Sirene: sapuan nada naik-turun
                    double sapu = Math.abs((t % 1.2) / 1.2 * 2 - 1);
                    double frek = 700 + 700 * (1 - sapu);
                    fase += 2 * Math.PI * frek / fs;
                    v = Math.sin(fase) * 0.22;
                    break;
                }
                case 4: { // Suara Hati (Detak): dua denyut rendah per detik
                    double dalam = t % 1.0;
                    double denyut = Math.exp(-dalam * 18)
                            + 0.7 * Math.exp(-Math.abs(dalam - 0.22) * 22);
                    v = Math.sin(2 * Math.PI * 55 * t) * denyut * 0.55;
                    break;
                }
                case 8: { // Klik Kamera: dua klik derau pendek
                    double dalam = t % 1.5;
                    double klik = Math.exp(-dalam * 160)
                            + Math.exp(-Math.abs(dalam - 0.12) * 160);
                    v = derau * klik * 0.5;
                    break;
                }
                case 9: { // Bunyi Pop: letupan nada turun
                    double dalam = t % 0.8;
                    double frek = 900 * Math.exp(-dalam * 14) + 180;
                    fase += 2 * Math.PI * frek / fs;
                    v = Math.sin(fase) * Math.exp(-dalam * 10) * 0.45;
                    break;
                }
                case 10: { // Whoosh: derau menyapu naik-turun
                    double sapu = 0.5 + 0.5 * Math.sin(2 * Math.PI * 0.35 * t);
                    rendah += (0.02 + sapu * 0.35) * (derau - rendah);
                    rendah2 += 0.02 * (derau - rendah2);
                    v = (rendah - rendah2) * 1.1;
                    break;
                }
                case 11: // Alarm: bunyi putus-putus
                    v = (t % 0.3) < 0.15
                            ? Math.sin(2 * Math.PI * 880 * t) * 0.25 : 0;
                    break;
                default: v = 0;
            }
            out[i] = (float) jepit(v, -0.9, 0.9);
        }
        return out;
    }
}
