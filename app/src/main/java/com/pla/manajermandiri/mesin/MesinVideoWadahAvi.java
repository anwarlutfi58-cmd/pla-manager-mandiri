package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** Demuxer AVI (RIFF) tulisan sendiri. */
final class MesinVideoWadahAvi {
    private MesinVideoWadahAvi() {}

    // ===== AVI (RIFF) =====

    static MesinVideoWadah.Info bacaAvi(RandomAccessFile raf) throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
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
                info.mimeVideo = MesinVideoWadah.mimeVideoDariFourcc(info.codecVideo);
                if (a[4] != null) info.lebar = (Integer) a[4];
                if (a[5] != null) {
                    info.tinggi = Math.abs((Integer) a[5]);
                    // Tinggi positif pada DIB tak terkompresi = baris
                    // bawah-ke-atas; negatif = atas-ke-bawah.
                    info.videoTerbalik = (Integer) a[5] > 0;
                }
                if (a.length > 8 && a[8] != null)
                    info.bitVideo = (Integer) a[8];
                long scale = a[1] == null ? 1 : (Long) a[1];
                long rate = a[2] == null ? 0 : (Long) a[2];
                if (scale > 0 && rate > 0) info.fps = (double) rate / scale;
                if (a[7] instanceof byte[]) info.configVideo = (byte[]) a[7];
            } else if ("auds".equals(a[0]) && idxAudio < 0) {
                idxAudio = i;
                int tag = a[3] instanceof Integer ? (Integer) a[3] : 0;
                info.codecAudio = "tag-" + Integer.toHexString(tag);
                info.mimeAudio = MesinVideoWadah.mimeAudioDariTag(tag);
                if (a[6] != null) info.sampleRate = (Integer) a[6];
                if (a[4] != null) info.kanal = (Integer) a[4];
                if (a[7] instanceof byte[]) info.configAudio = (byte[]) a[7];
            }
        }
        if (movi[0] < 0) return info;
        // MesinVideoWadah.Sampel dari chunk di dalam movi: ##dc/##db video, ##wb audio.
        long akhir = Math.min(panjang, movi[0] + movi[1]);
        long p = movi[0];
        long nomorVideo = 0;
        long byteAudio = 0;
        while (p + 8 <= akhir) {
            byte[] kepala = MesinVideoWadah.baca(raf, p, 8);
            String id = MesinVideoWadah.teks(kepala, 0, 4);
            long ukuran = MesinVideoWadah.u32le(kepala, 4);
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
                    info.video.add(new MesinVideoWadah.Sampel(p + 8, (int) ukuran, waktu, false));
                    nomorVideo++;
                } else if (aliranKe == idxAudio && jenis.equals("wb")) {
                    long waktu = 0;
                    Object[] a = aliran.get(idxAudio);
                    long scale = a[1] == null ? 1 : (Long) a[1];
                    long rate = a[2] == null ? 0 : (Long) a[2];
                    if (rate > 0) waktu = byteAudio * scale * 1000000 / rate;
                    info.audio.add(new MesinVideoWadah.Sampel(p + 8, (int) ukuran, waktu, true));
                    byteAudio += ukuran;
                }
            }
            p += 8 + ukuran + (ukuran % 2);
        }
        // Kunci dari idx1 bila ada.
        tandaiKunciAvi(raf, info, idxVideo, movi[0]);
        if (!info.video.isEmpty()) {
            MesinVideoWadah.Sampel terakhir = info.video.get(info.video.size() - 1);
            info.durasiUs = terakhir.waktuUs
                    + (info.fps > 0 ? (long) (1000000 / info.fps) : 0);
        }
        return info;
    }


    static void bacaStrlAvi(RandomAccessFile raf, long mulai,
            long ukuran, List<Object[]> aliran) throws Exception {
            Object[] a = new Object[9];
            jelajahRiff(raf, mulai, mulai + ukuran, (id2, m2, u2) -> {
                if (id2.equals("strh") && u2 >= 32) {
                    byte[] b = MesinVideoWadah.baca(raf, m2, (int) Math.min(u2, 64));
                    a[0] = MesinVideoWadah.teks(b, 0, 4);
                    a[1] = MesinVideoWadah.u32le(b, 20); // dwScale
                    a[2] = MesinVideoWadah.u32le(b, 24); // dwRate
                    a[3] = MesinVideoWadah.teks(b, 4, 4); // fccHandler
                } else if (id2.equals("strf")) {
                    byte[] b = MesinVideoWadah.baca(raf, m2, (int) Math.min(u2, 256));
                    if (b.length >= 40 && "vids".equals(a[0])) {
                        a[4] = (int) MesinVideoWadah.u32le(b, 4);
                        a[5] = (int) MesinVideoWadah.u32le(b, 8);
                        a[3] = MesinVideoWadah.teks(b, 16, 4);
                        a[8] = MesinVideoWadah.u16le(b, 14);
                        if (b.length > 40) {
                            byte[] ekstra = new byte[b.length - 40];
                            System.arraycopy(b, 40, ekstra, 0, ekstra.length);
                            a[7] = ekstra;
                        }
                    } else if (b.length >= 18 && "auds".equals(a[0])) {
                        a[3] = MesinVideoWadah.u16le(b, 0);
                        a[6] = (int) MesinVideoWadah.u32le(b, 4);
                        a[4] = MesinVideoWadah.u16le(b, 2);
                        if (b.length > 18) {
                            int cb = MesinVideoWadah.u16le(b, 16);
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

    interface PenanganChunk {
        void terima(String id, long mulai, long ukuran) throws Exception;
    }

    static void jelajahRiff(RandomAccessFile raf, long mulai,
            long akhir, PenanganChunk penangan) throws Exception {
        long p = mulai;
        while (p + 8 <= akhir && p + 8 <= raf.length()) {
            byte[] kepala = MesinVideoWadah.baca(raf, p, 8);
            String id = MesinVideoWadah.teks(kepala, 0, 4);
            long ukuran = MesinVideoWadah.u32le(kepala, 4);
            if (ukuran < 0 || p + 8 + ukuran > raf.length() + 8) break;
            if (id.equals("LIST") || id.equals("RIFF")) {
                byte[] jenis = MesinVideoWadah.baca(raf, p + 8, 4);
                penangan.terima(MesinVideoWadah.teks(jenis, 0, 4), p + 12, ukuran - 4);
            } else {
                penangan.terima(id, p + 8, ukuran);
            }
            p += 8 + ukuran + (ukuran % 2);
        }
    }

    static void tandaiKunciAvi(RandomAccessFile raf, MesinVideoWadah.Info info,
                                       int idxVideo, long moviMulai)
            throws Exception {
        // Cari idx1 di tingkat atas sesudah movi.
        long p = 12;
        while (p + 8 <= raf.length()) {
            byte[] kepala = MesinVideoWadah.baca(raf, p, 8);
            String id = MesinVideoWadah.teks(kepala, 0, 4);
            long ukuran = MesinVideoWadah.u32le(kepala, 4);
            if (ukuran < 0 || p + 8 + ukuran > raf.length() + 8) break;
            if (id.equals("idx1")) {
                int nomor = 0;
                for (long q = p + 8; q + 16 <= p + 8 + ukuran; q += 16) {
                    byte[] entri = MesinVideoWadah.baca(raf, q, 16);
                    String cid = MesinVideoWadah.teks(entri, 0, 4);
                    long bendera = MesinVideoWadah.u32le(entri, 4);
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
}
