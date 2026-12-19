package com.pla.manajermandiri.mesin;

/** Resample: interpolasi lurus dan sinc Kaiser anti-alias.
 * Dipakai juga mesin nada/tempo untuk geser nada. */
public final class MesinResample extends MesinAudioDasar {
    private MesinResample() {}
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

    /** Resample langkah tetap sinc berjendela Kaiser (beta 8, tabel
     *  1024 fase): keluar[i] = masuk[i*langkah] ter-anti-alias.
     *  langkah > 1 menaikkan nada (durasi memendek), < 1 sebaliknya. */
    static float[] resampleLangkah(float[] in, double langkah,
                                   int framesKeluar) {
        int frames = in.length / 2;
        if (framesKeluar < 0) framesKeluar = 0;
        float[] out = new float[framesKeluar * 2];
        if (frames == 0 || framesKeluar == 0) return out;
        if (!Double.isFinite(langkah) || langkah <= 0) {
            System.arraycopy(in, 0, out, 0,
                    Math.min(in.length, out.length));
            return out;
        }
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
            // Jumlah koefisien tiap fase dinormalkan persis 1:
            // tanpa ini gain beriak mengikuti fase pecahan
            // (modulasi amplitudo halus pada nada tunak).
            double jumlah = 0;
            for (int t = -lebar; t <= lebar; t++)
                jumlah += tabel[q * (2 * lebar + 1) + t + lebar];
            if (jumlah != 0)
                for (int t = -lebar; t <= lebar; t++)
                    tabel[q * (2 * lebar + 1) + t + lebar] /= jumlah;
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

    /** Resample bermutu tinggi: sinc berjendela Kaiser beta 8
     *  anti-alias (mesin yang sama dengan geser nada). */
    public static float[] resampleBerkualitas(float[] in, int fsDari, int fsKe) {
        if (fsDari == fsKe) return in.clone();
        int keluar = (int) Math.round((double) (in.length / 2) * fsKe / fsDari);
        return resampleLangkah(in, (double) fsDari / fsKe, keluar);
    }
}
