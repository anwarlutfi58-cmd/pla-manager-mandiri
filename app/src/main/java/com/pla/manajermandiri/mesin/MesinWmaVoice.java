package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dekoder WMA Voice (tag 0x000A) tulisan sendiri:
 * paket blockAlign berisi superbingkai bicara 480
 * sampel (3 bingkai x 160), superbingkai terakhir
 * tiap paket ditahan dan dilengkapi bit spillover
 * paket berikutnya. Superbingkai musik (WMA Pro di
 * dalam WMA Voice, bit pertama nol) dilewati dan
 * sinkronisasi dilanjutkan pada paket berikutnya,
 * disebut apa adanya di nama format. DRM ditolak
 * pemanggil sebelum dekoder ini. Blok/LSP/pulsa di
 * MesinWmaVoiceBlok, postfilter APF di
 * MesinWmaVoicePostfilter, tabel fakta format di
 * MesinWmaVoiceTabel.
 */
final class MesinWmaVoice extends MesinWmaVoiceDasar {
    final int fs;
    final int blockAlign;
    final int spilloverBitsize;
    final int history;
    final int lsps;
    final int denoiseStrength;
    final int dcLevel;
    final int minPitch;
    final int maxPitch;
    final int pitchNbits;
    final int blockPitchNbits;
    final int blockPitchRange;
    final int blockDeltaHrange;
    final int blockDeltaNbits;
    final boolean doApf;
    final boolean denoiseTilt;
    final boolean lspQMode;
    final boolean lspDefMode;
    final int[] vbmTree = new int[25];
    final int[] blockConv = new int[4];

    boolean residual;
    final double[] prevLsps;
    int lastPitch = 40;
    int lastAcb = ACB_TIDAK_ADA;
    int pitchDiffSh16;
    int frameCntr;
    float silenceGain;
    boolean awIdxExt;
    int awPulseRange;
    final int[] awNPulses = new int[2];
    final int[] awFirstOff = new int[2];
    int awNextCache;
    final float[] gainPredErr = new float[6];
    final float[] excitationHistory = new float[416];
    final float[] synthHistory = new float[16];

    float postAgc;
    final float[] dcfMem = new float[2];
    final float[] zeroExc;
    final float[] denoiseCache = new float[160];
    int denoiseCacheSize;
    final float[] tiltedLpcs = new float[130];
    final float[] denoiseCoeffs = new float[130];
    final float[] synthFilterOut = new float[16 + 128];
    final float[] sinTab = new float[511];
    final float[] cosTab = new float[511];

    private boolean[] cache;
    int superMusik;
    int superRusak;

    private static int ceilLog2(int v) {
        return v <= 1 ? 0
                : 32 - Integer.numberOfLeadingZeros(v - 1);
    }

