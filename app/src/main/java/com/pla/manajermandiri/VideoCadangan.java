package com.pla.manajermandiri;

import android.graphics.Bitmap;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaFormat;

import com.pla.manajermandiri.mesin.MesinVideoWadah;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * Jalan cadangan editor video untuk wadah yang tidak bisa dibuka
 * MediaMetadataRetriever/MediaExtractor Android (avi, flv, ts,
 * mpg, wmv, mkv sebagian): demuxer sendiri MesinVideoWadah
 * memisahkan sampel, MediaCodec bawaan HP mendekode bingkai dan
 * suara. Codec yang tidak ada di HP (mis. WMV2, Sorenson) tetap
 * gagal dengan pesan jujur dari pemanggil.
 */
final class VideoCadangan {
    private VideoCadangan() {}

    private static String kunciCache;
    private static MesinVideoWadah.Info cacheInfo;

    static synchronized MesinVideoWadah.Info info(File berkas) {
        if (berkas == null) return null;
        String kunci = berkas.getAbsolutePath() + "|" + berkas.length()
                + "|" + berkas.lastModified();
        if (kunci.equals(kunciCache)) return cacheInfo;
        MesinVideoWadah.Info info = MesinVideoWadah.baca(berkas);
        kunciCache = kunci;
        cacheInfo = info;
        return info;
    }

    static boolean bisaVideo(MesinVideoWadah.Info info) {
        return info != null && !info.video.isEmpty() && !info.berDrm
                && ((info.mimeVideo != null && !info.mimeVideo.isEmpty())
                || com.pla.manajermandiri.mesin.MesinVideoPratinjau
                        .bisaSendiri(info));
    }

    /** Bingkai pratinjau pertama: dekoder sendiri atau MediaCodec. */
    static Bitmap bingkaiPratinjau(File berkas) throws Exception {
        MesinVideoWadah.Info info = info(berkas);
        if (info == null) throw new Exception("wadah video tidak dikenal");
        if (info.berDrm) throw new Exception(
                "video ber-DRM/terenkripsi, tidak bisa didekode");
        if (com.pla.manajermandiri.mesin.MesinVideoPratinjau
                .bisaSendiri(info)) {
            com.pla.manajermandiri.mesin.MesinGambarFormat.Gambar g =
                    com.pla.manajermandiri.mesin.MesinVideoPratinjau
                            .bingkaiPada(berkas, info, 0);
            return Bitmap.createBitmap(g.argb, g.lebar, g.tinggi,
                    Bitmap.Config.ARGB_8888);
        }
        DekoderBingkai dekoder = new DekoderBingkai(berkas, info);
        try { return dekoder.bingkaiPada(0); }
        finally { dekoder.tutup(); }
    }

    /** Dekoder bingkai berurutan dari sampel demuxer sendiri. */
    static final class DekoderBingkai {
        private final File berkas;
        private final MesinVideoWadah.Info info;
        private MediaCodec codec;
        private int indeksSampelBerikut;
        private long waktuTerakhirUs = -1;
        private Bitmap terakhir;
        private boolean selesai;

        DekoderBingkai(File berkas, MesinVideoWadah.Info info) throws Exception {
            this.berkas = berkas;
            this.info = info;
            // Dekoder sendiri didahulukan bila codec-nya sudah
            // terbukti, walau MediaCodec juga punya mime-nya.
            if (com.pla.manajermandiri.mesin.MesinVideoPratinjau
                    .bisaSendiri(info)
                    || info.mimeVideo == null
                    || info.mimeVideo.isEmpty()) {
                sendiri = true;
            } else {
                buatCodec();
            }
        }

        private boolean sendiri;

        private void buatCodec() throws Exception {
            int w = Math.max(2, info.lebar);
            int h = Math.max(2, info.tinggi);
            MediaFormat format = MediaFormat.createVideoFormat(
                    info.mimeVideo, w, h);
            if (info.configVideo != null && info.configVideo.length > 0) {
                byte[] csd = info.configVideo;
                if (info.mimeVideo.equals("video/avc"))
                    csd = MesinVideoWadah.configKeAnnexB(csd, false);
                else if (info.mimeVideo.equals("video/hevc"))
                    csd = MesinVideoWadah.configKeAnnexB(csd, true);
                format.setByteBuffer("csd-0", ByteBuffer.wrap(csd));
            }
            codec = MediaCodec.createDecoderByType(info.mimeVideo);
            codec.configure(format, null, null, 0);
            codec.start();
            indeksSampelBerikut = 0;
            waktuTerakhirUs = -1;
            selesai = false;
        }

        private void mulaiUlangDariKunci(long waktuUs) throws Exception {
            try { codec.stop(); } catch (Exception ignored) {}
            try { codec.release(); } catch (Exception ignored) {}
            buatCodec();
            int pilih = 0;
            for (int i = 0; i < info.video.size(); i++) {
                MesinVideoWadah.Sampel s = info.video.get(i);
                if (s.waktuUs <= waktuUs && s.kunci) pilih = i;
                if (s.waktuUs > waktuUs) break;
            }
            indeksSampelBerikut = pilih;
        }

