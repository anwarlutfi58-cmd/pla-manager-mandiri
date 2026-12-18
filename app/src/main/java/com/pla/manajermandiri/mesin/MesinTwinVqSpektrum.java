package com.pla.manajermandiri.mesin;

/**
 * Dekode spektrum TwinVQ tulisan sendiri: dekuantisasi
 * dua codebook terpermutasi, gain mu-law, amplop bark,
 * PPC, dan amplop LPC dari LSP (lanjutan MesinTwinVq).
 */
final class MesinTwinVqSpektrum {
    private MesinTwinVqSpektrum() {}

    static float muLawBalik(float y, float klip, float mu) {
        y = Math.max(-1, Math.min(1, y / klip));
        return (float) (klip * Math.signum(y)
                * (Math.exp(Math.log(1 + mu) * Math.abs(y)) - 1)
                / mu);
    }

    static void dekode(MesinTwinVq.Keadaan k, int ftype,
            int[] koefUtama, int[][][] bark, int[][] barkRiwayat,
            int[] gainBit, int[] subGainBit, int[] lpcHist,
            int[] lpc1, int[][] lpc2, int[] koefPpc,
            int[] pCoef, int[] gCoef) {
        int sub = k.sub(ftype);
        int ukuranBlok = k.ukuran / sub;
        dekuantisasi(k, koefUtama, k.spektrum, ftype,
                k.moda[15 + ftype * 9 + 6],
                k.moda[15 + ftype * 9 + 7],
                k.moda[15 + ftype * 9 + 8]);
        float[] gain = new float[32];
        float langkah = 13000.0f / 255;
        float subLangkah = 4500.0f / 31;
        if (ftype == MesinTwinVq.PANJANG) {
            for (int ch = 0; ch < k.kanal; ch++)
                gain[ch] = (1.0f / 8192) * muLawBalik(
                        langkah * 0.5f + langkah * gainBit[ch],
                        13000, 100);
        } else {
            for (int ch = 0; ch < k.kanal; ch++) {
                float nilai = (1.0f / (1 << 23)) * muLawBalik(
                        langkah * 0.5f + langkah * gainBit[ch],
                        13000, 100);
                for (int j = 0; j < sub; j++)
                    gain[ch * sub + j] = nilai * muLawBalik(
                            subLangkah * 0.5f + subLangkah
                                    * subGainBit[ch * sub + j],
                            4500, 100);
            }
        }
        float[] bentukPpc = new float[60 * 2 * 4];
        if (ftype == MesinTwinVq.PANJANG) {
            int cbLenP = (k.nDiv[3] + k.moda[12] * k.kanal - 1)
                    / k.nDiv[3];
            dekuantisasi(k, koefPpc, bentukPpc, MesinTwinVq.PPC,
                    k.moda[9], k.moda[9] + cbLenP * 64, cbLenP);
        }
        float[] sementara = new float[k.ukuran];
        for (int ch = 0; ch < k.kanal; ch++) {
            int potong = k.ukuran * ch;
            for (int j = 0; j < sub; j++) {
                amplopBark(k, bark[ch][j], barkRiwayat[ch][j],
                        ch, sementara, gain[sub * ch + j], ftype);
                for (int i = 0; i < ukuranBlok; i++)
                    k.spektrum[potong + ukuranBlok * j + i]
                            *= sementara[i];
            }
            if (ftype == MesinTwinVq.PANJANG)
                dekodePpc(k, pCoef[ch], gCoef[ch], bentukPpc,
                        ch * k.moda[12], k.spektrum, potong);
            float[] lsp = dekodeLsp(k, lpc1[ch], lpc2[ch],
                    lpcHist[ch], ch);
            float[] lpc = new float[k.ukuran];
            MesinTwinVqSintesis.spektrumLpcBalik(k, lsp, ftype,
                    lpc);
            for (int j = 0; j < sub; j++)
                for (int i = 0; i < ukuranBlok; i++)
                    k.spektrum[potong + ukuranBlok * j + i]
                            *= lpc[i];
        }
    }

    private static void dekuantisasi(MesinTwinVq.Keadaan k,
            int[] bitCodebook, float[] keluar, int ftype,
            int cb0Off, int cb1Off, int cbLen) {
        int pos = 0;
        for (int i = 0; i < k.nDiv[ftype]; i++) {
            int tanda0 = 1, tanda1 = 1;
            int panjang = k.panjang[ftype][
                    i >= k.panjangBerubah[ftype] ? 1 : 0];
            int bagian = i >= k.bitSpektrumBerubah[ftype] ? 1 : 0;
            int tmp0 = bitCodebook[i * 2];
            if (k.bitSpektrum[0][ftype][bagian] == 7) {
                if ((tmp0 & 0x40) != 0) tanda0 = -1;
                tmp0 &= 0x3F;
            }
            int tmp1 = bitCodebook[i * 2 + 1];
            if (k.bitSpektrum[1][ftype][bagian] == 7) {
                if ((tmp1 & 0x40) != 0) tanda1 = -1;
                tmp1 &= 0x3F;
            }
            for (int j = 0; j < panjang; j++)
                keluar[k.permut[ftype][pos + j]] = tanda0
                        * MesinTwinVq.codebook[cb0Off
                                + tmp0 * cbLen + j]
                        + tanda1 * MesinTwinVq.codebook[cb1Off
                                + tmp1 * cbLen + j];
            pos += panjang;
        }
    }

