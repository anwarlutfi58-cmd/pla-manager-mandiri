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

/** Bagian PemisahSuaraActivity: pasangan ADB: sambungkan, izin, lanjut dan pengaturan pengembang.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraPairing extends PemisahSuaraSaklar {
    // -------------------------------------------------------------- pairing

    void sambungkanPairing() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            pairingMenungguIzin = true;
            Toast.makeText(this, "Alur sambungan ini mengisi kode lewat "
                    + "notifikasi, jadi aplikasi perlu izin notifikasi. "
                    + "Izinkan pada permintaan yang muncul, lalu alur "
                    + "dilanjutkan otomatis.", Toast.LENGTH_LONG).show();
            requestPermissions(
                    new String[]{"android.permission.POST_NOTIFICATIONS"}, 71);
            return;
        }
        lanjutPairing();
    }

    public void onRequestPermissionsResult(int req, String[] izin, int[] hasil) {
        super.onRequestPermissionsResult(req, izin, hasil);
        if (req != 71 || !pairingMenungguIzin) return;
        pairingMenungguIzin = false;
        if (hasil.length > 0 && hasil[0] == PackageManager.PERMISSION_GRANTED) {
            lanjutPairing();
        } else {
            Toast.makeText(this, "Izin notifikasi belum diberikan, jadi "
                    + "kolom kode di notifikasi tidak bisa tampil. Sebagai "
                    + "cadangan, kode diisi di dalam aplikasi — tetapi "
                    + "ingat, keluar dari jendela kode di Debugging Nirkabel "
                    + "biasanya membatalkan penyambungan.",
                    Toast.LENGTH_LONG).show();
            dialogCadangan();
        }
    }

    void lanjutPairing() {
        AdbMandiri.tampilkanNotifikasiPairing(this);
        Toast.makeText(this, "Notifikasi berisi kolom kode sudah dipasang. "
                + "Sekarang dibuka Pengaturan Pengembang: buka Debugging "
                + "Nirkabel, nyalakan, tampilkan kode penyambungan, lalu "
                + "tarik tirai notifikasi dan ketik kodenya di notifikasi "
                + "PLA Manajer — jangan keluar dari layar kode itu.",
                Toast.LENGTH_LONG).show();
        bukaPengaturanPengembang();
    }

    void bukaPengaturanPengembang() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
                umumkan("Pengaturan Pengembang tidak terbuka langsung, "
                        + "Pengaturan biasa yang dibuka.");
            } catch (Exception e2) {
                Toast.makeText(this,
                        "Pengaturan Pengembang tidak bisa dibuka di HP ini.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }
}
