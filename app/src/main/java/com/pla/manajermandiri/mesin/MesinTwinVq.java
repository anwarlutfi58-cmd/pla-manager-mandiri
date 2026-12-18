package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Dekoder VQF TwinVQ tulisan sendiri: bingkai pendek/
 * sedang/panjang menurut tipe jendela, spektrum dari dua
 * codebook vektor terpermutasi, amplop bark dengan
 * riwayat, komponen puncak periodik (PPC) pada bingkai
 * panjang, amplop LPC dari LSP terkuantisasi belah,
 * lalu IMDCT berjendela sinus dengan tumpang-tindih.
 * Sembilan mode laju sampel/bitrate formatnya didukung;
 * dua paket pertama dibuang seperti lazimnya dekoder
 * ini untuk menghangatkan riwayat.
 */
final class MesinTwinVq {
    private MesinTwinVq() {}

    static final int PENDEK = 0;
    static final int SEDANG = 1;
    static final int PANJANG = 2;
    static final int PPC = 3;
    private static final int[] WTYPE_KE_FTYPE =
            {2, 2, 0, 2, 1, 2, 2, 1, 1};

    static short[] codebook;
    static float[] lspCodebook;

    static synchronized void siapkanTabel() {
        if (codebook != null) return;
        String[] bagian = {MesinTwinVqTabel1.BAGIAN0,
                MesinTwinVqTabel2.BAGIAN1,
                MesinTwinVqTabel3.BAGIAN2,
                MesinTwinVqTabel4.BAGIAN3,
                MesinTwinVqTabel5.BAGIAN4,
                MesinTwinVqTabel6.BAGIAN5};
        int total = 0;
        byte[][] mentah = new byte[bagian.length][];
        for (int i = 0; i < bagian.length; i++) {
            mentah[i] = Base64.getDecoder().decode(bagian[i]);
            total += mentah[i].length;
        }
        codebook = new short[total / 2];
        int pos = 0;
        for (byte[] b : mentah)
            for (int i = 0; i + 1 < b.length; i += 2)
                codebook[pos++] = (short) ((b[i] << 8)
                        | (b[i + 1] & 0xFF));
        byte[] lspMentah = Base64.getDecoder()
                .decode(MesinTwinVqTabelLsp.LSP);
        lspCodebook = new float[lspMentah.length / 4];
        for (int i = 0; i < lspCodebook.length; i++) {
            int bit = (lspMentah[i * 4] & 0xFF) << 24
                    | (lspMentah[i * 4 + 1] & 0xFF) << 16
                    | (lspMentah[i * 4 + 2] & 0xFF) << 8
                    | (lspMentah[i * 4 + 3] & 0xFF);
            lspCodebook[i] = Float.intBitsToFloat(bit);
        }
    }

    static final class Bit {
        final byte[] b;
        int posBit;

        Bit(byte[] b, int mulaiBit) {
            this.b = b;
            this.posBit = mulaiBit;
        }

