package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Dekoder DST (Direct Stream Transfer, DSD terkompresi di dalam
 * DFF) tulisan sendiri menurut sintaks ISO/IEC 14496-3 subbagian
 * 10: bingkai mentah tanpa kompresi, dan bingkai terkompresi
 * dengan peta unsur filter/probabilitas per kanal, tabel
 * koefisien filter dan probabilitas (tanpa kode atau berkode
 * prediktif Golomb bertanda), probabilitas setengah, dan
 * dekoder aritmetika adaptif yang memulihkan bit DSD dari
 * residu terhadap prediksi filter riwayat 128 bit. Segmentasi
 * ISO penuh: filter dan tabel probabilitas boleh bersegmentasi
 * sama atau terpisah, sama untuk semua kanal atau berbeda
 * antar-kanal, dengan pemetaan unsur per segmen.
 * Hasilnya byte DSD per kanal, bit urutan-tertinggi-dulu, untuk
 * didesimasi MesinDekodeDsd.
 */
final class MesinDst {
    private MesinDst() {}

    // Koefisien prediktor pengkodean tabel (fakta sintaks DST):
    // [metode][ketukan] untuk tabel filter dan probabilitas.
    private static final int[][] PRED_FILTER = {
            {-8}, {-16, 8}, {-9, -5, 6}};
    private static final int[][] PRED_PROB = {
            {-8}, {-16, 8}, {-24, 24, -8}};

    /** Pembaca bit urutan-tertinggi-dulu satu bingkai DST. */
    private static final class Bit {
        final byte[] b;
        int p;

        Bit(byte[] b) { this.b = b; }

        int ambil(int n) throws IOException {
            if (p + n > b.length * 8)
                throw new IOException("Bingkai DST terpotong");
            int v = 0;
            for (int i = 0; i < n; i++) {
                v = (v << 1) | ((b[p >> 3] >> (7 - (p & 7))) & 1);
                p++;
            }
            return v;
        }

        /** Baca bit dengan nol sesudah akhir bingkai (renorm
         * aritmetika memang membaca melewati akhir data). */
        int ambilNol(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                int bit = p < b.length * 8
                        ? (b[p >> 3] >> (7 - (p & 7))) & 1 : 0;
                v = (v << 1) | bit;
                p++;
            }
            return v;
        }

