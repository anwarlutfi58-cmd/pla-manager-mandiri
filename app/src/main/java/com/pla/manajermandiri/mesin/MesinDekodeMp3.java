package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Dekoder MPEG Audio tulisan sendiri: Layer III MPEG-1 dan
 * MPEG-2/2.5 (LSF), Layer I/II lewat MesinDekodeMpeg12, untuk
 * MP3/MP2/MP1 di wadah lain (MMF Awa, OMA, ASF, WAV) dan
 * cadangan berkas lepas. Huffman semua tabel B.7 yang dipakai
 * spesifikasi (tabel 4 dan 14 memang tidak dipakai).
 */
final class MesinDekodeMp3 extends MesinDekodeMp3Lsf {
    private MesinDekodeMp3() {}

    // Bitrate per indeks: [MPEG-1 / LSF][Layer I/II/III].
    private static final int[][][] KBPS = {
            {{0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352,
                    384, 416, 448},
             {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224,
                    256, 320, 384},
             {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192,
                    224, 256, 320}},
            {{0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176,
                    192, 224, 256},
             {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128,
                    144, 160},
             {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128,
                    144, 160}}};
    private static final int[][] LAJU = {
            {44100, 48000, 32000}, {22050, 24000, 16000},
            {11025, 12000, 8000}};
    private static final int[][] SLEN = {{0, 0}, {0, 1}, {0, 2}, {0, 3},
            {3, 0}, {1, 1}, {1, 2}, {1, 3}, {2, 1}, {2, 2}, {2, 3},
            {3, 1}, {3, 2}, {3, 3}, {4, 2}, {4, 3}};
    private static final int[] PRETAB = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            1, 1, 1, 1, 2, 2, 3, 3, 3, 2, 0};
    // Batas band scalefactor pendek (13 batas, 12 band), urutan fs
    // sama dengan BATAS_BAND panjang.
    static final int[][] BATAS_PENDEK = {
            {0, 4, 8, 12, 16, 22, 30, 40, 52, 66, 84, 106, 136, 192},
            {0, 4, 8, 12, 16, 22, 28, 38, 50, 64, 80, 100, 126, 192},
            {0, 4, 8, 12, 16, 22, 30, 40, 52, 66, 84, 106, 136, 192}};


    // Peta balik Huffman: (panjang<<20)|kode -> x*16+y.
    private static final Map<Integer, Map<Integer, Integer>>
            PETA = new HashMap<>();

    private static Map<Integer, Integer> petaTabel(int tabel)
            throws IOException {
        if (tabel == 4 || tabel == 14)
            throw new IOException("MP3 ini mengaku memakai tabel "
                    + "Huffman " + tabel + " yang menurut "
                    + "spesifikasi MPEG memang tidak dipakai");
        Map<Integer, Integer> peta = PETA.get(tabel);
        if (peta != null) return peta;
        peta = new HashMap<>();
        int[] huff = tabelHuffman(tabel);
        for (int xy = 0; xy < 256; xy++) {
            int v = huff[xy];
            if (v < 0) continue;
            peta.put(((v & 31) << 20) | (v >> 5), xy);
        }
        PETA.put(tabel, peta);
        return peta;
    }

    static MesinDekodePcm.Hasil dekode(byte[] b, String wadah)
            throws IOException {
        int pos = 0;
        if (MesinDekodePcm.teks(b, 0, "ID3") && b.length >= 10)
            pos = 10 + ((b[6] & 127) << 21 | (b[7] & 127) << 14
                    | (b[8] & 127) << 7 | (b[9] & 127));
        ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        MesinDekodeMp3Sintesis.Sintesis[] sintesis = {
                new MesinDekodeMp3Sintesis.Sintesis(),
                new MesinDekodeMp3Sintesis.Sintesis()};
        double[][] tumpang = new double[2][32 * 18];
        int fs = 0, kanal = 0;
        String namaCodec = "MP3";
        // Reservoir bit: byte data utama frame-frame sebelumnya.
        byte[] reservoir = new byte[4096];
        int reservoirIsi = 0;
        int frameBunyi = 0;
        while (pos + 4 <= b.length) {
            if ((b[pos] & 0xFF) != 0xFF || (b[pos + 1] & 0xE0) != 0xE0) {
                pos++;
                continue;
            }
            int versi = (b[pos + 1] >> 3) & 3;
            int layer = (b[pos + 1] >> 1) & 3;
            boolean crc = (b[pos + 1] & 1) == 0;
            int idxBr = (b[pos + 2] >> 4) & 15;
            int idxFs = (b[pos + 2] >> 2) & 3;
            int pad = (b[pos + 2] >> 1) & 1;
            int mode = (b[pos + 3] >> 6) & 3;
            int modeExt = (b[pos + 3] >> 4) & 3;
            if (versi == 1 || layer == 0 || idxBr == 0
                    || idxBr == 15 || idxFs == 3) {
                pos++;
                continue;
            }
            boolean lsf = versi != 3;
            int kbps = KBPS[lsf ? 1 : 0][3 - layer][idxBr];
            fs = LAJU[versi == 3 ? 0 : versi == 2 ? 1 : 2][idxFs];
            kanal = mode == 3 ? 1 : 2;
            int panjangFrame;
            if (layer == 3)
                panjangFrame = (12 * kbps * 1000 / fs + pad) * 4;
            else if (layer == 2 || !lsf)
                panjangFrame = 144 * kbps * 1000 / fs + pad;
            else
                panjangFrame = 72 * kbps * 1000 / fs + pad;
            if (panjangFrame < 8 || pos + panjangFrame > b.length)
                break;
            namaCodec = layer == 1 ? "MP3" : layer == 2 ? "MP2" : "MP1";
            if (layer != 1) {
                float[] pcmFrame = MesinDekodeMpeg12.dekodeFrame(
                        b, pos, panjangFrame, layer, versi, kbps, fs,
                        mode, modeExt, crc, sintesis);
                for (float v : pcmFrame) tulisFloat(keluar, v);
                frameBunyi++;
                pos += panjangFrame;
                continue;
            }
            // Frame Xing/Info: kepala sama, isi info, bukan bunyi.
            int siUkuran = lsf ? (kanal == 1 ? 9 : 17)
                    : (kanal == 1 ? 17 : 32);
            int siMulai = pos + 4 + (crc ? 2 : 0);
            String tanda = MesinDekodePcm.ascii(b, siMulai + siUkuran, 4);
            if (tanda.equals("Xing") || tanda.equals("Info")) {
                // Byte data frame info tetap masuk reservoir:
                // frame bunyi pertama bisa menunjuk ke sana.
                byte[] gabungInfo = gabungReservoir(reservoir,
                        reservoirIsi, b, siMulai + siUkuran,
                        pos + panjangFrame - siMulai - siUkuran);
                reservoirIsi = simpanReservoir(gabungInfo,
                        reservoir);
                pos += panjangFrame;
                continue;
            }
            PembacaBit si = new PembacaBit(b, siMulai, siUkuran);
            int mainDataBegin = si.baca(lsf ? 8 : 9);
            si.baca(lsf ? (kanal == 1 ? 1 : 2)
                    : (kanal == 1 ? 5 : 3));
            int[][] scfsi = new int[kanal][4];
            if (!lsf)
                for (int ch = 0; ch < kanal; ch++)
                    for (int i = 0; i < 4; i++)
                        scfsi[ch][i] = si.baca(1);
            int jumlahGranul = lsf ? 1 : 2;
            Granul[][] granul = new Granul[jumlahGranul][kanal];
            for (int gr = 0; gr < jumlahGranul; gr++)
                for (int ch = 0; ch < kanal; ch++) {
                    Granul g = new Granul();
                    g.lsf = lsf;
                    granul[gr][ch] = g;
                    g.part23 = si.baca(12);
                    g.bigValues = si.baca(9);
                    g.gain = si.baca(8);
                    g.kompresSf = si.baca(lsf ? 9 : 4);
                    g.jendela = si.baca(1);
                    if (g.jendela == 1) {
                        g.tipeBlok = si.baca(2);
                        g.campur = si.baca(1) == 1;
                        g.tabel[0] = si.baca(5);
                        g.tabel[1] = si.baca(5);
                        g.tabel[2] = 0;
                        for (int i = 0; i < 3; i++) g.subGain[i] = si.baca(3);
                        // Region pendek: MPEG-1/2 band 8 (campur
                        // 7); MPEG-2.5 band 6 (campur 7).
                        g.region0 = versi == 0
                                ? (g.campur ? 7 : 6)
                                : (g.campur ? 7 : 8);
                        g.region1 = 20;
                    } else {
                        g.tipeBlok = 0;
                        for (int i = 0; i < 3; i++)
                            g.tabel[i] = si.baca(5);
                        g.region0 = si.baca(4);
                        g.region1 = si.baca(3);
                    }
                    g.preflag = lsf ? 0 : si.baca(1);
                    g.skalaSf = si.baca(1);
                    g.count1Pilih = si.baca(1);
                }
            // Data utama: gabung reservoir + sisa frame ini.
            int dataMulai = siMulai + siUkuran;
            int dataPanjang = pos + panjangFrame - dataMulai;
            byte[] gabung = gabungReservoir(reservoir,
                    reservoirIsi, b, dataMulai, dataPanjang);
            int mulaiBaca = reservoirIsi - mainDataBegin;
            if (mulaiBaca < 0) mulaiBaca = 0; // frame pertama terpotong
            PembacaBit pb = new PembacaBit(gabung, mulaiBaca,
                    gabung.length - mulaiBaca);
            boolean intensitas = mode == 1 && (modeExt & 1) != 0;
            for (int gr = 0; gr < jumlahGranul; gr++) {
                for (int ch = 0; ch < kanal; ch++) {
                    int awalBit = pb.posBit;
                    if (lsf)
                        MesinDekodeMp3Lsf.bacaScalefactor(pb,
                                granul[gr][ch], intensitas && ch == 1);
                    else bacaScalefactor(pb, granul[gr][ch], gr, ch,
                                scfsi, granul);
                    bacaHuffman(pb, granul[gr][ch], fs,
                            awalBit + granul[gr][ch].part23);
                    // Sisa part2_3 adalah bit pengisi.
                    pb.posBit = awalBit + granul[gr][ch].part23;
                    requantisasi(granul[gr][ch], fs);
                }
                if (kanal == 2)
                    MesinDekodeMp3Sintesis.stereo(granul[gr], mode,
                            modeExt, fs);
                float[][] pcmCh = new float[kanal][];
                for (int ch = 0; ch < kanal; ch++)
                    pcmCh[ch] = sintesis[ch].proses(
                            MesinDekodeMp3Sintesis.imdct(
                                    granul[gr][ch], tumpang[ch], fs));
                for (int i = 0; i < 576; i++) {
                    tulisFloat(keluar, pcmCh[0][i]);
                    tulisFloat(keluar,
                            kanal == 2 ? pcmCh[1][i] : pcmCh[0][i]);
                }
            }
            // Simpan ekor data utama sebagai reservoir berikutnya.
            reservoirIsi = simpanReservoir(gabung, reservoir);
            frameBunyi++;
            pos += panjangFrame;
        }
        if (frameBunyi == 0 || fs == 0)
            throw new IOException("Tidak ada frame MPEG Audio yang "
                    + "bisa didekode di dalam " + wadah);
        byte[] mentah = keluar.toByteArray();
        float[] pcm = new float[mentah.length / 4];
        for (int i = 0; i < pcm.length; i++) {
            int v = (mentah[i * 4] & 0xFF) | (mentah[i * 4 + 1] & 0xFF) << 8
                    | (mentah[i * 4 + 2] & 0xFF) << 16
                    | mentah[i * 4 + 3] << 24;
            pcm[i] = Float.intBitsToFloat(v);
        }
        MesinDekodePcm.Hasil h = new MesinDekodePcm.Hasil();
        h.pcm = pcm;
        h.fs = fs;
        h.kanalAsli = kanal;
        h.format = wadah == null || wadah.isEmpty()
                || wadah.equals(namaCodec) ? namaCodec
                : wadah + " " + namaCodec;
        return h;
    }

    private static byte[] gabungReservoir(byte[] reservoir,
            int isi, byte[] b, int mulai, int panjang) {
        byte[] gabung = new byte[isi + Math.max(0, panjang)];
        System.arraycopy(reservoir, 0, gabung, 0, isi);
        if (panjang > 0)
            System.arraycopy(b, mulai, gabung, isi, panjang);
        return gabung;
    }

    private static int simpanReservoir(byte[] gabung,
            byte[] reservoir) {
        int simpan = Math.min(gabung.length, 2048);
        System.arraycopy(gabung, gabung.length - simpan,
                reservoir, 0, simpan);
        return simpan;
    }

    private static void tulisFloat(ByteArrayOutputStream out, float v) {
        int bits = Float.floatToIntBits(MesinDekodePcm.jepit(v));
        out.write(bits & 0xFF);
        out.write((bits >> 8) & 0xFF);
        out.write((bits >> 16) & 0xFF);
        out.write((bits >> 24) & 0xFF);
    }

    private static void bacaScalefactor(PembacaBit pb, Granul g, int gr,
                                        int ch, int[][] scfsi,
                                        Granul[][] semua) {
        int slen1 = SLEN[g.kompresSf][0];
        int slen2 = SLEN[g.kompresSf][1];
        if (g.jendela == 1 && g.tipeBlok == 2) {
            if (g.campur) {
                for (int sfb = 0; sfb < 8; sfb++)
                    g.sfPanjang[sfb] = pb.baca(slen1);
                for (int sfb = 3; sfb < 12; sfb++)
                    for (int w = 0; w < 3; w++)
                        g.sfPendek[sfb][w] = pb.baca(sfb < 6 ? slen1 : slen2);
            } else {
                for (int sfb = 0; sfb < 12; sfb++)
                    for (int w = 0; w < 3; w++)
                        g.sfPendek[sfb][w] = pb.baca(sfb < 6 ? slen1 : slen2);
            }
            return;
        }
        // Panjang: band 0-10 slen1, 11-20 slen2; scfsi memakai
        // scalefactor granule 0 untuk kelompok band tertentu.
        int[][] kelompok = {{0, 6}, {6, 11}, {11, 16}, {16, 21}};
        for (int k = 0; k < 4; k++) {
            boolean pakaiUlang = gr == 1 && scfsi[ch][k] == 1;
            for (int sfb = kelompok[k][0]; sfb < kelompok[k][1]; sfb++) {
                if (pakaiUlang)
                    g.sfPanjang[sfb] = semua[0][ch].sfPanjang[sfb];
                else
                    g.sfPanjang[sfb] = pb.baca(sfb < 11 ? slen1 : slen2);
            }
        }
    }

    private static void bacaHuffman(PembacaBit pb, Granul g, int fs,
                                    int akhirBit) throws IOException {
        int[] batas = MesinDekodeMp3Lsf.batasPanjang(fs);
        // Jendela beralih (pendek/start/end): region 0 selalu
        // 36 garis pertama (72 di 8 kHz).
        int region0Akhir = g.jendela == 1
                ? MesinDekodeMp3Lsf.garisCampur(fs)
                : batas[g.region0 + 1];
        int region1Akhir = g.jendela == 1 ? 576
                : batas[g.region0 + g.region1 + 2];
        int pasangan = Math.min(g.bigValues, 288);
        int idx = 0;
        for (int p = 0; p < pasangan; p++) {
            int tabel = idx < region0Akhir ? g.tabel[0]
                    : idx < region1Akhir ? g.tabel[1] : g.tabel[2];
            if (tabel == 0) {
                g.is[idx++] = 0;
                g.is[idx++] = 0;
                continue;
            }
            Map<Integer, Integer> peta = petaTabel(tabel);
            int kode = 0, panjang = 0, xy = -1;
            while (panjang < 19) {
                kode = (kode << 1) | pb.baca(1);
                panjang++;
                Integer v = peta.get((panjang << 20) | kode);
                if (v != null) { xy = v; break; }
            }
            if (xy < 0)
                throw new IOException("Kode Huffman MP3 tidak sah");
            int lin = linbitsTabel(tabel);
            int x = xy / 16, y = xy % 16;
            if (x == 15 && lin > 0) x += pb.baca(lin);
            if (x != 0 && pb.baca(1) == 1) x = -x;
            if (y == 15 && lin > 0) y += pb.baca(lin);
            if (y != 0 && pb.baca(1) == 1) y = -y;
            g.is[idx++] = x;
            g.is[idx++] = y;
        }
        // Count1: kuadrupel -1/0/1 sampai bit part2_3 habis.
        while (idx + 4 <= 576 && pb.posBit < akhirBit) {
            int pola;
            if (g.count1Pilih == 1) {
                pola = pb.baca(4) ^ 0xF;
            } else {
                int kode = 0, panjang = 0;
                pola = -1;
                while (panjang < 6) {
                    kode = (kode << 1) | pb.baca(1);
                    panjang++;
                    for (int q = 0; q < 16; q++) {
                        int v = COUNT1_A[q];
                        if ((v & 31) == panjang && (v >> 5) == kode) {
                            pola = q;
                            break;
                        }
                    }
                    if (pola >= 0) break;
                }
                if (pola < 0) break;
            }
            boolean ada = false;
            for (int j = 0; j < 4; j++) {
                int bit = (pola >> (3 - j)) & 1;
                int v = bit == 0 ? 0 : (pb.baca(1) == 1 ? -1 : 1);
                if (v != 0) ada = true;
                g.is[idx + j] = v;
            }
            idx += 4;
            if (!ada) break; // kuadrupel nol = pengisi ekor
        }
    }

    private static void requantisasi(Granul g, int fs) {
        int[] batas = MesinDekodeMp3Lsf.batasPanjang(fs);
        int[] batasPendek = MesinDekodeMp3Lsf.batasPendek(fs);
        double pengaliSf = g.skalaSf == 1 ? 1.0 : 0.5;
        boolean pendek = g.jendela == 1 && g.tipeBlok == 2;
        for (int i = 0; i < 576; i++) {
            int v = g.is[i];
            if (v == 0) { g.xr[i] = 0; continue; }
            double eksponen;
            if (pendek && !(g.campur
                    && i < MesinDekodeMp3Lsf.garisCampur(fs))) {
                int sfb = 0;
                while (sfb < 12 && i >= batasPendek[sfb + 1] * 3) sfb++;
                // Band pendek teratas memakai scalefactor band 11.
                int pakai = Math.min(sfb, 11);
                int lebar = batasPendek[pakai + 1]
                        - batasPendek[pakai];
                int dalam = i - batasPendek[pakai] * 3;
                if (sfb == 12)
                    dalam = i - batasPendek[12] * 3;
                int jendela = lebar > 0
                        ? Math.min(2, dalam / Math.max(1,
                                sfb == 12 ? batasPendek[13]
                                        - batasPendek[12] : lebar))
                        : 0;
                eksponen = (g.gain - 210 - 8 * g.subGain[jendela]) / 4.0
                        - pengaliSf * g.sfPendek[pakai][jendela];
            } else {
                int sfb = 0;
                while (sfb < 21 && i >= batas[sfb + 1]) sfb++;
                eksponen = (g.gain - 210) / 4.0 - pengaliSf
                        * (g.sfPanjang[sfb]
                        + (g.preflag == 1 ? PRETAB[sfb] : 0));
            }
            double mag = Math.abs(v) < PANGKAT43.length
                    ? PANGKAT43[Math.abs(v)]
                    : Math.pow(Math.abs(v), 4.0 / 3);
            g.xr[i] = (v < 0 ? -mag : mag) * Math.pow(2, eksponen);
        }
    }

}
