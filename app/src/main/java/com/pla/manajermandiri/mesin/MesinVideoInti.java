package com.pla.manajermandiri.mesin;

/**
 * Inti bersama dekoder video tulisan sendiri: bidang YUV420/
 * 422 ke ARGB, IDCT 8x8, kompensasi gerak setengah-piksel.
 */
final class MesinVideoInti {
    private MesinVideoInti() {}

    static int jepit(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    static int yuvKeArgb(int y, int u, int v, boolean rentangPenuh) {
        double yy, uu = u - 128, vv = v - 128;
        if (rentangPenuh) yy = y;
        else yy = 1.164 * (y - 16);
        double skalaU = rentangPenuh ? 1.772 : 2.018;
        double skalaV = rentangPenuh ? 1.402 : 1.596;
        int r = jepit(yy + skalaV * vv);
        int g = jepit(yy - 0.344136 * uu * (rentangPenuh ? 1 : 1.164)
                - 0.714136 * vv * (rentangPenuh ? 1 : 1.164));
        int b = jepit(yy + skalaU * uu);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** YUV420 planar (Y, U, V berurutan) menjadi gambar. */
    static MesinGambarFormat.Gambar yuv420KeGambar(byte[] data, int w,
            int h, int langkahY, int langkahC) {
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(w, h);
        int awalU = langkahY * h;
        int awalV = awalU + langkahC * (h / 2);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int yy = data[y * langkahY + x] & 0xFF;
                int u = data[awalU + (y / 2) * langkahC + x / 2] & 0xFF;
                int v = data[awalV + (y / 2) * langkahC + x / 2] & 0xFF;
                g.argb[y * w + x] = yuvKeArgb(yy, u, v, false);
            }
        return g;
    }

    /** Bidang Y/U/V terpisah (dengan langkah) menjadi gambar. */
    static MesinGambarFormat.Gambar bidangKeGambar(byte[] yBidang,
            byte[] uBidang, byte[] vBidang, int w, int h,
            int langkahY, int langkahC, boolean kroma422,
            boolean rentangPenuh) {
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(w, h);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int yy = yBidang[y * langkahY + x] & 0xFF;
                int cy = kroma422 ? y : y / 2;
                int u = uBidang[cy * langkahC + x / 2] & 0xFF;
                int v = vBidang[cy * langkahC + x / 2] & 0xFF;
                g.argb[y * w + x] = yuvKeArgb(yy, u, v, rentangPenuh);
            }
        return g;
    }

    /** IDCT 8x8 + tambah ke bidang (koefisien sudah dekuantisasi). */
    static void idctTambah(double[] koef, byte[] bidang, int langkah,
            int x0, int y0) {
        MesinJpegRakit.idct(koef);
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++) {
                int indeks = (y0 + y) * langkah + x0 + x;
                if (indeks < 0 || indeks >= bidang.length) continue;
                int v = (bidang[indeks] & 0xFF)
                        + (int) Math.round(koef[y * 8 + x]);
                bidang[indeks] = (byte) Math.max(0, Math.min(255, v));
            }
    }

    /** Salin blok prediksi dengan gerak setengah-piksel (bilinear). */
    static void prediksi(byte[] acuan, int langkah, int lebarAcuan,
            int tinggiAcuan, byte[] tujuan, int langkahTujuan,
            int xTujuan, int yTujuan, int lebarBlok, int tinggiBlok,
            int mvX2, int mvY2) {
        prediksi(acuan, langkah, lebarAcuan, tinggiAcuan, tujuan,
                langkahTujuan, xTujuan, yTujuan, lebarBlok,
                tinggiBlok, mvX2, mvY2, true);
    }

    /** Prediksi setengah-piksel; bulatTambahSatu memilih
     *  (a+b+1)/2, bila tidak (a+b)/2 (rounding RV20). */
    static void prediksi(byte[] acuan, int langkah, int lebarAcuan,
            int tinggiAcuan, byte[] tujuan, int langkahTujuan,
            int xTujuan, int yTujuan, int lebarBlok, int tinggiBlok,
            int mvX2, int mvY2, boolean bulatTambahSatu) {
        int tambah = bulatTambahSatu ? 1 : 0;
        // mv dalam satuan setengah piksel.
        int asalX = xTujuan + (mvX2 >> 1);
        int asalY = yTujuan + (mvY2 >> 1);
        int pecahX = mvX2 & 1, pecahY = mvY2 & 1;
        for (int y = 0; y < tinggiBlok; y++)
            for (int x = 0; x < lebarBlok; x++) {
                int sx = jepitIndeks(asalX + x, lebarAcuan);
                int sx1 = jepitIndeks(asalX + x + 1, lebarAcuan);
                int sy = jepitIndeks(asalY + y, tinggiAcuan);
                int sy1 = jepitIndeks(asalY + y + 1, tinggiAcuan);
                int v = acuan[sy * langkah + sx] & 0xFF;
                if (pecahX != 0) {
                    int sx2 = sx1;
                    v = (v + (acuan[sy * langkah + sx2] & 0xFF) + tambah) >> 1;
                }
                if (pecahY != 0) {
                    int sy2 = sy1;
                    int v2 = acuan[sy2 * langkah + sx] & 0xFF;
                    if (pecahX != 0) {
                        int sx2 = sx1;
                        v2 = (v2 + (acuan[sy2 * langkah + sx2] & 0xFF)
                                + tambah) >> 1;
                    }
                    v = (v + v2 + tambah) >> 1;
                }
                int indeks = (yTujuan + y) * langkahTujuan + xTujuan + x;
                if (indeks >= 0 && indeks < tujuan.length)
                    tujuan[indeks] = (byte) v;
            }
    }

    private static int jepitIndeks(int v, int maks) {
        return Math.max(0, Math.min(maks - 1, v));
    }

    /** Bidang Y/U/V kroma 1=4:2:0, 2=4:2:2, 3=4:4:4 ke gambar. */
    static MesinGambarFormat.Gambar bidangKeGambarKroma(byte[] yB,
            byte[] uB, byte[] vB, int w, int h, int langkahY,
            int langkahC, int kroma, boolean rentangPenuh) {
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(w, h);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int yy = yB[y * langkahY + x] & 0xFF;
                int cx = kroma == 3 ? x : x / 2;
                int cy = kroma == 1 ? y / 2 : y;
                int u = uB[cy * langkahC + cx] & 0xFF;
                int v = vB[cy * langkahC + cx] & 0xFF;
                g.argb[y * w + x] = yuvKeArgb(yy, u, v, rentangPenuh);
            }
        return g;
    }
}
