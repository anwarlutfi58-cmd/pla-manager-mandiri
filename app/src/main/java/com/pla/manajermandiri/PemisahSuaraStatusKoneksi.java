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

/** Bagian PemisahSuaraActivity: status pemisahan/Bluetooth/ADB/Shizuku.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraStatusKoneksi extends PemisahSuaraAdbDialog {
    void umumkan(String pesan) {
        if (status != null) {
            status.setText(pesan);
            status.announceForAccessibility(pesan);
        }
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }

    /** Status terpisah persis lama: pemisahan, Bluetooth, ADB,
     *  Shizuku — masing-masing barisnya sendiri. */
    void segarkanStatusKoneksi(boolean awal) {
        if (statusPisah == null) return;
        MesinRute.Status st = bacaStatus();
        boolean penolongJalan = st != null && st.pid > 0
                && System.currentTimeMillis() - st.waktu <= 15000;

        String pisah;
        if (!pisahMenyala && penolongJalan)
            pisah = "Status: saklar mati, tetapi pembantu Pemisah Suara "
                    + "masih berjalan — pemisahan suara sebenarnya masih "
                    + "berlaku. Sambungkan ADB atau Shizuku, lalu matikan "
                    + "lagi saklarnya untuk menghentikannya.";
        else if (!pisahMenyala)
            pisah = "Status: Pemisahan suara NONAKTIF: saklar mati.";
        else
            pisah = "Status: Pemisahan suara AKTIF — "
                    + rute.daftar(MesinRute.SPEAKER).size()
                    + " aplikasi di speaker HP, "
                    + rute.daftar(MesinRute.HEADSET).size()
                    + " aplikasi di Bluetooth / headset kabel.";
        aturTeks(statusPisah, pisah);

        String namaBt = namaBluetoothTersambung();
        String bt;
        if (namaBt != null)
            bt = "Perangkat Bluetooth tersambung: " + namaBt;
        else if ("bluetooth".equals(Ui.prefs(this)
                .getString("pemisah_keluaran_sendiri", "sistem")))
            bt = "Belum ada perangkat Bluetooth yang tersambung. Pilihan "
                    + "Bluetooth tetap tersimpan dan berlaku begitu "
                    + "Bluetooth tersambung.";
        else
            bt = "Belum ada perangkat Bluetooth yang tersambung.";
        aturTeks(statusBluetooth, bt);

        boolean terpairing = Ui.prefs(this).getBoolean("adb_terpairing", false);
        String adb;
        if (penolongJalan)
            adb = "Sambungan ADB (tanpa Shizuku): Tersambung (jalur lokal, "
                    + "tanpa Wi-Fi)";
        else if (terpairing)
            adb = "Sambungan ADB (tanpa Shizuku): Terputus. Ketuk Sambung "
                    + "Ulang ADB untuk menyambung.";
        else
            adb = "Sambungan ADB (tanpa Shizuku): Terputus. Ketuk untuk "
                    + "menyambung";
        aturTeks(statusAdb, adb);
        if (bAdb != null) {
            bAdb.setText(terpairing ? "Sambung Ulang ADB"
                    : "Sambungkan ADB (Pairing)");
            bAdb.setContentDescription(terpairing
                    ? "Sambung ulang ADB bawaan"
                    : "Sambungkan ADB bawaan dengan kode penyambungan "
                            + "Debugging Nirkabel");
        }

        // Status Shizuku dari binder sungguhan (MesinShizuku buatan
        // sendiri): hidup/tidak, izin aplikasi ini, uid server.
        String shizuku;
        if (!shizukuTerpasang())
            shizuku = "Shizuku: tidak terpasang. Tidak apa-apa — jalan utama "
                    + "mode ini adalah ADB bawaan di atas, Shizuku hanya "
                    + "cadangan.";
        else if (!MesinShizuku.hidup())
            shizuku = "Shizuku: terpasang, tetapi servernya belum jalan "
                    + "atau binder belum diterima. Buka aplikasi Shizuku "
                    + "dan jalankan servernya; jalan ADB bawaan tetap bisa "
                    + "dipakai.";
        else if (MesinShizuku.izinAda(this))
            shizuku = "Shizuku: jalan dan izin diberikan (uid server "
                    + MesinShizuku.uidServer() + "). Pemisahan memakai "
                    + "jalur shell Shizuku; ADB bawaan jadi cadangan.";
        else
            shizuku = "Shizuku: jalan (uid server "
                    + MesinShizuku.uidServer() + "), tetapi izin untuk "
                    + "aplikasi ini belum diberikan. Ketuk Buka Shizuku "
                    + "untuk meminta izin.";
        aturTeks(statusShizuku, shizuku);
        segarkanTombolKelompok();
    }

    void aturTeks(TextView t, String teks) {
        if (t == null) return;
        t.setText(teks);
        t.setContentDescription(teks);
    }

    String namaBluetoothTersambung() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return null;
            for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        || t == AudioDeviceInfo.TYPE_BLE_HEADSET
                        || t == AudioDeviceInfo.TYPE_HEARING_AID) {
                    CharSequence nama = d.getProductName();
                    return nama != null && nama.length() > 0
                            ? nama.toString() : "Bluetooth";
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    MesinRute.Status bacaStatus() {
        try {
            File f = berkasStatus();
            if (!f.exists()) return null;
            return MesinRute.parseStatus(new String(
                    Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }
}
