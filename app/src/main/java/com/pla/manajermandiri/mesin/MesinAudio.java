package com.pla.manajermandiri.mesin;

/** Mesin audio murni buatan sendiri. PCM float stereo interleaved.
 * Fasad tipis: isi tiap alat di MesinEqCrossover, MesinNadaTempo,
 * MesinResample, MesinDinamika, MesinLoudness, MesinEfekAudio,
 * MesinPotongGabung; fondasi bersama di MesinAudioDasar.
 * Panggilan lama MesinAudio.* diteruskan apa adanya. */
public final class MesinAudio extends MesinAudioDasar {
    private MesinAudio() {}
    /** Teruskan ke MesinResample. */
    public static float[] resample(float[] in, int fsDari, int fsKe) {
        return MesinResample.resample(in, fsDari, fsKe);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] lowPassFrek(float[] in, int fs, double f) {
        return MesinEqCrossover.lowPassFrek(in, fs, f);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] highPassFrek(float[] in, int fs, double f) {
        return MesinEqCrossover.highPassFrek(in, fs, f);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] notchFrek(float[] in, int fs, double f, double lebarHz) {
        return MesinEqCrossover.notchFrek(in, fs, f, lebarHz);
    }

    /** Sama persis dengan MesinEqCrossover.EQ16_FREK (rujukan yang sama). */
    public static final double[] EQ16_FREK = MesinEqCrossover.EQ16_FREK;

    /** Sama persis dengan MesinEqCrossover.EQ16_Q (rujukan yang sama). */
    public static final double[] EQ16_Q = MesinEqCrossover.EQ16_Q;

    /** Teruskan ke MesinEqCrossover. */
    public static float[] equalizer16(float[] in, int fs, double[] db16) {
        return MesinEqCrossover.equalizer16(in, fs, db16);
    }

    /** Sama persis dengan MesinEqCrossover.XO_RENTANG (rujukan yang sama). */
    public static final double[][] XO_RENTANG = MesinEqCrossover.XO_RENTANG;

    /** Sama persis dengan MesinEqCrossover.XO_EDITOR_RENTANG (rujukan yang sama). */
    public static final double[][] XO_EDITOR_RENTANG = MesinEqCrossover.XO_EDITOR_RENTANG;

