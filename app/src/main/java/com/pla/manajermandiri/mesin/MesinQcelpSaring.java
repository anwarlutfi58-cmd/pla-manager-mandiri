package com.pla.manajermandiri.mesin;

/**
 * Saringan pitch sintesis+prapfilter, konversi LSP ke
 * LPC, interpolasi LPC antar-subbingkai, dan postfilter
 * QCELP tulisan sendiri (lanjutan MesinQcelp).
 */
final class MesinQcelpSaring {
    private MesinQcelpSaring() {}

    static float[] saringanPitchSatu(float[] mem,
            float[] masukan, float[] gain, int[] lag,
            MesinQcelp.Bingkai b) {
        for (int s = 0; s < 4; s++) {
            int keluar = 143 + 40 * s;
            if (gain[s] != 0) {
                int dari = keluar - lag[s];
                for (int n = 0; n < 40; n++) {
                    float tertunda;
                    if (b != null && b.pecahan(s) != 0) {
                        tertunda = 0;
                        for (int j = 0; j < 4; j++)
                            tertunda += MesinQcelpTabel
                                    .SINC_PITCH[j]
                                    * (mem[dari + n + j - 4]
                                            + mem[dari + n
                                                    + 3 - j]);
                    } else {
                        tertunda = mem[dari + n];
                    }
                    mem[keluar + n] = masukan[s * 40 + n]
                            + gain[s] * tertunda;
                }
            } else {
                System.arraycopy(masukan, s * 40, mem, keluar,
                        40);
            }
        }
        float[] hasil = java.util.Arrays.copyOfRange(mem, 143,
                303);
        System.arraycopy(mem, 160, mem, 0, 143);
        return hasil;
    }

    static void saringanPitch(MesinQcelp.Keadaan k, MesinQcelp.Bingkai b,
            float[] vektor) {
        if (k.laju >= MesinQcelp.SETENGAH || k.laju == MesinQcelp.SENYAP
                || (k.laju == MesinQcelp.ERASURE && k.lajuLalu >= MesinQcelp.SETENGAH)) {
            if (k.laju >= MesinQcelp.SETENGAH) {
                for (int i = 0; i < 4; i++) {
                    k.gainPitch[i] = b.lag(i) != 0
                            ? (b.gainPitch(i) + 1) * 0.25f : 0;
                    k.lagPitch[i] = b.lag(i) + 16;
                }
            } else {
                float maks = k.laju == MesinQcelp.ERASURE
                        ? (k.hitungErasure < 3
                                ? 0.9f - 0.3f
                                        * (k.hitungErasure - 1)
                                : 0)
                        : 1.0f;
                for (int i = 0; i < 4; i++)
                    k.gainPitch[i] = Math.min(k.gainPitch[i],
                            maks);
                for (int i = 0; i < 4; i++)
                    b.medan[52 + i] = 0;
            }
            float[] sintesis = saringanPitchSatu(
                    k.memPitchSintesis, vektor, k.gainPitch,
                    k.lagPitch, b);
            for (int i = 0; i < 4; i++)
                k.gainPitch[i] = 0.5f
                        * Math.min(k.gainPitch[i], 1.0f);
            float[] pra = saringanPitchSatu(k.memPitchPra,
                    sintesis, k.gainPitch, k.lagPitch, b);
            for (int s = 0; s < 4; s++) {
                double energiRef = 0, energiPra = 0;
                for (int n = 0; n < 40; n++) {
                    float r = sintesis[s * 40 + n];
                    float p = pra[s * 40 + n];
                    energiRef += (double) r * r;
                    energiPra += (double) p * p;
                }
                float skala = energiPra != 0
                        ? (float) Math.sqrt(energiRef / energiPra)
                        : 0;
                for (int n = 0; n < 40; n++)
                    vektor[s * 40 + n] = pra[s * 40 + n]
                            * skala;
            }
        } else {
            System.arraycopy(vektor, 17, k.memPitchSintesis, 0,
                    143);
            System.arraycopy(vektor, 17, k.memPitchPra, 0, 143);
            java.util.Arrays.fill(k.gainPitch, 0);
            java.util.Arrays.fill(k.lagPitch, 0);
        }
    }

    static void lspfKeLpc(float[] lspf, float[] lpc) {
        double[] lsp = new double[10];
        for (int i = 0; i < 10; i++)
            lsp[i] = Math.cos(Math.PI * lspf[i]);
        MesinAcelp.lspKeLpc(lsp, lpc, 5);
        double pelebaran = 0.9883;
        for (int i = 0; i < 10; i++) {
            lpc[i] *= (float) pelebaran;
            pelebaran *= 0.9883;
        }
    }

    static void interpolasiLpc(MesinQcelp.Keadaan k, float[] lspf,
            int sub) {
        float bobot;
        if (k.laju >= MesinQcelp.SEPEREMPAT) bobot = 0.25f * (sub + 1);
        else if (k.laju == MesinQcelp.SEPERDELAPAN && sub == 0)
            bobot = 0.625f;
        else bobot = 1.0f;
        if (bobot != 1.0f) {
            float[] campur = new float[10];
            for (int i = 0; i < 10; i++)
                campur[i] = bobot * lspf[i]
                        + (1 - bobot) * k.lspfLalu[i];
            lspfKeLpc(campur, k.lpc);
        } else if (k.laju >= MesinQcelp.SEPEREMPAT
                || (k.laju == MesinQcelp.ERASURE && sub == 0)) {
            lspfKeLpc(lspf, k.lpc);
        } else if (k.laju == MesinQcelp.SENYAP && sub == 0) {
            lspfKeLpc(k.lspfLalu, k.lpc);
        }
    }

    static void postfilter(MesinQcelp.Keadaan k, float[] keluar,
            int keluarOff, int sub) {
        float[] koefNol = new float[10];
        float[] koefKutub = new float[10];
        float[] pelebaran0625 = MesinAcelp.pelebaran(0.625, 10);
        float[] pelebaran0775 = MesinAcelp.pelebaran(0.775, 10);
        for (int i = 0; i < 10; i++) {
            koefNol[i] = k.lpc[i] * pelebaran0625[i];
            koefKutub[i] = k.lpc[i] * pelebaran0775[i];
        }
        float[] nol = new float[40];
        MesinAcelp.sintesisNolLp(nol, 0, koefNol, k.memFormant,
                10 + sub * 40, 40, 10);
        float[] kutub = new float[50];
        System.arraycopy(k.memPostfilter, 0, kutub, 0, 10);
        MesinAcelp.sintesisLp(kutub, 10, koefKutub, nol, 0, 40,
                10);
        System.arraycopy(kutub, 40, k.memPostfilter, 0, 10);
        for (int n = 0; n < 40; n++) {
            kutub[n + 10] -= 0.3f * k.memTiltPostfilter;
            k.memTiltPostfilter = kutub[n + 10];
        }
        double energiMasuk = 0, energiKeluar = 0;
        for (int n = 0; n < 40; n++) {
            float kering = k.memFormant[10 + sub * 40 + n];
            energiMasuk += (double) kering * kering;
            energiKeluar += (double) kutub[n + 10]
                    * kutub[n + 10];
        }
        if (energiKeluar > 0)
            k.memAgcPostfilter = 0.9375f * k.memAgcPostfilter
                    + 0.0625f * (float) Math.sqrt(
                            energiMasuk / energiKeluar);
        for (int n = 0; n < 40; n++)
            keluar[keluarOff + n] = kutub[n + 10]
                    * k.memAgcPostfilter;
    }
}
