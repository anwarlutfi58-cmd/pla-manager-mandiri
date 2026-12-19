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

/** Bagian PemutarActivity: izin, penerima, tombol putar/ulangi, daur hidup dan bagikan lagu.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarActivity, bukan layar/kelas tersendiri. */
abstract class PemutarKontrol extends PemutarAntrean {
    /** Cadangan saja: izin notifikasi/Bluetooth sudah terkumpul di
     * halaman Izin Aplikasi di awal; bila sudah diberikan di sana,
     * pemeriksaan di bawah tidak meminta apa pun lagi di sini.
     * Permintaan ini hanya muncul bila izin dilewati di awal. */
    void mintaIzinSekali() {
        android.content.SharedPreferences p =
                getSharedPreferences("PlaPrefs", MODE_PRIVATE);
        if (p.getBoolean("permissions_requested", false)) return;
        p.edit().putBoolean("permissions_requested", true).apply();
        List<String> perlu = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            perlu.add(Manifest.permission.POST_NOTIFICATIONS);
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(
                Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED)
            perlu.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (!perlu.isEmpty())
            requestPermissions(perlu.toArray(new String[0]), 100);
    }

    void daftarPenerima() {
        IntentFilter f = new IntentFilter();
        f.addAction(PemutarService.AKSI_KEADAAN);
        f.addAction(PemutarService.AKSI_SELESAI);
        if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(penerimaKeadaan, f, Context.RECEIVER_NOT_EXPORTED);
        else
            registerReceiver(penerimaKeadaan, f);
    }

    void perbaruiTombolPutar(boolean putar) {
        String label = putar ? "Jeda" : "Putar";
        tombolPutarJeda.setText(label);
        tombolPutarJeda.setContentDescription(label);
    }

    void perbaruiLabelUlangi() {
        String label = modeUlangi == 0 ? "Ulangi Mati"
                : modeUlangi == 1 ? "Ulangi Semua" : "Ulangi Lagu Ini";
        tombolUlangi.setText(label);
        tombolUlangi.setContentDescription(label);
    }

    static String formatWaktu(int ms) {
        int s = Math.max(0, ms) / 1000;
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    protected void onResume() {
        super.onResume();
        perbaruiTombolPutar(PemutarService.berbunyi);
        if (PemutarService.berkasKini != null) {
            judulLagu.setText(new File(PemutarService.berkasKini).getName());
            judulLagu.setContentDescription(judulLagu.getText());
            int durasi = PemutarService.durasiMs();
            int pos = PemutarService.posisiMs();
            if (durasi > 0) {
                penggeser.setMax(durasi);
                penggeser.setProgress(pos);
                waktuBerjalan.setText(formatWaktu(pos));
                waktuTotal.setText(formatWaktu(durasi));
            }
        }
        pastikanEfekPemutar();
        handler.removeCallbacks(penyegarGeser);
        handler.postDelayed(penyegarGeser, 500);
    }

    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(penerimaKeadaan); } catch (Exception ignored) {}
        lepasEqPemutar();
        lepasBassPemutar();
        super.onDestroy();
    }

    /** Bagikan Lagu: FileProvider sendiri, audio/*, "Bagikan Lagu via". */
    void bagikanLagu() {
        if (PemutarService.berkasKini == null) return;
        try {
            File berkas = new File(PemutarService.berkasKini);
            Uri uri = Ui.uriBerkas(this, berkas);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("audio/*");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Bagikan Lagu via"));
            Ui.nadaSelesai(this, Ui.NADA_KIRIM_AUDIO);
        } catch (Exception e) {
            Ui.toast(this, "Gagal: " + e.getMessage());
        }
    }
}
