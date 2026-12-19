package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Enkoder DTS Coherent Acoustics (inti) stereo tulisan
 * sendiri dari nol. Analisis polyphase 32 subband memakai
 * prototipe Kaiser-sinc rancangan sendiri, matriks
 * modulasi berfase yang cocok dengan sintesis DTS: koefisien
 * cos((2k+1)pi(i+0,5)/64 -/+ pi/4) untuk band genap/ganjil.
 * Fase matriks MP2/MPC lama tidak membatalkan alias di sintesis
 * DTS (SNR sinyal kompleks hanya sekitar 4 dB); fase ini
 * terukur membatalkannya (rekonstruksi tanpa kuantisasi
 * sekitar 40 dB, dekode ffmpeg sinyal kompleks naik nyata).
 * ABITS polos 5-bit dan scalefactor polos 7-bit; sampel
 * subband ABITS 11 ke atas ditulis polos dua-komplemen
 * (jalur sah ETSI TS 102 114), jadi tidak ada tabel Huffman
 * yang perlu ditiru. ABITS 1-7 memakai kode blok SEL
 * maksimum (4 sampel digabung satu indeks basis level
 * 3/5/7/9/13/17/25, terbukti probe ffmpeg termasuk indeks
 * terbesar yang sah dan digit tengah nol), ABITS 8-10 polos
 * 5/6/7-bit, jadi alokasi kini berjenjang 0..20. Alokasi
 * ABITS serakah menurut galat kuantisasi nyata tiap unit,
 * indeks scalefactor dipilih yang galatnya terkecil di
 * sekitar puncak. Langkah kuantisasi relatif dan rasio
 * scalefactor 1,1 dB per indeks
 * adalah konstanta baku DTS, gain dikalibrasi ke dekoder.
 * Batas jujurnya: prediksi, joint-intensity, VQ, dan LFE
 * belum dipakai. Semantik joint (SUBS kanan lebih kecil,
 * JOINX 1, skala sesudah SCALES rasio 10^(k*0,025)) dan
 * buku kode PVQ 4096 set sudah terukur dari dekoder,
 * tetapi harness 128 kbps SNR turun (joint awal 16-28;
 * prediksi 25,63 ke 25,01 dan 18,94 ke 18,86 dB).
 */
public final class MesinDts extends MesinEksporBantu {
    private MesinDts() {}

    private static final double RASIO_SKALA = 1.135;
    // Subframe per frame 512 sampel (frame pendek 256: separuh).
    private static final int SUBFRAME = 2;
    // Skala analisis hasil kalibrasi gain rekonstruksi dekoder.
    private static final double SKALA_ANALISIS = 0.935;

    /** Analisis polyphase 32 band berfase sintesis DTS. */
    private static final class Analisis {
        private static final double[] H =
                MesinMp3Prototipe.buatPrototipe();
        private static final double[][] MATRIKS = buatMatriks();
        private final double[] buf = new double[512];

        private static double[][] buatMatriks() {
            double[][] m = new double[32][64];
            for (int k = 0; k < 32; k++) {
                double fase = (k % 2 == 0) ? -Math.PI / 4
                        : Math.PI / 4;
                for (int i = 0; i < 64; i++)
                    m[k][i] = Math.cos((2 * k + 1) * Math.PI
                            * (i + 0.5) / 64 + fase)
                            / SKALA_ANALISIS;
            }
            return m;
        }

        /** Satu blok 32 sampel PCM menjadi 32 sampel subband. */
        double[] blok(double[] x32) {
            System.arraycopy(buf, 0, buf, 32, 480);
            for (int i = 0; i < 32; i++) buf[i] = x32[31 - i];
            double[] y = new double[64];
            for (int i = 0; i < 64; i++) {
                double tot = 0;
                for (int j = 0; j < 8; j++)
                    tot += ((j % 2 == 0) ? 1 : -1)
                            * H[64 * j + i] * buf[64 * j + i];
                y[i] = tot;
            }
            double[] s = new double[32];
            for (int k = 0; k < 32; k++) {
                double tot = 0;
                for (int i = 0; i < 64; i++)
                    tot += MATRIKS[k][i] * y[i];
                s[k] = tot;
            }
            return s;
        }
    }
    // Geser indeks scalefactor hasil kalibrasi gain dekoder.
    private static final double GESER_SKALA = 78.6;
    private static final int[] BITRATE = {32, 56, 64, 96, 112,
            128, 192, 224, 256, 320, 384, 448, 512, 576, 640,
            768, 960, 1024, 1152, 1280, 1344, 1408, 1411, 1472,
            1536};

