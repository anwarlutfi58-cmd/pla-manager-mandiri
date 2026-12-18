package com.pla.manajermandiri.mesin;

/**
 * Inti dekoder H.263 tulisan sendiri (Sorenson Spark /
 * RealVideo awal): makroblok intra/inter/inter4v, VLC
 * TCOEF, kompensasi gerak setengah-piksel, IDCT.
 */
final class MesinH263 {
    int lebar, tinggi, mbW, mbH, langkahY, langkahC;
    byte[] refY, refU, refV, curY, curU, curV;
    int[][] mvMb;      // per makroblok {x,y} setengah piksel
    int[][] mvBlok;    // per blok luma 8x8
    boolean[] intraMb;
    int kuant;
    int versiEscape;   // 0 = H.263, 1 = Sorenson v1
    boolean dcRv;      // DC intra gaya RealVideo (VLC selisih)
    boolean aic, kuantModif; // Annex I/T (RV20)
    boolean mvBebas; // Annex D: MV tak terbatas (RV20)
    boolean bulatTambahSatu = true; // rounding setengah-piksel
    int modeAic;
    int[] kuantMb;
    boolean[] terkodeMb;
    boolean[] delapanMb;
    int[][] mvMbMundur;
    int[][] koefAic;
    int sliceMulai, sliceMulaiX, sliceMulaiY;
    final int[] dcTerakhir = {128, 128, 128};

    void siapkan(int w, int h) {
        lebar = w; tinggi = h;
        mbW = (w + 15) / 16; mbH = (h + 15) / 16;
        langkahY = mbW * 16; langkahC = mbW * 8;
        refY = new byte[langkahY * mbH * 16];
        refU = new byte[langkahC * mbH * 8];
        refV = new byte[langkahC * mbH * 8];
        java.util.Arrays.fill(refU, (byte) 128);
        java.util.Arrays.fill(refV, (byte) 128);
    }

    MesinGambarFormat.Gambar gambar() {
        return MesinVideoInti.bidangKeGambar(curY, curU, curV,
                lebar, tinggi, langkahY, langkahC, false, false);
    }

    void mulaiBingkai() {
        curY = new byte[refY.length];
        curU = new byte[refU.length];
        curV = new byte[refV.length];
        mvMb = new int[mbW * mbH][2];
        mvBlok = new int[mbW * mbH * 4][2];
        intraMb = new boolean[mbW * mbH];
        kuantMb = new int[mbW * mbH];
        terkodeMb = new boolean[mbW * mbH];
        delapanMb = new boolean[mbW * mbH];
        mvMbMundur = new int[mbW * mbH][2];
        koefAic = new int[mbW * mbH * 6][];
        sliceMulai = sliceMulaiX = sliceMulaiY = 0;
    }

    void selesaiBingkai(boolean simpanAcuan) {
        if (simpanAcuan) { refY = curY; refU = curU; refV = curV; }
    }

    /** Dekode semua makroblok satu bingkai (tanpa GOB). */
    void dekodeMakroblok(MesinBit bit, boolean intraBingkai)
            throws Exception {
        for (int mbY = 0; mbY < mbH; mbY++)
            for (int mbX = 0; mbX < mbW; mbX++)
                dekodeSatuMb(bit, mbX, mbY, intraBingkai);
    }

