package com.pla.manajermandiri;

import android.media.*;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;

/** Dekode/encode audio memakai codec bawaan Android, tanpa pustaka orang. */
public final class DekoderAudio {
    private DekoderAudio() {}
    public static final class Hasil { public float[] pcm; public int fs; }

    public static Hasil dekode(File berkas) throws Exception {
        String nama = berkas.getName().toLowerCase();
        if (nama.endsWith(".wav")) {
            MesinBerkas.Wav w = MesinBerkas.bacaWav(Files.readAllBytes(berkas.toPath()));
            Hasil h = new Hasil(); h.pcm = w.pcm; h.fs = w.fs; return h;
        }
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(berkas.getAbsolutePath());
        int trek = -1; MediaFormat format = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) { trek = i; format = f; break; }
        }
        if (trek < 0) { ex.release(); throw new IOException("Tidak ada trek audio"); }
        ex.selectTrack(trek);
        String mime = format.getString(MediaFormat.KEY_MIME);
        int fs = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int kanal = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
        MediaCodec codec = MediaCodec.createDecoderByType(mime);
        codec.configure(format, null, null, 0);
        codec.start();
        ByteArrayOutputStream mentah = new ByteArrayOutputStream();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean selesaiMasuk = false, selesaiKeluar = false;
        long batas = System.currentTimeMillis() + 120000;
        while (!selesaiKeluar) {
            if (System.currentTimeMillis() > batas) throw new IOException("Dekode terlalu lama");
            if (!selesaiMasuk) {
                int idx = codec.dequeueInputBuffer(10000);
                if (idx >= 0) {
                    ByteBuffer buf = codec.getInputBuffer(idx);
                    int n = ex.readSampleData(buf, 0);
                    if (n < 0) {
                        codec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        selesaiMasuk = true;
                    } else {
                        codec.queueInputBuffer(idx, 0, n, ex.getSampleTime(), 0);
                        ex.advance();
                    }
                }
            }
            int out = codec.dequeueOutputBuffer(info, 10000);
            if (out >= 0) {
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) selesaiKeluar = true;
                ByteBuffer buf = codec.getOutputBuffer(out);
                if (buf != null && info.size > 0) {
                    buf.position(info.offset); buf.limit(info.offset + info.size);
                    byte[] tmp = new byte[info.size]; buf.get(tmp);
                    mentah.write(tmp);
                }
                codec.releaseOutputBuffer(out, false);
            } else if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat f = codec.getOutputFormat();
                if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fs = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) kanal = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            }
        }
        codec.stop(); codec.release(); ex.release();
        byte[] b = mentah.toByteArray();
        int sampel = b.length / 2;
        float[] pcm;
        if (kanal == 2) {
            pcm = new float[sampel];
            for (int i = 0; i < sampel; i++)
                pcm[i] = (short) ((b[i * 2] & 0xFF) | (b[i * 2 + 1] << 8)) / 32768f;
        } else {
            pcm = new float[sampel * 2];
            for (int i = 0; i < sampel; i++) {
                float v = (short) ((b[i * 2] & 0xFF) | (b[i * 2 + 1] << 8)) / 32768f;
                pcm[i * 2] = v; pcm[i * 2 + 1] = v;
            }
        }
        Hasil h = new Hasil(); h.pcm = pcm; h.fs = fs; return h;
    }

    /** Encode AAC ke M4A dengan codec bawaan. */
    public static void encodeM4a(float[] pcmStereo, int fs, int bitrate, File tujuan) throws Exception {
        MediaFormat format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, fs, 2);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        codec.start();
        MediaMuxer muxer = new MediaMuxer(tujuan.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int trekMux = -1;
        boolean muxJalan = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int posisi = 0; // frame
        int totalFrame = pcmStereo.length / 2;
        boolean selesaiMasuk = false, selesaiKeluar = false;
        while (!selesaiKeluar) {
            if (!selesaiMasuk) {
                int idx = codec.dequeueInputBuffer(10000);
                if (idx >= 0) {
                    ByteBuffer buf = codec.getInputBuffer(idx);
                    buf.clear();
                    int maksFrame = buf.capacity() / 4;
                    int ambil = Math.min(maksFrame, totalFrame - posisi);
                    if (ambil <= 0) {
                        codec.queueInputBuffer(idx, 0, 0,
                                (long) totalFrame * 1000000 / fs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        selesaiMasuk = true;
                    } else {
                        for (int i = 0; i < ambil * 2; i++) {
                            short s = (short) (Math.max(-1, Math.min(1, pcmStereo[posisi * 2 + i])) * 32767);
                            buf.put((byte) (s & 0xFF)); buf.put((byte) ((s >> 8) & 0xFF));
                        }
                        codec.queueInputBuffer(idx, 0, ambil * 4,
                                (long) posisi * 1000000 / fs, 0);
                        posisi += ambil;
                    }
                }
            }
            int out = codec.dequeueOutputBuffer(info, 10000);
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                trekMux = muxer.addTrack(codec.getOutputFormat());
                muxer.start(); muxJalan = true;
            } else if (out >= 0) {
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) selesaiKeluar = true;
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
        muxer.release();
    }
}
