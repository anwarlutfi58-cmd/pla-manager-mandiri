package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Demuxer wadah video tulisan sendiri: AVI, FLV, MPEG-TS/M2TS, dan
 * MPEG-PS (mpg/mpeg/vob) di berkas ini; MKV/WebM, MP4/MOV/3GP, dan
 * ASF/WMV di MesinVideoWadahLanjut. Tugasnya hanya memisahkan
 * sampel video/audio + keterangan codec; mendekode piksel/suara
 * tetap MediaCodec bawaan HP (codec H.264/H.265/VP8/VP9/MPEG-4/
 * AAC/MP3/AC-3 yang memang ada di HP). Dengan ini editor video
 * bisa mengolah avi/flv/ts/mpg/wmv yang tidak bisa dibuka
 * MediaMetadataRetriever Android — dulu pekerjaan FFmpeg lama.
 *
 * Sampel tidak disalin ke memori: hanya offset+ukuran+waktu, dibaca
 * saat dibutuhkan lewat bacaSampel(). Sampel TS/PS terpecah banyak
 * potongan kecil (fragmen), sampel lain satu potongan utuh.
 */
public final class MesinVideoWadah {
    private MesinVideoWadah() {}

    public static final class Sampel {
        public long offset;
        public int ukuran;
        public long waktuUs;
        public boolean kunci;
        /** Fragmen [offset,ukuran,offset,ukuran...] untuk TS/PS. */
        public long[] fragmen;
        Sampel(long offset, int ukuran, long waktuUs, boolean kunci) {
            this.offset = offset; this.ukuran = ukuran;
            this.waktuUs = waktuUs; this.kunci = kunci;
        }
    }

    public static final class Info {
        public String wadah = "";
        /** MIME MediaCodec, mis. video/avc; kosong bila tak dikenal. */
        public String mimeVideo = "", mimeAudio = "";
        public String codecVideo = "", codecAudio = "";
        public int lebar, tinggi;
        public long durasiUs;
        public double fps;
        public int sampleRate, kanal;
        /** avcC/hvcC/vpcC/AudioSpecificConfig/VOL apa adanya. */
        public byte[] configVideo, configAudio;
        /** Panjang awalan NAL H.264/H.265 (0 = annex-B/start code). */
        public int panjangNal;
        public final List<Sampel> video = new ArrayList<>();
        public final List<Sampel> audio = new ArrayList<>();
    }

