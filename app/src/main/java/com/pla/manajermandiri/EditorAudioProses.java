package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinAudio;

/** Rantai proses luring semua alat aktif editor audio untuk
 * ekspor/nada dering (urutan tahap persis lama). Pratinjau Putar
 * real time blok demi blok ada di EditorAudioPratinjau/MesinAliran,
 * tanpa contoh 60 detik. */
abstract class EditorAudioProses extends EditorAudioTab {
    // ================= proses semua alat aktif =================
    static final class Hasil { float[] pcm; int fs; boolean adaAlat; }

    /** Laporan kemajuan render 0..100 (persen render saja;
     *  pemanggil memetakan ke persen keseluruhan simpan).
     *  Dilaporkan sesudah tiap kelompok alat selesai dikerjakan,
     *  jadi persen mengikuti pekerjaan nyata, bukan pewaktu. */
    interface KemajuanRender { void lapor(int persenRender, String tahap); }

    /** Potret SELURUH keadaan editor pada satu saat: semua centang,
     *  semua nilai kolom, ruangan, target resample, arah 3D, dan
     *  crossover. Render membaca potret ini saja, tidak pernah
     *  keadaan hidup: dulu utas ekspor membaca c()/n() hidup di
     *  tengah jalan, jadi nilai yang berubah/terlepas sesudah
     *  Simpan ditekan (tanpa tanda proses, Bos menyentuh layar
     *  lagi) bisa membuat hasil sama seperti asli. */
    static final class Potret {
        final java.util.HashMap<String, Boolean> centang;
        final java.util.HashMap<String, Double> nilai;
        final int ruanganIdx, targetFsIdx;
        final boolean arahUpDown, xoAktif;
        final double[] xoF, xoV;

        Potret(java.util.HashMap<String, Boolean> centang,
               java.util.HashMap<String, Double> nilai,
               int ruanganIdx, int targetFsIdx, boolean arahUpDown,
               boolean xoAktif, double[] xoF, double[] xoV) {
            this.centang = centang; this.nilai = nilai;
            this.ruanganIdx = ruanganIdx; this.targetFsIdx = targetFsIdx;
            this.arahUpDown = arahUpDown; this.xoAktif = xoAktif;
            this.xoF = xoF; this.xoV = xoV;
        }

        boolean c(String kunci) {
            return Boolean.TRUE.equals(centang.get(kunci));
        }

        double n(String kunci) {
            Double v = nilai.get(kunci);
            return v == null ? 0 : v;
        }

        boolean aktif(String tab, String alat) { return c(tab) && c(alat); }

        double poinKecepatan() {
            return com.pla.manajermandiri.mesin.MesinKolomSaklar
                    .poinNadaKecepatan(n("kecepatan"));
        }

        double poinNada() {
            return com.pla.manajermandiri.mesin.MesinKolomSaklar
                    .poinNadaKecepatan(n("nada"));
        }

        boolean nadaKecepatanBukanNormal() {
            return Math.abs(poinKecepatan() - 100) > 0.001
                    || Math.abs(poinNada() - 100) > 0.001;
        }
    }

    /** Ambil potret keadaan di utas layar SEBELUM utas latar mulai.
     *  Nilai nada/kecepatan bukan normal memaksa tab_nada aktif di
     *  potret dan diselaraskan ke keadaan hidup, supaya pengaturan
     *  itu terbawa ekspor walau tab ditutup/pindah atau kotaknya
     *  terlepas sesudah nilai diubah. */
    Potret potretKeadaan() {
        java.util.HashMap<String, Boolean> centang =
                new java.util.HashMap<>(stateCentang);
        java.util.HashMap<String, Double> nilai =
                new java.util.HashMap<>(stateNilai);
        Potret potret = new Potret(centang, nilai, ruanganIdx,
                targetFsIdx, arahUpDown, xoAktif, xoF.clone(), xoV.clone());
        if (potret.nadaKecepatanBukanNormal()
                && !potret.c("tab_nada")) {
            centang.put("tab_nada", true);
            stateCentang.put("tab_nada", true);
        }
        return potret;
    }

    Hasil proses(float[] sumber, int fsAwal) {
        return proses(sumber, fsAwal, false, potretKeadaan(), null);
    }

