package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Demuxer RealMedia (.rm/.rmvb) tulisan sendiri: chunk .RMF,
 * PROP, MDPR (keterangan aliran + data khusus codec), DATA
 * (paket per aliran). Sampel video RV10/RV20/RV30/RV40 dicatat
 * apa adanya untuk dekoder sendiri; ber-DRM (enkripsi) ditandai
 * lewat codecVideo berawalan "drm:" agar pemanggil jujur.
 */
final class MesinVideoRm {
    private MesinVideoRm() {}

    static MesinVideoWadah.Info baca(RandomAccessFile raf) throws Exception {
        MesinVideoWadah.Info info = new MesinVideoWadah.Info();
        info.wadah = "rm";
        long panjang = raf.length();
        Map<Integer, Boolean> aliranVideo = new HashMap<>();
        Map<Integer, Boolean> aliranAudio = new HashMap<>();
        long p = 0;
        while (p + 8 <= panjang) {
            byte[] kepala = MesinVideoWadah.baca(raf, p, 8);
            String id = new String(kepala, 0, 4, StandardCharsets.US_ASCII);
            long ukuran = MesinVideoWadah.u32be(kepala, 4);
            if (ukuran < 8) break;
            if (id.equals("MDPR")) {
                bacaMdpr(raf, p, ukuran, info, aliranVideo, aliranAudio);
            } else if (id.equals("PROP")) {
                byte[] isi = MesinVideoWadah.baca(raf, p + 8,
                        (int) Math.min(ukuran - 8, 64));
                // Durasi ms di offset 32 isi PROP (sesudah laju dll).
                if (isi.length >= 36) {
                    long durasiMs = MesinVideoWadah.u32be(isi, 32);
                    if (durasiMs > 0) info.durasiUs = durasiMs * 1000;
                }
            } else if (id.equals("DATA")) {
                bacaData(raf, p, ukuran, info, aliranVideo, aliranAudio);
            }
            p += ukuran;
        }
        if (info.video.isEmpty() && info.audio.isEmpty()) return null;
        MesinVideoWadah.rapikanWaktu(info);
        return info;
    }

    private static void bacaMdpr(RandomAccessFile raf, long p, long ukuran,
            MesinVideoWadah.Info info, Map<Integer, Boolean> aliranVideo,
            Map<Integer, Boolean> aliranAudio) throws Exception {
        byte[] isi = MesinVideoWadah.baca(raf, p + 8,
                (int) Math.min(ukuran - 8, 65536));
        if (isi.length < 34) return;
        int nomorAliran = MesinVideoWadah.u16be(isi, 2);
        int i = 32;
        // Nama aliran (byte panjang + teks), mime, data khusus.
        if (i >= isi.length) return;
        int panjangNama = isi[i++] & 0xFF;
        i += panjangNama;
        if (i >= isi.length) return;
        int panjangMime = isi[i++] & 0xFF;
        String mime = new String(isi, i,
                Math.min(panjangMime, isi.length - i),
                StandardCharsets.US_ASCII);
        i += panjangMime;
        if (i + 4 > isi.length) return;
        long panjangKhusus = MesinVideoWadah.u32be(isi, i);
        i += 4;
        int khususMulai = i;
        int khususPanjang = (int) Math.min(panjangKhusus,
                isi.length - khususMulai);
        if (mime.contains("realvideo") && khususPanjang >= 26) {
            aliranVideo.put(nomorAliran, true);
            // VIDO + fourcc + lebar/tinggi u16 + fps u16 (x256?)...
            String fourcc = new String(isi, khususMulai + 8, 4,
                    StandardCharsets.US_ASCII);
            info.codecVideo = fourcc.toLowerCase(java.util.Locale.US);
            info.lebar = MesinVideoWadah.u16be(isi, khususMulai + 12);
            info.tinggi = MesinVideoWadah.u16be(isi, khususMulai + 14);
            int fpsMentah = MesinVideoWadah.u16be(isi, khususMulai + 16);
            if (fpsMentah > 0) info.fps = fpsMentah;
            info.configVideo = java.util.Arrays.copyOfRange(isi,
                    khususMulai, khususMulai + khususPanjang);
        } else if (mime.contains("realaudio") && khususPanjang >= 4) {
            aliranAudio.put(nomorAliran, true);
            String fourcc = new String(isi, khususMulai, 4,
                    StandardCharsets.US_ASCII);
            info.codecAudio = fourcc.toLowerCase(java.util.Locale.US);
            if (khususPanjang >= 48) {
                info.sampleRate = MesinVideoWadah.u16be(isi,
                        khususMulai + 44);
                info.kanal = MesinVideoWadah.u16be(isi, khususMulai + 46);
            }
            info.configAudio = java.util.Arrays.copyOfRange(isi,
                    khususMulai, khususMulai + khususPanjang);
        }
    }