    private MesinWmaVoice(int fs, int blockAlign,
            byte[] ekstra, String wadah) throws IOException {
        this.fs = fs;
        this.blockAlign = blockAlign;
        if (ekstra == null || ekstra.length != 46)
            throw new IOException(wadah + " berisi WMA Voice"
                    + " dengan data tambahan "
                    + (ekstra == null ? 0 : ekstra.length)
                    + " byte, seharusnya 46 byte");
        if (blockAlign <= 0 || blockAlign > (1 << 22))
            throw new IOException(wadah + " berisi WMA Voice"
                    + " dengan blockAlign tidak wajar "
                    + blockAlign);
        int flags = MesinDekodePcm.le32(ekstra, 18);
        spilloverBitsize = 3 + ceilLog2(blockAlign);
        doApf = (flags & 1) != 0;
        denoiseStrength = (flags >> 2) & 0xF;
        if (denoiseStrength >= 12)
            throw new IOException(wadah + " berisi WMA Voice"
                    + " dengan kekuatan denoise tidak wajar "
                    + denoiseStrength);
        denoiseTilt = (flags & 0x40) != 0;
        dcLevel = (flags >> 7) & 0xF;
        lspQMode = (flags & 0x2000) != 0;
        lspDefMode = (flags & 0x4000) != 0;
        lsps = (flags & 0x1000) != 0 ? 16 : 10;
        prevLsps = new double[lsps];
        for (int i = 0; i < lsps; i++)
            prevLsps[i] = Math.PI * (i + 1.0) / (lsps + 1.0);
        java.util.Arrays.fill(vbmTree, -1);
        boolean[] bitEkstra = bitDari(ekstra, 22,
                ekstra.length - 22);
        PembacaBit gb = new PembacaBit(bitEkstra);
        int[] cntr = new int[8];
        for (int n = 0; n < 17; n++) {
            int res = gb.ambil(3);
            if (cntr[res] > 3)
                throw new IOException(wadah
                        + " berisi WMA Voice dengan pohon"
                        + " mode bit tidak wajar");
            vbmTree[res * 3 + cntr[res]++] = n;
        }
        minPitch = (int) (((long) fs * 256 / 400 + 50) >> 8);
        maxPitch = (int) (((long) fs * 256 * 37 / 2000 + 50)
                >> 8);
        int pitchRange = maxPitch - minPitch;
        if (pitchRange <= 0)
            throw new IOException(wadah + " berisi WMA Voice"
                    + " dengan rentang pitch tidak wajar");
        pitchNbits = ceilLog2(pitchRange);
        history = maxPitch + 8;
        if (minPitch < 1 || history > 416)
            throw new IOException(wadah + " berisi WMA Voice"
                    + " laju " + fs + " Hz di luar rentang"
                    + " yang dikenal dekoder ini");
        blockConv[0] = minPitch;
        blockConv[1] = pitchRange * 25 >> 6;
        blockConv[2] = pitchRange * 44 >> 6;
        blockConv[3] = maxPitch - 1;
        blockDeltaHrange = (pitchRange >> 3) & ~0xF;
        if (blockDeltaHrange <= 0)
            throw new IOException(wadah + " berisi WMA Voice"
                    + " dengan rentang delta pitch tidak"
                    + " wajar");
        blockDeltaNbits = 1 + ceilLog2(blockDeltaHrange);
        blockPitchRange = blockConv[2] + blockConv[3] + 1
                + 2 * (blockConv[1] - 2 * minPitch);
        blockPitchNbits = ceilLog2(blockPitchRange);
        zeroExc = new float[history + 480];
        if (doApf) {
            for (int i = 0; i < 256; i++)
                cosTab[i] = (float) Math.sin(
                        (i + 0.5) * Math.PI / 512.0);
            System.arraycopy(cosTab, 0, sinTab, 255, 256);
            for (int n = 0; n < 255; n++) {
                sinTab[n] = -sinTab[510 - n];
                cosTab[510 - n] = cosTab[n];
            }
        }
    }

    private static boolean[] bitDari(byte[] b, int off,
            int panjang) {
        boolean[] bit = new boolean[panjang * 8];
        for (int i = 0; i < panjang; i++)
            for (int j = 0; j < 8; j++)
                bit[i * 8 + j] = ((b[off + i] >> (7 - j))
                        & 1) != 0;
        return bit;
    }

    /**
     * Dekode daftar paket codec (ASF) atau satu blob
     * data WAV yang dipecah per blockAlign di sini.
     */
    static MesinDekodePcm.Hasil dekode(List<byte[]> paket,
            int kanal, int fs, int blockAlign,
            byte[] ekstra, String wadah) throws IOException {
        if (kanal != 1)
            throw new IOException(wadah + " berisi WMA Voice"
                    + " " + kanal + " kanal; format ini"
                    + " mono");
        MesinWmaVoice s = new MesinWmaVoice(fs, blockAlign,
                ekstra, wadah);
        List<byte[]> daftar = new ArrayList<>();
        for (byte[] p : paket) {
            if (p.length <= blockAlign) {
                if (p.length > 0) daftar.add(p);
            } else {
                for (int off = 0; off < p.length;
                        off += blockAlign)
                    daftar.add(java.util.Arrays.copyOfRange(p,
                            off, Math.min(p.length,
                                    off + blockAlign)));
            }
        }
        Keluaran keluar = new Keluaran();
        for (byte[] p : daftar) s.prosesPaket(p, keluar);
        if (s.cache != null) {
            boolean[] sisa = s.cache;
            s.cache = null;
            s.sintesisSuperbingkai(new PembacaBit(sisa),
                    keluar);
        }
        if (keluar.panjang == 0)
            throw new IOException(wadah + " berisi WMA Voice"
                    + (s.superMusik > 0
                            ? " yang superbingkai musiknya"
                                    + " (WMA Pro di dalam"
                                    + " WMA Voice) belum punya"
                                    + " dekoder sendiri"
                            : " tetapi tidak ada superbingkai"
                                    + " bicara yang terbaca"));
        float[] mono = java.util.Arrays.copyOf(keluar.data,
                keluar.panjang);
        String format = wadah + " WMA Voice";
        if (s.superMusik > 0)
            format += " (superbingkai musik dilewati)";
        if (s.superRusak > 0)
            format += " (superbingkai rusak dilewati)";
        return MesinDekodePcm.hasilStereo(mono, 1, fs,
                format, 0);
    }