    void dekodeSatuMb(MesinBit bit, int mbX, int mbY,
            boolean intraBingkai) throws Exception {
        int idx = mbY * mbW + mbX;
        if (!intraBingkai && bit.baca(1) == 1) { // COD: lewati
            kuantMb[idx] = kuant;
            prediksiMb(mbX, mbY, 0, 0, false);
            return;
        }
        terkodeMb[idx] = true;
        int tipe, cbpc, simbol = -1;
        while (true) {
            simbol = intraBingkai
                    ? bit.vlc(MesinH263Tabel.MCBPC_INTRA)
                    : bit.vlc(MesinH263Tabel.MCBPC_INTER);
            if (simbol < 0)
                throw new Exception("MCBPC H.263 tidak dikenal");
            if (intraBingkai) {
                if (simbol == 8) continue; // stuffing
                tipe = simbol < 4 ? 3 : 4;
                cbpc = simbol % 4;
            } else {
                tipe = MesinH263Tabel.TIPE_INTER[simbol];
                if (tipe < 0) continue;
                cbpc = simbol % 4;
            }
            break;
        }
        boolean intraTipe = intraBingkai
                ? simbol < 8 : MesinH263Tabel.TIPE_INTER[simbol] >= 3;
        if (aic && intraTipe) {
            modeAic = bit.baca(1) == 0 ? 0
                    : bit.baca(1) == 0 ? 1 : 2;
        }
        int cbpy = bit.vlc(MesinH263Tabel.CBPY);
        if (cbpy < 0) throw new Exception("CBPY H.263 tidak dikenal");
        boolean intra = tipe == 3 || tipe == 4;
        if (!intra) cbpy ^= 0xF;
        if (tipe == 1 || tipe == 4 || tipe == 5)
            kuant = kuantModif
                    ? MesinH263Aic.bacaDquant(bit, kuant)
                    : jepitKuant(kuant
                            + MesinH263Tabel.DQUANT[bit.baca(2)]);
        kuantMb[idx] = kuant;
        intraMb[idx] = intra;
        int cbp = (cbpy << 2) | cbpc;
        if (intra) {
            for (int b = 0; b < 6; b++)
                if (aic) MesinH263Aic.blok(this, bit, mbX,
                        mbY, b, (cbp >> (5 - b) & 1) != 0);
                else blokIntra(bit, mbX, mbY, b,
                        (cbp >> (5 - b) & 1) != 0);
            return;
        }
        delapanMb[idx] = tipe == 2 || tipe == 5;
        if (tipe == 2 || tipe == 5) { // inter4v
            int jumlahX = 0, jumlahY = 0;
            for (int b = 0; b < 4; b++) {
                int[] pred = prediktorBlok(mbX, mbY, b);
                int[] mv = bacaMv(bit, pred);
                mvBlok[idx * 4 + b] = mv;
                jumlahX += mv[0]; jumlahY += mv[1];
                MesinVideoInti.prediksi(refY, langkahY, langkahY,
                        mbH * 16, curY, langkahY,
                        mbX * 16 + (b % 2) * 8, mbY * 16 + (b / 2) * 8,
                        8, 8, mv[0], mv[1], bulatTambahSatu);
            }
            mvMb[idx][0] = jumlahX / 4; mvMb[idx][1] = jumlahY / 4;
            int mvCx = (int) Math.round(jumlahX / 8.0);
            int mvCy = (int) Math.round(jumlahY / 8.0);
            prediksiKroma(mbX, mbY, mvCx, mvCy);
        } else {
            int[] pred = prediktorMb(mbX, mbY);
            int[] mv = bacaMv(bit, pred);
            mvMb[idx] = mv;
            for (int b = 0; b < 4; b++) mvBlok[idx * 4 + b] = mv;
            prediksiMb(mbX, mbY, mv[0], mv[1], true);
        }
        for (int b = 0; b < 6; b++)
            if ((cbp >> (5 - b) & 1) != 0)
                blokInter(bit, mbX, mbY, b);
    }

    private int jepitKuant(int q) {
        return Math.max(1, Math.min(31, q));
    }

    void prediksiMb(int mbX, int mbY, int mvX, int mvY,
            boolean kromaDariMv) {
        MesinVideoInti.prediksi(refY, langkahY, langkahY, mbH * 16,
                curY, langkahY, mbX * 16, mbY * 16, 16, 16, mvX, mvY,
                bulatTambahSatu);
        int mvCx = kromaDariMv ? (int) Math.round(mvX / 2.0) : 0;
        int mvCy = kromaDariMv ? (int) Math.round(mvY / 2.0) : 0;
        prediksiKroma(mbX, mbY, mvCx, mvCy);
    }

    void prediksiKroma(int mbX, int mbY, int mvCx, int mvCy) {
        MesinVideoInti.prediksi(refU, langkahC, langkahC, mbH * 8,
                curU, langkahC, mbX * 8, mbY * 8, 8, 8, mvCx, mvCy,
                bulatTambahSatu);
        MesinVideoInti.prediksi(refV, langkahC, langkahC, mbH * 8,
                curV, langkahC, mbX * 8, mbY * 8, 8, 8, mvCx, mvCy,
                bulatTambahSatu);
    }

