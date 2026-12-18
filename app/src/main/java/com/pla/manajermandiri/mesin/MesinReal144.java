package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Dekoder RealAudio 1.0 (14.4K, fourcc lpcJ) tulisan sendiri:
 * bingkai 20 byte menjadi 160 sampel mono 8000 Hz. Koefisien
 * refleksi LPC orde 10 dari codebook, energi, interpolasi
 * koefisien antar-subblok, eksitasi codebook adaptif + dua
 * codebook tetap dengan gain, lalu saringan sintesis LPC.
 * Semua hitungan bilangan bulat persis seperti formatnya
 * (termasuk luapan 32-bit), agar bunyinya sama dengan dekoder
 * acuan. Tabel konstanta di MesinReal144Tabel/Cb1/Cb2.
 */
final class MesinReal144 {
    private MesinReal144() {}

    private static final int[] UKURAN_REFL =
            {6, 5, 5, 4, 4, 3, 3, 3, 3, 2};
    private static final int[][] CB_REFL = {
        {-4041, -4018, -3998, -3977, -3954, -3930, -3906, -3879,
         -3852, -3825, -3795, -3764, -3731, -3699, -3666, -3631,
         -3594, -3555, -3513, -3468, -3420, -3372, -3321, -3268,
         -3212, -3153, -3090, -3021, -2944, -2863, -2772, -2676,
         -2565, -2445, -2328, -2202, -2072, -1941, -1808, -1660,
         -1508, -1348, -1185, -994, -798, -600, -374, -110,
         152, 447, 720, 982, 1229, 1456, 1682, 1916,
         2130, 2353, 2595, 2853, 3118, 3363, 3588, 3814},
        {-3091, -2386, -1871, -1425, -1021, -649, -316, -20,
         267, 544, 810, 1065, 1305, 1534, 1756, 1970,
         2171, 2359, 2536, 2700, 2854, 2996, 3133, 3263,
         3386, 3499, 3603, 3701, 3789, 3870, 3947, 4020},
        {-3525, -3295, -3081, -2890, -2696, -2511, -2328, -2149,
         -1979, -1817, -1658, -1498, -1341, -1188, -1032, -876,
         -721, -561, -394, -228, -54, 119, 296, 484,
         683, 895, 1123, 1373, 1651, 1965, 2360, 2854},
        {-1845, -1057, -522, -77, 301, 647, 975, 1285,
         1582, 1873, 2163, 2452, 2735, 3017, 3299, 3569},
        {-2691, -2187, -1788, -1435, -1118, -837, -571, -316,
         -59, 201, 470, 759, 1077, 1457, 1908, 2495},
        {-1372, -474, 133, 632, 1100, 1571, 2075, 2672},
        {-2389, -1787, -1231, -717, -239, 234, 770, 1474},
        {-1569, -864, -296, 200, 670, 1151, 1709, 2385},
        {-2200, -1608, -1062, -569, -120, 338, 863, 1621},
        {-617, 190, 802, 1483},
    };

    private int energiLama;
    private final int[][] koefLpc = new int[2][10];
    private final int[] rmsRefl = new int[2];
    private final int[] subblok = new int[50];
    private final int[] cbAdaptif = new int[148];
    private final int[] bufferA = new int[40];

    /** Dekode daftar bingkai 20 byte menjadi hasil stereo. */
    static MesinDekodePcm.Hasil dekode(java.util.List<byte[]> bingkai,
            String wadah) throws IOException {
        MesinReal144 d = new MesinReal144();
        float[] mono = new float[bingkai.size() * 160];
        int pos = 0;
        for (byte[] b : bingkai) {
            if (b.length < 20)
                throw new IOException(wadah
                        + " RealAudio 14.4K bingkai terpotong");
            int[] sampel = d.dekodeBingkai(b);
            for (int v : sampel) mono[pos++] = v / 32768f;
        }
        if (pos == 0)
            throw new IOException(wadah
                    + " RealAudio 14.4K tanpa bingkai");
        return MesinDekodePcm.hasilStereo(mono, 1, 8000,
                wadah + " RealAudio 1 (14.4K)", 0);
    }

