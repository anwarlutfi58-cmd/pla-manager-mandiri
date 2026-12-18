package com.pla.manajermandiri.mesin;

/**
 * Bagian blok WMA Voice tulisan sendiri: pulsa
 * jendela adaptif pitch (AW), codebook baku untuk
 * senyap, pulsa eksitasi, gain ACB/FCB terprediksi,
 * eksitasi adaptif asimetris/hamming, dan sintesis LP
 * per blok. Tabelnya fakta format di MesinWmaVoiceTabel.
 */
final class MesinWmaVoiceBlok {
    private MesinWmaVoiceBlok() {}

    /** Kumpulan pulsa codebook tetap satu blok. */
    static final class Pulsa {
        final int[] x = new int[16];
        final float[] y = new float[16];
        int n;
        int pitchLag;
        int maskTanpaUlang;
    }

    // ===== Pulsa AW =====

    private static final int[] AW_AWAL = {
        -11, -9, -7, -5, -3, -1, 1, 3, 5, 7, 9, 11,
        13, 15, 18, 17, 19, 20, 21, 22, 23, 24, 25, 26,
        27, 28, 29, 30, 31, 32, 33, 35, 37, 39, 41, 43,
        45, 47, 49, 51, 53, 55, 57, 59, 61, 63, 65, 67,
        69, 71, 73, 75, 77, 79, 81, 83, 85, 87, 89, 91,
        93, 95, 97, 99, 101, 103, 105, 107, 109, 111,
        113, 115, 117, 119, 121, 123, 125, 127, 129, 131,
        133, 135, 137, 139, 141, 143, 145, 147, 149, 151,
        153, 155, 157, 159
    };

    /** Koordinat pulsa AW dan pembagian dua blok. */
    static void awKoordinat(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, int[] pitch) {
        int bit = gb.ambil(6);
        s.awIdxExt = false;
        if (bit >= 54) {
            s.awIdxExt = true;
            bit += (bit - 54) * 3 + gb.ambil(2);
        }
        s.awPulseRange = Math.min(pitch[0], pitch[1]) > 32
                ? 24 : 16;
        int offset = AW_AWAL[bit];
        while (offset < 0) offset += pitch[0];
        s.awNPulses[0] = (pitch[0] - 1 + 80 - offset)
                / pitch[0];
        s.awFirstOff[0] = offset - s.awPulseRange / 2;
        offset += s.awNPulses[0] * pitch[0];
        s.awNPulses[1] = (pitch[1] - 1 + 160 - offset)
                / pitch[1];
        s.awFirstOff[1] = offset
                - (160 + s.awPulseRange) / 2;
        if (AW_AWAL[bit] < 80) {
            while (s.awFirstOff[1] - pitch[1]
                    + s.awPulseRange > 0)
                s.awFirstOff[1] -= pitch[1];
            if (AW_AWAL[bit] < 0)
                while (s.awFirstOff[0] - pitch[0]
                        + s.awPulseRange > 0)
                    s.awFirstOff[0] -= pitch[0];
        }
    }