        int ambilBertanda(int n) throws IOException {
            int v = ambil(n);
            return v >= (1 << (n - 1)) ? v - (1 << n) : v;
        }
    }

    /** Tabel koefisien: panjang dan koefisien per unsur. */
    private static final class Tabel {
        int unsur = 1;
        final int[][] koef = new int[12][128];
        final int[] panjang = new int[12];
    }

    /**
     * Dekode satu bingkai DST menjadi byte DSD per kanal.
     * Sampel per bingkai = 588 x (fsDsd / 44100) bit, yaitu
     * 1/75 detik (DSD64: 37632 bit = 4704 byte per kanal).
     */
    static byte[][] dekodeBingkai(byte[] bingkai, int kanal, int fsDsd)
            throws IOException {
        if (kanal < 1 || kanal > 6)
            throw new IOException("DST dengan " + kanal
                    + " kanal tidak didukung");
        long sampel = 588L * fsDsd / 44100;
        if (sampel <= 0 || (sampel & 7) != 0 || sampel > 1 << 22)
            throw new IOException("Laju DSD DST tidak dikenal: "
                    + fsDsd);
        int bytePerKanal = (int) (sampel / 8);
        byte[][] keluar = new byte[kanal][bytePerKanal];
        if (bingkai.length <= 1)
            throw new IOException("Bingkai DST terlalu kecil");
        Bit br = new Bit(bingkai);
        if (br.ambil(1) == 0) {
            // Bingkai mentah: 1 bit cadangan + 6 bit nol, lalu
            // byte DSD kanal selang-seling apa adanya.
            br.ambil(1);
            if (br.ambil(6) != 0)
                throw new IOException("Kepala bingkai DST mentah "
                        + "tidak nol");
            int tersedia = Math.min(bingkai.length - 1,
                    bytePerKanal * kanal);
            for (int i = 0; i < tersedia; i++)
                keluar[i % kanal][i / kanal] = bingkai[1 + i];
            return keluar;
        }
        // Segmentasi ISO: sama/terpisah untuk filter dan tabel
        // probabilitas, sama/berbeda antar-kanal.
        boolean segmentasiSama = br.ambil(1) != 0;
        int[][] segFilter;
        int[][] segProb;
        if (segmentasiSama) {
            segFilter = bacaSegmentasi(br, kanal, bytePerKanal,
                    128, 4);
            segProb = segFilter;
        } else {
            segFilter = bacaSegmentasi(br, kanal, bytePerKanal,
                    128, 4);
            segProb = bacaSegmentasi(br, kanal, bytePerKanal,
                    4, 8);
        }
        boolean petaSama = br.ambil(1) != 0;
        Tabel filter = new Tabel();
        Tabel prob = new Tabel();
        int[][] petaFilter = bacaPeta(br, filter, segFilter);
        int[][] petaProb;
        if (petaSama) {
            prob.unsur = filter.unsur;
            petaProb = petaFilter;
        } else {
            petaProb = bacaPeta(br, prob, segProb);
        }
        boolean[] probSetengah = new boolean[kanal];
        for (int c = 0; c < kanal; c++)
            probSetengah[c] = br.ambil(1) != 0;
        bacaTabel(br, filter, PRED_FILTER, 7, 9, true, 0);
        bacaTabel(br, prob, PRED_PROB, 6, 7, false, 1);
        if (br.ambil(1) != 0)
            throw new IOException("Bit cadangan DST tidak nol");
        // Dekoder aritmetika: rentang a dan kode c 12 bit.
        int[] arit = {4095, br.ambilNol(12)};
        // Bit pertama khusus (dst_x_bit) dibaca dan dibuang.
        bacaArit(br, arit, probBitX(filter.koef[0][0]));
        // Riwayat 128 bit per kanal, awal pola 0xAA berulang;
        // bit 0 = sampel sebelumnya, bit k = k+1 sampel lalu.
        long[][] riwayat = new long[kanal][2];
        for (int c = 0; c < kanal; c++) {
            riwayat[c][0] = 0xAAAAAAAAAAAAAAAAL;
            riwayat[c][1] = 0xAAAAAAAAAAAAAAAAL;
        }
        int[] idxSegF = new int[kanal];
        int[] idxSegP = new int[kanal];
        int[] batasSegF = new int[kanal];
        int[] batasSegP = new int[kanal];
        for (int c = 0; c < kanal; c++) {
            batasSegF[c] = segFilter[c][0];
            batasSegP[c] = segProb[c][0];
        }
        for (long i = 0; i < sampel; i++) {
            int bytePos = (int) (i >> 3);
            for (int c = 0; c < kanal; c++) {
                while (bytePos >= batasSegF[c]
                        && idxSegF[c] + 1 < segFilter[c].length)
                    batasSegF[c] += segFilter[c][++idxSegF[c]];
                while (bytePos >= batasSegP[c]
                        && idxSegP[c] + 1 < segProb[c].length)
                    batasSegP[c] += segProb[c][++idxSegP[c]];
                int unsurF = petaFilter[c][idxSegF[c]];
                int prediksi = 0;
                int panjangF = filter.panjang[unsurF];
                for (int k = 0; k < panjangF; k++) {
                    int bit = (int) ((riwayat[c][k >> 6]
                            >> (k & 63)) & 1);
                    prediksi += (2 * bit - 1)
                            * filter.koef[unsurF][k];
                }
                int p;
                if (probSetengah[c] && i < filter.panjang[
                        petaFilter[c][0]]) {
                    p = 128;
                } else {
                    int unsurP = petaProb[c][idxSegP[c]];
                    int indeks = Math.min(Math.abs(prediksi) >> 3,
                            prob.panjang[unsurP] - 1);
                    p = prob.koef[unsurP][indeks];
                }
                int residu = bacaArit(br, arit, p);
                int v = ((prediksi < 0 ? 1 : 0) ^ residu) & 1;
                if (v != 0)
                    keluar[c][(int) (i >> 3)] |=
                            (byte) (1 << (7 - (i & 7)));
                riwayat[c][1] = (riwayat[c][1] << 1)
                        | (riwayat[c][0] >>> 63);
                riwayat[c][0] = (riwayat[c][0] << 1) | v;
            }
        }
        return keluar;
    }

    /** Probabilitas bit khusus pertama dari koefisien filter awal. */
    private static int probBitX(int koef) {
        int v = koef & 127;
        int balik = 0;
        for (int i = 0; i < 8; i++)
            balik = (balik << 1) | ((v >> i) & 1);
        return (balik >> 1) + 1;
    }

    /**
     * Satu simbol aritmetika: probabilitas residu 0 adalah
     * p/256 (p 1..128), residu 1 menempati bagian bawah rentang.
     */
    private static int bacaArit(Bit br, int[] arit, int p)
            throws IOException {
        int a = arit[0], c = arit[1];
        int k = (a >> 8) | ((a >> 7) & 1);
        int q = k * p;
        int aQ = a - q;
        int e = c < aQ ? 1 : 0;
        if (e != 0) {
            a = aQ;
        } else {
            a = q;
            c -= aQ;
        }
        if (a < 2048) {
            int n = 11 - (31 - Integer.numberOfLeadingZeros(a));
            a <<= n;
            c = (c << n) | br.ambilNol(n);
        }
        arit[0] = a;
        arit[1] = c;
        return e;
    }

    /**
     * Segmentasi satu alokasi (Segment_Alloc ISO): sama untuk
     * semua kanal atau per kanal; tiap kanal daftar panjang
     * segmen dalam byte yang jumlahnya panjang bingkai.
     * Resolusi 13 bit dibaca sekali pada kanal pertama yang
     * bersegmen lebih dari satu; panjang terskala dibaca dengan
     * lebar bit menurut rentang yang tersisa.
     */
    private static int[][] bacaSegmentasi(Bit br, int kanal,
            int bytePerKanal, int minSeg, int maksSeg)
            throws IOException {
        boolean samaSemua = br.ambil(1) != 0;
        int dibaca = samaSemua ? 1 : kanal;
        int[][] hasil = new int[kanal][];
        int resolusi = -1;
        for (int c = 0; c < dibaca; c++) {
            java.util.List<Integer> panjang =
                    new java.util.ArrayList<>();
            int mulai = 0;
            while (br.ambil(1) == 0) {
                if (panjang.size() + 1 >= maksSeg)
                    throw new IOException("Segmen DST terlalu "
                            + "banyak");
                if (resolusi < 0) {
                    resolusi = br.ambil(13);
                    if (resolusi < 1
                            || resolusi > bytePerKanal - minSeg)
                        throw new IOException("Resolusi "
                                + "segmentasi DST tidak sah");
                }
                int rentang = (bytePerKanal - mulai - minSeg)
                        / resolusi;
                if (rentang < 1)
                    throw new IOException("Segmentasi DST "
                            + "melewati bingkai");
                int bit = 32 - Integer.numberOfLeadingZeros(
                        rentang);
                int len = resolusi * br.ambil(bit);
                if (len < minSeg || mulai + len >= bytePerKanal)
                    throw new IOException("Panjang segmen DST "
                            + "tidak sah");
                panjang.add(len);
                mulai += len;
            }
            panjang.add(bytePerKanal - mulai);
            hasil[c] = new int[panjang.size()];
            for (int i = 0; i < panjang.size(); i++)
                hasil[c][i] = panjang.get(i);
        }
        for (int c = dibaca; c < kanal; c++) hasil[c] = hasil[0];
        return hasil;
    }

    /**
     * Pemetaan unsur tabel per kanal per segmen (Maps ISO):
     * sama untuk semua kanal atau per kanal; unsur pertama
     * selalu 0 tanpa bit, unsur baru bernomor berikutnya,
     * lebar bit tumbuh mengikuti jumlah unsur yang sudah ada.
     */
    private static int[][] bacaPeta(Bit br, Tabel tabel,
            int[][] segmen) throws IOException {
        int kanal = segmen.length;
        boolean samaSemua = br.ambil(1) != 0;
        int dibaca = samaSemua ? 1 : kanal;
        int[][] peta = new int[kanal][];
        int unsur = 0;
        for (int c = 0; c < dibaca; c++) {
            peta[c] = new int[segmen[c].length];
            for (int s = 0; s < segmen[c].length; s++) {
                int bit = unsur == 0 ? 0
                        : 32 - Integer.numberOfLeadingZeros(unsur);
                int v = bit == 0 ? 0 : br.ambil(bit);
                if (v == unsur) {
                    unsur++;
                    if (unsur > 12)
                        throw new IOException("Unsur tabel DST "
                                + "terlalu banyak");
                } else if (v > unsur) {
                    throw new IOException("Peta unsur DST "
                            + "tidak sah");
                }
                peta[c][s] = v;
            }
        }
        if (samaSemua)
            for (int c = 1; c < kanal; c++) {
                if (segmen[c].length != segmen[0].length)
                    throw new IOException("Peta DST sama untuk "
                            + "semua kanal tetapi jumlah segmen "
                            + "berbeda");
                peta[c] = peta[0];
            }
        tabel.unsur = unsur;
        return peta;
    }

    /**
     * Tabel koefisien: panjang-1, lalu tanpa kode (koefisien
     * mentah) atau berkode (metode prediktor 0-2, koefisien awal
     * mentah, ukuran LSB Golomb, sisa Golomb bertanda yang
     * dikoreksi prediksi dari koefisien sebelumnya).
     */
    private static void bacaTabel(Bit br, Tabel tabel, int[][] pred,
                                  int bitPanjang, int bitKoef,
                                  boolean bertanda, int geser)
            throws IOException {
        for (int u = 0; u < tabel.unsur; u++) {
            int panjang = br.ambil(bitPanjang) + 1;
            tabel.panjang[u] = panjang;
            if (!bertanda && panjang == 1) {
                tabel.koef[u][0] = 128;
                continue;
            }
            if (br.ambil(1) == 0) {
                for (int j = 0; j < panjang; j++)
                    tabel.koef[u][j] = (bertanda
                            ? br.ambilBertanda(bitKoef)
                            : br.ambil(bitKoef)) + geser;
                continue;
            }
            int metode = br.ambil(2);
            if (metode == 3)
                throw new IOException("Metode pengkodean tabel DST "
                        + "tidak dikenal");
            for (int j = 0; j <= metode; j++)
                tabel.koef[u][j] = (bertanda
                        ? br.ambilBertanda(bitKoef)
                        : br.ambil(bitKoef)) + geser;
            int lsb = br.ambil(3);
            for (int j = metode + 1; j < panjang; j++) {
                int x = 0;
                for (int k = 0; k <= metode; k++)
                    x += pred[metode][k] * tabel.koef[u][j - k - 1];
                int c = golombBertanda(br, lsb);
                if (x >= 0) c -= (x + 4) / 8;
                else c += (-x + 3) / 8;
                if (!bertanda && (c < geser
                        || c >= geser + (1 << bitKoef)))
                    throw new IOException("Koefisien probabilitas "
                            + "DST di luar rentang");
                tabel.koef[u][j] = c;
            }
        }
    }

    /** Golomb-Rice bertanda: unary nol, sufiks, bit tanda. */
    private static int golombBertanda(Bit br, int k)
            throws IOException {
        int i = 0;
        while (br.ambil(1) == 0) {
            if (++i > 4096)
                throw new IOException("Kode Golomb DST terlalu "
                        + "panjang");
        }
        int v = (i << k) | (k > 0 ? br.ambil(k) : 0);
        if (v != 0 && br.ambil(1) != 0) v = -v;
        return v;
    }
}
