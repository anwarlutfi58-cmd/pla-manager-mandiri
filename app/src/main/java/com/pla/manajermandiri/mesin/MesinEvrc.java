package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.List;

/**
 * Dekoder EVRC (Service Option 3) tulisan sendiri:
 * bingkai 20 ms/160 sampel, tiga subbingkai 53/53/54,
 * laju penuh (23 byte), setengah (11), dan seperdelapan
 * kuantisasi energi (3), masing-masing diawali byte
 * laju. LSP VQ per laju diinterpolasi, kontur delay
 * pitch direkonstruksi, eksitasi codebook adaptif
 * diinterpolasi sinc Hamming, pulsa tetap ACELP, sintesis
 * LPC orde-10, dan postfilter adaptif. Laju seperempat,
 * senyap, dan paket rusak diperlakukan sebagai
 * penghapusan bingkai. SMV adalah codec lain dan tidak
 * dibunyikan di sini.
 */
final class MesinEvrc {
    private MesinEvrc() {}

    static final int ERASURE = -1;
    static final int SENYAP = 0;
    static final int KUANT = 1;
    static final int SEPEREMPAT = 2;
    static final int SETENGAH = 3;
    static final int PENUH = 4;
    static final int[] UKURAN_SUB = {53, 53, 54};
    private static final float[] GAIN_PITCH =
            {0, 0.3f, 0.55f, 0.7f, 0.8f, 0.9f, 1, 1.2f};
    private static final float[] DELAY_ESTIMASI =
            {55.0f, 80.0f, 39.0f, 71.0f, 33.0f};

    static final class Keadaan {
        int laju;
        int lajuValidTerakhir = KUANT;
        final float[] lspf = new float[10];
        final float[] lspfLalu = new float[10];
        final float[] memSintesis = new float[10];
        final float[] memFirPostfilter = new float[10];
        final float[] memIirPostfilter = new float[10];
        final float[] residuPostfilter = new float[128 + 54];
        float delayPitch;
        float delayPitchLalu = 40.0f;
        float rataGainAdaptif;
        float rataGainTetap;
        final float[] pitch = new float[128 + 10 + 54];
        final float[] pitchCadangan = new float[128];
        final float[] koefInterpolasi = new float[136];
        final float[] vektorEnergi = new float[3];
        float skalaPudar = 1.0f;
        float terakhir;
        int gainEnergiLalu;
        boolean galatLalu;

        Keadaan() {
            for (int i = 0; i < 10; i++)
                lspfLalu[i] = (i + 1) * 0.048f;
            int idx = 0;
            double penyebut = 2.0 / 17.0;
            for (int i = 0; i < 8; i++) {
                double tt = (i - 4.0) / 8.0;
                for (int n = -8; n <= 8; n++, idx++) {
                    double arg1 = Math.PI * 0.9 * (tt - n);
                    double arg2 = Math.PI * (tt - n);
                    double nilai = 0.9;
                    if (arg1 != 0)
                        nilai *= (0.54 + 0.46
                                * Math.cos(arg2 * penyebut))
                                * Math.sin(arg1) / arg1;
                    koefInterpolasi[idx] = (float) nilai;
                }
            }
        }
    }
    private static final class Bingkai {
        int benderaLpc;
        final int[] lsp = new int[4];
        int delayPitch;
        int selisihDelay;
        final int[] gainAdaptif = new int[3];
        final int[][] bentukTetap = new int[3][4];
        final int[] gainTetap = new int[3];
        int gainEnergi;
        int tty;

