package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Tabel frekuensi SBR tulisan sendiri dari kepala SBR:
 * master/tinggi/rendah/derau/limiter dan tambalan HF.
 * Penguraian ada di MesinSbr, sintesis di MesinSbrSintesis.
 */
final class MesinSbrTabelFrekuensi {
    private MesinSbrTabelFrekuensi() {}

    // ===== Tabel frekuensi =====

    static MesinSbr.Tabel buatTabel(int fs, MesinSbr.Kepala k) throws IOException {
        MesinSbr.Tabel t = new MesinSbr.Tabel();
        int temp = fs < 32000 ? 3000 : fs < 64000 ? 4000 : 5000;
        int startMin = (temp * 128 + fs / 2) / fs;
        int baris = fs <= 16000 ? 0 : fs <= 22050 ? 1
                : fs <= 24000 ? 2 : fs <= 32000 ? 3
                : fs <= 64000 ? 4 : 5;
        t.k0 = startMin + MesinSbrTabel.OFFSET[baris][k.startFreq];
        if (k.stopFreq < 14) {
            int stopMin = Math.min(64, (temp * 256 + fs / 2) / fs);
            int[] dk = lebarGeometris(stopMin, 64, 13);
            Arrays.sort(dk);
            t.k2 = stopMin;
            for (int i = 0; i < k.stopFreq; i++) t.k2 += dk[i];
        } else if (k.stopFreq == 14) {
            t.k2 = Math.min(64, 2 * t.k0);
        } else {
            t.k2 = Math.min(64, 3 * t.k0);
        }
        if (t.k0 < 1 || t.k2 <= t.k0 || t.k2 > 64)
            throw new IOException("Rentang SBR tidak sah: k0="
                    + t.k0 + " k2=" + t.k2);
        t.fMaster = buatMaster(t.k0, t.k2, k);
        if (k.xoverBand >= t.fMaster.length - 1)
            throw new IOException("bs_xover_band SBR di luar tabel");
        t.kx = t.fMaster[k.xoverBand];
        t.m = t.k2 - t.kx;
        t.nHigh = t.fMaster.length - 1 - k.xoverBand;
        t.fHigh = Arrays.copyOfRange(t.fMaster, k.xoverBand,
                t.fMaster.length);
        // Tabel rendah: tiap band kedua dari tabel tinggi.
        t.nLow = (t.nHigh + 1) / 2;
        t.fLow = new int[t.nLow + 1];
        for (int i = 0; i < t.nLow; i++) t.fLow[i] = t.fHigh[2 * i];
        t.fLow[t.nLow] = t.k2;
        // Band derau.
        if (k.noiseBands == 0) t.nQ = 1;
        else t.nQ = Math.max(1, (int) Math.round(
                k.noiseBands * log2((double) t.k2 / t.kx)));
        t.fNoise = turunkan(t.fLow, t.nQ);
        // Band limiter.
        if (k.limiterBands == 0) {
            t.fLim = new int[]{t.kx, t.k2};
        } else {
            double bpo = new double[]{1.327151742338568, 1.0,
                    0.769230769230769}[k.limiterBands - 1];
            int nLim = Math.max(1, (int) Math.round(
                    bpo * log2((double) t.k2 / t.kx)));
            t.fLim = turunkan(t.fLow, Math.min(nLim, t.nLow));
        }
        t.tambalan = buatTambalan(fs, t);
        return t;
    }

    private static int[] turunkan(int[] f, int n) {
        int[] hasil = new int[n + 1];
        int nF = f.length - 1;
        for (int i = 0; i < n; i++)
            hasil[i] = f[(int) Math.round((double) i * nF / n)];
        hasil[n] = f[nF];
        return hasil;
    }

    private static double log2(double v) {
        return Math.log(v) / Math.log(2);
    }

    /** Lebar band geometris dari awal ke akhir, n band. */
    private static int[] lebarGeometris(int awal, int akhir, int n) {
        int[] lebar = new int[n];
        double dasar = Math.pow((double) akhir / awal, 1.0 / n);
        double prod = awal;
        int sebelum = awal;
        for (int i = 0; i < n - 1; i++) {
            prod *= dasar;
            int kini = (int) Math.round(prod);
            lebar[i] = kini - sebelum;
            sebelum = kini;
        }
        lebar[n - 1] = akhir - sebelum;
        return lebar;
    }

