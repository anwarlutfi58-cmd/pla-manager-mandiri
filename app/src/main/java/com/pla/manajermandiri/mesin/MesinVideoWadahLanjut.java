package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pla.manajermandiri.mesin.MesinVideoWadah.Info;
import com.pla.manajermandiri.mesin.MesinVideoWadah.Sampel;

/**
 * Demuxer lanjutan tulisan sendiri: MKV/WebM (EBML), MP4/MOV/3GP
 * (kotak ISO), ASF/WMV. Pasangan MesinVideoWadah (AVI/FLV/TS/PS);
 * hasil dan cara pakainya sama: daftar sampel + keterangan codec
 * untuk MediaCodec bawaan HP.
 */
final class MesinVideoWadahLanjut {
    private MesinVideoWadahLanjut() {}

    static Info baca(RandomAccessFile raf, String jenis) throws Exception {
        switch (jenis) {
            case "mkv": return bacaMkv(raf);
            case "asf": return bacaAsf(raf);
            default: return bacaMp4(raf, jenis);
        }
    }

    // ===== MKV / WebM (EBML) =====

    private static final class Ebml {
        long id;
        long mulaiData;
        long ukuran; // -1 = tak diketahui
    }

    private static Ebml bacaEbml(RandomAccessFile raf, long p) throws Exception {
        byte[] awal = MesinVideoWadah.baca(raf, p, 16);
        if (awal.length < 2) return null;
        int b0 = awal[0] & 0xFF;
        int panjangId = b0 >= 0x80 ? 1 : b0 >= 0x40 ? 2 : b0 >= 0x20 ? 3
                : b0 >= 0x10 ? 4 : 0;
        if (panjangId == 0 || awal.length < panjangId + 1) return null;
        long id = 0;
        for (int i = 0; i < panjangId; i++) id = (id << 8) | (awal[i] & 0xFF);
        int b1 = awal[panjangId] & 0xFF;
        int panjangUkuran = 1;
        int penanda = 0x80;
        while (panjangUkuran <= 8 && (b1 & penanda) == 0) {
            panjangUkuran++;
            penanda >>= 1;
        }
        if (panjangUkuran > 8) return null;
        long ukuran = b1 & (penanda - 1);
        for (int i = 1; i < panjangUkuran; i++)
            ukuran = (ukuran << 8) | (awal[panjangId + i] & 0xFF);
        boolean takDiketahui = ukuran == (1L << (7 * panjangUkuran)) - 1;
        Ebml e = new Ebml();
        e.id = id;
        e.mulaiData = p + panjangId + panjangUkuran;
        e.ukuran = takDiketahui ? -1 : ukuran;
        return e;
    }

    private static long ebmlUint(RandomAccessFile raf, Ebml e) throws Exception {
        byte[] b = MesinVideoWadah.baca(raf, e.mulaiData,
                (int) Math.min(e.ukuran, 8));
        long v = 0;
        for (byte x : b) v = (v << 8) | (x & 0xFF);
        return v;
    }

    private static double ebmlFloat(RandomAccessFile raf, Ebml e)
            throws Exception {
        byte[] b = MesinVideoWadah.baca(raf, e.mulaiData,
                (int) Math.min(e.ukuran, 8));
        if (b.length == 4) {
            int bit = (int) MesinVideoWadah.u32be(b, 0);
            return Float.intBitsToFloat(bit);
        }
        long bit = 0;
        for (byte x : b) bit = (bit << 8) | (x & 0xFF);
        return Double.longBitsToDouble(bit);
    }

    private static String ebmlTeks(RandomAccessFile raf, Ebml e)
            throws Exception {
        return new String(MesinVideoWadah.baca(raf, e.mulaiData,
                (int) Math.min(e.ukuran, 256)), StandardCharsets.UTF_8);
    }

    private static final class TrekMkv {
        int nomor, jenis; // 1 video, 2 audio
        String codec = "";
        byte[] privat;
        int lebar, tinggi, kanal;
        double lajuSampel;
        long durasiBawaanNs;
    }

