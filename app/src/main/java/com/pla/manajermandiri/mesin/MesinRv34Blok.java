package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/**
 * Blok RV30/RV40: tipe intra, CBP, koefisien 4x4, transformasi
 * balik, dan keluaran makroblok intra/inter.
 */
final class MesinRv34Blok {
    private MesinRv34Blok() {}

    private static final int[] HITUNG_SATU = {
        0, 0, 0, 1, 0, 1, 1, 2, 0, 1, 1, 2, 1, 2, 2, 3};

    static void dekodeMb(MesinRv34 r) throws Exception {
        MesinRv34Kepala.siapkanAvail(r);
        int pos = r.mbY * r.mbW + r.mbX;
        r.kuantMb[pos] = r.kuant;
        if (r.tipeBingkai == 0) {
            int cbp = MesinRv34Kepala.kepalaIntra(r);
            r.tipeMb[pos] = r.blokTipe;
            r.benderaMb[pos] = MesinRv34.TIPE_KE_BENDERA[r.blokTipe];
            r.cbpLuma[pos] = cbp & 0xFFFF;
            r.cbpKroma[pos] = cbp >> 16;
            r.deblock[pos] = 0xFFFF;
            if (r.is16) keluaran16(r, cbp);
            else keluaranIntra(r, cbp);
            return;
        }
        int cbp = MesinRv34Kepala.kepalaInter(r);
        r.cbpLuma[pos] = cbp & 0xFFFF;
        r.cbpKroma[pos] = cbp >> 16;
        r.deblock[pos] = MesinRv34Gerak.maskerDeblock(r) | r.cbpLuma[pos];
        if (r.blokTipe == 6) return; // lewat: MC saja, CBP 0
        if (r.blokTipe == 0 || r.blokTipe == 1) {
            if (r.is16) keluaran16(r, cbp);
            else keluaranIntra(r, cbp);
            return;
        }
        keluaranInter(r, cbp);
    }

    // ---- tipe intra ----

    private static int ambilTipe(MesinRv34 r, int i, int j) {
        int dasar = r.langkahTipe * 4 + r.mbX * 4 + 4;
        return r.riwayatTipe[dasar + j * r.langkahTipe + i];
    }

    private static void taruhTipe(MesinRv34 r, int i, int j, int v) {
        int dasar = r.langkahTipe * 4 + r.mbX * 4 + 4;
        r.riwayatTipe[dasar + j * r.langkahTipe + i] = (byte) v;
    }

    static void bacaTipeIntra(MesinRv34 r) throws Exception {
        if (r.rv30) {
            for (int j = 0; j < 4; j++)
                for (int i = 0; i < 4; i += 2) {
                    int kode = MesinRv34Kepala.golombUe(r) << 1;
                    if (kode > 160)
                        throw new Exception("kode intra RV30 rusak");
                    for (int k = 0; k < 2; k++) {
                        int a = ambilTipe(r, i + k, j - 1) + 1;
                        int b = ambilTipe(r, i + k - 1, j) + 1;
                        int v = MesinRv34Vlc.KONTEKS_RV30[a * 90 + b * 9
                                + MesinRv34Vlc.KODE_INTRA_RV30[kode + k]];
                        if (v == 9)
                            throw new Exception("mode intra RV30 rusak");
                        taruhTipe(r, i + k, j, v);
                    }
                }
            return;
        }
        for (int j = 0; j < 4; j++) {
            if (j == 0 && r.barisPertamaSlice) {
                int pola = MesinRv34Vlc.AIC_ATAS.baca(r.bit);
                taruhTipe(r, 0, 0, (pola >> 2) & 2);
                taruhTipe(r, 1, 0, (pola >> 1) & 2);
                taruhTipe(r, 2, 0, pola & 2);
                taruhTipe(r, 3, 0, (pola << 1) & 2);
                continue;
            }
            for (int i = 0; i < 4; i++) {
                int a = ambilTipe(r, i + 1, j - 1);
                int b = ambilTipe(r, i, j - 1);
                int c = ambilTipe(r, i - 1, j);
                int pola = a + b * 16 + c * 256;
                int k = -1;
                for (int t = 0; t < MesinRv34Vlc.INDEKS_AIC.length; t++)
                    if (MesinRv34Vlc.INDEKS_AIC[t] == pola)
                        k = t;
                if (i < 3 && k >= 0) {
                    int v = MesinRv34Vlc.AIC_MODE2[k].baca(r.bit);
                    taruhTipe(r, i, j, v & 0xFF);
                    taruhTipe(r, i + 1, j, (v >> 8) & 0xFF);
                    i++;
                } else if (b != -1 && c != -1) {
                    MesinRv34Vlc.Vlc vlc =
                            MesinRv34Vlc.AIC_MODE1[b + c * 10];
                    if (vlc == null)
                        throw new Exception("AIC RV40 rusak");
                    taruhTipe(r, i, j, vlc.baca(r.bit));
                } else {
                    int v = 0;
                    if (c == -1) {
                        if (b < 2) v = r.bit.baca(1) ^ 1;
                    } else if (c == 0 || c == 2) {
                        v = (r.bit.baca(1) ^ 1) << 1;
                    }
                    taruhTipe(r, i, j, v);
                }
            }
        }
    }

