package com.pla.manajermandiri.mesin;

import java.util.Arrays;

/**
 * Sintesis SBR tulisan sendiri di atas inti LC: analisis QMF
 * 32 band, pembangkitan HF dengan tambalan dan penyaring
 * invers, penyesuaian envelope (gain, derau, sinusoid,
 * limiter, penghalusan), lalu sintesis QMF 64 band menjadi
 * 2048 sampel per kanal. Penguraian ada di MesinSbr.
 */
final class MesinSbrSintesis {
    private MesinSbrSintesis() {}

    /** Keadaan SBR antar-bingkai untuk sampai dua kanal. */
    static final class Keadaan {
        final MesinSbrQmf.Keadaan[] qmf = {
                new MesinSbrQmf.Keadaan(), new MesinSbrQmf.Keadaan()};
        int[][] envLama = new int[2][];
        int[][] noiseLama = new int[2][];
        int[][] invfLama = new int[2][];
        int bingkai;
        MesinPs.Keadaan ps;
    }

    // bw penyaring invers per mode lama/baru (Off/Low/Int/Strong).
    private static final double[][] BW = {
            {0.0, 0.6, 0.9, 0.98},
            {0.6, 0.75, 0.9, 0.98},
            {0.0, 0.75, 0.9, 0.98},
            {0.0, 0.75, 0.9, 0.98}};
    private static final double[] H_HALUS = {
            0.33333333333333, 0.30150283239582, 0.21816949906249,
            0.11516383427084, 0.03183050093751};
    private static final double[] GAIN_LIMITER = {
            0.70794578, 1.0, 1.41253754, 1e10};

    /**
     * Proses satu unsur SBR: inti[kanal][1024] menjadi
     * keluaran[kanal][2048]. Bila unsur membawa data PS dan
     * inti mono, MesinPs memperluas subband mono jadi stereo
     * (HE-AAC v2); kegagalan PS jatuh ke mono apa adanya.
     */
    static float[][] proses(Keadaan keadaan, MesinSbr.Unsur u,
                            float[][] inti) {
        int kanal = inti.length;
        if (kanal == 1 && u.dataPs != null) {
            float[][][] sub = buatSubband(keadaan, u, inti[0], 0);
            float[][] stereo = MesinPs.prosesSubband(
                    keadaan, u, sub[0], sub[1]);
            keadaan.bingkai++;
            if (stereo != null) return stereo;
            return new float[][]{MesinSbrQmf.sintesis(
                    keadaan.qmf[0], sub[0], sub[1])};
        }
        // Envelope/derau terkoreksi delta-waktu lalu
        // didekuantisasi per kanal. Pada kopling env/noise
        // unsur adalah tengah dan balance; keduanya
        // dikoreksi terhadap bingkai lama masing-masing
        // dulu, baru didekuantisasi sebagai rasio kiri/kanan
        // (MesinSbrEnvelope.dekuantisasiKopling).
        MesinSbr.Grid g0 = u.grid[0];
        double[][][][] eqKanal = new double[kanal][][][];
        if (u.kopling && kanal == 2) {
            int[][] envTengah = MesinSbrEnvelope.koreksiWaktu(
                    u.env[0], g0.dfEnv, keadaan.envLama[0]);
            int[][] envBalance = MesinSbrEnvelope.koreksiWaktu(
                    u.env[1], u.grid[1].dfEnv, keadaan.envLama[1]);
            int[][] noiseTengah = MesinSbrEnvelope.koreksiWaktu(
                    u.noise[0], g0.dfNoise, keadaan.noiseLama[0]);
            int[][] noiseBalance = MesinSbrEnvelope.koreksiWaktu(
                    u.noise[1], u.grid[1].dfNoise,
                    keadaan.noiseLama[1]);
            keadaan.envLama[0] =
                    envTengah[envTengah.length - 1].clone();
            keadaan.envLama[1] =
                    envBalance[envBalance.length - 1].clone();
            keadaan.noiseLama[0] =
                    noiseTengah[noiseTengah.length - 1].clone();
            keadaan.noiseLama[1] =
                    noiseBalance[noiseBalance.length - 1].clone();
            eqKanal = MesinSbrEnvelope.dekuantisasiKopling(u,
                    envTengah, envBalance,
                    noiseTengah, noiseBalance);
        } else {
            for (int c = 0; c < kanal; c++) {
                MesinSbr.Grid g =
                        u.grid[Math.min(c, u.grid.length - 1)];
                int[][] env = MesinSbrEnvelope.koreksiWaktu(
                        u.env[c], g.dfEnv, keadaan.envLama[c]);
                int[][] noise = MesinSbrEnvelope.koreksiWaktu(
                        u.noise[c], g.dfNoise,
                        keadaan.noiseLama[c]);
                keadaan.envLama[c] =
                        env[env.length - 1].clone();
                keadaan.noiseLama[c] =
                        noise[noise.length - 1].clone();
                eqKanal[c] = MesinSbrEnvelope.dekuantisasi(u,
                        env, noise, c);
            }
        }
        float[][] keluar = new float[kanal][];
        for (int c = 0; c < kanal; c++)
            keluar[c] = prosesKanal(keadaan, u, inti[c], c,
                    eqKanal[c][0], eqKanal[c][1]);
        keadaan.bingkai++;
        return keluar;
    }

