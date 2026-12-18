package com.pla.manajermandiri;

import android.media.*;
import com.pla.manajermandiri.mesin.MesinDekodePcm;
import com.pla.manajermandiri.mesin.MesinFormatAudio;
import com.pla.manajermandiri.mesin.MesinOgg;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekode/encode audio tanpa pustaka orang: wadah PCM
 * (WAV/RF64/W64/AIFF/AU/CAF/VOC) didekode mesin sendiri
 * MesinDekodePcm; format terkompresi memakai codec bawaan
 * Android (MediaExtractor+MediaCodec). Bila jalur Android gagal
 * dan mesin sendiri sanggup, mesin sendiri yang dipakai — dan
 * sebaliknya. Kegagalan dilaporkan dengan nama formatnya.
 */
public final class DekoderAudio {
    private DekoderAudio() {}
    public static final class Hasil {
        public float[] pcm; public int fs;
        /** Nama format terbaca, mis. "AIFF PCM 16-bit"; boleh kosong. */
        public String format = "";
    }

    public static Hasil dekode(File berkas) throws Exception {
        byte[] kepala = bacaKepala(berkas);
        String dariIsi = MesinFormatAudio.kenaliDariKepala(kepala);
        String ext = MesinFormatAudio.ekstensi(berkas.getName());
        String jenis = dariIsi.isEmpty() ? ext : dariIsi;
        if (jenis.equals("mid") || jenis.equals("midi")
                || jenis.equals("kar") || jenis.equals("rmi"))
            throw new IOException("MIDI adalah partitur, bukan gelombang "
                    + "suara: bisa diputar, tidak bisa diedit sebagai audio");
        if (MesinFormatAudio.DIKENALI_SAJA.contains(jenis))
            throw new IOException("Format " + jenis.toUpperCase()
                    + " dikenali, tetapi belum ada dekodernya di aplikasi ini");
        // Wadah PCM: dekoder sendiri dulu (Android umumnya tidak
        // membuka AIFF/AU/CAF/VOC/W64 sama sekali).
        if (MesinDekodePcm.punyaDekoderSendiri(kepala)) {
            try {
                MesinDekodePcm.Hasil w = MesinDekodePcm.dekode(
                        Files.readAllBytes(berkas.toPath()));
                Hasil h = new Hasil();
                h.pcm = w.pcm; h.fs = w.fs; h.format = w.format;
                return h;
            } catch (IOException e) {
                // Codec di dalam wadah mungkin dikenal Android
                // (mis. CAF AAC): coba jalur Android di bawah.
                try { return dekodeAndroid(berkas); }
                catch (Exception e2) { throw e; }
            }
        }
        try {
            return dekodeAndroid(berkas);
        } catch (Exception e) {
            // Nama salah ekstensi/kepala tak terbaca: coba sendiri.
            try {
                MesinDekodePcm.Hasil w = MesinDekodePcm.dekode(
                        Files.readAllBytes(berkas.toPath()));
                Hasil h = new Hasil();
                h.pcm = w.pcm; h.fs = w.fs; h.format = w.format;
                return h;
            } catch (Exception abaikan) {
                throw new IOException("Tidak bisa memuat audio"
                        + (jenis.isEmpty() ? "" : " " + jenis.toUpperCase())
                        + ": " + e.getMessage(), e);
            }
        }
    }

    private static byte[] bacaKepala(File berkas) {
        try (InputStream in = new FileInputStream(berkas)) {
            byte[] kepala = new byte[512];
            int n = in.read(kepala);
            if (n <= 0) return new byte[0];
            byte[] hasil = new byte[n];
            System.arraycopy(kepala, 0, hasil, 0, n);
            return hasil;
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static Hasil dekodeAndroid(File berkas) throws Exception {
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
        int pengkodeanPcm = AudioFormat.ENCODING_PCM_16BIT;
        MediaCodec codec;
        try {
            codec = MediaCodec.createDecoderByType(mime);
        } catch (Exception e) {
            ex.release();
            throw new IOException("Perangkat ini tidak punya dekoder "
                    + mime, e);
        }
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
                if (f.containsKey(MediaFormat.KEY_PCM_ENCODING))
                    pengkodeanPcm = f.getInteger(MediaFormat.KEY_PCM_ENCODING);
            }
        }
        codec.stop(); codec.release(); ex.release();
        byte[] b = mentah.toByteArray();
        if (b.length == 0)
            throw new IOException("Dekoder " + mime + " tidak menghasilkan suara");
        // Keluaran codec: PCM 16-bit, atau float bila codec
        // melaporkannya (sebagian dekoder FLAC/Opus). Kanal >2
        // dicampur turun, tidak lagi diperlakukan sebagai mono.
        float[] antar;
        if (pengkodeanPcm == AudioFormat.ENCODING_PCM_FLOAT) {
            int sampel = b.length / 4;
            antar = new float[sampel];
            ByteBuffer buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < sampel; i++) antar[i] = buf.getFloat(i * 4);
        } else {
            int sampel = b.length / 2;
            antar = new float[sampel];
            for (int i = 0; i < sampel; i++)
                antar[i] = (short) ((b[i * 2] & 0xFF) | (b[i * 2 + 1] << 8)) / 32768f;
        }
        MesinDekodePcm.Hasil stereo = MesinDekodePcm.hasilStereoPublik(
                antar, Math.max(1, kanal), fs, mime);
        Hasil h = new Hasil();
        h.pcm = stereo.pcm; h.fs = fs; h.format = mime;
        return h;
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
