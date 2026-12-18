package com.pla.manajermandiri.mesin;

/**
 * Delta bit allocation AC-3: calon pola segmen
 * {awalPita, panjang, deltba} yang sama untuk kedua kanal;
 * pola pertama berarti tanpa delta. Sintaks terbukti
 * dekoder ffmpeg: deltbaie, deltbae 1 di blok pertama lalu
 * segmen per kanal (deltnseg = jumlah segmen - 1,
 * deltoffst dari akhir segmen sebelumnya, deltlen =
 * panjang pita, deltba), blok berikutnya deltbae 0 pakai
 * ulang. Penyesuaian masker deltba 0..7 adalah
 * -24..+24 dB langkah 6 dB tanpa nol, satuan PSD 128 per
 * 6 dB. Tiap pola dinilai galat sungguhannya per frame
 * melawan tanpa delta, overhead segmen diperhitungkan.
 */
final class MesinAc3Delta {
    private MesinAc3Delta() {}

    static final int[][][] POLA = {
            {},
            {{0, 15, 2}},
            {{0, 15, 3}},
            {{0, 8, 2}, {24, 15, 4}},
            {{0, 15, 3}, {15, 15, 4}, {30, 15, 4}},
            {{16, 15, 3}},
            {{24, 15, 4}},
            {{0, 15, 4}},
            {{0, 8, 3}, {8, 8, 4}},
    };

    /** Penyesuaian masker per pita dari segmen pola. */
    static int[] deltaMask(int[][] segmen) {
        int[] delta = new int[50];
        for (int[] seg : segmen) {
            int nilai = seg[2] >= 4 ? (seg[2] - 3) * 128
                    : -(4 - seg[2]) * 128;
            for (int pita = seg[0];
                 pita < Math.min(50, seg[0] + seg[1]); pita++)
                delta[pita] = nilai;
        }
        return delta;
    }

    /** Overhead bit satu frame untuk pola ini. */
    static int overhead(int[][] segmen) {
        return segmen.length == 0 ? 0
                : 6 * 5 + 2 * (3 + 12 * segmen.length);
    }

    /** Tulis deltbaie/deltbae/segmen satu blok. */
    static void tulis(MesinEksporBantu.BitMsb w, int blok, int[][] segmen) {
        if (segmen.length == 0) {
            w.tulis(0, 1); // deltbaie
            return;
        }
        w.tulis(1, 1); // deltbaie
        if (blok == 0) {
            w.tulis(1, 2); w.tulis(1, 2); // deltbae baru
            for (int ch = 0; ch < 2; ch++) {
                w.tulis(segmen.length - 1, 3); // deltnseg
                int akhirSegmen = 0;
                for (int[] seg : segmen) {
                    w.tulis(seg[0] - akhirSegmen, 5);
                    w.tulis(seg[1], 4); // deltlen
                    w.tulis(seg[2], 3); // deltba
                    akhirSegmen = seg[0] + seg[1];
                }
            }
        } else {
            w.tulis(0, 2); w.tulis(0, 2); // pakai ulang
        }
    }
}
