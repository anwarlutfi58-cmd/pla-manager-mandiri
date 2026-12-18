package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Dekoder Musepack SV7 tulisan sendiri: kepala 200 bit, bingkai
 * 1152 sampel/kanal, 32 subband x 36 sampel, resolusi Huffman,
 * bendera mid/side, pemilih+selisih scalefactor (keadaan antar
 * bingkai), sampel Huffman/plain, substitusi noise, matriks
 * mid/side, lalu sintesis polyphase 32 band dengan prototipe
 * rancangan sendiri yang sama dengan MesinMp3 (sinc Kaiser) —
 * bukan tabel jendela dekoder resmi, jadi keluaran lossy ini
 * terukur nada/amplitudonya, bukan bit-persis dekoder resmi.
 * SV8 (MPCK) didekode MesinDekodeMpcSv8; SV1-6 belum,
 * disebut apa adanya.
 * Konsumsi bit tiap bingkai diperiksa persis terhadap panjang
 * 20-bit di kepala bingkainya.
 */
final class MesinDekodeMpc {
    private MesinDekodeMpc() {}

    // CC[res+1]: langkah kuantisasi per resolusi -1..17.
    static final double[] CC = {
            111.285962475327, 65536, 21845.333333333332, 13107.2,
            9362.285714285714, 7281.777777777777, 4369.066666666666,
            2114.064516129032, 1040.253968253968, 516.031496062992,
            257.003921568627, 128.25048923679, 64.062561094819,
            32.015632633121, 16.003907203907, 8.000976681723,
            4.000244155527, 2.000061037018, 1.000015259021};
    private static final int[] FS = {44100, 48000, 37800, 32000};

    /** Pembaca bit SV7: kata 32-bit LE, bit dibaca dari MSB. */
    static final class Bit {
        final byte[] b;
        final int awal; // byte awal aliran (tanda MP+)
        long pos;       // posisi bit dari awal
        Bit(byte[] b, int awal, long pos) {
            this.b = b; this.awal = awal; this.pos = pos;
        }
        int baca(int n) throws IOException {
            int v = 0;
            for (int i = 0; i < n; i++) {
                long p = pos++;
                int kata = (int) (p / 32);
                int byteDiKata = (int) ((p % 32) / 8);
                int idx = awal + kata * 4 + (3 - byteDiKata);
                if (idx < 0 || idx >= b.length)
                    throw new IOException("Aliran MPC SV7 terpotong");
                v = (v << 1) | ((b[idx] >> (7 - (int) (p % 8))) & 1);
            }
            return v;
        }
    }

    private static Map<String, Integer> tabel(String s) {
        Map<String, Integer> m = new HashMap<>();
        for (String e : s.split(",")) {
            int titik = e.indexOf(':');
            m.put(e.substring(0, titik),
                    Integer.valueOf(e.substring(titik + 1)));
        }
        return m;
    }

    private static final Map<String, Integer> HDR =
            tabel(MesinDekodeMpcTabel.HDR);
    private static final Map<String, Integer> SCFI =
            tabel(MesinDekodeMpcTabel.SCFI);
    private static final Map<String, Integer> DSCF =
            tabel(MesinDekodeMpcTabel.DSCF);
    private static final Map<String, Integer>[][] Q = buatQ();

    @SuppressWarnings("unchecked")
    private static Map<String, Integer>[][] buatQ() {
        String[][] s = {
                {MesinDekodeMpcTabel.Q1T0, MesinDekodeMpcTabel.Q1T1},
                {MesinDekodeMpcTabel.Q2T0, MesinDekodeMpcTabel.Q2T1},
                {MesinDekodeMpcTabel.Q3T0, MesinDekodeMpcTabel.Q3T1},
                {MesinDekodeMpcTabel.Q4T0, MesinDekodeMpcTabel.Q4T1},
                {MesinDekodeMpcTabel.Q5T0, MesinDekodeMpcTabel.Q5T1},
                {MesinDekodeMpcTabel.Q6T0, MesinDekodeMpcTabel.Q6T1},
                {MesinDekodeMpcTabel.Q7T0, MesinDekodeMpcTabel.Q7T1}};
        Map<String, Integer>[][] q = new Map[7][2];
        for (int i = 0; i < 7; i++)
            for (int j = 0; j < 2; j++) q[i][j] = tabel(s[i][j]);
        return q;
    }