    private static Info bacaMkv(RandomAccessFile raf) throws Exception {
        Info info = new Info();
        info.wadah = "mkv";
        long panjang = raf.length();
        long skalaCapWaktu = 1000000; // ns
        double durasiUnit = 0;
        Map<Integer, TrekMkv> trek = new HashMap<>();
        int nomorVideo = -1, nomorAudio = -1;
        // Jelajah tingkat atas Segment: Info, Tracks, Cluster.
        long p = 0;
        List<long[]> cluster = new ArrayList<>();
        while (p < panjang) {
            Ebml e = bacaEbml(raf, p);
            if (e == null) break;
            long akhir = e.ukuran < 0 ? panjang : e.mulaiData + e.ukuran;
            if (e.id == 0x18538067L) { // Segment: masuk
                p = e.mulaiData;
                continue;
            }
            if (e.id == 0x1549A966L) { // Info
                long q = e.mulaiData;
                while (q < akhir) {
                    Ebml anak = bacaEbml(raf, q);
                    if (anak == null) break;
                    if (anak.id == 0x2AD7B1L)
                        skalaCapWaktu = ebmlUint(raf, anak);
                    else if (anak.id == 0x4489L)
                        durasiUnit = ebmlFloat(raf, anak);
                    q = anak.mulaiData + Math.max(0, anak.ukuran);
                }
            } else if (e.id == 0x1654AE6BL) { // Tracks
                long q = e.mulaiData;
                while (q < akhir) {
                    Ebml anak = bacaEbml(raf, q);
                    if (anak == null) break;
                    if (anak.id == 0xAEL) { // TrackEntry
                        TrekMkv t = bacaTrekMkv(raf, anak);
                        trek.put(t.nomor, t);
                    }
                    q = anak.mulaiData + Math.max(0, anak.ukuran);
                }
            } else if (e.id == 0x1F43B675L) { // Cluster
                cluster.add(new long[]{e.mulaiData, akhir});
            }
            if (e.ukuran < 0 && e.id != 0x18538067L) break;
            p = akhir;
        }
        for (TrekMkv t : trek.values()) {
            if (t.jenis == 1 && nomorVideo < 0) {
                nomorVideo = t.nomor;
                info.codecVideo = t.codec;
                info.mimeVideo = mimeCodecMkv(t.codec, true);
                info.lebar = t.lebar;
                info.tinggi = t.tinggi;
                info.configVideo = t.privat;
                if (t.durasiBawaanNs > 0)
                    info.fps = 1000000000.0 / t.durasiBawaanNs;
                if (t.codec.equals("V_MPEG4/ISO/AVC") && t.privat != null
                        && t.privat.length > 4)
                    info.panjangNal = (t.privat[4] & 3) + 1;
                if (t.codec.equals("V_MPEGH/ISO/HEVC") && t.privat != null
                        && t.privat.length > 21)
                    info.panjangNal = (t.privat[21] & 3) + 1;
            } else if (t.jenis == 2 && nomorAudio < 0) {
                nomorAudio = t.nomor;
                info.codecAudio = t.codec;
                info.mimeAudio = mimeCodecMkv(t.codec, false);
                info.sampleRate = (int) t.lajuSampel;
                info.kanal = t.kanal;
                info.configAudio = t.privat;
            }
        }
        if (durasiUnit > 0)
            info.durasiUs = (long) (durasiUnit * skalaCapWaktu / 1000);
        for (long[] c : cluster)
            bacaClusterMkv(raf, c[0], c[1], skalaCapWaktu,
                    nomorVideo, nomorAudio, info);
        MesinVideoWadah.rapikanWaktu(info);
        if (info.durasiUs == 0 && !info.video.isEmpty())
            info.durasiUs = info.video.get(info.video.size() - 1).waktuUs;
        return info;
    }

    private static String mimeCodecMkv(String codec, boolean video) {
        switch (codec) {
            case "V_MPEG4/ISO/AVC": return "video/avc";
            case "V_MPEGH/ISO/HEVC": return "video/hevc";
            case "V_VP8": return "video/x-vnd.on2.vp8";
            case "V_VP9": return "video/x-vnd.on2.vp9";
            case "V_AV1": return "video/av01";
            case "V_MPEG4/ISO/SP": case "V_MPEG4/ISO/ASP":
                return "video/mp4v-es";
            case "V_MPEG2": return "video/mpeg2";
            case "V_MS/VFW/FOURCC": return "";
            case "A_AAC": return "audio/mp4a-latm";
            case "A_MPEG/L3": return "audio/mpeg";
            case "A_MPEG/L2": case "A_MPEG/L1": return "audio/mpeg";
            case "A_AC3": return "audio/ac3";
            case "A_EAC3": return "audio/eac3";
            case "A_DTS": return "audio/vnd.dts";
            case "A_OPUS": return "audio/opus";
            case "A_VORBIS": return "audio/vorbis";
            case "A_FLAC": return "audio/flac";
            case "A_PCM/INT/LIT": return "audio/raw";
            default: return "";
        }
    }