    private static int indeksFs(int fs) {
        switch (fs) {
            case 8000: return 1;
            case 11025: return 6;
            case 12000: return 11;
            case 16000: return 2;
            case 22050: return 7;
            case 24000: return 12;
            case 32000: return 3;
            case 44100: return 8;
            case 48000: return 13;
            default: throw new IllegalArgumentException(
                    "DTS tidak mendukung laju " + fs + " Hz");
        }
    }

    private static int indeksBitrate(int kbps) {
        int terbaik = 0;
        for (int i = 0; i < BITRATE.length; i++)
            if (BITRATE[i] <= kbps) terbaik = i;
        return terbaik;
    }

    // Faktor langkah dekuantisasi dekoder per ABITS 11..20,
    // terukur dari impuls subband yang didekode ffmpeg: langkah
    // efektif dekoder lebih kecil dari rumus polos pada ABITS
    // rendah (sekitar seperempat pada ABITS 11), mendekati rumus
    // pada ABITS 20. Tanpa faktor ini gain dekode meleset
    // sampai sekitar 4 kali pada bitrate menengah.
    private static final double[] FAKTOR_LANGKAH = {
            0.243, 0.263, 0.305, 0.361, 0.444,
            0.555, 0.621, 0.710, 0.799, 1.065};

    // Langkah dekuantisasi ABITS 1..10 pada indeks skala 80,
    // terukur dari nada subband konstan yang didekode ffmpeg
    // (dibandingkan ABITS 11 q=64 pada skala yang sama).
    private static final double[] LANGKAH80 = {
            0.00647608, 0.00404755, 0.00323804, 0.00238800,
            0.00202377, 0.00169994, 0.00137620, 0.00076898,
            0.00044522, 0.00024284};
    // Level kuantisasi ABITS 1..7 dan bit kode blok per
    // kelompok 4 sampel; q terbesar = (level-1)/2.
    private static final int[] LEVEL = {3, 5, 7, 9, 13, 17, 25};
    private static final int[] BIT_BLOK = {7, 10, 12, 13, 15, 17, 19};

    /** q terbesar yang bisa ditulis ABITS tertentu. */
    static int qMaks(int abits) {
        if (abits <= 7) return (LEVEL[abits - 1] - 1) / 2;
        return (1 << (abits - 4)) - 1;
    }

    /** Bit sampel satu unit subframe untuk ABITS tertentu. */
    static int bitSampel(int abits, int perSf) {
        if (abits == 0) return 0;
        if (abits <= 7) return BIT_BLOK[abits - 1] * perSf / 4;
        return perSf * (abits - 3);
    }

    /** Langkah efektif relatif untuk ABITS dan indeks skala. */
    static double langkah(int abits, int idxSkala) {
        if (abits <= 10)
            return LANGKAH80[abits - 1]
                    * Math.pow(RASIO_SKALA, idxSkala - 80);
        double faktor = abits <= 20
                ? FAKTOR_LANGKAH[abits - 11] : 1.0;
        return Math.pow(2, -abits)
                * Math.pow(RASIO_SKALA, idxSkala - GESER_SKALA)
                * faktor;
    }

    static int indeksSkala(double puncak, int abits) {
        int qPuncak = qMaks(abits);
        if (puncak <= 0 || qPuncak <= 0) return 0;
        double perlu = puncak / qPuncak;
        if (abits <= 10) {
            int idx = 80 + (int) Math.round(
                    Math.log(perlu / LANGKAH80[abits - 1])
                            / Math.log(RASIO_SKALA));
            return Math.max(0, Math.min(120, idx));
        }
        double faktor = abits >= 11 && abits <= 20
                ? FAKTOR_LANGKAH[abits - 11] : 1.0;
        int idx = (int) Math.round(GESER_SKALA
                + (Math.log(perlu / faktor) + abits * Math.log(2))
                / Math.log(RASIO_SKALA));
        return Math.max(0, Math.min(120, idx));
    }

