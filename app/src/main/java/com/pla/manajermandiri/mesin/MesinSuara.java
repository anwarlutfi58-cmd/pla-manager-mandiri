package com.pla.manajermandiri.mesin;

/**
 * Suara selesai operasi, SAMA PERSIS pla-Manager lama
 * (CompletionSound): arpeggio C mayor naik empat nada C5 523,25 Hz,
 * E5 659,25 Hz, G5 783,99 Hz, C6 1046,50 Hz berjarak 130 ms, akord
 * penutup lembut C4+G4+E5 mulai bersama nada terakhir, harmonik
 * oktaf + nada ketiga, serangan 10 ms, peluruhan eksponensial,
 * ujung 60 ms diheningkan, puncak dinormalkan 0,72, total 1,05 detik
 * 44100 Hz mono 16-bit. Disintesis sendiri, tanpa berkas suara.
 */
public final class MesinSuara {
    private MesinSuara() {}
    public static final int SAMPLE_RATE = 44100;
    public static final int TOTAL_MS = 1050;

    // mulaiMs, frekuensi, gain, tauMs, lembut(1/0) — persis lama.
    private static final double[][] EVENTS = {
        {0,   523.25,  0.50, 200, 0},
        {130, 659.25,  0.50, 200, 0},
        {260, 783.99,  0.50, 220, 0},
        {390, 1046.50, 0.55, 300, 0},
        {390, 261.63,  0.16, 320, 1},
        {390, 392.00,  0.13, 320, 1},
        {390, 659.25,  0.11, 320, 1},
    };

    /** PCM 16-bit mono nada selesai, persis sintesis lama. */
    public static short[] pcmNadaSelesai() {
        int totalSamples = SAMPLE_RATE * TOTAL_MS / 1000;
        double[] acc = new double[totalSamples];
        int attackSamples = SAMPLE_RATE * 10 / 1000;
        for (double[] ev : EVENTS) {
            int start = (int) (SAMPLE_RATE * ev[0] / 1000);
            double freq = ev[1], gain = ev[2], tau = ev[3];
            boolean soft = ev[4] != 0;
            double h2 = soft ? 0.16 : 0.32;
            double h3 = soft ? 0.05 : 0.10;
            for (int i = start; i < totalSamples; i++) {
                int n = i - start;
                double t = n / (double) SAMPLE_RATE;
                double attack = Math.min(1.0, n / (double) attackSamples);
                double env = gain * attack * Math.exp(-1000.0 * t / tau);
                acc[i] += env * (Math.sin(2 * Math.PI * freq * t)
                        + h2 * Math.sin(2 * Math.PI * 2 * freq * t)
                        + h3 * Math.sin(2 * Math.PI * 3 * freq * t));
            }
        }
        int fadeSamples = SAMPLE_RATE * 60 / 1000;
        for (int i = totalSamples - fadeSamples; i < totalSamples; i++)
            acc[i] *= (totalSamples - i) / (double) fadeSamples;
        double peak = 0;
        for (double v : acc) peak = Math.max(peak, Math.abs(v));
        double scale = peak > 0 ? 0.72 / peak : 0;
        short[] out = new short[totalSamples];
        for (int i = 0; i < totalSamples; i++) {
            long v = (long) (acc[i] * scale * Short.MAX_VALUE); // potong, persis lama
            if (v > Short.MAX_VALUE) v = Short.MAX_VALUE;
            if (v < Short.MIN_VALUE) v = Short.MIN_VALUE;
            out[i] = (short) v;
        }
        return out;
    }
}
