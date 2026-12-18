package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Geometri dan paket JPEG2000: resolusi, subband, presink,
 * blok kode, pohon tag, kepala paket, urutan progresi/POC,
 * dekuantisasi, ROI, MCT, dan wavelet balik per ubin.
 */
final class MesinJpeg2000Paket {
    private MesinJpeg2000Paket() {}

    static final class HasilUbin {
        int[][] sampel;
        int[] lebar, tinggi;
    }

    static HasilUbin dekodeUbin(byte[] data, byte[] kepalaPaket,
            MesinJpeg2000.Komp[] komp,
            MesinJpeg2000.Gaya[] gaya,
            MesinJpeg2000.Kuant[] kuant, int[] roi,
            List<MesinJpeg2000.Poc> poc,
            int tx0, int ty0, int tx1, int ty1) throws Exception {
        MesinJpeg2000Geometri.KompUbin[] ku = new MesinJpeg2000Geometri.KompUbin[komp.length];
        for (int c = 0; c < komp.length; c++) {
            ku[c] = MesinJpeg2000Geometri.bangun(komp[c], gaya[c], kuant[c], roi[c],
                    tx0, ty0, tx1, ty1);
        }
        bacaPaket(data, kepalaPaket, ku, poc);
        HasilUbin hasil = new HasilUbin();
        hasil.sampel = new int[komp.length][];
        hasil.lebar = new int[komp.length];
        hasil.tinggi = new int[komp.length];
        double[][] bidang = new double[komp.length][];
        for (int c = 0; c < komp.length; c++) {
            bidang[c] = sintesis(ku[c]);
            hasil.lebar[c] = ku[c].tcx1 - ku[c].tcx0;
            hasil.tinggi[c] = ku[c].tcy1 - ku[c].tcy0;
        }
        if (gaya[0].mct && komp.length >= 3
                && hasil.lebar[0] == hasil.lebar[1]
                && hasil.lebar[0] == hasil.lebar[2]
                && hasil.tinggi[0] == hasil.tinggi[1]
                && hasil.tinggi[0] == hasil.tinggi[2]) {
            terapkanMct(bidang, gaya[0].transformasi == 1);
        }
        for (int c = 0; c < komp.length; c++) {
            int n = hasil.lebar[c] * hasil.tinggi[c];
            hasil.sampel[c] = new int[n];
            int geser = komp[c].tanda ? 0 : 1 << (komp[c].bit - 1);
            int min = komp[c].tanda ? -(1 << (komp[c].bit - 1)) : 0;
            int maks = komp[c].tanda
                    ? (1 << (komp[c].bit - 1)) - 1
                    : (1 << komp[c].bit) - 1;
            for (int i = 0; i < n && i < bidang[c].length; i++) {
                int v = (int) Math.round(bidang[c][i]) + geser;
                hasil.sampel[c][i] =
                        Math.max(min, Math.min(maks, v));
            }
        }
        return hasil;
    }

    private static void terapkanMct(double[][] b, boolean reversible) {
        for (int i = 0; i < b[0].length; i++) {
            double y = b[0][i], cb = b[1][i], cr = b[2][i];
            if (reversible) {
                double g = y - Math.floor((cb + cr) / 4);
                b[0][i] = cr + g;
                b[1][i] = g;
                b[2][i] = cb + g;
            } else {
                b[0][i] = y + 1.402 * cr;
                b[1][i] = y - 0.34413 * cb - 0.71414 * cr;
                b[2][i] = y + 1.772 * cb;
            }
        }
    }

    private static final class Paket {
        int lapisan, r, c, p;
        long posY, posX;
    }