    // ---- CBP ----

    static int bacaCbp(MesinRv34 r, int tabel) throws Exception {
        int kode = r.setKini.cbppat[tabel].baca(r.bit);
        int pola = kode & 0xF;
        kode >>= 4;
        int satu = HITUNG_SATU[pola];
        int[] geser = {0, 2, 8, 10};
        int cbp = 0;
        int idx = 0;
        for (int mask = 8; mask != 0; mask >>= 1, idx++)
            if ((pola & mask) != 0)
                cbp |= r.setKini.cbp[tabel][satu].baca(r.bit)
                        << geser[idx];
        int[] masker = {0x100000, 0x010000, 0x110000};
        for (int i = 0; i < 4; i++) {
            int t = (kode >> (6 - 2 * i)) & 3;
            if (t == 1) cbp |= masker[r.bit.baca(1)] << i;
            else if (t == 2) cbp |= masker[2] << i;
        }
        return cbp;
    }

    // ---- koefisien ----

    private static void koef(MesinRv34 r, int[] blok, int idx,
            int nilai, int esc, int q) throws Exception {
        if (nilai == 0) return;
        if (nilai == esc) {
            nilai = r.setKini.koef.baca(r.bit);
            if (nilai > 23) {
                nilai -= 23;
                nilai = 22 + ((1 << nilai)
                        | r.bit.baca(nilai));
            }
            nilai += esc;
        }
        if (r.bit.baca(1) != 0) nilai = -nilai;
        blok[idx] = (nilai * q + 8) >> 4;
    }

    private static void subblok(MesinRv34 r, int[] blok,
            int dasar, int bendera, boolean blok2, int q)
            throws Exception {
        koef(r, blok, dasar, bendera >> 6, 3, q);
        if (blok2) {
            koef(r, blok, dasar + 4, (bendera >> 4) & 3, 2, q);
            koef(r, blok, dasar + 1, (bendera >> 2) & 3, 2, q);
        } else {
            koef(r, blok, dasar + 1, (bendera >> 4) & 3, 2, q);
            koef(r, blok, dasar + 4, (bendera >> 2) & 3, 2, q);
        }
        koef(r, blok, dasar + 5, bendera & 3, 2, q);
    }

