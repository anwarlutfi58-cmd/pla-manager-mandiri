package com.pla.manajermandiri.mesin;

/**
 * Data-partitioned MPEG-4 Part 2 tulisan sendiri: per paket
 * video, partisi pertama (kepala makroblok, vektor gerak,
 * dct_type intra, DC intra I-VOP), penanda, partisi kedua
 * (ac_pred, CBPY, dquant, dct_type/field_prediction inter,
 * DC intra P-VOP), lalu tekstur (RVLC bila reversible_vlc).
 * B-VOP tidak dipartisi.
 */
final class MesinMpeg4Partisi {
    private MesinMpeg4Partisi() {}

    // Penanda partisi: DC 19 bit, gerak 17 bit.
    private static final int PENANDA_DC = 0b1101011000000000001;
    private static final int PENANDA_GERAK = 0b11111000000000001;

    static void dekode(MesinMpeg4 m, MesinBit b, int tipeVop)
            throws Exception {
        int total = m.mbW * m.mbH;
        int[] tipeMb = new int[total];
        int[] cbpMb = new int[total];
        int[] kuantMb = new int[total];
        boolean[] acPredMb = new boolean[total];
        boolean[] dctFieldMb = new boolean[total];
        int[][] dcMb = new int[total][6];
        int idx = 0;
        while (idx < total) {
            int lompat = m.bacaPaketVideo(b, tipeVop, idx, total);
            if (lompat > idx) {
                for (int k = idx; k < lompat && k < total; k++) {
                    tipeMb[k] = -1;
                    m.lewatiMb[k] = true;
                    for (int j = 0; j < 4; j++)
                        m.mvValidBlok[k * 4 + j] = true;
                }
                idx = lompat;
                if (idx >= total) break;
            }
            int awalPaket = idx;
            // Partisi pertama sampai penanda.
            while (idx < total) {
                if (tipeVop == 0 && b.intip(19) == PENANDA_DC)
                    break;
                if (tipeVop == 1 && b.intip(17) == PENANDA_GERAK)
                    break;
                partisiSatu(m, b, tipeVop, idx, tipeMb, cbpMb,
                        kuantMb, dcMb, dctFieldMb);
                idx++;
            }
            int akhirPaket = idx;
            // Pengisi selaras byte (0 lalu 1 beruntun) sebelum
            // penanda partisi, bila penanda belum di posisi ini.
            int panjangPenanda = tipeVop == 0 ? 19 : 17;
            int penanda = tipeVop == 0 ? PENANDA_DC : PENANDA_GERAK;
            if (b.intip(panjangPenanda) != penanda)
                while (b.posisi % 8 != 0) b.baca(1);
            if (tipeVop == 0) {
                while (b.intip(9) == 1) b.baca(9);
                if (b.baca(19) != PENANDA_DC)
                    throw new Exception(
                            "penanda DC data-partitioned hilang");
            } else {
                while (b.intip(10) == 1) b.baca(10);
                if (b.baca(17) != PENANDA_GERAK)
                    throw new Exception(
                            "penanda gerak data-partitioned hilang");
            }
            for (int k = awalPaket; k < akhirPaket; k++)
                partisiDua(m, b, tipeVop, k, tipeMb, cbpMb,
                        kuantMb, acPredMb, dcMb, dctFieldMb);
            for (int k = awalPaket; k < akhirPaket; k++)
                tekstur(m, b, k, tipeMb, cbpMb, kuantMb,
                        acPredMb, dcMb, dctFieldMb);
        }
    }

