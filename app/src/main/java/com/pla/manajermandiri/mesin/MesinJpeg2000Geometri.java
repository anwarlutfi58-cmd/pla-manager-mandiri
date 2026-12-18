package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/** Geometri JPEG2000: resolusi, subband, presink, blok kode. */
final class MesinJpeg2000Geometri {
    private MesinJpeg2000Geometri() {}

    static final class Blok {
        int x0, y0, w, h, orientasi, subIdx;
        int lblock = 3;
        boolean pernah;
        int bitplaneNol;
        final List<MesinJpeg2000Ebcot.Segmen> segmen =
                new ArrayList<>();
    }

    static final class Sub {
        int orientasi, x0, y0, x1, y1, idx;
        double[] koef;
        int exp, mb;
        double langkah;
    }

    static final class Presink {
        int px, py;
        final List<Blok[][]> blok = new ArrayList<>();
        final List<MesinJpeg2000Tag.PohonTag> pohonMasuk = new ArrayList<>();
        final List<MesinJpeg2000Tag.PohonTag> pohonNol = new ArrayList<>();
    }

    static final class Res {
        int r, x0, y0, x1, y1;
        final List<Sub> sub = new ArrayList<>();
        final List<Presink> presink = new ArrayList<>();
    }

    static final class KompUbin {
        MesinJpeg2000.Komp komp;
        MesinJpeg2000.Gaya gaya;
        MesinJpeg2000.Kuant kuant;
        int roi;
        int tcx0, tcy0, tcx1, tcy1;
        final List<Res> res = new ArrayList<>();
    }


    static KompUbin bangun(MesinJpeg2000.Komp komp,
            MesinJpeg2000.Gaya gaya, MesinJpeg2000.Kuant kuant,
            int roi, int tx0, int ty0, int tx1, int ty1) {
        KompUbin ku = new KompUbin();
        ku.komp = komp;
        ku.gaya = gaya;
        ku.kuant = kuant;
        ku.roi = roi;
        ku.tcx0 = MesinJpeg2000.ceilDiv(tx0, komp.xr);
        ku.tcx1 = MesinJpeg2000.ceilDiv(tx1, komp.xr);
        ku.tcy0 = MesinJpeg2000.ceilDiv(ty0, komp.yr);
        ku.tcy1 = MesinJpeg2000.ceilDiv(ty1, komp.yr);
        int nl = gaya.tingkat;
        for (int r = 0; r <= nl; r++) {
            Res res = new Res();
            res.r = r;
            int skala = 1 << (nl - r);
            res.x0 = MesinJpeg2000.ceilDiv(ku.tcx0, skala);
            res.x1 = MesinJpeg2000.ceilDiv(ku.tcx1, skala);
            res.y0 = MesinJpeg2000.ceilDiv(ku.tcy0, skala);
            res.y1 = MesinJpeg2000.ceilDiv(ku.tcy1, skala);
            if (r == 0) {
                res.sub.add(subband(ku, 0, 0, nl));
            } else {
                int nb = nl - r + 1;
                res.sub.add(subband(ku, 1, r, nb));
                res.sub.add(subband(ku, 2, r, nb));
                res.sub.add(subband(ku, 3, r, nb));
            }
            bangunPresink(ku, res);
            ku.res.add(res);
        }
        return ku;
    }

    static Sub subband(KompUbin ku, int orientasi, int r,
            int nb) {
        Sub s = new Sub();
        s.orientasi = orientasi;
        s.idx = orientasi == 0 ? 0 : 1 + (r - 1) * 3
                + (orientasi - 1);
        int skala = 1 << nb;
        int setengah = skala >> 1;
        boolean ox = orientasi == 1 || orientasi == 3;
        boolean oy = orientasi == 2 || orientasi == 3;
        s.x0 = MesinJpeg2000.ceilDiv(
                ku.tcx0 - (ox ? setengah : 0), skala);
        s.x1 = MesinJpeg2000.ceilDiv(
                ku.tcx1 - (ox ? setengah : 0), skala);
        s.y0 = MesinJpeg2000.ceilDiv(
                ku.tcy0 - (oy ? setengah : 0), skala);
        s.y1 = MesinJpeg2000.ceilDiv(
                ku.tcy1 - (oy ? setengah : 0), skala);
        if (s.x1 < s.x0) s.x1 = s.x0;
        if (s.y1 < s.y0) s.y1 = s.y0;
        s.koef = new double[Math.max(0, (s.x1 - s.x0)
                * (s.y1 - s.y0))];
        // Eksponen/langkah kuantisasi.
        MesinJpeg2000.Kuant q = ku.kuant;
        int exp;
        double mant;
        if (q == null) {
            exp = ku.komp.bit;
            mant = 0;
        } else if (q.gaya == 1) {
            exp = q.exp[0] - (s.idx == 0 ? 0 : (s.idx - 1) / 3);
            if (exp < 0) exp = 0;
            mant = q.mant[0];
        } else {
            int i = Math.min(s.idx, Math.max(0, q.jumlah - 1));
            exp = q.exp[i];
            mant = q.mant[i];
        }
        s.exp = exp;
        int gain = orientasi == 0 ? 0 : orientasi == 3 ? 2 : 1;
        int rb = ku.komp.bit + gain;
        s.langkah = Math.pow(2, rb - exp) * (1 + mant / 2048.0);
        s.mb = (q == null ? 2 : q.penjaga) + exp - 1;
        return s;
    }

