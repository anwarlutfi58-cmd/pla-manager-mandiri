package com.pla.manajermandiri;

import android.app.Activity;
import android.content.SharedPreferences;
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

/**
 * Equalizer 32 Band (Global) persis pla-Manager lama: judul, baris
 * status, saklar "Aktifkan Equalizer" + tombol "Segarkan" di atas,
 * "Bass Boost: N%" kolom persen, "Crossover 4-Way" per way judul +
 * kolom "Frekuensi 1W Subwoofer" persen dengan bacaan Hz + kolom
 * "Volume 1W Subwoofer" persen, pemisah "─── 32 Band Frekuensi
 * ───", 32 pita frekuensi kolom dB. Keadaan tersimpan di prefs
 * (saklar memakai kunci "eq_enabled" yang sama dengan Pengaturan);
 * Segarkan menolkan semua tanpa mengubah saklar. Tanpa centang
 * terpisah Bass/Crossover.
 *
 * Mesin: efek audiofx sesi global 0 sebisa Android —
 * DynamicsProcessing 32 pita (Android 9+) atau Equalizer bawaan
 * sebagai cadangan, ditambah BassBoost sesi 0. Status jujur:
 * menempel atau belum menempel beserta alasannya; Android boleh
 * menolak/mengabaikan sesi global di sebagian HP.
 */
public class EqualizerActivity extends Activity {
    static DynamicsProcessing dp;
    static Equalizer eqCadangan;
    static BassBoost bass;

    // 32 frekuensi pita persis pla-Manager lama.
    static final int[] FREK = {
            20, 25, 31, 39, 49, 61, 76, 95, 119, 149, 186, 232, 290, 362, 453, 566,
            707, 883, 1100, 1380, 1720, 2150, 2690, 3360, 4200, 5250, 6560, 8200,
            10250, 12810, 16010, 20000};
    static final String[] NAMA_WAY = {"Subwoofer", "Bass", "Menengah", "Tinggi"};
    static final int[] WAY_BAWAH = {20, 60, 300, 1000};
    static final int[] WAY_ATAS = {120, 250, 950, 20000};

    TextView status, labelBass;
    Switch saklar;
    EditText kolomBass;
    TextView[] labelFrekWay = new TextView[4];
    TextView[] labelVolWay = new TextView[4];
    EditText[] kolomFrekWay = new EditText[4];
    EditText[] kolomVolWay = new EditText[4];
    TextView[] labelPita = new TextView[32];
    EditText[] kolomPita = new EditText[32];
    boolean abaikan = false;

    int bassPersen;
    int[] frekWay = new int[4];
    int[] volWay = new int[4];
    int[] pitaDb = new int[32];

