package com.pla.manajermandiri;

import android.app.Activity;
import android.media.audiofx.*;
import android.os.Build;
import android.os.Bundle;
import android.widget.*;

/** Equalizer global + Crossover 4-Way analog Bos, mesin efek bawaan Android.
 *  Semua centang mati dari awal, pengguna yang mengaktifkan. */
public class EqualizerActivity extends Activity {
    static DynamicsProcessing dp;
    static BassBoost bass;
    static Equalizer eqCadangan;
    CheckBox cAktif, cBass, cXo;
    EditText[] kEq = new EditText[5], kXoF = new EditText[4], kXoV = new EditText[4];
    EditText kBass;
    TextView info;
    static final double[] FREK_ISO = {20,25,31,40,50,63,80,100,125,160,200,250,315,400,500,
            630,800,1000,1250,1600,2000,2500,3150,4000,5000,6300,8000,10000,12500,16000,18000,20000};

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Equalizer");
        info = Ui.teks(this, isi, "Centang Aktifkan Equalizer untuk menyalakan");
        cAktif = Ui.centang(this, isi, "Aktifkan Equalizer");
        cAktif.setOnCheckedChangeListener((v, on) -> terapkan());
        String[] namaEq = {"Rendah 60 Hz", "250 Hz", "Menengah 1000 Hz", "4000 Hz", "Tinggi 12000 Hz"};
        for (int i = 0; i < 5; i++)
            kEq[i] = Ui.kolom(this, isi, "EQ " + namaEq[i], "0", "dB", x -> terapkan());
        cBass = Ui.centang(this, isi, "Aktifkan Bass Boost");
        cBass.setOnCheckedChangeListener((v, on) -> terapkan());
        kBass = Ui.kolom(this, isi, "Bass Boost", "0", "persen", x -> terapkan());
        Ui.judul(this, isi, "Crossover 4-Way");
        cXo = Ui.centang(this, isi, "Aktifkan Crossover 4-Way");
        cXo.setOnCheckedChangeListener((v, on) -> terapkan());
        String[] way = {"1W Subwoofer 20-120 Hz", "2W Bass 60-250 Hz",
                "3W Menengah 300-950 Hz", "4W Tinggi 1000-20000 Hz"};
        for (int i = 0; i < 4; i++) {
            kXoF[i] = Ui.kolom(this, isi, "Frekuensi " + way[i], "0", "persen", x -> terapkan());
            kXoV[i] = Ui.kolom(this, isi, "Volume " + way[i], "0", "persen", x -> terapkan());
        }
        Ui.tombol(this, isi, "Segarkan", v -> {
            for (int i = 0; i < 5; i++) kEq[i].setText("0");
            kBass.setText("0");
            for (int i = 0; i < 4; i++) { kXoF[i].setText("0"); kXoV[i].setText("0"); }
            terapkan();
            Ui.toast(this, "Equalizer kembali normal, crossover nol semua");
        });
        setContentView(Ui.layar(this, isi));
    }
    double gainDi(double frek) {
        double g = 0;
        double[] eqF = {60, 250, 1000, 4000, 12000};
        for (int i = 0; i < 5; i++) {
            double jarak = Math.abs(Math.log(frek / eqF[i]) / Math.log(2));
            g += Ui.nilai(kEq[i], 0) * Math.max(0, 1 - jarak / 1.5);
        }
        if (cXo.isChecked()) {
            double[][] rentang = {{20,120},{60,250},{300,950},{1000,20000}};
            for (int w = 0; w < 4; w++) {
                double vol = Ui.nilai(kXoV[w], 0);
                if (vol == 0) continue;
                double titik = rentang[w][0] * Math.pow(rentang[w][1] / rentang[w][0],
                        Math.max(0, Math.min(100, Ui.nilai(kXoF[w], 0))) / 100);
                double jarak = Math.abs(Math.log(frek / titik) / Math.log(2));
                g += vol / 100 * 6 * Math.max(0, 1 - jarak / 1.2);
            }
        }
        return Math.max(-24, Math.min(24, g));
    }
    void terapkan() {
        try {
            if (!cAktif.isChecked()) {
                if (dp != null) dp.setEnabled(false);
                if (eqCadangan != null) eqCadangan.setEnabled(false);
                if (bass != null) bass.setEnabled(false);
                info.setText("Equalizer mati");
                return;
            }
            if (Build.VERSION.SDK_INT >= 28) {
                if (dp == null) {
                    DynamicsProcessing.Config.Builder cfg = new DynamicsProcessing.Config.Builder(
                            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                            2, true, 32, false, 0, false, 0, true);
                    dp = new DynamicsProcessing(0, 0, cfg.build());
                }
                DynamicsProcessing.Eq eq = dp.getPreEqByChannelIndex(0);
                for (int i = 0; i < Math.min(32, eq.getBandCount()); i++) {
                    DynamicsProcessing.EqBand band = eq.getBand(i);
                    band.setCutoffFrequency((float) FREK_ISO[i]);
                    band.setGain((float) gainDi(FREK_ISO[i]));
                    eq.setBand(i, band);
                }
                eq.setEnabled(true);
                dp.setPreEqAllChannelsTo(eq);
                dp.setEnabled(true);
            } else {
                if (eqCadangan == null) eqCadangan = new Equalizer(0, 0);
                short pita = eqCadangan.getNumberOfBands();
                for (short i = 0; i < pita; i++) {
                    int frek = eqCadangan.getCenterFreq(i) / 1000;
                    short mb = (short) (gainDi(frek) * 100);
                    short[] rentang = eqCadangan.getBandLevelRange();
                    eqCadangan.setBandLevel(i, (short) Math.max(rentang[0], Math.min(rentang[1], mb)));
                }
                eqCadangan.setEnabled(true);
            }
            if (bass == null) bass = new BassBoost(0, 0);
            bass.setStrength((short) (cBass.isChecked()
                    ? Math.max(0, Math.min(100, Ui.nilai(kBass, 0))) * 10 : 0));
            bass.setEnabled(cBass.isChecked());
            info.setText("Equalizer menyala global");
        } catch (Exception e) {
            info.setText("Equalizer gagal: " + e.getMessage());
        }
    }
}
