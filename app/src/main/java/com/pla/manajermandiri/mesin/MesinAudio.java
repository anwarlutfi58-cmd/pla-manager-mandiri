package com.pla.manajermandiri.mesin;

/** Mesin audio murni buatan sendiri. PCM float stereo interleaved. */
public final class MesinAudio {
    private MesinAudio() {}

    /** Ubah sample rate stereo interpolasi lurus. */
    public static float[] resample(float[] in, int fsDari, int fsKe) {
        if (fsDari == fsKe) return in;
        int sampel = in.length / 2;
        int keluar = (int) ((long) sampel * fsKe / fsDari);
        float[] out = new float[keluar * 2];
        for (int i = 0; i < keluar; i++) {
            double pos = (double) i * fsDari / fsKe;
            int a = Math.min(sampel - 1, (int) pos);
            int b = Math.min(sampel - 1, a + 1);
            double t = pos - a;
            out[i * 2] = (float) (in[a * 2] * (1 - t) + in[b * 2] * t);
            out[i * 2 + 1] = (float) (in[a * 2 + 1] * (1 - t) + in[b * 2 + 1] * t);
        }
        return out;
    }

    public static float[] volume(float[] in, double db) {
        double g = Math.pow(10, db / 20.0);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        return out;
    }

    /** Biquad peaking/shelf sederhana RBJ. */
    static final class Biquad {
        double b0, b1, b2, a1, a2;
        double x1, x2, y1, y2;
        float proses(float x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = x; y2 = y1; y1 = y;
            return (float) y;
        }
        static Biquad peaking(double fs, double f, double q, double db) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha / A;
            b.b0 = (1 + alpha * A) / a0; b.b1 = -2 * cw / a0; b.b2 = (1 - alpha * A) / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha / A) / a0;
            return b;
        }
        static Biquad lowShelf(double fs, double f, double db) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / 2 * Math.sqrt(2), cw = Math.cos(w);
            double sq = 2 * Math.sqrt(A) * alpha;
            Biquad b = new Biquad();
            double a0 = (A + 1) + (A - 1) * cw + sq;
            b.b0 = A * ((A + 1) - (A - 1) * cw + sq) / a0;
            b.b1 = 2 * A * ((A - 1) - (A + 1) * cw) / a0;
            b.b2 = A * ((A + 1) - (A - 1) * cw - sq) / a0;
            b.a1 = -2 * ((A - 1) + (A + 1) * cw) / a0;
            b.a2 = ((A + 1) + (A - 1) * cw - sq) / a0;
            return b;
        }
        static Biquad highShelf(double fs, double f, double db) {
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / 2 * Math.sqrt(2), cw = Math.cos(w);
            double sq = 2 * Math.sqrt(A) * alpha;
            Biquad b = new Biquad();
            double a0 = (A + 1) - (A - 1) * cw + sq;
            b.b0 = A * ((A + 1) + (A - 1) * cw + sq) / a0;
            b.b1 = -2 * A * ((A - 1) + (A + 1) * cw) / a0;
            b.b2 = A * ((A + 1) + (A - 1) * cw - sq) / a0;
            b.a1 = 2 * ((A - 1) - (A + 1) * cw) / a0;
            b.a2 = ((A + 1) - (A - 1) * cw - sq) / a0;
            return b;
        }
        static Biquad lowPass(double fs, double f, double q) {
            double w = 2 * Math.PI * Math.min(f, fs * 0.49) / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha;
            b.b0 = (1 - cw) / 2 / a0; b.b1 = (1 - cw) / a0; b.b2 = (1 - cw) / 2 / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha) / a0;
            return b;
        }
        static Biquad highPass(double fs, double f, double q) {
            double w = 2 * Math.PI * Math.max(5, Math.min(f, fs * 0.49)) / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha;
            b.b0 = (1 + cw) / 2 / a0; b.b1 = -(1 + cw) / a0; b.b2 = (1 + cw) / 2 / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha) / a0;
            return b;
        }
        static Biquad notch(double fs, double f, double q) {
            double w = 2 * Math.PI * f / fs;
            double alpha = Math.sin(w) / (2 * q), cw = Math.cos(w);
            Biquad b = new Biquad();
            double a0 = 1 + alpha;
            b.b0 = 1 / a0; b.b1 = -2 * cw / a0; b.b2 = 1 / a0;
            b.a1 = -2 * cw / a0; b.a2 = (1 - alpha) / a0;
            return b;
        }
    }

    /** Jalankan satu biquad yang sama ke kedua kanal (keadaan terpisah). */
    static float[] jalankanBiquad(float[] in, java.util.function.Supplier<Biquad> buat) {
        Biquad l = buat.get(), r = buat.get();
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            out[i] = l.proses(in[i]); out[i + 1] = r.proses(in[i + 1]);
        }
        return out;
    }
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

    /** Crossover EDITOR: wilayah 4W 1000-16000, titik Hz lurus dari persen. */
    public static final double[][] XO_EDITOR_RENTANG =
            {{20, 120}, {60, 250}, {300, 950}, {1000, 16000}};
    public static int xoHzEditor(int way, double persen) {
        double lo = XO_EDITOR_RENTANG[way][0], hi = XO_EDITOR_RENTANG[way][1];
        double p = Math.max(0, Math.min(100, persen));
        return (int) Math.round(lo + (hi - lo) * p / 100.0);
    }
    public static float[] crossoverEditor(float[] in, int fs,
                                          double[] frekPersen, double[] volPersen) {
        float[] cur = in;
        for (int w = 0; w < 4; w++) {
            if (volPersen[w] == 0) continue;
            double db = Math.max(0, Math.min(200, volPersen[w])) * 0.06;
            int chosen = xoHzEditor(w, frekPersen[w]);
            final int way = w;
            if (w == 0) {
                cur = jalankanBiquad(cur, () -> Biquad.lowShelf(fs, chosen, db));
            } else {
                double low = XO_EDITOR_RENTANG[w][0];
                double center = Math.sqrt(low * chosen);
                double widthOct = Math.max(0.4,
                        Math.log(Math.max(1.0, chosen / low)) / Math.log(2) * 0.75);
                double q = 1.0 / (2 * Math.sinh(Math.log(2) / 2 * widthOct));
                cur = jalankanBiquad(cur, () -> Biquad.peaking(fs, center, q, db));
            }
        }
        return cur;
    }

    /** Mastering persen persis lama: kompresor ambang 0,90..0,40,
     *  rasio 2..5, attack 15 release 250, makeup 0..+8 dB. 0 = tidak bekerja. */
    public static float[] masteringPersen(float[] in, int fs, double persen) {
        double m = Math.max(0, Math.min(100, persen)) / 100.0;
        if (m <= 0) return in;
        double ambang = 0.9 - 0.5 * m;
        double rasio = 2 + (int) (m * 3);
        float[] cur = kompresorAmbang(in, fs, ambang, rasio, 15, 250);
        int makeupDb = (int) (m * 8);
        if (makeupDb > 0) cur = volume(cur, makeupDb);
        return cur;
    }
    /** Limiter persen persis lama: langit 0,99..0,70. 0% TIDAK bekerja. */
    public static float[] limiterPersen(float[] in, double persen) {
        double p = Math.max(0, Math.min(100, persen));
        if (p <= 0) return in;
        double langit = 0.99 - (p / 100.0) * 0.29;
        return limiterLangit(in, langit, 5, 50);
    }
    // ===== Gain staging pengaman (bukan algoritma nada/tempo) =====
    /** Langit pengaman akhir editor: -1 dBTP. */
    public static final double LANGIT_AMAN = 0.8912509381337456;

    /**
     * Penahan puncak lookahead stereo-terikat: gain tiap frame tidak
     * pernah melebihi langit/puncak frame itu, jadi keluaran TIDAK
     * PERNAH melewati langit (termasuk frame pertama yang meledak).
     * Gain diturunkan bertahap sebelum puncak (lookahead ~5 ms pada
     * 44,1 kHz) dan dilepas bertahap sesudahnya (~80 ms), tanpa
     * menaikkan sinyal apa pun. Bila tidak ada sampel di atas langit,
     * masukan dikembalikan apa adanya (sampel identik persis).
     * SEBAB LAMA PECAH: limiter lama melembutkan attack 0,5 per
     * sampel, sehingga puncak 4,0 dengan langit 0,95 keluar 2,47 pada
     * sampel pertama — jauh di atas 1,0, jenuh/pecah.
     */
    public static float[] penahanPuncak(float[] in, double langit) {
        if (langit <= 0 || in.length < 2) return in;
        int frames = in.length / 2;
        double[] g = new double[frames];
        boolean adaDiAtas = false;
        for (int i = 0; i < frames; i++) {
            double m = Math.max(Math.abs(in[i * 2]), Math.abs(in[i * 2 + 1]));
            g[i] = m > langit ? langit / m : 1.0;
            if (g[i] < 1.0) adaDiAtas = true;
        }
        if (!adaDiAtas) return in;
        // Attack lookahead: gain sudah turun sebelum puncak tiba.
        double langkahSerang = 1.0 / 220.0;
        for (int i = frames - 2; i >= 0; i--)
            g[i] = Math.min(g[i], g[i + 1] + langkahSerang);
        // Release: gain naik kembali bertahap, tetap di bawah batas.
        double langkahLepas = 1.0 / (0.080 * 44100);
        for (int i = 1; i < frames; i++)
            g[i] = Math.min(g[i], g[i - 1] + langkahLepas);
        float[] out = new float[in.length];
        for (int i = 0; i < frames; i++) {
            out[i * 2] = (float) (in[i * 2] * g[i]);
            out[i * 2 + 1] = (float) (in[i * 2 + 1] * g[i]);
        }
        if (in.length % 2 == 1) out[in.length - 1] = in[in.length - 1];
        return out;
    }

    /**
     * Jaga level hasil olahan (nada/kecepatan) agar tidak lebih keras
     * dari acuannya: hanya menurunkan (gain <= 1) bila puncak ATAU RMS
     * hasil melewati acuan; tidak pernah menaikkan/normalisasi.
     */
    public static float[] jagaLevel(float[] hasil, double puncakAcuan,
                                    double rmsAcuan) {
        double g = 1.0;
        double p = puncak(hasil), r = rms(hasil);
        if (p > 0 && puncakAcuan > 0) g = Math.min(g, puncakAcuan / p);
        if (r > 0 && rmsAcuan > 0) g = Math.min(g, rmsAcuan / r);
        if (g >= 1.0) return hasil;
        float[] out = new float[hasil.length];
        for (int i = 0; i < hasil.length; i++) out[i] = (float) (hasil[i] * g);
        return out;
    }

    /** Jumlah sampel jenuh (|x| >= 1) — bukti tidak pecah harus nol. */
    public static int hitungJenuh(float[] in) {
        int n = 0;
        for (float v : in) if (Math.abs(v) >= 1.0f) n++;
        return n;
    }

    /** Limiter langit-langit: kini penahan puncak lookahead sungguhan
     *  (attack/release dipertahankan sebagai parameter kesesuaian;
     *  pelembutan lookahead/release penahanPuncak yang bekerja). */
    public static float[] limiterLangit(float[] in, double langit,
                                        double attackMs, double releaseMs) {
        return penahanPuncak(in, langit);
    }
    /** Kompresor ambang linear (0..1) attack/release ms. */
    public static float[] kompresorAmbang(float[] in, int fs, double ambang,
                                          double rasio, double attackMs, double releaseMs) {
        float[] out = new float[in.length];
        double env = 0;
        double koefSerang = Math.exp(-1.0 / (Math.max(0.1, attackMs) / 1000.0 * fs));
        double koefLepas = Math.exp(-1.0 / (Math.max(1, releaseMs) / 1000.0 * fs));
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = m > env ? koefSerang * env + (1 - koefSerang) * m
                    : koefLepas * env + (1 - koefLepas) * m;
            double g = 1;
            if (env > ambang && env > 0) {
                double lebihDb = 20 * Math.log10(env / ambang);
                g = Math.pow(10, (-lebihDb * (1 - 1.0 / Math.max(1, rasio))) / 20.0);
            }
            out[i] = (float) (in[i] * g); out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }
    /** Gerbang ambang linear rasio/attack/release persis lama (agate). */
    public static float[] gerbangAmbang(float[] in, int fs, double ambang,
                                        double rasio, double attackMs, double releaseMs) {
        float[] out = new float[in.length];
        double env = 0, g = 1;
        double koefSerang = Math.exp(-1.0 / (Math.max(0.1, attackMs) / 1000.0 * fs));
        double koefLepas = Math.exp(-1.0 / (Math.max(1, releaseMs) / 1000.0 * fs));
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = m > env ? koefSerang * env + (1 - koefSerang) * m
                    : koefLepas * env + (1 - koefLepas) * m;
            double target;
            if (env >= ambang || env <= 0) target = 1;
            else {
                double bawahDb = 20 * Math.log10(ambang / env);
                target = Math.pow(10, (-bawahDb * (1 - 1.0 / Math.max(1, rasio))) / 20.0);
            }
            g = target < g ? g + (target - g) * 0.02 : g + (target - g) * 0.2;
            out[i] = (float) (in[i] * g); out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }
    /** Multiband 3 pita persis lama: batas 200/2000, ambang dari
     *  Intensitas (0,30..0,05), rasio 4 attack 20 release 250. */
    public static float[] multibandIntensitas(float[] in, int fs, double intensitas) {
        double th = Math.max(0.05, 0.3 - (Math.max(0, Math.min(100, intensitas)) / 100.0) * 0.25);
        // Crossover SUBTRAKTIF: sisa = asli - rendah, tinggi = sisa -
        // tengah, jadi ketiga pita berjumlah persis sinyal asli bila
        // kompresor tidak bekerja (LP+BP+HP biquad lama tidak rata).
        float[] rendah = lowPassFrek(in, fs, 200);
        float[] sisa = new float[in.length];
        for (int i = 0; i < in.length; i++) sisa[i] = in[i] - rendah[i];
        float[] tengah = lowPassFrek(sisa, fs, 2000);
        float[] tinggi = new float[in.length];
        for (int i = 0; i < in.length; i++) tinggi[i] = sisa[i] - tengah[i];
        rendah = kompresorAmbang(rendah, fs, th, 4, 20, 250);
        tengah = kompresorAmbang(tengah, fs, th, 4, 20, 250);
        tinggi = kompresorAmbang(tinggi, fs, th, 4, 20, 250);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++)
            out[i] = rendah[i] + tengah[i] + tinggi[i];
        return out;
    }

    /** Eko studio persis lama: 3 ketukan meluruh + lowpass 8500.
     *  Delay/feedback nol = tidak bekerja. */
    public static float[] ekoStudio(float[] in, int fs, int delayMs, double feedbackPersen) {
        double fb = Math.max(0, Math.min(85, feedbackPersen)) / 100.0;
        if (delayMs <= 0 || fb <= 0) return in;
        int d = Math.max(50, Math.min(2000, delayMs));
        int[] jeda = {d, d * 2, d * 3};
        double[] kuat = {fb, fb * 0.62, fb * 0.38};
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            double v = in[i] * 0.85;
            for (int k = 0; k < 3; k++) {
                int tunda = jeda[k] * fs / 1000 * 2;
                if (i >= tunda) v += in[i - tunda] * 0.9 * kuat[k];
            }
            out[i] = (float) v;
        }
        return lowPassFrek(out, fs, 8500);
    }

    /** Gema ruangan (Schroeder comb+allpass) dari spec lama:
     *  ekor detik, predelay ms, lowpass ekor Hz, bobot basah. */
    public static float[] gemaRuangan(float[] in, int fs, double ekorDetik,
                                      int predelayMs, double lpHz, double basah) {
        if (basah <= 0 || ekorDetik <= 0) return in;
        int frames = in.length / 2;
        int pre = Math.max(0, predelayMs * fs / 1000);
        double skala = Math.max(0.3, Math.min(2.0, ekorDetik / 1.6));
        int[] combMs = {29, 31, 37, 41, 43, 47};
        float[][] combBuf = new float[combMs.length][];
        int[] combPos = new int[combMs.length];
        double[] combLp = new double[combMs.length];
        double umpan = Math.max(0.55, Math.min(0.92, 0.62 + ekorDetik * 0.09));
        double redam = Math.max(0.05, Math.min(0.9, 1 - lpHz / 12000.0));
        for (int c = 0; c < combMs.length; c++)
            combBuf[c] = new float[Math.max(16, (int) (combMs[c] * skala * fs / 1000))];
        int[] apMs = {5, 1};
        float[][] apBuf = new float[2][];
        int[] apPos = new int[2];
        for (int a = 0; a < 2; a++)
            apBuf[a] = new float[Math.max(8, apMs[a] * fs / 1000)];
        // Pita basah dibatasi 220-7200 Hz seperti tahap lama.
        float[] sumber = lowPassFrek(highPassFrek(in, fs, 220), fs, 7200);
        float[] out = new float[in.length];
        for (int i = 0; i < frames; i++) {
            double mono = i >= pre
                    ? (sumber[(i - pre) * 2] + sumber[(i - pre) * 2 + 1]) / 2.0 : 0;
            double jumlah = 0;
            for (int c = 0; c < combMs.length; c++) {
                float[] buf = combBuf[c];
                double keluar = buf[combPos[c]];
                combLp[c] = keluar * (1 - redam) + combLp[c] * redam;
                buf[combPos[c]] = (float) (mono + combLp[c] * umpan);
                combPos[c] = (combPos[c] + 1) % buf.length;
                jumlah += keluar;
            }
            double v = jumlah / combMs.length;
            for (int a = 0; a < 2; a++) {
                float[] buf = apBuf[a];
                double keluar = buf[apPos[a]];
                double masuk = v;
                v = keluar - 0.5 * masuk;
                buf[apPos[a]] = (float) (masuk + 0.5 * keluar);
                apPos[a] = (apPos[a] + 1) % buf.length;
            }
            out[i * 2] = (float) (in[i * 2] + v * basah);
            out[i * 2 + 1] = (float) (in[i * 2 + 1] + v * basah * 0.94);
        }
        return out;
    }

    /** Phaser untuk Robot Voice lama (aphaser in_gain=0.4). */
    public static float[] phaser(float[] in, int fs, double inGain) {
        float[] out = new float[in.length];
        double[] tahapL = new double[4], tahapR = new double[4];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            double frek = 400 + 350 * Math.sin(2 * Math.PI * 0.5 * t);
            double koef = (1 - Math.tan(Math.PI * frek / fs))
                    / (1 + Math.tan(Math.PI * frek / fs));
            double xl = in[i] * inGain, xr = in[i + 1] * inGain;
            for (int s = 0; s < 4; s++) {
                double yl = -koef * xl + tahapL[s];
                tahapL[s] = xl + koef * yl; xl = yl;
                double yr = -koef * xr + tahapR[s];
                tahapR[s] = xr + koef * yr; xr = yr;
            }
            out[i] = (float) (in[i] * 0.6 + xl * 0.8);
            out[i + 1] = (float) (in[i + 1] * 0.6 + xr * 0.8);
        }
        return out;
    }

    /** Geser nada menurut faktor (1,5 chipmunk / 0,8 deep persis lama:
     *  formant IKUT bergeser, rubberband formant=shifted). */
    public static float[] pitchFaktor(float[] in, int fs, double faktor) {
        if (faktor == 1.0) return in.clone();
        double f = Math.max(0.25, Math.min(4.0, faktor));
        return pitchMode(in, fs, 12 * Math.log(f) / Math.log(2), false);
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

    /** Crossover analog Bos: 1W 20-120, 2W 60-250, 3W 300-950, 4W 1000-20000.
     *  frekPersen 0..100 titik frekuensi; volPersen 0..200 angkatan dari nol
     *  (100 = +6 dB). Semua nol = datar persis. */
    public static final double[][] XO_RENTANG = {{20,120},{60,250},{300,950},{1000,20000}};
    public static double xoFrekuensi(int way, double persen) {
        double lo = XO_RENTANG[way][0], hi = XO_RENTANG[way][1];
        double p = Math.max(0, Math.min(100, persen)) / 100.0;
        return lo * Math.pow(hi / lo, p);
    }
    public static float[] crossover(float[] in, int fs, double[] frekPersen, double[] volPersen) {
        float[] cur = in;
        for (int w = 0; w < 4; w++) {
            if (volPersen[w] == 0) continue;
            double db = volPersen[w] / 100.0 * 6.0;
            double f = xoFrekuensi(w, frekPersen[w]);
            Biquad l = w == 0 ? Biquad.lowShelf(fs, Math.max(20, f), db)
                    : w == 3 ? Biquad.highShelf(fs, Math.min(16000, f), db)
                    : Biquad.peaking(fs, f, 0.9, db);
            Biquad r = w == 0 ? Biquad.lowShelf(fs, Math.max(20, f), db)
                    : w == 3 ? Biquad.highShelf(fs, Math.min(16000, f), db)
                    : Biquad.peaking(fs, f, 0.9, db);
            float[] out = new float[cur.length];
            for (int i = 0; i + 1 < cur.length; i += 2) {
                out[i] = l.proses(cur[i]); out[i + 1] = r.proses(cur[i + 1]);
            }
            cur = out;
        }
        return cur;
    }

    public static float[] gema(float[] in, int fs, int tundaMs, double umpanBalik, double campuran) {
        int d = Math.max(1, fs * tundaMs / 1000) * 2;
        float[] out = new float[in.length];
        float[] buf = new float[d];
        int pos = 0;
        for (int i = 0; i < in.length; i++) {
            float echo = buf[pos];
            out[i] = (float) (in[i] + echo * campuran);
            buf[pos] = (float) (in[i] + echo * umpanBalik);
            pos = (pos + 1) % d;
        }
        return out;
    }

    // ===== Nada & tempo profesional buatan sendiri =====
    // Pengganti granular lama (bunyi kaset: wow/flutter + gema periodik).
    // Mesinnya phase vocoder STFT sekelas susunan rubberband lama
    // (window standard, smoothing off, transients crisp, formant
    // preserved, channels together):
    //  - jendela Hann 4096 @44,1 kHz, tumpang tindih 87,5% (hop 512);
    //  - identity phase locking per wilayah puncak (Laroche/Dolson):
    //    fase bin bukan puncak dikunci ke fase analisis relatif puncak,
    //    jadi tidak ada phasiness/echo periodik;
    //  - detektor transient majemuk (fluks spektral + fluks frekuensi
    //    tinggi + lonjakan energi): fase di-reset persis di transient,
    //    magnitudo tidak diinterpolasi menyeberangi transient dan
    //    dibatasi sebelum transient (anti pre-echo) — transients crisp;
    //  - formant dipertahankan: amplop spektral cepstral (liftering)
    //    di-warp berlawanan arah geseran, gain dinormalkan energinya
    //    per bingkai supaya level tidak loyo dan tidak naik;
    //  - geser nada = regang fase lalu resample sinc Kaiser bermutu
    //    (anti-alias) kembali ke durasi semula; tempo = regang fase
    //    saja. Nada+tempo digabung SATU lintasan (nadaTempo), bukan dua
    //    kali olah seperti rantai lama.
    // Puncak hasil tidak pernah melebihi puncak masukan (jagaPuncak):
    // alat ini tidak menaikkan level sampai clipping.

    /** Geser nada, durasi tetap, formant dipertahankan. semitone -12..12
     *  (editor memakai -5..5: slider 0-100 tengah 50, 10 poin = 1
     *  semitone, posisi 60 = +1 semitone). */
    public static float[] pitch(float[] in, int fs, double semitone) {
        return pitchMode(in, fs, semitone, true);
    }

    static float[] pitchMode(float[] in, int fs, double semitone,
                             boolean formantDipertahankan) {
        double semi = Math.max(-12, Math.min(12, semitone));
        if (semi == 0 || in.length == 0) return in.clone();
        double f = Math.pow(2, semi / 12.0);
        float[] regang = regangFase(in, fs, f, formantDipertahankan ? f : 1.0);
        float[] out = resampleLangkah(regang, f, in.length / 2);
        jagaPuncak(in, out);
        return out;
    }

    /** Nada dan tempo SEKALIGUS satu lintasan: semitone -12..12,
     *  tempoFaktor 0,5 = separuh kecepatan (durasi 2x), 1,5 = 1,5x. */
    public static float[] nadaTempo(float[] in, int fs, double semitone,
                                    double tempoFaktor) {
        double semi = Math.max(-12, Math.min(12, semitone));
        double tempo = Math.max(0.2, Math.min(4.0, tempoFaktor));
        if (in.length == 0 || (semi == 0 && tempo == 1.0)) return in.clone();
        if (semi == 0) {
            float[] out = regangFase(in, fs, 1.0 / tempo, 1.0);
            jagaPuncak(in, out);
            return out;
        }
        double f = Math.pow(2, semi / 12.0);
        float[] regang = regangFase(in, fs, f / tempo, f);
        float[] out = resampleLangkah(regang, f,
                (int) Math.round(in.length / 2 / tempo));
        jagaPuncak(in, out);
        return out;
    }

    /** Tempo tanpa mengubah nada: persen 50 = separuh kecepatan
     *  (durasi 2x), 100 = asli persis, 150 = 1,5x (durasi 0,67x). */
    public static float[] tempo(float[] in, int fs, double persen) {
        double p = Math.max(20, Math.min(400, persen));
        if (p == 100 || in.length == 0) return in.clone();
        float[] out = regangFase(in, fs, 100.0 / p, 1.0);
        jagaPuncak(in, out);
        return out;
    }

    /** Puncak keluaran tidak boleh melebihi puncak masukan: bila fase
     *  rekonstruksi menaikkan puncak, seluruh hasil diturunkan sebanding
     *  (tidak ada clipping baru, dinamika tidak diubah). */
    static void jagaPuncak(float[] in, float[] out) {
        double puncakIn = puncak(in), puncakOut = puncak(out);
        if (puncakIn > 0 && puncakOut > puncakIn) {
            double g = puncakIn / puncakOut;
            for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] * g);
        }
    }

    /** Satu bingkai analisis STFT stereo. */
    static final class BingkaiAnalisis {
        final double[][] mag, fase; // [kanal][bin]
        boolean transien;
        BingkaiAnalisis(int bins) {
            mag = new double[2][bins];
            fase = new double[2][bins];
        }
    }

    /** Regang waktu phase vocoder: durasi keluar = durasi masuk * R,
     *  nada tetap. faktorFormant != 1 me-warp amplop spektral untuk
     *  geseran nada sesudahnya (formant preserved). */
    static float[] regangFase(float[] in, int fs, double R,
                              double faktorFormant) {
        int frames = in.length / 2;
        if (frames == 0) return new float[0];
        if (R == 1.0 && faktorFormant == 1.0) return in.clone();
        int n = fs > 60000 ? 8192 : (fs >= 32000 ? 4096 : 2048);
        int hop = n / 8;                 // tumpang tindih 87,5%
        int bins = n / 2 + 1;
        double[] win = new double[n];
        for (int i = 0; i < n; i++)
            win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        // Bingkai analisis menutupi sinyal berlapis nol n di kedua ujung
        // (bingkai k mulai di sampel masuk k*hop - n).
        int jumlahBingkai = (frames + n) / hop + 1;
        int jumlahSintesis = (int) Math.floor((jumlahBingkai - 1) * R) + 1;
        int panjangKeluar = (jumlahSintesis - 1) * hop + n;
        float[] out = new float[panjangKeluar * 2];
        float[] bobot = new float[panjangKeluar];

        // Cincin bingkai: perlu k-2..k+3 (batas pre-transient + lihat
        // transient berikutnya). Bingkai dimuat urut naik satu kali.
        BingkaiAnalisis[] cincin = new BingkaiAnalisis[16];
        int dimuatSampai = -1;
        double[] magMidLalu = null;
        double[] magMidBuf = new double[bins];
        double energiLalu = 0, energiTinggiLalu = 0;
        int transientTerakhir = -100;
        int binTinggi = (int) (3000.0 * bins / (fs / 2.0));
        double[] re = new double[n], im = new double[n];

        double[][] faseSintesis = new double[2][bins];
        double[][] magI = new double[2][bins];
        double[] mid = new double[bins];
        double[] gainFormant = new double[bins];
        java.util.Arrays.fill(gainFormant, 1.0);
        boolean gainSiap = false;
        double[] harap = new double[bins]; // lompatan fase yang diharapkan
        for (int b = 0; b < bins; b++) harap[b] = 2 * Math.PI * hop * b / n;
        int[] puncakBin = new int[bins];
        double pLalu = -1e9;

        for (int m = 0; m < jumlahSintesis; m++) {
            double p = m / R;
            int k = Math.min((int) Math.floor(p), jumlahBingkai - 2);
            double frac = p - k;
            // Muat bingkai sampai k+3 (lihat ke depan untuk transient).
            int perlu = Math.min(jumlahBingkai - 1, k + 3);
            while (dimuatSampai < perlu) {
                int kk = ++dimuatSampai;
                // Pakai ulang slot cincin (bingkai kk-16 sudah tidak
                // diperlukan) supaya tidak mengalokasi per bingkai.
                BingkaiAnalisis bing = cincin[kk % cincin.length];
                if (bing == null) bing = new BingkaiAnalisis(bins);
                bing.transien = false;
                int mulai = kk * hop - n;
                for (int i = 0; i < n; i++) {
                    int s = mulai + i;
                    double l = 0, r = 0;
                    if (s >= 0 && s < frames) {
                        l = in[s * 2] * win[i];
                        r = in[s * 2 + 1] * win[i];
                    }
                    re[i] = l; im[i] = r; // kemas stereo: L + iR
                }
                fft(re, im, false);
                double[] magMid = magMidBuf;
                for (int b = 0; b < bins; b++) {
                    int cermin = (n - b) % n;
                    double zcRe = re[cermin], zcIm = -im[cermin];
                    double lRe = (re[b] + zcRe) / 2, lIm = (im[b] + zcIm) / 2;
                    double dRe = re[b] - zcRe, dIm = im[b] - zcIm;
                    double rRe = dIm / 2, rIm = -dRe / 2; // R = -i*(Z-conj)/2
                    bing.mag[0][b] = Math.hypot(lRe, lIm);
                    bing.fase[0][b] = Math.atan2(lIm, lRe);
                    bing.mag[1][b] = Math.hypot(rRe, rIm);
                    bing.fase[1][b] = Math.atan2(rIm, rRe);
                    magMid[b] = (bing.mag[0][b] + bing.mag[1][b]) / 2;
                }
                // Detektor transient majemuk (compound): fluks spektral
                // + lonjakan energi, atau fluks wilayah tinggi tajam.
                if (magMidLalu != null) {
                    double fluks = 0, jumlah = 0, fluksT = 0, jumlahT = 0;
                    double energi = 0, energiT = 0;
                    for (int b = 0; b < bins; b++) {
                        double naik = Math.max(0, magMid[b] - magMidLalu[b]);
                        fluks += naik; jumlah += magMid[b];
                        energi += magMid[b] * magMid[b];
                        if (b >= binTinggi) {
                            fluksT += naik; jumlahT += magMid[b];
                            energiT += magMid[b] * magMid[b];
                        }
                    }
                    fluks /= jumlah + 1e-12;
                    fluksT /= jumlahT + 1e-12;
                    double rasio = energi / (energiLalu + 1e-12);
                    double rasioT = energiT / (energiTinggiLalu + 1e-12);
                    boolean t = (fluks > 0.40 && rasio > 1.8)
                            || (fluksT > 0.60 && rasioT > 3.0 && rasio > 1.3);
                    if (t && kk - transientTerakhir >= 4 && energi > 1e-9) {
                        bing.transien = true;
                        transientTerakhir = kk;
                    }
                    energiLalu = energi; energiTinggiLalu = energiT;
                } else {
                    double energi = 0, energiT = 0;
                    for (int b = 0; b < bins; b++) {
                        energi += magMid[b] * magMid[b];
                        if (b >= binTinggi) energiT += magMid[b] * magMid[b];
                    }
                    energiLalu = energi; energiTinggiLalu = energiT;
                }
                // Tukar buffer: yang lama jadi buffer tulis berikutnya.
                double[] tukar = magMidLalu;
                magMidLalu = magMid;
                magMidBuf = tukar != null ? tukar : new double[bins];
                cincin[kk % cincin.length] = bing;
            }
            BingkaiAnalisis bA = cincin[k % cincin.length];
            BingkaiAnalisis bB = cincin[(k + 1) % cincin.length];

            boolean lewatiTransient = false;
            for (int t = (int) Math.floor(pLalu) + 1; t <= (int) Math.floor(p); t++)
                if (t >= 0 && t < jumlahBingkai
                        && cincin[t % cincin.length] != null
                        && cincin[t % cincin.length].transien)
                    lewatiTransient = true;
            boolean reset = m == 0 || lewatiTransient;
            double fracMag = frac;
            // Smoothing OFF menyeberangi transient: jangan interpolasi
            // magnitudo masuk ke bingkai transient (anti gema/pre-echo).
            if (bB.transien && frac > 0 && p < k + 1) fracMag = 0;
            if (reset && m > 0) {
                int dekat = Math.max(0, Math.min(jumlahBingkai - 1,
                        (int) Math.round(p)));
                BingkaiAnalisis bDekat = cincin[dekat % cincin.length];
                for (int ch = 0; ch < 2; ch++)
                    System.arraycopy(bDekat.fase[ch], 0,
                            faseSintesis[ch], 0, bins);
                if (dekat == k) fracMag = 0;
                else if (dekat == k + 1) fracMag = 1;
            }
            if (m == 0) {
                for (int ch = 0; ch < 2; ch++)
                    System.arraycopy(bA.fase[ch], 0, faseSintesis[ch], 0, bins);
            }
            for (int ch = 0; ch < 2; ch++)
                for (int b = 0; b < bins; b++)
                    magI[ch][b] = bA.mag[ch][b] * (1 - fracMag)
                            + bB.mag[ch][b] * fracMag;
            // Batas pre-transient: magnitudo sebelum transient tidak
            // boleh melebihi 1,5x bingkai sebelum serangan (jendela
            // analisis sudah menyentuh serangan lebih dulu; tanpa batas
            // ini bunyi bocor sebelum waktunya = pre-echo kaset).
            for (int t = k + 1; t <= k + 3 && t < jumlahBingkai; t++) {
                BingkaiAnalisis bT = cincin[t % cincin.length];
                if (bT != null && bT.transien && p < t) {
                    BingkaiAnalisis ref = t >= 3
                            ? cincin[(t - 3) % cincin.length] : null;
                    if (ref != null)
                        for (int ch = 0; ch < 2; ch++)
                            for (int b = 0; b < bins; b++)
                                magI[ch][b] = Math.min(magI[ch][b],
                                        ref.mag[ch][b] * 1.5 + 1e-9);
                    break;
                }
            }
            for (int b = 0; b < bins; b++)
                mid[b] = (magI[0][b] + magI[1][b]) / 2;

            // Formant preserved: warp amplop cepstral.
            if (faktorFormant != 1.0) {
                if (reset || !gainSiap || m % 2 == 0) {
                    double[] gainBaru = gainAmplopFormant(mid, fs, n,
                            faktorFormant);
                    if (reset || !gainSiap) {
                        gainFormant = gainBaru;
                        gainSiap = true;
                    } else {
                        for (int b = 0; b < bins; b++)
                            gainFormant[b] += 0.58 * (gainBaru[b] - gainFormant[b]);
                    }
                }
                for (int ch = 0; ch < 2; ch++)
                    for (int b = 0; b < bins; b++)
                        magI[ch][b] *= gainFormant[b];
                for (int b = 0; b < bins; b++)
                    mid[b] = (magI[0][b] + magI[1][b]) / 2;
            }

            // Puncak spektral (bersama kedua kanal: channels together).
            double maksMid = 0;
            for (int b = 0; b < bins; b++) maksMid = Math.max(maksMid, mid[b]);
            int jumlahPuncak = 0;
            if (maksMid > 1e-12)
                for (int b = 1; b < bins - 1; b++)
                    if (mid[b] >= mid[b - 1] && mid[b] >= mid[b + 1]
                            && mid[b] > maksMid * 3e-5)
                        puncakBin[jumlahPuncak++] = b;
            if (!reset) {
                // Majukan fase puncak dengan frekuensi sejati bingkai ini.
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    for (int ch = 0; ch < 2; ch++) {
                        double d = bB.fase[ch][pk] - bA.fase[ch][pk] - harap[pk];
                        d -= 2 * Math.PI * Math.round(d / (2 * Math.PI));
                        faseSintesis[ch][pk] += harap[pk] + d;
                    }
                }
            }
            if (jumlahPuncak > 0) {
                // Identity phase locking: bin bukan puncak mengikuti fase
                // analisis relatif terhadap puncak wilayahnya.
                BingkaiAnalisis bFase = fracMag < 0.5 ? bA : bB;
                int batasKiri = 0;
                for (int i = 0; i < jumlahPuncak; i++) {
                    int pk = puncakBin[i];
                    int batasKanan = bins;
                    if (i + 1 < jumlahPuncak) {
                        int pk2 = puncakBin[i + 1];
                        int lembah = pk;
                        for (int b = pk; b <= pk2; b++)
                            if (mid[b] < mid[lembah]) lembah = b;
                        batasKanan = lembah;
                    }
                    for (int ch = 0; ch < 2; ch++) {
                        double dasar = faseSintesis[ch][pk] - bFase.fase[ch][pk];
                        for (int b = batasKiri; b < batasKanan; b++)
                            faseSintesis[ch][b] = dasar + bFase.fase[ch][b];
                    }
                    batasKiri = batasKanan;
                }
            }

            // Spektrum sintesis dikemas L + iR, satu IFFT untuk stereo.
            for (int b = 0; b < bins; b++) {
                double lRe = magI[0][b] * Math.cos(faseSintesis[0][b]);
                double lIm = magI[0][b] * Math.sin(faseSintesis[0][b]);
                double rRe = magI[1][b] * Math.cos(faseSintesis[1][b]);
                double rIm = magI[1][b] * Math.sin(faseSintesis[1][b]);
                re[b] = lRe - rIm;
                im[b] = lIm + rRe;
                if (b > 0 && b < bins - 1) {
                    re[n - b] = lRe + rIm;
                    im[n - b] = rRe - lIm;
                }
            }
            fft(re, im, true);
            int mulai = m * hop;
            for (int i = 0; i < n; i++) {
                out[(mulai + i) * 2] += (float) (re[i] * win[i]);
                out[(mulai + i) * 2 + 1] += (float) (im[i] * win[i]);
                bobot[mulai + i] += (float) (win[i] * win[i]);
            }
            pLalu = p;
        }
        for (int i = 0; i < panjangKeluar; i++)
            if (bobot[i] > 1e-8) {
                out[i * 2] /= bobot[i];
                out[i * 2 + 1] /= bobot[i];
            }
        // Penjajaran pusat jendela: bingkai sintesis m berpusat di
        // m*hop + n/2, padahal pusat analisisnya ter-regang R kali;
        // potong mulai n(R+1)/2 supaya serangan tepat pada waktunya
        // (tanpa ini tempo 0,5x bocor ~46 ms sebelum serangan).
        int mulaiPotong = (int) Math.round(n * (R + 1) / 2);
        int panjang = (int) Math.round(frames * R);
        float[] hasil = new float[panjang * 2];
        int salin = Math.min(panjang, panjangKeluar - mulaiPotong);
        if (salin > 0)
            System.arraycopy(out, mulaiPotong * 2, hasil, 0, salin * 2);
        // Fade tepi satu hop (raised cosine): bingkai analisis di tepi
        // terpotong lapis nol sehingga rekonstruksi di ujung melesat
        // di atas puncak asli (terukur sinus 440 Hz nada +2: 0,572
        // dari 0,5 di 65 sampel terakhir, 0,513 di awal) dan
        // jagaPuncak lalu menurunkan SELURUH sinyal (RMS tinggal
        // 0,87x). Fade anti-klik ini menahan lesatan tepi itu;
        // sesudahnya puncak sisa 0,513 dan RMS terjaga 0,97x, isi
        // tengah tidak tersentuh.
        int fade = Math.min(hop, panjang / 4);
        for (int i = 0; i < fade; i++) {
            double g = 0.5 - 0.5 * Math.cos(Math.PI * i / fade);
            hasil[i * 2] *= g;
            hasil[i * 2 + 1] *= g;
            int j = panjang - 1 - i;
            hasil[j * 2] *= g;
            hasil[j * 2 + 1] *= g;
        }
        return hasil;
    }

    /** Gain warp amplop formant dari magnitudo tengah satu bingkai.
     *  Amplop = cepstrum ter-lifter (log magnitudo disampel tiap 2 bin,
     *  FFT separuh ukuran). Gain bin b = amplop(f*b)/amplop(b) supaya
     *  sesudah resample nada amplop kembali ke tempat aslinya; gain
     *  dinormalkan energinya agar level bingkai tidak berubah. */
    static double[] gainAmplopFormant(double[] mid, int fs, int n,
                                      double faktorFormant) {
        int bins = mid.length;
        double[] gain = new double[bins];
        java.util.Arrays.fill(gain, 1.0);
        double maks = 0;
        for (double v : mid) maks = Math.max(maks, v);
        if (maks <= 1e-12) return gain;
        int nc = n / 2;                 // ukuran FFT cepstrum
        int setengah = nc / 2;          // bin log terakhir (Nyquist)
        double[] re = new double[nc], im = new double[nc];
        double eps = maks * 1e-6;
        for (int i = 0; i <= setengah; i++) {
            double lm = Math.log(mid[Math.min(bins - 1, 2 * i)] + eps);
            re[i] = lm;
            if (i > 0 && i < setengah) re[nc - i] = lm;
        }
        fft(re, im, true);              // cepstrum
        double lifter = Math.max(8, Math.round(30.0 * fs / 44100));
        for (int i = 0; i < nc; i++) {
            int q = Math.min(i, nc - i);
            double w = Math.max(0, Math.min(1, 1.5 - q / lifter));
            re[i] *= w; im[i] *= w;
        }
        fft(re, im, false);             // amplop log di re[0..setengah]
        for (int b = 0; b < bins; b++) {
            double envB = amplopDi(re, setengah, b);
            int bSumber = Math.min(bins - 1,
                    (int) Math.round(b * faktorFormant));
            double envS = amplopDi(re, setengah, bSumber);
            double g = Math.exp(0.9 * (envS - envB));
            g = Math.max(0.3, Math.min(3.3, g));
            double frek = (double) b * fs / n;
            double taper = 1;
            if (frek > 12000) taper = Math.max(0, 1 - (frek - 12000) / 6000);
            if (frek < 60) taper = frek / 60;
            gain[b] = 1 + (g - 1) * taper;
        }
        double e0 = 0, e1 = 0;
        for (int b = 0; b < bins; b++) {
            e0 += mid[b] * mid[b];
            double v = mid[b] * gain[b];
            e1 += v * v;
        }
        if (e1 > 1e-18 && e0 > 0) {
            double skala = Math.sqrt(e0 / e1);
            for (int b = 0; b < bins; b++) gain[b] *= skala;
        }
        return gain;
    }

    static double amplopDi(double[] env, int setengah, int bin) {
        double x = bin / 2.0;
        int i = Math.min(setengah - 1, (int) x);
        double t = x - i;
        return env[i] * (1 - t) + env[i + 1] * t;
    }

    /** Resample langkah tetap sinc berjendela Kaiser (beta 8, tabel
     *  1024 fase): keluar[i] = masuk[i*langkah] ter-anti-alias.
     *  langkah > 1 menaikkan nada (durasi memendek), < 1 sebaliknya. */
    static float[] resampleLangkah(float[] in, double langkah,
                                   int framesKeluar) {
        int frames = in.length / 2;
        float[] out = new float[framesKeluar * 2];
        if (frames == 0 || framesKeluar == 0) return out;
        double potong = Math.min(1.0, 1.0 / langkah) * 0.95;
        int lebar = (int) Math.ceil(32 / potong);
        int fase = 1024;
        double i0beta = besselI0(8.0);
        double[] tabel = new double[fase * (2 * lebar + 1)];
        for (int q = 0; q < fase; q++) {
            double frac = (double) q / fase;
            for (int t = -lebar; t <= lebar; t++) {
                double d = frac - t;
                double u = d / lebar;
                double w = Math.abs(u) >= 1 ? 0
                        : besselI0(8.0 * Math.sqrt(1 - u * u)) / i0beta;
                double x = potong * d;
                double sinc = Math.abs(x) < 1e-9 ? 1
                        : Math.sin(Math.PI * x) / (Math.PI * x);
                tabel[q * (2 * lebar + 1) + t + lebar] = potong * sinc * w;
            }
        }
        for (int i = 0; i < framesKeluar; i++) {
            double pos = i * langkah;
            int tengah = (int) Math.floor(pos);
            int q = Math.min(fase - 1, (int) ((pos - tengah) * fase));
            int dasar = q * (2 * lebar + 1) + lebar;
            double jumlahL = 0, jumlahR = 0;
            int dari = Math.max(-lebar, -tengah);
            int sampai = Math.min(lebar, frames - 1 - tengah);
            for (int t = dari; t <= sampai; t++) {
                double bobotK = tabel[dasar + t];
                int s = (tengah + t) * 2;
                jumlahL += in[s] * bobotK;
                jumlahR += in[s + 1] * bobotK;
            }
            out[i * 2] = (float) jumlahL;
            out[i * 2 + 1] = (float) jumlahR;
        }
        return out;
    }

    static double besselI0(double x) {
        double jumlah = 1, suku = 1;
        for (int k = 1; k < 30; k++) {
            suku *= (x / 2) * (x / 2) / (k * k);
            jumlah += suku;
        }
        return jumlah;
    }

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

    /** Mastering: normalisasi RMS ke target + limiter langit-langit. */
    public static float[] mastering(float[] in, double targetRmsDb, double ceilingDb) {
        double sum = 0;
        for (float v : in) sum += (double) v * v;
        double rms = Math.sqrt(sum / Math.max(1, in.length));
        double target = Math.pow(10, targetRmsDb / 20);
        double g = rms > 0 ? target / rms : 1;
        double ceil = Math.pow(10, ceilingDb / 20);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        // Limiter sungguhan, bukan tanh (tanh menambah distorsi
        // harmonik ke seluruh sinyal). Sisa puncak di atas langit
        // diturunkan sebanding supaya langit tidak pernah terlampaui.
        if (puncak(out) > ceil) out = limiterLangit(out, ceil, 5, 50);
        double p = puncak(out);
        if (p > ceil) {
            double skala = ceil / p;
            for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] * skala);
        }
        return out;
    }

    /** Pengubah suara robot: modulasi ring. */
    public static float[] robot(float[] in, int fs, double frekHz) {
        float[] out = new float[in.length];
        for (int i = 0; i < in.length / 2; i++) {
            double m = Math.sin(2 * Math.PI * frekHz * i / fs);
            out[i * 2] = (float) (in[i * 2] * m);
            out[i * 2 + 1] = (float) (in[i * 2 + 1] * m);
        }
        return out;
    }

    public static double rms(float[] in) {
        double s = 0; for (float v : in) s += (double) v * v;
        return Math.sqrt(s / Math.max(1, in.length));
    }
    public static double puncak(float[] in) {
        double p = 0; for (float v : in) p = Math.max(p, Math.abs(v));
        return p;
    }
    /** Energi wilayah frekuensi via Goertzel pada kanal kiri. */
    public static double energiFrek(float[] in, int fs, double f) {
        double w = 2 * Math.PI * f / fs, cw = Math.cos(w), coeff = 2 * cw;
        double s0 = 0, s1 = 0, s2 = 0;
        int n = 0;
        for (int i = 0; i + 1 < in.length; i += 2) {
            s0 = in[i] + coeff * s1 - s2; s2 = s1; s1 = s0; n++;
        }
        double power = s1 * s1 + s2 * s2 - coeff * s1 * s2;
        return Math.sqrt(Math.max(0, power)) / Math.max(1, n);
    }

    // ===== Alat-alat editor lama, mesin sendiri =====
    public static float[] panning(float[] in, double posisi) { // -100..100
        double p = Math.max(-1, Math.min(1, posisi / 100.0));
        double gl = Math.sqrt((1 - p) / 2) * Math.sqrt(2), gr = Math.sqrt((1 + p) / 2) * Math.sqrt(2);
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            out[i] = (float) (in[i] * Math.min(1, gl));
            out[i + 1] = (float) (in[i + 1] * Math.min(1, gr));
        }
        return out;
    }
    public static float[] pelebaranStereo(float[] in, double persen) {
        double k = 1 + persen / 100.0;
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double mid = (in[i] + in[i + 1]) / 2.0, side = (in[i] - in[i + 1]) / 2.0 * k;
            out[i] = (float) (mid + side); out[i + 1] = (float) (mid - side);
        }
        return out;
    }
    public static float[] tukarKanal(float[] in) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) { out[i] = in[i + 1]; out[i + 1] = in[i]; }
        return out;
    }
    /** Karaoke: kurangi vokal tengah (selisih kanal). */
    public static float[] karaoke(float[] in) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            float d = (in[i] - in[i + 1]) / 2f;
            out[i] = d; out[i + 1] = -d;
        }
        return out;
    }
    public static float[] kompresor(float[] in, int fs, double ambangDb, double rasio) {
        double ambang = Math.pow(10, ambangDb / 20.0);
        float[] out = new float[in.length];
        double env = 0, serang = Math.exp(-1.0 / (0.010 * fs)), lepas = Math.exp(-1.0 / (0.100 * fs));
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = m > env ? serang * env + (1 - serang) * m : lepas * env + (1 - lepas) * m;
            double g = 1;
            if (env > ambang && env > 0) {
                double lebihDb = 20 * Math.log10(env / ambang);
                g = Math.pow(10, (-lebihDb * (1 - 1.0 / Math.max(1, rasio))) / 20.0);
            }
            out[i] = (float) (in[i] * g); out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }
    public static float[] gerbangNoise(float[] in, int fs, double persen) {
        double ambang = 0.001 + persen / 100.0 * 0.05;
        float[] out = new float[in.length];
        double env = 0, lepas = Math.exp(-1.0 / (0.050 * fs));
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = Math.max(m, lepas * env);
            double g = env < ambang ? env / ambang : 1;
            out[i] = (float) (in[i] * g); out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }
    public static float[] limiter(float[] in, double ceilingDb) {
        double c = Math.pow(10, ceilingDb / 20.0);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++)
            out[i] = (float) (c * Math.tanh(in[i] / c));
        return out;
    }
    /** Normalisasi loudness pendekatan RMS ke target dBFS. */
    public static float[] normalisasi(float[] in, double targetDb) {
        double r = rms(in);
        if (r <= 0) return in;
        double g = Math.pow(10, targetDb / 20.0) / r;
        double puncakBaru = puncak(in) * g;
        if (puncakBaru > 0.89) g *= 0.89 / puncakBaru;
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        return out;
    }
    public static double loudnessDb(float[] in) {
        double r = rms(in);
        return r <= 0 ? -70 : 20 * Math.log10(r);
    }
    /** Eko: ulangan terpisah dari gema ruangan. */
    public static float[] eko(float[] in, int fs, int tundaMs, double umpanBalikPersen) {
        int tunda = Math.max(1, fs * tundaMs / 1000) * 2;
        double fb = Math.max(0, Math.min(0.9, umpanBalikPersen / 100.0));
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            double v = in[i] + (i >= tunda ? out[i - tunda] * fb : 0);
            out[i] = (float) v;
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
    /** Kurangi desis spektral (afftdn nf=-20 lama): gerbang FFT per bin. */
    public static float[] kurangiDesis(float[] in, int fs) {
        return kurangiDesisSpektral(in, fs, -20);
    }
    /** De-esser DINAMIS: wilayah sibilan 5-8 kHz hanya diturunkan
     *  saat energinya menonjol di atas badan suara. */
    public static float[] deEsser(float[] in, int fs) {
        float[] sibilan = bandpass(in, fs, 5000, 8000);
        float[] out = new float[in.length];
        double envS = 0, envB = 0, g = 1;
        double serang = Math.exp(-1.0 / (0.002 * fs));
        double lepas = Math.exp(-1.0 / (0.060 * fs));
        for (int i = 0; i + 1 < in.length; i += 2) {
            double ms = Math.max(Math.abs(sibilan[i]), Math.abs(sibilan[i + 1]));
            double mb = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            envS = ms > envS ? serang * envS + (1 - serang) * ms
                    : lepas * envS + (1 - lepas) * ms;
            envB = mb > envB ? serang * envB + (1 - serang) * mb
                    : lepas * envB + (1 - lepas) * mb;
            double rasio = envB > 1e-6 ? envS / envB : 0;
            double target = rasio > 0.35
                    ? Math.max(0.25, 0.35 / rasio) : 1;
            double koefG = target < g ? 1 - Math.exp(-1.0 / (0.001 * fs))
                    : 1 - Math.exp(-1.0 / (0.060 * fs));
            g += (target - g) * koefG;
            out[i] = (float) (in[i] - sibilan[i] * (1 - g));
            out[i + 1] = (float) (in[i + 1] - sibilan[i + 1] * (1 - g));
        }
        return out;
    }
    /** Hapus hening panjang di awal/akhir dan tengah > 1 detik. */
    public static float[] hapusHening(float[] in, int fs) {
        int sampel = in.length / 2, blok = Math.max(1, fs / 10);
        java.util.List<Float> out = new java.util.ArrayList<>();
        int hening = 0;
        for (int b = 0; b * blok < sampel; b++) {
            double m = 0;
            int mulai = b * blok, akhir = Math.min(sampel, mulai + blok);
            for (int i = mulai; i < akhir; i++)
                m = Math.max(m, Math.max(Math.abs(in[i * 2]), Math.abs(in[i * 2 + 1])));
            if (m < 0.003) { hening++; if (hening > 10) continue; }
            else hening = 0;
            for (int i = mulai; i < akhir; i++) { out.add(in[i * 2]); out.add(in[i * 2 + 1]); }
        }
        float[] hasil = new float[out.size()];
        for (int i = 0; i < out.size(); i++) hasil[i] = out.get(i);
        return hasil;
    }
    /** 8D: suara berputar kiri-kanan. */
    public static float[] delapanD(float[] in, int fs, double hz) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            double p = Math.sin(2 * Math.PI * hz * t);
            out[i] = (float) (in[i] * (0.5 + 0.5 * (1 - p) / 1) * 0.9);
            out[i + 1] = (float) (in[i + 1] * (0.5 + 0.5 * (1 + p) / 1) * 0.9);
        }
        return out;
    }
    /** Chorus lembut: salinan tertunda berayun dicampur. */
    public static float[] chorus(float[] in, int fs) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            int tunda = (int) ((0.015 + 0.007 * Math.sin(2 * Math.PI * 0.8 * t)) * fs) * 2;
            float cl = i >= tunda ? in[i - tunda] : 0;
            float cr = i + 1 >= tunda ? in[i + 1 - tunda] : 0;
            out[i] = in[i] * 0.7f + cl * 0.3f;
            out[i + 1] = in[i + 1] * 0.7f + cr * 0.3f;
        }
        return out;
    }

    // ===== Loudness BS.1770 (K-weighting) =====
    /** Ukur berkas: {LUFS terintegrasi bergating, LRA LU, True Peak dBFS}. */
    public static double[] ukurLoudness(float[] in, int fs) {
        int frames = in.length / 2;
        if (frames == 0) return new double[]{-70, 0, -70};
        // K-weighting: rak tinggi + highpass RLB (koefisien RBJ pendekatan).
        float[] k = jalankanBiquad(in, () -> Biquad.highShelf(fs, 1681, 4.0));
        k = jalankanBiquad(k, () -> Biquad.highPass(fs, 38, 0.5));
        int blok = Math.max(1, fs * 400 / 1000);
        int lompat = Math.max(1, fs * 100 / 1000);
        java.util.List<Double> energiBlok = new java.util.ArrayList<>();
        for (int mulai = 0; mulai + blok <= frames; mulai += lompat) {
            double jumlah = 0;
            for (int i = mulai; i < mulai + blok; i++)
                jumlah += (double) k[i * 2] * k[i * 2]
                        + (double) k[i * 2 + 1] * k[i * 2 + 1];
            energiBlok.add(jumlah / blok);
        }
        if (energiBlok.isEmpty()) {
            double jumlah = 0;
            for (float v : k) jumlah += (double) v * v;
            energiBlok.add(jumlah / Math.max(1, frames));
        }
        double lufs = gatedLufs(energiBlok);
        // LRA: loudness jangka pendek 3 detik, persentil 10..95 bergating.
        int blok3 = Math.max(1, fs * 3);
        java.util.List<Double> jangkaPendek = new java.util.ArrayList<>();
        if (frames >= blok3) {
            for (int mulai = 0; mulai + blok3 <= frames; mulai += lompat) {
                double jumlah = 0;
                for (int i = mulai; i < mulai + blok3; i++)
                    jumlah += (double) k[i * 2] * k[i * 2]
                            + (double) k[i * 2 + 1] * k[i * 2 + 1];
                double e = jumlah / blok3;
                if (e > 0) jangkaPendek.add(-0.691 + 10 * Math.log10(e));
            }
        }
        double lra = 0;
        if (jangkaPendek.size() >= 2) {
            java.util.Collections.sort(jangkaPendek);
            double bawah = jangkaPendek.get((int) (jangkaPendek.size() * 0.10));
            double atas = jangkaPendek.get(
                    Math.min(jangkaPendek.size() - 1, (int) (jangkaPendek.size() * 0.95)));
            lra = Math.max(0, atas - bawah);
        }
        // True peak: interpolasi 4x (Catmull-Rom) antar sampel.
        double puncak = 0;
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < frames; i++) {
                double p0 = in[Math.max(0, i - 1) * 2 + c];
                double p1 = in[i * 2 + c];
                double p2 = in[Math.min(frames - 1, i + 1) * 2 + c];
                double p3 = in[Math.min(frames - 1, i + 2) * 2 + c];
                for (int s = 0; s < 4; s++) {
                    double t = s / 4.0;
                    double v = 0.5 * ((2 * p1) + (-p0 + p2) * t
                            + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t
                            + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t);
                    puncak = Math.max(puncak, Math.abs(v));
                }
            }
        }
        double tpDb = puncak > 0 ? 20 * Math.log10(puncak) : -70;
        return new double[]{lufs, lra, tpDb};
    }
    static double gatedLufs(java.util.List<Double> energiBlok) {
        double jumlah = 0; int n = 0;
        for (double e : energiBlok) {
            double l = e > 0 ? -0.691 + 10 * Math.log10(e) : -70;
            if (l > -70) { jumlah += e; n++; }
        }
        if (n == 0) return -70;
        double awal = -0.691 + 10 * Math.log10(jumlah / n);
        double ambangRelatif = awal - 10;
        jumlah = 0; n = 0;
        for (double e : energiBlok) {
            double l = e > 0 ? -0.691 + 10 * Math.log10(e) : -70;
            if (l > -70 && l > ambangRelatif) { jumlah += e; n++; }
        }
        return n == 0 ? awal : -0.691 + 10 * Math.log10(jumlah / n);
    }
    /** Normalisasi ke target LUFS, langit true-peak dBTP (loudnorm lama). */
    public static float[] normalisasiLufs(float[] in, int fs,
                                          double targetLufs, double langitDbTp) {
        double[] ukur = ukurLoudness(in, fs);
        if (ukur[0] <= -69) return in;
        double gainDb = targetLufs - ukur[0];
        double g = Math.pow(10, gainDb / 20.0);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        double langit = Math.pow(10, langitDbTp / 20.0);
        if (puncak(out) > langit) out = limiterLangit(out, langit, 5, 50);
        return out;
    }

    /** Resample bermutu tinggi: sinc berjendela Kaiser beta 8
     *  anti-alias (mesin yang sama dengan geser nada). */
    public static float[] resampleBerkualitas(float[] in, int fsDari, int fsKe) {
        if (fsDari == fsKe) return in.clone();
        int keluar = (int) Math.round((double) (in.length / 2) * fsKe / fsDari);
        return resampleLangkah(in, (double) fsDari / fsKe, keluar);
    }

    // ===== FFT + pengurang desis spektral =====
    static void fft(double[] re, double[] im, boolean invers) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double sudut = 2 * Math.PI / len * (invers ? 1 : -1);
            double wr = Math.cos(sudut), wi = Math.sin(sudut);
            for (int i = 0; i < n; i += len) {
                double cwr = 1, cwi = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = i + k + len / 2;
                    double vr = re[b] * cwr - im[b] * cwi;
                    double vi = re[b] * cwi + im[b] * cwr;
                    re[b] = re[a] - vr; im[b] = im[a] - vi;
                    re[a] += vr; im[a] += vi;
                    double nwr = cwr * wr - cwi * wi;
                    cwi = cwr * wi + cwi * wr; cwr = nwr;
                }
            }
        }
        if (invers) for (int i = 0; i < n; i++) { re[i] /= n; im[i] /= n; }
    }
    /** Gerbang spektral: bin di bawah lantai derau diturunkan lembut. */
    public static float[] kurangiDesisSpektral(float[] in, int fs, double lantaiDb) {
        int frames = in.length / 2;
        int n = 2048, hop = n / 2;
        float[] out = new float[in.length];
        double[] jendela = new double[n];
        for (int i = 0; i < n; i++)
            jendela[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1));
        double lantai = Math.pow(10, lantaiDb / 20.0);
        for (int kanal = 0; kanal < 2; kanal++) {
            double[] akumulasi = new double[frames];
            double[] bobotJendela = new double[frames];
            // Perkiraan derau per bin dari persentil rendah magnitudo.
            java.util.List<double[]> semuaMag = new java.util.ArrayList<>();
            for (int mulai = 0; mulai < frames; mulai += hop) {
                double[] re = new double[n], im = new double[n];
                for (int i = 0; i < n && mulai + i < frames; i++)
                    re[i] = in[(mulai + i) * 2 + kanal] * jendela[i];
                fft(re, im, false);
                double[] mag = new double[n / 2];
                for (int k = 0; k < n / 2; k++)
                    mag[k] = Math.hypot(re[k], im[k]);
                semuaMag.add(mag);
            }
            double[] derau = new double[n / 2];
            for (int k = 0; k < n / 2; k++) {
                double[] kolom = new double[semuaMag.size()];
                for (int b = 0; b < semuaMag.size(); b++) kolom[b] = semuaMag.get(b)[k];
                java.util.Arrays.sort(kolom);
                derau[k] = kolom.length == 0 ? 0
                        : kolom[Math.min(kolom.length - 1, kolom.length / 5)];
            }
            int blokKe = 0;
            for (int mulai = 0; mulai < frames; mulai += hop, blokKe++) {
                double[] re = new double[n], im = new double[n];
                for (int i = 0; i < n && mulai + i < frames; i++)
                    re[i] = in[(mulai + i) * 2 + kanal] * jendela[i];
                fft(re, im, false);
                for (int k = 0; k < n; k++) {
                    int kk = Math.min(k, n - k);
                    double mag = Math.hypot(re[k], im[k]);
                    double ambang = Math.max(derau[Math.min(kk, n / 2 - 1)] * 2.0,
                            lantai * n / 8);
                    double g = mag <= ambang ? 0.12
                            : Math.max(0.12, 1 - ambang / mag);
                    re[k] *= g; im[k] *= g;
                }
                fft(re, im, true);
                for (int i = 0; i < n && mulai + i < frames; i++) {
                    akumulasi[mulai + i] += re[i] * jendela[i];
                    bobotJendela[mulai + i] += jendela[i] * jendela[i];
                }
            }
            for (int i = 0; i < frames; i++)
                out[i * 2 + kanal] = bobotJendela[i] > 1e-6
                        ? (float) (akumulasi[i] / bobotJendela[i]) : in[i * 2 + kanal];
        }
        return out;
    }
}
