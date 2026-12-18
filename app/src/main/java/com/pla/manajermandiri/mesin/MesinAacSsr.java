package com.pla.manajermandiri.mesin;

/**
 * Gain control AAC SSR tulisan sendiri: sinyal keluaran
 * IMDCT dipecah ke empat band PQF (FFT 1024, band
 * 0..127/128..255/256..383/384..511 bin), tiap band
 * 1..max_band dikalikan tangga gain kebalikan redaman
 * enkoder (alevcode/aloccode per jendela, interpolasi
 * linear level antar-titik ubah), lalu band dijumlahkan
 * lagi. Tanpa data gain, keluaran tidak diubah sama
 * sekali. Penguraian bitnya di MesinAacKanal.
 */
final class MesinAacSsr {
    private MesinAacSsr() {}

    /** Terapkan tangga gain SSR ke 1024 sampel keluaran. */
    static void terapkan(float[] keluar, MesinAacKanal.Kanal k) {
        if (k.gainSsr == null || keluar.length != 1024) return;
        double[][] band = pecahBand(keluar);
        for (int b = 1; b < 4; b++) {
            if (b - 1 >= k.gainSsr.length) break;
            double[] gain = tanggaGain(k, b - 1);
            if (gain == null) continue;
            for (int i = 0; i < 1024; i++) band[b][i] *= gain[i];
        }
        for (int i = 0; i < 1024; i++) {
            double jumlah = 0;
            for (int b = 0; b < 4; b++) jumlah += band[b][i];
            keluar[i] = (float) jumlah;
        }
    }

    /**
     * Tangga gain satu band PQF sebagai faktor per sampel:
     * level alevcode diinterpolasi linear antar posisi
     * aloccode, faktor = 2^(level/2) dibatasi 8x supaya
     * data rusak tidak meledakkan keluaran.
     */
    static double[] tanggaGain(MesinAacKanal.Kanal k, int band) {
        int[][] ubah = k.gainSsr[band]; // per jendela: {alev,aloc,...}
        int urutan = k.info.urutan;
        int[] batasSegmen = batasSegmen(urutan);
        double[] level = new double[1024];
        boolean ada = false;
        double levelAwal = 0;
        int posAwal = 0;
        for (int w = 0; w < ubah.length && w + 1 < batasSegmen.length;
                w++) {
            int segAwal = batasSegmen[w];
            int segPanjang = batasSegmen[w + 1] - segAwal;
            int bitAloc = bitAloc(urutan, w);
            for (int a = 0; a + 1 < ubah[w].length; a += 2) {
                int alev = ubah[w][a];
                int aloc = ubah[w][a + 1];
                int pos = segAwal + aloc * segPanjang
                        / (1 << bitAloc);
                pos = Math.max(0, Math.min(1023, pos));
                // Interpolasi level dari titik sebelumnya ke sini.
                for (int i = posAwal; i <= pos; i++) {
                    double pecahan = pos == posAwal ? 1
                            : (double) (i - posAwal) / (pos - posAwal);
                    level[i] = levelAwal
                            + (alev - levelAwal) * pecahan;
                }
                posAwal = pos;
                levelAwal = alev;
                ada = true;
            }
        }
        if (!ada) return null;
        double[] gain = new double[1024];
        for (int i = 0; i < 1024; i++) {
            double lv = i <= posAwal ? level[i] : levelAwal;
            gain[i] = Math.min(8.0, Math.pow(2.0, lv / 2.0));
        }
        return gain;
    }

    /** Batas segmen jendela gain dalam sampel penuh 1024. */
    private static int[] batasSegmen(int urutan) {
        switch (urutan) {
            case 1: return new int[]{0, 768, 1024}; // mulai
            case 3: return new int[]{0, 256, 1024}; // berhenti
            case 2: { // delapan jendela pendek
                int[] batas = new int[9];
                for (int i = 0; i < 9; i++) batas[i] = i * 128;
                return batas;
            }
            default: return new int[]{0, 1024}; // panjang
        }
    }

    /** Lebar bit aloccode per urutan jendela (sintaks GA). */
    static int bitAloc(int urutan, int jendela) {
        if (urutan == 0) return 5;
        if (urutan == 2) return 2;
        if (urutan == 1) return jendela == 0 ? 4 : 2;
        return jendela == 0 ? 4 : 5;
    }

    /** Pecah sinyal ke empat band PQF lewat FFT 1024. */
    private static double[][] pecahBand(float[] x) {
        double[] re = new double[1024], im = new double[1024];
        for (int i = 0; i < 1024; i++) re[i] = x[i];
        fft(re, im, false);
        double[][] band = new double[4][1024];
        for (int b = 0; b < 4; b++) {
            double[] br = new double[1024], bi = new double[1024];
            int awal = b * 128, akhir = awal + 128;
            for (int bin = awal; bin < akhir && bin < 512; bin++) {
                br[bin] = re[bin];
                bi[bin] = im[bin];
                if (bin > 0) {
                    br[1024 - bin] = re[1024 - bin];
                    bi[1024 - bin] = im[1024 - bin];
                }
            }
            if (b == 3) { // bin Nyquist masuk band tertinggi
                br[512] = re[512];
                bi[512] = im[512];
            }
            fft(br, bi, true);
            for (int i = 0; i < 1024; i++) band[b][i] = br[i] / 1024;
        }
        return band;
    }

    /** FFT radix-2 iteratif; balik=true eksponen positif. */
    private static void fft(double[] re, double[] im, boolean balik) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int panjang = 2; panjang <= n; panjang <<= 1) {
            double sudut = (balik ? 2 : -2) * Math.PI / panjang;
            double wr = Math.cos(sudut), wi = Math.sin(sudut);
            for (int i = 0; i < n; i += panjang) {
                double cwr = 1, cwi = 0;
                for (int j = 0; j < panjang / 2; j++) {
                    int a = i + j, b = i + j + panjang / 2;
                    double vr = re[b] * cwr - im[b] * cwi;
                    double vi = re[b] * cwi + im[b] * cwr;
                    re[b] = re[a] - vr;
                    im[b] = im[a] - vi;
                    re[a] += vr;
                    im[a] += vi;
                    double berikut = cwr * wr - cwi * wi;
                    cwi = cwr * wi + cwi * wr;
                    cwr = berikut;
                }
            }
        }
    }
}
