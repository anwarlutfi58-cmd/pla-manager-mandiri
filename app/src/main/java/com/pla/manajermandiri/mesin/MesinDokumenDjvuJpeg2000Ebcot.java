package com.pla.manajermandiri.mesin;

/**
 * Dekoder MQ dan bit-plane EBCOT JPEG2000 tulisan sendiri.
 * Konteks: 0-8 zero coding, 9-13 sign coding, 14-16
 * magnitude refinement, 17 run length, 18 uniform. Keadaan
 * awal konteks 0 adalah 4, konteks 17 adalah 3, konteks 18
 * adalah 46, sisanya 0.
 */
final class MesinDokumenDjvuJpeg2000Ebcot {
    private MesinDokumenDjvuJpeg2000Ebcot() {}

    // Tabel keadaan MQ: Qe, keadaan berikut MPS, keadaan
    // berikut LPS, dan bendera tukar MPS/LPS.
    private static final int[] QE = {
            0x5601, 0x3401, 0x1801, 0x0AC1, 0x0521, 0x0221,
            0x5601, 0x5401, 0x4801, 0x3801, 0x3001, 0x2401,
            0x1C01, 0x1601, 0x5601, 0x5401, 0x5101, 0x4801,
            0x3801, 0x3401, 0x3001, 0x2801, 0x2401, 0x2201,
            0x1C01, 0x1801, 0x1601, 0x1401, 0x1201, 0x1101,
            0x0AC1, 0x09C1, 0x08A1, 0x0521, 0x0441, 0x02A1,
            0x0221, 0x0141, 0x0111, 0x0085, 0x0049, 0x0025,
            0x0015, 0x0009, 0x0005, 0x0001, 0x5601};
    private static final int[] NMPS = {
            1, 2, 3, 4, 5, 38, 7, 8, 9, 10, 11, 12, 13, 29,
            15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26,
            27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38,
            39, 40, 41, 42, 43, 44, 45, 45, 46};
    private static final int[] NLPS = {
            1, 6, 9, 12, 29, 33, 6, 14, 14, 14, 17, 18, 20,
            21, 14, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22,
            23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34,
            35, 36, 37, 38, 39, 40, 41, 42, 43, 46};
    private static final int[] TUKAR = {
            1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1};

    /** Dekoder aritmetika MQ satu aliran kode-blok. */
    static final class Mq {
        private final byte[] data;
        private int posisi;
        private int a = 0x8000;
        private int c;
        private int ct;
        private final int[] keadaan = new int[19];
        private final int[] mps = new int[19];

        Mq(byte[] data) {
            this.data = data;
            keadaan[0] = 4;
            keadaan[17] = 3;
            keadaan[18] = 46;
            c = bacaByte() << 16;
            byteMasuk();
            c <<= 7;
            ct -= 7;
        }

        private int bacaByte() {
            int b = posisi < data.length ? data[posisi] & 0xFF : 0xFF;
            posisi++;
            return b;
        }

        private void byteMasuk() {
            int sebelum = posisi > 0 && posisi - 1 < data.length
                    ? data[posisi - 1] & 0xFF : 0;
            if (sebelum == 0xFF) {
                int b = bacaByte();
                if (b > 0x8F) {
                    c += 0xFF00;
                    ct = 8;
                } else {
                    c += b << 9;
                    ct = 7;
                }
            } else {
                c += bacaByte() << 8;
                ct = 8;
            }
        }

        private void renorm() {
            while (a < 0x8000) {
                if (ct == 0) byteMasuk();
                a <<= 1;
                c <<= 1;
                ct--;
            }
        }

        int dekode(int konteks) {
            int indeks = keadaan[konteks];
            int qe = QE[indeks];
            a -= qe;
            int hasil;
            if ((c >>> 16) < qe) {
                if (a < qe) {
                    hasil = mps[konteks];
                    keadaan[konteks] = NMPS[indeks];
                } else {
                    hasil = 1 - mps[konteks];
                    if (indeks < TUKAR.length && TUKAR[indeks] != 0)
                        mps[konteks] = 1 - mps[konteks];
                    keadaan[konteks] = NLPS[indeks];
                }
                a = qe;
            } else {
                c -= qe << 16;
                if ((a & 0x8000) != 0) return mps[konteks];
                if (a < qe) {
                    hasil = 1 - mps[konteks];
                    if (indeks < TUKAR.length && TUKAR[indeks] != 0)
                        mps[konteks] = 1 - mps[konteks];
                    keadaan[konteks] = NLPS[indeks];
                } else {
                    hasil = mps[konteks];
                    keadaan[konteks] = NMPS[indeks];
                }
            }
            renorm();
            return hasil;
        }
    }

