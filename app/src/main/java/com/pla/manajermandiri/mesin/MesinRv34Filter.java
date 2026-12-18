package com.pla.manajermandiri.mesin;

/**
 * Filter loop (deblocking) RV30 dan RV40 tulisan sendiri.
 * Diterapkan per baris makroblok sesudah satu bingkai penuh
 * terdekode; urutan baris dan perubahan pola CBP/deblock
 * mengikuti formatnya agar acuan berikutnya sama.
 */
final class MesinRv34Filter {
    private MesinRv34Filter() {}

    static int jepit(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static boolean intra(int tipe) {
        return tipe == 0 || tipe == 1;
    }

    static boolean dcTerpisah(int tipe) {
        return tipe == 1 || tipe == 11;
    }

    static void terapkan(boolean rv30, byte[] y, byte[] u,
            byte[] v, int langkahY, int langkahC, int mbW,
            int mbH, int lebar, int tinggi, int[] tipeMb,
            int[] cbpLuma, int[] cbpKroma, int[] deblock,
            int[] kuantMb) {
        for (int baris = 0; baris < mbH; baris++) {
            if (rv30)
                barisRv30(y, u, v, langkahY, langkahC, mbW,
                        baris, tipeMb, cbpLuma, cbpKroma,
                        deblock, kuantMb);
            else
                MesinRv34Filter40.barisRv40(y, u, v, langkahY, langkahC, mbW,
                        mbH, lebar, tinggi, baris, tipeMb,
                        cbpLuma, cbpKroma, deblock, kuantMb);
        }
    }

    // ---- RV30: filter lemah sederhana ----

    private static void lemahRv30(byte[] b, int langkah,
            int x, int y, boolean vertikal, int batas) {
        for (int i = 0; i < 4; i++) {
            int[] s = new int[4]; // -2,-1,0,1 melintasi tepi
            for (int k = -2; k <= 1; k++) {
                int xx = vertikal ? x + k : x + i;
                int yy = vertikal ? y + i : y + k;
                s[k + 2] = b[yy * langkah + xx] & 0xFF;
            }
            int diff = ((s[0] - s[3]) - (s[1] - s[2]) * 4) >> 3;
            diff = jepit(diff, -batas, batas);
            int x1 = vertikal ? x - 1 : x + i;
            int y1 = vertikal ? y + i : y - 1;
            int x0 = vertikal ? x : x + i;
            int y0 = vertikal ? y + i : y;
            b[y1 * langkah + x1] = (byte) jepit(s[1] + diff,
                    0, 255);
            b[y0 * langkah + x0] = (byte) jepit(s[2] - diff,
                    0, 255);
        }
    }

    private static void barisRv30(byte[] y, byte[] u, byte[] v,
            int langkahY, int langkahC, int mbW, int baris,
            int[] tipeMb, int[] cbpLuma, int[] cbpKroma,
            int[] deblock, int[] kuantMb) {
        for (int mbX = 0; mbX < mbW; mbX++) {
            int pos = baris * mbW + mbX;
            if (intra(tipeMb[pos]) || dcTerpisah(tipeMb[pos]))
                deblock[pos] = 0xFFFF;
            if (intra(tipeMb[pos])) cbpKroma[pos] = 0xFF;
        }
        // Tepi vertikal.
        for (int mbX = 0; mbX < mbW; mbX++) {
            int pos = baris * mbW + mbX;
            int batas = MesinRv34Vlc.BATAS_FILTER_RV30[
                    kuantMb[pos]];
            int batasKiri = mbX == 0 ? 0
                    : MesinRv34Vlc.BATAS_FILTER_RV30[
                            kuantMb[pos - 1]];
            for (int j = 0; j < 16; j += 4)
                for (int i = mbX == 0 ? 1 : 0; i < 4; i++) {
                    int ij = i + j;
                    int lim = 0;
                    if ((deblock[pos] & (1 << ij)) != 0)
                        lim = batas;
                    else if (i == 0 && (deblock[pos - 1]
                            & (1 << (ij + 3))) != 0)
                        lim = batasKiri;
                    else if (i != 0 && (deblock[pos]
                            & (1 << (ij - 1))) != 0)
                        lim = batas;
                    if (lim != 0)
                        lemahRv30(y, langkahY, mbX * 16 + i * 4,
                                baris * 16 + j, true, lim);
                }
            for (int k = 0; k < 2; k++) {
                byte[] c = k == 0 ? u : v;
                int cbp = (cbpKroma[pos] >> (k * 4)) & 0xF;
                int cbpKiri = mbX == 0 ? 0
                        : (cbpKroma[pos - 1] >> (k * 4)) & 0xF;
                for (int j = 0; j < 8; j += 4)
                    for (int i = mbX == 0 ? 1 : 0; i < 2; i++) {
                        int ij = i + (j >> 1);
                        int lim = 0;
                        if ((cbp & (1 << ij)) != 0) lim = batas;
                        else if (i == 0 && (cbpKiri
                                & (1 << (ij + 1))) != 0)
                            lim = batasKiri;
                        else if (i != 0 && (cbp
                                & (1 << (ij - 1))) != 0)
                            lim = batas;
                        if (lim != 0)
                            lemahRv30(c, langkahC,
                                    mbX * 8 + i * 4,
                                    baris * 8 + j, true, lim);
                    }
            }
        }
        // Tepi horizontal.
        for (int mbX = 0; mbX < mbW; mbX++) {
            int pos = baris * mbW + mbX;
            int batas = MesinRv34Vlc.BATAS_FILTER_RV30[
                    kuantMb[pos]];
            int batasAtas = baris == 0 ? 0
                    : MesinRv34Vlc.BATAS_FILTER_RV30[
                            kuantMb[pos - mbW]];
            for (int j = baris == 0 ? 4 : 0; j < 16; j += 4)
                for (int i = 0; i < 4; i++) {
                    int ij = i + j;
                    int lim = 0;
                    if ((deblock[pos] & (1 << ij)) != 0)
                        lim = batas;
                    else if (j == 0 && (deblock[pos - mbW]
                            & (1 << (ij + 12))) != 0)
                        lim = batasAtas;
                    else if (j != 0 && (deblock[pos]
                            & (1 << (ij - 4))) != 0)
                        lim = batas;
                    if (lim != 0)
                        lemahRv30(y, langkahY, mbX * 16 + i * 4,
                                baris * 16 + j, false, lim);
                }
            for (int k = 0; k < 2; k++) {
                byte[] c = k == 0 ? u : v;
                int cbp = (cbpKroma[pos] >> (k * 4)) & 0xF;
                int cbpAtas = baris == 0 ? 0
                        : (cbpKroma[pos - mbW] >> (k * 4)) & 0xF;
                for (int j = baris == 0 ? 4 : 0; j < 8; j += 4)
                    for (int i = 0; i < 2; i++) {
                        int ij = i + (j >> 1);
                        int lim = 0;
                        if ((cbpKroma[pos] & (1 << ij)) != 0)
                            lim = batas;
                        else if (j == 0 && (cbpAtas
                                & (1 << (ij + 2))) != 0)
                            lim = batasAtas;
                        else if (j != 0 && (cbp
                                & (1 << (ij - 2))) != 0)
                            lim = batas;
                        if (lim != 0)
                            lemahRv30(c, langkahC,
                                    mbX * 8 + i * 4,
                                    baris * 8 + j, false, lim);
                    }
            }
        }
    }

}