    private static void amplopBark(MesinTwinVq.Keadaan k,
            int[] masuk, int pakaiRiwayat, int ch, float[] keluar,
            float gain, int ftype) {
        float[] riwayat = k.riwayatBark[ftype][ch];
        float nilai = new float[]{0.4f, 0.35f, 0.28f}[ftype];
        int nKoef = k.moda[15 + ftype * 9 + 4];
        int panjangCb = k.moda[15 + ftype * 9 + 2] / nKoef;
        short[] tabelBark = MesinTwinVqMode.BARK[
                k.moda[15 + ftype * 9 + 1]];
        int idx = 0, pos = 0;
        for (int i = 0; i < panjangCb; i++)
            for (int j = 0; j < nKoef; j++, idx++) {
                float tmp = MesinTwinVq.codebook[
                        k.moda[15 + ftype * 9 + 3]
                                + panjangCb * masuk[j] + i]
                        * (1.0f / 4096);
                float st = pakaiRiwayat != 0
                        ? (1 - nilai) * tmp + nilai * riwayat[idx]
                                + 1
                        : tmp + 1;
                riwayat[idx] = tmp;
                if (st < -1) st = 1;
                for (int n = 0; n < tabelBark[idx]; n++)
                    keluar[pos++] = st * gain;
            }
    }

    private static float[] dekodeLsp(MesinTwinVq.Keadaan k,
            int idx1, int[] idx2, int histIdx, int ch) {
        int nLsp = k.moda[3];
        int cbOff = k.moda[4];
        int cb2Off = cbOff + (1 << k.moda[6]) * nLsp;
        int cb3Off = cb2Off + (1 << k.moda[7]) * nLsp;
        int[] pembulatan = {-2, k.moda[8] == 4 ? -2 : 1,
                k.moda[8] == 4 ? -2 : 1, 0};
        float[] lsp = new float[nLsp];
        int j = 0;
        for (int i = 0; i < k.moda[8]; i++) {
            int akhir = ((i + 1) * nLsp + pembulatan[i])
                    / k.moda[8];
            for (; j < akhir; j++)
                lsp[j] = MesinTwinVq.lspCodebook[cbOff
                        + idx1 * nLsp + j]
                        + MesinTwinVq.lspCodebook[cb2Off
                                + idx2[i] * nLsp + j];
        }
        aturUlangLsp(lsp, 0.0001f);
        float[] riwayat = k.riwayatLsp[ch];
        for (int i = 0; i < nLsp; i++) {
            float koefHist = MesinTwinVq.lspCodebook[cb3Off
                    + histIdx * nLsp + i];
            float tmp = riwayat[i] * koefHist;
            riwayat[i] = lsp[i];
            lsp[i] = lsp[i] * (1 - koefHist) + tmp;
        }
        aturUlangLsp(lsp, 0.0001f);
        aturUlangLsp(lsp, 0.000095f);
        java.util.Arrays.sort(lsp);
        return lsp;
    }

    private static void aturUlangLsp(float[] lsp, float jarakMin) {
        for (int i = 1; i < lsp.length; i++)
            if (lsp[i] - lsp[i - 1] < jarakMin) {
                float rata = (lsp[i] + lsp[i - 1]) * 0.5f;
                lsp[i - 1] = rata - jarakMin * 0.5f;
                lsp[i] = rata + jarakMin * 0.5f;
            }
    }

    private static int bagiBulat(int a, int b) {
        return (a + b / 2) / b;
    }

    private static int operasiRusak(int a, int b) {
        int x = a * b + 200;
        if (x % 400 != 0 || b % 5 != 0) return x / 400;
        x /= 400;
        int ukuran = MesinTwinVqMode.PEMBULATAN[b / 5][0];
        byte[] tabel = MesinTwinVqMode.TABEL_PEMBULATAN[
                MesinTwinVqMode.PEMBULATAN[b / 5][1]];
        int log = 31 - Integer.numberOfLeadingZeros(
                2 * (x - 1) / ukuran);
        return x - tabel[ukuran * log + (x - 1) % ukuran];
    }

    private static void dekodePpc(MesinTwinVq.Keadaan k,
            int koefPeriode, int koefGain, float[] bentuk,
            int bentukOff, float[] bicara, int bicaraOff) {
        int isampf = k.fs / 1000;
        int ibps = k.bitrate / (1000 * k.kanal);
        int periodeMin = bagiBulat(80 * k.ukuran, isampf);
        int periodeMaks = bagiBulat(480 * k.ukuran, isampf);
        int rentang = periodeMaks - periodeMin;
        float langkahGain = 25000.0f / ((1 << k.moda[13]) - 1);
        float gainPpc = 1.0f / 8192 * muLawBalik(
                langkahGain * koefGain + langkahGain / 2,
                25000, 200);
        int periode = periodeMin + bagiBulat(koefPeriode
                * rentang, (1 << k.moda[10]) - 1);
        int lebar;
        if (isampf == 22 && ibps == 32)
            lebar = bagiBulat((periode + 800) * k.moda[14],
                    400 * k.ukuran);
        else
            lebar = periode * k.moda[14] / (400 * k.ukuran);
        int panjang = k.moda[12];
        int posBentuk = bentukOff;
        for (int i = 0; i < lebar / 2; i++)
            bicara[bicaraOff + i] += gainPpc
                    * bentuk[posBentuk++];
        int i;
        for (i = 1; i < bagiBulat(panjang, lebar); i++) {
            int tengah = operasiRusak(periode, i);
            for (int j = -lebar / 2; j < (lebar + 1) / 2; j++)
                bicara[bicaraOff + j + tengah] += gainPpc
                        * bentuk[posBentuk++];
        }
        int tengah = operasiRusak(periode, i);
        for (int j = -lebar / 2; j < (lebar + 1) / 2
                && posBentuk < bentukOff + panjang; j++)
            bicara[bicaraOff + j + tengah] += gainPpc
                    * bentuk[posBentuk++];
    }
}