    private static void bacaPaket(byte[] data, byte[] kepalaPaket,
            MesinJpeg2000Geometri.KompUbin[] ku, List<MesinJpeg2000.Poc> poc)
            throws Exception {
        int lapisanMaks = 0, resMaks = 0;
        for (MesinJpeg2000Geometri.KompUbin k : ku) {
            lapisanMaks = Math.max(lapisanMaks, k.gaya.lapisan);
            resMaks = Math.max(resMaks, k.gaya.tingkat + 1);
        }
        List<MesinJpeg2000.Poc> daftar = new ArrayList<>();
        if (poc != null && !poc.isEmpty()) {
            daftar.addAll(poc);
        } else {
            MesinJpeg2000.Poc p = new MesinJpeg2000.Poc();
            p.rs = 0;
            p.cs = 0;
            p.lye = lapisanMaks;
            p.re = resMaks;
            p.ce = ku.length;
            p.urutan = ku[0].gaya.urutan;
            daftar.add(p);
        }
        Set<Long> sudah = new HashSet<>();
        int[] kursor = {0};
        MesinJpeg2000Tag.Bio bioKepala = kepalaPaket == null ? null
                : new MesinJpeg2000Tag.Bio(kepalaPaket, 0);
        for (MesinJpeg2000.Poc spec : daftar) {
            List<Paket> paket = new ArrayList<>();
            for (int c = spec.cs; c < Math.min(spec.ce, ku.length);
                    c++)
                for (int r = spec.rs;
                        r < Math.min(spec.re, ku[c].res.size()); r++)
                    for (int l = 0; l < Math.min(spec.lye,
                            ku[c].gaya.lapisan); l++)
                        for (int p = 0;
                                p < ku[c].res.get(r).presink.size();
                                p++) {
                            long kunci = ((long) l << 48)
                                    | ((long) r << 40)
                                    | ((long) c << 32) | p;
                            if (!sudah.add(kunci)) continue;
                            Paket pk = new Paket();
                            pk.lapisan = l;
                            pk.r = r;
                            pk.c = c;
                            pk.p = p;
                            MesinJpeg2000Geometri.Presink pr = ku[c].res.get(r).presink
                                    .get(p);
                            int nl = ku[c].gaya.tingkat;
                            int ppx = ku[c].gaya.presinkX == null
                                    ? 15 : ku[c].gaya.presinkX[r];
                            int ppy = ku[c].gaya.presinkY == null
                                    ? 15 : ku[c].gaya.presinkY[r];
                            pk.posX = ((long) pr.px << ppx)
                                    << (nl - r);
                            pk.posY = ((long) pr.py << ppy)
                                    << (nl - r);
                            paket.add(pk);
                        }
            paket.sort((a, b) -> banding(a, b, spec.urutan));
            for (Paket pk : paket) {
                bacaSatuPaket(data, kursor, bioKepala, ku[pk.c],
                        pk);
            }
        }
    }

    private static int banding(Paket a, Paket b, int urutan) {
        long[] ka, kb;
        switch (urutan) {
            case 1:
                ka = new long[]{a.r, a.lapisan, a.c, a.posY, a.posX};
                kb = new long[]{b.r, b.lapisan, b.c, b.posY, b.posX};
                break;
            case 2:
                ka = new long[]{a.r, a.posY, a.posX, a.c, a.lapisan};
                kb = new long[]{b.r, b.posY, b.posX, b.c, b.lapisan};
                break;
            case 3:
                ka = new long[]{a.posY, a.posX, a.c, a.r, a.lapisan};
                kb = new long[]{b.posY, b.posX, b.c, b.r, b.lapisan};
                break;
            case 4:
                ka = new long[]{a.c, a.posY, a.posX, a.r, a.lapisan};
                kb = new long[]{b.c, b.posY, b.posX, b.r, b.lapisan};
                break;
            default:
                ka = new long[]{a.lapisan, a.r, a.c, a.posY, a.posX};
                kb = new long[]{b.lapisan, b.r, b.c, b.posY, b.posX};
                break;
        }
        for (int i = 0; i < ka.length; i++)
            if (ka[i] != kb[i]) return Long.compare(ka[i], kb[i]);
        return 0;
    }

    private static final class Sumbangan {
        MesinJpeg2000Geometri.Blok blok;
        MesinJpeg2000Ebcot.Segmen segmen;
        int lintasan, panjang;
    }

