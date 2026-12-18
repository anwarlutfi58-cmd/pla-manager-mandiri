package com.pla.manajermandiri.mesin;

/** Vektor gerak RV30/RV40: prediktor, direct B, kompensasi
 * gerak, bobot B, dan masker deblock dari beda MV. */
final class MesinRv34Gerak {
    private MesinRv34Gerak() {}

    static int pos8(MesinRv34 r, int sub) {
        return (r.mbY * 2 + sub / 2) * r.mbW * 2
                + r.mbX * 2 + sub % 2;
    }

    static void nolMv(MesinRv34 r, int arah) {
        for (int s = 0; s < 4; s++) {
            r.mv[arah][pos8(r, s)][0] = 0;
            r.mv[arah][pos8(r, s)][1] = 0;
        }
    }

    private static int median(int a, int b, int c) {
        return Math.max(Math.min(a, b),
                Math.min(Math.max(a, b), c));
    }

    static void predMv(MesinRv34 r, int tipe, int sub, int nomorDmv) {
        int[] indeksAvail = {6, 7, 10, 11};
        int dasar = indeksAvail[sub];
        int p = pos8(r, sub);
        int[] a = {0, 0}, b, c;
        int geserC = MesinRv34.LEBAR_PARTISI[tipe];
        if (sub == 3) geserC = -1;
        if (r.avail[dasar - 1] != 0) a = r.mv[0][p - 1];
        if (r.avail[dasar - 4] != 0) b = r.mv[0][p - r.mbW * 2];
        else b = a;
        if (r.avail[dasar + geserC - 4] == 0) {
            if (r.avail[dasar - 4] != 0
                    && (r.avail[dasar - 1] != 0 || r.rv30))
                c = r.mv[0][p - r.mbW * 2 - 1];
            else c = a;
        } else {
            c = r.mv[0][p - r.mbW * 2 + geserC];
        }
        int mx = median(a[0], b[0], c[0]) + r.dmv[nomorDmv][0];
        int my = median(a[1], b[1], c[1]) + r.dmv[nomorDmv][1];
        for (int j = 0; j < MesinRv34.TINGGI_PARTISI[tipe]; j++)
            for (int i = 0; i < MesinRv34.LEBAR_PARTISI[tipe]; i++) {
                int q = p + i + j * r.mbW * 2;
                r.mv[0][q][0] = mx;
                r.mv[0][q][1] = my;
            }
    }

    static void predMvB(MesinRv34 r, int tipe, int arah) {
        int pos = r.mbY * r.mbW + r.mbX;
        int p = pos8(r, 0);
        int topeng = arah != 0 ? MesinRv34.F_MUNDUR : MesinRv34.F_MAJU;
        int jenis = r.benderaMb[pos];
        int[][] tetangga = new int[3][2];
        boolean[] ada = new boolean[3];
        if ((r.avail[5] & jenis & topeng) != 0) {
            tetangga[0] = r.mv[arah][p - 1];
            ada[0] = true;
        }
        if ((r.avail[2] & jenis & topeng) != 0) {
            tetangga[1] = r.mv[arah][p - r.mbW * 2];
            ada[1] = true;
        }
        if (r.avail[2] != 0
                && (r.avail[4] & jenis & topeng) != 0) {
            tetangga[2] = r.mv[arah][p - r.mbW * 2 + 2];
            ada[2] = true;
        } else if (r.mbX + 1 == r.mbW
                && (r.avail[1] & jenis & topeng) != 0) {
            tetangga[2] = r.mv[arah][p - r.mbW * 2 - 1];
            ada[2] = true;
        }
        int jumlah = (ada[0] ? 1 : 0) + (ada[1] ? 1 : 0)
                + (ada[2] ? 1 : 0);
        int mx, my;
        if (jumlah != 3) {
            mx = tetangga[0][0] + tetangga[1][0]
                    + tetangga[2][0];
            my = tetangga[0][1] + tetangga[1][1]
                    + tetangga[2][1];
            if (jumlah == 2) { mx /= 2; my /= 2; }
        } else {
            mx = median(tetangga[0][0], tetangga[1][0],
                    tetangga[2][0]);
            my = median(tetangga[0][1], tetangga[1][1],
                    tetangga[2][1]);
        }
        mx += r.dmv[arah][0];
        my += r.dmv[arah][1];
        for (int s = 0; s < 4; s++) {
            r.mv[arah][pos8(r, s)][0] = mx;
            r.mv[arah][pos8(r, s)][1] = my;
        }
        if (tipe == 5 || tipe == 4) nolMv(r, 1 - arah);
    }

