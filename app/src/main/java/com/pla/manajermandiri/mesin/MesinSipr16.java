package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.List;

/**
 * Dekoder SIPR/ACELP.NET mode 16 kHz tulisan sendiri:
 * bingkai 20 byte/160 sampel, dua subbingkai 80 sampel,
 * LPC orde-16 dari VQ LSF lima tahap dengan prediktor MA
 * terpilih, eksitasi adaptif pitch pecahan sepertiga
 * (sinc 40 tap), sepuluh pulsa tetap trek-5 yang diulang
 * per lag pitch, gain terprediksi dua orde, sintesis LP,
 * dan postfilter pelemahan pita dengan pencampuran 30
 * sampel pertama antarbingkai.
 */
final class MesinSipr16 {
    private MesinSipr16() {}

    private static final float[][] CB_LSF = {
        MesinSiprTabel16.CB_LSF1, MesinSiprTabel16.CB_LSF2,
        MesinSiprTabel16.CB_LSF3, MesinSiprTabel16.CB_LSF4,
        MesinSiprTabel16.CB_LSF5,
    };
    private static final int[] BIT_VQ = {7, 8, 7, 7, 7};
    private static final int[] BIT_PULSA =
            {4, 5, 4, 5, 4, 5, 4, 5, 4, 5};

    private static final class Keadaan {
        final float[] riwayatLsf = new float[16];
        final double[] riwayatLsp = new double[16];
        final float[] eksitasi = new float[640];
        final float[] sintesis = new float[16 + 160];
        final float[] riwayatSintesis = new float[16];
        final float[] riwayatEnergi = new float[2];
        float[] memSaring0 = new float[17];
        float[] memSaring1 = new float[17];
        final float[] memIir = new float[17];
        final float[] memPraTekan = new float[16];
        int lagSebelumnya = 180;

