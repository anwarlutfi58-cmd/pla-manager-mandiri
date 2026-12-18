package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.List;

/**
 * Dekoder SIPR/ACELP.NET (RealAudio) tulisan sendiri:
 * mode 8 kHz 8k5/6k5/5k0 di sini, mode 16 kHz di
 * MesinSipr16. Tiap bingkai: VQ LSF lima tahap dengan
 * prediktor MA 0,33, interpolasi LSP ke LPC orde-10 per
 * subbingkai 48 sampel, eksitasi adaptif pitch pecahan
 * sepertiga, pulsa tetap jarang yang dikonvolusi respons
 * impuls berbobot, gain codebook terprediksi energi,
 * sintesis LP, dan saring lolos-tinggi orde-2. Mode 5k0
 * menambah postfilter formant + AGC. Paket RealMedia
 * sudah dideinterleave MesinDekodeReal; flavor menentukan
 * mode (0=6k5 29 byte, 1=8k5 19 byte, 2=5k0 37 byte,
 * 3=16k 20 byte).
 */
final class MesinSipr {
    private MesinSipr() {}

    // Parameter mode 8 kHz: {subbingkai, bingkai/paket,
    // indeks pulsa tetap per subbingkai}.
    private static final int[][] MODE = {
        {3, 2, 3}, // 6k5
        {3, 1, 3}, // 8k5
        {5, 2, 1}, // 5k0
    };
    private static final String[] NAMA_MODE =
            {"6k5", "8k5", "5k0", "16k"};
    private static final int[] UKURAN_PAKET = {29, 19, 37, 20};
    private static final int[] BIT_VQ = {6, 7, 7, 7, 5};
    private static final float[][] CB_LSF = {
        MesinSiprTabel.CB_LSF1, MesinSiprTabel.CB_LSF2,
        MesinSiprTabel.CB_LSF3, MesinSiprTabel.CB_LSF4,
        MesinSiprTabel.CB_LSF5,
    };

    /** Keadaan dekoder 8 kHz antarbingkai. */
    private static final class Keadaan {
        final float[] riwayatLsf = new float[10];
        final double[] riwayatLsp = new double[10];
        final float[] eksitasi = new float[512];
        final float[] sintesis = new float[10 + 240];
        final float[] riwayatEnergi = {-14, -14, -14, -14};
        final float[] memLolosTinggi = new float[2];
        final float[] memPostfilter = new float[10];
        final float[] memPostfilter5k0 = new float[10];
        final float[] sintesisPostfilter = new float[10 + 240];
        final float[] memTilt = new float[1];
        final float[] memAgc = new float[1];
        float gainPitchLalu;
        float memGain;

        Keadaan() {
            for (int i = 0; i < 10; i++)
                riwayatLsp[i] = Math.cos((i + 1) * Math.PI / 11);
        }
    }

