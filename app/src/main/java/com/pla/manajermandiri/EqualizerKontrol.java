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
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Bagian EqualizerActivity: keadaan, kolom angka, label bass/way/pita dan segarkan.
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

    /** Kolom angka (BUKAN penggeser: Bos 18 Des 2026, yang awalnya
     *  kolom tetap kolom, jangan diganti penggeser): berlaku
     *  seketika saat diketik tanpa Enter, bunyi berubah real time.
     *  Kosong/tidak sah diabaikan, nilai sah terakhir tetap berlaku;
     *  di luar rentang dijepit. Label persen+Hz/dB di atas kolom
     *  diperbarui gambarLabel* persis seperti sebelumnya. */
    EditText kolomEq(LinearLayout isi, int bawah, int atas, int nilaiAwal,
                     String keterangan, java.util.function.IntConsumer berubah) {
        EditText e = new EditText(this);
        e.setText(String.valueOf(jepit(nilaiAwal, bawah, atas)));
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
                if (abaikan) return;
                Double v = com.pla.manajermandiri.mesin.MesinKolomSaklar
                        .parseKolom(s.toString());
                if (v == null) return;
                berubah.accept(com.pla.manajermandiri.mesin
                        .MesinKolomSaklar.jepitIntAman(v, bawah, atas,
                                jepit(nilaiAwal, bawah, atas)));
            }
        });
        isi.addView(e, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    static int jepit(int v, int bawah, int atas) {
        return Math.max(bawah, Math.min(atas, v));
    }

    void gambarLabelBass() {
        String t = "Bass Boost: " + bassPersen + "%";
        labelBass.setText(t);
        labelBass.setContentDescription(t);
        if (kolomBass != null) kolomBass.setContentDescription(
                "Kolom Bass Boost, " + bassPersen + " persen");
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
        if (kolomFrekWay[way] != null) kolomFrekWay[way].setContentDescription(
                "Kolom Frekuensi " + nama + " " + frekWay[way] + " persen, "
                        + hzWay(way) + " Hz");
        String v = "Volume " + nama + " " + volWay[way] + "%";
        labelVolWay[way].setText(v);
        labelVolWay[way].setContentDescription(v);
        if (kolomVolWay[way] != null) kolomVolWay[way].setContentDescription(
                "Kolom Volume " + nama + " " + volWay[way] + " persen");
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
        if (kolomPita[pita] != null) kolomPita[pita].setContentDescription(
                "Kolom Pita " + nama + ", " + pitaDb[pita] + " desibel");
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
        kolomBass.setText("0");
        for (int w = 0; w < 4; w++) {
            kolomFrekWay[w].setText("0");
            kolomVolWay[w].setText("0");
            gambarLabelWay(w);
        }
        for (int i = 0; i < 32; i++) {
            // Pita kembali 0 dB (kolom berisi nilai dB persis).
            kolomPita[i].setText("0");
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
