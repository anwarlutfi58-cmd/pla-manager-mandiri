package com.pla.manajermandiri.mesin;

/**
 * Prediktor dinamis ALAC orde tinggi dan entropi Golomb
 * adaptifnya, tulisan sendiri. Rumus dekoder terbukti probe
 * ffmpeg: sampel 0..orde adalah selisih berurutan, sesudahnya
 * ramalan = x[i-orde-1] + (jumlah koef[j]*(x[i-j-1] -
 * x[i-orde-1]) + 64) >> 7. Adaptasinya berjalan dari
 * koefisien terakhir ke pertama: koefisien bergeser sebesar
 * tanda(sisa galat)*tanda(selisihnya), lalu sisa galat
 * dikurangi (langkah+1)*((tanda*|selisih|)>>7) (geser
 * bertanda ini membuat ambang residual negatif selisih
 * satu per langkah dari residual positif, terukur probe)
 * ke arah nol dan
 * adaptasi berhenti begitu sisa galat mencapai atau
 * melewati nol (ambang ini terukur persis lewat probe
 * orde 2-5; residual nol tidak menggeser apa pun).
 * Koefisien
 * awal dipilih per kanal dari calon orde 1/2/4/8/16/24: orde
 * di atas 1 koefisiennya hasil kuadrat terkecil (persamaan
 * normal basis selisih terhadap x[i-orde-1]) atas paket itu
 * sendiri, lalu calon yang panjang entropi persisnya
 * (termasuk adaptasi) paling kecil yang dipakai, jadi tidak
 * pernah lebih besar dari jalur orde-1 lama.
 */
final class MesinAlacPrediktor extends MesinEksporBantu {
    private MesinAlacPrediktor() {}

    /** Hasil pilihan prediktor satu kanal. */
    static final class Hasil {
        int[] koef;
        long[] residual;
        long bit;
    }

    private static final int[] ORDE = {2, 4, 8, 16, 24};
    /** Calon koefisien awal orde-1 lama (skala 128). */
    private static final int[] CALON_KOEF = {64, 96, 128, 160,
            192, 224, 256};

    /** Residual prediktor dinamis untuk koefisien awal tertentu. */
    static long[] residual(long[] x, int[] koefAwal) {
        int orde = koefAwal.length;
        long[] res = new long[x.length];
        int[] koef = koefAwal.clone();
        for (int i = 0; i < x.length; i++) {
            long ramal;
            if (i == 0) ramal = 0;
            else if (i <= orde) ramal = x[i - 1];
            else {
                long dasar = x[i - orde - 1];
                long jumlah = 64;
                for (int j = 0; j < orde; j++)
                    jumlah += koef[j] * (x[i - j - 1] - dasar);
                ramal = dasar + (jumlah >> 7);
            }
            long r = x[i] - ramal;
            res[i] = r;
            if (i > orde && r != 0) {
                long dasar = x[i - orde - 1];
                long sisa = r;
                for (int langkah = 0; langkah < orde; langkah++) {
                    int j = orde - 1 - langkah;
                    long d = x[i - j - 1] - dasar;
                    int tanda = sisa > 0 ? 1 : -1;
                    if (d > 0) koef[j] += tanda;
                    else if (d < 0) koef[j] -= tanda;
                    sisa -= (langkah + 1L)
                            * ((tanda * Math.abs(d)) >> 7);
                    if (sisa == 0 || (sisa > 0) != (r > 0)) break;
                }
            }
        }
        return res;
    }

    /**
     * Koefisien kuadrat terkecil orde tertentu: meminimalkan
     * jumlah (x[i]-dasar - jumlah c[j]/128*(x[i-j-1]-dasar))^2
     * lewat persamaan normal berregularisasi kecil. Sinyal
     * diskala dulu agar kuadratnya tidak meluap double.
     */
    private static int[] koefKuadratTerkecil(long[] x, int orde) {
        double maks = 1;
        for (long v : x) maks = Math.max(maks, Math.abs((double) v));
        double[][] a = new double[orde][orde + 1];
        double[] d = new double[orde];
        for (int i = orde + 1; i < x.length; i++) {
            double dasar = x[i - orde - 1] / maks;
            for (int j = 0; j < orde; j++)
                d[j] = x[i - j - 1] / maks - dasar;
            double target = x[i] / maks - dasar;
            for (int j = 0; j < orde; j++) {
                for (int k = j; k < orde; k++)
                    a[j][k] += d[j] * d[k];
                a[j][orde] += d[j] * target;
            }
        }
        double jejak = 0;
        for (int j = 0; j < orde; j++) {
            jejak += a[j][j];
            for (int k = 0; k < j; k++) a[j][k] = a[k][j];
        }
        double ridge = jejak / orde * 1e-9 + 1e-12;
        for (int j = 0; j < orde; j++) a[j][j] += ridge;
        // Eliminasi Gauss dengan pivot parsial.
        for (int kolom = 0; kolom < orde; kolom++) {
            int pivot = kolom;
            for (int r = kolom + 1; r < orde; r++)
                if (Math.abs(a[r][kolom]) > Math.abs(a[pivot][kolom]))
                    pivot = r;
            if (Math.abs(a[pivot][kolom]) < 1e-15) continue;
            double[] tukar = a[kolom];
            a[kolom] = a[pivot];
            a[pivot] = tukar;
            for (int r = 0; r < orde; r++) {
                if (r == kolom) continue;
                double faktor = a[r][kolom] / a[kolom][kolom];
                for (int k = kolom; k <= orde; k++)
                    a[r][k] -= faktor * a[kolom][k];
            }
        }
        int[] koef = new int[orde];
        for (int j = 0; j < orde; j++) {
            double c = Math.abs(a[j][j]) < 1e-15 ? 0
                    : a[j][orde] / a[j][j] * 128;
            koef[j] = (int) Math.max(-512,
                    Math.min(512, Math.round(c)));
        }
        return koef;
    }

