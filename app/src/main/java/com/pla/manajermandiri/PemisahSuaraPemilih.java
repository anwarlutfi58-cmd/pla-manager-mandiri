package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinRute;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bagian PemisahSuaraActivity: pemilih aplikasi satu kelompok.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraPemilih extends PemisahSuaraStatusKoneksi {
    List<AplikasiPilihan> daftarAplikasi() {
        List<AplikasiPilihan> hasil = new ArrayList<>();
        PackageManager pm = getPackageManager();
        Intent maksud = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<Integer> uidTerlihat = new HashSet<>();
        for (ResolveInfo ri : pm.queryIntentActivities(maksud, 0)) {
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            // Aplikasi sendiri ikut daftar, persis lama.
            if (!uidTerlihat.add(ai.uid)) continue;                // satu baris per uid
            CharSequence label = pm.getApplicationLabel(ai);
            hasil.add(new AplikasiPilihan(ai.uid,
                    label != null ? label.toString() : ai.packageName));
        }
        Collections.sort(hasil, (a, b) -> a.nama.compareToIgnoreCase(b.nama));
        return hasil;
    }

    String namaDariUid(int uid) {
        try {
            String[] paket = getPackageManager().getPackagesForUid(uid);
            if (paket != null && paket.length > 0) {
                ApplicationInfo ai = getPackageManager().getApplicationInfo(paket[0], 0);
                CharSequence label = getPackageManager().getApplicationLabel(ai);
                if (label != null) return label.toString();
                return paket[0];
            }
        } catch (Exception ignored) { }
        return "Aplikasi uid " + uid;
    }

    /** Pemilih aplikasi satu kelompok: daftar vertikal nama + centang.
     *  Mencentang di sini mengeluarkan aplikasi itu dari kelompok lain. */
    void bukaPemilih(String kelompok) {
        boolean speaker = MesinRute.SPEAKER.equals(kelompok);
        pemilihTerbuka = true;
        LinearLayout isi = new LinearLayout(this);
        TextView judul = Ui.judul(this, isi, speaker
                ? "Aplikasi di speaker HP"
                : "Aplikasi di Bluetooth / headset kabel");
        judul.setContentDescription(speaker
                ? "Pilih aplikasi di speaker HP"
                : "Pilih aplikasi di Bluetooth / headset kabel");
        setTitle(judul.getText());
        TextView jumlah = Ui.teks(this, isi, "");
        Runnable segarkanJumlah = () -> {
            String t = rute.daftar(kelompok).size()
                    + " aplikasi dipilih di kelompok ini.";
            jumlah.setText(t);
            jumlah.setContentDescription(t);
        };
        segarkanJumlah.run();
        TextView info = Ui.teks(this, isi, "");
        String tempat = speaker ? "di speaker HP"
                : "di Bluetooth / headset kabel";
        for (AplikasiPilihan ap : daftarAplikasi()) {
            CheckBox c = Ui.centang(this, isi, ap.nama);
            boolean masuk = kelompok.equals(rute.kelompok(ap.uid));
            c.setChecked(masuk);
            c.setContentDescription(ap.nama + ", " + tempat
                    + (masuk ? ", tercentang" : ", tidak tercentang"));
            c.setOnCheckedChangeListener((v, on) -> {
                v.setContentDescription(ap.nama + ", " + tempat
                        + (on ? ", tercentang" : ", tidak tercentang"));
                if (on) rute.tetapkan(ap.uid, kelompok);
                else rute.hapus(ap.uid);
                simpanRute();
                segarkanJumlah.run();
                String pesan = ap.nama + (on
                        ? (speaker ? " masuk kelompok speaker HP."
                                   : " masuk kelompok Bluetooth / headset kabel.")
                        : " dikeluarkan dari kelompok ini.");
                info.setText(pesan);
                info.announceForAccessibility(pesan);
            });
        }
        Button kembali = Ui.tombol(this, isi, "Kembali", v -> bangunLayar());
        kembali.setContentDescription("Kembali ke layar Pemisah Suara");
        setContentView(Ui.layar(this, isi));
        status = null;
        statusPisah = statusBluetooth = statusAdb = statusShizuku = null;
        bSpeaker = bHeadset = bAdb = null;
    }
}
