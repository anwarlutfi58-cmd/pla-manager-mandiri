package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.List;

/**
 * Dekoder QCELP/PureVoice 13K tulisan sendiri: bingkai
 * 20 ms/160 sampel laju penuh (35 byte), setengah (17),
 * seperempat (8), seperdelapan (4), dan senyap (1),
 * masing-masing diawali byte laju. Medan diurai bitmap
 * format; LSP dari VQ lima tahap (atau prediktor pada
 * laju seperdelapan), eksitasi codebook sirkular/derau
 * FIR, saringan pitch sintesis + prapfilter dengan
 * kontrol gain, sintesis formant LPC orde-10 terinter-
 * polasi, dan postfilter. Paket rusak diperlakukan
 * sebagai penghapusan (erasure) seperti lazimnya codec
 * bicara, bukan menghentikan seluruh berkas.
 */
final class MesinQcelp {
    private MesinQcelp() {}

    static final int ERASURE = -1;
    static final int SENYAP = 0;
    static final int SEPERDELAPAN = 1;
    static final int SEPEREMPAT = 2;
    static final int SETENGAH = 3;
    static final int PENUH = 4;

    static final class Keadaan {
        int laju;
        int lajuLalu;
        int hitungErasure;
        int hitungSeperdelapan;
        final float[] lspfLalu = new float[10];
        final float[] prediktorLspf = new float[10];
        final float[] memPitchSintesis = new float[303];
        final float[] memPitchPra = new float[303];
        final float[] memFirDerau = new float[180];
        final float[] memFormant = new float[170];
        final float[] lpc = new float[10];
        float gainCodebookTerakhir;
        final int[] g1Lalu = new int[2];
        final float[] gainPitch = new float[4];
        final int[] lagPitch = new int[4];
        int bit16Pertama;
        final float[] memPostfilter = new float[10];
        float memAgcPostfilter = 1.0f;
        float memTiltPostfilter;

        Keadaan() {
            for (int i = 0; i < 10; i++)
                lspfLalu[i] = (i + 1) / 11.0f;
        }
    }

    /** Medan bingkai hasil urai bitmap (indeks datar). */
    static final class Bingkai {
        final int[] medan = new int[71];

