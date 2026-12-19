package com.pla.manajermandiri.mesin;

/** Bagian formant MesinNadaTempo: bingkai analisis STFT dan gain
 * warp amplop formant. Ubah formant hanya di berkas ini.
 * Kelas induk MesinNadaTempo, bukan kelas tersendiri. */
abstract class MesinNadaTempoFormant extends MesinAudioDasar {
    /** Satu bingkai analisis STFT stereo. */
    static final class BingkaiAnalisis {
        final double[][] mag, fase; // [kanal][bin]
        // Spektrum kompleks tengah (L+R) disimpan saat analisis:
        // fase tengah tinggal atan2, tanpa cos/sin ulang per bin
        // tiap bingkai sintesis (dulu 4 trigonometri per bin per
        // panggilan faseTengah, dipanggil berkali-kali).
        final double[] midRe, midIm, faseMid;
        /** Gain pemulih energi koherensi per bin (Detektor). */
        final double[] gainKoh;
        boolean transien;
        BingkaiAnalisis(int bins) {
            mag = new double[2][bins];
            fase = new double[2][bins];
            midRe = new double[bins];
            midIm = new double[bins];
            faseMid = new double[bins];
            gainKoh = new double[bins];
            java.util.Arrays.fill(gainKoh, 1.0);
        }
    }

    /** Fase gabungan tengah (L+R) satu bin: acuan putaran fase
     *  bersama kedua kanal. Fase puncak TIDAK dimajukan per kanal
     *  sendiri-sendiri: beda fase antar kanal yang melayang
     *  membuat posisi stereo terbolak-balik kiri-tengah-kanan
     *  sekilas seperti 3D. Satu putaran bersama + beda fase asli
     *  tiap kanal dipertahankan = kiri tetap kiri, kanan tetap
     *  kanan, tengah tetap tengah. */
    static double faseTengah(BingkaiAnalisis b, int bin) {
        return b.faseMid[bin];
    }

    static double bungkusFase(double d) {
        return d - 2 * Math.PI * Math.round(d / (2 * Math.PI));
    }

    // Trigonometri cepat buatan sendiri untuk jalur panas vocoder
    // (ratusan ribu bin-bingkai per detik; Math.cos/sin/atan2
    // membuat pratinjau multi-pita tidak real time di HP kecil).
    // Tabel sinus 16384 + interpolasi lurus: galat < 1e-7.
    private static final int TABEL = 16384;
    private static final double[] TABEL_SIN = new double[TABEL + 1];
    static {
        for (int i = 0; i <= TABEL; i++)
            TABEL_SIN[i] = Math.sin(2 * Math.PI * i / TABEL);
    }
    static double sinCepat(double x) {
        double p = x / (2 * Math.PI);
        p -= Math.floor(p);
        double idx = p * TABEL;
        int i = Math.min(TABEL - 1, (int) idx);
        double t = idx - i;
        return TABEL_SIN[i] * (1 - t) + TABEL_SIN[i + 1] * t;
    }
    static double cosCepat(double x) {
        return sinCepat(x + Math.PI / 2);
    }
    /** atan2 aproksimasi polinom (galat < 1e-4 rad, cukup fase). */
    static double atan2Cepat(double y, double x) {
        if (x == 0) return y > 0 ? Math.PI / 2 : y < 0 ? -Math.PI / 2 : 0;
        double a = Math.abs(y), b = Math.abs(x);
        double t = Math.min(a, b) / Math.max(a, b);
        double t2 = t * t;
        double r = t * (0.9998660 + t2 * (-0.3302995 + t2
                * (0.1801410 + t2 * (-0.0851330 + t2 * 0.0208351))));
        if (a > b) r = Math.PI / 2 - r;
        if (x < 0) r = Math.PI - r;
        return y < 0 ? -r : r;
    }

    /** Gain warp amplop formant dari magnitudo tengah satu bingkai.
     *  Amplop = cepstrum ter-lifter (log magnitudo disampel tiap 2 bin,
     *  FFT separuh ukuran). Gain bin b = amplop(f*b)/amplop(b) supaya
     *  sesudah resample nada amplop kembali ke tempat aslinya; gain
     *  dinormalkan energinya agar level bingkai tidak berubah. */
    /** Penyangga gain formant dipakai ulang antar bingkai: dulu
     *  tiap bingkai mengalokasi gain+re+im baru (sampah GC di HP
     *  kecil, ekspor lagu panjang melambat). Gain yang dikembalikan
     *  milik penyangga; pemanggil menyalinnya saat reset. */
    static final class PenyanggaFormant {
        double[] re, im, gain;
        int hitung;
        double faktorTerakhir = -1;
    }

    static double[] gainAmplopFormant(double[] mid, int fs, int n,
                                      double faktorFormant,
                                      PenyanggaFormant buf) {
        int bins = mid.length;
        if (buf.gain == null || buf.gain.length != bins)
            buf.gain = new double[bins];
        // Amplop formant berubah lambat: hitung ulang tiap 4
        // bingkai saja, pemanggil tetap menghaluskan gain tiap
        // bingkai menuju target ini (hemat CPU pratinjau).
        if (buf.faktorTerakhir == faktorFormant
                && (buf.hitung++ % 4) != 0)
            return buf.gain;
        buf.faktorTerakhir = faktorFormant;
        double[] gain = buf.gain;
        java.util.Arrays.fill(gain, 1.0);
        double maks = 0;
        for (double v : mid) maks = Math.max(maks, v);
        if (maks <= 1e-12) return gain;
        int nc = n / 2;                 // ukuran FFT cepstrum
        int setengah = nc / 2;          // bin log terakhir (Nyquist)
        if (buf.re == null || buf.re.length != nc) {
            buf.re = new double[nc];
            buf.im = new double[nc];
        }
        double[] re = buf.re, im = buf.im;
        java.util.Arrays.fill(re, 0);
        java.util.Arrays.fill(im, 0);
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
            // Warp amplop 0,75: gain env(f*b)/env(b) dipangkatkan
            // 0,75. Warp penuh (1,0) mengembalikan formant vokal
            // persis tetapi memotong/menonjolkan instrumen pengiring
            // yang amplopnya tidak ikut formant (lagu nada +2 pita
            // 1-2 kHz -2,4 dB, nada -2 +3,6 dB lawan ground truth);
            // 0,75 menyeimbangkan vokal natural dan karakter lagu
            // utuh (LSD lagu membaik dua arah, galat harmonik vokal
            // hampir sama). Jepit 0,55-1,9 mencegah takik/tonjolan
            // tajam dari amplop cepstral yang curam.
            double g = Math.exp(0.75 * (envS - envB));
            g = Math.max(0.55, Math.min(1.9, g));
            double frek = (double) b * fs / n;
            // Formant adalah resonansi saluran suara (<~3 kHz).
            // Di atas itu warp amplop hanya membunuh detail tinggi
            // (desis/simbal hilang; terukur nada 9 kHz pitch +5
            // lenyap total dengan taper lama 12 kHz). Warp penuh
            // <=3,2 kHz, memudar habis di 6 kHz; di atasnya gain
            // = 1 persis, HF bergeser utuh bersama nada.
            double taper = 1;
            if (frek > 3200) taper = Math.max(0, 1 - (frek - 3200) / 2800);
            // Di bawah ~250 Hz tidak ada formant vokal; warp di
            // sana hanya memotong fundamental bass (terukur
            // 55 Hz pitch -5: fundamental tinggal 0,65x).
            if (frek < 250) taper = Math.max(0, (frek - 80) / 170);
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
}
