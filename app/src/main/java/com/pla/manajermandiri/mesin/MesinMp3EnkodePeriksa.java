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
        // Lowpass menurut bitrate: garis di atasnya dinolkan supaya
        // bit tidak habis untuk derau frekuensi sangat tinggi.
        // Pada 320 kbps batasnya 21 kHz (nyaris penuh).
        int potongHz = Math.min(21000, 14000 + kbps * 22);
        int garisMaks = Math.min(576, potongHz * 1152 / fs);
        Analisis[] analisis = {new Analisis(), new Analisis()};
        // Penyangga dipakai ulang semua frame: memori tetap kecil
        // berapa pun panjang lagu, tanpa batas buatan durasi.
        float[] pcmBlok = new float[1152 * 2];
        float[] pcmSisa = new float[1152 * 2];
        float[][][] garis = new float[2][2][576];
        float[][] sub = {new float[32 * 18], new float[32 * 18]};
        float[][] subSebelum = {new float[32 * 18], new float[32 * 18]};
        float[] v = new float[36];
        HasilGranul[][] granul = new HasilGranul[2][2];
        for (int gr = 0; gr < 2; gr++)
            for (int ch = 0; ch < 2; ch++) granul[gr][ch] = new HasilGranul();
        Ruang ruang = new Ruang();
        PenulisBit bw = new PenulisBit();
        int[][] anggaran = new int[2][2];
        double[][] bobot = new double[2][2];
        int[] ggHint = {190, 190};
        boolean msSebelum = false;
        int sisaPad = 0;
        for (long frame = 0; frame < jumlahFrame; frame++) {
            // Padding supaya bitrate rata-rata persis.
            int dasar = 144 * kbps * 1000 / fs;
            sisaPad += (144 * kbps * 1000) % fs;
            int pad = 0;
            if (sisaPad >= fs) { pad = 1; sisaPad -= fs; }
            int byteFrame = dasar + pad;
            int kapasitasBit = (byteFrame - 36) * 8; // header 4 + side info 32

            // Baca satu frame penuh sekaligus (bukan per sampel).
            long posFrame = frame * 1152;
            int perlu = (int) Math.min(1152, jumlahSampel - posFrame);
            int terbaca = pcmStereo.baca(posFrame, pcmBlok, perlu);
            while (terbaca < perlu) {
                int n = pcmStereo.baca(posFrame + terbaca, pcmSisa,
                        perlu - terbaca);
                if (n <= 0) break;
                System.arraycopy(pcmSisa, 0, pcmBlok, terbaca * 2, n * 2);
                terbaca += n;
            }
            for (int i = terbaca * 2; i < 1152 * 2; i++) pcmBlok[i] = 0;

            // Dua granule, dua kanal: garis MDCT 576 per granule-kanal.
            for (int gr = 0; gr < 2; gr++) {
                for (int t = 0; t < 18; t++) {
                    int off = (gr * 576 + t * 32) * 2;
                    analisis[0].blok(pcmBlok, off, sub[0], t);
                    analisis[1].blok(pcmBlok, off + 1, sub[1], t);
                }
                for (int ch = 0; ch < 2; ch++) {
                    float[] X = garis[gr][ch];
                    java.util.Arrays.fill(X, 0);
                    // Subband jauh di atas lowpass tidak perlu MDCT
                    // (hasilnya dinolkan; margin untuk alias comp).
                    int subMaks = Math.min(32, (garisMaks + 54) / 18);
                    for (int k = 0; k < subMaks; k++) {
                        for (int n = 0; n < 18; n++)
                            v[n] = subSebelum[ch][k * 18 + n];
                        for (int n = 0; n < 18; n++)
                            v[18 + n] = sub[ch][k * 18 + n];
                        // Inversi frekuensi: dekoder menegasikan sampel
                        // ganjil subband ganjil, enkoder mendahuluinya.
                        if (k % 2 == 1)
                            for (int n = 1; n < 36; n += 2) v[n] = -v[n];
                        int dasarGaris = k * 18;
                        for (int n = 0; n < 36; n++) {
                            float vn = v[n];
                            if (vn == 0) continue;
                            float[] wk = WK[n];
                            for (int line = 0; line < 18; line++)
                                X[dasarGaris + line] += vn * wk[line];
                        }
                    }
                    // Kompensasi invers alias-reduction dekoder.
                    for (int sb = 0; sb < 31; sb++) {
                        for (int i = 0; i < 8; i++) {
                            double c = ALIAS_C[i];
                            double cs = 1 / Math.sqrt(1 + c * c);
                            double ca = c * cs;
                            int ia = sb * 18 + 17 - i, ib = (sb + 1) * 18 + i;
                            float a = X[ia], b = X[ib];
                            X[ia] = (float) (a * cs + b * ca);
                            X[ib] = (float) (b * cs - a * ca);
                        }
                    }
                    for (int i = garisMaks; i < 576; i++) X[i] = 0;
                }
                float[][] tukar = subSebelum;
                subSebelum = sub;
                sub = tukar;
            }

            // MS joint stereo bila kanal sisi jauh lebih kecil dari
            // tengah: bit sisi yang hemat pindah ke tengah. Posisi
            // stereo tidak berubah (transformasi persis dibalik
            // dekoder). Bila tidak menguntungkan, stereo biasa.
            double energiTengah = 0, energiSisi = 0;
            for (int gr = 0; gr < 2; gr++) {
                double silang = 0, eL = 0, eR = 0;
                float[] L = garis[gr][0], R = garis[gr][1];
                for (int i = 0; i < 576; i++) {
                    silang += (double) L[i] * R[i];
                    eL += (double) L[i] * L[i];
                    eR += (double) R[i] * R[i];
                }
                energiTengah += (eL + eR + 2 * silang) / 2;
                energiSisi += (eL + eR - 2 * silang) / 2;
            }
            // Histeresis supaya mode tidak berganti tiap frame;
            // dua frame pertama wajib sama mode karena pembaca
            // MP3 (mis. ffmpeg) membuang frame pertama bila mode
            // frame kedua berbeda.
            boolean ms;
            if (frame == 1) {
                ms = msSebelum;
            } else if (frame > 1 && msSebelum) {
                ms = energiTengah > 0
                        && energiSisi < energiTengah * 0.8;
            } else {
                ms = energiTengah > 0
                        && energiSisi < energiTengah * 0.5;
            }
            msSebelum = ms;
            if (ms) {
                float inv = 0.70710678f;
                for (int gr = 0; gr < 2; gr++) {
                    float[] L = garis[gr][0], R = garis[gr][1];
                    for (int i = 0; i < 576; i++) {
                        float l = L[i], r = R[i];
                        L[i] = (l + r) * inv;
                        R[i] = (l - r) * inv;
                    }
                }
            }

            // Anggaran bit per granule-kanal menurut perkiraan
            // kebutuhan (entropi di atas ambang masking), dengan
            // lantai kecil supaya granule pelan tidak kelaparan.
            double jumlahBobot = 0;
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++) {
                    bobot[gr][ch] = bobotKebutuhan(garis[gr][ch],
                            batas, idxFs, ruang);
                    jumlahBobot += bobot[gr][ch];
                }
            int dasarAnggaran = Math.min(60, kapasitasBit / 8);
            int sisaAnggaran = kapasitasBit - 4 * dasarAnggaran;
            int terpakai = 0;
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++) {
                    anggaran[gr][ch] = dasarAnggaran + (int) Math.round(
                            sisaAnggaran * bobot[gr][ch] / jumlahBobot);
                    // part2_3 hanya 12 bit.
                    anggaran[gr][ch] = Math.min(anggaran[gr][ch], 4000);
                    terpakai += anggaran[gr][ch];
                }
            // Kelebihan karena pembulatan/batas dipangkas dari yang
            // anggarannya terbesar supaya total tidak melampaui frame.
            while (terpakai > kapasitasBit) {
                int grM = 0, chM = 0;
                for (int gr = 0; gr < 2; gr++)
                    for (int ch = 0; ch < 2; ch++)
                        if (anggaran[gr][ch] > anggaran[grM][chM]) {
                            grM = gr; chM = ch;
                        }
                int kurang = Math.min(terpakai - kapasitasBit,
                        anggaran[grM][chM] - 24);
                if (kurang <= 0) break;
                anggaran[grM][chM] -= kurang;
                terpakai -= kurang;
            }

            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    ggHint[ch] = kuantisasi(garis[gr][ch], batas, idxFs,
                            anggaran[gr][ch], granul[gr][ch], ruang,
                            ggHint[ch]);

            bw.reset();
            int mode = ms ? 1 : 0;          // 1 = joint stereo
            int modeExt = ms ? 2 : 0;       // 2 = MS, tanpa intensitas
            int hdr = (0x7FF << 21) | (3 << 19) | (1 << 17) | (1 << 16)
                    | (idxBitrate << 12) | (idxFs << 10) | (pad << 9)
                    | (mode << 6) | (modeExt << 4) | (1 << 2);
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
                    bw.tulis(g.kompresSf, 4);
                    bw.tulis(0, 1); // window_switching_flag: long block
                    bw.tulis(g.tabel[0], 5);
                    bw.tulis(g.tabel[1], 5);
                    bw.tulis(g.tabel[2], 5);
                    bw.tulis(7, 4); // region0_count: band 0..7
                    bw.tulis(7, 3); // region1_count: band 8..15
                    bw.tulis(g.preflag, 1);
                    bw.tulis(g.skalaSf, 1);
                    bw.tulis(g.count1Select, 1);
                }
            }
            for (int gr = 0; gr < 2; gr++)
                for (int ch = 0; ch < 2; ch++)
                    tulisGranul(bw, granul[gr][ch], batas);
            byte[] bingkai = bw.selesai(byteFrame);
            hasil.write(bingkai, 0, byteFrame);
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
