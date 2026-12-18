package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Dekoder Speex narrowband (8 kHz, frame 160 sampel, 4
 * subframe 40 sampel, LPC orde 10), ditulis sendiri mengikuti
 * spesifikasi terbuka Speex: submode 0 (DTX/derau nyaman),
 * 1 (vocoder), 2..8 CELP dengan codebook LSP/pitch/eksitasi
 * normatif di MesinSpeexTabel*. Keluaran tertunda satu
 * subframe seperti formatnya: subframe yang disintesis adalah
 * eksitasi subframe sebelumnya dengan LPC subframe sebelumnya.
 */
final class MesinSpeexNb extends MesinSpeexLapisan {
    private static final float[] SKALA_GAIN3 = {
            0.061130f, 0.163546f, 0.310413f, 0.428220f,
            0.555887f, 0.719055f, 0.938694f, 1.326874f};
    private static final float[] SKALA_GAIN1 = {0.70469f, 1.05127f};
    // Per submode 0..8: gain subframe (0/1/3 bit), LSP bitrate
    // rendah, tabel eksitasi, ukuran subvektor, bit bentuk.
    private static final int[] GAIN_SUB = {0, 0, 0, 1, 1, 3, 3, 3, 0};
    private static final boolean[] LSP_LBR = {
            false, true, true, true, true, false, false, false, true};
    private static final int[] UKUR_SUBVEK = {0, 0, 10, 10, 8, 5, 5, 5, 20};
    private static final int[] BIT_BENTUK = {0, 0, 4, 5, 7, 6, 8, 6, 5};

    private static final float[] GAIN_COMB = {
            0, -1, 0.6f, 0.55f, 0.45f, 0.25f, 0.15f, 0.05f, 0.5f};
    private static final int AWAL = 480; // posisi frame di riwayat
    private final float[] riwayat = new float[800];
    private final float[] memHp = new float[2];
    private int pitchSub;
    private float gainPitchSub;
    private final float[] memSp = new float[10];
    private final float[] interpQlpc = new float[10];
    private final float[] lspLama = new float[10];
    private boolean pertama = true;
    private float rmsExcTerakhir;
    // Keadaan vocoder submode 1.
    private float vocM1, vocM2, vocRata;
    private int vocGeser;

    MesinSpeexNb() {
        super(160);
    }

    private static byte[] tabelExc(int mode) {
        switch (mode) {
            case 2: return MesinSpeexTabelExc2.EXC_10_16;
            case 3: return MesinSpeexTabelExc2.EXC_10_32;
            case 4: return MesinSpeexTabelExc.EXC_8_128;
            case 5: case 7: return MesinSpeexTabelExc.EXC_5_64;
            case 6: return MesinSpeexTabelExc.EXC_5_256;
            case 8: return MesinSpeexTabelExc2.EXC_20_32;
            default: return null;
        }
    }

