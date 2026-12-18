package com.pla.manajermandiri.mesin;

/**
 * Postfilter APF WMA Voice tulisan sendiri: eksitasi
 * nol dari sintesis, penghalusan Kalman menurut pitch,
 * resintesis LP, denoise Wiener dari spektrum LPC
 * (RDFT 128 ke 65 bin kompleks, DCT-I/DST-I 65
 * titik), kontrol
 * gain adaptif, dan saringan DC orde-2 bila diminta
 * kepala aliran. Transformasinya dihitung langsung.
 */
final class MesinWmaVoicePostfilter {
    private MesinWmaVoicePostfilter() {}

    private static final float[] COS128 = new float[128];
    private static final float[] SIN128 = new float[128];

    static {
        for (int i = 0; i < 128; i++) {
            double sudut = 2.0 * Math.PI * i / 128.0;
            COS128[i] = (float) Math.cos(sudut);
            SIN128[i] = (float) Math.sin(sudut);
        }
    }

    /** RDFT maju 128: re/im bin 0..64 berurutan. */
    private static void rdftMaju(float[] masuk, int masukOff,
            float[] keluar) {
        for (int k = 0; k <= 64; k++) {
            float re = 0, im = 0;
            for (int n = 0; n < 128; n++) {
                int idx = (k * n) & 127;
                float v = masuk[masukOff + n];
                re += v * COS128[idx];
                im -= v * SIN128[idx];
            }
            keluar[k * 2] = re;
            keluar[k * 2 + 1] = im;
        }
    }

    /**
     * RDFT mundur 65 bin kompleks tanpa skala 1/128;
     * normalisasi koefisien dan AGC postfilter yang
     * menyesuaikan tingkat akhirnya.
     */
    private static void rdftMundur(float[] masuk,
            float[] keluar, int keluarOff) {
        for (int n = 0; n < 128; n++) {
            float jumlah = masuk[0]
                    + ((n & 1) == 0 ? masuk[128]
                            : -masuk[128]);
            for (int k = 1; k < 64; k++) {
                int idx = (k * n) & 127;
                jumlah += 2.0f * (masuk[k * 2] * COS128[idx]
                        - masuk[k * 2 + 1] * SIN128[idx]);
            }
            keluar[keluarOff + n] = jumlah;
        }
    }

    /** DCT-I 65 titik, skala 1/64. */
    private static void dctI(float[] masuk, float[] keluar) {
        for (int k = 0; k <= 64; k++) {
            double jumlah = 0.5 * (masuk[0]
                    + ((k & 1) == 0 ? masuk[64] : -masuk[64]));
            for (int n = 1; n < 64; n++)
                jumlah += masuk[n] * Math.cos(
                        Math.PI * k * n / 64.0);
            keluar[k] = (float) (jumlah / 64.0);
        }
    }

    /** DST-I 65 titik, skala 1/64, ujung nol. */
    private static void dstI(float[] masuk, float[] keluar) {
        for (int k = 0; k <= 64; k++) {
            double jumlah = 0;
            for (int n = 1; n < 64; n++)
                jumlah += masuk[n] * Math.sin(
                        Math.PI * k * n / 64.0);
            keluar[k] = (float) (jumlah / 64.0);
        }
    }

    private static float dot(float[] a, int aOff,
            float[] b, int bOff, int jumlah) {
        float hasil = 0;
        for (int i = 0; i < jumlah; i++)
            hasil += a[aOff + i] * b[bOff + i];
        return hasil;
    }

    private static int kalman(MesinWmaVoice s, int pitch,
            float[] masuk, int masukOff, float[] keluar,
            int ukuran) {
        int lagAwal = Math.max(s.minPitch, pitch - 3);
        int lagAkhir = Math.min(s.maxPitch, pitch + 3);
        float gainTerbaik = 0;
        int lagTerbaik = -1;
        for (int lag = lagAwal; lag <= lagAkhir; lag++) {
            float d = dot(masuk, masukOff, masuk,
                    masukOff - lag, ukuran);
            if (d > gainTerbaik) {
                gainTerbaik = d;
                lagTerbaik = lag;
            }
        }
        if (gainTerbaik <= 0 || lagTerbaik < 0) return -1;
        float d = dot(masuk, masukOff - lagTerbaik, masuk,
                masukOff - lagTerbaik, ukuran);
        if (d <= 0) return -1;
        float faktor = gainTerbaik <= d
                ? d / (d + 0.6f * gainTerbaik) : 0.625f;
        for (int i = 0; i < ukuran; i++) {
            float lama = masuk[masukOff - lagTerbaik + i];
            keluar[i] = lama
                    + faktor * (masuk[masukOff + i] - lama);
        }
        return 0;
    }

