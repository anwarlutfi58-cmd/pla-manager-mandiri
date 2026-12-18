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

    /** Geser pitch granular sederhana, durasi tetap. semitone -12..12. */
    public static float[] pitch(float[] in, int fs, double semitone) {
        if (semitone == 0) return in.clone();
        double rasio = Math.pow(2, semitone / 12.0);
        int grain = 2048;
        float[] out = new float[in.length];
        int frames = in.length / 2;
        for (int start = 0; start < frames; start += grain / 2) {
            for (int i = 0; i < grain; i++) {
                int dst = start + i;
                if (dst >= frames) break;
                double srcPos = start + i * rasio;
                int s0 = (int) srcPos;
                if (s0 + 1 >= frames) break;
                double frac = srcPos - s0;
                double win = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / grain);
                for (int c = 0; c < 2; c++) {
                    float v = (float) (in[s0 * 2 + c] * (1 - frac) + in[(s0 + 1) * 2 + c] * frac);
                    out[dst * 2 + c] += (float) (v * win);
                }
            }
        }
        return out;
    }

    /** Tempo WSOLA sederhana: persen 50..200, pitch tetap. */
    public static float[] tempo(float[] in, int fs, double persen) {
        if (persen == 100) return in.clone();
        double rasio = persen / 100.0;
        int frames = in.length / 2;
        int outFrames = (int) (frames / rasio);
        float[] out = new float[outFrames * 2];
        int grain = 1024, hopOut = grain / 2;
        int hopIn = (int) (hopOut * rasio);
        for (int o = 0, s = 0; o < outFrames; o += hopOut, s += hopIn) {
            for (int i = 0; i < grain && o + i < outFrames && s + i < frames; i++) {
                double win = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / grain);
                for (int c = 0; c < 2; c++)
                    out[(o + i) * 2 + c] += (float) (in[(s + i) * 2 + c] * win);
            }
        }
        return out;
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
        for (int i = 0; i < in.length; i++) {
            double v = in[i] * g;
            out[i] = (float) (ceil * Math.tanh(v / ceil));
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
    /** Bandpass kasar untuk efek telepon/radio. */
    public static float[] bandpass(float[] in, int fs, double rendah, double tinggi) {
        double[] db = new double[5];
        // pakai equalizer 5 pita: redam di luar wilayah
        db[0] = rendah > 200 ? -15 : 0; db[1] = rendah > 400 ? -12 : 0;
        db[3] = tinggi < 6000 ? -12 : 0; db[4] = tinggi < 8000 ? -15 : 0;
        return equalizer(in, fs, db);
    }
    public static float[] highPass(float[] in, int fs) {
        return bandpass(in, fs, 300, 20000);
    }
    /** Kurangi desis: gerbang lembut + redam tinggi sedikit. */
    public static float[] kurangiDesis(float[] in, int fs) {
        return gerbangNoise(bandpass(in, fs, 20, 12000), fs, 30);
    }
    public static float[] deEsser(float[] in, int fs) {
        double[] db = {0, 0, 0, -6, -9};
        return equalizer(in, fs, db);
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
}
