package com.pla.manajermandiri.mesin;

import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/** Pemisahan sampel MPEG-PS tulisan sendiri. */
final class MesinVideoWadahPsSampel {
    private MesinVideoWadahPsSampel() {}

    static void pisahSampelAudio(RandomAccessFile raf, MesinVideoWadah.Info info)
            throws Exception {
        if (info.audio.isEmpty()) return;
        // Gabung semua PES jadi satu aliran virtual: bingkai audio
        // bisa terpotong di batas PES.
        MesinVideoWadah.Sampel gabungan = gabungSampel(info.audio);
        byte[] data = bacaSampelDariRaf(raf, gabungan);
        boolean adts = !"mp3".equals(info.codecAudio)
                && data.length >= 7 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xF6) == 0xF0;
        boolean mp3 = !adts && data.length >= 4
                && (data[0] & 0xFF) == 0xFF && (data[1] & 0xE0) == 0xE0;
        if (!adts && !mp3) return;
        List<int[]> bingkai = new ArrayList<>();
        int i = 0;
        if (adts) {
            info.codecAudio = "aac";
            info.mimeAudio = "audio/mp4a-latm";
            int profil = ((data[2] >> 6) & 3) + 1;
            int idxLaju = (data[2] >> 2) & 0x0F;
            int kanal = ((data[2] & 1) << 2) | ((data[3] >> 6) & 3);
            int[] laju = {96000, 88200, 64000, 48000, 44100, 32000,
                    24000, 22050, 16000, 12000, 11025, 8000, 7350};
            if (idxLaju < laju.length) info.sampleRate = laju[idxLaju];
            if (kanal > 0) info.kanal = kanal == 7 ? 8 : kanal;
            info.configAudio = new byte[]{
                    (byte) ((profil << 3) | (idxLaju >> 1)),
                    (byte) (((idxLaju & 1) << 7) | (kanal << 3))};
            while (i + 7 <= data.length) {
                if ((data[i] & 0xFF) != 0xFF
                        || (data[i + 1] & 0xF6) != 0xF0) break;
                int panjang = ((data[i + 3] & 3) << 11)
                        | ((data[i + 4] & 0xFF) << 3)
                        | ((data[i + 5] >> 5) & 7);
                int kepala = (data[i + 1] & 1) != 0 ? 7 : 9;
                if (panjang <= kepala || i + panjang > data.length) break;
                bingkai.add(new int[]{i + kepala, panjang - kepala});
                i += panjang;
            }
        } else {
            while (i + 4 <= data.length) {
                int[] keterangan = keteranganBingkaiMp3(data, i);
                if (keterangan == null) break;
                if (info.sampleRate == 0) {
                    info.sampleRate = keterangan[1];
                    info.kanal = keterangan[2];
                }
                if (i + keterangan[0] > data.length) break;
                bingkai.add(new int[]{i, keterangan[0]});
                i += keterangan[0];
            }
        }
        if (bingkai.isEmpty()) return;
        long durasiBingkaiUs = info.sampleRate > 0
                ? 1024L * 1000000 / info.sampleRate : 0;
        // Bingkai MP3 Layer I 384 sampel, Layer II/III 1152.
        if (mp3 && info.sampleRate > 0)
            durasiBingkaiUs = 1152L * 1000000 / info.sampleRate;
        List<MesinVideoWadah.Sampel> hasil = new ArrayList<>();
        for (int k = 0; k < bingkai.size(); k++)
            hasil.add(potongSampel(gabungan, bingkai.get(k)[0],
                    bingkai.get(k)[1],
                    gabungan.waktuUs + k * durasiBingkaiUs));
        info.audio.clear();
        info.audio.addAll(hasil);
    }

    /** Satu sampel virtual dari banyak sampel (fragmen digabung). */
    static MesinVideoWadah.Sampel gabungSampel(List<MesinVideoWadah.Sampel> daftar) {
        List<Long> fragmen = new ArrayList<>();
        int ukuran = 0;
        for (MesinVideoWadah.Sampel s : daftar) {
            if (s.fragmen == null) {
                fragmen.add(s.offset);
                fragmen.add((long) s.ukuran);
            } else {
                for (long f : s.fragmen) fragmen.add(f);
            }
            ukuran += s.ukuran;
        }
        MesinVideoWadah.Sampel g = new MesinVideoWadah.Sampel(fragmen.isEmpty() ? 0 : fragmen.get(0),
                ukuran, daftar.isEmpty() ? 0 : daftar.get(0).waktuUs, true);
        g.fragmen = new long[fragmen.size()];
        for (int i = 0; i < g.fragmen.length; i++) g.fragmen[i] = fragmen.get(i);
        return g;
    }

    static byte[] bacaSampelDariRaf(RandomAccessFile raf, MesinVideoWadah.Sampel s)
            throws Exception {
        byte[] hasil = new byte[s.ukuran];
        if (s.fragmen == null) {
            raf.seek(s.offset);
            raf.readFully(hasil);
        } else {
            int p = 0;
            for (int i = 0; i + 1 < s.fragmen.length; i += 2) {
                raf.seek(s.fragmen[i]);
                int n = (int) s.fragmen[i + 1];
                raf.readFully(hasil, p, n);
                p += n;
            }
        }
        return hasil;
    }

    /**
     * Video MPEG-1/2 dan MPEG-4 Part 2 di PS/TS: satu PES memuat
     * banyak gambar. Pecah per kode awal gambar (00 00 01 00) /
     * VOP (00 00 01 B6); kepala urutan/GOP ikut gambar berikutnya.
     */
    static void pisahSampelVideoMpeg(RandomAccessFile raf, MesinVideoWadah.Info info)
            throws Exception {
        if (info.video.isEmpty()) return;
        boolean mpeg2 = "video/mpeg2".equals(info.mimeVideo);
        boolean mpeg4 = "video/mp4v-es".equals(info.mimeVideo);
        if (!mpeg2 && !mpeg4) return;
        MesinVideoWadah.Sampel gabungan = gabungSampel(info.video);
        byte[] data = bacaSampelDariRaf(raf, gabungan);
        List<Integer> awalGambar = new ArrayList<>();
        for (int i = 0; i + 4 <= data.length; i++) {
            if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1) {
                int id = data[i + 3] & 0xFF;
                if ((mpeg2 && id == 0x00) || (mpeg4 && id == 0xB6))
                    awalGambar.add(i);
            }
        }
        if (awalGambar.isEmpty()) return;
        // FPS dari kepala urutan; codec MPEG-1 bila tanpa ekstensi urutan.
        boolean adaEkstensiUrutan = false;
        for (int i = 0; i + 8 <= data.length; i++) {
            if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1
                    && (data[i + 3] & 0xFF) == 0xB3 && info.fps == 0) {
                int[] fpsTabel = {0, 24000, 24000, 25000, 30000,
                        30000, 50000, 60000, 60000};
                int kodeFps = data[i + 7] & 0x0F;
                if (kodeFps < fpsTabel.length && fpsTabel[kodeFps] > 0)
                    info.fps = fpsTabel[kodeFps] / 1000.0
                            * (kodeFps == 1 || kodeFps == 4
                                    || kodeFps == 7 ? 1000.0 / 1001 : 1);
            }
            if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1
                    && (data[i + 3] & 0xFF) == 0xB5
                    && ((data[i + 4] >> 4) & 0xF) == 1)
                adaEkstensiUrutan = true;
        }
        if (mpeg2 && !adaEkstensiUrutan) info.codecVideo = "mpeg1";
        List<MesinVideoWadah.Sampel> hasil = new ArrayList<>();
        long durasiUs = info.fps > 0 ? (long) (1000000 / info.fps) : 40000;
        // Batas sampel: kepala urutan/GOP/ekstensi yang mendahului
        // gambar ikut sampel gambar itu, supaya lompat ke gambar
        // kunci tetap membawa keterangan urutannya.
        int[] batas = new int[awalGambar.size()];
        for (int k = 0; k < awalGambar.size(); k++) {
            int b = awalGambar.get(k);
            if (k > 0) {
                int p = awalGambar.get(k - 1) + 4;
                int calon = b;
                while (p + 4 <= b) {
                    if (data[p] == 0 && data[p + 1] == 0
                            && data[p + 2] == 1) {
                        int id = data[p + 3] & 0xFF;
                        if (id == 0xB3 || id == 0xB5 || id == 0xB8
                                || id == 0xB2) {
                            if (calon == b) calon = p;
                        } else if (id >= 1 && id <= 0xAF) {
                            calon = b; // irisan gambar sebelumnya
                        }
                        p += 4;
                    } else p++;
                }
                b = calon;
            }
            batas[k] = k == 0 ? 0 : b;
        }
        // Waktu tampil dari temporal_reference: sampel tetap
        // urutan dekode (I/P sebelum B), waktuUs urutan tampil.
        // Basis GOP maju sebesar tref terbesar GOP sebelumnya
        // +1 tiap gambar I baru (GOP terbuka: I tref 2, B
        // tref 0/1 tampil sebelum I itu).
        long basisTampil = 0;
        int trefMaksGop = -1;
        for (int k = 0; k < awalGambar.size(); k++) {
            int mulai = batas[k];
            int akhir = k + 1 < awalGambar.size()
                    ? batas[k + 1] : data.length;
            int awal = awalGambar.get(k);
            long tampil = k;
            boolean kunci = true;
            if (mpeg2 && awal + 5 < data.length) {
                int tref = ((data[awal + 4] & 0xFF) << 2)
                        | ((data[awal + 5] >> 6) & 3);
                int tipe = (data[awal + 5] >> 3) & 7;
                kunci = tipe == 1;
                if (tipe == 1 && trefMaksGop >= 0
                        && tref <= trefMaksGop) {
                    basisTampil += trefMaksGop + 1;
                    trefMaksGop = -1;
                }
                tampil = basisTampil + tref;
                if (tref > trefMaksGop) trefMaksGop = tref;
            }
            MesinVideoWadah.Sampel s = potongSampel(gabungan,
                    mulai, akhir - mulai,
                    gabungan.waktuUs + tampil * durasiUs);
            s.kunci = kunci;
            hasil.add(s);
        }
        info.video.clear();
        info.video.addAll(hasil);
    }

    /** Sub-sampel dari rentang byte sampel asal (fragmen dipotong). */
    static MesinVideoWadah.Sampel potongSampel(MesinVideoWadah.Sampel asal, int mulai, int panjang,
                                       long waktuUs) {
        MesinVideoWadah.Sampel s = new MesinVideoWadah.Sampel(asal.offset + mulai, panjang, waktuUs, true);
        if (asal.fragmen == null) return s;
        List<Long> fragmen = new ArrayList<>();
        int posisi = 0;
        int akhir = mulai + panjang;
        for (int i = 0; i + 1 < asal.fragmen.length; i += 2) {
            long offset = asal.fragmen[i];
            int ukuran = (int) asal.fragmen[i + 1];
            int tumpangMulai = Math.max(mulai, posisi);
            int tumpangAkhir = Math.min(akhir, posisi + ukuran);
            if (tumpangAkhir > tumpangMulai) {
                fragmen.add(offset + (tumpangMulai - posisi));
                fragmen.add((long) (tumpangAkhir - tumpangMulai));
            }
            posisi += ukuran;
        }
        s.fragmen = new long[fragmen.size()];
        for (int i = 0; i < s.fragmen.length; i++)
            s.fragmen[i] = fragmen.get(i);
        if (!fragmen.isEmpty()) s.offset = fragmen.get(0);
        return s;
    }

    /** [panjang bingkai, sampleRate, kanal] kepala MP3, null bila bukan. */
    static int[] keteranganBingkaiMp3(byte[] d, int o) {
        if (o + 4 > d.length || (d[o] & 0xFF) != 0xFF
                || (d[o + 1] & 0xE0) != 0xE0) return null;
        int versi = (d[o + 1] >> 3) & 3; // 3=MPEG1, 2=MPEG2, 0=MPEG2.5
        int lapisan = (d[o + 1] >> 1) & 3; // 1=Layer III, 2=II, 3=I
        if (versi == 1 || lapisan == 0) return null;
        int idxBitrate = (d[o + 2] >> 4) & 0x0F;
        int idxLaju = (d[o + 2] >> 2) & 3;
        int padding = (d[o + 2] >> 1) & 1;
        if (idxBitrate == 0 || idxBitrate == 15 || idxLaju == 3)
            return null;
        int[] lajuDasar = {44100, 48000, 32000};
        int laju = lajuDasar[idxLaju];
        if (versi == 2) laju /= 2;
        else if (versi == 0) laju /= 4;
        int[][] bitrate = {
            // Layer I, II, III untuk MPEG1
            {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384,
                    416, 448},
            {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256,
                    320, 384},
            {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224,
                    256, 320}};
        int[][] bitrateRendah = {
            {0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192,
                    224, 256},
            {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144,
                    160},
            {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144,
                    160}};
        int kbps = versi == 3
                ? bitrate[3 - lapisan][idxBitrate]
                : (lapisan == 3 ? bitrateRendah[0][idxBitrate]
                        : bitrateRendah[1][idxBitrate]);
        if (kbps == 0) return null;
        int panjang;
        if (lapisan == 3) { // Layer I
            panjang = (12 * kbps * 1000 / laju + padding) * 4;
        } else if (lapisan == 1 && versi != 3) { // Layer III MPEG2/2.5
            panjang = 72 * kbps * 1000 / laju + padding;
        } else {
            panjang = 144 * kbps * 1000 / laju + padding;
        }
        int kanal = ((d[o + 3] >> 6) & 3) == 3 ? 1 : 2;
        return new int[]{panjang, laju, kanal};
    }

    /**
     * Akhir PES MPEG-PS berpanjang 0 (umum untuk video): awal kode
     * paket/program berikutnya (pack, system, padding, PES audio/
     * video/private, akhir program). Kode awal gambar MPEG
     * (0x00-0xB8) di dalam muatan tidak dianggap batas.
     */
    static long cariAwalPaketPs(RandomAccessFile raf, long mulai,
                                        long panjang) throws Exception {
        byte[] buf = new byte[65536];
        long p = mulai;
        int nolBeruntun = 0;
        while (p < panjang) {
            raf.seek(p);
            int n = raf.read(buf, 0, (int) Math.min(buf.length, panjang - p));
            if (n <= 0) break;
            for (int i = 0; i < n; i++) {
                int b = buf[i] & 0xFF;
                if (b == 0) { nolBeruntun++; continue; }
                if (b == 1 && nolBeruntun >= 2 && i + 1 < n) {
                    int id = buf[i + 1] & 0xFF;
                    if (id == 0xBA || id == 0xBB || id == 0xBC
                            || id == 0xBD || id == 0xBE || id == 0xBF
                            || id == 0xB9 || (id >= 0xC0 && id <= 0xEF))
                        return p + i - 2;
                }
                nolBeruntun = 0;
            }
            p += n;
        }
        return panjang;
    }
}
