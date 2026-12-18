package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

/** Demuxer MKV/WebM (EBML) tulisan sendiri. */
final class MesinVideoWadahMkv {
    private MesinVideoWadahMkv() {}

    static final class Ebml {
        long id;
        long mulaiData;
        long ukuran; // -1 = tak diketahui
    }

    static Ebml bacaEbml(RandomAccessFile raf, long p) throws Exception {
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

    static long ebmlUint(RandomAccessFile raf, Ebml e) throws Exception {
        byte[] b = MesinVideoWadah.baca(raf, e.mulaiData,
                (int) Math.min(e.ukuran, 8));
        long v = 0;
        for (byte x : b) v = (v << 8) | (x & 0xFF);
        return v;
    }

    static double ebmlFloat(RandomAccessFile raf, Ebml e)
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

    static String ebmlTeks(RandomAccessFile raf, Ebml e)
            throws Exception {
        return new String(MesinVideoWadah.baca(raf, e.mulaiData,
                (int) Math.min(e.ukuran, 256)), StandardCharsets.UTF_8);
    }

    static final class TrekMkv {
        int nomor, jenis; // 1 video, 2 audio
        String codec = "";
        byte[] privat;
        int lebar, tinggi, kanal;
        double lajuSampel;
        long durasiBawaanNs;
    }

    static MesinVideoWadah.Info bacaMkv(RandomAccessFile raf) throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
        info.wadah = "mkv";
        long panjang = raf.length();
        long skalaCapWaktu = 1000000; // ns
        double durasiUnit = 0;
        Map<Integer, TrekMkv> trek = new HashMap<>();
        int nomorVideo = -1, nomorAudio = -1;
        // Jelajah tingkat atas Segment: MesinVideoWadah.Info, Tracks, Cluster.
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
            if (e.id == 0x1549A966L) { // MesinVideoWadah.Info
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

    static String mimeCodecMkv(String codec, boolean video) {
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

    static TrekMkv bacaTrekMkv(RandomAccessFile raf, Ebml entri)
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

    static void bacaClusterMkv(RandomAccessFile raf, long mulai,
            long akhir, long skala, int nomorVideo, int nomorAudio,
            MesinVideoWadah.Info info) throws Exception {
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

    static void bacaBlokMkv(RandomAccessFile raf, long mulai,
            long akhir, long capCluster, long skala, int nomorVideo,
            int nomorAudio, MesinVideoWadah.Info info) throws Exception {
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
            MesinVideoWadah.Sampel s = new MesinVideoWadah.Sampel(b[0], (int) b[1], waktuUs, kunci);
            if (nomor == nomorVideo) info.video.add(s);
            else if (nomor == nomorAudio) info.audio.add(s);
        }
    }

    static long bacaVintMkv(RandomAccessFile raf, long dasar,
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
}