    private static void partisiSatu(MesinMpeg4 m, MesinBit b,
            int tipeVop, int idx, int[] tipeMb, int[] cbpMb,
            int[] kuantMb, int[][] dcMb, boolean[] dctFieldMb)
            throws Exception {
        int mbX = idx % m.mbW, mbY = idx / m.mbW;
        if (tipeVop == 0) {
            int nilai;
            while (true) {
                int s = b.vlc(MesinMpeg4Tabel.MCBPC_I);
                if (s < 0)
                    throw new Exception("MCBPC partisi rusak");
                nilai = MesinMpeg4Tabel.MCBPC_I[s][2];
                if (nilai >= 0) break;
            }
            tipeMb[idx] = nilai / 4;
            cbpMb[idx] = nilai % 4;
            m.intraMb[idx] = true;
            if (tipeMb[idx] == 4)
                m.kuant = jepit(m.kuant
                        + MesinH263Tabel.DQUANT[b.baca(2)]);
            kuantMb[idx] = m.kuant;
            // I-VOP: dct_type intra di partisi pertama,
            // sesudah MCBPC/dquant dan sebelum DC.
            if (m.interlace)
                dctFieldMb[idx] = b.baca(1) == 1;
            for (int blk = 0; blk < 6; blk++)
                dcMb[idx][blk] = MesinMpeg4Blok.bacaDcPartisi(
                        m, b, mbX, mbY, blk);
            return;
        }
        if (b.baca(1) == 1) { // not_coded
            tipeMb[idx] = -1;
            m.lewatiMb[idx] = true;
            for (int j = 0; j < 4; j++)
                m.mvValidBlok[idx * 4 + j] = true;
            return;
        }
        int nilai;
        while (true) {
            int s = b.vlc(MesinMpeg4Tabel.MCBPC_P);
            if (s < 0) throw new Exception("MCBPC partisi rusak");
            nilai = MesinMpeg4Tabel.MCBPC_P[s][2];
            if (nilai >= 0) break;
        }
        tipeMb[idx] = nilai / 4;
        cbpMb[idx] = nilai % 4;
        m.intraMb[idx] = tipeMb[idx] >= 3;
        if (m.intraMb[idx]) return;
        if (tipeMb[idx] == 2) { // inter4v
            for (int blk = 0; blk < 4; blk++) {
                int[] mv = MesinMpeg4Gerak.bacaMv(m, b,
                        MesinMpeg4Gerak.prediktor(m, mbX, mbY,
                                blk, false));
                m.mvBlok[idx * 4 + blk] = mv;
                m.mvValidBlok[idx * 4 + blk] = true;
            }
        } else {
            int[] mv = MesinMpeg4Gerak.bacaMv(m, b,
                    MesinMpeg4Gerak.prediktor(m, mbX, mbY, 0, true));
            for (int blk = 0; blk < 4; blk++) {
                m.mvBlok[idx * 4 + blk] = mv;
                m.mvValidBlok[idx * 4 + blk] = true;
            }
        }
    }

    private static void partisiDua(MesinMpeg4 m, MesinBit b,
            int tipeVop, int idx, int[] tipeMb, int[] cbpMb,
            int[] kuantMb, boolean[] acPredMb, int[][] dcMb,
            boolean[] dctFieldMb) throws Exception {
        int mbX = idx % m.mbW, mbY = idx / m.mbW;
        if (tipeMb[idx] < 0) {
            kuantMb[idx] = m.kuant;
            cbpMb[idx] = 0;
            return;
        }
        boolean intra = tipeVop == 0 || tipeMb[idx] >= 3;
        if (intra) acPredMb[idx] = b.baca(1) == 1;
        int cbpy = b.vlc(MesinH263Tabel.CBPY);
        if (cbpy < 0) throw new Exception("CBPY partisi rusak");
        // P-VOP intra: dct_type di partisi kedua sesudah
        // CBPY dan dquant di bawah.
        if (tipeVop == 1) {
            if (tipeMb[idx] == 1 || tipeMb[idx] == 4)
                m.kuant = jepit(m.kuant
                        + MesinH263Tabel.DQUANT[b.baca(2)]);
            kuantMb[idx] = m.kuant;
            if (m.interlace && intra)
                dctFieldMb[idx] = b.baca(1) == 1;
            if (m.interlace && !intra) {
                int cbp = ((cbpy ^ 0xF) << 2) | cbpMb[idx];
                if (cbp != 0) dctFieldMb[idx] = b.baca(1) == 1;
                if (tipeMb[idx] != 2) bacaField(m, b, idx);
            }
            if (intra)
                for (int blk = 0; blk < 6; blk++)
                    dcMb[idx][blk] =
                            MesinMpeg4Blok.bacaDcPartisi(
                                    m, b, mbX, mbY, blk);
        }
        cbpMb[idx] = ((intra ? cbpy : cbpy ^ 0xF) << 2)
                | cbpMb[idx];
    }

