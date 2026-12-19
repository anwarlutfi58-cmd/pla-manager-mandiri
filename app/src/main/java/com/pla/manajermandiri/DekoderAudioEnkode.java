package com.pla.manajermandiri;

import android.media.*;
import com.pla.manajermandiri.mesin.MesinFormatAudio;
import com.pla.manajermandiri.mesin.MesinOgg;
import com.pla.manajermandiri.mesin.MesinSumberPcm;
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
    public static void encodeM4a(MesinSumberPcm.Sumber pcmStereo, int fs, int bitrate, File tujuan, MesinSumberPcm.Kemajuan kemajuan) throws Exception {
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
        long posisi = 0; // frame
        long totalFrame = pcmStereo.totalFrame();
        boolean selesaiMasuk = false, selesaiKeluar = false;
        while (!selesaiKeluar) {
            if (!selesaiMasuk) {
                int idx = codec.dequeueInputBuffer(10000);
                if (idx >= 0) {
                    ByteBuffer buf = codec.getInputBuffer(idx);
                    buf.clear();
                    int maksFrame = buf.capacity() / 4;
                    int ambil = (int) Math.min(maksFrame, totalFrame - posisi);
                    if (ambil <= 0) {
                        codec.queueInputBuffer(idx, 0, 0,
                                (long) totalFrame * 1000000 / fs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        selesaiMasuk = true;
                    } else {
                        float[] bufSampel = new float[ambil * 2];
                        pcmStereo.baca(posisi, bufSampel, ambil);
                        for (int i = 0; i < ambil * 2; i++) {
                            short s = (short) (Math.max(-1, Math.min(1, bufSampel[i])) * 32767);
                            buf.put((byte) (s & 0xFF)); buf.put((byte) ((s >> 8) & 0xFF));
                        }
                        codec.queueInputBuffer(idx, 0, ambil * 4,
                                (long) posisi * 1000000 / fs, 0);
                        posisi += ambil;
                        if (kemajuan != null && totalFrame > 0) kemajuan.lapor((int) (posisi * 100 / totalFrame));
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
    public static void encodeOpus(MesinSumberPcm.Sumber pcmStereo, int fs, int bitrate, File tujuan, MesinSumberPcm.Kemajuan kemajuan) throws Exception {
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
        OutputStream keluarOpus = new BufferedOutputStream(
                new FileOutputStream(tujuan), 65536);
        MesinOgg.PenulisAliran penulisOpus = new MesinOgg.PenulisAliran(keluarOpus);
        penulisOpus.mulaiOpus(fs, 2);
        int[] jumlahPaketOpus = {0};
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int framePerPaket = fs / 50; // frame Opus 20 ms
        long posisi = 0; // frame
        long totalFrame = pcmStereo.totalFrame();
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
                            float[] bufSampel = new float[framePerPaket * 2];
                            pcmStereo.baca(posisi, bufSampel, framePerPaket);
                            for (int i = 0; i < framePerPaket * 2; i++) {
                                float v = bufSampel[i];
                                short s = (short) (Math.max(-1, Math.min(1, v)) * 32767);
                                buf.put((byte) (s & 0xFF)); buf.put((byte) ((s >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, framePerPaket * 4,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += framePerPaket;
                            if (kemajuan != null && totalFrame > 0)
                                kemajuan.lapor((int) (Math.min(totalFrame, posisi) * 100 / totalFrame));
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
                        penulisOpus.paketOpus(tmp);
                        jumlahPaketOpus[0]++;
                    }
                    codec.releaseOutputBuffer(out, false);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception abaikan) {}
            codec.release();
        }
        if (jumlahPaketOpus[0] == 0) {
            keluarOpus.close();
            throw new IOException("Encoder Opus tidak menghasilkan paket audio");
        }
        long totalSampel48k = totalFrame * 48000 / fs;
        penulisOpus.selesai(Math.min(312 + totalSampel48k,
                penulisOpus.kumulatifOpus()));
        keluarOpus.close();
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
    public static void encodeOggVorbis(MesinSumberPcm.Sumber pcmStereo, int fs,
                                       int bitrate, File tujuan,
                                       MesinSumberPcm.Kemajuan kemajuan)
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
        // Paket audio dialirkan ke berkas sementara (kepala
        // Vorbis baru diketahui dari codec-config); granule
        // awal tiap paket dicatat, isi paket tidak di RAM.
        File paketTemp = File.createTempFile("ogg-paket", ".tmp");
        DataOutputStream paketKeluar = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(paketTemp), 65536));
        List<Long> granule = new ArrayList<>();
        List<byte[]> kepala = null;
        int[] jumlahPaketOgg = {0};
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long posisi = 0, totalFrame = pcmStereo.totalFrame();
        boolean selesaiMasuk = false, selesaiKeluar = false;
        try {
            while (!selesaiKeluar) {
                if (!selesaiMasuk) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        int ambil = (int) Math.min(buf.capacity() / 4,
                                totalFrame - posisi);
                        if (ambil <= 0) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    (long) totalFrame * 1000000 / fs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        } else {
                            float[] bufSampel = new float[ambil * 2];
                            pcmStereo.baca(posisi, bufSampel, ambil);
                            for (int i = 0; i < ambil * 2; i++) {
                                short s = (short) (Math.max(-1, Math.min(1,
                                        bufSampel[i])) * 32767);
                                buf.put((byte) (s & 0xFF));
                                buf.put((byte) ((s >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, ambil * 4,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += ambil;
                        if (kemajuan != null && totalFrame > 0) kemajuan.lapor((int) (posisi * 100 / totalFrame));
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
                            paketKeluar.writeInt(tmp.length);
                            paketKeluar.write(tmp);
                            jumlahPaketOgg[0]++;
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
        if (kepala == null) {
            paketKeluar.close();
            if (paketTemp.exists() && !paketTemp.delete())
                paketTemp.deleteOnExit();
            throw new IOException("Encoder Vorbis perangkat ini tidak "
                    + "memberi header yang terbaca, jadi ekspor OGG "
                    + "dibatalkan");
        }
        paketKeluar.close();
        try {
            if (jumlahPaketOgg[0] == 0)
                throw new IOException("Encoder Vorbis tidak menghasilkan "
                        + "paket audio");
            try (OutputStream keluarOgg = new BufferedOutputStream(
                    new FileOutputStream(tujuan), 65536);
                 DataInputStream paketMasuk = new DataInputStream(
                    new BufferedInputStream(new FileInputStream(paketTemp), 65536))) {
                MesinOgg.PenulisAliran penulis =
                        new MesinOgg.PenulisAliran(keluarOgg);
                penulis.mulaiVorbis(kepala);
                for (int i = 0; i < jumlahPaketOgg[0]; i++) {
                    int len = paketMasuk.readInt();
                    byte[] tmp = new byte[len];
                    paketMasuk.readFully(tmp);
                    long granuleAkhir = i + 1 < granule.size()
                            ? granule.get(i + 1) : totalFrame;
                    penulis.paketVorbis(tmp, granuleAkhir);
                }
                penulis.selesai(-1);
            }
        } finally {
            if (paketTemp.exists() && !paketTemp.delete())
                paketTemp.deleteOnExit();
        }
    }

    /**
     * Encode AMR-NB (.amr, mono 8000 Hz) atau AMR-WB (.awb, mono
     * 16000 Hz). Encoder-nya bawaan Android (MediaCodec
     * MIMETYPE_AUDIO_AMR_NB/WB); framing berkasnya tulisan sendiri
     * (kepala "#!AMR\n"/"#!AMR-WB\n" + bingkai encoder apa adanya).
     * Pemanggil memberi PCM stereo pada laju tujuan; di sini
     * dicampur ke mono. Tanpa encoder di perangkat: exception jelas.
     */
    public static void encodeAmr(MesinSumberPcm.Sumber pcmStereo, int fs, int bitrate,
                                 boolean wb, File tujuan,
                                 MesinSumberPcm.Kemajuan kemajuan) throws Exception {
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
        OutputStream hasil = new BufferedOutputStream(
                new FileOutputStream(tujuan), 65536);
        hasil.write(MesinFormatAudio.kepalaAmr(wb));
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long posisi = 0, totalFrame = pcmStereo.totalFrame();
        boolean selesaiMasuk = false, selesaiKeluar = false;
        int bingkai = 0;
        try {
            while (!selesaiKeluar) {
                if (!selesaiMasuk) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        int ambil = (int) Math.min(buf.capacity() / 2,
                                totalFrame - posisi);
                        if (ambil <= 0) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    (long) totalFrame * 1000000 / fs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        } else {
                            float[] bufSampel = new float[ambil * 2];
                            pcmStereo.baca(posisi, bufSampel, ambil);
                            for (int i = 0; i < ambil; i++) {
                                float mono = (bufSampel[i * 2]
                                        + bufSampel[i * 2 + 1]) / 2f;
                                short s = (short) (Math.max(-1,
                                        Math.min(1, mono)) * 32767);
                                buf.put((byte) (s & 0xFF));
                                buf.put((byte) ((s >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, ambil * 2,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += ambil;
                        if (kemajuan != null && totalFrame > 0) kemajuan.lapor((int) (posisi * 100 / totalFrame));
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
        hasil.close();
        if (bingkai == 0)
            throw new IOException("Encoder " + (wb ? "AMR-WB" : "AMR")
                    + " tidak menghasilkan bingkai audio");
    }
}