    private static void awSet1(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, int blok,
            Pulsa pulsa) {
        int val = gb.ambil(12
                - 2 * (s.awIdxExt && blok == 0 ? 1 : 0));
        if (s.awNPulses[blok] > 0) {
            int jumlah = s.awPulseRange == 24 ? 3 : 4;
            int maskNilai = s.awPulseRange == 24 ? 8 : 4;
            int maskIndeks = s.awPulseRange == 24 ? 7 : 3;
            int geser = s.awPulseRange == 24 ? 4 : 3;
            for (int n = jumlah - 1; n >= 0;
                    n--, val >>= geser) {
                pulsa.y[pulsa.n] = (val & maskNilai) != 0
                        ? -1.0f : 1.0f;
                int x = (val & maskIndeks) * jumlah + n
                        + s.awFirstOff[blok];
                while (x < 0) x += pulsa.pitchLag;
                pulsa.x[pulsa.n] = x;
                if (x < 80) pulsa.n++;
            }
        } else {
            int num2 = (val & 0x1FF) >> 1;
            int delta, idx;
            if (num2 < 79) { delta = 1; idx = num2 + 1; }
            else if (num2 < 156) {
                delta = 3; idx = num2 + 1 - 77;
            } else if (num2 < 231) {
                delta = 5; idx = num2 + 1 - 152;
            } else { delta = 7; idx = num2 + 1 - 225; }
            float v = (val & 0x200) != 0 ? -1.0f : 1.0f;
            pulsa.maskTanpaUlang |= 3 << pulsa.n;
            pulsa.x[pulsa.n] = idx - delta;
            pulsa.y[pulsa.n] = v;
            pulsa.x[pulsa.n + 1] = idx;
            pulsa.y[pulsa.n + 1] = (val & 1) != 0 ? -v : v;
            pulsa.n += 2;
        }
    }

    private static int awSet2(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, int blok,
            Pulsa pulsa) {
        int pulseOff = s.awFirstOff[blok];
        if (s.awNPulses[blok] > 0)
            while (pulseOff + s.awPulseRange < 1)
                pulseOff += pulsa.pitchLag;
        int range;
        if (s.awNPulses[0] > 0) {
            if (blok == 0) range = 32;
            else {
                range = 8;
                if (s.awNPulses[blok] > 0)
                    pulseOff = s.awNextCache;
            }
        } else range = 16;
        int pulseStart = s.awNPulses[blok] > 0
                ? pulseOff - range / 2 : 0;
        boolean[] pakai = new boolean[80];
        java.util.Arrays.fill(pakai, true);
        if (s.awNPulses[blok] > 0)
            for (int idx = pulseOff; idx < 80;
                    idx += pulsa.pitchLag)
                for (int j = idx; j < idx + s.awPulseRange;
                        j++)
                    if (j >= 0 && j < 80) pakai[j] = false;
        int aidx = gb.ambil(s.awNPulses[0] > 0
                ? 5 - 2 * blok : 4);
        int startOff = 0;
        for (int n = 0; n <= aidx; pulseStart++) {
            int idx = pulseStart;
            while (idx < 0) idx += pulsa.pitchLag;
            if (idx >= 80) {
                idx = -1;
                for (int j = 0; j < 80; j++)
                    if (pakai[j]) { idx = j; break; }
                if (idx < 0) return -1;
            }
            if (pakai[idx]) {
                pakai[idx] = false;
                n++;
                startOff = idx;
            }
        }
        pulsa.x[pulsa.n] = startOff;
        pulsa.y[pulsa.n] = gb.ambil(1) != 0 ? -1.0f : 1.0f;
        pulsa.n++;
        int sisa = (80 - startOff) % pulsa.pitchLag;
        s.awNextCache = sisa != 0 ? pulsa.pitchLag - sisa : 0;
        return 0;
    }

    // ===== Blok =====

    /** Indeks semu-acak codebook baku dari penghitung. */
    static int acakBaku(int frameCntr, int blok, int ukuran) {
        int x = blok * 1877 + frameCntr;
        if (x >= 0xFFFF) x -= 0xFFFF;
        long z = (49995L * x) / (5L * (x % 9) + 6);
        return (int) (z & 0xFFFF) % (1000 - ukuran);
    }

    private static void blokBaku(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, int blok, int ukuran,
            int fcb, float[] eksitasi, int eksOff) {
        int rIdx;
        float gain;
        if (fcb == MesinWmaVoice.FCB_SENYAP) {
            rIdx = acakBaku(s.frameCntr, blok, ukuran);
            gain = s.silenceGain;
        } else {
            rIdx = gb.ambil(8);
            gain = MesinWmaVoiceTabel.GAIN_UNIVERSAL[
                    gb.ambil(6)];
        }
        java.util.Arrays.fill(s.gainPredErr, 0);
        for (int i = 0; i < ukuran; i++)
            eksitasi[eksOff + i] = MesinWmaVoiceTabel
                    .CODEBOOK_BAKU[rIdx + i] * gain;
    }

