package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinAudio;

/** Rantai proses luring semua alat aktif editor audio untuk
 * ekspor/nada dering (urutan tahap persis lama). Pratinjau Putar
 * real time blok demi blok ada di EditorAudioPratinjau/MesinAliran,
 * tanpa contoh 60 detik. */
abstract class EditorAudioProses extends EditorAudioTab {
    // ================= proses semua alat aktif =================
    static final class Hasil { float[] pcm; int fs; boolean adaAlat; }

    Hasil proses(float[] sumber, int fsAwal) {
        return proses(sumber, fsAwal, false);
    }

    Hasil proses(float[] sumber, int fsAwal, boolean abaikanPotong) {
        // Serial: pratinjau, ekspor, dan nada dering tidak pernah
        // menjalankan vocoder bersamaan (akar memori habis/crash).
        synchronized (kunciProses) {
            return prosesDalam(sumber, fsAwal, abaikanPotong);
        }
    }

    Hasil prosesDalam(float[] sumber, int fsAwal, boolean abaikanPotong) {
        float[] cur = sumber;
        int f = fsAwal;

        // Potong: centang tab adalah alatnya sendiri; persis lama,
        // potongan hanya berlaku bila Waktu Selesai bukan 00:00:00.
        if (!abaikanPotong && c("tab_potong") && n("potong_selesai") > 0) {
            cur = MesinAudio.potong(cur, f, Math.max(0, n("potong_mulai")),
                    n("potong_selesai"));
            if (cur.length == 0) cur = new float[2];
        }
        // Fade & Noise: pembersihan lebih dulu (fade diterapkan di akhir).
        if (aktif("tab_fade", "declick_on")) cur = deClick(cur);
        if (aktif("tab_fade", "dengung_on")) cur = kurangiDengung(cur, f);
        if (aktif("tab_fade", "desis_on")) cur = MesinAudio.kurangiDesis(cur, f);
        if (aktif("tab_fade", "highpass_on")) cur = MesinAudio.highPass(cur, f);
        // Watermark Suno centangnya SENDIRI (tanpa gerbang tab):
        // lowpass 16 kHz sungguhan, persis lama.
        if (c("watermark_on")) cur = MesinAudio.lowPassFrek(cur, f, 16000);
        if (aktif("tab_fade", "hening_on")) cur = hapusHeningUjung(cur, f);

        // Dinamika
        if (aktif("tab_dinamika", "kompresor_on")) {
            // Poin penggeser lama -> fisik: threshold poin*0,6-60 dB,
            // ratio 1+poin*0,09, attack poin*2 ms, release poin*10 ms.
            double thPoin = jepit(n("threshold"), 0, 100);
            double raPoin = jepit(n("ratio"), 0, 100);
            double atPoin = jepit(n("attack"), 0, 100);
            double rePoin = jepit(n("release"), 0, 100);
            cur = kompresorSendiri(cur, f, thPoin * 0.6 - 60,
                    1 + raPoin * 0.09, jepit(atPoin * 2, 1, 200),
                    jepit(rePoin * 10, 50, 1000));
        }
        if (aktif("tab_dinamika", "multiband_on"))
            cur = MesinAudio.multibandIntensitas(cur, f, n("intensitas_mb"));
        if (aktif("tab_dinamika", "gate_on"))
            cur = MesinAudio.gerbangAmbang(cur, f, 0.02, 4, 5, 120);

        // Nada & Kecepatan: centang tab adalah alatnya; penstabil ikut tab.
        // Kolom berisi poin penggeser lama: kecepatan (poin+50)/100 x,
        // nada (poin-50)/10 semitone; 50/50 = asli, tidak diolah sama
        // sekali. Hasil nada/kecepatan dijaga levelnya: puncak dan RMS
        // tidak boleh melewati sebelum tahap ini (hanya diturunkan,
        // tidak pernah dinormalisasi naik).
        if (c("tab_nada")) {
            // Cadangan 50 = normal: nilai tak sah tidak jadi 0 poin.
            double kecepatan = (com.pla.manajermandiri.mesin
                    .MesinKolomSaklar.jepitAman(n("kecepatan"), 0, 100, 50)
                    + 50) / 100.0;
            double nada = (com.pla.manajermandiri.mesin
                    .MesinKolomSaklar.jepitAman(n("nada"), 0, 100, 50)
                    - 50) / 10.0;
            if (kecepatan != 1.0 || nada != 0) {
                double puncakAwal = MesinAudio.puncak(cur);
                double rmsAwal = MesinAudio.rms(cur);
                // SATU lintasan phase vocoder untuk nada+kecepatan
                // sekaligus (bukan tempo lalu nada dua kali olah).
                cur = MesinAudio.nadaTempo(cur, f, nada, kecepatan);
                cur = MesinAudio.jagaLevel(cur, puncakAwal, rmsAwal);
            }
            if (c("penstabil") && nada != 0)
                cur = MesinAudio.limiterLangit(agc(cur, f), 0.95, 5, 80);
        }

        // Vokal Pro
        if (aktif("tab_vokal", "doubler_on")) cur = doubler(cur, f);
        if (aktif("tab_vokal", "whisper_on")) cur = whisper(cur, f);
        if (aktif("tab_vokal", "breath_on"))
            cur = MesinAudio.gerbangAmbang(cur, f, 0.015, 3, 3, 90);
        if (aktif("tab_vokal", "deesser_on")) cur = MesinAudio.deEsser(cur, f);
        if (aktif("tab_vokal", "chorus_on")) cur = MesinAudio.chorus(cur, f);
        if (aktif("tab_vokal", "karaoke_on")) cur = MesinAudio.karaoke(cur);
        if (aktif("tab_vokal", "autotune_on") && n("autotune") > 0)
            cur = jaga(cur, autoTune(cur, f, jepit(n("autotune"), 0, 100)));

        // Efek Spesial
        if (aktif("tab_spesial", "robot_on")) cur = MesinAudio.phaser(cur, f, 0.4);
        if (aktif("tab_spesial", "chipmunk_on"))
            cur = jaga(cur, MesinAudio.pitchFaktor(cur, f, 1.5));
        if (aktif("tab_spesial", "deep_on"))
            cur = jaga(cur, MesinAudio.pitchFaktor(cur, f, 0.8));
        if (aktif("tab_spesial", "telepon_on")) cur = MesinAudio.bandpass(cur, f, 300, 3000);
        if (aktif("tab_spesial", "radio_on"))
            cur = MesinAudio.kompresorAmbang(
                    MesinAudio.volume(MesinAudio.bandpass(cur, f, 400, 3400),
                            20 * Math.log10(1.3)), f, 0.5, 4, 20, 250);
        if (aktif("tab_spesial", "delapan_d_on")) cur = MesinAudio.delapanD(cur, f, 0.125);
        // Tape Stop lama: perlambatan SELURUH berkas (atempo 0.3).
        if (aktif("tab_spesial", "tape_on"))
            cur = jaga(cur, MesinAudio.tempo(cur, f, 30));
        if (aktif("tab_spesial", "vinyl_on")) cur = vinyl(cur, f);

        // EQ & Master: volume, mastering SEBELUM EQ (persis lama),
        // EQ 16 pita sungguhan, limiter (0% tidak bekerja).
        boolean doronganGain = false;
        if (aktif("tab_eq", "volume_on")) {
            double persen = jepit(n("volume"), 0, 200);
            if (persen != 100) {
                double db = persen <= 0 ? -60 : 20 * Math.log10(persen / 100.0);
                if (db > 0) doronganGain = true;
                cur = MesinAudio.volume(cur, db);
            }
        }
        boolean masteringNyala = aktif("tab_eq", "mastering_on")
                && n("mastering") > 0;
        if (masteringNyala) {
            doronganGain = true;
            cur = MesinAudio.masteringPersen(cur, f, n("mastering"));
        }
        if (aktif("tab_eq", "eq_on")) {
            double[] db16 = new double[16];
            for (int i = 0; i < 16; i++) {
                db16[i] = jepit(n("eq" + i), 0, 30) - 15; // poin 15 = 0 dB
                if (db16[i] > 0) doronganGain = true;
            }
            cur = MesinAudio.equalizer16(cur, f, db16);
        }
        boolean limiterNyala = aktif("tab_eq", "limiter_on") && n("limiter") > 0;
        if (limiterNyala) {
            cur = MesinAudio.limiterPersen(cur, n("limiter"));
        } else if (aktif("tab_eq", "limiter_pengaman") && doronganGain) {
            cur = MesinAudio.limiterLangit(cur, 0.95, 5, 80);
        }
        // Ruangan mastering tersimpan: hanya bila mastering > 0.
        if (masteringNyala && ruanganIdx >= 1 && ruanganIdx <= 4) {
            double[][] spec = {{0.9, 12, 7500, 0.22}, {1.6, 20, 6500, 0.28},
                    {2.6, 32, 5200, 0.34}, {3.8, 45, 4200, 0.40}};
            double[] sp = spec[ruanganIdx - 1];
            cur = MesinAudio.gemaRuangan(cur, f, sp[0], (int) sp[1], sp[2], sp[3]);
        }

        // Stereo
        // Nilai netral tidak diolah sama sekali (hasil identik asli).
        if (aktif("tab_stereo", "panning_on") && jepit(n("panning"), 0, 200) != 100)
            cur = MesinAudio.panning(cur, jepit(n("panning"), 0, 200) - 100);
        if (aktif("tab_stereo", "lebar_on") && n("lebar") > 0)
            cur = MesinAudio.pelebaranStereo(cur, jepit(n("lebar"), 0, 200));
        if (aktif("tab_stereo", "tukar_kanal")) cur = MesinAudio.tukarKanal(cur);

        // Stereo Pro
        if (aktif("tab_stereopro", "enhancer_on") && n("enhancer") > 0)
            cur = MesinAudio.pelebaranStereo(cur, jepit(n("enhancer"), 0, 100));
        if (aktif("tab_stereopro", "widener_on")
                && (jepit(n("mid"), 0, 100) != 50
                        || jepit(n("side"), 0, 100) != 50))
            // Poin 50 = 100 persen (penggeser lama max 100).
            cur = midSide(cur, jepit(n("mid"), 0, 100) * 2 / 100.0,
                    jepit(n("side"), 0, 100) * 2 / 100.0);

        // Loudness
        if (aktif("tab_loudness", "loud_norm"))
            cur = MesinAudio.normalisasiLufs(cur, f, -14, -1.5);
        else if (aktif("tab_loudness", "loud_peak"))
            // Peak Normalize sesuai labelnya: puncak tepat -1 dBTP,
            // hanya bila kotak ini dicentang.
            cur = peakNormalize(cur, -1.0);
        if (aktif("tab_loudness", "loud_agc")) cur = agc(cur, f);

        // Echo & Reverb: Eko dan Gema tombolnya sendiri-sendiri.
        if (aktif("tab_eko", "eko_on"))
            cur = MesinAudio.ekoStudio(cur, f, (int) n("delay"), n("feedback"));
        if (aktif("tab_eko", "gema_on")) {
            double ukuran = jepit(n("ukuran_ruangan"), 0, 100);
            double lembut = jepit(n("kelembutan_gema"), 0, 100);
            // Ukuran 0 = senyap (tidak ada gema), persis lama.
            if (ukuran > 0) {
                double ekor = 0.4 + (ukuran / 100.0) * 2.6;
                int predelay = 8 + (int) (ukuran * 0.35);
                double lp = 9000 - lembut * 55;
                double basah = 0.15 + ukuran * 0.0035;
                cur = MesinAudio.gemaRuangan(cur, f, ekor, predelay, lp, basah);
            }
        }

        // 3D/Spatial: centang tab adalah alatnya sendiri.
        if (c("tab_3d") && n("intensitas_3d") > 0) {
            double hz = jepit(n("rotasi"), 0.10, 2.0);
            float[] basah = arahUpDown ? naikTurun(cur, f, hz)
                    : MesinAudio.delapanD(cur, f, hz);
            cur = campur(cur, basah, jepit(n("intensitas_3d"), 0, 100) / 100.0);
        }

        // Crossover 4-Way dari deretan alat (saklar tersimpan di prefs).
        if (xoAktif) {
            for (double v : xoV) if (v > 0) doronganGain = true;
            cur = MesinAudio.crossoverEditor(cur, f, xoF.clone(), xoV.clone());
        }

        // Fade di akhir rantai.
        if (aktif("tab_fade", "fade_on")
                && (n("fade_in") > 0 || n("fade_out") > 0))
            cur = MesinAudio.fade(cur, f, jepit(n("fade_in"), 0, 10),
                    jepit(n("fade_out"), 0, 10));

        // Resample: centang TAB saja sudah bekerja (persis lama);
        // SoX hanya memilih resampler bermutu tinggi.
        if (c("tab_resample")) {
            int target = TARGET_FS[targetFsIdx];
            if (target != f) {
                cur = c("sox_on")
                        ? MesinAudio.resampleBerkualitas(cur, f, target)
                        : MesinAudio.resample(cur, f, target);
                f = target;
            }
        }
        // Gain staging akhir: tanpa alat yang benar-benar mengolah,
        // cur masih referensi sumber yang sama -> hasil identik persis
        // (puncak/RMS sama, tidak disentuh). Bila ada alat mengolah,
        // penahan puncak lookahead langit -1 dBTP memastikan tidak
        // ada sampel jenuh/pecah, berapa pun gain bertumpuknya
        // (volume 200 + makeup mastering + EQ + crossover + eko).
        // Penahan hanya menurunkan puncak di atas langit; normalisasi
        // naik hanya dari kotak Loudness yang dicentang sendiri.
        Hasil h = new Hasil();
        h.adaAlat = cur != sumber;
        h.pcm = h.adaAlat
                ? MesinAudio.penahanPuncak(cur, MesinAudio.LANGIT_AMAN)
                : cur;
        h.fs = f;
        return h;
    }

    /** Jaga puncak/RMS hasil tahap nada/tempo tidak melewati masukannya. */
    static float[] jaga(float[] sebelum, float[] sesudah) {
        return MesinAudio.jagaLevel(sesudah, MesinAudio.puncak(sebelum),
                MesinAudio.rms(sebelum));
    }

    static double jepit(double v, double lo, double hi) {
        return com.pla.manajermandiri.mesin.MesinKolomSaklar
                .jepitAman(v, lo, hi, lo);
    }
}
