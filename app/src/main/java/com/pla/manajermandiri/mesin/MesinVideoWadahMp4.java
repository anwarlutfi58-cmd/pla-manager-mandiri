package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

/** Demuxer MP4/MOV/3GP tulisan sendiri. */
final class MesinVideoWadahMp4 {
    private MesinVideoWadahMp4() {}

    static final class Kotak {
        String jenis;
        long mulaiData;
        long ukuranData;
    }

    static Kotak bacaKotak(RandomAccessFile raf, long p)
            throws Exception {
        if (p + 8 > raf.length()) return null;
        byte[] kepala = MesinVideoWadah.baca(raf, p, 16);
        long ukuran = MesinVideoWadah.u32be(kepala, 0);
        Kotak k = new Kotak();
        k.jenis = MesinVideoWadah.teks(kepala, 4, 4);
        long kepalaUkuran = 8;
        if (ukuran == 1) {
            ukuran = 0;
            for (int i = 0; i < 8; i++)
                ukuran = (ukuran << 8) | (kepala[8 + i] & 0xFF);
            kepalaUkuran = 16;
        } else if (ukuran == 0) {
            ukuran = raf.length() - p;
        }
        k.mulaiData = p + kepalaUkuran;
        k.ukuranData = ukuran - kepalaUkuran;
        return k;
    }