    private static final float[] KOEF_GAIN = {
        0.8169f, -0.06545f, 0.1726f, 0.0185f, -0.0359f,
        0.0458f
    };

    private static void blokFcbAcb(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, int blok, int ukuran,
            int pitchSh2, int acb, int fcb, int logBlok,
            int dblPulses, float[] eksitasi, int eksOff) {
        float[] pulsaSampel = new float[ukuran];
        Pulsa pulsa = new Pulsa();
        pulsa.pitchLag = pitchSh2 >> 2;
        if (fcb == MesinWmaVoice.FCB_AW) {
            awSet1(s, gb, blok, pulsa);
            if (awSet2(s, gb, blok, pulsa) < 0) {
                int rIdx = acakBaku(s.frameCntr, blok,
                        ukuran);
                for (int i = 0; i < ukuran; i++)
                    eksitasi[eksOff + i] = MesinWmaVoiceTabel
                            .CODEBOOK_BAKU[rIdx + i]
                            * s.silenceGain;
                gb.lewati(8);
                return;
            }
        } else {
            int bitOffset = 5 - logBlok;
            pulsa.maskTanpaUlang = -1;
            for (int n = 0; n < 5; n++) {
                float tanda = gb.ambil(1) != 0 ? 1.0f : -1.0f;
                int pos1 = gb.ambil(bitOffset);
                pulsa.x[pulsa.n] = n + 5 * pos1;
                pulsa.y[pulsa.n++] = tanda;
                if (n < dblPulses) {
                    int pos2 = gb.ambil(bitOffset);
                    pulsa.x[pulsa.n] = n + 5 * pos2;
                    pulsa.y[pulsa.n++] = pos1 < pos2
                            ? -tanda : tanda;
                }
            }
        }
        for (int i = 0; i < pulsa.n; i++) {
            float nilai = pulsa.y[i];
            for (int j = pulsa.x[i]; j < ukuran;
                    j += pulsa.pitchLag) {
                pulsaSampel[j] += nilai;
                if ((pulsa.maskTanpaUlang & (1 << i)) != 0)
                    break;
            }
        }
        int idx = gb.ambil(7);
        float dot = 0;
        for (int i = 0; i < 6; i++)
            dot += s.gainPredErr[i] * KOEF_GAIN[i];
        float gainFcb = (float) Math.exp(dot - 5.2409161640
                + MesinWmaVoiceTabel.GAIN_FCB[idx]);
        float gainAcb = MesinWmaVoiceTabel.GAIN_ACB[idx];
        float predErr = Math.max(-2.9957322736f, Math.min(
                1.6094379124f,
                MesinWmaVoiceTabel.GAIN_FCB[idx]));
        int bobot = 8 >> logBlok;
        System.arraycopy(s.gainPredErr, 0, s.gainPredErr,
                bobot, 6 - bobot);
        for (int i = 0; i < bobot; i++)
            s.gainPredErr[i] = predErr;
        if (acb == MesinWmaVoice.ACB_ASIMETRIS) {
            int n = 0;
            while (n < ukuran) {
                int absIdx = blok * ukuran + n;
                int pitchSh16 = (s.lastPitch << 16)
                        + s.pitchDiffSh16 * absIdx;
                int pitch = (pitchSh16 + 0x6FFF) >> 16;
                int idxSh16 = ((pitch << 16) - pitchSh16) * 8
                        + 0x58000;
                int pecahan = idxSh16 >> 16;
                int panjang;
                if (s.pitchDiffSh16 != 0) {
                    int berikut = s.pitchDiffSh16 > 0
                            ? idxSh16 & ~0xFFFF
                            : (idxSh16 + 0x10000) & ~0xFFFF;
                    panjang = (idxSh16 - berikut)
                            / s.pitchDiffSh16 / 8;
                    panjang = Math.max(1, Math.min(
                            ukuran - n, panjang));
                } else panjang = ukuran - n;
                MesinAcelp.interpolasi(eksitasi, eksOff + n,
                        eksitasi, eksOff + n - pitch,
                        MesinWmaVoiceTabel.IPOL1, 17, pecahan,
                        9, panjang);
                n += panjang;
            }
        } else {
            int pitch = pitchSh2 >> 2;
            int pecahan = pitchSh2 & 3;
            if (pecahan != 0)
                MesinAcelp.interpolasi(eksitasi, eksOff,
                        eksitasi, eksOff - pitch,
                        MesinWmaVoiceTabel.IPOL2, 4, pecahan,
                        8, ukuran);
            else
                for (int i = 0; i < ukuran; i++)
                    eksitasi[eksOff + i] = eksitasi[
                            eksOff + i - pitch];
        }
        for (int i = 0; i < ukuran; i++)
            eksitasi[eksOff + i] = gainAcb
                    * eksitasi[eksOff + i]
                    + gainFcb * pulsaSampel[i];
    }

