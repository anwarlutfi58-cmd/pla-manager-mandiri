package com.pla.manajermandiri.mesin;

/**
 * B-VOP MPEG-4 Part 2 tulisan sendiri: modb/mb_type/cbpb,
 * direct (skala TRB/TRD dari MV seletak bingkai acuan
 * mundur + mvdb), interpolate, forward, backward, intra.
 * Bingkai B tidak menjadi acuan.
 */
final class MesinMpeg4B {
    private MesinMpeg4B() {}

    // mb_type B-VOP: 1 direct, 01 interpolate (dua arah),
    // 001 backward, 0001 forward. B-VOP tidak punya intra.
    private static final int[][] MB_TYPE = {
        {1, 1, 0}, {1, 2, 1}, {1, 3, 2}, {1, 4, 3}};

    static void dekode(MesinMpeg4 m, MesinBit b) throws Exception {
        m.mulaiBingkai();
        m.paketMulaiMb = 0;
        int[][] terakhir = new int[2][2]; // MV maju/mundur baris ini
        int[][][] terakhirField = new int[2][2][2];
        int total = m.mbW * m.mbH;
        for (int idx = 0; idx < total; idx++) {
            // Sisa data hanya pengisi: makroblok sisanya
            // terlewat (direct tanpa residual).
            if (b.posisi >= b.data.length * 8 - 7) {
                for (int k = idx; k < total; k++)
                    prediksiDirectLewat(m, k % m.mbW, k / m.mbW);
                break;
            }
            int lompat = m.bacaPaketVideo(b, 2, idx, total);
            if (idx % m.mbW == 0 || m.paketBaru) {
                terakhir = new int[2][2];
                terakhirField = new int[2][2][2];
            }
            if (lompat > idx) {
                for (int k = idx; k < lompat && k < total; k++)
                    prediksiDirectLewat(m, k % m.mbW, k / m.mbW);
                idx = lompat;
                if (idx >= total) break;
            }
            dekodeMb(m, b, idx % m.mbW, idx / m.mbW, terakhir, terakhirField);
        }
    }