    private static float faktorTilt(float[] lpcs, int off,
            int jumlah) {
        float rh0 = 1.0f + dot(lpcs, off, lpcs, off, jumlah);
        float rh1 = lpcs[off] + dot(lpcs, off, lpcs,
                off + 1, jumlah - 1);
        return rh1 / rh0;
    }

    private static int jepit(float v, int min, int maks) {
        int i = (int) v;
        return i < min ? min : Math.min(i, maks);
    }

    /** Koefisien denoise dari LPC miring, domain waktu. */
    private static void hitungRespons(MesinWmaVoice s,
            float[] lpcsSumber, int fcb, float[] koefTujuan,
            int sisa) {
        float[] koef = new float[130];
        float[] lpcs = new float[130];
        float[] lpcsDct = new float[130];
        System.arraycopy(koefTujuan, 0, koef, 0, 130);
        rdftMaju(lpcsSumber, 0, lpcs);
        float min = 15.0f, maks = -15.0f;
        float terakhir = (float) Math.log10(Math.max(1e-31f,
                lpcs[64] * lpcs[64]));
        maks = Math.max(maks, terakhir);
        min = Math.min(min, terakhir);
        for (int n = 1; n < 64; n++) {
            float tmp = (float) Math.log10(Math.max(1e-31f,
                    lpcs[n * 2] * lpcs[n * 2]
                            + lpcs[n * 2 + 1]
                                    * lpcs[n * 2 + 1]));
            lpcs[n] = tmp;
            maks = Math.max(maks, tmp);
            min = Math.min(min, tmp);
        }
        float tmp0 = (float) Math.log10(Math.max(1e-31f,
                lpcs[0] * lpcs[0]));
        lpcs[0] = tmp0;
        maks = Math.max(maks, tmp0);
        min = Math.min(min, tmp0);
        float rentang = maks - min;
        lpcs[64] = terakhir;
        float iRentang = rentang > 0 ? 64.0f / rentang : 0;
        float gainKali = rentang * (fcb
                == MesinWmaVoice.FCB_BAKU
                ? 5.0f / 13.0f : 5.0f / 14.7f);
        float sudutKali = gainKali
                * (float) (8.0 * Math.log(10.0) / Math.PI);
        for (int n = 0; n <= 64; n++) {
            int idx = (int) Math.round(
                    (maks - lpcs[n]) * iRentang - 1);
            idx = Math.max(0, idx);
            float daya = MesinWmaVoiceTabel.DAYA_DENOISE[
                    Math.min(767,
                            s.denoiseStrength * 64 + idx)];
            lpcs[n] = sudutKali * daya;
            double idxD = (daya * gainKali - 0.0295)
                    * 70.570526123;
            int idxEnergi = idxD <= 0 ? 0
                    : idxD >= Integer.MAX_VALUE / 2
                            ? Integer.MAX_VALUE / 2
                            : (int) idxD;
            if (idxEnergi > 127)
                koef[n] = MesinWmaVoiceTabel.ENERGI[127]
                        * (float) Math.pow(1.0331663,
                                idxEnergi - 127);
            else
                koef[n] = MesinWmaVoiceTabel.ENERGI[
                        Math.max(0, idxEnergi)];
        }
        dctI(lpcs, lpcsDct);
        dstI(lpcsDct, lpcs);
        int idx = 255 + jepit(lpcs[64], -255, 255);
        koef[0] = koef[0] * s.cosTab[idx];
        idx = 255 + jepit(lpcs[64] - 2 * lpcs[63],
                -255, 255);
        float koefTerakhir = koef[64] * s.cosTab[idx];
        for (int n = 63; n >= 1; n--) {
            float arg = ((n & 1) != 0 ? -lpcs[64] : lpcs[64])
                    - 2 * lpcs[n - 1];
            idx = 255 + jepit(arg, -255, 255);
            koef[n * 2 + 1] = koef[n] * s.sinTab[idx];
            koef[n * 2] = koef[n] * s.cosTab[idx];
        }
        koef[64] = koefTerakhir;
        rdftMundur(koef, koefTujuan, 0);
        for (int i = sisa; i < 128; i++) koefTujuan[i] = 0;
        if (s.denoiseTilt) {
            koefTujuan[sisa - 1] = 0;
            float[] mem = {0};
            MesinAcelp.kompensasiTilt(mem,
                    -1.8f * faktorTilt(koefTujuan, 0,
                            sisa - 1),
                    koefTujuan, 0, sisa);
        }
        float sq = (1.0f / 64.0f) * (float) Math.sqrt(
                1.0f / dot(koefTujuan, 0, koefTujuan, 0,
                        sisa));
        for (int i = 0; i < sisa; i++) koefTujuan[i] *= sq;
    }

