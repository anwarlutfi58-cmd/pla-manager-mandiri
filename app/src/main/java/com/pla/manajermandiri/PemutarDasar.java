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

/** Bagian dasar PemutarActivity: field/keadaan pemutar, penerima keadaan dan penyegar penggeser.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class PemutarDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void siapkanAntreanDariIntent(Intent intent, boolean awal);
    abstract void mintaIzinSekali();
    abstract void daftarPenerima();
    abstract void perbaruiTombolPutar(boolean putar);
    abstract void perbaruiLabelUlangi();
    abstract void bagikanLagu();
    abstract void pastikanEfekPemutar();
    abstract void lepasEqPemutar();
    abstract void lepasBassPemutar();
    abstract void dialogEfek();
    abstract void isiPitaEq(LinearLayout wadah);

    TextView penghitung, judulLagu, waktuBerjalan, waktuTotal;

    SeekBar penggeser;

    Button tombolPutarJeda, tombolUlangi, tombolAcak;

    List<String> daftarJalur = new ArrayList<>();

    int indeksKini = 0;

    boolean acak;

    int modeUlangi;

    final Handler handler = new Handler(Looper.getMainLooper());

    // Efek pemutar menempel sekali per sesi audio.
    Equalizer eqPemutar;

    int sesiEq = -1;

    BassBoost bassPemutar;

    int sesiBass = -1;

    static final int[] FREK_GLOBAL = {
            20, 25, 31, 39, 49, 61, 76, 95, 119, 149, 186, 232, 290, 362, 453, 566,
            707, 883, 1100, 1380, 1720, 2150, 2690, 3360, 4200, 5250, 6560, 8200,
            10250, 12810, 16010, 20000};

    final BroadcastReceiver penerimaKeadaan = new BroadcastReceiver() {
        public void onReceive(Context ctx, Intent intent) {
            if (intent == null) return;
            if (PemutarService.AKSI_KEADAAN.equals(intent.getAction())) {
                boolean putar = intent.getBooleanExtra("extra_playing", false);
                indeksKini = intent.getIntExtra("extra_index", indeksKini);
                String judulDariLayanan = intent.getStringExtra("extra_title");
                int durasi = intent.getIntExtra("extra_duration", 0);
                int pos = intent.getIntExtra("extra_position", 0);
                perbaruiTombolPutar(putar);
                if (judulDariLayanan != null && !judulDariLayanan.isEmpty())
                    judulLagu.setText(judulDariLayanan);
                else if (indeksKini >= 0 && indeksKini < daftarJalur.size())
                    judulLagu.setText(new File(daftarJalur.get(indeksKini)).getName());
                judulLagu.setContentDescription(judulLagu.getText());
                penghitung.setText((indeksKini + 1) + " dari " + daftarJalur.size());
                penghitung.setContentDescription(penghitung.getText());
                if (durasi > 0) {
                    penggeser.setMax(durasi);
                    penggeser.setProgress(pos);
                    waktuBerjalan.setText(PemutarKontrol.formatWaktu(pos));
                    waktuTotal.setText(PemutarKontrol.formatWaktu(durasi));
                }
                pastikanEfekPemutar();
            } else if (PemutarService.AKSI_SELESAI.equals(intent.getAction())) {
                perbaruiTombolPutar(false);
            }
        }
    };

    final Runnable penyegarGeser = new Runnable() {
        public void run() {
            if (PemutarService.berbunyi) {
                int kini = PemutarService.posisiMs();
                int total = PemutarService.durasiMs();
                if (total > 0) {
                    penggeser.setMax(total);
                    penggeser.setProgress(kini);
                    waktuBerjalan.setText(PemutarKontrol.formatWaktu(kini));
                    waktuTotal.setText(PemutarKontrol.formatWaktu(total));
                }
            }
            handler.postDelayed(this, 1000);
        }
    };
}