    private static TrekMkv bacaTrekMkv(RandomAccessFile raf, Ebml entri)
            throws Exception {
        TrekMkv t = new TrekMkv();
        long akhir = entri.mulaiData + Math.max(0, entri.ukuran);
        long q = entri.mulaiData;
        while (q < akhir) {
            Ebml e = bacaEbml(raf, q);
            if (e == null) break;
            long akhirAnak = e.mulaiData + Math.max(0, e.ukuran);
            switch ((int) e.id) {
                case 0xD7: t.nomor = (int) ebmlUint(raf, e); break;
                case 0x83: t.jenis = (int) ebmlUint(raf, e); break;
                case 0x86: t.codec = ebmlTeks(raf, e); break;
                case 0x63A2:
                    t.privat = MesinVideoWadah.baca(raf, e.mulaiData,
                            (int) Math.min(e.ukuran, 65536));
                    break;
                case 0x23E383: t.durasiBawaanNs = ebmlUint(raf, e); break;
                case 0xE0: { // Video
                    long r = e.mulaiData;
                    while (r < akhirAnak) {
                        Ebml a = bacaEbml(raf, r);
                        if (a == null) break;
                        if (a.id == 0xB0) t.lebar = (int) ebmlUint(raf, a);
                        else if (a.id == 0xBAL) t.tinggi = (int) ebmlUint(raf, a);
                        r = a.mulaiData + Math.max(0, a.ukuran);
                    }
                    break;
                }
                case 0xE1: { // Audio
                    long r = e.mulaiData;
                    while (r < akhirAnak) {
                        Ebml a = bacaEbml(raf, r);
                        if (a == null) break;
                        if (a.id == 0xB5) t.lajuSampel = ebmlFloat(raf, a);
                        else if (a.id == 0x9F) t.kanal = (int) ebmlUint(raf, a);
                        r = a.mulaiData + Math.max(0, a.ukuran);
                    }
                    break;
                }
                default: break;
            }
            q = akhirAnak;
        }
        return t;
    }

    private static void bacaClusterMkv(RandomAccessFile raf, long mulai,
            long akhir, long skala, int nomorVideo, int nomorAudio,
            Info info) throws Exception {
        long capCluster = 0;
        long q = mulai;
        while (q < akhir && q < raf.length()) {
            Ebml e = bacaEbml(raf, q);
            if (e == null) break;
            long akhirAnak = e.ukuran < 0 ? akhir : e.mulaiData + e.ukuran;
            if (e.id == 0xE7L) { // Timestamp cluster
                capCluster = ebmlUint(raf, e);
            } else if (e.id == 0xA3L) { // SimpleBlock
                bacaBlokMkv(raf, e.mulaiData, akhirAnak, capCluster, skala,
                        nomorVideo, nomorAudio, info);
            } else if (e.id == 0xA0L) { // BlockGroup -> Block
                long r = e.mulaiData;
                while (r < akhirAnak) {
                    Ebml a = bacaEbml(raf, r);
                    if (a == null) break;
                    if (a.id == 0xA1L)
                        bacaBlokMkv(raf, a.mulaiData,
                                a.mulaiData + Math.max(0, a.ukuran),
                                capCluster, skala, nomorVideo, nomorAudio,
                                info);
                    r = a.mulaiData + Math.max(0, a.ukuran);
                }
            }
            q = akhirAnak;
        }
    }

