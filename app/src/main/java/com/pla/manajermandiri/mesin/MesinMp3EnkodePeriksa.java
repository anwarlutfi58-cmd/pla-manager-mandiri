package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Bagian MesinMp3: enkode MP3 dan periksa info MP3.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinMp3, bukan layar/kelas tersendiri. */
abstract class MesinMp3EnkodePeriksa extends MesinMp3HuffmanKuantisasi {
    // ------------------------------------------------------------------
    // Enkode utama.
    // ------------------------------------------------------------------
    /**
     * Enkode PCM stereo interleaved menjadi MP3 Layer III.
     * @param pcmStereo sampel -1..1, kiri/kanan bergantian
     * @param fs 32000/44100/48000
     * @param kbps 128/160/192/224/256/320 (pilihan editor)
     */
    public static byte[] enkode(float[] pcmStereo, int fs, int kbps) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            enkodeAliran(MesinSumberPcm.dariArray(pcmStereo), fs, kbps, o, null);
        } catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }

    /** Enkode MP3 bertahap: sampel dibaca per frame dari Sumber,
     *  hasil ditulis langsung; memori tetap kecil berapa pun
     *  panjang lagu, tanpa batas buatan durasi. */
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo,
                                    int fs, int kbps, File tujuan,
                                    MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        try (OutputStream o = new BufferedOutputStream(
                new FileOutputStream(tujuan), 65536)) {
            enkodeAliran(pcmStereo, fs, kbps, o, kemajuan);
        }
    }

    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo,
                                    int fs, int kbps, OutputStream hasil,
                                    MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        int idxFs = indeksFs(fs);
        int idxBitrate = indeksBitrate(kbps);
        int[] batas = BATAS_BAND[idxFs];
        long jumlahSampel = pcmStereo.totalFrame();
        if (jumlahSampel == 0) return;
        long jumlahFrame = (jumlahSampel + 1151) / 1152;
        Analisis[] analisis = {new Analisis(), new Analisis()};
        // Sampel subband granule sebelumnya per kanal: [kanal][subband][18]
        double[][][] subSebelum = new double[2][32][18];
        int sisaPad = 0;
        for (long frame = 0; frame < jumlahFrame; frame++) {
            // Padding supaya bitrate rata-rata persis.
            int dasar = 144 * kbps * 1000 / fs;
            sisaPad += (144 * kbps * 1000) % fs;
            int pad = 0;
            if (sisaPad >= fs) { pad = 1; sisaPad -= fs; }
            int byteFrame = dasar + pad;
            int kapasitasBit = (byteFrame - 36) * 8; // header 4 + side info 32

            // Dua granule, dua kanal: garis MDCT 576 per granule-kanal.
            double[][][] garis = new double[2][2][576];
            double[][] energi = new double[2][2];
            for (int gr = 0; gr < 2; gr++) {
                // Sampel subband granule ini: [kanal][subband][18]
                double[][][] sub = new double[2][32][18];
                for (int t = 0; t < 18; t++) {
                    double[][] x = new double[2][32];
                    for (int i = 0; i < 32; i++) {
                        long pos = frame * 1152 + gr * 576 + t * 32 + i;
                        if (pos < jumlahSampel) {
                            x[0][i] = pcmStereo.sampel(pos * 2);
                            x[1][i] = pcmStereo.sampel(pos * 2 + 1);
                        }
                    }
                    for (int ch = 0; ch < 2; ch++) {
                        double[] s = analisis[ch].blok(x[ch]);
                        for (int k = 0; k < 32; k++) sub[ch][k][t] = s[k];
                    }
                }
                for (int ch = 0; ch < 2; ch++) {
                    double[] X = garis[gr][ch];
                    for (int k = 0; k < 32; k++) {
                        double[] v = new double[36];
                        for (int n = 0; n < 18; n++) v[n] = subSebelum[ch][k][n];
                        for (int n = 0; n < 18; n++) v[18 + n] = sub[ch][k][n];
                        // Inversi frekuensi: dekoder menegasikan sampel
                        // ganjil subband ganjil, enkoder mendahuluinya.
                        if (k % 2 == 1)
                            for (int n = 1; n < 36; n += 2) v[n] = -v[n];
                        for (int line = 0; line < 18; line++) {
                            double tot = 0;
                            for (int n = 0; n < 36; n++)
                                tot += JENDELA[n] * v[n] * KERNEL[n][line];
                            // Bagi gain sintesis IMDCT dekoder (36/4 = 9).
                            X[k * 18 + line] = tot / 9.0;
                        }
                    }
                    // Kompensasi invers alias-reduction dekoder.
                    for (int sb = 0; sb < 31; sb++) {
                        for (int i = 0; i < 8; i++) {
                            double c = ALIAS_C[i];
                            double cs = 1 / Math.sqrt(1 + c * c);
                            double ca = c * cs;
                            int ia = sb * 18 + 17 - i, ib = (sb + 1) * 18 + i;
                            double a = X[ia], b = X[ib];
                            X[ia] = a * cs + b * ca;
                            X[ib] = b * cs - a * ca;
                        }
                    }
                    double e = 0;
                    for (double v : X) e += v * v;
                    energi[gr][ch] = e;
                }
                subSebelum = sub;
            }

            // Anggaran bit per granule-kanal menurut energi.
            int[][] anggaran = new int[2][2];
            double jumlahBobot = 0;
            double[][] bobot = new double[2][2];
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++) {
                    bobot[gr][ch] = Math.sqrt(energi[gr][ch]) + 1e-9;
                    jumlahBobot += bobot[gr][ch];
                }
            int dasarAnggaran = Math.min(90, kapasitasBit / 4);
            int sisaAnggaran = kapasitasBit - 4 * dasarAnggaran;
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    anggaran[gr][ch] = dasarAnggaran
                            + (int) (sisaAnggaran * bobot[gr][ch] / jumlahBobot);

            HasilGranul[][] granul = new HasilGranul[2][2];
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    granul[gr][ch] = kuantisasi(garis[gr][ch], batas, anggaran[gr][ch]);

            PenulisBit bw = new PenulisBit();
            int hdr = (0x7FF << 21) | (3 << 19) | (1 << 17) | (1 << 16)
                    | (idxBitrate << 12) | (idxFs << 10) | (pad << 9) | (1 << 2);
            bw.tulis(hdr, 32);
            // Side info MPEG-1 stereo, 32 byte, tanpa bit reservoir.
            bw.tulis(0, 9);  // main_data_begin
            bw.tulis(0, 3);  // private bits
            for (int ch = 0; ch < 2; ch++)
                for (int band = 0; band < 4; band++) bw.tulis(0, 1); // scfsi
            for (int gr = 0; gr < 2; gr++) {
                for (int ch = 0; ch < 2; ch++) {
                    HasilGranul g = granul[gr][ch];
                    bw.tulis(g.part23(), 12);
                    bw.tulis(g.bigValues, 9);
                    bw.tulis(g.globalGain, 8);
                    bw.tulis(KOMPRES_SF, 4);
                    bw.tulis(0, 1); // window_switching_flag: long block
                    bw.tulis(g.tabel[0], 5);
                    bw.tulis(g.tabel[1], 5);
                    bw.tulis(g.tabel[2], 5);
                    bw.tulis(7, 4); // region0_count: band 0..7
                    bw.tulis(7, 3); // region1_count: band 8..15
                    bw.tulis(0, 1); // preflag
                    bw.tulis(0, 1); // scalefac_scale
                    bw.tulis(g.count1Select, 1);
                }
            }
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    tulisGranul(bw, granul[gr][ch], batas);
            byte[] bingkai = bw.selesai(byteFrame);
            hasil.write(bingkai, 0, bingkai.length);
            if (kemajuan != null)
                kemajuan.lapor((int) ((frame + 1) * 100 / jumlahFrame));
        }
    }

    public static Info periksa(byte[] mp3) {
        if (mp3.length < 4) throw new IllegalArgumentException("MP3 kosong");
        Info info = new Info();
        int pos = 0;
        while (pos + 4 <= mp3.length) {
            int hdr = ((mp3[pos] & 0xFF) << 24) | ((mp3[pos + 1] & 0xFF) << 16)
                    | ((mp3[pos + 2] & 0xFF) << 8) | (mp3[pos + 3] & 0xFF);
            if ((hdr >>> 21) != 0x7FF) break;
            int bitLayer = (hdr >> 17) & 3;
            if (bitLayer == 0) break;
            int layer = 4 - bitLayer;
            int idxBitrate = (hdr >> 12) & 15;
            int idxFs = (hdr >> 10) & 3;
            int pad = (hdr >> 9) & 1;
            if (idxBitrate == 0 || idxBitrate == 15 || idxFs == 3) break;
            int[] tabelL1 = {0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448};
            int[] tabelL2 = {0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384};
            int[] tabelL3 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
            int kbps = layer == 1 ? tabelL1[idxBitrate]
                    : layer == 2 ? tabelL2[idxBitrate] : tabelL3[idxBitrate];
            int[] fss = {44100, 48000, 32000};
            int fs = fss[idxFs];
            int byteFrame = layer == 1
                    ? (12 * kbps * 1000 / fs + pad) * 4
                    : 144 * kbps * 1000 / fs + pad;
            if (info.jumlahFrame == 0) {
                info.kbps = kbps;
                info.fs = fs;
                info.byteFrame = byteFrame;
                info.layer = layer;
            }
            if (pos + byteFrame > mp3.length) break;
            info.jumlahFrame++;
            pos += byteFrame;
        }
        if (info.jumlahFrame == 0) throw new IllegalArgumentException("Bukan frame MP3");
        int sampelPerFrame = info.layer == 1 ? 384 : 1152;
        info.detik = info.jumlahFrame * (double) sampelPerFrame / info.fs;
        return info;
    }
}
