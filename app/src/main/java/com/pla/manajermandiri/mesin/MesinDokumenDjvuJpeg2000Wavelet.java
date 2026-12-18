package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Wavelet invers 5/3 dan 9/7 serta pengisian piksel
 * JPEG2000, dipisah dari pengurai penanda/packet agar tiap
 * berkas tetap pendek.
 */
final class MesinDokumenDjvuJpeg2000Wavelet {
    private MesinDokumenDjvuJpeg2000Wavelet() {}

    static double[][] waveletInvers(List<MesinDokumenDjvuJpeg2000Packet.Subband[]> resolusi,
                                            int transformasi) {
        double[][] kini = salin(resolusi.get(0)[0].koef);
        for (int r = 1; r < resolusi.size(); r++) {
            double[][] hl = resolusi.get(r)[0].koef;
            double[][] lh = resolusi.get(r)[1].koef;
            double[][] hh = resolusi.get(r)[2].koef;
            double[][] atas = new double[kini.length][];
            for (int y = 0; y < kini.length; y++)
                atas[y] = garisInvers(kini[y], hl[y], transformasi);
            double[][] bawah = new double[lh.length][];
            for (int y = 0; y < lh.length; y++)
                bawah[y] = garisInvers(lh[y], hh[y], transformasi);
            int lebar = atas.length > 0 ? atas[0].length : 0;
            int tinggi = atas.length + bawah.length;
            double[][] hasil = new double[tinggi][lebar];
            for (int x = 0; x < lebar; x++) {
                double[] rendah = new double[atas.length];
                double[] tinggiKolom = new double[bawah.length];
                for (int y = 0; y < atas.length; y++) rendah[y] = atas[y][x];
                for (int y = 0; y < bawah.length; y++)
                    tinggiKolom[y] = bawah[y][x];
                double[] kolom = garisInvers(rendah, tinggiKolom,
                        transformasi);
                for (int y = 0; y < tinggi; y++) hasil[y][x] = kolom[y];
            }
            kini = hasil;
        }
        return kini;
    }

    private static double[][] salin(double[][] a) {
        double[][] hasil = new double[a.length][];
        for (int i = 0; i < a.length; i++) hasil[i] = a[i].clone();
        return hasil;
    }

    private static double[] garisInvers(double[] rendah, double[] tinggi,
                                        int transformasi) {
        int n = rendah.length + tinggi.length;
        double[] x = new double[n];
        if (transformasi == 1) {
            double[] genap = new double[rendah.length];
            for (int i = 0; i < rendah.length; i++) {
                double kiri = i - 1 >= 0 ? tinggi[i - 1]
                        : tinggi.length > 0 ? tinggi[0] : 0;
                double kanan = i < tinggi.length ? tinggi[i]
                        : tinggi.length > 0 ? tinggi[tinggi.length - 1] : 0;
                genap[i] = rendah[i]
                        - Math.floorDiv((long) Math.round(kiri + kanan + 2), 4);
            }
            for (int i = 0; i < rendah.length; i++) x[2 * i] = genap[i];
            for (int i = 0; i < tinggi.length; i++) {
                double kiri = genap[i];
                double kanan = i + 1 < genap.length ? genap[i + 1]
                        : genap[genap.length - 1];
                x[2 * i + 1] = tinggi[i]
                        + Math.floorDiv((long) Math.round(kiri + kanan), 2);
            }
            return x;
        }
        // Wavelet 9/7 lifting invers. Subband kosong (tile
        // tepi yang lebih kecil dari 2^level) diteruskan apa
        // adanya; penskalaan lifting tanpa pasangan ganjil
        // akan mengubah nilai rendahnya.
        if (tinggi.length == 0) return rendah.clone();
        if (rendah.length == 0) return tinggi.clone();
        double[] genap = rendah.clone();
        double[] ganjil = tinggi.clone();
        double k = 1.230174104914001;
        for (int i = 0; i < genap.length; i++) genap[i] *= k;
        for (int i = 0; i < ganjil.length; i++) ganjil[i] /= k;
        langkah97(genap, ganjil, -0.443506852043971, true);
        langkah97(genap, ganjil, -0.882911075530934, false);
        langkah97(genap, ganjil, 0.052980118572961, true);
        langkah97(genap, ganjil, 1.586134342059924, false);
        for (int i = 0; i < genap.length; i++) x[2 * i] = genap[i];
        for (int i = 0; i < ganjil.length; i++) x[2 * i + 1] = ganjil[i];
        return x;
    }

