package com.pla.manajermandiri.mesin;

/**
 * Postfilter adaptif EVRC tulisan sendiri: kompensasi
 * tilt, saringan residu jangka pendek, postfilter
 * jangka panjang berbasis korelasi residu pada lag
 * terbaik, dan penyesuaian gain, per subbingkai.
 * Koefisien per laju {tilt, gain jangka panjang,
 * pelebaran residu, pelebaran sintesis}.
 */
final class MesinEvrcPostfilter {
    private MesinEvrcPostfilter() {}

    private static final float[][] KOEF = {
        {0, 0, 0, 0},          // senyap
        {0, 0, 0.57f, 0.57f},  // kuantisasi
        {0, 0, 0, 0},          // seperempat
        {0.35f, 0.50f, 0.50f, 0.75f}, // setengah
        {0.20f, 0.50f, 0.57f, 0.75f}, // penuh
    };

    static void saring(MesinEvrc.Keadaan k, float[] masuk,
            float[] koef, float[] keluar, int keluarOff,
            int idx, int panjang) {
        float[] pfc = KOEF[k.laju];
        float[] koef1 = new float[10];
        float[] koef2 = new float[10];
        MesinEvrc.pelebaranPita(koef1, koef, pfc[2]);
        MesinEvrc.pelebaranPita(koef2, koef, pfc[3]);
        float tilt = pfc[0];
        float jumlah = 0;
        for (int i = 0; i < panjang - 1; i++)
            jumlah += masuk[i] * masuk[i + 1];
        if (jumlah < 0) tilt = 0;
        float[] gores = new float[54];
        for (int i = 0; i < panjang; i++) {
            gores[i] = masuk[i] - tilt * k.terakhir;
            k.terakhir = masuk[i];
        }
        saringanResidu(k.residuPostfilter, 128, gores, koef1,
                k.memFirPostfilter, panjang);
        int terbaik = idx;
        float jumlahTerbaik = 0;
        for (int i = Math.min(20, idx - 3);
                i <= Math.max(120, idx + 3); i++) {
            float korelasi = 0;
            for (int n = 128; n < 128 + panjang; n++)
                korelasi += k.residuPostfilter[n]
                        * k.residuPostfilter[n - i];
            if (korelasi > jumlahTerbaik) {
                jumlahTerbaik = korelasi;
                terbaik = i;
            }
        }
        float energiTertunda = 0, korelasi = 0;
        for (int i = 128; i < 128 + panjang; i++) {
            float tertunda = k.residuPostfilter[i - terbaik];
            energiTertunda += tertunda * tertunda;
            korelasi += k.residuPostfilter[i] * tertunda;
        }
        float[] sementara = new float[54];
        if (korelasi * energiTertunda == 0
                || k.laju == MesinEvrc.KUANT) {
            System.arraycopy(k.residuPostfilter, 128, sementara,
                    0, panjang);
        } else {
            float gamma = korelasi / energiTertunda;
            if (gamma < 0.5f) {
                System.arraycopy(k.residuPostfilter, 128,
                        sementara, 0, panjang);
            } else {
                gamma = Math.min(gamma, 1.0f);
                for (int i = 0; i < panjang; i++)
                    sementara[i] = k.residuPostfilter[128 + i]
                            + gamma * pfc[1]
                                    * k.residuPostfilter[
                                            128 + i - terbaik];
            }
        }
        System.arraycopy(sementara, 0, gores, 0, panjang);
        float[] mem = k.memIirPostfilter.clone();
        MesinEvrc.sintesis(gores, 0, koef2, mem, panjang,
                gores, 0);
        float energiMasuk = 0, energiGores = 0;
        for (int i = 0; i < panjang; i++) {
            energiMasuk += masuk[i] * masuk[i];
            energiGores += gores[i] * gores[i];
        }
        float gain = energiGores != 0
                ? (float) Math.sqrt(energiMasuk / energiGores)
                : 1.0f;
        for (int i = 0; i < panjang; i++) sementara[i] *= gain;
        MesinEvrc.sintesis(sementara, 0, koef2,
                k.memIirPostfilter, panjang, keluar, keluarOff);
        System.arraycopy(k.residuPostfilter, panjang,
                k.residuPostfilter, 0, 128);
    }

    private static void saringanResidu(float[] keluar,
            int keluarOff, float[] masuk, float[] koef,
            float[] mem, int panjang) {
        for (int i = 0; i < panjang; i++) {
            float jumlah = masuk[i];
            for (int j = 9; j > 0; j--) {
                jumlah += koef[j] * mem[j];
                mem[j] = mem[j - 1];
            }
            jumlah += koef[0] * mem[0];
            mem[0] = masuk[i];
            keluar[keluarOff + i] = jumlah;
        }
    }
}
