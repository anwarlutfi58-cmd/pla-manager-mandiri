package com.pla.manajermandiri.mesin;

/** Keadaan AC-3 yang dipakai ulang antarblok dalam satu syncframe. */
final class MesinAc3Keadaan {
    int fscod, acmod, nfchans;
    boolean lfe;
    double campurTengah = 0.7071, campurBelakang = 0.7071;
    int dynrng, dynrng2;
    boolean coupling;
    boolean[] dalamCoupling = new boolean[5];
    boolean faseDipakai;
    int couplingMulai, couplingAkhir;
    boolean[] strukturBand = new boolean[18];
    int jumlahBandCoupling;
    double[][] koordinat = new double[5][18];
    boolean[] fase = new boolean[18];
    boolean[] rematriks = new boolean[4];
    int[][] eksponen = new int[5][256];
    int[] eksponenCoupling = new int[256];
    int[] eksponenLfe = new int[256];
    int[] akhirMantissa = new int[5];
    // chbwcod terakhir tiap kanal (-1 belum pernah): akhir
    // mantissa dihitung ulang tiap blok dari keadaan coupling
    // sekarang, bukan hanya saat eksponen baru dikirim.
    int[] kodeLebar = {-1, -1, -1, -1, -1};
    int sdcycod, fdcycod, sgaincod, dbpbcod, floorcod;
    int csnroffst, cplfsnroffst, cplfgaincod;
    int[] fsnroffst = new int[5];
    int[] fgaincod = new int[5];
    int lfefsnroffst, lfefgaincod;
    int cplfleak, cplsleak;
    int cpldeltbae = 2;
    int[] deltbae = {2, 2, 2, 2, 2};
    int[][] deltaOffset = new int[6][];
    int[][] deltaPanjang = new int[6][];
    int[][] deltaNilai = new int[6][];

}
