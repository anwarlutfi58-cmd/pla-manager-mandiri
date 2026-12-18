package com.pla.manajermandiri;

import android.media.*;
import com.pla.manajermandiri.mesin.MesinFormatAudio;
import com.pla.manajermandiri.mesin.MesinOgg;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Enkode AAC/Opus/Ogg Vorbis/AMR untuk DekoderAudio; dipisah
 * supaya berkas induk di bawah 450 baris. Isi sama persis. */
final class DekoderAudioEnkode {
    private DekoderAudioEnkode() {}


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

    /**
     * Encode Opus ke berkas .opus. Batas jujur: encoder Opus-nya adalah
     * encoder bawaan Android (MediaCodec MIMETYPE_AUDIO_OPUS, API
     * platform sejak Android 10/API 29), bukan encoder tulisan sendiri;
     * yang tulisan sendiri adalah muxer Ogg-nya (MesinOgg). Pemanggil
     * memberi PCM stereo fs 48000 (resample tidak dilakukan di sini).
     * Bila perangkat tidak punya encoder Opus, dilempar exception
     * berpesan jelas — tidak ada berkas palsu.
     */
    public static void encodeOpus(float[] pcmStereo, int fs, int bitrate, File tujuan) throws Exception {
        if (android.os.Build.VERSION.SDK_INT < 29)
            throw new IOException("Ekspor Opus butuh Android 10 atau lebih baru; "
                    + "perangkat ini Android " + android.os.Build.VERSION.RELEASE);
        MediaFormat format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, fs, 2);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
        MediaCodec codec;
        try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        } catch (Exception e) {
            throw new IOException("Perangkat ini tidak punya encoder Opus bawaan Android, "
                    + "jadi ekspor Opus tidak bisa dilakukan", e);
        }
        codec.start();
        java.util.List<byte[]> paket = new java.util.ArrayList<>();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int framePerPaket = fs / 50; // frame Opus 20 ms
        int posisi = 0; // frame
        int totalFrame = pcmStereo.length / 2;
        boolean selesaiMasuk = false, selesaiKeluar = false;
        try {
            while (!selesaiKeluar) {
                if (!selesaiMasuk) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        if (posisi >= totalFrame) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    (long) totalFrame * 1000000 / fs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        } else {
                            if (buf.capacity() < framePerPaket * 4)
                                throw new IOException("Buffer encoder Opus terlalu kecil");
                            // Frame terakhir yang kurang dari 20 ms diisi
                            // nol; granule akhir di muxer memotong padding
                            // itu kembali ke panjang asli.
                            for (int i = 0; i < framePerPaket * 2; i++) {
                                int sumber = posisi * 2 + i;
                                float v = sumber < pcmStereo.length ? pcmStereo[sumber] : 0f;
                                short s = (short) (Math.max(-1, Math.min(1, v)) * 32767);
                                buf.put((byte) (s & 0xFF)); buf.put((byte) ((s >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, framePerPaket * 4,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += framePerPaket;
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) selesaiKeluar = true;
                    ByteBuffer buf = codec.getOutputBuffer(out);
                    // Buang codec-config (OpusHead/OpusTags bawaan encoder);
                    // MesinOgg menulis header-nya sendiri.
                    if (buf != null && info.size > 0
                            && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        buf.position(info.offset); buf.limit(info.offset + info.size);
                        byte[] tmp = new byte[info.size]; buf.get(tmp);
                        paket.add(tmp);
                    }
                    codec.releaseOutputBuffer(out, false);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception abaikan) {}
            codec.release();
        }
        if (paket.isEmpty())
            throw new IOException("Encoder Opus tidak menghasilkan paket audio");
        long totalSampel48k = (long) totalFrame * 48000 / fs;
        Files.write(tujuan.toPath(), MesinOgg.bungkusOpus(paket, fs, 2, totalSampel48k));
    }

    /**
     * Encode OGG Vorbis (.ogg). Batas jujur sama seperti Opus:
     * encoder Vorbis-nya bawaan Android (MediaCodec
     * MIMETYPE_AUDIO_VORBIS), muxer Ogg-nya tulisan sendiri
     * (MesinOgg.bungkusVorbis). Header diambil dari codec-config
     * encoder (csd-0 gaya Matroska); bila perangkat tidak punya
     * encoder Vorbis atau header-nya tidak terbaca, exception
     * berpesan jelas — tidak ada berkas palsu.
     */
    public static void encodeOggVorbis(float[] pcmStereo, int fs,
                                       int bitrate, File tujuan)
            throws Exception {
        MediaFormat format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_VORBIS, fs, 2);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        MediaCodec codec;
        try {
            codec = MediaCodec.createEncoderByType(
                    MediaFormat.MIMETYPE_AUDIO_VORBIS);
            codec.configure(format, null, null,
                    MediaCodec.CONFIGURE_FLAG_ENCODE);
        } catch (Exception e) {
            throw new IOException("Perangkat ini tidak punya encoder "
                    + "Vorbis bawaan Android, jadi ekspor OGG tidak "
                    + "bisa dilakukan", e);
        }
        codec.start();
        List<byte[]> paket = new ArrayList<>();
        List<Long> granule = new ArrayList<>();
        List<byte[]> kepala = null;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int posisi = 0, totalFrame = pcmStereo.length / 2;
        boolean selesaiMasuk = false, selesaiKeluar = false;
        try {
            while (!selesaiKeluar) {
                if (!selesaiMasuk) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        int ambil = Math.min(buf.capacity() / 4,
                                totalFrame - posisi);
                        if (ambil <= 0) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    (long) totalFrame * 1000000 / fs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        } else {
                            for (int i = 0; i < ambil * 2; i++) {
                                short s = (short) (Math.max(-1, Math.min(1,
                                        pcmStereo[posisi * 2 + i])) * 32767);
                                buf.put((byte) (s & 0xFF));
                                buf.put((byte) ((s >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, ambil * 4,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += ambil;
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat f = codec.getOutputFormat();
                    if (f.containsKey("csd-0")) {
                        ByteBuffer csd = f.getByteBuffer("csd-0");
                        if (csd != null) {
                            byte[] b = new byte[csd.remaining()];
                            csd.get(b);
                            kepala = MesinOgg.pecahKepalaVorbis(b);
                        }
                    }
                } else if (out >= 0) {
                    if ((info.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        selesaiKeluar = true;
                    ByteBuffer buf = codec.getOutputBuffer(out);
                    if (buf != null && info.size > 0) {
                        buf.position(info.offset);
                        buf.limit(info.offset + info.size);
                        byte[] tmp = new byte[info.size];
                        buf.get(tmp);
                        if ((info.flags
                                & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            if (kepala == null)
                                kepala = MesinOgg.pecahKepalaVorbis(tmp);
                        } else {
                            paket.add(tmp);
                            // Granule dari cap waktu paket berikutnya
                            // tidak diketahui; pakai akhir paket ini
                            // dari presentationTimeUs + durasi lazim
                            // diperbaiki di bawah dari paket berikut.
                            granule.add(info.presentationTimeUs * fs / 1000000);
                        }
                    }
                    codec.releaseOutputBuffer(out, false);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception abaikan) {}
            codec.release();
        }
        if (kepala == null)
            throw new IOException("Encoder Vorbis perangkat ini tidak "
                    + "memberi header yang terbaca, jadi ekspor OGG "
                    + "dibatalkan");
        if (paket.isEmpty())
            throw new IOException("Encoder Vorbis tidak menghasilkan "
                    + "paket audio");
        // Granule tersimpan adalah awal tiap paket; granule akhir
        // paket i = awal paket i+1, paket terakhir = total frame.
        List<Long> granuleAkhir = new ArrayList<>();
        for (int i = 0; i < paket.size(); i++)
            granuleAkhir.add(i + 1 < paket.size()
                    ? granule.get(i + 1) : (long) totalFrame);
        Files.write(tujuan.toPath(),
                MesinOgg.bungkusVorbis(kepala, paket, granuleAkhir));
    }

    /**
     * Encode AMR-NB (.amr, mono 8000 Hz) atau AMR-WB (.awb, mono
     * 16000 Hz). Encoder-nya bawaan Android (MediaCodec
     * MIMETYPE_AUDIO_AMR_NB/WB); framing berkasnya tulisan sendiri
     * (kepala "#!AMR\n"/"#!AMR-WB\n" + bingkai encoder apa adanya).
     * Pemanggil memberi PCM stereo pada laju tujuan; di sini
     * dicampur ke mono. Tanpa encoder di perangkat: exception jelas.
     */
    public static void encodeAmr(float[] pcmStereo, int fs, int bitrate,
                                 boolean wb, File tujuan) throws Exception {
        String mime = wb ? MediaFormat.MIMETYPE_AUDIO_AMR_WB
                : MediaFormat.MIMETYPE_AUDIO_AMR_NB;
        MediaFormat format = MediaFormat.createAudioFormat(mime, fs, 1);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        MediaCodec codec;
        try {
            codec = MediaCodec.createEncoderByType(mime);
            codec.configure(format, null, null,
                    MediaCodec.CONFIGURE_FLAG_ENCODE);
        } catch (Exception e) {
            throw new IOException("Perangkat ini tidak punya encoder "
                    + (wb ? "AMR-WB" : "AMR") + " bawaan Android, jadi "
                    + "ekspor " + (wb ? "AMR-WB" : "AMR")
                    + " tidak bisa dilakukan", e);
        }
        codec.start();
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        hasil.write(MesinFormatAudio.kepalaAmr(wb));
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int posisi = 0, totalFrame = pcmStereo.length / 2;
        boolean selesaiMasuk = false, selesaiKeluar = false;
        int bingkai = 0;
        try {
            while (!selesaiKeluar) {
                if (!selesaiMasuk) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        int ambil = Math.min(buf.capacity() / 2,
                                totalFrame - posisi);
                        if (ambil <= 0) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    (long) totalFrame * 1000000 / fs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        } else {
                            for (int i = 0; i < ambil; i++) {
                                float mono = (pcmStereo[(posisi + i) * 2]
                                        + pcmStereo[(posisi + i) * 2 + 1]) / 2f;
                                short s = (short) (Math.max(-1,
                                        Math.min(1, mono)) * 32767);
                                buf.put((byte) (s & 0xFF));
                                buf.put((byte) ((s >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, ambil * 2,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += ambil;
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out >= 0) {
                    if ((info.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        selesaiKeluar = true;
                    ByteBuffer buf = codec.getOutputBuffer(out);
                    if (buf != null && info.size > 0
                            && (info.flags
                            & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        buf.position(info.offset);
                        buf.limit(info.offset + info.size);
                        byte[] tmp = new byte[info.size];
                        buf.get(tmp);
                        hasil.write(tmp);
                        bingkai++;
                    }
                    codec.releaseOutputBuffer(out, false);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception abaikan) {}
            codec.release();
        }
        if (bingkai == 0)
            throw new IOException("Encoder " + (wb ? "AMR-WB" : "AMR")
                    + " tidak menghasilkan bingkai audio");
        Files.write(tujuan.toPath(), hasil.toByteArray());
    }
}
