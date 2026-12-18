package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Penguraian kepala filter dan residu WMA Lossless
 * tulisan sendiri: saring AC, MCLMS, CDLMS, residu Rice
 * adaptif rata-rata bergerak. Keadaan di MesinWmaLossless.
 */
final class MesinWmaLosslessUrai {
    private MesinWmaLosslessUrai() {}

    static void uraiSaringAc(MesinWmaLossless w, MesinWmaPro.Bit br) {
        w.ordeAc = br.ambil(4) + 1;
        w.skalaAc = br.ambil(4);
        for (int i = 0; i < w.ordeAc; i++)
            w.koefAc[i] = (short) (br.ambil(w.skalaAc) + 1);
    }

    static void uraiMclms(MesinWmaLossless w, MesinWmaPro.Bit br) {
        w.ordeMclms = (br.ambil(4) + 1) * 2;
        w.skalaMclms = br.ambil(4);
        if (br.ambil(1) != 0) {
            int bitKoef = MesinWma.log2(w.skalaMclms + 1);
            if ((1 << bitKoef) < w.skalaMclms + 1) bitKoef++;
            int bitKirim = br.ambil(bitKoef) + 2;
            for (int i = 0; i < w.ordeMclms * w.kanal * w.kanal; i++)
                w.koefMclms[i] = (short) br.ambil(bitKirim);
            for (int i = 0; i < w.kanal; i++)
                for (int c = 0; c < i; c++)
                    w.koefMclmsKini[i * w.kanal + c] =
                            (short) br.ambil(bitKirim);
        }
    }

    static void uraiCdlms(MesinWmaLossless w, MesinWmaPro.Bit br)
            throws IOException {
        boolean kirimKoef = br.ambil(1) != 0;
        for (int c = 0; c < w.kanal; c++) {
            w.ttlCdlms[c] = br.ambil(3) + 1;
            for (int i = 0; i < w.ttlCdlms[c]; i++) {
                w.ordeCdlms[c][i] = (br.ambil(7) + 1) * 8;
                if (w.ordeCdlms[c][i] > 256) {
                    w.ordeCdlms[0][0] = 0;
                    throw new IOException("Orde CDLMS WMA "
                            + "Lossless terlalu besar");
                }
            }
            for (int i = 0; i < w.ttlCdlms[c]; i++)
                w.skalaCdlms[c][i] = br.ambil(4);
            if (kirimKoef) {
                for (int i = 0; i < w.ttlCdlms[c]; i++) {
                    int bit = MesinWma.log2(w.ordeCdlms[c][i]);
                    if ((1 << bit) < w.ordeCdlms[c][i]) bit++;
                    int koefKirim = br.ambil(bit) + 1;
                    bit = MesinWma.log2(w.skalaCdlms[c][i] + 1);
                    if ((1 << bit) < w.skalaCdlms[c][i] + 1) bit++;
                    int bitKirim = br.ambil(bit) + 2;
                    int geserKiri = 32 - bitKirim;
                    int geserKanan = 32 - w.skalaCdlms[c][i] - 2;
                    for (int j = 0; j < koefKirim; j++)
                        w.koefCdlms[c][i][j] = (short)
                                ((br.ambil(bitKirim) << geserKiri)
                                        >> geserKanan);
                }
            }
        }
    }

    static void uraiResidu(MesinWmaLossless w, MesinWmaPro.Bit br, int ch,
            int panjang) throws IOException {
        w.transien[ch] = br.ambil(1);
        if (w.transien[ch] != 0) {
            w.posisiTransien[ch] = br.ambil(
                    MesinWma.log2(panjang));
            if (w.posisiTransien[ch] != 0) w.transien[ch] = 0;
            w.penghitungTransien[ch] = Math.max(
                    w.penghitungTransien[ch],
                    w.sampelPerBingkai / 2);
        } else if (w.penghitungTransien[ch] != 0) {
            w.transien[ch] = 1;
        }
        int i = 0;
        if (w.ubinCari) {
            int rata = br.ambil(w.bitPerSampel);
            w.jumlahRata[ch] = rata << (w.skalaRataBergerak + 1);
            w.residu[ch][0] = br.ambilTanda(w.bitPerSampel
                    + (w.dekorelasiAntar ? 1 : 0));
            i++;
        }
        for (; i < panjang; i++) {
            long quo = 0;
            while (br.ambil(1) != 0) {
                quo++;
                if (br.sisa() <= 0)
                    throw new IOException("Residu WMA Lossless "
                            + "terpotong");
            }
            if (quo >= 32)
                quo += br.ambilPanjang(br.ambil(5) + 1);
            int rata = (w.jumlahRata[ch]
                    + (1 << w.skalaRataBergerak))
                    >> (w.skalaRataBergerak + 1);
            long sisa;
            if (rata <= 1) {
                sisa = quo;
            } else {
                int bitSisa = 32 - Integer.numberOfLeadingZeros(
                        rata - 1);
                sisa = (quo << bitSisa)
                        + br.ambilPanjang(bitSisa);
            }
            w.jumlahRata[ch] = (int) (sisa + w.jumlahRata[ch]
                    - (w.jumlahRata[ch] >> w.skalaRataBergerak));
            w.residu[ch][i] = (int) ((sisa >> 1)
                    ^ -(sisa & 1));
        }
    }
}