    /** Baca blok 4x4; true bila ada AC selain DC pertama. */
    private static boolean bacaBlok(MesinRv34 r, int[] blok,
            int fc, int sc, int qDc, int qAc1, int qAc2)
            throws Exception {
        Arrays.fill(blok, 0);
        int bendera = r.setKini.pola1[fc].baca(r.bit);
        int pola = bendera & 7;
        bendera >>= 3;
        if ((bendera & 0x3F) != 0) {
            koef(r, blok, 0, bendera >> 6, 3, qDc);
            koef(r, blok, 1, (bendera >> 4) & 3, 2, qAc1);
            koef(r, blok, 4, (bendera >> 2) & 3, 2, qAc1);
            koef(r, blok, 5, bendera & 3, 2, qAc2);
        } else {
            koef(r, blok, 0, bendera >> 6, 3, qDc);
            if (pola == 0) return false;
        }
        if ((pola & 4) != 0)
            subblok(r, blok, 2,
                    r.setKini.pola2[sc].baca(r.bit), false, qAc2);
        if ((pola & 2) != 0)
            subblok(r, blok, 8,
                    r.setKini.pola2[sc].baca(r.bit), true, qAc2);
        if ((pola & 1) != 0)
            subblok(r, blok, 10,
                    r.setKini.pola3[sc].baca(r.bit), false, qAc2);
        return true;
    }

    // ---- transformasi balik ----

