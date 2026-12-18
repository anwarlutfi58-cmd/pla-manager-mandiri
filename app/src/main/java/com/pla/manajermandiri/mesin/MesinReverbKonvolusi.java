package com.pla.manajermandiri.mesin;

/**
 * Reverb konvolusi mandiri (nol pustaka), spec lama yang sama dengan
 * gema ruangan: ekor detik, predelay ms, lowpass ekor Hz, bobot basah.
 *
 * <p>Respons impuls (IR) dibuat sendiri: derau putih stereo
 * deterministik (xorshift64*, benih tetap berbeda per kanal sehingga
 * kiri/kanan tidak berkorelasi dan hasil selalu sama tiap jalan),
 * disaring highpass 100 Hz + lowpass {@code lpHz}, lalu diberi selubung
 * meluruh eksponensial sepanjang {@code ekorDetik} mencapai -60 dB di
 * ujung ekor (RT60 = ekorDetik). Energi tiap kanal IR dinormalisasi
 * (jumlah kuadrat = 1) sesudah penyaringan, jadi level basah sinyal
 * stasioner kira-kira sama dengan level sumbernya berapa pun panjang
 * ekor/frekuensi potongnya; {@code basah} yang mengatur campuran.
 *
 * <p>Jalur basah: sumber dibatasi pita 220-7200 Hz seperti tahap lama,
 * digeser predelay, lalu dikonvolusi dengan IR per kanal. Campuran
 * akhir kering 1,0 + basah x hasil konvolusi, ditutup limiter langit
 * 0,95 (penahan puncak lookahead MesinDinamika). Panjang keluaran sama
 * persis dengan masukan; ekor yang melewati ujung berkas terpotong.
 *
 * <p>Konvolusi FFT overlap-add terpartisi seragam (uniform partitioned
 * convolution): IR dipotong partisi sebesar blok B, spektrum blok
 * masukan disimpan di garis tunda frekuensi (FDL), tiap blok keluaran
 * adalah jumlah perkalian spektrum masukan tertunda dengan spektrum
 * partisi IR. Ukuran FFT hanya 2B (B dipilih agar jumlah partisi
 * sekitar 8-16), jadi lagu panjang tidak membayar FFT sebesar
 * blok+seluruh IR dan memori tetap kecil. Hanya separuh spektrum
 * (bin 0..N/2) yang dikalikan karena sinyal nyata Hermitian.
 *
 * <p>PCM float stereo interleaved, sama seperti mesin audio lain.
 */
public final class MesinReverbKonvolusi extends MesinAudioDasar {
    private MesinReverbKonvolusi() {}

    /** Langit limiter akhir campuran. */
    static final double LANGIT = 0.95;

    /**
     * Gema konvolusi.
     *
     * @param in         PCM stereo interleaved
     * @param fs         laju sampel Hz
     * @param ekorDetik  panjang ekor IR detik (RT60); &lt;= 0 = tidak bekerja
     * @param predelayMs jeda sebelum jalur basah mulai, ms
     * @param lpHz       lowpass IR Hz
     * @param basah      bobot jalur basah; &lt;= 0 = keluaran identik masukan
     * @return PCM stereo interleaved sepanjang masukan
     */
    public static float[] gemaKonvolusi(float[] in, int fs, double ekorDetik,
                                        int predelayMs, double lpHz, double basah) {
        if (in.length < 2 || fs <= 0 || ekorDetik <= 0 || basah <= 0)
            return in.clone();
        int frames = in.length / 2;
        int pre = Math.max(0, (int) Math.round(predelayMs * (double) fs / 1000.0));
        int irLen = Math.max(1, (int) Math.round(ekorDetik * fs));

        float[] ir = buatIr(fs, irLen, lpHz);
        // Pita basah dibatasi 220-7200 Hz seperti tahap lama.
        float[] sumber = MesinEqCrossover.bandpass(in, fs, 220, 7200);
        float[] basahOut = konvolusiTerpartisi(sumber, frames, pre, ir, irLen);

        float[] out = new float[in.length];
        for (int i = 0; i < frames * 2; i++)
            out[i] = (float) (in[i] + basah * basahOut[i]);
        if (in.length % 2 == 1) out[in.length - 1] = in[in.length - 1];
        return MesinDinamika.limiterLangit(out, LANGIT, 5, 50);
    }