    /** Baca keterangan + daftar sampel; null bila wadah tak dikenal. */
    public static Info baca(File berkas) {
        if (berkas == null || !berkas.isFile()) return null;
        try (RandomAccessFile raf = new RandomAccessFile(berkas, "r")) {
            byte[] kepala = new byte[512];
            int n = raf.read(kepala);
            if (n < 12) return null;
            String jenis = MesinFormat.kenaliDariKepala(kepala);
            switch (jenis) {
                case "avi": return bacaAvi(raf);
                case "flv": return bacaFlv(raf);
                case "ts": return bacaTs(raf, 188, 0);
                case "m2ts": return bacaTs(raf, 192, 4);
                case "mpg": return bacaPs(raf);
                case "mkv": case "mp4": case "mov": case "3gp":
                case "3g2": case "m4v": case "asf":
                    return MesinVideoWadahLanjut.baca(raf, jenis);
                default:
                    // WebM = EBML juga; mp4 tanpa ftyp di depan dsb.
                    if ((kepala[0] & 0xFF) == 0x1A && (kepala[1] & 0xFF) == 0x45)
                        return MesinVideoWadahLanjut.baca(raf, "mkv");
                    return null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    public static byte[] bacaSampel(File berkas, Sampel s) throws Exception {
        byte[] hasil = new byte[s.ukuran];
        try (RandomAccessFile raf = new RandomAccessFile(berkas, "r")) {
            if (s.fragmen == null) {
                raf.seek(s.offset);
                raf.readFully(hasil);
            } else {
                int p = 0;
                for (int i = 0; i + 1 < s.fragmen.length; i += 2) {
                    raf.seek(s.fragmen[i]);
                    int jumlah = (int) s.fragmen[i + 1];
                    raf.readFully(hasil, p, jumlah);
                    p += jumlah;
                }
            }
        }
        return hasil;
    }

    /**
     * Sampel H.264/H.265 menjadi annex-B (start code) untuk
     * MediaCodec, dari bentuk panjang-awalan (mp4/flv/mkv) atau
     * yang sudah annex-B (avi/ts) apa adanya.
     */
    public static byte[] keAnnexB(byte[] sampel, int panjangNal) {
        if (sampel.length >= 4 && sampel[0] == 0 && sampel[1] == 0
                && (sampel[2] == 1 || (sampel[2] == 0 && sampel[3] == 1)))
            return sampel;
        if (panjangNal <= 0) panjangNal = 4;
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        int i = 0;
        while (i + panjangNal <= sampel.length) {
            long panjang = 0;
            for (int k = 0; k < panjangNal; k++)
                panjang = (panjang << 8) | (sampel[i + k] & 0xFF);
            i += panjangNal;
            if (panjang <= 0 || i + panjang > sampel.length) break;
            o.write(0); o.write(0); o.write(0); o.write(1);
            o.write(sampel, i, (int) panjang);
            i += panjang;
        }
        return o.size() > 0 ? o.toByteArray() : sampel;
    }

    /** csd-0 annex-B dari avcC (SPS+PPS) atau hvcC (VPS/SPS/PPS). */
    public static byte[] configKeAnnexB(byte[] config, boolean hevc) {
        if (config == null || config.length < 7) return config;
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        try {
            if (!hevc) {
                int i = 5;
                int jumlahSps = config[i++] & 0x1F;
                for (int k = 0; k < jumlahSps; k++) {
                    int panjang = u16be(config, i); i += 2;
                    o.write(new byte[]{0, 0, 0, 1});
                    o.write(config, i, panjang);
                    i += panjang;
                }
                int jumlahPps = config[i++] & 0xFF;
                for (int k = 0; k < jumlahPps; k++) {
                    int panjang = u16be(config, i); i += 2;
                    o.write(new byte[]{0, 0, 0, 1});
                    o.write(config, i, panjang);
                    i += panjang;
                }
            } else {
                int i = 22;
                int jumlahArray = config[i++] & 0xFF;
                for (int a = 0; a < jumlahArray; a++) {
                    i++; // tipe NAL
                    int jumlah = u16be(config, i); i += 2;
                    for (int k = 0; k < jumlah; k++) {
                        int panjang = u16be(config, i); i += 2;
                        o.write(new byte[]{0, 0, 0, 1});
                        o.write(config, i, panjang);
                        i += panjang;
                    }
                }
            }
        } catch (Exception ignored) {}
        return o.size() > 0 ? o.toByteArray() : config;
    }

    static String mimeVideoDariFourcc(String f) {
        switch (f.toUpperCase(java.util.Locale.US)) {
            case "H264": case "AVC1": case "X264": case "DAVC":
                return "video/avc";
            case "H265": case "HEVC": case "HVC1": case "HEV1":
                return "video/hevc";
            case "VP80": return "video/x-vnd.on2.vp8";
            case "VP90": return "video/x-vnd.on2.vp9";
            case "MP4V": case "XVID": case "DIVX": case "DX50":
            case "FMP4": case "MP4S": case "M4S2":
                return "video/mp4v-es";
            case "MJPG": case "JPEG": return "video/mjpeg";
            case "MPG1": case "MPG2": case "MPEG": return "video/mpeg2";
            case "WMV3": case "WVC1": return "video/x-ms-wvc1";
            case "AV01": return "video/av01";
            default: return "";
        }
    }

    static String mimeAudioDariTag(int tag) {
        switch (tag) {
            case 0x55: case 0x50: return "audio/mpeg";      // MP3/MP2
            case 0xFF: case 0x706D: return "audio/mp4a-latm"; // AAC
            case 0x2000: return "audio/ac3";
            case 0x2001: return "audio/vnd.dts";
            case 0x161: case 0x162: case 0x163: return "audio/x-ms-wma";
            case 0x11: return "audio/g711-alaw";
            case 0x07: return "audio/g711-mulaw";
            case 0x01: return "audio/raw";
            default: return "";
        }
    }

    // ===== AVI (RIFF) =====

    private static Info bacaAvi(RandomAccessFile raf) throws Exception {
        Info info = new Info();
        info.wadah = "avi";
        long panjang = raf.length();
        // Kumpulkan strh/strf per aliran + posisi movi.
        List<Object[]> aliran = new ArrayList<>(); // [jenis, scale, rate, fourcc/tag, w,h,rate,kanal]
        long[] movi = {-1, 0};
        jelajahRiff(raf, 12, panjang, (id, mulai, ukuran) -> {
            if (id.equals("hdrl")) {
                // strl bersarang di dalam hdrl; jelajahi isinya dengan
                // penangan yang sama lewat panggilan rekursif manual.
                jelajahRiff(raf, mulai, mulai + ukuran, (idHdrl, mHdrl, uHdrl) -> {
                    if (idHdrl.equals("strl"))
                        bacaStrlAvi(raf, mHdrl, uHdrl, aliran);
                });
            } else if (id.equals("strl")) {
                bacaStrlAvi(raf, mulai, ukuran, aliran);
            } else if (id.equals("movi")) {
                movi[0] = mulai; movi[1] = ukuran;
            }
        });
        int idxVideo = -1, idxAudio = -1;
        for (int i = 0; i < aliran.size(); i++) {
            Object[] a = aliran.get(i);
            if ("vids".equals(a[0]) && idxVideo < 0) {
                idxVideo = i;
                info.codecVideo = String.valueOf(a[3]);
                info.mimeVideo = mimeVideoDariFourcc(info.codecVideo);
                if (a[4] != null) info.lebar = (Integer) a[4];
                if (a[5] != null) info.tinggi = Math.abs((Integer) a[5]);
                long scale = a[1] == null ? 1 : (Long) a[1];
                long rate = a[2] == null ? 0 : (Long) a[2];
                if (scale > 0 && rate > 0) info.fps = (double) rate / scale;
                if (a[7] instanceof byte[]) info.configVideo = (byte[]) a[7];
            } else if ("auds".equals(a[0]) && idxAudio < 0) {
                idxAudio = i;
                int tag = a[3] instanceof Integer ? (Integer) a[3] : 0;
                info.codecAudio = "tag-" + Integer.toHexString(tag);
                info.mimeAudio = mimeAudioDariTag(tag);
                if (a[6] != null) info.sampleRate = (Integer) a[6];
                if (a[4] != null) info.kanal = (Integer) a[4];
                if (a[7] instanceof byte[]) info.configAudio = (byte[]) a[7];
            }
        }
        if (movi[0] < 0) return info;
        // Sampel dari chunk di dalam movi: ##dc/##db video, ##wb audio.
        long akhir = Math.min(panjang, movi[0] + movi[1]);
        long p = movi[0];
        long nomorVideo = 0;
        long byteAudio = 0;
        while (p + 8 <= akhir) {
            byte[] kepala = baca(raf, p, 8);
            String id = teks(kepala, 0, 4);
            long ukuran = u32le(kepala, 4);
            if (id.equals("LIST")) { p += 12; continue; }
            if (ukuran < 0 || p + 8 + ukuran > panjang + 8) break;
            if (id.length() == 4 && Character.isDigit(id.charAt(0))
                    && Character.isDigit(id.charAt(1))) {
                int aliranKe = (id.charAt(0) - '0') * 10 + (id.charAt(1) - '0');
                String jenis = id.substring(2);
                if (aliranKe == idxVideo
                        && (jenis.equals("dc") || jenis.equals("db"))) {
                    long waktu = info.fps > 0
                            ? (long) (nomorVideo * 1000000 / info.fps) : 0;
                    info.video.add(new Sampel(p + 8, (int) ukuran, waktu, false));
                    nomorVideo++;
                } else if (aliranKe == idxAudio && jenis.equals("wb")) {
                    long waktu = 0;
                    Object[] a = aliran.get(idxAudio);
                    long scale = a[1] == null ? 1 : (Long) a[1];
                    long rate = a[2] == null ? 0 : (Long) a[2];
                    if (rate > 0) waktu = byteAudio * scale * 1000000 / rate;
                    info.audio.add(new Sampel(p + 8, (int) ukuran, waktu, true));
                    byteAudio += ukuran;
                }
            }
            p += 8 + ukuran + (ukuran % 2);
        }
        // Kunci dari idx1 bila ada.
        tandaiKunciAvi(raf, info, idxVideo, movi[0]);
        if (!info.video.isEmpty()) {
            Sampel terakhir = info.video.get(info.video.size() - 1);
            info.durasiUs = terakhir.waktuUs
                    + (info.fps > 0 ? (long) (1000000 / info.fps) : 0);
        }
        return info;
    }


    private static void bacaStrlAvi(RandomAccessFile raf, long mulai,
            long ukuran, List<Object[]> aliran) throws Exception {
            Object[] a = new Object[8];
            jelajahRiff(raf, mulai, mulai + ukuran, (id2, m2, u2) -> {
                if (id2.equals("strh") && u2 >= 32) {
                    byte[] b = baca(raf, m2, (int) Math.min(u2, 64));
                    a[0] = teks(b, 0, 4);
                    a[1] = u32le(b, 20); // dwScale
                    a[2] = u32le(b, 24); // dwRate
                    a[3] = teks(b, 4, 4); // fccHandler
                } else if (id2.equals("strf")) {
                    byte[] b = baca(raf, m2, (int) Math.min(u2, 256));
                    if (b.length >= 40 && "vids".equals(a[0])) {
                        a[4] = (int) u32le(b, 4);
                        a[5] = (int) u32le(b, 8);
                        a[3] = teks(b, 16, 4);
                        if (b.length > 40) {
                            byte[] ekstra = new byte[b.length - 40];
                            System.arraycopy(b, 40, ekstra, 0, ekstra.length);
                            a[7] = ekstra;
                        }
                    } else if (b.length >= 18 && "auds".equals(a[0])) {
                        a[3] = u16le(b, 0);
                        a[6] = (int) u32le(b, 4);
                        a[4] = u16le(b, 2);
                        if (b.length > 18) {
                            int cb = u16le(b, 16);
                            if (cb > 0 && b.length >= 18 + cb) {
                                byte[] ekstra = new byte[cb];
                                System.arraycopy(b, 18, ekstra, 0, cb);
                                a[7] = ekstra;
                            }
                        }
                    }
                }
            });
            aliran.add(a);
    }

    private interface PenanganChunk {
        void terima(String id, long mulai, long ukuran) throws Exception;
    }

    private static void jelajahRiff(RandomAccessFile raf, long mulai,
            long akhir, PenanganChunk penangan) throws Exception {
        long p = mulai;
        while (p + 8 <= akhir && p + 8 <= raf.length()) {
            byte[] kepala = baca(raf, p, 8);
            String id = teks(kepala, 0, 4);
            long ukuran = u32le(kepala, 4);
            if (ukuran < 0 || p + 8 + ukuran > raf.length() + 8) break;
            if (id.equals("LIST") || id.equals("RIFF")) {
                byte[] jenis = baca(raf, p + 8, 4);
                penangan.terima(teks(jenis, 0, 4), p + 12, ukuran - 4);
            } else {
                penangan.terima(id, p + 8, ukuran);
            }
            p += 8 + ukuran + (ukuran % 2);
        }
    }

    private static void tandaiKunciAvi(RandomAccessFile raf, Info info,
                                       int idxVideo, long moviMulai)
            throws Exception {
        // Cari idx1 di tingkat atas sesudah movi.
        long p = 12;
        while (p + 8 <= raf.length()) {
            byte[] kepala = baca(raf, p, 8);
            String id = teks(kepala, 0, 4);
            long ukuran = u32le(kepala, 4);
            if (ukuran < 0 || p + 8 + ukuran > raf.length() + 8) break;
            if (id.equals("idx1")) {
                int nomor = 0;
                for (long q = p + 8; q + 16 <= p + 8 + ukuran; q += 16) {
                    byte[] entri = baca(raf, q, 16);
                    String cid = teks(entri, 0, 4);
                    long bendera = u32le(entri, 4);
                    if (cid.length() == 4
                            && Character.isDigit(cid.charAt(0))
                            && ((cid.charAt(0) - '0') * 10
                                    + (cid.charAt(1) - '0')) == idxVideo
                            && (cid.endsWith("dc") || cid.endsWith("db"))) {
                        if (nomor < info.video.size())
                            info.video.get(nomor).kunci = (bendera & 0x10) != 0;
                        nomor++;
                    }
                }
                return;
            }
            p += 8 + ukuran + (ukuran % 2);
        }
        // Tanpa idx1: anggap bingkai pertama kunci.
        if (!info.video.isEmpty()) info.video.get(0).kunci = true;
    }

    // ===== FLV =====

    private static Info bacaFlv(RandomAccessFile raf) throws Exception {
        Info info = new Info();
        info.wadah = "flv";
        long p = 9;
        byte[] kepala = baca(raf, 0, 9);
        p = u32be(kepala, 5);
        if (p < 9) p = 9;
        p += 4; // PreviousTagSize0
        while (p + 11 <= raf.length()) {
            byte[] tag = baca(raf, p, 11);
            int jenis = tag[0] & 0x1F;
            int ukuran = (int) u24be(tag, 1);
            long capWaktu = u24be(tag, 4) | ((long) (tag[7] & 0xFF) << 24);
            long dataMulai = p + 11;
            if (ukuran < 0 || dataMulai + ukuran > raf.length()) break;
            if (jenis == 9 && ukuran >= 1) { // video
                byte[] awal = baca(raf, dataMulai, Math.min(ukuran, 8));
                int codec = awal[0] & 0x0F;
                boolean kunci = (awal[0] >> 4) == 1;
                if (codec == 7 || codec == 12) { // AVC / HEVC
                    info.codecVideo = codec == 7 ? "avc" : "hevc";
                    info.mimeVideo = codec == 7 ? "video/avc" : "video/hevc";
                    if (ukuran >= 5) {
                        int paket = awal[1] & 0xFF;
                        long geser = (awal[2] & 0xFF) << 16
                                | (awal[3] & 0xFF) << 8 | (awal[4] & 0xFF);
                        if (paket == 0) {
                            info.configVideo = baca(raf, dataMulai + 5,
                                    ukuran - 5);
                            if (info.configVideo.length > 4)
                                info.panjangNal = codec == 7
                                        ? (info.configVideo[4] & 3) + 1
                                        : (info.configVideo[21] & 3) + 1;
                            ukurDariAvcC(info);
                        } else if (paket == 1) {
                            long waktu = (capWaktu + geser) * 1000;
                            info.video.add(new Sampel(dataMulai + 5,
                                    ukuran - 5, waktu, kunci));
                        }
                    }
                } else if (codec == 2 || codec == 4 || codec == 5) {
                    info.codecVideo = "sorenson/vp6";
                    info.mimeVideo = ""; // tidak ada di MediaCodec umum
                }
            } else if (jenis == 8 && ukuran >= 1) { // audio
                byte[] awal = baca(raf, dataMulai, Math.min(ukuran, 4));
                int format = (awal[0] >> 4) & 0x0F;
                int[] laju = {5512, 11025, 22050, 44100};
                info.sampleRate = laju[(awal[0] >> 2) & 3];
                info.kanal = (awal[0] & 1) != 0 ? 2 : 1;
                if (format == 10) { // AAC
                    info.codecAudio = "aac";
                    info.mimeAudio = "audio/mp4a-latm";
                    if (ukuran >= 2 && (awal[1] & 0xFF) == 0) {
                        info.configAudio = baca(raf, dataMulai + 2,
                                ukuran - 2);
                        lajuDariAsc(info);
                    } else if (ukuran >= 2) {
                        info.audio.add(new Sampel(dataMulai + 2,
                                ukuran - 2, capWaktu * 1000, true));
                    }
                } else if (format == 2 || format == 14) { // MP3
                    info.codecAudio = "mp3";
                    info.mimeAudio = "audio/mpeg";
                    info.audio.add(new Sampel(dataMulai + 1,
                            ukuran - 1, capWaktu * 1000, true));
                }
            } else if (jenis == 18 && ukuran > 0) { // metadata AMF
                byte[] meta = baca(raf, dataMulai,
                        (int) Math.min(ukuran, 65536));
                info.lebar = (int) angkaAmf(meta, "width");
                info.tinggi = (int) angkaAmf(meta, "height");
                double dur = angkaAmf(meta, "duration");
                if (dur > 0) info.durasiUs = (long) (dur * 1000000);
                info.fps = angkaAmf(meta, "framerate");
            }
            p = dataMulai + ukuran + 4;
        }
        if (info.durasiUs == 0 && !info.video.isEmpty())
            info.durasiUs = info.video.get(info.video.size() - 1).waktuUs;
        return info;
    }

    private static void ukurDariAvcC(Info info) {
        // Lebar/tinggi dari SPS bila config AVC; diabaikan bila gagal.
        try {
            if (info.configVideo == null || !"video/avc".equals(info.mimeVideo))
                return;
            int panjangSps = u16be(info.configVideo, 6);
            byte[] sps = new byte[panjangSps];
            System.arraycopy(info.configVideo, 8, sps, 0, panjangSps);
            int[] ukuran = ukuranSpsH264(sps);
            if (ukuran != null) {
                info.lebar = ukuran[0];
                info.tinggi = ukuran[1];
            }
        } catch (Exception ignored) {}
    }

    /** Lebar/tinggi dari SPS H.264 (RBSP, Exp-Golomb). */
    static int[] ukuranSpsH264(byte[] nal) {
        try {
            // Buang byte emulation prevention 00 00 03.
            java.io.ByteArrayOutputStream bersih =
                    new java.io.ByteArrayOutputStream();
            for (int i = 0; i < nal.length; i++) {
                if (i + 2 < nal.length && nal[i] == 0 && nal[i + 1] == 0
                        && nal[i + 2] == 3) {
                    bersih.write(0); bersih.write(0);
                    i += 2;
                } else bersih.write(nal[i]);
            }
            byte[] d = bersih.toByteArray();
            int[] bit = {8}; // lewati kepala NAL
            int profil = (int) bacaBit(d, bit, 8);
            bacaBit(d, bit, 8); bacaBit(d, bit, 8);
            bacaUe(d, bit); // sps id
            if (profil == 100 || profil == 110 || profil == 122
                    || profil == 244 || profil == 44 || profil == 83
                    || profil == 86 || profil == 118 || profil == 128
                    || profil == 138 || profil == 139 || profil == 134) {
                int chroma = bacaUe(d, bit);
                if (chroma == 3) bacaBit(d, bit, 1);
                bacaUe(d, bit); bacaUe(d, bit);
                bacaBit(d, bit, 1);
                if (bacaBit(d, bit, 1) != 0) { // seq scaling matrix
                    int jumlah = chroma != 3 ? 8 : 12;
                    for (int i = 0; i < jumlah; i++) {
                        if (bacaBit(d, bit, 1) != 0) {
                            int ukuran = i < 6 ? 16 : 64;
                            int skala = 8, berikut = 8;
                            for (int j = 0; j < ukuran; j++) {
                                if (berikut != 0) {
                                    int delta = bacaSe(d, bit);
                                    berikut = (skala + delta + 256) % 256;
                                }
                                skala = berikut == 0 ? skala : berikut;
                            }
                        }
                    }
                }
            }
            bacaUe(d, bit); // log2_max_frame_num
            int poc = bacaUe(d, bit);
            if (poc == 0) bacaUe(d, bit);
            else if (poc == 1) {
                bacaBit(d, bit, 1); bacaSe(d, bit); bacaSe(d, bit);
                int siklus = bacaUe(d, bit);
                for (int i = 0; i < siklus; i++) bacaSe(d, bit);
            }
            bacaUe(d, bit); // max_num_ref_frames
            bacaBit(d, bit, 1); // gaps
            int lebarMb = bacaUe(d, bit) + 1;
            int tinggiMap = bacaUe(d, bit) + 1;
            int frameMbsOnly = (int) bacaBit(d, bit, 1);
            if (frameMbsOnly == 0) bacaBit(d, bit, 1);
            bacaBit(d, bit, 1); // direct_8x8
            int potongKiri = 0, potongKanan = 0, potongAtas = 0, potongBawah = 0;
            if (bacaBit(d, bit, 1) != 0) {
                potongKiri = bacaUe(d, bit);
                potongKanan = bacaUe(d, bit);
                potongAtas = bacaUe(d, bit);
                potongBawah = bacaUe(d, bit);
            }
            int w = lebarMb * 16 - (potongKiri + potongKanan) * 2;
            int h = (2 - frameMbsOnly) * tinggiMap * 16
                    - (potongAtas + potongBawah) * 2 * (2 - frameMbsOnly);
            return new int[]{w, h};
        } catch (Exception e) {
            return null;
        }
    }

    private static long bacaBit(byte[] d, int[] bit, int jumlah) {
        long nilai = 0;
        for (int i = 0; i < jumlah; i++) {
            int p = bit[0]++;
            nilai = (nilai << 1)
                    | (p / 8 < d.length ? (d[p / 8] >> (7 - p % 8)) & 1 : 0);
        }
        return nilai;
    }

    private static int bacaUe(byte[] d, int[] bit) {
        int nol = 0;
        while (bacaBit(d, bit, 1) == 0 && nol < 31) nol++;
        return (1 << nol) - 1 + (int) bacaBit(d, bit, nol);
    }

    private static int bacaSe(byte[] d, int[] bit) {
        int v = bacaUe(d, bit);
        return (v % 2 == 0) ? -(v / 2) : (v + 1) / 2;
    }

    private static void lajuDariAsc(Info info) {
        if (info.configAudio == null || info.configAudio.length < 2) return;
        int[] laju = {96000, 88200, 64000, 48000, 44100, 32000, 24000,
                22050, 16000, 12000, 11025, 8000, 7350};
        int idx = ((info.configAudio[0] & 0x07) << 1)
                | ((info.configAudio[1] >> 7) & 1);
        if (idx < laju.length) info.sampleRate = laju[idx];
        int kanal = (info.configAudio[1] >> 3) & 0x0F;
        if (kanal > 0) info.kanal = kanal == 7 ? 8 : kanal;
    }

    private static double angkaAmf(byte[] data, String kunci) {
        String s = new String(data, StandardCharsets.ISO_8859_1);
        int i = s.indexOf(kunci);
        if (i < 0) return 0;
        int p = i + kunci.length();
        if (p < data.length && data[p] == 0) { // AMF0 number
            long bit = 0;
            for (int k = 0; k < 8 && p + 1 + k < data.length; k++)
                bit = (bit << 8) | (data[p + 1 + k] & 0xFF);
            return Double.longBitsToDouble(bit);
        }
        return 0;
    }

    // ===== MPEG-TS / M2TS =====

    private static Info bacaTs(RandomAccessFile raf, int ukuranPaket,
                               int geser) throws Exception {
        Info info = new Info();
        info.wadah = ukuranPaket == 192 ? "m2ts" : "ts";
        long panjang = raf.length();
        int pidPmt = -1, pidVideo = -1, pidAudio = -1;
        int tipeVideo = 0, tipeAudio = 0;
        // Sampel PES yang sedang dikumpulkan per PID.
        java.util.Map<Integer, PesKumpul> kumpul = new java.util.HashMap<>();
        byte[] paket = new byte[ukuranPaket];
        for (long p = 0; p + ukuranPaket <= panjang; p += ukuranPaket) {
            raf.seek(p);
            raf.readFully(paket);
            int o = geser;
            if ((paket[o] & 0xFF) != 0x47) continue;
            boolean mulaiUnit = (paket[o + 1] & 0x40) != 0;
            int pid = ((paket[o + 1] & 0x1F) << 8) | (paket[o + 2] & 0xFF);
            int adaptasi = (paket[o + 3] >> 4) & 3;
            int muatan = o + 4;
            if (adaptasi == 2) continue;
            if (adaptasi == 3) {
                int panjangAdaptasi = paket[muatan] & 0xFF;
                muatan += 1 + panjangAdaptasi;
            }
            if (muatan >= o + 188) continue;
            if (pid == 0) { // PAT
                int q = muatan + 1 + (paket[muatan] & 0xFF);
                if (q + 12 <= o + 188) {
                    int akhirSeksi = q + 3
                            + (((paket[q + 1] & 0x0F) << 8)
                                    | (paket[q + 2] & 0xFF));
                    for (int r = q + 8; r + 4 <= Math.min(akhirSeksi - 4,
                            o + 188); r += 4) {
                        int program = ((paket[r] & 0xFF) << 8)
                                | (paket[r + 1] & 0xFF);
                        if (program != 0)
                            pidPmt = ((paket[r + 2] & 0x1F) << 8)
                                    | (paket[r + 3] & 0xFF);
                    }
                }
                continue;
            }
            if (pid == pidPmt) {
                int q = muatan + 1 + (paket[muatan] & 0xFF);
                if (q + 12 <= o + 188) {
                    int akhirSeksi = q + 3
                            + (((paket[q + 1] & 0x0F) << 8)
                                    | (paket[q + 2] & 0xFF));
                    int infoProgram = ((paket[q + 10] & 0x0F) << 8)
                            | (paket[q + 11] & 0xFF);
                    int r = q + 12 + infoProgram;
                    while (r + 5 <= Math.min(akhirSeksi - 4, o + 188)) {
                        int tipe = paket[r] & 0xFF;
                        int pidAliran = ((paket[r + 1] & 0x1F) << 8)
                                | (paket[r + 2] & 0xFF);
                        int infoEs = ((paket[r + 3] & 0x0F) << 8)
                                | (paket[r + 4] & 0xFF);
                        if (tipe == 0x1B || tipe == 0x24 || tipe == 0x10
                                || tipe == 0x02 || tipe == 0x01
                                || tipe == 0x42 || tipe == 0xD1) {
                            if (pidVideo < 0) {
                                pidVideo = pidAliran; tipeVideo = tipe;
                            }
                        } else if (tipe == 0x0F || tipe == 0x11
                                || tipe == 0x03 || tipe == 0x04
                                || tipe == 0x06 || tipe == 0x81
                                || tipe == 0x87) {
                            if (pidAudio < 0) {
                                pidAudio = pidAliran; tipeAudio = tipe;
                            }
                        }
                        r += 5 + infoEs;
                    }
                }
                continue;
            }
            if (pid != pidVideo && pid != pidAudio) continue;
            PesKumpul k = kumpul.get(pid);
            if (mulaiUnit) {
                if (k != null) selesaiPes(info, k, pid == pidVideo);
                k = new PesKumpul();
                kumpul.put(pid, k);
                // Kepala PES: 00 00 01 id panjang bendera...
                if (muatan + 9 <= o + 188 && paket[muatan] == 0
                        && paket[muatan + 1] == 0 && paket[muatan + 2] == 1) {
                    int benderaPts = (paket[muatan + 7] >> 6) & 3;
                    int panjangKepala = paket[muatan + 8] & 0xFF;
                    if (benderaPts >= 2 && muatan + 14 <= o + 188)
                        k.ptsUs = ptsKeUs(paket, muatan + 9);
                    muatan += 9 + panjangKepala;
                }
            }
            if (k == null || muatan >= o + 188) continue;
            k.fragmen.add(p + muatan);
            k.fragmen.add((long) (o + 188 - muatan));
            k.ukuran += o + 188 - muatan;
        }
        for (java.util.Map.Entry<Integer, PesKumpul> e : kumpul.entrySet())
            selesaiPes(info, e.getValue(), e.getKey() == pidVideo);
        switch (tipeVideo) {
            case 0x1B: info.codecVideo = "h264"; info.mimeVideo = "video/avc"; break;
            case 0x24: info.codecVideo = "h265"; info.mimeVideo = "video/hevc"; break;
            case 0x10: info.codecVideo = "mpeg4"; info.mimeVideo = "video/mp4v-es"; break;
            case 0x02: case 0x01:
                info.codecVideo = "mpeg2"; info.mimeVideo = "video/mpeg2"; break;
            case 0x42: info.codecVideo = "avs"; break;
            default: break;
        }
        switch (tipeAudio) {
            case 0x0F: case 0x11:
                info.codecAudio = "aac"; info.mimeAudio = "audio/mp4a-latm"; break;
            case 0x03: case 0x04:
                info.codecAudio = "mp3"; info.mimeAudio = "audio/mpeg"; break;
            case 0x81: info.codecAudio = "ac3"; info.mimeAudio = "audio/ac3"; break;
            case 0x87: info.codecAudio = "eac3"; info.mimeAudio = "audio/eac3"; break;
            case 0x06: info.codecAudio = "private"; break;
            default: break;
        }
        pisahSampelAudio(raf, info);
        pisahSampelVideoMpeg(raf, info);
        rapikanWaktu(info);
        ukurDariSampelPertama(raf, info);
        return info;
    }

    private static final class PesKumpul {
        final List<Long> fragmen = new ArrayList<>();
        int ukuran;
        long ptsUs = -1;
    }

    private static void selesaiPes(Info info, PesKumpul k, boolean video) {
        if (k.ukuran <= 0) return;
        Sampel s = new Sampel(k.fragmen.get(0), k.ukuran,
                Math.max(0, k.ptsUs), video);
        s.fragmen = new long[k.fragmen.size()];
        for (int i = 0; i < s.fragmen.length; i++) s.fragmen[i] = k.fragmen.get(i);
        if (video) info.video.add(s); else info.audio.add(s);
    }

    private static long ptsKeUs(byte[] d, int o) {
        long pts = ((long) ((d[o] >> 1) & 7) << 30)
                | ((long) (d[o + 1] & 0xFF) << 22)
                | ((long) ((d[o + 2] >> 1) & 0x7F) << 15)
                | ((long) (d[o + 3] & 0xFF) << 7)
                | ((d[o + 4] >> 1) & 0x7F);
        return pts * 100 / 9; // 90 kHz -> us
    }

    /** Waktu relatif mulai 0 + durasi dari sampel terakhir. */
    static void rapikanWaktu(Info info) {
        long awal = Long.MAX_VALUE;
        for (Sampel s : info.video) awal = Math.min(awal, s.waktuUs);
        for (Sampel s : info.audio) awal = Math.min(awal, s.waktuUs);
        if (awal == Long.MAX_VALUE) awal = 0;
        long akhir = 0;
        for (Sampel s : info.video) {
            s.waktuUs -= awal;
            akhir = Math.max(akhir, s.waktuUs);
        }
        for (Sampel s : info.audio) {
            s.waktuUs -= awal;
            akhir = Math.max(akhir, s.waktuUs);
        }
        if (info.durasiUs == 0 && akhir > 0) info.durasiUs = akhir;
        if (info.fps == 0 && info.video.size() > 1 && info.durasiUs > 0)
            info.fps = info.video.size() * 1000000.0 / info.durasiUs;
    }

    private static void ukurDariSampelPertama(RandomAccessFile raf, Info info)
            throws Exception {
        if (info.lebar > 0 || info.video.isEmpty()
                || !"video/avc".equals(info.mimeVideo)) return;
        Sampel s = info.video.get(0);
        byte[] data = new byte[Math.min(s.ukuran, 65536)];
        if (s.fragmen == null) {
            raf.seek(s.offset);
            raf.readFully(data);
        } else {
            int p = 0;
            for (int i = 0; i + 1 < s.fragmen.length && p < data.length; i += 2) {
                raf.seek(s.fragmen[i]);
                int n = (int) Math.min(s.fragmen[i + 1], data.length - p);
                raf.readFully(data, p, n);
                p += n;
            }
        }
        // Cari NAL SPS (tipe 7) di annex-B.
        for (int i = 0; i + 4 < data.length; i++) {
            if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1
                    && (data[i + 3] & 0x1F) == 7) {
                int akhir = data.length;
                for (int j = i + 4; j + 2 < data.length; j++) {
                    if (data[j] == 0 && data[j + 1] == 0 && data[j + 2] == 1) {
                        akhir = j;
                        break;
                    }
                }
                byte[] sps = new byte[akhir - i - 3];
                System.arraycopy(data, i + 3, sps, 0, sps.length);
                int[] ukuran = ukuranSpsH264(sps);
                if (ukuran != null) {
                    info.lebar = ukuran[0];
                    info.tinggi = ukuran[1];
                }
                return;
            }
        }
    }

    // ===== MPEG-PS (mpg/mpeg/vob) =====

    private static Info bacaPs(RandomAccessFile raf) throws Exception {
        Info info = new Info();
        info.wadah = "mpg";
        long panjang = raf.length();
        java.util.Map<Integer, PesKumpul> kumpul = new java.util.HashMap<>();
        java.util.Map<Integer, Boolean> aliranVideo = new java.util.HashMap<>();
        long p = 0;
        while (p + 4 <= panjang) {
            byte[] awal = baca(raf, p, 4);
            if (!(awal[0] == 0 && awal[1] == 0 && awal[2] == 1)) {
                p++;
                continue;
            }
            int id = awal[3] & 0xFF;
            if (id == 0xBA) { // pack header
                byte[] b = baca(raf, p + 4, 10);
                int lewati;
                if ((b[0] & 0xC0) == 0x40) { // MPEG-2 PS
                    int stuffing = b[9] & 7;
                    lewati = 14 + stuffing;
                } else {
                    lewati = 12; // MPEG-1 PS pack header
                }
                p += lewati;
                continue;
            }
            if (id == 0xB9) break; // akhir program
            if (id == 0xBB || id == 0xBC || id == 0xBE || id == 0xBF
                    || id == 0xB3 || id == 0xB5) {
                if (p + 6 > panjang) break;
                int ukuran = u16be(baca(raf, p + 4, 2), 0);
                if (id == 0xB3) { // sequence header MPEG video
                    byte[] b = baca(raf, p + 4, 8);
                    info.lebar = ((b[0] & 0xFF) << 4) | ((b[1] >> 4) & 0xF);
                    info.tinggi = ((b[1] & 0xF) << 8) | (b[2] & 0xFF);
                    info.codecVideo = "mpeg2";
                    info.mimeVideo = "video/mpeg2";
                }
                p += 6 + ukuran;
                continue;
            }
            boolean video = id >= 0xE0 && id <= 0xEF;
            boolean audio = id >= 0xC0 && id <= 0xDF;
            if (!video && !audio && id != 0xBD) { p += 4; continue; }
            if (p + 6 > panjang) break;
            int ukuranPes = u16be(baca(raf, p + 4, 2), 0);
            long dataMulai = p + 6;
            long dataAkhir = ukuranPes == 0
                    ? cariAwalPaketPs(raf, dataMulai + 6, panjang)
                    : dataMulai + ukuranPes;
            if (dataAkhir > panjang) dataAkhir = panjang;
            // Kepala PES MPEG-2: bendera di byte 6..8 dari dataMulai.
            long muatan = dataMulai;
            long ptsUs = -1;
            byte[] kepala = baca(raf, dataMulai,
                    (int) Math.min(14, dataAkhir - dataMulai));
            if (kepala.length >= 9 && (kepala[0] & 0xC0) == 0x80) {
                int benderaPts = (kepala[1] >> 6) & 3;
                int panjangKepala = kepala[2] & 0xFF;
                if (benderaPts >= 2 && kepala.length >= 8)
                    ptsUs = ptsKeUs(kepala, 3);
                muatan = dataMulai + 3 + panjangKepala;
            } else {
                // MPEG-1 PES: lewati stuffing/STD/PTS cara lama.
                long q = dataMulai;
                while (q < dataAkhir) {
                    int b = baca(raf, q, 1)[0] & 0xFF;
                    if (b == 0xFF) { q++; continue; }
                    if ((b & 0xC0) == 0x40) { q += 2; continue; }
                    if ((b & 0xF0) == 0x30) {
                        ptsUs = ptsKeUs(baca(raf, q, 5), 0);
                        q += 10;
                    } else if ((b & 0xE0) == 0x20) {
                        ptsUs = ptsKeUs(baca(raf, q, 5), 0);
                        q += 5;
                    } else if (b == 0x0F) q++;
                    break;
                }
                muatan = q;
            }
            int kunciAliran = id;
            PesKumpul k = new PesKumpul();
            k.ptsUs = ptsUs;
            if (muatan < dataAkhir) {
                k.fragmen.add(muatan);
                k.fragmen.add(dataAkhir - muatan);
                k.ukuran = (int) (dataAkhir - muatan);
            }
            if (id == 0xBD) {
                // Private stream 1: AC-3/DTS/LPCM (sub-id byte pertama).
                if (k.ukuran > 1) {
                    int sub = baca(raf, muatan, 1)[0] & 0xFF;
                    if (sub >= 0x80 && sub <= 0x87) {
                        info.codecAudio = "ac3";
                        info.mimeAudio = "audio/ac3";
                        k.fragmen.set(0, muatan + 4);
                        k.fragmen.set(1, (long) k.ukuran - 4);
                        k.ukuran -= 4;
                        selesaiPes(info, k, false);
                    }
                }
            } else {
                if (video && info.mimeVideo.isEmpty()) {
                    info.codecVideo = "mpeg2";
                    info.mimeVideo = "video/mpeg2";
                }
                if (audio && info.mimeAudio.isEmpty()) {
                    info.codecAudio = "mp3";
                    info.mimeAudio = "audio/mpeg";
                }
                selesaiPes(info, k, video);
            }
            p = dataAkhir;
        }
        pisahSampelAudio(raf, info);
        pisahSampelVideoMpeg(raf, info);
        rapikanWaktu(info);
        if (info.lebar == 0 && !info.video.isEmpty()) {
            // Sequence header MPEG (00 00 01 B3) di awal muatan video.
            Sampel s = info.video.get(0);
            byte[] awal = new byte[Math.min(s.ukuran, 4096)];
            int terisi = 0;
            if (s.fragmen != null) {
                for (int i = 0; i + 1 < s.fragmen.length
                        && terisi < awal.length; i += 2) {
                    raf.seek(s.fragmen[i]);
                    int n = (int) Math.min(s.fragmen[i + 1],
                            awal.length - terisi);
                    raf.readFully(awal, terisi, n);
                    terisi += n;
                }
            }
            for (int i = 0; i + 7 < awal.length; i++) {
                if (awal[i] == 0 && awal[i + 1] == 0 && awal[i + 2] == 1
                        && (awal[i + 3] & 0xFF) == 0xB3) {
                    info.lebar = ((awal[i + 4] & 0xFF) << 4)
                            | ((awal[i + 5] >> 4) & 0xF);
                    info.tinggi = ((awal[i + 5] & 0xF) << 8)
                            | (awal[i + 6] & 0xFF);
                    int[] fpsTabel = {0, 24000, 24000, 25000, 30000,
                            30000, 50000, 60000, 60000};
                    int kodeFps = awal[i + 7] & 0x0F;
                    if (kodeFps < fpsTabel.length && fpsTabel[kodeFps] > 0)
                        info.fps = fpsTabel[kodeFps] / 1000.0
                                * (kodeFps == 1 || kodeFps == 4
                                        || kodeFps == 7 ? 1000.0 / 1001 : 1);
                    break;
                }
            }
        }
        return info;
    }

    /**
     * Satu PES audio TS/PS sering memuat banyak bingkai AAC (ADTS)
     * atau MP3 sekaligus; MediaCodec butuh satu bingkai per sampel.
     * Pecah menurut kepala bingkai, kepala ADTS dibuang dan
     * AudioSpecificConfig disusun dari kepala ADTS pertama.
     */
    static void pisahSampelAudio(RandomAccessFile raf, Info info)
            throws Exception {
        if (info.audio.isEmpty()) return;
        // Gabung semua PES jadi satu aliran virtual: bingkai audio
        // bisa terpotong di batas PES.
        Sampel gabungan = gabungSampel(info.audio);
        byte[] data = bacaSampelDariRaf(raf, gabungan);
        boolean adts = !"mp3".equals(info.codecAudio)
                && data.length >= 7 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xF6) == 0xF0;
        boolean mp3 = !adts && data.length >= 4
                && (data[0] & 0xFF) == 0xFF && (data[1] & 0xE0) == 0xE0;
        if (!adts && !mp3) return;
        List<int[]> bingkai = new ArrayList<>();
        int i = 0;
        if (adts) {
            info.codecAudio = "aac";
            info.mimeAudio = "audio/mp4a-latm";
            int profil = ((data[2] >> 6) & 3) + 1;
            int idxLaju = (data[2] >> 2) & 0x0F;
            int kanal = ((data[2] & 1) << 2) | ((data[3] >> 6) & 3);
            int[] laju = {96000, 88200, 64000, 48000, 44100, 32000,
                    24000, 22050, 16000, 12000, 11025, 8000, 7350};
            if (idxLaju < laju.length) info.sampleRate = laju[idxLaju];
            if (kanal > 0) info.kanal = kanal == 7 ? 8 : kanal;
            info.configAudio = new byte[]{
                    (byte) ((profil << 3) | (idxLaju >> 1)),
                    (byte) (((idxLaju & 1) << 7) | (kanal << 3))};
            while (i + 7 <= data.length) {
                if ((data[i] & 0xFF) != 0xFF
                        || (data[i + 1] & 0xF6) != 0xF0) break;
                int panjang = ((data[i + 3] & 3) << 11)
                        | ((data[i + 4] & 0xFF) << 3)
                        | ((data[i + 5] >> 5) & 7);
                int kepala = (data[i + 1] & 1) != 0 ? 7 : 9;
                if (panjang <= kepala || i + panjang > data.length) break;
                bingkai.add(new int[]{i + kepala, panjang - kepala});
                i += panjang;
            }
        } else {
            while (i + 4 <= data.length) {
                int[] keterangan = keteranganBingkaiMp3(data, i);
                if (keterangan == null) break;
                if (info.sampleRate == 0) {
                    info.sampleRate = keterangan[1];
                    info.kanal = keterangan[2];
                }
                if (i + keterangan[0] > data.length) break;
                bingkai.add(new int[]{i, keterangan[0]});
                i += keterangan[0];
            }
        }
        if (bingkai.isEmpty()) return;
        long durasiBingkaiUs = info.sampleRate > 0
                ? 1024L * 1000000 / info.sampleRate : 0;
        // Bingkai MP3 Layer I 384 sampel, Layer II/III 1152.
        if (mp3 && info.sampleRate > 0)
            durasiBingkaiUs = 1152L * 1000000 / info.sampleRate;
        List<Sampel> hasil = new ArrayList<>();
        for (int k = 0; k < bingkai.size(); k++)
            hasil.add(potongSampel(gabungan, bingkai.get(k)[0],
                    bingkai.get(k)[1],
                    gabungan.waktuUs + k * durasiBingkaiUs));
        info.audio.clear();
        info.audio.addAll(hasil);
    }

    /** Satu sampel virtual dari banyak sampel (fragmen digabung). */
    static Sampel gabungSampel(List<Sampel> daftar) {
        List<Long> fragmen = new ArrayList<>();
        int ukuran = 0;
        for (Sampel s : daftar) {
            if (s.fragmen == null) {
                fragmen.add(s.offset);
                fragmen.add((long) s.ukuran);
            } else {
                for (long f : s.fragmen) fragmen.add(f);
            }
            ukuran += s.ukuran;
        }
        Sampel g = new Sampel(fragmen.isEmpty() ? 0 : fragmen.get(0),
                ukuran, daftar.isEmpty() ? 0 : daftar.get(0).waktuUs, true);
        g.fragmen = new long[fragmen.size()];
        for (int i = 0; i < g.fragmen.length; i++) g.fragmen[i] = fragmen.get(i);
        return g;
    }

    static byte[] bacaSampelDariRaf(RandomAccessFile raf, Sampel s)
            throws Exception {
        byte[] hasil = new byte[s.ukuran];
        if (s.fragmen == null) {
            raf.seek(s.offset);
            raf.readFully(hasil);
        } else {
            int p = 0;
            for (int i = 0; i + 1 < s.fragmen.length; i += 2) {
                raf.seek(s.fragmen[i]);
                int n = (int) s.fragmen[i + 1];
                raf.readFully(hasil, p, n);
                p += n;
            }
        }
        return hasil;
    }

    /**
     * Video MPEG-1/2 dan MPEG-4 Part 2 di PS/TS: satu PES memuat
     * banyak gambar. Pecah per kode awal gambar (00 00 01 00) /
     * VOP (00 00 01 B6); kepala urutan/GOP ikut gambar berikutnya.
     */
    static void pisahSampelVideoMpeg(RandomAccessFile raf, Info info)
            throws Exception {
        if (info.video.isEmpty()) return;
        boolean mpeg2 = "video/mpeg2".equals(info.mimeVideo);
        boolean mpeg4 = "video/mp4v-es".equals(info.mimeVideo);
        if (!mpeg2 && !mpeg4) return;
        Sampel gabungan = gabungSampel(info.video);
        byte[] data = bacaSampelDariRaf(raf, gabungan);
        List<Integer> awalGambar = new ArrayList<>();
        for (int i = 0; i + 4 <= data.length; i++) {
            if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1) {
                int id = data[i + 3] & 0xFF;
                if ((mpeg2 && id == 0x00) || (mpeg4 && id == 0xB6))
                    awalGambar.add(i);
            }
        }
        if (awalGambar.size() <= info.video.size()) return;
        List<Sampel> hasil = new ArrayList<>();
        long durasiUs = info.fps > 0 ? (long) (1000000 / info.fps) : 0;
        for (int k = 0; k < awalGambar.size(); k++) {
            int mulai = k == 0 ? 0 : awalGambar.get(k);
            int akhir = k + 1 < awalGambar.size()
                    ? awalGambar.get(k + 1) : data.length;
            // Kepala urutan/GOP sebelum gambar berikutnya ikut gambar
            // itu: mundur dari awal gambar sampai sesudah gambar ini
            // tidak sederhana; batas di awal gambar sudah benar untuk
            // dekoder (kepala urutan terbaca sebagai bagian akhir
            // sampel sebelumnya dan tetap diproses dekoder).
            Sampel s = potongSampel(gabungan, mulai, akhir - mulai,
                    gabungan.waktuUs + k * durasiUs);
            s.kunci = k == 0;
            hasil.add(s);
        }
        info.video.clear();
        info.video.addAll(hasil);
    }

