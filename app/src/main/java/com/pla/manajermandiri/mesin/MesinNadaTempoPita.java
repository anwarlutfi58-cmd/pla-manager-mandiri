package com.pla.manajermandiri.mesin;

/** Bagian bersama nada/tempo: pemisah dua pita, detektor
 * transient + koherensi, dan sintesis satu bingkai phase
 * vocoder. Dipakai ekspor luring (MesinNadaTempoVocoder) DAN
 * pratinjau aliran (MesinAliranNada) supaya keduanya satu
 * karakter persis: hanya nada/kecepatan berubah, kualitas dan
 * level seperti asli, stereo tidak mengembara.
 *
 * Susunan dua pita (20 Des 2026, A/B ground truth analitis
 * vokal berformant + lagu bass/akor/vokal/drum): rendah
 * <250 Hz jendela besar (harmonik bass rapat), utama
 * >250 Hz satu jendela + formant. Tiga pita lama merusak
 * amplitudo harmonik (galat 5,6 dB nada +2, 2,7 dB tempo)
 * karena tiap pita memutar fase sendiri-sendiri: di daerah
 * silang dua pita berisi partial yang sama dengan beda fase
 * melayang, jumlahnya saling meniadakan bergantian =
 * hilang-timbul dan bunyi gua. Silang Linkwitz-Riley 8 orde
 * (48 dB/oktaf) mempersempit daerah tumpang tindih itu;
 * pita utama dilewatkan silang 2500 Hz lalu digabung lagi
 * (dispersi fase allpass) yang terukur menenangkan phasiness.
 * Hasil dua pita: galat harmonik vokal 2,7 dB nada +2 dan
 * 0,7 dB tempo, LSD lagu lawan ground truth 2,20/1,82 dB
 * (tiga pita 2,70/2,30), tanpa koreksi amplop/EQ tambal sulam
 * yang dulu melawan formant dan mengoles transient. */
final class MesinNadaTempoPita extends MesinNadaTempoFormant {
    private MesinNadaTempoPita() {}

    /** Biquad RBJ stereo berkeadaan dengan Q bebas. */
    static final class Bq {
        private final double b0, b1, b2, a1, a2;
        private double x1l, x2l, y1l, y2l, x1r, x2r, y1r, y2r;
        Bq(double fc, int fs, boolean rendah, double q) {
            double w = 2 * Math.PI * Math.min(fc, fs * 0.45) / fs;
            double alfa = Math.sin(w) / (2 * q), cw = Math.cos(w);
            double a0 = 1 + alfa;
            if (rendah) { b0 = (1 - cw) / 2 / a0; b1 = (1 - cw) / a0; b2 = b0; }
            else { b0 = (1 + cw) / 2 / a0; b1 = -(1 + cw) / a0; b2 = b0; }
            a1 = -2 * cw / a0; a2 = (1 - alfa) / a0;
        }
        void reset() { x1l = x2l = y1l = y2l = x1r = x2r = y1r = y2r = 0; }
        double kiri(double x) {
            double y = b0 * x + b1 * x1l + b2 * x2l - a1 * y1l - a2 * y2l;
            x2l = x1l; x1l = x; y2l = y1l; y1l = y; return y;
        }
        double kanan(double x) {
            double y = b0 * x + b1 * x1r + b2 * x2r - a1 * y1r - a2 * y2r;
            x2r = x1r; x1r = x; y2r = y1r; y1r = y; return y;
        }
    }

    /** Rantai Linkwitz-Riley 8 orde: Butterworth 4 orde
     * (Q 0,5412 + 1,3066) dikuadratkan, jumlah rendah+tinggi
     * rata magnitudonya dan sefase. */
    private static Bq[] rantai(double fc, int fs, boolean rendah) {
        double[] qs = {0.541196100146197, 1.306562964876376,
                0.541196100146197, 1.306562964876376};
        Bq[] r = new Bq[4];
        for (int i = 0; i < 4; i++) r[i] = new Bq(fc, fs, rendah, qs[i]);
        return r;
    }

