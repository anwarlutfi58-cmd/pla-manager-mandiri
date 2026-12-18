package com.pla.manajermandiri.mesin;

/** Blok intra/inter MPEG-4 Part 2: prediksi DC/AC, TCOEF, dekuantisasi. */
final class MesinMpeg4Blok {
    private MesinMpeg4Blok() {}

    private static int komponen(int blk) { return blk < 4 ? 0 : blk - 3; }

    private static int indeksBlok(MesinMpeg4 m, int mbX, int mbY, int blk) {
        if (blk < 4)
            return (mbY * 2 + blk / 2) * m.mbW * 2 + mbX * 2 + blk % 2;
        return mbY * m.mbW + mbX;
    }

    private static int[] posisi(MesinMpeg4 m, int mbX, int mbY, int blk) {
        if (blk < 4) return new int[]{mbX * 16 + (blk % 2) * 8,
                mbY * 16 + (blk / 2) * 8, m.langkahY};
        return new int[]{mbX * 8, mbY * 8, m.langkahC};
    }

    private static byte[] bidang(MesinMpeg4 m, int blk) {
        return blk < 4 ? m.curY : blk == 4 ? m.curU : m.curV;
    }

    private static boolean pakaiDcVlc(MesinMpeg4 m) {
        if (m.thrDc == 0) return true;
        if (m.thrDc == 7) return false;
        int qp = m.adaKuantPrev ? m.kuantPrev : m.kuant;
        return qp < 11 + m.thrDc * 2;
    }

    private static int skalaDc(boolean luma, int qp) {
        if (luma) {
            if (qp <= 4) return 8;
            if (qp <= 8) return 2 * qp;
            if (qp <= 24) return qp + 8;
            return 2 * qp - 16;
        }
        if (qp <= 4) return 8;
        if (qp <= 24) return (qp + 13) / 2;
        return qp - 6;
    }

    static void blokIntra(MesinMpeg4 m, MesinBit b, int mbX, int mbY, int blk,
            boolean adaPola, boolean acPred) throws Exception {
        int komp = komponen(blk), idx = indeksBlok(m, mbX, mbY, blk);
        int lebarBlok = komp == 0 ? m.mbW * 2 : m.mbW;
        int bx = komp == 0 ? mbX * 2 + blk % 2 : mbX;
        int by = komp == 0 ? mbY * 2 + blk / 2 : mbY;
        int fa = dcTetangga(m, komp, bx - 1, by, lebarBlok);
        int fb = dcTetangga(m, komp, bx - 1, by - 1, lebarBlok);
        int fc = dcTetangga(m, komp, bx, by - 1, lebarBlok);
        boolean dariAtas = Math.abs(fa - fb) < Math.abs(fb - fc);
        int[] qf = new int[64];
        boolean dcVlc = pakaiDcVlc(m);
        if (m.dcPartisi != null) {
            qf[0] = m.dcPartisi[blk];
            dcVlc = true;
        } else if (dcVlc) {
            int s = b.vlc(blk < 4 ? MesinMpeg4Tabel.DC_LUMA
                    : MesinMpeg4Tabel.DC_KROMA);
            if (s < 0) throw new Exception("ukuran DC MPEG-4 rusak");
            int ukuran = (blk < 4 ? MesinMpeg4Tabel.DC_LUMA
                    : MesinMpeg4Tabel.DC_KROMA)[s][2];
            int selisih = 0;
            if (ukuran > 0) {
                int v = b.baca(ukuran);
                if (ukuran > 8) b.baca(1); // marker
                selisih = v < (1 << (ukuran - 1))
                        ? v - ((1 << ukuran) - 1) : v;
            }
            qf[0] = selisih;
        }
        if (adaPola) {
            int[] pindai = !acPred
                    ? (m.alternateScan ? MesinMpeg4PindaiAlt.V
                            : MesinH263Tabel.ZIGZAG)
                    : dariAtas && !m.alternateScan
                            ? MesinMpeg4PindaiAlt.H
                            : MesinMpeg4PindaiAlt.V;
            bacaTcoef(m, b, qf, dcVlc ? 1 : 0, pindai, true);
        }
        int skala = skalaDc(blk < 4, m.kuant);
        if (m.dcPartisi == null)
            qf[0] += (dariAtas ? fc : fa) / skala;
        if (acPred) prediksiAc(m, qf, komp, bx, by, lebarBlok, dariAtas);
        for (int i = 0; i < 64; i++)
            qf[i] = Math.max(-2048, Math.min(2047, qf[i]));
        m.dcF[komp][idx] = qf[0] * skala;
        m.qpBlok[komp][idx] = m.kuant;
        m.intraBlok[komp][idx] = true;
        for (int i = 1; i < 8; i++) {
            m.acBlok[komp][idx][i - 1] = qf[i];
            m.acBlok[komp][idx][7 + i - 1] = qf[i * 8];
        }
        double[] koef = dekuant(m, qf, true, blk < 4);
        int[] p = posisi(m, mbX, mbY, blk);
        byte[] bid = bidang(m, blk);
        if (m.dctField && blk < 4) {
            for (int y = 0; y < 8; y++)
                for (int x = 0; x < 8; x++)
                    bid[(mbY * 16 + blk / 2 + 2 * y) * p[2]
                            + p[0] + x] = 0;
            tambahField(koef, bid, p[2], p[0],
                    mbY * 16 + blk / 2);
        } else {
            for (int y = 0; y < 8; y++)
                for (int x = 0; x < 8; x++)
                    bid[(p[1] + y) * p[2] + p[0] + x] = 0;
            MesinVideoInti.idctTambah(koef, bid, p[2], p[0], p[1]);
        }
    }