    static void bangunPresink(KompUbin ku, Res res) {
        MesinJpeg2000.Gaya g = ku.gaya;
        int ppx = g.presinkX == null ? 15 : g.presinkX[res.r];
        int ppy = g.presinkY == null ? 15 : g.presinkY[res.r];
        int pw = 1 << ppx, ph = 1 << ppy;
        int px0 = Math.floorDiv(res.x0, pw);
        int px1 = MesinJpeg2000.ceilDiv(res.x1, pw);
        int py0 = Math.floorDiv(res.y0, ph);
        int py1 = MesinJpeg2000.ceilDiv(res.y1, ph);
        int cbw = 1 << Math.min(g.cbX, res.r == 0 ? ppx : ppx - 1);
        int cbh = 1 << Math.min(g.cbY, res.r == 0 ? ppy : ppy - 1);
        if (cbw < 1) cbw = 1;
        if (cbh < 1) cbh = 1;
        for (int py = py0; py < py1; py++)
            for (int px = px0; px < px1; px++) {
                Presink pr = new Presink();
                pr.px = px;
                pr.py = py;
                int rx0 = Math.max(res.x0, px * pw);
                int rx1 = Math.min(res.x1, (px + 1) * pw);
                int ry0 = Math.max(res.y0, py * ph);
                int ry1 = Math.min(res.y1, (py + 1) * ph);
                for (Sub s : res.sub) {
                    int ox = (s.orientasi == 1 || s.orientasi == 3)
                            ? 1 : 0;
                    int oy = (s.orientasi == 2 || s.orientasi == 3)
                            ? 1 : 0;
                    int sx0, sx1, sy0, sy1;
                    if (res.r == 0) {
                        sx0 = rx0; sx1 = rx1; sy0 = ry0; sy1 = ry1;
                    } else {
                        sx0 = MesinJpeg2000.ceilDiv(rx0 - ox, 2);
                        sx1 = MesinJpeg2000.ceilDiv(rx1 - ox, 2);
                        sy0 = MesinJpeg2000.ceilDiv(ry0 - oy, 2);
                        sy1 = MesinJpeg2000.ceilDiv(ry1 - oy, 2);
                    }
                    sx0 = Math.max(sx0, s.x0);
                    sx1 = Math.min(sx1, s.x1);
                    sy0 = Math.max(sy0, s.y0);
                    sy1 = Math.min(sy1, s.y1);
                    List<int[]> kolom = potong(sx0, sx1, cbw);
                    List<int[]> baris = potong(sy0, sy1, cbh);
                    Blok[][] grid = new Blok[baris.size()]
                            [kolom.size()];
                    for (int j = 0; j < baris.size(); j++)
                        for (int i = 0; i < kolom.size(); i++) {
                            Blok b = new Blok();
                            b.x0 = kolom.get(i)[0];
                            b.y0 = baris.get(j)[0];
                            b.w = kolom.get(i)[1] - b.x0;
                            b.h = baris.get(j)[1] - b.y0;
                            b.orientasi = s.orientasi;
                            b.subIdx = s.idx;
                            grid[j][i] = b;
                        }
                    pr.blok.add(grid);
                    pr.pohonMasuk.add(new MesinJpeg2000Tag.PohonTag(kolom.size(),
                            baris.size()));
                    pr.pohonNol.add(new MesinJpeg2000Tag.PohonTag(kolom.size(),
                            baris.size()));
                }
                res.presink.add(pr);
            }
    }

    static List<int[]> potong(int awal, int akhir, int ukuran) {
        List<int[]> hasil = new ArrayList<>();
        if (akhir <= awal) return hasil;
        int k = Math.floorDiv(awal, ukuran);
        for (int x = k * ukuran; x < akhir; x += ukuran) {
            int a = Math.max(awal, x);
            int b = Math.min(akhir, x + ukuran);
            if (b > a) hasil.add(new int[]{a, b});
        }
        return hasil;
    }

}
