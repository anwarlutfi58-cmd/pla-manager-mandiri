package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Intent;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;

/** Editor video mandiri: potong dan gabung salin sampel, perkecil encode ulang
 *  codec bawaan Android. */
public class EditorVideoActivity extends Activity {
    TextView info;
    EditText kAwal, kAkhir, kLebar, kBitrate;
    File sumber;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Editor Video");
        info = Ui.teks(this, isi, "Belum ada video");
        Ui.tombol(this, isi, "Pilih video", v -> pilih(50));
        kAwal = Ui.kolom(this, isi, "Potong mulai", "0", "detik", null);
        kAkhir = Ui.kolom(this, isi, "Potong akhir, 0 sampai habis", "0", "detik", null);
        Ui.tombol(this, isi, "Potong video", v -> potong());
        kLebar = Ui.kolom(this, isi, "Lebar hasil perkecil", "640", "piksel", null);
        kBitrate = Ui.kolom(this, isi, "Bitrate hasil perkecil", "1000", "kbps", null);
        Ui.tombol(this, isi, "Perkecil video", v -> perkecil());
        Ui.tombol(this, isi, "Gabung dengan video lain", v -> pilih(51));
        setContentView(Ui.layar(this, isi));
    }
    void pilih(int kode) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("video/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, kode);
    }
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            try {
                File salin = new File(getCacheDir(), req == 50 ? "video1.mp4" : "video2.mp4");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream o = new FileOutputStream(salin)) {
                    byte[] buf = new byte[65536]; int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                if (req == 50) {
                    sumber = salin;
                    MediaMetadataRetriever r = new MediaMetadataRetriever();
                    r.setDataSource(salin.getAbsolutePath());
                    String dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                    String w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                    String h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                    r.release();
                    runOnUiThread(() -> info.setText("Video " + w + " kali " + h
                            + ", " + (Long.parseLong(dur) / 1000) + " detik"));
                } else gabung(salin);
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    File folderHasil() {
        File f = new File(Environment.getExternalStorageDirectory(), "PlaMandiri");
        f.mkdirs(); return f;
    }
    void potong() {
        if (sumber == null) { Ui.toast(this, "Pilih video dulu"); return; }
        double awal = Ui.nilai(kAwal, 0), akhir = Ui.nilai(kAkhir, 0);
        new Thread(() -> {
            try {
                File tujuan = new File(folderHasil(), "hasil-potong.mp4");
                salinSampel(new File[]{sumber}, tujuan,
                        (long) (awal * 1000000), akhir <= 0 ? Long.MAX_VALUE : (long) (akhir * 1000000));
                runOnUiThread(() -> {
                    Ui.toast(this, "Tersimpan " + tujuan.getAbsolutePath()
                            + ", " + tujuan.length() + " byte");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Potong gagal: " + e.getMessage()));
            }
        }).start();
    }
    void gabung(File kedua) {
        if (sumber == null) { Ui.toast(this, "Pilih video pertama dulu"); return; }
        new Thread(() -> {
            try {
                File tujuan = new File(folderHasil(), "hasil-gabung.mp4");
                salinSampel(new File[]{sumber, kedua}, tujuan, 0, Long.MAX_VALUE);
                runOnUiThread(() -> {
                    Ui.toast(this, "Tersimpan " + tujuan.getAbsolutePath()
                            + ", " + tujuan.length() + " byte");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gabung gagal, format harus sama: "
                        + e.getMessage()));
            }
        }).start();
    }
    /** Salin sampel trek video+audio, geser waktu untuk gabungan. */
    static void salinSampel(File[] masukan, File tujuan, long mulaiUs, long akhirUs) throws Exception {
        MediaMuxer muxer = new MediaMuxer(tujuan.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int[] trekMux = null;
        long geser = 0;
        boolean jalan = false;
        try {
            for (File berkas : masukan) {
                MediaExtractor ex = new MediaExtractor();
                ex.setDataSource(berkas.getAbsolutePath());
                int jumlah = ex.getTrackCount();
                if (trekMux == null) {
                    trekMux = new int[jumlah];
                    for (int i = 0; i < jumlah; i++)
                        trekMux[i] = muxer.addTrack(ex.getTrackFormat(i));
                    muxer.start(); jalan = true;
                }
                for (int i = 0; i < jumlah; i++) ex.selectTrack(i);
                if (mulaiUs > 0) ex.seekTo(mulaiUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                ByteBuffer buf = ByteBuffer.allocate(1024 * 1024);
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                long maksWaktu = geser;
                while (true) {
                    int trek = ex.getSampleTrackIndex();
                    if (trek < 0) break;
                    long waktu = ex.getSampleTime();
                    if (waktu > akhirUs) break;
                    buf.clear();
                    int n = ex.readSampleData(buf, 0);
                    if (n < 0) break;
                    info.offset = 0; info.size = n;
                    info.presentationTimeUs = Math.max(0, waktu - mulaiUs) + geser;
                    info.flags = ex.getSampleFlags();
                    if (trek < trekMux.length)
                        muxer.writeSampleData(trekMux[trek], buf, info);
                    maksWaktu = Math.max(maksWaktu, info.presentationTimeUs);
                    ex.advance();
                }
                geser = maksWaktu + 40000;
                ex.release();
            }
        } finally {
            if (jalan) muxer.stop();
            muxer.release();
        }
    }
    /** Perkecil: bingkai diambil retriever, di-encode H.264 codec bawaan. */
    void perkecil() {
        if (sumber == null) { Ui.toast(this, "Pilih video dulu"); return; }
        int lebar = Math.max(160, (int) Ui.nilai(kLebar, 640)) / 2 * 2;
        int bitrate = Math.max(100, (int) Ui.nilai(kBitrate, 1000)) * 1000;
        new Thread(() -> {
            try {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                r.setDataSource(sumber.getAbsolutePath());
                int w0 = Integer.parseInt(r.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int h0 = Integer.parseInt(r.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                long durMs = Long.parseLong(r.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION));
                int tinggi = Math.max(2, h0 * lebar / w0) / 2 * 2;
                int fps = 24;
                MediaFormat format = MediaFormat.createVideoFormat(
                        MediaFormat.MIMETYPE_VIDEO_AVC, lebar, tinggi);
                format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
                format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar);
                MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                codec.start();
                File tujuan = new File(folderHasil(), "hasil-perkecil.mp4");
                MediaMuxer muxer = new MediaMuxer(tujuan.getAbsolutePath(),
                        MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                int trekMux = -1; boolean muxJalan = false;
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                long totalBingkai = durMs * fps / 1000;
                long terkirim = 0;
                boolean selesai = false;
                while (!selesai) {
                    if (terkirim <= totalBingkai) {
                        int idx = codec.dequeueInputBuffer(10000);
                        if (idx >= 0) {
                            ByteBuffer buf = codec.getInputBuffer(idx);
                            buf.clear();
                            if (terkirim == totalBingkai) {
                                codec.queueInputBuffer(idx, 0, 0,
                                        terkirim * 1000000 / fps,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                terkirim++;
                            } else {
                                android.graphics.Bitmap bmp = r.getFrameAtTime(
                                        terkirim * 1000000 / fps,
                                        MediaMetadataRetriever.OPTION_CLOSEST);
                                if (bmp != null) {
                                    android.graphics.Bitmap kecil = android.graphics.Bitmap
                                            .createScaledBitmap(bmp, lebar, tinggi, true);
                                    tulisYuv(kecil, buf);
                                }
                                codec.queueInputBuffer(idx, 0, lebar * tinggi * 3 / 2,
                                        terkirim * 1000000 / fps, 0);
                                terkirim++;
                            }
                        }
                    }
                    int out = codec.dequeueOutputBuffer(info, 10000);
                    if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        trekMux = muxer.addTrack(codec.getOutputFormat());
                        muxer.start(); muxJalan = true;
                    } else if (out >= 0) {
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) selesai = true;
                        ByteBuffer buf = codec.getOutputBuffer(out);
                        if (buf != null && info.size > 0 && muxJalan
                                && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            buf.position(info.offset); buf.limit(info.offset + info.size);
                            muxer.writeSampleData(trekMux, buf, info);
                        }
                        codec.releaseOutputBuffer(out, false);
                    }
                }
                codec.stop(); codec.release();
                if (muxJalan) muxer.stop();
                muxer.release(); r.release();
                runOnUiThread(() -> {
                    Ui.toast(this, "Tersimpan " + tujuan.getAbsolutePath()
                            + ", " + tujuan.length() + " byte");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Perkecil gagal: " + e.getMessage()));
            }
        }).start();
    }
    static void tulisYuv(android.graphics.Bitmap bmp, ByteBuffer buf) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int r = (px[i] >> 16) & 0xFF, g = (px[i] >> 8) & 0xFF, b = px[i] & 0xFF;
            buf.put((byte) Math.max(0, Math.min(255, (int) (0.299 * r + 0.587 * g + 0.114 * b))));
        }
        for (int y = 0; y < h; y += 2) for (int x = 0; x < w; x += 2) {
            int p = px[y * w + x];
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            buf.put((byte) Math.max(0, Math.min(255, (int) (128 - 0.169 * r - 0.331 * g + 0.5 * b))));
            buf.put((byte) Math.max(0, Math.min(255, (int) (128 + 0.5 * r - 0.419 * g - 0.081 * b))));
        }
    }
}
