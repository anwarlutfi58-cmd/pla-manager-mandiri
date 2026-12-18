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

/** Bagian PemisahSuaraActivity: keluaran pemutar, fokus audio ganda dan tombol kelompok.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraKeluaran extends PemisahSuaraLayar {
    /** Terapkan pilihan keluaran ke pemutar yang sedang jalan sekarang.
     *  PemutarService menerapkan prefs yang sama tiap lagu mulai/
     *  berganti dan tiap lanjut dari jeda. */
    void terapkanKeluaranPemutar(String nilai) {
        if (Build.VERSION.SDK_INT < 28) return;
        try {
            MediaPlayer player = PemutarService.player;
            if (player == null) return;
            if ("sistem".equals(nilai)) {
                player.setPreferredDevice(null);
                return;
            }
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            AudioDeviceInfo tujuan = null;
            for (AudioDeviceInfo d
                    : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if ("speaker".equals(nilai)
                        && t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) tujuan = d;
                if ("bluetooth".equals(nilai)
                        && (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        || t == AudioDeviceInfo.TYPE_BLE_HEADSET
                        || t == AudioDeviceInfo.TYPE_HEARING_AID)) tujuan = d;
            }
            player.setPreferredDevice(tujuan);
        } catch (Exception ignored) { }
    }

    /** Dialog Fokus Audio Ganda sekali saat pertama menyalakan. */
    void tanyaFokusGandaLaluNyalakan() {
        int jawab = Ui.prefs(this).getInt("pemisah_multifocus", 0);
        if (jawab != 0) { nyalakan(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Fokus Audio Ganda")
                .setMessage("Agar pesan suara atau video di aplikasi lain "
                        + "tidak menghentikan musik yang sedang diputar di "
                        + "Bluetooth, Android punya pengaturan bernama fokus "
                        + "audio ganda (beberapa aplikasi boleh bersuara "
                        + "bersamaan). Pembantu pemisah suara bisa "
                        + "menyalakannya untuk Anda. Panggilan telepon tetap "
                        + "menjeda semuanya. Nyalakan fokus audio ganda?")
                .setPositiveButton("Setuju", (d, w) -> {
                    Ui.prefs(this).edit().putInt("pemisah_multifocus", 1).apply();
                    nyalakan();
                })
                .setNegativeButton("Tidak", (d, w) -> {
                    Ui.prefs(this).edit().putInt("pemisah_multifocus", 2).apply();
                    nyalakan();
                })
                .setCancelable(false)
                .show();
    }

    public void onBackPressed() {
        if (pemilihTerbuka) bangunLayar();
        else super.onBackPressed();
    }

    /** Ringkasan kelompok persis lama: "N aplikasi: nama, nama, dan
     *  lainnya" atau "Belum ada aplikasi dipilih". */
    String ringkasanKelompok(String kelompok) {
        java.util.List<Integer> uids = rute.daftar(kelompok);
        if (uids.isEmpty()) return "Belum ada aplikasi dipilih";
        java.util.List<String> nama = new ArrayList<>();
        for (int uid : uids) nama.add(namaDariUid(uid));
        Collections.sort(nama, String.CASE_INSENSITIVE_ORDER);
        String tampil = String.join(", ",
                nama.subList(0, Math.min(3, nama.size())));
        return nama.size() > 3
                ? nama.size() + " aplikasi: " + tampil + ", dan lainnya"
                : nama.size() + " aplikasi: " + tampil;
    }

    void segarkanTombolKelompok() {
        if (bSpeaker != null) {
            String ringkas = ringkasanKelompok(MesinRute.SPEAKER);
            bSpeaker.setText("Aplikasi di speaker HP\n" + ringkas);
            bSpeaker.setContentDescription("Aplikasi di speaker HP. " + ringkas
                    + ". Ketuk untuk memilih aplikasi di speaker HP.");
        }
        if (bHeadset != null) {
            String ringkas = ringkasanKelompok(MesinRute.HEADSET);
            bHeadset.setText("Aplikasi di Bluetooth / headset kabel\n" + ringkas);
            bHeadset.setContentDescription(
                    "Aplikasi di Bluetooth / headset kabel. " + ringkas
                    + ". Ketuk untuk memilih aplikasi di Bluetooth / headset kabel.");
        }
    }
}