    /** field_prediction inter di partisi kedua: pilihan
     *  field acuan dan vektor gerak field kedua; vektor
     *  pertama sudah ada di partisi pertama. */
    private static void bacaField(MesinMpeg4 m, MesinBit b,
            int idx) throws Exception {
        if (b.baca(1) == 0) return;
        int mbX = idx % m.mbW, mbY = idx / m.mbW;
        int pilihAtas = b.baca(1), pilihBawah = b.baca(1);
        int[] pred = MesinMpeg4Gerak.prediktor(m, mbX, mbY, 0,
                true);
        int[] mvBawah = MesinMpeg4Gerak.bacaMv(m, b,
                new int[]{pred[0], pred[1] / 2});
        m.fieldMb[idx] = true;
        m.mvFieldMb[idx][0] = m.mvBlok[idx * 4];
        m.mvFieldMb[idx][1] = mvBawah;
        m.pilihFieldMb[idx][0] = pilihAtas;
        m.pilihFieldMb[idx][1] = pilihBawah;
    }

    private static void tekstur(MesinMpeg4 m, MesinBit b, int idx,
            int[] tipeMb, int[] cbpMb, int[] kuantMb,
            boolean[] acPredMb, int[][] dcMb,
            boolean[] dctFieldMb) throws Exception {
        int mbX = idx % m.mbW, mbY = idx / m.mbW;
        m.kuantPrev = m.kuant;
        m.adaKuantPrev = true;
        m.kuant = kuantMb[idx];
        m.dctField = dctFieldMb[idx];
        int cbp = cbpMb[idx];
        if (tipeMb[idx] < 0) {
            m.obmcMb[idx] = true;
            MesinMpeg4Gerak.prediksiMb(m, mbX, mbY, 0, 0);
        } else if (m.intraMb[idx]) {
            m.dcPartisi = dcMb[idx];
            try {
                for (int blk = 0; blk < 6; blk++)
                    MesinMpeg4Blok.blokIntra(m, b, mbX, mbY, blk,
                            (cbp >> (5 - blk) & 1) != 0,
                            acPredMb[idx]);
            } finally {
                m.dcPartisi = null;
            }
        } else if (tipeMb[idx] == 2) {
            m.obmcMb[idx] = true;
            int jumlahX = 0, jumlahY = 0;
            for (int blk = 0; blk < 4; blk++) {
                int[] mv = m.mvBlok[idx * 4 + blk];
                jumlahX += mv[0];
                jumlahY += mv[1];
                MesinMpeg4Gerak.prediksi(m, m.refY, m.langkahY,
                        m.curY, m.langkahY,
                        mbX * 16 + (blk % 2) * 8,
                        mbY * 16 + (blk / 2) * 8, 8, 8,
                        mv[0], mv[1], true);
            }
            MesinMpeg4Gerak.prediksiKroma(m, mbX, mbY,
                    MesinMpeg4Gerak.mvKroma4(m, jumlahX),
                    MesinMpeg4Gerak.mvKroma4(m, jumlahY));
            m.blokInterSemua(b, mbX, mbY, cbp);
        } else if (m.fieldMb[idx]) {
            MesinMpeg4Gerak.prediksiField(m, mbX, mbY,
                    m.mvFieldMb[idx][0], m.pilihFieldMb[idx][0],
                    m.mvFieldMb[idx][1], m.pilihFieldMb[idx][1],
                    m.refY, m.refU, m.refV, m.curY, m.curU,
                    m.curV);
            m.blokInterSemua(b, mbX, mbY, cbp);
        } else {
            m.obmcMb[idx] = true;
            int[] mv = m.mvBlok[idx * 4];
            MesinMpeg4Gerak.prediksiMb(m, mbX, mbY, mv[0], mv[1]);
            m.blokInterSemua(b, mbX, mbY, cbp);
        }
        m.kuantPrev = m.kuant;
        m.adaKuantPrev = true;
    }

    private static int jepit(int q) {
        return Math.max(1, Math.min(31, q));
    }
}