    private static float[] prosesKanal(Keadaan keadaan,
                                       MesinSbr.Unsur u,
                                       float[] inti, int c,
                                       double[][] env,
                                       double[][] noise) {
        float[][][] sub = buatSubband(keadaan, u, inti, c,
                env, noise);
        return MesinSbrQmf.sintesis(keadaan.qmf[c], sub[0], sub[1]);
    }

    /** Subband QMF 64 hasil SBR satu kanal: {nyata, khayal}. */
    private static float[][][] buatSubband(Keadaan keadaan,
                                           MesinSbr.Unsur u,
                                           float[] inti, int c) {
        // Jalur mono/PS: koreksi delta-waktu kanal tunggal.
        MesinSbr.Grid g = u.grid[Math.min(c, u.grid.length - 1)];
        int[][] env = MesinSbrEnvelope.koreksiWaktu(u.env[c],
                g.dfEnv, keadaan.envLama[c]);
        int[][] noise = MesinSbrEnvelope.koreksiWaktu(
                u.noise[c], g.dfNoise, keadaan.noiseLama[c]);
        keadaan.envLama[c] = env[env.length - 1].clone();
        keadaan.noiseLama[c] = noise[noise.length - 1].clone();
        double[][][] eq = MesinSbrEnvelope.dekuantisasi(u,
                env, noise, c);
        return buatSubband(keadaan, u, inti, c, eq[0], eq[1]);
    }

    private static float[][][] buatSubband(Keadaan keadaan,
                                           MesinSbr.Unsur u,
                                           float[] inti, int c,
                                           double[][] env,
                                           double[][] noise) {
        MesinSbr.Tabel t = u.tabel;
        MesinSbr.Grid g = u.grid[Math.min(c, u.grid.length - 1)];

        float[][] xRe = new float[32][32];
        float[][] xIm = new float[32][32];
        MesinSbrQmf.analisis(keadaan.qmf[c], inti, xRe, xIm);

        // Pembangkitan HF: tambalan band rendah ke band tinggi.
        float[][] yRe = new float[32][64];
        float[][] yIm = new float[32][64];
        for (int l = 0; l < 32; l++)
            for (int k = 0; k < Math.min(t.kx, 32); k++) {
                yRe[l][k] = xRe[l][k];
                yIm[l][k] = xIm[l][k];
            }
        double[][] alfa = hitungAlfa(keadaan, xRe, xIm, c);
        for (int[] tambal : t.tambalan) {
            for (int x = 0; x < tambal[2]; x++) {
                int k = tambal[0] + x;
                int p = tambal[1] + x;
                if (k >= 64 || p >= 32) continue;
                int bandDerau = bandUntuk(t.fNoise, k);
                int mode = u.invf[c][Math.min(bandDerau,
                        u.invf[c].length - 1)];
                int modeLama = keadaan.invfLama[c] != null
                        ? keadaan.invfLama[c][Math.min(bandDerau,
                                keadaan.invfLama[c].length - 1)]
                        : mode;
                double bw = BW[modeLama & 3][mode & 3];
                for (int l = 0; l < 32; l++) {
                    double re = xRe[l][p], im = xIm[l][p];
                    if (bw > 0 && alfa[p] != null) {
                        double[] s1 = slotLama(keadaan, xRe, xIm,
                                c, l - 1, p);
                        double[] s2 = slotLama(keadaan, xRe, xIm,
                                c, l - 2, p);
                        // (a0*s1 + a1*s2) kompleks, diskala bw^2/bw.
                        double a0r = alfa[p][0], a0i = alfa[p][1];
                        double a1r = alfa[p][2], a1i = alfa[p][3];
                        re += bw * (a0r * s1[0] - a0i * s1[1])
                                + bw * bw * (a1r * s2[0] - a1i * s2[1]);
                        im += bw * (a0r * s1[1] + a0i * s1[0])
                                + bw * bw * (a1r * s2[1] + a1i * s2[0]);
                    }
                    yRe[l][k] = (float) re;
                    yIm[l][k] = (float) im;
                }
            }
        }
        keadaan.invfLama[c] = u.invf[c].clone();
        keadaan.qmf[c].xLamaNyata = xRe;
        keadaan.qmf[c].xLamaKhayal = xIm;

        sesuaikanEnvelope(keadaan, u, g, env, noise, yRe, yIm, c);
        return new float[][][]{yRe, yIm};
    }

