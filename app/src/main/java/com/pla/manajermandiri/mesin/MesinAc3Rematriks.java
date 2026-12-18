package com.pla.manajermandiri.mesin;

/**
 * Rematrixing AC-3 tulisan sendiri: 4 pita baku format
 * (batas bin terbukti probe nada dekode ffmpeg: pita
 * mulai bin 13/25/37/61, bin di bawah 13 tidak pernah
 * dirematrix dekoder),
 * (bin 13-24, 25-36, 37-60, 61-252;
 * bin 0-12 tidak pernah dirematrix), tengah=(L+R)/2 dan
 * sisi=(L-R)/2, dekoder membaliknya L=tengah+sisi,
 * R=tengah-sisi. Bendera heuristik menyala bila energi
 * sisi jauh di bawah energi kanal asli (korelasi kuat);
 * MesinAc3Ekspor tetap menilai galat sungguhannya melawan
 * tanpa rematrixing sebelum memilih.
 */
final class MesinAc3Rematriks {
    private MesinAc3Rematriks() {}

    // Batas bin 4 pita rematrixing baku format AC-3.
    static final int[] BATAS_REMAT = {13, 25, 37, 61, 253};

    /** Koefisien sesudah rematrixing per pita yang menyala:
     *  tengah=(L+R)/2, sisi=(L-R)/2; dekoder membaliknya
     *  L=tengah+sisi, R=tengah-sisi. */
    static double[][][] koefRemat(double[][][] koef,
                                          boolean[] flag) {
        double[][][] hasil = new double[6][2][253];
        for (int blok = 0; blok < 6; blok++)
            for (int k = 0; k < 253; k++) {
                double l = koef[blok][0][k], r = koef[blok][1][k];
                int pita = k < 13 ? -1 : k < 25 ? 0 : k < 37 ? 1
                        : k < 61 ? 2 : 3;
                hasil[blok][0][k] = pita >= 0 && flag[pita]
                        ? (l + r) / 2 : l;
                hasil[blok][1][k] = pita >= 0 && flag[pita]
                        ? (l - r) / 2 : r;
            }
        return hasil;
    }

    /** Bendera rematrixing heuristik: pita menyala bila energi
     *  sisi jauh di bawah energi kanal aslinya (korelasi kuat). */
    static boolean[] flagHeuristik(double[][][] koef) {
        boolean[] flag = new boolean[4];
        for (int pita = 0; pita < 4; pita++) {
            double eAsli = 0, eSisi = 0;
            for (int blok = 0; blok < 6; blok++)
                for (int k = BATAS_REMAT[pita];
                     k < BATAS_REMAT[pita + 1]; k++) {
                    double l = koef[blok][0][k];
                    double r = koef[blok][1][k];
                    eAsli += l * l + r * r;
                    eSisi += (l - r) * (l - r) / 4;
                }
            flag[pita] = eSisi * 4 < eAsli;
        }
        return flag;
    }

}