    /**
     * Dekode satu kode-blok. orientasi: 0 LL/LH, 1 HL, 2 HH.
     * mb jumlah bit-plane magnitudo, nol jumlah bit-plane
     * kosong di atas, lintasan jumlah lintasan pengkodean.
     * Hasil koefisien bertanda per baris.
     */
    static double[][] dekodeBlok(byte[] data, int lebar, int tinggi,
                              int orientasi, int mb, int nol,
                              int lintasan, boolean titikTengah) {
        Mq mq = new Mq(data);
        boolean[][] signifikan = new boolean[tinggi][lebar];
        boolean[][] dikunjungi = new boolean[tinggi][lebar];
        boolean[][] sudahRefine = new boolean[tinggi][lebar];
        int[][] tanda = new int[tinggi][lebar];
        int[][] magnitudo = new int[tinggi][lebar];
        int[][] bpDiketahui = new int[tinggi][lebar];
        for (int[] barisBp : bpDiketahui)
            java.util.Arrays.fill(barisBp, mb);
        int bitAwal = mb - 1 - nol;
        int lintasanKe = 0;
        for (int bp = bitAwal; bp >= 0 && lintasanKe < lintasan; bp--) {
            for (int y = 0; y < tinggi; y++)
                java.util.Arrays.fill(dikunjungi[y], false);
            int jenisAwal = bp == bitAwal ? 2 : 0;
            for (int jenis = jenisAwal; jenis < 3
                    && lintasanKe < lintasan; jenis++) {
                lintasanKe++;
                for (int stripeY = 0; stripeY < tinggi; stripeY += 4) {
                    int stripeTinggi = Math.min(4, tinggi - stripeY);
                    for (int x = 0; x < lebar; x++) {
                        if (jenis == 2) {
                            bersihKolom(mq, x, stripeY, stripeTinggi,
                                    lebar, tinggi, orientasi, bp,
                                    signifikan, dikunjungi, tanda,
                                    magnitudo, bpDiketahui);
                        } else {
                            for (int yy = 0; yy < stripeTinggi; yy++) {
                                int y = stripeY + yy;
                                if (jenis == 0) {
                                    if (signifikan[y][x]) continue;
                                    int[] hitung = hitungTetangga(x, y,
                                            lebar, tinggi, signifikan);
                                    if (hitung[0] + hitung[1] + hitung[2]
                                            == 0) continue;
                                    dikunjungi[y][x] = true;
                                    int konteks = konteksNol(orientasi,
                                            hitung[0], hitung[1],
                                            hitung[2]);
                                    if (mq.dekode(konteks) == 0)
                                        bpDiketahui[y][x] = bp;
                                    else
                                        jadikanSignifikan(mq, x, y, bp,
                                                lebar, tinggi, signifikan,
                                                tanda, magnitudo,
                                                bpDiketahui);
                                } else {
                                    if (!signifikan[y][x]) continue;
                                    if (magnitudo[y][x] < (1 << (bp + 1)))
                                        continue;
                                    int konteks;
                                    if (sudahRefine[y][x]) {
                                        konteks = 16;
                                    } else {
                                        int[] hitung = hitungTetangga(x, y,
                                                lebar, tinggi, signifikan);
                                        konteks = hitung[0] + hitung[1]
                                                + hitung[2] > 0 ? 15 : 14;
                                    }
                                    if (mq.dekode(konteks) != 0)
                                        magnitudo[y][x] |= 1 << bp;
                                    bpDiketahui[y][x] = bp;
                                    sudahRefine[y][x] = true;
                                }
                            }
                        }
                    }
                }
            }
        }
        double[][] hasil = new double[tinggi][lebar];
        for (int y = 0; y < tinggi; y++)
            for (int x = 0; x < lebar; x++) {
                double offset = 0;
                if (titikTengah && signifikan[y][x]) {
                    int bp = bpDiketahui[y][x];
                    offset = bp <= 0 ? 0.5 : Math.pow(2, bp - 1);
                }
                hasil[y][x] = tanda[y][x]
                        * (magnitudo[y][x] + offset);
            }
        return hasil;
    }