    private static double[] slotLama(Keadaan keadaan, float[][] xRe,
                                     float[][] xIm, int c, int l,
                                     int p) {
        if (l >= 0) return new double[]{xRe[l][p], xIm[l][p]};
        float[][] lamaRe = keadaan.qmf[c].xLamaNyata;
        float[][] lamaIm = keadaan.qmf[c].xLamaKhayal;
        if (lamaRe == null) return new double[]{0, 0};
        int idx = 32 + l;
        return new double[]{lamaRe[idx][p], lamaIm[idx][p]};
    }

    /**
     * Koefisien LPC orde-2 per band rendah dari kovarians
     * slot kini dan sebelumnya, untuk penyaring invers.
     * Hasil per band {a0 nyata, a0 khayal, a1 nyata, a1 khayal}
     * dengan x[l] + a0 x[l-1] + a1 x[l-2] memutihkan sinyal.
     */
    private static double[][] hitungAlfa(Keadaan keadaan,
                                         float[][] xRe, float[][] xIm,
                                         int c) {
        double[][] alfa = new double[32][];
        for (int p = 0; p < 32; p++) {
            double r0 = 0, r1r = 0, r1i = 0, r2r = 0, r2i = 0;
            for (int l = 0; l < 32; l++) {
                double re = xRe[l][p], im = xIm[l][p];
                double[] s1 = slotLama(keadaan, xRe, xIm, c, l - 1, p);
                double[] s2 = slotLama(keadaan, xRe, xIm, c, l - 2, p);
                r0 += re * re + im * im;
                r1r += re * s1[0] + im * s1[1];
                r1i += im * s1[0] - re * s1[1];
                r2r += re * s2[0] + im * s2[1];
                r2i += im * s2[0] - re * s2[1];
            }
            if (r0 <= 1e-12) continue;
            // Selesaikan [r0 r1*; r1 r0] a = [-r1; -r2].
            double det = r0 * r0 - (r1r * r1r + r1i * r1i);
            if (Math.abs(det) < 1e-9 * r0 * r0) continue;
            double a0r = (-r1r * r0 + (r1r * r2r - r1i * r2i)) / det;
            double a0i = (-r1i * r0 + (r1r * r2i + r1i * r2r)) / det;
            double a1r = (-r2r * r0 + (r1r * r1r - r1i * r1i)) / det;
            double a1i = (-r2i * r0 + 2 * r1r * r1i) / det;
            // Batasi kestabilan.
            double m0 = Math.hypot(a0r, a0i), m1 = Math.hypot(a1r, a1i);
            if (m0 > 2) { a0r *= 2 / m0; a0i *= 2 / m0; }
            if (m1 > 1) { a1r /= m1; a1i /= m1; }
            alfa[p] = new double[]{a0r, a0i, a1r, a1i};
        }
        return alfa;
    }

    private static int bandUntuk(int[] f, int k) {
        int b = 0;
        while (b < f.length - 2 && k >= f[b + 1]) b++;
        return b;
    }

