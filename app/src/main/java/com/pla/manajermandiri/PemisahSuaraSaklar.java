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
        // Izin Shizuku ada: jalur shell Shizuku dipakai lebih dulu;
        // gagal di tengah jalan = jatuh ke ADB bawaan di bawah.
        if (MesinShizuku.izinAda(this)) {
            nyalakanLewatShizuku();
            return;
        }
        nyalakanLewatAdb();
    }

    /** Nyalakan penolong lewat shell Shizuku, buktikan dari berkas
     *  status pid-nya; gagal = fallback ADB bawaan. */
    void nyalakanLewatShizuku() {
        String apk = getApplicationInfo().sourceDir;
        int fokus = Ui.prefs(this).getInt("pemisah_multifocus", 0);
        String argFokus = fokus == 1 ? " multifocus-on"
                : fokus == 2 ? " multifocus-off" : "";
        String perintah = "CLASSPATH=" + AdbPenolong.kutip(apk)
                + " nohup app_process /system/bin"
                + " com.pla.manajermandiri.PlaRouteHelper"
                + " " + AdbPenolong.kutip(berkasPeta().getAbsolutePath())
                + " " + AdbPenolong.kutip(berkasStatus().getAbsolutePath())
                + argFokus
                + " >/dev/null 2>&1 & echo PLA_PID:$!";
        try {
            Files.deleteIfExists(new File(
                    berkasStatus().getAbsolutePath() + ".stop").toPath());
        } catch (Exception ignored) {}
        MesinShizuku.jalankanShell(perintah, (berhasil, keluar) -> {
            int pid = -1;
            if (berhasil) {
                for (String baris : keluar.split("\n"))
                    if (baris.trim().startsWith("PLA_PID:"))
                        try {
                            pid = Integer.parseInt(
                                    baris.trim().substring(8).trim());
                        } catch (Exception ignored) {}
            }
            // Tunggu berkas status dari pid itu (penolong menulisnya).
            com.pla.manajermandiri.mesin.MesinRute.Status st = null;
            long batas = System.currentTimeMillis() + 6000;
            while (pid > 0 && System.currentTimeMillis() < batas) {
                st = bacaStatus();
                if (st != null && st.pid == pid) break;
                st = null;
                try { Thread.sleep(400); } catch (Exception ignored) {}
            }
            final com.pla.manajermandiri.mesin.MesinRute.Status statusAkhir = st;
            final int pidAkhir = pid;
            runOnUiThread(() -> {
                if (statusAkhir != null && statusAkhir.galat.isEmpty()) {
                    umumkan("Pemisah suara menyala lewat Shizuku. Penolong "
                            + "hidup, pid " + pidAkhir + ", "
                            + statusAkhir.ruteTerpasang.size()
                            + " rute terpasang.");
                    Ui.nadaSelesai(this, Ui.NADA_PEMISAH);
                } else {
                    umumkan("Jalur Shizuku belum berhasil, mencoba ADB "
                            + "bawaan.");
                    nyalakanLewatAdb();
                }
            });
        });
    }

    void nyalakanLewatAdb() {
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
                            Ui.nadaSelesai(this, Ui.NADA_PEMISAH);
                        }
                        else gagalNyalakan(kabar);
                    }));
        });
    }

    void matikan() {
        umumkan("Mematikan penolong, memeriksa pid-nya benar-benar hilang.");
        // Izin Shizuku ada: matikan lewat shell Shizuku dulu;
        // gagal = fallback ADB bawaan di bawah.
        if (MesinShizuku.izinAda(this)) {
            matikanLewatShizuku();
            return;
        }
        matikanLewatAdb();
    }

    /** Matikan penolong lewat shell Shizuku: berkas .stop, lalu
     *  kill pid dari berkas status, buktikan pid hilang. */
    void matikanLewatShizuku() {
        com.pla.manajermandiri.mesin.MesinRute.Status st = bacaStatus();
        int pid = st != null ? st.pid : -1;
        try {
            Files.write(new File(berkasStatus().getAbsolutePath() + ".stop")
                    .toPath(), new byte[0]);
        } catch (Exception ignored) {}
        if (pid <= 0) {
            runOnUiThread(() -> umumkan(
                    "Pemisah suara mati. Penolong memang tidak jalan, "
                            + "tidak ada pid tercatat."));
            return;
        }
        String perintah = "kill " + pid + " 2>/dev/null; sleep 1; "
                + "kill -0 " + pid + " 2>/dev/null && kill -9 " + pid
                + " 2>/dev/null; sleep 1; "
                + "kill -0 " + pid + " 2>/dev/null && echo MASIH_HIDUP "
                + "|| echo MATI";
        MesinShizuku.jalankanShell(perintah, (berhasil, keluar) ->
                runOnUiThread(() -> {
                    if (berhasil && keluar.contains("MATI")
                            && !keluar.contains("MASIH_HIDUP"))
                        umumkan("Pemisah suara mati lewat Shizuku. Penolong "
                                + "pid " + pid + " terbukti mati.");
                    else {
                        umumkan("Jalur Shizuku belum bisa mematikan "
                                + "penolong, mencoba ADB bawaan.");
                        matikanLewatAdb();
                    }
                }));
    }

    void matikanLewatAdb() {
        String host = Ui.prefs(this).getString("adb_host", "");
        int port = Ui.prefs(this).getInt("adb_port", 0);
        AdbMandiri.hentikanPenolong(this, host, port,
                berkasStatus().getAbsolutePath(),
                (ok, pesan) -> runOnUiThread(() -> umumkan(
                        (ok ? "Pemisah suara mati. " : "Pemisah suara belum mati. ") + pesan)));
    }
}
