package com.pla.manajermandiri.mesin;

/** Dinamika dan gain staging pengaman: mastering/limiter persen,
 * penahan puncak, kompresor, gerbang, multiband. */
public final class MesinDinamika extends MesinAudioDasar {
    private MesinDinamika() {}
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
        // Puncak dijaga limiter lookahead (gain hanya turun di
        // sekitar puncak), BUKAN gain global: cara lama satu
        // puncak rekonstruksi nada/tempo menurunkan SELURUH lagu
        // sampai 3 dB lebih (bunyi loyo/hilang-timbul laporan
        // Bos). RMS tetap tidak boleh melewati acuan: bila sesudah
        // limiter RMS masih di atas acuan, barulah diturunkan
        // sebanding (rasionya kecil karena limiter sudah bekerja).
        float[] out = hasil;
        if (puncakAcuan > 0 && puncak(out) > puncakAcuan)
            out = penahanPuncak(out, puncakAcuan);
        double r = rms(out);
        if (r > 0 && rmsAcuan > 0 && r > rmsAcuan) {
            double g = rmsAcuan / r;
            float[] turun = new float[out.length];
            for (int i = 0; i < out.length; i++)
                turun[i] = (float) (out[i] * g);
            out = turun;
        }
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
        float[] rendah = MesinEqCrossover.lowPassFrek(in, fs, 200);
        float[] sisa = new float[in.length];
        for (int i = 0; i < in.length; i++) sisa[i] = in[i] - rendah[i];
        float[] tengah = MesinEqCrossover.lowPassFrek(sisa, fs, 2000);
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
}
