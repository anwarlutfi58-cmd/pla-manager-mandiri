package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.Arrays;

/**
 * Lapisan subband Speex wideband/ultra-wideband, ditulis
 * sendiri mengikuti spesifikasi terbuka: frame lapisan bawah
 * (narrowband atau wideband) ditambah pita tinggi LPC orde 8
 * yang digabung dengan QMF 64 tap. Submode pita tinggi:
 * 0 tidak ada, 1 eksitasi bawah dilipat, 2 codebook 10/32,
 * 3 codebook 8/128 bertanda, 4 seperti 3 dengan codebook
 * kedua. Ultra-wideband hanya submode 0 dan 1.
 */
final class MesinSpeexSb extends MesinSpeexLapisan {
    private static final float[] BATAS_GC = {
            0.97979f, 1.28384f, 1.68223f, 2.20426f, 2.88829f,
            3.78458f, 4.95900f, 6.49787f, 8.51428f, 11.15642f,
            14.61846f, 19.15484f, 25.09895f, 32.88761f, 43.09325f,
            56.46588f};
    // Koefisien QMF h0 64 tap simetris (konstanta format).
    private static final float[] H0_SEPARUH = {
            3.596189e-05f, -0.0001123515f, -0.0001104587f,
            0.0002790277f, 0.0002298438f, -0.0005953563f,
            -0.0003823631f, 0.00113826f, 0.0005308539f,
            -0.001986177f, -0.0006243724f, 0.003235877f,
            0.0005743159f, -0.004989147f, -0.0002584767f,
            0.007367171f, -0.0004857935f, -0.01050689f,
            0.001894714f, 0.01459396f, -0.004313674f,
            -0.01994365f, 0.00828756f, 0.02716055f, -0.01485397f,
            -0.03764973f, 0.026447f, 0.05543245f, -0.05095487f,
            -0.09779096f, 0.1382363f, 0.4600981f};
    private static final float[] H0 = new float[64];

    static {
        for (int i = 0; i < 32; i++) {
            H0[i] = H0_SEPARUH[i];
            H0[63 - i] = H0_SEPARUH[i];
        }
    }

    private final MesinSpeexLapisan bawah;
    private final int ukuranSub;
    private final int submodeMaks;
    private final float gainLipat;
    private final float[] excTunda;
    private final float[] memSp = new float[8];
    private final float[] interpQlpc = new float[8];
    private final float[] lspLama = new float[8];
    private final float[] riwayatRendah = new float[64];
    private final float[] riwayatTinggi = new float[64];
    private boolean pertama = true;
    private float enerTerakhir;

    MesinSpeexSb(MesinSpeexLapisan bawah, boolean ultra) {
        super(bawah.ukuranFrame * 2);
        this.bawah = bawah;
        this.ukuranSub = bawah.ukuranFrame / 4;
        this.submodeMaks = ultra ? 1 : 4;
        this.gainLipat = ultra ? 0.7f : 0.9f;
        this.excTunda = new float[ukuranSub];
    }

    @Override
    float[] dekodeFrame(MesinSpeexBit bit) throws IOException {
        float[] rendah = bawah.dekodeFrame(bit);
        dtx = bawah.dtx;
        int submode = 0;
        if (bit.sisa() > 0 && bit.intip(1) == 1) {
            bit.baca(1);
            submode = bit.baca(3);
        }
        if (submode > submodeMaks)
            throw new IOException("Submode pita tinggi Speex "
                    + submode + " tidak dikenal");
        float[] tinggi = new float[bawah.ukuranFrame];
        Arrays.fill(inovasi, 0);
        if (submode == 0) {
            dekodeTanpaTinggi(tinggi);
            pertama = true;
            return qmf(rendah, tinggi);
        }
        float[] lsp = new float[8];
        MesinSpeexLsp.dekuantTinggi(lsp, bit);
        if (pertama) System.arraycopy(lsp, 0, lspLama, 0, 8);
        float[] interpLsp = new float[8];
        float[] ak = new float[8];
        double jumlahEner = 0;
        for (int sub = 0; sub < 4; sub++) {
            MesinSpeexLsp.interpolasi(lspLama, lsp, interpLsp, 8,
                    sub, 4, 0.05f);
            MesinSpeexLsp.keLpc(interpLsp, ak, 8);
            piGain[sub] = 1;
            float rh = 1;
            for (int i = 0; i < 8; i += 2) {
                rh += ak[i + 1] - ak[i];
                piGain[sub] += ak[i] + ak[i + 1];
            }
            float rasio = (bawah.piGain[sub] + 0.01f) / (rh + 0.01f);
            float[] exc = dekodeExcTinggi(bit, submode, sub, rasio);
            int geser = sub * ukuranSub;
            for (int i = 0; i < ukuranSub; i++)
                inovasi[2 * (geser + i)] = exc[i];
            sintesis(excTunda, 0, interpQlpc, 8, tinggi, geser,
                    ukuranSub, memSp);
            System.arraycopy(exc, 0, excTunda, 0, ukuranSub);
            System.arraycopy(ak, 0, interpQlpc, 0, 8);
            excRms[sub] = rms(exc, 0, ukuranSub);
            jumlahEner += (double) excRms[sub] * excRms[sub] / 4;
        }
        enerTerakhir = (float) Math.sqrt(jumlahEner);
        System.arraycopy(lsp, 0, lspLama, 0, 8);
        pertama = false;
        return qmf(rendah, tinggi);
    }