    private static void bacaData(RandomAccessFile raf, long p, long ukuran,
            MesinVideoWadah.Info info, Map<Integer, Boolean> aliranVideo,
            Map<Integer, Boolean> aliranAudio) throws Exception {
        // Kepala DATA: ukuran, versi u16, jumlah paket u32, berikut u32.
        long q = p + 8 + 2 + 4 + 4;
        int picTerakhir = -1;
        boolean sedangRakit = false;
        long akhir = Math.min(p + ukuran, raf.length());
        while (q + 12 <= akhir) {
            byte[] kepala = MesinVideoWadah.baca(raf, q, 12);
            int versi = MesinVideoWadah.u16be(kepala, 0);
            int panjangPaket = MesinVideoWadah.u16be(kepala, 2);
            int nomorAliran = MesinVideoWadah.u16be(kepala, 4);
            long capWaktuMs = MesinVideoWadah.u32be(kepala, 6);
            int bendera = kepala[11] & 0xFF;
            if (panjangPaket < 12 || q + panjangPaket > akhir + 12) break;
            long dataMulai = q + 12;
            int dataPanjang = panjangPaket - 12;
            boolean kunci = (bendera & 2) != 0;
            boolean video = aliranVideo.containsKey(nomorAliran)
                    || info.video.isEmpty()
                    && !aliranAudio.containsKey(nomorAliran);
            if (video && dataPanjang > 1) {
              // Satu paket RM bisa memuat beberapa bingkai
              // (tipe 3) berurutan; ulangi sampai habis.
              int geser = 0;
              while (dataPanjang - geser > 1) {
                long capFragmenMs = capWaktuMs;
                boolean kunciFragmen = kunci;
                // Kepala fragmen RM: hdr (tipe 2 bit atas),
                // seq kecuali tipe 3, lalu len2/pos (get_num)
                // + pic_num kecuali tipe 1 (bingkai utuh).
                byte[] hv = MesinVideoWadah.baca(raf,
                        dataMulai + geser,
                        Math.min(11, dataPanjang - geser));
                int tipe = (hv[0] & 0xFF) >> 6;
                int posKepala = 1, seq = 0, pic = -1;
                long len2 = 0, posFrag = 0;
                if (tipe != 3 && posKepala < hv.length)
                    seq = hv[posKepala++] & 0xFF;
                if (tipe != 1) {
                    int[] hasil = new int[2];
                    len2 = getNum(hv, posKepala, hasil);
                    posKepala = hasil[0];
                    posFrag = getNum(hv, posKepala, hasil);
                    posKepala = hasil[0];
                    if (posKepala < hv.length)
                        pic = hv[posKepala++] & 0xFF;
                }
                kunciFragmen = kunciFragmen || (seq & 0x80) != 0;
                long isiMulai = dataMulai + geser + posKepala;
                int isiPanjang = dataPanjang - geser - posKepala;
                if ((tipe & 1) != 0) {
                    // Bingkai utuh / bagian paket: satu slice.
                    if (tipe == 3) {
                        isiPanjang = (int) Math.min(isiPanjang, len2);
                        capFragmenMs = posFrag;
                    }
                    info.video.add(new MesinVideoWadah.Sampel(
                            isiMulai, isiPanjang,
                            capFragmenMs * 1000, kunciFragmen));
                    sedangRakit = false;
                    picTerakhir = pic;
                } else {
                    // Slice: tipe 2 = slice terakhir.
                    if (tipe == 2)
                        isiPanjang = (int) Math.min(isiPanjang,
                                posFrag);
                    boolean baru = !sedangRakit
                            || (seq & 0x7F) == 1
                            || pic != picTerakhir
                            || info.video.isEmpty();
                    if (baru) {
                        info.video.add(new MesinVideoWadah.Sampel(
                                isiMulai, isiPanjang,
                                capFragmenMs * 1000, kunciFragmen));
                    } else {
                        MesinVideoWadah.Sampel lama = info.video
                                .get(info.video.size() - 1);
                        long[] frag = lama.fragmen == null
                                ? new long[]{lama.offset, lama.ukuran}
                                : lama.fragmen;
                        long[] fragBaru = java.util.Arrays.copyOf(
                                frag, frag.length + 2);
                        fragBaru[frag.length] = isiMulai;
                        fragBaru[frag.length + 1] = isiPanjang;
                        lama.fragmen = fragBaru;
                        lama.ukuran += isiPanjang;
                        lama.kunci = lama.kunci || kunciFragmen;
                    }
                    sedangRakit = tipe != 2;
                    picTerakhir = pic;
                }
                geser += posKepala + isiPanjang;
                if (isiPanjang <= 0) break;
              }
                q += panjangPaket;
                if (versi > 1) break;
                continue;
            }
            MesinVideoWadah.Sampel sampel = new MesinVideoWadah.Sampel(
                    dataMulai, dataPanjang, capWaktuMs * 1000, kunci);
            if (aliranVideo.containsKey(nomorAliran)) {
                info.video.add(sampel);
            } else if (aliranAudio.containsKey(nomorAliran)) {
                info.audio.add(sampel);
            } else if (info.video.isEmpty()) {
                info.video.add(sampel);
            }
            q += panjangPaket;
            if (versi > 1) break;
        }
    }

    /** get_num RM: u16 & 0x7FFF; >=0x4000 nilai-0x4000,
     *  selain itu (nilai<<16)|u16 berikutnya. hasil[0]=pos baru. */
    private static long getNum(byte[] hv, int pos, int[] hasil) {
        if (pos + 2 > hv.length) { hasil[0] = pos; return 0; }
        int n = MesinVideoWadah.u16be(hv, pos) & 0x7FFF;
        pos += 2;
        if (n >= 0x4000) { hasil[0] = pos; return n - 0x4000; }
        if (pos + 2 > hv.length) { hasil[0] = pos; return n; }
        long v = ((long) n << 16) | MesinVideoWadah.u16be(hv, pos);
        hasil[0] = pos + 2;
        return v;
    }
}