    private void flush() {
        postAgc = 0;
        cache = null;
        for (int i = 0; i < lsps; i++)
            prevLsps[i] = Math.PI * (i + 1.0) / (lsps + 1.0);
        java.util.Arrays.fill(excitationHistory, 0);
        java.util.Arrays.fill(synthHistory, 0);
        java.util.Arrays.fill(gainPredErr, 0);
        if (doApf) {
            for (int i = 16 - lsps; i < 16; i++)
                synthFilterOut[i] = 0;
            java.util.Arrays.fill(dcfMem, 0);
            for (int i = 0; i < history; i++) zeroExc[i] = 0;
            java.util.Arrays.fill(denoiseCache, 0);
        }
    }

    private void prosesPaket(byte[] paket, Keluaran keluar) {
        PembacaBit gb = new PembacaBit(
                bitDari(paket, 0, paket.length));
        gb.lewati(4);
        residual = gb.ambil(1) != 0;
        int jumlahSuper = 0;
        int res;
        do {
            if (gb.sisa() < 6 + spilloverBitsize) {
                superRusak++;
                cache = null;
                return;
            }
            res = gb.ambil(6);
            jumlahSuper += res;
        } while (res == 0x3F);
        int spillover = gb.ambil(spilloverBitsize);
        if (cache != null) {
            boolean[] gabung = new boolean[cache.length
                    + spillover];
            System.arraycopy(cache, 0, gabung, 0,
                    cache.length);
            for (int i = 0; i < spillover; i++)
                gabung[cache.length + i] = gb.ambil(1) != 0;
            cache = null;
            sintesisSuperbingkai(new PembacaBit(gabung),
                    keluar);
        } else if (spillover > 0) {
            gb.lewati(spillover);
        }
        if (jumlahSuper == 0) return;
        for (int i = 0; i < jumlahSuper - 1; i++)
            if (sintesisSuperbingkai(gb, keluar) < 0)
                return;
        if (gb.sisa() > 0) {
            cache = new boolean[gb.sisa()];
            System.arraycopy(gb.bit, gb.posisi, cache, 0,
                    gb.sisa());
        }
    }

    private int sintesisSuperbingkai(PembacaBit gb,
            Keluaran keluar) {
        if (gb.ambil(1) == 0) {
            superMusik++;
            return -1;
        }
        int jumlahSampel = 480;
        if (gb.ambil(1) != 0) {
            jumlahSampel = gb.ambil(12);
            if (jumlahSampel > 480) {
                superRusak++;
                return -1;
            }
        }
        double[] rata = lsps == 16
                ? MesinWmaVoiceTabel.RATA_LSF16
                : MesinWmaVoiceTabel.RATA_LSF10;
        int rataOff = lspDefMode ? lsps : 0;
        double[][] lsf = new double[3][lsps];
        if (residual)
            MesinWmaVoiceLsp.lspResidual(this, gb, lsf,
                    rata, rataOff);
        float[] eksitasi = new float[history + 480 + 12];
        System.arraycopy(excitationHistory, 0, eksitasi, 0,
                history);
        float[] synth = new float[lsps + 480];
        System.arraycopy(synthHistory, 0, synth, 0, lsps);
        float[] sampel = new float[480];
        for (int f = 0; f < 3; f++) {
            if (!residual) {
                MesinWmaVoiceLsp.lspIndependen(this, gb,
                        lsf[f]);
                for (int i = 0; i < lsps; i++)
                    lsf[f][i] += rata[rataOff + i];
                MesinWmaVoiceLsp.stabilkan(lsf[f], lsps);
            }
            int r = sintesisBingkai(gb, f, sampel, lsf[f],
                    f == 0 ? prevLsps : lsf[f - 1], eksitasi,
                    history + f * 160, synth,
                    lsps + f * 160);
            if (r < 0) return r;
        }
        if (gb.ambil(1) != 0) {
            int r = gb.ambil(4);
            gb.lewati(10 * (r + 1));
        }
        if (gb.sisa() < 0) {
            flush();
            superRusak++;
            return -1;
        }
        keluar.tambah(sampel, jumlahSampel);
        System.arraycopy(lsf[2], 0, prevLsps, 0, lsps);
        System.arraycopy(synth, 480, synthHistory, 0, lsps);
        System.arraycopy(eksitasi, 480, excitationHistory,
                0, history);
        if (doApf)
            System.arraycopy(zeroExc, 480, zeroExc, 0,
                    history);
        return 0;
    }