    private static void dekodeMb(MesinMpeg4 m, MesinBit b,
            int mbX, int mbY, int[][] terakhir,
            int[][][] terakhirField) throws Exception {
        int idx = mbY * m.mbW + mbX;
        // Makroblok seletak di acuan mundur yang not_coded:
        // B-VOP ikut terlewat tanpa bit apa pun (direct nol).
        if (m.lewatiAcuan != null
                && idx < m.lewatiAcuan.length
                && m.lewatiAcuan[idx]) {
            prediksiDirectLewat(m, mbX, mbY);
            return;
        }
        // modb: '00' mb_type+cbpb, '01' mb_type saja,
        // '1' direct tanpa cbpb.
        int modb;
        if (b.baca(1) == 1) modb = 2;
        else modb = b.baca(1);
        int tipe = 0, cbp = 0;
        if (modb != 2) {
            int s = b.vlc(MB_TYPE);
            if (s < 0)
                throw new Exception("mb_type B-VOP tidak dikenal");
            tipe = MB_TYPE[s][2];
            if (modb == 0) cbp = b.baca(6);
        }
        m.intraMb[idx] = false;
        // dquant B-VOP: bukan direct dan cbpb bukan nol:
        // 1 bit penanda, bila 1 diikuti 1 bit arah (-2/+2).
        if (tipe != 0 && cbp != 0 && b.baca(1) == 1)
            m.kuant = Math.max(1, Math.min(31,
                    m.kuant + b.baca(1) * 4 - 2));
        m.dctField = false;
        boolean field = false;
        if (m.interlace && modb != 2) {
            if (cbp != 0) m.dctField = b.baca(1) == 1;
            if (tipe != 0) field = b.baca(1) == 1;
        }
        int[][] mvMaju = new int[4][], mvMundur = new int[4][];
        if (tipe == 0) { // direct
            // mvdb ada pada direct terkode (modb 00/01),
            // bukan hanya modb 00.
            int[] delta = modb == 2 ? new int[2]
                    : MesinMpeg4Gerak.bacaMvF(m, b, new int[2], 1);
            if (m.interlace && m.fieldMbCo != null
                    && idx < m.fieldMbCo.length
                    && m.fieldMbCo[idx]) {
                prediksiDirectField(m, mbX, mbY, delta);
                m.blokInterSemua(b, mbX, mbY, cbp);
                m.kuantPrev = m.kuant; m.adaKuantPrev = true;
                return;
            }
            mvDirect(m, idx, delta, mvMaju, mvMundur);
        } else if (field) {
            int[] pilihF = new int[2], pilihB = new int[2];
            int[][] mvF2 = new int[2][], mvB2 = new int[2][];
            if (tipe == 1 || tipe == 3) {
                pilihF[0] = b.baca(1); pilihF[1] = b.baca(1);
            }
            if (tipe == 1 || tipe == 2) {
                pilihB[0] = b.baca(1); pilihB[1] = b.baca(1);
            }
            if (tipe == 1 || tipe == 3) {
                for (int i = 0; i < 2; i++) {
                    mvF2[i] = MesinMpeg4Gerak.bacaMvF(m, b,
                            new int[]{terakhirField[0][i][0],
                                    terakhirField[0][i][1] / 2},
                            m.fcodeMaju);
                    terakhirField[0][i] = new int[]{mvF2[i][0],
                            mvF2[i][1] * 2};
                }
                terakhir[0] = terakhirField[0][0];
            }
            if (tipe == 1 || tipe == 2) {
                for (int i = 0; i < 2; i++) {
                    mvB2[i] = MesinMpeg4Gerak.bacaMvF(m, b,
                            new int[]{terakhirField[1][i][0],
                                    terakhirField[1][i][1] / 2},
                            m.fcodeMundur);
                    terakhirField[1][i] = new int[]{mvB2[i][0],
                            mvB2[i][1] * 2};
                }
                terakhir[1] = terakhirField[1][0];
            }
            prediksiBField(m, mbX, mbY,
                    tipe == 2 ? null : mvF2, pilihF,
                    tipe == 3 ? null : mvB2, pilihB);
            m.blokInterSemua(b, mbX, mbY, cbp);
            m.kuantPrev = m.kuant; m.adaKuantPrev = true;
            return;
        } else {
            int[] mvF = null, mvB = null;
            // Prediktor MV B-VOP: MV terakhir searah di baris
            // yang sama (nol di awal baris), bukan median.
            if (tipe == 1 || tipe == 3) {
                mvF = MesinMpeg4Gerak.bacaMvF(m, b,
                        terakhir[0], m.fcodeMaju);
                terakhir[0] = mvF;
                terakhirField[0][0] = mvF;
                terakhirField[0][1] = mvF;
            }
            if (tipe == 1 || tipe == 2) {
                mvB = MesinMpeg4Gerak.bacaMvF(m, b,
                        terakhir[1], m.fcodeMundur);
                terakhir[1] = mvB;
                terakhirField[1][0] = mvB;
                terakhirField[1][1] = mvB;
            }
            for (int blk = 0; blk < 4; blk++) {
                mvMaju[blk] = mvF;
                mvMundur[blk] = mvB;
            }
        }
        for (int blk = 0; blk < 4; blk++) {
            if (mvMaju[blk] != null) {
                m.mvMajuBlok[idx * 4 + blk] = mvMaju[blk];
                m.mvMajuValid[idx * 4 + blk] = true;
            }
            if (mvMundur[blk] != null) {
                m.mvMundurBlok[idx * 4 + blk] = mvMundur[blk];
                m.mvMundurValid[idx * 4 + blk] = true;
            }
        }
        prediksiB(m, mbX, mbY, mvMaju, mvMundur);
        m.blokInterSemua(b, mbX, mbY, cbp);
        m.kuantPrev = m.kuant; m.adaKuantPrev = true;
    }