    private static void langkah97(double[] genap, double[] ganjil,
                                  double faktor, boolean ubahGenap) {
        if (ubahGenap) {
            for (int i = 0; i < genap.length; i++) {
                double kiri = i - 1 >= 0 ? ganjil[i - 1]
                        : ganjil.length > 0 ? ganjil[0] : 0;
                double kanan = i < ganjil.length ? ganjil[i]
                        : ganjil.length > 0 ? ganjil[ganjil.length - 1] : 0;
                genap[i] += faktor * (kiri + kanan);
            }
        } else {
            for (int i = 0; i < ganjil.length; i++) {
                double kiri = genap[i];
                double kanan = i + 1 < genap.length ? genap[i + 1]
                        : genap[genap.length - 1];
                ganjil[i] += faktor * (kiri + kanan);
            }
        }
    }

    static void isiGambar(MesinGambarFormat.Gambar gambar,
                                  double[][][] bidang,
                                  List<MesinDokumenDjvuJpeg2000.Komponen> komponen, int mct,
                                  int asalX, int asalY,
                                  int lebarTile, int tinggiTile) {
        for (int y = 0; y < tinggiTile; y++) {
            for (int x = 0; x < lebarTile; x++) {
                double[] nilai = new double[komponen.size()];
                for (int c = 0; c < komponen.size(); c++) {
                    MesinDokumenDjvuJpeg2000.Komponen k = komponen.get(c);
                    int bx = Math.min(bidang[c][0].length - 1, x / k.subX);
                    int by = Math.min(bidang[c].length - 1, y / k.subY);
                    nilai[c] = bidang[c][by][bx];
                    if (mct == 0 && !k.bertanda)
                        nilai[c] += 1 << (k.kedalaman - 1);
                }
                int r, g, b, a = 255;
                if (komponen.size() >= 3 && mct != 0) {
                    double geser = komponen.get(0).bertanda ? 0
                            : 1 << (komponen.get(0).kedalaman - 1);
                    if (komponen.get(0).cod.transformasi == 1) {
                        double yy = nilai[0], u = nilai[1], v = nilai[2];
                        g = jepit(yy - Math.floor((u + v) / 4) + geser);
                        r = jepit(v + (g - geser) + geser);
                        b = jepit(u + (g - geser) + geser);
                    } else {
                        double yy = nilai[0] + geser;
                        r = jepit(yy + 1.402 * nilai[2]);
                        g = jepit(yy - 0.34413 * nilai[1]
                                - 0.71414 * nilai[2]);
                        b = jepit(yy + 1.772 * nilai[1]);
                    }
                    if (komponen.size() >= 4)
                        a = jepit(nilai[3] + (komponen.get(3).bertanda
                                ? 0 : 1 << (komponen.get(3).kedalaman - 1)));
                } else if (komponen.size() >= 3) {
                    r = jepit(nilai[0]);
                    g = jepit(nilai[1]);
                    b = jepit(nilai[2]);
                    if (komponen.size() >= 4) a = jepit(nilai[3]);
                } else {
                    r = g = b = jepit(nilai[0]);
                    if (komponen.size() >= 2) a = jepit(nilai[1]);
                }
                int px = asalX + x, py = asalY + y;
                if (px >= 0 && py >= 0 && px < gambar.lebar
                        && py < gambar.tinggi)
                    gambar.argb[py * gambar.lebar + px] =
                            (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
    }

    private static int jepit(double v) {
        int i = (int) Math.round(v);
        return Math.max(0, Math.min(255, i));
    }
}
