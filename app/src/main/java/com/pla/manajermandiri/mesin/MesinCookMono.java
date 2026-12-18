package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Bagian mono Cook: envelope kuantisasi, kategorisasi bit,
 * vektor SQVH, dan dekuantisasi dengan dither. Keadaan bersama
 * (pembaca bit, peta Huffman, acak LFG) ada di MesinCook.
 */
final class MesinCookMono {
    private MesinCookMono() {}

    static void dekodeMono(MesinCook c, MesinCook.Subpaket s, float[] mlt)
            throws IOException {
        int[] kategoriIndeks = new int[128];
        int[] kategori = new int[128];
        int[] kuant = new int[102];
        bacaEnvelope(c, s, kuant);
        c.jumlahVektor = c.br.ambil(s.log2Vektor);
        kategorisasi(c, s, kuant, kategori, kategoriIndeks);
        for (int i = 0; i < c.jumlahVektor; i++) {
            int idx = kategoriIndeks[i];
            if (++kategori[idx] >= 9) --kategori[idx];
        }
        for (int i = 0; i < s.totalSubband; i++)
            if (kategori[i] > 7)
                throw new IOException("Kategori Cook rusak");
        bacaVektor(c, s, kategori, kuant, mlt);
    }

    private static void bacaEnvelope(MesinCook c, MesinCook.Subpaket s, int[] kuant)
            throws IOException {
        kuant[0] = c.br.ambil(6) - 6;
        for (int i = 1; i < s.totalSubband; i++) {
            int indeksVlc = i;
            if (i >= s.awalJs * 2) {
                indeksVlc -= s.awalJs;
            } else {
                indeksVlc /= 2;
                if (indeksVlc < 1) indeksVlc = 1;
            }
            if (indeksVlc > 13) indeksVlc = 13;
            int j = c.huffman(c.petaEnvelope.get(indeksVlc - 1));
            kuant[i] = kuant[i - 1] + j;
            if (kuant[i] > 63 || kuant[i] < -63)
                throw new IOException("Kuantisasi Cook di luar "
                        + "rentang");
        }
    }

    private static void kategorisasi(MesinCook c, MesinCook.Subpaket s, int[] kuant,
            int[] kategori, int[] kategoriIndeks) {
        int[] exp2 = new int[102];
        int[] exp1 = new int[102];
        int[] sementara = new int[256];
        int ukuranVektor = 1 << s.log2Vektor;
        int idx1 = ukuranVektor, idx2 = ukuranVektor;
        int bitSisa = c.bitPerSubpaket - c.br.p;
        if (bitSisa > c.sampelPerKanal)
            bitSisa = c.sampelPerKanal
                    + (bitSisa - c.sampelPerKanal) * 5 / 8;
        int bias = -32;
        for (int i = 32; i > 0; i /= 2) {
            int jumlahBit = 0;
            for (int j = 0; j < s.totalSubband; j++) {
                int expIdx = jepit3((i - kuant[j] + bias) / 2);
                jumlahBit += MesinCookTabel.BIT_KATEGORI[expIdx];
            }
            if (jumlahBit >= bitSisa - 32) bias += i;
        }
        int jumlahBit = 0;
        for (int i = 0; i < s.totalSubband; i++) {
            int expIdx = jepit3((bias - kuant[i]) / 2);
            jumlahBit += MesinCookTabel.BIT_KATEGORI[expIdx];
            exp1[i] = expIdx;
            exp2[i] = expIdx;
        }
        int tmpBias1 = jumlahBit, tmpBias2 = jumlahBit;
        for (int j = 1; j < ukuranVektor; j++) {
            if (tmpBias1 + tmpBias2 > 2 * bitSisa) {
                int maks = -999999, indeks = -1;
                for (int i = 0; i < s.totalSubband; i++) {
                    if (exp1[i] < 7) {
                        int v = -2 * exp1[i] - kuant[i] + bias;
                        if (v >= maks) { maks = v; indeks = i; }
                    }
                }
                if (indeks == -1) break;
                sementara[idx1++] = indeks;
                tmpBias1 -= MesinCookTabel.BIT_KATEGORI[exp1[indeks]]
                        - MesinCookTabel.BIT_KATEGORI[exp1[indeks] + 1];
                exp1[indeks]++;
            } else {
                int min = 999999, indeks = -1;
                for (int i = 0; i < s.totalSubband; i++) {
                    if (exp2[i] > 0) {
                        int v = -2 * exp2[i] - kuant[i] + bias;
                        if (v < min) { min = v; indeks = i; }
                    }
                }
                if (indeks == -1) break;
                sementara[--idx2] = indeks;
                tmpBias2 -= MesinCookTabel.BIT_KATEGORI[exp2[indeks]]
                        - MesinCookTabel.BIT_KATEGORI[exp2[indeks] - 1];
                exp2[indeks]--;
            }
        }
        for (int i = 0; i < s.totalSubband; i++)
            kategori[i] = exp2[i];
        for (int i = 0; i < ukuranVektor - 1; i++)
            kategoriIndeks[i] = sementara[idx2++];
    }

