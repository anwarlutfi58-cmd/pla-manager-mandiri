package com.pla.manajermandiri.mesin;

/** Nada dan tempo: phase vocoder STFT, formant, pitch/tempo satu lintasan.
 * Ubah nada/tempo hanya di berkas ini. */
/** Berkas ini hanya nama publik MesinNadaTempo dan pintu nada/tempo;
 * isi mesin terpisah per bagian: MesinNadaTempoFormant,
 * MesinNadaTempoVocoder. Perbaikan satu bagian cukup membuka
 * berkas bagiannya saja. */
public final class MesinNadaTempo extends MesinNadaTempoVocoder {
    private MesinNadaTempo() {}
    /** Geser nada menurut faktor (1,5 chipmunk / 0,8 deep persis lama:
     *  formant IKUT bergeser, rubberband formant=shifted). */
    public static float[] pitchFaktor(float[] in, int fs, double faktor) {
        double aman = MesinKolomSaklar.jepitAman(faktor, 0.25, 4.0, 1.0);
        if (aman == 1.0) return in.clone();
        double f = aman;
        return pitchMode(in, fs, 12 * Math.log(f) / Math.log(2), false);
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
    //    tinggi + lonjakan energi): magnitudo tidak diinterpolasi
    //    menyeberangi transient, reset fase terkoreksi jarak
    //    bingkai (reset mentah menimbulkan hilang-timbul) dan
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
     *  (editor memakai -5..5: kolom 0-200 normal 100, 20 poin = 1
     *  semitone, posisi 120 = +1 semitone). */
    public static float[] pitch(float[] in, int fs, double semitone) {
        return pitchMode(in, fs, semitone, true);
    }

    static float[] pitchMode(float[] in, int fs, double semitone,
                             boolean formantDipertahankan) {
        double semi = MesinKolomSaklar.jepitAman(semitone, -12, 12, 0);
        if (semi == 0 || in.length == 0) return in.clone();
        double f = Math.pow(2, semi / 12.0);
        float[] regang = regangFase(in, fs, f, formantDipertahankan ? f : 1.0);
        float[] out = MesinResample.resampleLangkah(regang, f, in.length / 2);
        samakanLevel(in, out);
        return out;
    }

    /** Nada dan tempo SEKALIGUS satu lintasan: semitone -12..12,
     *  tempoFaktor 0,5 = separuh kecepatan (durasi 2x), 1,5 = 1,5x. */
    public static float[] nadaTempo(float[] in, int fs, double semitone,
                                    double tempoFaktor) {
        // NaN dari kolom tidak sah tidak boleh jadi hasil kosong:
        // nada NaN = 0 semitone, tempo NaN = 1,00x (suara asli).
        double semi = MesinKolomSaklar.jepitAman(semitone, -12, 12, 0);
        double tempo = MesinKolomSaklar.jepitAman(tempoFaktor, 0.2, 4.0, 1.0);
        if (in.length == 0 || (semi == 0 && tempo == 1.0)) return in.clone();
        if (semi == 0) {
            float[] out = regangFase(in, fs, 1.0 / tempo, 1.0);
            samakanLevel(in, out);
            return out;
        }
        double f = Math.pow(2, semi / 12.0);
        float[] regang = regangFase(in, fs, f / tempo, f);
        float[] out = MesinResample.resampleLangkah(regang, f,
                (int) Math.round(in.length / 2 / tempo));
        samakanLevel(in, out);
        return out;
    }

    /** Tempo tanpa mengubah nada: persen 50 = separuh kecepatan
     *  (durasi 2x), 100 = asli persis, 150 = 1,5x (durasi 0,67x). */
    public static float[] tempo(float[] in, int fs, double persen) {
        double p = MesinKolomSaklar.jepitAman(persen, 20, 400, 100);
        if (p == 100 || in.length == 0) return in.clone();
        float[] out = regangFase(in, fs, 100.0 / p, 1.0);
        samakanLevel(in, out);
        return out;
    }

    /** Level hasil PERSIS seperti asli: RMS keluaran disamakan
     *  dengan RMS masukan (gain bersama kedua kanal, stereo
     *  tidak bergeser), puncak tidak pernah melebihi puncak
     *  masukan (jenuh halus tanh hanya di atas 0,9x langit,
     *  gain dihitung ulang sampai RMS ketemu, maks 4 putaran).
     *  Mesin intinya cara kerja v1.0.30 yang Bos nilai bagus
     *  (phase vocoder 4096/512 + identity phase locking +
     *  transient crisp + formant dipertahankan) ditambah
     *  perbaikan stereo v1.0.32 (fase tengah bersama + rasio
     *  L/R dipulihkan); mesin butir WSOLA v1.0.38 yang deret
     *  seperti kaset dibuang. */
    static void samakanLevel(float[] in, float[] out) {
        double rmsIn = rms(in), langit = puncak(in);
        if (rmsIn <= 0 || langit <= 0 || out.length == 0) return;
        for (int putaran = 0; putaran < 4; putaran++) {
            double rmsOut = rms(out);
            if (rmsOut <= 0) return;
            double gain = rmsIn / rmsOut;
            if (Math.abs(gain - 1) < 0.001 && puncak(out) <= langit)
                return;
            gain = Math.max(0.25, Math.min(4.0, gain));
            for (int i = 0; i < out.length; i++) out[i] *= gain;
            if (puncak(out) > langit) {
                double lutut = 0.9 * langit, lebar = 0.1 * langit;
                for (int i = 0; i < out.length; i++) {
                    double x = out[i], ax = Math.abs(x);
                    if (ax > lutut)
                        out[i] = (float) (Math.signum(x) * (lutut
                                + lebar * Math.tanh((ax - lutut) / lebar)));
                }
            }
        }
    }
}
