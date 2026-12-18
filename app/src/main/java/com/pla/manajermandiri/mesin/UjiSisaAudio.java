package com.pla.manajermandiri.mesin;

import java.util.Arrays;
import java.util.Locale;

/**
 * Uji mesin sisa audio: reverb konvolusi (MesinReverbKonvolusi) dan
 * loudness BS.1770 sungguhan (MesinLoudness). Dijalankan lokal:
 * javac berkas mesin yang perlu, lalu java ...mesin.UjiSisaAudio.
 * Keluar dengan kode 1 bila ada cek yang gagal; semua hasil angka
 * dicetak agar bisa diperiksa, bukan sekadar lulus/gagal.
 */
public final class UjiSisaAudio {
    private UjiSisaAudio() {}

    private static int gagal = 0;

    private static void cek(boolean syarat, String pesan) {
        System.out.println((syarat ? "LULUS  " : "GAGAL  ") + pesan);
        if (!syarat) gagal++;
    }

    private static String f(double v) {
        return String.format(Locale.US, "%.4f", v);
    }

    /** RMS kedua kanal pada jendela [mulaiDetik, akhirDetik). */
    private static double rmsJendela(float[] in, int fs,
                                     double mulaiDetik, double akhirDetik) {
        int mulai = (int) (mulaiDetik * fs), akhir = (int) (akhirDetik * fs);
        double jumlah = 0;
        for (int i = mulai; i < akhir; i++)
            jumlah += (double) in[i * 2] * in[i * 2]
                    + (double) in[i * 2 + 1] * in[i * 2 + 1];
        return Math.sqrt(jumlah / Math.max(1, (akhir - mulai) * 2));
    }

    private static float[] nada(int fs, double detik, double hz, double amp) {
        int frames = (int) (detik * fs);
        float[] out = new float[frames * 2];
        for (int i = 0; i < frames; i++) {
            float v = (float) (amp * Math.sin(2 * Math.PI * hz * i / fs));
            out[i * 2] = v;
            out[i * 2 + 1] = v;
        }
        return out;
    }

    public static void main(String[] args) {
        ujiReverbImpuls();
        ujiReverbLain();
        ujiLoudness();
        System.out.println(gagal == 0 ? "SEMUA LULUS" : gagal + " CEK GAGAL");
        if (gagal > 0) System.exit(1);
    }

    /** Impuls: ekor terukur meluruh, predelay senyap, ekor habis. */
    private static void ujiReverbImpuls() {
        int fs = 44100;
        float[] impuls = new float[fs * 4 * 2];
        impuls[0] = impuls[1] = 0.9f;
        float[] out = MesinReverbKonvolusi.gemaKonvolusi(
                impuls, fs, 2.0, 20, 6500, 1.0);
        cek(out.length == impuls.length,
                "reverb panjang sama masukan " + out.length);
        double[] rms = {
                rmsJendela(out, fs, 0.05, 0.5),
                rmsJendela(out, fs, 0.5, 1.0),
                rmsJendela(out, fs, 1.0, 1.5),
                rmsJendela(out, fs, 1.5, 2.0),
                rmsJendela(out, fs, 2.2, 3.0)};
        System.out.println("  RMS ekor impuls 0,05-0,5 / 0,5-1 / 1-1,5 / "
                + "1,5-2 / 2,2-3 dtk: " + f(rms[0]) + " " + f(rms[1]) + " "
                + f(rms[2]) + " " + f(rms[3]) + " " + f(rms[4]));
        cek(rms[0] > rms[1] && rms[1] > rms[2] && rms[2] > rms[3],
                "ekor impuls meluruh tiap jendela, rasio terakhir/awal "
                        + f(rms[3] / rms[0]));
        cek(rms[4] < rms[0] * 0.02,
                "sesudah ekor 2 dtk + predelay nyaris senyap, rasio "
                        + f(rms[4] / rms[0]));
        // Predelay 20 ms: sebelum itu hanya impuls kering di frame 0.
        int pre = (int) Math.round(20.0 * fs / 1000);
        double maksPre = 0;
        for (int i = 1; i < pre; i++)
            maksPre = Math.max(maksPre,
                    Math.max(Math.abs(out[i * 2]), Math.abs(out[i * 2 + 1])));
        cek(maksPre < 1e-12,
                "predelay 20 ms senyap (sisa FFT saja), maks " + maksPre);
        // Deterministik: panggilan sama, hasil sama persis.
        float[] lagi = MesinReverbKonvolusi.gemaKonvolusi(
                impuls, fs, 2.0, 20, 6500, 1.0);
        cek(Arrays.equals(out, lagi), "reverb deterministik dua panggilan");
        // Stereo tidak berkorelasi penuh (IR kiri/kanan berbeda).
        double sl = 0, sr = 0, slr = 0;
        for (int i = fs / 10; i < fs; i++) {
            sl += (double) out[i * 2] * out[i * 2];
            sr += (double) out[i * 2 + 1] * out[i * 2 + 1];
            slr += (double) out[i * 2] * out[i * 2 + 1];
        }
        double korelasi = slr / Math.sqrt(Math.max(1e-12, sl * sr));
        cek(Math.abs(korelasi) < 0.5,
                "ekor stereo tidak mono, korelasi L/R " + f(korelasi));
    }

