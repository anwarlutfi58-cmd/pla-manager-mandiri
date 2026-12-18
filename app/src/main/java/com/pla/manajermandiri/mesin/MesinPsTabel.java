package com.pla.manajermandiri.mesin;

/**
 * Konstanta format Parametric Stereo (ISO/IEC 14496-3):
 * tabel Huffman ps_data sebagai pasangan {simbol, panjang
 * kode} dalam urutan kata kode, geser simbol ke delta,
 * kuantisasi IID/ICC, dan pemetaan band QMF ke band
 * parameter. Logika penguraian dan sintesisnya di MesinPs;
 * tidak ada pustaka dekoder orang lain yang dipakai.
 */
final class MesinPsTabel {
    private MesinPsTabel() {}

    // Urutan tabel: IID halus df, IID halus dt, IID kasar df,
    // IID kasar dt, ICC df, ICC dt, IPD df, IPD dt, OPD df,
    // OPD dt. Delta = simbol + GESER[tabel].
    static final int[] GESER = {-30, -30, -14, -14, -7, -7,
            0, 0, 0, 0};

    static final int[][][] HUFF = {
        { // IID halus, selisih frekuensi
            {28,4},{32,4},{29,3},{31,3},{27,5},{33,5},{26,6},
            {34,6},{25,7},{35,7},{24,8},{36,8},{37,9},{40,11},
            {19,12},{41,12},{22,10},{38,10},{9,17},{51,17},
            {11,17},{49,17},{13,16},{47,16},{16,14},{18,13},
            {42,13},{44,14},{12,17},{48,17},{4,18},{5,18},
            {2,18},{3,18},{15,15},{21,11},{39,11},{45,15},
            {8,18},{52,18},{6,18},{7,18},{55,18},{56,18},
            {53,18},{54,18},{17,14},{43,14},{59,18},{60,18},
            {57,18},{58,18},{0,18},{1,18},{10,18},{50,18},
            {14,16},{46,16},{20,12},{23,10},{30,1}},
        { // IID halus, selisih waktu
            {31,2},{26,7},{34,7},{27,6},{33,6},{35,8},{24,9},
            {36,9},{39,11},{41,12},{9,15},{10,15},{48,15},
            {49,15},{17,13},{23,10},{37,10},{43,13},{11,15},
            {12,15},{4,16},{56,16},{2,16},{3,16},{59,16},
            {60,16},{57,16},{58,16},{0,16},{1,16},{5,16},
            {55,16},{6,16},{54,16},{13,15},{15,14},{20,12},
            {40,12},{22,11},{38,11},{45,14},{47,15},{7,16},
            {53,16},{18,13},{42,13},{16,14},{44,14},{8,16},
            {52,16},{14,15},{46,15},{50,16},{51,16},{19,13},
            {21,12},{25,9},{28,5},{32,5},{29,3},{30,1}},
        { // IID kasar, selisih frekuensi
            {14,1},{15,3},{13,3},{16,4},{12,4},{17,5},{11,5},
            {10,6},{18,6},{19,6},{9,7},{20,8},{8,9},{7,10},
            {21,11},{22,13},{6,13},{23,14},{24,14},{5,15},
            {25,15},{4,16},{3,17},{0,17},{1,17},{2,17},
            {26,17},{27,18},{28,18}},
        { // IID kasar, selisih waktu
            {14,1},{13,2},{15,3},{12,4},{16,5},{11,6},{17,7},
            {10,8},{18,9},{9,10},{19,11},{8,12},{20,13},
            {21,14},{7,15},{22,17},{6,17},{23,19},{0,19},
            {1,19},{2,19},{3,20},{4,20},{5,20},{24,20},
            {25,20},{26,20},{27,20},{28,20}},
        { // ICC, selisih frekuensi
            {7,1},{8,2},{6,3},{9,4},{5,5},{10,6},{4,7},
            {11,8},{12,9},{3,10},{13,11},{2,12},{14,13},
            {1,14},{0,14}},
        { // ICC, selisih waktu
            {7,1},{8,2},{6,3},{9,4},{5,5},{10,6},{4,7},
            {11,8},{3,9},{12,10},{2,11},{13,12},{1,13},
            {0,14},{14,14}},
        { // IPD, selisih frekuensi
            {1,3},{4,4},{5,4},{3,4},{6,4},{2,4},{7,4},{0,1}},
        { // IPD, selisih waktu
            {5,4},{4,5},{3,5},{2,4},{6,4},{1,3},{7,3},{0,1}},
        { // OPD, selisih frekuensi
            {7,3},{1,3},{3,4},{6,4},{2,4},{5,5},{4,5},{0,1}},
        { // OPD, selisih waktu
            {5,4},{2,4},{6,4},{4,5},{3,5},{1,3},{7,3},{0,1}},
    };

    // IID dB per indeks: kasar -7..7, halus -15..15.
    static final double[] IID_KASAR = {
            -21.5, -16, -12, -8.5, -5.5, -3, -1, 0,
            1, 3, 5.5, 8.5, 12, 16, 21.5};
    static final double[] IID_HALUS = {
            -21.5, -20, -18.5, -16.5, -14.5, -12.5, -10.5,
            -9, -7.5, -6, -4.5, -3.5, -2.5, -1.5, -0.5, 0,
            0.5, 1.5, 2.5, 3.5, 4.5, 6, 7.5, 9,
            10.5, 12.5, 14.5, 16.5, 18.5, 20, 21.5};

    // Koherensi per indeks ICC 0..7.
    static final double[] ICC = {
            1.0, 0.84118, 0.70711, 0.5, 0.35355, 0.0,
            -0.35355, -0.5};

    // Jumlah band parameter per mode 0..5.
    static final int[] BAND_MODE = {10, 20, 34, 10, 20, 34};
    static final int[] BAND_FASE_MODE = {5, 11, 17, 5, 11, 17};

    /**
     * Posisi band parameter (boleh pecahan, untuk interpolasi
     * antar-band parameter) bagi band QMF k dari 64. Mode 20
     * mengikuti pengelompokan baku: band parameter 0-3 di
     * dalam QMF 0 (hibrida), 4-5 di QMF 1, 6-7 di QMF 2,
     * lalu 8..13 di QMF 3..8, 14 di QMF 9-10, 15 di 11-13,
     * 16 di 14-17, 17 di 18-22, 18 di 23-34, 19 di 35-63.
     * Mode 10/34 diskalakan dari pengelompokan yang sama.
     */
    static double posisiParam(int k, int jumlah) {
        double p20;
        if (k == 0) p20 = 1.5;
        else if (k == 1) p20 = 4.5;
        else if (k == 2) p20 = 6.5;
        else if (k <= 8) p20 = k + 5;
        else if (k <= 10) p20 = 14;
        else if (k <= 13) p20 = 15;
        else if (k <= 17) p20 = 16;
        else if (k <= 22) p20 = 17;
        else if (k <= 34) p20 = 18;
        else p20 = 19;
        if (jumlah == 20) return p20;
        return p20 * (jumlah - 1) / 19.0;
    }
}
