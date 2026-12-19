package com.pla.manajermandiri;

import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;

/** Isi 13 tab editor audio, satu metode per tab/alat: ubah satu tab hanya
 * di metodenya, tab lain tidak ikut tersentuh. Kelas induk EditorAudioActivity. */
abstract class EditorAudioTab extends EditorAudioDasar {
    // ================= isi 13 tab persis pla-Manager lama =================
    void gambarTab(LinearLayout isi, int tab) {
        switch (tab) {
            case 0: gambarTabPotong(isi); break;
            case 1: gambarTabNadaKecepatan(isi); break;
            case 2: gambarTabEqMaster(isi); break;
            case 3: gambarTabStereo(isi); break;
            case 4: gambarTabLoudness(isi); break;
            case 5: gambarTabDinamika(isi); break;
            case 6: gambarTabResample(isi); break;
            case 7: gambarTabStereoPro(isi); break;
            case 8: gambarTabVokalPro(isi); break;
            case 9: gambarTabEfekSpesial(isi); break;
            case 10: gambarTabEkoGema(isi); break;
            case 11: gambarTabFadeNoise(isi); break;
            case 12: gambarTabTigaDimensi(isi); break;
        }
    }

    // Tab 0: Potong: pemilih waktu JJ:MM:DD persis lama
    void gambarTabPotong(LinearLayout isi) {
        centang(isi, "tab_potong", "Aktifkan Tab Potong");
        Ui.teks(this, isi, "Waktu Mulai:");
        tombolPilihan(isi, formatJam(n("potong_mulai")), b ->
                dialogPilihWaktu("Waktu Mulai", "potong_mulai", b));
        Ui.teks(this, isi, "Waktu Selesai:");
        tombolPilihan(isi, formatJam(n("potong_selesai")), b ->
                dialogPilihWaktu("Waktu Selesai", "potong_selesai", b));
    }

    // Tab 1: Nada & Kecepatan
    void gambarTabNadaKecepatan(LinearLayout isi) {
        centang(isi, "tab_nada", "Aktifkan Nada dan Kecepatan");
        Ui.teks(this, isi, "Kolom angka di halaman ini bekerja bila kotak "
                + "di atas dicentang. Mengubah kolom akan mencentang "
                + "kotak itu sendiri, jadi boleh langsung mengubah angka. Nada "
                + "mengubah tinggi rendah suara tanpa mengubah kecepatan. "
                + "Kecepatan mengubah cepat lambat suara tanpa mengubah "
                + "nada. Angka 100 berarti normal, suara asli tidak "
                + "diubah. Di atas 100 lebih tinggi atau lebih cepat, "
                + "di bawah 100 lebih rendah atau lebih lambat.");
        Ui.teks(this, isi, "Mesin nada yang dipakai: mesin buatan sendiri. "
                + "Nada dan kecepatan tetap bisa diubah seperti biasa.");
        CheckBox cbPenstabil = centang(isi, "penstabil",
                "Penstabil Keras Suara setelah Nada Diubah");
        cbPenstabil.setContentDescription("Penstabil keras suara. Bila "
                + "dicentang, keras suara diratakan sesudah nada diubah "
                + "supaya tidak naik turun. Bawaan tidak dicentang.");
        kolom(isi, "kecepatan", "Kecepatan",
                "poin 0 sampai 200, 100 normal sama dengan 1,00x, "
                        + "di atas 100 lebih cepat, di bawah 100 lebih "
                        + "lambat, 0 sama dengan 0,50x, "
                        + "200 sama dengan 1,50x");
        kolom(isi, "nada", "Nada",
                "poin 0 sampai 200, 100 normal tidak berubah, "
                        + "di atas 100 lebih tinggi, di bawah 100 lebih "
                        + "rendah, 20 poin sama dengan 1 semitone, "
                        + "0 sama dengan -5 semitone, "
                        + "200 sama dengan +5 semitone");
    }

    // Tab 2: EQ & Master
    void gambarTabEqMaster(LinearLayout isi) {
        centang(isi, "tab_eq", "Aktifkan Tab EQ & Master");
        centang(isi, "volume_on", "Aktifkan Volume");
        kolom(isi, "volume", "Volume", "persen 0 sampai 200, 100 normal");
        centang(isi, "eq_on", "Aktifkan Equalizer 16 Pita");
        for (int i = 0; i < 16; i++)
            kolom(isi, "eq" + i, LABEL_EQ16[i],
                    "poin 0 sampai 30, 15 normal 0 dB, "
                            + "0 sama dengan -15 dB, 30 sama dengan +15 dB");
        centang(isi, "mastering_on", "Aktifkan Mastering");
        kolom(isi, "mastering", "Mastering", "persen 0 sampai 100, 0 mati");
        centang(isi, "limiter_on", "Aktifkan Limiter");
        kolom(isi, "limiter", "Limiter", "persen 0 sampai 100, 0 mati");
        centang(isi, "limiter_pengaman",
                "Limiter Pengaman Otomatis (hanya bekerja bila dicentang, "
                        + "saat ada dorongan gain tanpa limiter)");
        Ui.teks(this, isi, "Ruangan Mastering:");
        Button bRuangan = tombolPilihan(isi, RUANGAN[ruanganIdx], b -> {
            ruanganIdx = (ruanganIdx + 1) % RUANGAN.length;
            perbaruiLabel(b, RUANGAN[ruanganIdx]);
            b.setContentDescription("Pilihan ruangan mastering, kini "
                    + RUANGAN[ruanganIdx]);
            Ui.prefs(this).edit()
                    .putInt("mastering_room", ruanganIdx).apply();
            tandaiKotor();
        });
        bRuangan.setContentDescription("Pilihan ruangan mastering, kini "
                + RUANGAN[ruanganIdx]);
    }