    /** Basah nol identik, limiter 0,95, dan kecepatan lagu panjang. */
    private static void ujiReverbLain() {
        int fs = 44100;
        float[] keras = nada(fs, 2, 440, 0.99);
        float[] nol = MesinReverbKonvolusi.gemaKonvolusi(
                keras, fs, 1.6, 20, 6500, 0);
        cek(Arrays.equals(keras, nol), "basah=0 identik persis masukan");

        float[] penuh = nada(fs, 2, 440, 1.0);
        float[] terbatas = MesinReverbKonvolusi.gemaKonvolusi(
                penuh, fs, 1.6, 20, 6500, 0.5);
        double puncak = MesinAudioDasar.puncak(terbatas);
        cek(puncak <= 0.95 + 1e-6 && puncak > 0.90,
                "limiter langit 0,95 bekerja, puncak " + f(puncak));

        // 30 detik sinyal mirip lagu, ekor terpanjang spec lama 3,8 dtk.
        int frames = fs * 30;
        float[] lagu = new float[frames * 2];
        for (int i = 0; i < frames; i++) {
            double t = i / (double) fs;
            double v = 0.4 * Math.sin(2 * Math.PI * 220 * t)
                    + 0.25 * Math.sin(2 * Math.PI * 554 * t)
                    + 0.15 * Math.sin(2 * Math.PI * 1320 * t);
            lagu[i * 2] = (float) v;
            lagu[i * 2 + 1] = (float) (v * 0.9);
        }
        long mulai = System.nanoTime();
        float[] hasil = MesinReverbKonvolusi.gemaKonvolusi(
                lagu, fs, 3.8, 45, 5200, 0.40);
        long ms = (System.nanoTime() - mulai) / 1000000;
        System.out.println("  reverb 30 dtk ekor 3,8 dtk: " + ms
                + " ms, puncak " + f(MesinAudioDasar.puncak(hasil))
                + ", RMS kering " + f(MesinAudioDasar.rms(lagu))
                + " -> basah-campur " + f(MesinAudioDasar.rms(hasil)));
        cek(hasil.length == lagu.length && ms < 20000,
                "lagu 30 dtk selesai wajar (" + ms + " ms)");
    }

