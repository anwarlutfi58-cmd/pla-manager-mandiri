package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Envelope dan derau SBR tulisan sendiri: Huffman selisih
 * frekuensi/waktu, koreksi delta-waktu antar-bingkai, dan
 * dekuantisasi energi/derau termasuk kopling tengah/balance.
 * Grid/kepala/ekstensi ada di MesinSbr.
 */
final class MesinSbrEnvelope {
    private MesinSbrEnvelope() {}

    // Huffman SBR: indeks tabel digeser jadi nilai delta.
    static int huffman(MesinAacBit.Bit br, byte[] bit,
                               int[] kode, int geser)
            throws IOException {
        int nilai = 0, panjang = 0;
        while (panjang < 24) {
            nilai = (nilai << 1) | br.ambil(1);
            panjang++;
            for (int i = 0; i < bit.length; i++)
                if (bit[i] == panjang && kode[i] == nilai)
                    return i - geser;
        }
        throw new IOException("Kode Huffman SBR tidak dikenal");
    }

    /**
     * Envelope satu kanal. ampRes 1 berarti langkah 3 dB,
     * 0 berarti 1,5 dB; FIXFIX satu envelope selalu 1,5 dB.
     * balance=true membaca nilai keseimbangan kopling.
     * Selisih waktu envelope pertama dibiarkan sebagai delta;
     * MesinSbrSintesis yang menambah envelope bingkai lama.
     */
    static int[][] bacaEnvelope(MesinAacBit.Bit br, MesinSbr.Unsur u,
                                        int kanal, boolean balance)
            throws IOException {
        MesinSbr.Grid g = u.grid[kanal];
        boolean tigaDb = u.kepala.ampRes != 0
                && !(g.kelas == 0 && g.le == 1);
        int geser = balance ? (tigaDb ? 12 : 24)
                : (tigaDb ? 31 : 60);
        byte[] bitF = balance
                ? (tigaDb ? MesinSbrTabel.ENV_F_BAL_30_BITS
                        : MesinSbrTabel.ENV_F_BAL_15_BITS)
                : (tigaDb ? MesinSbrTabel.ENV_F_30_BITS
                        : MesinSbrTabel.ENV_F_15_BITS);
        int[] kodeF = balance
                ? (tigaDb ? MesinSbrTabel.ENV_F_BAL_30_CODES
                        : MesinSbrTabel.ENV_F_BAL_15_CODES)
                : (tigaDb ? MesinSbrTabel.ENV_F_30_CODES
                        : MesinSbrTabel.ENV_F_15_CODES);
        byte[] bitT = balance
                ? (tigaDb ? MesinSbrTabel.ENV_T_BAL_30_BITS
                        : MesinSbrTabel.ENV_T_BAL_15_BITS)
                : (tigaDb ? MesinSbrTabel.ENV_T_30_BITS
                        : MesinSbrTabel.ENV_T_15_BITS);
        int[] kodeT = balance
                ? (tigaDb ? MesinSbrTabel.ENV_T_BAL_30_CODES
                        : MesinSbrTabel.ENV_T_BAL_15_CODES)
                : (tigaDb ? MesinSbrTabel.ENV_T_30_CODES
                        : MesinSbrTabel.ENV_T_15_CODES);
        int[][] env = new int[g.le][];
        for (int l = 0; l < g.le; l++) {
            int n = g.freqRes[l] != 0 ? u.tabel.nHigh : u.tabel.nLow;
            env[l] = new int[n];
            if (g.dfEnv[l] == 0) { // selisih frekuensi
                env[l][0] = br.ambil(balance
                        ? (tigaDb ? 5 : 6) : (tigaDb ? 6 : 7));
                for (int i = 1; i < n; i++)
                    env[l][i] = env[l][i - 1]
                            + huffman(br, bitF, kodeF, geser);
            } else { // selisih waktu
                for (int i = 0; i < n; i++) {
                    int delta = huffman(br, bitT, kodeT, geser);
                    int dasar = l > 0 && env[l - 1].length == n
                            ? env[l - 1][i] : 0;
                    env[l][i] = dasar + delta;
                }
            }
        }
        // Balance kopling dikodekan dalam langkah dua:
        // nilai awal dan selisihnya dikali dua (pan = 12
        // pada 3 dB, 24 pada 1,5 dB).
        if (balance)
            for (int[] e : env)
                for (int i = 0; i < e.length; i++) e[i] *= 2;
        return env;
    }

    /**
     * Derau satu kanal. Selisih frekuensi memakai tabel
     * Huffman envelope 3 dB (balance: tabel balance 3 dB),
     * selisih waktu memakai tabel derau.
     */
    static int[][] bacaNoise(MesinAacBit.Bit br, MesinSbr.Unsur u,
                                     int kanal, boolean balance)
            throws IOException {
        MesinSbr.Grid g = u.grid[kanal];
        int geser = balance ? 12 : 31;
        int[][] noise = new int[g.lq][];
        for (int l = 0; l < g.lq; l++) {
            noise[l] = new int[u.tabel.nQ];
            if (g.dfNoise[l] == 0) {
                noise[l][0] = br.ambil(5);
                for (int i = 1; i < u.tabel.nQ; i++)
                    noise[l][i] = noise[l][i - 1] + huffman(br,
                            balance
                                    ? MesinSbrTabel.ENV_F_BAL_30_BITS
                                    : MesinSbrTabel.ENV_F_30_BITS,
                            balance
                                    ? MesinSbrTabel.ENV_F_BAL_30_CODES
                                    : MesinSbrTabel.ENV_F_30_CODES,
                            geser);
            } else {
                for (int i = 0; i < u.tabel.nQ; i++) {
                    int delta = huffman(br,
                            balance
                                    ? MesinSbrTabel.NOISE_T_BAL_30_BITS
                                    : MesinSbrTabel.NOISE_T_30_BITS,
                            balance
                                    ? MesinSbrTabel.NOISE_T_BAL_30_CODES
                                    : MesinSbrTabel.NOISE_T_30_CODES,
                            geser);
                    noise[l][i] = (l > 0 ? noise[l - 1][i] : 0)
                            + delta;
                }
            }
        }
        if (balance)
            for (int[] e : noise)
                for (int i = 0; i < e.length; i++) e[i] *= 2;
        return noise;
    }