    static void predMvRv3(MesinRv34 r) {
        int p = pos8(r, 0);
        int[] a = {0, 0}, b, c;
        if (r.avail[5] != 0) a = r.mv[0][p - 1];
        if (r.avail[2] != 0) b = r.mv[0][p - r.mbW * 2];
        else b = a;
        if (r.avail[4] == 0) {
            if (r.avail[2] != 0 && r.avail[5] != 0)
                c = r.mv[0][p - r.mbW * 2 - 1];
            else c = a;
        } else {
            c = r.mv[0][p - r.mbW * 2 + 2];
        }
        int mx = median(a[0], b[0], c[0]) + r.dmv[0][0];
        int my = median(a[1], b[1], c[1]) + r.dmv[0][1];
        for (int arah = 0; arah < 2; arah++)
            for (int s = 0; s < 4; s++) {
                r.mv[arah][pos8(r, s)][0] = mx;
                r.mv[arah][pos8(r, s)][1] = my;
            }
    }

    static int tambahMvDirect(MesinRv34 r, int arah, int nilai) {
        int pengali = arah != 0 ? -r.bobotMv2 : r.bobotMv1;
        return (int) ((nilai * (long) pengali + 0x2000) >> 14);
    }

    static void dekodeMv(MesinRv34 r, int tipe) throws Exception {
        for (int i = 0; i < 4; i++) r.dmv[i][0] = r.dmv[i][1] = 0;
        for (int i = 0; i < MesinRv34.JUMLAH_MV[tipe]; i++) {
            r.dmv[i][0] = MesinRv34Kepala.golombSe(r);
            r.dmv[i][1] = MesinRv34Kepala.golombSe(r);
        }
        switch (tipe) {
            case 0: case 1:
                nolMv(r, 0);
                break;
            case 6:
                if (r.tipeBingkai == 2) {
                    nolMv(r, 0);
                    kompensasi(r, tipe, 0, 0, 0, 2, 2, 0, false, false);
                    break;
                }
                // Lewat pada B = direct.
            case 7: {
                int pos = r.mbY * r.mbW + r.mbX;
                int jenisBerikut = r.tipeBerikut == null ? 0
                        : r.tipeBerikut[pos];
                if ((jenisBerikut & 7) != 0
                        || (jenisBerikut & MesinRv34.F_LEWAT) != 0) {
                    nolMv(r, 0);
                    nolMv(r, 1);
                } else {
                    for (int s = 0; s < 4; s++)
                        for (int arah = 0; arah < 2; arah++)
                            for (int k = 0; k < 2; k++)
                                r.mv[arah][pos8(r, s)][k] =
                                        tambahMvDirect(r, arah,
                                                r.mvBerikut[
                                                        pos8(r, s)][k]);
                }
                if ((jenisBerikut & (MesinRv34.F_16X8 | MesinRv34.F_8X16 | MesinRv34.F_8X8))
                        == 0) {
                    kompensasiDua(r, tipe);
                } else {
                    boolean berbobot = !r.rv30 && r.bobot1 != 8192;
                    for (int s = 0; s < 4; s++) {
                        kompensasi(r, 3, (s % 2) * 8, (s / 2) * 8,
                                s, 1, 1, 0, berbobot, false);
                        kompensasi(r, 3, (s % 2) * 8, (s / 2) * 8,
                                s, 1, 1, 1, berbobot, true);
                    }
                    if (berbobot) gabungBobot(r);
                }
                nolMv(r, 0);
                break;
            }
            case 2: case 11:
                predMv(r, tipe, 0, 0);
                kompensasi(r, tipe, 0, 0, 0, 2, 2, 0, false, false);
                break;
            case 4: case 5: {
                int arah = tipe == 5 ? 1 : 0;
                r.dmv[1] = r.dmv[0].clone();
                if (r.rv30) predMvRv3(r);
                else predMvB(r, tipe, arah);
                kompensasi(r, tipe, 0, 0, 0, 2, 2, arah, false, false);
                break;
            }
            case 8: case 9:
                predMv(r, tipe, 0, 0);
                predMv(r, tipe, tipe == 8 ? 2 : 1, 1);
                if (tipe == 8) {
                    kompensasi(r, tipe, 0, 0, 0, 2, 1, 0, false, false);
                    kompensasi(r, tipe, 0, 8, 2, 2, 1, 0, false, false);
                } else {
                    kompensasi(r, tipe, 0, 0, 0, 1, 2, 0, false, false);
                    kompensasi(r, tipe, 8, 0, 1, 1, 2, 0, false, false);
                }
                break;
            case 10:
                predMvB(r, tipe, 0);
                predMvB(r, tipe, 1);
                kompensasiDua(r, tipe);
                break;
            case 3:
                for (int s = 0; s < 4; s++) {
                    predMv(r, tipe, s, s);
                    kompensasi(r, tipe, (s % 2) * 8, (s / 2) * 8,
                            s, 1, 1, 0, false, false);
                }
                break;
            default:
                throw new Exception("tipe MB RV34 " + tipe);
        }
    }