    private static void bacaSatuPaket(byte[] data, int[] kursor,
            MesinJpeg2000Tag.Bio bioKepala, MesinJpeg2000Geometri.KompUbin ku, Paket pk) throws Exception {
        // SOP sebelum paket.
        if (kursor[0] + 1 < data.length
                && (data[kursor[0]] & 0xFF) == 0xFF
                && (data[kursor[0] + 1] & 0xFF) == 0x91) {
            kursor[0] += 6;
        }
        MesinJpeg2000Geometri.Res res = ku.res.get(pk.r);
        MesinJpeg2000Geometri.Presink pr = res.presink.get(pk.p);
        MesinJpeg2000Tag.Bio bio = bioKepala != null ? bioKepala
                : new MesinJpeg2000Tag.Bio(data, kursor[0]);
        List<Sumbangan> sumbangan = new ArrayList<>();
        if (bio.bit() != 0) {
            for (int si = 0; si < res.sub.size(); si++) {
                MesinJpeg2000Geometri.Blok[][] grid = pr.blok.get(si);
                for (int j = 0; j < grid.length; j++)
                    for (int i = 0; i < grid[j].length; i++) {
                        MesinJpeg2000Geometri.Blok b = grid[j][i];
                        boolean masuk;
                        if (!b.pernah) {
                            int v = pr.pohonMasuk.get(si)
                                    .dekode(bio, i, j,
                                            pk.lapisan + 1);
                            masuk = v <= pk.lapisan;
                        } else {
                            masuk = bio.bit() != 0;
                        }
                        if (!masuk) continue;
                        if (!b.pernah) {
                            b.bitplaneNol = pr.pohonNol.get(si)
                                    .dekode(bio, i, j, 999);
                        }
                        int lintasan = bacaLintasan(bio);
                        while (bio.bit() != 0) b.lblock++;
                        int sisa = lintasan;
                        while (sisa > 0) {
                            MesinJpeg2000Ebcot.Segmen seg =
                                    segmenKini(b, ku.gaya.gayaBlok);
                            int ambil = Math.min(sisa,
                                    seg.maksLintasan - seg.lintasan);
                            int bitPanjang = b.lblock
                                    + (31 - Integer
                                    .numberOfLeadingZeros(ambil));
                            Sumbangan s = new Sumbangan();
                            s.blok = b;
                            s.segmen = seg;
                            s.lintasan = ambil;
                            s.panjang = bio.baca(bitPanjang);
                            sumbangan.add(s);
                            seg.lintasan += ambil;
                            sisa -= ambil;
                        }
                        b.pernah = true;
                    }
            }
        }
        bio.sejajar();
        if (bioKepala == null) {
            kursor[0] = bio.pos;
            // EPH sesudah kepala.
            if (kursor[0] + 1 < data.length
                    && (data[kursor[0]] & 0xFF) == 0xFF
                    && (data[kursor[0] + 1] & 0xFF) == 0x92) {
                kursor[0] += 2;
            }
        } else if (bio.pos + 1 < bio.d.length
                && (bio.d[bio.pos] & 0xFF) == 0xFF
                && (bio.d[bio.pos + 1] & 0xFF) == 0x92) {
            bio.pos += 2;
        }
        for (Sumbangan s : sumbangan) {
            int ambil = Math.min(s.panjang,
                    Math.max(0, data.length - kursor[0]));
            byte[] potong = Arrays.copyOfRange(data, kursor[0],
                    kursor[0] + ambil);
            kursor[0] += s.panjang;
            byte[] gabung = Arrays.copyOf(s.segmen.data,
                    s.segmen.data.length + potong.length);
            System.arraycopy(potong, 0, gabung,
                    s.segmen.data.length, potong.length);
            s.segmen.data = gabung;
        }
    }