    /** Pemisah dua pita berkeadaan (aliran maupun luring):
     * rendah <250 Hz, utama sisanya lewat silang 2500 Hz yang
     * digabung lagi. */
    static final class Pisah2 {
        private final Bq[] lo, hi, mid, atas;
        Pisah2(int fs) {
            lo = rantai(250, fs, true); hi = rantai(250, fs, false);
            mid = rantai(2500, fs, true); atas = rantai(2500, fs, false);
        }
        void reset() {
            for (Bq[] r : new Bq[][]{lo, hi, mid, atas})
                for (Bq b : r) b.reset();
        }
        /** Satu frame masuk -> [rendahL, rendahR, utamaL, utamaR]. */
        void proses(double l, double r, float[] keluar) {
            double loL = l, loR = r;
            for (Bq b : lo) { loL = b.kiri(loL); loR = b.kanan(loR); }
            double sisaL = l, sisaR = r;
            for (Bq b : hi) { sisaL = b.kiri(sisaL); sisaR = b.kanan(sisaR); }
            double midL = sisaL, midR = sisaR;
            for (Bq b : mid) { midL = b.kiri(midL); midR = b.kanan(midR); }
            double hiL = sisaL, hiR = sisaR;
            for (Bq b : atas) { hiL = b.kiri(hiL); hiR = b.kanan(hiR); }
            keluar[0] = (float) loL; keluar[1] = (float) loR;
            keluar[2] = (float) (midL + hiL);
            keluar[3] = (float) (midR + hiR);
        }
    }

    /** Pisah luring seluruh sinyal jadi dua pita stereo. */
    static float[][] pisahLuring(float[] in, int fs) {
        float[][] pita = new float[2][in.length];
        Pisah2 p = new Pisah2(fs);
        float[] tmp = new float[4];
        for (int i = 0; i + 1 < in.length; i += 2) {
            p.proses(in[i], in[i + 1], tmp);
            pita[0][i] = tmp[0]; pita[0][i + 1] = tmp[1];
            pita[1][i] = tmp[2]; pita[1][i + 1] = tmp[3];
        }
        return pita;
    }

    /** Detektor transient majemuk + pengukur koherensi fase
     * antar bingkai analisis, berkeadaan per pita.
     * Koherensi: deviasi fase tengah tiap bin dari lompatan
     * yang diharapkan dirata-rata vektor (EMA). Bin tonal
     * deviasinya tetap = koheren (rho~1); bin noise/desis
     * deviasinya acak = tidak koheren. Bingkai sintesis yang
     * tidak koheren saling meniadakan sebagian di overlap-add
     * sehingga energi desis/simbal hilang 1,5-2,5 dB (bunyi
     * kusam); gainKoh mengembalikan energi itu per bin
     * (maks 1,7x, setara teori overlap Hann hop N/8) tanpa
     * menyentuh bin tonal. Terukur pita 4-16 kHz pulih dari
     * -2,0/-2,4 dB menjadi -1,1/-1,5 dB lawan ground truth. */
    static final class Detektor {
        private double[] magMidLalu, magMidBuf, faseMidLalu;
        private final double[] kohRe, kohIm;
        private double energiLalu = 0, energiTinggiLalu = 0;
        private int transientTerakhir = -1000000;
        Detektor(int bins) {
            magMidBuf = new double[bins];
            kohRe = new double[bins]; kohIm = new double[bins];
        }
        void reset() {
            magMidLalu = null; faseMidLalu = null;
            java.util.Arrays.fill(kohRe, 0);
            java.util.Arrays.fill(kohIm, 0);
            energiLalu = energiTinggiLalu = 0;
            transientTerakhir = -1000000;
        }
        /** Penyangga magnitudo tengah yang diisi pemanggil
         * sebelum periksa(). */
        double[] buffer() { return magMidBuf; }

        void periksa(BingkaiAnalisis bing, int bins, int fs, int kk,
                     double[] harap) {
            double[] magMid = magMidBuf;
            if (faseMidLalu != null) {
                for (int b = 0; b < bins; b++) {
                    double dev = bungkusFase(bing.faseMid[b]
                            - faseMidLalu[b] - harap[b]);
                    kohRe[b] = 0.7 * kohRe[b] + 0.3 * cosCepat(dev);
                    kohIm[b] = 0.7 * kohIm[b] + 0.3 * sinCepat(dev);
                    double rho = Math.min(1,
                            Math.hypot(kohRe[b], kohIm[b]));
                    double pp = 0.35 + 0.65 * rho * rho;
                    bing.gainKoh[b] = Math.min(1.7, 1 / Math.sqrt(pp));
                }
            }
            if (faseMidLalu == null) faseMidLalu = new double[bins];
            System.arraycopy(bing.faseMid, 0, faseMidLalu, 0, bins);
            int binTinggi = (int) (3000.0 * bins / (fs / 2.0));
            double energi = 0, energiT = 0;
            for (int b = 0; b < bins; b++) {
                energi += magMid[b] * magMid[b];
                if (b >= binTinggi) energiT += magMid[b] * magMid[b];
            }
            if (magMidLalu != null) {
                double fluks = 0, jumlah = 0, fluksT = 0, jumlahT = 0;
                for (int b = 0; b < bins; b++) {
                    double naik = Math.max(0, magMid[b] - magMidLalu[b]);
                    fluks += naik; jumlah += magMid[b];
                    if (b >= binTinggi) {
                        fluksT += naik; jumlahT += magMid[b];
                    }
                }
                fluks /= jumlah + 1e-12;
                fluksT /= jumlahT + 1e-12;
                double rasio = energi / (energiLalu + 1e-12);
                double rasioT = energiT / (energiTinggiLalu + 1e-12);
                boolean t = (fluks > 0.40 && rasio > 1.8)
                        || (fluksT > 0.60 && rasioT > 3.0 && rasio > 1.3);
                if (t && kk - transientTerakhir >= 2 && energi > 1e-9) {
                    bing.transien = true;
                    transientTerakhir = kk;
                }
            }
            energiLalu = energi; energiTinggiLalu = energiT;
            double[] tukar = magMidLalu;
            magMidLalu = magMid;
            magMidBuf = tukar != null ? tukar : new double[bins];
        }
    }