        Keadaan() {
            for (int i = 0; i < 16; i++)
                riwayatLsp[i] = Math.cos((i + 1) * Math.PI / 17);
        }
    }

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket)
            throws IOException {
        float[] mono = new float[paket.size() * 160];
        Keadaan k = new Keadaan();
        int pos = 0;
        for (byte[] pkt : paket) {
            if (pkt.length < 20) continue;
            dekodeBingkai(k, pkt, mono, pos);
            pos += 160;
        }
        if (pos == 0)
            throw new IOException("SIPR/ACELP.NET 16k tanpa "
                    + "paket 20 byte yang utuh");
        float[] isi = pos == mono.length ? mono
                : java.util.Arrays.copyOf(mono, pos);
        return MesinDekodePcm.hasilStereo(isi, 1, 16000,
                "RealMedia SIPR/ACELP.NET 16k", 0);
    }

    private static void dekodeBingkai(Keadaan k, byte[] pkt,
            float[] keluar, int keluarOff) {
        MesinAcelp.BitLe bit = new MesinAcelp.BitLe(pkt);
        int maPred = bit.ambil(1);
        int[] vq = new int[5];
        for (int i = 0; i < 5; i++) vq[i] = bit.ambil(BIT_VQ[i]);
        int[] lagIndeks = new int[2];
        int[] gainPitchIndeks = new int[2];
        int[][] pulsaIndeks = new int[2][10];
        int[] gainIndeks = new int[2];
        int[] bitLag = {9, 6};
        for (int s = 0; s < 2; s++) {
            lagIndeks[s] = bit.ambil(bitLag[s]);
            gainPitchIndeks[s] = bit.ambil(4);
            for (int j = 0; j < 10; j++)
                pulsaIndeks[s][j] = bit.ambil(BIT_PULSA[j]);
            gainIndeks[s] = bit.ambil(5);
        }
        // LSF dari VQ + prediktor MA + rata-rata.
        float[] sementara = new float[16];
        for (int i = 0; i < 4; i++)
            System.arraycopy(CB_LSF[i], vq[i] * 3, sementara,
                    i * 3, 3);
        System.arraycopy(CB_LSF[4], vq[4] * 4, sementara, 12,
                4);
        float bobot = MesinSiprTabel16.BOBOT_MA[maPred];
        float[] lsf = new float[16];
        for (int i = 0; i < 16; i++)
            lsf[i] = (1 - bobot) * sementara[i]
                    + bobot * k.riwayatLsf[i]
                    + MesinSiprTabel16.RATA_LSF[i];
        System.arraycopy(sementara, 0, k.riwayatLsf, 0, 16);
        MesinAcelp.jarakMinimumLsf(lsf, 0.00625 * Math.PI, 16);
        double[] lsp = new double[16];
        for (int i = 0; i < 16; i++) lsp[i] = Math.cos(lsf[i]);
        double[] lspPertama = new double[16];
        for (int i = 0; i < 16; i++)
            lspPertama[i] = (lsp[i] + k.riwayatLsp[i]) * 0.5;
        float[][] lpc = new float[2][16];
        MesinAcelp.lspKeLpc(lspPertama, lpc[0], 8);
        MesinAcelp.lspKeLpc(lsp, lpc[1], 8);
        System.arraycopy(lsp, 0, k.riwayatLsp, 0, 16);
        System.arraycopy(k.riwayatSintesis, 0, k.sintesis, 0,
                16);
        int eksOff = 292;
        for (int s = 0; s < 2; s++) {
            int lag3;
            if (s == 0) {
                lag3 = lagIndeks[0] < 390 ? lagIndeks[0] + 88
                        : 3 * lagIndeks[0] - 690;
            } else if (lagIndeks[1] < 62) {
                int min = MesinAcelp.jepit(k.lagSebelumnya - 10,
                        30, 281 - 19);
                lag3 = 3 * min + lagIndeks[1] - 2;
            } else {
                lag3 = 3 * k.lagSebelumnya;
            }
            float gainPitch = MesinSiprTabel16.CB_GAIN_PITCH[
                    gainPitchIndeks[s]];
            int lagPulsa = (lag3 + 1) * 10923 >> 15;
            k.lagSebelumnya = lagPulsa;
            int lagBulat = (lag3 + 2) * 10923 >> 15;
            int lagPecahan = lag3 + 2 - 3 * lagBulat;
            MesinAcelp.interpolasi(k.eksitasi, eksOff + s * 80,
                    k.eksitasi, eksOff + s * 80 - lagBulat + 1,
                    MesinSiprTabel16.SINC, 3, lagPecahan + 1,
                    10, 80);
            float[] vektorTetap = new float[80];
            isiPulsa(pulsaIndeks[s], vektorTetap,
                    Math.min(gainPitch, 1.0f), lagPulsa);
            float faktorGain = MesinSiprTabel16.CB_GAIN[
                    gainIndeks[s]];
            double energi = 0.01;
            for (float v : vektorTetap) energi += (double) v * v;
            double prediksi = 19.0 - 15.0
                    / (0.05 * Math.log(10) / Math.log(2))
                    + MesinSiprTabel16.PRED_ENERGI[0]
                            * k.riwayatEnergi[0]
                    + MesinSiprTabel16.PRED_ENERGI[1]
                            * k.riwayatEnergi[1];
            float gainTetap = (float) (faktorGain
                    * Math.sqrt(80) * Math.exp(Math.log(10) / 20
                            * prediksi) / Math.sqrt(energi));
            k.riwayatEnergi[1] = k.riwayatEnergi[0];
            k.riwayatEnergi[0] = (float) (20.0
                    * Math.log10(faktorGain));
            for (int j = 0; j < 80; j++)
                k.eksitasi[eksOff + s * 80 + j] = gainPitch
                        * k.eksitasi[eksOff + s * 80 + j]
                        + gainTetap * vektorTetap[j];
            MesinAcelp.sintesisLp(k.sintesis, 16 + s * 80,
                    lpc[s], k.eksitasi, eksOff + s * 80, 80, 16);
        }
        System.arraycopy(k.sintesis, 160, k.riwayatSintesis, 0,
                16);
        System.arraycopy(k.eksitasi, eksOff + 160 - 292,
                k.eksitasi, 0, 292);
        postfilter(k, keluar, keluarOff);
        System.arraycopy(lpc[1], 0, k.memIir, 0, 16);
    }

    /** Sepuluh pulsa trek-5, diulang tiap lag pitch. */
    private static void isiPulsa(int[] indeks, float[] vektor,
            float faktorPitch, int lag) {
        for (int i = 0; i < 5; i++) {
            int pos1 = 5 * (indeks[2 * i + 1] & 15) + i;
            int pos2 = 5 * (indeks[2 * i] & 15) + i;
            float tanda = (indeks[2 * i + 1] & 16) != 0
                    ? -1 : 1;
            tambahPulsa(vektor, pos1, tanda, faktorPitch, lag);
            tambahPulsa(vektor, pos2,
                    pos2 < pos1 ? -tanda : tanda, faktorPitch,
                    lag);
        }
    }

    private static void tambahPulsa(float[] vektor, int pos,
            float tanda, float faktorPitch, int lag) {
        if (lag <= 0 || pos >= vektor.length) return;
        float y = tanda;
        for (int x = pos; x < vektor.length; x += lag) {
            vektor[x] += y;
            y *= faktorPitch;
        }
    }

    /** Postfilter: pelemahan 0,5^i dan campur 30 sampel. */
    private static void postfilter(Keadaan k, float[] keluar,
            int keluarOff) {
        float[] pelebaran = MesinAcelp.pelebaran(0.5, 16);
        for (int i = 0; i < 16; i++)
            k.memSaring0[i] = k.memIir[i] * pelebaran[i];
        float[] sementara = new float[16 + 30];
        System.arraycopy(k.memPraTekan, 0, sementara, 0, 16);
        MesinAcelp.sintesisLp(sementara, 16, k.memSaring1,
                k.sintesis, 16, 30, 16);
        System.arraycopy(k.memPraTekan, 0, k.sintesis, 0, 16);
        MesinAcelp.sintesisLp(k.sintesis, 16, k.memSaring0,
                k.sintesis, 16, 30, 16);
        // Buffer keluar dengan riwayat 16 sampel di depan:
        // riwayat sintesis 30 sampel pertama menjadi
        // riwayat saringan untuk sisa bingkai.
        float[] keluarBuf = new float[16 + 160];
        System.arraycopy(k.sintesis, 16 + 30 - 16, keluarBuf,
                16 + 30 - 16, 16);
        MesinAcelp.sintesisLp(keluarBuf, 16 + 30, k.memSaring0,
                k.sintesis, 16 + 30, 160 - 30, 16);
        System.arraycopy(keluarBuf, 16, keluar, keluarOff, 160);
        System.arraycopy(keluar, keluarOff + 160 - 16,
                k.memPraTekan, 0, 16);
        float[] tukar = k.memSaring0;
        k.memSaring0 = k.memSaring1;
        k.memSaring1 = tukar;
        for (int i = 0; i < 30; i++) {
            double campuran = i / 30.0;
            keluar[keluarOff + i] = (float) (sementara[16 + i]
                    + campuran * (k.sintesis[16 + i]
                            - sementara[16 + i]));
        }
    }
}
