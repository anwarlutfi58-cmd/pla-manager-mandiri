package com.pla.manajermandiri.mesin;

/**
 * Penguat perseptual comb Speex narrowband, ditulis sendiri:
 * eksitasi dicampur salinan tergeser pitch (dan pitch kedua
 * atau salinan maju) dengan gain dari korelasi, lalu energi
 * dinormalkan supaya tidak lebih besar dari aslinya. Ini
 * bagian dekoder Speex yang menekan derau antarharmonik.
 */
final class MesinSpeexComb {
    private MesinSpeexComb() {}

    // Filter geser pecahan 1/4, 1/2, 3/4 sampel, 7 tap sinc
    // berjendela Hann, dihitung sendiri.
    private static final float[][] GESER = new float[3][7];

    static {
        for (int f = 0; f < 3; f++) {
            double pecahan = (f + 1) / 4.0;
            double jumlah = 0;
            for (int k = 0; k < 7; k++) {
                double x = k - 3 - pecahan;
                double sinc = Math.abs(x) < 1e-9 ? 1
                        : Math.sin(Math.PI * x) / (Math.PI * x);
                double jendela = 0.5 - 0.5 * Math.cos(
                        2 * Math.PI * k / 6.0);
                GESER[f][k] = (float) (sinc * jendela);
                jumlah += GESER[f][k];
            }
            for (int k = 0; k < 7; k++) GESER[f][k] /= jumlah;
        }
    }

    private static float hasilKali(float[] a, int dariA, float[] b,
            int dariB, int n) {
        double s = 0;
        for (int i = 0; i < n; i++) s += (double) a[dariA + i] * b[dariB + i];
        return (float) s;
    }

    /**
     * Salin eksitasi tergeser pitch terbaik (cari geser -3..3
     * dan pecahan 0, 1/4, 1/2, 3/4 dengan korelasi terbesar).
     */
    private static void interpPitch(float[] exc, int dari, int pitch,
            float[] hasil, int dariHasil, int n) {
        float[][] kor = new float[4][7];
        for (int j = 0; j < 7; j++)
            kor[0][j] = hasilKali(exc, dari, exc, dari - pitch - 3 + j, n);
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 7; j++) {
                int i1 = Math.max(0, 3 - j);
                int i2 = Math.min(7, 10 - j);
                float s = 0;
                for (int k = i1; k < i2; k++)
                    s += GESER[i][k] * kor[0][j + k - 3];
                kor[i + 1][j] = s;
            }
        }
        int maksI = 0, maksJ = 0;
        float maks = kor[0][0];
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 7; j++)
                if (kor[i][j] > maks) {
                    maks = kor[i][j];
                    maksI = i;
                    maksJ = j;
                }
        int geser = pitch - maksJ + 3;
        for (int i = 0; i < n; i++) {
            if (maksI == 0) {
                hasil[dariHasil + i] = exc[dari + i - geser];
            } else {
                float s = 0;
                for (int k = 0; k < 7; k++)
                    s += exc[dari + i - geser + k - 3]
                            * GESER[maksI - 1][k];
                hasil[dariHasil + i] = s;
            }
        }
    }

    /**
     * Satu potong 80 sampel eksitasi di exc[dari..] diperkuat
     * ke hasil[dariHasil..] dengan pitch frame dan gain comb
     * submode.
     */
    static void multicomb(float[] exc, int dari, float[] hasil,
            int dariHasil, int pitch, float gainComb) {
        int n = 80;
        float[] iexc = new float[2 * n];
        interpPitch(exc, dari, pitch, iexc, 0, n);
        if (pitch > 40) interpPitch(exc, dari, 2 * pitch, iexc, n, n);
        else interpPitch(exc, dari, -pitch, iexc, n, n);
        float mag0 = (float) Math.sqrt(1000 + hasilKali(iexc, 0, iexc, 0, n));
        float mag1 = (float) Math.sqrt(1000 + hasilKali(iexc, n, iexc, n, n));
        float magExc = (float) Math.sqrt(1 + hasilKali(exc, dari, exc, dari, n));
        float kor0 = hasilKali(iexc, 0, exc, dari, n);
        float kor1 = hasilKali(iexc, n, exc, dari, n);
        float pgain1 = kor0 > mag0 * magExc ? 1
                : (kor0 / magExc) / mag0;
        float pgain2 = kor1 > mag1 * magExc ? 1
                : (kor1 / magExc) / mag1;
        float gg1 = magExc / mag0;
        float gg2 = magExc / mag1;
        float c1 = 0.4f * gainComb + 0.07f;
        float c2 = 0.5f + 1.72f * (c1 - 0.07f);
        float g1 = Math.max(1 - c2 * pgain1 * pgain1, c1);
        float g2 = Math.max(1 - c2 * pgain2 * pgain2, c1);
        g1 = c1 / g1;
        g2 = c1 / g2;
        float gain0, gain1;
        if (pitch > 40) {
            gain0 = 0.7f * g1 * gg1;
            gain1 = 0.3f * g2 * gg2;
        } else {
            gain0 = 0.6f * g1 * gg1;
            gain1 = 0.6f * g2 * gg2;
        }
        for (int i = 0; i < n; i++)
            hasil[dariHasil + i] = exc[dari + i] + gain0 * iexc[i]
                    + gain1 * iexc[n + i];
        float enerBaru = MesinSpeexLapisan.rms(hasil, dariHasil, n);
        float enerLama = MesinSpeexLapisan.rms(exc, dari, n);
        enerLama = Math.min(Math.max(enerLama, 1), Math.max(enerBaru, 1));
        float ngain = enerLama / Math.max(enerBaru, 1);
        for (int i = 0; i < n; i++) hasil[dariHasil + i] *= ngain;
    }
}
