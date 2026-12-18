package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Uji volume, EQ, crossover, loudness, gema, nada/tempo dasar, mastering, robot.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinAudio extends UjiMesin {
    private UjiMesinAudio() {}
    static void jalankan() throws Exception {
        // Volume
        cek(Math.abs(MesinAudio.rms(MesinAudio.volume(bass, 6)) / MesinAudio.rms(bass) - 2) < 0.05,
                "volume +6dB dua kali");
        // EQ: pita rendah naik, wilayah tinggi tidak ikut
        double[] eq = {12, 0, 0, 0, 0};
        double naikBass = MesinAudio.energiFrek(MesinAudio.equalizer(bass, fs, eq), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double ikutTinggi = MesinAudio.energiFrek(MesinAudio.equalizer(tinggi, fs, eq), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(naikBass > 1.8, "EQ 60Hz +12 naik terukur " + naikBass);
        cek(ikutTinggi < 1.3, "EQ rendah tidak mengangkat tinggi " + ikutTinggi);
        // Bass boost
        cek(MesinAudio.rms(MesinAudio.bassBoost(bass, fs, 12)) > MesinAudio.rms(bass) * 1.8,
                "bass boost naik");
        // Crossover koreksi Bos 18 Des 2026: 1W 20-75, 2W 80-250,
        // 3W 300-4500, 4W 5000-20000 Hz; titik Hz lurus dari persen,
        // persen lama di luar rentang dijepit, semua nol datar.
        double[] f0 = {0,0,0,0}, v0 = {0,0,0,0};
        cek(MesinAudio.xoHzEditor(0, 0) == 20
                && MesinAudio.xoHzEditor(0, 100) == 75
                && MesinAudio.xoHzEditor(1, 0) == 80
                && MesinAudio.xoHzEditor(1, 100) == 250
                && MesinAudio.xoHzEditor(2, 0) == 300
                && MesinAudio.xoHzEditor(2, 100) == 4500
                && MesinAudio.xoHzEditor(3, 0) == 5000
                && MesinAudio.xoHzEditor(3, 100) == 20000,
                "batas crossover 1W 20-75 2W 80-250 3W 300-4500 4W 5000-20000");
        cek(Math.abs(MesinAudio.xoFrekuensi(0, 50) - 47.5) < 0.01
                && Math.abs(MesinAudio.xoFrekuensi(2, 50) - 2400) < 0.01
                && Math.abs(MesinAudio.xoFrekuensi(3, 50) - 12500) < 0.01
                && MesinAudio.xoHzEditor(0, 20) == 31
                && MesinAudio.xoHzEditor(0, 44) == 44,
                "titik Hz crossover lurus dari persen, 1W 20 persen 31Hz 44 persen 44Hz");
        cek(MesinAudio.xoHzEditor(2, -50) == 300
                && MesinAudio.xoHzEditor(2, 150) == 4500
                && MesinAudio.xoHzEditor(3, -1) == 5000
                && MesinAudio.xoHzEditor(3, 101) == 20000,
                "persen crossover lama di luar rentang dijepit");
        cek(Arrays.equals(MesinAudio.crossover(bass, fs, f0, v0), bass), "crossover nol datar persis");
        double[] v1 = {100,0,0,0};
        double[] f1 = {100,0,0,0};
        double xoBass = MesinAudio.energiFrek(MesinAudio.crossover(bass, fs, f1, v1), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double xoTinggi = MesinAudio.energiFrek(MesinAudio.crossover(tinggi, fs, f1, v1), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(xoBass > 1.6, "crossover 1W mengangkat bass " + xoBass);
        cek(xoTinggi < 1.2, "crossover 1W tidak mengangkat tinggi " + xoTinggi);
        // Karakter 1W terukur: titik 31 Hz empuk halus tidak kasar,
        // titik 44 Hz panjang bergetar sampai dada; keduanya naik
        // kuat di wilayahnya, 80 Hz ke atas tidak ikut naik kasar,
        // tanpa distorsi (harmonik kecil, puncak tidak jenuh).
        for (double[] titik : new double[][]{{20, 31}, {44, 44}}) {
            double[] fTitik = {titik[0], 0, 0, 0};
            float[] nadaTitik = nada(fs, titik[1], 1, 0.25);
            float[] hasilTitik = MesinAudio.crossover(
                    nadaTitik, fs, fTitik, v1);
            double gainTitik = MesinAudio.energiFrek(hasilTitik, fs, titik[1])
                    / MesinAudio.energiFrek(nadaTitik, fs, titik[1]);
            double gain80 = gainNada(false, fs, 80, fTitik, v1);
            double gain160 = gainNada(false, fs, 160, fTitik, v1);
            double harm2 = MesinAudio.energiFrek(hasilTitik, fs, titik[1] * 2)
                    / MesinAudio.energiFrek(hasilTitik, fs, titik[1]);
            double harm3 = MesinAudio.energiFrek(hasilTitik, fs, titik[1] * 3)
                    / MesinAudio.energiFrek(hasilTitik, fs, titik[1]);
            cek(gainTitik > 1.6 && gainTitik < 1.95,
                    "crossover 1W titik " + (int) titik[1]
                            + "Hz naik empuk terukur " + gainTitik);
            cek(gain80 < 1.2 && gain160 < 1.08,
                    "crossover 1W titik " + (int) titik[1]
                            + "Hz wilayah 80Hz ke atas tidak naik kasar 80="
                            + gain80 + " 160=" + gain160);
            cek(harm2 < 0.02 && harm3 < 0.02
                            && MesinAudio.puncak(hasilTitik) < 0.6
                            && MesinAudio.hitungJenuh(hasilTitik) == 0,
                    "crossover 1W titik " + (int) titik[1]
                            + "Hz tanpa distorsi harm2=" + harm2
                            + " harm3=" + harm3);
        }
        // Halus: gain titik 31 turun landai tanpa jurang/overshoot.
        double[] frekHalus = {20, 25, 31, 39, 44, 61, 80};
        double gainSebelum = -1;
        boolean halus = true;
        for (double fr : frekHalus) {
            double g = gainNada(false, fs, fr, new double[]{20, 0, 0, 0}, v1);
            if (g >= 1.95 || (gainSebelum > 0
                    && (g > gainSebelum * 1.05
                    || g < gainSebelum * 0.75))) halus = false;
            gainSebelum = g;
        }
        cek(halus, "crossover 1W titik 31Hz kurva gain halus tanpa jurang");
        // Panjang bergetar: ekor 44 Hz masih terukur 30-130 ms
        // sesudah bunyi berhenti, tapi kecil tidak berdengung kasar.
        float[] burst44 = Arrays.copyOf(nada(fs, 44, 0.25, 0.25), fs * 2);
        float[] ekor44 = MesinAudio.crossover(
                burst44, fs, new double[]{44, 0, 0, 0}, v1);
        double jumlahKuadrat = 0;
        int awalEkor = (int) (fs * 0.28) * 2, akhirEkor = (int) (fs * 0.38) * 2;
        for (int i = awalEkor; i < akhirEkor; i++)
            jumlahKuadrat += (double) ekor44[i] * ekor44[i];
        double rmsEkor44 = Math.sqrt(
                jumlahKuadrat / (akhirEkor - awalEkor));
        cek(rmsEkor44 > 0.0008 && rmsEkor44 < 0.01,
                "crossover 1W 44Hz ekor getar panjang terukur rms="
                        + rmsEkor44);
        // EQ 16 pita: nol datar persis, pita 60 Hz naik sendiri
        cek(MesinAudio.EQ16_FREK.length == 16
                && MesinAudio.EQ16_FREK[0] == 31
                && MesinAudio.EQ16_FREK[15] == 12000,
                "EQ16 16 pita 31 sampai 12000 Hz");
        cek(Arrays.equals(MesinAudio.equalizer16(bass, fs, new double[16]), bass),
                "EQ16 semua nol datar persis");
        double[] eq16 = new double[16];
        eq16[2] = 15; // pita 60 Hz
        double naik16 = MesinAudio.energiFrek(
                MesinAudio.equalizer16(bass, fs, eq16), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double ikut16 = MesinAudio.energiFrek(
                MesinAudio.equalizer16(tinggi, fs, eq16), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(naik16 > 2, "EQ16 pita 60Hz +15 naik terukur " + naik16);
        cek(ikut16 < 1.3, "EQ16 pita rendah tidak mengangkat tinggi " + ikut16);
        // Crossover EDITOR: rentang sama persis global, nol datar,
        // tiap volume hanya mengangkat wilayahnya sendiri.
        cek(Arrays.equals(MesinAudio.crossoverEditor(bass, fs, f0, v0), bass),
                "crossover editor semua nol datar persis");
        double xoEdBass = MesinAudio.energiFrek(
                MesinAudio.crossoverEditor(bass, fs, f1, v1), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double xoEdTinggi = MesinAudio.energiFrek(
                MesinAudio.crossoverEditor(tinggi, fs, f1, v1), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(xoEdBass > 1.6, "crossover editor 1W mengangkat bass " + xoEdBass);
        cek(xoEdTinggi < 1.2,
                "crossover editor 1W tidak mengangkat tinggi " + xoEdTinggi);
        // Karakter 1W editor sama: 31 Hz empuk, 44 Hz dada, 80 bersih.
        for (double[] titik : new double[][]{{20, 31}, {44, 44}}) {
            double[] fTitik = {titik[0], 0, 0, 0};
            double gainTitik = gainNada(true, fs, titik[1], fTitik, v1);
            double gain80 = gainNada(true, fs, 80, fTitik, v1);
            cek(gainTitik > 1.6 && gainTitik < 1.95 && gain80 < 1.2,
                    "crossover editor 1W titik " + (int) titik[1]
                            + "Hz empuk 80Hz bersih gain=" + gainTitik
                            + " gain80=" + gain80);
        }
        // Volume 2W hanya bass, 3W hanya menengah, 4W hanya tinggi.
        double[] fSemua = {100, 100, 100, 100};
        double g2Bass = gainNada(true, fs, 140, fSemua,
                new double[]{0, 100, 0, 0});
        double g2Sub = gainNada(true, fs, 31, fSemua,
                new double[]{0, 100, 0, 0});
        double g2Menengah = gainNada(true, fs, 1000, fSemua,
                new double[]{0, 100, 0, 0});
        cek(g2Bass > 1.6 && g2Sub < 1.15 && g2Menengah < 1.1,
                "crossover editor volume 2W hanya wilayah bass 140="
                        + g2Bass + " 31=" + g2Sub + " 1000=" + g2Menengah);
        double g3Menengah = gainNada(true, fs, 1000, fSemua,
                new double[]{0, 0, 100, 0});
        double g3Bass = gainNada(true, fs, 60, fSemua,
                new double[]{0, 0, 100, 0});
        double g3Tinggi = gainNada(true, fs, 8000, fSemua,
                new double[]{0, 0, 100, 0});
        cek(g3Menengah > 1.6 && g3Bass < 1.15 && g3Tinggi < 1.15,
                "crossover editor volume 3W hanya wilayah menengah 1000="
                        + g3Menengah + " 60=" + g3Bass
                        + " 8000=" + g3Tinggi);
        double g4Tinggi = gainNada(true, fs, 8000, fSemua,
                new double[]{0, 0, 0, 100});
        double g4Menengah = gainNada(true, fs, 1000, fSemua,
                new double[]{0, 0, 0, 100});
        double g4Bass = gainNada(true, fs, 60, fSemua,
                new double[]{0, 0, 0, 100});
        cek(g4Tinggi > 1.5 && g4Menengah < 1.1 && g4Bass < 1.1,
                "crossover editor volume 4W hanya wilayah tinggi 8000="
                        + g4Tinggi + " 1000=" + g4Menengah
                        + " 60=" + g4Bass);
        // Nilai lama di luar rentang dijepit di mesin editor juga:
        // frekuensi 150 = 100, volume 300 = 200, volume negatif datar.
        cek(Arrays.equals(
                        MesinAudio.crossoverEditor(bass, fs,
                                new double[]{150, 0, 0, 0},
                                new double[]{300, 0, 0, 0}),
                        MesinAudio.crossoverEditor(bass, fs,
                                new double[]{100, 0, 0, 0},
                                new double[]{200, 0, 0, 0}))
                && Arrays.equals(
                        MesinAudio.crossoverEditor(bass, fs, fSemua,
                                new double[]{-50, -50, -50, -50}),
                        bass),
                "crossover editor persen di luar rentang dijepit");
        // Loudness BS.1770: LUFS, LRA, true peak; senyap -70
        double[] loud = MesinAudio.ukurLoudness(bass, fs);
        cek(loud[0] > -25 && loud[0] < -5,
                "loudness nada 60Hz amp 0,5 LUFS wajar " + loud[0]);
        cek(loud[1] >= 0 && loud[1] < 3, "LRA nada tetap kecil " + loud[1]);
        cek(Math.abs(loud[2] + 6.02) < 1,
                "true peak amp 0,5 dekat -6 dBFS " + loud[2]);
        double[] senyap = MesinAudio.ukurLoudness(new float[fs * 2], fs);
        cek(senyap[0] == -70 && senyap[2] == -70,
                "loudness senyap -70 LUFS dan -70 dBTP");
        float[] normLufs = MesinAudio.normalisasiLufs(bass, fs, -14, -1);
        double lufsSesudah = MesinAudio.ukurLoudness(normLufs, fs)[0];
        cek(Math.abs(lufsSesudah + 14) < 1.5,
                "normalisasi LUFS mendekati -14: " + lufsSesudah);
        cek(MesinAudio.puncak(normLufs) <= Math.pow(10, -1 / 20.0) + 0.02,
                "normalisasi LUFS langit -1 dBTP");
        // Gema: ada ekor sesudah bunyi berhenti
        float[] pendek = nada(fs, 440, 0.1, 0.5);
        float[] panjang = Arrays.copyOf(pendek, fs * 2);
        float[] bergema = MesinAudio.gema(panjang, fs, 200, 0.5, 0.6);
        double ekor = 0; for (int i = fs; i < bergema.length; i++) ekor = Math.max(ekor, Math.abs(bergema[i]));
        cek(ekor > 0.05, "gema menghasilkan ekor " + ekor);
        // Pitch naik oktaf: energi pindah 440 -> 880
        a440 = nada(fs, 440, 1, 0.5);
        float[] naik = MesinAudio.pitch(a440, fs, 12);
        cek(MesinAudio.energiFrek(naik, fs, 880) > MesinAudio.energiFrek(naik, fs, 440),
                "pitch +12 semitone pindah ke 880Hz");
        cek(naik.length == a440.length, "pitch durasi tetap");
        // Tempo 200% separuh durasi
        cek(Math.abs(MesinAudio.tempo(a440, fs, 200).length - a440.length / 2) < 4096,
                "tempo 200 persen separuh durasi");
        // Potong + gabung
        cek(MesinAudio.potong(a440, fs, 0.25, 0.75).length == fs, "potong 0,5 detik persis");
        cek(MesinAudio.gabung(a440, a440).length == a440.length * 2, "gabung dua kali");
        // Mastering: RMS target dan langit-langit
        float[] mast = MesinAudio.mastering(bass, -14, -1);
        double rmsDb = 20 * Math.log10(MesinAudio.rms(mast));
        cek(Math.abs(rmsDb + 14) < 2.5, "mastering RMS dekat -14dB: " + rmsDb);
        cek(MesinAudio.puncak(mast) <= Math.pow(10, -1 / 20.0) + 0.01, "mastering langit-langit -1dB");
        // Robot mengubah bunyi
        cek(!Arrays.equals(MesinAudio.robot(a440, fs, 50), a440), "robot mengubah bunyi");
    }
}
