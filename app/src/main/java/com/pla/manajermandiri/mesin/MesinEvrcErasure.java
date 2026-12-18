package com.pla.manajermandiri.mesin;

/**
 * Penghapusan bingkai EVRC tulisan sendiri: LSP memudar
 * ke rata-rata, eksitasi adaptif diteruskan dengan gain
 * rata-rata yang memudar (atau energi kuantisasi bila
 * laju valid terakhir seperdelapan), sintesis, dan
 * postfilter, supaya paket hilang/rusak tidak memutus
 * bunyi secara kasar.
 */
final class MesinEvrcErasure {
    private MesinEvrcErasure() {}

    private static final float[] DELAY_ESTIMASI =
            {55.0f, 80.0f, 39.0f, 71.0f, 33.0f};

    static void bingkai(MesinEvrc.Keadaan k, float[] keluar,
            int keluarOff) {
        for (int i = 0; i < 10; i++)
            k.lspf[i] = k.laju != MesinEvrc.KUANT
                    ? k.lspfLalu[i] * 0.875f
                            + 0.125f * (i + 1) * 0.048f
                    : k.lspfLalu[i];
        if (k.galatLalu) k.rataGainAdaptif *= 0.75f;
        if (k.laju == MesinEvrc.PENUH)
            System.arraycopy(k.pitch, 0, k.pitchCadangan, 0,
                    128);
        k.laju = k.lajuValidTerakhir == MesinEvrc.KUANT
                ? MesinEvrc.KUANT : MesinEvrc.PENUH;
        float[] idelay = new float[3];
        if (k.laju == MesinEvrc.PENUH
                || k.laju == MesinEvrc.SETENGAH) {
            k.delayPitch = k.delayPitchLalu;
        } else {
            idelay[0] = idelay[1] = idelay[2] = 20;
            float jumlah = 0;
            for (int i = 0; i < 3; i++)
                jumlah += MesinEvrcTabel.KUANTISASI_ENERGI[
                        k.gainEnergiLalu * 3 + i];
            jumlah = (float) Math.pow(10, jumlah / 3);
            for (int i = 0; i < 3; i++)
                k.vektorEnergi[i] = jumlah;
        }
        if (Math.abs(k.delayPitch - k.delayPitchLalu) > 15)
            k.delayPitchLalu = k.delayPitch;
        int posKeluar = keluarOff;
        for (int s = 0; s < 3; s++) {
            int ukuranSub = MesinEvrc.UKURAN_SUB[s];
            float[] ilspf = MesinEvrc.interpolasiLsp(k, s);
            if (k.laju != MesinEvrc.KUANT) {
                if (k.rataGainAdaptif < 0.3f) {
                    idelay[0] = DELAY_ESTIMASI[s];
                    idelay[1] = DELAY_ESTIMASI[s + 1];
                    idelay[2] = DELAY_ESTIMASI[s + 2];
                } else {
                    MesinEvrc.interpolasiDelay(idelay,
                            k.delayPitch, k.delayPitchLalu, s);
                }
            }
            int lagPitch = Math.round(
                    (idelay[1] + idelay[0]) / 2.0f);
            float[] ilpc = MesinEvrc.koefPrediktor(ilspf);
            if (k.laju != MesinEvrc.KUANT) {
                MesinEvrc.eksitasiAdaptif(k, k.rataGainAdaptif,
                        idelay, ukuranSub);
                for (int j = 0; j < ukuranSub; j++)
                    k.pitch[128 + j] *= k.skalaPudar;
                k.skalaPudar = Math.max(k.skalaPudar - 0.05f, 0);
            } else {
                for (int j = 0; j < ukuranSub; j++)
                    k.pitch[128 + j] = k.vektorEnergi[s];
            }
            MesinEvrc.geserPitch(k, ukuranSub);
            if (k.laju != MesinEvrc.KUANT
                    && k.rataGainAdaptif < 0.4f) {
                float f = 0.1f * k.rataGainTetap;
                for (int j = 0; j < ukuranSub; j++)
                    k.pitch[128 + j] += f;
            } else if (k.laju == MesinEvrc.KUANT) {
                for (int j = 0; j < ukuranSub; j++)
                    k.pitch[128 + j] = k.vektorEnergi[s];
            }
            float[] sementara = new float[54];
            MesinEvrc.sintesis(k.pitch, 128, ilpc,
                    k.memSintesis, ukuranSub, sementara, 0);
            MesinEvrcPostfilter.saring(k, sementara, ilpc,
                    keluar, posKeluar, lagPitch, ukuranSub);
            posKeluar += ukuranSub;
        }
    }
}