    SharedPreferences prefs() { return Ui.prefs(this); }
    boolean menyala() { return prefs().getBoolean("eq_enabled", false); }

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
            boolean ok = terapkan();
            // Layanan latar + notifikasi persis lama.
            android.content.Intent layanan =
                    new android.content.Intent(this, EqualizerService.class);
            if (on) {
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(layanan);
                else startService(layanan);
            } else stopService(layanan);
            if (on) {
                Toast.makeText(this, ok
                        ? "Equalizer global AKTIF untuk semua aplikasi"
                        : "Equalizer belum menempel di sesi global",
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Equalizer MATI.", Toast.LENGTH_SHORT).show();
            }
        });
        barisSaklar.addView(saklar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button segarkan = new Button(this);
        segarkan.setText("Segarkan");
        segarkan.setContentDescription("Segarkan, semua kembali nol");
        segarkan.setOnClickListener(v -> segarkanSemua());
        barisSaklar.addView(segarkan);
        isi.addView(barisSaklar);

        labelBass = Ui.teks(this, isi, "");
        kolomBass = kolom(isi, bassPersen, "Kolom Bass Boost persen", nilai -> {
            bassPersen = jepit(nilai, 0, 100);
            prefs().edit().putInt("eq_bass_persen", bassPersen).apply();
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
            kepala.setTextSize(16);
            kepala.setContentDescription(judulWay);
            labelFrekWay[way] = Ui.teks(this, isi, "");
            kolomFrekWay[way] = kolom(isi, frekWay[way],
                    "Kolom Frekuensi " + (way + 1) + "W " + NAMA_WAY[way] + " persen",
                    nilai -> {
                        frekWay[way] = jepit(nilai, 0, 100);
                        prefs().edit().putInt("eq_xo_frek_" + way, frekWay[way]).apply();
                        gambarLabelWay(way);
                        terapkan();
                    });
            labelVolWay[way] = Ui.teks(this, isi, "");
            kolomVolWay[way] = kolom(isi, volWay[way],
                    "Kolom Volume " + (way + 1) + "W " + NAMA_WAY[way] + " persen",
                    nilai -> {
                        volWay[way] = jepit(nilai, 0, 200);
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
            kolomPita[pita] = kolom(isi, pitaDb[pita],
                    "Kolom pita " + FREK[pita] + " Hz desibel", nilai -> {
                        pitaDb[pita] = jepit(nilai, -15, 15);
                        prefs().edit().putInt("eq_band_" + FREK[pita], pitaDb[pita]).apply();
                        gambarLabelPita(pita);
                        terapkan();
                    });
            gambarLabelPita(pita);
        }

        setContentView(Ui.layar(this, isi));
        terapkan();
    }

    void muatKeadaan() {
        SharedPreferences p = prefs();
        bassPersen = jepit(p.getInt("eq_bass_persen", 0), 0, 100);
        for (int w = 0; w < 4; w++) {
            frekWay[w] = jepit(p.getInt("eq_xo_frek_" + w, 0), 0, 100);
            volWay[w] = jepit(p.getInt("eq_xo_vol_" + w, 0), 0, 200);
        }
        for (int i = 0; i < 32; i++)
            pitaDb[i] = jepit(p.getInt("eq_band_" + FREK[i], 0), -15, 15);
    }

    /** Kolom angka: langsung berlaku saat diketik, tanpa Enter. */
    EditText kolom(LinearLayout isi, int nilaiAwal, String keterangan,
                   java.util.function.IntConsumer berubah) {
        EditText e = new EditText(this);
        e.setText(String.valueOf(nilaiAwal));
        e.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setContentDescription(keterangan + ", kini " + nilaiAwal);
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                if (abaikan) return;
                try {
                    int v = Integer.parseInt(s.toString().trim());
                    e.setContentDescription(keterangan + ", kini " + v);
                    berubah.accept(v);
                } catch (Exception ignored) {}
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
    }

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
        String v = "Volume " + nama + " " + volWay[way] + "%";
        labelVolWay[way].setText(v);
        labelVolWay[way].setContentDescription(v);
    }

    void gambarLabelPita(int pita) {
        String t = FREK[pita] + " Hz : " + pitaDb[pita] + " dB";
        labelPita[pita].setText(t);
        labelPita[pita].setContentDescription(t);
    }

    void segarkanSemua() {
        bassPersen = 0;
        for (int w = 0; w < 4; w++) { frekWay[w] = 0; volWay[w] = 0; }
        for (int i = 0; i < 32; i++) pitaDb[i] = 0;
        SharedPreferences.Editor e = prefs().edit().putInt("eq_bass_persen", 0);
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
            kolomPita[i].setText("0");
            gambarLabelPita(i);
        }
        gambarLabelBass();
        abaikan = false;
        terapkan();
        Toast.makeText(this, menyala() ? "Semua kembali nol."
                : "Semua kembali nol. Equalizer sedang mati.",
                Toast.LENGTH_LONG).show();
    }

    /** Bobot crossover satu way pada satu frekuensi, model kenop
     *  analog lama: penuh dari awal wilayah sampai titik Hz terpilih,
     *  menipis di tepinya. Volume persen menjadi dB: 100% = +6 dB. */
    double gainCrossoverDi(int frekHz) {
        double g = 0;
        for (int w = 0; w < 4; w++) {
            if (volWay[w] == 0) continue;
            int bawah = WAY_BAWAH[w];
            int titik = hzWay(w);
            double bobot;
            if (frekHz < bawah)
                bobot = 1.0 - Math.log((double) bawah / frekHz) / Math.log(1.2);
            else if (frekHz <= titik)
                bobot = 1.0;
            else
                bobot = 1.0 - Math.log((double) frekHz / titik) / Math.log(1.2);
            bobot = Math.max(0, Math.min(1, bobot));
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
        aturStatus(menempel
                ? "Status: menyala, sesi global menempel"
                : "Status: menyala, sesi global belum menempel"
                        + (galat != null ? ": " + galat : ""));
        return menempel;
    }
}
