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

/** Bagian EqualizerActivity: equalizer global dan tempel sesi pemutar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EqualizerActivity, bukan layar/kelas tersendiri. */
abstract class EqualizerGlobal extends EqualizerDasar {
    // untuk terapkanDariPrefs tanpa layar
    SharedPreferences prefs() {
        return Ui.prefs(konteksCadangan != null ? konteksCadangan : this);
    }

    /**
     * Terapkan setelan equalizer global dari prefs saat itu juga,
     * tanpa membuka layar Equalizer. Dipakai dialog Efek Suara
     * Pemutar: penggeser globalnya menulis prefs lalu memanggil ini
     * supaya bunyi langsung berubah. Mengembalikan true bila efek
     * menempel di sesi global.
     */
    public static boolean terapkanDariPrefs(Context c) {
        EqualizerActivity e = new EqualizerActivity();
        e.konteksCadangan = c.getApplicationContext();
        e.muatKeadaan();
        return e.terapkan();
    }

    boolean menyala() { return prefs().getBoolean("eq_enabled", false); }

    /**
     * Pemutar mengikuti Equalizer Global (persis PlaAudioFx.attach
     * lama): saklar efek mati = tempelan global dilepas; menyala =
     * sesi campuran global 0 ditempel, dan bila itu tidak menempel
     * mesin global ditempel ke sesi pemutar ini sendiri supaya
     * bunyinya tetap diproses global, bukan efek bawaan pemutar.
     */
    public static boolean pastikanGlobalUntukPemutar(Context c, int sesi) {
        if (!Ui.prefs(c).getBoolean("eq_enabled", false)) {
            lepasGlobalDariPemutar();
            return false;
        }
        EqualizerActivity e = new EqualizerActivity();
        e.konteksCadangan = c.getApplicationContext();
        e.muatKeadaan();
        if (e.terapkan()) return true; // sesi 0 menempel, cukup satu rantai
        if (sesi <= 0) return false;
        return e.tempelSesiPemutar(sesi);
    }

    public static void lepasGlobalDariPemutar() {
        try { if (dpPemutar != null) dpPemutar.release(); } catch (Exception ignored) {}
        try { if (eqPemutarGlobal != null) eqPemutarGlobal.release(); }
        catch (Exception ignored) {}
        try { if (bassPemutarGlobal != null) bassPemutarGlobal.release(); }
        catch (Exception ignored) {}
        dpPemutar = null;
        eqPemutarGlobal = null;
        bassPemutarGlobal = null;
        sesiGlobalPemutar = -1;
    }

    /** Tempel/segarkan mesin global pada sesi pemutar itu. */
    boolean tempelSesiPemutar(int sesi) {
        if (sesi <= 0 || !menyala()) return false;
        if (sesiGlobalPemutar != sesi) {
            lepasGlobalDariPemutar();
            sesiGlobalPemutar = sesi;
        }
        boolean menempel = false;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                if (dpPemutar == null) {
                    DynamicsProcessing.Config.Builder cfg =
                            new DynamicsProcessing.Config.Builder(
                                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                                    2, true, 32, false, 0, false, 0, true);
                    dpPemutar = new DynamicsProcessing(0, sesi, cfg.build());
                }
                DynamicsProcessing.Eq eq = dpPemutar.getPreEqByChannelIndex(0);
                int jumlah = Math.min(32, eq.getBandCount());
                for (int i = 0; i < jumlah; i++) {
                    DynamicsProcessing.EqBand band = eq.getBand(i);
                    band.setCutoffFrequency(FREK[i]);
                    band.setGain((float) gainPita(i));
                    eq.setBand(i, band);
                }
                eq.setEnabled(true);
                dpPemutar.setPreEqAllChannelsTo(eq);
                dpPemutar.setEnabled(true);
                menempel = dpPemutar.getEnabled();
            } catch (Exception e) {
                dpPemutar = null;
            }
        }
        if (!menempel) {
            try {
                if (eqPemutarGlobal == null)
                    eqPemutarGlobal = new Equalizer(0, sesi);
                short[] rentang = eqPemutarGlobal.getBandLevelRange();
                for (short i = 0; i < eqPemutarGlobal.getNumberOfBands(); i++) {
                    int frek = eqPemutarGlobal.getCenterFreq(i) / 1000;
                    short mb = (short) Math.round(gainDiFrek(frek) * 100);
                    eqPemutarGlobal.setBandLevel(i,
                            (short) Math.max(rentang[0], Math.min(rentang[1], mb)));
                }
                eqPemutarGlobal.setEnabled(true);
                menempel = eqPemutarGlobal.getEnabled();
            } catch (Exception e) {
                eqPemutarGlobal = null;
            }
        }
        try {
            if (bassPemutarGlobal == null) bassPemutarGlobal = new BassBoost(0, sesi);
            bassPemutarGlobal.setStrength((short) (bassPersen * 10));
            bassPemutarGlobal.setEnabled(bassPersen > 0);
        } catch (Exception e) {
            bassPemutarGlobal = null;
        }
        return menempel;
    }

    /** Sesi pemutar kini (0 bila tidak ada lagu terpasang). */
    int sesiPemutarKini() {
        try {
            return PemutarService.player != null
                    ? PemutarService.player.getAudioSessionId() : 0;
        } catch (Exception e) { return 0; }
    }

    void tempelPemutarKini() {
        int sesi = sesiPemutarKini();
        if (sesi > 0) pastikanGlobalUntukPemutar(this, sesi);
    }
}
