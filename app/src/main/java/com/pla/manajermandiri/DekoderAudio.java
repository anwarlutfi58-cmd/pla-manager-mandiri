package com.pla.manajermandiri;

import android.media.*;
import com.pla.manajermandiri.mesin.MesinDekodeOpsi;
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
 * (WAV/RF64/W64/AIFF/AU/CAF/VOC) dan APE/TTA/WavPack/Shorten
 * didekode mesin sendiri MesinDekodePcm; format terkompresi
 * lain memakai codec bawaan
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
        return dekode(berkas, null);
    }

    /**
     * Dekode dengan kata sandi TTA dari pengguna (null bila
     * belum diberikan; TTA terenkripsi lalu melempar
     * MesinDekodeOpsi.PerluKataSandiException supaya UI
     * memintanya). Berkas koreksi .wvc di sebelah .wv hibrida
     * ikut dibaca otomatis bila ada.
     */
    public static Hasil dekode(File berkas, char[] kataSandi)
            throws Exception {
        MesinDekodeOpsi opsi = new MesinDekodeOpsi(kataSandi,
                bacaKoreksiWvc(berkas));
        byte[] kepala = bacaKepala(berkas);
        String dariIsi = MesinFormatAudio.kenaliDariKepala(kepala);
        String ext = MesinFormatAudio.ekstensi(berkas.getName());
        String jenis = dariIsi.isEmpty() ? ext : dariIsi;
        if (jenis.equals("mid") || jenis.equals("midi")
                || jenis.equals("kar") || jenis.equals("rmi"))
            throw new IOException("MIDI adalah partitur, bukan gelombang "
                    + "suara: bisa diputar, tidak bisa diedit sebagai audio");
        // Format yang wadahnya bisa diurai sendiri (WMA, RealAudio,
        // Speex, QCP/EVRC, VQF, ATRAC/OMA, DVF/MSV): bila isi
        // wadahnya sanggup didekode sendiri (mis. OMA LPCM/MP3,
        // ASF MP3/PCM) hasilnya dipakai; bila tidak, penolakan
        // menyebut nama codec/DRM-nya, bukan pesan umum.
        if (MesinFormatAudio.DIKENALI_SAJA.contains(jenis)
                && MesinDekodePcm.punyaDekoderSendiriEkstensi(jenis)) {
            MesinDekodePcm.Hasil w = MesinDekodePcm.dekode(
                    Files.readAllBytes(berkas.toPath()), jenis, opsi);
            Hasil h = new Hasil();
            h.pcm = w.pcm; h.fs = w.fs; h.format = w.format;
            return h;
        }
        if (MesinFormatAudio.DIKENALI_SAJA.contains(jenis))
            throw new IOException(MesinFormatAudio.pesanBelumBisa(jenis));
        // Wadah PCM dan format dekoder sendiri lain: dekoder
        // sendiri dulu (Android umumnya tidak membuka AIFF/AU/CAF/
        // VOC/W64/GSM/MMF/DSD/tracker sama sekali). Ekstensi nama
        // dipakai sebagai petunjuk untuk format tanpa kepala
        // (GSM/PCM mentah, MOD) dan MQA; opsi membawa kata sandi
        // TTA dan koreksi .wvc.
        if (MesinDekodePcm.punyaDekoderSendiri(kepala)
                || MesinDekodePcm.punyaDekoderSendiriEkstensi(ext)) {
            try {
                MesinDekodePcm.Hasil w = MesinDekodePcm.dekode(
                        Files.readAllBytes(berkas.toPath()), ext, opsi);
                Hasil h = new Hasil();
                h.pcm = w.pcm; h.fs = w.fs; h.format = w.format;
                return h;
            } catch (MesinDekodeOpsi.PerluKataSandiException e) {
                throw e;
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
                        Files.readAllBytes(berkas.toPath()), ext, opsi);
                Hasil h = new Hasil();
                h.pcm = w.pcm; h.fs = w.fs; h.format = w.format;
                return h;
            } catch (MesinDekodeOpsi.PerluKataSandiException e2) {
                throw e2;
            } catch (Exception abaikan) {
                throw new IOException("Tidak bisa memuat audio"
                        + (jenis.isEmpty() ? "" : " " + jenis.toUpperCase())
                        + ": " + e.getMessage(), e);
            }
        }
    }

    /** Koreksi .wvc sebelahan berkas .wv, bila ada. */
    private static byte[] bacaKoreksiWvc(File berkas) {
        String nama = berkas.getName();
        if (!nama.toLowerCase(java.util.Locale.US).endsWith(".wv"))
            return null;
        File induk = berkas.getParentFile();
        String dasar = nama.substring(0, nama.length() - 3);
        for (String akhiran : new String[]{".wvc", ".WVC"}) {
            File koreksi = induk == null ? new File(dasar + akhiran)
                    : new File(induk, dasar + akhiran);
            if (koreksi.isFile()) {
                try {
                    return Files.readAllBytes(koreksi.toPath());
                } catch (Exception abaikan) {
                    return null;
                }
            }
        }
        return null;
    }

    private static byte[] bacaKepala(File berkas) {
        try (InputStream in = new FileInputStream(berkas)) {
            byte[] kepala = new byte[4096];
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

    // ===== Delegasi enkode (isi di DekoderAudioEnkode) =====
    public static void encodeM4a(float[] pcmStereo, int fs, int bitrate,
                                 File tujuan) throws Exception {
        DekoderAudioEnkode.encodeM4a(pcmStereo, fs, bitrate, tujuan);
    }
    public static void encodeOpus(float[] pcmStereo, int fs, int bitrate,
                                  File tujuan) throws Exception {
        DekoderAudioEnkode.encodeOpus(pcmStereo, fs, bitrate, tujuan);
    }
    public static void encodeOggVorbis(float[] pcmStereo, int fs,
                                       int bitrate, File tujuan)
            throws Exception {
        DekoderAudioEnkode.encodeOggVorbis(pcmStereo, fs, bitrate, tujuan);
    }
    public static void encodeAmr(float[] pcmStereo, int fs, int bitrate,
                                 boolean wb, File tujuan) throws Exception {
        DekoderAudioEnkode.encodeAmr(pcmStereo, fs, bitrate, wb, tujuan);
    }
}
