package com.pla.manajermandiri.mesin;

/**
 * Sintesis AAC tulisan sendiri: IMDCT berbasis FFT sendiri,
 * jendela sinus/Kaiser-Bessel, dan tumpang-tindih tambah.
 * Uraian kanal ada di MesinAacKanal, wadah di MesinAac.
 */
final class MesinAacSintesis {
    private MesinAacSintesis() {}

    /** Keadaan sintesis satu kanal keluaran. */
    static final class Keadaan {
        final float[] sebelumnya = new float[1024];
        int bentukSebelumnya;
        // Prediktor Main: 672 koefisien x {r0,r1,cor0,cor1,var0,var1}.
        final float[] prediktor = new float[672 * 6];
        boolean prediktorSiap;
        // Riwayat LTP 3072 sampel: keluaran dua bingkai lalu,
        // keluaran bingkai lalu, dan tumpang-tindih berikutnya.
        final float[] riwayatLtp = new float[3072];
    }

    /**
     * MDCT maju 2048 sampel berjendela -> 1024 koefisien, pasangan
     * IMDCT di bawah: X[k] = jumlah_n x[n] cos(pi/1024 (n+512,5)
     * (k+0,5)). Dipakai prediksi LTP; dihitung langsung dengan
     * rotasi kompleks berulang supaya tanpa tabel besar.
     */
    static float[] mdct(float[] x) {
        float[] keluar = new float[1024];
        for (int k = 0; k < 1024; k++) {
            double langkah = Math.PI / 1024 * (k + 0.5);
            double sudutAwal = langkah * 512.5;
            double cos = Math.cos(sudutAwal);
            double sin = Math.sin(sudutAwal);
            double cosLangkah = Math.cos(langkah);
            double sinLangkah = Math.sin(langkah);
            double jumlah = 0;
            for (int n = 0; n < 2048; n++) {
                jumlah += x[n] * cos;
                double berikut = cos * cosLangkah
                        - sin * sinLangkah;
                sin = sin * cosLangkah + cos * sinLangkah;
                cos = berikut;
            }
            keluar[k] = (float) jumlah;
        }
        return keluar;
    }

    // ===== Sintesis: IMDCT + jendela + tumpang-tindih =====

    static float[] sintesis(Keadaan keadaan,
                             MesinAacKanal.Kanal k) {
        float[] buf = new float[2048];
        int urutan = k.info.urutan;
        int bentuk = k.info.bentuk;
        if (urutan == 2) {
            for (int w = 0; w < 8; w++) {
                float[] koef = new float[128];
                System.arraycopy(k.spektrum, w * 128, koef, 0, 128);
                float[] x = imdct(koef);
                float[] jendelaAwal = jendela(128,
                        keadaan.bentukSebelumnya);
                float[] jendelaAkhir = jendela(128, bentuk);
                for (int i = 0; i < 128; i++) {
                    buf[448 + w * 128 + i] += x[i] * jendelaAwal[i];
                    buf[448 + w * 128 + 128 + i] += x[128 + i]
                            * jendelaAkhir[128 + i];
                }
            }
        } else {
            float[] x = imdct(k.spektrum);
            float[] jendela = new float[2048];
            if (urutan == 0) {
                float[] awal = jendela(1024,
                        keadaan.bentukSebelumnya);
                float[] akhir = jendela(1024, bentuk);
                System.arraycopy(awal, 0, jendela, 0, 1024);
                System.arraycopy(akhir, 1024, jendela, 1024, 1024);
            } else if (urutan == 1) { // mulai panjang
                float[] awal = jendela(1024,
                        keadaan.bentukSebelumnya);
                System.arraycopy(awal, 0, jendela, 0, 1024);
                java.util.Arrays.fill(jendela, 1024, 1472, 1f);
                float[] pendekAkhir = jendela(128, bentuk);
                System.arraycopy(pendekAkhir, 128, jendela, 1472,
                        128);
            } else { // berhenti panjang
                float[] pendekAwal = jendela(128,
                        keadaan.bentukSebelumnya);
                System.arraycopy(pendekAwal, 0, jendela, 448, 128);
                java.util.Arrays.fill(jendela, 576, 1024, 1f);
                float[] akhir = jendela(1024, bentuk);
                System.arraycopy(akhir, 1024, jendela, 1024, 1024);
            }
            for (int i = 0; i < 2048; i++) buf[i] = x[i] * jendela[i];
        }
        float[] keluar = new float[1024];
        for (int i = 0; i < 1024; i++)
            keluar[i] = keadaan.sebelumnya[i] + buf[i];
        System.arraycopy(buf, 1024, keadaan.sebelumnya, 0, 1024);
        keadaan.bentukSebelumnya = bentuk;
        MesinAacSsr.terapkan(keluar, k); // gain PQF SSR bila ada
        return keluar;
    }

    private static final java.util.Map<String, float[]> CACHE_JENDELA =
            new java.util.HashMap<>();

