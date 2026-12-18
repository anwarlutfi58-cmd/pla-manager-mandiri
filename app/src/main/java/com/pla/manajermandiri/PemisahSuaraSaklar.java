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

/** Bagian PemisahSuaraActivity: saklar nyala/mati pemisahan suara.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraSaklar extends PemisahSuaraPemilih {
    // ------------------------------------------------------- nyala / mati

    void gagalNyalakan(String pesan) {
        abaikanCentang = true;
        if (cPisah != null) cPisah.setChecked(false);
        abaikanCentang = false;
        pisahMenyala = false;
        Ui.prefs(this).edit().putBoolean("pemisah_aktif", false).apply();
        umumkan(pesan);
    }

    void nyalakan() {
        if (Build.VERSION.SDK_INT < 31) {
            gagalNyalakan("Mode lanjutan ini butuh Android 12 ke atas; HP ini Android "
                    + Build.VERSION.RELEASE + ", rute per aplikasi belum bisa dijalankan.");
            return;
        }
        if (rute.kosong()) {
            gagalNyalakan("Belum ada aplikasi yang dipilih. Pilih dulu aplikasi "
                    + "di kelompok speaker HP atau Bluetooth / headset kabel.");
            return;
        }
        simpanRute(); // berkas peta terbaru sebelum penolong dinyalakan
        umumkan("Menyambungkan penolong, tunggu sebentar.");
        AdbMandiri.temukanPort(this, false, (ok, host, port, pesan) -> {
            String h = host;
            int p = port;
            if (!ok) { // pakai sambungan terakhir yang tercatat, bila ada
                h = Ui.prefs(this).getString("adb_host", "");
                p = Ui.prefs(this).getInt("adb_port", 0);
                if (h.isEmpty() || p <= 0) {
                    runOnUiThread(() -> gagalNyalakan(pesan));
                    return;
                }
            } else {
                Ui.prefs(this).edit().putString("adb_host", h).putInt("adb_port", p).apply();
            }
            String apk = getApplicationInfo().sourceDir;
            AdbMandiri.mulaiPenolong(this, h, p, apk,
                    berkasPeta().getAbsolutePath(), berkasStatus().getAbsolutePath(),
                    (berhasil, kabar) -> runOnUiThread(() -> {
                        if (berhasil) {
                            umumkan("Pemisah suara menyala. " + kabar);
                            Ui.nadaSelesai(this);
                        }
                        else gagalNyalakan(kabar);
                    }));
        });
    }

    void matikan() {
        umumkan("Mematikan penolong, memeriksa pid-nya benar-benar hilang.");
        String host = Ui.prefs(this).getString("adb_host", "");
        int port = Ui.prefs(this).getInt("adb_port", 0);
        AdbMandiri.hentikanPenolong(this, host, port,
                berkasStatus().getAbsolutePath(),
                (ok, pesan) -> runOnUiThread(() -> umumkan(
                        (ok ? "Pemisah suara mati. " : "Pemisah suara belum mati. ") + pesan)));
    }
}
