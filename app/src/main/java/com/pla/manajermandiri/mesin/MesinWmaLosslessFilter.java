package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/**
 * Filter prediktif WMA Lossless tulisan sendiri: CDLMS
 * per kanal (orde sampai 256, pembaruan LMS bertanda),
 * MCLMS multikanal, dekorelasi antar-kanal stereo, saring
 * AC. Keadaan dan penguraian bit di MesinWmaLossless.
 * Aritmetika bilangan bulat meniru luapan 32-bit format.
 */
final class MesinWmaLosslessFilter {
    private MesinWmaLosslessFilter() {}

    private static int tanda(int x) {
        return (x > 0 ? 1 : 0) - (x < 0 ? 1 : 0);
    }

    static void bersihkan(MesinWmaLossless w) {
        Arrays.fill(w.koefAc, (short) 0);
        for (int[] a : w.nilaiLaluAc) Arrays.fill(a, 0);
        Arrays.fill(w.koefMclms, (short) 0);
        Arrays.fill(w.koefMclmsKini, (short) 0);
        Arrays.fill(w.nilaiLaluMclms, 0);
        Arrays.fill(w.pembaruanMclms, 0);
        for (int c = 0; c < w.kanal; c++) {
            for (int i = 0; i < w.ttlCdlms[c]; i++) {
                Arrays.fill(w.koefCdlms[c][i], (short) 0);
                Arrays.fill(w.nilaiLaluCdlms[c][i], 0);
                Arrays.fill(w.pembaruanCdlms[c][i], (short) 0);
            }
            w.jumlahRata[c] = 0;
        }
    }

    static void aturUlang(MesinWmaLossless w) {
        w.mclmsTerkini = w.ordeMclms * w.kanal;
        for (int c = 0; c < w.kanal; c++) {
            for (int i = 0; i < w.ttlCdlms[c]; i++)
                w.cdlmsTerkini[c][i] = w.ordeCdlms[c][i];
            w.penghitungTransien[c] = w.sampelPerBingkai;
            w.transien[c] = 1;
            w.posisiTransien[c] = 0;
        }
    }

    static void kecepatan(MesinWmaLossless w, int ch,
            boolean tinggi) {
        int target = tinggi ? 16 : 8;
        for (int i = w.ttlCdlms[ch] - 1; i >= 0; i--) {
            if (w.kecepatanPembaruan[ch] == target) continue;
            int orde = w.ordeCdlms[ch][i];
            int awal = w.v3rtm ? w.cdlmsTerkini[ch][i] : 0;
            for (int j = 0; j < orde; j++) {
                short v = w.pembaruanCdlms[ch][i][awal + j];
                w.pembaruanCdlms[ch][i][awal + j] = (short)
                        (tinggi ? v * 2 : v / 2);
            }
        }
        w.kecepatanPembaruan[ch] = target;
    }

    /** Balik CDLMS satu kanal untuk satu ubin. */
    static void cdlms(MesinWmaLossless w, int ch, int panjang) {
        for (int i = w.ttlCdlms[ch] - 1; i >= 0; i--) {
            int orde = w.ordeCdlms[ch][i];
            int sejajar = w.bitPerSampel > 16
                    ? (orde + 7) & ~7 : (orde + 15) & ~15;
            for (int j = 0; j < panjang; j++) {
                int terkini = w.cdlmsTerkini[ch][i];
                int pred = (1 << w.skalaCdlms[ch][i]) >> 1;
                int sisa = w.residu[ch][j];
                int jumlah = 0;
                for (int k = 0; k < sejajar; k++) {
                    jumlah += w.koefCdlms[ch][i][k]
                            * w.nilaiLaluCdlms[ch][i][terkini + k];
                    w.koefCdlms[ch][i][k] = (short)
                            (w.koefCdlms[ch][i][k]
                                    + tanda(sisa)
                                            * w.pembaruanCdlms[ch][i]
                                                    [terkini + k]);
                }
                pred += jumlah;
                int masukan = sisa
                        + (pred >> w.skalaCdlms[ch][i]);
                perbaruiLms(w, ch, i, masukan);
                w.residu[ch][j] = masukan;
            }
        }
    }

    private static void perbaruiLms(MesinWmaLossless w, int ch,
            int i, int masukan) {
        int orde = w.ordeCdlms[ch][i];
        int terkini = w.cdlmsTerkini[ch][i];
        int rentang = 1 << (w.bitPerSampel - 1);
        if (terkini != 0) {
            terkini--;
        } else {
            System.arraycopy(w.nilaiLaluCdlms[ch][i], 0,
                    w.nilaiLaluCdlms[ch][i], orde, orde);
            System.arraycopy(w.pembaruanCdlms[ch][i], 0,
                    w.pembaruanCdlms[ch][i], orde, orde);
            terkini = orde - 1;
        }
        w.nilaiLaluCdlms[ch][i][terkini] = Math.max(-rentang,
                Math.min(rentang - 1, masukan));
        w.pembaruanCdlms[ch][i][terkini] = (short)
                (tanda(masukan) * w.kecepatanPembaruan[ch]);
        w.pembaruanCdlms[ch][i][terkini + (orde >> 4)] >>= 2;
        w.pembaruanCdlms[ch][i][terkini + (orde >> 3)] >>= 1;
        w.cdlmsTerkini[ch][i] = terkini;
        Arrays.fill(w.pembaruanCdlms[ch][i], terkini + orde,
                w.pembaruanCdlms[ch][i].length, (short) 0);
    }

