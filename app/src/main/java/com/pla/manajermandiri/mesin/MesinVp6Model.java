package com.pla.manajermandiri.mesin;

/**
 * Model probabilitas adaptif VP6: tipe makroblok, vektor gerak,
 * dan koefisien. Nilai awal dari tabel format, lalu tiap bingkai
 * aliran bit memperbarui sebagian probabilitas (boolean decoder
 * dengan probabilitas persen pembaruan dari tabel format).
 */
final class MesinVp6Model {
    // Tipe MB: statistik [ctx][tipe][2], probabilitas [ctx][prev][10]
    final int[] statTipe = new int[3 * 10 * 2];
    final int[] probTipe = new int[3 * 10 * 10];
    final int[] vektorDct = new int[2];
    final int[] vektorSig = new int[2];
    final int[] vektorPdv = new int[2 * 7];
    final int[] vektorFdv = new int[2 * 8];
    final int[] koefDccv = new int[2 * 11];
    final int[] koefRact = new int[2 * 3 * 6 * 11];
    final int[] koefRunv = new int[2 * 14];
    final int[] koefDcct = new int[2 * 3 * 5];
    final int[] susunUlang = new int[64];
    final int[] indeksKePos = new int[64];
    final int[] pemilihIdct = new int[64];

    void awal(boolean selangSeling, int subVersi) {
        vektorDct[0] = 0xA2;
        vektorDct[1] = 0xA4;
        vektorSig[0] = 0x80;
        vektorSig[1] = 0x80;
        System.arraycopy(MesinVp6Data.DEF_STAT, 0, statTipe, 0, 60);
        System.arraycopy(MesinVp6Data.FDV_DEF, 0, vektorFdv, 0, 16);
        System.arraycopy(MesinVp6Data.PDV_DEF, 0, vektorPdv, 0, 14);
        System.arraycopy(MesinVp6Data.RUNV_DEF, 0, koefRunv, 0, 28);
        System.arraycopy(selangSeling ? MesinVp6Data.SUSUN_IL
                : MesinVp6Data.SUSUN, 0, susunUlang, 0, 64);
        tabelUrutan(subVersi);
    }

    void tabelUrutan(int subVersi) {
        indeksKePos[0] = 0;
        int idx = 1;
        for (int i = 0; i < 16; i++)
            for (int pos = 1; pos < 64; pos++)
                if (susunUlang[pos] == i) indeksKePos[idx++] = pos;
        for (int k = 0; k < 64; k++) {
            int maks = 0;
            for (int i = 0; i <= k; i++)
                maks = Math.max(maks, indeksKePos[i]);
            if (subVersi > 6) maks++;
            pemilihIdct[k] = maks;
        }
    }

    /** Model tipe MB bingkai inter: ganti tabel / delta, lalu hitung. */
    void bacaModelTipe(MesinVp6Boolean c) {
        for (int ctx = 0; ctx < 3; ctx++) {
            if (c.prob(174) != 0) {
                int idx = c.bitN(4);
                System.arraycopy(MesinVp6Data.PREDEF,
                        (idx * 3 + ctx) * 20, statTipe, ctx * 20, 20);
            }
            if (c.prob(254) != 0) {
                for (int tipe = 0; tipe < 10; tipe++)
                    for (int i = 0; i < 2; i++)
                        if (c.prob(205) != 0) {
                            int tanda = c.bit();
                            int delta = c.pohon(MesinVp6Data.PMBTM,
                                    MesinVp6Data.MODEL_TIPE, 0);
                            if (delta == 0) delta = 4 * c.bitN(7);
                            statTipe[(ctx * 10 + tipe) * 2 + i]
                                    += (delta ^ -tanda) + tanda;
                        }
            }
        }
        for (int ctx = 0; ctx < 3; ctx++) {
            int[] p = new int[10];
            for (int t = 0; t < 10; t++)
                p[t] = 100 * statTipe[(ctx * 10 + t) * 2 + 1];
            for (int t = 0; t < 10; t++) {
                int dasar = (ctx * 10 + t) * 10;
                int s0 = statTipe[(ctx * 10 + t) * 2];
                int s1 = statTipe[(ctx * 10 + t) * 2 + 1];
                probTipe[dasar] = 255 - (255 * s0) / (1 + s0 + s1);
                p[t] = 0;
                int p02 = p[0] + p[2], p34 = p[3] + p[4];
                int p0234 = p02 + p34, p17 = p[1] + p[7];
                int p56 = p[5] + p[6], p89 = p[8] + p[9];
                int p5689 = p56 + p89, p156789 = p17 + p5689;
                probTipe[dasar + 1] = 1 + 255 * p0234 / (1 + p0234 + p156789);
                probTipe[dasar + 2] = 1 + 255 * p02 / (1 + p0234);
                probTipe[dasar + 3] = 1 + 255 * p17 / (1 + p156789);
                probTipe[dasar + 4] = 1 + 255 * p[0] / (1 + p02);
                probTipe[dasar + 5] = 1 + 255 * p[3] / (1 + p34);
                probTipe[dasar + 6] = 1 + 255 * p[1] / (1 + p17);
                probTipe[dasar + 7] = 1 + 255 * p56 / (1 + p5689);
                probTipe[dasar + 8] = 1 + 255 * p[5] / (1 + p56);
                probTipe[dasar + 9] = 1 + 255 * p[8] / (1 + p89);
                p[t] = 100 * s1;
            }
        }
    }

