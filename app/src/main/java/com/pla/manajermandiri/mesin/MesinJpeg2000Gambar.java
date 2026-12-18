package com.pla.manajermandiri.mesin;

/** Komponen JPEG2000 ke ARGB (sRGB/sYCC/abu/alpha). */
final class MesinJpeg2000Gambar {
    private MesinJpeg2000Gambar() {}

    static MesinGambarFormat.Gambar dekode(byte[] data) throws Exception {
        MesinJpeg2000.Hasil h = MesinJpeg2000.dekodeKomponen(data);
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(
                h.lebar, h.tinggi);
        int n = h.lebar * h.tinggi;
        for (int i = 0; i < n; i++) {
            int a = 255;
            int r, gg, b;
            if (h.komponen.length >= 3
                    && (h.ruangWarna == 18 || h.ruangWarna == 24)) {
                double y = skala8(h, 0, i);
                double cb = skala8(h, 1, i) - 128;
                double cr = skala8(h, 2, i) - 128;
                r = jepit8(y + 1.402 * cr);
                gg = jepit8(y - 0.34413 * cb - 0.71414 * cr);
                b = jepit8(y + 1.772 * cb);
                if (h.komponen.length >= 4) a = skala8(h, 3, i);
            } else if (h.komponen.length >= 3) {
                r = skala8(h, 0, i);
                gg = skala8(h, 1, i);
                b = skala8(h, 2, i);
                if (h.komponen.length >= 4) a = skala8(h, 3, i);
            } else {
                r = gg = b = skala8(h, 0, i);
                if (h.komponen.length >= 2) a = skala8(h, 1, i);
            }
            g.argb[i] = (a << 24) | (r << 16) | (gg << 8) | b;
        }
        return g;
    }

    private static int jepit8(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    private static int skala8(MesinJpeg2000.Hasil h, int c, int i) {
        int v = h.komponen[c][i];
        int bit = h.bit[c];
        if (h.tanda[c]) v += 1 << (bit - 1);
        if (bit > 8) v >>= bit - 8;
        else if (bit < 8) v <<= 8 - bit;
        return Math.max(0, Math.min(255, v));
    }

}