    static MesinVideoWadah.Info bacaMp4(RandomAccessFile raf, String jenis)
            throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
        info.wadah = jenis;
        long p = 0;
        while (p < raf.length()) {
            Kotak k = bacaKotak(raf, p);
            if (k == null || k.ukuranData < 0) break;
            if (k.jenis.equals("moov")) {
                bacaMoov(raf, k, info);
            }
            p = k.mulaiData + k.ukuranData;
        }
        MesinVideoWadah.rapikanWaktu(info);
        return info;
    }

    static void bacaMoov(RandomAccessFile raf, Kotak moov, MesinVideoWadah.Info info)
            throws Exception {
        long p = moov.mulaiData;
        long akhir = moov.mulaiData + moov.ukuranData;
        while (p < akhir) {
            Kotak k = bacaKotak(raf, p);
            if (k == null) break;
            if (k.jenis.equals("trak")) bacaTrak(raf, k, info);
            else if (k.jenis.equals("mvhd")) {
                byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                        (int) Math.min(k.ukuranData, 32));
                int versi = b[0] & 0xFF;
                long skala = versi == 1
                        ? MesinVideoWadah.u32be(b, 20)
                        : MesinVideoWadah.u32be(b, 12);
                long durasi = versi == 1
                        ? (MesinVideoWadah.u32be(b, 24) << 32)
                                | MesinVideoWadah.u32be(b, 28)
                        : MesinVideoWadah.u32be(b, 16);
                if (skala > 0) info.durasiUs = durasi * 1000000 / skala;
            }
            p = k.mulaiData + k.ukuranData;
        }
    }

    static final class TrekMp4 {
        String penangan = "";
        long skalaWaktu = 1;
        int lebar, tinggi;
        String codec = "";
        byte[] config;
        int panjangNal;
        int sampleRate, kanal;
        long[] waktuDelta; // [hitungan, delta, ...]
        int[] ukuranSampel;
        long[] offsetChunk;
        long[] sampelPerChunk; // [chunk pertama, sampel per chunk, ...]
        java.util.Set<Integer> kunci;
        long[] waktuSampel; // dari stts, satuan skala
    }

    static void bacaTrak(RandomAccessFile raf, Kotak trak, MesinVideoWadah.Info info)
            throws Exception {
        TrekMp4 t = new TrekMp4();
        jelajahKotak(raf, trak.mulaiData, trak.mulaiData + trak.ukuranData,
                (k, kedalaman) -> {
                    switch (k.jenis) {
                        case "tkhd": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 96));
                            if (b.length >= 8) {
                                t.lebar = (int) (MesinVideoWadah.u32be(
                                        b, b.length - 8) >> 16);
                                t.tinggi = (int) (MesinVideoWadah.u32be(
                                        b, b.length - 4) >> 16);
                            }
                            break;
                        }
                        case "mdhd": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 32));
                            int versi = b[0] & 0xFF;
                            t.skalaWaktu = versi == 1
                                    ? MesinVideoWadah.u32be(b, 20)
                                    : MesinVideoWadah.u32be(b, 12);
                            break;
                        }
                        case "hdlr": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 16));
                            if (t.penangan.isEmpty())
                                t.penangan = MesinVideoWadah.teks(b, 8, 4);
                            break;
                        }
                        case "stsd": bacaStsd(raf, k, t); break;
                        case "stts": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 8 << 20));
                            int jumlah = (int) MesinVideoWadah.u32be(b, 4);
                            List<Long> waktu = new ArrayList<>();
                            long kini = 0;
                            int o = 8;
                            for (int i = 0; i < jumlah && o + 8 <= b.length;
                                    i++, o += 8) {
                                long hitung = MesinVideoWadah.u32be(b, o);
                                long delta = MesinVideoWadah.u32be(b, o + 4);
                                for (long j = 0; j < hitung; j++) {
                                    waktu.add(kini);
                                    kini += delta;
                                }
                            }
                            t.waktuSampel = new long[waktu.size()];
                            for (int i = 0; i < waktu.size(); i++)
                                t.waktuSampel[i] = waktu.get(i);
                            break;
                        }
                        case "stsz": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 64 << 20));
                            long ukuranTetap = MesinVideoWadah.u32be(b, 4);
                            int jumlah = (int) MesinVideoWadah.u32be(b, 8);
                            t.ukuranSampel = new int[jumlah];
                            for (int i = 0; i < jumlah; i++)
                                t.ukuranSampel[i] = ukuranTetap > 0
                                        ? (int) ukuranTetap
                                        : (int) MesinVideoWadah.u32be(
                                                b, 12 + i * 4);
                            break;
                        }
                        case "stco": case "co64": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 16 << 20));
                            int jumlah = (int) MesinVideoWadah.u32be(b, 4);
                            t.offsetChunk = new long[jumlah];
                            for (int i = 0; i < jumlah; i++)
                                t.offsetChunk[i] = k.jenis.equals("co64")
                                        ? (MesinVideoWadah.u32be(b, 8 + i * 8) << 32)
                                                | MesinVideoWadah.u32be(
                                                        b, 12 + i * 8)
                                        : MesinVideoWadah.u32be(b, 8 + i * 4);
                            break;
                        }
                        case "stsc": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 1 << 20));
                            int jumlah = (int) MesinVideoWadah.u32be(b, 4);
                            t.sampelPerChunk = new long[jumlah * 2];
                            for (int i = 0; i < jumlah; i++) {
                                t.sampelPerChunk[i * 2] =
                                        MesinVideoWadah.u32be(b, 8 + i * 12);
                                t.sampelPerChunk[i * 2 + 1] =
                                        MesinVideoWadah.u32be(b, 12 + i * 12);
                            }
                            break;
                        }
                        case "stss": {
                            byte[] b = MesinVideoWadah.baca(raf, k.mulaiData,
                                    (int) Math.min(k.ukuranData, 4 << 20));
                            int jumlah = (int) MesinVideoWadah.u32be(b, 4);
                            t.kunci = new java.util.HashSet<>();
                            for (int i = 0; i < jumlah; i++)
                                t.kunci.add((int) MesinVideoWadah.u32be(
                                        b, 8 + i * 4));
                            break;
                        }
                        default: break;
                    }
                });
        if (t.ukuranSampel == null || t.offsetChunk == null) return;
        boolean video = t.penangan.equals("vide");
        boolean audio = t.penangan.equals("soun");
        if (!video && !audio) return;
        if (video && !info.video.isEmpty()) return;
        if (audio && !info.audio.isEmpty()) return;
        // Offset tiap sampel dari chunk + stsc.
        List<MesinVideoWadah.Sampel> tujuan = video ? info.video : info.audio;
        int indeksSampel = 0;
        for (int c = 0; c < t.offsetChunk.length
                && indeksSampel < t.ukuranSampel.length; c++) {
            long perChunk = 1;
            if (t.sampelPerChunk != null) {
                for (int i = 0; i + 1 < t.sampelPerChunk.length; i += 2)
                    if (t.sampelPerChunk[i] <= c + 1)
                        perChunk = t.sampelPerChunk[i + 1];
            }
            long offset = t.offsetChunk[c];
            for (long j = 0; j < perChunk
                    && indeksSampel < t.ukuranSampel.length; j++) {
                long waktu = t.waktuSampel != null
                        && indeksSampel < t.waktuSampel.length
                        && t.skalaWaktu > 0
                        ? t.waktuSampel[indeksSampel] * 1000000
                                / t.skalaWaktu
                        : 0;
                boolean kunci = t.kunci == null
                        || t.kunci.contains(indeksSampel + 1);
                tujuan.add(new MesinVideoWadah.Sampel(offset,
                        t.ukuranSampel[indeksSampel], waktu, kunci));
                offset += t.ukuranSampel[indeksSampel];
                indeksSampel++;
            }
        }
        if (video) {
            info.codecVideo = t.codec;
            info.mimeVideo = MesinVideoWadah.mimeVideoDariFourcc(t.codec);
            if (t.codec.equals("vp08")) info.mimeVideo = "video/x-vnd.on2.vp8";
            if (t.codec.equals("vp09")) info.mimeVideo = "video/x-vnd.on2.vp9";
            info.lebar = t.lebar;
            info.tinggi = t.tinggi;
            info.configVideo = t.config;
            info.panjangNal = t.panjangNal;
            if (tujuan.size() > 1 && info.durasiUs > 0)
                info.fps = tujuan.size() * 1000000.0 / info.durasiUs;
        } else {
            info.codecAudio = t.codec;
            info.mimeAudio = t.codec.equals("mp4a") ? "audio/mp4a-latm"
                    : t.codec.equals(".mp3") || t.codec.equals("mp4a")
                            ? "audio/mpeg"
                    : t.codec.equals("ac-3") ? "audio/ac3"
                    : t.codec.equals("ec-3") ? "audio/eac3"
                    : t.codec.equals("Opus") ? "audio/opus"
                    : t.codec.equals("fLaC") ? "audio/flac" : "";
            info.configAudio = t.config;
            info.sampleRate = t.sampleRate;
            info.kanal = t.kanal;
        }
    }

    interface PenanganKotak {
        void terima(Kotak k, int kedalaman) throws Exception;
    }

    static void jelajahKotak(RandomAccessFile raf, long mulai,
            long akhir, PenanganKotak penangan) throws Exception {
        jelajahKotak(raf, mulai, akhir, penangan, 0);
    }

    static void jelajahKotak(RandomAccessFile raf, long mulai,
            long akhir, PenanganKotak penangan, int kedalaman)
            throws Exception {
        long p = mulai;
        while (p + 8 <= akhir && p + 8 <= raf.length()) {
            Kotak k = bacaKotak(raf, p);
            if (k == null || k.ukuranData < 0) break;
            penangan.terima(k, kedalaman);
            if (k.jenis.equals("mdia") || k.jenis.equals("minf")
                    || k.jenis.equals("stbl") || k.jenis.equals("edts")
                    || k.jenis.equals("dinf")) {
                jelajahKotak(raf, k.mulaiData, k.mulaiData + k.ukuranData,
                        penangan, kedalaman + 1);
            }
            p = k.mulaiData + k.ukuranData;
        }
    }

    static void bacaStsd(RandomAccessFile raf, Kotak stsd, TrekMp4 t)
            throws Exception {
        // versi/bendera + jumlah entri, lalu entri pertama.
        Kotak entri = bacaKotak(raf, stsd.mulaiData + 8);
        if (entri == null) return;
        t.codec = entri.jenis;
        byte[] b = MesinVideoWadah.baca(raf, entri.mulaiData,
                (int) Math.min(entri.ukuranData, 65536));
        if (t.penangan.equals("vide") || b.length >= 36) {
            // VisualSampleEntry: lebar/tinggi di offset 24/26 data entri
            // (sesudah 6 byte cadangan + 2 indeks referensi + 16 lain).
            if (b.length >= 36) {
                int w = MesinVideoWadah.u16be(b, 24);
                int h = MesinVideoWadah.u16be(b, 26);
                if (w > 0) t.lebar = w;
                if (h > 0) t.tinggi = h;
            }
        }
        if (t.penangan.equals("soun") && b.length >= 36) {
            int versi = MesinVideoWadah.u16be(b, 8);
            t.kanal = MesinVideoWadah.u16be(b, 16);
            t.sampleRate = MesinVideoWadah.u16be(b, 24);
            if (versi == 2 && b.length >= 72) {
                long bit = 0;
                for (int i = 0; i < 8; i++)
                    bit = (bit << 8) | (b[24 + i] & 0xFF);
                t.sampleRate = (int) Double.longBitsToDouble(bit);
                t.kanal = (int) MesinVideoWadah.u32be(b, 40);
            }
        }
        // Kotak anak entri dicari generik (posisi berbeda-beda antara
        // mp4/mov/versi entri audio): avcC/hvcC/vpcC/esds/dOps, dan
        // wave QuickTime yang membungkus esds.
        long[] calon = t.penangan.equals("soun")
                ? new long[]{28, 36, 44, 48, 64, 72}
                : new long[]{78, 86};
        for (long offset : calon) {
            cariAnakStsd(raf, entri.mulaiData + offset,
                    entri.mulaiData + entri.ukuranData, t);
            if (t.config != null) break;
        }
        if (t.config == null)
            cariAnakStsd(raf, entri.mulaiData + 8,
                    entri.mulaiData + entri.ukuranData, t);
    }

    static void cariAnakStsd(RandomAccessFile raf, long mulai,
            long akhir, TrekMp4 t) throws Exception {
        long p = mulai;
        while (p + 8 <= akhir) {
            Kotak anak = bacaKotak(raf, p);
            if (anak == null || anak.ukuranData < 0
                    || anak.mulaiData + anak.ukuranData > akhir + 8) {
                p++;
                continue;
            }
            if (anak.jenis.equals("wave")) {
                cariAnakStsd(raf, anak.mulaiData,
                        anak.mulaiData + anak.ukuranData, t);
            }
            if (anak.jenis.equals("avcC") || anak.jenis.equals("hvcC")
                    || anak.jenis.equals("vpcC") || anak.jenis.equals("av1C")
                    || anak.jenis.equals("dOps")
                    || anak.jenis.equals("dfLa")) {
                t.config = MesinVideoWadah.baca(raf, anak.mulaiData,
                        (int) Math.min(anak.ukuranData, 65536));
                if (anak.jenis.equals("avcC") && t.config.length > 4)
                    t.panjangNal = (t.config[4] & 3) + 1;
                if (anak.jenis.equals("hvcC") && t.config.length > 21)
                    t.panjangNal = (t.config[21] & 3) + 1;
            } else if (anak.jenis.equals("esds")) {
                byte[] esds = MesinVideoWadah.baca(raf, anak.mulaiData,
                        (int) Math.min(anak.ukuranData, 65536));
                t.config = decoderSpecificInfo(esds);
                int tipeObjek = tipeObjekEsds(esds);
                if (tipeObjek == 0x6B || tipeObjek == 0x69)
                    t.codec = ".mp3";
            }
            p = anak.mulaiData + anak.ukuranData;
        }
    }

    /** AudioSpecificConfig / VOL dari esds (deskriptor 0x05). */
    static byte[] decoderSpecificInfo(byte[] esds) {
        int i = 4; // versi/bendera
        while (i < esds.length) {
            int tag = esds[i++] & 0xFF;
            int panjang = 0;
            int b;
            do {
                if (i >= esds.length) return null;
                b = esds[i++] & 0xFF;
                panjang = (panjang << 7) | (b & 0x7F);
            } while ((b & 0x80) != 0);
            if (tag == 0x05) {
                byte[] hasil = new byte[Math.min(panjang, esds.length - i)];
                System.arraycopy(esds, i, hasil, 0, hasil.length);
                return hasil;
            }
            if (tag == 0x03) i += 3;
            else if (tag == 0x04) i += 13;
            else i += panjang;
        }
        return null;
    }

    static int tipeObjekEsds(byte[] esds) {
        int i = 4;
        while (i < esds.length) {
            int tag = esds[i++] & 0xFF;
            int panjang = 0;
            int b;
            do {
                if (i >= esds.length) return 0;
                b = esds[i++] & 0xFF;
                panjang = (panjang << 7) | (b & 0x7F);
            } while ((b & 0x80) != 0);
            if (tag == 0x04 && i < esds.length) return esds[i] & 0xFF;
            if (tag == 0x03) i += 3;
            else i += panjang;
        }
        return 0;
    }

    // ===== ASF / WMV =====
}