    // Tab 3: Stereo
    void gambarTabStereo(LinearLayout isi) {
        centang(isi, "tab_stereo", "Aktifkan Tab Stereo");
        centang(isi, "panning_on", "Aktifkan Panning");
        kolom(isi, "panning", "Panning (Kiri/Kanan)",
                "poin 0 sampai 200, 100 tengah, 0 kiri penuh, 200 kanan penuh");
        centang(isi, "lebar_on", "Aktifkan Pelebaran Stereo");
        kolom(isi, "lebar", "Stereo Width (Pelebaran)", "persen 0 sampai 200, 0 mati");
        centang(isi, "tukar_kanal", "Tukar Kanal Kiri-Kanan (alat baru)");
    }

    // Tab 4: Loudness
    void gambarTabLoudness(LinearLayout isi) {
        centang(isi, "tab_loudness", "Aktifkan Tab Loudness");
        centang(isi, "loud_norm",
                "Normalisasi Loudness -14 LUFS (standar Spotify/YouTube)");
        centang(isi, "loud_peak",
                "Peak Normalize -1 dBTP (volume maksimal tanpa pecah)");
        centang(isi, "loud_agc", "AGC (Auto Gain Control — ratakan volume)");
        Ui.teks(this, isi, "Ukur Loudness Audio Asli:");
        Ui.tombol(this, isi, "Ukur Loudness", v -> ukurLoudness(isi));
        Ui.teks(this, isi, hasilLoudness);
    }

    // Tab 5: Dinamika
    void gambarTabDinamika(LinearLayout isi) {
        centang(isi, "tab_dinamika", "Aktifkan Tab Dinamika");
        centang(isi, "kompresor_on", "Compressor (kontrol dinamika)");
        kolom(isi, "threshold", "Threshold",
                "poin 0 sampai 100, 50 sama dengan -30 dB, 0 sama dengan -60 dB, 100 sama dengan 0 dB");
        kolom(isi, "ratio", "Ratio",
                "poin 0 sampai 100, 50 sama dengan 5,5 banding 1, 0 sama dengan 1 banding 1, 100 sama dengan 10 banding 1");
        kolom(isi, "attack", "Attack",
                "poin 0 sampai 100, 50 sama dengan 100 ms, 100 sama dengan 200 ms");
        kolom(isi, "release", "Release",
                "poin 0 sampai 100, 50 sama dengan 500 ms, 0 sama dengan 50 ms, 100 sama dengan 1000 ms");
        centang(isi, "multiband_on", "Multiband Compressor (3-band)");
        // Intensitas adalah milik Multiband (persis lama), bukan gate.
        kolom(isi, "intensitas_mb", "Intensitas", "persen 0 sampai 100, bawaan 50");
        centang(isi, "gate_on", "Noise Gate (Gerbang Kebisingan — alat baru)");
    }

    // Tab 6: Resample
    void gambarTabResample(LinearLayout isi) {
        centang(isi, "tab_resample", "Aktifkan Tab Resample");
        centang(isi, "sox_on", "Gunakan SoX High Quality Resampler");
        Ui.teks(this, isi, "Target Sample Rate:");
        Button bTargetFs = tombolPilihan(isi,
                TARGET_FS[targetFsIdx] + " Hz", b -> {
            targetFsIdx = (targetFsIdx + 1) % TARGET_FS.length;
            perbaruiLabel(b, TARGET_FS[targetFsIdx] + " Hz");
            b.setContentDescription("Target sample rate, kini "
                    + TARGET_FS[targetFsIdx] + " Hz");
            tandaiKotor();
        });
        bTargetFs.setContentDescription("Target sample rate, kini "
                + TARGET_FS[targetFsIdx] + " Hz");
    }

    // Tab 7: Stereo Pro
    void gambarTabStereoPro(LinearLayout isi) {
        centang(isi, "tab_stereopro", "Aktifkan Tab Stereo Pro");
        centang(isi, "enhancer_on", "Stereo Enhancer (pertegas stereo)");
        kolom(isi, "enhancer", "Intensitas Enhancer", "persen 0 sampai 100, bawaan 50");
        centang(isi, "widener_on", "Stereo Widener (Mid/Side)");
        kolom(isi, "mid", "Mid Level",
                "poin 0 sampai 100, 50 normal sama dengan 100 persen, 100 sama dengan 200 persen");
        kolom(isi, "side", "Side Level",
                "poin 0 sampai 100, 50 normal sama dengan 100 persen, 100 sama dengan 200 persen");
    }