    private void dekodeTanpaTinggi(float[] tinggi) {
        for (int sub = 0; sub < 4; sub++) {
            float[] exc = new float[ukuranSub];
            if (dtx) {
                for (int i = 0; i < ukuranSub; i++)
                    exc[i] = derau() * enerTerakhir;
            }
            piGain[sub] = 1;
            excRms[sub] = dtx ? enerTerakhir : 0;
            sintesis(excTunda, 0, interpQlpc, 8, tinggi,
                    sub * ukuranSub, ukuranSub, memSp);
            System.arraycopy(exc, 0, excTunda, 0, ukuranSub);
        }
    }

    private float[] dekodeExcTinggi(MesinSpeexBit bit, int submode,
            int sub, float rasio) {
        float[] exc = new float[ukuranSub];
        int geser = sub * ukuranSub;
        if (submode == 1) {
            int kuant = bit.baca(5);
            float g = (float) Math.exp(0.125 * (kuant - 10))
                    / Math.max(1e-6f, rasio);
            for (int i = 0; i + 1 < ukuranSub; i += 2) {
                exc[i] = gainLipat * bawah.inovasi[geser + i] * g;
                exc[i + 1] = -gainLipat * bawah.inovasi[geser + i + 1]
                        * g;
            }
            return exc;
        }
        int qgc = bit.baca(4);
        float gc = 0.87360f * BATAS_GC[qgc];
        if (ukuranSub == 80) gc *= 1.4142f;
        float skala = gc * bawah.excRms[sub]
                / Math.max(1e-6f, rasio);
        bacaInovasiTinggi(bit, submode, exc, skala);
        if (submode == 4) {
            float[] kedua = new float[ukuranSub];
            bacaInovasiTinggi(bit, submode, kedua, skala * 0.4f);
            for (int i = 0; i < ukuranSub; i++) exc[i] += kedua[i];
        }
        return exc;
    }

    private void bacaInovasiTinggi(MesinSpeexBit bit, int submode,
            float[] exc, float skala) {
        if (submode == 2) {
            for (int v = 0; v < ukuranSub / 10; v++) {
                int idx = bit.baca(5);
                for (int i = 0; i < 10; i++)
                    exc[v * 10 + i] = MesinSpeexTabelExc2.HEXC_10_32[
                            idx * 10 + i] * (skala / 32f);
            }
        } else {
            for (int v = 0; v < ukuranSub / 8; v++) {
                int tanda = bit.baca(1);
                int idx = bit.baca(7);
                float s = (tanda == 1 ? -1 : 1) * (skala / 32f);
                for (int i = 0; i < 8; i++)
                    exc[v * 8 + i] = MesinSpeexTabelExc2.HEXC[
                            idx * 8 + i] * s;
            }
        }
    }

    /** Gabung pita rendah+tinggi menjadi laju dua kali lipat. */
    private float[] qmf(float[] rendah, float[] tinggi) {
        int n = rendah.length;
        float[] out = new float[n * 2];
        for (int i = 0; i < n; i++) {
            // Geser riwayat, masukkan sampel subband terbaru.
            System.arraycopy(riwayatRendah, 1, riwayatRendah, 0, 63);
            System.arraycopy(riwayatTinggi, 1, riwayatTinggi, 0, 63);
            riwayatRendah[63] = rendah[i];
            riwayatTinggi[63] = tinggi[i];
            double genap = 0, ganjil = 0;
            for (int j = 0; j < 32; j++) {
                float r = riwayatRendah[63 - j];
                float t = riwayatTinggi[63 - j];
                genap += H0[2 * j] * r + H0[2 * j] * t;
                ganjil += H0[2 * j + 1] * r - H0[2 * j + 1] * t;
            }
            out[2 * i] = (float) (2 * genap);
            out[2 * i + 1] = (float) (2 * ganjil);
        }
        return out;
    }
}