    static void kompensasiDua(MesinRv34 r, int tipe) {
        boolean berbobot = !r.rv30 && tipe != 10
                && r.bobot1 != 8192;
        kompensasi(r, tipe, 0, 0, 0, 2, 2, 0, berbobot, false);
        kompensasi(r, tipe, 0, 0, 0, 2, 2, 1, berbobot, true);
        if (berbobot) gabungBobot(r);
    }

    // Blok sementara prediksi berbobot (16x16 / 8x8 kroma).
    private static final byte[] tmpY0 = new byte[16 * 16];
    private static final byte[] tmpY1 = new byte[16 * 16];
    private static final byte[] tmpU0 = new byte[8 * 8];
    private static final byte[] tmpU1 = new byte[8 * 8];
    private static final byte[] tmpV0 = new byte[8 * 8];
    private static final byte[] tmpV1 = new byte[8 * 8];

    static void gabungBobot(MesinRv34 r) {
        int x = r.mbX * 16, y = r.mbY * 16;
        MesinRv34Mc.bobot(r.curY, r.langkahY, x, y, tmpY0, tmpY1,
                16, 16, 16, r.bobot1, r.bobot2, r.bobotDiskala);
        MesinRv34Mc.bobot(r.curU, r.langkahC, r.mbX * 8, r.mbY * 8,
                tmpU0, tmpU1, 8, 8, 8, r.bobot1, r.bobot2,
                r.bobotDiskala);
        MesinRv34Mc.bobot(r.curV, r.langkahC, r.mbX * 8, r.mbY * 8,
                tmpV0, tmpV1, 8, 8, 8, r.bobot1, r.bobot2,
                r.bobotDiskala);
    }