    private static void bacaBlokMkv(RandomAccessFile raf, long mulai,
            long akhir, long capCluster, long skala, int nomorVideo,
            int nomorAudio, Info info) throws Exception {
        byte[] kepala = MesinVideoWadah.baca(raf, mulai,
                (int) Math.min(16, akhir - mulai));
        if (kepala.length < 4) return;
        int b0 = kepala[0] & 0xFF;
        int panjangNomor = b0 >= 0x80 ? 1 : b0 >= 0x40 ? 2 : b0 >= 0x20 ? 3
                : 4;
        long nomor = b0 & (0xFF >> panjangNomor);
        for (int i = 1; i < panjangNomor; i++)
            nomor = (nomor << 8) | (kepala[i] & 0xFF);
        int p = panjangNomor;
        int capRelatif = (short) ((kepala[p] << 8) | (kepala[p + 1] & 0xFF));
        int bendera = kepala[p + 2] & 0xFF;
        p += 3;
        boolean kunci = (bendera & 0x80) != 0;
        int jenisLace = (bendera >> 1) & 3;
        long waktuUs = (capCluster + capRelatif) * skala / 1000;
        List<long[]> bingkai = new ArrayList<>(); // [offset, ukuran]
        if (jenisLace == 0) {
            bingkai.add(new long[]{mulai + p, akhir - mulai - p});
        } else {
            int jumlahLace = kepala[p++] & 0xFF;
            int jumlah = jumlahLace + 1;
            long[] ukuran = new long[jumlah];
            long terpakai = 0;
            if (jenisLace == 1) { // Xiph
                for (int i = 0; i < jumlah - 1; i++) {
                    long u = 0;
                    int b;
                    do {
                        b = MesinVideoWadah.baca(raf, mulai + p++, 1)[0] & 0xFF;
                        u += b;
                    } while (b == 255);
                    ukuran[i] = u;
                    terpakai += u;
                }
            } else if (jenisLace == 3) { // EBML vint bertanda
                long u = bacaVintMkv(raf, mulai, new int[]{p}, false);
                // posisi diperbarui di bawah lewat hitung ulang sederhana
                ukuran[0] = u;
                terpakai += u;
                long sebelumnya = u;
                // Baca ulang dengan penunjuk yang benar:
                int[] penunjuk = {p};
                bacaVintMkv(raf, mulai, penunjuk, false);
                for (int i = 1; i < jumlah - 1; i++) {
                    long delta = bacaVintMkv(raf, mulai, penunjuk, true);
                    sebelumnya += delta;
                    ukuran[i] = sebelumnya;
                    terpakai += sebelumnya;
                }
                p = penunjuk[0];
            } else { // tetap: semua sama besar
                long u = (akhir - mulai - p) / jumlah;
                for (int i = 0; i < jumlah; i++) ukuran[i] = u;
                terpakai = u * (jumlah - 1);
            }
            if (jenisLace != 2)
                ukuran[jumlah - 1] = (akhir - mulai - p) - terpakai;
            long offset = mulai + p;
            for (int i = 0; i < jumlah; i++) {
                bingkai.add(new long[]{offset, ukuran[i]});
                offset += ukuran[i];
            }
        }
        for (long[] b : bingkai) {
            if (b[1] <= 0) continue;
            Sampel s = new Sampel(b[0], (int) b[1], waktuUs, kunci);
            if (nomor == nomorVideo) info.video.add(s);
            else if (nomor == nomorAudio) info.audio.add(s);
        }
    }

    private static long bacaVintMkv(RandomAccessFile raf, long dasar,
                                    int[] penunjuk, boolean bertanda)
            throws Exception {
        byte[] awal = MesinVideoWadah.baca(raf, dasar + penunjuk[0], 8);
        int b0 = awal[0] & 0xFF;
        int panjang = 1;
        int penanda = 0x80;
        while (panjang <= 8 && (b0 & penanda) == 0) {
            panjang++;
            penanda >>= 1;
        }
        long nilai = b0 & (penanda - 1);
        for (int i = 1; i < panjang; i++)
            nilai = (nilai << 8) | (awal[i] & 0xFF);
        penunjuk[0] += panjang;
        if (bertanda) nilai -= (1L << (7 * panjang - 1)) - 1;
        return nilai;
    }

    // ===== MP4 / MOV / 3GP =====

    private static final class Kotak {
        String jenis;
        long mulaiData;
        long ukuranData;
    }

    private static Kotak bacaKotak(RandomAccessFile raf, long p)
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

