package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Residu TAK tulisan sendiri: kode amplitudo rendah
 * (tabel parameter xcodes format TAK: bit awal, escape,
 * skala, escape kedua, bias), segmen dengan mode yang
 * berubah perlahan, dan transformasi LPC mode 1-3 atas
 * koefisien/sampel. Nilai residu bertanda dipetakan dari
 * x tak bertanda: genap negatif, ganjil positif.
 */
final class MesinTakResidu {
    private MesinTakResidu() {}

    // {bitAwal, escape, skala, escapeKedua, bias}
    private static final int[][] XCODE = {
        {1, 0x0000001, 0x0000001, 0x0000003, 0x0000008},
        {2, 0x0000003, 0x0000001, 0x0000007, 0x0000006},
        {3, 0x0000005, 0x0000002, 0x000000E, 0x000000D},
        {3, 0x0000003, 0x0000003, 0x000000D, 0x0000018},
        {4, 0x000000B, 0x0000004, 0x000001C, 0x0000019},
        {4, 0x0000006, 0x0000006, 0x000001A, 0x0000030},
        {5, 0x0000016, 0x0000008, 0x0000038, 0x0000032},
        {5, 0x000000C, 0x000000C, 0x0000034, 0x0000060},
        {6, 0x000002C, 0x0000010, 0x0000070, 0x0000064},
        {6, 0x0000018, 0x0000018, 0x0000068, 0x00000C0},
        {7, 0x0000058, 0x0000020, 0x00000E0, 0x00000C8},
        {7, 0x0000030, 0x0000030, 0x00000D0, 0x0000180},
        {8, 0x00000B0, 0x0000040, 0x00001C0, 0x0000190},
        {8, 0x0000060, 0x0000060, 0x00001A0, 0x0000300},
        {9, 0x0000160, 0x0000080, 0x0000380, 0x0000320},
        {9, 0x00000C0, 0x00000C0, 0x0000340, 0x0000600},
        {10, 0x00002C0, 0x0000100, 0x0000700, 0x0000640},
        {10, 0x0000180, 0x0000180, 0x0000680, 0x0000C00},
        {11, 0x0000580, 0x0000200, 0x0000E00, 0x0000C80},
        {11, 0x0000300, 0x0000300, 0x0000D00, 0x0001800},
        {12, 0x0000B00, 0x0000400, 0x0001C00, 0x0001900},
        {12, 0x0000600, 0x0000600, 0x0001A00, 0x0003000},
        {13, 0x0001600, 0x0000800, 0x0003800, 0x0003200},
        {13, 0x0000C00, 0x0000C00, 0x0003400, 0x0006000},
        {14, 0x0002C00, 0x0001000, 0x0007000, 0x0006400},
        {14, 0x0001800, 0x0001800, 0x0006800, 0x000C000},
        {15, 0x0005800, 0x0002000, 0x000E000, 0x000C800},
        {15, 0x0003000, 0x0003000, 0x000D000, 0x0018000},
        {16, 0x000B000, 0x0004000, 0x001C000, 0x0019000},
        {16, 0x0006000, 0x0006000, 0x001A000, 0x0030000},
        {17, 0x0016000, 0x0008000, 0x0038000, 0x0032000},
        {17, 0x000C000, 0x000C000, 0x0034000, 0x0060000},
        {18, 0x002C000, 0x0010000, 0x0070000, 0x0064000},
        {18, 0x0018000, 0x0018000, 0x0068000, 0x00C0000},
        {19, 0x0058000, 0x0020000, 0x00E0000, 0x00C8000},
        {19, 0x0030000, 0x0030000, 0x00D0000, 0x0180000},
        {20, 0x00B0000, 0x0040000, 0x01C0000, 0x0190000},
        {20, 0x0060000, 0x0060000, 0x01A0000, 0x0300000},
        {21, 0x0160000, 0x0080000, 0x0380000, 0x0320000},
        {21, 0x00C0000, 0x00C0000, 0x0340000, 0x0600000},
        {22, 0x02C0000, 0x0100000, 0x0700000, 0x0640000},
        {22, 0x0180000, 0x0180000, 0x0680000, 0x0C00000},
        {23, 0x0580000, 0x0200000, 0x0E00000, 0x0C80000},
        {23, 0x0300000, 0x0300000, 0x0D00000, 0x1800000},
        {24, 0x0B00000, 0x0400000, 0x1C00000, 0x1900000},
        {24, 0x0600000, 0x0600000, 0x1A00000, 0x3000000},
        {25, 0x1600000, 0x0800000, 0x3800000, 0x3200000},
        {25, 0x0C00000, 0x0C00000, 0x3400000, 0x6000000},
        {26, 0x2C00000, 0x1000000, 0x7000000, 0x6400000},
        {26, 0x1800000, 0x1800000, 0x6800000, 0xC000000},
    };