    // Tab 8: Vokal Pro
    void gambarTabVokalPro(LinearLayout isi) {
        centang(isi, "tab_vokal", "Aktifkan Tab Vokal Pro");
        centang(isi, "doubler_on", "Vocal Doubler (Suara Berlipat Lembut)");
        centang(isi, "whisper_on", "Whisper Effect (Suara Bisik)");
        centang(isi, "breath_on", "Breath Control (Kurangi Suara Napas)");
        centang(isi, "deesser_on", "De-esser (Hilangkan Suara 'Sss' Menusuk)");
        centang(isi, "chorus_on", "Chorus (Suara Bergema Lembut)");
        centang(isi, "karaoke_on", "Karaoke (Kurangi Vokal — alat baru)");
        centang(isi, "autotune_on", "Aktifkan Auto-Tune Ringan");
        kolom(isi, "autotune", "Auto-Tune Ringan", "persen 0 sampai 100, 0 mati");
    }

    // Tab 9: Efek Spesial
    void gambarTabEfekSpesial(LinearLayout isi) {
        centang(isi, "tab_spesial", "Aktifkan Tab Efek Spesial");
        centang(isi, "robot_on", "Robot Voice (Suara Robot)");
        centang(isi, "chipmunk_on", "Chipmunk (Suara Melengking)");
        centang(isi, "deep_on", "Deep Voice (Suara Berat/Raksasa)");
        centang(isi, "telepon_on", "Telephone Effect (Suara Telepon)");
        centang(isi, "radio_on", "Radio Effect (Suara Siaran Radio)");
        centang(isi, "delapan_d_on", "8D Audio (Suara Berputar 360°)");
        centang(isi, "tape_on", "Tape Stop (Efek Kaset Berhenti)");
        centang(isi, "vinyl_on", "Vinyl Crackle (Suara Piringan Hitam)");
    }

    // Tab 10: Echo & Reverb
    void gambarTabEkoGema(LinearLayout isi) {
        centang(isi, "tab_eko", "Aktifkan Tab Echo & Reverb");
        centang(isi, "eko_on", "Aktifkan Eko (tombol Eko sendiri)");
        Ui.teks(this, isi, "--- ECHO (Mengulang) ---");
        kolom(isi, "delay", "Delay (Jeda)", "ms 0 sampai 2000, bawaan 1000");
        kolom(isi, "feedback", "Feedback (Ulangan)", "persen 0 sampai 100, 0 mati");
        centang(isi, "gema_on",
                "Aktifkan Gema / Reverb (tombol Gema sendiri, terpisah dari Eko)");
        Ui.teks(this, isi, "--- REVERB (Gema Ruangan) ---");
        kolom(isi, "ukuran_ruangan", "Ukuran Ruangan", "persen 0 sampai 100, bawaan 50");
        kolom(isi, "kelembutan_gema", "Kelembutan Gema", "persen 0 sampai 100, bawaan 50");
    }

    // Tab 11: Fade & Noise
    void gambarTabFadeNoise(LinearLayout isi) {
        centang(isi, "tab_fade", "Aktifkan Tab Fade dan Noise");
        centang(isi, "fade_on", "Aktifkan Fade Masuk dan Fade Keluar");
        kolom(isi, "fade_in", "Fade In", "detik, 0 sampai 10");
        kolom(isi, "fade_out", "Fade Out", "detik, 0 sampai 10");
        centang(isi, "desis_on", "Noise Reduction (Kurangi Desis)");
        centang(isi, "highpass_on", "High Pass Filter (Hilangkan Gemuruh)");
        centang(isi, "declick_on", "De-click (Hilangkan Bunyi Klik)");
        centang(isi, "hening_on", "Silence Remover (Otomatis Hapus Hening)");
        centang(isi, "dengung_on", "Pengurang Dengung & Desis (alat baru)");
        centang(isi, "watermark_on", "Hapus Watermark Suno (Lowpass)");
    }

    // Tab 12: 3D/Spatial
    void gambarTabTigaDimensi(LinearLayout isi) {
        Ui.judul(this, isi, "Kontrol 3D / 8D Audio");
        centang(isi, "tab_3d", "Aktifkan Efek 3D / Spatial (suara berputar)");
        kolom(isi, "rotasi", "Kecepatan Rotasi",
                "Hz 0,10 sampai 2,00, bawaan 0,12");
        kolom(isi, "intensitas_3d", "Intensitas Gerakan", "persen 0 sampai 100, bawaan 50");
        tombolPilihan(isi, "Arah: " + (arahUpDown ? "Up-Down" : "Left-Right"), b -> {
            arahUpDown = !arahUpDown;
            perbaruiLabel(b, "Arah: " + (arahUpDown ? "Up-Down" : "Left-Right"));
            tandaiKotor();
        });
    }
}