        boolean semuaNol() {
            if (benderaLpc != 0 || delayPitch != 0
                    || selisihDelay != 0 || gainEnergi != 0
                    || tty != 0) return false;
            for (int v : lsp) if (v != 0) return false;
            for (int v : gainAdaptif) if (v != 0) return false;
            for (int v : gainTetap) if (v != 0) return false;
            for (int[] baris : bentukTetap)
                for (int v : baris) if (v != 0) return false;
            return true;
        }
    }
    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            String namaFormat) throws IOException {
        if (paket.isEmpty())
            throw new IOException("EVRC tanpa paket");
        float[] mono = new float[paket.size() * 160];
        Keadaan k = new Keadaan();
        for (int i = 0; i < paket.size(); i++)
            dekodeBingkai(k, paket.get(i), mono, i * 160);
        return MesinDekodePcm.hasilStereo(mono, 1, 8000,
                namaFormat, 0);
    }
    private static int lajuDariUkuran(int ukuran) {
        switch (ukuran) {
            case 23: return PENUH;
            case 11: return SETENGAH;
            case 6: return SEPEREMPAT;
            case 3: return KUANT;
            case 1: return SENYAP;
            default: return ERASURE;
        }
    }
    private static void dekodeBingkai(Keadaan k, byte[] pkt,
            float[] keluar, int keluarOff) {
        Bingkai b = new Bingkai();
        int laju = lajuDariUkuran(pkt.length);
        int muatanMulai = 1;
        if (laju >= 0) {
            int byteLaju = pkt[0] & 0xFF;
            if (laju > byteLaju) laju = byteLaju;
            else if (laju < byteLaju) laju = ERASURE;
        } else if (lajuDariUkuran(pkt.length + 1) >= 0) {
            laju = lajuDariUkuran(pkt.length + 1);
            muatanMulai = 0;
        }
        boolean erasure = laju == ERASURE || laju <= SENYAP
                || laju == SEPEREMPAT
                || (laju == KUANT
                        && k.lajuValidTerakhir == PENUH
                        && !k.galatLalu);
        k.laju = laju;
        if (!erasure) {
            uraiBingkai(b, pkt, muatanMulai, laju);
            if (laju != KUANT && b.semuaNol()) erasure = true;
            else if (laju == KUANT && b.lsp[0] == 0xF
                    && b.lsp[1] == 0xF && b.gainEnergi == 0xFF)
                erasure = true;
            else if (!dekodeLspf(k, b)) erasure = true;
        }
        float[] idelay = new float[3];
        if (!erasure && (laju == PENUH || laju == SETENGAH)) {
            if (b.delayPitch > 100) erasure = true;
            else {
                k.delayPitch = b.delayPitch + 20;
                if (b.selisihDelay != 0) {
                    int p = (int) k.delayPitch - b.selisihDelay
                            + 16;
                    if (p < 20 || p > 120) erasure = true;
                }
            }
            if (!erasure) {
                if (b.selisihDelay != 0 && laju == PENUH
                        && k.galatLalu)
                    rekonstruksiKontur(k, b);
                if (Math.abs(k.delayPitch - k.delayPitchLalu)
                        > 15)
                    k.delayPitchLalu = k.delayPitch;
                k.rataGainAdaptif = k.rataGainTetap = 0;
            }
        } else if (!erasure) { // kuantisasi energi
            idelay[0] = idelay[1] = idelay[2] = 20;
            for (int i = 0; i < 3; i++)
                k.vektorEnergi[i] = (float) Math.pow(10,
                        MesinEvrcTabel.KUANTISASI_ENERGI[
                                b.gainEnergi * 3 + i]);
            k.gainEnergiLalu = b.gainEnergi;
        }
        if (erasure) {
            MesinEvrcErasure.bingkai(k, keluar, keluarOff);
        } else {
            for (int s = 0; s < 3; s++) {
                float[] ilspf = interpolasiLsp(k, s);
                if (laju != KUANT)
                    interpolasiDelay(idelay, k.delayPitch,
                            k.delayPitchLalu, s);
                int lagPitch = Math.round(
                        (idelay[1] + idelay[0]) / 2.0f);
                float[] ilpc = koefPrediktor(ilspf);
                if (b.benderaLpc != 0 && k.galatLalu)
                    pelebaranPita(ilpc, ilpc, 0.75f);
                int ukuranSub = UKURAN_SUB[s];
                if (laju != KUANT) {
                    float f = (float) Math.exp(
                            (laju == SETENGAH ? 0.5 : 0.25)
                                    * (b.gainTetap[s] + 1));
                    float gainAdaptif = GAIN_PITCH[
                            b.gainAdaptif[s]];
                    k.rataGainAdaptif += gainAdaptif / 3;
                    k.rataGainTetap += f / 3;
                    eksitasiAdaptif(k, gainAdaptif, idelay,
                            ukuranSub);
                    float[] tetap = new float[60];
                    eksitasiTetap(b, s, laju, tetap, gainAdaptif,
                            lagPitch, ukuranSub);
                    for (int j = 0; j < ukuranSub; j++)
                        k.pitch[128 + j] += f * tetap[j];
                    k.skalaPudar = Math.min(k.skalaPudar + 0.2f,
                            1.0f);
                } else {
                    for (int j = 0; j < ukuranSub; j++)
                        k.pitch[128 + j] = k.vektorEnergi[s];
                }
                geserPitch(k, ukuranSub);
                float[] sementara = new float[54];
                sintesis(k.pitch, 128, ilpc, k.memSintesis,
                        ukuranSub, sementara, 0);
                MesinEvrcPostfilter.saring(k, sementara, ilpc,
                        keluar, keluarOff + (s == 0 ? 0 : s == 1 ? 53 : 106),
                        lagPitch,
                        ukuranSub);
            }
        }
        System.arraycopy(k.lspf, 0, k.lspfLalu, 0, 10);
        k.galatLalu = erasure;
        k.lajuValidTerakhir = k.laju;
        if (k.laju != KUANT) k.delayPitchLalu = k.delayPitch;
        for (int i = 0; i < 160; i++)
            keluar[keluarOff + i] /= 32768;
    }
    private static void rekonstruksiKontur(Keadaan k,
            Bingkai b) {
        System.arraycopy(k.pitchCadangan, 0, k.pitch, 0, 128);
        float delay = k.delayPitchLalu;
        k.delayPitchLalu = delay - b.selisihDelay + 16.0f;
        if (Math.abs(k.delayPitch - delay) > 15)
            delay = k.delayPitch;
        float[] idelay = new float[3];
        for (int s = 0; s < 3; s++) {
            interpolasiDelay(idelay, delay, k.delayPitchLalu, s);
            eksitasiAdaptif(k, k.rataGainAdaptif, idelay,
                    UKURAN_SUB[s]);
            geserPitch(k, UKURAN_SUB[s]);
        }
    }
    static void geserPitch(Keadaan k, int ukuranSub) {
        System.arraycopy(k.pitch, ukuranSub, k.pitch, 0, 128);
    }
    private static void uraiBingkai(Bingkai b, byte[] pkt,
            int mulai, int laju) {
        MesinAcelp.BitMsb bit = new MesinAcelp.BitMsb(
                java.util.Arrays.copyOfRange(pkt, mulai,
                        pkt.length));
        if (laju == PENUH) {
            b.benderaLpc = bit.ambil(1);
            b.lsp[0] = bit.ambil(6);
            b.lsp[1] = bit.ambil(6);
            b.lsp[2] = bit.ambil(9);
            b.lsp[3] = bit.ambil(7);
            b.delayPitch = bit.ambil(7);
            b.selisihDelay = bit.ambil(5);
            for (int s = 0; s < 3; s++) {
                b.gainAdaptif[s] = bit.ambil(3);
                b.bentukTetap[s][0] = bit.ambil(8);
                b.bentukTetap[s][1] = bit.ambil(8);
                b.bentukTetap[s][2] = bit.ambil(8);
                b.bentukTetap[s][3] = bit.ambil(11);
                b.gainTetap[s] = bit.ambil(5);
            }
            b.tty = bit.ambil(1);
        } else if (laju == SETENGAH) {
            b.lsp[0] = bit.ambil(7);
            b.lsp[1] = bit.ambil(7);
            b.lsp[2] = bit.ambil(8);
            b.delayPitch = bit.ambil(7);
            for (int s = 0; s < 3; s++) {
                b.gainAdaptif[s] = bit.ambil(3);
                b.bentukTetap[s][0] = bit.ambil(10);
                b.gainTetap[s] = bit.ambil(4);
            }
        } else { // kuantisasi
            b.lsp[0] = bit.ambil(4);
            b.lsp[1] = bit.ambil(4);
            b.gainEnergi = bit.ambil(8);
        }
    }
    private static boolean dekodeLspf(Keadaan k, Bingkai b) {
        float[][] codebook;
        int[] ukuranBaris;
        if (k.laju == PENUH) {
            codebook = new float[][]{
                MesinEvrcTabel.CB_LSP_PENUH1,
                MesinEvrcTabel.CB_LSP_PENUH2,
                MesinEvrcTabel.CB_LSP_PENUH3,
                MesinEvrcTabel.CB_LSP_PENUH4};
            ukuranBaris = new int[]{2, 2, 3, 3};
        } else if (k.laju == SETENGAH) {
            codebook = new float[][]{
                MesinEvrcTabel2.CB_LSP_SETENGAH1,
                MesinEvrcTabel2.CB_LSP_SETENGAH2,
                MesinEvrcTabel2.CB_LSP_SETENGAH3};
            ukuranBaris = new int[]{3, 3, 4};
        } else {
            codebook = new float[][]{
                MesinEvrcTabel2.CB_LSP_KUANT1,
                MesinEvrcTabel2.CB_LSP_KUANT2};
            ukuranBaris = new int[]{5, 5};
        }
        int pos = 0;
        for (int i = 0; i < codebook.length; i++)
            for (int j = 0; j < ukuranBaris[i]; j++)
                k.lspf[pos++] = codebook[i][
                        b.lsp[i] * ukuranBaris[i] + j];
        for (int i = 1; i < 10; i++)
            if (k.lspf[i] <= k.lspf[i - 1]) return false;
        pos = 0;
        for (int i = 0; i < codebook.length - 1; i++) {
            pos += ukuranBaris[i];
            if (k.lspf[pos] - k.lspf[pos - 1]
                    <= 0.05 / (2.0 * Math.PI)) return false;
        }
        return true;
    }
    static float[] interpolasiLsp(Keadaan k, int sub) {
        float[] faktor = {0.1667f, 0.5f, 0.8333f};
        float[] hasil = new float[10];
        for (int i = 0; i < 10; i++)
            hasil[i] = (1 - faktor[sub]) * k.lspfLalu[i]
                    + faktor[sub] * k.lspf[i];
        return hasil;
    }
    static void interpolasiDelay(float[] tujuan, float kini,
            float lalu, int sub) {
        float[] faktor = {0, 0.3313f, 0.6625f, 1, 1};
        for (int i = 0; i < 3; i++)
            tujuan[i] = (1 - faktor[sub + i]) * lalu
                    + faktor[sub + i] * kini;
    }
    static float[] koefPrediktor(float[] ilspf) {
        double[] lsp = new double[10];
        for (int i = 0; i < 10; i++)
            lsp[i] = Math.cos(2.0 * Math.PI * ilspf[i]);
        float[] ilpc = new float[10];
        float[] a1 = new float[5], a2 = new float[5];
        float[] b1 = new float[5], b2 = new float[5];
        for (int kk = 0; kk <= 10; kk++) {
            float[] a = new float[6], bb = new float[6];
            a[0] = kk < 2 ? 0.25f : 0;
            bb[0] = kk < 2 ? (kk < 1 ? 0.25f : -0.25f) : 0;
            for (int i = 0; i < 5; i++) {
                a[i + 1] = (float) (a[i] - 2 * lsp[i * 2]
                        * a1[i] + a2[i]);
                bb[i + 1] = (float) (bb[i] - 2 * lsp[i * 2 + 1]
                        * b1[i] + b2[i]);
                a2[i] = a1[i];
                a1[i] = a[i];
                b2[i] = b1[i];
                b1[i] = bb[i];
            }
            if (kk != 0) ilpc[kk - 1] = 2.0f * (a[5] + bb[5]);
        }
        return ilpc;
    }
    private static void interpolasiSinc(Keadaan k, int pos,
            float delay) {
        int offset = Math.round(delay);
        int t = (int) ((offset - delay + 0.5f) * 8.0f + 0.5f);
        if (t == 8) {
            t = 0;
            offset--;
        }
        int dari = pos - offset - 8;
        int idx = t * 17;
        float jumlah = 0;
        for (int i = 0; i < 17; i++)
            jumlah += k.koefInterpolasi[idx + i]
                    * k.pitch[dari + i];
        k.pitch[pos] = jumlah;
    }

    static void eksitasiAdaptif(Keadaan k, float gain,
            float[] delay, int panjang) {
        float penyebut = (delay[1] - delay[0]) / panjang;
        for (int i = 0; i < panjang; i++)
            interpolasiSinc(k, 128 + i, delay[0] + i * penyebut);
        penyebut = (delay[2] - delay[1]) / panjang;
        for (int i = 0; i < 10; i++)
            interpolasiSinc(k, 128 + panjang + i,
                    delay[1] + i * penyebut);
        for (int i = 0; i < panjang; i++)
            k.pitch[128 + i] *= gain;
    }

    private static void eksitasiTetap(Bingkai b, int sub,
            int laju, float[] tetap, float gainPitch,
            int lagPitch, int ukuranSub) {
        if (laju == PENUH) {
            int[] indeks = b.bentukTetap[sub];
            int offset = (indeks[3] >> 9) & 3;
            for (int i = 0; i < 3; i++) {
                int pos1 = ((indeks[i] & 0x7F) / 11) * 5
                        + ((i + offset) % 5);
                int pos2 = ((indeks[i] & 0x7F) % 11) * 5
                        + ((i + offset) % 5);
                tetap[pos1] = (indeks[i] & 0x80) != 0 ? -1 : 1;
                if (pos2 < pos1) tetap[pos2] = -tetap[pos1];
                else tetap[pos2] += tetap[pos1];
            }
            int pos1 = ((indeks[3] & 0x7F) / 11) * 5
                    + ((3 + offset) % 5);
            int pos2 = ((indeks[3] & 0x7F) % 11) * 5
                    + ((4 + offset) % 5);
            tetap[pos1] = (indeks[3] & 0x100) != 0 ? -1 : 1;
            tetap[pos2] = (indeks[3] & 0x80) != 0 ? -1 : 1;
        } else {
            int indeks = b.bentukTetap[sub][0];
            float tanda = (indeks & 0x200) != 0 ? -1 : 1;
            tetap[(indeks & 7) * 7 + 4] += tanda;
            tetap[((indeks >> 3) & 7) * 7 + 2] -= tanda;
            tetap[((indeks >> 6) & 7) * 7] += tanda;
        }
        float gain = Math.max(0.2f, Math.min(0.9f, gainPitch));
        for (int i = lagPitch; i < ukuranSub; i++)
            tetap[i] += gain * tetap[i - lagPitch];
    }

    static void sintesis(float[] masuk, int masukOff,
            float[] koef, float[] mem, int panjang,
            float[] keluar, int keluarOff) {
        for (int i = 0; i < panjang; i++) {
            float v = masuk[masukOff + i];
            for (int j = 9; j > 0; j--) {
                v -= koef[j] * mem[j];
                mem[j] = mem[j - 1];
            }
            v -= koef[0] * mem[0];
            mem[0] = v;
            keluar[keluarOff + i] = v;
        }
    }

    static void pelebaranPita(float[] koef, float[] masuk,
            float gamma) {
        double faktor = gamma;
        for (int i = 0; i < 10; i++) {
            koef[i] = (float) (masuk[i] * faktor);
            faktor *= gamma;
        }
    }
}
