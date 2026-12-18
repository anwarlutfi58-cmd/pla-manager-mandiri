package com.pla.manajermandiri.mesin;

import java.util.HashMap;
import java.util.Map;

/**
 * Penyiapan dekoder WMA 1/2: pita eksponen/pita tinggi per
 * laju cuplik dan bitrate, keputusan pengkodean derau, dan
 * pemilihan tabel Huffman koefisien. Logika dekodenya di
 * MesinWma; konstanta formatnya di MesinWmaTabel*.
 */
final class MesinWmaSiap {
    private MesinWmaSiap() {}

    /** Pita eksponen, pita tinggi, dan keputusan derau per laju. */
    static void siapkanPita(MesinWma w, double bps) {
        w.pakaiDerau = true;
        double freqTinggi = w.fs * 0.5;
        int fs1 = w.fs;
        if (w.versi == 2) {
            if (fs1 >= 44100) fs1 = 44100;
            else if (fs1 >= 22050) fs1 = 22050;
            else if (fs1 >= 16000) fs1 = 16000;
            else if (fs1 >= 11025) fs1 = 11025;
            else if (fs1 >= 8000) fs1 = 8000;
        }
        double bps1 = w.kanal == 2 ? bps * 1.6 : bps;
        if (fs1 == 44100) {
            if (bps1 >= 0.61) w.pakaiDerau = false;
            else freqTinggi *= 0.4;
        } else if (fs1 == 22050) {
            if (bps1 >= 1.16) w.pakaiDerau = false;
            else if (bps1 >= 0.72) freqTinggi *= 0.7;
            else freqTinggi *= 0.6;
        } else if (fs1 == 16000) {
            freqTinggi *= bps > 0.5 ? 0.5 : 0.3;
        } else if (fs1 == 11025) {
            freqTinggi *= 0.7;
        } else if (fs1 == 8000) {
            if (bps <= 0.625) freqTinggi *= 0.5;
            else if (bps > 0.75) w.pakaiDerau = false;
            else freqTinggi *= 0.65;
        } else {
            if (bps >= 0.8) freqTinggi *= 0.75;
            else if (bps >= 0.6) freqTinggi *= 0.6;
            else freqTinggi *= 0.5;
        }
        w.koefMulai = w.versi == 1 ? 3 : 0;
        for (int k = 0; k < w.jumlahUkuranBlok; k++) {
            int panjang = w.frameLen >> k;
            if (w.versi == 1) {
                int lpos = 0, i = 0;
                for (; i < 25; i++) {
                    int pos = (panjang * 2
                            * MesinWmaTabel.FREQ_KRITIS[i]
                            + (w.fs >> 1)) / w.fs;
                    if (pos > panjang) pos = panjang;
                    w.pitaEksponen[k][i] = pos - lpos;
                    if (pos >= panjang) { i++; break; }
                    lpos = pos;
                }
                w.ukuranEksponen[k] = i;
            } else {
                int[][] tabel = null;
                int a = w.frameLenBits - 7 - k;
                if (a < 3) {
                    if (w.fs >= 44100) tabel = MesinWmaTabel.PITA_44100;
                    else if (w.fs >= 32000)
                        tabel = MesinWmaTabel.PITA_32000;
                    else if (w.fs >= 22050)
                        tabel = MesinWmaTabel.PITA_22050;
                }
                if (tabel != null) {
                    int n = tabel[a][0];
                    System.arraycopy(tabel[a], 1,
                            w.pitaEksponen[k], 0, n);
                    w.ukuranEksponen[k] = n;
                } else {
                    int j = 0, lpos = 0;
                    for (int i = 0; i < 25; i++) {
                        int pos = ((panjang * 2
                                * MesinWmaTabel.FREQ_KRITIS[i]
                                + (w.fs << 1)) / (4 * w.fs)) << 2;
                        if (pos > panjang) pos = panjang;
                        if (pos > lpos)
                            w.pitaEksponen[k][j++] = pos - lpos;
                        if (pos >= panjang) break;
                        lpos = pos;
                    }
                    w.ukuranEksponen[k] = j;
                }
            }
            w.koefAkhir[k] = (w.frameLen - w.frameLen * 9 / 100) >> k;
            w.awalPitaTinggi[k] = (int) (panjang * 2 * freqTinggi
                    / w.fs + 0.5);
            int j = 0, pos = 0;
            for (int i = 0; i < w.ukuranEksponen[k]; i++) {
                int awal = pos;
                pos += w.pitaEksponen[k][i];
                int akhir = pos;
                if (awal < w.awalPitaTinggi[k]) awal = w.awalPitaTinggi[k];
                if (akhir > w.koefAkhir[k]) akhir = w.koefAkhir[k];
                if (akhir > awal) w.pitaTinggi[k][j++] = akhir - awal;
            }
            w.ukuranTinggi[k] = j;
        }
    }

    static void siapkanTabelKoef(MesinWma w, double bps) {
        double bps1 = w.kanal == 2 ? bps * 1.6 : bps;
        int tabel = 2;
        if (w.fs >= 32000) {
            if (bps1 < 0.72) tabel = 0;
            else if (bps1 < 1.16) tabel = 1;
        }
        int[][][] semuaKode = {
                {MesinWmaTabelKoef1.KODE0, MesinWmaTabelKoef1.KODE1},
                {MesinWmaTabelKoef2.KODE2, MesinWmaTabelKoef2.KODE3},
                {MesinWmaTabelKoef3.KODE4, MesinWmaTabelKoef3.KODE5}};
        int[][][] semuaBit = {
                {MesinWmaTabelKoef1.BIT0, MesinWmaTabelKoef1.BIT1},
                {MesinWmaTabelKoef2.BIT2, MesinWmaTabelKoef2.BIT3},
                {MesinWmaTabelKoef3.BIT4, MesinWmaTabelKoef3.BIT5}};
        int[][][] semuaLevel = {
                {MesinWmaTabelKoef1.LEVEL0, MesinWmaTabelKoef1.LEVEL1},
                {MesinWmaTabelKoef2.LEVEL2, MesinWmaTabelKoef2.LEVEL3},
                {MesinWmaTabelKoef3.LEVEL4, MesinWmaTabelKoef3.LEVEL5}};
        @SuppressWarnings("unchecked")
        Map<Integer, Integer>[] peta = new Map[2];
        w.petaKoef = peta;
        w.tabelRun = new int[2][];
        w.tabelLevel = new float[2][];
        for (int t = 0; t < 2; t++) {
            w.petaKoef[t] = MesinAacBit.buatPeta(
                    semuaKode[tabel][t], semuaBit[tabel][t]);
            int n = semuaKode[tabel][t].length;
            w.tabelRun[t] = new int[n];
            w.tabelLevel[t] = new float[n];
            int i = 2, level = 1;
            for (int l : semuaLevel[tabel][t]) {
                for (int j = 0; j < l && i < n; j++, i++) {
                    w.tabelRun[t][i] = j;
                    w.tabelLevel[t][i] = level;
                }
                level++;
            }
        }
    }

}
