package com.pla.manajermandiri.mesin;

import java.util.List;

/** Rakit ubin JPEG2000 menjadi bidang komponen penuh. */
final class MesinJpeg2000Rakit {
    private MesinJpeg2000Rakit() {}

    static MesinJpeg2000.Hasil rakit(MesinJpeg2000 j) throws Exception {
        if (j.komp == null || j.gayaUtama == null)
            throw new Exception("kepala JPEG2000 tidak lengkap");
        int lebar = j.xsiz - j.xosiz, tinggi = j.ysiz - j.yosiz;
        if (lebar <= 0 || tinggi <= 0
                || (long) lebar * tinggi > 60_000_000)
            throw new Exception("ukuran JPEG2000 tidak wajar");
        MesinJpeg2000.Hasil h = new MesinJpeg2000.Hasil();
        h.lebar = lebar;
        h.tinggi = tinggi;
        h.komponen = new int[j.komp.length][];
        h.bit = new int[j.komp.length];
        h.tanda = new boolean[j.komp.length];
        int[][] bidang = new int[j.komp.length][];
        int[] bidangW = new int[j.komp.length];
        int[] bidangH = new int[j.komp.length];
        int[] bidangX0 = new int[j.komp.length];
        int[] bidangY0 = new int[j.komp.length];
        for (int c = 0; c < j.komp.length; c++) {
            bidangX0[c] = MesinJpeg2000.ceilDiv(j.xosiz, j.komp[c].xr);
            bidangY0[c] = MesinJpeg2000.ceilDiv(j.yosiz, j.komp[c].yr);
            bidangW[c] = MesinJpeg2000.ceilDiv(j.xsiz, j.komp[c].xr) - bidangX0[c];
            bidangH[c] = MesinJpeg2000.ceilDiv(j.ysiz, j.komp[c].yr) - bidangY0[c];
            bidang[c] = new int[bidangW[c] * bidangH[c]];
            h.bit[c] = j.komp[c].bit;
            h.tanda[c] = j.komp[c].tanda;
        }
        int ubinX = MesinJpeg2000.ceilDiv(j.xsiz - j.xtosiz, j.xtsiz);
        int ubinY = MesinJpeg2000.ceilDiv(j.ysiz - j.ytosiz, j.ytsiz);
        for (MesinJpeg2000.Ubin u : j.ubin) {
            int tx = u.indeks % ubinX, ty = u.indeks / ubinX;
            int tx0 = Math.max(j.xtosiz + tx * j.xtsiz, j.xosiz);
            int tx1 = Math.min(j.xtosiz + (tx + 1) * j.xtsiz, j.xsiz);
            int ty0 = Math.max(j.ytosiz + ty * j.ytsiz, j.yosiz);
            int ty1 = Math.min(j.ytosiz + (ty + 1) * j.ytsiz, j.ysiz);
            MesinJpeg2000.Gaya[] gaya = new MesinJpeg2000.Gaya[j.komp.length];
            MesinJpeg2000.Kuant[] kuant = new MesinJpeg2000.Kuant[j.komp.length];
            int[] roi = new int[j.komp.length];
            for (int c = 0; c < j.komp.length; c++) {
                gaya[c] = u.gayaKomp[c] != null ? u.gayaKomp[c]
                        : u.gaya != null ? u.gaya
                        : j.gayaKompUtama[c] != null ? j.gayaKompUtama[c]
                        : j.gayaUtama;
                kuant[c] = u.kuantKomp[c] != null ? u.kuantKomp[c]
                        : u.kuant != null ? u.kuant
                        : j.kuantKompUtama[c] != null ? j.kuantKompUtama[c]
                        : j.kuantUtama;
                roi[c] = u.roi[c] != 0 ? u.roi[c] : j.roiUtama[c];
            }
            java.util.List<MesinJpeg2000.Poc> poc = u.poc != null ? u.poc : j.pocUtama;
            byte[] kepala = u.kepalaPaket != null ? u.kepalaPaket
                    : j.ppm;
            MesinJpeg2000Paket.HasilUbin hasil =
                    MesinJpeg2000Paket.dekodeUbin(u.data.toByteArray(),
                            kepala, j.komp, gaya, kuant, roi, poc,
                            tx0, ty0, tx1, ty1);
            for (int c = 0; c < j.komp.length; c++) {
                int cx0 = MesinJpeg2000.ceilDiv(tx0, j.komp[c].xr);
                int cy0 = MesinJpeg2000.ceilDiv(ty0, j.komp[c].yr);
                int w = hasil.lebar[c], hh = hasil.tinggi[c];
                for (int y = 0; y < hh; y++)
                    for (int x = 0; x < w; x++) {
                        int gx = cx0 - bidangX0[c] + x;
                        int gy = cy0 - bidangY0[c] + y;
                        if (gx < 0 || gy < 0 || gx >= bidangW[c]
                                || gy >= bidangH[c]) continue;
                        bidang[c][gy * bidangW[c] + gx] =
                                hasil.sampel[c][y * w + x];
                    }
            }
        }
        // Naikkan komponen subsampel ke ukuran penuh (tetangga).
        for (int c = 0; c < j.komp.length; c++) {
            if (bidangW[c] == lebar && bidangH[c] == tinggi) {
                h.komponen[c] = bidang[c];
            } else {
                int[] penuh = new int[lebar * tinggi];
                for (int y = 0; y < tinggi; y++)
                    for (int x = 0; x < lebar; x++) {
                        int sx = Math.min(bidangW[c] - 1,
                                x * bidangW[c] / lebar);
                        int sy = Math.min(bidangH[c] - 1,
                                y * bidangH[c] / tinggi);
                        penuh[y * lebar + x] =
                                bidang[c][sy * bidangW[c] + sx];
                    }
                h.komponen[c] = penuh;
            }
        }
        return h;
    }

}