    int[] bacaMv(MesinBit bit, int[] pred) throws Exception {
        int[] mv = new int[2];
        for (int i = 0; i < 2; i++) {
            int besar = bit.vlc(MesinH263Tabel.MVD);
            if (besar < 0)
                throw new Exception("MVD H.263 tidak dikenal");
            int selisih = besar == 0 ? 0
                    : bit.baca(1) == 1 ? -besar : besar;
            int p = pred[i];
            if (mvBebas) {
                // Annex D: prediktor dibawa ke -31..32 lalu
                // hasil dibungkus ke -32..31; prediksi boleh
                // keluar gambar, vektor tetap rentang ini.
                if (p < -31) p += 64;
                else if (p > 32) p -= 64;
                mv[i] = ((p + selisih + 32) & 63) - 32;
            } else {
                // Bungkus ke rentang -32..31 setengah piksel.
                mv[i] = ((p + selisih + 32) & 63) - 32;
            }
        }
        return mv;
    }

    /** Tetangga hanya dari slice yang sama (resync). */
    boolean dalamSlice(int x, int y) {
        return y * mbW + x >= sliceMulai;
    }

    boolean barisPertamaSlice(int mbX, int mbY) {
        return mbY == sliceMulaiY
                || mbY == sliceMulaiY + 1 && mbX < sliceMulaiX;
    }

    int[] prediktorMb(int mbX, int mbY) {
        // Prediktor MV tunggal: median makroblok kiri,
        // atas, kanan-atas (blok yang bersebelahan).
        int[] a = mvTetangga(mbX - 1, mbY, 1, mbX, mbY);
        int[] b = mvTetangga(mbX, mbY - 1, 2, mbX, mbY);
        int[] c = mvTetangga(mbX + 1, mbY - 1, 2, mbX, mbY);
        return medianKandidat(a, b, c);
    }

    /** MV blok 8x8 makroblok tetangga; null bila di luar
     *  gambar/slice, nol bila tetangga intra. */
    private int[] mvTetangga(int nx, int ny, int blok,
            int mbX, int mbY) {
        if (nx < 0 || ny < 0 || nx >= mbW || ny >= mbH)
            return null;
        if (!dalamSlice(nx, ny)) return null;
        if (ny < mbY && barisPertamaSlice(mbX, mbY))
            return null;
        int i = ny * mbW + nx;
        if (intraMb[i]) return new int[2];
        return mvBlok[i * 4 + blok];
    }

    private int[] medianKandidat(int[] a, int[] b, int[] c) {
        // Kandidat hilang: kiri dan kanan-atas diganti
        // nol, atas diganti kiri.
        if (a == null) a = new int[2];
        if (b == null) b = a;
        if (c == null) c = new int[2];
        return new int[]{median(a[0], b[0], c[0]),
                median(a[1], b[1], c[1])};
    }

    private int[] prediktorBlok(int mbX, int mbY, int blok) {
        // Prediktor inter4v Annex F: median blok kiri,
        // atas, dan kanan-atas; blok 0 kanan-atas adalah
        // blok 2 makroblok kanan-atas, blok 3 memakai
        // blok 2, 0, 1 makroblok ini.
        int idx = mbY * mbW + mbX;
        int[] a, b, c;
        if (blok == 0) {
            a = mvTetangga(mbX - 1, mbY, 1, mbX, mbY);
            b = mvTetangga(mbX, mbY - 1, 2, mbX, mbY);
            c = mvTetangga(mbX + 1, mbY - 1, 2, mbX, mbY);
        } else if (blok == 1) {
            a = mvBlok[idx * 4];
            b = mvTetangga(mbX, mbY - 1, 3, mbX, mbY);
            c = mvTetangga(mbX + 1, mbY - 1, 2, mbX, mbY);
        } else if (blok == 2) {
            a = mvTetangga(mbX - 1, mbY, 3, mbX, mbY);
            b = mvBlok[idx * 4];
            c = mvBlok[idx * 4 + 1];
        } else {
            a = mvBlok[idx * 4 + 2];
            b = mvBlok[idx * 4];
            c = mvBlok[idx * 4 + 1];
        }
        return medianKandidat(a, b, c);
    }

