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

/** Bagian PemutarActivity: daur hidup dan baris tampilan pemutar.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarActivity, bukan layar/kelas tersendiri. */
abstract class PemutarLayar extends PemutarDasar {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Akar kolom penuh: isi atas (kepala/judul/waktu) di dalam
        // gulir berbobot 1, baris kontrol TETAP di paling bawah
        // akar. Target SDK 34 tanpa edge-to-edge: tepi bawah akar
        // adalah tepat di atas area navigasi sistem (tombol
        // kembali HP), jadi kontrol selalu di bawah-bawah mudah
        // dijangkau, tidak ikut bergulir dan tidak tertutup isi.
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        int padIsi = Ui.dp(this, 16);
        isi.setPadding(padIsi, padIsi, padIsi, padIsi);
        // Baris kepala Kembali | N dari M | Bagikan Lagu | Efek
        // Suara Pemutar, judul, baris waktu berjalan mm:ss |
        // penggeser Posisi Lagu | waktu total mm:ss. Waktu TEKS
        // biasa, bukan kolom isian; tidak ada kolom persen/durasi
        // di mana pun di pemutar.
        LinearLayout kepala = baris(isi);
        tombolBaris(kepala, "Kembali", v -> finish(), 0f);
        penghitung = new TextView(this);
        penghitung.setText("1 dari 1");
        penghitung.setTextSize(16);
        penghitung.setContentDescription("1 dari 1");
        kepala.addView(penghitung, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tombolBaris(kepala, "Bagikan Lagu", v -> bagikanLagu(), 0f);
        tombolBaris(kepala, "Efek Suara Pemutar", v -> dialogEfek(), 0f);
        judulLagu = Ui.judul(this, isi, "");
        LinearLayout barisWaktu = baris(isi);
        waktuBerjalan = teksWaktu(barisWaktu);
        penggeser = new SeekBar(this);
        penggeser.setContentDescription("Posisi Lagu");
        barisWaktu.addView(penggeser, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        waktuTotal = teksWaktu(barisWaktu);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        akar.addView(gulir, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        // Kontrol bawah, urutan tetap Acak | Sebelumnya |
        // Putar/Jeda | Berikutnya | Ulangi. Label pendek sekali
        // baca; keadaan Acak/Ulangi terbaca dari labelnya.
        // Perintah ke layanan sama persis seperti sebelumnya:
        // logika antrean/notifikasi tidak diubah di sini.
        LinearLayout kontrol = new LinearLayout(this);
        kontrol.setOrientation(LinearLayout.HORIZONTAL);
        kontrol.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int padKontrol = Ui.dp(this, 8);
        kontrol.setPadding(padKontrol, padKontrol, padKontrol, padKontrol);
        tombolAcak = tombolKontrolBawah(kontrol, "Acak", v -> {
            acak = !acak;
            Ui.prefs(this).edit().putBoolean("acak", acak).apply();
            perbaruiLabelAcak();
            Ui.toast(this, acak ? "Acak Aktif" : "Acak Mati");
        });
        tombolKontrolBawah(kontrol, "Sebelumnya",
                v -> PemutarService.perintah(this, "sebelumnya"));
        tombolPutarJeda = tombolKontrolBawah(kontrol, "Putar", v -> {
            if (PemutarService.berbunyi)
                PemutarService.perintah(this, "putar_jeda");
            else
                PemutarService.perintah(this, "lanjut");
        });
        tombolKontrolBawah(kontrol, "Berikutnya",
                v -> PemutarService.perintah(this, "berikutnya"));
        tombolUlangi = tombolKontrolBawah(kontrol, "Ulangi Mati", v -> {
            modeUlangi = (modeUlangi + 1) % 3;
            Ui.prefs(this).edit().putInt("ulangi", modeUlangi).apply();
            perbaruiLabelUlangi();
            Ui.toast(this, modeUlangi == 0 ? "Ulangi: Mati"
                    : modeUlangi == 1 ? "Ulangi: Semua" : "Ulangi: Lagu Ini");
        });
        akar.addView(kontrol, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(akar);

        modeUlangi = Ui.prefs(this).getInt("ulangi", 0);
        acak = Ui.prefs(this).getBoolean("acak", false);
        perbaruiLabelUlangi();
        perbaruiLabelAcak();
        mintaIzinSekali();
        daftarPenerima();
        penggeser.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                if (dariPengguna) PemutarService.lompatKe(p);
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });

        siapkanAntreanDariIntent(getIntent(), true);
    }

    /** Baris mendatar persis susunan lama (kepala/waktu/kontrol). */
    LinearLayout baris(LinearLayout isi) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(android.view.Gravity.CENTER_VERTICAL);
        isi.addView(b, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return b;
    }

    Button tombolBaris(LinearLayout baris, String label,
                       View.OnClickListener klik, float bobot) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        WarnaAksen.terapkan(this, b);
        // Kontrol lama tombol ikon 40/48/64dp; teks tetap, 14sp,
        // tinggi minimum 48dp, padding samping 8dp.
        Ui.rapikanTombol(this, b);
        b.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        b.setOnClickListener(klik);
        baris.addView(b, bobot > 0
                ? new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, bobot)
                : new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
        return b;
    }

    /** Tombol kontrol bawah: lebar sama berlima (bobot 1),
     *  tinggi tetap 64dp, padding samping kecil 4dp, teks maks
     *  2 baris di tengah — sasaran ketuk besar dan tepat di
     *  tepi bawah layar, label tidak terpotong. */
    Button tombolKontrolBawah(LinearLayout kontrol, String label,
                              View.OnClickListener klik) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        WarnaAksen.terapkan(this, b);
        Ui.rapikanTombol(this, b);
        b.setMinHeight(Ui.dp(this, 64));
        b.setMinimumHeight(Ui.dp(this, 64));
        b.setMaxLines(2);
        b.setGravity(android.view.Gravity.CENTER);
        b.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        b.setOnClickListener(klik);
        kontrol.addView(b, new LinearLayout.LayoutParams(
                0, Ui.dp(this, 64), 1f));
        return b;
    }

    /** Keadaan acak terbaca sekali dari label TalkBack-nya. */
    void perbaruiLabelAcak() {
        if (tombolAcak == null) return;
        tombolAcak.setText("Acak");
        tombolAcak.setContentDescription(acak ? "Acak Aktif" : "Acak Mati");
    }

    /** Waktu mm:ss: teks baca-saja, bukan kolom yang bisa diketik. */
    TextView teksWaktu(LinearLayout baris) {
        TextView t = new TextView(this);
        t.setText("00:00");
        t.setTextSize(16);
        t.setFocusable(false);
        baris.addView(t, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return t;
    }
}
