package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** Demuxer MPEG-PS (mpg/mpeg/vob) tulisan sendiri. */
final class MesinVideoWadahPs {
    private MesinVideoWadahPs() {}

    // ===== MPEG-PS (mpg/mpeg/vob) =====

    static MesinVideoWadah.Info bacaPs(RandomAccessFile raf) throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
        info.wadah = "mpg";
        long panjang = raf.length();
        java.util.Map<Integer, MesinVideoWadahTs.PesKumpul> kumpul = new java.util.HashMap<>();
        java.util.Map<Integer, Boolean> aliranVideo = new java.util.HashMap<>();
        long p = 0;
        while (p + 4 <= panjang) {
            byte[] awal = MesinVideoWadah.baca(raf, p, 4);
            if (!(awal[0] == 0 && awal[1] == 0 && awal[2] == 1)) {
                p++;
                continue;
            }
            int id = awal[3] & 0xFF;
            if (id == 0xBA) { // pack header
                byte[] b = MesinVideoWadah.baca(raf, p + 4, 10);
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
                int ukuran = MesinVideoWadah.u16be(MesinVideoWadah.baca(raf, p + 4, 2), 0);
                if (id == 0xB3) { // sequence header MPEG video
                    byte[] b = MesinVideoWadah.baca(raf, p + 4, 8);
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
            int ukuranPes = MesinVideoWadah.u16be(MesinVideoWadah.baca(raf, p + 4, 2), 0);
            long dataMulai = p + 6;
            long dataAkhir = ukuranPes == 0
                    ? MesinVideoWadahPsSampel.cariAwalPaketPs(raf, dataMulai + 6, panjang)
                    : dataMulai + ukuranPes;
            if (dataAkhir > panjang) dataAkhir = panjang;
            // Kepala PES MPEG-2: bendera di byte 6..8 dari dataMulai.
            long muatan = dataMulai;
            long ptsUs = -1;
            byte[] kepala = MesinVideoWadah.baca(raf, dataMulai,
                    (int) Math.min(14, dataAkhir - dataMulai));
            if (kepala.length >= 9 && (kepala[0] & 0xC0) == 0x80) {
                int benderaPts = (kepala[1] >> 6) & 3;
                int panjangKepala = kepala[2] & 0xFF;
                if (benderaPts >= 2 && kepala.length >= 8)
                    ptsUs = MesinVideoWadahTs.ptsKeUs(kepala, 3);
                muatan = dataMulai + 3 + panjangKepala;
            } else {
                // MPEG-1 PES: lewati stuffing/STD/PTS cara lama.
                long q = dataMulai;
                while (q < dataAkhir) {
                    int b = MesinVideoWadah.baca(raf, q, 1)[0] & 0xFF;
                    if (b == 0xFF) { q++; continue; }
                    if ((b & 0xC0) == 0x40) { q += 2; continue; }
                    if ((b & 0xF0) == 0x30) {
                        ptsUs = MesinVideoWadahTs.ptsKeUs(MesinVideoWadah.baca(raf, q, 5), 0);
                        q += 10;
                    } else if ((b & 0xE0) == 0x20) {
                        ptsUs = MesinVideoWadahTs.ptsKeUs(MesinVideoWadah.baca(raf, q, 5), 0);
                        q += 5;
                    } else if (b == 0x0F) q++;
                    break;
                }
                muatan = q;
            }
            int kunciAliran = id;
            MesinVideoWadahTs.PesKumpul k = new MesinVideoWadahTs.PesKumpul();
            k.ptsUs = ptsUs;
            if (muatan < dataAkhir) {
                k.fragmen.add(muatan);
                k.fragmen.add(dataAkhir - muatan);
                k.ukuran = (int) (dataAkhir - muatan);
            }
            if (id == 0xBD) {
                // Private stream 1: AC-3/DTS/LPCM (sub-id byte pertama).
                if (k.ukuran > 1) {
                    int sub = MesinVideoWadah.baca(raf, muatan, 1)[0] & 0xFF;
                    if (sub >= 0x80 && sub <= 0x87) {
                        info.codecAudio = "ac3";
                        info.mimeAudio = "audio/ac3";
                        k.fragmen.set(0, muatan + 4);
                        k.fragmen.set(1, (long) k.ukuran - 4);
                        k.ukuran -= 4;
                        MesinVideoWadahTs.selesaiPes(info, k, false);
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
                MesinVideoWadahTs.selesaiPes(info, k, video);
            }
            p = dataAkhir;
        }
        MesinVideoWadahPsSampel.pisahSampelAudio(raf, info);
        MesinVideoWadahPsSampel.pisahSampelVideoMpeg(raf, info);
        MesinVideoWadahTs.rapikanWaktu(info);
        if (info.lebar == 0 && !info.video.isEmpty()) {
            // Sequence header MPEG (00 00 01 B3) di awal muatan video.
            MesinVideoWadah.Sampel s = info.video.get(0);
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
}
