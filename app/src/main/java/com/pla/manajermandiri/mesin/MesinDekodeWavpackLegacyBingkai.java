package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Bingkai WavPack 3.x legacy: lossless fast/normal/high
 * dengan transformasi kanal menurut level, dan lossy/
 * hibrida dengan koreksi .wvc. Dipisah dari
 * MesinDekodeWavpackLegacy supaya tiap berkas pendek;
 * keadaan bersamanya di kelas itu.
 */
final class MesinDekodeWavpackLegacyBingkai {
    private MesinDekodeWavpackLegacyBingkai() {}

    static int[] bingkaiLossless(MesinDekodeWavpackLegacy.Keadaan k)
            throws IOException {
        int flags = k.flags;
        if ((flags & MesinWavpackLegacyKata.FAST) != 0) {
            if (k.kanal == 1) {
                k.sampel[0][1] += k.kata.kata3(0);
                k.sampel[0][0] += k.sampel[0][1];
                return MesinDekodeWavpackLegacy.selesaiLossless(k,
                        new int[]{k.sampel[0][0]}, false);
            }
            int baca = k.kata.kata3(0);
            int selisih = k.kata.kata3(1);
            int jumlah = (baca << 1) | (selisih & 1);
            k.sampel[0][1] += (jumlah + selisih) >> 1;
            k.sampel[1][1] += (jumlah - selisih) >> 1;
            k.sampel[0][0] += k.sampel[0][1];
            k.sampel[1][0] += k.sampel[1][1];
            return MesinDekodeWavpackLegacy.selesaiLossless(k, new int[]{k.sampel[0][0],
                    k.sampel[1][0]}, false);
        }
        if ((flags & MesinWavpackLegacyKata.HIGH) != 0) {
            int[] nilai = new int[2];
            if (k.kanal == 1) {
                nilai[0] = (flags
                        & MesinWavpackLegacyKata.NEW_HIGH) != 0
                        ? k.kata.kata1(0) : k.kata.kata1Lama(0);
            } else if ((flags & MesinWavpackLegacyKata.CROSS) != 0) {
                nilai[0] = k.kata.kata1(0);
                nilai[1] = k.kata.kata1(1);
            } else {
                nilai = ubahKanalHigh(k);
            }
            MesinDekodeWavpackLegacy.passLossless(k, nilai);
            if (k.kanal == 2
                    && (flags & MesinWavpackLegacyKata.JOINT) != 0) {
                int jumlah = (nilai[1] << 1) | (nilai[0] & 1);
                int selisih = nilai[0];
                nilai[1] = (jumlah - selisih) >> 1;
                nilai[0] = (jumlah + selisih) >> 1;
            }
            return MesinDekodeWavpackLegacy.selesaiLossless(k, nilai, false);
        }
        // Mode normal: kata3 + prediktor adaptif.
        if (k.kanal == 1) {
            int v = MesinDekodeWavpackLegacy.prediktorNormal(k, 0, k.kata.kata3(0));
            return MesinDekodeWavpackLegacy.selesaiLossless(k, new int[]{v}, false);
        }
        int baca = k.kata.kata3(0);
        int kiri, kanan, jumlah;
        if (k.level[0] <= k.level[2] && k.level[0] <= k.level[1]) {
            jumlah = (k.kata.kata3(1) << 1) | (baca & 1);
            kiri = (jumlah + baca) >> 1;
            kanan = (jumlah - baca) >> 1;
        } else if (k.level[1] <= k.level[2]) {
            kiri = k.kata.kata3(1);
            kanan = kiri - baca;
            jumlah = kiri + kanan;
        } else {
            kanan = k.kata.kata3(1);
            kiri = baca + kanan;
            jumlah = kanan + kiri;
        }
        perbaruiLevel(k, jumlah, kiri, kanan, kiri - kanan);
        return MesinDekodeWavpackLegacy.selesaiLossless(k, new int[]{
                MesinDekodeWavpackLegacy.prediktorNormal(k, 0, kiri),
                MesinDekodeWavpackLegacy.prediktorNormal(k, 1, kanan)}, false);
    }

    static void perbaruiLevel(MesinDekodeWavpackLegacy.Keadaan k, int jumlah,
            int kiri, int kanan, int selisih) {
        k.level[0] += -(k.level[0] >> 8) + Math.abs(jumlah >> 1);
        k.level[1] += -(k.level[1] >> 8) + Math.abs(kiri);
        k.level[2] += -(k.level[2] >> 8) + Math.abs(kanan);
        k.level[3] += -(k.level[3] >> 8) + Math.abs(selisih);
    }