    /** Keadaan sintesis satu pita: fase sintesis, magnitudo
     * terinterpolasi, gain formant terhaluskan. */
    static final class Keadaan {
        final double[][] faseSintesis, magI;
        final double[] faseMidSintesis, mid, gainFormant;
        final double[] energiKanal = new double[2];
        final int[] puncakBin;
        final PenyanggaFormant bufFormant = new PenyanggaFormant();
        boolean gainSiap = false;
        Keadaan(int bins) {
            faseSintesis = new double[2][bins];
            magI = new double[2][bins];
            faseMidSintesis = new double[bins];
            mid = new double[bins];
            gainFormant = new double[bins];
            java.util.Arrays.fill(gainFormant, 1.0);
            puncakBin = new int[bins];
        }
    }

    /** Sintesis satu bingkai: interpolasi magnitudo daya
     * (energi terjaga saat serangan/peluruhan, interpolasi
     * lurus mengempiskan), batas pre-transient, kompensasi
     * koherensi, warp formant, identity phase locking, lalu
     * kemas spektrum L+iR ke re/im siap IFFT pemanggil.
     * Fase puncak dimajukan SEKALI bersama kedua kanal dari
     * fase tengah + beda fase asli tiap kanal: kiri tetap
     * kiri, kanan tetap kanan, tengah tetap tengah, tidak
     * mengembara. TANPA relock fase ke analisis (melawan
     * kemajuan fase sejati = level turun, bunyi kusam).
     * refCap = bingkai acuan sebelum transient (boleh null);
     * bC = bingkai sesudah bB untuk interpolasi deviasi fase
     * (boleh null). majukanFase false pada bingkai pertama
     * dan reset transient (pemanggil sudah meletakkan fase). */
    static void bingkai(Keadaan st, BingkaiAnalisis bA,
                        BingkaiAnalisis bB, BingkaiAnalisis bC,
                        double frac, double fracMag, boolean majukanFase,
                        BingkaiAnalisis refCap, double faktorFormant,
                        int fs, int n, int hop, double[] harap,
                        double[] re, double[] im) {
        int bins = st.mid.length;
        double[][] magI = st.magI;
        for (int ch = 0; ch < 2; ch++)
            for (int b = 0; b < bins; b++) {
                double ma = bA.mag[ch][b], mb = bB.mag[ch][b];
                magI[ch][b] = Math.sqrt(ma * ma * (1 - fracMag)
                        + mb * mb * fracMag);
            }
        // Batas pre-transient: magnitudo sebelum serangan tidak
        // boleh melebihi 1,5x bingkai sebelum serangan (jendela
        // analisis menyentuh serangan lebih dulu; tanpa batas
        // ini bunyi bocor sebelum waktunya = pre-echo kaset).
        if (refCap != null)
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < bins; b++)
                    magI[ch][b] = Math.min(magI[ch][b],
                            refCap.mag[ch][b] * 1.5 + 1e-9);
        for (int b = 0; b < bins; b++) {
            double gk = bA.gainKoh[b] * (1 - fracMag)
                    + bB.gainKoh[b] * fracMag;
            magI[0][b] *= gk; magI[1][b] *= gk;
        }
        double[] mid = st.mid;
        for (int b = 0; b < bins; b++)
            mid[b] = (magI[0][b] + magI[1][b]) / 2;
        // Energi tiap kanal sebelum formant: dipulihkan
        // sesudahnya supaya rasio L/R (posisi stereo) tidak
        // bergeser oleh gain formant.
        double[] energiKanal = st.energiKanal;
        energiKanal[0] = energiKanal[1] = 0;
        for (int ch = 0; ch < 2; ch++)
            for (int b = 0; b < bins; b++)
                energiKanal[ch] += magI[ch][b] * magI[ch][b];
        if (faktorFormant != 1.0) {
            // Gain diperbarui tiap bingkai dan dihaluskan
            // konstanta waktu ~3072 sampel: gain bertangga
            // membuat denyut hilang-timbul pada vokal.
            double[] gainBaru = gainAmplopFormant(mid, fs, n,
                    faktorFormant, st.bufFormant);
            if (!st.gainSiap) {
                System.arraycopy(gainBaru, 0, st.gainFormant, 0, bins);
                st.gainSiap = true;
            } else {
                double alfa = 1 - Math.exp(-hop / 3072.0);
                for (int b = 0; b < bins; b++)
                    st.gainFormant[b] += alfa
                            * (gainBaru[b] - st.gainFormant[b]);
            }
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < bins; b++)
                    magI[ch][b] *= st.gainFormant[b];
            double faktorLevelFormant = 1.0;
            double totalAsli = energiKanal[0] + energiKanal[1];
            double totalBaru = 0;
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < bins; b++)
                    totalBaru += magI[ch][b] * magI[ch][b];
            if (totalAsli > 1e-18 && totalBaru > 1e-18)
                faktorLevelFormant = Math.sqrt(totalBaru / totalAsli);
            for (int ch = 0; ch < 2; ch++) {
                double energiBaru = 0;
                for (int b = 0; b < bins; b++)
                    energiBaru += magI[ch][b] * magI[ch][b];
                if (energiBaru > 1e-18 && energiKanal[ch] > 0) {
                    double skala = Math.sqrt(energiKanal[ch] / energiBaru)
                            * faktorLevelFormant;
                    for (int b = 0; b < bins; b++) magI[ch][b] *= skala;
                }
            }
            for (int b = 0; b < bins; b++)
                mid[b] = (magI[0][b] + magI[1][b]) / 2;
        }
        // Puncak spektral bersama kedua kanal (channels together).
        double maksMid = 0;
        for (int b = 0; b < bins; b++) maksMid = Math.max(maksMid, mid[b]);
        int jumlahPuncak = 0;
        if (maksMid > 1e-12)
            for (int b = 1; b < bins - 1; b++)
                if (mid[b] >= mid[b - 1] && mid[b] >= mid[b + 1]
                        && mid[b] > maksMid * 3e-5)
                    st.puncakBin[jumlahPuncak++] = b;
        if (majukanFase) {
            BingkaiAnalisis bFaseAwal = fracMag < 0.5 ? bA : bB;
            for (int i = 0; i < jumlahPuncak; i++) {
                int pk = st.puncakBin[i];
                double d = bungkusFase(faseTengah(bB, pk)
                        - faseTengah(bA, pk) - harap[pk]);
                double dev = bC == null ? d : d * (1 - frac)
                        + bungkusFase(faseTengah(bC, pk)
                                - faseTengah(bB, pk) - harap[pk]) * frac;
                st.faseMidSintesis[pk] += harap[pk] + dev;
                double tengahFase = faseTengah(bFaseAwal, pk);
                for (int ch = 0; ch < 2; ch++)
                    st.faseSintesis[ch][pk] = st.faseMidSintesis[pk]
                            + bungkusFase(bFaseAwal.fase[ch][pk]
                                    - tengahFase);
            }
        }
        if (jumlahPuncak > 0) {
            // Identity phase locking: bin bukan puncak mengikuti
            // fase analisis relatif terhadap puncak wilayahnya.
            BingkaiAnalisis bFase = fracMag < 0.5 ? bA : bB;
            int batasKiri = 0;
            for (int i = 0; i < jumlahPuncak; i++) {
                int pk = st.puncakBin[i];
                int batasKanan = bins;
                if (i + 1 < jumlahPuncak) {
                    int pk2 = st.puncakBin[i + 1];
                    int lembah = pk;
                    for (int b = pk; b <= pk2; b++)
                        if (mid[b] < mid[lembah]) lembah = b;
                    batasKanan = lembah;
                }
                for (int ch = 0; ch < 2; ch++) {
                    double dasar = st.faseSintesis[ch][pk]
                            - bFase.fase[ch][pk];
                    for (int b = batasKiri; b < batasKanan; b++)
                        st.faseSintesis[ch][b] = dasar + bFase.fase[ch][b];
                }
                batasKiri = batasKanan;
            }
        }
        for (int b = 0; b < bins; b++) {
            double lRe = magI[0][b] * cosCepat(st.faseSintesis[0][b]);
            double lIm = magI[0][b] * sinCepat(st.faseSintesis[0][b]);
            double rRe = magI[1][b] * cosCepat(st.faseSintesis[1][b]);
            double rIm = magI[1][b] * sinCepat(st.faseSintesis[1][b]);
            re[b] = lRe - rIm;
            im[b] = lIm + rRe;
            if (b > 0 && b < bins - 1) {
                re[n - b] = lRe + rIm;
                im[n - b] = rRe - lIm;
            }
        }
    }
}
