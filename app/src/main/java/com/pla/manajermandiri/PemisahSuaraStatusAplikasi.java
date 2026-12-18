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

/** Bagian PemisahSuaraActivity: status aplikasi dan perangkat keluaran per uid.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraStatusAplikasi extends PemisahSuaraPairing {
    // --------------------------------------------------------------- status

    void periksaStatusAplikasi() {
        StringBuilder sb = new StringBuilder();
        if (rute.kosong()) {
            sb.append("Belum ada aplikasi di kelompok mana pun.");
            umumkan(sb.toString());
            return;
        }
        java.util.Map<Integer, Integer> perangkatPerUid =
                perangkatAktifPerUid();
        boolean headsetKabel = adaHeadsetKabel();
        for (int uid : rute.daftar(MesinRute.SPEAKER))
            sb.append(barisStatus(uid, "target speaker HP", 2,
                    perangkatPerUid)).append("\n");
        for (int uid : rute.daftar(MesinRute.HEADSET)) {
            int target = headsetKabel ? 3 : 8;
            sb.append(barisStatus(uid, "target Bluetooth/headset kabel",
                    target, perangkatPerUid)).append("\n");
        }
        umumkan(sb.toString().trim());
    }

    String barisStatus(int uid, String targetLabel, int tipeTarget,
            java.util.Map<Integer, Integer> perangkatPerUid) {
        String nama = namaDariUid(uid);
        Integer tipe = perangkatPerUid.get(uid);
        if (tipe == null)
            return "- " + nama + " (" + targetLabel
                    + "): sedang tidak memutar suara.";
        String perangkat = namaPerangkat(tipe);
        boolean sesuai = tipe == tipeTarget
                || (tipeTarget == 3 && (tipe == 3 || tipe == 4))
                || (tipeTarget == 8 && (tipe == 8 || tipe == 26 || tipe == 27));
        return "- " + nama + " (" + targetLabel + "): sedang diputar di "
                + perangkat + "."
                + (sesuai ? " Sesuai."
                        : " TIDAK SESUAI — hentikan lalu putar ulang "
                                + "aplikasinya.");
    }

    /** uid -> tipe perangkat keluaran sebenarnya dari konfigurasi
     *  pemutaran aktif Android. */
    java.util.Map<Integer, Integer> perangkatAktifPerUid() {
        java.util.Map<Integer, Integer> hasil = new java.util.HashMap<>();
        if (Build.VERSION.SDK_INT < 26) return hasil;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            for (AudioPlaybackConfiguration cfg
                    : am.getActivePlaybackConfigurations()) {
                int uid = -1;
                int tipe = -1;
                try {
                    uid = (Integer) cfg.getClass().getMethod("getClientUid")
                            .invoke(cfg);
                } catch (Exception ignored) { }
                try {
                    Object dev = cfg.getClass()
                            .getMethod("getAudioDeviceInfo").invoke(cfg);
                    if (dev instanceof AudioDeviceInfo)
                        tipe = ((AudioDeviceInfo) dev).getType();
                } catch (Exception ignored) { }
                if (uid > 0) hasil.put(uid, tipe);
            }
        } catch (Exception ignored) { }
        return hasil;
    }

    boolean adaHeadsetKabel() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            for (AudioDeviceInfo d
                    : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET
                        || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                        || t == AudioDeviceInfo.TYPE_USB_HEADSET) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    static String namaPerangkat(int tipe) {
        switch (tipe) {
            case 1: return "speaker telinga";
            case 2: return "speaker HP";
            case 3: case 4: return "headset kabel";
            case 7: return "Bluetooth jalur panggilan";
            case 8: case 26: case 27: return "speaker Bluetooth";
            case 11: case 22: return "perangkat USB";
            case -1: return "perangkat tidak terbaca";
            default: return "perangkat tipe " + tipe;
        }
    }
}