    private static int jepit(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static void tambahBlok(byte[] b, int langkah,
            int x0, int y0, int[] blok) {
        int[] tmp = new int[16];
        for (int i = 0; i < 4; i++) {
            int z0 = 13 * (blok[i] + blok[i + 8]);
            int z1 = 13 * (blok[i] - blok[i + 8]);
            int z2 = 7 * blok[i + 4] - 17 * blok[i + 12];
            int z3 = 17 * blok[i + 4] + 7 * blok[i + 12];
            tmp[4 * i] = z0 + z3;
            tmp[4 * i + 1] = z1 + z2;
            tmp[4 * i + 2] = z1 - z2;
            tmp[4 * i + 3] = z0 - z3;
        }
        for (int i = 0; i < 4; i++) {
            int z0 = 13 * (tmp[i] + tmp[i + 8]) + 0x200;
            int z1 = 13 * (tmp[i] - tmp[i + 8]) + 0x200;
            int z2 = 7 * tmp[i + 4] - 17 * tmp[i + 12];
            int z3 = 17 * tmp[i + 4] + 7 * tmp[i + 12];
            int[] hasil = {(z0 + z3) >> 10, (z1 + z2) >> 10,
                    (z1 - z2) >> 10, (z0 - z3) >> 10};
            for (int j = 0; j < 4; j++) {
                int p = (y0 + i) * langkah + x0 + j;
                b[p] = (byte) jepit((b[p] & 0xFF) + hasil[j]);
            }
        }
        Arrays.fill(blok, 0);
    }

    private static void tambahDc(byte[] b, int langkah,
            int x0, int y0, int dc) {
        int v = (13 * 13 * dc + 0x200) >> 10;
        for (int j = 0; j < 4; j++)
            for (int i = 0; i < 4; i++) {
                int p = (y0 + j) * langkah + x0 + i;
                b[p] = (byte) jepit((b[p] & 0xFF) + v);
            }
    }

    private static void transformDc16(int[] blok,
            boolean adaAc) {
        if (!adaAc) {
            int dc = (13 * 13 * 3 * blok[0]) >> 11;
            Arrays.fill(blok, dc);
            return;
        }
        int[] tmp = new int[16];
        for (int i = 0; i < 4; i++) {
            int z0 = 13 * (blok[i] + blok[i + 8]);
            int z1 = 13 * (blok[i] - blok[i + 8]);
            int z2 = 7 * blok[i + 4] - 17 * blok[i + 12];
            int z3 = 17 * blok[i + 4] + 7 * blok[i + 12];
            tmp[4 * i] = z0 + z3;
            tmp[4 * i + 1] = z1 + z2;
            tmp[4 * i + 2] = z1 - z2;
            tmp[4 * i + 3] = z0 - z3;
        }
        for (int i = 0; i < 4; i++) {
            int z0 = 39 * (tmp[i] + tmp[i + 8]);
            int z1 = 39 * (tmp[i] - tmp[i + 8]);
            int z2 = 21 * tmp[i + 4] - 51 * tmp[i + 12];
            int z3 = 51 * tmp[i + 4] + 21 * tmp[i + 12];
            blok[4 * i] = (z0 + z3) >> 11;
            blok[4 * i + 1] = (z1 + z2) >> 11;
            blok[4 * i + 2] = (z1 - z2) >> 11;
            blok[4 * i + 3] = (z0 - z3) >> 11;
        }
    }

    private static void prosesBlok(MesinRv34 r, byte[] b,
            int langkah, int x0, int y0, int fc, int sc,
            int qDc, int qAc) throws Exception {
        int[] blok = new int[16];
        boolean adaAc = bacaBlok(r, blok, fc, sc, qDc, qAc, qAc);
        if (adaAc) tambahBlok(b, langkah, x0, y0, blok);
        else tambahDc(b, langkah, x0, y0, blok[0]);
    }

    private static int qAc(MesinRv34 r) {
        return MesinRv34.SKALA_KUANT[r.kuant];
    }

    private static int qDcLuma(MesinRv34 r, boolean intra) {
        return MesinRv34.SKALA_KUANT[r.kuantDcLuma(intra)];
    }

    private static int qDcKroma(MesinRv34 r) {
        return MesinRv34.SKALA_KUANT[MesinRv34.KUANT_KROMA[1][r.kuant]];
    }

    private static int qAcKroma(MesinRv34 r) {
        return MesinRv34.SKALA_KUANT[MesinRv34.KUANT_KROMA[0][r.kuant]];
    }

    // ---- keluaran ----

    private static void keluaran16(MesinRv34 r, int cbp)
            throws Exception {
        int[] blok16 = new int[16];
        boolean adaAc = bacaBlok(r, blok16, 3, 0,
                qDcLuma(r, true), qDcLuma(r, true), qAc(r));
        transformDc16(blok16, adaAc);
        int tipe = MesinRv34Kepala.tipeIntra(r, 0, 0);
        MesinRv34Pred.persegi(r.curY, r.langkahY, r.mbX * 16,
                r.mbY * 16, 16, tipe, r.avail[2] != 0,
                r.avail[5] != 0);
        int sisa = cbp;
        for (int j = 0; j < 4; j++)
            for (int i = 0; i < 4; i++, sisa >>= 1) {
                int dc = blok16[i + j * 4];
                int x = r.mbX * 16 + i * 4;
                int y = r.mbY * 16 + j * 4;
                if ((sisa & 1) != 0) {
                    int[] blok = new int[16];
                    boolean ac = bacaBlok(r, blok, r.lumaVlc,
                            0, qAc(r), qAc(r), qAc(r));
                    if (ac) {
                        blok[0] = dc;
                        tambahBlok(r.curY, r.langkahY, x, y,
                                blok);
                    } else {
                        tambahDc(r.curY, r.langkahY, x, y, dc);
                    }
                } else {
                    tambahDc(r.curY, r.langkahY, x, y, dc);
                }
            }
        int tipeKroma = tipe == 3 ? 0 : tipe;
        for (int k = 0; k < 2; k++) {
            byte[] c = k == 0 ? r.curU : r.curV;
            MesinRv34Pred.persegi(c, r.langkahC, r.mbX * 8,
                    r.mbY * 8, 8, tipeKroma, r.avail[2] != 0,
                    r.avail[5] != 0);
            for (int i = 0; i < 4; i++, sisa >>= 1)
                if ((sisa & 1) != 0)
                    prosesBlok(r, c, r.langkahC,
                            r.mbX * 8 + (i & 1) * 4,
                            r.mbY * 8 + (i & 2) * 2,
                            r.kromaVlc, 1, qDcKroma(r),
                            qAcKroma(r));
        }
    }

    private static void keluaranIntra(MesinRv34 r, int cbp)
            throws Exception {
        int[] avail = new int[48];
        if (r.avail[1] != 0) avail[0] = 1;
        if (r.avail[2] != 0) avail[1] = avail[2] = 1;
        if (r.avail[3] != 0) avail[3] = avail[4] = 1;
        if (r.avail[4] != 0) avail[5] = 1;
        if (r.avail[5] != 0) avail[8] = avail[16] = 1;
        if (r.avail[9] != 0) avail[24] = avail[32] = 1;
        int sisa = cbp;
        for (int j = 0; j < 4; j++)
            for (int i = 0; i < 4; i++, sisa >>= 1) {
                int idx = 9 + j * 8 + i;
                int x = r.mbX * 16 + i * 4;
                int y = r.mbY * 16 + j * 4;
                MesinRv34Pred.blok4(r.curY, r.langkahY, x, y,
                        MesinRv34Kepala.tipeIntra(r, i, j),
                        avail[idx - 8] != 0, avail[idx - 1] != 0,
                        avail[idx + 7] != 0, avail[idx - 7] != 0);
                avail[idx] = 1;
                if ((sisa & 1) != 0)
                    prosesBlok(r, r.curY, r.langkahY, x, y,
                            r.lumaVlc, 0, qAc(r), qAc(r));
            }
        for (int k = 0; k < 2; k++) {
            byte[] c = k == 0 ? r.curU : r.curV;
            int[] acache = new int[16];
            System.arraycopy(r.avail, 0, acache, 0, 16);
            acache[6] = acache[7] = acache[10] = acache[11] = 0;
            for (int j = 0; j < 2; j++)
                for (int i = 0; i < 2; i++, sisa >>= 1) {
                    int idx = 6 + j * 4 + i;
                    int x = r.mbX * 8 + i * 4;
                    int y = r.mbY * 8 + j * 4;
                    MesinRv34Pred.blok4(c, r.langkahC, x, y,
                            MesinRv34Kepala.tipeIntra(r, i * 2,
                                    j * 2),
                            acache[idx - 4] != 0,
                            acache[idx - 1] != 0,
                            i == 0 && j == 0,
                            acache[idx - 3] != 0);
                    acache[idx] = 1;
                    if ((sisa & 1) != 0)
                        prosesBlok(r, c, r.langkahC, x, y,
                                r.kromaVlc, 1, qDcKroma(r),
                                qAcKroma(r));
                }
        }
    }

    private static void keluaranInter(MesinRv34 r, int cbp)
            throws Exception {
        int sisa = cbp;
        if (r.is16) {
            int[] blok16 = new int[16];
            boolean adaAc = bacaBlok(r, blok16, 3, 0,
                    qDcLuma(r, false), qDcLuma(r, false),
                    qAc(r));
            transformDc16(blok16, adaAc);
            for (int j = 0; j < 4; j++)
                for (int i = 0; i < 4; i++, sisa >>= 1) {
                    int dc = blok16[i + j * 4];
                    int x = r.mbX * 16 + i * 4;
                    int y = r.mbY * 16 + j * 4;
                    if ((sisa & 1) != 0) {
                        int[] blok = new int[16];
                        boolean ac = bacaBlok(r, blok,
                                r.lumaVlc, 0, qAc(r), qAc(r),
                                qAc(r));
                        if (ac) {
                            blok[0] = dc;
                            tambahBlok(r.curY, r.langkahY, x,
                                    y, blok);
                        } else {
                            tambahDc(r.curY, r.langkahY, x, y,
                                    dc);
                        }
                    } else {
                        tambahDc(r.curY, r.langkahY, x, y, dc);
                    }
                }
            r.setKini = r.pilihSet(true);
        } else {
            for (int j = 0; j < 4; j++)
                for (int i = 0; i < 4; i++, sisa >>= 1)
                    if ((sisa & 1) != 0)
                        prosesBlok(r, r.curY, r.langkahY,
                                r.mbX * 16 + i * 4,
                                r.mbY * 16 + j * 4, r.lumaVlc,
                                0, qAc(r), qAc(r));
        }
        for (int k = 0; k < 2; k++) {
            byte[] c = k == 0 ? r.curU : r.curV;
            for (int i = 0; i < 4; i++, sisa >>= 1)
                if ((sisa & 1) != 0)
                    prosesBlok(r, c, r.langkahC,
                            r.mbX * 8 + (i & 1) * 4,
                            r.mbY * 8 + (i & 2) * 2, r.kromaVlc,
                            1, qDcKroma(r), qAcKroma(r));
        }
    }
}
