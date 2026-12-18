package com.pla.manajermandiri.mesin;

/**
 * Bingkai B RV20 (H.263 B-picture) tulisan sendiri:
 * mb_type direct/maju/mundur/dua-arah/intra, cbpc/cbpy,
 * dquant termodifikasi, MV direct diskala waktu dari
 * makroblok seletak acuan mundur.
 */
final class MesinRealVideoB {
    private MesinRealVideoB() {}

    // Indeks: 0 direct, 1 direct+cbp, 2 direct+cbp+quant,
    // 3 maju, 4 maju+cbp, 5 maju+cbp+quant, 6 mundur,
    // 7 mundur+cbp, 8 mundur+cbp+quant, 9 dua-arah,
    // 10 dua-arah+cbp, 11 dua-arah+cbp+quant, 12 stuffing,
    // 13 intra+cbp, 14 intra+cbp+quant.
    private static final int[][] MB_TYPE = {
        {1,1},{3,3},{1,5},{4,4},{5,4},{6,6},{2,4},{3,4},
        {7,6},{4,6},{5,6},{1,6},{1,10},{1,7},{1,8}};
    private static final int[][] CBPC = {
        {0,1},{2,2},{7,3},{6,3}};

    static void dekodeMb(MesinH263 inti, MesinBit bit,
            int mbX, int mbY, byte[] majuY, byte[] majuU,
            byte[] majuV, int[][] mvSeletak,
            boolean[] delapanSeletak, long pb, long pp)
            throws Exception {
        int idx = mbY * inti.mbW + mbX;
        int tipe;
        do {
            tipe = bit.vlc(MB_TYPE);
            if (tipe < 0)
                throw new Exception("mb_type B RV20 rusak");
        } while (tipe == 12);
        boolean intra = tipe >= 13;
        boolean adaCbp = tipe % 3 != 0 || intra;
        boolean adaQuant = tipe % 3 == 2 || tipe == 14;
        int cbp = 0;
        if (adaCbp) {
            int cbpc = bit.vlc(CBPC);
            if (cbpc < 0)
                throw new Exception("cbpc B RV20 rusak");
            int cbpy = bit.vlc(MesinH263Tabel.CBPY);
            if (cbpy < 0)
                throw new Exception("cbpy B RV20 rusak");
            if (!intra) cbpy ^= 0xF;
            cbp = (cbpy << 2) | cbpc;
        }
        if (adaQuant)
            inti.kuant = MesinH263Aic.bacaDquant(bit, inti.kuant);
        inti.kuantMb[idx] = inti.kuant;
        inti.intraMb[idx] = intra;
        inti.terkodeMb[idx] = true;
        if (intra) {
            for (int b = 0; b < 6; b++)
                inti.blokIntra(bit, mbX, mbY, b,
                        (cbp >> (5 - b) & 1) != 0);
            return;
        }
        int[][] mvMaju = new int[4][], mvMundur = new int[4][];
        if (tipe < 3) { // direct
            long ppAman = pp == 0 ? 1 : pp;
            for (int blk = 0; blk < 4; blk++) {
                int[] co = delapanSeletak != null
                        && delapanSeletak[idx]
                        ? mvSeletak[idx * 4 + blk]
                        : mvSeletak[idx * 4];
                if (co == null) co = new int[2];
                mvMaju[blk] = new int[]{
                    (int) (co[0] * pb / ppAman),
                    (int) (co[1] * pb / ppAman)};
                mvMundur[blk] = new int[]{
                    (int) (co[0] * (pb - ppAman) / ppAman),
                    (int) (co[1] * (pb - ppAman) / ppAman)};
            }
        } else {
            boolean maju = tipe >= 3 && tipe <= 5 || tipe >= 9;
            boolean mundur = tipe >= 6 && tipe <= 8 || tipe >= 9;
            int[] mvF = null, mvB = null;
            if (maju) {
                mvF = inti.bacaMv(bit,
                        prediktor(inti, mbX, mbY, false));
                inti.mvMb[idx] = mvF;
            }
            if (mundur) {
                mvB = inti.bacaMv(bit,
                        prediktor(inti, mbX, mbY, true));
                inti.mvMbMundur[idx] = mvB;
            }
            for (int blk = 0; blk < 4; blk++) {
                mvMaju[blk] = mvF;
                mvMundur[blk] = mvB;
            }
        }
        prediksi(inti, mbX, mbY, mvMaju, mvMundur,
                majuY, majuU, majuV);
        for (int b = 0; b < 6; b++)
            if ((cbp >> (5 - b) & 1) != 0)
                inti.blokInter(bit, mbX, mbY, b);
    }

