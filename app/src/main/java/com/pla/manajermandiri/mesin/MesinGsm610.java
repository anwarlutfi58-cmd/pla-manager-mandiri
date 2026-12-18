package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Dekoder GSM 06.10 (Full Rate, RPE-LTP) tulisan sendiri dari
 * spesifikasi ETSI EN 300 961: bingkai 20 ms = 160 sampel 8000 Hz.
 * Dua pengemasan didukung:
 * - mentah (.gsm): 33 byte/bingkai, 4 bit pertama 1101, parameter
 *   ditulis bit-tertinggi dulu;
 * - Microsoft (WAV format 0x0031): blok 65 byte = 2 bingkai,
 *   parameter ditulis bit-terendah dulu tanpa tanda 1101.
 * Perhitungan memakai rumus pecahan spesifikasi (LAR, interpolasi,
 * LTP, APCM terbalik, sintesis kisi, de-emphasis), bukan tabel
 * titik-tetap pustaka mana pun.
 */
final class MesinGsm610 {
    private MesinGsm610() {}

    // Tabel 3.1 ETSI: LARc = Nint{A*LAR + B}, nilai minimum LARc.
    private static final double[] A = {20, 20, 20, 20, 13.637, 15, 8.334, 8.824};
    private static final double[] B = {0, 0, 4, -5, 0.184, -3.5, -0.666, -2.235};
    private static final int[] MIN = {-32, -32, -16, -16, -8, -8, -4, -4};
    private static final int[] BIT_LAR = {6, 6, 5, 5, 4, 4, 3, 3};
    // Tabel 3.3 ETSI: tingkat kuantisasi gain LTP.
    private static final double[] QLB = {0.10, 0.35, 0.65, 1.00};

    /** Keadaan dekoder antar-bingkai. */
    static final class Keadaan {
        final double[] larLama = new double[8];
        final double[] riwayat = new double[120]; // residual dr' lama
        final double[] v = new double[9];         // memori sintesis
        double msr;                               // de-emphasis
    }

    /** Pembaca bit dua arah pengemasan. */
    private static final class BacaBit {
        private final byte[] b;
        private final int mulai;
        private final boolean lsbDulu;
        private int pos;
        BacaBit(byte[] b, int mulai, boolean lsbDulu) {
            this.b = b; this.mulai = mulai; this.lsbDulu = lsbDulu;
        }
        int ambil(int bit) {
            int nilai = 0;
            for (int i = 0; i < bit; i++) {
                int byteKe = mulai + (pos >> 3);
                int bitKe = lsbDulu ? (pos & 7) : 7 - (pos & 7);
                int satu = byteKe < b.length
                        ? (b[byteKe] >> bitKe) & 1 : 0;
                if (lsbDulu) nilai |= satu << i;
                else nilai = (nilai << 1) | satu;
                pos++;
            }
            return nilai;
        }
    }

    /** Dekode satu bingkai menjadi 160 sampel mono -1..1. */
    static void dekodeBingkai(Keadaan s, byte[] b, int mulai,
                              boolean lsbDulu, float[] keluar, int tulis) {
        BacaBit bit = new BacaBit(b, mulai, lsbDulu);
        if (!lsbDulu) bit.ambil(4); // tanda 1101 pengemasan mentah
        double[] lar = new double[8];
        for (int i = 0; i < 8; i++) {
            int larc = bit.ambil(BIT_LAR[i]) + MIN[i];
            lar[i] = (larc - B[i]) / A[i];
        }
        double[] wt = new double[160]; // residual jangka pendek dr'
        for (int j = 0; j < 4; j++) {
            int nc = bit.ambil(7);
            int bc = bit.ambil(2);
            int mc = bit.ambil(2);
            int xmaxc = bit.ambil(6);
            double[] er = new double[40];
            double xmax = xmaxDekode(xmaxc);
            for (int i = 0; i < 13; i++) {
                int xmc = bit.ambil(3);
                int pos = mc + 3 * i;
                // Tabel 3.6: tingkat ternormalisasi (2*xMc-7)/8.
                if (pos < 40) er[pos] = (2 * xmc - 7) / 8.0 * xmax;
            }
            int n = Math.max(40, Math.min(120, nc));
            double gain = QLB[bc];
            for (int k = 0; k < 40; k++) {
                int pos = j * 40 + k;
                double lama = pos - n < 0
                        ? s.riwayat[120 + pos - n] : wt[pos - n];
                wt[pos] = er[k] + gain * lama;
            }
        }
        // Riwayat digeser: 120 sampel terakhir dr' bingkai ini.
        double[] baru = new double[120];
        System.arraycopy(wt, 40, baru, 0, 120);
        System.arraycopy(baru, 0, s.riwayat, 0, 120);
        // Sintesis jangka pendek (kisi) + de-emphasis, skala x2
        // supaya amplitudo sama keluaran 16-bit lazim (13-bit << 3).
        for (int k = 0; k < 160; k++) {
            double[] r = koefisienRefleksi(s.larLama, lar, k);
            double sr = wt[k];
            for (int i = 1; i <= 8; i++) {
                int idx = 8 - i;
                sr = sr - r[idx] * s.v[idx];
                s.v[idx + 1] = s.v[idx] + r[idx] * sr;
            }
            s.v[0] = sr;
            s.msr = sr + (28180.0 / 32768.0) * s.msr;
            keluar[tulis + k] = MesinDekodePcm.jepit(
                    (float) (s.msr * 2.0 / 32768.0));
        }
        System.arraycopy(lar, 0, s.larLama, 0, 8);
    }