    private static int[] buatMaster(int k0, int k2, MesinSbr.Kepala k)
            throws IOException {
        if (k.freqScale == 0) { // linear
            int dk = k.alterScale != 0 ? 1 : 2;
            int n = dk == 1 ? (((k2 - k0 + 2) >> 2) << 1)
                    : (((k2 - k0) >> 1) << 1);
            if (n < 1) throw new IOException("Tabel SBR linear kosong");
            int[] lebar = new int[n];
            Arrays.fill(lebar, dk);
            int beda = k2 - (k0 + n * dk);
            int i = beda < 0 ? 0 : n - 1;
            int langkah = beda < 0 ? 1 : -1;
            while (beda != 0) {
                lebar[i] -= langkah;
                i += langkah;
                beda += langkah;
            }
            return kumulatif(k0, lebar);
        }
        // Setengah band per oktaf; jumlah band master genap.
        int setengahBpo = new int[]{6, 5, 4}[k.freqScale - 1];
        if (1000 * k2 > 2245 * k0) { // dua wilayah
            int k1 = 2 * k0;
            int n0 = 2 * Math.max(1, (int) Math.round(
                    setengahBpo * log2((double) k1 / k0)));
            double warp = k.alterScale != 0 ? 1.3 : 1.0;
            int n1 = 2 * Math.max(1, (int) Math.round(
                    setengahBpo * log2((double) k2 / k1) / warp));
            int[] lebar0 = lebarGeometris(k0, k1, n0);
            Arrays.sort(lebar0);
            int[] lebar1 = lebarGeometris(k1, k2, n1);
            Arrays.sort(lebar1);
            // Lebar wilayah kedua tidak boleh lebih sempit dari
            // lebar terbesar wilayah pertama: geser selisihnya.
            if (lebar0[n0 - 1] > lebar1[0]) {
                int perlu = lebar0[n0 - 1] - lebar1[0];
                lebar1[0] += perlu;
                lebar1[n1 - 1] -= perlu;
            }
            int[] lebar = new int[n0 + n1];
            System.arraycopy(lebar0, 0, lebar, 0, n0);
            System.arraycopy(lebar1, 0, lebar, n0, n1);
            return kumulatif(k0, lebar);
        }
        int n = 2 * Math.max(1, (int) Math.round(
                setengahBpo * log2((double) k2 / k0)));
        int[] lebar = lebarGeometris(k0, k2, n);
        Arrays.sort(lebar);
        return kumulatif(k0, lebar);
    }

    private static int[] kumulatif(int awal, int[] lebar) {
        int[] f = new int[lebar.length + 1];
        f[0] = awal;
        for (int i = 0; i < lebar.length; i++)
            f[i + 1] = f[i] + lebar[i];
        return f;
    }

    /**
     * Tambalan HF: salin band rendah ke band tinggi mulai kx,
     * tambalan pertama berakhir di goalSb, berikutnya sampai k2;
     * sumber berakhir di k0 (dengan penyesuaian ganjil).
     */
    private static int[][] buatTambalan(int fs, MesinSbr.Tabel t) {
        java.util.List<int[]> daftar = new java.util.ArrayList<>();
        int goalSb = (int) Math.round(2048000.0 / fs);
        int usb = t.kx;
        int j = t.fMaster.length - 1;
        if (goalSb < t.kx + t.m) {
            j = 0;
            while (j < t.fMaster.length - 1
                    && t.fMaster[j] < goalSb) j++;
        }
        while (usb < t.k2) {
            int sb = Math.min(t.fMaster[j], t.k2);
            if (sb <= usb) sb = t.k2;
            int lebar = sb - usb;
            int ganjil = (sb - 2 + t.k0) & 1;
            int sumber = t.k0 - ganjil - lebar;
            if (sumber < 1) {
                sumber = 1;
                lebar = Math.min(lebar, t.k0 - 1);
                sb = usb + lebar;
            }
            if (lebar > 0)
                daftar.add(new int[]{usb, sumber, lebar});
            usb = sb;
            j = t.fMaster.length - 1;
            if (daftar.size() > 8) break;
        }
        // Tambalan terakhir terlalu sempit: gabung ke sebelumnya.
        if (daftar.size() > 1
                && daftar.get(daftar.size() - 1)[2] < 3) {
            int[] akhir = daftar.remove(daftar.size() - 1);
            int[] sebelum = daftar.get(daftar.size() - 1);
            sebelum[2] += akhir[2];
            sebelum[1] = Math.max(1, t.k0 - sebelum[2]);
        }
        return daftar.toArray(new int[0][]);
    }
}
