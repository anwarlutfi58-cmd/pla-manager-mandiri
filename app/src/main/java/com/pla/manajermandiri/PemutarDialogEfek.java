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
import android.widget.EditText;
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

    /** Kolom angka dialog efek (bukan penggeser, Bos 18 Des 2026):
     * berlaku seketika saat diketik, kosong/tidak sah diabaikan. */
    EditText kolomDialog(LinearLayout isi, int bawah, int atas, int awal,
                         String keterangan,
                         java.util.function.IntConsumer berubah) {
        EditText e = new EditText(this);
        int nilaiAwal = com.pla.manajermandiri.mesin.MesinKolomSaklar
                .jepitIntAman(awal, bawah, atas, bawah);
        e.setText(String.valueOf(nilaiAwal));
        e.setTextSize(14);
        e.setMinHeight(Ui.dp(this, 48));
        e.setPadding(Ui.dp(this, 12), Ui.dp(this, 8),
                Ui.dp(this, 12), Ui.dp(this, 8));
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setContentDescription(keterangan);
        WarnaAksen.terapkan(this, e);
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                Double v = com.pla.manajermandiri.mesin.MesinKolomSaklar
                        .parseKolom(s.toString());
                if (v != null) berubah.accept(com.pla.manajermandiri
                        .mesin.MesinKolomSaklar.jepitIntAman(
                                v, bawah, atas, nilaiAwal));
            }
        });
        isi.addView(e);
        return e;
    }

    /**
     * Dialog Efek Suara Pemutar persis lama: Equalizer Global
     * menyala = kolom global itu sendiri (32 pita + Bass Boost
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
                    + "ini diproses oleh Equalizer Global, dan kolom di "
                    + "bawah ini adalah setelan Equalizer Global itu sendiri — "
                    + "mengubahnya mengubah setelan global saat itu juga. "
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
            kolomDialog(isi, 0, 100, bassPersen,
                    "Kolom Bass Boost Global, " + bassPersen + " persen",
                    persen -> {
                        Ui.prefs(PemutarDialogEfek.this).edit()
                                .putInt("eq_bass_boost", persen * 10)
                                .putInt("eq_bass_persen", persen).apply();
                        EqualizerActivity.terapkanDariPrefs(
                                PemutarDialogEfek.this);
                        labelBass.setText("Bass Boost Global: " + persen + "%");
                    });

            for (int frek : FREK_GLOBAL) {
                String teksFrek = frek >= 1000 ? (frek / 1000) + " kHz" : frek + " Hz";
                int db = Ui.prefs(this).getInt("eq_band_" + frek, 0);
                TextView label = new TextView(this);
                label.setText(teksFrek + " : " + db + " dB");
                label.setPadding(0, 16, 0, 0);
                isi.addView(label);
                kolomDialog(isi, -15, 15, db,
                        "Kolom Pita Equalizer Global " + teksFrek
                                + ", " + db + " desibel",
                        dbBaru -> {
                            Ui.prefs(PemutarDialogEfek.this).edit()
                                    .putInt("eq_band_" + frek, dbBaru).apply();
                            EqualizerActivity.terapkanDariPrefs(
                                    PemutarDialogEfek.this);
                            label.setText(teksFrek + " : " + dbBaru + " dB");
                        });
            }
            Ui.tombol(this, isi, "Buka Layar Equalizer Global", v ->
                    startActivity(new Intent(this, EqualizerActivity.class)));
        } else {
            kepalaDialog(isi, "Equalizer Pemutar");
            catatanDialog(isi, "Hanya untuk musik yang diputar di aplikasi "
                    + "ini. Mengubah kolom pita langsung mengubah bunyi saat itu "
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
                    + "ini. Mengubah kolom kekuatan langsung mengubah bunyi saat "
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
            EditText kolomBass = kolomDialog(isi, 0, 100, bassPersen,
                    "Kolom Bass Pemutar, " + bassPersen + " persen",
                    persen -> {
                        Ui.prefs(PemutarDialogEfek.this).edit()
                                .putInt("player_bass_strength", persen * 10)
                                .putInt("player_bass_persen", persen).apply();
                        terapkanKekuatanBass();
                        labelBass.setText("Bass Pemutar: " + persen + "%");
                    });
            kolomBass.setEnabled(bassPemutarAktif());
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
                kolomBass.setEnabled(on);
            });
        }

        new AlertDialog.Builder(this)
                .setTitle("Efek Suara Pemutar")
                .setView(gulir)
                .setPositiveButton("Tutup", null)
                .show();
    }
}
