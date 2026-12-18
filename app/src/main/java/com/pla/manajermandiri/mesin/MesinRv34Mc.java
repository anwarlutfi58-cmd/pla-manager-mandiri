package com.pla.manajermandiri.mesin;

/**
 * Kompensasi gerak RV30 (sepertiga-piksel) dan RV40
 * (seperempat-piksel) tulisan sendiri, termasuk kroma
 * seperdelapan-piksel dan pembobotan bingkai B RV40.
 * Tepi acuan dijepit (emulasi tepi).
 */
final class MesinRv34Mc {
    private MesinRv34Mc() {}

    private static int px(byte[] b, int langkah, int lebar,
            int tinggi, int x, int y) {
        x = Math.max(0, Math.min(lebar - 1, x));
        y = Math.max(0, Math.min(tinggi - 1, y));
        return b[y * langkah + x] & 0xFF;
    }

    private static int jepit(int v) {
        return Math.max(0, Math.min(255, v));
    }

    /**
     * Satu sumbu interpolasi luma. RV40: pecah 1/3 memakai
     * tap [1,-5,C1,C2,-5,1] dengan (52,20)/(20,52) geser 6,
     * pecah 2 memakai (20,20) geser 5. RV30: tap
     * [-1,C1,C2,-1] (12,6)/(6,12) geser 4.
     */
    private static int sumbu(boolean rv30, int pecah,
            int[] s) {
        if (pecah == 0) return s[2] << 8;
        if (rv30) {
            int c1 = pecah == 1 ? 12 : 6;
            int c2 = pecah == 1 ? 6 : 12;
            return (-(s[1] + s[4]) + c1 * s[2] + c2 * s[3]
                    + 8) << 4;
        }
        int c1 = pecah == 1 ? 52 : pecah == 2 ? 20 : 20;
        int c2 = pecah == 1 ? 20 : pecah == 2 ? 20 : 52;
        int geser = pecah == 2 ? 5 : 6;
        int v = s[0] + s[5] - 5 * (s[1] + s[4])
                + c1 * s[2] + c2 * s[3] + (1 << (geser - 1));
        return (v >> geser) << 8;
    }

