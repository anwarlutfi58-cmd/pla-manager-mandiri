package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** Demuxer MPEG-TS/M2TS tulisan sendiri. */
final class MesinVideoWadahTs {
    private MesinVideoWadahTs() {}

    // ===== MPEG-TS / M2TS =====

    static MesinVideoWadah.Info bacaTs(RandomAccessFile raf, int ukuranPaket,
                               int geser) throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
        info.wadah = ukuranPaket == 192 ? "m2ts" : "ts";
        long panjang = raf.length();
        int pidPmt = -1, pidVideo = -1, pidAudio = -1;
        int tipeVideo = 0, tipeAudio = 0;
        // MesinVideoWadah.Sampel PES yang sedang dikumpulkan per PID.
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
        MesinVideoWadahPsSampel.pisahSampelAudio(raf, info);
        MesinVideoWadahPsSampel.pisahSampelVideoMpeg(raf, info);
        rapikanWaktu(info);
        ukurDariSampelPertama(raf, info);
        return info;
    }

    static final class PesKumpul {
        final List<Long> fragmen = new ArrayList<>();
        int ukuran;
        long ptsUs = -1;
    }

    static void selesaiPes(MesinVideoWadah.Info info, PesKumpul k, boolean video) {
        if (k.ukuran <= 0) return;
        MesinVideoWadah.Sampel s = new MesinVideoWadah.Sampel(k.fragmen.get(0), k.ukuran,
                Math.max(0, k.ptsUs), video);
        s.fragmen = new long[k.fragmen.size()];
        for (int i = 0; i < s.fragmen.length; i++) s.fragmen[i] = k.fragmen.get(i);
        if (video) info.video.add(s); else info.audio.add(s);
    }

    static long ptsKeUs(byte[] d, int o) {
        long pts = ((long) ((d[o] >> 1) & 7) << 30)
                | ((long) (d[o + 1] & 0xFF) << 22)
                | ((long) ((d[o + 2] >> 1) & 0x7F) << 15)
                | ((long) (d[o + 3] & 0xFF) << 7)
                | ((d[o + 4] >> 1) & 0x7F);
        return pts * 100 / 9; // 90 kHz -> us
    }

    /** Waktu relatif mulai 0 + durasi dari sampel terakhir. */
    static void rapikanWaktu(MesinVideoWadah.Info info) {
        long awal = Long.MAX_VALUE;
        for (MesinVideoWadah.Sampel s : info.video) awal = Math.min(awal, s.waktuUs);
        for (MesinVideoWadah.Sampel s : info.audio) awal = Math.min(awal, s.waktuUs);
        if (awal == Long.MAX_VALUE) awal = 0;
        long akhir = 0;
        for (MesinVideoWadah.Sampel s : info.video) {
            s.waktuUs -= awal;
            akhir = Math.max(akhir, s.waktuUs);
        }
        for (MesinVideoWadah.Sampel s : info.audio) {
            s.waktuUs -= awal;
            akhir = Math.max(akhir, s.waktuUs);
        }
        if (info.durasiUs == 0 && akhir > 0) info.durasiUs = akhir;
        if (info.fps == 0 && info.video.size() > 1 && info.durasiUs > 0)
            info.fps = info.video.size() * 1000000.0 / info.durasiUs;
    }

    static void ukurDariSampelPertama(RandomAccessFile raf, MesinVideoWadah.Info info)
            throws Exception {
        if (info.lebar > 0 || info.video.isEmpty()) return;
        if (!"video/avc".equals(info.mimeVideo)
                && !"video/mpeg2".equals(info.mimeVideo)) return;
        MesinVideoWadah.Sampel s = info.video.get(0);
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
        if ("video/mpeg2".equals(info.mimeVideo)) {
            // Kepala urutan MPEG-1/2: 000001B3, lebar 12 bit,
            // tinggi 12 bit.
            for (int i = 0; i + 7 < data.length; i++) {
                if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1
                        && (data[i + 3] & 0xFF) == 0xB3) {
                    info.lebar = ((data[i + 4] & 0xFF) << 4)
                            | ((data[i + 5] & 0xF0) >> 4);
                    info.tinggi = ((data[i + 5] & 0x0F) << 8)
                            | (data[i + 6] & 0xFF);
                    return;
                }
            }
            return;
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
                int[] ukuran = MesinVideoWadahFlv.ukuranSpsH264(sps);
                if (ukuran != null) {
                    info.lebar = ukuran[0];
                    info.tinggi = ukuran[1];
                }
                return;
            }
        }
    }
}