        int ambil(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                v <<= 1;
                int p = posBit++;
                if (p / 8 < b.length)
                    v |= (b[p / 8] >> (7 - p % 8)) & 1;
            }
            return v;
        }
    }

    static final class Keadaan {
        final int[] moda;
        final int kanal;
        final int fs;
        final int bitrate;
        final int ukuran;
        final int[][] permut = new int[4][4096];
        final int[][] panjang = new int[4][2];
        final int[] panjangBerubah = new int[4];
        final int[][][] bitSpektrum = new int[2][4][2];
        final int[] bitSpektrumBerubah = new int[4];
        final int[] nDiv = new int[4];
        final float[][] riwayatLsp = new float[2][20];
        final float[][][] riwayatBark = new float[3][2][40];
        float[] spektrum;
        float[] bingkaiKini;
        float[] bingkaiLalu;
        final int[] posisiBlokTerakhir = new int[2];
        final float[][] cosTab = new float[3][];

        Keadaan(int[] moda, int kanal, int fs, int bitrate) {
            this.moda = moda;
            this.kanal = kanal;
            this.fs = fs;
            this.bitrate = bitrate;
            this.ukuran = moda[2];
            for (int i = 0; i < 3; i++)
                for (int ch = 0; ch < 2; ch++)
                    java.util.Arrays.fill(riwayatBark[i][ch],
                            0.1f);
            spektrum = new float[2 * ukuran * kanal];
            bingkaiKini = new float[2 * ukuran * kanal];
            bingkaiLalu = new float[2 * ukuran * kanal];
            for (int i = 0; i < 3; i++) {
                int m = 4 * ukuran / sub(i);
                cosTab[i] = new float[m / 4];
                double frek = 2 * Math.PI / m;
                for (int j = 0; j <= m / 8; j++)
                    cosTab[i][j] = (float) Math.cos(
                            (2 * j + 1) * frek);
                for (int j = 1; j < m / 8; j++)
                    cosTab[i][m / 4 - j] = cosTab[i][j];
            }
            siapkanParameterBit();
        }

        int sub(int ftype) { return moda[15 + ftype * 9]; }

        private void siapkanParameterBit() {
            int totalBit = bitrate * ukuran / fs;
            int bitLsp = kanal * (moda[5] + moda[6]
                    + moda[8] * moda[7]);
            int bitPpc = kanal * (moda[13] + moda[11]
                    + moda[10]);
            int[] tanpaUtama = new int[3];
            int[] bitBark = new int[3];
            for (int i = 0; i < 3; i++)
                bitBark[i] = kanal * (moda[15 + i * 9 + 4]
                        * moda[15 + i * 9 + 5] + 1);
            tanpaUtama[2] = bitBark[2] + bitLsp + bitPpc + 4
                    + kanal * 8;
            for (int i = 0; i < 2; i++)
                tanpaUtama[i] = bitLsp + kanal * 8 + 4
                        + sub(i) * (bitBark[i] + kanal * 5);
            for (int i = 0; i < 4; i++) {
                int ukuranBit, ukuranVektor;
                if (i == 3) {
                    ukuranBit = kanal * moda[11];
                    ukuranVektor = kanal * moda[12];
                } else {
                    ukuranBit = totalBit - tanpaUtama[i];
                    ukuranVektor = kanal * ukuran;
                }
                nDiv[i] = (ukuranBit + 13) / 14;
                int naik = (ukuranBit + nDiv[i] - 1) / nDiv[i];
                int turun = ukuranBit / nDiv[i];
                int jmlTurun = naik * nDiv[i] - ukuranBit;
                int jmlNaik = nDiv[i] - jmlTurun;
                bitSpektrum[0][i][0] = (naik + 1) / 2;
                bitSpektrum[1][i][0] = naik / 2;
                bitSpektrum[0][i][1] = (turun + 1) / 2;
                bitSpektrum[1][i][1] = turun / 2;
                bitSpektrumBerubah[i] = jmlNaik;
                naik = (ukuranVektor + nDiv[i] - 1) / nDiv[i];
                turun = ukuranVektor / nDiv[i];
                jmlTurun = naik * nDiv[i] - ukuranVektor;
                jmlNaik = nDiv[i] - jmlTurun;
                panjang[i][0] = naik;
                panjang[i][1] = turun;
                panjangBerubah[i] = jmlNaik;
            }
            for (int f = 0; f < 4; f++) buatPermutasi(f);
        }

        private void buatPermutasi(int ftype) {
            int ukuranBlok, jmlBlok;
            if (ftype == PPC) {
                jmlBlok = kanal;
                ukuranBlok = moda[12];
            } else {
                jmlBlok = kanal * sub(ftype);
                ukuranBlok = ukuran / sub(ftype);
            }
            int[] sementara = new int[4096];
            int numVect = nDiv[ftype];
            for (int i = 0; i < panjang[ftype][0]; i++) {
                int geser;
                if (jmlBlok == 1
                        || (ftype == PANJANG
                                && numVect % jmlBlok != 0)
                        || (ftype != PANJANG && (numVect & 1) != 0)
                        || i == panjang[ftype][1])
                    geser = 0;
                else if (ftype == PANJANG) geser = i;
                else geser = i * i;
                for (int j = 0; j < numVect
                        && j + numVect * i
                                < ukuranBlok * jmlBlok; j++)
                    sementara[i * numVect + j] = i * numVect
                            + (j + geser) % numVect;
            }
            int hitung = 0;
            for (int i = 0; i < numVect; i++)
                for (int j = 0; j < panjang[ftype][
                        i >= panjangBerubah[ftype] ? 1 : 0]; j++)
                    permut[ftype][hitung++] =
                            sementara[j * numVect + i];
            int total = jmlBlok * ukuranBlok;
            int[] salin = permut[ftype].clone();
            for (int i = 0; i < total; i++)
                permut[ftype][i] = ukuranBlok
                        * (salin[i] % jmlBlok)
                        + salin[i] / jmlBlok;
        }
    }

    static MesinDekodePcm.Hasil dekode(byte[] data, int mulai,
            int kanal, int kbps, int isampf)
            throws IOException {
        siapkanTabel();
        int fs = isampf == 44 ? 44100 : isampf == 22 ? 22050
                : isampf == 11 ? 11025 : isampf * 1000;
        int ibps = kanal > 0 ? kbps / kanal : 0;
        int[] moda = null;
        for (int[] m : MesinTwinVqMode.MODA)
            if (m[0] == isampf && m[1] == ibps) moda = m;
        if (moda == null || kanal < 1 || kanal > 2)
            throw new IOException("VQF TwinVQ " + kbps
                    + " kbps, " + fs + " Hz, " + kanal
                    + " kanal mode belum didukung");
        int bitrate = kbps * 1000;
        int bitBingkai = bitrate * moda[2] / fs;
        int jmlBingkai = (data.length - mulai) * 8 / bitBingkai;
        Keadaan k = new Keadaan(moda, kanal, fs, bitrate);
        List<Float> keluar = new ArrayList<>();
        for (int f = 0; f < jmlBingkai; f++) {
            Bit bit = new Bit(data, mulai * 8 + f * bitBingkai);
            float[] hasil = dekodeBingkai(k, bit);
            if (f >= 2)
                for (float v : hasil) keluar.add(v);
        }
        float[] antar = new float[keluar.size()];
        for (int i = 0; i < antar.length; i++)
            antar[i] = keluar.get(i);
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                "VQF TwinVQ " + kbps + " kbps", 0);
    }

    private static float[] dekodeBingkai(Keadaan k, Bit bit)
            throws IOException {
        int tipeJendela = bit.ambil(4);
        if (tipeJendela > 8)
            throw new IOException("VQF tipe jendela rusak");
        int ftype = WTYPE_KE_FTYPE[tipeJendela];
        int sub = k.sub(ftype);
        int[] koefUtama = bacaCodebook(k, bit, ftype);
        int[][][] bark = new int[2][16][4];
        int[][] barkRiwayat = new int[2][16];
        for (int ch = 0; ch < k.kanal; ch++)
            for (int j = 0; j < sub; j++)
                for (int c = 0; c < k.moda[15 + ftype * 9 + 4];
                        c++)
                    bark[ch][j][c] = bit.ambil(
                            k.moda[15 + ftype * 9 + 5]);
        for (int ch = 0; ch < k.kanal; ch++)
            for (int j = 0; j < sub; j++)
                barkRiwayat[ch][j] = bit.ambil(1);
        int[] gainBit = new int[2];
        int[] subGainBit = new int[32];
        for (int ch = 0; ch < k.kanal; ch++) {
            gainBit[ch] = bit.ambil(8);
            if (ftype != PANJANG)
                for (int j = 0; j < sub; j++)
                    subGainBit[ch * sub + j] = bit.ambil(5);
        }
        int[] lpcHist = new int[2];
        int[] lpc1 = new int[2];
        int[][] lpc2 = new int[2][4];
        for (int ch = 0; ch < k.kanal; ch++) {
            lpcHist[ch] = bit.ambil(k.moda[5]);
            lpc1[ch] = bit.ambil(k.moda[6]);
            for (int j = 0; j < k.moda[8]; j++)
                lpc2[ch][j] = bit.ambil(k.moda[7]);
        }
        int[] koefPpc = null;
        int[] pCoef = new int[2];
        int[] gCoef = new int[2];
        if (ftype == PANJANG) {
            koefPpc = bacaCodebook(k, bit, PPC);
            for (int ch = 0; ch < k.kanal; ch++) {
                pCoef[ch] = bit.ambil(k.moda[10]);
                gCoef[ch] = bit.ambil(k.moda[13]);
            }
        }
        MesinTwinVqSpektrum.dekode(k, ftype, koefUtama, bark,
                barkRiwayat, gainBit, subGainBit, lpcHist, lpc1,
                lpc2, koefPpc, pCoef, gCoef);
        float[] hasil = MesinTwinVqSintesis.keluaran(k, ftype,
                tipeJendela);
        float[] tukar = k.bingkaiKini;
        k.bingkaiKini = k.bingkaiLalu;
        k.bingkaiLalu = tukar;
        return hasil;
    }

    private static int[] bacaCodebook(Keadaan k, Bit bit,
            int ftype) {
        int[] hasil = new int[k.nDiv[ftype] * 2];
        for (int i = 0; i < k.nDiv[ftype]; i++) {
            int bagian = i >= k.bitSpektrumBerubah[ftype] ? 1 : 0;
            hasil[i * 2] = bit.ambil(
                    k.bitSpektrum[0][ftype][bagian]);
            hasil[i * 2 + 1] = bit.ambil(
                    k.bitSpektrum[1][ftype][bagian]);
        }
        return hasil;
    }
}