    private int[] dekodeBingkai(byte[] buf) {
        MesinWma.Bit br = new MesinWma.Bit(buf, 0, 160);
        int[] refl = new int[10];
        for (int i = 0; i < 10; i++)
            refl[i] = CB_REFL[i][br.ambil(UKURAN_REFL[i])];
        evalKoef(koefLpc[0], refl);
        rmsRefl[0] = rms(refl);
        int energi = MesinReal144Tabel.ENERGI[br.ambil(5)];
        int[][] koefBlok = new int[4][10];
        int[] rmsBlok = new int[4];
        rmsBlok[0] = interp(koefBlok[0], 1, 1, energiLama);
        rmsBlok[1] = interp(koefBlok[1], 2,
                energi <= energiLama ? 1 : 0,
                tSqrt(energi * energiLama) >> 12);
        rmsBlok[2] = interp(koefBlok[2], 3, 0, energi);
        rmsBlok[3] = (rmsRefl[0] * energi) >> 10;
        System.arraycopy(koefLpc[0], 0, koefBlok[3], 0, 10);
        int[] keluar = new int[160];
        for (int i = 0; i < 4; i++) {
            int cba = br.ambil(7);
            int gain = br.ambil(8);
            int cb1 = br.ambil(7);
            int cb2 = br.ambil(7);
            sintesisSubblok(koefBlok[i], cba, cb1, cb2,
                    rmsBlok[i], gain);
            for (int j = 0; j < 40; j++)
                keluar[i * 40 + j] = jepit16(subblok[j + 10] << 2);
        }
        energiLama = energi;
        rmsRefl[1] = rmsRefl[0];
        int[] tukar = koefLpc[0];
        koefLpc[0] = koefLpc[1];
        koefLpc[1] = tukar;
        return keluar;
    }

    private void sintesisSubblok(int[] koef, int cba, int cb1,
            int cb2, int gval, int gain) {
        int[] m = new int[3];
        if (cba != 0) {
            cba += 19;
            salinDanGanda(bufferA, cbAdaptif, cba);
            m[0] = (irms(bufferA) * gval) >> 12;
        }
        m[1] = (MesinReal144Tabel.BASIS1[cb1] * gval) >> 8;
        m[2] = (MesinReal144Tabel.BASIS2[cb2] * gval) >> 8;
        System.arraycopy(cbAdaptif, 40, cbAdaptif, 0, 146 - 40);
        int[] blok = new int[40];
        tambahGelombang(blok, gain, cba, m,
                cba != 0 ? bufferA : null, cb1, cb2);
        System.arraycopy(blok, 0, cbAdaptif, 146 - 40, 40);
        System.arraycopy(subblok, 40, subblok, 0, 10);
        if (!saringanSintesis(subblok, 10, koef, blok))
            Arrays.fill(subblok, 0);
    }

    private static void tambahGelombang(int[] dest, int n,
            int lewatiPertama, int[] m, int[] s1, int cb1, int cb2) {
        int[] v = new int[3];
        for (int i = lewatiPertama == 0 ? 1 : 0; i < 3; i++)
            v[i] = (MesinReal144Tabel.GAIN[n * 3 + i] * m[i])
                    >>> MesinReal144Tabel.GAIN_EXP[n];
        for (int i = 0; i < 40; i++) {
            int jumlah = MesinReal144Cb1.VEKTOR[cb1 * 40 + i] * v[1]
                    + MesinReal144Cb2.VEKTOR[cb2 * 40 + i] * v[2];
            if (v[0] != 0) jumlah += s1[i] * v[0];
            dest[i] = (short) (jumlah >> 12);
        }
    }

    private static void salinDanGanda(int[] target, int[] sumber,
            int offset) {
        int dari = 146 - offset;
        int pertama = Math.min(40, offset);
        System.arraycopy(sumber, dari, target, 0, pertama);
        if (offset < 40)
            System.arraycopy(sumber, dari, target, offset,
                    40 - offset);
    }

