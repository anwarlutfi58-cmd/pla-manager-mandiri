package com.pla.manajermandiri;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
/** Pemutar musik penuh: antrean, ulangi, acak. */
public class PemutarActivity extends Activity {
    TextView info;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "PLA Musik");
        info = Ui.teks(this, isi, "");
        Ui.tombol(this, isi, "Lagu sebelumnya", v -> { PemutarService.mulai(this, "sebelumnya"); segarkan(); });
        Ui.tombol(this, isi, "Putar / Jeda", v -> {
            PemutarService.mulai(this, PemutarService.berbunyi ? "jeda" : "lanjut"); segarkan(); });
        Ui.tombol(this, isi, "Lagu berikutnya", v -> { PemutarService.mulai(this, "berikutnya"); segarkan(); });
        Ui.tombol(this, isi, "Ulangi: " + namaUlangi(), v -> {
            int m = (Ui.prefs(this).getInt("ulangi", 0) + 1) % 3;
            Ui.prefs(this).edit().putInt("ulangi", m).apply();
            ((Button) v).setText("Ulangi: " + namaUlangi());
            v.setContentDescription("Ulangi: " + namaUlangi());
        });
        CheckBox acak = Ui.centang(this, isi, "Acak");
        acak.setChecked(Ui.prefs(this).getBoolean("acak", false));
        acak.setOnCheckedChangeListener((v, on) ->
                Ui.prefs(this).edit().putBoolean("acak", on).apply());
        for (int i = 0; i < PemutarService.antrean.size(); i++) {
            int idx = i;
            String nama = new java.io.File(PemutarService.antrean.get(i)).getName();
            Ui.tombol(this, isi, (i + 1) + ". " + nama, v -> {
                PemutarService.posisi = idx;
                PemutarService.mulai(this, "putar");
                segarkan();
            });
        }
        setContentView(Ui.layar(this, isi));
        segarkan();
    }
    String namaUlangi() {
        int m = Ui.prefs(this).getInt("ulangi", 0);
        return m == 0 ? "mati" : m == 1 ? "semua lagu" : "lagu ini";
    }
    void segarkan() {
        info.postDelayed(() -> info.setText(PemutarService.judul + "\nLagu "
                + (PemutarService.posisi + 1) + " dari " + PemutarService.antrean.size()), 300);
    }
}