    private static void denoiseWiener(MesinWmaVoice s,
            int fcb, float[] synthPf, int pfOff, int ukuran,
            float[] lpcs) {
        int sisa = 0;
        if (fcb != MesinWmaVoice.FCB_SENYAP) {
            float[] koefF = new float[130];
            float[] synthF = new float[130];
            float[] miring = s.tiltedLpcs;
            float[] koef = s.denoiseCoeffs;
            miring[0] = 1.0f;
            System.arraycopy(lpcs, 0, miring, 1, s.lsps);
            for (int i = s.lsps + 1; i < 128; i++)
                miring[i] = 0;
            float[] mem = {0};
            MesinAcelp.kompensasiTilt(mem,
                    0.7f * faktorTilt(lpcs, 0, s.lsps),
                    miring, 0, s.lsps + 2);
            sisa = Math.min(127 - ukuran, ukuran - 1);
            hitungRespons(s, miring, fcb, koef, sisa);
            for (int i = ukuran; i < 128; i++)
                synthPf[pfOff + i] = 0;
            rdftMaju(synthPf, pfOff, synthF);
            rdftMaju(koef, 0, koefF);
            synthF[0] *= koefF[0];
            synthF[1] *= koefF[1];
            for (int n = 1; n <= 64; n++) {
                float v1 = synthF[n * 2];
                float v2 = synthF[n * 2 + 1];
                synthF[n * 2] = v1 * koefF[n * 2]
                        - v2 * koefF[n * 2 + 1];
                synthF[n * 2 + 1] = v2 * koefF[n * 2]
                        + v1 * koefF[n * 2 + 1];
            }
            rdftMundur(synthF, synthPf, pfOff);
        }
        if (s.denoiseCacheSize > 0) {
            int lim = Math.min(s.denoiseCacheSize, ukuran);
            for (int i = 0; i < lim; i++)
                synthPf[pfOff + i] += s.denoiseCache[i];
            s.denoiseCacheSize -= lim;
            if (s.denoiseCacheSize > 0)
                System.arraycopy(s.denoiseCache, ukuran,
                        s.denoiseCache, 0,
                        s.denoiseCacheSize);
        }
        if (fcb != MesinWmaVoice.FCB_SENYAP) {
            int lim = Math.min(sisa, s.denoiseCacheSize);
            for (int i = 0; i < lim; i++)
                s.denoiseCache[i] += synthPf[pfOff + ukuran
                        + i];
            if (lim < sisa) {
                System.arraycopy(synthPf, pfOff + ukuran + lim,
                        s.denoiseCache, lim, sisa - lim);
                s.denoiseCacheSize = sisa;
            }
        }
    }

    /** Postfilter satu paruh bingkai (80 sampel). */
    static void postfilter(MesinWmaVoice s, float[] synth,
            int synthOff, float[] sampel, int sampelOff,
            int ukuran, float[] lpcs, float[] nol,
            int nolOff, int fcb, int pitch) {
        MesinAcelp.sintesisNolLp(nol, nolOff, lpcs, synth,
                synthOff, ukuran, s.lsps);
        float[] masuk = nol;
        int masukOff = nolOff;
        if (fcb >= MesinWmaVoice.FCB_AW) {
            float[] halus = new float[ukuran];
            if (kalman(s, pitch, nol, nolOff, halus,
                    ukuran) == 0) {
                masuk = halus;
                masukOff = 0;
            }
        }
        float[] synthPf = s.synthFilterOut;
        int pfOff = 16;
        MesinAcelp.sintesisLp(synthPf, pfOff, lpcs, masuk,
                masukOff, ukuran, s.lsps);
        System.arraycopy(synthPf, pfOff + ukuran - s.lsps,
                synthPf, 16 - s.lsps, s.lsps);
        denoiseWiener(s, fcb, synthPf, pfOff, ukuran, lpcs);
        float energiSynth = 0, energiPost = 0;
        for (int i = 0; i < ukuran; i++) {
            energiSynth += Math.abs(synth[synthOff + i]);
            energiPost += Math.abs(synthPf[pfOff + i]);
        }
        float skala = energiPost == 0 ? 0
                : 0.01f * energiSynth / energiPost;
        float mem = s.postAgc;
        for (int i = 0; i < ukuran; i++) {
            mem = 0.99f * mem + skala;
            sampel[sampelOff + i] = synthPf[pfOff + i] * mem;
        }
        s.postAgc = mem;
        if (s.dcLevel > 8)
            MesinAcelp.saringanOrde2(sampel, sampelOff,
                    sampel, sampelOff,
                    new float[]{-1.99997f, 1.0f},
                    new float[]{-1.9330735188f,
                            0.93589198496f},
                    0.93980580475f, s.dcfMem, ukuran);
    }
}