    /** Direct field: skala MV field seletak dengan waktu
     *  field (paritas acuan/destinasi), pilihan field maju
     *  sama dengan acuan, mundur sama dengan paruh sendiri. */
    private static void prediksiDirectField(MesinMpeg4 m,
            int mbX, int mbY, int[] delta) {
        int idx = mbY * m.mbW + mbX;
        int trd = Math.max(1, m.waktuAcuan - m.waktuAcuanLama);
        int trb = m.waktuVop - m.waktuAcuanLama;
        int satuan = Math.max(1, fpb(trd, Math.abs(trb)));
        int pp = 2 * trd / satuan, pb = 2 * trb / satuan;
        int[][] mvF = new int[2][2], mvB = new int[2][2];
        int[] pilihF = new int[2], pilihB = new int[2];
        for (int i = 0; i < 2; i++) {
            int pilih = m.pilihFieldCo[idx][i];
            pilihF[i] = pilih; pilihB[i] = i;
            int tpp = m.topFieldFirst ? pp - pilih + i
                    : pp + pilih - i;
            int tpb = m.topFieldFirst ? pb - pilih + i
                    : pb + pilih - i;
            if (tpp <= 0) tpp = pp;
            for (int k = 0; k < 2; k++) {
                int co = m.mvFieldCo[idx][i][k];
                mvF[i][k] = co * tpb / tpp + delta[k];
                mvB[i][k] = delta[k] != 0 ? mvF[i][k] - co
                        : co * (tpb - tpp) / tpp;
            }
        }
        prediksiBField(m, mbX, mbY, mvF, pilihF, mvB, pilihB);
    }

    private static int fpb(int a, int b) {
        while (b != 0) { int t = a % b; a = b; b = t; }
        return a;
    }

    private static void mvDirect(MesinMpeg4 m, int idx,
            int[] delta, int[][] mvMaju, int[][] mvMundur) {
        int trd = Math.max(1, m.waktuAcuan - m.waktuAcuanLama);
        int trb = m.waktuVop - m.waktuAcuanLama;
        for (int blk = 0; blk < 4; blk++) {
            int[] co = m.mvCoValid != null
                    && m.mvCoValid[idx * 4 + blk]
                    ? m.mvCo[idx * 4 + blk] : new int[2];
            mvMaju[blk] = new int[2];
            mvMundur[blk] = new int[2];
            for (int k = 0; k < 2; k++) {
                // Skala direct memotong ke nol (bukan bulat):
                // maju = TRB/TRD*MVseletak + mvdb; mundur =
                // maju-MVseletak bila mvdb bukan nol, selain
                // itu (TRB-TRD)/TRD*MVseletak.
                mvMaju[blk][k] = trb * co[k] / trd + delta[k];
                mvMundur[blk][k] = delta[k] != 0
                        ? mvMaju[blk][k] - co[k]
                        : (trb - trd) * co[k] / trd;
            }
        }
    }

    /** Direct tanpa bit (terlewat/paket/ekor): makroblok
     *  seletak field tetap direct-field, bukan bingkai. */
    private static void prediksiDirectLewat(MesinMpeg4 m,
            int mbX, int mbY) {
        int idx = mbY * m.mbW + mbX;
        if (m.interlace && m.fieldMbCo != null
                && idx < m.fieldMbCo.length
                && m.fieldMbCo[idx]) {
            prediksiDirectField(m, mbX, mbY, new int[2]);
            return;
        }
        prediksiDirect(m, mbX, mbY);
    }

    private static void prediksiDirect(MesinMpeg4 m, int mbX,
            int mbY) {
        int idx = mbY * m.mbW + mbX;
        int[][] mvMaju = new int[4][], mvMundur = new int[4][];
        mvDirect(m, idx, new int[2], mvMaju, mvMundur);
        for (int blk = 0; blk < 4; blk++) {
            m.mvMajuBlok[idx * 4 + blk] = mvMaju[blk];
            m.mvMajuValid[idx * 4 + blk] = true;
            m.mvMundurBlok[idx * 4 + blk] = mvMundur[blk];
            m.mvMundurValid[idx * 4 + blk] = true;
        }
        prediksiB(m, mbX, mbY, mvMaju, mvMundur);
    }


    private static void prediksiBField(MesinMpeg4 m, int mbX,
            int mbY, int[][] mvF, int[] pilihF, int[][] mvB,
            int[] pilihB) {
        boolean dua = mvF != null && mvB != null;
        byte[] tmpY = dua ? new byte[m.curY.length] : null;
        byte[] tmpU = dua ? new byte[m.curU.length] : null;
        byte[] tmpV = dua ? new byte[m.curV.length] : null;
        if (mvF != null)
            MesinMpeg4Gerak.prediksiField(m, mbX, mbY, mvF[0],
                    pilihF[0], mvF[1], pilihF[1], m.refMajuY,
                    m.refMajuU, m.refMajuV, dua ? tmpY : m.curY,
                    dua ? tmpU : m.curU, dua ? tmpV : m.curV);
        if (mvB != null)
            MesinMpeg4Gerak.prediksiField(m, mbX, mbY, mvB[0],
                    pilihB[0], mvB[1], pilihB[1], m.refY, m.refU,
                    m.refV, m.curY, m.curU, m.curV);
        if (dua) {
            rataMb(m.curY, tmpY, m.langkahY, mbX * 16, mbY * 16,
                    16, 16);
            rataMb(m.curU, tmpU, m.langkahC, mbX * 8, mbY * 8,
                    8, 8);
            rataMb(m.curV, tmpV, m.langkahC, mbX * 8, mbY * 8,
                    8, 8);
        }
    }