    /** Sub-sampel dari rentang byte sampel asal (fragmen dipotong). */
    private static Sampel potongSampel(Sampel asal, int mulai, int panjang,
                                       long waktuUs) {
        Sampel s = new Sampel(asal.offset + mulai, panjang, waktuUs, true);
        if (asal.fragmen == null) return s;
        List<Long> fragmen = new ArrayList<>();
        int posisi = 0;
        int akhir = mulai + panjang;
        for (int i = 0; i + 1 < asal.fragmen.length; i += 2) {
            long offset = asal.fragmen[i];
            int ukuran = (int) asal.fragmen[i + 1];
            int tumpangMulai = Math.max(mulai, posisi);
            int tumpangAkhir = Math.min(akhir, posisi + ukuran);
            if (tumpangAkhir > tumpangMulai) {
                fragmen.add(offset + (tumpangMulai - posisi));
                fragmen.add((long) (tumpangAkhir - tumpangMulai));
            }
            posisi += ukuran;
        }
        s.fragmen = new long[fragmen.size()];
        for (int i = 0; i < s.fragmen.length; i++)
            s.fragmen[i] = fragmen.get(i);
        if (!fragmen.isEmpty()) s.offset = fragmen.get(0);
        return s;
    }

    /** [panjang bingkai, sampleRate, kanal] kepala MP3, null bila bukan. */
    private static int[] keteranganBingkaiMp3(byte[] d, int o) {
        if (o + 4 > d.length || (d[o] & 0xFF) != 0xFF
                || (d[o + 1] & 0xE0) != 0xE0) return null;
        int versi = (d[o + 1] >> 3) & 3; // 3=MPEG1, 2=MPEG2, 0=MPEG2.5
        int lapisan = (d[o + 1] >> 1) & 3; // 1=Layer III, 2=II, 3=I
        if (versi == 1 || lapisan == 0) return null;
        int idxBitrate = (d[o + 2] >> 4) & 0x0F;
        int idxLaju = (d[o + 2] >> 2) & 3;
        int padding = (d[o + 2] >> 1) & 1;
        if (idxBitrate == 0 || idxBitrate == 15 || idxLaju == 3)
            return null;
        int[] lajuDasar = {44100, 48000, 32000};
        int laju = lajuDasar[idxLaju];
        if (versi == 2) laju /= 2;
        else if (versi == 0) laju /= 4;
        int[][] bitrate = {
            // Layer I, II, III untuk MPEG1
            {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384,
                    416, 448},
            {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256,
                    320, 384},
            {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224,
                    256, 320}};
        int[][] bitrateRendah = {
            {0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192,
                    224, 256},
            {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144,
                    160},
            {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144,
                    160}};
        int kbps = versi == 3
                ? bitrate[3 - lapisan][idxBitrate]
                : (lapisan == 3 ? bitrateRendah[0][idxBitrate]
                        : bitrateRendah[1][idxBitrate]);
        if (kbps == 0) return null;
        int panjang;
        if (lapisan == 3) { // Layer I
            panjang = (12 * kbps * 1000 / laju + padding) * 4;
        } else if (lapisan == 1 && versi != 3) { // Layer III MPEG2/2.5
            panjang = 72 * kbps * 1000 / laju + padding;
        } else {
            panjang = 144 * kbps * 1000 / laju + padding;
        }
        int kanal = ((d[o + 3] >> 6) & 3) == 3 ? 1 : 2;
        return new int[]{panjang, laju, kanal};
    }

