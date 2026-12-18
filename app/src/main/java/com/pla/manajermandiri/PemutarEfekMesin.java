package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Bagian PemutarActivity: mesin efek suara pemutar: equalizer dan bass pemutar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarActivity, bukan layar/kelas tersendiri. */
abstract class PemutarEfekMesin extends PemutarKontrol {
    // ===== Efek Suara Pemutar =====

    // Kunci persis lama (Prefs.kt): player_eq_enabled,
    // player_bass_enabled, player_bass_strength (0-1000),
    // eq_bass_boost (0-1000); kunci mandiri lama
    // (player_eq_aktif/player_bass_aktif/player_bass_persen/
    // eq_bass_persen) dibaca sebagai migrasi dan ikut ditulis.
    boolean eqPemutarAktif() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("player_eq_enabled")
                ? p.getBoolean("player_eq_enabled", false)
                : p.getBoolean("player_eq_aktif", false);
    }

    boolean bassPemutarAktif() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("player_bass_enabled")
                ? p.getBoolean("player_bass_enabled", false)
                : p.getBoolean("player_bass_aktif", false);
    }

    int bassPemutarPersen() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("player_bass_strength")
                ? Math.max(0, Math.min(1000,
                        p.getInt("player_bass_strength", 0))) / 10
                : Math.max(0, Math.min(100, p.getInt("player_bass_persen", 0)));
    }

    int bassGlobalPersen() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("eq_bass_boost")
                ? Math.max(0, Math.min(1000, p.getInt("eq_bass_boost", 0))) / 10
                : Math.max(0, Math.min(100, p.getInt("eq_bass_persen", 0)));
    }

    void pastikanEfekPemutar() {
        // Global menyala: pemutar mengikuti global — mesin global
        // ditempelkan (sesi campuran 0, atau sesi pemutar ini bila
        // sesi 0 tidak menempel, persis PlaAudioFx.attach lama) dan
        // efek sesi bawaan pemutar berdiri. Global mati: tempelan
        // global dilepas, efek bawaan pemutar yang bekerja.
        if (Ui.prefs(this).getBoolean("eq_enabled", false))
            EqualizerActivity.pastikanGlobalUntukPemutar(this, sesiAudioKini());
        else
            EqualizerActivity.lepasGlobalDariPemutar();
        pastikanEqPemutar();
        pastikanBassPemutar();
    }

    void pastikanEqPemutar() {
        // Equalizer Global menyala: EQ pemutar tidak ikut menempel.
        if (Ui.prefs(this).getBoolean("eq_enabled", false)) {
            lepasEqPemutar();
            return;
        }
        if (!eqPemutarAktif()) {
            lepasEqPemutar();
            return;
        }
        int sesi = sesiAudioKini();
        if (sesi <= 0) return;
        if (eqPemutar != null && sesiEq == sesi) {
            try { eqPemutar.setEnabled(true); } catch (Throwable ignored) {}
            return;
        }
        lepasEqPemutar();
        sesiEq = sesi;
        try {
            eqPemutar = new Equalizer(0, sesi);
            eqPemutar.setEnabled(true);
            for (int i = 0; i < eqPemutar.getNumberOfBands(); i++) {
                short pita = (short) i;
                int frek = 0;
                try { frek = eqPemutar.getCenterFreq(pita) / 1000; }
                catch (Throwable ignored) {}
                if (frek > 0 && Ui.prefs(this).contains("player_eq_freq_" + frek)) {
                    try {
                        eqPemutar.setBandLevel(pita, (short) Ui.prefs(this)
                                .getInt("player_eq_freq_" + frek, 0));
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable t) { eqPemutar = null; }
    }

    void lepasEqPemutar() {
        try { if (eqPemutar != null) eqPemutar.release(); } catch (Throwable ignored) {}
        eqPemutar = null;
        sesiEq = -1;
    }

    void pastikanBassPemutar() {
        if (Ui.prefs(this).getBoolean("eq_enabled", false)) {
            lepasBassPemutar();
            return;
        }
        if (!bassPemutarAktif()) {
            lepasBassPemutar();
            return;
        }
        int sesi = sesiAudioKini();
        if (sesi <= 0) return;
        if (bassPemutar != null && sesiBass == sesi) {
            try { bassPemutar.setEnabled(true); } catch (Throwable ignored) {}
            terapkanKekuatanBass();
            return;
        }
        lepasBassPemutar();
        sesiBass = sesi;
        try {
            bassPemutar = new BassBoost(0, sesi);
            bassPemutar.setEnabled(true);
        } catch (Throwable t) { bassPemutar = null; }
        terapkanKekuatanBass();
    }

    void terapkanKekuatanBass() {
        if (bassPemutar == null) return;
        try {
            if (bassPemutar.getStrengthSupported())
                bassPemutar.setStrength((short) Math.max(0, Math.min(1000,
                        bassPemutarPersen() * 10)));
        } catch (Throwable ignored) {}
    }

    void lepasBassPemutar() {
        try { if (bassPemutar != null) bassPemutar.release(); }
        catch (Throwable ignored) {}
        bassPemutar = null;
        sesiBass = -1;
    }

    int sesiAudioKini() {
        try {
            return PemutarService.player != null
                    ? PemutarService.player.getAudioSessionId() : 0;
        } catch (Exception e) { return 0; }
    }
}