    private static Info bacaMp4(RandomAccessFile raf, String jenis)
            throws Exception {
        Info info = new Info();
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

    private static void bacaMoov(RandomAccessFile raf, Kotak moov, Info info)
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

    private static final class TrekMp4 {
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

    private static void bacaTrak(RandomAccessFile raf, Kotak trak, Info info)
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
        List<Sampel> tujuan = video ? info.video : info.audio;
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
                tujuan.add(new Sampel(offset,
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

    private interface PenanganKotak {
        void terima(Kotak k, int kedalaman) throws Exception;
    }

    private static void jelajahKotak(RandomAccessFile raf, long mulai,
            long akhir, PenanganKotak penangan) throws Exception {
        jelajahKotak(raf, mulai, akhir, penangan, 0);
    }

    private static void jelajahKotak(RandomAccessFile raf, long mulai,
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

    private static void bacaStsd(RandomAccessFile raf, Kotak stsd, TrekMp4 t)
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

    private static void cariAnakStsd(RandomAccessFile raf, long mulai,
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
    private static byte[] decoderSpecificInfo(byte[] esds) {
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

    private static int tipeObjekEsds(byte[] esds) {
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

    private static String guid(byte[] d, int o) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16 && o + i < d.length; i++)
            sb.append(String.format("%02x", d[o + i] & 0xFF));
        return sb.toString();
    }

    private static final String GUID_KEPALA =
            "3026b2758e66cf11a6d900aa0062ce6c";
    private static final String GUID_PROPERTI_BERKAS =
            "a1dcab8c47a9cf118ee400c00c205365";
    private static final String GUID_PROPERTI_ALIRAN =
            "9107dcb7b7a9cf118ee600c00c205365";
    private static final String GUID_DATA =
            "3626b2758e66cf11a6d900aa0062ce6c";
    private static final String GUID_VIDEO_MEDIA =
            "c0ef19bc4d5bcf11a8fd00805f5c442b";
    private static final String GUID_AUDIO_MEDIA =
            "409e69f84d5bcf11a8fd00805f5c442b";

    private static Info bacaAsf(RandomAccessFile raf) throws Exception {
        Info info = new Info();
        info.wadah = "asf";
        byte[] kepala = MesinVideoWadah.baca(raf, 0, 30);
        if (!guid(kepala, 0).equals(GUID_KEPALA)) return info;
        long ukuranKepala = u64le(kepala, 16);
        int jumlahObjek = (int) MesinVideoWadah.u32le(kepala, 24);
        long ukuranPaket = 0;
        int nomorVideo = -1, nomorAudio = -1;
        long dataMulai = -1, dataUkuran = 0;
        long p = 30;
        for (int objek = 0; objek < jumlahObjek && p + 24 <= ukuranKepala;
                objek++) {
            byte[] oh = MesinVideoWadah.baca(raf, p, 24);
            String g = guid(oh, 0);
            long ukuran = u64le(oh, 16);
            if (ukuran < 24) break;
            byte[] isi = MesinVideoWadah.baca(raf, p + 24,
                    (int) Math.min(ukuran - 24, 65536));
            if (g.equals(GUID_PROPERTI_BERKAS) && isi.length >= 80) {
                long durasi100ns = u64le(isi, 40);
                long prerollMs = u64le(isi, 56);
                info.durasiUs = durasi100ns / 10 - prerollMs * 1000;
                ukuranPaket = MesinVideoWadah.u32le(isi, 68);
            } else if (g.equals(GUID_PROPERTI_ALIRAN) && isi.length >= 54) {
                String jenisAliran = guid(isi, 0);
                int nomor = MesinVideoWadah.u16le(isi, 48) & 0x7F;
                int panjangTipe = (int) MesinVideoWadah.u32le(isi, 40);
                byte[] tipe = new byte[Math.min(panjangTipe,
                        isi.length - 54)];
                System.arraycopy(isi, 54, tipe, 0, tipe.length);
                if (jenisAliran.equals(GUID_VIDEO_MEDIA) && nomorVideo < 0
                        && tipe.length >= 51) {
                    nomorVideo = nomor;
                    info.lebar = (int) MesinVideoWadah.u32le(tipe, 0);
                    info.tinggi = (int) MesinVideoWadah.u32le(tipe, 4);
                    // BITMAPINFOHEADER di offset 11 data tipe.
                    String fourcc = MesinVideoWadah.teks(tipe, 11 + 16, 4);
                    info.codecVideo = fourcc;
                    info.mimeVideo =
                            MesinVideoWadah.mimeVideoDariFourcc(fourcc);
                    if (tipe.length > 11 + 40) {
                        info.configVideo = new byte[tipe.length - 51];
                        System.arraycopy(tipe, 51, info.configVideo, 0,
                                info.configVideo.length);
                    }
                } else if (jenisAliran.equals(GUID_AUDIO_MEDIA)
                        && nomorAudio < 0 && tipe.length >= 18) {
                    nomorAudio = nomor;
                    int tag = MesinVideoWadah.u16le(tipe, 0);
                    info.codecAudio = "tag-" + Integer.toHexString(tag);
                    info.mimeAudio = MesinVideoWadah.mimeAudioDariTag(tag);
                    info.kanal = MesinVideoWadah.u16le(tipe, 2);
                    info.sampleRate = (int) MesinVideoWadah.u32le(tipe, 4);
                    if (tipe.length > 18) {
                        int cb = MesinVideoWadah.u16le(tipe, 16);
                        if (cb > 0 && tipe.length >= 18 + cb) {
                            info.configAudio = new byte[cb];
                            System.arraycopy(tipe, 18, info.configAudio,
                                    0, cb);
                        }
                    }
                }
            }
            p += ukuran;
        }
        // Objek data sesudah kepala.
        long q = ukuranKepala;
        while (q + 24 <= raf.length()) {
            byte[] oh = MesinVideoWadah.baca(raf, q, 24);
            String g = guid(oh, 0);
            long ukuran = u64le(oh, 16);
            if (ukuran < 24) break;
            if (g.equals(GUID_DATA)) {
                dataMulai = q + 24 + 26; // GUID berkas + total paket + cadangan
                dataUkuran = ukuran - 24 - 26;
                break;
            }
            q += ukuran;
        }
        if (dataMulai < 0 || ukuranPaket <= 0) return info;
        // Paket data ASF ukuran tetap; muatan bisa terpecah/tergabung.
        // Kumpulkan per aliran menurut cap waktu presentasi.
        Map<Long, PesAsf> kumpul = new HashMap<>();
        long akhirData = Math.min(raf.length(), dataMulai + dataUkuran);
        for (long paket = dataMulai; paket + ukuranPaket <= akhirData;
                paket += ukuranPaket) {
            byte[] b = MesinVideoWadah.baca(raf, paket, (int) ukuranPaket);
            int i = 0;
            if ((b[i] & 0x80) != 0) { // koreksi galat
                int panjangKoreksi = b[i] & 0x0F;
                i += 1 + panjangKoreksi;
            }
            if (i >= b.length) continue;
            int bendera = b[i++] & 0xFF;
            int jenisPanjangPaket = (bendera >> 5) & 3;
            int jenisPadding = (bendera >> 3) & 3;
            int jenisUrutan = (bendera >> 1) & 3;
            boolean banyakMuatan = (bendera & 1) != 0;
            i += panjangJenis(jenisUrutan);
            i += panjangJenis(jenisPadding) == 0 ? 0
                    : 0; // padding dibaca di bawah dengan urutan benar
            // Urutan sebenarnya: panjang paket, urutan, padding, waktu
            // kirim, durasi. Baca ulang dari sesudah bendera.
            i = (b[0] & 0x80) != 0 ? 1 + (b[0] & 0x0F) : 0;
            i++; // bendera
            int benderaSifat = b[i++] & 0xFF;
            int jenisPanjangMuatan = (benderaSifat >> 6) & 3;
            int jenisNomorMedia = (benderaSifat >> 4) & 3;
            int jenisOffset = (benderaSifat >> 2) & 3;
            int jenisWaktuPresentasi = benderaSifat & 3;
            long panjangPaket = bacaJenis(b, i, jenisPanjangPaket);
            i += panjangJenis(jenisPanjangPaket);
            i += panjangJenis(jenisUrutan);
            long padding = bacaJenis(b, i, jenisPadding);
            i += panjangJenis(jenisPadding);
            i += 4; // waktu kirim
            i += 2; // durasi
            int jumlahMuatan = 1;
            int jenisPanjangMuatanBanyak = 0;
            if (banyakMuatan) {
                int bm = b[i++] & 0xFF;
                jumlahMuatan = bm & 0x3F;
                jenisPanjangMuatanBanyak = (bm >> 6) & 3;
            }
            long batasPaket = paket + (panjangPaket > 0
                    ? Math.min(panjangPaket, ukuranPaket) : ukuranPaket)
                    - padding;
            for (int m = 0; m < jumlahMuatan && paket + i < batasPaket; m++) {
                int nomorAliran = b[i++] & 0x7F;
                boolean kunci = (b[i - 1] & 0x80) != 0;
                long nomorMedia = bacaJenis(b, i, jenisNomorMedia);
                i += panjangJenis(jenisNomorMedia);
                long offset = bacaJenis(b, i, jenisOffset);
                i += panjangJenis(jenisOffset);
                // Panjang data replikasi (jenis dari bendera sifat).
                int panjangReplikasi = (int) bacaJenis(b, i,
                        jenisWaktuPresentasi);
                i += panjangJenis(jenisWaktuPresentasi);
                long waktuPresentasi = 0;
                long ukuranMedia = 0;
                if (offset == 0 && panjangReplikasi >= 8) {
                    ukuranMedia = MesinVideoWadah.u32le(b, i);
                    waktuPresentasi = MesinVideoWadah.u32le(b, i + 4);
                }
                i += panjangReplikasi;
                int panjangMuatan;
                if (banyakMuatan) {
                    panjangMuatan = (int) bacaJenis(b, i,
                            jenisPanjangMuatanBanyak);
                    i += panjangJenis(jenisPanjangMuatanBanyak);
                } else {
                    panjangMuatan = (int) (batasPaket - (paket + i));
                }
                long kunciKumpul = ((long) nomorAliran << 32)
                        | (nomorMedia & 0xFFFFFFFFL);
                PesAsf k = kumpul.get(kunciKumpul);
                if (k == null) {
                    k = new PesAsf();
                    kumpul.put(kunciKumpul, k);
                }
                if (offset == 0) {
                    k.waktuUs = waktuPresentasi * 1000;
                    k.kunci = kunci;
                    k.ukuranMedia = ukuranMedia;
                }
                tambahFragmenAsf(k, paket + i, panjangMuatan);
                i += panjangMuatan;
            }
        }
        List<Map.Entry<Long, PesAsf>> entri =
                new ArrayList<>(kumpul.entrySet());
        entri.sort((a, b) -> Long.compare(a.getValue().waktuUs,
                b.getValue().waktuUs));
        for (Map.Entry<Long, PesAsf> e : entri) {
            int nomorAliran = (int) (e.getKey() >> 32);
            PesAsf k = e.getValue();
            if (k.ukuran <= 0) continue;
            Sampel s = new Sampel(k.fragmen.get(0), k.ukuran,
                    k.waktuUs, k.kunci);
            s.fragmen = new long[k.fragmen.size()];
            for (int i = 0; i < s.fragmen.length; i++)
                s.fragmen[i] = k.fragmen.get(i);
            if (nomorAliran == nomorVideo) info.video.add(s);
            else if (nomorAliran == nomorAudio) info.audio.add(s);
        }
        info.video.sort((a, b) -> Long.compare(a.waktuUs, b.waktuUs));
        info.audio.sort((a, b) -> Long.compare(a.waktuUs, b.waktuUs));
        MesinVideoWadah.rapikanWaktu(info);
        return info;
    }

    private static final class PesAsf {
        final List<Long> fragmen = new ArrayList<>();
        int ukuran;
        long waktuUs;
        boolean kunci;
        long ukuranMedia;
    }

    private static void tambahFragmenAsf(PesAsf k, long offset, int ukuran) {
        if (ukuran <= 0) return;
        k.fragmen.add(offset);
        k.fragmen.add((long) ukuran);
        k.ukuran += ukuran;
    }

    private static int panjangJenis(int jenis) {
        return jenis == 1 ? 1 : jenis == 2 ? 2 : jenis == 3 ? 4 : 0;
    }

    private static long bacaJenis(byte[] b, int i, int jenis) {
        switch (jenis) {
            case 1: return b[i] & 0xFF;
            case 2: return MesinVideoWadah.u16le(b, i);
            case 3: return MesinVideoWadah.u32le(b, i);
            default: return 0;
        }
    }

    private static long u64le(byte[] d, int o) {
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (d[o + i] & 0xFF);
        return v;
    }
}
