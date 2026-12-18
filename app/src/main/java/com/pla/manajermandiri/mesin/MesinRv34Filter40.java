package com.pla.manajermandiri.mesin;

/** Filter loop adaptif RV40 (lemah/kuat). */
final class MesinRv34Filter40 {
    private MesinRv34Filter40() {}

    // ---- RV40: filter adaptif lemah/kuat ----

    private static final int[] ALPHA = {
        128, 128, 128, 128, 128, 128, 128, 128, 128, 128,
        122, 96, 75, 59, 47, 37, 29, 23, 18, 15, 13, 11,
        10, 9, 8, 7, 6, 5, 4, 3, 2, 1};
    private static final int[] BETA = {
        0, 0, 0, 0, 0, 0, 0, 0, 3, 3, 3, 4, 4, 4, 6, 6,
        6, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 13, 14, 15,
        16, 17};
    private static final int[][] KLIP = {
        {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1,
         1, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5},
        {0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1,
         1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 5, 5, 5, 7, 8, 9}};
    private static final int[] DITHER_L = {
        0x40, 0x50, 0x20, 0x60, 0x30, 0x50, 0x40, 0x30,
        0x50, 0x40, 0x50, 0x30, 0x60, 0x20, 0x50, 0x40};
    private static final int[] DITHER_R = {
        0x40, 0x30, 0x60, 0x20, 0x50, 0x30, 0x30, 0x40,
        0x40, 0x40, 0x50, 0x30, 0x20, 0x60, 0x30, 0x40};

    /** Akses piksel melintasi tepi: i sepanjang, k melintang. */
    private static int ambil(byte[] b, int langkah, int x,
            int y, boolean vertikal, int i, int k) {
        int xx = vertikal ? x + k : x + i;
        int yy = vertikal ? y + i : y + k;
        return b[yy * langkah + xx] & 0xFF;
    }

    private static void taruh(byte[] b, int langkah, int x,
            int y, boolean vertikal, int i, int k, int v) {
        int xx = vertikal ? x + k : x + i;
        int yy = vertikal ? y + i : y + k;
        b[yy * langkah + xx] = (byte) MesinRv34Filter.jepit(v, 0, 255);
    }

    private static void adaptif(byte[] b, int langkah, int x,
            int y, boolean vertikal, int dmode, int limQ1,
            int limP1, int alpha, int beta, int beta2,
            boolean kroma, boolean tepi) {
        int jumlahP = 0, jumlahQ = 0;
        for (int i = 0; i < 4; i++) {
            jumlahP += ambil(b, langkah, x, y, vertikal, i, -2)
                    - ambil(b, langkah, x, y, vertikal, i, -1);
            jumlahQ += ambil(b, langkah, x, y, vertikal, i, 1)
                    - ambil(b, langkah, x, y, vertikal, i, 0);
        }
        boolean filterP1 = Math.abs(jumlahP) < (beta << 2);
        boolean filterQ1 = Math.abs(jumlahQ) < (beta << 2);
        if (!filterP1 && !filterQ1) return;
        boolean kuat = false;
        if (tepi) {
            int jumlahP2 = 0, jumlahQ2 = 0;
            for (int i = 0; i < 4; i++) {
                jumlahP2 += ambil(b, langkah, x, y, vertikal,
                        i, -2) - ambil(b, langkah, x, y,
                        vertikal, i, -3);
                jumlahQ2 += ambil(b, langkah, x, y, vertikal,
                        i, 1) - ambil(b, langkah, x, y,
                        vertikal, i, 2);
            }
            kuat = filterP1 && Math.abs(jumlahP2) < beta2
                    && filterQ1 && Math.abs(jumlahQ2) < beta2;
        }
        int lims = (filterP1 ? 1 : 0) + (filterQ1 ? 1 : 0)
                + ((limQ1 + limP1) >> 1) + 1;
        if (kuat) {
            kuat(b, langkah, x, y, vertikal, alpha, lims,
                    dmode, kroma);
        } else if (filterP1 && filterQ1) {
            lemah(b, langkah, x, y, vertikal, true, true,
                    alpha, beta, lims, limQ1, limP1);
        } else if (filterP1 || filterQ1) {
            lemah(b, langkah, x, y, vertikal, filterP1,
                    filterQ1, alpha, beta, lims >> 1,
                    limQ1 >> 1, limP1 >> 1);
        }
    }