    /** Enkode PCM stereo menjadi DTS inti utuh. */
    public static byte[] enkode(float[] pcmStereo, int fs, int kbps) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { enkodeAliran(MesinSumberPcm.dariArray(pcmStereo), fs, kbps, o, null); }
        catch (IOException e) { throw new RuntimeException(e); }
        return o.toByteArray();
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int kbps, File tujuan, MesinSumberPcm.Kemajuan k) throws IOException {
        try (OutputStream o = new BufferedOutputStream(new FileOutputStream(tujuan), 65536)) {
            enkodeAliran(pcmStereo, fs, kbps, o, k);
        }
    }
    public static void enkodeAliran(MesinSumberPcm.Sumber pcmStereo, int fs,
            int kbps, OutputStream hasil, MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        periksa(pcmStereo, fs);
        int idxFs = indeksFs(fs);
        if (kbps < 128 || kbps > 1536)
            throw new IllegalArgumentException(
                    "Bitrate DTS 128-1536 kbps, bukan " + kbps);
        long total = jumlahFrame(pcmStereo);
        if (total == 0) return;
        int byteFrame = Math.max(96,
                (int) Math.round(kbps * 1000.0 * 512 / fs / 8));
        long jumlahFrame = (total + 511) / 512;
        long sisaSampel = total - (jumlahFrame - 1) * 512;
        Analisis[] analisis = {new Analisis(), new Analisis()};
        for (long frame = 0; frame < jumlahFrame; frame++) {
            // sub[kanal][band][16 sampel subband]
            double[][][] sub = new double[2][32][16];
            for (int t = 0; t < 16; t++) {
                double[][] x = new double[2][32];
                for (int i = 0; i < 32; i++) {
                    long pos = frame * 512 + t * 32 + i;
                    if (pos < total) {
                        x[0][i] = sampel(pcmStereo, pos * 2);
                        x[1][i] = sampel(pcmStereo, pos * 2 + 1);
                    }
                }
                for (int ch = 0; ch < 2; ch++) {
                    double[] s = analisis[ch].blok(x[ch]);
                    for (int k = 0; k < 32; k++) sub[ch][k][t] = s[k];
                }
            }
            // Frame terakhir dipendekkan jadi 8 blok (256
            // sampel) bila sisanya muat, agar durasi dekode
            // tidak berlebih satu frame penuh.
            boolean terakhir = frame == jumlahFrame - 1;
            int nBlok = terakhir && sisaSampel <= 256 ? 8 : 16;
            int byteFr = terakhir
                    ? Math.max(96, byteFrame * nBlok / 16)
                    : byteFrame;
            byte[] b = tulisFrame(sub, idxFs, indeksBitrate(kbps),
                    byteFr, nBlok);
            hasil.write(b, 0, b.length);
            if (kemajuan != null)
                kemajuan.lapor((int) ((frame + 1) * 100 / jumlahFrame));
        }
    }

    /**
     * Galat kuantisasi nyata satu unit band untuk ABITS tertentu,
     * sekaligus memilih indeks scalefactor terbaik di sekitar
     * indeks puncak. Hasil galat per sampel; indeks terpilih
     * ditulis ke idxKeluar[0].
     */
    private static byte[] tulisFrame(double[][][] sub, int idxFs,
                                     int idxBr, int byteFrame, int nBlok) {
        int nSf = nBlok > 8 ? SUBFRAME : Math.max(1, SUBFRAME / 2);
        int perSf = nBlok / nSf; // sampel subband per subframe
        // Opsi per unit: ABITS 1..20 kali geser indeks skala
        // -1..+5 dari indeks puncak. Geser positif membuat
        // langkah lebih kasar tetapi q lebih kecil sehingga
        // kode Huffman jauh lebih hemat; alokasi menilai galat
        // dan bit sungguhan tiap opsi, bukan hanya ABITS.
        int nOpsi = 20 * 7;
        double[][][][] opsiGalat = new double[nSf][2][32][nOpsi];
        int[][][][] opsiBit = new int[nSf][2][32][nOpsi];
        int[] opsiAbits = new int[nOpsi];
        int[][][][] opsiIdx = new int[nSf][2][32][nOpsi];
        double[][][] galat0 = new double[nSf][2][32];
        int[] idxTmp = new int[1];
        for (int sf = 0; sf < nSf; sf++)
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++) {
                    galat0[sf][ch][b] = MesinDtsAlokasi.galatUnit(sub[ch][b],
                            sf * perSf, perSf, 0, idxTmp);
                    double puncak = 0;
                    for (int t = 0; t < perSf; t++)
                        puncak = Math.max(puncak, Math.abs(
                                sub[ch][b][sf * perSf + t]));
                    for (int ab = 1; ab <= 20; ab++) {
                        int dasar = indeksSkala(puncak, ab);
                        for (int g = -1; g <= 5; g++) {
                            int opsi = (ab - 1) * 7 + (g + 1);
                            opsiAbits[opsi] = ab;
                            int idx = Math.max(0,
                                    Math.min(120, dasar + g));
                            opsiIdx[sf][ch][b][opsi] = idx;
                            opsiGalat[sf][ch][b][opsi] = MesinDtsAlokasi.galatIdx(
                                    sub[ch][b], sf * perSf, perSf,
                                    ab, idx);
                            opsiBit[sf][ch][b][opsi] = MesinDtsAlokasi.bitUnit(
                                    sub[ch][b], sf * perSf, perSf,
                                    ab, idx);
                        }
                    }
                }
        int anggaran = byteFrame * 8 - 104 - 99 - nSf * 405;
        java.util.List<int[]> langkahAlokasi =
                new java.util.ArrayList<>();
        int[][][] opsiPilih = MesinDtsAlokasi.alokasiOpsi(galat0, opsiGalat, opsiBit,
                anggaran, langkahAlokasi);
        // Putaran kedua dengan biaya menurut SEL global awal.
        int[][][] abits = new int[nSf][2][32];
        int[][][] idxUnit = new int[nSf][2][32];
        for (int sf = 0; sf < nSf; sf++)
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++) {
                    int opsi = opsiPilih[sf][ch][b];
                    if (opsi >= 0) {
                        abits[sf][ch][b] = opsiAbits[opsi];
                        idxUnit[sf][ch][b] =
                                opsiIdx[sf][ch][b][opsi];
                    }
                }
        int[] totalTmp = new int[1];
        int[][] selAwal = MesinDtsAlokasi.pilihSel(sub, abits, idxUnit, nSf,
                perSf, totalTmp);
        for (int sf = 0; sf < nSf; sf++)
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++)
                    for (int opsi = 0; opsi < nOpsi; opsi++) {
                        int ab = opsiAbits[opsi];
                        opsiBit[sf][ch][b][opsi] = MesinDtsAlokasi.bitUnitSel(
                                sub[ch][b], sf * perSf, perSf, ab,
                                opsiIdx[sf][ch][b][opsi],
                                ab <= 10 ? selAwal[ch][ab] : 7);
                    }
        opsiPilih = MesinDtsAlokasi.alokasiOpsi(galat0, opsiGalat, opsiBit,
                anggaran, langkahAlokasi);
        for (int sf = 0; sf < nSf; sf++)
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++) {
                    int opsi = opsiPilih[sf][ch][b];
                    abits[sf][ch][b] = opsi >= 0 ? opsiAbits[opsi] : 0;
                    idxUnit[sf][ch][b] = opsi >= 0
                            ? opsiIdx[sf][ch][b][opsi] : 0;
                }
        // Pilihan SEL global akhir; urungkan langkah alokasi
        // terakhir bila total bit sungguhan melebihi anggaran.
        int[] totalSampel = new int[1];
        int[][] selPilih = MesinDtsAlokasi.pilihSel(sub, abits, idxUnit, nSf,
                perSf, totalSampel);
        while (true) {
            int bitSkala = 0;
            for (int sf = 0; sf < nSf; sf++)
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < 32; b++)
                        if (abits[sf][ch][b] > 0) bitSkala += 7;
            int bitEkstra = 0;
            int[] maksSelCek = {0, 1, 3, 3, 3, 3, 7, 7, 7, 7, 7};
            for (int ch = 0; ch < 2; ch++)
                for (int ab = 1; ab <= 10; ab++)
                    if (selPilih[ch][ab] < maksSelCek[ab])
                        bitEkstra += 2;
            if (totalSampel[0] + bitSkala + bitEkstra <= anggaran
                    || langkahAlokasi.isEmpty()) break;
            int[] langkah = langkahAlokasi.remove(
                    langkahAlokasi.size() - 1);
            int sf = langkah[0], ch = langkah[1], b = langkah[2];
            int opsi = langkah[3];
            opsiPilih[sf][ch][b] = opsi;
            abits[sf][ch][b] = opsi >= 0 ? opsiAbits[opsi] : 0;
            idxUnit[sf][ch][b] = opsi >= 0
                    ? opsiIdx[sf][ch][b][opsi] : 0;
            selPilih = MesinDtsAlokasi.pilihSel(sub, abits, idxUnit, nSf, perSf,
                    totalSampel);
        }
        int[] maksSelArr = {0, 1, 3, 3, 3, 3, 7, 7, 7, 7, 7};

        BitMsb w = new BitMsb();
        w.tulis(0x7FFE8001L, 32);
        w.tulis(1, 1);          // FTYPE normal
        w.tulis(31, 5);         // SHORT
        w.tulis(0, 1);          // CPF tanpa CRC
        w.tulis(nBlok - 1, 7);  // NBLKS blok PCM
        w.tulis(byteFrame - 1, 14); // FSIZE
        w.tulis(2, 6);          // AMODE stereo
        w.tulis(idxFs, 4);      // SFREQ
        w.tulis(idxBr, 5);      // RATE
        w.tulis(0, 5);          // FIXEDBIT DYNF TIMEF AUXF HDCD
        w.tulis(0, 3);          // EXT_AUDIO_ID
        w.tulis(0, 1);          // EXT_AUDIO
        w.tulis(0, 1);          // ASPF
        w.tulis(0, 2);          // LFF tanpa LFE
        w.tulis(1, 1);          // HFLAG
        w.tulis(0, 1);          // FILTS non-perfect
        w.tulis(7, 4);          // VERNUM
        w.tulis(0, 2);          // CHIST
        w.tulis(0, 3);          // PCMR 16-bit
        w.tulis(0, 2);          // SUMF SUMS
        w.tulis(0, 4);          // DIALNORM
        // Kepala pengkodean.
        w.tulis(nSf - 1, 4);    // SUBFS subframe
        w.tulis(1, 3);          // PCHS 2 kanal
        for (int ch = 0; ch < 2; ch++) w.tulis(30, 5); // SUBS 32
        for (int ch = 0; ch < 2; ch++) w.tulis(31, 5); // VQSUB tiada
        for (int ch = 0; ch < 2; ch++) w.tulis(0, 3);  // JOINX
        for (int ch = 0; ch < 2; ch++) w.tulis(0, 2);  // THUFF
        for (int ch = 0; ch < 2; ch++) w.tulis(6, 3);  // SHUFF 7-bit
        for (int ch = 0; ch < 2; ch++) w.tulis(6, 3);  // BHUFF 5-bit
        int[] lebarSel = {1, 2, 2, 2, 2, 3, 3, 3, 3, 3};
        for (int k = 0; k < 10; k++)
            for (int ch = 0; ch < 2; ch++)
                w.tulis(selPilih[ch][k + 1], lebarSel[k]);
        // Bit ekstra 2 per kanal/ABITS ber-SEL Huffman, sesudah
        // bagian SEL urutan ABITS lalu kanal (probe dekoder).
        for (int ab = 1; ab <= 10; ab++)
            for (int ch = 0; ch < 2; ch++)
                if (selPilih[ch][ab] < maksSelArr[ab]) w.tulis(0, 2);

        for (int sf = 0; sf < nSf; sf++) {
            w.tulis(0, 2);      // SSC 1 sub-subframe
            w.tulis(0, 3);      // PSC
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++) w.tulis(0, 1); // PMODE
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++)
                    w.tulis(abits[sf][ch][b], 5);           // ABITS
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++)
                    if (abits[sf][ch][b] > 0)
                        w.tulis(idxUnit[sf][ch][b], 7);     // SCALES
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < 32; b++) {
                    int ab = abits[sf][ch][b];
                    if (ab == 0) continue;
                    long maks = qMaks(ab);
                    long min = ab <= 7 ? -maks : -maks - 1;
                    double langkah = langkah(ab, idxUnit[sf][ch][b]);
                    long[] q = new long[perSf];
                    for (int t = 0; t < perSf; t++) {
                        q[t] = Math.round(
                                sub[ch][b][sf * perSf + t] / langkah);
                        q[t] = Math.max(min, Math.min(maks, q[t]));
                    }
                    if (ab <= 10 && selPilih[ch][ab]
                            < maksSelArr[ab]) {
                        for (int t = 0; t < perSf; t++) {
                            int kode = MesinDtsHuffman.kode(ab,
                                    selPilih[ch][ab], (int) q[t]);
                            w.tulis(kode >> 5, kode & 31);
                        }
                    } else if (ab <= 7) {
                        // Kode blok: 4 digit basis level, digit
                        // sampel pertama paling tidak signifikan.
                        int level = LEVEL[ab - 1];
                        for (int g = 0; g < perSf / 4; g++) {
                            long indeks = 0, pangkat = 1;
                            for (int t = 0; t < 4; t++) {
                                indeks += (q[g * 4 + t] + maks)
                                        * pangkat;
                                pangkat *= level;
                            }
                            w.tulis(indeks, BIT_BLOK[ab - 1]);
                        }
                    } else {
                        int lebar = ab - 3;
                        for (int t = 0; t < perSf; t++)
                            w.tulis(q[t] & ((1L << lebar) - 1),
                                    lebar);
                    }
                }
            w.tulis(0xFFFF, 16); // DSYNC
        }
        if (w.totalBit > (long) byteFrame * 8)
            throw new IllegalStateException(
                    "Frame DTS kelebihan bit: " + w.totalBit);
        return w.selesai(byteFrame);
    }
}
