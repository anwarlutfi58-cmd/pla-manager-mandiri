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

/** Bagian EqualizerActivity: keadaan, penggeser, label bass/way/pita dan segarkan.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EqualizerActivity, bukan layar/kelas tersendiri. */
abstract class EqualizerKontrol extends EqualizerLayar {
    void nyalakanInduk() {
        if (!menyala() && saklar != null) saklar.setChecked(true);
    }

    void muatKeadaan() {
        SharedPreferences p = prefs();
        // Kunci lama eq_bass_boost 0-1000; eq_bass_persen migrasi mandiri.
        bassPersen = p.contains("eq_bass_boost")
                ? jepit(p.getInt("eq_bass_boost", 0), 0, 1000) / 10
                : jepit(p.getInt("eq_bass_persen", 0), 0, 100);
        for (int w = 0; w < 4; w++) {
            // Nilai tersimpan lama di luar rentang persen dijepit.
            frekWay[w] = jepit(p.getInt("eq_xo_frek_" + w, 0), 0, 100);
            volWay[w] = jepit(p.getInt("eq_xo_vol_" + w, 0), 0, 200);
        }
        for (int i = 0; i < 32; i++)
            pitaDb[i] = jepit(p.getInt("eq_band_" + FREK[i], 0), -15, 15);
    }

    /** Penggeser persis pla-Manager lama (SeekBar): langsung berlaku
     *  saat digeser; keterangan TalkBack diperbarui gambarLabel*
     *  supaya nilai kini terbaca ("Pita 1 kHz, 0 desibel" dsb).
     *  langkahTombol 0 = bawaan Android (lama hanya crossover yang
     *  memasang keyProgressIncrement 10). */
    SeekBar penggeser(LinearLayout isi, int maks, int nilaiAwal, int langkahTombol,
                      String keterangan, java.util.function.IntConsumer berubah) {
        SeekBar s = new SeekBar(this);
        s.setMax(maks);
        s.setProgress(nilaiAwal);
        if (langkahTombol > 0) s.setKeyProgressIncrement(langkahTombol);
        s.setContentDescription(keterangan);
        WarnaAksen.terapkan(this, s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int nilai, boolean dariPengguna) {
                if (abaikan || !dariPengguna) return;
                berubah.accept(nilai);
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        isi.addView(s, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    static int jepit(int v, int bawah, int atas) {
        return Math.max(bawah, Math.min(atas, v));
    }

    void gambarLabelBass() {
        String t = "Bass Boost: " + bassPersen + "%";
        labelBass.setText(t);
        labelBass.setContentDescription(t);
        if (geserBass != null) geserBass.setContentDescription(
                "Penggeser Bass Boost, " + bassPersen + " persen");
    }

    /** Titik Hz lurus dari persen: 0% batas bawah, 100% batas atas
     *  (1W 20% = 31 Hz, 44% = 44 Hz; 3W 100% = 4500 Hz;
     *  4W 0% = 5000 Hz, 100% = 20000 Hz). */
    int hzWay(int way) {
        return WAY_BAWAH[way] + (int) Math.round(
                (WAY_ATAS[way] - WAY_BAWAH[way]) * frekWay[way] / 100.0);
    }

    void gambarLabelWay(int way) {
        String nama = (way + 1) + "W " + NAMA_WAY[way];
        String f = "Frekuensi " + nama + " " + frekWay[way] + "%, "
                + hzWay(way) + " Hz";
        labelFrekWay[way].setText(f);
        labelFrekWay[way].setContentDescription(f);
        if (geserFrekWay[way] != null) geserFrekWay[way].setContentDescription(
                "Frekuensi " + nama + " " + frekWay[way] + " persen, "
                        + hzWay(way) + " Hz");
        String v = "Volume " + nama + " " + volWay[way] + "%";
        labelVolWay[way].setText(v);
        labelVolWay[way].setContentDescription(v);
        if (geserVolWay[way] != null) geserVolWay[way].setContentDescription(
                "Volume " + nama + " " + volWay[way] + " persen");
    }

    void gambarLabelPita(int pita) {
        // Label persis lama: >=1000 Hz ditulis kHz pembagian integer.
        String nama = FREK[pita] >= 1000
                ? (FREK[pita] / 1000) + " kHz" : FREK[pita] + " Hz";
        // Label teks persis lama: "1 kHz : 0 dB".
        String t = nama + " : " + pitaDb[pita] + " dB";
        labelPita[pita].setText(t);
        labelPita[pita].setContentDescription(
                "Pita " + nama + ", " + pitaDb[pita] + " desibel");
        if (geserPita[pita] != null) geserPita[pita].setContentDescription(
                "Pita " + nama + ", " + pitaDb[pita] + " desibel");
    }

    void segarkanSemua() {
        bassPersen = 0;
        for (int w = 0; w < 4; w++) { frekWay[w] = 0; volWay[w] = 0; }
        for (int i = 0; i < 32; i++) pitaDb[i] = 0;
        SharedPreferences.Editor e = prefs().edit()
                .putInt("eq_bass_boost", 0).putInt("eq_bass_persen", 0);
        for (int w = 0; w < 4; w++)
            e.putInt("eq_xo_frek_" + w, 0).putInt("eq_xo_vol_" + w, 0);
        for (int i = 0; i < 32; i++) e.putInt("eq_band_" + FREK[i], 0);
        e.apply();
        abaikan = true;
        geserBass.setProgress(0);
        for (int w = 0; w < 4; w++) {
            geserFrekWay[w].setProgress(0);
            geserVolWay[w].setProgress(0);
            gambarLabelWay(w);
        }
        for (int i = 0; i < 32; i++) {
            // Pita nol dB = posisi tengah penggeser lama (15 dari 30).
            geserPita[i].setProgress(15);
            gambarLabelPita(i);
        }
        gambarLabelBass();
        abaikan = false;
        if (menyala()) hidupkanLayanan();
        boolean menempel = terapkan();
        if (menyala() && !menempel) tempelPemutarKini();
        int sesi = jumlahAplikasiLain() + (menempel ? 1 : 0);
        Toast.makeText(this, menyala()
                ? "Semua kembali nol, menempel di " + sesi + " sesi."
                : "Semua kembali nol. Equalizer sedang mati.",
                Toast.LENGTH_LONG).show();
    }
}