    private static void sesuaikanEnvelope(Keadaan keadaan,
                                          MesinSbr.Unsur u,
                                          MesinSbr.Grid g,
                                          double[][] env,
                                          double[][] noise,
                                          float[][] yRe, float[][] yIm,
                                          int c) {
        MesinSbr.Tabel t = u.tabel;
        // Gain/derau/sinusoid per slot dan band QMF.
        double[][] gain = new double[32][64];
        double[][] gainDerau = new double[32][64];
        double[][] gainSinus = new double[32][64];
        for (int l = 0; l < 32; l++)
            Arrays.fill(gain[l], 1.0);
        for (int e = 0; e < g.le; e++) {
            int slotAwal = Math.max(0, Math.min(31, g.tE[e] * 2));
            int slotAkhir = Math.max(slotAwal + 1,
                    Math.min(32, g.tE[e + 1] * 2));
            if (e == 0) slotAwal = 0;
            if (e == g.le - 1) slotAkhir = 32;
            int[] f = g.freqRes[e] != 0 ? t.fHigh : t.fLow;
            int nBand = f.length - 1;
            double[] eOrig = new double[nBand];
            double[] eEst = new double[nBand];
            double[] qOrig = new double[nBand];
            double[] gainBand = new double[nBand];
            double[] derauBand = new double[nBand];
            double[] sinusBand = new double[nBand];
            for (int b = 0; b < nBand; b++) {
                int kAwal = f[b], kAkhir = Math.min(64, f[b + 1]);
                double jumlah = 0;
                int hitung = 0;
                for (int l = slotAwal; l < slotAkhir; l++)
                    for (int k = kAwal; k < kAkhir; k++) {
                        jumlah += yRe[l][k] * yRe[l][k]
                                + yIm[l][k] * yIm[l][k];
                        hitung++;
                    }
                eEst[b] = hitung > 0 ? jumlah / hitung : 0;
                // Energi hasil dekuantisasi MesinSbrEnvelope
                // (normalisasi QMF aplikasi ini).
                eOrig[b] = env[e][Math.min(b, env[e].length - 1)];
                int bandDerau = bandUntuk(t.fNoise,
                        (kAwal + kAkhir - 1) / 2);
                int envDerau = envDerauUntuk(g, e);
                qOrig[b] = noise[envDerau][Math.min(bandDerau,
                        noise[envDerau].length - 1)];
                boolean sinus = false;
                if (u.harmonik[c] != null) {
                    int bandTinggi = bandUntuk(t.fHigh,
                            (kAwal + kAkhir - 1) / 2);
                    sinus = bandTinggi < u.harmonik[c].length
                            && u.harmonik[c][bandTinggi];
                }
                double delta = sinus ? 1 : 0;
                gainBand[b] = eEst[b] > 1e-12
                        ? Math.sqrt(eOrig[b] * (1 - delta)
                                / ((1 + qOrig[b]) * eEst[b]))
                        : 0;
                derauBand[b] = Math.sqrt(eOrig[b] * qOrig[b]
                        / (1 + qOrig[b]));
                sinusBand[b] = Math.sqrt(eOrig[b] * delta
                        / (1 + qOrig[b]));
            }
            batasiGain(u, t, f, eOrig, eEst, gainBand, derauBand,
                    sinusBand);
            for (int b = 0; b < nBand; b++) {
                int kAwal = f[b], kAkhir = Math.min(64, f[b + 1]);
                for (int l = slotAwal; l < slotAkhir; l++)
                    for (int k = kAwal; k < kAkhir; k++) {
                        gain[l][k] = gainBand[b];
                        gainDerau[l][k] = derauBand[b];
                        gainSinus[l][k] = sinusBand[b];
                    }
            }
        }
        if (u.kepala.smoothingMode != 0)
            haluskanGain(keadaan, gain, c);
        // Terapkan gain + derau + sinusoid ke band HF.
        MesinSbrQmf.Keadaan qmf = keadaan.qmf[c];
        for (int l = 0; l < 32; l++) {
            for (int k = t.kx; k < t.k2 && k < 64; k++) {
                double re = yRe[l][k] * gain[l][k];
                double im = yIm[l][k] * gain[l][k];
                if (gainDerau[l][k] > 0) {
                    int idx = qmf.indeksDerau & 511;
                    qmf.indeksDerau++;
                    re += gainDerau[l][k]
                            * MesinSbrQmfTabel.TABEL_DERAU[idx * 2];
                    im += gainDerau[l][k]
                            * MesinSbrQmfTabel.TABEL_DERAU[idx * 2 + 1];
                }
                if (gainSinus[l][k] > 0) {
                    double fase = Math.PI * (k + 0.5) * l;
                    re += gainSinus[l][k] * Math.cos(fase);
                    im += gainSinus[l][k] * Math.sin(fase);
                }
                yRe[l][k] = (float) re;
                yIm[l][k] = (float) im;
            }
            for (int k = t.k2; k < 64; k++) {
                yRe[l][k] = 0;
                yIm[l][k] = 0;
            }
        }
    }