    /** Jendela sinus (bentuk 0) atau Kaiser-Bessel (bentuk 1). */
    static float[] jendela(int n, int bentuk) {
        String kunci = n + ":" + bentuk;
        float[] ada = CACHE_JENDELA.get(kunci);
        if (ada != null) return ada;
        float[] w = new float[2 * n];
        if (bentuk == 0) {
            for (int i = 0; i < 2 * n; i++)
                w[i] = (float) Math.sin(Math.PI / (2.0 * n)
                        * (i + 0.5));
        } else {
            double alfa = n > 128 ? 4.0 : 6.0;
            double[] f = new double[n + 1];
            for (int i = 0; i <= n; i++) {
                double t = 2.0 * i / n - 1;
                f[i] = besselI0(Math.PI * alfa
                        * Math.sqrt(Math.max(0, 1 - t * t)));
            }
            double total = 0;
            for (double v : f) total += v;
            double kumulatif = 0;
            for (int i = 0; i < n; i++) {
                kumulatif += f[i];
                w[i] = (float) Math.sqrt(kumulatif / total);
                w[2 * n - 1 - i] = w[i];
            }
        }
        CACHE_JENDELA.put(kunci, w);
        return w;
    }

    private static double besselI0(double x) {
        double jumlah = 1, suku = 1;
        for (int k = 1; k < 50; k++) {
            suku *= (x / 2) * (x / 2) / (k * k);
            jumlah += suku;
        }
        return jumlah;
    }

    /**
     * IMDCT N koefisien -> 2N sampel, skala 2/N, lewat dua FFT
     * kompleks ukuran 2N tulisan sendiri (DCT-IV dan DST-IV dari
     * koefisien bertanda selang-seling).
     */
    static float[] imdct(float[] koef) {
        int n = koef.length;
        double[] y = bagianNyata(koef, false);
        double[] z = bagianNyata(koef, true);
        float[] x = new float[2 * n];
        double skala = 2.0 / n;
        for (int i = 0; i < n / 2; i++)
            x[i] = (float) (y[n / 2 + i] * skala);
        for (int i = 0; i < n; i++)
            x[n / 2 + i] = (float) (-z[i] * skala);
        for (int i = 0; i < n / 2; i++)
            x[3 * n / 2 + i] = (float) (-y[i] * skala);
        return x;
    }

    /**
     * W[m] = jumlah_k X[k] exp(i pi/N (m+0,5)(k+0,5)); mengembalikan
     * bagian nyata W, atau bagian khayal W untuk X bertanda
     * selang-seling (untuk segmen tengah IMDCT).
     */
    private static double[] bagianNyata(float[] koef,
                                        boolean khayalBertanda) {
        int n = koef.length;
        double[] nyata = new double[2 * n];
        double[] khayal = new double[2 * n];
        for (int i = 0; i < n; i++) {
            double v = koef[i];
            if (khayalBertanda && (i & 1) != 0) v = -v;
            double sudut = Math.PI * i / (2.0 * n);
            nyata[i] = v * Math.cos(sudut);
            khayal[i] = v * Math.sin(sudut);
        }
        fft(nyata, khayal, true); // eksponen positif, tanpa skala
        double[] keluar = new double[n];
        for (int m = 0; m < n; m++) {
            double sudut = Math.PI * (2 * m + 1) / (4.0 * n);
            double cos = Math.cos(sudut), sin = Math.sin(sudut);
            double wr = nyata[m] * cos - khayal[m] * sin;
            double wi = nyata[m] * sin + khayal[m] * cos;
            keluar[m] = khayalBertanda ? wi : wr;
        }
        return keluar;
    }

    /** FFT radix-2 iteratif; positif = eksponen +i, tanpa skala. */
    private static void fft(double[] nyata, double[] khayal,
                            boolean positif) {
        int n = nyata.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = nyata[i]; nyata[i] = nyata[j]; nyata[j] = t;
                t = khayal[i]; khayal[i] = khayal[j]; khayal[j] = t;
            }
        }
        for (int panjang = 2; panjang <= n; panjang <<= 1) {
            double sudut = (positif ? 2 : -2) * Math.PI / panjang;
            double wr = Math.cos(sudut), wi = Math.sin(sudut);
            for (int i = 0; i < n; i += panjang) {
                double cwr = 1, cwi = 0;
                for (int j = 0; j < panjang / 2; j++) {
                    int a = i + j, b = i + j + panjang / 2;
                    double vr = nyata[b] * cwr - khayal[b] * cwi;
                    double vi = nyata[b] * cwi + khayal[b] * cwr;
                    nyata[b] = nyata[a] - vr;
                    khayal[b] = khayal[a] - vi;
                    nyata[a] += vr;
                    khayal[a] += vi;
                    double berikut = cwr * wr - cwi * wi;
                    cwi = cwr * wi + cwi * wr;
                    cwr = berikut;
                }
            }
        }
    }

}