    static void lpc(int[] nilai, int dasar, int mode, int panjang) {
        if (panjang < 2) return;
        if (mode == 1) {
            int a1 = nilai[dasar];
            int p = dasar + 1;
            for (int i = 0; i < (panjang - 1) / 2; i++) {
                nilai[p] += a1;
                nilai[p + 1] += nilai[p];
                a1 = nilai[p + 1];
                p += 2;
            }
            if (((panjang - 1) & 1) != 0) nilai[p] += a1;
        } else if (mode == 2) {
            int a1 = nilai[dasar + 1];
            int a2 = a1 + nilai[dasar];
            nilai[dasar + 1] = a2;
            if (panjang > 2) {
                int p = dasar + 2;
                for (int i = 0; i < (panjang - 2) / 2; i++) {
                    int a3 = nilai[p] + a1;
                    int a4 = a3 + a2;
                    nilai[p] = a4;
                    a1 = nilai[p + 1] + a3;
                    a2 = a1 + a4;
                    nilai[p + 1] = a2;
                    p += 2;
                }
                if ((panjang & 1) != 0) nilai[p] += a1 + a2;
            }
        } else if (mode == 3) {
            int a1 = nilai[dasar + 1];
            int a2 = a1 + nilai[dasar];
            nilai[dasar + 1] = a2;
            if (panjang > 2) {
                int a3 = nilai[dasar + 2];
                int a4 = a3 + a1;
                int a5 = a4 + a2;
                nilai[dasar + 2] = a5;
                for (int p = dasar + 3; p < dasar + panjang; p++) {
                    a3 += nilai[p];
                    a4 += a3;
                    a5 += a4;
                    nilai[p] = a5;
                }
            }
        }
    }

    private static void segmen(MesinDekodeTak.Keadaan k, int mode,
            int[] keluar, int dasar, int panjang) throws IOException {
        if (mode == 0) {
            java.util.Arrays.fill(keluar, dasar, dasar + panjang, 0);
            return;
        }
        if (mode < 0 || mode > XCODE.length)
            throw new IOException("Mode residu TAK tidak dikenal: "
                    + mode);
        int[] kode = XCODE[mode - 1];
        MesinTakBit baca = k.baca;
        for (int i = 0; i < panjang; i++) {
            long x = baca.bit(kode[0]);
            if (x >= kode[1] && baca.bit() != 0) {
                x |= 1L << kode[0];
                if (x >= kode[3]) {
                    int skala = baca.unary(9);
                    if (skala == 9) {
                        int bitSkala = baca.bitInt(3);
                        if (bitSkala > 0) {
                            if (bitSkala == 7) {
                                bitSkala += baca.bitInt(5);
                                if (bitSkala > 29)
                                    throw new IOException(
                                            "Skala residu TAK rusak");
                            }
                            skala = (int) baca.bit(bitSkala) + 1;
                            x += (long) kode[2] * skala;
                        }
                        x += kode[4];
                    } else {
                        x += (long) kode[2] * skala - kode[1];
                    }
                } else {
                    x -= kode[1];
                }
            }
            keluar[dasar + i] = (int) ((x >> 1) ^ -(x & 1));
        }
        if (baca.galat)
            throw new IOException("Aliran TAK terpotong");
    }

    static void residu(MesinDekodeTak.Keadaan k, int[] keluar,
            int dasar, int panjang) throws IOException {
        if (panjang > k.sampelBingkai)
            throw new IOException("Residu TAK melebihi bingkai");
        MesinTakBit baca = k.baca;
        if (baca.bit() != 0) {
            int wPanjang = panjang / k.uval;
            int sisa = panjang - wPanjang * k.uval;
            if (sisa < k.uval / 2) sisa += k.uval;
            else wPanjang++;
            if (wPanjang <= 1 || wPanjang > 128)
                throw new IOException("Segmen residu TAK rusak");
            int mode = baca.bitInt(6);
            k.modeKode[0] = mode;
            for (int i = 1; i < wPanjang; i++) {
                int c = baca.unary(6);
                switch (c) {
                    case 6:
                        mode = baca.bitInt(6);
                        break;
                    case 5: case 4: case 3: {
                        int tanda = baca.bit();
                        mode += (-tanda ^ (c - 1)) + tanda;
                        break;
                    }
                    case 2:
                        mode++;
                        break;
                    case 1:
                        mode--;
                        break;
                    default:
                        break;
                }
                k.modeKode[i] = mode;
            }
            int i = 0;
            int pos = dasar;
            while (i < wPanjang) {
                int len = 0;
                mode = k.modeKode[i];
                do {
                    len += i >= wPanjang - 1 ? sisa : k.uval;
                    i++;
                    if (i == wPanjang) break;
                } while (k.modeKode[i] == mode);
                segmen(k, mode, keluar, pos, len);
                pos += len;
            }
        } else {
            segmen(k, baca.bitInt(6), keluar, dasar, panjang);
        }
    }
}
