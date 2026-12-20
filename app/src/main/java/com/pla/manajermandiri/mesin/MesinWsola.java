package com.pla.manajermandiri.mesin;

/** Mesin regang waktu WSOLA tulisan sendiri (waveform similarity
 * overlap-add), pengganti phase vocoder lama yang terdengar
 * seperti kaset di HP Bos: butir gelombang asli disambung pada
 * titik paling mirip, jadi serangan, desis, dan kejernihan
 * asli utuh — tidak ada phasiness/gua, tidak ada pita tinggi
 * yang hilang. Dua pita: rendah butir 2048, utama butir 1280
 * (akor nada rendah seimbang, serangan tetap tajam), silang 250 Hz
 * yang sama dengan sebelumnya. A/B ground truth lagu sintesis
 * (20 Des 2026): LSD spektral rata-rata 1158 lawan 1262 mesin
 * vocoder v1.0.37, pita 2-6 kHz nada +3 0,88x lawan 0,59x
 * ground truth, stereo tidak mengembara, RMS disamakan di
 * pemanggil. Satu mesin untuk pratinjau aliran dan ekspor
 * luring supaya karakternya sama persis. */
final class MesinWsola {
    private MesinWsola() {}

    /** Ukuran butir per pita menurut fs (rendah, utama). */
    static int butirPita(int fs, int pita) {
        double skala = fs / 44100.0;
        int dasar = pita == 0 ? 2048 : 1280;
        int w = (int) Math.round(dasar * skala);
        return Math.max(256, Math.min(8192, w));
    }

    /** Regang luring dua pita: durasi keluar = masuk * R. */
    static float[] regang(float[] in, int fs, double R) {
        if (in.length == 0) return new float[0];
        R = MesinKolomSaklar.jepitAman(R, 0.05, 20.0, 1.0);
        if (R == 1.0) return in.clone();
        float[][] pita = MesinNadaTempoPita.pisahLuring(in, fs);
        float[] hasil = null;
        for (int b = 0; b < 2; b++) {
            float[] r = regangSatu(pita[b], R, butirPita(fs, b));
            if (hasil == null) hasil = r;
            else {
                int n = Math.min(hasil.length, r.length);
                for (int i = 0; i < n; i++) hasil[i] += r[i];
            }
        }
        return hasil;
    }

    /** WSOLA satu sinyal stereo interleaved: badan butir
     * disalin utuh apa adanya, hanya daerah tumpang seperempat
     * butir yang di-crossfade raised-cosine. Jendela Hann
     * seluruh butir (cara lama prototipe pertama) mengoles
     * semua sampel; salin utuh menjaga serangan dan desis
     * persis asli. */
    static float[] regangSatu(float[] in, double R, int win) {
        int frames = in.length / 2;
        int ov = win / 2, syn = win - ov, tol = win / 4;
        double ana = syn / R;
        int outFrames = (int) Math.round(frames * R);
        float[] hasil = new float[outFrames * 2];
        double pos = 0;
        int opos = 0;
        long prevEnd = -1;
        boolean pertama = true;
        while (opos < outFrames) {
            long c = Math.round(pos);
            if (c + win + tol >= frames) break;
            if (prevEnd >= 0)
                c = cariMirip(in, frames, prevEnd, c, syn, tol);
            for (int i = 0; i < win && opos + i < outFrames; i++) {
                long s = c + i;
                float l = s >= 0 && s < frames ? in[(int) s * 2] : 0;
                float r = s >= 0 && s < frames
                        ? in[(int) s * 2 + 1] : 0;
                if (!pertama && i < ov) {
                    double a = 0.5 - 0.5 * Math.cos(
                            Math.PI * i / ov);
                    hasil[(opos + i) * 2] = (float) (
                            hasil[(opos + i) * 2] * (1 - a) + l * a);
                    hasil[(opos + i) * 2 + 1] = (float) (
                            hasil[(opos + i) * 2 + 1] * (1 - a)
                            + r * a);
                } else {
                    hasil[(opos + i) * 2] = l;
                    hasil[(opos + i) * 2 + 1] = r;
                }
            }
            pertama = false;
            prevEnd = c + syn;
            pos += ana;
            opos += syn;
        }
        return hasil;
    }

    static double[] jendela(int win) {
        double[] w = new double[win];
        for (int i = 0; i < win; i++)
            w[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / win);
        return w;
    }

    /** Cari awal butir di sekitar target yang kelanjutannya
     * paling mirip kelanjutan alami butir sebelumnya (korelasi
     * ternormalisasi mono tengah, kasar langkah 4 lalu halus).
     * Satu pilihan untuk kedua kanal: stereo tidak mengembara. */
    static long cariMirip(float[] in, int frames, long prevEnd,
                          long target, int syn, int tol) {
        long lo = Math.max(0, target - tol);
        long hi = Math.min(frames - syn - 1L, target + tol);
        if (hi <= lo || prevEnd + syn >= frames) return target;
        long best = target;
        double bestV = -1e18;
        for (long cand = lo; cand <= hi; cand += 4) {
            double v = korelasi(in, prevEnd, cand, syn);
            if (v > bestV) { bestV = v; best = cand; }
        }
        for (long cand = Math.max(lo, best - 4);
             cand <= Math.min(hi, best + 4); cand++) {
            double v = korelasi(in, prevEnd, cand, syn);
            if (v > bestV) { bestV = v; best = cand; }
        }
        return best;
    }

    private static double korelasi(float[] in, long a, long b, int syn) {
        double dot = 0, ea = 0, eb = 0;
        for (int i = 0; i < syn; i += 2) {
            double x = (in[(int) (a + i) * 2]
                    + in[(int) (a + i) * 2 + 1]) * 0.5;
            double y = (in[(int) (b + i) * 2]
                    + in[(int) (b + i) * 2 + 1]) * 0.5;
            dot += x * y; ea += x * x; eb += y * y;
        }
        return dot / (Math.sqrt(ea * eb) + 1e-12);
    }
}
