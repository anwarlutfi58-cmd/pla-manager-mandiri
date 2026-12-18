package com.pla.manajermandiri;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import java.util.*;
/** Pengaturan: saklar pengguna yang mengaktifkan. */
public class PengaturanActivity extends Activity {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Pengaturan");
        saklar(isi, "Tampilkan Pemutar Terakhir di Beranda", "mini_player", true);
        saklar(isi, "Tampilkan Tombol Equalizer di Beranda", "tampil_equalizer", true);
        saklar(isi, "Suara Selesai Operasi Berkas", "nada_selesai", true);
        saklar(isi, "Sembunyikan berkas dan folder berawalan titik", "sembunyi_titik", true);
        Ui.tombol(this, isi, "Tampilkan lagi berkas tersembunyi", v -> {
            Ui.prefs(this).edit().remove("tersembunyi").apply();
            Ui.toast(this, "Berkas tersembunyi ditampilkan lagi");
            Ui.nadaSelesai(this);
        });
        Ui.teks(this, isi, "PLA Manajer Mandiri dibangun dari nol, tanpa pustaka orang lain.");
        setContentView(Ui.layar(this, isi));
    }
    void saklar(LinearLayout isi, String label, String kunci, boolean bawaan) {
        CheckBox c = Ui.centang(this, isi, label);
        c.setChecked(Ui.prefs(this).getBoolean(kunci, bawaan));
        c.setContentDescription(label + (c.isChecked() ? ", tercentang" : ", tidak tercentang"));
        c.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean(kunci, on).apply();
            v.setContentDescription(label + (on ? ", tercentang" : ", tidak tercentang"));
        });
    }
}
