package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinMp3;
import com.pla.manajermandiri.mesin.MesinSumberPcm;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Enkoder ekspor editor audio: MP3 VBR dan AAC ADTS. */
abstract class EditorAudioEnkoder extends EditorAudioEksporTulis {
    /** Laju yang sanggup ditulis enkoder MP3 sendiri. */
    int fsMp3(int laju) {
        if (laju == 32000 || laju == 44100 || laju == 48000) return laju;
        if (laju < 38000) return 32000;
        if (laju > 46000) return 48000;
        return 44100;
    }

    /** Bitrate yang sanggup ditulis enkoder MP3 sendiri (MPEG-1). */
    int kbpsMp3(int kbps) {
        int[] tangga = {32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        int terbaik = 32;
        for (int t : tangga) if (t <= kbps) terbaik = t;
        return terbaik;
    }

    /** MP3 VBR mandiri: bitrate tiap potongan mengikuti energi + mutu
     *  (mutu 100 = -q:a 0 lama, mutu rendah = bitrate lebih hemat). */
    void enkodeMp3VbrAliran(MesinSumberPcm.Sumber sumber, int fs,
                            int mutu, File tujuan) throws Exception {
        int potongFrame = 1152 * 20;
        long frames = sumber.totalFrame();
        int maksKbps = 96 + (int) (224 * Math.max(0, Math.min(100, mutu)) / 100.0);
        float[] bagian = new float[potongFrame * 2];
        try (OutputStream hasil = new java.io.BufferedOutputStream(
                new FileOutputStream(tujuan), 65536)) {
            for (long mulai = 0; mulai < frames; mulai += potongFrame) {
                int ambil = (int) Math.min(potongFrame, frames - mulai);
                sumber.baca(mulai, bagian, ambil);
                double kuadrat = 0;
                for (int i = 0; i < ambil * 2; i++)
                    kuadrat += (double) bagian[i] * bagian[i];
                double rms = ambil == 0 ? 0
                        : Math.sqrt(kuadrat / (ambil * 2.0));
                double db = rms > 0 ? 20 * Math.log10(rms) : -60;
                double bagianMutu = Math.max(0, Math.min(1, (db + 50) / 45.0));
                int kbps = kbpsMp3((int) (96 + (maksKbps - 96) * bagianMutu));
                final long mulaiTetap = mulai;
                MesinMp3.enkodeAliran(
                        MesinSumberPcm.dariArray(
                                java.util.Arrays.copyOf(bagian, ambil * 2)),
                        fs, kbps, hasil,
                        persen -> laporEnkode(frames == 0 ? 100
                                : (int) ((mulaiTetap
                                        + ambil * persen / 100) * 100
                                        / frames)));
            }
        }
    }

    /** AAC mentah (.aac) dengan kepala ADTS, encoder bawaan Android. */
    void enkodeAacAdts(MesinSumberPcm.Sumber pcm, int fs, int bitrate, File tujuan)
            throws Exception {
        android.media.MediaFormat format = android.media.MediaFormat
                .createAudioFormat(android.media.MediaFormat.MIMETYPE_AUDIO_AAC, fs, 2);
        format.setInteger(android.media.MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(android.media.MediaFormat.KEY_AAC_PROFILE,
                android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        android.media.MediaCodec codec = android.media.MediaCodec
                .createEncoderByType(android.media.MediaFormat.MIMETYPE_AUDIO_AAC);
        codec.configure(format, null, null,
                android.media.MediaCodec.CONFIGURE_FLAG_ENCODE);
        codec.start();
        int[] lajuTabel = {96000, 88200, 64000, 48000, 44100, 32000, 24000,
                22050, 16000, 12000, 11025, 8000};
        int idxLaju = 4;
        for (int i = 0; i < lajuTabel.length; i++)
            if (lajuTabel[i] == fs) idxLaju = i;
        android.media.MediaCodec.BufferInfo info =
                new android.media.MediaCodec.BufferInfo();
        long posisi = 0, totalFrame = pcm.totalFrame();
        boolean selesaiMasuk = false, selesaiKeluar = false;
        try (OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(tujuan), 65536)) {
            while (!selesaiKeluar) {
                if (!selesaiMasuk) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        java.nio.ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        int maksFrame = buf.capacity() / 4;
                        int ambil = (int) Math.min(maksFrame, totalFrame - posisi);
                        if (ambil <= 0) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    (long) totalFrame * 1000000 / fs,
                                    android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        } else {
                            float[] bufSampel = new float[ambil * 2];
                            pcm.baca(posisi, bufSampel, ambil);
                            for (int i = 0; i < ambil * 2; i++) {
                                short smp = (short) (Math.max(-1, Math.min(1,
                                        bufSampel[i])) * 32767);
                                buf.put((byte) (smp & 0xFF));
                                buf.put((byte) ((smp >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, ambil * 4,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += ambil;
                            laporEnkode(totalFrame == 0 ? 100
                                    : (int) (posisi * 100L / totalFrame));
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out >= 0) {
                    if ((info.flags
                            & android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        selesaiKeluar = true;
                    java.nio.ByteBuffer buf = codec.getOutputBuffer(out);
                    if (buf != null && info.size > 0 && (info.flags
                            & android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        byte[] paket = new byte[info.size];
                        buf.position(info.offset);
                        buf.limit(info.offset + info.size);
                        buf.get(paket);
                        o.write(kepalaAdts(idxLaju, paket.length + 7));
                        o.write(paket);
                    }
                    codec.releaseOutputBuffer(out, false);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception ignored) {}
            codec.release();
        }
    }

    static byte[] kepalaAdts(int idxLaju, int panjangTotal) {
        byte[] h = new byte[7];
        h[0] = (byte) 0xFF;
        h[1] = (byte) 0xF1; // MPEG-4, tanpa CRC
        h[2] = (byte) ((1 << 6) | (idxLaju << 2) | (2 >> 2)); // LC, laju, kanal
        h[3] = (byte) (((2 & 3) << 6) | (panjangTotal >> 11));
        h[4] = (byte) (panjangTotal >> 3);
        h[5] = (byte) (((panjangTotal & 7) << 5) | 0x1F);
        h[6] = (byte) 0xFC;
        return h;
    }
}