    @Override
    float[] dekodeFrame(MesinSpeexBit bit) throws IOException {
        int wb = bit.baca(1);
        int mode = bit.baca(4);
        if (wb != 0 || mode > 8)
            throw new IOException("Frame Speex narrowband rusak"
                    + " (mode " + mode + ")");
        System.arraycopy(riwayat, 160, riwayat, 0, 640);
        float[] out = new float[160];
        if (mode == 0) {
            dekodeDtx(out);
            return out;
        }
        float[] lsp = new float[10];
        MesinSpeexLsp.dekuantNb(lsp, bit, LSP_LBR[mode]);
        if (pertama) System.arraycopy(lsp, 0, lspLama, 0, 10);
        int olPitch = 0;
        float olKoef = 0;
        if (mode == 1 || mode == 2 || mode == 8)
            olPitch = 17 + bit.baca(7);
        if (mode == 1 || mode == 8)
            olKoef = bit.baca(4) * 0.066667f;
        float olGain = (float) Math.exp(bit.baca(5) / 3.5);
        if (mode == 1) dtx = bit.baca(4) == 15;
        else dtx = false;
        int pitchTerbaik = 40;
        float gainTerbaik = 0;
        float[][] akSub = new float[4][10];
        float[] interpLsp = new float[10];
        for (int sub = 0; sub < 4; sub++) {
            dekodeSubframe(bit, mode, sub, olPitch, olKoef, olGain);
            float tmp = gainPitchSub;
            if ((tmp > gainTerbaik
                    && Math.abs(2 * pitchTerbaik - pitchSub) >= 3
                    && Math.abs(3 * pitchTerbaik - pitchSub) >= 4
                    && Math.abs(4 * pitchTerbaik - pitchSub) >= 5)
                    || (tmp > 0.6f * gainTerbaik
                    && (Math.abs(pitchTerbaik - 2 * pitchSub) < 3
                    || Math.abs(pitchTerbaik - 3 * pitchSub) < 4
                    || Math.abs(pitchTerbaik - 4 * pitchSub) < 5))
                    || (0.67f * tmp > gainTerbaik
                    && (Math.abs(2 * pitchTerbaik - pitchSub) < 3
                    || Math.abs(3 * pitchTerbaik - pitchSub) < 4
                    || Math.abs(4 * pitchTerbaik - pitchSub) < 5))) {
                pitchTerbaik = pitchSub;
                if (tmp > gainTerbaik) gainTerbaik = tmp;
            }
            MesinSpeexLsp.interpolasi(lspLama, lsp, interpLsp, 10,
                    sub, 4, 0.002f);
            MesinSpeexLsp.keLpc(interpLsp, akSub[sub], 10);
            piGain[sub] = 1;
            for (int i = 0; i < 10; i += 2)
                piGain[sub] += akSub[sub][i + 1] - akSub[sub][i];
        }
        // Eksitasi yang disintesis tertunda satu subframe,
        // diperkuat comb perseptual bila submode memintanya.
        float[] excKuat = new float[160];
        if (GAIN_COMB[mode] > 0) {
            MesinSpeexComb.multicomb(riwayat, AWAL - 40, excKuat, 0,
                    pitchTerbaik, GAIN_COMB[mode]);
            MesinSpeexComb.multicomb(riwayat, AWAL + 40, excKuat, 80,
                    pitchTerbaik, GAIN_COMB[mode]);
        } else {
            System.arraycopy(riwayat, AWAL - 40, excKuat, 0, 160);
        }
        for (int sub = 0; sub < 4; sub++) {
            sintesis(excKuat, sub * 40, interpQlpc, 10, out,
                    sub * 40, 40, memSp);
            System.arraycopy(akSub[sub], 0, interpQlpc, 0, 10);
        }
        saringTinggi(out);
        System.arraycopy(lsp, 0, lspLama, 0, 10);
        pertama = false;
        rmsExcTerakhir = rms(riwayat, AWAL, 160);
        return out;
    }

    private void dekodeDtx(float[] out) {
        float[] ak = interpQlpc.clone();
        MesinSpeexLsp.lebarkan(ak, 10, 0.93f);
        float gain = rms(riwayat, AWAL, 160);
        for (int i = 0; i < 160; i++) {
            float e = derau() * gain;
            riwayat[AWAL + i] = e;
            inovasi[i] = e;
        }
        for (int sub = 0; sub < 4; sub++) {
            piGain[sub] = 1;
            excRms[sub] = gain;
        }
        sintesis(riwayat, AWAL, ak, 10, out, 0, 160, memSp);
        pertama = true;
    }

    /** Saring tinggi akhir narrowband (buang DC/rumble). */
    private void saringTinggi(float[] out) {
        for (int i = 0; i < out.length; i++) {
            float x = out[i];
            float y = 0.96446f * x + memHp[0];
            memHp[0] = memHp[1] - 1.92879f * x + 1.92683f * y;
            memHp[1] = 0.96446f * x - 0.93071f * y;
            out[i] = y;
        }
    }

