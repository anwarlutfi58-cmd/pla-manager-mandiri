package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.audiofx.BassBoost;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Bagian EqualizerActivity: daur hidup layar equalizer, hidupkan layanan dan aplikasi lain.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EqualizerActivity, bukan layar/kelas tersendiri. */
abstract class EqualizerLayar extends EqualizerGlobal {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        muatKeadaan();
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Equalizer 32 Band (Global)");
        status = Ui.teks(this, isi, "");
        status.setTextSize(13);

        LinearLayout barisSaklar = new LinearLayout(this);
        barisSaklar.setOrientation(LinearLayout.HORIZONTAL);
        barisSaklar.setGravity(Gravity.CENTER_VERTICAL);
        saklar = new Switch(this);
        saklar.setText("Aktifkan Equalizer");
        saklar.setContentDescription("Saklar efek equalizer global");
        WarnaAksen.terapkan(this, saklar);
        saklar.setTextSize(16);
        saklar.setChecked(menyala());
        saklar.setOnCheckedChangeListener((v, on) -> {
            prefs().edit().putBoolean("eq_enabled", on).apply();
            terapkan();
            if (on) tempelPemutarKini();
            if (on) {
                String galat = hidupkanLayanan();
                Toast.makeText(this, galat == null
                        ? "Equalizer global AKTIF untuk semua aplikasi"
                        : "Layanan equalizer gagal dimulai: " + galat,
                        Toast.LENGTH_SHORT).show();
            } else {
                stopService(new android.content.Intent(this,
                        EqualizerService.class));
                Toast.makeText(this, "Equalizer MATI.", Toast.LENGTH_SHORT).show();
            }
        });
        barisSaklar.addView(saklar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button segarkan = new Button(this);
        segarkan.setText("Segarkan");
        segarkan.setContentDescription("Segarkan, semua kembali nol");
        WarnaAksen.terapkan(this, segarkan);
        Ui.rapikanTombol(this, segarkan);
        segarkan.setOnClickListener(v -> segarkanSemua());
        barisSaklar.addView(segarkan);
        isi.addView(barisSaklar);

        labelBass = Ui.teks(this, isi, "");
        // Penggeser Bass Boost persis lama: maks 1000, persen = nilai/10,
        // tersimpan apa adanya di eq_bass_boost (mesin tetap memakai
        // bassPersen seperti sebelumnya).
        int bassAwal = prefs().contains("eq_bass_boost")
                ? EqualizerKontrol.jepit(prefs().getInt("eq_bass_boost", 0), 0, 1000)
                : bassPersen * 10;
        geserBass = penggeser(isi, 1000, bassAwal, 0,
                "Penggeser Bass Boost, " + bassPersen + " persen", nilai -> {
            bassPersen = EqualizerKontrol.jepit(nilai, 0, 1000) / 10;
            prefs().edit().putInt("eq_bass_boost",
                            EqualizerKontrol.jepit(nilai, 0, 1000))
                    .putInt("eq_bass_persen", bassPersen).apply();
            gambarLabelBass();
            terapkan();
        });
        gambarLabelBass();

        Ui.judul(this, isi, "Crossover 4-Way");
        for (int w = 0; w < 4; w++) {
            final int way = w;
            String judulWay = (way + 1) + "W " + NAMA_WAY[way] + " "
                    + WAY_BAWAH[way] + "–" + WAY_ATAS[way] + " Hz";
            TextView kepala = Ui.teks(this, isi, judulWay);
            kepala.setTextSize(14);
            kepala.setContentDescription(judulWay);
            labelFrekWay[way] = Ui.teks(this, isi, "");
            // Frekuensi crossover persis lama: maks 100 persen, langkah 10.
            geserFrekWay[way] = penggeser(isi, 100, frekWay[way], 10,
                    "Frekuensi " + (way + 1) + "W " + NAMA_WAY[way] + " "
                            + frekWay[way] + " persen",
                    nilai -> {
                        nyalakanInduk();
                        frekWay[way] = EqualizerKontrol.jepit(nilai, 0, 100);
                        prefs().edit().putInt("eq_xo_frek_" + way, frekWay[way]).apply();
                        gambarLabelWay(way);
                        terapkan();
                    });
            labelVolWay[way] = Ui.teks(this, isi, "");
            // Volume crossover persis lama: maks 200 persen, langkah 10.
            geserVolWay[way] = penggeser(isi, 200, volWay[way], 10,
                    "Volume " + (way + 1) + "W " + NAMA_WAY[way] + " "
                            + volWay[way] + " persen",
                    nilai -> {
                        nyalakanInduk();
                        volWay[way] = EqualizerKontrol.jepit(nilai, 0, 200);
                        prefs().edit().putInt("eq_xo_vol_" + way, volWay[way]).apply();
                        gambarLabelWay(way);
                        terapkan();
                    });
            gambarLabelWay(way);
        }

        Ui.teks(this, isi, "─── 32 Band Frekuensi ───");
        for (int i = 0; i < 32; i++) {
            final int pita = i;
            labelPita[pita] = Ui.teks(this, isi, "");
            // Pita persis lama: maks 30, posisi = dB + 15 (-15..+15 dB).
            String namaPita = FREK[pita] >= 1000
                    ? (FREK[pita] / 1000) + " kHz" : FREK[pita] + " Hz";
            geserPita[pita] = penggeser(isi, 30, pitaDb[pita] + 15, 0,
                    "Pita " + namaPita + ", " + pitaDb[pita] + " desibel", nilai -> {
                        pitaDb[pita] = EqualizerKontrol.jepit(nilai - 15, -15, 15);
                        prefs().edit().putInt("eq_band_" + FREK[pita], pitaDb[pita]).apply();
                        gambarLabelPita(pita);
                        terapkan();
                    });
            gambarLabelPita(pita);
        }

        setContentView(Ui.layar(this, isi));
        terapkan();
    }

    protected void onResume() {
        super.onResume();
        // Membuka layar memastikan layanan hidup bila saklar menyala.
        if (menyala()) {
            hidupkanLayanan();
            terapkan();
            tempelPemutarKini();
        }
    }

    /** Mengembalikan pesan galat, atau null bila layanan jalan. */
    String hidupkanLayanan() {
        try {
            android.content.Intent layanan =
                    new android.content.Intent(this, EqualizerService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(layanan);
            else startService(layanan);
            return null;
        } catch (Exception e) {
            return e.getMessage() != null ? e.getMessage() : e.toString();
        }
    }

    /** Jumlah aplikasi lain yang sedang memutar suara (sesi lain),
     *  sejauh bisa dibaca dari konfigurasi pemutaran aktif. */
    int jumlahAplikasiLain() {
        if (Build.VERSION.SDK_INT < 26) return 0;
        try {
            AudioManager am = (AudioManager) (konteksCadangan != null
                    ? konteksCadangan : this).getSystemService(AUDIO_SERVICE);
            java.util.Set<Integer> uid = new java.util.HashSet<>();
            for (AudioPlaybackConfiguration cfg
                    : am.getActivePlaybackConfigurations()) {
                int u = -1;
                try {
                    u = (Integer) cfg.getClass().getMethod("getClientUid")
                            .invoke(cfg);
                } catch (Exception ignored) {}
                if (u > 0 && u != android.os.Process.myUid()) uid.add(u);
            }
            return uid.size();
        } catch (Exception e) {
            return 0;
        }
    }
}