    private static MesinJpeg2000Ebcot.Segmen segmenKini(MesinJpeg2000Geometri.Blok b,
            int gayaBlok) {
        if (!b.segmen.isEmpty()) {
            MesinJpeg2000Ebcot.Segmen terakhir =
                    b.segmen.get(b.segmen.size() - 1);
            if (terakhir.lintasan < terakhir.maksLintasan)
                return terakhir;
        }
        MesinJpeg2000Ebcot.Segmen seg =
                new MesinJpeg2000Ebcot.Segmen();
        if ((gayaBlok & 0x04) != 0) {
            seg.maksLintasan = 1;
        } else if ((gayaBlok & 0x01) != 0) {
            if (b.segmen.isEmpty()) {
                seg.maksLintasan = 10;
            } else {
                int prev = b.segmen.get(b.segmen.size() - 1)
                        .maksLintasan;
                seg.maksLintasan = prev == 1 || prev == 10 ? 2 : 1;
            }
        } else {
            seg.maksLintasan = 109;
        }
        b.segmen.add(seg);
        return seg;
    }

    private static int bacaLintasan(MesinJpeg2000Tag.Bio bio) {
        if (bio.bit() == 0) return 1;
        if (bio.bit() == 0) return 2;
        int n = bio.baca(2);
        if (n != 3) return 3 + n;
        n = bio.baca(5);
        if (n != 31) return 6 + n;
        return 37 + bio.baca(7);
    }

    private static double[] sintesis(MesinJpeg2000Geometri.KompUbin ku) {
        // Dekode semua blok ke subband.
        for (MesinJpeg2000Geometri.Res res : ku.res) {
            for (int si = 0; si < res.sub.size(); si++) {
                MesinJpeg2000Geometri.Sub s = res.sub.get(si);
                for (MesinJpeg2000Geometri.Presink pr : res.presink) {
                    MesinJpeg2000Geometri.Blok[][] grid = pr.blok.get(si);
                    for (MesinJpeg2000Geometri.Blok[] baris : grid)
                        for (MesinJpeg2000Geometri.Blok b : baris) {
                            if (!b.pernah) continue;
                            int mb = s.mb + ku.roi;
                            int[] mag = MesinJpeg2000Ebcot.dekode(
                                    b.w, b.h, b.orientasi,
                                    ku.gaya.gayaBlok, mb,
                                    b.bitplaneNol, b.segmen);
                            for (int y = 0; y < b.h; y++)
                                for (int x = 0; x < b.w; x++) {
                                    int v = mag[y * b.w + x];
                                    if (ku.roi > 0
                                            && Math.abs(v) >=
                                            (1 << ku.roi)) {
                                        v = v >> ku.roi;
                                    }
                                    int gx = b.x0 - s.x0 + x;
                                    int gy = b.y0 - s.y0 + y;
                                    if (gx < 0 || gy < 0
                                            || gx >= s.x1 - s.x0
                                            || gy >= s.y1 - s.y0)
                                        continue;
                                    s.koef[gy * (s.x1 - s.x0) + gx]
                                            = v * s.langkah;
                                }
                        }
                }
            }
        }
        boolean reversible = ku.gaya.transformasi == 1;
        MesinJpeg2000Geometri.Res res0 = ku.res.get(0);
        MesinJpeg2000Geometri.Sub ll = res0.sub.get(0);
        double[] kini = ll.koef;
        int kiniW = ll.x1 - ll.x0, kiniH = ll.y1 - ll.y0;
        for (int r = 1; r < ku.res.size(); r++) {
            MesinJpeg2000Geometri.Res res = ku.res.get(r);
            MesinJpeg2000Geometri.Sub hl = res.sub.get(0), lh = res.sub.get(1),
                    hh = res.sub.get(2);
            kini = MesinJpeg2000Wavelet.gabung(kini, kiniW, kiniH,
                    hl.koef, hl.x1 - hl.x0, lh.koef, lh.x1 - lh.x0,
                    hh.koef, hh.x1 - hh.x0,
                    res.x0, res.y0, res.x1, res.y1, reversible);
            kiniW = res.x1 - res.x0;
            kiniH = res.y1 - res.y0;
        }
        return kini;
    }
}
