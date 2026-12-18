package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Alokasi bit DTS dengan SEL Huffman di bawah maksimum:
 * struktur kode blok/Huffman per ABITS hasil probe dekoder
 * ffmpeg (simbol level bertanda, bit ekstra 2 per pasangan
 * kanal/ABITS ber-SEL di bawah maksimum sesudah bagian
 * SEL). Alokasi menilai opsi ABITS + geser indeks skala
 * karena geser positif membuat level kecil dan kode
 * Huffman hemat. Bukti harness ffmpeg: 384k 30,52 ke
 * 31,10 dB, 256k sinyal akor 34,10 ke 34,47 dB, 128k
 * tetap 10,89 dB.
 */
final class MesinDtsAlokasi {
    private MesinDtsAlokasi() {}

    static int[][] pilihSel(double[][][] sub, int[][][] abits,
                                    int[][][] idxUnit, int nSf,
                                    int perSf, int[] totalKeluar) {
        int[] maksSel = {0, 1, 3, 3, 3, 3, 7, 7, 7, 7, 7};
        int[][] sel = new int[2][11];
        for (int ch = 0; ch < 2; ch++)
            for (int ab = 1; ab <= 10; ab++) sel[ch][ab] = maksSel[ab];
        int total = 0;
        for (int ch = 0; ch < 2; ch++)
            for (int ab = 1; ab <= 20; ab++) {
                // Kumpulkan q semua unit kanal/ABITS ini.
                java.util.List<long[]> daftar =
                        new java.util.ArrayList<>();
                for (int sf = 0; sf < nSf; sf++)
                    for (int b = 0; b < 32; b++)
                        if (abits[sf][ch][b] == ab)
                            daftar.add(qUnit(sub[ch][b], sf * perSf,
                                    perSf, ab, idxUnit[sf][ch][b]));
                if (daftar.isEmpty()) continue;
                int bitMaks = daftar.size() * MesinDts.bitSampel(ab, perSf);
                int terbaik = bitMaks;
                int nSel = MesinDtsHuffman.jumlahSel(ab);
                for (int s = 0; s < nSel; s++) {
                    int bit = 0;
                    for (long[] q : daftar)
                        for (long v : q)
                            bit += MesinDtsHuffman.kode(ab, s,
                                    (int) v) & 31;
                    if (bit < terbaik) {
                        terbaik = bit;
                        sel[ch][ab] = s;
                    }
                }
                total += terbaik;
            }
        totalKeluar[0] = total;
        return sel;
    }


    /** Bit sampel unit menurut SEL tertentu (maks = blok/polos). */
    static int bitUnitSel(double[] nilai, int awal, int jumlah,
                                  int abits, int idxSkala, int sel) {
        int[] maksSel = {0, 1, 3, 3, 3, 3, 7, 7, 7, 7, 7};
        if (abits > 10 || sel >= maksSel[abits])
            return MesinDts.bitSampel(abits, jumlah);
        long[] q = qUnit(nilai, awal, jumlah, abits, idxSkala);
        int bit = 0;
        for (long v : q)
            bit += MesinDtsHuffman.kode(abits, sel, (int) v) & 31;
        return bit;
    }