    /**
     * Kompensasi satu partisi (r.lebar/r.tinggi dalam blok 8x8).
     * berbobot: tulis ke blok sementara arah itu, bukan cur;
     * selain itu arah 1 dirata-rata ke cur.
     */
    static void kompensasi(MesinRv34 r, int tipe, int xOff, int yOff,
            int sub, int w8, int h8, int arah,
            boolean berbobot, boolean rataDua) {
        int[] v = r.mv[arah][pos8(r, sub)];
        byte[] refY = arah != 0 ? r.berikutY : r.laluY;
        byte[] refU = arah != 0 ? r.berikutU : r.laluU;
        byte[] refV = arah != 0 ? r.berikutV : r.laluV;
        if (refY == null) return;
        int mx, my, lx, ly, umx, umy, uvmx, uvmy;
        if (r.rv30) {
            mx = bagiTiga(v[0]);
            my = bagiTiga(v[1]);
            lx = sisaTiga(v[0]);
            ly = sisaTiga(v[1]);
            int cmx = v[0] / 2, cmy = v[1] / 2;
            umx = bagiTiga(cmx);
            umy = bagiTiga(cmy);
            int[] koef = {0, 3, 5};
            uvmx = koef[sisaTiga(cmx)];
            uvmy = koef[sisaTiga(cmy)];
        } else {
            mx = v[0] >> 2;
            my = v[1] >> 2;
            lx = v[0] & 3;
            ly = v[1] & 3;
            int cx = v[0] / 2, cy = v[1] / 2;
            umx = cx >> 2;
            umy = cy >> 2;
            uvmx = (cx & 3) << 1;
            uvmy = (cy & 3) << 1;
            if (uvmx == 6 && uvmy == 6) uvmx = uvmy = 4;
        }
        byte[] tujuanY = berbobot
                ? (arah == 0 ? tmpY0 : tmpY1) : r.curY;
        byte[] tujuanU = berbobot
                ? (arah == 0 ? tmpU0 : tmpU1) : r.curU;
        byte[] tujuanV = berbobot
                ? (arah == 0 ? tmpV0 : tmpV1) : r.curV;
        int langkahTY = berbobot ? 16 : r.langkahY;
        int langkahTC = berbobot ? 8 : r.langkahC;
        int dxY = berbobot ? xOff : r.mbX * 16 + xOff;
        int dyY = berbobot ? yOff : r.mbY * 16 + yOff;
        int dxC = berbobot ? xOff / 2 : r.mbX * 8 + xOff / 2;
        int dyC = berbobot ? yOff / 2 : r.mbY * 8 + yOff / 2;
        // Rata-rata hanya arah kedua prediksi dua arah,
        // bukan makroblok mundur satu arah.
        boolean rata = !berbobot && rataDua;
        MesinRv34Mc.luma(r.rv30, refY, r.langkahY, r.langkahY,
                r.mbH * 16, r.mbX * 16 + xOff + mx,
                r.mbY * 16 + yOff + my, lx, ly, tujuanY,
                langkahTY, dxY, dyY, w8 * 8, h8 * 8, rata);
        MesinRv34Mc.kroma(r.rv30, refU, r.langkahC, r.langkahC,
                r.mbH * 8, r.mbX * 8 + xOff / 2 + umx,
                r.mbY * 8 + yOff / 2 + umy, uvmx, uvmy, tujuanU,
                langkahTC, dxC, dyC, w8 * 4, h8 * 4, rata);
        MesinRv34Mc.kroma(r.rv30, refV, r.langkahC, r.langkahC,
                r.mbH * 8, r.mbX * 8 + xOff / 2 + umx,
                r.mbY * 8 + yOff / 2 + umy, uvmx, uvmy, tujuanV,
                langkahTC, dxC, dyC, w8 * 4, h8 * 4, rata);
    }

    private static int bagiTiga(int v) {
        return (v + (3 << 24)) / 3 - (1 << 24);
    }

    private static int sisaTiga(int v) {
        return (v + (3 << 24)) % 3;
    }

    /** Masker r.deblock dari perbedaan MV tetangga. */
    static int maskerDeblock(MesinRv34 r) {
        int maskH = 0, maskV = 0;
        for (int j = 0; j < 16; j += 8)
            for (int i = 0; i < 2; i++) {
                int sub = i + (j / 8) * 2;
                int[] kini = r.mv[0][pos8(r, sub)];
                int[] kiri = r.mbX == 0 && i == 0 ? kini
                        : r.mv[0][pos8(r, sub) - 1];
                if (bedaMv(kini, kiri))
                    maskV |= 0x11 << (j + i * 2);
                if ((j != 0 || r.mbY != 0)) {
                    int[] atas = r.mbY == 0 && j == 0 ? kini
                            : r.mv[0][pos8(r, sub) - r.mbW * 2];
                    if (bedaMv(kini, atas))
                        maskH |= 0x03 << (j + i * 2);
                }
            }
        if (r.barisPertamaSlice) maskH &= ~0x000F;
        if (r.mbX == 0) maskV &= ~0x1111;
        if (r.rv30) {
            maskV |= (maskV & 0x4444) >> 1;
            maskH |= (maskH & 0x0F00) >> 4;
            int pos = r.mbY * r.mbW + r.mbX;
            if (r.mbX != 0)
                r.deblock[pos - 1] |= (maskV & 0x1111) << 3;
            if (!r.barisPertamaSlice && r.mbY != 0)
                r.deblock[pos - r.mbW] |= (maskH & 0xF) << 12;
        }
        return maskH | maskV;
    }

    private static boolean bedaMv(int[] a, int[] b) {
        return Math.abs(a[0] - b[0]) > 3
                || Math.abs(a[1] - b[1]) > 3;
    }
}
