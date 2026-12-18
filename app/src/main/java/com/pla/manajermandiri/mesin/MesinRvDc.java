package com.pla.manajermandiri.mesin;

/**
 * VLC DC RealVideo 1.0: kode kanonis dibangun dari hitungan
 * panjang + urutan simbol formatnya, ditambah blok awalan
 * panjang 18 bit bernilai 255.
 */
final class MesinRvDc {
    private MesinRvDc() {}

    private static final int[][] SIMBOL = {
        {0,0},{1,0},{255,0},{3,1},{254,1},{7,3},{252,3},
        {15,7},{248,7},{31,15},{240,15},{63,31},{224,31},
        {127,63},{192,63},{255,127},{128,127},{127,255},
        {128,255}};
    private static final int[] PANJANG_LUMA = {
        1,0,2,4,8,16,32,0,64,0,128,0,256,0,512};
    private static final int[] PANJANG_KROMA = {
        1,2,4,0,8,0,16,0,32,0,64,0,128,0,256};

    private static int[][] tabelLuma, tabelKroma;

    private static int[][] bangun(boolean luma) {
        int[] hitung = luma ? PANJANG_LUMA : PANJANG_KROMA;
        int jumlahSimbol = luma ? SIMBOL.length : SIMBOL.length - 2;
        int total = 0;
        for (int c : hitung) total += c;
        int[][] tabel = new int[total][3]; // kode, panjang, simbol
        int indeks = 0;
        // Simbol dalam urutan format.
        int[] simbol = new int[total];
        int si = 0;
        for (int i = 0; i < jumlahSimbol; i++) {
            int kini = SIMBOL[i][0];
            for (int k = 0; k <= SIMBOL[i][1]; k++)
                simbol[si++] = (kini - k) & 0xFF;
        }
        // Kode kanonis: panjang naik, kode berurutan.
        int kode = 0, simbolIndeks = 0;
        for (int i = 0; i < hitung.length; i++) {
            int panjang = i + 2;
            for (int k = 0; k < hitung[i]; k++) {
                tabel[indeks][0] = kode;
                tabel[indeks][1] = panjang;
                tabel[indeks][2] = simbol[simbolIndeks++];
                indeks++;
                kode++;
            }
            kode <<= 1;
        }
        return tabel;
    }

    static int dekode(MesinBit bit, boolean luma) throws Exception {
        // Blok awalan khusus bernilai 255, total 18 bit.
        if (luma && bit.intip(7) == 0x7F) {
            bit.lewati(18);
            return 255;
        }
        if (!luma && bit.intip(9) == 0x1FE) {
            bit.lewati(18);
            return 255;
        }
        if (tabelLuma == null) {
            tabelLuma = bangun(true);
            tabelKroma = bangun(false);
        }
        int[][] tabel = luma ? tabelLuma : tabelKroma;
        int terbaik = -1, terbaikPanjang = 0;
        for (int i = 0; i < tabel.length; i++) {
            int panjang = tabel[i][1];
            if (panjang > terbaikPanjang
                    && bit.intip(panjang) == tabel[i][0]) {
                terbaik = i;
                terbaikPanjang = panjang;
            }
        }
        if (terbaik < 0)
            throw new Exception("DC RealVideo tidak dikenal");
        bit.lewati(terbaikPanjang);
        return tabel[terbaik][2];
    }
}
