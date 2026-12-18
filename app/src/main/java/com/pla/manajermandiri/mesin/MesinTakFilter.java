package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Subbingkai dan dekorelasi kanal TAK tulisan sendiri:
 * filter LPC orde 4-256 dengan koefisien terkuantisasi
 * (transformasi Levinson dari koefisien pantulan), dan
 * mode dekorelasi 1-7 (kiri/samping, samping/kanan,
 * samping/tengah, faktor skala, dan filter silang).
 */
final class MesinTakFilter {
    private MesinTakFilter() {}

    private static final int[] UKURAN_PREDIKTOR = {
            4, 8, 12, 16, 24, 32, 48, 64, 80, 96, 128, 160,
            192, 224, 256, 0};

    private static int jepit13(int v) {
        return Math.max(-8192, Math.min(8191, v));
    }

    /** Hasil kali skalar 16-bit dengan saturasi pasangan. */
    private static int kaliSkalar(short[] a, int dasarA,
            short[] b, int orde) {
        int jumlah = 0;
        int i = 0;
        for (; i + 1 < orde; i += 2) {
            long pasangan = (long) a[dasarA + i] * b[i]
                    + (long) a[dasarA + i + 1] * b[i + 1];
            if (pasangan > Integer.MAX_VALUE)
                pasangan = Integer.MAX_VALUE;
            else if (pasangan < Integer.MIN_VALUE)
                pasangan = Integer.MIN_VALUE;
            jumlah += (int) pasangan;
        }
        if (i < orde) jumlah += a[dasarA + i] * b[i];
        return jumlah;
    }

    static void subbingkai(MesinDekodeTak.Keadaan k, int[] nilai,
            int dasar, int ukuran, int ukuranSebelum)
            throws IOException {
        MesinTakBit baca = k.baca;
        if (baca.bit() == 0) {
            MesinTakResidu.residu(k, nilai, dasar, ukuran);
            return;
        }
        int orde = UKURAN_PREDIKTOR[baca.bitInt(4)];
        if (orde == 0)
            throw new IOException("Orde filter TAK tidak dikenal");
        if (ukuranSebelum > 0 && baca.bit() != 0) {
            if (orde > ukuranSebelum)
                throw new IOException("Filter TAK melebihi "
                        + "subbingkai sebelumnya");
            dasar -= orde;
            ukuran += orde;
        } else {
            if (orde > ukuran)
                throw new IOException("Filter TAK melebihi "
                        + "subbingkai");
            int modeLpc = baca.bitInt(2);
            if (modeLpc > 2)
                throw new IOException("Mode LPC TAK rusak");
            MesinTakResidu.residu(k, nilai, dasar, orde);
            if (modeLpc != 0)
                MesinTakResidu.lpc(nilai, dasar, modeLpc, orde);
        }
        int dshift = baca.esc4();
        int size = baca.bit() + 6;
        int quant = 10;
        if (baca.bit() != 0) {
            quant -= baca.bitInt(3) + 1;
            if (quant < 3)
                throw new IOException("Kuantisasi filter TAK rusak");
        }
        int[] pred = k.prediktor;
        pred[0] = baca.bitTanda(10);
        pred[1] = baca.bitTanda(10);
        pred[2] = baca.bitTanda(size) * (1 << (10 - size));
        pred[3] = baca.bitTanda(size) * (1 << (10 - size));
        if (orde > 4) {
            int tmp = size - baca.bit();
            int x = tmp;
            for (int i = 4; i < orde; i++) {
                if ((i & 3) == 0) x = tmp - baca.bitInt(2);
                pred[i] = baca.bitTanda(x) * (1 << (10 - size));
            }
        }
        int[] tfilter = new int[256];
        tfilter[0] = pred[0] * 64;
        for (int i = 1; i < orde; i++) {
            for (int j = 0; j < (i + 1) / 2; j++) {
                int p1 = j;
                int p2 = i - 1 - j;
                int x = tfilter[p1]
                        + ((pred[i] * tfilter[p2] + 256) >> 9);
                tfilter[p2] += (pred[i] * tfilter[p1] + 256) >> 9;
                tfilter[p1] = x;
            }
            tfilter[i] = pred[i] * 64;
        }
        int x = 1 << (32 - (15 - quant));
        int y = 1 << ((15 - quant) - 1);
        for (int i = 0, j = orde - 1; i < orde / 2; i++, j--) {
            k.filter[j] = (short) (x
                    - ((tfilter[i] + y) >>> (15 - quant)));
            k.filter[i] = (short) (x
                    - ((tfilter[j] + y) >>> (15 - quant)));
        }
        MesinTakResidu.residu(k, nilai, dasar + orde, ukuran - orde);
        short[] residu = k.residu;
        for (int i = 0; i < orde; i++)
            residu[i] = (short) (nilai[dasar + i] >> dshift);
        int pos = dasar + orde;
        int sisa = ukuran - orde;
        int jendela = residu.length - orde;
        while (sisa > 0) {
            int tmp = Math.min(jendela, sisa);
            for (int i = 0; i < tmp; i++) {
                int v = 1 << (quant - 1);
                int utama = orde & -16;
                if (utama > 0)
                    v += kaliSkalar(residu, i, k.filter, utama);
                for (int j = utama; j < orde; j++)
                    v += residu[i + j] * k.filter[j];
                v = jepit13(v >> quant) * (1 << dshift) - nilai[pos];
                nilai[pos++] = v;
                residu[orde + i] = (short) (v >> dshift);
            }
            sisa -= tmp;
            if (sisa > 0)
                System.arraycopy(residu, jendela, residu, 0, orde);
        }
        if (baca.galat)
            throw new IOException("Aliran TAK terpotong");
    }

