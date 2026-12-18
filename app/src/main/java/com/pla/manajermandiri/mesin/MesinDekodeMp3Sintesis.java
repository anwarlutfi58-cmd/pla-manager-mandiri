package com.pla.manajermandiri.mesin;

/**
 * Bagian sintesis dekoder MP3 tulisan sendiri: stereo MS/intensitas,
 * susun ulang blok pendek, alias-reduction, IMDCT, dan sintesis
 * polyphase 32 subband. Dipisah dari MesinDekodeMp3 supaya berkas
 * tetap pendek.
 */
final class MesinDekodeMp3Sintesis
        extends MesinMp3HuffmanKuantisasi {
    private MesinDekodeMp3Sintesis() {}

    /**
     * Stereo gabungan Layer III. Intensitas hanya berlaku di
     * band di atas band tertinggi yang masih berisi bunyi di
     * kanal kanan dan yang posisinya tidak terlarang; MS hanya
     * di luar band intensitas itu.
     */
    static void stereo(MesinDekodeMp3.Granul[] gr, int mode,
                       int modeExt, int fs) {
        if (mode != 1 || gr.length < 2) return;
        boolean ms = (modeExt & 2) != 0;
        boolean intensitas = (modeExt & 1) != 0;
        boolean lsf = gr[0].lsf;
        int[] batas = MesinDekodeMp3Lsf.batasPanjang(fs);
        int[] batasPendek = MesinDekodeMp3Lsf.batasPendek(fs);
        boolean pendek = gr[1].jendela == 1 && gr[1].tipeBlok == 2;
        boolean[] bandIntensitas = new boolean[22];
        if (intensitas) {
            int tertinggi = -1;
            for (int i = 0; i < 576; i++) {
                if (gr[1].is[i] == 0) continue;
                int sfb = bandDariGaris(i, pendek, gr[1].campur,
                        batas, batasPendek, fs);
                if (sfb > tertinggi) tertinggi = sfb;
            }
            int sfbMaks = pendek && !gr[1].campur ? 12 : 21;
            for (int sfb = tertinggi + 1; sfb <= sfbMaks; sfb++) {
                // Band teratas memakai posisi band di bawahnya.
                int pakai = Math.min(sfb, pendek ? 11 : 20);
                if (!lsf) {
                    if (gr[1].sfPanjang[pakai] < 7)
                        bandIntensitas[sfb] = true;
                } else if (pendek && !(gr[1].campur && sfb < 6)) {
                    int w = 0;
                    while (w < 3 && gr[1].sfPendek[pakai][w]
                            >= (1 << gr[1].sfSlenPendek[pakai][w]) - 1)
                        w++;
                    if (w < 3) bandIntensitas[sfb] = true;
                } else {
                    int terlarang = (1 << gr[1].sfSlenPanjang[pakai])
                            - 1;
                    if (gr[1].sfSlenPanjang[pakai] > 0
                            && gr[1].sfPanjang[pakai] < terlarang)
                        bandIntensitas[sfb] = true;
                }
            }
        }
        for (int i = 0; i < 576; i++) {
            int sfb = bandDariGaris(i, pendek, gr[1].campur,
                    batas, batasPendek, fs);
            if (intensitas && sfb >= 0 && bandIntensitas[sfb]) {
                double kiri, kanan;
                if (!lsf) {
                    int posisi = gr[1].sfPanjang[Math.min(sfb, 20)];
                    double rasio = Math.tan(posisi * Math.PI / 12);
                    kiri = rasio / (1 + rasio) * Math.sqrt(2);
                    kanan = 1 / (1 + rasio) * Math.sqrt(2);
                } else {
                    int posisi;
                    if (pendek && !(gr[1].campur && sfb < 6)) {
                        int pakai = Math.min(sfb, 11);
                        int lebar = batasPendek[pakai + 1]
                                - batasPendek[pakai];
                        int dalam = i - batasPendek[pakai] * 3;
                        int w = lebar > 0
                                ? Math.min(2, dalam / lebar) : 0;
                        posisi = gr[1].sfPendek[pakai][w];
                    } else {
                        posisi = gr[1].sfPanjang[Math.min(sfb, 20)];
                    }
                    double[] f = MesinDekodeMp3Lsf.faktorIntensitas(
                            posisi, gr[1].kompresSf);
                    kiri = f[0];
                    kanan = f[1];
                }
                double v = gr[0].xr[i];
                gr[0].xr[i] = v * kiri;
                gr[1].xr[i] = v * kanan;
            } else if (ms) {
                double m = gr[0].xr[i], sisi = gr[1].xr[i];
                gr[0].xr[i] = (m + sisi) * 0.70710678;
                gr[1].xr[i] = (m - sisi) * 0.70710678;
            }
        }
    }

    /** Band scalefactor satu garis, -1 bila di luar band. */
    private static int bandDariGaris(int i, boolean pendek,
                                     boolean campur, int[] batas,
                                     int[] batasPendek, int fs) {
        if (pendek && !(campur
                && i < MesinDekodeMp3Lsf.garisCampur(fs))) {
            int sfb = 0;
            while (sfb < 12 && i >= batasPendek[sfb + 1] * 3) sfb++;
            return sfb;
        }
        int sfb = 0;
        while (sfb < 21 && i >= batas[sfb + 1]) sfb++;
        return sfb;
    }

    /** IMDCT + alias-reduction -> sampel subband [sb*18+t]. */
    static double[] imdct(MesinDekodeMp3.Granul g, double[] tumpang,
                          int fs) {
        double[] xr = g.xr.clone();
        boolean pendek = g.jendela == 1 && g.tipeBlok == 2;
        if (pendek) xr = susunUlangPendek(xr, g.campur, fs);
        if (!pendek || g.campur) {
            int sbMaks = pendek
                    ? MesinDekodeMp3Lsf.garisCampur(fs) / 18 : 32;
            for (int sb = 1; sb < sbMaks; sb++)
                for (int i = 0; i < 8; i++) {
                    double c = ALIAS_C[i];
                    double cs = 1 / Math.sqrt(1 + c * c);
                    double ca = c * cs;
                    int ia = sb * 18 - 1 - i, ib = sb * 18 + i;
                    double a = xr[ia], b = xr[ib];
                    xr[ia] = a * cs - b * ca;
                    xr[ib] = a * ca + b * cs;
                }
        }
        double[] sub = new double[576];
        for (int sb = 0; sb < 32; sb++) {
            double[] hasil = new double[36];
            if (pendek && !(g.campur
                    && sb < MesinDekodeMp3Lsf.garisCampur(fs) / 18)) {
                for (int w = 0; w < 3; w++)
                    for (int n = 0; n < 12; n++) {
                        double tot = 0;
                        for (int k = 0; k < 6; k++)
                            tot += xr[sb * 18 + w * 6 + k]
                                    * Math.cos(Math.PI / 6
                                    * (n + 3.5) * (k + 0.5));
                        hasil[6 + w * 6 + n] += tot
                                * Math.sin(Math.PI / 12 * (n + 0.5));
                    }
            } else {
                for (int n = 0; n < 36; n++) {
                    double tot = 0;
                    for (int k = 0; k < 18; k++)
                        tot += xr[sb * 18 + k] * KERNEL[n][k];
                    hasil[n] = tot * jendela(g.tipeBlok, n);
                }
            }
            for (int t = 0; t < 18; t++) {
                sub[sb * 18 + t] = hasil[t] + tumpang[sb * 18 + t];
                tumpang[sb * 18 + t] = hasil[t + 18];
            }
        }
        return sub;
    }

    private static double jendela(int tipeBlok, int n) {
        switch (tipeBlok) {
            case 1: // awal: panjang lalu pendek
                if (n < 18) return Math.sin(Math.PI / 36 * (n + 0.5));
                if (n < 24) return 1;
                if (n < 30) return Math.sin(Math.PI / 12 * (n - 18 + 0.5));
                return 0;
            case 3: // akhir: pendek lalu panjang
                if (n < 6) return 0;
                if (n < 12) return Math.sin(Math.PI / 12 * (n - 6 + 0.5));
                if (n < 18) return 1;
                return Math.sin(Math.PI / 36 * (n + 0.5));
            default:
                return Math.sin(Math.PI / 36 * (n + 0.5));
        }
    }

    private static double[] susunUlangPendek(double[] xr,
                                             boolean campur, int fs) {
        double[] out = new double[576];
        int garis = MesinDekodeMp3Lsf.garisCampur(fs);
        int mulaiSfb = campur ? 3 : 0;
        if (campur) System.arraycopy(xr, 0, out, 0, garis);
        int[] batas = MesinDekodeMp3Lsf.batasPendek(fs);
        for (int sfb = mulaiSfb; sfb < 12; sfb++) {
            int lebar = batas[sfb + 1] - batas[sfb];
            for (int w = 0; w < 3; w++)
                for (int i = 0; i < lebar; i++) {
                    int dari = batas[sfb] * 3 + w * lebar + i;
                    int garisKe = batas[sfb] + i;
                    int sb = garisKe / 6;
                    int k = garisKe % 6;
                    if (sb < 32 && dari < 576)
                        out[sb * 18 + w * 6 + k] = xr[dari];
                }
        }
        // Band pendek teratas (sfb 12) tersimpan sama seperti
        // band pendek lain, tiga jendela berurutan.
        int lebar12 = batas[13] - batas[12];
        for (int w = 0; w < 3; w++)
            for (int i = 0; i < lebar12; i++) {
                int dari = batas[12] * 3 + w * lebar12 + i;
                int garisKe = batas[12] + i;
                int sb = garisKe / 6;
                int k = garisKe % 6;
                if (sb < 32 && dari < 576)
                    out[sb * 18 + w * 6 + k] = xr[dari];
            }
        return out;
    }

    /**
     * Sintesis polyphase 32 subband bentuk tumpang-tambah langsung:
     * tiap sampel subband disebar dengan prototipe H termodulasi
     * cos((2k+1)(m+16)pi/64). Pasangan analisis encoder sendiri
     * merekonstruksi derau putih dengan korelasi 0,9998 (diukur
     * di VM), jadi bentuk ini yang dipakai, bukan jendela D baku
     * yang tabelnya tidak ditulis ulang di sini.
     */
    static final class Sintesis {
        private static final double[][] KERNEL_SINTESIS = buatKernel();
        final double[] tumpuk = new double[1152 + 512];

        private static double[][] buatKernel() {
            double[][] g = new double[32][512];
            for (int k = 0; k < 32; k++)
                for (int m = 0; m < 512; m++)
                    g[k][m] = H[m] * Math.cos(
                            (2 * k + 1) * (m + 16) * Math.PI / 64);
            return g;
        }

        float[] proses(double[] sub) {
            return prosesSlot(sub, 18, 18);
        }

        /**
         * Sintesis sejumlah slot subband: sub[sb*langkah + t],
         * keluaran slot*32 sampel. Layer III 18 slot, Layer II
         * 36, Layer I 12.
         */
        float[] prosesSlot(double[] sub, int slot, int langkah) {
            for (int t = 0; t < slot; t++)
                for (int k = 0; k < 32; k++) {
                    double s = sub[k * langkah + t];
                    if ((k & 1) == 1 && (t & 1) == 1) s = -s;
                    if (s == 0) continue;
                    int dasar = t * 32;
                    double[] g = KERNEL_SINTESIS[k];
                    for (int m = 0; m < 512; m++)
                        tumpuk[dasar + m] += s * g[m];
                }
            int keluar = slot * 32;
            float[] out = new float[keluar];
            for (int i = 0; i < keluar; i++)
                out[i] = (float) (tumpuk[i] * SKALA_SINTESIS);
            System.arraycopy(tumpuk, keluar, tumpuk, 0,
                    tumpuk.length - keluar);
            java.util.Arrays.fill(tumpuk, tumpuk.length - keluar,
                    tumpuk.length, 0);
            return out;
        }
    }

    // Skala keseluruhan rantai IMDCT+sintesis prototipe sendiri,
    // disetel terhadap keluaran ffmpeg untuk nada 440 Hz.
    private static final double SKALA_SINTESIS = 32.0;
}
