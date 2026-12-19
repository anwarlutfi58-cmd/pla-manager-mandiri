package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Uji alat editor lama dan gain staging pengaman.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinEditorAudio extends UjiMesin {
    private UjiMesinEditorAudio() {}
    static void jalankan() throws Exception {
        // --- Alat editor lama: karaoke, tukar kanal, kompresor, eko ---
        float[] stereo = new float[44100 * 2];
        for (int i = 0; i < 44100; i++) {
            double v = Math.sin(2 * Math.PI * 440 * i / 44100.0) * 0.8;
            stereo[i * 2] = (float) v; stereo[i * 2 + 1] = (float) v;
        }
        cek(MesinAudio.rms(MesinAudio.karaoke(stereo)) < 0.001,
                "karaoke menghilangkan vokal tengah");
        float[] tukar = MesinAudio.tukarKanal(new float[]{1, 2, 3, 4});
        cek(tukar[0] == 2 && tukar[1] == 1, "tukar kanal kiri-kanan");
        cek(MesinAudio.puncak(MesinAudio.kompresor(stereo, 44100, -30, 5.5))
                < MesinAudio.puncak(stereo), "kompresor menekan puncak");
        cek(MesinAudio.puncak(MesinAudio.limiter(stereo, -6)) <= 0.51,
                "limiter menahan ceiling");
        float[] eko = MesinAudio.eko(stereo, 44100, 100, 50);
        cek(eko.length > stereo.length && MesinAudio.rms(eko) > 0,
                "eko berbunyi dan diperpanjang ekor ulangannya");
        cek(Math.abs(MesinAudio.loudnessDb(MesinAudio.normalisasi(stereo, -14)) + 14) < 3,
                "normalisasi loudness mendekati target");

        // --- Gain staging editor: nilai awal normal & tidak pecah ---
        // Sinyal mirip musik: tiga nada bertumpuk, puncak terukur sekitar 0,67.
        {
            float[] asliGain = new float[fs * 2];
            for (int i = 0; i < fs; i++) {
                double v = 0.50 * Math.sin(2 * Math.PI * 220 * i / (double) fs)
                        + 0.30 * Math.sin(2 * Math.PI * 440 * i / (double) fs)
                        + 0.15 * Math.sin(2 * Math.PI * 880 * i / (double) fs);
                asliGain[i * 2] = (float) v;
                asliGain[i * 2 + 1] = (float) (v * 0.9);
            }
            double puncakAsli = MesinAudio.puncak(asliGain);
            double rmsAsli = MesinAudio.rms(asliGain);
            // Tanpa alat: penahan & jaga level tidak menyentuh sampel,
            // puncak dan RMS identik persis (proses() editor pun
            // mengembalikan sumber apa adanya bila tiada alat mengolah).
            float[] tanpaAlat = MesinAudio.penahanPuncak(
                    MesinAudio.jagaLevel(asliGain, puncakAsli, rmsAsli),
                    MesinAudio.LANGIT_AMAN);
            cek(Arrays.equals(tanpaAlat, asliGain)
                            && MesinAudio.puncak(tanpaAlat) == puncakAsli
                            && MesinAudio.rms(tanpaAlat) == rmsAsli,
                    "tanpa alat puncak/RMS identik persis puncak=" + puncakAsli
                            + " rms=" + rmsAsli);
            // Nada +2 semitone saja: puncak tidak melewati asli+0,5 dB,
            // RMS tidak naik, nol sampel jenuh.
            float[] nadaNaik = MesinAudio.jagaLevel(
                    MesinAudio.pitch(asliGain, fs, 2), puncakAsli, rmsAsli);
            cek(MesinAudio.puncak(nadaNaik)
                            <= puncakAsli * Math.pow(10, 0.5 / 20)
                            && MesinAudio.rms(nadaNaik) <= rmsAsli * 1.0001
                            && MesinAudio.hitungJenuh(nadaNaik) == 0,
                    "nada +2 puncak terjaga " + MesinAudio.puncak(nadaNaik)
                            + " dari asli " + puncakAsli
                            + " rms " + MesinAudio.rms(nadaNaik)
                            + " dari " + rmsAsli + " jenuh 0");
            // Kecepatan 1,5x saja: sama terjaganya.
            float[] tempoNaik = MesinAudio.jagaLevel(
                    MesinAudio.tempo(asliGain, fs, 150), puncakAsli, rmsAsli);
            cek(MesinAudio.puncak(tempoNaik)
                            <= puncakAsli * Math.pow(10, 0.5 / 20)
                            && MesinAudio.rms(tempoNaik) <= rmsAsli * 1.0001
                            && MesinAudio.hitungJenuh(tempoNaik) == 0,
                    "kecepatan 1,5x puncak terjaga "
                            + MesinAudio.puncak(tempoNaik)
                            + " dari asli " + puncakAsli
                            + " rms " + MesinAudio.rms(tempoNaik)
                            + " dari " + rmsAsli + " jenuh 0");
            // Limiter langit menahan ledakan mendadak sejak sampel
            // pertama (limiter lama meloloskan 2,47 pada kasus ini).
            float[] ledakan = new float[fs * 2];
            ledakan[2000] = 4.0f; ledakan[2001] = -4.0f;
            cek(MesinAudio.puncak(MesinAudio.limiterLangit(ledakan, 0.95, 5, 80))
                            <= 0.95
                            && MesinAudio.hitungJenuh(
                                    MesinAudio.limiterLangit(ledakan, 0.95, 5, 80)) == 0,
                    "limiter menahan ledakan 4,0 di langit 0,95 puncak="
                            + MesinAudio.puncak(
                                    MesinAudio.limiterLangit(ledakan, 0.95, 5, 80)));
            // Semua alat pendorong gain menyala sekaligus: volume 200
            // persen, mastering 100, EQ 16 pita +15 dB semua, crossover
            // volume 200 semua way, eko feedback 85, gema basah 0,5,
            // pelebaran stereo 200. Sebelum penahan memang pecah;
            // sesudah penahan akhir -1 dBTP tidak ada sampel jenuh.
            double[] eqPenuh = new double[16];
            Arrays.fill(eqPenuh, 15);
            float[] tumpuk = MesinAudio.volume(asliGain,
                    20 * Math.log10(2.0));
            tumpuk = MesinAudio.masteringPersen(tumpuk, fs, 100);
            tumpuk = MesinAudio.equalizer16(tumpuk, fs, eqPenuh);
            tumpuk = MesinAudio.crossoverEditor(tumpuk, fs,
                    new double[]{100, 100, 100, 100},
                    new double[]{200, 200, 200, 200});
            tumpuk = MesinAudio.ekoStudio(tumpuk, fs, 1000, 85);
            tumpuk = MesinAudio.gemaRuangan(tumpuk, fs, 3.0, 43, 3500, 0.5);
            tumpuk = MesinAudio.pelebaranStereo(tumpuk, 200);
            double puncakTumpuk = MesinAudio.puncak(tumpuk);
            float[] aman = MesinAudio.penahanPuncak(tumpuk,
                    MesinAudio.LANGIT_AMAN);
            cek(puncakTumpuk > 1.0
                            && MesinAudio.puncak(aman)
                                    <= MesinAudio.LANGIT_AMAN + 1e-6
                            && MesinAudio.hitungJenuh(aman) == 0,
                    "semua alat menyala: sebelum penahan puncak="
                            + puncakTumpuk + " sesudah="
                            + MesinAudio.puncak(aman) + " jenuh 0");
            // Penahan tidak pernah menaikkan sinyal pelan.
            float[] pelan = MesinAudio.volume(asliGain, -20);
            cek(Arrays.equals(MesinAudio.penahanPuncak(pelan,
                            MesinAudio.LANGIT_AMAN), pelan),
                    "penahan tidak menaikkan sinyal pelan");
        }
    }
}
