package com.pla.manajermandiri.mesin;

/** Equalizer dan crossover 4-Way (rentang koreksi Bos 18 Des 2026:
 * 1W 20-75, 2W 80-250, 3W 300-4500, 4W 5000-20000 Hz).
 * Ubah EQ/crossover hanya di berkas ini. */
public final class MesinEqCrossover extends MesinAudioDasar {
    private MesinEqCrossover() {}
    public static float[] lowPassFrek(float[] in, int fs, double f) {
        // Dua tingkat (24 dB/okt) seperti lowpass FFmpeg bawaan.
        float[] a = jalankanBiquad(in, () -> Biquad.lowPass(fs, f, 0.7071));
        return jalankanBiquad(a, () -> Biquad.lowPass(fs, f, 0.7071));
    }

    public static float[] highPassFrek(float[] in, int fs, double f) {
        float[] a = jalankanBiquad(in, () -> Biquad.highPass(fs, f, 0.7071));
        return jalankanBiquad(a, () -> Biquad.highPass(fs, f, 0.7071));
    }

    public static float[] notchFrek(float[] in, int fs, double f, double lebarHz) {
        double q = Math.max(0.5, f / Math.max(1, lebarHz));
        return jalankanBiquad(in, () -> Biquad.notch(fs, f, q));
    }

    // ===== EQ 16 pita persis pla-Manager lama =====
    public static final double[] EQ16_FREK = {31, 44, 60, 80, 150, 250, 360, 460,
            700, 900, 1500, 2500, 4000, 6000, 8000, 12000};

    public static final double[] EQ16_Q = {0.7, 0.85, 1.0, 1.1, 1.2, 1.3, 1.4, 1.4,
            1.4, 1.4, 1.3, 1.2, 1.1, 1.0, 1.0, 0.9};

    /** 16 pita peaking sungguhan, tiap pita gain -15..15 dB sendiri. */
    public static float[] equalizer16(float[] in, int fs, double[] db16) {
        float[] cur = in;
        for (int p = 0; p < 16 && p < db16.length; p++) {
            double db = Math.max(-15, Math.min(15, db16[p]));
            if (db == 0) continue;
            final int pita = p;
            cur = jalankanBiquad(cur,
                    () -> Biquad.peaking(fs, EQ16_FREK[pita], EQ16_Q[pita], db));
        }
        return cur;
    }

    /** Crossover 4-Way koreksi Bos 18 Des 2026, sama persis di
     *  equalizer global dan editor audio: 1W Subwoofer 20-75,
     *  2W Bass 80-250, 3W Menengah 300-4500, 4W Tinggi 5000-20000 Hz.
     *  Titik Hz lurus dari persen frekuensi 0..100; volume 0..200
     *  dari nol (100 = +6 dB). Persen di luar rentang dijepit,
     *  semua volume nol = datar persis.
     *  Karakter 1W: low-shelf kemiringan S=1 sebesar 5/6 dB ditambah
     *  peaking Q 1,4 sebesar 2,5/6 dB tepat di titik, sehingga
     *  wilayah di bawah titik naik rata empuk (31 Hz halus tidak
     *  kasar, 44 Hz panjang bergetar terasa di dada) dan di atas
     *  titik turun landai, wilayah 80 Hz ke atas tidak ikut naik
     *  kasar. 2W/3W/4W: peaking lebar menutupi wilayah bawah..titik
     *  dengan Q dari lebar wilayah, volume hanya mengangkat
     *  wilayahnya sendiri. */
    public static final double[][] XO_RENTANG =
            {{20, 75}, {80, 250}, {300, 4500}, {5000, 20000}};

    public static final double[][] XO_EDITOR_RENTANG = XO_RENTANG;

    public static double xoFrekuensi(int way, double persen) {
        double lo = XO_RENTANG[way][0], hi = XO_RENTANG[way][1];
        double p = persen;
        if (!(p > 0)) p = 0;
        if (p > 100) p = 100;
        return lo + (hi - lo) * p / 100.0;
    }

