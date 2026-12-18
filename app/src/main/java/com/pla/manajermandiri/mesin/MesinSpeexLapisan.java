package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Satu lapisan dekoder Speex: narrowband (160 sampel/frame)
 * atau lapisan subband wideband/ultra-wideband yang membungkus
 * lapisan di bawahnya. Skala sinyal di dalam dekoder adalah
 * skala 16-bit (sekitar -32768..32767); pembagian ke -1..1
 * dilakukan di pintu masuk MesinSpeex.
 */
abstract class MesinSpeexLapisan {
    final int ukuranFrame;
    /** Inovasi frame terakhir, untuk pelipatan pita tinggi. */
    final float[] inovasi;
    /** Respons filter sintesis di pi per subframe. */
    final float[] piGain = new float[4];
    /** RMS eksitasi per subframe. */
    final float[] excRms = new float[4];
    boolean dtx;
    private long benih = 22222;

    MesinSpeexLapisan(int ukuranFrame) {
        this.ukuranFrame = ukuranFrame;
        this.inovasi = new float[ukuranFrame];
    }

    /** Dekode satu frame 20 ms, kembalikan ukuranFrame sampel. */
    abstract float[] dekodeFrame(MesinSpeexBit bit) throws IOException;

    /** Derau gaussian RMS kira-kira 1, generator sendiri. */
    float derau() {
        float s = 0;
        for (int i = 0; i < 4; i++) {
            benih = benih * 1664525L + 1013904223L;
            s += ((benih >>> 9) & 0xFFFF) / 32768f - 1f;
        }
        return s * 0.866f; // RMS jumlah 4 uniform -> kira-kira 1
    }

    static float rms(float[] v, int dari, int n) {
        double s = 0;
        for (int i = 0; i < n; i++) s += (double) v[dari + i] * v[dari + i];
        return (float) Math.sqrt(s / n);
    }

    /**
     * Sintesis IIR 1/A(z) satu subframe: keluaran ditulis ke
     * out[dari..], memori keluaran lama di mem (mem[0] paling
     * baru) diperbarui.
     */
    static void sintesis(float[] exc, int dariExc, float[] ak, int orde,
            float[] out, int dariOut, int n, float[] mem) {
        for (int i = 0; i < n; i++) {
            double y = exc[dariExc + i];
            for (int j = 0; j < orde; j++) y -= ak[j] * mem[j];
            out[dariOut + i] = (float) y;
            for (int j = orde - 1; j >= 1; j--) mem[j] = mem[j - 1];
            mem[0] = (float) y;
        }
    }
}