    private static void bersihKolom(Mq mq, int x, int stripeY,
                                    int stripeTinggi, int lebar,
                                    int tinggi, int orientasi, int bp,
                                    boolean[][] signifikan,
                                    boolean[][] dikunjungi,
                                    int[][] tanda, int[][] magnitudo,
                                    int[][] bpDiketahui) {
        boolean run = stripeTinggi == 4;
        if (run) {
            for (int yy = 0; yy < 4 && run; yy++) {
                int y = stripeY + yy;
                if (signifikan[y][x] || dikunjungi[y][x]) run = false;
                int[] hitung = hitungTetangga(x, y, lebar, tinggi,
                        signifikan);
                if (hitung[0] + hitung[1] + hitung[2] > 0) run = false;
            }
        }
        if (run) {
            if (mq.dekode(17) == 0) return;
            int posisi = (mq.dekode(18) << 1) | mq.dekode(18);
            for (int yy = 0; yy < 4; yy++) {
                int y = stripeY + yy;
                if (yy < posisi) { bpDiketahui[y][x] = bp; continue; }
                if (yy == posisi) {
                    jadikanSignifikan(mq, x, y, bp, lebar, tinggi,
                            signifikan, tanda, magnitudo,
                            bpDiketahui);
                } else {
                    int[] hitung = hitungTetangga(x, y, lebar, tinggi,
                            signifikan);
                    int konteks = konteksNol(orientasi, hitung[0],
                            hitung[1], hitung[2]);
                    if (mq.dekode(konteks) == 0)
                        bpDiketahui[y][x] = bp;
                    else
                        jadikanSignifikan(mq, x, y, bp, lebar, tinggi,
                                signifikan, tanda, magnitudo,
                                bpDiketahui);
                }
            }
            return;
        }
        for (int yy = 0; yy < stripeTinggi; yy++) {
            int y = stripeY + yy;
            if (signifikan[y][x] || dikunjungi[y][x]) continue;
            int[] hitung = hitungTetangga(x, y, lebar, tinggi,
                    signifikan);
            int konteks = konteksNol(orientasi, hitung[0], hitung[1],
                    hitung[2]);
            if (mq.dekode(konteks) == 0) bpDiketahui[y][x] = bp;
            else
                jadikanSignifikan(mq, x, y, bp, lebar, tinggi,
                        signifikan, tanda, magnitudo, bpDiketahui);
        }
    }

    private static void jadikanSignifikan(Mq mq, int x, int y, int bp,
                                          int lebar, int tinggi,
                                          boolean[][] signifikan,
                                          int[][] tanda,
                                          int[][] magnitudo,
                                          int[][] bpDiketahui) {
        signifikan[y][x] = true;
        bpDiketahui[y][x] = bp;
        magnitudo[y][x] |= 1 << bp;
        int horizontal = sumbang(x - 1, y, lebar, tinggi, signifikan,
                tanda) + sumbang(x + 1, y, lebar, tinggi, signifikan,
                tanda);
        int vertikal = sumbang(x, y - 1, lebar, tinggi, signifikan,
                tanda) + sumbang(x, y + 1, lebar, tinggi, signifikan,
                tanda);
        horizontal = Math.max(-1, Math.min(1, horizontal));
        vertikal = Math.max(-1, Math.min(1, vertikal));
        int konteks;
        int xor;
        if (horizontal == 1 && vertikal == 1) { konteks = 13; xor = 0; }
        else if (horizontal == 1 && vertikal == 0) { konteks = 12; xor = 0; }
        else if (horizontal == 1) { konteks = 11; xor = 0; }
        else if (horizontal == 0 && vertikal == 1) { konteks = 10; xor = 0; }
        else if (horizontal == 0 && vertikal == 0) { konteks = 9; xor = 0; }
        else if (horizontal == 0) { konteks = 10; xor = 1; }
        else if (vertikal == 1) { konteks = 11; xor = 1; }
        else if (vertikal == 0) { konteks = 12; xor = 1; }
        else { konteks = 13; xor = 1; }
        int bit = mq.dekode(konteks) ^ xor;
        tanda[y][x] = bit != 0 ? -1 : 1;
    }

    private static int sumbang(int x, int y, int lebar, int tinggi,
                               boolean[][] signifikan, int[][] tanda) {
        if (x < 0 || y < 0 || x >= lebar || y >= tinggi
                || !signifikan[y][x]) return 0;
        return tanda[y][x] > 0 ? 1 : -1;
    }

    /** Hitung tetangga signifikan: horizontal, vertikal, diagonal. */
    private static int[] hitungTetangga(int x, int y, int lebar,
                                        int tinggi,
                                        boolean[][] signifikan) {
        int h = 0, v = 0, d = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                int nx = x + dx, ny = y + dy;
                if (nx < 0 || ny < 0 || nx >= lebar || ny >= tinggi)
                    continue;
                if (!signifikan[ny][nx]) continue;
                if (dy == 0) h++;
                else if (dx == 0) v++;
                else d++;
            }
        }
        return new int[]{h, v, d};
    }

    /** Konteks zero coding sembilan nilai menurut orientasi subband. */
    private static int konteksNol(int orientasi, int h, int v, int d) {
        if (orientasi == 2) {
            int hv = h + v;
            if (d == 0) return hv == 0 ? 0 : hv == 1 ? 1 : 2;
            if (d == 1) return hv == 0 ? 3 : hv == 1 ? 4 : 5;
            if (d == 2) return hv == 0 ? 6 : 7;
            return 8;
        }
        if (orientasi == 1) {
            int tukar = h;
            h = v;
            v = tukar;
        }
        if (h == 0) {
            if (v == 0) return d == 0 ? 0 : d == 1 ? 1 : 2;
            return v == 1 ? 3 : 4;
        }
        if (h == 1) {
            if (v == 0) return d == 0 ? 5 : 6;
            return 7;
        }
        return 8;
    }
}