    private static int jepit3(int v) {
        return Math.max(0, Math.min(7, v));
    }

    private static void bacaVektor(MesinCook c, MesinCook.Subpaket s, int[] kategori, int[] kuant,
            float[] mlt) throws IOException {
        int[] indeksKoef = new int[20];
        int[] tandaKoef = new int[20];
        for (int band = 0; band < s.totalSubband; band++) {
            int indeks = kategori[band];
            if (indeks < 7) {
                if (bukaSqvh(c, s, indeks, indeksKoef, tandaKoef)) {
                    indeks = 7;
                    for (int j = 0; j < s.totalSubband; j++)
                        if (band + j < kategori.length)
                            kategori[band + j] = 7;
                }
            }
            if (indeks >= 7) {
                Arrays.fill(indeksKoef, 0);
                Arrays.fill(tandaKoef, 0);
            }
            dekuantisasi(c, indeks, kuant[band], indeksKoef, tandaKoef,
                    mlt, band * 20);
        }
    }

    private static boolean bukaSqvh(MesinCook c, MesinCook.Subpaket s, int kategori,
            int[] indeksKoef, int[] tandaKoef) throws IOException {
        int vd = MesinCookTabel.VD[kategori];
        boolean hasil = false;
        for (int i = 0; i < MesinCookTabel.VPR[kategori]; i++) {
            int vlc = c.huffman(c.petaVektor.get(kategori));
            if (c.bitPerSubpaket < c.br.p) {
                vlc = 0;
                hasil = true;
            }
            for (int j = vd - 1; j >= 0; j--) {
                int tmp = (int) ((vlc
                        * (long) MesinCookTabel.RADIX_BALIK[kategori])
                        / 0x100000);
                indeksKoef[vd * i + j] = vlc
                        - tmp * (MesinCookTabel.KMAKS[kategori] + 1);
                vlc = tmp;
            }
            for (int j = 0; j < vd; j++) {
                if (indeksKoef[i * vd + j] != 0) {
                    if (c.br.p < c.bitPerSubpaket) {
                        tandaKoef[i * vd + j] = c.br.ambil(1);
                    } else {
                        hasil = true;
                        tandaKoef[i * vd + j] = 0;
                    }
                } else {
                    tandaKoef[i * vd + j] = 0;
                }
            }
        }
        return hasil;
    }

    private static void dekuantisasi(MesinCook c, int indeks, int kuant, int[] indeksKoef,
            int[] tandaKoef, float[] mlt, int awal) {
        double skala = Math.pow(2, kuant / 2.0);
        for (int i = 0; i < 20; i++) {
            float f1;
            if (indeksKoef[i] != 0) {
                f1 = MesinCookTabel.SENTROID[indeks][indeksKoef[i]];
                if (tandaKoef[i] != 0) f1 = -f1;
            } else {
                f1 = MesinCookTabel.DITHER[indeks];
                if ((c.acakBerikut() & 0xFFFFFFFFL) < 0x80000000L)
                    f1 = -f1;
            }
            mlt[awal + i] = (float) (f1 * skala);
        }
    }

}