    /** Parameter satu bingkai hasil urai bit. */
    private static final class Param {
        final int[] vq = new int[5];
        final int[] lag = new int[5];
        final int[][] pulsa = new int[5][3];
        final int[] gain = new int[5];
    }

    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            int flavor, int fs) throws IOException {
        if (flavor < 0 || flavor > 3)
            throw new IOException("SIPR/ACELP.NET flavor "
                    + flavor + " tidak dikenal");
        if (flavor == 3)
            return MesinSipr16.dekode(paket);
        int ukuran = UKURAN_PAKET[flavor];
        int subbingkai = MODE[flavor][0];
        int bingkaiPerPaket = MODE[flavor][1];
        int sampelPerPaket = bingkaiPerPaket * subbingkai * 48;
        float[] mono = new float[paket.size() * sampelPerPaket];
        Keadaan k = new Keadaan();
        int pos = 0;
        for (byte[] pkt : paket) {
            if (pkt.length < ukuran) continue;
            MesinAcelp.BitLe bit = new MesinAcelp.BitLe(pkt);
            for (int f = 0; f < bingkaiPerPaket; f++) {
                Param p = bacaParam(bit, flavor);
                dekodeBingkai(k, p, flavor, mono, pos);
                pos += subbingkai * 48;
            }
        }
        if (pos == 0)
            throw new IOException("SIPR/ACELP.NET tanpa paket "
                    + ukuran + " byte yang utuh");
        float[] isi = pos == mono.length ? mono
                : java.util.Arrays.copyOf(mono, pos);
        return MesinDekodePcm.hasilStereo(isi, 1,
                fs > 0 ? fs : 8000,
                "RealMedia SIPR/ACELP.NET " + NAMA_MODE[flavor],
                0);
    }

    private static Param bacaParam(MesinAcelp.BitLe bit,
            int flavor) {
        Param p = new Param();
        for (int i = 0; i < 5; i++) p.vq[i] = bit.ambil(BIT_VQ[i]);
        int subbingkai = MODE[flavor][0];
        int jumlahPulsa = MODE[flavor][2];
        int[] bitLag = {8, 5, 5, 5, 5};
        if (flavor == 2) bitLag[2] = 8; // 5k0: lag ketiga mutlak
        int bitPulsa = flavor == 0 ? 5 : flavor == 1 ? 9 : 10;
        for (int s = 0; s < subbingkai; s++) {
            p.lag[s] = bit.ambil(bitLag[s]);
            for (int j = 0; j < jumlahPulsa; j++)
                p.pulsa[s][j] = bit.ambil(bitPulsa);
            p.gain[s] = bit.ambil(7);
        }
        return p;
    }

    /** LSF baru (kosinus 9 pertama + faktor khusus ke-10). */
    private static float[] dekodeLsf(Keadaan k, Param p) {
        float[] sementara = new float[10];
        for (int i = 0; i < 5; i++) {
            sementara[2 * i] = CB_LSF[i][p.vq[i] * 2];
            sementara[2 * i + 1] = CB_LSF[i][p.vq[i] * 2 + 1];
        }
        float[] lsf = new float[10];
        for (int i = 0; i < 10; i++)
            lsf[i] = k.riwayatLsf[i] * 0.33f + sementara[i]
                    + MesinSiprTabel.RATA_LSF[i];
        MesinAcelp.urutkan(lsf, 9);
        MesinAcelp.jarakMinimumLsf(lsf, 0.0125 * Math.PI, 9);
        lsf[9] = Math.min(lsf[9], (float) (1.3 * Math.PI));
        System.arraycopy(sementara, 0, k.riwayatLsf, 0, 10);
        for (int i = 0; i < 9; i++)
            lsf[i] = (float) Math.cos(lsf[i]);
        lsf[9] *= 6.153848f / (float) Math.PI;
        return lsf;
    }

    /** Pulsa tetap jarang {posisi[], tanda[], jumlah}. */
    private static int[][] pulsaTetap(int[] indeks, int flavor,
            boolean gainRendah, float[][] tandaKeluar) {
        int[] posisi = new int[6];
        float[] tanda = new float[6];
        int jumlah;
        if (flavor == 0) { // 6k5: tiga pulsa trek 3
            for (int i = 0; i < 3; i++) {
                posisi[i] = 3 * (indeks[i] & 0xF) + i;
                tanda[i] = (indeks[i] & 0x10) != 0 ? -1 : 1;
            }
            jumlah = 3;
        } else if (flavor == 1) { // 8k5: enam pulsa
            for (int i = 0; i < 3; i++) {
                posisi[2 * i] = 3 * ((indeks[i] >> 4) & 0xF) + i;
                posisi[2 * i + 1] = 3 * (indeks[i] & 0xF) + i;
                tanda[2 * i] = (indeks[i] & 0x100) != 0 ? -1 : 1;
                tanda[2 * i + 1] = posisi[2 * i + 1]
                        < posisi[2 * i] ? -tanda[2 * i]
                        : tanda[2 * i];
            }
            jumlah = 6;
        } else if (gainRendah) { // 5k0 gain pitch rendah
            int offset = (indeks[0] & 0x200) != 0 ? 2 : 0;
            int nilai = indeks[0];
            for (int i = 0; i < 3; i++) {
                int idx = (nilai & 7) * 6 + 4 - i * 2;
                tanda[i] = ((offset + idx) & 3) != 0 ? -1 : 1;
                posisi[i] = idx;
                nilai >>= 3;
            }
            jumlah = 3;
        } else { // 5k0 biasa: dua pulsa berlawanan tanda
            int subset = (indeks[0] >> 8) & 1;
            posisi[0] = ((indeks[0] >> 4) & 15) * 3 + subset;
            posisi[1] = (indeks[0] & 15) * 3 + subset + 1;
            tanda[0] = (indeks[0] & 0x200) != 0 ? -1 : 1;
            tanda[1] = -tanda[0];
            jumlah = 2;
        }
        tandaKeluar[0] = tanda;
        return new int[][]{posisi, {jumlah}};
    }

    private static void dekodeBingkai(Keadaan k, Param p,
            int flavor, float[] keluar, int keluarOff) {
        int subbingkai = MODE[flavor][0];
        float[] lsfBaru = dekodeLsf(k, p);
        float[][] lpc = new float[subbingkai][10];
        for (int s = 0; s < subbingkai; s++) {
            double t = (s + 0.5) / subbingkai;
            double[] lsp = new double[10];
            for (int i = 0; i < 10; i++)
                lsp[i] = k.riwayatLsp[i] * (1 - t)
                        + t * lsfBaru[i];
            MesinAcelp.lspKeLpcAmrwb(lsp, lpc[s], 10);
        }
        for (int i = 0; i < 10; i++) k.riwayatLsp[i] = lsfBaru[i];
        int eksOff = 200;
        int lagPertama = 0;
        float[] tajam = {0.8f, 0.8f, 0.85f};
        for (int s = 0; s < subbingkai; s++) {
            int[] lag = MesinAcelp.lagPitch(p.lag[s], lagPertama,
                    s, flavor == 2, 6);
            if (s == 0 || (s == 2 && flavor == 2))
                lagPertama = lag[0];
            MesinAcelp.interpolasi(k.eksitasi, eksOff,
                    k.eksitasi, eksOff - lag[0]
                            + (lag[1] <= 0 ? 1 : 0),
                    MesinAcelp.SINC61, 6,
                    2 * ((2 + lag[1]) % 3 + 1), 10, 48);
            float[][] tanda = new float[1][];
            int[][] pulsa = pulsaTetap(p.pulsa[s], flavor,
                    k.gainPitchLalu < 0.8f, tanda);
            float[] respons = responsImpuls(lpc[s], lag[0],
                    tajam[flavor]);
            float[] vektorTetap = new float[48];
            for (int i = 0; i < pulsa[1][0]; i++)
                for (int j = pulsa[0][i]; j < 48; j++)
                    vektorTetap[j] += tanda[0][i]
                            * respons[j - pulsa[0][i]];
            double energi = 0.01;
            for (float v : vektorTetap) energi += (double) v * v;
            float gainPitch = MesinSiprTabel.CB_GAIN[p.gain[s] * 2];
            k.gainPitchLalu = gainPitch;
            float gainTetap = MesinAcelp.gainTetap(
                    MesinSiprTabel.CB_GAIN[p.gain[s] * 2 + 1],
                    (float) (energi / 48), k.riwayatEnergi,
                    (float) (34 - 15.0
                            / (0.05 * Math.log(10) / Math.log(2))),
                    MesinSiprTabel.PRED_ENERGI);
            for (int j = 0; j < 48; j++)
                k.eksitasi[eksOff + j] = gainPitch
                        * k.eksitasi[eksOff + j]
                        + gainTetap * vektorTetap[j];
            float gainKecil = Math.min(gainPitch * 0.5f
                    * gainPitch, 0.4f);
            k.memGain = Math.min(0.7f * k.memGain
                    + 0.3f * gainKecil, gainKecil);
            gainTetap *= k.memGain;
            float[] masukanSintesis = new float[48];
            for (int j = 0; j < 48; j++)
                masukanSintesis[j] = k.eksitasi[eksOff + j]
                        - gainTetap * vektorTetap[j];
            if (flavor == 2) {
                postfilter5k0(k, lpc[s], masukanSintesis);
                MesinAcelp.sintesisLp(k.sintesisPostfilter,
                        10 + s * 48, lpc[s], k.eksitasi, eksOff,
                        48, 10);
            }
            MesinAcelp.sintesisLp(k.sintesis, 10 + s * 48,
                    lpc[s], masukanSintesis, 0, 48, 10);
            eksOff += 48;
        }
        int jumlahSampel = subbingkai * 48;
        System.arraycopy(k.sintesis, jumlahSampel, k.sintesis,
                0, 10);
        if (flavor == 2) {
            for (int s = 0; s < subbingkai; s++) {
                double energi = 0;
                for (int j = 0; j < 48; j++) {
                    float v = k.sintesisPostfilter[10 + s * 48 + j];
                    energi += (double) v * v;
                }
                MesinAcelp.agcAdaptif(k.sintesis, 10 + s * 48,
                        k.sintesis, 10 + s * 48, (float) energi,
                        48, 0.9f, k.memAgc);
            }
            System.arraycopy(k.sintesisPostfilter, jumlahSampel,
                    k.sintesisPostfilter, 0, 10);
        }
        // Geser riwayat eksitasi ke depan buffer.
        System.arraycopy(k.eksitasi, eksOff - 154, k.eksitasi,
                46, 154);
        MesinAcelp.saringanOrde2(keluar, keluarOff, k.sintesis,
                10, new float[]{-1.99997f, 1.0f},
                new float[]{-1.93307352f, 0.935891986f},
                0.939805806f, k.memLolosTinggi, jumlahSampel);
    }

    /** Respons impuls saringan berbobot + penajaman pitch. */
    private static float[] responsImpuls(float[] lpc, int lag,
            float tajam) {
        float[] masukan = new float[48];
        masukan[0] = 1.0f;
        float[] pelebaran055 = MesinAcelp.pelebaran(0.55, 10);
        float[] pelebaran07 = MesinAcelp.pelebaran(0.7, 10);
        for (int i = 0; i < 10; i++)
            masukan[i + 1] = lpc[i] * pelebaran055[i];
        float[] koef = new float[10];
        for (int i = 0; i < 10; i++)
            koef[i] = lpc[i] * pelebaran07[i];
        float[] respons = new float[10 + 48];
        MesinAcelp.sintesisLp(respons, 10, koef, masukan, 0,
                48, 10);
        float[] hasil = java.util.Arrays.copyOfRange(respons,
                10, 58);
        for (int i = lag; i < 48; i++)
            hasil[i] += tajam * hasil[i - lag];
        return hasil;
    }

    /** Postfilter formant mode 5k0 (di tempat). */
    private static void postfilter5k0(Keadaan k, float[] lpc,
            float[] sampel) {
        float[] koefKutub = new float[10];
        float[] koefNol = new float[10];
        float[] pelebaran075 = MesinAcelp.pelebaran(0.75, 10);
        float[] pelebaran05 = MesinAcelp.pelebaran(0.5, 10);
        for (int i = 0; i < 10; i++) {
            koefKutub[i] = lpc[i] * pelebaran075[i];
            koefNol[i] = lpc[i] * pelebaran05[i];
        }
        float[] kutub = new float[10 + 48];
        System.arraycopy(k.memPostfilter, 0, kutub, 0, 10);
        MesinAcelp.sintesisLp(kutub, 10, koefKutub, sampel, 0,
                48, 10);
        System.arraycopy(kutub, 48, k.memPostfilter, 0, 10);
        MesinAcelp.kompensasiTilt(k.memTilt, 0.4f, kutub, 10,
                48);
        System.arraycopy(k.memPostfilter5k0, 0, kutub, 0, 10);
        System.arraycopy(kutub, 48, k.memPostfilter5k0, 0, 10);
        MesinAcelp.sintesisNolLp(sampel, 0, koefNol, kutub, 10,
                48, 10);
    }
}