    public static int xoHzEditor(int way, double persen) {
        return (int) Math.round(xoFrekuensi(way, persen));
    }

    public static float[] crossoverEditor(float[] in, int fs,
                                          double[] frekPersen, double[] volPersen) {
        return crossoverBersama(in, fs, frekPersen, volPersen);
    }

    public static float[] crossover(float[] in, int fs,
                                    double[] frekPersen, double[] volPersen) {
        return crossoverBersama(in, fs, frekPersen, volPersen);
    }

    static float[] crossoverBersama(float[] in, int fs,
                                            double[] frekPersen,
                                            double[] volPersen) {
        float[] cur = in;
        for (int w = 0; w < 4 && w < frekPersen.length
                && w < volPersen.length; w++) {
            double vol = volPersen[w];
            if (!(vol > 0)) continue;
            if (vol > 200) vol = 200;
            final double db = vol * 0.06;
            double titik = xoFrekuensi(w, frekPersen[w]);
            double batas = fs * 0.45;
            if (w == 0) {
                final double f = Math.min(titik, batas);
                cur = jalankanBiquad(cur,
                        () -> Biquad.lowShelf(fs, f, db * 5 / 6));
                cur = jalankanBiquad(cur,
                        () -> Biquad.peaking(fs, f, 1.4, db * 2.5 / 6));
            } else {
                double low = XO_RENTANG[w][0];
                final double center = Math.min(Math.sqrt(low * titik), batas);
                double widthOct = Math.max(0.4,
                        Math.log(Math.max(1.0, titik / low)) / Math.log(2) * 0.75);
                final double q = 1.0 / (2 * Math.sinh(Math.log(2) / 2 * widthOct));
                cur = jalankanBiquad(cur,
                        () -> Biquad.peaking(fs, center, q, db));
            }
        }
        return cur;
    }

    /** EQ 5 pita: 60, 250, 1000, 4000, 12000 Hz. */
    public static final double[] EQ_FREK = {60, 250, 1000, 4000, 12000};

    public static float[] equalizer(float[] in, int fs, double[] db) {
        float[] cur = in;
        for (int p = 0; p < 5; p++) {
            if (db[p] == 0) continue;
            Biquad l = p == 0 ? Biquad.lowShelf(fs, EQ_FREK[p], db[p])
                    : p == 4 ? Biquad.highShelf(fs, EQ_FREK[p], db[p])
                    : Biquad.peaking(fs, EQ_FREK[p], 1.0, db[p]);
            Biquad r = p == 0 ? Biquad.lowShelf(fs, EQ_FREK[p], db[p])
                    : p == 4 ? Biquad.highShelf(fs, EQ_FREK[p], db[p])
                    : Biquad.peaking(fs, EQ_FREK[p], 1.0, db[p]);
            float[] out = new float[cur.length];
            for (int i = 0; i + 1 < cur.length; i += 2) {
                out[i] = l.proses(cur[i]); out[i + 1] = r.proses(cur[i + 1]);
            }
            cur = out;
        }
        return cur;
    }

    public static float[] bassBoost(float[] in, int fs, double db) {
        if (db == 0) return in.clone();
        Biquad l = Biquad.lowShelf(fs, 100, db), r = Biquad.lowShelf(fs, 100, db);
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            out[i] = l.proses(in[i]); out[i + 1] = r.proses(in[i + 1]);
        }
        return out;
    }

    /** Bandpass sungguhan: highpass + lowpass biquad bertingkat. */
    public static float[] bandpass(float[] in, int fs, double rendah, double tinggi) {
        return lowPassFrek(highPassFrek(in, fs, rendah), fs, tinggi);
    }

    /** High pass 80 Hz persis lama (hilangkan gemuruh). */
    public static float[] highPass(float[] in, int fs) {
        return highPassFrek(in, fs, 80);
    }
}
