package com.pla.manajermandiri.mesin;

/**
 * Gerak MS-MPEG4/WMV: prediktor vektor (median H.263 /
 * pilihan WMV2), VLC vektor gabungan, kompensasi setengah
 * piksel (rounding flip-flop), mspel WMV2 (saring lowpass
 * seperempat piksel), saring tepi Annex J.
 */
final class MesinWmvGerak {
    private MesinWmvGerak() {}

    static int[] prediktor(MesinWmv m, MesinBit b, int mbX, int mbY) {
        int[] a = mvTetangga(m, mbX - 1, mbY);
        int[] bb = mvTetangga(m, mbX, mbY - 1);
        int[] c = mvTetangga(m, mbX + 1, mbY - 1);
        if (m.versi == 5) return prediktorWmv2(m, b, mbX, mbY, a, bb, c);
        if (m.barisSliceAwal(mbY)) {
            // Baris pertama slice: hanya tetangga kiri.
            return a == null ? new int[2] : a.clone();
        }
        if (a == null) a = new int[2];
        if (bb == null) bb = new int[2];
        if (c == null) c = new int[2];
        return new int[]{median(a[0], bb[0], c[0]),
                median(a[1], bb[1], c[1])};
    }

    private static int[] prediktorWmv2(MesinWmv m, MesinBit b,
            int mbX, int mbY, int[] a, int[] bb, int[] c) {
        if (a == null) a = new int[2];
        if (bb == null) bb = new int[2];
        if (c == null) c = new int[2];
        int diff = (mbX > 0 && !m.barisSliceAwal(mbY) && !m.mspel
                && m.tlMvBit)
                ? Math.max(Math.abs(a[0] - bb[0]),
                        Math.abs(a[1] - bb[1])) : 0;
        if (diff >= 8) {
            int jenis = b.baca(1);
            return (jenis == 0 ? a : bb).clone();
        }
        if (m.barisSliceAwal(mbY)) return a.clone();
        return new int[]{median(a[0], bb[0], c[0]),
                median(a[1], bb[1], c[1])};
    }

    private static int[] mvTetangga(MesinWmv m, int x, int y) {
        if (x < 0 || y < 0 || x >= m.mbW || y >= m.mbH) return null;
        int i = y * m.mbW + x;
        if (m.intraMb[i]) return new int[2];
        return m.mvMb[i];
    }

    private static int median(int a, int b, int c) {
        return Math.max(Math.min(a, b), Math.min(Math.max(a, b), c));
    }

    static int[] bacaMv(MesinWmv m, MesinBit b, int[] pred)
            throws Exception {
        int s = b.vlc(MesinWmvTabelMv.MV_VLC[m.mvIdx]);
        if (s < 0) throw new Exception("vektor gerak WMV rusak");
        int nilai = MesinWmvTabelMv.MV_NILAI[m.mvIdx][s];
        int mx, my;
        if (nilai != 0) {
            mx = nilai >> 8; my = nilai & 0xFF;
        } else {
            mx = b.baca(6); my = b.baca(6);
        }
        mx += pred[0] - 32;
        my += pred[1] - 32;
        if (mx <= -64) mx += 64; else if (mx >= 64) mx -= 64;
        if (my <= -64) my += 64; else if (my >= 64) my -= 64;
        if (m.versi == 5 && m.mspel && ((mx | my) & 1) != 0)
            m.geserH = b.baca(1);
        return new int[]{mx, my};
    }

    /** Prediksi makroblok 16x16 + kroma dari acuan. */
    static void prediksi(MesinWmv m, int mbX, int mbY, int mvX,
            int mvY) {
        if (m.versi == 5 && m.mspel && !m.intraBingkai)
            prediksiMspel(m, mbX, mbY, mvX, mvY);
        else
            salin(m.refY, m.langkahY, m.langkahY, m.mbH * 16,
                    m.curY, m.langkahY, mbX * 16, mbY * 16, 16, 16,
                    mvX, mvY, m.noRounding);
        // Kroma H.263: asal = (asal luma)>>1, pecahan setengah
        // bila mv mod 4 != 0.
        int asalX = mbX * 16 + (mvX >> 1);
        int asalY = mbY * 16 + (mvY >> 1);
        int pecahX = ((mvX >> 1) & 1) | (mvX & 1);
        int pecahY = ((mvY >> 1) & 1) | (mvY & 1);
        salinPecah(m.refU, m.langkahC, m.langkahC, m.mbH * 8,
                m.curU, m.langkahC, mbX * 8, mbY * 8, 8, 8,
                (asalX >> 1) - mbX * 8, (asalY >> 1) - mbY * 8,
                pecahX, pecahY, m.noRounding);
        salinPecah(m.refV, m.langkahC, m.langkahC, m.mbH * 8,
                m.curV, m.langkahC, mbX * 8, mbY * 8, 8, 8,
                (asalX >> 1) - mbX * 8, (asalY >> 1) - mbY * 8,
                pecahX, pecahY, m.noRounding);
    }