    /** Saringan sintesis LPC; palsu bila luapan (subblok nol). */
    private static boolean saringanSintesis(int[] out, int awal,
            int[] koef, int[] masuk) {
        for (int n = 0; n < 40; n++) {
            int jumlah = 0xfff;
            for (int i = 1; i <= 10; i++)
                jumlah -= koef[i - 1] * out[awal + n - i];
            int v = (jumlah >> 12) + masuk[n];
            int jepit = jepit16(v);
            if (jepit != v) return false;
            out[awal + n] = jepit;
        }
        return true;
    }

    private int interp(int[] out, int a, int salinLama, int energi) {
        int b = 4 - a;
        for (int i = 0; i < 10; i++)
            out[i] = (short) ((a * koefLpc[0][i]
                    + b * koefLpc[1][i]) >> 2);
        int[] kerja = new int[10];
        if (!evalRefl(kerja, out)) {
            System.arraycopy(koefLpc[salinLama], 0, out, 0, 10);
            return (rmsRefl[salinLama] * energi) >> 10;
        }
        return (rms(kerja) * energi) >> 10;
    }

    /** Koefisien saringan dari koefisien refleksi. */
    private static void evalKoef(int[] koef, int[] refl) {
        int[] buffer = new int[10];
        int[] b1 = buffer, b2 = koef;
        for (int i = 0; i < 10; i++) {
            b1[i] = refl[i] * 16;
            for (int j = 0; j < i; j++)
                b1[j] = ((refl[i] * b2[i - j - 1]) >> 12) + b2[j];
            int[] tukar = b1;
            b1 = b2;
            b2 = tukar;
        }
        for (int i = 0; i < 10; i++) koef[i] >>= 4;
    }

    /** Refleksi dari koefisien; palsu bila tak stabil. */
    private static boolean evalRefl(int[] refl, int[] koef) {
        int[] buffer1 = new int[10];
        int[] buffer2 = Arrays.copyOf(koef, 10);
        int[] bp1 = buffer1, bp2 = buffer2;
        refl[9] = bp2[9];
        if ((bp2[9] + 0x1000 & 0xFFFFFFFFL) > 0x1fff) return false;
        for (int i = 8; i >= 0; i--) {
            int b = 0x1000 - ((bp2[i + 1] * bp2[i + 1]) >> 12);
            if (b == 0) b = -2;
            b = 0x1000000 / b;
            for (int j = 0; j <= i; j++)
                bp1[j] = ((bp2[j]
                        - ((refl[i + 1] * bp2[i - j]) >> 12)) * b)
                        >> 12;
            if ((bp1[i] + 0x1000 & 0xFFFFFFFFL) > 0x1fff)
                return false;
            refl[i] = bp1[i];
            int[] tukar = bp1;
            bp1 = bp2;
            bp2 = tukar;
        }
        return true;
    }

    /** sqrt(x << 24) dengan cara formatnya. */
    private static int tSqrt(int x) {
        int s = 2;
        while ((x & 0xFFFFFFFFL) > 0xfff) {
            s++;
            x >>>= 2;
        }
        return (int) (akarBulat((long) x << 20) << s);
    }

    private static long akarBulat(long x) {
        long r = (long) Math.sqrt((double) x);
        while ((r + 1) * (r + 1) <= x) r++;
        while (r * r > x) r--;
        return r;
    }

    private static int rms(int[] data) {
        int res = 0x10000;
        int b = 10;
        for (int i = 0; i < 10; i++) {
            res = (((0x1000000 - data[i] * data[i]) >> 12) * res)
                    >>> 12;
            if (res == 0) return 0;
            while ((res & 0xFFFFFFFFL) <= 0x3fff) {
                b++;
                res <<= 2;
            }
        }
        return tSqrt(res) >> b;
    }

    private static int irms(int[] data) {
        int jumlah = 0;
        for (int v : data) jumlah += v * v;
        if (jumlah == 0) return 0;
        return 0x20000000 / (tSqrt(jumlah) >> 8);
    }

    private static int jepit16(int v) {
        return Math.max(-32768, Math.min(32767, v));
    }
}