    private static int[] prediktor(MesinH263 inti, int mbX,
            int mbY, boolean mundur) {
        int[][] mv = mundur ? inti.mvMbMundur : inti.mvMb;
        int[] a = tetangga(inti, mv, mbX - 1, mbY, mbX, mbY);
        int[] b = tetangga(inti, mv, mbX, mbY - 1, mbX, mbY);
        int[] c = tetangga(inti, mv, mbX + 1, mbY - 1,
                mbX, mbY);
        // Kandidat hilang sama seperti bingkai P: kiri dan
        // kanan-atas diganti nol, atas diganti kiri.
        if (a == null) a = new int[2];
        if (b == null) b = a;
        if (c == null) c = new int[2];
        return new int[]{median(a[0], b[0], c[0]),
                median(a[1], b[1], c[1])};
    }

    private static int[] tetangga(MesinH263 inti, int[][] mv,
            int x, int y, int mbX, int mbY) {
        if (x < 0 || y < 0 || x >= inti.mbW || y >= inti.mbH)
            return null;
        if (!inti.dalamSlice(x, y)) return null;
        if (y < mbY && inti.barisPertamaSlice(mbX, mbY))
            return null;
        int i = y * inti.mbW + x;
        if (inti.intraMb[i]) return new int[2];
        return mv[i];
    }

    private static int median(int a, int b, int c) {
        return Math.max(Math.min(a, b),
                Math.min(Math.max(a, b), c));
    }

    private static void prediksi(MesinH263 inti, int mbX,
            int mbY, int[][] mvMaju, int[][] mvMundur,
            byte[] majuY, byte[] majuU, byte[] majuV) {
        boolean dua = mvMaju[0] != null && mvMundur[0] != null;
        byte[] tmpY = dua ? new byte[inti.curY.length] : null;
        byte[] tmpU = dua ? new byte[inti.curU.length] : null;
        byte[] tmpV = dua ? new byte[inti.curV.length] : null;
        if (mvMaju[0] != null)
            arah(inti, mbX, mbY, mvMaju, majuY, majuU, majuV,
                    dua ? tmpY : inti.curY,
                    dua ? tmpU : inti.curU,
                    dua ? tmpV : inti.curV);
        if (mvMundur[0] != null)
            arah(inti, mbX, mbY, mvMundur, inti.refY, inti.refU,
                    inti.refV, inti.curY, inti.curU, inti.curV);
        if (dua) {
            rata(tmpY, inti.curY, inti.langkahY,
                    mbX * 16, mbY * 16, 16, 16);
            rata(tmpU, inti.curU, inti.langkahC,
                    mbX * 8, mbY * 8, 8, 8);
            rata(tmpV, inti.curV, inti.langkahC,
                    mbX * 8, mbY * 8, 8, 8);
        }
    }

    private static void rata(byte[] a, byte[] b, int langkah,
            int x0, int y0, int w, int h) {
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = (y0 + y) * langkah + x0 + x;
                b[i] = (byte) (((a[i] & 0xFF) + (b[i] & 0xFF) + 1)
                        >> 1);
            }
    }

    private static void arah(MesinH263 inti, int mbX, int mbY,
            int[][] mv, byte[] refY, byte[] refU, byte[] refV,
            byte[] curY, byte[] curU, byte[] curV) {
        int jumlahX = 0, jumlahY = 0;
        for (int blk = 0; blk < 4; blk++) {
            jumlahX += mv[blk][0];
            jumlahY += mv[blk][1];
            MesinVideoInti.prediksi(refY, inti.langkahY,
                    inti.langkahY, inti.mbH * 16, curY,
                    inti.langkahY, mbX * 16 + (blk % 2) * 8,
                    mbY * 16 + (blk / 2) * 8, 8, 8,
                    mv[blk][0], mv[blk][1],
                    inti.bulatTambahSatu);
        }
        int cx = (int) Math.round(jumlahX / 8.0);
        int cy = (int) Math.round(jumlahY / 8.0);
        MesinVideoInti.prediksi(refU, inti.langkahC,
                inti.langkahC, inti.mbH * 8, curU, inti.langkahC,
                mbX * 8, mbY * 8, 8, 8, cx, cy, inti.bulatTambahSatu);
        MesinVideoInti.prediksi(refV, inti.langkahC,
                inti.langkahC, inti.mbH * 8, curV, inti.langkahC,
                mbX * 8, mbY * 8, 8, 8, cx, cy, inti.bulatTambahSatu);
    }
}