    private static void prediksiB(MesinMpeg4 m, int mbX, int mbY,
            int[][] mvMaju, int[][] mvMundur) {
        boolean dua = mvMaju[0] != null && mvMundur[0] != null;
        // Acuan maju = IP lama, mundur = IP terakhir (ref).
        byte[] tmpY = dua ? new byte[m.curY.length] : null;
        byte[] tmpU = dua ? new byte[m.curU.length] : null;
        byte[] tmpV = dua ? new byte[m.curV.length] : null;
        if (mvMaju[0] != null)
            prediksiArah(m, mbX, mbY, mvMaju, m.refMajuY,
                    m.refMajuU, m.refMajuV,
                    dua ? tmpY : m.curY, dua ? tmpU : m.curU,
                    dua ? tmpV : m.curV);
        if (mvMundur[0] != null)
            prediksiArah(m, mbX, mbY, mvMundur, m.refY, m.refU,
                    m.refV, m.curY, m.curU, m.curV);
        if (dua) {
            rataMb(m.curY, tmpY, m.langkahY, mbX * 16, mbY * 16,
                    16, 16);
            rataMb(m.curU, tmpU, m.langkahC, mbX * 8, mbY * 8,
                    8, 8);
            rataMb(m.curV, tmpV, m.langkahC, mbX * 8, mbY * 8,
                    8, 8);
        }
    }

    private static void rataMb(byte[] a, byte[] b, int langkah,
            int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = (y0 + y) * langkah + x0 + x;
                a[i] = (byte) (((a[i] & 0xFF) + (b[i] & 0xFF) + 1)
                        >> 1);
            }
    }

    private static void prediksiArah(MesinMpeg4 m, int mbX, int mbY,
            int[][] mv, byte[] refY, byte[] refU, byte[] refV,
            byte[] curY, byte[] curU, byte[] curV) {
        boolean sama = true;
        for (int blk = 1; blk < 4; blk++)
            if (mv[blk][0] != mv[0][0] || mv[blk][1] != mv[0][1])
                sama = false;
        if (sama) {
            MesinMpeg4Gerak.prediksi(m, refY, m.langkahY, curY,
                    m.langkahY, mbX * 16, mbY * 16, 16, 16,
                    mv[0][0], mv[0][1], true);
            int cx = MesinMpeg4Gerak.mvKroma(m, mv[0][0]);
            int cy = MesinMpeg4Gerak.mvKroma(m, mv[0][1]);
            MesinMpeg4Gerak.prediksi(m, refU, m.langkahC, curU,
                    m.langkahC, mbX * 8, mbY * 8, 8, 8, cx, cy,
                    false);
            MesinMpeg4Gerak.prediksi(m, refV, m.langkahC, curV,
                    m.langkahC, mbX * 8, mbY * 8, 8, 8, cx, cy,
                    false);
            return;
        }
        int jumlahX = 0, jumlahY = 0;
        for (int blk = 0; blk < 4; blk++) {
            jumlahX += mv[blk][0]; jumlahY += mv[blk][1];
            MesinMpeg4Gerak.prediksi(m, refY, m.langkahY, curY,
                    m.langkahY, mbX * 16 + (blk % 2) * 8,
                    mbY * 16 + (blk / 2) * 8, 8, 8,
                    mv[blk][0], mv[blk][1], true);
        }
        int cx = MesinMpeg4Gerak.mvKroma4(m, jumlahX);
        int cy = MesinMpeg4Gerak.mvKroma4(m, jumlahY);
        MesinMpeg4Gerak.prediksi(m, refU, m.langkahC, curU,
                m.langkahC, mbX * 8, mbY * 8, 8, 8, cx, cy, false);
        MesinMpeg4Gerak.prediksi(m, refV, m.langkahC, curV,
                m.langkahC, mbX * 8, mbY * 8, 8, 8, cx, cy, false);
    }
}