    void bacaModelVektor(MesinVp6Boolean c) {
        for (int comp = 0; comp < 2; comp++) {
            if (c.prob(MesinVp6Data.SIG_DCT_PCT[comp * 2]) != 0)
                vektorDct[comp] = c.probBaru();
            if (c.prob(MesinVp6Data.SIG_DCT_PCT[comp * 2 + 1]) != 0)
                vektorSig[comp] = c.probBaru();
        }
        for (int comp = 0; comp < 2; comp++)
            for (int node = 0; node < 7; node++)
                if (c.prob(MesinVp6Data.PDV_PCT[comp * 7 + node]) != 0)
                    vektorPdv[comp * 7 + node] = c.probBaru();
        for (int comp = 0; comp < 2; comp++)
            for (int node = 0; node < 8; node++)
                if (c.prob(MesinVp6Data.FDV_PCT[comp * 8 + node]) != 0)
                    vektorFdv[comp * 8 + node] = c.probBaru();
    }

    /**
     * Model koefisien: dccv, susun ulang, runv, ract. Probabilitas
     * berjalan defProb diteruskan antar simpul; pada bingkai kunci
     * simpul yang tidak diperbarui mengambil nilai berjalan itu.
     */
    void bacaModelKoef(MesinVp6Boolean c, boolean kunci,
            boolean huffman, int subVersi) {
        int[] defProb = new int[11];
        java.util.Arrays.fill(defProb, 0x80);
        for (int pt = 0; pt < 2; pt++)
            for (int node = 0; node < 11; node++)
                if (c.prob(MesinVp6Data.DCCV_PCT[pt * 11 + node]) != 0) {
                    defProb[node] = c.probBaru();
                    koefDccv[pt * 11 + node] = defProb[node];
                } else if (kunci) {
                    koefDccv[pt * 11 + node] = defProb[node];
                }
        if (c.bit() != 0) {
            for (int pos = 1; pos < 64; pos++)
                if (c.prob(MesinVp6Data.SUSUN_PCT[pos]) != 0)
                    susunUlang[pos] = c.bitN(4);
            tabelUrutan(subVersi);
        }
        for (int cg = 0; cg < 2; cg++)
            for (int node = 0; node < 14; node++)
                if (c.prob(MesinVp6Data.RUNV_PCT[cg * 14 + node]) != 0)
                    koefRunv[cg * 14 + node] = c.probBaru();
        for (int ct = 0; ct < 3; ct++)
            for (int pt = 0; pt < 2; pt++)
                for (int cg = 0; cg < 6; cg++)
                    for (int node = 0; node < 11; node++) {
                        int pct = MesinVp6Data.RACT_PCT[
                                ((ct * 2 + pt) * 6 + cg) * 11 + node];
                        int tujuan = ((pt * 3 + ct) * 6 + cg) * 11 + node;
                        if (c.prob(pct) != 0) {
                            defProb[node] = c.probBaru();
                            koefRact[tujuan] = defProb[node];
                        } else if (kunci) {
                            koefRact[tujuan] = defProb[node];
                        }
                    }
        if (!huffman) {
            // dcct: kombinasi linear dccv per konteks DC
            for (int pt = 0; pt < 2; pt++)
                for (int ctx = 0; ctx < 3; ctx++)
                    for (int node = 0; node < 5; node++) {
                        int a = MesinVp6Data.DCCV_LC[(ctx * 5 + node) * 2];
                        int b = MesinVp6Data.DCCV_LC[(ctx * 5 + node) * 2 + 1];
                        int v = ((koefDccv[pt * 11 + node] * a + 128) >> 8) + b;
                        koefDcct[(pt * 3 + ctx) * 5 + node]
                                = Math.max(1, Math.min(255, v));
                    }
        }
    }
}
