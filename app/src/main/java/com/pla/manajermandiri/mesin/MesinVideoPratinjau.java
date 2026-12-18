package com.pla.manajermandiri.mesin;

import java.io.File;

/**
 * Pratinjau/bingkai video dekoder sendiri untuk wadah yang
 * tidak bisa dibuka MediaMetadataRetriever (AVI/FLV/TS/MPG/
 * WMV/RM/MOV): demuxer MesinVideoWadah + dekoder bingkai
 * tulisan sendiri per codec. Ber-DRM ditolak dengan sebutan
 * apa adanya. Codec yang belum ada dekodernya juga ditolak
 * jujur dengan nama codec-nya, bukan gambar kosong.
 */
public final class MesinVideoPratinjau {
    private MesinVideoPratinjau() {}

    /** True bila bingkai bisa didekode mesin sendiri. */
    public static boolean bisaSendiri(MesinVideoWadah.Info info) {
        if (info == null || info.berDrm || info.video.isEmpty())
            return false;
        String c = codec(info);
        // Hanya codec yang dekoder sendirinya sudah terbukti
        // lawan fixture; sisanya ditolak jujur di buatDekoder.
        if (c.startsWith("raw:"))
            return MesinRawVideo.ukuranCocok(info);
        return c.equals("mjpeg") || c.equals("jpeg")
                || c.equals("sorenson") || c.equals("rv10")
                || c.equals("rv20") || c.equals("rv30")
                || c.equals("rv40") || c.equals("vp6")
                || c.equals("vp6f") || c.equals("vp6a")
                || c.equals("wmv1") || c.equals("wmv2")
                || c.equals("divx3")
                || c.equals("mpeg1") || c.equals("mpeg2")
                || c.equals("mpeg4")
                || c.equals("prores") || c.equals("apcn")
                || c.equals("apch") || c.equals("apcs")
                || c.equals("apco") || c.equals("ap4h")
                || c.equals("ap4x");
    }

    static String codec(MesinVideoWadah.Info info) {
        String c = info.codecVideo == null ? ""
                : info.codecVideo.trim()
                        .toLowerCase(java.util.Locale.US);
        if (MesinRawVideo.dikenal(c)) return "raw:" + c;
        switch (c) {
            case "mjpg": case "jpeg": case "jpg": return "mjpeg";
            case "div3": case "div4": case "mp43": case "mpg3":
                return "divx3";
            case "divx": case "dx50": case "xvid": case "mp4v":
            case "fmp4": case "mp4s": case "m4s2": return "mpeg4";
            case "mpg1": case "mpeg": return "mpeg1";
            case "mpg2": return "mpeg2";
            case "flv1": return "sorenson";
            case "vp60": case "vp61": case "vp62": return "vp6";
            default: return c;
        }
    }

    /** Bingkai kunci pertama sebagai gambar ARGB. */
    public static MesinGambarFormat.Gambar bingkaiPertama(File berkas)
            throws Exception {
        MesinVideoWadah.Info info = MesinVideoWadah.baca(berkas);
        if (info == null)
            throw new Exception("wadah video tidak dikenal");
        return bingkaiPada(berkas, info, 0);
    }

