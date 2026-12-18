package com.pla.manajermandiri.mesin;

/** Potong, gabung, dan fade PCM stereo. */
public final class MesinPotongGabung extends MesinAudioDasar {
    private MesinPotongGabung() {}
    public static float[] potong(float[] in, int fs, double mulaiDetik, double akhirDetik) {
        int a = Math.max(0, (int) (mulaiDetik * fs)) * 2;
        int b = akhirDetik <= 0 ? in.length : Math.min(in.length, (int) (akhirDetik * fs) * 2);
        if (b <= a) return new float[0];
        float[] out = new float[b - a];
        System.arraycopy(in, a, out, 0, b - a);
        return out;
    }

    public static float[] gabung(float[] a, float[] b) {
        float[] out = new float[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    public static float[] fade(float[] in, int fs, double masukDetik, double keluarDetik) {
        float[] out = in.clone();
        int frames = in.length / 2;
        int fi = (int) (masukDetik * fs), fo = (int) (keluarDetik * fs);
        for (int i = 0; i < frames; i++) {
            double g = 1;
            if (fi > 0 && i < fi) g = Math.min(g, (double) i / fi);
            if (fo > 0 && i > frames - fo) g = Math.min(g, (double) (frames - i) / fo);
            out[i * 2] *= g; out[i * 2 + 1] *= g;
        }
        return out;
    }
}