    /**
     * Akhir PES MPEG-PS berpanjang 0 (umum untuk video): awal kode
     * paket/program berikutnya (pack, system, padding, PES audio/
     * video/private, akhir program). Kode awal gambar MPEG
     * (0x00-0xB8) di dalam muatan tidak dianggap batas.
     */
    private static long cariAwalPaketPs(RandomAccessFile raf, long mulai,
                                        long panjang) throws Exception {
        byte[] buf = new byte[65536];
        long p = mulai;
        int nolBeruntun = 0;
        while (p < panjang) {
            raf.seek(p);
            int n = raf.read(buf, 0, (int) Math.min(buf.length, panjang - p));
            if (n <= 0) break;
            for (int i = 0; i < n; i++) {
                int b = buf[i] & 0xFF;
                if (b == 0) { nolBeruntun++; continue; }
                if (b == 1 && nolBeruntun >= 2 && i + 1 < n) {
                    int id = buf[i + 1] & 0xFF;
                    if (id == 0xBA || id == 0xBB || id == 0xBC
                            || id == 0xBD || id == 0xBE || id == 0xBF
                            || id == 0xB9 || (id >= 0xC0 && id <= 0xEF))
                        return p + i - 2;
                }
                nolBeruntun = 0;
            }
            p += n;
        }
        return panjang;
    }