    /** Bingkai pada waktuUs (didekode dari kunci terdekat). */
    public static MesinGambarFormat.Gambar bingkaiPada(File berkas,
            MesinVideoWadah.Info info, long waktuUs) throws Exception {
        if (info.berDrm)
            throw new Exception("video ber-DRM/terenkripsi, "
                    + "tidak bisa didekode");
        if (info.video.isEmpty())
            throw new Exception("tidak ada sampel video");
        String c = codec(info);
        // Sampel urutan dekode, waktuUs urutan tampil (B-frame
        // tampil sebelum P acuan mundurnya). Tujuan: sampel
        // tampil terakhir pada/sebelum waktuUs, atau yang
        // paling awal tampil bila waktu sebelum semuanya.
        int tujuan = -1;
        for (int i = 0; i < info.video.size(); i++) {
            MesinVideoWadah.Sampel s = info.video.get(i);
            if (s.waktuUs <= waktuUs && (tujuan < 0
                    || s.waktuUs >= info.video.get(tujuan).waktuUs))
                tujuan = i;
        }
        if (tujuan < 0) {
            tujuan = 0;
            for (int i = 1; i < info.video.size(); i++)
                if (info.video.get(i).waktuUs
                        < info.video.get(tujuan).waktuUs)
                    tujuan = i;
        }
        long waktuTujuan = info.video.get(tujuan).waktuUs;
        // Mulai dari kunci terakhir sebelum tujuan dalam
        // urutan dekode yang tampil tidak sesudah tujuan
        // (GOP terbuka: B sebelum I mulai dari kunci lama).
        int mulai = -1;
        for (int i = 0; i <= tujuan; i++) {
            MesinVideoWadah.Sampel s = info.video.get(i);
            if (s.kunci && s.waktuUs <= waktuTujuan) mulai = i;
        }
        if (mulai < 0)
            for (int i = 0; i <= tujuan; i++)
                if (info.video.get(i).kunci) { mulai = i; break; }
        if (mulai < 0) mulai = 0;
        // B GOP terbuka di antara kunci dan tujuan tampil
        // sebelum kunci itu dan butuh acuan dari GOP lama:
        // mundur ke kunci sebelumnya bila ada.
        boolean mundurLagi = true;
        while (mundurLagi) {
            mundurLagi = false;
            for (int i = mulai + 1; i <= tujuan; i++)
                if (info.video.get(i).waktuUs
                        < info.video.get(mulai).waktuUs) {
                    for (int j = mulai - 1; j >= 0; j--)
                        if (info.video.get(j).kunci) {
                            mulai = j;
                            mundurLagi = true;
                            break;
                        }
                    break;
                }
        }
        MesinVideoDekoder dekoder = buatDekoder(c, info);
        // Kumpulkan bingkai menurut waktu tampil. Dekoder yang
        // melaporkan waktu tampil sendiri (MPEG-4: waktu VOP)
        // menentukan urutan tampil B-frame/packed di AVI yang
        // waktu sampelnya urutan dekode; dekoder lain memakai
        // waktu sampel wadah seperti sebelumnya.
        MesinGambarFormat.Gambar hasil = null;
        MesinGambarFormat.Gambar hasilAwal = null;
        long tampilHasil = Long.MIN_VALUE;
        long tampilAwal = Long.MAX_VALUE;
        long geser = 0;
        boolean geserDikenal = false;
        int nonBlewat = 0;
        for (int i = mulai; i < info.video.size(); i++) {
            MesinVideoWadah.Sampel s = info.video.get(i);
            byte[] data = MesinVideoWadah.bacaSampel(berkas, s);
            if ((c.equals("rv20") || c.equals("rv30")
                    || c.equals("rv40"))
                    && "rm".equals(info.wadah))
                data = rakitPaketSlice(data, s);
            java.util.List<BingkaiTampil> daftar =
                    dekoder.dekodeTampil(data, s.kunci);
            boolean pakaiWaktuVop = false;
            for (BingkaiTampil bt : daftar) {
                if (bt.gambar == null) continue;
                long tampil;
                if (bt.waktuRelUs >= 0) {
                    pakaiWaktuVop = true;
                    if (!geserDikenal) {
                        geser = info.video.get(mulai).waktuUs
                                - bt.waktuRelUs;
                        geserDikenal = true;
                    }
                    tampil = bt.waktuRelUs + geser;
                } else {
                    tampil = s.waktuUs;
                }
                if (tampil <= waktuUs && tampil > tampilHasil) {
                    tampilHasil = tampil;
                    hasil = bt.gambar;
                }
                if (tampil < tampilAwal) {
                    tampilAwal = tampil;
                    hasilAwal = bt.gambar;
                }
                if (pakaiWaktuVop && bt.tipe != 2
                        && tampil > waktuUs)
                    nonBlewat++;
            }
            if (!pakaiWaktuVop && !geserDikenal) {
                if (i >= tujuan) break;
            } else if (nonBlewat >= 2 && hasil != null) {
                // Dua bingkai non-B sesudah waktu tujuan sudah
                // terdekode: semua B yang tampil sebelum
                // bingkai non-B pertama itu sudah lewat.
                break;
            }
        }
        if (hasil == null) hasil = hasilAwal;
        if (hasil == null)
            throw new Exception("bingkai codec " + info.codecVideo
                    + " tidak terdekode");
        return hasil;
    }

