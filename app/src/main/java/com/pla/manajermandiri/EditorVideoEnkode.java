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

/** Bagian EditorVideoActivity: encode video dan gabung trek video+audio.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoEnkode extends EditorVideoFilterEfek {
    // ---------- encode video (mesin perkecil lama, diperluas) ----------
    void encodeVideo(PenyediaBingkai penyedia, File tujuan, int fps) throws Exception {
        int lebar = penyedia.lebar, tinggi = penyedia.tinggi;
        int bitrate = (int) jepit((double) lebar * tinggi * fps * 0.12,
                400000, 12000000);
        MediaCodec codec = null;
        boolean fleksibel = false;
        int[] formatWarna = {MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible};
        Exception gagalTerakhir = null;
        for (int f : formatWarna) {
            try {
                MediaFormat format = MediaFormat.createVideoFormat(
                        MediaFormat.MIMETYPE_VIDEO_AVC, lebar, tinggi);
                format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
                format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT, f);
                codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                fleksibel = f == MediaCodecInfo.CodecCapabilities
                        .COLOR_FormatYUV420Flexible;
                break;
            } catch (Exception e) {
                gagalTerakhir = e;
                if (codec != null) { try { codec.release(); } catch (Exception ignored) {} }
                codec = null;
            }
        }
        if (codec == null) throw new Exception("encoder H.264 tidak tersedia: "
                + (gagalTerakhir == null ? "" : gagalTerakhir.getMessage()));
        codec.start();
        MediaMuxer muxer = new MediaMuxer(tujuan.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int trekMux = -1;
        boolean muxJalan = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long terkirim = 0;
        boolean selesai = false;
        int tanpaKemajuan = 0;
        try {
            while (!selesai) {
                boolean maju = false;
                if (terkirim <= penyedia.totalBingkai) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        maju = true;
                        if (terkirim == penyedia.totalBingkai) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    terkirim * 1000000 / fps,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        } else {
                            Bitmap bmp = penyedia.bingkai(terkirim);
                            if (fleksibel) tulisYuvFleksibel(codec, idx, bmp);
                            else {
                                ByteBuffer buf = codec.getInputBuffer(idx);
                                buf.clear();
                                tulisYuv(bmp, buf);
                            }
                            codec.queueInputBuffer(idx, 0, lebar * tinggi * 3 / 2,
                                    terkirim * 1000000 / fps, 0);
                        }
                        terkirim++;
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trekMux = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    muxJalan = true;
                    maju = true;
                } else if (out >= 0) {
                    maju = true;
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        selesai = true;
                    ByteBuffer buf = codec.getOutputBuffer(out);
                    if (buf != null && info.size > 0 && muxJalan
                            && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        buf.position(info.offset);
                        buf.limit(info.offset + info.size);
                        muxer.writeSampleData(trekMux, buf, info);
                    }
                    codec.releaseOutputBuffer(out, false);
                }
                tanpaKemajuan = maju ? 0 : tanpaKemajuan + 1;
                if (tanpaKemajuan > 3000)
                    throw new Exception("encoder berhenti merespons");
            }
        } finally {
            penyedia.tutup();
            try { codec.stop(); } catch (Exception ignored) {}
            codec.release();
            if (muxJalan) muxer.stop();
            muxer.release();
        }
    }

    static void tulisYuv(Bitmap bmp, ByteBuffer buf) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int r = (px[i] >> 16) & 0xFF, g = (px[i] >> 8) & 0xFF, b = px[i] & 0xFF;
            buf.put((byte) jepit255(0.299 * r + 0.587 * g + 0.114 * b));
        }
        for (int y = 0; y < h; y += 2) for (int x = 0; x < w; x += 2) {
            int p = px[y * w + x];
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            buf.put((byte) jepit255(128 - 0.169 * r - 0.331 * g + 0.5 * b));
            buf.put((byte) jepit255(128 + 0.5 * r - 0.419 * g - 0.081 * b));
        }
    }

    static void tulisYuvFleksibel(MediaCodec codec, int idx, Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        Image gambar = codec.getInputImage(idx);
        if (gambar == null) return;
        Image.Plane[] bidang = gambar.getPlanes();
        ByteBuffer yBuf = bidang[0].getBuffer();
        int yBaris = bidang[0].getRowStride(), yPiksel = bidang[0].getPixelStride();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                yBuf.put(y * yBaris + x * yPiksel,
                        (byte) jepit255(0.299 * r + 0.587 * g + 0.114 * b));
            }
        for (int c = 1; c <= 2; c++) {
            ByteBuffer cBuf = bidang[c].getBuffer();
            int cBaris = bidang[c].getRowStride(), cPiksel = bidang[c].getPixelStride();
            for (int y = 0; y < h / 2; y++)
                for (int x = 0; x < w / 2; x++) {
                    int p = px[(y * 2) * w + x * 2];
                    int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                    double v = c == 1 ? 128 - 0.169 * r - 0.331 * g + 0.5 * b
                            : 128 + 0.5 * r - 0.419 * g - 0.081 * b;
                    cBuf.put(y * cBaris + x * cPiksel, (byte) jepit255(v));
                }
        }
    }

    /** Gabung trek video + audio, sampel disisipkan menurut waktu. */
    static void gabungTrek(File berkasVideo, File berkasAudio, File tujuan)
            throws Exception {
        MediaExtractor[] exs = {new MediaExtractor(), new MediaExtractor()};
        exs[0].setDataSource(berkasVideo.getAbsolutePath());
        exs[1].setDataSource(berkasAudio.getAbsolutePath());
        MediaMuxer muxer = new MediaMuxer(tujuan.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean jalan = false;
        try {
            int[][] trekMux = new int[2][];
            for (int s = 0; s < 2; s++) {
                trekMux[s] = new int[exs[s].getTrackCount()];
                for (int i = 0; i < exs[s].getTrackCount(); i++) {
                    trekMux[s][i] = muxer.addTrack(exs[s].getTrackFormat(i));
                    exs[s].selectTrack(i);
                }
            }
            muxer.start();
            jalan = true;
            ByteBuffer[] buf = {ByteBuffer.allocate(1024 * 1024),
                    ByteBuffer.allocate(1024 * 1024)};
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean[] habis = {false, false};
            while (!habis[0] || !habis[1]) {
                int pilihSumber;
                if (habis[0]) pilihSumber = 1;
                else if (habis[1]) pilihSumber = 0;
                else pilihSumber = exs[0].getSampleTime() <= exs[1].getSampleTime()
                        ? 0 : 1;
                MediaExtractor ex = exs[pilihSumber];
                int trek = ex.getSampleTrackIndex();
                if (trek < 0) { habis[pilihSumber] = true; continue; }
                buf[pilihSumber].clear();
                int n = ex.readSampleData(buf[pilihSumber], 0);
                if (n < 0) { habis[pilihSumber] = true; continue; }
                info.offset = 0;
                info.size = n;
                info.presentationTimeUs = Math.max(0, ex.getSampleTime());
                info.flags = ex.getSampleFlags();
                muxer.writeSampleData(trekMux[pilihSumber][trek],
                        buf[pilihSumber], info);
                ex.advance();
            }
        } finally {
            if (jalan) muxer.stop();
            muxer.release();
            exs[0].release();
            exs[1].release();
        }
    }
}