    // ===== Pembantu =====

    static byte[] baca(RandomAccessFile raf, long offset, int jumlah)
            throws Exception {
        byte[] b = new byte[jumlah];
        raf.seek(offset);
        int terbaca = 0;
        while (terbaca < jumlah) {
            int n = raf.read(b, terbaca, jumlah - terbaca);
            if (n < 0) break;
            terbaca += n;
        }
        if (terbaca < jumlah) {
            byte[] potong = new byte[terbaca];
            System.arraycopy(b, 0, potong, 0, terbaca);
            return potong;
        }
        return b;
    }

    static String teks(byte[] d, int o, int panjang) {
        return new String(d, o, Math.min(panjang, d.length - o),
                StandardCharsets.US_ASCII);
    }

    static int u16le(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8);
    }

    static int u16be(byte[] d, int o) {
        return ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }

    static long u24be(byte[] d, int o) {
        return ((long) (d[o] & 0xFF) << 16) | ((d[o + 1] & 0xFF) << 8)
                | (d[o + 2] & 0xFF);
    }

    static long u32le(byte[] d, int o) {
        return (d[o] & 0xFFL) | ((d[o + 1] & 0xFFL) << 8)
                | ((d[o + 2] & 0xFFL) << 16) | ((d[o + 3] & 0xFFL) << 24);
    }

    static long u32be(byte[] d, int o) {
        return ((long) (d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16)
                | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }
}