    private static int median(int a, int b, int c) {
        return Math.max(Math.min(a, b), Math.min(Math.max(a, b), c));
    }

    byte[] bidangBlok(int b) {
        return b < 4 ? curY : b == 4 ? curU : curV;
    }

    int[] posisiBlok(int mbX, int mbY, int b) {
        if (b < 4) return new int[]{mbX * 16 + (b % 2) * 8,
                mbY * 16 + (b / 2) * 8, langkahY};
        return new int[]{mbX * 8, mbY * 8, langkahC};
    }

    void blokIntra(MesinBit bit, int mbX, int mbY, int b,
            boolean adaAc) throws Exception {
        double[] koef = new double[64];
        int dc;
        if (dcRv) {
            int komponen = b < 4 ? 0 : b - 3;
            int kode = MesinRvDc.dekode(bit, b < 4);
            int selisih = kode > 127 ? kode - 256 : kode;
            dcTerakhir[komponen] =
                    (dcTerakhir[komponen] + selisih) & 0xFF;
            dc = dcTerakhir[komponen];
        } else {
            dc = bit.baca(8);
            if (dc == 255) dc = 128;
        }
        koef[0] = dc * 8;
        if (adaAc) bacaKoef(bit, koef, 1, b);
        int[] p = posisiBlok(mbX, mbY, b);
        byte[] bidang = bidangBlok(b);
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++)
                bidang[(p[1] + y) * p[2] + p[0] + x] = 0;
        MesinVideoInti.idctTambah(koef, bidang, p[2], p[0], p[1]);
    }

    void blokInter(MesinBit bit, int mbX, int mbY, int b)
            throws Exception {
        double[] koef = new double[64];
        bacaKoef(bit, koef, 0, b);
        int[] p = posisiBlok(mbX, mbY, b);
        MesinVideoInti.idctTambah(koef, bidangBlok(b), p[2],
                p[0], p[1]);
    }

    private void bacaKoef(MesinBit bit, double[] koef, int mulai, int blok)
            throws Exception {
        int indeks = mulai;
        while (true) {
            int simbol = bit.vlc(MesinH263Tabel.TCOEF);
            if (simbol < 0)
                throw new Exception("TCOEF H.263 tidak dikenal");
            int run, level;
            boolean terakhir;
            if (simbol == 102) { // escape
                if (versiEscape == 1) {
                    boolean panjang = bit.baca(1) == 1;
                    terakhir = bit.baca(1) == 1;
                    run = bit.baca(6);
                    level = panjang ? bit.bacaTanda(11)
                            : bit.bacaTanda(7);
                } else {
                    terakhir = bit.baca(1) == 1;
                    run = bit.baca(6);
                    level = bit.bacaTanda(8);
                    if (level == -128) level = kuantModif
                            ? levelLuas(bit)
                            : bit.bacaTanda(11);
                }
            } else {
                terakhir = simbol >= 58;
                run = MesinH263Tabel.RUN[simbol];
                level = MesinH263Tabel.LEVEL[simbol];
                if (bit.baca(1) == 1) level = -level;
            }
            indeks += run;
            if (indeks > 63)
                throw new Exception("koefisien H.263 melampaui blok");
            koef[MesinH263Tabel.ZIGZAG[indeks]] = dekuant(level, blok);
            indeks++;
            if (terakhir || indeks > 63) break;
        }
    }

    /** LEVEL luas Annex T: 11 bit diputar kanan 5. */
    static int levelLuas(MesinBit bit) {
        int f = bit.baca(11);
        int v = ((f << 5) | (f >> 6)) & 0x7FF;
        return v >= 1024 ? v - 2048 : v;
    }

    private double dekuant(int level, int blok) {
        int q = kuantModif && blok >= 4
                ? MesinH263Aic.kuantKroma(kuant) : kuant;
        int besar = (2 * Math.abs(level) + 1) * q;
        if ((q & 1) == 0) besar -= 1;
        if (besar > 2047) besar = 2047;
        return level < 0 ? -besar : besar;
    }
}