    private static void lemah(byte[] b, int langkah, int x,
            int y, boolean vertikal, boolean filterP1,
            boolean filterQ1, int alpha, int beta, int lim,
            int limQ1, int limP1) {
        for (int i = 0; i < 4; i++) {
            int[] s = new int[6]; // -3..2
            for (int k = -3; k <= 2; k++)
                s[k + 3] = ambil(b, langkah, x, y, vertikal,
                        i, k);
            int t = s[3] - s[2];
            if (t == 0) continue;
            int u = (alpha * Math.abs(t)) >> 7;
            if (u > 3 - (filterP1 && filterQ1 ? 1 : 0))
                continue;
            t *= 4;
            if (filterP1 && filterQ1) t += s[1] - s[4];
            int diff = MesinRv34Filter.jepit((t + 4) >> 3, -lim, lim);
            taruh(b, langkah, x, y, vertikal, i, -1,
                    s[2] + diff);
            taruh(b, langkah, x, y, vertikal, i, 0,
                    s[3] - diff);
            if (filterP1 && Math.abs(s[1] - s[0]) <= beta) {
                int tt = ((s[1] - s[2]) + (s[1] - s[0]) - diff)
                        >> 1;
                taruh(b, langkah, x, y, vertikal, i, -2,
                        s[1] - MesinRv34Filter.jepit(tt, -limP1, limP1));
            }
            if (filterQ1 && Math.abs(s[4] - s[5]) <= beta) {
                int tt = ((s[4] - s[3]) + (s[4] - s[5]) + diff)
                        >> 1;
                taruh(b, langkah, x, y, vertikal, i, 1,
                        s[4] - MesinRv34Filter.jepit(tt, -limQ1, limQ1));
            }
        }
    }

    private static void kuat(byte[] b, int langkah, int x,
            int y, boolean vertikal, int alpha, int lims,
            int dmode, boolean kroma) {
        for (int i = 0; i < 4; i++) {
            int[] s = new int[8]; // -4..3
            for (int k = -4; k <= 3; k++)
                s[k + 4] = ambil(b, langkah, x, y, vertikal,
                        i, k);
            int t = s[4] - s[3];
            if (t == 0) continue;
            int sflag = (alpha * Math.abs(t)) >> 7;
            if (sflag > 1) continue;
            int p0 = (25 * s[1] + 26 * s[2] + 26 * s[3]
                    + 26 * s[4] + 25 * s[5]
                    + DITHER_L[dmode + i]) >> 7;
            int q0 = (25 * s[2] + 26 * s[3] + 26 * s[4]
                    + 26 * s[5] + 25 * s[6]
                    + DITHER_R[dmode + i]) >> 7;
            if (sflag != 0) {
                p0 = MesinRv34Filter.jepit(p0, s[3] - lims, s[3] + lims);
                q0 = MesinRv34Filter.jepit(q0, s[4] - lims, s[4] + lims);
            }
            int p1 = (25 * s[0] + 26 * s[1] + 26 * s[2]
                    + 26 * p0 + 25 * s[4]
                    + DITHER_L[dmode + i]) >> 7;
            int q1 = (25 * s[3] + 26 * q0 + 26 * s[5]
                    + 26 * s[6] + 25 * s[7]
                    + DITHER_R[dmode + i]) >> 7;
            if (sflag != 0) {
                p1 = MesinRv34Filter.jepit(p1, s[2] - lims, s[2] + lims);
                q1 = MesinRv34Filter.jepit(q1, s[5] - lims, s[5] + lims);
            }
            taruh(b, langkah, x, y, vertikal, i, -2, p1);
            taruh(b, langkah, x, y, vertikal, i, -1, p0);
            taruh(b, langkah, x, y, vertikal, i, 0, q0);
            taruh(b, langkah, x, y, vertikal, i, 1, q1);
            if (!kroma) {
                taruh(b, langkah, x, y, vertikal, i, -3,
                        (25 * p0 + 26 * p1 + 51 * s[1]
                                + 26 * s[0] + 64) >> 7);
                taruh(b, langkah, x, y, vertikal, i, 2,
                        (25 * q0 + 26 * q1 + 51 * s[6]
                                + 26 * s[7] + 64) >> 7);
            }
        }
    }

