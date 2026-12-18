package com.pla.manajermandiri.mesin;

/**
 * Prediksi intra RV30/RV40 tulisan sendiri: blok 4x4 sembilan
 * arah (varian RV40 untuk diagonal-kiri, vertikal-kiri,
 * horizontal-atas), makroblok 16x16, dan kroma 8x8.
 * Tetangga dibaca dari bidang yang sedang dibangun; pemanggil
 * menjamin piksel tetangga yang tidak tersedia tidak dipakai
 * lewat penyesuaian mode di sini.
 */
final class MesinRv34Pred {
    private MesinRv34Pred() {}

    // Mode internal: 0 DC, 1 vertikal, 2 horizontal,
    // 3 diagonal bawah-kanan, 4 diagonal bawah-kiri,
    // 5 vertikal-kanan, 6 vertikal-kiri, 7 horizontal-atas,
    // 8 horizontal-bawah, 9 DC kiri, 10 DC atas, 11 DC 128,
    // 12/13/14 varian tanpa-bawah dari 4/7/6.
    private static final int[] DARI_TIPE = {
        0, 1, 2, 3, 4, 5, 6, 7, 8};

    static int jepit(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static int px(byte[] b, int langkah, int x, int y) {
        return b[y * langkah + x] & 0xFF;
    }

    /**
     * Prediksi 4x4 di (x0,y0). tipe 0..8 dari aliran bit;
     * atas/kiri/bawah/kanan = tetangga tersedia.
     */
    static void blok4(byte[] b, int langkah, int x0, int y0,
            int tipe, boolean atas, boolean kiri,
            boolean bawah, boolean kanan) {
        int mode = DARI_TIPE[Math.max(0, Math.min(8, tipe))];
        if (!atas && !kiri) mode = 11;
        else if (!atas) {
            if (mode == 1) mode = 2;
            if (mode == 0) mode = 9;
        } else if (!kiri) {
            if (mode == 2) mode = 1;
            if (mode == 0) mode = 10;
            if (mode == 4) mode = 12;
        }
        if (!bawah) {
            if (mode == 4) mode = 12;
            if (mode == 7) mode = 13;
            if (mode == 6) mode = 14;
        }
        int[] t = new int[8], l = new int[8];
        int lt = 128;
        if (atas) {
            for (int i = 0; i < 4; i++)
                t[i] = px(b, langkah, x0 + i, y0 - 1);
            for (int i = 4; i < 8; i++)
                t[i] = kanan && x0 + i < langkah
                        ? px(b, langkah, x0 + i, y0 - 1) : t[3];
        }
        if (kiri) {
            for (int i = 0; i < 4; i++)
                l[i] = px(b, langkah, x0 - 1, y0 + i);
            for (int i = 4; i < 8; i++)
                l[i] = bawah
                        ? px(b, langkah, x0 - 1, y0 + i) : l[3];
            if (atas) lt = px(b, langkah, x0 - 1, y0 - 1);
        }
        int[][] o = new int[4][4];
        switch (mode) {
            case 11:
                isi(o, 128); break;
            case 9:
                isi(o, (l[0] + l[1] + l[2] + l[3] + 2) >> 2);
                break;
            case 10:
                isi(o, (t[0] + t[1] + t[2] + t[3] + 2) >> 2);
                break;
            case 0:
                isi(o, (t[0] + t[1] + t[2] + t[3] + l[0] + l[1]
                        + l[2] + l[3] + 4) >> 3);
                break;
            case 1:
                for (int y = 0; y < 4; y++)
                    for (int x = 0; x < 4; x++) o[y][x] = t[x];
                break;
            case 2:
                for (int y = 0; y < 4; y++)
                    for (int x = 0; x < 4; x++) o[y][x] = l[y];
                break;
            case 3: { // diagonal bawah-kanan
                int[] s = {l[3], l[2], l[1], l[0], lt,
                        t[0], t[1], t[2], t[3]};
                for (int y = 0; y < 4; y++)
                    for (int x = 0; x < 4; x++) {
                        int i = 4 + x - y;
                        o[y][x] = (s[i - 1] + 2 * s[i]
                                + s[i + 1] + 2) >> 2;
                    }
                break;
            }
            case 4: case 12: { // diagonal bawah-kiri RV40
                int[] ll = l.clone();
                if (mode == 12) ll[4] = ll[5] = ll[6] = ll[7]
                        = l[3];
                int[] v = new int[7];
                for (int i = 0; i < 6; i++)
                    v[i] = (t[i] + t[i + 2] + 2 * t[i + 1] + 2
                            + ll[i] + ll[i + 2]
                            + 2 * ll[i + 1] + 2) >> 3;
                v[6] = (t[6] + t[7] + 1 + ll[6] + ll[7] + 1)
                        >> 2;
                for (int y = 0; y < 4; y++)
                    for (int x = 0; x < 4; x++)
                        o[y][x] = v[x + y];
                break;
            }
            case 5: // vertikal-kanan
                o[0][0] = o[2][1] = (lt + t[0] + 1) >> 1;
                o[0][1] = o[2][2] = (t[0] + t[1] + 1) >> 1;
                o[0][2] = o[2][3] = (t[1] + t[2] + 1) >> 1;
                o[0][3] = (t[2] + t[3] + 1) >> 1;
                o[1][0] = o[3][1] = (l[0] + 2 * lt + t[0] + 2)
                        >> 2;
                o[1][1] = o[3][2] = (lt + 2 * t[0] + t[1] + 2)
                        >> 2;
                o[1][2] = o[3][3] = (t[0] + 2 * t[1] + t[2] + 2)
                        >> 2;
                o[1][3] = (t[1] + 2 * t[2] + t[3] + 2) >> 2;
                o[2][0] = (lt + 2 * l[0] + l[1] + 2) >> 2;
                o[3][0] = (l[0] + 2 * l[1] + l[2] + 2) >> 2;
                break;
            case 6: case 14: { // vertikal-kiri RV40
                int l4 = mode == 14 ? l[3] : l[4];
                o[0][0] = (2 * t[0] + 2 * t[1] + l[1]
                        + 2 * l[2] + l[3] + 4) >> 3;
                o[0][1] = o[2][0] = (t[1] + t[2] + 1) >> 1;
                o[0][2] = o[2][1] = (t[2] + t[3] + 1) >> 1;
                o[0][3] = o[2][2] = (t[3] + t[4] + 1) >> 1;
                o[2][3] = (t[4] + t[5] + 1) >> 1;
                o[1][0] = (t[0] + 2 * t[1] + t[2] + l[2]
                        + 2 * l[3] + l4 + 4) >> 3;
                o[1][1] = o[3][0] = (t[1] + 2 * t[2] + t[3] + 2)
                        >> 2;
                o[1][2] = o[3][1] = (t[2] + 2 * t[3] + t[4] + 2)
                        >> 2;
                o[1][3] = o[3][2] = (t[3] + 2 * t[4] + t[5] + 2)
                        >> 2;
                o[3][3] = (t[4] + 2 * t[5] + t[6] + 2) >> 2;
                break;
            }
            case 7: case 13: { // horizontal-atas RV40
                boolean nb = mode == 13;
                o[0][0] = (t[1] + 2 * t[2] + t[3] + 2 * l[0]
                        + 2 * l[1] + 4) >> 3;
                o[0][1] = (t[2] + 2 * t[3] + t[4] + l[0]
                        + 2 * l[1] + l[2] + 4) >> 3;
                o[0][2] = o[1][0] = (t[3] + 2 * t[4] + t[5]
                        + 2 * l[1] + 2 * l[2] + 4) >> 3;
                o[0][3] = o[1][1] = (t[4] + 2 * t[5] + t[6]
                        + l[1] + 2 * l[2] + l[3] + 4) >> 3;
                o[1][2] = o[2][0] = (t[5] + 2 * t[6] + t[7]
                        + 2 * l[2] + 2 * l[3] + 4) >> 3;
                o[1][3] = o[2][1] = (t[6] + 3 * t[7] + l[2]
                        + 3 * l[3] + 4) >> 3;
                o[2][2] = nb ? (t[6] + t[7] + 2 * l[3] + 2) >> 2
                        : (t[6] + t[7] + l[3] + l[4] + 2) >> 2;
                o[2][3] = o[3][1] = nb ? l[3]
                        : (l[3] + 2 * l[4] + l[5] + 2) >> 2;
                o[3][0] = o[2][2];
                o[3][2] = nb ? l[3] : (l[4] + l[5] + 1) >> 1;
                o[3][3] = nb ? l[3]
                        : (l[4] + 2 * l[5] + l[6] + 2) >> 2;
                break;
            }
            case 8: // horizontal-bawah
                o[0][0] = o[1][2] = (lt + l[0] + 1) >> 1;
                o[0][1] = o[1][3] = (l[0] + 2 * lt + t[0] + 2)
                        >> 2;
                o[0][2] = (lt + 2 * t[0] + t[1] + 2) >> 2;
                o[0][3] = (t[0] + 2 * t[1] + t[2] + 2) >> 2;
                o[1][0] = o[2][2] = (l[0] + l[1] + 1) >> 1;
                o[1][1] = o[2][3] = (lt + 2 * l[0] + l[1] + 2)
                        >> 2;
                o[2][0] = o[3][2] = (l[1] + l[2] + 1) >> 1;
                o[2][1] = o[3][3] = (l[0] + 2 * l[1] + l[2] + 2)
                        >> 2;
                o[3][0] = (l[2] + l[3] + 1) >> 1;
                o[3][1] = (l[1] + 2 * l[2] + l[3] + 2) >> 2;
                break;
            default:
                isi(o, 128);
        }
        for (int y = 0; y < 4; y++)
            for (int x = 0; x < 4; x++)
                b[(y0 + y) * langkah + x0 + x] =
                        (byte) jepit(o[y][x]);
    }

    private static void isi(int[][] o, int v) {
        for (int y = 0; y < 4; y++)
            for (int x = 0; x < 4; x++) o[y][x] = v;
    }

    /**
     * Prediksi persegi ukuran 8 atau 16. tipe aliran bit:
     * 0 DC, 1 vertikal, 2 horizontal, 3 plane (16 saja;
     * untuk 8 pemanggil mengubah plane menjadi DC).
     */
    static void persegi(byte[] b, int langkah, int x0, int y0,
            int ukuran, int tipe, boolean atas, boolean kiri) {
        // Pemetaan tipe ke mode: DC, vertikal, horizontal,
        // plane; sesuaikan tepi seperti formatnya.
        int mode = tipe;
        if (!atas && !kiri) mode = 4; // 128
        else if (!atas) {
            if (mode == 3 || mode == 1) mode = 2;
            if (mode == 0) mode = 5; // DC kiri
        } else if (!kiri) {
            if (mode == 3 || mode == 2) mode = 1;
            if (mode == 0) mode = 6; // DC atas
        }
        if (mode == 4) {
            for (int y = 0; y < ukuran; y++)
                for (int x = 0; x < ukuran; x++)
                    b[(y0 + y) * langkah + x0 + x] = (byte) 128;
            return;
        }
        int[] t = new int[ukuran], l = new int[ukuran];
        if (atas)
            for (int i = 0; i < ukuran; i++)
                t[i] = px(b, langkah, x0 + i, y0 - 1);
        if (kiri)
            for (int i = 0; i < ukuran; i++)
                l[i] = px(b, langkah, x0 - 1, y0 + i);
        if (mode == 1 || mode == 2 || mode == 0
                || mode == 5 || mode == 6) {
            int dc = 128;
            if (mode == 0) {
                int s = 0;
                for (int i = 0; i < ukuran; i++) s += t[i] + l[i];
                dc = (s + ukuran) / (2 * ukuran);
                if (ukuran == 16) dc = (s + 16) >> 5;
                else dc = (s + 8) >> 4;
            } else if (mode == 5) {
                int s = 0;
                for (int i = 0; i < ukuran; i++) s += l[i];
                dc = ukuran == 16 ? (s + 8) >> 4 : (s + 4) >> 3;
            } else if (mode == 6) {
                int s = 0;
                for (int i = 0; i < ukuran; i++) s += t[i];
                dc = ukuran == 16 ? (s + 8) >> 4 : (s + 4) >> 3;
            }
            for (int y = 0; y < ukuran; y++)
                for (int x = 0; x < ukuran; x++)
                    b[(y0 + y) * langkah + x0 + x] = (byte) (
                            mode == 1 ? t[x]
                            : mode == 2 ? l[y] : dc);
            return;
        }
        // Plane 16x16 varian RV40.
        int sudut = px(b, langkah, x0 - 1, y0 - 1);
        int hGrad = t[8] - t[6];
        int vGrad = l[8] - l[6];
        for (int k = 2; k <= 8; k++) {
            hGrad += k * (t[7 + k]
                    - (k == 8 ? sudut : t[7 - k]));
            vGrad += k * (l[7 + k]
                    - (k == 8 ? sudut : l[7 - k]));
        }
        hGrad = (hGrad + (hGrad >> 2)) >> 4;
        vGrad = (vGrad + (vGrad >> 2)) >> 4;
        int a = 16 * (l[15] + t[15] + 1) - 7 * (vGrad + hGrad);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++)
                b[(y0 + y) * langkah + x0 + x] = (byte) jepit(
                        (a + vGrad * y + hGrad * x) >> 5);
    }
}