    /**
     * Blok luma w x h dari acuan di (sx,sy) pecahan
     * (lx,ly), ditulis ke tujuan (dx,dy); rata = dirata-rata
     * dengan isi tujuan. Nilai antara RV40 dijepit per sumbu
     * (seperti formatnya), RV30 tidak.
     */
    static void luma(boolean rv30, byte[] acuan, int langkahA,
            int lebarA, int tinggiA, int sx, int sy,
            int lx, int ly, byte[] tujuan, int langkahT,
            int dx, int dy, int w, int h, boolean rata) {
        // Sampel mentah diperluas 2 piksel ke tiap sisi.
        int ew = w + 5, eh = h + 5;
        int[][] mentah = new int[eh][ew];
        for (int y = 0; y < eh; y++)
            for (int x = 0; x < ew; x++)
                mentah[y][x] = px(acuan, langkahA, lebarA,
                        tinggiA, sx + x - 2, sy + y - 2);
        int[][] antara = new int[eh][w];
        for (int y = 0; y < eh; y++)
            for (int x = 0; x < w; x++) {
                int[] s = new int[6];
                for (int i = 0; i < 6; i++)
                    s[i] = mentah[y][x + i];
                int v = sumbu(rv30, lx, s);
                antara[y][x] = rv30 ? v
                        : jepit(v >> 8) << 8;
            }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int hasil;
                if (rv30 && lx == 2 && ly == 2) {
                    // Kernel khusus 3x3 format RV30.
                    int[][] k = {{36, 54, 6}, {54, 81, 9},
                            {6, 9, 1}};
                    int jumlah = 128;
                    for (int j = 0; j < 3; j++)
                        for (int i = 0; i < 3; i++)
                            jumlah += k[j][i]
                                    * mentah[y + 2 + j][x + 2 + i];
                    hasil = jepit(jumlah >> 8);
                } else if (rv30 && lx != 0 && ly != 0) {
                    int[] hx = {-1, lx == 1 ? 12 : 6,
                            lx == 1 ? 6 : 12, -1};
                    int[] vy = {-1, ly == 1 ? 12 : 6,
                            ly == 1 ? 6 : 12, -1};
                    int jumlah = 128;
                    for (int j = 0; j < 4; j++)
                        for (int i = 0; i < 4; i++)
                            jumlah += vy[j] * hx[i]
                                    * mentah[y + 1 + j][x + 1 + i];
                    hasil = jepit(jumlah >> 8);
                } else if (!rv30 && lx == 3 && ly == 3) {
                    hasil = (mentah[y + 2][x + 2]
                            + mentah[y + 2][x + 3]
                            + mentah[y + 3][x + 2]
                            + mentah[y + 3][x + 3] + 2) >> 2;
                } else if (ly == 0) {
                    hasil = jepit(antara[y + 2][x] >> 8);
                } else {
                    int[] s = new int[6];
                    for (int i = 0; i < 6; i++)
                        s[i] = antara[y + i][x] >> 8;
                    hasil = jepit(sumbu(rv30, ly, s) >> 8);
                }
                int idx = (dy + y) * langkahT + dx + x;
                if (rata)
                    hasil = ((tujuan[idx] & 0xFF) + hasil + 1)
                            >> 1;
                tujuan[idx] = (byte) hasil;
            }
    }

    private static final int[][] BIAS_KROMA_RV40 = {
        {0, 16, 32, 16}, {32, 28, 32, 28},
        {0, 32, 16, 32}, {32, 28, 32, 28}};

    /** Blok kroma bilinear pecahan seperdelapan (fx,fy). */
    static void kroma(boolean rv30, byte[] acuan, int langkahA,
            int lebarA, int tinggiA, int sx, int sy,
            int fx, int fy, byte[] tujuan, int langkahT,
            int dx, int dy, int w, int h, boolean rata) {
        int a = (8 - fx) * (8 - fy), b = fx * (8 - fy);
        int c = (8 - fx) * fy, d = fx * fy;
        int bias = rv30 ? 32
                : BIAS_KROMA_RV40[fy >> 1][fx >> 1];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int v = (a * px(acuan, langkahA, lebarA,
                                tinggiA, sx + x, sy + y)
                        + b * px(acuan, langkahA, lebarA,
                                tinggiA, sx + x + 1, sy + y)
                        + c * px(acuan, langkahA, lebarA,
                                tinggiA, sx + x, sy + y + 1)
                        + d * px(acuan, langkahA, lebarA,
                                tinggiA, sx + x + 1, sy + y + 1)
                        + bias) >> 6;
                int idx = (dy + y) * langkahT + dx + x;
                if (rata)
                    v = ((tujuan[idx] & 0xFF) + v + 1) >> 1;
                tujuan[idx] = (byte) jepit(v);
            }
    }

    /**
     * Gabung dua prediksi B RV40 berbobot: hasil =
     * (w2*a + w1*b) diskala; diskala=true berarti bobot
     * sudah dibagi 512.
     */
    static void bobot(byte[] tujuan, int langkahT, int dx,
            int dy, byte[] a, byte[] b, int langkahS,
            int w, int h, int w1, int w2, boolean diskala) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int va = a[y * langkahS + x] & 0xFF;
                int vb = b[y * langkahS + x] & 0xFF;
                int v = diskala
                        ? (w2 * va + w1 * vb + 0x10) >> 5
                        : (((w2 * va) >> 9) + ((w1 * vb) >> 9)
                                + 0x10) >> 5;
                tujuan[(dy + y) * langkahT + dx + x] =
                        (byte) jepit(v);
            }
    }
}