    private static void salin(byte[] acuan, int langkah, int lebar,
            int tinggi, byte[] tujuan, int langkahT, int xT, int yT,
            int w, int h, int mvX, int mvY, boolean noRounding) {
        salinPecah(acuan, langkah, lebar, tinggi, tujuan, langkahT,
                xT, yT, w, h, mvX >> 1, mvY >> 1, mvX & 1, mvY & 1,
                noRounding);
    }

    private static void salinPecah(byte[] acuan, int langkah,
            int lebar, int tinggi, byte[] tujuan, int langkahT,
            int xT, int yT, int w, int h, int geserX, int geserY,
            int pecahX, int pecahY, boolean noRounding) {
        int bulat = noRounding ? 0 : 1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int sx = jepit(xT + geserX + x, lebar);
                int sx1 = jepit(xT + geserX + x + 1, lebar);
                int sy = jepit(yT + geserY + y, tinggi);
                int sy1 = jepit(yT + geserY + y + 1, tinggi);
                int v = acuan[sy * langkah + sx] & 0xFF;
                if (pecahX != 0)
                    v = (v + (acuan[sy * langkah + sx1] & 0xFF)
                            + bulat) >> 1;
                if (pecahY != 0) {
                    int v2 = acuan[sy1 * langkah + sx] & 0xFF;
                    if (pecahX != 0)
                        v2 = (v2 + (acuan[sy1 * langkah + sx1]
                                & 0xFF) + bulat) >> 1;
                    v = (v + v2 + bulat) >> 1;
                }
                tujuan[(yT + y) * langkahT + xT + x] = (byte) v;
            }
    }

    private static int jepit(int v, int maks) {
        return Math.max(0, Math.min(maks - 1, v));
    }

    // ===== mspel WMV2: seperempat piksel lowpass =====

    private static int sampel(MesinWmv m, int x, int y) {
        return m.refY[jepit(y, m.mbH * 16) * m.langkahY
                + jepit(x, m.langkahY)] & 0xFF;
    }

    private static int lowpassH(MesinWmv m, int x, int y) {
        int v = (9 * (sampel(m, x, y) + sampel(m, x + 1, y))
                - (sampel(m, x - 1, y) + sampel(m, x + 2, y)) + 8)
                >> 4;
        return Math.max(0, Math.min(255, v));
    }

    private static int lowpassV(MesinWmv m, int x, int y) {
        int v = (9 * (sampel(m, x, y) + sampel(m, x, y + 1))
                - (sampel(m, x, y - 1) + sampel(m, x, y + 2)) + 8)
                >> 4;
        return Math.max(0, Math.min(255, v));
    }

    /**
     * dxy = 2*((mvY&1)<<1|(mvX&1)) + geserH: 0 utuh,
     * 1/2/3 seperempat/setengah/tiga-perempat mendatar,
     * 4 setengah menurun, 5/6/7 campuran.
     */
    private static void prediksiMspel(MesinWmv m, int mbX, int mbY,
            int mvX, int mvY) {
        int dxy = 2 * (((mvY & 1) << 1) | (mvX & 1)) + m.geserH;
        int asalX = mbX * 16 + (mvX >> 1);
        int asalY = mbY * 16 + (mvY >> 1);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int sx = asalX + x, sy = asalY + y;
                int v;
                switch (dxy) {
                    case 1:
                        v = (sampel(m, sx, sy)
                                + lowpassH(m, sx, sy) + 1) >> 1;
                        break;
                    case 2:
                        v = lowpassH(m, sx, sy);
                        break;
                    case 3:
                        v = (sampel(m, sx + 1, sy)
                                + lowpassH(m, sx, sy) + 1) >> 1;
                        break;
                    case 4:
                        v = lowpassV(m, sx, sy);
                        break;
                    case 5: case 6: case 7: {
                        // Setengah menurun dari hasil mendatar:
                        // lowpass V atas bidang setengah-mendatar
                        // didekati rata-rata lowpassV dan
                        // lowpassV dari lowpassH (lihat catatan:
                        // dihitung persis per piksel di bawah).
                        v = mspelCampur(m, sx, sy, dxy);
                        break;
                    }
                    default:
                        v = sampel(m, sx, sy);
                }
                m.curY[(mbY * 16 + y) * m.langkahY + mbX * 16 + x]
                        = (byte) v;
            }
    }

    private static int mspelCampur(MesinWmv m, int sx, int sy,
            int dxy) {
        // Bidang H: lowpass mendatar pada baris sy-1..sy+2,
        // lalu lowpass menurun; dirata-rata dengan lowpass
        // menurun murni (dxy 5/7) atau dipakai penuh (6).
        int[] hh = new int[4];
        for (int j = 0; j < 4; j++)
            hh[j] = lowpassH(m, sx, sy - 1 + j);
        int hv = Math.max(0, Math.min(255,
                (9 * (hh[1] + hh[2]) - (hh[0] + hh[3]) + 8) >> 4));
        if (dxy == 6) return hv;
        int vMurni = lowpassV(m, dxy == 5 ? sx : sx + 1, sy);
        return (vMurni + hv + 1) >> 1;
    }

    // ===== Saring tepi Annex J per makroblok =====

    private static final int[] KUAT = {
        0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2,
        2, 2, 2, 3, 3, 3, 3, 3, 3, 4, 4, 4, 4, 4, 5, 5};

    static void saringTepi(MesinWmv m, int mbX, int mbY) {
        bidang(m, m.curY, m.langkahY, mbX * 16, mbY * 16, 16);
        bidang(m, m.curU, m.langkahC, mbX * 8, mbY * 8, 8);
        bidang(m, m.curV, m.langkahC, mbX * 8, mbY * 8, 8);
    }

    private static void bidang(MesinWmv m, byte[] f, int langkah,
            int x0, int y0, int ukuran) {
        int q = Math.max(1, Math.min(31, m.kuant));
        // Tepi atas dan tengah mendatar; kiri dan tengah tegak.
        for (int y : new int[]{y0, y0 + ukuran / 2}) {
            if (y < 2 || y + 1 >= langkah) continue;
            if (y >= f.length / langkah) continue;
            for (int x = x0; x < x0 + ukuran; x++)
                saring(f, (y - 2) * langkah + x,
                        (y - 1) * langkah + x, y * langkah + x,
                        (y + 1) * langkah + x, q);
        }
        for (int x : new int[]{x0, x0 + ukuran / 2}) {
            if (x < 2 || x + 1 >= langkah) continue;
            for (int y = y0; y < y0 + ukuran; y++)
                saring(f, y * langkah + x - 2, y * langkah + x - 1,
                        y * langkah + x, y * langkah + x + 1, q);
        }
    }

    private static void saring(byte[] f, int ia, int ib, int ic,
            int id, int kuant) {
        if (ia < 0 || id >= f.length) return;
        int a = f[ia] & 0xFF, b = f[ib] & 0xFF;
        int c = f[ic] & 0xFF, d = f[id] & 0xFF;
        int selisih = (a - 4 * b + 4 * c - d) / 8;
        int besar = Math.abs(selisih);
        int d1 = Math.max(0, besar - Math.max(0,
                2 * (besar - KUAT[kuant])));
        if (selisih < 0) d1 = -d1;
        if (d1 == 0) return;
        int d2 = (a - d) / 4;
        int batas = Math.abs(d1 / 2);
        d2 = Math.max(-batas, Math.min(batas, d2));
        f[ia] = (byte) Math.max(0, Math.min(255, a - d2));
        f[ib] = (byte) Math.max(0, Math.min(255, b + d1));
        f[ic] = (byte) Math.max(0, Math.min(255, c - d1));
        f[id] = (byte) Math.max(0, Math.min(255, d + d2));
    }
}
