package com.pla.manajermandiri.mesin;

/** Tabel panjang/jarak RFC 7932 pasal 4, 5, dan 6. */
final class TabelBrotli {
    // Kode panjang sisip 0..23: bit tambahan dan panjang dasar.
    static final int[] SISIP_BIT = {
            0, 0, 0, 0, 0, 0, 1, 1, 2, 2, 3, 3,
            4, 4, 5, 5, 6, 7, 8, 9, 10, 12, 14, 24};
    static final int[] SISIP_DASAR = {
            0, 1, 2, 3, 4, 5, 6, 8, 10, 14, 18, 26,
            34, 50, 66, 98, 130, 194, 322, 578, 1090, 2114, 6210, 22594};
    // Kode panjang salin 0..23.
    static final int[] SALIN_BIT = {
            0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 2, 2,
            3, 3, 4, 4, 5, 5, 6, 7, 8, 9, 10, 24};
    static final int[] SALIN_DASAR = {
            2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 14, 18,
            22, 30, 38, 54, 70, 102, 134, 198, 326, 582, 1094, 2118};
    // Kode hitung blok 0..25.
    static final int[] BLOK_BIT = {
            2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5,
            5, 5, 5, 6, 6, 7, 8, 9, 10, 11, 12, 13, 24};
    static final int[] BLOK_DASAR = {
            1, 5, 9, 13, 17, 25, 33, 41, 49, 65, 81, 97, 113,
            145, 177, 209, 241, 305, 369, 497, 753, 1265, 2289, 4337,
            8433, 16625};
    // Sel kode sisip-salin: {awal sel, dasar kode sisip, dasar kode salin}.
    // Kode 0..127 berarti jarak implisit 0 (jarak terakhir dipakai lagi).
    static final int[][] SEL_SISIP_SALIN = {
            {0, 0, 0}, {64, 0, 8}, {128, 0, 0}, {192, 0, 8},
            {256, 8, 0}, {320, 8, 8}, {384, 0, 16}, {448, 16, 0},
            {512, 8, 16}, {576, 16, 8}, {640, 16, 16}};

    private TabelBrotli() {
    }
}
