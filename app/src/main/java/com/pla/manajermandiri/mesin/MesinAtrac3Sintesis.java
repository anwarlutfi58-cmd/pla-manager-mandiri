package com.pla.manajermandiri.mesin;

/**
 * Sintesis ATRAC3 tulisan sendiri: IMDCT empat band (imlt),
 * kompensasi gain, matriks joint-stereo, pembobotan kanal,
 * dan iQMF dua tingkat. Dipisah dari MesinAtrac3 supaya
 * berkas tetap pendek; perilaku sama persis.
 */
final class MesinAtrac3Sintesis {
    private MesinAtrac3Sintesis() {}

    static void imlt(float[] spektrum, int mulai,
                             float[] keluar, boolean bandGanjil) {
        float[] koef = new float[256];
        System.arraycopy(spektrum, mulai, koef, 0, 256);
        if (bandGanjil) {
            for (int i = 0; i < 128; i++) {
                float t = koef[i];
                koef[i] = koef[255 - i];
                koef[255 - i] = t;
            }
        }
        float[] x = MesinAacSintesis.imdct(koef);
        // IMDCT AAC berskala 2/256; ATRAC3 memakai jumlah
        // koefisien dibagi 32768 dengan tanda berlawanan dari
        // konvensi IMDCT AAC, jadi hasil dibagi -256.
        for (int i = 0; i < 512; i++)
            keluar[i] = (float) (-x[i] / 256.0
                    * MesinAtrac3Tabel.JENDELA_IMDCT[i]);
    }

    static void kompensasiGain(float[] masuk,
                                       float[] sebelumnya,
                                       int mulaiSebelumnya,
                                       MesinAtrac3.Gain sekarang,
                                       MesinAtrac3.Gain berikut,
                                       float[] keluar,
                                       int mulaiKeluar) {
        double skalaBerikut = berikut.jumlah > 0
                ? Math.pow(2.0, 4 - berikut.tingkat[0]) : 1.0;
        if (sekarang.jumlah == 0) {
            for (int i = 0; i < 256; i++)
                keluar[mulaiKeluar + i] = (float) (masuk[i]
                        * skalaBerikut
                        + sebelumnya[mulaiSebelumnya + i]);
        } else {
            int pos = 0;
            for (int i = 0; i < sekarang.jumlah; i++) {
                int lokasi = sekarang.lokasi[i] << 3;
                double tingkat = Math.pow(2.0,
                        4 - sekarang.tingkat[i]);
                int tingkatBerikut = i + 1 < sekarang.jumlah
                        ? sekarang.tingkat[i + 1] : 4;
                double naik = Math.pow(2.0,
                        -(tingkatBerikut - sekarang.tingkat[i])
                                / 8.0);
                for (; pos < lokasi && pos < 256; pos++)
                    keluar[mulaiKeluar + pos] = (float) ((masuk[pos]
                            * skalaBerikut
                            + sebelumnya[mulaiSebelumnya + pos])
                            * tingkat);
                for (; pos < lokasi + 8 && pos < 256; pos++) {
                    keluar[mulaiKeluar + pos] = (float) ((masuk[pos]
                            * skalaBerikut
                            + sebelumnya[mulaiSebelumnya + pos])
                            * tingkat);
                    tingkat *= naik;
                }
            }
            for (; pos < 256; pos++)
                keluar[mulaiKeluar + pos] = (float) (masuk[pos]
                        * skalaBerikut
                        + sebelumnya[mulaiSebelumnya + pos]);
        }
        System.arraycopy(masuk, 256, sebelumnya, mulaiSebelumnya,
                256);
    }

    static double interpolasi(double lama, double baru,
                                      int n) {
        return lama + n * 0.125 * (baru - lama);
    }