    /** IDCT blok DCT field: baris hasil ke garis field
     *  berselang satu (paritas awal y0). */
    private static void tambahField(double[] koef, byte[] bid,
            int langkah, int x0, int y0) {
        MesinJpegRakit.idct(koef);
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++) {
                int i = (y0 + 2 * y) * langkah + x0 + x;
                if (i < 0 || i >= bid.length) continue;
                int v = (bid[i] & 0xFF)
                        + (int) Math.round(koef[y * 8 + x]);
                bid[i] = (byte) Math.max(0, Math.min(255, v));
            }
    }

    private static int dcTetangga(MesinMpeg4 m, int komp, int bx, int by, int lebarBlok) {
        int tinggiBlok = komp == 0 ? m.mbH * 2 : m.mbH;
        if (bx < 0 || by < 0 || bx >= lebarBlok || by >= tinggiBlok)
            return 1024;
        int idx = by * lebarBlok + bx;
        int mb = komp == 0 ? (by / 2) * m.mbW + bx / 2
                : by * m.mbW + bx;
        if (mb < m.paketMulaiMb) return 1024;
        return m.intraBlok[komp][idx] ? m.dcF[komp][idx] : 1024;
    }

    private static void prediksiAc(MesinMpeg4 m, int[] qf, int komp, int bx, int by,
            int lebarBlok, boolean dariAtas) {
        int nx = dariAtas ? bx : bx - 1, ny = dariAtas ? by - 1 : by;
        int tinggiBlok = komp == 0 ? m.mbH * 2 : m.mbH;
        if (nx < 0 || ny < 0 || nx >= lebarBlok || ny >= tinggiBlok)
            return;
        int idx = ny * lebarBlok + nx;
        int mb = komp == 0 ? (ny / 2) * m.mbW + nx / 2
                : ny * m.mbW + nx;
        if (mb < m.paketMulaiMb || !m.intraBlok[komp][idx]) return;
        int qpN = m.qpBlok[komp][idx];
        for (int i = 1; i < 8; i++) {
            if (dariAtas)
                qf[i] += m.acBlok[komp][idx][i - 1] * qpN / m.kuant;
            else
                qf[i * 8] += m.acBlok[komp][idx][7 + i - 1]
                        * qpN / m.kuant;
        }
    }

    static void blokInter(MesinMpeg4 m, MesinBit b, int mbX, int mbY, int blk)
            throws Exception {
        int[] qf = new int[64];
        bacaTcoef(m, b, qf, 0, m.alternateScan
                ? MesinMpeg4PindaiAlt.V : MesinH263Tabel.ZIGZAG,
                false);
        double[] koef = dekuant(m, qf, false, blk < 4);
        int[] p = posisi(m, mbX, mbY, blk);
        if (m.dctField && blk < 4)
            tambahField(koef, bidang(m, blk), p[2], p[0],
                    mbY * 16 + blk / 2);
        else
            MesinVideoInti.idctTambah(koef, bidang(m, blk), p[2],
                    p[0], p[1]);
    }

    /** DC intra partisi: baca selisih VLC, tambah prediktor,
     *  simpan keadaan prediksi; kembalikan QF DC akhir. */
    static int bacaDcPartisi(MesinMpeg4 m, MesinBit b, int mbX,
            int mbY, int blk) throws Exception {
        int komp = komponen(blk), idx = indeksBlok(m, mbX, mbY, blk);
        int lebarBlok = komp == 0 ? m.mbW * 2 : m.mbW;
        int bx = komp == 0 ? mbX * 2 + blk % 2 : mbX;
        int by = komp == 0 ? mbY * 2 + blk / 2 : mbY;
        int fa = dcTetangga(m, komp, bx - 1, by, lebarBlok);
        int fb = dcTetangga(m, komp, bx - 1, by - 1, lebarBlok);
        int fc = dcTetangga(m, komp, bx, by - 1, lebarBlok);
        boolean dariAtas = Math.abs(fa - fb) < Math.abs(fb - fc);
        int s = b.vlc(blk < 4 ? MesinMpeg4Tabel.DC_LUMA
                : MesinMpeg4Tabel.DC_KROMA);
        if (s < 0) throw new Exception("ukuran DC partisi rusak");
        int ukuran = (blk < 4 ? MesinMpeg4Tabel.DC_LUMA
                : MesinMpeg4Tabel.DC_KROMA)[s][2];
        int selisih = 0;
        if (ukuran > 0) {
            int v = b.baca(ukuran);
            if (ukuran > 8) b.baca(1);
            selisih = v < (1 << (ukuran - 1))
                    ? v - ((1 << ukuran) - 1) : v;
        }
        int skala = skalaDc(blk < 4, m.kuant);
        int qf0 = selisih + (dariAtas ? fc : fa) / skala;
        qf0 = Math.max(-2048, Math.min(2047, qf0));
        m.dcF[komp][idx] = qf0 * skala;
        m.qpBlok[komp][idx] = m.kuant;
        m.intraBlok[komp][idx] = true;
        return qf0;
    }

    private static void bacaTcoef(MesinMpeg4 m, MesinBit b,
            int[] qf, int mulai, int[] pindai, boolean intra)
            throws Exception {
        int indeks = mulai;
        while (true) {
            int last, run, level;
            if (m.rvlc) {
                int[] t = bacaSatuRvlc(b, intra);
                last = t[0]; run = t[1]; level = t[2];
            } else if (b.intip(7) == 0x03) { // escape 0000011
                b.baca(7);
                int jenis = b.baca(1);
                if (jenis == 0) { // tipe 1: level diperpanjang
                    int[] t = bacaSatuTcoef(b, intra);
                    last = t[0]; run = t[1];
                    int lmax = MesinMpeg4Tabel.lmax(intra, last, run);
                    level = t[2] < 0 ? t[2] - lmax : t[2] + lmax;
                } else if (b.baca(1) == 0) { // tipe 2: run panjang
                    int[] t = bacaSatuTcoef(b, intra);
                    last = t[0]; level = t[2];
                    run = t[1] + MesinMpeg4Tabel.rmax(intra, last,
                            Math.abs(level)) + 1;
                } else { // tipe 3: last/run/level langsung
                    last = b.baca(1); run = b.baca(6); b.baca(1);
                    level = b.bacaTanda(12); b.baca(1);
                }
            } else {
                int[] t = bacaSatuTcoef(b, intra);
                last = t[0]; run = t[1]; level = t[2];
            }
            indeks += run;
            if (indeks > 63)
                throw new Exception("koefisien MPEG-4 melampaui blok");
            qf[pindai[indeks]] = level;
            indeks++;
            if (last == 1 || indeks > 63) break;
        }
    }

    private static int[] bacaSatuRvlc(MesinBit b, boolean intra)
            throws Exception {
        if (b.intip(4) == 0) { // escape RVLC 0000
            b.baca(4);
            if (b.baca(1) != 1)
                throw new Exception("penanda escape RVLC hilang");
            int last = b.baca(1);
            int run = b.baca(6);
            if (b.baca(1) != 1)
                throw new Exception("penanda escape RVLC hilang");
            int level = b.baca(11);
            if (b.baca(5) != 0x10)
                throw new Exception("escape balik RVLC hilang");
            if (b.baca(1) == 1) level = -level;
            return new int[]{last, run, level};
        }
        int[][] tabel = intra ? MesinMpeg4Rvlc.INTRA
                : MesinMpeg4Rvlc.INTER;
        int s = b.vlc(tabel);
        if (s < 0) throw new Exception("RVLC tidak dikenal");
        int level = tabel[s][4];
        if (b.baca(1) == 1) level = -level;
        return new int[]{tabel[s][2], tabel[s][3], level};
    }

    private static int[] bacaSatuTcoef(MesinBit b, boolean intra)
            throws Exception {
        int[][] tabel = intra ? MesinMpeg4Tabel.TCOEF_INTRA
                : MesinMpeg4Tabel.TCOEF_INTER;
        int s = b.vlc(tabel);
        if (s < 0) throw new Exception("TCOEF MPEG-4 tidak dikenal");
        int level = tabel[s][4];
        if (b.baca(1) == 1) level = -level;
        return new int[]{tabel[s][2], tabel[s][3], level};
    }

    private static double[] dekuant(MesinMpeg4 m, int[] qf, boolean intra, boolean luma) {
        double[] f = new double[64];
        for (int i = 0; i < 64; i++) {
            int q = qf[i];
            if (q == 0) continue;
            double v;
            if (intra && i == 0) {
                v = skalaDc(luma, m.kuant) * q;
            } else if (m.jenisKuant == 1) {
                if (intra)
                    v = (q * m.matriksIntra[i] * 2 * m.kuant) / 16;
                else
                    v = ((2 * q + (q > 0 ? 1 : -1))
                            * m.matriksNon[i] * m.kuant) / 16;
            } else {
                int besar = (2 * Math.abs(q) + 1) * m.kuant;
                if ((m.kuant & 1) == 0) besar -= 1;
                v = q < 0 ? -besar : besar;
            }
            f[i] = Math.max(-2048, Math.min(2047, v));
        }
        if (m.jenisKuant == 1) { // mismatch control metode 1
            long jumlah = 0;
            for (double v : f) jumlah += (long) v;
            if ((jumlah & 1) == 0) f[63] = ((long) f[63]) ^ 1;
        }
        return f;
    }
}