    /**
     * Loudness: nada 1 kHz amplitudo diketahui melawan hitungan
     * BS.1770 dari koefisien tabel 48 kHz yang diterbitkan (sumber
     * bebas dari rumus bilinear di MesinLoudness), hening -70,
     * LRA sinyal dua level.
     */
    private static void ujiLoudness() {
        int fs = 48000;
        double amp = 0.25;
        float[] nada1k = nada(fs, 5, 1000, amp);
        // |H_K(1 kHz)|^2 dari tabel BS.1770 48 kHz:
        // pre-filter b/a lalu RLB b/a, dievaluasi di z = e^(j 2 pi f/fs).
        double[][] tabel = {
                {1.53512485958697, -2.69169618940638, 1.19839281085285,
                        -1.69065929318241, 0.73248077421585},
                {1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621}};
        double w = 2 * Math.PI * 1000 / fs;
        double mag2 = 1;
        for (double[] c : tabel) {
            // Pembilang dan penyebut sebagai bilangan kompleks.
            double nr = c[0] + c[1] * Math.cos(w) + c[2] * Math.cos(2 * w);
            double ni = -c[1] * Math.sin(w) - c[2] * Math.sin(2 * w);
            double dr = 1 + c[3] * Math.cos(w) + c[4] * Math.cos(2 * w);
            double di = -c[3] * Math.sin(w) - c[4] * Math.sin(2 * w);
            mag2 *= (nr * nr + ni * ni) / (dr * dr + di * di);
        }
        // Stereo sama: energi blok = 2 kanal x amp^2/2 x |H|^2.
        double harap = -0.691 + 10 * Math.log10(amp * amp * mag2);
        double[] ukur = MesinLoudness.ukurLoudness(nada1k, fs);
        System.out.println("  nada 1 kHz amp 0,25 stereo 48 kHz: terukur "
                + f(ukur[0]) + " LUFS, hitungan BS.1770 " + f(harap)
                + ", selisih " + f(Math.abs(ukur[0] - harap)) + " LU"
                + ", LRA " + f(ukur[1]) + ", true peak " + f(ukur[2]));
        cek(Math.abs(ukur[0] - harap) < 0.3,
                "LUFS 1 kHz cocok hitungan BS.1770 dalam 0,3 LU");
        cek(Math.abs(ukur[2] - 20 * Math.log10(amp)) < 0.3,
                "true peak nada amp 0,25 sekitar "
                        + f(20 * Math.log10(amp)) + " dB, terukur " + f(ukur[2]));
        cek(ukur[1] < 1.0, "LRA nada tetap nyaris nol: " + f(ukur[1]));

        double[] hening = MesinLoudness.ukurLoudness(new float[fs * 2 * 2], fs);
        cek(hening[0] == -70 && hening[1] == 0 && hening[2] == -70,
                "hening penuh {-70, 0, -70}: {" + f(hening[0]) + ", "
                        + f(hening[1]) + ", " + f(hening[2]) + "}");

        // Dua level: 10 dtk keras amp 0,5 lalu 10 dtk pelan amp 0,05
        // (20 LU di bawahnya). LRA harus besar; LUFS terintegrasi
        // bergating relatif harus dekat level keras, bukan rata-rata.
        int fs2 = 44100;
        float[] dua = new float[fs2 * 20 * 2];
        for (int i = 0; i < fs2 * 20; i++) {
            double a = i < fs2 * 10 ? 0.5 : 0.05;
            float v = (float) (a * Math.sin(2 * Math.PI * 1000 * i / fs2));
            dua[i * 2] = v;
            dua[i * 2 + 1] = v;
        }
        double[] ukurDua = MesinLoudness.ukurLoudness(dua, fs2);
        System.out.println("  dua level 0,5/0,05: LUFS " + f(ukurDua[0])
                + ", LRA " + f(ukurDua[1]) + " LU, true peak "
                + f(ukurDua[2]));
        cek(ukurDua[1] > 5, "LRA dua level > 0 terukur " + f(ukurDua[1]));
        cek(ukurDua[0] > -7 && ukurDua[0] < -5,
                "LUFS bergating dekat level keras (sekitar -6): "
                        + f(ukurDua[0]));

        // Sinyal pendek < 400 ms tetap terukur, bukan -70.
        double[] pendek = MesinLoudness.ukurLoudness(nada(fs, 0.1, 1000, 0.25), fs);
        cek(pendek[0] > -20 && pendek[0] < 0,
                "sinyal 100 ms terukur " + f(pendek[0]) + " LUFS");
    }
}