    private static int huff(Bit bit, Map<String, Integer> tabel)
            throws IOException {
        StringBuilder kode = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            kode.append(bit.baca(1) == 0 ? '0' : '1');
            Integer v = tabel.get(kode.toString());
            if (v != null) return v;
        }
        throw new IOException("Kode Huffman MPC SV7 tidak dikenal");
    }

    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai)
            throws IOException {
        if (MesinDekodePcm.teks(b, mulai, "MPCK"))
            return MesinDekodeMpcSv8.dekode(b, mulai);
        if (!MesinDekodePcm.teks(b, mulai, "MP+") || mulai + 25 > b.length)
            throw new IOException("Bukan berkas Musepack SV7");
        int versi = b[mulai + 3] & 0xF;
        if (versi != 7)
            throw new IOException("Musepack versi aliran " + versi
                    + " belum bisa didekode sendiri (baru SV7)");
        long jumlahBingkai = MesinDekodePcm.le32u(b, mulai + 4);
        long bendera = MesinDekodePcm.le32u(b, mulai + 8);
        boolean intensitas = (bendera >>> 31) != 0;
        boolean midSide = ((bendera >>> 30) & 1) != 0;
        int bandMaks = (int) ((bendera >>> 24) & 0x3F);
        int fs = FS[(int) ((bendera >>> 16) & 3)];
        if (intensitas)
            throw new IOException("Musepack SV7 intensity stereo "
                    + "belum bisa didekode sendiri");
        if (bandMaks > 31 || jumlahBingkai < 1
                || jumlahBingkai > 2_000_000)
            throw new IOException("Kepala MPC SV7 tidak masuk akal");
        // Gapless: kata di byte 20, bit dibaca dari MSB kata LE.
        Bit kepala = new Bit(b, mulai, 20L * 8);
        boolean gapless = kepala.baca(1) != 0;
        int bingkaiTerakhir = kepala.baca(11);
        long totalSampel = gapless
                ? jumlahBingkai * 1152
                        - (1152 - (bingkaiTerakhir == 0
                                ? 1152 : bingkaiTerakhir))
                : jumlahBingkai * 1152 - 481;
        if (totalSampel < 0) totalSampel = 0;

        Sintesis sintesis = new Sintesis();
        int[][] scfLama = new int[2][32];
        long acak = 0xDEADBEEFL;
        // Satu bingkai ekstra untuk menguras tunda filterbank.
        int bingkaiDibaca = (int) jumlahBingkai + 1;
        double[] semua = new double[bingkaiDibaca * 1152 * 2];
        long posBit = 200;
        int bingkaiSelesai = 0;
        for (int f = 0; f < bingkaiDibaca; f++) {
            Bit bit = new Bit(b, mulai, posBit);
            int panjang;
            try {
                panjang = bit.baca(20);
            } catch (IOException e) {
                if (f < jumlahBingkai) throw e;
                break;
            }
            long awalIsi = bit.pos;
            double[][][] sub = new double[2][32][36];
            try {
                acak = dekodeBingkai(bit, bandMaks, midSide,
                        scfLama, sub, acak);
            } catch (IOException e) {
                if (f < jumlahBingkai) throw e;
                break; // bingkai penguras tidak ada/rusak: berhenti
            }
            if (bit.pos - awalIsi != panjang) {
                if (f < jumlahBingkai)
                    throw new IOException("Bingkai MPC SV7 ke-" + f
                            + " memakai " + (bit.pos - awalIsi)
                            + " bit, kepalanya menyatakan " + panjang);
                break;
            }
            sintesis.bingkai(sub, semua);
            bingkaiSelesai++;
            posBit = awalIsi + panjang;
            if (f == jumlahBingkai - 1 && gapless) {
                // 11-bit panjang bingkai terakhir sesudah isi.
                Bit ekor = new Bit(b, mulai, posBit);
                try {
                    int akhir = ekor.baca(11);
                    if (akhir > 0 && akhir <= 1152)
                        totalSampel = (jumlahBingkai - 1) * 1152L + akhir;
                    posBit += 11;
                } catch (IOException abaikan) {
                    // Panjang dari kepala tetap dipakai.
                }
            }
        }
        if (bingkaiSelesai < jumlahBingkai)
            throw new IOException("Berkas MPC SV7 terpotong di "
                    + "bingkai " + bingkaiSelesai);
        // Sintesis sendiri tundanya 481 sampel lebih kecil dari
        // sintesis resmi (terukur lawan ffmpeg pada fixture yang
        // sama: geser tepat 962 = 481 buang + 481 tunda), jadi
        // keluaran dimulai dari sampel sintesis pertama, bukan
        // membuang 481 seperti dekoder resmi.
        int keluar = (int) Math.min(totalSampel,
                (long) bingkaiSelesai * 1152);
        if (keluar < 0) keluar = 0;
        float[] pcm = new float[keluar * 2];
        for (int i = 0; i < keluar * 2; i++)
            pcm[i] = MesinDekodePcm.jepit((float) semua[i]);
        MesinDekodePcm.Hasil h = new MesinDekodePcm.Hasil();
        h.pcm = pcm;
        h.fs = fs;
        h.kanalAsli = 2;
        h.format = "Musepack SV7";
        return h;
    }

    /** Isi sub[kanal][band][36]; kembalikan keadaan acak noise. */
    private static long dekodeBingkai(Bit bit, int bandMaks,
            boolean midSide, int[][] scfLama, double[][][] sub,
            long acak) throws IOException {
        int[][] res = new int[32][2];
        boolean[] ms = new boolean[32];
        int bandTerpakai = -1;
        for (int band = 0; band <= bandMaks; band++) {
            for (int ch = 0; ch < 2; ch++) {
                if (band == 0) {
                    res[band][ch] = bit.baca(4);
                } else {
                    int t = huff(bit, HDR);
                    res[band][ch] = t == 4 ? bit.baca(4)
                            : res[band - 1][ch] + t;
                }
                if (res[band][ch] < -1 || res[band][ch] > 17)
                    throw new IOException(
                            "Resolusi MPC SV7 tidak masuk akal: "
                                    + res[band][ch]);
            }
            if (res[band][0] != 0 || res[band][1] != 0) {
                bandTerpakai = band;
                if (midSide) ms[band] = bit.baca(1) != 0;
            }
        }
        int[][] scfi = new int[32][2];
        for (int band = 0; band <= bandTerpakai; band++)
            for (int ch = 0; ch < 2; ch++)
                if (res[band][ch] != 0)
                    scfi[band][ch] = huff(bit, SCFI);
        int[][][] scf = new int[32][2][3];
        for (int band = 0; band <= bandTerpakai; band++) {
            for (int ch = 0; ch < 2; ch++) {
                if (res[band][ch] == 0) continue;
                scf[band][ch][0] = skala(bit, scfLama[ch][band]);
                switch (scfi[band][ch]) {
                    case 0:
                        scf[band][ch][1] = skala(bit, scf[band][ch][0]);
                        scf[band][ch][2] = skala(bit, scf[band][ch][1]);
                        break;
                    case 1:
                        scf[band][ch][1] = skala(bit, scf[band][ch][0]);
                        scf[band][ch][2] = scf[band][ch][1];
                        break;
                    case 2:
                        scf[band][ch][1] = scf[band][ch][0];
                        scf[band][ch][2] = skala(bit, scf[band][ch][1]);
                        break;
                    default:
                        scf[band][ch][1] = scf[band][ch][0];
                        scf[band][ch][2] = scf[band][ch][0];
                        break;
                }
                scfLama[ch][band] = scf[band][ch][2];
            }
        }
        int[][][] q = new int[32][2][36];
        for (int band = 0; band < 32; band++)
            for (int ch = 0; ch < 2; ch++)
                acak = sampel(bit, res[band][ch], q[band][ch], acak);
        // Kuantisasi balik + matriks mid/side.
        for (int band = 0; band <= bandTerpakai; band++) {
            double[][] nilai = new double[2][36];
            for (int ch = 0; ch < 2; ch++) {
                if (res[band][ch] == 0) continue;
                for (int g = 0; g < 3; g++) {
                    double faktor = CC[res[band][ch] + 1]
                            * faktorSkala(scf[band][ch][g]);
                    for (int i = 0; i < 12; i++)
                        nilai[ch][g * 12 + i] =
                                faktor * q[band][ch][g * 12 + i];
                }
            }
            for (int i = 0; i < 36; i++) {
                double kiri = nilai[0][i], kanan = nilai[1][i];
                if (ms[band]) {
                    if (res[band][0] != 0 && res[band][1] != 0) {
                        sub[0][band][i] = kiri + kanan;
                        sub[1][band][i] = kiri - kanan;
                    } else if (res[band][0] != 0) {
                        sub[0][band][i] = kiri;
                        sub[1][band][i] = kiri;
                    } else {
                        sub[0][band][i] = kanan;
                        sub[1][band][i] = -kanan;
                    }
                } else {
                    sub[0][band][i] = kiri;
                    sub[1][band][i] = kanan;
                }
            }
        }
        return acak;
    }

    private static int skala(Bit bit, int acuan) throws IOException {
        int t = huff(bit, DSCF);
        return t == 8 ? bit.baca(6) : acuan + t;
    }

    private static double faktorSkala(int indeks) {
        if (indeks > 1024) indeks = 0x8080;
        return Math.pow(0.8329806647658267, (indeks & 0xFF) - 1)
                / 32768.0;
    }

    private static long sampel(Bit bit, int res, int[] keluar,
                               long acak) throws IOException {
        if (res == 0) return acak;
        if (res == -1) {
            for (int i = 0; i < 36; i++) {
                acak = acak * 6364136223846793005L
                        + 1442695040888963407L;
                keluar[i] = (int) ((acak >>> 33) & 0x3FC) - 510;
            }
            return acak;
        }
        if (res >= 8) {
            int geser = (1 << (res - 2)) - 1;
            for (int i = 0; i < 36; i++)
                keluar[i] = bit.baca(res - 1) - geser;
            return acak;
        }
        Map<String, Integer> tabel = Q[res - 1][bit.baca(1)];
        if (res == 1) {
            for (int i = 0; i < 36; i += 3) {
                int s = huff(bit, tabel);
                keluar[i] = s % 3 - 1;
                keluar[i + 1] = s / 3 % 3 - 1;
                keluar[i + 2] = s / 9 - 1;
            }
        } else if (res == 2) {
            for (int i = 0; i < 36; i += 2) {
                int s = huff(bit, tabel);
                keluar[i] = s % 5 - 2;
                keluar[i + 1] = s / 5 - 2;
            }
        } else {
            for (int i = 0; i < 36; i++)
                keluar[i] = huff(bit, tabel);
        }
        return acak;
    }

    /**
     * Sintesis polyphase: matriks cos((2k+1)(i-16)pi/64), lalu
     * tumpang-tindih prototipe H (MesinMp3Dasar) dengan tanda
     * bergantian per kelompok 64. Faktor 32 dari ortogonalitas
     * matriks (M M^T = 32 I) dan gain prototipe, terukur pada
     * simulasi analisis->sintesis (SNR nada ~59 dB).
     */
    static final class Sintesis {
        private long slot = 0;

        void bingkai(double[][][] sub, double[] keluar) {
            for (int n = 0; n < 36; n++) {
                for (int ch = 0; ch < 2; ch++) {
                    double[] y = new double[64];
                    for (int i = 0; i < 64; i++) {
                        double tot = 0;
                        for (int k = 0; k < 32; k++)
                            tot += MesinMp3Dasar.MATRIKS[k][i]
                                    * sub[ch][k][n];
                        y[i] = 32 * tot;
                    }
                    // Sumbangan slot ini ke 512 sampel keluaran:
                    // posisi p -> waktu slot*32+31-p (ekor masuk
                    // ke bingkai sebelumnya di larik yang sama).
                    for (int p = 0; p < 512; p++) {
                        long t = slot * 32 + 31 - p;
                        if (t < 0 || t * 2 + ch >= keluar.length)
                            continue;
                        keluar[(int) t * 2 + ch] +=
                                ((p / 64) % 2 == 0 ? 1 : -1)
                                        * MesinMp3Dasar.H[p]
                                        * y[p % 64];
                    }
                }
                slot++;
            }
        }
    }
}