        /** Bingkai terdekat pada waktuUs (maju berurutan paling cepat). */
        synchronized Bitmap bingkaiPada(long waktuUs) throws Exception {
            if (sendiri) {
                com.pla.manajermandiri.mesin.MesinGambarFormat.Gambar g =
                        com.pla.manajermandiri.mesin.MesinVideoPratinjau
                                .bingkaiPada(berkas, info, waktuUs);
                return Bitmap.createBitmap(g.argb, g.lebar, g.tinggi,
                        Bitmap.Config.ARGB_8888);
            }
            if (terakhir != null && waktuUs == waktuTerakhirUs)
                return terakhir;
            if (waktuTerakhirUs >= 0
                    && (waktuUs < waktuTerakhirUs
                            || waktuUs - waktuTerakhirUs > 3000000))
                mulaiUlangDariKunci(waktuUs);
            MediaCodec.BufferInfo keterangan = new MediaCodec.BufferInfo();
            long batasWaktu = System.currentTimeMillis() + 15000;
            while (System.currentTimeMillis() < batasWaktu) {
                // Suapi sampel berikutnya bila ada penyangga masuk.
                if (!selesai) {
                    int idxMasuk = codec.dequeueInputBuffer(10000);
                    if (idxMasuk >= 0) {
                        if (indeksSampelBerikut < info.video.size()) {
                            MesinVideoWadah.Sampel s =
                                    info.video.get(indeksSampelBerikut++);
                            byte[] data = MesinVideoWadah.bacaSampel(berkas, s);
                            if (info.mimeVideo.equals("video/avc")
                                    || info.mimeVideo.equals("video/hevc"))
                                data = MesinVideoWadah.keAnnexB(data,
                                        info.panjangNal);
                            ByteBuffer masuk = codec.getInputBuffer(idxMasuk);
                            masuk.clear();
                            if (data.length > masuk.remaining()) {
                                // Sampel lebih besar dari penyangga:
                                // potong tidak aman, lewati bingkai ini.
                                codec.queueInputBuffer(idxMasuk, 0, 0,
                                        s.waktuUs, 0);
                            } else {
                                masuk.put(data);
                                codec.queueInputBuffer(idxMasuk, 0,
                                        data.length, s.waktuUs, 0);
                            }
                        } else {
                            codec.queueInputBuffer(idxMasuk, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesai = true;
                        }
                    }
                }
                int idxKeluar = codec.dequeueOutputBuffer(keterangan, 10000);
                if (idxKeluar >= 0) {
                    long waktuBingkai = keterangan.presentationTimeUs;
                    Image gambar = null;
                    try { gambar = codec.getOutputImage(idxKeluar); }
                    catch (Exception ignored) {}
                    Bitmap bmp = gambar == null ? null : gambarKeBitmap(gambar);
                    if (gambar != null) gambar.close();
                    codec.releaseOutputBuffer(idxKeluar, false);
                    if (bmp != null) {
                        if (terakhir != null && terakhir != bmp)
                            terakhir.recycle();
                        terakhir = bmp;
                        waktuTerakhirUs = waktuBingkai;
                        if (waktuBingkai >= waktuUs) return terakhir;
                    }
                    if ((keterangan.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        break;
                } else if (selesai && idxKeluar
                        == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    break;
                }
            }
            if (terakhir != null) return terakhir;
            throw new Exception("bingkai video tidak terdekode (codec "
                    + info.codecVideo + " di wadah " + info.wadah + ")");
        }

        void tutup() {
            if (codec == null) {
                if (terakhir != null) terakhir.recycle();
                terakhir = null;
                return;
            }
            try { codec.stop(); } catch (Exception ignored) {}
            try { codec.release(); } catch (Exception ignored) {}
            if (terakhir != null) terakhir.recycle();
            terakhir = null;
        }
    }

    /** Image YUV_420_888 (atau NV21) menjadi Bitmap ARGB. */
    static Bitmap gambarKeBitmap(Image gambar) {
        int w = gambar.getWidth(), h = gambar.getHeight();
        android.graphics.Rect potong = gambar.getCropRect();
        if (potong != null && potong.width() > 0 && potong.height() > 0) {
            w = potong.width();
            h = potong.height();
        } else {
            potong = new android.graphics.Rect(0, 0, w, h);
        }
        Image.Plane[] bidang = gambar.getPlanes();
        if (bidang.length < 3) return null;
        ByteBuffer yBuf = bidang[0].getBuffer();
        ByteBuffer uBuf = bidang[1].getBuffer();
        ByteBuffer vBuf = bidang[2].getBuffer();
        int yStride = bidang[0].getRowStride();
        int uStride = bidang[1].getRowStride();
        int vStride = bidang[2].getRowStride();
        int uPixel = bidang[1].getPixelStride();
        int vPixel = bidang[2].getPixelStride();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            int yAsal = potong.top + y;
            for (int x = 0; x < w; x++) {
                int xAsal = potong.left + x;
                int yv = yBuf.get(yAsal * yStride + xAsal) & 0xFF;
                int uvIndex = (yAsal / 2) * uStride + (xAsal / 2) * uPixel;
                int vvIndex = (yAsal / 2) * vStride + (xAsal / 2) * vPixel;
                int u = (uvIndex < uBuf.capacity()
                        ? uBuf.get(uvIndex) & 0xFF : 128) - 128;
                int v = (vvIndex < vBuf.capacity()
                        ? vBuf.get(vvIndex) & 0xFF : 128) - 128;
                // BT.601 rentang terbatas (umum untuk video HP).
                double yy = 1.164 * (yv - 16);
                int r = jepit255(yy + 1.596 * v);
                int g = jepit255(yy - 0.813 * v - 0.391 * u);
                int b = jepit255(yy + 2.018 * u);
                px[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int jepit255(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    /**
     * Dekode trek audio dari sampel demuxer sendiri menjadi PCM
     * stereo float, bentuk sama DekoderAudio.Hasil.
     */
    static DekoderAudio.Hasil dekodeAudio(File berkas,
            MesinVideoWadah.Info info) throws Exception {
        if (info == null || info.audio.isEmpty()
                || info.mimeAudio == null || info.mimeAudio.isEmpty())
            throw new Exception("tidak ada trek audio terbaca");
        int laju = info.sampleRate > 0 ? info.sampleRate : 44100;
        int kanal = info.kanal > 0 ? info.kanal : 2;
        MediaFormat format = MediaFormat.createAudioFormat(
                info.mimeAudio, laju, kanal);
        if (info.configAudio != null && info.configAudio.length > 0)
            format.setByteBuffer("csd-0",
                    ByteBuffer.wrap(info.configAudio));
        MediaCodec codec = MediaCodec.createDecoderByType(info.mimeAudio);
        java.io.ByteArrayOutputStream pcmMentah =
                new java.io.ByteArrayOutputStream();
        try {
            codec.configure(format, null, null, 0);
            codec.start();
            List<MesinVideoWadah.Sampel> daftar = info.audio;
            int indeks = 0;
            boolean selesaiMasuk = false, selesaiKeluar = false;
            MediaCodec.BufferInfo keterangan = new MediaCodec.BufferInfo();
            long batasWaktu = System.currentTimeMillis() + 60000;
            while (!selesaiKeluar
                    && System.currentTimeMillis() < batasWaktu) {
                if (!selesaiMasuk) {
                    int idxMasuk = codec.dequeueInputBuffer(10000);
                    if (idxMasuk >= 0) {
                        if (indeks < daftar.size()) {
                            MesinVideoWadah.Sampel s = daftar.get(indeks++);
                            byte[] data =
                                    MesinVideoWadah.bacaSampel(berkas, s);
                            ByteBuffer masuk =
                                    codec.getInputBuffer(idxMasuk);
                            masuk.clear();
                            int jumlah = Math.min(data.length,
                                    masuk.remaining());
                            masuk.put(data, 0, jumlah);
                            codec.queueInputBuffer(idxMasuk, 0, jumlah,
                                    s.waktuUs, 0);
                        } else {
                            codec.queueInputBuffer(idxMasuk, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        }
                    }
                }
                int idxKeluar = codec.dequeueOutputBuffer(keterangan, 10000);
                if (idxKeluar >= 0) {
                    ByteBuffer keluar = codec.getOutputBuffer(idxKeluar);
                    if (keluar != null && keterangan.size > 0) {
                        byte[] potong = new byte[keterangan.size];
                        keluar.position(keterangan.offset);
                        keluar.get(potong);
                        pcmMentah.write(potong);
                    }
                    codec.releaseOutputBuffer(idxKeluar, false);
                    if ((keterangan.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        selesaiKeluar = true;
                } else if (idxKeluar
                        == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat baru = codec.getOutputFormat();
                    if (baru.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                        laju = baru.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (baru.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                        kanal = baru.getInteger(
                                MediaFormat.KEY_CHANNEL_COUNT);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception ignored) {}
            try { codec.release(); } catch (Exception ignored) {}
        }
        byte[] mentah = pcmMentah.toByteArray();
        if (mentah.length < 4)
            throw new Exception("audio tidak terdekode (codec "
                    + info.codecAudio + ")");
        int sampelPerKanal = mentah.length / 2 / Math.max(1, kanal);
        float[] pcm = new float[sampelPerKanal * 2];
        for (int i = 0; i < sampelPerKanal; i++) {
            for (int c = 0; c < 2; c++) {
                int kanalSumber = Math.min(c, kanal - 1);
                int o = (i * kanal + kanalSumber) * 2;
                short v = (short) ((mentah[o] & 0xFF)
                        | (mentah[o + 1] << 8));
                pcm[i * 2 + c] = v / 32768f;
            }
        }
        DekoderAudio.Hasil hasil = new DekoderAudio.Hasil();
        hasil.pcm = pcm;
        hasil.fs = laju;
        return hasil;
    }
}