    /**
     * IR stereo interleaved: derau putih deterministik per kanal,
     * highpass 100 Hz, lowpass lpHz, selubung eksponensial -60 dB di
     * ujung, energi per kanal dinormalisasi ke 1.
     */
    private static float[] buatIr(int fs, int irLen, double lpHz) {
        float[] ir = new float[irLen * 2];
        long[] benih = {0x9E3779B97F4A7C15L, 0xC2B2AE3D27D4EB4FL};
        for (int kanal = 0; kanal < 2; kanal++) {
            long s = benih[kanal];
            for (int i = 0; i < irLen; i++) {
                // xorshift64*: derau putih seragam -1..1, deterministik.
                s ^= s >>> 12;
                s ^= s << 25;
                s ^= s >>> 27;
                long r = s * 0x2545F4914F6CDD1DL;
                ir[i * 2 + kanal] = (float) ((r >>> 11)
                        * (1.0 / 9007199254740992.0) * 2.0 - 1.0);
            }
        }
        ir = MesinEqCrossover.highPassFrek(ir, fs, 100);
        double lp = Math.max(40, Math.min(lpHz, fs * 0.49));
        ir = MesinEqCrossover.lowPassFrek(ir, fs, lp);
        // Selubung sesudah saring: peluruhan tepat eksponensial dan
        // ekor benar-benar habis di irLen. ln(1000) = -60 dB di ujung.
        for (int i = 0; i < irLen; i++) {
            double selubung = Math.exp(-6.907755278982137 * i / irLen);
            ir[i * 2] = (float) (ir[i * 2] * selubung);
            ir[i * 2 + 1] = (float) (ir[i * 2 + 1] * selubung);
        }
        for (int kanal = 0; kanal < 2; kanal++) {
            double energi = 0;
            for (int i = 0; i < irLen; i++) {
                double v = ir[i * 2 + kanal];
                energi += v * v;
            }
            if (energi > 0) {
                double g = 1.0 / Math.sqrt(energi);
                for (int i = 0; i < irLen; i++)
                    ir[i * 2 + kanal] = (float) (ir[i * 2 + kanal] * g);
            }
        }
        return ir;
    }

    /**
     * Konvolusi stereo sumber (digeser predelay) dengan IR stereo,
     * FFT overlap-add terpartisi seragam. Keluaran sepanjang frames;
     * sisa ekor sesudah frames dibuang.
     */
    private static float[] konvolusiTerpartisi(float[] sumber, int frames,
                                               int pre, float[] ir, int irLen) {
        // Blok dipilih agar partisi sekitar 8-16: FFT tetap 2B kecil
        // walau ekor panjang, perkalian spektrum per blok terbatas.
        int blok = 1024;
        while (blok < 32768 && blok * 8 < irLen) blok <<= 1;
        int n = blok * 2;
        int setengah = n / 2 + 1;
        int partisi = (irLen + blok - 1) / blok;

        // Spektrum partisi IR per kanal, separuh spektrum saja.
        double[][][] hRe = new double[2][partisi][setengah];
        double[][][] hIm = new double[2][partisi][setengah];
        double[] re = new double[n], im = new double[n];
        for (int kanal = 0; kanal < 2; kanal++) {
            for (int p = 0; p < partisi; p++) {
                java.util.Arrays.fill(re, 0);
                java.util.Arrays.fill(im, 0);
                int mulai = p * blok;
                int akhir = Math.min(irLen, mulai + blok);
                for (int i = mulai; i < akhir; i++)
                    re[i - mulai] = ir[i * 2 + kanal];
                fft(re, im, false);
                System.arraycopy(re, 0, hRe[kanal][p], 0, setengah);
                System.arraycopy(im, 0, hIm[kanal][p], 0, setengah);
            }
        }

        // Garis tunda frekuensi: spektrum blok masukan terakhir per kanal.
        double[][][] fdlRe = new double[2][partisi][setengah];
        double[][][] fdlIm = new double[2][partisi][setengah];
        double[][] sisa = new double[2][blok]; // tumpang-tindih overlap-add
        double[] yRe = new double[n], yIm = new double[n];
        float[] out = new float[frames * 2];
        int kepala = 0;
        for (int awal = 0; awal < frames; awal += blok) {
            for (int kanal = 0; kanal < 2; kanal++) {
                java.util.Arrays.fill(re, 0);
                java.util.Arrays.fill(im, 0);
                for (int j = 0; j < blok; j++) {
                    int idx = awal + j - pre;
                    if (idx >= 0 && idx < frames)
                        re[j] = sumber[idx * 2 + kanal];
                }
                fft(re, im, false);
                System.arraycopy(re, 0, fdlRe[kanal][kepala], 0, setengah);
                System.arraycopy(im, 0, fdlIm[kanal][kepala], 0, setengah);

                java.util.Arrays.fill(yRe, 0);
                java.util.Arrays.fill(yIm, 0);
                for (int p = 0; p < partisi; p++) {
                    int slot = kepala - p;
                    if (slot < 0) slot += partisi;
                    double[] xRe = fdlRe[kanal][slot], xIm = fdlIm[kanal][slot];
                    double[] pRe = hRe[kanal][p], pIm = hIm[kanal][p];
                    for (int k = 0; k < setengah; k++) {
                        yRe[k] += xRe[k] * pRe[k] - xIm[k] * pIm[k];
                        yIm[k] += xRe[k] * pIm[k] + xIm[k] * pRe[k];
                    }
                }
                // Cerminkan separuh spektrum (Hermitian) untuk IFFT.
                for (int k = 1; k < n / 2; k++) {
                    yRe[n - k] = yRe[k];
                    yIm[n - k] = -yIm[k];
                }
                fft(yRe, yIm, true);
                for (int j = 0; j < blok; j++) {
                    int pos = awal + j;
                    if (pos < frames)
                        out[pos * 2 + kanal] = (float) (yRe[j] + sisa[kanal][j]);
                    sisa[kanal][j] = yRe[j + blok];
                }
            }
            kepala++;
            if (kepala == partisi) kepala = 0;
        }
        return out;
    }
}
