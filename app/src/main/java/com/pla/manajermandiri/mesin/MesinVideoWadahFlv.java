package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Demuxer FLV tulisan sendiri + ukuran SPS H.264. */
final class MesinVideoWadahFlv {
    private MesinVideoWadahFlv() {}

    static MesinVideoWadah.Info bacaFlv(RandomAccessFile raf) throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
        info.wadah = "flv";
        long p = 9;
        byte[] kepala = MesinVideoWadah.baca(raf, 0, 9);
        p = MesinVideoWadah.u32be(kepala, 5);
        if (p < 9) p = 9;
        p += 4; // PreviousTagSize0
        while (p + 11 <= raf.length()) {
            byte[] tag = MesinVideoWadah.baca(raf, p, 11);
            int jenis = tag[0] & 0x1F;
            int ukuran = (int) MesinVideoWadah.u24be(tag, 1);
            long capWaktu = MesinVideoWadah.u24be(tag, 4) | ((long) (tag[7] & 0xFF) << 24);
            long dataMulai = p + 11;
            if (ukuran < 0 || dataMulai + ukuran > raf.length()) break;
            if (jenis == 9 && ukuran >= 1) { // video
                byte[] awal = MesinVideoWadah.baca(raf, dataMulai, Math.min(ukuran, 8));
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
                            info.configVideo = MesinVideoWadah.baca(raf, dataMulai + 5,
                                    ukuran - 5);
                            if (info.configVideo.length > 4)
                                info.panjangNal = codec == 7
                                        ? (info.configVideo[4] & 3) + 1
                                        : (info.configVideo[21] & 3) + 1;
                            ukurDariAvcC(info);
                        } else if (paket == 1) {
                            long waktu = (capWaktu + geser) * 1000;
                            info.video.add(new MesinVideoWadah.Sampel(dataMulai + 5,
                                    ukuran - 5, waktu, kunci));
                        }
                    }
                } else if (codec >= 2 && codec <= 6) {
                    // 2 Sorenson Spark, 3 Screen, 4 VP6 Flash, 5 VP6+alfa,
                    // 6 Screen v2: sampel dicatat untuk dekoder sendiri.
                    info.codecVideo = codec == 2 ? "sorenson"
                            : codec == 4 ? "vp6f" : codec == 5 ? "vp6a"
                            : codec == 3 ? "screen" : "screen2";
                    info.mimeVideo = ""; // tidak ada di MediaCodec umum
                    int lewati = codec == 4 || codec == 5 ? 2 : 1;
                    if ((codec == 4 || codec == 5) && ukuran >= 2) {
                        // Byte penyesuaian VP6F/VP6A: selisih
                        // lebar/tinggi kode dan tampil.
                        info.configVideo = new byte[] {awal[1]};
                        ukurDariVp6(info, raf, dataMulai + 2,
                                ukuran - 2, codec == 5);
                    }
                    if (ukuran > lewati)
                        info.video.add(new MesinVideoWadah.Sampel(dataMulai + lewati,
                                ukuran - lewati, capWaktu * 1000, kunci));
                }
            } else if (jenis == 8 && ukuran >= 1) { // audio
                byte[] awal = MesinVideoWadah.baca(raf, dataMulai, Math.min(ukuran, 4));
                int format = (awal[0] >> 4) & 0x0F;
                int[] laju = {5512, 11025, 22050, 44100};
                info.sampleRate = laju[(awal[0] >> 2) & 3];
                info.kanal = (awal[0] & 1) != 0 ? 2 : 1;
                if (format == 10) { // AAC
                    info.codecAudio = "aac";
                    info.mimeAudio = "audio/mp4a-latm";
                    if (ukuran >= 2 && (awal[1] & 0xFF) == 0) {
                        info.configAudio = MesinVideoWadah.baca(raf, dataMulai + 2,
                                ukuran - 2);
                        lajuDariAsc(info);
                    } else if (ukuran >= 2) {
                        info.audio.add(new MesinVideoWadah.Sampel(dataMulai + 2,
                                ukuran - 2, capWaktu * 1000, true));
                    }
                } else if (format == 2 || format == 14) { // MP3
                    info.codecAudio = "mp3";
                    info.mimeAudio = "audio/mpeg";
                    info.audio.add(new MesinVideoWadah.Sampel(dataMulai + 1,
                            ukuran - 1, capWaktu * 1000, true));
                }
            } else if (jenis == 18 && ukuran > 0) { // metadata AMF
                byte[] meta = MesinVideoWadah.baca(raf, dataMulai,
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

    /** Ukuran tampil VP6F/VP6A dari kepala bingkai kunci. */
    private static void ukurDariVp6(MesinVideoWadah.Info info,
            RandomAccessFile raf, long mulai, int ukuran,
            boolean alfa) {
        try {
            if (info.lebar > 0 && info.tinggi > 0) return;
            byte[] k = MesinVideoWadah.baca(raf, mulai,
                    Math.min(ukuran, 16));
            int p = alfa ? 3 : 0;
            if (k.length < p + 6 || (k[p] & 0x80) != 0) return;
            int terpisah = k[p] & 1;
            int kepalaFilter = k[p + 1] & 0x06;
            if (terpisah != 0 || kepalaFilter == 0) p += 2;
            if (k.length < p + 6) return;
            int baris = k[p + 2] & 0xFF;
            int kolom = k[p + 3] & 0xFF;
            if (baris == 0 || kolom == 0) return;
            int sesuaikan = info.configVideo[0] & 0xFF;
            info.lebar = kolom * 16 - (sesuaikan >> 4);
            info.tinggi = baris * 16 - (sesuaikan & 0x0F);
        } catch (Exception ignored) {}
    }

    static void ukurDariAvcC(MesinVideoWadah.Info info) {
        // Lebar/tinggi dari SPS bila config AVC; diabaikan bila gagal.
        try {
            if (info.configVideo == null || !"video/avc".equals(info.mimeVideo))
                return;
            int panjangSps = MesinVideoWadah.u16be(info.configVideo, 6);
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

    static long bacaBit(byte[] d, int[] bit, int jumlah) {
        long nilai = 0;
        for (int i = 0; i < jumlah; i++) {
            int p = bit[0]++;
            nilai = (nilai << 1)
                    | (p / 8 < d.length ? (d[p / 8] >> (7 - p % 8)) & 1 : 0);
        }
        return nilai;
    }

    static int bacaUe(byte[] d, int[] bit) {
        int nol = 0;
        while (bacaBit(d, bit, 1) == 0 && nol < 31) nol++;
        return (1 << nol) - 1 + (int) bacaBit(d, bit, nol);
    }

    static int bacaSe(byte[] d, int[] bit) {
        int v = bacaUe(d, bit);
        return (v % 2 == 0) ? -(v / 2) : (v + 1) / 2;
    }

    static void lajuDariAsc(MesinVideoWadah.Info info) {
        if (info.configAudio == null || info.configAudio.length < 2) return;
        int[] laju = {96000, 88200, 64000, 48000, 44100, 32000, 24000,
                22050, 16000, 12000, 11025, 8000, 7350};
        int idx = ((info.configAudio[0] & 0x07) << 1)
                | ((info.configAudio[1] >> 7) & 1);
        if (idx < laju.length) info.sampleRate = laju[idx];
        int kanal = (info.configAudio[1] >> 3) & 0x0F;
        if (kanal > 0) info.kanal = kanal == 7 ? 8 : kanal;
    }

    static double angkaAmf(byte[] data, String kunci) {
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
}
