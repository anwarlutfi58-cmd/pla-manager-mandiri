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

/** Bagian PemutarActivity: dialog Efek Suara Pemutar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarActivity, bukan layar/kelas tersendiri. */
abstract class PemutarDialogEfek extends PemutarEfekMesin {
    TextView kepalaDialog(LinearLayout isi, String teks) {
        TextView t = new TextView(this);
        t.setText(teks);
        t.setTextSize(16);
        t.setPadding(0, 28, 0, 4);
        t.setContentDescription(teks);
        isi.addView(t);
        return t;
    }

    TextView catatanDialog(LinearLayout isi, String teks) {
        TextView t = new TextView(this);
        t.setText(teks);
        t.setTextSize(12);
        t.setPadding(0, 0, 0, 8);
        isi.addView(t);
        return t;
    }

    /**
     * Dialog Efek Suara Pemutar persis lama: Equalizer Global
     * menyala = penggeser global itu sendiri (32 pita + Bass Boost
     * Global, simpanan sama) + tombol layar global; mati =
     * Equalizer Pemutar + Penguat Bass Pemutar saja.
     */
    void dialogEfek() {
        ScrollView gulir = new ScrollView(this);
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(50, 20, 50, 20);
        gulir.addView(isi);

        catatanDialog(isi, "Menu ini menyesuaikan Equalizer Global secara "
                + "otomatis: bila Equalizer Global menyala, pemutar mengikuti "
                + "setelan Equalizer Global; bila mati, pemutar memakai "
                + "equalizer bawaan Android miliknya sendiri.");

        if (Ui.prefs(this).getBoolean("eq_enabled", false)) {
            kepalaDialog(isi, "Mengikuti Equalizer Global");
            catatanDialog(isi, "Equalizer Global sedang MENYALA. Suara pemutar "
                    + "ini diproses oleh Equalizer Global, dan penggeser di "
                    + "bawah ini adalah setelan Equalizer Global itu sendiri — "
                    + "menggesernya mengubah setelan global saat itu juga. "
                    + "Equalizer Pemutar dan Penguat Bass Pemutar TIDAK ikut "
                    + "bekerja dalam keadaan ini, agar satu lagu tidak "
                    + "diproses dua kali.");
            TextView status = new TextView(this);
            status.setText("Status: Equalizer Global MENYALA — pemutar "
                    + "mengikuti Equalizer Global");
            status.setContentDescription(status.getText());
            status.setPadding(0, 4, 0, 4);
            isi.addView(status);

            int bassPersen = bassGlobalPersen();
            TextView labelBass = new TextView(this);
            labelBass.setText("Bass Boost Global: " + bassPersen + "%");
            labelBass.setPadding(0, 16, 0, 0);
            isi.addView(labelBass);
            SeekBar geserBass = new SeekBar(this);
            geserBass.setMax(1000);
            geserBass.setProgress(bassPersen * 10);
            geserBass.setContentDescription(
                    "Penggeser Bass Boost Global, " + bassPersen + " persen");
            geserBass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                    if (!dariPengguna) return;
                    Ui.prefs(PemutarDialogEfek.this).edit()
                            .putInt("eq_bass_boost", p)
                            .putInt("eq_bass_persen", p / 10).apply();
                    EqualizerActivity.terapkanDariPrefs(PemutarDialogEfek.this);
                    labelBass.setText("Bass Boost Global: " + (p / 10) + "%");
                    sb.setContentDescription("Penggeser Bass Boost Global, "
                            + (p / 10) + " persen");
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            isi.addView(geserBass);

            for (int frek : FREK_GLOBAL) {
                String teksFrek = frek >= 1000 ? (frek / 1000) + " kHz" : frek + " Hz";
                int db = Ui.prefs(this).getInt("eq_band_" + frek, 0);
                TextView label = new TextView(this);
                label.setText(teksFrek + " : " + db + " dB");
                label.setPadding(0, 16, 0, 0);
                isi.addView(label);
                SeekBar geser = new SeekBar(this);
                geser.setMax(30);
                geser.setProgress(db + 15);
                geser.setContentDescription("Pita Equalizer Global " + teksFrek
                        + ", " + db + " desibel");
                geser.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                        if (!dariPengguna) return;
                        int dbBaru = p - 15;
                        Ui.prefs(PemutarDialogEfek.this).edit()
                                .putInt("eq_band_" + frek, dbBaru).apply();
                        EqualizerActivity.terapkanDariPrefs(PemutarDialogEfek.this);
                        label.setText(teksFrek + " : " + dbBaru + " dB");
                        sb.setContentDescription("Pita Equalizer Global "
                                + teksFrek + ", " + dbBaru + " desibel");
                    }
                    public void onStartTrackingTouch(SeekBar sb) {}
                    public void onStopTrackingTouch(SeekBar sb) {}
                });
                isi.addView(geser);
            }
            Ui.tombol(this, isi, "Buka Layar Equalizer Global", v ->
                    startActivity(new Intent(this, EqualizerActivity.class)));
        } else {
            kepalaDialog(isi, "Equalizer Pemutar");
            catatanDialog(isi, "Hanya untuk musik yang diputar di aplikasi "
                    + "ini. Menggeser pita langsung mengubah bunyi saat itu "
                    + "juga, selagi lagu diputar.");
            LinearLayout wadahPita = new LinearLayout(this);
            wadahPita.setOrientation(LinearLayout.VERTICAL);
            Switch saklarEq = new Switch(this);
            saklarEq.setText("Aktifkan Equalizer Pemutar");
            saklarEq.setContentDescription("Saklar Equalizer Pemutar");
            saklarEq.setChecked(eqPemutarAktif());
            isi.addView(saklarEq);
            isi.addView(wadahPita);
            isiPitaEq(wadahPita);
            saklarEq.setOnCheckedChangeListener((v, on) -> {
                Ui.prefs(this).edit().putBoolean("player_eq_enabled", on)
                        .putBoolean("player_eq_aktif", on).apply();
                if (on) {
                    pastikanEqPemutar();
                    if (eqPemutar == null)
                        Ui.toast(this, "Putar lagu dulu agar Equalizer Pemutar "
                                + "bisa menempel.");
                } else {
                    lepasEqPemutar();
                }
                isiPitaEq(wadahPita);
            });

            kepalaDialog(isi, "Penguat Bass Pemutar");
            catatanDialog(isi, "Hanya untuk musik yang diputar di aplikasi "
                    + "ini. Menggeser kekuatan langsung mengubah bunyi saat "
                    + "itu juga.");
            Switch saklarBass = new Switch(this);
            saklarBass.setText("Aktifkan Penguat Bass Pemutar");
            saklarBass.setContentDescription("Saklar Penguat Bass Pemutar");
            saklarBass.setChecked(bassPemutarAktif());
            isi.addView(saklarBass);
            int bassPersen = bassPemutarPersen();
            TextView labelBass = new TextView(this);
            labelBass.setText("Bass Pemutar: " + bassPersen + "%");
            labelBass.setPadding(0, 12, 0, 0);
            isi.addView(labelBass);
            SeekBar geserBass = new SeekBar(this);
            geserBass.setMax(100);
            geserBass.setProgress(bassPersen);
            geserBass.setEnabled(bassPemutarAktif());
            geserBass.setContentDescription(
                    "Penggeser Bass Pemutar, " + bassPersen + " persen");
            geserBass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                    if (!dariPengguna) return;
                    Ui.prefs(PemutarDialogEfek.this).edit()
                            .putInt("player_bass_strength", p * 10)
                            .putInt("player_bass_persen", p).apply();
                    terapkanKekuatanBass();
                    labelBass.setText("Bass Pemutar: " + p + "%");
                    sb.setContentDescription("Penggeser Bass Pemutar, "
                            + p + " persen");
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            isi.addView(geserBass);
            saklarBass.setOnCheckedChangeListener((v, on) -> {
                Ui.prefs(this).edit().putBoolean("player_bass_enabled", on)
                        .putBoolean("player_bass_aktif", on).apply();
                if (on) {
                    pastikanBassPemutar();
                    if (bassPemutar == null)
                        Ui.toast(this, "Putar lagu dulu agar Penguat Bass "
                                + "Pemutar bisa menempel.");
                } else {
                    lepasBassPemutar();
                }
                geserBass.setEnabled(on);
            });
        }

        new AlertDialog.Builder(this)
                .setTitle("Efek Suara Pemutar")
                .setView(gulir)
                .setPositiveButton("Tutup", null)
                .show();
    }
}
