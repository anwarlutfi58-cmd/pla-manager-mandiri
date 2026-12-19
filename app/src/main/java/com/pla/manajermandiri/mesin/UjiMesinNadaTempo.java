package com.pla.manajermandiri.mesin;

import java.io.*; import java.nio.file.*; import java.util.*;
/** Uji nada/tempo phase vocoder terukur, multiband, de-esser, mastering.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */ final class UjiMesinNadaTempo extends UjiMesin {
    private UjiMesinNadaTempo() {}
    static void jalankan() throws Exception {
        // ukur: {frekuensi dominan Hz, artefak terkuat di luar harmonik
        // nada harapan dB} kanal kiri segmen tengah, Goertzel berjendela
        // Hann WAJIB (polos bocor -49,4 dB sendiri; Hann terukur -99,8 dB
        // nada +2). Ambang artefak -50 dB tidak dilonggarkan.
        java.util.function.BiFunction<float[], Double, double[]> ntUkur = (sinyal, fHarap) -> {
                    int ntMulai = sinyal.length / 4;
                    float[] ntSeg = Arrays.copyOfRange(sinyal, ntMulai, ntMulai + sinyal.length / 2);
                    int ntFrames = ntSeg.length / 2;
                    for (int ntI = 0; ntI < ntFrames; ntI++) {
                        double ntW = ntFrames > 1 ? 0.5 - 0.5 * Math.cos( 2 * Math.PI * ntI / (ntFrames - 1)) : 1;
                        ntSeg[ntI * 2] *= ntW; ntSeg[ntI * 2 + 1] *= ntW;
                    }
                    double ntDom = 0, ntDomE = -1;
                    for (double ntF = 30; ntF <= 2000; ntF += 2) {
                        double ntE = MesinAudio.energiFrek(ntSeg, fs, ntF);
                        if (ntE > ntDomE) { ntDomE = ntE; ntDom = ntF; }
                    }
                    for (double ntF = ntDom - 2; ntF <= ntDom + 2; ntF += 0.25) {
                        double ntE = MesinAudio.energiFrek(ntSeg, fs, ntF);
                        if (ntE > ntDomE) { ntDomE = ntE; ntDom = ntF; }
                    }
                    double ntAcuan = MesinAudio.energiFrek(ntSeg, fs, fHarap); double ntArt = 0;
                    for (double ntF = 30; ntF <= 4000; ntF += 4) {
                        boolean ntHarmonik = false;
                        for (int ntH = 1; ntH * fHarap < 4200; ntH++) if (Math.abs(ntF - ntH * fHarap) <= 35) ntHarmonik = true;
                        if (!ntHarmonik) ntArt = Math.max(ntArt, MesinAudio.energiFrek(ntSeg, fs, ntF));
                    }
                    return new double[]{ntDom, 20 * Math.log10(ntArt / Math.max(1e-12, ntAcuan))};
                }; float[] nt440 = nada(fs, 440, 1, 0.5);
        // +2 semitone: 440 -> 493,88 Hz, durasi tetap, bersih, level utuh
        float[] ntNaik2 = MesinAudio.pitch(nt440, fs, 2); double[] ntU2 = ntUkur.apply(ntNaik2, 493.88);
        cek(Math.abs(ntU2[0] - 493.88) <= 3 && ntNaik2.length == nt440.length,
                "nada +2 semitone 440 ke " + ntU2[0] + " Hz (target 493,88) durasi tetap");
        cek(ntU2[1] < -50, "nada +2 artefak di luar harmonik " + ntU2[1] + " dB");
        cek(MesinAudio.puncak(ntNaik2) <= MesinAudio.puncak(nt440) + 1e-6 && Math.abs(MesinAudio.rms(ntNaik2)
                                / MesinAudio.rms(nt440) - 1) < 0.1,
                "nada +2 puncak tidak naik " + MesinAudio.puncak(ntNaik2) + " RMS terjaga " + MesinAudio.rms(ntNaik2));
        // Posisi penggeser 60 = (60-50)/10 = +1 semitone -> 466,16 Hz
        double[] ntU1 = ntUkur.apply( MesinAudio.pitch(nt440, fs, MesinKolomSaklar.semitoneDariPoin(120)), 466.16);
        cek(Math.abs(ntU1[0] - 466.16) <= 3 && ntU1[1] < -50, "posisi 120 = +1 semitone ke " + ntU1[0]
                        + " Hz (target 466,16) artefak " + ntU1[1] + " dB");
        // Ujung rentang editor -5/+5 semitone
        double[] ntUm5 = ntUkur.apply(MesinAudio.pitch(nt440, fs, -5), 329.63);
        double[] ntUp5 = ntUkur.apply(MesinAudio.pitch(nt440, fs, 5), 587.33);
        cek(Math.abs(ntUm5[0] - 329.63) <= 3 && ntUm5[1] < -50,
                "nada -5 semitone ke " + ntUm5[0] + " Hz artefak " + ntUm5[1] + " dB");
        cek(Math.abs(ntUp5[0] - 587.33) <= 3 && ntUp5[1] < -50,
                "nada +5 semitone ke " + ntUp5[0] + " Hz artefak " + ntUp5[1] + " dB");
        // Nilai normal 100/100: tidak diolah sama sekali
        cek(Arrays.equals(MesinAudio.pitch(nt440, fs, MesinKolomSaklar.semitoneDariPoin(100)), nt440)
                        && Arrays.equals(MesinAudio.nadaTempo(nt440, fs, 0, 1.0), nt440)
                        && Arrays.equals(MesinAudio.tempo(nt440, fs, 100), nt440),
                "nada/kecepatan normal 100/100 suara asli persis");
        // Tempo 0,5x: durasi 2x, nada tetap 440; 1,5x: durasi 0,67x
        float[] ntTempo50 = MesinAudio.tempo(nt440, fs, 50); double[] ntUT50 = ntUkur.apply(ntTempo50, 440.0);
        cek(Math.abs(ntTempo50.length - nt440.length * 2) <= 4 && Math.abs(ntUT50[0] - 440) <= 3 && ntUT50[1] < -50,
                "tempo 0,5x durasi 2x nada tetap " + ntUT50[0] + " Hz artefak " + ntUT50[1] + " dB");
        float[] ntTempo150 = MesinAudio.tempo(nt440, fs, 150); double[] ntUT150 = ntUkur.apply(ntTempo150, 440.0);
        cek(Math.abs(ntTempo150.length / (double) nt440.length - 0.667) < 0.01
                        && Math.abs(ntUT150[0] - 440) <= 3 && ntUT150[1] < -50,
                "tempo 1,5x durasi 0,67x nada tetap " + ntUT150[0] + " Hz artefak " + ntUT150[1] + " dB");
        // Nada + tempo bersamaan satu lintasan: +2 semitone, 1,25x
        float[] ntGabung = MesinAudio.nadaTempo(nt440, fs, 2, 1.25); double[] ntUG = ntUkur.apply(ntGabung, 493.88);
        cek(Math.abs(ntGabung.length / (double) nt440.length - 0.8) < 0.01
                        && Math.abs(ntUG[0] - 493.88) <= 3 && ntUG[1] < -50, "nada+tempo +2 semitone 1,25x: " + ntUG[0]
                        + " Hz durasi 0,8x artefak " + ntUG[1] + " dB");
        // Multi-nada harmonik 220 Hz (8 harmonik) +2 semitone tetap bersih
        float[] ntHarm = new float[fs * 2];
        for (int ntI = 0; ntI < fs; ntI++) {
            double ntV = 0;
            for (int ntH = 1; ntH <= 8; ntH++) ntV += 0.4 / ntH * Math.sin(2 * Math.PI * 220 * ntH * ntI / fs);
            ntHarm[ntI * 2] = (float) ntV; ntHarm[ntI * 2 + 1] = (float) ntV;
        }
        double[] ntUH = ntUkur.apply(MesinAudio.pitch(ntHarm, fs, 2), 246.94);
        cek(Math.abs(ntUH[0] - 246.94) <= 3 && ntUH[1] < -50, "multi-nada harmonik +2 semitone dominan " + ntUH[0]
                        + " Hz artefak non-harmonik " + ntUH[1] + " dB");
        // Akor 3 nada sama kuat: keseimbangan nada tidak dirusak formant
        float[] ntAkor = new float[fs * 2]; double[] ntAkorF = {261.63, 329.63, 392.0};
        for (int ntI = 0; ntI < fs; ntI++) {
            double ntV = 0;
            for (double ntF : ntAkorF) ntV += 0.3 * Math.sin(2 * Math.PI * ntF * ntI / fs);
            ntAkor[ntI * 2] = (float) ntV; ntAkor[ntI * 2 + 1] = (float) ntV;
        }
        float[] ntAkorNaik = MesinAudio.pitch(ntAkor, fs, 2); double ntAkorMaks = 0;
        double[] ntAkorE = new double[3];
        for (int ntI = 0; ntI < 3; ntI++) {
            ntAkorE[ntI] = MesinAudio.energiFrek(ntAkorNaik, fs, ntAkorF[ntI] * Math.pow(2, 2 / 12.0));
            ntAkorMaks = Math.max(ntAkorMaks, ntAkorE[ntI]);
        }
        cek(ntAkorE[0] / ntAkorMaks > 0.6 && ntAkorE[1] / ntAkorMaks > 0.6
                        && ntAkorE[2] / ntAkorMaks > 0.6, "akor +2 semitone keseimbangan terjaga "
                        + (ntAkorE[0] / ntAkorMaks) + "/" + (ntAkorE[1] / ntAkorMaks) + "/" + (ntAkorE[2] / ntAkorMaks));
        // Stereo beda isi: kiri 440 kanan 660, +2 semitone, tanpa bocor
        float[] ntStereo = new float[fs * 2];
        for (int ntI = 0; ntI < fs; ntI++) {
            ntStereo[ntI * 2] = (float) (0.5 * Math.sin(2 * Math.PI * 440 * ntI / fs));
            ntStereo[ntI * 2 + 1] = (float) (0.5 * Math.sin(2 * Math.PI * 660 * ntI / fs));
        }
        float[] ntStereoNaik = MesinAudio.pitch(ntStereo, fs, 2); double[] ntUL = ntUkur.apply(ntStereoNaik, 493.88);
        double[] ntUR = ntUkur.apply(MesinAudio.tukarKanal(ntStereoNaik), 740.83);
        cek(Math.abs(ntUL[0] - 493.88) <= 3 && Math.abs(ntUR[0] - 740.83) <= 3
                        && ntUL[1] < -50 && ntUR[1] < -50, "stereo kiri " + ntUL[0] + " Hz kanan " + ntUR[0]
                        + " Hz artefak " + ntUL[1] + "/" + ntUR[1] + " dB");
        // Transient crisp: letupan 20 ms di 0,5 detik, tidak bocor
        // sebelum serangan (pre-echo) pada nada maupun tempo.
        float[] ntLetup = new float[fs * 2]; int ntPanjangLetup = (int) (0.02 * fs);
        for (int ntI = 0; ntI < ntPanjangLetup; ntI++) {
            double ntV = 0.8 * Math.sin(2 * Math.PI * 1000 * ntI / fs)
                    * (0.5 - 0.5 * Math.cos(2 * Math.PI * ntI / ntPanjangLetup)); ntLetup[(fs / 2 + ntI) * 2] = (float) ntV;
            ntLetup[(fs / 2 + ntI) * 2 + 1] = (float) ntV;
        }
        float[] ntLetupNada = MesinAudio.pitch(ntLetup, fs, 2); double ntPraNada = 0;
        for (int ntI = (int) (0.40 * fs); ntI < (int) (0.47 * fs); ntI++)
            ntPraNada = Math.max(ntPraNada, Math.abs(ntLetupNada[ntI * 2]));
        double ntPraNadaDb = 20 * Math.log10( ntPraNada / Math.max(1e-12, MesinAudio.puncak(ntLetupNada)));
        float[] ntLetupTempo = MesinAudio.tempo(ntLetup, fs, 50); double ntPraTempo = 0;
        for (int ntI = (int) (0.80 * fs); ntI < (int) (0.94 * fs); ntI++)
            ntPraTempo = Math.max(ntPraTempo, Math.abs(ntLetupTempo[ntI * 2]));
        double ntPraTempoDb = 20 * Math.log10( ntPraTempo / Math.max(1e-12, MesinAudio.puncak(ntLetupTempo)));
        cek(ntPraNadaDb < -40 && ntPraTempoDb < -40, "transient crisp pre-echo nada " + ntPraNadaDb
                        + " dB tempo 0,5x " + ntPraTempoDb + " dB");
        // Multiband subtraktif: sinyal pelan di bawah ambang = asli persis
        float[] ntPelan = nada(fs, 440, 1, 0.01); float[] ntMb = MesinAudio.multibandIntensitas(ntPelan, fs, 50);
        double ntMbBeda = 0;
        for (int ntI = 0; ntI < ntPelan.length; ntI++) ntMbBeda = Math.max(ntMbBeda, Math.abs(ntMb[ntI] - ntPelan[ntI]));
        cek(ntMbBeda < 0.001, "multiband tanpa kompresi rata persis beda maks " + ntMbBeda);
        // De-esser: sibilan 6 kHz diturunkan, badan 440 Hz utuh
        float[] ntSibilan = new float[fs * 2];
        for (int ntI = 0; ntI < fs; ntI++) {
            double ntV = 0.3 * Math.sin(2 * Math.PI * 440 * ntI / fs) + 0.5 * Math.sin(2 * Math.PI * 6000 * ntI / fs);
            ntSibilan[ntI * 2] = (float) ntV; ntSibilan[ntI * 2 + 1] = (float) ntV;
        }
        float[] ntDeEss = MesinAudio.deEsser(ntSibilan, fs);
        double ntRasioSib = MesinAudio.energiFrek(ntDeEss, fs, 6000) / MesinAudio.energiFrek(ntSibilan, fs, 6000);
        double ntRasioBadan = MesinAudio.energiFrek(ntDeEss, fs, 440) / MesinAudio.energiFrek(ntSibilan, fs, 440);
        cek(ntRasioSib < 0.85 && ntRasioBadan > 0.7, "de-esser sibilan turun ke " + ntRasioSib + " badan terjaga " + ntRasioBadan);
        // Mastering tanpa tanh: langit-langit tidak pernah terlampaui
        float[] ntMast = MesinAudio.mastering(nt440, -6, -1);
        cek(MesinAudio.puncak(ntMast) <= Math.pow(10, -1 / 20.0) + 1e-6, "mastering langit -1 dB persis puncak "
                        + MesinAudio.puncak(ntMast));

        // --- Regresi hilang-timbul & level anjlok (laporan Bos) ---
        // Envelope RMS 10 ms segmen tengah: {std dB, rentang
        // p5-p95 dB}. Sinyal tunak keluar tidak boleh berdenyut
        // jauh melebihi masukannya, dan RMS tidak boleh anjlok
        // (dulu jaga puncak global: harmonik tempo 0,5x RMS
        // tinggal 0,68x, bass 55 Hz pitch -5 tinggal 0,60x).
        java.util.function.Function<float[], double[]> ntEnv = sinyal -> {
            int fr = sinyal.length / 2, w = fs / 100; java.util.List<Double> db = new java.util.ArrayList<>();
            for (int st = fr / 5; st + w < fr * 4 / 5; st += w) {
                double e = 0;
                for (int i = st; i < st + w; i++) e += sinyal[i * 2]
                        * (double) sinyal[i * 2]; db.add(20 * Math.log10(Math.max(Math.sqrt(e / w), 1e-9)));
            }
            double rata = db.stream().mapToDouble(d -> d).average() .orElse(0);
            double var = db.stream().mapToDouble( d -> (d - rata) * (d - rata)).average().orElse(0);
            java.util.Collections.sort(db);
            return new double[]{Math.sqrt(var), db.get(db.size() * 19 / 20) - db.get(db.size() / 20)};
        };
        // Musik sintetik tunak: bass + akor harmonik.
        float[] ntMusik = new float[fs * 2 * 2]; double[] ntF = {110, 220, 261.63, 329.63, 440};
        double[] ntA = {0.34, 0.20, 0.16, 0.14, 0.12};
        for (int i = 0; i < fs * 2; i++) {
            double v = 0;
            for (int k = 0; k < ntF.length; k++) for (int h = 1; h <= 6; h++)
                    v += ntA[k] / h * Math.sin( 2 * Math.PI * ntF[k] * h * i / fs + 0.3 * k * h);
            ntMusik[i * 2] = (float) (v * 0.75); ntMusik[i * 2 + 1] = (float) (v * 0.75);
        }
        double[] ntEnvIn = ntEnv.apply(ntMusik);
        for (double semi : new double[]{-5, -2, 2, 5}) {
            float[] out = MesinAudio.pitch(ntMusik, fs, semi); double[] e = ntEnv.apply(out);
            cek(e[0] <= ntEnvIn[0] + 0.5 && e[1] <= ntEnvIn[1] + 1.6 && MesinAudio.rms(out)
                            >= MesinAudio.rms(ntMusik) * 0.88, "musik pitch " + semi + " envelope std " + e[0]
                            + " (masuk " + ntEnvIn[0] + ") rentang " + e[1] + " RMS " + MesinAudio.rms(out) + "/"
                            + MesinAudio.rms(ntMusik));
        }
        for (double t : new double[]{0.5, 1.5, 2.0}) {
            float[] out = MesinAudio.tempo(ntMusik, fs, t * 100); double[] e = ntEnv.apply(out);
            cek(e[0] <= ntEnvIn[0] + 0.35 && MesinAudio.rms(out)
                            >= MesinAudio.rms(ntMusik) * 0.88, "musik tempo " + t + " envelope std " + e[0]
                            + " RMS " + MesinAudio.rms(out) + "/" + MesinAudio.rms(ntMusik));
        }
        // Harmonik rapat + bass: RMS tidak anjlok oleh penjaga puncak.
        float[] ntTempoHarm = MesinAudio.tempo(ntHarm, fs, 50);
        cek(MesinAudio.rms(ntTempoHarm) >= MesinAudio.rms(ntHarm) * 0.80,
                "harmonik tempo 0,5x RMS terjaga " + MesinAudio.rms(ntTempoHarm) + "/" + MesinAudio.rms(ntHarm));
        float[] ntBass = new float[fs * 2];
        for (int i = 0; i < fs; i++) {
            double v = 0;
            for (int h = 1; h <= 6; h++) v += 0.5 / h * Math.sin(2 * Math.PI * 55 * h * i / fs);
            ntBass[i * 2] = (float) v; ntBass[i * 2 + 1] = (float) v;
        }
        float[] ntBassTurun = MesinAudio.pitch(ntBass, fs, -5);
        cek(MesinAudio.rms(ntBassTurun) >= MesinAudio.rms(ntBass) * 0.72,
                "bass 55 pitch -5 RMS terjaga " + MesinAudio.rms(ntBassTurun) + "/" + MesinAudio.rms(ntBass));
        // HF tidak dibunuh warp formant: 9 kHz pitch +5 tetap ada
        // di 12014 Hz dengan level berarti (dulu lenyap).
        float[] ntHf = nada(fs, 9000, 1, 0.5); float[] ntHfNaik = MesinAudio.pitch(ntHf, fs, 5);
        double ntHfTarget = Math.sqrt(MesinAudio.energiFrek( ntHfNaik, fs, 9000 * Math.pow(2, 5 / 12.0)));
        cek(ntHfTarget > 0.25, "HF 9 kHz pitch +5 utuh di 12014 Hz level " + ntHfTarget);
        // Vokal satu jernih tidak bergema gua/berganda (laporan
        // Bos v1.0.32): harmonik vokal 196 Hz berformant+vibrato,
        // sesudah nada/tempo diubah periodisitas gelombang dan
        // konsentrasi energi di harmonik harus tetap tinggi dan
        // envelope tidak berdenyut phasiness. Relock fase puncak
        // menjaga hubungan fase antar harmonik seperti asli.
        float[] ntVokal = new float[fs * 2 * 2]; double ntFaseV = 0;
        for (int i = 0; i < fs * 2; i++) {
            double t = i / (double) fs; double f0 = 196 * (1 + 0.006 * Math.sin(2 * Math.PI * 5.5 * t));
            ntFaseV += 2 * Math.PI * f0 / fs; double v = 0;
            for (int h = 1; h <= 24; h++) {
                double fh = 196.0 * h; double amp = 1.0 / Math.pow(h, 0.7);
                for (double[] fm : new double[][]{{570, 90}, {840, 120}, {2410, 160}}) amp *= 1 + 2.2 * Math.exp(-0.5
                            * Math.pow((fh - fm[0]) / fm[1], 2)); v += amp * Math.sin(h * ntFaseV + 0.3 * Math.sin(h));
            }
            double e = Math.min(1, t / 0.05)
                    * Math.min(1, (2 - t) / 0.08); ntVokal[i * 2] = (float) (v * 0.12 * e);
            ntVokal[i * 2 + 1] = (float) (v * 0.12 * e);
        }
        for (double[] kt : new double[][]{{3, 1}, {-3, 1}, {5, 1}, {0, 0.6}, {0, 1.4}, {-2, 0.75}}) {
            float[] out = MesinAudio.nadaTempo(ntVokal, fs, kt[0], kt[1]); double f0 = 196 * Math.pow(2, kt[0] / 12.0);
            int fr = out.length / 2; int st = (int) (fr * 0.35), pj = (int) (fr * 0.3);
            double eHarm = 0, eLuar = 0;
            for (int h = 1; h <= 20 && f0 * h < 8000; h++) {
                eHarm += MesinAudio.energiFrek( Arrays.copyOfRange(out, st * 2, (st + pj) * 2), fs, f0 * h);
                eLuar += MesinAudio.energiFrek( Arrays.copyOfRange(out, st * 2, (st + pj) * 2), fs, f0 * (h + 0.5));
            }
            int per = (int) Math.round(fs / f0); double kor = 0, e0 = 0, e1 = 0;
            for (int i = st; i < st + pj - per; i++) {
                kor += out[i * 2] * (double) out[(i + per) * 2]; e0 += out[i * 2] * (double) out[i * 2];
                e1 += out[(i + per) * 2] * (double) out[(i + per) * 2];
            }
            double period = kor / Math.max(1e-18, Math.sqrt(e0 * e1)); double[] env = ntEnv.apply(out);
            cek(period > 0.90 && eHarm > eLuar * 6 && env[0] < 1.6, "vokal nada " + kt[0] + " tempo " + kt[1]
                            + " satu jernih periodisitas " + period + " harmonik/luar " + (eHarm / Math.max(eLuar, 1e-18))
                            + " envelope std " + env[0]);
        }
        // Jalur aliran real-time (WSOLA): envelope & RMS sama
        // terjaganya, HF tidak teralias menenggelamkan nada.
        java.util.function.BiFunction<Double, Double, float[]> ntAliran = (nadaF, tempoF) -> {
                    MesinAliranNadaMulti m = new MesinAliranNadaMulti(fs); m.mulaiDari(0);
                    java.util.List<float[]> potong = new java.util.ArrayList<>(); float[] keluar = new float[4096 * 2];
                    int pos = 0, total = 0, fr = ntMusik.length / 2;
                    while (true) {
                        if (pos < fr) {
                            int n = Math.min(4096, fr - pos); m.tulis(Arrays.copyOfRange(ntMusik, pos * 2, (pos + n) * 2), n);
                            pos += n;
                        } else m.habis(); int d; boolean ada = false;
                        while ((d = m.ambil(keluar, 4096, nadaF, tempoF)) > 0) {
                            potong.add(Arrays.copyOf(keluar, d * 2)); total += d; ada = true;
                        }
                        if (m.tuntas() || (pos >= fr && !ada)) break;
                    }
                    float[] out = new float[total * 2]; int o = 0;
                    for (float[] p : potong) {
                        System.arraycopy(p, 0, out, o, p.length); o += p.length;
                    }
                    return out;
                };
        for (double semi : new double[]{-5, 5}) {
            float[] out = ntAliran.apply(Math.pow(2, semi / 12), 1.0); double[] e = ntEnv.apply(out);
            cek(e[0] <= ntEnvIn[0] + 0.35 && MesinAudio.rms(out) >= MesinAudio.rms(ntMusik) * 0.90,
                    "aliran musik pitch " + semi + " envelope std " + e[0] + " RMS " + MesinAudio.rms(out) + "/"
                            + MesinAudio.rms(ntMusik));
        }
        float[] ntAliranTempo = ntAliran.apply(1.0, 0.5);
        cek(ntEnv.apply(ntAliranTempo)[0] <= ntEnvIn[0] + 0.35 && MesinAudio.rms(ntAliranTempo)
                        >= MesinAudio.rms(ntMusik) * 0.90, "aliran musik tempo 0,5 envelope std "
                        + ntEnv.apply(ntAliranTempo)[0] + " RMS " + MesinAudio.rms(ntAliranTempo) + "/" + MesinAudio.rms(ntMusik));
        // --- Lagu realistis: bass+akor+vokal vibrato+drum, stereo ---
        // Standar Bos: hanya nada/kecepatan berubah, karakter asli
        // tetap, pratinjau = hasil simpan. Dulu aliran WSOLA: RMS
        // 0,90-0,97, envelope berdenyut, bass pitch -5 meleset.
        float[] ntLagu = new float[fs * 5]; { // 2,5 detik stereo
            java.util.Random acak = new java.util.Random(42);
            double[] akorF = {220, 261.63, 329.63}, pan = {-0.4, 0.1, 0.5};
            double[] vokalA = {0.20, 0.10, 0.14, 0.05, 0.09, 0.03, 0.04, 0.02}; double faseV = 0;
            for (int i = 0; i < fs * 5 / 2; i++) {
                double t = i / (double) fs, L = 0, R = 0; double envB = 0.85 + 0.15 * Math.sin(2 * Math.PI * 0.5 * t);
                for (int h = 1; h <= 6; h++) {
                    double v = envB * 0.30 / h * Math.sin(2 * Math.PI * 55 * h * t + 0.2 * h); L += v; R += v * 0.95;
                }
                for (int k = 0; k < 3; k++) for (int h = 1; h <= 8; h++) {
                    double v = 0.11 / h * Math.sin(2 * Math.PI * akorF[k] * h * t + 0.7 * k * h);
                    L += v * (1 - pan[k] * 0.5); R += v * (1 + pan[k] * 0.5) * Math.cos(0.15 * h);
                }
                faseV += 2 * Math.PI * 330 * (1 + 0.006 * Math.sin(2 * Math.PI * 5 * t)) / fs;
                for (int h = 1; h <= 8; h++) {
                    double v = vokalA[h - 1] * Math.sin(h * faseV + 0.1 * h); L += v; R += v * 0.92;
                }
                double tb = t % 0.5, ts = (t + 0.75) % 1.0, th = t % 0.25; if (tb < 0.18) {
                    double v = 0.55 * Math.exp(-tb * 14)
                            * Math.sin(2 * Math.PI * (120 * Math.exp(-tb * 18) + 45) * tb); L += v; R += v;
                }
                if (ts < 0.12) {
                    double v = 0.22 * Math.exp(-ts * 30) * (acak.nextDouble() * 2 - 1); L += v; R += v * 0.8;
                }
                if (th < 0.05) {
                    double v = 0.10 * Math.exp(-th * 80) * (acak.nextDouble() * 2 - 1); L += v * 0.7; R += v;
                }
                ntLagu[i * 2] = (float) (L * 0.62); ntLagu[i * 2 + 1] = (float) (R * 0.62);
            }
        }
        double[] ntEnvLagu = ntEnv.apply(ntLagu); // envelope stabil, RMS ~asli, durasi tepat
        java.util.function.BiFunction<Double, Double, float[]> ntAliranLagu = (nadaF, tempoF) -> {
            MesinAliranNadaMulti m = new MesinAliranNadaMulti(fs); m.mulaiDari(0);
            java.util.List<float[]> potong = new java.util.ArrayList<>(); float[] keluar = new float[4096 * 2];
            int pos = 0, total = 0, fr = ntLagu.length / 2; while (true) {
                if (pos < fr) {
                    int nn = Math.min(4096, fr - pos); m.tulis(Arrays.copyOfRange(ntLagu, pos * 2, (pos + nn) * 2), nn); pos += nn;
                } else m.habis(); int d; boolean ada = false; while ((d = m.ambil(keluar, 4096, nadaF, tempoF)) > 0) {
                    potong.add(Arrays.copyOf(keluar, d * 2)); total += d; ada = true;
                }
                if (m.tuntas() || (pos >= fr && !ada)) break;
            }
            float[] out = new float[total * 2]; int o = 0;
            for (float[] pp : potong) { System.arraycopy(pp, 0, out, o, pp.length); o += pp.length; } return out;
        };
        for (double[] kt : new double[][]{{-5, 1}, {5, 1}, {0, 0.5}, {0, 1.5}}) {
            float[] eks = MesinAudio.nadaTempo(ntLagu, fs, kt[0], kt[1]);
            float[] ali = ntAliranLagu.apply(Math.pow(2, kt[0] / 12), kt[1]);
            for (float[] out : new float[][]{eks, ali}) {
                double[] e = ntEnv.apply(out); double rmsR = MesinAudio.rms(out) / MesinAudio.rms(ntLagu);
                double durR = out.length / (double) ntLagu.length * kt[1];
                cek(e[0] <= ntEnvLagu[0] + 0.2 && e[0] >= ntEnvLagu[0] - 0.75 && rmsR >= 0.94 && rmsR <= 1.03
                                && MesinAudio.puncak(out) <= MesinAudio.puncak(ntLagu) + 1e-6 && Math.abs(durR - 1) < 0.01,
                        "lagu " + (out == eks ? "ekspor" : "aliran") + " nada " + kt[0]
                                + " tempo " + kt[1] + " envStd " + e[0] + "/" + ntEnvLagu[0]
                                + " RMSx" + rmsR + " puncak " + MesinAudio.puncak(out) + " durx" + durR);
            }
            // Aliran multi-pita envelope-nya sedikit lebih halus
            // dari ekspor (beda terukur maks 0,32 dB pada nada -5,
            // arahnya lebih tenang bukan lebih berdenyut) dan RMS
            // adaptifnya dalam 4% ekspor; ekspor sendiri persis
            // 1,000x asli (uji level persis di bawah).
            cek(Math.abs(MesinAudio.rms(ali) / MesinAudio.rms(eks) - 1) < 0.04 && ntEnv.apply(ali)[0] <= ntEnv.apply(eks)[0] + 0.25
                            && ntEnv.apply(ali)[0] >= ntEnv.apply(eks)[0] - 0.35,
                    "lagu aliran=ekspor nada " + kt[0] + " tempo " + kt[1]
                            + " RMS " + MesinAudio.rms(ali) + "/" + MesinAudio.rms(eks));
        }
        // Level ekspor PERSIS asli (suara tidak boleh rendah):
        // RMS 1,000x dan puncak tidak melebihi asli di semua
        // nada/tempo, bukan sekadar "cukup keras".
        for (double[] kt : new double[][]{{3, 1}, {-3, 1}, {5, 1}, {-5, 1}, {0, 0.5}, {0, 0.75}, {0, 1.5}, {3, 0.75}}) {
            float[] out = MesinAudio.nadaTempo(ntLagu, fs, kt[0], kt[1]);
            double rmsR = MesinAudio.rms(out) / MesinAudio.rms(ntLagu);
            cek(rmsR >= 0.99 && rmsR <= 1.01 && MesinAudio.puncak(out) <= MesinAudio.puncak(ntLagu) + 1e-6,
                    "level persis asli nada " + kt[0] + " tempo " + kt[1] + " RMSx" + rmsR + " puncak "
                            + MesinAudio.puncak(out) + "/" + MesinAudio.puncak(ntLagu));
        }
        // --- Regresi dua pita LR8 + koherensi (20 Des 2026) ---
        // Pola amplitudo harmonik vokal tunak 196 Hz berformant
        // 730/1090/2440 sesudah nada digeser harus mengikuti pola
        // aslinya (formant dipertahankan, silang pita tidak
        // meniadakan partial): std log rasio harmonik 1-12 terukur
        // 1,3 dB nada +/-2. Ambang 2,5 dB.
        float[] ntVokalTunak = new float[fs * 4];
        for (int i = 0; i < fs * 2; i++) {
            double t = i / (double) fs, v = 0;
            for (int h = 1; h <= 40 && 196.0 * h < 14000; h++) {
                double f = 196.0 * h;
                double g = 0.12 + Math.exp(-Math.pow((f - 730) / 160, 2)) + 0.7 * Math.exp(-Math.pow((f - 1090) / 200, 2)) + 0.45 * Math.exp(-Math.pow((f - 2440) / 320, 2));
                v += Math.sin(2 * Math.PI * f * t + 0.2 * h) * g / Math.pow(h, 0.7);
            }
            double e = Math.min(1, Math.min(i, fs * 2 - i) / (0.02 * fs));
            ntVokalTunak[i * 2] = ntVokalTunak[i * 2 + 1] = (float) (v * 0.18 * e);
        }
        for (double semi : new double[]{2, -2}) {
            float[] out = MesinAudio.pitch(ntVokalTunak, fs, semi);
            double f0 = 196 * Math.pow(2, semi / 12.0);
            double[] logR = new double[12];
            for (int h = 1; h <= 12; h++) logR[h - 1] = 0.5 * Math.log(MesinAudio.energiFrek(out, fs, f0 * h) / Math.max(1e-18, MesinAudio.energiFrek(ntVokalTunak, fs, 196.0 * h)));
            double[] urut = logR.clone(); Arrays.sort(urut);
            double med = urut[6], var = 0;
            for (double v : logR) var += (v - med) * (v - med);
            double stdDb = Math.sqrt(var / 12) * 20 / Math.log(10);
            cek(stdDb < 2.5, "pola harmonik vokal nada " + semi + " std " + stdDb + " dB");
        }
        // Pratinjau level persis sejak segmen pertama (gain awal +
        // tunda daya sejajar isi): RMS total 0,97-1,03, segmen
        // 0,5 detik pertama tidak melonjak di atas 1,07x asli.
        {
            float[] ali = ntAliranLagu.apply(Math.pow(2, 2.0 / 12), 1.0);
            double rmsR = MesinAudio.rms(ali) / MesinAudio.rms(ntLagu); double ei = 0, eo = 0; int seg = fs / 2;
            for (int i = 0; i < seg; i++) {
                ei += ntLagu[i * 2] * (double) ntLagu[i * 2] + ntLagu[i * 2 + 1] * (double) ntLagu[i * 2 + 1];
                eo += ali[i * 2] * (double) ali[i * 2] + ali[i * 2 + 1] * (double) ali[i * 2 + 1];
            }
            double segR = Math.sqrt(eo / Math.max(1e-18, ei));
            cek(rmsR >= 0.97 && rmsR <= 1.03 && segR < 1.07, "pratinjau nada +2 RMSx" + rmsR + " segmen pertama x" + segR);
        }
        // Ekspor tidak boleh memutar lingkaran semiliar kali di
        // bingkai pertama (pLalu -1e9 tanpa batas bawah): lagu
        // 2,5 detik nada +2 selesai jauh di bawah 6 detik.
        {
            long t0 = System.nanoTime(); MesinAudio.pitch(ntLagu, fs, 2); double ms = (System.nanoTime() - t0) / 1e6;
            cek(ms < 6000, "ekspor nada +2 lagu 2,5 detik " + ms + " ms");
        }
        // Stereo tidak mengembara: nada kiri 440 / kanan 660
        // harmonik, rasio RMS L/R per 50 ms std < 0,15 dB.
        {
            float[] ste = new float[fs * 4];
            for (int i = 0; i < fs * 2; i++) {
                double t = i / (double) fs, l = 0, r = 0;
                for (int h = 1; h <= 8; h++) {
                    l += Math.sin(2 * Math.PI * 440 * h * t) * 0.3 / h; r += Math.sin(2 * Math.PI * 660 * h * t + 0.5) * 0.2 / h;
                }
                ste[i * 2] = (float) l; ste[i * 2 + 1] = (float) r;
            }
            float[] out = MesinAudio.pitch(ste, fs, 2); java.util.List<Double> rasio = new java.util.ArrayList<>();
            int fr = out.length / 2, w = fs / 20;
            for (int st = fr / 5; st + w < fr * 4 / 5; st += w) {
                double el = 0, er = 0;
                for (int i = 0; i < w; i++) {
                    el += out[(st + i) * 2] * (double) out[(st + i) * 2];
                    er += out[(st + i) * 2 + 1] * (double) out[(st + i) * 2 + 1];
                }
                rasio.add(10 * Math.log10(el / Math.max(1e-18, er)));
            }
            double rata = rasio.stream().mapToDouble(d -> d).average().orElse(0);
            double std = Math.sqrt(rasio.stream().mapToDouble(d -> (d - rata) * (d - rata)).average().orElse(0));
            cek(std < 0.15, "stereo nada +2 rasio L/R std " + std + " dB");
        }
        // --- Ekspor: tulis berkas sungguhan lalu dekode balik ---
        // (sebab keluar-sendiri ada di lapisan Android; di sini
        // dibuktikan enkoder WAV/MP3/FLAC menghasilkan berkas
        // >0 yang bisa didekode balik dengan isi berarti.)
        java.io.File ntFolder = java.nio.file.Files .createTempDirectory("uji-ekspor").toFile();
        String[][] ntFormat = {{"wav"}, {"mp3"}, {"flac"}};
        for (String[] f : ntFormat) {
            byte[] isi = f[0].equals("wav") ? MesinBerkas.tulisWav(ntMusik, fs, 16) : f[0].equals("mp3")
                    ? MesinMp3.enkode(ntMusik, fs, 192) : MesinFlac.enkodeFlac(ntMusik, fs, 16, 12);
            java.io.File berkas = new java.io.File(ntFolder, "hasil." + f[0]); java.nio.file.Files.write(berkas.toPath(), isi);
            MesinDekodePcm.Hasil balik = MesinDekodePcm.dekode( java.nio.file.Files.readAllBytes(berkas.toPath()), f[0]);
            cek(berkas.length() > 1000 && balik.pcm != null && balik.pcm.length > fs && MesinAudio.rms(balik.pcm) > 0.05,
                    "ekspor " + f[0] + " tertulis " + berkas.length() + " byte, dekode balik " + balik.pcm.length / 2
                            + " frame RMS " + MesinAudio.rms(balik.pcm)); berkas.delete();
        }
        ntFolder.delete();
    }
}