        int tanda(int i) { return medan[i]; }
        int gain(int i) { return medan[16 + i]; }
        int indeks(int i) { return medan[32 + i]; }
        void indeks(int i, int v) { medan[32 + i] = v; }
        int lag(int i) { return medan[48 + i]; }
        int pecahan(int i) { return medan[52 + i]; }
        int gainPitch(int i) { return medan[56 + i]; }
        int lspv(int i) { return medan[60 + i]; }
        int cadangan() { return medan[70]; }
    }

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket)
            throws IOException {
        if (paket.isEmpty())
            throw new IOException("QCELP tanpa paket");
        float[] mono = new float[paket.size() * 160];
        Keadaan k = new Keadaan();
        for (int i = 0; i < paket.size(); i++)
            dekodeBingkai(k, paket.get(i), mono, i * 160);
        return MesinDekodePcm.hasilStereo(mono, 1, 8000,
                "QCP QCELP 13K", 0);
    }

    private static int lajuDariUkuran(int ukuran) {
        switch (ukuran) {
            case 35: return PENUH;
            case 17: return SETENGAH;
            case 8: return SEPEREMPAT;
            case 4: return SEPERDELAPAN;
            case 1: return SENYAP;
            default: return ERASURE;
        }
    }

    private static void dekodeBingkai(Keadaan k, byte[] pkt,
            float[] keluar, int keluarOff) {
        float[] vektor = new float[160];
        float[] gain = new float[16];
        float[] lspf = new float[10];
        Bingkai b = new Bingkai();
        int laju = lajuDariUkuran(pkt.length);
        boolean erasure = false;
        if (laju >= 0) {
            if (laju > (pkt[0] & 0xFF)) laju = pkt[0] & 0xFF;
            else if (laju < (pkt[0] & 0xFF)) laju = ERASURE;
        } else if (lajuDariUkuran(pkt.length + 1) >= 0) {
            laju = lajuDariUkuran(pkt.length + 1);
            // Byte laju hilang: muatan mulai byte pertama.
            pkt = gabungLaju(pkt, laju);
        }
        if (laju == ERASURE) {
            erasure = true;
        } else {
            k.laju = laju;
            if (laju == SEPERDELAPAN && pkt.length >= 3) {
                k.bit16Pertama = ((pkt[1] & 0xFF) << 8)
                        | (pkt[2] & 0xFF);
                if (k.bit16Pertama == 0xFFFF) erasure = true;
            }
            if (!erasure && laju > SENYAP) {
                uraiBitmap(b, pkt, laju);
                if (b.cadangan() != 0) erasure = true;
                else if (laju == SEPEREMPAT
                        && !gainSeperempatWajar(b))
                    erasure = true;
                else if (laju >= SETENGAH) {
                    for (int i = 0; i < 4; i++)
                        if (b.pecahan(i) != 0 && b.lag(i) >= 124)
                            erasure = true;
                }
            }
            if (!erasure) {
                dekodeGain(k, b, gain);
                vektorKode(k, b, gain, vektor);
                if (!dekodeLspf(k, b, lspf)) erasure = true;
                else MesinQcelpSaring.saringanPitch(k, b, vektor);
            }
        }
        if (erasure) {
            k.laju = ERASURE;
            k.hitungErasure++;
            dekodeGain(k, b, gain);
            vektorKode(k, b, gain, vektor);
            dekodeLspf(k, b, lspf);
            MesinQcelpSaring.saringanPitch(k, b, vektor);
        } else {
            k.hitungErasure = 0;
        }
        for (int s = 0; s < 4; s++) {
            MesinQcelpSaring.interpolasiLpc(k, lspf, s);
            MesinAcelp.sintesisLp(k.memFormant, 10 + s * 40,
                    k.lpc, vektor, s * 40, 40, 10);
            MesinQcelpSaring.postfilter(k, keluar, keluarOff + s * 40, s);
        }
        System.arraycopy(k.memFormant, 160, k.memFormant, 0, 10);
        System.arraycopy(lspf, 0, k.lspfLalu, 0, 10);
        k.lajuLalu = k.laju;
    }

    private static byte[] gabungLaju(byte[] pkt, int laju) {
        byte[] hasil = new byte[pkt.length + 1];
        hasil[0] = (byte) laju;
        System.arraycopy(pkt, 0, hasil, 1, pkt.length);
        return hasil;
    }

    private static void uraiBitmap(Bingkai b, byte[] pkt,
            int laju) {
        int[][] bitmap = laju == PENUH
                ? MesinQcelpBitmap.PENUH
                : laju == SETENGAH ? MesinQcelpBitmap.SETENGAH
                : laju == SEPEREMPAT
                        ? MesinQcelpBitmap.SEPEREMPAT
                        : MesinQcelpBitmap.SEPERDELAPAN;
        MesinAcelp.BitMsb bit = new MesinAcelp.BitMsb(
                java.util.Arrays.copyOfRange(pkt, 1, pkt.length));
        for (int[] entri : bitmap)
            b.medan[entri[0]] |= bit.ambil(entri[2])
                    << entri[1];
    }

    private static boolean gainSeperempatWajar(Bingkai b) {
        int selisihLalu = 0;
        for (int i = 1; i < 5; i++) {
            int selisih = b.gain(i) - b.gain(i - 1);
            if (Math.abs(selisih) > 10
                    || Math.abs(selisih - selisihLalu) > 12)
                return false;
            selisihLalu = selisih;
        }
        return true;
    }

    private static void dekodeGain(Keadaan k, Bingkai b,
            float[] gain) {
        int[] g1 = new int[16];
        if (k.laju >= SEPEREMPAT) {
            int sub = k.laju == PENUH ? 16
                    : k.laju == SETENGAH ? 4 : 5;
            for (int i = 0; i < sub; i++) {
                g1[i] = 4 * b.gain(i);
                if (k.laju == PENUH && ((i + 1) & 3) == 0)
                    g1[i] += MesinAcelp.jepit(
                            (g1[i - 1] + g1[i - 2] + g1[i - 3])
                                    / 3 - 6, 0, 32);
                gain[i] = MesinQcelpTabel.GAIN_G12[g1[i]];
                if (b.tanda(i) != 0) {
                    gain[i] = -gain[i];
                    b.indeks(i, (b.indeks(i) - 89) & 127);
                }
            }
            k.g1Lalu[0] = g1[sub - 2];
            k.g1Lalu[1] = g1[sub - 1];
            k.gainCodebookTerakhir =
                    MesinQcelpTabel.GAIN_G12[g1[sub - 1]];
            if (k.laju == SEPEREMPAT) {
                gain[7] = gain[4];
                gain[6] = 0.4f * gain[3] + 0.6f * gain[4];
                gain[5] = gain[3];
                gain[4] = 0.8f * gain[2] + 0.2f * gain[3];
                gain[3] = 0.2f * gain[1] + 0.8f * gain[2];
                gain[2] = gain[1];
                gain[1] = 0.6f * gain[0] + 0.4f * gain[1];
            }
        } else if (k.laju != SENYAP) {
            int sub;
            if (k.laju == SEPERDELAPAN) {
                g1[0] = 2 * b.gain(0) + MesinAcelp.jepit(
                        (k.g1Lalu[0] + k.g1Lalu[1]) / 2 - 5,
                        0, 54);
                sub = 8;
            } else {
                g1[0] = k.g1Lalu[1];
                if (k.hitungErasure == 2) g1[0] -= 1;
                else if (k.hitungErasure == 3) g1[0] -= 2;
                else if (k.hitungErasure > 3) g1[0] -= 6;
                if (g1[0] < 0) g1[0] = 0;
                sub = 4;
            }
            float lereng = 0.5f * (MesinQcelpTabel.GAIN_G12[g1[0]]
                    - k.gainCodebookTerakhir) / sub;
            for (int i = 1; i <= sub; i++)
                gain[i - 1] = k.gainCodebookTerakhir
                        + lereng * i;
            k.gainCodebookTerakhir = gain[sub - 1];
            k.g1Lalu[0] = k.g1Lalu[1];
            k.g1Lalu[1] = g1[0];
        }
    }

    private static void vektorKode(Keadaan k, Bingkai b,
            float[] gain, float[] vektor) {
        switch (k.laju) {
            case PENUH:
                for (int i = 0; i < 16; i++) {
                    float g = gain[i] * 0.01f;
                    int idx = -b.indeks(i);
                    for (int j = 0; j < 10; j++)
                        vektor[i * 10 + j] = g
                                * MesinQcelpTabel.CB_PENUH[
                                        idx++ & 127];
                }
                break;
            case SETENGAH:
                for (int i = 0; i < 4; i++) {
                    float g = gain[i] * 0.5f;
                    int idx = -b.indeks(i);
                    for (int j = 0; j < 40; j++)
                        vektor[i * 40 + j] = g
                                * MesinQcelpTabel.CB_SETENGAH[
                                        idx++ & 127];
                }
                break;
            case SEPEREMPAT: {
                int benih = ((b.lspv(4) & 3) << 14)
                        | ((b.lspv(3) & 0x3F) << 8)
                        | ((b.lspv(2) & 0x60) << 1)
                        | ((b.lspv(1) & 7) << 3)
                        | ((b.lspv(0) & 0x38) >> 3);
                int acak = 20;
                for (int i = 0; i < 8; i++) {
                    float g = gain[i]
                            * (1.373681186f / 32768.0f);
                    for (int n = 0; n < 20; n++) {
                        benih = (521 * benih + 259) & 0xFFFF;
                        k.memFirDerau[acak] = (short) benih;
                        double fir = 0;
                        for (int j = 0; j < 10; j++)
                            fir += MesinQcelpTabel.FIR_DERAU[j]
                                    * (k.memFirDerau[acak - j]
                                            + k.memFirDerau[
                                                    acak - 20 + j]);
                        fir += MesinQcelpTabel.FIR_DERAU[10]
                                * k.memFirDerau[acak - 10];
                        vektor[i * 20 + n] = (float) (g * fir);
                        acak++;
                    }
                }
                System.arraycopy(k.memFirDerau, 160,
                        k.memFirDerau, 0, 20);
                break;
            }
            case SEPERDELAPAN: {
                int benih = k.bit16Pertama;
                for (int i = 0; i < 8; i++) {
                    float g = gain[i]
                            * (1.373681186f / 32768.0f);
                    for (int j = 0; j < 20; j++) {
                        benih = (521 * benih + 259) & 0xFFFF;
                        vektor[i * 20 + j] = g * (short) benih;
                    }
                }
                break;
            }
            case ERASURE: {
                int idx = -44;
                for (int i = 0; i < 4; i++) {
                    float g = gain[i] * 0.01f;
                    for (int j = 0; j < 40; j++)
                        vektor[i * 40 + j] = g
                                * MesinQcelpTabel.CB_PENUH[
                                        idx++ & 127];
                }
                break;
            }
            default: // senyap
                java.util.Arrays.fill(vektor, 0);
        }
    }

    private static boolean dekodeLspf(Keadaan k, Bingkai b,
            float[] lspf) {
        if (k.laju == SEPERDELAPAN || k.laju == ERASURE) {
            float[] prediktor = k.lajuLalu != SEPERDELAPAN
                    && k.lajuLalu != ERASURE ? k.lspfLalu
                    : k.prediktorLspf;
            float halus;
            if (k.laju == SEPERDELAPAN) {
                k.hitungSeperdelapan++;
                for (int i = 0; i < 10; i++)
                    k.prediktorLspf[i] = lspf[i] =
                            (b.lspv(i) != 0 ? 0.02f : -0.02f)
                                    + prediktor[i] * (29.0f / 32)
                                    + (i + 1) * ((1 - 29.0f / 32)
                                            / 11);
                halus = k.hitungSeperdelapan < 10 ? 0.875f
                        : 0.1f;
            } else {
                float koef = 29.0f / 32;
                if (k.hitungErasure > 1)
                    koef *= k.hitungErasure < 4 ? 0.9f : 0.7f;
                for (int i = 0; i < 10; i++)
                    k.prediktorLspf[i] = lspf[i] = (i + 1)
                            * (1 - koef) / 11
                            + koef * prediktor[i];
                halus = 0.125f;
            }
            lspf[0] = Math.max(lspf[0], 0.02f);
            for (int i = 1; i < 10; i++)
                lspf[i] = Math.max(lspf[i], lspf[i - 1] + 0.02f);
            lspf[9] = Math.min(lspf[9], 1.0f - 0.02f);
            for (int i = 9; i > 0; i--)
                lspf[i - 1] = Math.min(lspf[i - 1],
                        lspf[i] - 0.02f);
            for (int i = 0; i < 10; i++)
                lspf[i] = halus * lspf[i]
                        + (1 - halus) * k.lspfLalu[i];
        } else {
            k.hitungSeperdelapan = 0;
            int[][] cb = {
                MesinQcelpTabel.CB_LSP1, MesinQcelpTabel.CB_LSP2,
                MesinQcelpTabel.CB_LSP3, MesinQcelpTabel.CB_LSP4,
                MesinQcelpTabel.CB_LSP5,
            };
            float jumlah = 0;
            for (int i = 0; i < 5; i++) {
                lspf[2 * i] = jumlah += cb[i][b.lspv(i) * 2]
                        * 0.0001f;
                lspf[2 * i + 1] = jumlah += cb[i][b.lspv(i) * 2
                        + 1] * 0.0001f;
            }
            if (k.laju == SEPEREMPAT) {
                if (lspf[9] <= 0.70f || lspf[9] >= 0.97f)
                    return false;
                for (int i = 3; i < 10; i++)
                    if (Math.abs(lspf[i] - lspf[i - 2]) < 0.08f)
                        return false;
            } else if (k.laju != SENYAP) {
                if (lspf[9] <= 0.66f || lspf[9] >= 0.985f)
                    return false;
                for (int i = 4; i < 10; i++)
                    if (Math.abs(lspf[i] - lspf[i - 4]) < 0.0931f)
                        return false;
            }
        }
        return true;
    }
}