    static void matriksBalik(float[] su1, float[] su2,
                                     int[] sebelumnya,
                                     int[] sekarang) {
        for (int i = 0, band = 0; band < 1024; band += 256, i++) {
            int s1 = sebelumnya[i];
            int s2 = sekarang[i];
            int n = band;
            if (s1 != s2) {
                double mc1l = MesinAtrac3Tabel.KOEF_MATRIKS[s1 * 2];
                double mc1r = MesinAtrac3Tabel
                        .KOEF_MATRIKS[s1 * 2 + 1];
                double mc2l = MesinAtrac3Tabel.KOEF_MATRIKS[s2 * 2];
                double mc2r = MesinAtrac3Tabel
                        .KOEF_MATRIKS[s2 * 2 + 1];
                for (; n < band + 8; n++) {
                    float c1 = su1[n];
                    float c2 = su2[n];
                    c2 = (float) (c1 * interpolasi(mc1l, mc2l,
                            n - band)
                            + c2 * interpolasi(mc1r, mc2r,
                            n - band));
                    su1[n] = c2;
                    su2[n] = c1 * 2.0f - c2;
                }
            }
            for (; n < band + 256; n++) {
                float c1 = su1[n];
                float c2 = su2[n];
                switch (s2) {
                    case 0:
                        su1[n] = c2 * 2.0f;
                        su2[n] = (c1 - c2) * 2.0f;
                        break;
                    case 1:
                        su1[n] = (c1 + c2) * 2.0f;
                        su2[n] = c2 * -2.0f;
                        break;
                    default:
                        su1[n] = c1 + c2;
                        su2[n] = c1 - c2;
                        break;
                }
            }
        }
    }

    static double[] bobot(int indeks, int bendera) {
        if (indeks == 7) return new double[]{1.0, 1.0};
        double a = (indeks & 7) / 7.0;
        double b = Math.sqrt(2 - a * a);
        return bendera != 0 ? new double[]{b, a}
                : new double[]{a, b};
    }

    static void bobotKanal(float[] su1, float[] su2,
                                   int[] p) {
        if (p[1] == 7 && p[3] == 7) return;
        double[][] w = {bobot(p[1], p[0]), bobot(p[3], p[2])};
        for (int band = 256; band < 1024; band += 256) {
            for (int n = band; n < band + 8; n++) {
                su1[n] *= interpolasi(w[0][0], w[1][0],
                        n - band);
                su2[n] *= interpolasi(w[0][1], w[1][1],
                        n - band);
            }
            for (int n = band + 8; n < band + 256; n++) {
                su1[n] *= w[1][0];
                su2[n] *= w[1][1];
            }
        }
    }

    static void iqmf(float[] rendah, int mulaiRendah,
                             float[] tinggi, int mulaiTinggi,
                             int jumlah, float[] keluar,
                             int mulaiKeluar, float[] tunda,
                             float[] sementara) {
        System.arraycopy(tunda, 0, sementara, 0, 46);
        int p3 = 46;
        for (int i = 0; i < jumlah; i += 2) {
            sementara[p3 + 2 * i] = rendah[mulaiRendah + i]
                    + tinggi[mulaiTinggi + i];
            sementara[p3 + 2 * i + 1] = rendah[mulaiRendah + i]
                    - tinggi[mulaiTinggi + i];
            sementara[p3 + 2 * i + 2] = rendah[mulaiRendah + i + 1]
                    + tinggi[mulaiTinggi + i + 1];
            sementara[p3 + 2 * i + 3] = rendah[mulaiRendah + i + 1]
                    - tinggi[mulaiTinggi + i + 1];
        }
        float[] hasil = new float[jumlah * 2];
        for (int j = 0; j < jumlah; j++) {
            double s1 = 0, s2 = 0;
            int awal = j * 2;
            for (int i = 0; i < 48; i += 2) {
                s1 += sementara[awal + i]
                        * MesinAtrac3Tabel.JENDELA_QMF[i];
                s2 += sementara[awal + i + 1]
                        * MesinAtrac3Tabel.JENDELA_QMF[i + 1];
            }
            hasil[j * 2] = (float) s2;
            hasil[j * 2 + 1] = (float) s1;
        }
        System.arraycopy(hasil, 0, keluar, mulaiKeluar,
                jumlah * 2);
        System.arraycopy(sementara, jumlah * 2, tunda, 0, 46);
    }

    static int tambahKomponenTonal(float[] spektrum,
                                           int jumlah,
                                           MesinAtrac3.Komponen[] komponen) {
        int terakhir = -1;
        for (int i = 0; i < jumlah; i++) {
            MesinAtrac3.Komponen c = komponen[i];
            terakhir = Math.max(c.posisi + c.jumlah, terakhir);
            for (int j = 0; j < c.jumlah; j++)
                spektrum[c.posisi + j] += c.koef[j];
        }
        return terakhir;
    }
}