    /** Calon terbaik satu kanal menurut panjang entropi persis. */
    static Hasil pilih(long[] x, int bps) {
        Hasil terbaik = null;
        for (int c : CALON_KOEF)
            terbaik = coba(x, bps, new int[]{c}, terbaik);
        if (x.length >= 64)
            for (int orde : ORDE) {
                if (orde >= x.length) continue;
                terbaik = coba(x, bps,
                        koefKuadratTerkecil(x, orde), terbaik);
            }
        return terbaik;
    }

    private static Hasil coba(long[] x, int bps, int[] koef,
                              Hasil terbaik) {
        long[] res = residual(x, koef);
        // Kepala prediktor: 16 bit per koefisien ikut dihitung.
        long bit = entropi(null, res, bps) + 16L * koef.length;
        if (terbaik == null || bit < terbaik.bit) {
            Hasil h = new Hasil();
            h.koef = koef;
            h.residual = res;
            h.bit = bit;
            return h;
        }
        return terbaik;
    }

    /** Panjang bit satu nilai Golomb adaptif (tanpa menulis). */
    private static int panjangScalar(long v, int k, int bps) {
        long m = (1L << k) - 1;
        long p = v / m;
        if (p >= 9) return 9 + bps + 1;
        int panjang = (int) p + 1;
        if (k > 1) panjang += (k - 1) + (v % m == 0 ? 0 : 1);
        return panjang;
    }

    private static void tulisScalar(BitMsb w, long v, int k,
                                    int bps) {
        long m = (1L << k) - 1;
        long p = v / m;
        long r = v % m;
        if (p >= 9) {
            w.tulis(0x1FF, 9);
            w.tulis(v, bps + 1);
            return;
        }
        if (p > 0) w.tulis((1L << p) - 1, (int) p);
        w.tulis(0, 1);
        if (k > 1) {
            if (r == 0) w.tulis(0, k - 1);
            else {
                w.tulis((r + 1) / 2, k - 1);
                w.tulis((r - 1) & 1, 1);
            }
        }
    }

    /**
     * Entropi Golomb adaptif satu kanal. Bila w null hanya
     * menghitung panjang bitnya (untuk memilih calon terbaik).
     */
    static long entropi(BitMsb w, long[] res, int bps) {
        long total = 0;
        long riwayat = 10;          // mb baku ALAC
        int tanda = 0;              // sign modifier sesudah run nol
        int i = 0;
        while (i < res.length) {
            long r = res[i];
            long v = (r >= 0 ? 2 * r : -2 * r - 1) - tanda;
            // Nilai escape hanya muat bps+1 bit; calon prediktor
            // yang residualnya keluar rentang ini tidak sah.
            if (v < 0 || v >= (1L << (bps + 1)))
                return Long.MAX_VALUE / 4;
            int k = 63 - Long.numberOfLeadingZeros((riwayat >> 9) + 3);
            k = Math.max(1, Math.min(14, k)); // kb baku 14
            total += panjangScalar(v, k, bps);
            if (w != null) tulisScalar(w, v, k, bps);
            long vv = v + tanda;
            if (vv > 0xFFFF) riwayat = 0xFFFF;
            else riwayat += vv * 40 - ((riwayat * 40) >> 9); // pb 40
            tanda = 0;
            i++;
            if (riwayat < 128 && i < res.length) {
                int run = 0;
                while (i + run < res.length && res[i + run] == 0)
                    run++;
                total += 9 + 16;
                if (w != null) {
                    w.tulis(0x1FF, 9);
                    w.tulis(run, 16);
                }
                i += run;
                tanda = 1;
            }
        }
        return total;
    }
}
