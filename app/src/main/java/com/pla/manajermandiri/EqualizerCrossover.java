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
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Bagian EqualizerActivity: gain crossover/pita, status, matikan dan terapkan efek.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EqualizerActivity, bukan layar/kelas tersendiri. */
abstract class EqualizerCrossover extends EqualizerKontrol {
    /** Redaman kosinus 1 ke 0 untuk x 0 ke 1: turunan nol di kedua
     *  ujung, jadi tepi wilayah turun landai, tidak kasar berjurang. */
    static double redamKosinus(double x) {
        if (x <= 0) return 1;
        if (x >= 1) return 0;
        return 0.5 * (1 + Math.cos(Math.PI * x));
    }

    /** Bobot crossover satu way pada satu frekuensi, model kenop
     *  analog: penuh dari awal wilayah sampai titik Hz terpilih,
     *  menipis kosinus di tepinya (bawah 0,35 oktaf; atas 1 oktaf
     *  untuk 1W supaya 31 Hz empuk halus dan 44 Hz bergetar penuh
     *  tanpa menggeser karakter ke 80 Hz ke atas, 0,65 oktaf untuk
     *  way lain). Volume persen menjadi dB: 100% = +6 dB. */
    double gainCrossoverDi(int frekHz) {
        double g = 0;
        int frek = Math.max(1, frekHz);
        for (int w = 0; w < 4; w++) {
            if (volWay[w] == 0) continue;
            int bawah = WAY_BAWAH[w];
            int titik = hzWay(w);
            double bobot;
            if (frek >= bawah && frek <= titik)
                bobot = 1.0;
            else if (frek < bawah)
                bobot = redamKosinus(Math.log((double) bawah / frek)
                        / Math.log(2) / 0.35);
            else
                bobot = redamKosinus(Math.log((double) frek / titik)
                        / Math.log(2) / (w == 0 ? 1.0 : 0.65));
            g += volWay[w] * 0.06 * bobot;
        }
        return g;
    }

    double gainPita(int pita) {
        return Math.max(-24, Math.min(24,
                pitaDb[pita] + gainCrossoverDi(FREK[pita])));
    }

    double gainDiFrek(int frekHz) {
        // Interpolasi log antar pita terdekat untuk Equalizer cadangan
        // yang frekuensi tengahnya ditentukan perangkat.
        if (frekHz <= FREK[0]) return gainPita(0);
        if (frekHz >= FREK[31]) return gainPita(31);
        for (int i = 0; i < 31; i++) {
            if (frekHz <= FREK[i + 1]) {
                double t = Math.log((double) frekHz / FREK[i])
                        / Math.log((double) FREK[i + 1] / FREK[i]);
                return gainPita(i) + t * (gainPita(i + 1) - gainPita(i));
            }
        }
        return 0;
    }

    void aturStatus(String teks) {
        if (status == null) return;
        status.setText(teks);
        status.setContentDescription(teks);
    }

    /** Matikan semua efek (dari notifikasi layanan). */
    static void matikanEfek() {
        lepasGlobalDariPemutar();
        try { if (dp != null) dp.setEnabled(false); } catch (Exception ignored) {}
        try { if (eqCadangan != null) eqCadangan.setEnabled(false); }
        catch (Exception ignored) {}
        try { if (bass != null) bass.setEnabled(false); } catch (Exception ignored) {}
    }

    /** Terapkan ke sesi global 0. Mengembalikan true bila efek
     *  benar-benar terpasang dan menyala. */
    boolean terapkan() {
        if (!menyala()) {
            try { if (dp != null) dp.setEnabled(false); } catch (Exception ignored) {}
            try { if (eqCadangan != null) eqCadangan.setEnabled(false); }
            catch (Exception ignored) {}
            try { if (bass != null) bass.setEnabled(false); } catch (Exception ignored) {}
            lepasGlobalDariPemutar();
            aturStatus("Status: mati");
            return false;
        }
        String galat = null;
        boolean menempel = false;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                if (dp == null) {
                    DynamicsProcessing.Config.Builder cfg =
                            new DynamicsProcessing.Config.Builder(
                                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                                    2, true, 32, false, 0, false, 0, true);
                    dp = new DynamicsProcessing(0, 0, cfg.build());
                }
                DynamicsProcessing.Eq eq = dp.getPreEqByChannelIndex(0);
                int jumlah = Math.min(32, eq.getBandCount());
                for (int i = 0; i < jumlah; i++) {
                    DynamicsProcessing.EqBand band = eq.getBand(i);
                    band.setCutoffFrequency(FREK[i]);
                    band.setGain((float) gainPita(i));
                    eq.setBand(i, band);
                }
                eq.setEnabled(true);
                dp.setPreEqAllChannelsTo(eq);
                dp.setEnabled(true);
                menempel = dp.getEnabled();
            } catch (Exception e) {
                galat = e.getMessage();
                dp = null;
            }
        }
        if (!menempel) {
            try {
                if (eqCadangan == null) eqCadangan = new Equalizer(0, 0);
                short[] rentang = eqCadangan.getBandLevelRange();
                for (short i = 0; i < eqCadangan.getNumberOfBands(); i++) {
                    int frek = eqCadangan.getCenterFreq(i) / 1000;
                    short mb = (short) Math.round(gainDiFrek(frek) * 100);
                    eqCadangan.setBandLevel(i,
                            (short) Math.max(rentang[0], Math.min(rentang[1], mb)));
                }
                eqCadangan.setEnabled(true);
                menempel = eqCadangan.getEnabled();
            } catch (Exception e) {
                if (galat == null) galat = e.getMessage();
                eqCadangan = null;
            }
        }
        try {
            if (bass == null) bass = new BassBoost(0, 0);
            bass.setStrength((short) (bassPersen * 10));
            bass.setEnabled(bassPersen > 0);
        } catch (Exception e) {
            if (galat == null) galat = e.getMessage();
            bass = null;
        }
        // Satu lagu satu rantai: sesi 0 menempel = tempelan sesi
        // pemutar dilepas; sesi 0 gagal = gain terbaru diteruskan
        // ke tempelan sesi pemutar yang sudah ada.
        if (menempel) lepasGlobalDariPemutar();
        else if (sesiGlobalPemutar > 0) tempelSesiPemutar(sesiGlobalPemutar);
        aturStatus("Status: menyala, sesi global "
                + (menempel ? "menempel" : "belum menempel")
                + ", aplikasi lain " + jumlahAplikasiLain()
                + (!menempel && galat != null ? " (" + galat + ")" : ""));
        return menempel;
    }
}