    /** Balik MCLMS multikanal untuk satu ubin. */
    static void mclms(MesinWmaLossless w, int panjang) {
        int orde = w.ordeMclms;
        int kanal = w.kanal;
        int rentang = 1 << (w.bitPerSampel - 1);
        int[] pred = new int[8];
        for (int j = 0; j < panjang; j++) {
            for (int c = 0; c < kanal; c++) {
                pred[c] = 0;
                if (!w.kanalTerkode[c]) continue;
                for (int i = 0; i < orde * kanal; i++)
                    pred[c] += w.nilaiLaluMclms[
                            i + w.mclmsTerkini]
                            * w.koefMclms[i + orde * kanal * c];
                for (int i = 0; i < c; i++)
                    pred[c] += w.residu[i][j]
                            * w.koefMclmsKini[i + kanal * c];
                pred[c] += (1 << w.skalaMclms) >> 1;
                pred[c] >>= w.skalaMclms;
                w.residu[c][j] += pred[c];
            }
            for (int c = 0; c < kanal; c++) {
                int galat = w.residu[c][j] - pred[c];
                if (galat > 0) {
                    for (int i = 0; i < orde * kanal; i++)
                        w.koefMclms[i + c * orde * kanal] =
                                (short) (w.koefMclms[
                                        i + c * orde * kanal]
                                        + w.pembaruanMclms[
                                                w.mclmsTerkini + i]);
                    for (int i = 0; i < c; i++)
                        w.koefMclmsKini[c * kanal + i] =
                                (short) (w.koefMclmsKini[
                                        c * kanal + i]
                                        + tanda(w.residu[i][j]));
                } else if (galat < 0) {
                    for (int i = 0; i < orde * kanal; i++)
                        w.koefMclms[i + c * orde * kanal] =
                                (short) (w.koefMclms[
                                        i + c * orde * kanal]
                                        - w.pembaruanMclms[
                                                w.mclmsTerkini + i]);
                    for (int i = 0; i < c; i++)
                        w.koefMclmsKini[c * kanal + i] =
                                (short) (w.koefMclmsKini[
                                        c * kanal + i]
                                        - tanda(w.residu[i][j]));
                }
            }
            for (int c = kanal - 1; c >= 0; c--) {
                w.mclmsTerkini--;
                w.nilaiLaluMclms[w.mclmsTerkini] =
                        Math.max(-rentang, Math.min(rentang - 1,
                                w.residu[c][j]));
                w.pembaruanMclms[w.mclmsTerkini] =
                        tanda(w.residu[c][j]);
            }
            if (w.mclmsTerkini == 0) {
                System.arraycopy(w.nilaiLaluMclms, 0,
                        w.nilaiLaluMclms, orde * kanal,
                        orde * kanal);
                System.arraycopy(w.pembaruanMclms, 0,
                        w.pembaruanMclms, orde * kanal,
                        orde * kanal);
                w.mclmsTerkini = kanal * orde;
            }
        }
    }

    static void dekorelasi(MesinWmaLossless w, int panjang) {
        if (w.kanal != 2) return;
        if (!w.kanalTerkode[0] && !w.kanalTerkode[1]) return;
        for (int j = 0; j < panjang; j++) {
            w.residu[0][j] -= w.residu[1][j] >> 1;
            w.residu[1][j] += w.residu[0][j];
        }
    }

    static void saringAc(MesinWmaLossless w, int panjang) {
        int orde = w.ordeAc;
        for (int c = 0; c < w.kanal; c++) {
            int[] lalu = w.nilaiLaluAc[c];
            for (int i = 0; i < orde; i++) {
                int pred = 0;
                for (int j = 0; j < orde; j++) {
                    if (i <= j)
                        pred += w.koefAc[j] * lalu[j - i];
                    else
                        pred += w.residu[c][i - j - 1]
                                * w.koefAc[j];
                }
                pred >>= w.skalaAc;
                w.residu[c][i] += pred;
            }
            for (int i = orde; i < panjang; i++) {
                int pred = 0;
                for (int j = 0; j < orde; j++)
                    pred += w.residu[c][i - j - 1] * w.koefAc[j];
                pred >>= w.skalaAc;
                w.residu[c][i] += pred;
            }
            for (int j = orde - 1; j >= 0; j--) {
                if (panjang <= j) lalu[j] = lalu[j - panjang];
                else lalu[j] = w.residu[c][panjang - j - 1];
            }
        }
    }
}