    Hasil proses(float[] sumber, int fsAwal, boolean abaikanPotong,
                 Potret potret, KemajuanRender kemajuan) {
        // Serial: pratinjau, ekspor, dan nada dering tidak pernah
        // menjalankan vocoder bersamaan (akar memori habis/crash).
        synchronized (kunciProses) {
            return prosesDalam(sumber, fsAwal, abaikanPotong,
                    potret, kemajuan);
        }
    }

    private static void lapor(KemajuanRender kemajuan, int persen,
                              String tahap) {
        if (kemajuan != null) kemajuan.lapor(persen, tahap);
    }

    Hasil prosesDalam(float[] sumber, int fsAwal, boolean abaikanPotong,
                      Potret p, KemajuanRender kemajuan) {
        float[] cur = sumber;
        int f = fsAwal;
        lapor(kemajuan, 0, "Memproses audio");

        // Potong: centang tab adalah alatnya sendiri; persis lama,
        // potongan hanya berlaku bila Waktu Selesai bukan 00:00:00.
        if (!abaikanPotong && p.c("tab_potong") && p.n("potong_selesai") > 0) {
            cur = MesinAudio.potong(cur, f, Math.max(0, p.n("potong_mulai")),
                    p.n("potong_selesai"));
            if (cur.length == 0) cur = new float[2];
        }
        // Fade & Noise: pembersihan lebih dulu (fade diterapkan di akhir).
        if (p.aktif("tab_fade", "declick_on")) cur = deClick(cur);
        if (p.aktif("tab_fade", "dengung_on")) cur = kurangiDengung(cur, f);
        if (p.aktif("tab_fade", "desis_on")) cur = MesinAudio.kurangiDesis(cur, f);
        if (p.aktif("tab_fade", "highpass_on")) cur = MesinAudio.highPass(cur, f);
        // Watermark Suno centangnya SENDIRI (tanpa gerbang tab):
        // lowpass 16 kHz sungguhan, persis lama.
        if (p.c("watermark_on")) cur = MesinAudio.lowPassFrek(cur, f, 16000);
        if (p.aktif("tab_fade", "hening_on")) cur = hapusHeningUjung(cur, f);
        lapor(kemajuan, 8, "Memproses audio");

        // Dinamika
        if (p.aktif("tab_dinamika", "kompresor_on")) {
            // Poin penggeser lama -> fisik: threshold poin*0,6-60 dB,
            // ratio 1+poin*0,09, attack poin*2 ms, release poin*10 ms.
            double thPoin = jepit(p.n("threshold"), 0, 100);
            double raPoin = jepit(p.n("ratio"), 0, 100);
            double atPoin = jepit(p.n("attack"), 0, 100);
            double rePoin = jepit(p.n("release"), 0, 100);
            cur = kompresorSendiri(cur, f, thPoin * 0.6 - 60,
                    1 + raPoin * 0.09, jepit(atPoin * 2, 1, 200),
                    jepit(rePoin * 10, 50, 1000));
        }
        if (p.aktif("tab_dinamika", "multiband_on"))
            cur = MesinAudio.multibandIntensitas(cur, f, p.n("intensitas_mb"));
        if (p.aktif("tab_dinamika", "gate_on"))
            cur = MesinAudio.gerbangAmbang(cur, f, 0.02, 4, 5, 120);
        lapor(kemajuan, 16, "Memproses audio");

        // Nada & Kecepatan: centang tab adalah alatnya; penstabil ikut tab.
        // Kolom berisi poin skala 100: kecepatan (poin+100)/200 x,
        // nada (poin-100)/20 semitone; 100/100 = asli, tidak diolah sama
        // sekali. Hasil nada/kecepatan dijaga levelnya: puncak dan RMS
        // tidak boleh melewati sebelum tahap ini (hanya diturunkan,
        // tidak pernah dinormalisasi naik).
        if (p.c("tab_nada")) {
            // Cadangan 100 = normal: nilai tak sah tidak jadi 0 poin.
            double kecepatan = com.pla.manajermandiri.mesin
                    .MesinKolomSaklar.tempoDariPoin(p.n("kecepatan"));
            double nada = com.pla.manajermandiri.mesin
                    .MesinKolomSaklar.semitoneDariPoin(p.n("nada"));
            if (kecepatan != 1.0 || nada != 0) {
                lapor(kemajuan, 16, "Mengubah nada dan kecepatan");
                float[] sebelumNada = cur;
                double puncakAwal = MesinAudio.puncak(cur);
                double rmsAwal = MesinAudio.rms(cur);
                // SATU lintasan phase vocoder untuk nada+kecepatan
                // sekaligus (bukan tempo lalu nada dua kali olah).
                cur = MesinAudio.nadaTempo(cur, f, nada, kecepatan);
                cur = MesinAudio.jagaLevel(cur, puncakAwal, rmsAwal);
                // Bukti terukur sebelum berkas ditulis: pengaturan
                // bukan normal tetapi hasil identik asli berarti
                // pengaturan tidak masuk render; gagal jujur,
                // jangan tulis asli menyamar hasil edit.
                periksaHasilNada(sebelumNada, cur, nada, kecepatan,
                        rmsAwal);
            }
            if (p.c("penstabil") && nada != 0)
                cur = MesinAudio.limiterLangit(agc(cur, f), 0.95, 5, 80);
        }
        lapor(kemajuan, 45, "Memproses audio");

        // Vokal Pro
        if (p.aktif("tab_vokal", "doubler_on")) cur = doubler(cur, f);
        if (p.aktif("tab_vokal", "whisper_on")) cur = whisper(cur, f);
        if (p.aktif("tab_vokal", "breath_on"))
            cur = MesinAudio.gerbangAmbang(cur, f, 0.015, 3, 3, 90);
        if (p.aktif("tab_vokal", "deesser_on")) cur = MesinAudio.deEsser(cur, f);
        if (p.aktif("tab_vokal", "chorus_on")) cur = MesinAudio.chorus(cur, f);
        if (p.aktif("tab_vokal", "karaoke_on")) cur = MesinAudio.karaoke(cur);
        if (p.aktif("tab_vokal", "autotune_on") && p.n("autotune") > 0)
            cur = jaga(cur, autoTune(cur, f, jepit(p.n("autotune"), 0, 100)));
        lapor(kemajuan, 55, "Memproses audio");

        // Efek Spesial
        if (p.aktif("tab_spesial", "robot_on")) cur = MesinAudio.phaser(cur, f, 0.4);
        if (p.aktif("tab_spesial", "chipmunk_on"))
            cur = jaga(cur, MesinAudio.pitchFaktor(cur, f, 1.5));
        if (p.aktif("tab_spesial", "deep_on"))
            cur = jaga(cur, MesinAudio.pitchFaktor(cur, f, 0.8));
        if (p.aktif("tab_spesial", "telepon_on")) cur = MesinAudio.bandpass(cur, f, 300, 3000);
        if (p.aktif("tab_spesial", "radio_on"))
            cur = MesinAudio.kompresorAmbang(
                    MesinAudio.volume(MesinAudio.bandpass(cur, f, 400, 3400),
                            20 * Math.log10(1.3)), f, 0.5, 4, 20, 250);
        if (p.aktif("tab_spesial", "delapan_d_on")) cur = MesinAudio.delapanD(cur, f, 0.125);
        // Tape Stop lama: perlambatan SELURUH berkas (atempo 0.3).
        if (p.aktif("tab_spesial", "tape_on"))
            cur = jaga(cur, MesinAudio.tempo(cur, f, 30));
        if (p.aktif("tab_spesial", "vinyl_on")) cur = vinyl(cur, f);
        lapor(kemajuan, 65, "Memproses audio");

        // EQ & Master: volume, mastering SEBELUM EQ (persis lama),
        // EQ 16 pita sungguhan, limiter (0% tidak bekerja).
        boolean doronganGain = false;
        if (p.aktif("tab_eq", "volume_on")) {
            double persen = jepit(p.n("volume"), 0, 200);
            if (persen != 100) {
                double db = persen <= 0 ? -60 : 20 * Math.log10(persen / 100.0);
                if (db > 0) doronganGain = true;
                cur = MesinAudio.volume(cur, db);
            }
        }
        boolean masteringNyala = p.aktif("tab_eq", "mastering_on")
                && p.n("mastering") > 0;
        if (masteringNyala) {
            doronganGain = true;
            cur = MesinAudio.masteringPersen(cur, f, p.n("mastering"));
        }
        if (p.aktif("tab_eq", "eq_on")) {
            double[] db16 = new double[16];
            for (int i = 0; i < 16; i++) {
                db16[i] = jepit(p.n("eq" + i), 0, 30) - 15; // poin 15 = 0 dB
                if (db16[i] > 0) doronganGain = true;
            }
            cur = MesinAudio.equalizer16(cur, f, db16);
        }
        boolean limiterNyala = p.aktif("tab_eq", "limiter_on") && p.n("limiter") > 0;
        if (limiterNyala) {
            cur = MesinAudio.limiterPersen(cur, p.n("limiter"));
        } else if (p.aktif("tab_eq", "limiter_pengaman") && doronganGain) {
            cur = MesinAudio.limiterLangit(cur, 0.95, 5, 80);
        }
        // Ruangan mastering tersimpan: hanya bila mastering > 0.
        if (masteringNyala && p.ruanganIdx >= 1 && p.ruanganIdx <= 4) {
            double[][] spec = {{0.9, 12, 7500, 0.22}, {1.6, 20, 6500, 0.28},
                    {2.6, 32, 5200, 0.34}, {3.8, 45, 4200, 0.40}};
            double[] sp = spec[p.ruanganIdx - 1];
            cur = MesinAudio.gemaRuangan(cur, f, sp[0], (int) sp[1], sp[2], sp[3]);
        }

        lapor(kemajuan, 75, "Memproses audio");

        // Stereo
        // Nilai netral tidak diolah sama sekali (hasil identik asli).
        if (p.aktif("tab_stereo", "panning_on") && jepit(p.n("panning"), 0, 200) != 100)
            cur = MesinAudio.panning(cur, jepit(p.n("panning"), 0, 200) - 100);
        if (p.aktif("tab_stereo", "lebar_on") && p.n("lebar") > 0)
            cur = MesinAudio.pelebaranStereo(cur, jepit(p.n("lebar"), 0, 200));
        if (p.aktif("tab_stereo", "tukar_kanal")) cur = MesinAudio.tukarKanal(cur);

        // Stereo Pro
        if (p.aktif("tab_stereopro", "enhancer_on") && p.n("enhancer") > 0)
            cur = MesinAudio.pelebaranStereo(cur, jepit(p.n("enhancer"), 0, 100));
        if (p.aktif("tab_stereopro", "widener_on")
                && (jepit(p.n("mid"), 0, 100) != 50
                        || jepit(p.n("side"), 0, 100) != 50))
            // Poin 50 = 100 persen (penggeser lama max 100).
            cur = midSide(cur, jepit(p.n("mid"), 0, 100) * 2 / 100.0,
                    jepit(p.n("side"), 0, 100) * 2 / 100.0);

        // Loudness
        if (p.aktif("tab_loudness", "loud_norm"))
            cur = MesinAudio.normalisasiLufs(cur, f, -14, -1.5);
        else if (p.aktif("tab_loudness", "loud_peak"))
            // Peak Normalize sesuai labelnya: puncak tepat -1 dBTP,
            // hanya bila kotak ini dicentang.
            cur = peakNormalize(cur, -1.0);
        if (p.aktif("tab_loudness", "loud_agc")) cur = agc(cur, f);

        // Echo & Reverb: Eko dan Gema tombolnya sendiri-sendiri.
        if (p.aktif("tab_eko", "eko_on"))
            cur = MesinAudio.ekoStudio(cur, f, (int) p.n("delay"), p.n("feedback"));
        if (p.aktif("tab_eko", "gema_on")) {
            double ukuran = jepit(p.n("ukuran_ruangan"), 0, 100);
            double lembut = jepit(p.n("kelembutan_gema"), 0, 100);
            // Ukuran 0 = senyap (tidak ada gema), persis lama.
            // Pemetaan sama persis pratinjau (satu sumber di
            // MesinReverbKonvolusi): gema menggema, predelay
            // memisahkan suara asli, ekor terang meluruh panjang.
            if (ukuran > 0) {
                cur = MesinAudio.gemaRuangan(cur, f,
                        com.pla.manajermandiri.mesin.MesinReverbKonvolusi
                                .ekorDariUkuran(ukuran),
                        com.pla.manajermandiri.mesin.MesinReverbKonvolusi
                                .predelayDariUkuran(ukuran),
                        com.pla.manajermandiri.mesin.MesinReverbKonvolusi
                                .lpDariLembut(lembut),
                        com.pla.manajermandiri.mesin.MesinReverbKonvolusi
                                .basahDariUkuran(ukuran));
            }
        }

        // 3D/Spatial: centang tab adalah alatnya sendiri.
        if (p.c("tab_3d") && p.n("intensitas_3d") > 0) {
            double hz = jepit(p.n("rotasi"), 0.10, 2.0);
            float[] basah = p.arahUpDown ? naikTurun(cur, f, hz)
                    : MesinAudio.delapanD(cur, f, hz);
            cur = campur(cur, basah, jepit(p.n("intensitas_3d"), 0, 100) / 100.0);
        }

        // Crossover 4-Way dari deretan alat (saklar tersimpan di prefs).
        if (p.xoAktif) {
            for (double v : p.xoV) if (v > 0) doronganGain = true;
            cur = MesinAudio.crossoverEditor(cur, f, p.xoF.clone(), p.xoV.clone());
        }

        // Fade di akhir rantai.
        if (p.aktif("tab_fade", "fade_on")
                && (p.n("fade_in") > 0 || p.n("fade_out") > 0))
            cur = MesinAudio.fade(cur, f, jepit(p.n("fade_in"), 0, 10),
                    jepit(p.n("fade_out"), 0, 10));

        lapor(kemajuan, 90, "Memproses audio");

        // Resample: centang TAB saja sudah bekerja (persis lama);
        // SoX hanya memilih resampler bermutu tinggi.
        if (p.c("tab_resample")) {
            int target = TARGET_FS[p.targetFsIdx];
            if (target != f) {
                cur = p.c("sox_on")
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
        lapor(kemajuan, 98, "Memproses audio");
        Hasil h = new Hasil();
        h.adaAlat = cur != sumber;
        h.pcm = h.adaAlat
                ? MesinAudio.penahanPuncak(cur, MesinAudio.LANGIT_AMAN)
                : cur;
        h.fs = f;
        lapor(kemajuan, 100, "Memproses audio");
        return h;
    }

    /** Hasil nada/kecepatan bukan normal harus terbukti berbeda
     *  terukur dari masukannya: durasi mengikuti tempo dan/atau
     *  beda PCM nyata. Identik persis (panjang sama dan sampel
     *  contoh sama) atau tempo jauh dari durasi harapan tanpa
     *  beda PCM berarti pengaturan tidak masuk render. Sumber
     *  senyap dikecualikan untuk beda PCM: nada dari senyap
     *  memang tetap senyap. */
    static void periksaHasilNada(float[] sebelum, float[] sesudah,
                                 double nada, double kecepatan,
                                 double rmsAwal) {
        if (sebelum == null || sesudah == null || sesudah.length == 0)
            throw new IllegalStateException("hasil mengubah nada dan "
                    + "kecepatan kosong, berkas tidak ditulis");
        int tumpang = Math.min(sebelum.length, sesudah.length);
        int langkah = Math.max(1, tumpang / 200000);
        double bedaKuadrat = 0;
        double bedaTerbesar = 0;
        long contoh = 0;
        for (int i = 0; i < tumpang; i += langkah) {
            double beda = sesudah[i] - sebelum[i];
            bedaKuadrat += beda * beda;
            bedaTerbesar = Math.max(bedaTerbesar, Math.abs(beda));
            contoh++;
        }
        double rmsBeda = contoh == 0 ? 0
                : Math.sqrt(bedaKuadrat / contoh);
        boolean senyap = rmsAwal < 1e-6;
        boolean pcmIdentik = bedaTerbesar <= 1e-6;
        boolean pcmBedaNyata = !senyap
                && rmsBeda > Math.max(1e-5, rmsAwal * 0.01);
        double rasioDurasi = sebelum.length == 0 ? 1
                : (double) sesudah.length / sebelum.length;
        double rasioHarapan = 1.0 / kecepatan;
        double toleransi = Math.max(0.03,
                8192.0 / Math.max(1, sebelum.length));
        boolean durasiSesuai = Math.abs(rasioDurasi - rasioHarapan)
                <= toleransi;
        boolean identikPersis = sesudah.length == sebelum.length
                && pcmIdentik && !senyap;
        boolean tempoTidakMasuk = Math.abs(kecepatan - 1.0) >= 0.02
                && !durasiSesuai && !pcmBedaNyata && !senyap;
        if (identikPersis || tempoTidakMasuk)
            throw new IllegalStateException("pengaturan nada "
                    + (nada >= 0 ? "+" : "") + nada + " semitone dan "
                    + "kecepatan " + kecepatan + "x tidak masuk ke "
                    + "hasil render (hasil sama seperti asli), "
                    + "berkas tidak ditulis");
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