    /**
     * Dekorelasi pasangan kanal. panjang = sampelBingkai-1;
     * mode 1-5 bekerja dari sampel 0, mode 6-7 dari sampel 1.
     */
    static void dekorelasi(MesinDekodeTak.Keadaan k, int c1, int c2,
            int panjang) throws IOException {
        int dmode = k.dmode;
        int dasar = dmode > 5 ? 1 : 0;
        int len = panjang + (dmode < 6 ? 1 : 0);
        int[] p1 = k.terdekode[c1];
        int[] p2 = k.terdekode[c2];
        int bp1 = p1[dasar];
        int bp2 = p2[dasar];
        MesinTakBit baca = k.baca;
        switch (dmode) {
            case 0:
                break;
            case 1:
                for (int i = 0; i < len; i++)
                    p2[dasar + i] = p1[dasar + i] + p2[dasar + i];
                break;
            case 2:
                for (int i = 0; i < len; i++)
                    p1[dasar + i] = p2[dasar + i] - p1[dasar + i];
                break;
            case 3:
                for (int i = 0; i < len; i++) {
                    int a = p1[dasar + i] - (p2[dasar + i] >> 1);
                    p1[dasar + i] = a;
                    p2[dasar + i] = a + p2[dasar + i];
                }
                break;
            case 4: {
                int[] tp = p1; p1 = p2; p2 = tp;
                int tb = bp1; bp1 = bp2; bp2 = tb;
                // lanjut ke mode 5
            }
            case 5: {
                int dshift = baca.esc4();
                int dfactor = baca.bitTanda(10);
                for (int i = 0; i < len; i++) {
                    int b = ((dfactor * (p2[dasar + i] >> dshift)
                            + 128) >> 8) << dshift;
                    p1[dasar + i] = b - p1[dasar + i];
                }
                break;
            }
            case 6: {
                int[] tp = p1; p1 = p2; p2 = tp;
                // lanjut ke mode 7
            }
            case 7: {
                if (len < 256)
                    throw new IOException("Bingkai TAK terlalu "
                            + "pendek untuk dekorelasi filter");
                int dshift = baca.esc4();
                int orde = 8 << baca.bit();
                int dval1 = baca.bit();
                int dval2 = baca.bit();
                int codeSize = 14;
                for (int i = 0; i < orde; i++) {
                    if ((i & 3) == 0) codeSize = 14 - baca.bitInt(3);
                    k.filter[i] = (short) baca.bitTanda(codeSize);
                }
                int setengah = orde / 2;
                int len2 = len - (orde - 1);
                if (dval1 != 0) {
                    for (int i = 0; i < setengah; i++)
                        p1[dasar + i] += p2[dasar + i];
                }
                if (dval2 != 0) {
                    for (int i = len2 + setengah; i < len; i++)
                        p1[dasar + i] += p2[dasar + i];
                }
                short[] residu = k.residu;
                for (int i = 0; i < orde; i++)
                    residu[i] = (short) (p2[dasar + i] >> dshift);
                int posP2 = dasar + orde;
                int posP1 = dasar + setengah;
                int jendela = residu.length - orde;
                while (len2 > 0) {
                    int tmp = Math.min(len2, jendela);
                    for (int i = 0; i < tmp - (tmp == len2 ? 1 : 0);
                            i++) {
                        residu[orde + i] =
                                (short) (p2[posP2++] >> dshift);
                    }
                    for (int i = 0; i < tmp; i++) {
                        int v = 1 << 9;
                        if (orde == 16)
                            v += kaliSkalar(residu, i, k.filter, 16);
                        else
                            for (int j = 0; j < orde; j++)
                                v += residu[i + j] * k.filter[j];
                        v = jepit13(v >> 10) * (1 << dshift)
                                - p1[posP1];
                        p1[posP1++] = v;
                    }
                    len2 -= tmp;
                    System.arraycopy(residu, tmp, residu, 0, orde);
                }
                break;
            }
            default:
                throw new IOException("Mode dekorelasi TAK rusak");
        }
        if (dmode > 0 && dmode < 6) {
            p1[dasar] = bp1;
            p2[dasar] = bp2;
        }
        if (baca.galat)
            throw new IOException("Aliran TAK terpotong");
    }
}
