package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import com.pla.manajermandiri.mesin.MesinAudio;

/** Bagian Crossover 4-Way editor audio (rentang sama persis equalizer
 * global: 1W 20-75, 2W 80-250, 3W 300-4500, 4W 5000-20000 Hz). */
abstract class EditorAudioCrossover extends EditorAudioNadaDering {
    // ================= Crossover 4-Way =================
    void simpanCrossover() {
        SharedPreferences.Editor e = Ui.prefs(this).edit();
        e.putBoolean("xo_aktif", xoAktif);
        for (int i = 0; i < 4; i++) {
            // Dijepit sebelum disimpan: frekuensi 0-100, volume 0-200.
            xoF[i] = xoF[i] > 0 ? jepit(xoF[i], 0, 100) : 0;
            xoV[i] = xoV[i] > 0 ? jepit(xoV[i], 0, 200) : 0;
            e.putFloat("xo_f" + i, (float) xoF[i]);
            e.putFloat("xo_v" + i, (float) xoV[i]);
        }
        e.apply();
    }

    void dialogCrossover() {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        int padDialog = Ui.dp(this, 16);
        isi.setPadding(padDialog, padDialog, padDialog, padDialog);
        Switch saklar = new Switch(this);
        saklar.setText("Aktifkan Crossover 4-Way");
        saklar.setChecked(xoAktif);
        saklar.setContentDescription("Saklar Crossover 4-Way");
        saklar.setOnCheckedChangeListener((v, on) -> {
            xoAktif = on;
            simpanCrossover();
            tandaiKotor();
            Ui.toast(this, on ? "Crossover 4-Way AKTIF" : "Crossover 4-Way MATI");
        });
        isi.addView(saklar);
        EditText[] kolomF = new EditText[4];
        EditText[] kolomV = new EditText[4];
        TextView[] bacaanHz = new TextView[4];
        Button bSegarkan = Ui.tombol(this, isi, "Segarkan", v -> {
            for (int i = 0; i < 4; i++) {
                xoF[i] = 0;
                xoV[i] = 0;
                kolomF[i].setText("0");
                kolomV[i].setText("0");
                bacaanHz[i].setText(bacaanHz(i));
            }
            // Segarkan MENYALAKAN induk (persis lama).
            xoAktif = true;
            saklar.setChecked(true);
            simpanCrossover();
            tandaiKotor();
            Ui.toast(this, "Crossover kembali 0 persen");
        });
        bSegarkan.setContentDescription("Segarkan Crossover, semua frekuensi "
                + "dan volume kembali 0 persen");
        for (int i = 0; i < 4; i++) {
            final int way = i;
            Ui.judul(this, isi, WAY[i]);
            kolomF[i] = Ui.kolom(this, isi, "Frekuensi " + WAY[i], fmt(xoF[i]),
                    "persen 0 sampai 100, 0 titik terendah way ini", v -> {
                        xoF[way] = jepit(v, 0, 100);
                        bacaanHz[way].setText(bacaanHz(way));
                        nyalakanCrossover(saklar);
                        simpanCrossover();
                        tandaiKotor();
                    });
            bacaanHz[i] = Ui.teks(this, isi, bacaanHz(i));
            kolomV[i] = Ui.kolom(this, isi, "Volume " + WAY[i], fmt(xoV[i]),
                    "persen 0 sampai 200, 0 datar tidak berubah", v -> {
                        xoV[way] = jepit(v, 0, 200);
                        nyalakanCrossover(saklar);
                        simpanCrossover();
                        tandaiKotor();
                    });
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Crossover 4-Way")
                .setView(bungkusGulir(isi))
                .create();
        Ui.tombol(this, isi, "Selesai", v -> dialog.dismiss());
        dialog.show();
    }

    void nyalakanCrossover(Switch saklar) {
        if (!xoAktif) {
            xoAktif = true;
            saklar.setChecked(true);
            Ui.toast(this, "Crossover 4-Way AKTIF");
        }
    }

    String bacaanHz(int way) {
        // Titik Hz lurus dari persen, label persen plus Hz persis:
        // 1W 20% = 31 Hz, 44% = 44 Hz; 3W 0% = 300 Hz, 100% = 4500 Hz;
        // 4W 0% = 5000 Hz, 100% = 20000 Hz. Segarkan menolkan semua.
        return "Frekuensi " + WAY[way] + " " + fmt(xoF[way]) + "%, "
                + MesinAudio.xoHzEditor(way, xoF[way]) + " Hz";
    }
}
