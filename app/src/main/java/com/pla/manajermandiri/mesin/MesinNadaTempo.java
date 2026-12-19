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
    //  - jendela Hann 4096 @44,1 kHz, tumpang tindih 75% (hop 1024,
    //    separuh bingkai = jauh lebih cepat);
    //  - identity phase locking per wilayah puncak (Laroche/Dolson)
    //    + relock lembut fase puncak ke fase analisis asli dan
    //    deviasi fase terinterpolasi: hubungan fase antar harmonik
    //    tetap seperti suara asli, vokal satu jernih tidak bergema
    //    gua/berganda, tidak ada phasiness/echo periodik;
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
     *  (editor memakai -5..5: slider 0-100 tengah 50, 10 poin = 1
     *  semitone, posisi 60 = +1 semitone). */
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
        jagaPuncak(in, out);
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
            jagaPuncak(in, out);
            return out;
        }
        double f = Math.pow(2, semi / 12.0);
        float[] regang = regangFase(in, fs, f / tempo, f);
        float[] out = MesinResample.resampleLangkah(regang, f,
                (int) Math.round(in.length / 2 / tempo));
        jagaPuncak(in, out);
        return out;
    }

    /** Tempo tanpa mengubah nada: persen 50 = separuh kecepatan
     *  (durasi 2x), 100 = asli persis, 150 = 1,5x (durasi 0,67x). */
    public static float[] tempo(float[] in, int fs, double persen) {
        double p = MesinKolomSaklar.jepitAman(persen, 20, 400, 100);
        if (p == 100 || in.length == 0) return in.clone();
        float[] out = regangFase(in, fs, 100.0 / p, 1.0);
        jagaPuncak(in, out);
        return out;
    }

    /** Puncak keluaran tidak boleh melebihi puncak masukan, TAPI
     *  tanpa menurunkan SELURUH sinyal (cara lama: satu puncak
     *  rekonstruksi 1,4x membuat seluruh lagu turun 3 dB lebih =
     *  bunyi loyo/hilang yang dilaporkan Bos; terukur RMS harmonik
     *  tempo 0,5x tinggal 0,68x). Limiter gain cepat juga bukan
     *  jawaban: gain yang berdenyut mengikuti tiap puncak
     *  menimbulkan sideband (artefak stereo terukur -38 dB).
     *  Sekarang jenuh halus (soft-knee) buatan sendiri hanya di
     *  atas 0,9x langit: di bawah itu sampel persis apa adanya,
     *  di atasnya melengkung tanh menuju langit sebagai asimtot,
     *  jadi puncak akhir selalu < langit, RMS utuh, dan distorsi
     *  hanya harmonik dari puncak yang memang melewati langit. */
    static void jagaPuncak(float[] in, float[] out) {
        double langit = puncak(in);
        if (langit <= 0 || puncak(out) <= langit) return;
        double lutut = 0.9 * langit, lebar = 0.1 * langit;
        for (int i = 0; i < out.length; i++) {
            double x = out[i], ax = Math.abs(x);
            if (ax > lutut)
                out[i] = (float) (Math.signum(x) * (lutut
                        + lebar * Math.tanh((ax - lutut) / lebar)));
        }
    }
}