    /** Envelope pertama selisih-waktu ditambah envelope lama. */
    static int[][] koreksiWaktu(int[][] nilai, int[] df,
                                int[] lama) {
        if (lama == null || df.length == 0 || df[0] == 0)
            return nilai;
        int[][] hasil = new int[nilai.length][];
        for (int i = 0; i < nilai.length; i++)
            hasil[i] = nilai[i].clone();
        for (int i = 0; i < hasil[0].length; i++) {
            int j = lama.length == hasil[0].length ? i
                    : Math.min(lama.length - 1,
                            i * lama.length / hasil[0].length);
            hasil[0][i] += lama[j];
        }
        return hasil;
    }

    private static boolean tigaDb(MesinSbr.Unsur u) {
        return tigaDb(u, 0);
    }

    /**
     * Langkah envelope kanal tertentu: FIXFIX satu envelope
     * selalu 1,5 dB walau ampRes 3 dB. Grid tiap kanal bisa
     * berbeda pada unsur tidak kopling (mis. kiri dua
     * envelope, kanan FIXFIX satu envelope), jadi skala
     * tidak boleh dipinjam dari grid kanal pertama — kanan
     * WishI-48kSBR dulu dihitung 3 dB sehingga HF-nya
     * meledak pada bingkai seperti itu.
     */
    private static boolean tigaDb(MesinSbr.Unsur u, int kanal) {
        MesinSbr.Grid g = u.grid[Math.min(kanal,
                u.grid.length - 1)];
        return u.kepala.ampRes != 0
                && !(g.kelas == 0 && g.le == 1);
    }

    /**
     * Dekuantisasi satu kanal bukan kopling menjadi
     * {energi envelope, rasio derau} dalam normalisasi QMF
     * aplikasi ini: energi spesifikasi 64*2^(v*alfa) dibagi
     * 2^32, alfa 1 untuk langkah 3 dB dan 0,5 untuk 1,5 dB;
     * derau 2^(6-v).
     */
    static double[][][] dekuantisasi(MesinSbr.Unsur u,
                                     int[][] env, int[][] noise,
                                     int kanal) {
        double alfa = tigaDb(u, kanal) ? 1.0 : 0.5;
        double[][] e = new double[env.length][];
        for (int l = 0; l < env.length; l++) {
            e[l] = new double[env[l].length];
            for (int i = 0; i < env[l].length; i++)
                e[l][i] = Math.pow(2, env[l][i] * alfa - 26);
        }
        double[][] q = new double[noise.length][];
        for (int l = 0; l < noise.length; l++) {
            q[l] = new double[noise[l].length];
            for (int i = 0; i < noise[l].length; i++)
                q[l][i] = Math.pow(2, 6 - noise[l][i]);
        }
        return new double[][][]{e, q};
    }

    /**
     * Dekuantisasi kopling: sinyal pertama adalah rata-rata
     * energi kiri/kanan, sinyal kedua rasio (balance), bukan
     * selisih. Energi kiri =
     * 2^(tengah*alfa-25)/(1+2^((pan-balance)*alfa)) dan
     * kanan penyebutnya dibalik, pan 12 (3 dB) atau 24
     * (1,5 dB); pada balance=pan keduanya sama dengan
     * dekuantisasi biasa. Derau sama dengan pan 12 dan
     * pembilang 2^(7-tengah). Hasil {kiri, kanan}, masing-
     * masing {energi, derau} seperti dekuantisasi().
     */
    static double[][][][] dekuantisasiKopling(MesinSbr.Unsur u,
            int[][] envTengah, int[][] envBalance,
            int[][] noiseTengah, int[][] noiseBalance) {
        double alfa = tigaDb(u) ? 1.0 : 0.5;
        double pan = tigaDb(u) ? 12 : 24;
        double[][][][] hasil = new double[2][2][][];
        for (int c = 0; c < 2; c++) {
            double tanda = c == 0 ? 1 : -1;
            double[][] e = new double[envTengah.length][];
            for (int l = 0; l < envTengah.length; l++) {
                e[l] = new double[envTengah[l].length];
                for (int i = 0; i < e[l].length; i++)
                    e[l][i] = Math.pow(2,
                            envTengah[l][i] * alfa - 25)
                            / (1 + Math.pow(2, tanda
                                    * (pan - envBalance[l][i])
                                    * alfa));
            }
            double[][] q = new double[noiseTengah.length][];
            for (int l = 0; l < noiseTengah.length; l++) {
                q[l] = new double[noiseTengah[l].length];
                for (int i = 0; i < q[l].length; i++)
                    q[l][i] = Math.pow(2, 7 - noiseTengah[l][i])
                            / (1 + Math.pow(2, tanda
                                    * (12 - noiseBalance[l][i])));
            }
            hasil[c][0] = e;
            hasil[c][1] = q;
        }
        return hasil;
    }
}
