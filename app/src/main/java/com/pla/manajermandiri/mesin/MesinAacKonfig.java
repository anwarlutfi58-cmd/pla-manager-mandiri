package com.pla.manajermandiri.mesin;

/**
 * AudioSpecificConfig AAC tulisan sendiri, termasuk tipe
 * objek eksplisit SBR (5) dan PS (29).
 */
final class MesinAacKonfig {
    private MesinAacKonfig() {}

    /**
     * Baca AudioSpecificConfig: {profil inti, indeks laju inti,
     * konfigurasi kanal, bendera SBR/PS}. Tipe objek 5 (SBR)
     * dan 29 (PS) eksplisit membawa laju keluaran dulu, lalu
     * indeks laju ekstensi (= laju inti yang benar-benar
     * didekode sekarang) dan tipe objek inti; tanpa ini inti
     * HE-AAC dibunyikan dua kali terlalu cepat. Tipe 31 adalah
     * pelarian 6 bit (32+ekstensi). Laju eksplisit 24 bit
     * (indeks 15) dipetakan ke indeks baku terdekat yang sama.
     */
    static int[] bacaKonfigSpesifik(byte[] asc, int mulai) {
        if (asc == null || mulai + 2 > asc.length) return null;
        int[] p = {mulai * 8};
        int tipeObjek = ambilBitAsc(asc, p, 5);
        if (tipeObjek == 31) tipeObjek = 32 + ambilBitAsc(asc, p, 6);
        int indeksLaju = bacaIndeksLajuAsc(asc, p);
        int kanal = ambilBitAsc(asc, p, 4);
        int sbr = 0;
        if (tipeObjek == 5 || tipeObjek == 29) {
            sbr = tipeObjek == 29 ? 2 : 1;
            indeksLaju = bacaIndeksLajuAsc(asc, p);
            tipeObjek = ambilBitAsc(asc, p, 5);
            if (tipeObjek == 31)
                tipeObjek = 32 + ambilBitAsc(asc, p, 6);
        }
        if (tipeObjek == 0 || indeksLaju < 0 || indeksLaju >= 13)
            return null;
        // Tipe objek 1 Main, 2 LC, 3 SSR, 4 LTP -> profil ADTS;
        // ER LC (17) dan kawan GA lain diperlakukan LC.
        int profil = tipeObjek >= 1 && tipeObjek <= 4
                ? tipeObjek - 1 : 1;
        return new int[]{profil, indeksLaju, kanal, sbr};
    }

    private static int bacaIndeksLajuAsc(byte[] asc, int[] p) {
        int indeks = ambilBitAsc(asc, p, 4);
        if (indeks != 15) return indeks;
        int hz = ambilBitAsc(asc, p, 24);
        return MesinAacAlat.indeksLajuDariHz(hz);
    }

    private static int ambilBitAsc(byte[] asc, int[] p, int jumlah) {
        int nilai = 0;
        for (int i = 0; i < jumlah; i++, p[0]++) {
            int bytePos = p[0] >> 3;
            nilai = (nilai << 1) | (bytePos < asc.length
                    ? (asc[bytePos] >> (7 - (p[0] & 7))) & 1 : 0);
        }
        return nilai;
    }

}
