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

/** Bagian PemisahSuaraActivity: tombol ADB, dialog cadangan Sambungkan ADB dan Shizuku.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraAdbDialog extends PemisahSuaraKeluaran {
    /** Tombol ADB: belum berpasangan = alur notifikasi kode; sudah
     *  berpasangan = Sambung Ulang ADB (cari port sambungan lalu
     *  buktikan shell menjawab echo). */
    void tombolAdb() {
        if (!Ui.prefs(this).getBoolean("adb_terpairing", false)) {
            sambungkanPairing();
            return;
        }
        Toast.makeText(this, "Menyambung ulang ADB…", Toast.LENGTH_SHORT).show();
        AdbMandiri.temukanPort(this, false, (ok, host, port, pesan) -> {
            if (!ok) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "ADB belum tersambung. Pastikan "
                            + "Debugging Nirkabel menyala, lalu coba lagi.",
                            Toast.LENGTH_LONG).show();
                    segarkanStatusKoneksi(false);
                });
                return;
            }
            AdbMandiri.jalankanPerintah(this, host, port, "echo PLA_OK",
                    (berhasil, keluar) -> runOnUiThread(() -> {
                        boolean tersambung = berhasil && keluar.contains("PLA_OK");
                        if (tersambung)
                            Ui.prefs(this).edit().putString("adb_host", host)
                                    .putInt("adb_port", port).apply();
                        Toast.makeText(this, tersambung ? "ADB tersambung."
                                : "ADB belum tersambung. Pastikan Debugging "
                                        + "Nirkabel menyala, lalu coba lagi.",
                                Toast.LENGTH_LONG).show();
                        segarkanStatusKoneksi(false);
                    }));
        });
    }

    /** Dialog cadangan "Sambungkan ADB (Cadangan)" persis lama:
     *  langkah, kolom kode, kolom port, keadaan, Pasangkan/Batal.
     *  Port hasil temuan mDNS didahulukan, port manual kolom dipakai
     *  bila temuan kosong (persis lama), keduanya diteruskan ke
     *  AdbMandiri.cobaKodePairing(c, kode, host, port, hasil). */
    void dialogCadangan() {
        LinearLayout wadah = new LinearLayout(this);
        wadah.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        wadah.setPadding(pad, pad / 2, pad, 0);

        String langkah = "1. Buka Pengaturan Pengembang, buka Debugging "
                + "Nirkabel, dan nyalakan.\n"
                + "2. Di halaman Debugging Nirkabel, ketuk \"Sambungkan "
                + "perangkat dengan kode penyambungan\". Jendela berisi kode "
                + "6 angka dan nomor port akan tampil.\n"
                + "3. Kembali ke sini SECEPATNYA (jendela kode bisa tertutup "
                + "dan kodenya kedaluwarsa), ketik kode 6 angka itu di bawah "
                + "ini, lalu ketuk Pasangkan. Port terisi otomatis bila "
                + "ditemukan; bila tidak, ketik juga nomor port dari jendela "
                + "kode itu.";
        TextView tLangkah = new TextView(this);
        tLangkah.setText(langkah);
        tLangkah.setContentDescription(langkah);
        tLangkah.setTextSize(13);
        wadah.addView(tLangkah);

        EditText kolomKodeDialog = new EditText(this);
        kolomKodeDialog.setHint("Kode penyambungan 6 angka");
        kolomKodeDialog.setInputType(InputType.TYPE_CLASS_NUMBER);
        kolomKodeDialog.setContentDescription("Kode penyambungan 6 angka");
        wadah.addView(kolomKodeDialog);

        EditText kolomPort = new EditText(this);
        kolomPort.setHint("Nomor port (bila tidak ditemukan otomatis)");
        kolomPort.setInputType(InputType.TYPE_CLASS_NUMBER);
        kolomPort.setContentDescription("Nomor port penyambungan");
        wadah.addView(kolomPort);

        TextView keadaan = new TextView(this);
        keadaan.setText("Mencari jendela penyambungan…");
        keadaan.setContentDescription(keadaan.getText());
        keadaan.setTextSize(13);
        wadah.addView(keadaan);
        // Port pairing dicari mesin yang ada; tampilkan bila ketemu.
        final String[] hostTemuan = {null};
        final int[] portTemuan = {-1};
        AdbMandiri.temukanPort(this, true, (ok, host, port, pesan) ->
                runOnUiThread(() -> {
                    if (ok) { hostTemuan[0] = host; portTemuan[0] = port; }
                    String t = ok
                            ? "Jendela penyambungan ditemukan (port " + port
                                    + "). Ketik kodenya, lalu ketuk Pasangkan."
                            : "Port belum ditemukan. Biarkan jendela kode "
                                    + "terbuka, atau ketik nomor portnya "
                                    + "secara manual.";
                    keadaan.setText(t);
                    keadaan.setContentDescription(t);
                }));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Sambungkan ADB (Cadangan)")
                .setView(wadah)
                .setNegativeButton("Batal", (d, w) -> d.dismiss())
                .setPositiveButton("Pasangkan", null)
                .create();
        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String kode = kolomKodeDialog.getText().toString().trim();
                    if (kode.length() != 6 || !kode.matches("[0-9]+")) {
                        String t = "Kodenya harus 6 angka persis seperti di "
                                + "jendela penyambungan.";
                        keadaan.setText(t);
                        keadaan.setContentDescription(t);
                        return;
                    }
                    String portManual = kolomPort.getText().toString().trim();
                    int portManualNilai = -1;
                    if (!portManual.isEmpty()) {
                        try { portManualNilai = Integer.parseInt(portManual); }
                        catch (Exception ignored) { }
                        if (portManualNilai < 1 || portManualNilai > 65535) {
                            String t = "Nomor port harus angka 1 sampai "
                                    + "65535 seperti di jendela kode.";
                            keadaan.setText(t);
                            keadaan.setContentDescription(t);
                            return;
                        }
                        Ui.prefs(this).edit()
                                .putInt("adb_port_manual", portManualNilai).apply();
                    }
                    // Persis lama: port temuan didahulukan, manual cadangan,
                    // host temuan atau 127.0.0.1.
                    int portPakai = portTemuan[0] > 0
                            ? portTemuan[0] : portManualNilai;
                    if (portPakai <= 0) {
                        String t = "Port belum ditemukan. Biarkan jendela kode "
                                + "terbuka, atau ketik nomor portnya secara manual.";
                        keadaan.setText(t);
                        keadaan.setContentDescription(t);
                        return;
                    }
                    String hostPakai = hostTemuan[0] != null
                            && !hostTemuan[0].isEmpty()
                            ? hostTemuan[0] : "127.0.0.1";
                    String t = "Sedang memasangkan…";
                    keadaan.setText(t);
                    keadaan.setContentDescription(t);
                    AdbMandiri.cobaKodePairing(this, kode, hostPakai, portPakai,
                            (ok, pesan) ->
                            runOnUiThread(() -> {
                                if (ok) {
                                    Ui.nadaSelesai(this, Ui.NADA_PEMISAH);
                                    Toast.makeText(this, "ADB tersambung. "
                                            + "Sesudah ini sambungan pulih "
                                            + "sendiri sesudah HP dinyalakan "
                                            + "ulang.", Toast.LENGTH_LONG).show();
                                    dialog.dismiss();
                                    segarkanStatusKoneksi(false);
                                } else {
                                    String gagal = "Penyambungan belum berhasil ("
                                            + pesan + "). Periksa kodenya, "
                                            + "pastikan jendela kode masih "
                                            + "terbuka dan Debugging Nirkabel "
                                            + "menyala, lalu coba lagi.";
                                    keadaan.setText(gagal);
                                    keadaan.setContentDescription(gagal);
                                }
                            }));
                }));
        dialog.show();
    }

    boolean shizukuTerpasang() {
        try {
            getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Tombol Shizuku: server jalan tetapi izin belum ada = minta
     *  izin (dialog konfirmasi Shizuku); izin sudah ada = kabari;
     *  server belum jalan = buka aplikasi Shizuku; tidak terpasang
     *  = jujur, jalan utama tetap ADB bawaan. */
    void bukaShizuku() {
        if (MesinShizuku.hidup() && !MesinShizuku.izinAda(this)) {
            boolean terkirim = MesinShizuku.mintaIzin(6101);
            Toast.makeText(this, terkirim
                    ? "Meminta izin Shizuku. Setujui dialog Shizuku yang "
                            + "tampil, lalu kembali ke layar ini."
                    : "Permintaan izin Shizuku gagal terkirim. Buka "
                            + "aplikasi Shizuku dan izinkan PLA Manajer "
                            + "di sana.",
                    Toast.LENGTH_LONG).show();
            segarkanStatusKoneksi(false);
            return;
        }
        if (MesinShizuku.hidup() && MesinShizuku.izinAda(this)) {
            Toast.makeText(this, "Shizuku jalan dan izin sudah diberikan.",
                    Toast.LENGTH_SHORT).show();
            segarkanStatusKoneksi(false);
            return;
        }
        if (shizukuTerpasang()) {
            Intent i = getPackageManager()
                    .getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (i != null) startActivity(i);
            else Toast.makeText(this, "Aplikasi Shizuku tidak bisa dibuka.",
                    Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Shizuku: tidak terpasang. Tidak apa-apa "
                    + "— jalan utama mode ini adalah ADB bawaan, Shizuku "
                    + "hanya cadangan.", Toast.LENGTH_LONG).show();
        }
        segarkanStatusKoneksi(false);
    }
}