    private int sintesisBingkai(PembacaBit gb, int indeks,
            float[] sampel, double[] lsf, double[] prevLsf,
            float[] eksitasi, int eksOff, float[] synth,
            int synthOff) {
        int simbol = 0;
        for (int kelompok = 0; kelompok < 7; kelompok++) {
            int pasangan = gb.ambil(2);
            if (kelompok == 6 || pasangan < 3) {
                simbol = kelompok * 3 + pasangan;
                break;
            }
        }
        int jenis = vbmTree[simbol];
        if (jenis < 0) {
            superRusak++;
            return -1;
        }
        int jumlahBlok = JUMLAH_BLOK[jenis];
        int ukuranBlok = 160 / jumlahBlok;
        int acb = ACB_JENIS[jenis];
        int fcb = FCB_JENIS[jenis];
        int[] pitch = new int[8];
        pitch[0] = Integer.MAX_VALUE;
        int pitchKini = 0;
        if (acb == ACB_ASIMETRIS) {
            pitchKini = Math.min(maxPitch - 1,
                    minPitch + gb.ambil(pitchNbits));
            if (lastAcb == ACB_TIDAK_ADA
                    || 20 * Math.abs(pitchKini - lastPitch)
                            > pitchKini + lastPitch)
                lastPitch = pitchKini;
            int blokX2 = jumlahBlok << 1;
            int logBlokX2 = LOG_BLOK[jenis] + 1;
            for (int n = 0; n < jumlahBlok; n++) {
                int fac = n * 2 + 1;
                pitch[n] = (fac * pitchKini
                        + (blokX2 - fac) * lastPitch
                        + jumlahBlok) >> logBlokX2;
            }
            pitchDiffSh16 = (pitchKini - lastPitch)
                    * (1 << 16) / 160;
        }
        if (fcb == FCB_SENYAP)
            silenceGain = MesinWmaVoiceTabel.GAIN_SENYAP[
                    gb.ambil(8)];
        else if (fcb == FCB_AW)
            MesinWmaVoiceBlok.awKoordinat(this, gb, pitch);
        int[] pitchBlokTerakhir = {0};
        for (int blok = 0; blok < jumlahBlok; blok++) {
            int pitchSh2;
            if (acb == ACB_HAMMING)
                pitchSh2 = MesinWmaVoiceBlok.pitchHamming(
                        this, gb, blok, pitchBlokTerakhir);
            else if (acb == ACB_ASIMETRIS)
                pitchSh2 = pitch[blok] << 2;
            else pitchSh2 = 0;
            if (acb == ACB_HAMMING)
                pitch[blok] = pitchSh2 >> 2;
            MesinWmaVoiceBlok.sintesisBlok(this, gb, blok,
                    ukuranBlok, pitchSh2, lsf, prevLsf,
                    jenis, eksitasi,
                    eksOff + blok * ukuranBlok, synth,
                    synthOff + blok * ukuranBlok);
        }
        if (doApf) {
            if (fcb >= FCB_AW
                    && pitch[0] == Integer.MAX_VALUE) {
                superRusak++;
                return -1;
            }
            double[] iLsps = new double[lsps];
            float[] lpcs = new float[lsps];
            for (int i = 0; i < lsps; i++)
                iLsps[i] = Math.cos(
                        0.5 * (prevLsf[i] + lsf[i]));
            MesinAcelp.lspKeLpc(iLsps, lpcs, lsps >> 1);
            MesinWmaVoicePostfilter.postfilter(this, synth,
                    synthOff, sampel, indeks * 160, 80, lpcs,
                    zeroExc, history + indeks * 160, fcb,
                    pitch[0]);
            for (int i = 0; i < lsps; i++)
                iLsps[i] = Math.cos(lsf[i]);
            MesinAcelp.lspKeLpc(iLsps, lpcs, lsps >> 1);
            MesinWmaVoicePostfilter.postfilter(this, synth,
                    synthOff + 80, sampel, indeks * 160 + 80,
                    80, lpcs, zeroExc,
                    history + indeks * 160 + 80, fcb,
                    pitch[0]);
        } else {
            System.arraycopy(synth, synthOff, sampel,
                    indeks * 160, 160);
        }
        frameCntr++;
        if (frameCntr >= 0xFFFF) frameCntr -= 0xFFFF;
        lastAcb = acb;
        if (acb == ACB_TIDAK_ADA) lastPitch = 0;
        else if (acb == ACB_ASIMETRIS) lastPitch = pitchKini;
        else lastPitch = pitch[jumlahBlok - 1];
        return 0;
    }
}