    /** Transformasi kanal mode high tanpa cross-dekorelasi. */
    static int[] ubahKanalHigh(MesinDekodeWavpackLegacy.Keadaan k)
            throws IOException {
        int flags = k.flags;
        int kiri, kanan, jumlah, selisih;
        if ((flags & MesinWavpackLegacyKata.NEW_HIGH) != 0) {
            int baca = k.kata.kata1(0);
            int berikut = k.kata.kata1(1);
            if (k.level[2] > k.level[1]) {
                if (k.level[1] + k.level[2] < k.level[0] + k.level[3]
                        && k.level[2] < k.level[3]) {
                    kanan = baca;
                    kiri = berikut;
                    jumlah = kanan + kiri;
                    selisih = kiri - kanan;
                } else {
                    selisih = baca;
                    if (k.level[0] < k.level[1]) {
                        jumlah = (berikut << 1) | (selisih & 1);
                        kiri = (jumlah + selisih) >> 1;
                        kanan = (jumlah - selisih) >> 1;
                    } else {
                        kiri = berikut;
                        kanan = kiri - selisih;
                        jumlah = berikut + kanan;
                    }
                }
            } else {
                if (k.level[1] + k.level[2] < k.level[0] + k.level[3]
                        && k.level[1] < k.level[3]) {
                    kiri = baca;
                    kanan = berikut;
                    jumlah = kiri + kanan;
                    selisih = kiri - kanan;
                } else {
                    selisih = baca;
                    if (k.level[0] < k.level[2]) {
                        jumlah = (berikut << 1) | (selisih & 1);
                        kiri = (jumlah + selisih) >> 1;
                        kanan = (jumlah - selisih) >> 1;
                    } else {
                        kanan = berikut;
                        kiri = selisih + kanan;
                        jumlah = kiri + berikut;
                    }
                }
            }
        } else {
            int baca = k.kata.kata1Lama(0);
            int berikut = k.kata.kata1Lama(1);
            if (k.level[0] <= k.level[2]
                    && k.level[0] <= k.level[1]) {
                jumlah = (berikut << 1) | (baca & 1);
                kiri = (jumlah + baca) >> 1;
                kanan = (jumlah - baca) >> 1;
            } else if (k.level[1] <= k.level[2]) {
                kiri = berikut;
                kanan = kiri - baca;
                jumlah = berikut + kanan;
            } else {
                kanan = berikut;
                kiri = baca + kanan;
                jumlah = berikut + kiri;
            }
            selisih = kiri - kanan;
        }
        perbaruiLevel(k, jumlah, kiri, kanan, selisih);
        if ((flags & MesinWavpackLegacyKata.JOINT) != 0)
            return new int[]{selisih, jumlah >> 1};
        return new int[]{kiri, kanan};
    }

    static int terapkanBobot24(int bobot, int sampel) {
        return ((((sampel & 0xFFFF) * bobot) >> 7)
                + (((sampel & ~0xFFFF) >> 7) * bobot) + 1) >> 1;
    }

    static int[] bingkaiLossy(MesinDekodeWavpackLegacy.Keadaan k) throws IOException {
        int flags = k.flags;
        int[] nilai = new int[k.kanal];
        if ((flags & MesinWavpackLegacyKata.FAST) != 0) {
            for (int c = 0; c < k.kanal; c++) {
                k.sampel[c][1] += k.kata.kata3(c);
                k.sampel[c][0] += k.sampel[c][1];
                k.crc = k.crc * 3 + k.sampel[c][0];
                nilai[c] = MesinDekodeWavpackLegacy.jepit(k, k.sampel[c][0]) << k.shift;
            }
            return nilai;
        }
        if ((flags & (MesinWavpackLegacyKata.HIGH
                | MesinWavpackLegacyKata.NEW_HIGH)) != 0) {
            int[] koreksi = new int[2];
            for (int c = 0; c < k.kanal; c++) {
                if ((flags & MesinWavpackLegacyKata.NEW_HIGH) != 0) {
                    nilai[c] = k.kata.kata4(c);
                    koreksi[c] = k.kata.koreksiTerakhir;
                } else {
                    nilai[c] = k.kata.kata3(c);
                }
            }
            for (MesinDekodeWavpackLegacy.Pass p : k.pass) {
                if (p.istilah <= 0)
                    throw new IOException("Istilah silang WavPack "
                            + "legacy lossy tidak dikenal");
                int[] baru = new int[2];
                for (int c = 0; c < k.kanal; c++) {
                    int sam = p.riwayat[c][k.m];
                    baru[c] = terapkanBobot24(p.bobot[c], sam)
                            + nilai[c];
                    if (sam != 0 && nilai[c] != 0) {
                        if ((sam ^ nilai[c]) >= 0) {
                            if (p.bobot[c]++ == 256) p.bobot[c]--;
                        } else if (p.bobot[c]-- == k.minBobot) {
                            p.bobot[c]++;
                        }
                    }
                }
                for (int c = 0; c < k.kanal; c++) {
                    p.riwayat[c][(k.m + p.istilah) & 7] = baru[c];
                    nilai[c] = baru[c];
                }
            }
            k.m = (k.m + 1) & 7;
            boolean adaKoreksi = (flags
                    & MesinWavpackLegacyKata.WVC) != 0;
            if (adaKoreksi) {
                for (int c = 0; c < k.kanal; c++) {
                    if ((flags & MesinWavpackLegacyKata.SHAPE) != 0) {
                        nilai[c] += koreksi[c] + k.galat[c];
                        k.galat[c] = -koreksi[c];
                    } else {
                        nilai[c] += koreksi[c];
                    }
                }
            }
            if (k.kanal == 2
                    && (flags & MesinWavpackLegacyKata.JOINT) != 0) {
                int jumlah = (nilai[1] << 1) | (nilai[0] & 1);
                int selisih = nilai[0];
                nilai[1] = (jumlah - selisih) >> 1;
                nilai[0] = (jumlah + selisih) >> 1;
            }
            if (k.kanal == 1) k.crc = k.crc * 3 + nilai[0];
            else k.crc = k.crc * 9 + nilai[0] * 3 + nilai[1];
            int[] keluar = new int[k.kanal];
            for (int c = 0; c < k.kanal; c++)
                keluar[c] = (adaKoreksi ? nilai[c]
                        : MesinDekodeWavpackLegacy.jepit(k, nilai[c])) << k.shift;
            return keluar;
        }
        for (int c = 0; c < k.kanal; c++) {
            int v = MesinDekodeWavpackLegacy.prediktorNormal(k, c, k.kata.kata3(c));
            k.crc = k.crc * 3 + v;
            nilai[c] = MesinDekodeWavpackLegacy.jepit(k, v) << k.shift;
        }
        return nilai;
    }
}