    /** Rakit fragmen RM menjadi paket slice Real: byte
     *  jumlah-1, per slice penanda 1 + offset LE, lalu data. */
    private static byte[] rakitPaketSlice(byte[] data,
            MesinVideoWadah.Sampel s) {
        int jumlah = s.fragmen == null ? 1 : s.fragmen.length / 2;
        if (jumlah <= 0 || jumlah > 255) return data;
        byte[] hasil = new byte[1 + 8 * jumlah + data.length];
        hasil[0] = (byte) (jumlah - 1);
        int offset = 0;
        for (int i = 0; i < jumlah; i++) {
            int p = 1 + i * 8;
            hasil[p] = 1;
            hasil[p + 4] = (byte) offset;
            hasil[p + 5] = (byte) (offset >> 8);
            hasil[p + 6] = (byte) (offset >> 16);
            hasil[p + 7] = (byte) (offset >> 24);
            offset += s.fragmen == null ? data.length
                    : (int) s.fragmen[i * 2 + 1];
        }
        System.arraycopy(data, 0, hasil, 1 + 8 * jumlah,
                data.length);
        return hasil;
    }

    private static MesinVideoDekoder buatDekoder(String c,
            MesinVideoWadah.Info info) throws Exception {
        if (c.startsWith("raw:"))
            return new MesinRawVideo(c.substring(4), info);
        switch (c) {
            case "mjpeg":
                return (data, kunci) -> MesinJpeg.dekode(data);
            case "prores": case "apcn": case "apch": case "apcs":
            case "apco": case "ap4h": case "ap4x":
                return new MesinProres();
            case "mpeg1": case "mpeg2":
                return new MesinMpeg(info.lebar, info.tinggi);
            case "sorenson":
                return new MesinSorenson(info.lebar, info.tinggi);
            case "wmv1": case "wmv2": case "divx3":
                return new MesinWmv(c, info.lebar, info.tinggi,
                        info.configVideo);
            case "mpeg4":
                return new MesinMpeg4(info.lebar, info.tinggi,
                        info.configVideo);
            case "rv10": case "rv20":
                return new MesinRealVideo(c, info.lebar, info.tinggi,
                        info.configVideo);
            case "vp6": case "vp6f": case "vp6a": {
                MesinVp6 vp6 = new MesinVp6(info.lebar, info.tinggi,
                        c.equals("vp6"), c.equals("vp6a"));
                if (info.configVideo != null
                        && info.configVideo.length == 1) {
                    vp6.potongLebar =
                            (info.configVideo[0] & 0xFF) >> 4;
                    vp6.potongTinggi = info.configVideo[0] & 0x0F;
                }
                return vp6;
            }
            case "rv30": case "rv40":
                return new MesinRv34(c.equals("rv30"), info.lebar,
                        info.tinggi, info.configVideo);
            default:
                throw new Exception("codec video " + info.codecVideo
                        + " belum ada dekoder sendiri");
        }
    }

}

/** Satu bingkai terdekode beserta waktu tampil relatif
 *  (mikrodetik, -1 bila dekoder tidak melaporkannya) dan
 *  tipe bingkai (2 = B, lain = acuan, -1 tidak dikenal). */
final class BingkaiTampil {
    final MesinGambarFormat.Gambar gambar;
    final long waktuRelUs;
    final int tipe;
    BingkaiTampil(MesinGambarFormat.Gambar g, long w, int t) {
        gambar = g; waktuRelUs = w; tipe = t;
    }
}

/** Dekoder bingkai berurutan satu codec. */
interface MesinVideoDekoder {
    MesinGambarFormat.Gambar dekode(byte[] data, boolean kunci)
            throws Exception;

    /** Semua bingkai dari satu sampel (packed bisa dua). */
    default java.util.List<BingkaiTampil> dekodeTampil(
            byte[] data, boolean kunci) throws Exception {
        java.util.List<BingkaiTampil> hasil =
                new java.util.ArrayList<>();
        MesinGambarFormat.Gambar g = dekode(data, kunci);
        if (g != null) hasil.add(new BingkaiTampil(g, -1, -1));
        return hasil;
    }
}