    /** Pitch hamming per blok, hasil pitch<<2. */
    static int pitchHamming(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, int blok,
            int[] pitchBlokTerakhir) {
        int t1 = (s.blockConv[1] - s.blockConv[0]) << 2;
        int t2 = (s.blockConv[2] - s.blockConv[1]) << 1;
        int t3 = s.blockConv[3] - s.blockConv[2] + 1;
        int pitchBlok;
        if (blok == 0) pitchBlok = gb.ambil(s.blockPitchNbits);
        else pitchBlok = pitchBlokTerakhir[0]
                - s.blockDeltaHrange
                + gb.ambil(s.blockDeltaNbits);
        pitchBlokTerakhir[0] = Math.max(s.blockDeltaHrange,
                Math.min(s.blockPitchRange
                        - s.blockDeltaHrange, pitchBlok));
        if (pitchBlok < t1)
            return (s.blockConv[0] << 2) + pitchBlok;
        pitchBlok -= t1;
        if (pitchBlok < t2)
            return (s.blockConv[1] << 2) + (pitchBlok << 1);
        pitchBlok -= t2;
        if (pitchBlok < t3)
            return (s.blockConv[2] + pitchBlok) << 2;
        return s.blockConv[3] << 2;
    }

    /** Sintesis satu blok: eksitasi lalu saringan LP. */
    static void sintesisBlok(MesinWmaVoice s,
            MesinWmaVoice.PembacaBit gb, int blok, int ukuran,
            int pitchSh2, double[] lsps, double[] prevLsps,
            int jenis, float[] eksitasi, int eksOff,
            float[] synth, int synthOff) {
        int acb = MesinWmaVoice.ACB_JENIS[jenis];
        int fcb = MesinWmaVoice.FCB_JENIS[jenis];
        if (acb == MesinWmaVoice.ACB_TIDAK_ADA)
            blokBaku(s, gb, blok, ukuran, fcb, eksitasi,
                    eksOff);
        else
            blokFcbAcb(s, gb, blok, ukuran, pitchSh2, acb,
                    fcb, MesinWmaVoice.LOG_BLOK[jenis],
                    MesinWmaVoice.DBL_PULSA[jenis], eksitasi,
                    eksOff);
        float fac = (blok + 0.5f)
                / MesinWmaVoice.JUMLAH_BLOK[jenis];
        double[] iLsps = new double[s.lsps];
        for (int i = 0; i < s.lsps; i++)
            iLsps[i] = Math.cos(prevLsps[i]
                    + fac * (lsps[i] - prevLsps[i]));
        float[] lpcs = new float[s.lsps];
        MesinAcelp.lspKeLpc(iLsps, lpcs, s.lsps >> 1);
        MesinAcelp.sintesisLp(synth, synthOff, lpcs,
                eksitasi, eksOff, ukuran, s.lsps);
    }
}