    /** Alokasi ABITS serakah lompatan menurut galat per bit. */
    static int[][][] alokasi(double[][][][] galat,
                                     int[][][][] bitU, int anggaran,
                                     java.util.List<int[]> langkah) {
        int nSf = galat.length;
        int[][][] abits = new int[nSf][2][32];
        int terpakai = 0;
        langkah.clear();
        while (true) {
            double untungTerbaik = 0;
            int sfT = -1, chT = -1, bT = -1, biayaT = 0, baruT = 0;
            for (int sf = 0; sf < nSf; sf++)
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < 32; b++) {
                        int kini = abits[sf][ch][b];
                        for (int baru = kini + 1; baru <= 20; baru++) {
                            int biaya = bitU[sf][ch][b][baru]
                                    - (kini == 0 ? 0
                                            : bitU[sf][ch][b][kini])
                                    + (kini == 0 ? 7 : 0);
                            if (biaya <= 0
                                    || terpakai + biaya > anggaran)
                                continue;
                            double untung = (galat[sf][ch][b][kini]
                                    - galat[sf][ch][b][baru]) / biaya;
                            if (untung > untungTerbaik) {
                                untungTerbaik = untung;
                                sfT = sf; chT = ch; bT = b;
                                biayaT = biaya; baruT = baru;
                            }
                        }
                    }
            if (sfT < 0) break;
            langkah.add(new int[]{sfT, chT, bT,
                    abits[sfT][chT][bT], baruT});
            abits[sfT][chT][bT] = baruT;
            terpakai += biayaT;
        }
        return abits;
    }


    /** Galat kuantisasi unit pada indeks skala tertentu. */
    static double galatIdx(double[] nilai, int awal, int jumlah,
                                   int abits, int idxSkala) {
        long[] q = qUnit(nilai, awal, jumlah, abits, idxSkala);
        double langkah = MesinDts.langkah(abits, idxSkala);
        double galat = 0;
        for (int t = 0; t < jumlah; t++) {
            double selisih = nilai[awal + t] - q[t] * langkah;
            galat += selisih * selisih;
        }
        return galat / jumlah;
    }


    /**
     * Alokasi serakah lompatan atas opsi (ABITS, geser indeks):
     * tiap langkah memilih lompatan opsi dengan penurunan galat
     * per bit terbesar. Hasil opsi terpilih per unit (-1 = mati),
     * langkah dicatat untuk pengurungan bila kelebihan bit.
     */
    static int[][][] alokasiOpsi(double[][][] galat0,
            double[][][][] opsiGalat, int[][][][] opsiBit,
            int anggaran, java.util.List<int[]> langkah) {
        int nSf = galat0.length;
        int nOpsi = opsiGalat[0][0][0].length;
        int[][][] pilih = new int[nSf][2][32];
        for (int sf = 0; sf < nSf; sf++)
            for (int ch = 0; ch < 2; ch++)
                java.util.Arrays.fill(pilih[sf][ch], -1);
        langkah.clear();
        int terpakai = 0;
        while (true) {
            double untungTerbaik = 0;
            int sfT = -1, chT = -1, bT = -1, opsiT = -1, biayaT = 0;
            for (int sf = 0; sf < nSf; sf++)
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < 32; b++) {
                        int kini = pilih[sf][ch][b];
                        double galatKini = kini < 0
                                ? galat0[sf][ch][b]
                                : opsiGalat[sf][ch][b][kini];
                        int bitKini = kini < 0 ? 0
                                : opsiBit[sf][ch][b][kini] + 7;
                        for (int opsi = 0; opsi < nOpsi; opsi++) {
                            int biaya = opsiBit[sf][ch][b][opsi] + 7
                                    - bitKini;
                            if (biaya <= 0
                                    || terpakai + biaya > anggaran)
                                continue;
                            double turun = galatKini
                                    - opsiGalat[sf][ch][b][opsi];
                            if (turun <= 0) continue;
                            double untung = turun / biaya;
                            if (untung > untungTerbaik) {
                                untungTerbaik = untung;
                                sfT = sf; chT = ch; bT = b;
                                opsiT = opsi; biayaT = biaya;
                            }
                        }
                    }
            if (sfT < 0) break;
            langkah.add(new int[]{sfT, chT, bT, pilih[sfT][chT][bT]});
            pilih[sfT][chT][bT] = opsiT;
            terpakai += biayaT;
        }
        return pilih;
    }

    static double galatUnit(double[] nilai, int awal,
                                    int jumlah, int abits,
                                    int[] idxKeluar) {
        if (abits == 0) {
            double galat = 0;
            for (int t = 0; t < jumlah; t++)
                galat += nilai[awal + t] * nilai[awal + t];
            idxKeluar[0] = 0;
            return galat / jumlah;
        }
        double puncak = 0;
        for (int t = 0; t < jumlah; t++)
            puncak = Math.max(puncak, Math.abs(nilai[awal + t]));
        int dasar = MesinDts.indeksSkala(puncak, abits);
        long maks = MesinDts.qMaks(abits);
        long min = abits <= 7 ? -maks : -maks - 1;
        double galatTerbaik = Double.MAX_VALUE;
        int idxTerbaik = dasar;
        for (int idx = Math.max(0, dasar - 2);
             idx <= Math.min(120, dasar + 2); idx++) {
            double langkah = MesinDts.langkah(abits, idx);
            double galat = 0;
            for (int t = 0; t < jumlah; t++) {
                long q = Math.round(nilai[awal + t] / langkah);
                q = Math.max(min, Math.min(maks, q));
                double selisih = nilai[awal + t] - q * langkah;
                galat += selisih * selisih;
            }
            if (galat < galatTerbaik) {
                galatTerbaik = galat;
                idxTerbaik = idx;
            }
        }
        idxKeluar[0] = idxTerbaik;
        return galatTerbaik / jumlah;
    }


    /** q terkuantisasi satu unit untuk ABITS dan indeks skala. */
    static long[] qUnit(double[] nilai, int awal, int jumlah,
                                int abits, int idxSkala) {
        long maks = MesinDts.qMaks(abits);
        long min = abits <= 7 ? -maks : -maks - 1;
        double langkah = MesinDts.langkah(abits, idxSkala);
        long[] q = new long[jumlah];
        for (int t = 0; t < jumlah; t++) {
            q[t] = Math.round(nilai[awal + t] / langkah);
            q[t] = Math.max(min, Math.min(maks, q[t]));
        }
        return q;
    }

    /**
     * Bit sampel satu unit: terkecil antara kode blok/polos
     * (SEL maksimum) dan kode Huffman SEL terbaik untuk unit
     * ini saja. Pilihan SEL akhir bersifat global per kanal
     * dan ABITS, jadi biaya ini taksiran optimistis; kelebihan
     * bit sesudah pilihan global dibuang dengan mengurungkan
     * langkah alokasi terakhir.
     */
    static int bitUnit(double[] nilai, int awal, int jumlah,
                               int abits, int idxSkala) {
        int terbaik = MesinDts.bitSampel(abits, jumlah);
        int nSel = MesinDtsHuffman.jumlahSel(abits);
        if (nSel == 0) return terbaik;
        long[] q = qUnit(nilai, awal, jumlah, abits, idxSkala);
        for (int sel = 0; sel < nSel; sel++) {
            int bit = 0;
            for (long v : q)
                bit += MesinDtsHuffman.kode(abits, sel, (int) v) & 31;
            terbaik = Math.min(terbaik, bit);
        }
        return terbaik;
    }

    /**
     * Pilihan SEL global per kanal dan ABITS (1..10; nilai
     * maksimum berarti kode blok/polos) yang meminimalkan
     * total bit sampel frame ini, dan total bit sampelnya
     * ditulis ke totalKeluar[0] (tanpa bit skala/ekstra).
     */
}