    static void barisRv40(byte[] y, byte[] u, byte[] v,
            int langkahY, int langkahC, int mbW, int mbH,
            int lebar, int tinggi, int baris, int[] tipeMb,
            int[] cbpLuma, int[] cbpKroma, int[] deblock,
            int[] kuantMb) {
        for (int mbX = 0; mbX < mbW; mbX++) {
            int pos = baris * mbW + mbX;
            if (MesinRv34Filter.intra(tipeMb[pos]) || MesinRv34Filter.dcTerpisah(tipeMb[pos]))
                cbpLuma[pos] = deblock[pos] = 0xFFFF;
            if (MesinRv34Filter.intra(tipeMb[pos])) cbpKroma[pos] = 0xFF;
        }
        for (int mbX = 0; mbX < mbW; mbX++) {
            int pos = baris * mbW + mbX;
            int q = kuantMb[pos];
            int alpha = ALPHA[q], beta = BETA[q];
            int betaY = beta * 3, betaC = beta * 3;
            if (lebar * tinggi <= 176 * 144) betaY += beta;
            // Tetangga: 0 kini, 1 atas, 2 kiri, 3 bawah.
            int[] tetangga = {pos, pos - mbW, pos - 1,
                    pos + mbW};
            boolean[] ada = {true, baris > 0, mbX > 0,
                    baris < mbH - 1};
            int[] maskMv = new int[4], tipe = new int[4];
            int[] cbp = new int[4];
            int[][] cbpC = new int[4][2];
            boolean[] kuatMb = new boolean[4];
            int[] klip = new int[4];
            for (int i = 0; i < 4; i++) {
                if (ada[i]) {
                    int p = tetangga[i];
                    maskMv[i] = deblock[p];
                    tipe[i] = tipeMb[p];
                    cbp[i] = cbpLuma[p];
                    cbpC[i][0] = cbpKroma[p] & 0xF;
                    cbpC[i][1] = cbpKroma[p] >> 4;
                } else {
                    tipe[i] = tipe[0];
                }
                kuatMb[i] = MesinRv34Filter.intra(tipe[i])
                        || MesinRv34Filter.dcTerpisah(tipe[i]);
                klip[i] = KLIP[kuatMb[i] ? 1 : 0][q];
            }
            int yDeblock = maskMv[0] | (maskMv[3] << 16);
            int yH = yDeblock
                    | ((cbp[0] << 4) & ~0x000F)
                    | ((cbp[1] & 0xF000) >> 12);
            int yV = yDeblock
                    | ((cbp[0] << 1) & ~0x1111)
                    | ((cbp[2] & 0x8888) >> 3);
            if (mbX == 0) yV &= ~0x1111;
            if (baris == 0) yH &= ~0x000F;
            if (baris == mbH - 1 || kuatMb[0] || kuatMb[3])
                yH &= ~(0x000F << 16);
            int[] cDeblock = new int[2], cV = new int[2],
                    cH = new int[2];
            for (int i = 0; i < 2; i++) {
                cDeblock[i] = (cbpC[3][i] << 4) | cbpC[0][i];
                cV[i] = cDeblock[i]
                        | ((cbpC[0][i] << 1) & ~0x5)
                        | ((cbpC[2][i] & 0xA) >> 1);
                cH[i] = cDeblock[i]
                        | ((cbpC[1][i] & 0xC) >> 2)
                        | (cbpC[0][i] << 2);
                if (mbX == 0) cV[i] &= ~0x5;
                if (baris == 0) cH[i] &= ~0x3;
                if (baris == mbH - 1 || kuatMb[0] || kuatMb[3])
                    cH[i] &= ~(0x3 << 4);
            }
            for (int j = 0; j < 16; j += 4)
                for (int i = 0; i < 4; i++) {
                    int ij = i + j;
                    int klipKini = (yDeblock & (1 << ij)) != 0
                            ? klip[0] : 0;
                    int dither = j != 0 ? ij : i * 4;
                    int x = mbX * 16 + i * 4;
                    int yy = baris * 16 + j;
                    if ((yH & (0x10 << ij)) != 0)
                        adaptif(y, langkahY, x, yy + 4, false,
                                dither,
                                (yDeblock & (0x10 << ij)) != 0
                                        ? klip[0] : 0,
                                klipKini, alpha, beta, betaY,
                                false, false);
                    if ((yV & (1 << ij)) != 0
                            && (i != 0 || !(kuatMb[0]
                                    || kuatMb[2]))) {
                        int klipKiri = i == 0
                                ? ((maskMv[2] & (8 << j)) != 0
                                        ? klip[2] : 0)
                                : ((yDeblock & (1 << (ij - 1)))
                                        != 0 ? klip[0] : 0);
                        adaptif(y, langkahY, x, yy, true,
                                dither, klipKini, klipKiri,
                                alpha, beta, betaY, false,
                                false);
                    }
                    if (j == 0 && (yH & (1 << i)) != 0
                            && (kuatMb[0] || kuatMb[1]))
                        adaptif(y, langkahY, x, yy, false,
                                dither, klipKini,
                                (maskMv[1] & (0x1000 << i)) != 0
                                        ? klip[1] : 0,
                                alpha, beta, betaY, false, true);
                    if ((yV & (1 << ij)) != 0 && i == 0
                            && (kuatMb[0] || kuatMb[2])) {
                        int klipKiri = (maskMv[2] & (8 << j))
                                != 0 ? klip[2] : 0;
                        adaptif(y, langkahY, x, yy, true,
                                dither, klipKini, klipKiri,
                                alpha, beta, betaY, false, true);
                    }
                }
            for (int k = 0; k < 2; k++) {
                byte[] c = k == 0 ? u : v;
                for (int j = 0; j < 2; j++)
                    for (int i = 0; i < 2; i++) {
                        int ij = i + j * 2;
                        int klipKini = (cDeblock[k]
                                & (1 << ij)) != 0 ? klip[0] : 0;
                        int x = mbX * 8 + i * 4;
                        int yy = baris * 8 + j * 4;
                        if ((cH[k] & (1 << (ij + 2))) != 0) {
                            int klipBawah = (cDeblock[k]
                                    & (1 << (ij + 2))) != 0
                                    ? klip[0] : 0;
                            adaptif(c, langkahC, x, yy + 4,
                                    false, i * 8, klipBawah,
                                    klipKini, alpha, beta,
                                    betaC, true, false);
                        }
                        if ((cV[k] & (1 << ij)) != 0
                                && (i != 0 || !(kuatMb[0]
                                        || kuatMb[2]))) {
                            int klipKiri = i == 0
                                    ? ((cbpC[2][k]
                                            & (1 << (2 * j + 1)))
                                            != 0 ? klip[2] : 0)
                                    : ((cDeblock[k]
                                            & (1 << (ij - 1)))
                                            != 0 ? klip[0] : 0);
                            adaptif(c, langkahC, x, yy, true,
                                    j * 8, klipKini, klipKiri,
                                    alpha, beta, betaC, true,
                                    false);
                        }
                        if (j == 0 && (cH[k] & (1 << ij)) != 0
                                && (kuatMb[0] || kuatMb[1])) {
                            int klipAtas = (cbpC[1][k]
                                    & (1 << (ij + 2))) != 0
                                    ? klip[1] : 0;
                            adaptif(c, langkahC, x, yy, false,
                                    i * 8, klipKini, klipAtas,
                                    alpha, beta, betaC, true,
                                    true);
                        }
                        if ((cV[k] & (1 << ij)) != 0 && i == 0
                                && (kuatMb[0] || kuatMb[2])) {
                            int klipKiri = (cbpC[2][k]
                                    & (1 << (2 * j + 1))) != 0
                                    ? klip[2] : 0;
                            adaptif(c, langkahC, x, yy, true,
                                    j * 8, klipKini, klipKiri,
                                    alpha, beta, betaC, true,
                                    true);
                        }
                    }
            }
        }
    }
}