    /** Interpolasi LAR (tabel 3.2) lalu ubah ke koefisien refleksi. */
    private static double[] koefisienRefleksi(double[] lama,
                                              double[] kini, int k) {
        double bobotLama = k < 13 ? 0.75 : k < 27 ? 0.50 : k < 40 ? 0.25 : 0;
        double[] r = new double[8];
        for (int i = 0; i < 8; i++) {
            double lar = bobotLama * lama[i] + (1 - bobotLama) * kini[i];
            double a = Math.abs(lar);
            double nilai;
            if (a < 0.675) nilai = lar;
            else if (a < 1.225) nilai = Math.signum(lar) * (0.5 * a + 0.3375);
            else nilai = Math.signum(lar) * (0.125 * a + 0.796875);
            r[i] = Math.max(-0.999, Math.min(0.999, nilai));
        }
        return r;
    }

    /** Tabel 3.5 ETSI: xmaxc 6-bit -> xmax terdekode. */
    private static double xmaxDekode(int xmaxc) {
        int eksponen = xmaxc >> 3, mantissa = xmaxc & 7;
        if (eksponen == 0) return ((1 + mantissa) << 5) - 1;
        return ((9 + mantissa) << (eksponen + 4)) - 1;
    }

    /** Berkas .gsm mentah: bingkai 33 byte bertanda 1101. */
    static MesinDekodePcm.Hasil dekodeMentah(byte[] b) throws IOException {
        int bingkai = b.length / 33;
        if (bingkai == 0)
            throw new IOException("Berkas GSM terlalu kecil");
        // Bingkai terakhir boleh terpotong di berkas unduhan; yang
        // utuh saja didekode, sisanya dilaporkan lewat format.
        float[] mono = new float[bingkai * 160];
        Keadaan s = new Keadaan();
        for (int f = 0; f < bingkai; f++)
            dekodeBingkai(s, b, f * 33, false, mono, f * 160);
        return MesinDekodePcm.hasilStereo(mono, 1, 8000,
                "GSM 6.10 mentah", 0);
    }

    /**
     * Isi data WAV GSM 6.10 Microsoft (format 0x0031): blok
     * blockAlign byte berisi bingkai-bingkai bit-terendah-dulu
     * (lazim 65 byte = 2 bingkai = 320 sampel mono). Stereo
     * menyimpan blok kanal bergantian.
     */
    static float[] dekodeWavMs(byte[] b, int mulai, int panjang,
                               int kanal, int blockAlign)
            throws IOException {
        if (blockAlign < 33) blockAlign = 65;
        int bingkaiPerBlok = Math.max(1, blockAlign * 8 / 260);
        int blok = panjang / blockAlign;
        if (blok == 0) throw new IOException("Data WAV GSM kosong");
        int blokPerKanal = blok / Math.max(1, kanal);
        float[] antar = new float[blokPerKanal * bingkaiPerBlok * 160 * kanal];
        for (int c = 0; c < kanal; c++) {
            Keadaan s = new Keadaan();
            float[] mono = new float[blokPerKanal * bingkaiPerBlok * 160];
            for (int bl = 0; bl < blokPerKanal; bl++) {
                int dasar = mulai + (bl * kanal + c) * blockAlign;
                // Bingkai di dalam blok berurutan bit-nya; bingkai
                // kedua mulai pada bit 260, bukan byte baru.
                for (int f = 0; f < bingkaiPerBlok; f++)
                    dekodeBingkaiBit(s, b, dasar, f * 260,
                            mono, (bl * bingkaiPerBlok + f) * 160);
            }
            for (int i = 0; i < mono.length; i++)
                antar[i * kanal + c] = mono[i];
        }
        return antar;
    }

    /** Bingkai Microsoft yang mulai di tengah blok (bit 260). */
    private static void dekodeBingkaiBit(Keadaan s, byte[] b, int dasar,
                                         int bitMulai, float[] keluar,
                                         int tulis) {
        if (bitMulai == 0) {
            dekodeBingkai(s, b, dasar, true, keluar, tulis);
            return;
        }
        // Geser bitstream blok supaya bingkai ini mulai di byte 0.
        int byteGeser = bitMulai >> 3, sisaBit = bitMulai & 7;
        byte[] geser = new byte[40];
        for (int i = 0; i < geser.length; i++) {
            int p = dasar + byteGeser + i;
            int lo = p < b.length ? b[p] & 0xFF : 0;
            int hi = p + 1 < b.length ? b[p + 1] & 0xFF : 0;
            geser[i] = (byte) ((lo >> sisaBit) | (hi << (8 - sisaBit)));
        }
        dekodeBingkai(s, geser, 0, true, keluar, tulis);
    }
}
