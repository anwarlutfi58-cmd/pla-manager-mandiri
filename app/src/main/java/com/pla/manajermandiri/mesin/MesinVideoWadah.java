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
        /** Bit per piksel video mentah (AVI strf); 0 = tak tahu. */
        public int bitVideo;
        /** True bila baris video mentah disimpan bawah-ke-atas. */
        public boolean videoTerbalik;
        public long durasiUs;
        public double fps;
        public int sampleRate, kanal;
        /** avcC/hvcC/vpcC/AudioSpecificConfig/VOL apa adanya. */
        public byte[] configVideo, configAudio;
        /** Panjang awalan NAL H.264/H.265 (0 = annex-B/start code). */
        public int panjangNal;
        /** True bila wadah ber-DRM/terenkripsi (tidak bisa didekode). */
        public boolean berDrm;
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
                case "avi": return MesinVideoWadahAvi.bacaAvi(raf);
                case "flv": return MesinVideoWadahFlv.bacaFlv(raf);
                case "ts": return MesinVideoWadahTs.bacaTs(raf, 188, 0);
                case "m2ts": return MesinVideoWadahTs.bacaTs(raf, 192, 4);
                case "mpg": return MesinVideoWadahPs.bacaPs(raf);
                case "mkv": case "mp4": case "mov": case "3gp":
                case "3g2": case "m4v": case "asf":
                    return MesinVideoWadahLanjut.baca(raf, jenis);
                case "rm": return MesinVideoRm.baca(raf);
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

    static void rapikanWaktu(Info info) {
        MesinVideoWadahTs.rapikanWaktu(info);
    }
}
