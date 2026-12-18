package com.pla.manajermandiri.mesin;

/**
 * Dekuantisasi LSP Speex dan ubah LSP menjadi koefisien LPC,
 * ditulis sendiri mengikuti spesifikasi terbuka Speex.
 * LSP dinyatakan dalam radian (0..pi); nilai codebook
 * narrowband berpusat di kelipatan 0,25 radian.
 */
final class MesinSpeexLsp {
    private MesinSpeexLsp() {}

    /**
     * LSP narrowband orde 10. lbr=true: 18 bit (tahap pertama
     * 6 bit + penyempurnaan rendah 6+6 bit). lbr=false: 30 bit
     * (ditambah penyempurnaan tinggi 6+6 bit).
     */
    static void dekuantNb(float[] lsp, MesinSpeexBit bit, boolean lbr) {
        int idx = bit.baca(6);
        for (int i = 0; i < 10; i++)
            lsp[i] = 0.25f * i + 0.25f
                    + MesinSpeexTabelLsp.CDBK_NB[idx * 10 + i] / 256f;
        idx = bit.baca(6);
        for (int i = 0; i < 5; i++)
            lsp[i] += MesinSpeexTabelLsp.CDBK_NB_RENDAH1[idx * 5 + i]
                    / 512f;
        idx = bit.baca(6);
        for (int i = 0; i < 5; i++)
            lsp[5 + i] += MesinSpeexTabelLsp.CDBK_NB_RENDAH2[idx * 5 + i]
                    / 512f;
        if (!lbr) {
            idx = bit.baca(6);
            for (int i = 0; i < 5; i++)
                lsp[i] += MesinSpeexTabelLsp.CDBK_NB_TINGGI1[idx * 5 + i]
                        / 1024f;
            idx = bit.baca(6);
            for (int i = 0; i < 5; i++)
                lsp[5 + i] += MesinSpeexTabelLsp.CDBK_NB_TINGGI2[
                        idx * 5 + i] / 1024f;
        }
    }

    /** LSP pita tinggi orde 8, 12 bit dua tahap. */
    static void dekuantTinggi(float[] lsp, MesinSpeexBit bit) {
        int idx = bit.baca(6);
        for (int i = 0; i < 8; i++)
            lsp[i] = 0.3125f * i + 0.75f
                    + MesinSpeexTabelTinggi.LSP_TINGGI[idx * 8 + i]
                            / 256f;
        idx = bit.baca(6);
        for (int i = 0; i < 8; i++)
            lsp[i] += MesinSpeexTabelTinggi.LSP_TINGGI2[idx * 8 + i]
                    / 512f;
    }

    /**
     * Interpolasi LSP antarframe untuk subframe ke-sub dari
     * nbSub subframe, lalu tegakkan jarak minimum margin dan
     * batas 0..pi radian.
     */
    static void interpolasi(float[] lama, float[] baru, float[] hasil,
            int orde, int sub, int nbSub, float margin) {
        float f = (sub + 1f) / nbSub;
        for (int i = 0; i < orde; i++)
            hasil[i] = lama[i] + f * (baru[i] - lama[i]);
        tegakkanMargin(hasil, orde, margin);
    }

    static void tegakkanMargin(float[] lsp, int orde, float margin) {
        for (int i = 1; i < orde - 1; i++) {
            if (lsp[i] < lsp[i - 1] + margin)
                lsp[i] = lsp[i - 1] + margin;
            if (lsp[i] > lsp[i + 1] - margin)
                lsp[i] = 0.5f * (lsp[i] + lsp[i + 1] - margin);
        }
    }

    /**
     * LSP (radian, naik) ke koefisien LPC ak[0..orde-1] untuk
     * filter sintesis 1/(1 + ak[0] z^-1 + ... + ak[orde-1]
     * z^-orde). Polinomial simetris P dan Q dari akar LSP
     * genap/ganjil, cara baku LSP.
     */
    static void keLpc(float[] lsp, float[] ak, int orde) {
        int setengah = orde / 2;
        // pp = hasil kali (1 - 2cos(w) z^-1 + z^-2) untuk LSP
        // genap, qq untuk LSP ganjil; masing-masing derajat orde.
        double[] pp = new double[orde + 1];
        double[] qq = new double[orde + 1];
        pp[0] = 1;
        qq[0] = 1;
        for (int i = 0; i < setengah; i++) {
            double cp = -2 * Math.cos(lsp[2 * i]);
            double cq = -2 * Math.cos(lsp[2 * i + 1]);
            for (int j = 2 * (i + 1); j >= 1; j--) {
                pp[j] += cp * pp[j - 1] + (j >= 2 ? pp[j - 2] : 0);
                qq[j] += cq * qq[j - 1] + (j >= 2 ? qq[j - 2] : 0);
            }
        }
        // A(z) = ((1+z^-1)pp(z) + (1-z^-1)qq(z)) / 2, ak[i] = A[i+1].
        for (int i = 0; i < orde; i++) {
            double p = pp[i + 1] + pp[i];
            double q = qq[i + 1] - qq[i];
            ak[i] = (float) (0.5 * (p + q));
        }
    }

    /** Lebarkan bandwidth LPC: ak[i] *= faktor^(i+1). */
    static void lebarkan(float[] ak, int orde, float faktor) {
        float f = faktor;
        for (int i = 0; i < orde; i++) {
            ak[i] *= f;
            f *= faktor;
        }
    }
}