    private static int envDerauUntuk(MesinSbr.Grid g, int e) {
        if (g.lq == 1) return 0;
        int tengahSlot = (g.tE[e] + g.tE[e + 1]) / 2;
        return tengahSlot < g.tQ[1] ? 0 : 1;
    }

    /** Limiter gain per band limiter + faktor boost. */
    private static void batasiGain(MesinSbr.Unsur u, MesinSbr.Tabel t,
                                   int[] f, double[] eOrig,
                                   double[] eEst, double[] gain,
                                   double[] derau, double[] sinus) {
        double lim = GAIN_LIMITER[u.kepala.limiterGains & 3];
        for (int lb = 0; lb < t.fLim.length - 1; lb++) {
            double jumlahOrig = 0, jumlahEst = 0;
            for (int b = 0; b < f.length - 1; b++) {
                int tengah = (f[b] + f[b + 1] - 1) / 2;
                if (bandUntuk(t.fLim, tengah) != lb) continue;
                jumlahOrig += eOrig[b] * (f[b + 1] - f[b]);
                jumlahEst += eEst[b] * (f[b + 1] - f[b]);
            }
            if (jumlahEst <= 1e-12) continue;
            double gainMaks = lim * Math.sqrt(jumlahOrig / jumlahEst);
            for (int b = 0; b < f.length - 1; b++) {
                int tengah = (f[b] + f[b + 1] - 1) / 2;
                if (bandUntuk(t.fLim, tengah) == lb)
                    gain[b] = Math.min(gain[b], gainMaks);
            }
            double jumlahHasil = 0;
            for (int b = 0; b < f.length - 1; b++) {
                int tengah = (f[b] + f[b + 1] - 1) / 2;
                if (bandUntuk(t.fLim, tengah) != lb) continue;
                jumlahHasil += (gain[b] * gain[b] * eEst[b]
                        + derau[b] * derau[b]
                        + sinus[b] * sinus[b]) * (f[b + 1] - f[b]);
            }
            if (jumlahHasil <= 1e-12) continue;
            double boost = Math.sqrt(jumlahOrig / jumlahHasil);
            boost = Math.min(boost, 1.5848931924611136);
            for (int b = 0; b < f.length - 1; b++) {
                int tengah = (f[b] + f[b + 1] - 1) / 2;
                if (bandUntuk(t.fLim, tengah) != lb) continue;
                gain[b] *= boost;
                derau[b] *= boost;
                sinus[b] *= boost;
            }
        }
    }

    /** Penghalusan gain antar-slot (filter H_HALUS kausal). */
    private static void haluskanGain(Keadaan keadaan,
                                     double[][] gain, int c) {
        float[] lama = keadaan.qmf[c].gainLama;
        double[][] hasil = new double[32][64];
        for (int l = 0; l < 32; l++) {
            for (int k = 0; k < 64; k++) {
                double jumlah = H_HALUS[0] * gain[l][k];
                for (int i = 1; i < 5; i++) {
                    double v = l - i >= 0 ? gain[l - i][k]
                            : lama != null ? lama[k] : gain[l][k];
                    jumlah += H_HALUS[i] * v;
                }
                hasil[l][k] = jumlah;
            }
        }
        for (int l = 0; l < 32; l++)
            System.arraycopy(hasil[l], 0, gain[l], 0, 64);
        if (keadaan.qmf[c].gainLama == null)
            keadaan.qmf[c].gainLama = new float[64];
        for (int k = 0; k < 64; k++)
            keadaan.qmf[c].gainLama[k] = (float) gain[31][k];
    }
}