    private void dekodeSubframe(MesinSpeexBit bit, int mode, int sub,
            int olPitch, float olKoef, float olGain) {
        int dasar = AWAL + sub * 40;
        float[] ea = new float[40];
        // Bagian adaptif (pitch).
        if (mode == 1 || mode == 8) {
            pitchSub = olPitch;
            gainPitchSub = Math.min(olKoef, 0.99f);
            float g = Math.min(olKoef, 0.99f);
            for (int n = 0; n < 40; n++) {
                int j = dasar + n - olPitch;
                ea[n] = g * (j < dasar ? riwayat[j] : ea[j - dasar]);
            }
        } else {
            int lag = mode == 2 ? olPitch : 17 + bit.baca(7);
            boolean nb = mode >= 5;
            int idx = bit.baca(nb ? 7 : 5);
            byte[] tabel = nb ? MesinSpeexTabelTinggi.GAIN_NB
                    : MesinSpeexTabelTinggi.GAIN_LBR;
            float g0 = (tabel[idx * 4] + 32) / 64f;
            float g1 = (tabel[idx * 4 + 1] + 32) / 64f;
            float g2 = (tabel[idx * 4 + 2] + 32) / 64f;
            pitchSub = lag;
            gainPitchSub = Math.abs(g1)
                    + (g0 > 0 ? g0 : -0.5f * g0)
                    + (g2 > 0 ? g2 : -0.5f * g2);
            for (int n = 0; n < 40; n++) {
                ea[n] = g2 * excLalu(dasar, n - lag - 1, lag)
                        + g1 * excLalu(dasar, n - lag, lag)
                        + g0 * excLalu(dasar, n - lag + 1, lag);
            }
        }
        // Gain inovasi subframe.
        float ener = olGain;
        if (GAIN_SUB[mode] == 3)
            ener = SKALA_GAIN3[bit.baca(3)] * olGain;
        else if (GAIN_SUB[mode] == 1)
            ener = SKALA_GAIN1[bit.baca(1)] * olGain;
        // Inovasi codebook tetap (atau derau pada vocoder).
        float[] innov = new float[40];
        if (mode == 1) {
            for (int i = 0; i < 40; i++) innov[i] = derau() * ener;
        } else {
            bacaInovasi(bit, mode, innov, ener);
            if (mode == 7) {
                float[] kedua = new float[40];
                bacaInovasi(bit, mode, kedua, ener * 0.454545f);
                for (int i = 0; i < 40; i++) innov[i] += kedua[i];
            }
        }
        System.arraycopy(innov, 0, inovasi, sub * 40, 40);
        if (mode == 1) {
            vocoder(innov, olPitch, olKoef, olGain, dasar);
        } else {
            for (int i = 0; i < 40; i++)
                riwayat[dasar + i] = ea[i] + innov[i];
        }
        excRms[sub] = rms(riwayat, dasar, 40);
    }

    /** Eksitasi lama relatif subframe; indeks yang masuk
     *  subframe ini diulang periodik dari riwayat sebelum
     *  subframe (kurangi lag sampai negatif). */
    private float excLalu(int dasar, int rel, int lag) {
        while (rel >= 0) rel -= lag;
        int j = dasar + rel;
        return j >= 0 ? riwayat[j] : 0;
    }

    private void bacaInovasi(MesinSpeexBit bit, int mode, float[] innov,
            float ener) {
        byte[] tabel = tabelExc(mode);
        int ukur = UKUR_SUBVEK[mode];
        int jumlah = 40 / ukur;
        for (int v = 0; v < jumlah; v++) {
            int idx = bit.baca(BIT_BENTUK[mode]);
            for (int i = 0; i < ukur; i++)
                innov[v * ukur + i] = tabel[idx * ukur + i]
                        * (ener / 32f);
        }
    }

    /** Vocoder submode 1: pulsa pitch dicampur derau inovasi. */
    private void vocoder(float[] innov, int pitch, float koef,
            float olGain, int dasar) {
        float g = Math.max(0, Math.min(1, 1.5f * (koef - 0.2f)));
        float amp = g * (float) Math.sqrt(2.0 * pitch) * olGain;
        for (int i = 0; i < 40; i++) {
            float pulsa = 0;
            if (vocGeser <= 0) {
                pulsa = amp;
                vocGeser = pitch;
            }
            vocGeser--;
            float e = 0.7f * pulsa + 0.3f * vocM1
                    + (1 - 0.85f * g) * innov[i] - 0.15f * g * vocM2;
            vocM1 = pulsa;
            vocM2 = innov[i];
            vocRata = 0.8f * vocRata + 0.2f * e;
            riwayat[dasar + i] = e - vocRata;
        }
    }

}
