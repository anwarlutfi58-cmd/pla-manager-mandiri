package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/** Perakitan piksel JPEG: dekuantisasi, IDCT, naik-sampling kroma,
 * konversi warna. Terpisah dari MesinJpeg agar berkas pendek. */
final class MesinJpegRakit {
    private MesinJpegRakit() {}

    static MesinGambarFormat.Gambar rakit(MesinJpeg.Komponen[] komponen,
            int lebar, int tinggi, int[][] tabelKuantisasi,
            int transformasiAdobe) throws Exception {
        int jumlah = komponen.length;
        int[][] bidang = new int[jumlah][];
        int[] lebarBidang = new int[jumlah];
        int[] tinggiBidang = new int[jumlah];
        int hMaks = 1, vMaks = 1;
        for (MesinJpeg.Komponen c : komponen) {
            hMaks = Math.max(hMaks, c.h);
            vMaks = Math.max(vMaks, c.v);
        }
        for (int ci = 0; ci < jumlah; ci++) {
            MesinJpeg.Komponen c = komponen[ci];
            int[] q = tabelKuantisasi[c.tq];
            if (q == null) throw new Exception("tabel kuantisasi hilang");
            lebarBidang[ci] = c.lebarBlok * 8;
            tinggiBidang[ci] = c.tinggiBlok * 8;
            bidang[ci] = new int[lebarBidang[ci] * tinggiBidang[ci]];
            double[] blokNilai = new double[64];
            for (int by = 0; by < c.tinggiBlok; by++)
                for (int bx = 0; bx < c.lebarBlok; bx++) {
                    int dasar = (by * c.lebarBlok + bx) * 64;
                    Arrays.fill(blokNilai, 0);
                    for (int k = 0; k < 64; k++) {
                        int v = c.koef[dasar + k];
                        if (v != 0) blokNilai[MesinJpeg.ZIGZAG[k]] = v * q[k];
                    }
                    idct(blokNilai);
                    for (int y = 0; y < 8; y++)
                        for (int x = 0; x < 8; x++) {
                            int v = (int) Math.round(
                                    blokNilai[y * 8 + x]) + 128;
                            bidang[ci][(by * 8 + y) * lebarBidang[ci]
                                    + bx * 8 + x] =
                                    Math.max(0, Math.min(255, v));
                        }
                }
        }
        MesinGambarFormat.Gambar g =
                new MesinGambarFormat.Gambar(lebar, tinggi);
        boolean rgbLangsung = jumlah == 3 && (transformasiAdobe == 0
                || (komponen[0].id == 'R' && komponen[1].id == 'G'));
        for (int y = 0; y < tinggi; y++)
            for (int x = 0; x < lebar; x++) {
                int[] s = new int[jumlah];
                for (int ci = 0; ci < jumlah; ci++) {
                    MesinJpeg.Komponen c = komponen[ci];
                    int sx = Math.min(lebarBidang[ci] - 1,
                            x * c.h / hMaks);
                    int sy = Math.min(tinggiBidang[ci] - 1,
                            y * c.v / vMaks);
                    s[ci] = bidang[ci][sy * lebarBidang[ci] + sx];
                }
                int r, gg, b;
                if (jumlah == 1) { r = gg = b = s[0]; }
                else if (rgbLangsung) { r = s[0]; gg = s[1]; b = s[2]; }
                else if (jumlah == 3 || jumlah == 4) {
                    double yy = s[0], cb = s[1] - 128, cr = s[2] - 128;
                    r = jepit(yy + 1.402 * cr);
                    gg = jepit(yy - 0.344136 * cb - 0.714136 * cr);
                    b = jepit(yy + 1.772 * cb);
                    if (jumlah == 4) { // YCCK/CMYK Adobe terbalik
                        int k = s[3];
                        if (transformasiAdobe == 2) {
                            r = r * k / 255; gg = gg * k / 255;
                            b = b * k / 255;
                        } else { r = s[0]; gg = s[1]; b = s[2];
                            r = 255 - Math.min(255, r + (255 - k));
                            gg = 255 - Math.min(255, gg + (255 - k));
                            b = 255 - Math.min(255, b + (255 - k));
                        }
                    }
                } else { r = gg = b = s[0]; }
                g.argb[y * lebar + x] = 0xFF000000 | (r << 16)
                        | (gg << 8) | b;
            }
        return g;
    }

    private static int jepit(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    /** IDCT 8x8 langsung (separabel), cukup untuk pratinjau/editor. */
    static void idct(double[] blok) {
        double[] tmp = new double[64];
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++) {
                double jumlah = 0;
                for (int u = 0; u < 8; u++) {
                    double cu = u == 0 ? Math.sqrt(0.5) : 1;
                    jumlah += cu * blok[y * 8 + u]
                            * Math.cos((2 * x + 1) * u * Math.PI / 16);
                }
                tmp[y * 8 + x] = jumlah * 0.5;
            }
        for (int x = 0; x < 8; x++)
            for (int y = 0; y < 8; y++) {
                double jumlah = 0;
                for (int v = 0; v < 8; v++) {
                    double cv = v == 0 ? Math.sqrt(0.5) : 1;
                    jumlah += cv * tmp[v * 8 + x]
                            * Math.cos((2 * y + 1) * v * Math.PI / 16);
                }
                blok[y * 8 + x] = jumlah * 0.5;
            }
    }
}