    /** Teruskan ke MesinEqCrossover. */
    public static double xoFrekuensi(int way, double persen) {
        return MesinEqCrossover.xoFrekuensi(way, persen);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static int xoHzEditor(int way, double persen) {
        return MesinEqCrossover.xoHzEditor(way, persen);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] crossoverEditor(float[] in, int fs,
                                          double[] frekPersen, double[] volPersen) {
        return MesinEqCrossover.crossoverEditor(in, fs, frekPersen, volPersen);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] crossover(float[] in, int fs,
                                    double[] frekPersen, double[] volPersen) {
        return MesinEqCrossover.crossover(in, fs, frekPersen, volPersen);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] masteringPersen(float[] in, int fs, double persen) {
        return MesinDinamika.masteringPersen(in, fs, persen);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] limiterPersen(float[] in, double persen) {
        return MesinDinamika.limiterPersen(in, persen);
    }

    /** Sama persis dengan MesinDinamika.LANGIT_AMAN (rujukan yang sama). */
    public static final double LANGIT_AMAN = MesinDinamika.LANGIT_AMAN;

    /** Teruskan ke MesinDinamika. */
    public static float[] penahanPuncak(float[] in, double langit) {
        return MesinDinamika.penahanPuncak(in, langit);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] jagaLevel(float[] hasil, double puncakAcuan,
                                    double rmsAcuan) {
        return MesinDinamika.jagaLevel(hasil, puncakAcuan, rmsAcuan);
    }

    /** Teruskan ke MesinDinamika. */
    public static int hitungJenuh(float[] in) {
        return MesinDinamika.hitungJenuh(in);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] limiterLangit(float[] in, double langit,
                                        double attackMs, double releaseMs) {
        return MesinDinamika.limiterLangit(in, langit, attackMs, releaseMs);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] kompresorAmbang(float[] in, int fs, double ambang,
                                          double rasio, double attackMs, double releaseMs) {
        return MesinDinamika.kompresorAmbang(in, fs, ambang, rasio, attackMs, releaseMs);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] gerbangAmbang(float[] in, int fs, double ambang,
                                        double rasio, double attackMs, double releaseMs) {
        return MesinDinamika.gerbangAmbang(in, fs, ambang, rasio, attackMs, releaseMs);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] multibandIntensitas(float[] in, int fs, double intensitas) {
        return MesinDinamika.multibandIntensitas(in, fs, intensitas);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] ekoStudio(float[] in, int fs, int delayMs, double feedbackPersen) {
        return MesinEfekAudio.ekoStudio(in, fs, delayMs, feedbackPersen);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] gemaRuangan(float[] in, int fs, double ekorDetik,
                                      int predelayMs, double lpHz, double basah) {
        return MesinReverbKonvolusi.gemaKonvolusi(in, fs, ekorDetik, predelayMs, lpHz, basah);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] phaser(float[] in, int fs, double inGain) {
        return MesinEfekAudio.phaser(in, fs, inGain);
    }

    /** Teruskan ke MesinNadaTempo. */
    public static float[] pitchFaktor(float[] in, int fs, double faktor) {
        return MesinNadaTempo.pitchFaktor(in, fs, faktor);
    }

    /** Sama persis dengan MesinEqCrossover.EQ_FREK (rujukan yang sama). */
    public static final double[] EQ_FREK = MesinEqCrossover.EQ_FREK;

    /** Teruskan ke MesinEqCrossover. */
    public static float[] equalizer(float[] in, int fs, double[] db) {
        return MesinEqCrossover.equalizer(in, fs, db);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] bassBoost(float[] in, int fs, double db) {
        return MesinEqCrossover.bassBoost(in, fs, db);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] gema(float[] in, int fs, int tundaMs, double umpanBalik, double campuran) {
        return MesinEfekAudio.gema(in, fs, tundaMs, umpanBalik, campuran);
    }

    /** Teruskan ke MesinNadaTempo. */
    public static float[] pitch(float[] in, int fs, double semitone) {
        return MesinNadaTempo.pitch(in, fs, semitone);
    }

    /** Teruskan ke MesinNadaTempo. */
    public static float[] nadaTempo(float[] in, int fs, double semitone,
                                    double tempoFaktor) {
        return MesinNadaTempo.nadaTempo(in, fs, semitone, tempoFaktor);
    }

    /** Teruskan ke MesinNadaTempo. */
    public static float[] tempo(float[] in, int fs, double persen) {
        return MesinNadaTempo.tempo(in, fs, persen);
    }

    /** Teruskan ke MesinPotongGabung. */
    public static float[] potong(float[] in, int fs, double mulaiDetik, double akhirDetik) {
        return MesinPotongGabung.potong(in, fs, mulaiDetik, akhirDetik);
    }

    /** Teruskan ke MesinPotongGabung. */
    public static float[] gabung(float[] a, float[] b) {
        return MesinPotongGabung.gabung(a, b);
    }

    /** Teruskan ke MesinPotongGabung. */
    public static float[] fade(float[] in, int fs, double masukDetik, double keluarDetik) {
        return MesinPotongGabung.fade(in, fs, masukDetik, keluarDetik);
    }

    /** Teruskan ke MesinLoudness. */
    public static float[] mastering(float[] in, double targetRmsDb, double ceilingDb) {
        return MesinLoudness.mastering(in, targetRmsDb, ceilingDb);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] robot(float[] in, int fs, double frekHz) {
        return MesinEfekAudio.robot(in, fs, frekHz);
    }

    /** Teruskan ke MesinLoudness. */
    public static double energiFrek(float[] in, int fs, double f) {
        return MesinLoudness.energiFrek(in, fs, f);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] panning(float[] in, double posisi) {
        return MesinEfekAudio.panning(in, posisi);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] pelebaranStereo(float[] in, double persen) {
        return MesinEfekAudio.pelebaranStereo(in, persen);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] tukarKanal(float[] in) {
        return MesinEfekAudio.tukarKanal(in);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] karaoke(float[] in) {
        return MesinEfekAudio.karaoke(in);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] kompresor(float[] in, int fs, double ambangDb, double rasio) {
        return MesinDinamika.kompresor(in, fs, ambangDb, rasio);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] gerbangNoise(float[] in, int fs, double persen) {
        return MesinDinamika.gerbangNoise(in, fs, persen);
    }

    /** Teruskan ke MesinDinamika. */
    public static float[] limiter(float[] in, double ceilingDb) {
        return MesinDinamika.limiter(in, ceilingDb);
    }

    /** Teruskan ke MesinLoudness. */
    public static float[] normalisasi(float[] in, double targetDb) {
        return MesinLoudness.normalisasi(in, targetDb);
    }

    /** Teruskan ke MesinLoudness. */
    public static double loudnessDb(float[] in) {
        return MesinLoudness.loudnessDb(in);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] eko(float[] in, int fs, int tundaMs, double umpanBalikPersen) {
        return MesinEfekAudio.eko(in, fs, tundaMs, umpanBalikPersen);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] bandpass(float[] in, int fs, double rendah, double tinggi) {
        return MesinEqCrossover.bandpass(in, fs, rendah, tinggi);
    }

    /** Teruskan ke MesinEqCrossover. */
    public static float[] highPass(float[] in, int fs) {
        return MesinEqCrossover.highPass(in, fs);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] kurangiDesis(float[] in, int fs) {
        return MesinEfekAudio.kurangiDesis(in, fs);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] deEsser(float[] in, int fs) {
        return MesinEfekAudio.deEsser(in, fs);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] hapusHening(float[] in, int fs) {
        return MesinEfekAudio.hapusHening(in, fs);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] delapanD(float[] in, int fs, double hz) {
        return MesinEfekAudio.delapanD(in, fs, hz);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] chorus(float[] in, int fs) {
        return MesinEfekAudio.chorus(in, fs);
    }

    /** Teruskan ke MesinLoudness. */
    public static double[] ukurLoudness(float[] in, int fs) {
        return MesinLoudness.ukurLoudness(in, fs);
    }

    /** Teruskan ke MesinLoudness. */
    public static float[] normalisasiLufs(float[] in, int fs,
                                          double targetLufs, double langitDbTp) {
        return MesinLoudness.normalisasiLufs(in, fs, targetLufs, langitDbTp);
    }

    /** Teruskan ke MesinResample. */
    public static float[] resampleBerkualitas(float[] in, int fsDari, int fsKe) {
        return MesinResample.resampleBerkualitas(in, fsDari, fsKe);
    }

    /** Teruskan ke MesinEfekAudio. */
    public static float[] kurangiDesisSpektral(float[] in, int fs, double lantaiDb) {
        return MesinEfekAudio.kurangiDesisSpektral(in, fs, lantaiDb);
    }
}
