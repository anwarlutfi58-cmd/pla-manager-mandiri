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

/** Bagian PemisahSuaraActivity: daur hidup, berkas rute dan bangun layar pemisah suara.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemisahSuaraActivity, bukan layar/kelas tersendiri. */
abstract class PemisahSuaraLayar extends PemisahSuaraDasar {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        pisahMenyala = Ui.prefs(this).getBoolean("pemisah_aktif", false);
        muatRute();
        bangunLayar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (status != null) segarkanStatusKoneksi(false);
    }

    // ------------------------------------------------------------ berkas

    File folderPemisah() {
        File dasar = getExternalFilesDir(null);
        if (dasar == null) dasar = getFilesDir();
        File f = new File(dasar, "pemisah");
        f.mkdirs();
        return f;
    }

    File berkasPeta() { return new File(folderPemisah(), "peta.txt"); }

    File berkasStatus() { return new File(folderPemisah(), "status.txt"); }

    void muatRute() {
        SharedPreferences p = Ui.prefs(this);
        rute = MesinRute.dariPrefs(p.getString("pemisah_speaker_uids", ""),
                p.getString("pemisah_headset_uids", ""));
    }

    /** Simpan kelompok ke prefs + tulis berkas peta (penolong yang jalan
     *  membaca perubahan berkas ini lalu menerapkan ulang sendiri). */
    void simpanRute() {
        Ui.prefs(this).edit()
                .putString("pemisah_speaker_uids", rute.keTeksPrefs(MesinRute.SPEAKER))
                .putString("pemisah_headset_uids", rute.keTeksPrefs(MesinRute.HEADSET))
                .apply();
        try {
            Files.write(berkasPeta().toPath(),
                    rute.keTeksPeta().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
        segarkanTombolKelompok();
    }

    // -------------------------------------------------------------- layar

    void bangunLayar() {
        pemilihTerbuka = false;
        LinearLayout isi = new LinearLayout(this);
        setTitle("PLA Pemisah Suara");
        TextView judul = Ui.judul(this, isi, "PLA Pemisah Suara");
        judul.setContentDescription("Layar PLA Pemisah Suara");

        boolean lanjutan = Build.VERSION.SDK_INT >= 31;
        if (!lanjutan) {
            String intro = "Mode Lanjutan membutuhkan Android 12 atau lebih baru, "
                    + "jadi belum bisa dipakai di HP ini.";
            TextView t = Ui.teks(this, isi, intro);
            t.setContentDescription(intro);
        } else {
            cPisah = Ui.centang(this, isi, "Pisahkan suara aplikasi");
            cPisah.setChecked(pisahMenyala);
            cPisah.setContentDescription("Pisahkan suara aplikasi, "
                    + (pisahMenyala ? "tercentang" : "tidak tercentang"));
            cPisah.setOnCheckedChangeListener((v, on) -> {
                v.setContentDescription("Pisahkan suara aplikasi, "
                        + (on ? "tercentang" : "tidak tercentang"));
                if (abaikanCentang) return;
                pisahMenyala = on;
                // Saklar layanan saja: menyalakan/mematikan pemisahan.
                // Tidak menghilangkan tombol Beranda — tombol hanya
                // diatur saklar Pengaturan show_pemisah_on_home.
                Ui.prefs(this).edit().putBoolean("pemisah_aktif", on).apply();
                segarkanStatusKoneksi(false);
                if (on) tanyaFokusGandaLaluNyalakan(); else matikan();
            });
        }

        // Keluaran pemutar aplikasi ini sendiri; tersimpan di prefs
        // "pemisah_keluaran_sendiri" (sistem/speaker/bluetooth) untuk
        // diterapkan PemutarService (setPreferredDevice) tiap lagu.
        RadioGroup grupRadio = new RadioGroup(this);
        grupRadio.setOrientation(LinearLayout.VERTICAL);
        String[] labelRadio = {"Ikuti Sistem (bawaan)", "Speaker HP", "Bluetooth"};
        String[] nilaiRadio = {"sistem", "speaker", "bluetooth"};
        String[] keteranganRadio = {"Keluaran pemutar musik: Ikuti Sistem, bawaan",
                "Keluaran pemutar musik: Speaker HP",
                "Keluaran pemutar musik: Bluetooth"};
        String tersimpan = Ui.prefs(this).getString("pemisah_keluaran_sendiri", "sistem");
        for (int i = 0; i < labelRadio.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setText(labelRadio[i]);
            r.setContentDescription(keteranganRadio[i]);
            r.setId(i + 1);
            grupRadio.addView(r);
            if (nilaiRadio[i].equals(tersimpan)) grupRadio.check(i + 1);
        }
        grupRadio.setOnCheckedChangeListener((g, id) -> {
            if (id < 1 || id > nilaiRadio.length) return;
            if (nilaiRadio[id - 1].equals(
                    Ui.prefs(this).getString("pemisah_keluaran_sendiri", "sistem")))
                return;
            Ui.prefs(this).edit()
                    .putString("pemisah_keluaran_sendiri", nilaiRadio[id - 1]).apply();
            terapkanKeluaranPemutar(nilaiRadio[id - 1]);
            String label = id == 1 ? "Ikuti Sistem" : labelRadio[id - 1];
            Toast.makeText(this, "Keluaran pemutar musik: " + label,
                    Toast.LENGTH_SHORT).show();
            segarkanStatusKoneksi(false);
        });
        isi.addView(grupRadio);

        if (lanjutan) {
            bSpeaker = Ui.tombol(this, isi, "Aplikasi di speaker HP",
                    v -> bukaPemilih(MesinRute.SPEAKER));
            bHeadset = Ui.tombol(this, isi, "Aplikasi di Bluetooth / headset kabel",
                    v -> bukaPemilih(MesinRute.HEADSET));
            segarkanTombolKelompok();

            statusPisah = Ui.teks(this, isi, "");
            statusBluetooth = Ui.teks(this, isi, "");
            statusAdb = Ui.teks(this, isi, "");

            String langkah = "Cara menyambungkan ADB (satu kali saja):\n"
                    + "1. Ketuk tombol Sambungkan ADB di bawah. Aplikasi memasang "
                    + "notifikasi berisi kolom kode, lalu membuka Pengaturan "
                    + "Pengembang.\n"
                    + "2. Di sana buka Debugging Nirkabel, nyalakan, lalu ketuk "
                    + "\"Sambungkan perangkat dengan kode penyambungan\" sampai "
                    + "kode 6 angka tampil.\n"
                    + "3. JANGAN keluar dari layar kode itu. Tarik tirai "
                    + "notifikasi, ketik kode 6 angka itu di kolom pada "
                    + "notifikasi PLA Manajer, lalu ketuk Kirim Kode.\n"
                    + "4. Hasilnya diberitahu lewat notifikasi; sesudah "
                    + "tersambung, kembali ke layar ini.";
            TextView tLangkah = Ui.teks(this, isi, langkah);
            tLangkah.setContentDescription(langkah);

            bAdb = Ui.tombol(this, isi, "Sambungkan ADB (Pairing)",
                    v -> tombolAdb());
            bAdb.setContentDescription(
                    "Sambungkan ADB bawaan dengan kode penyambungan Debugging Nirkabel");
            Button bPengembang = Ui.tombol(this, isi,
                    "Buka Pengaturan Pengembang", v -> bukaPengaturanPengembang());
            bPengembang.setContentDescription(
                    "Buka Pengaturan Pengembang untuk menyalakan Debugging Nirkabel");
            Button bCadangan = Ui.tombol(this, isi,
                    "Isi Kode di Dalam Aplikasi (Cadangan)",
                    v -> dialogCadangan());
            bCadangan.setContentDescription(
                    "Isi kode penyambungan di dalam aplikasi (cadangan)");

            statusShizuku = Ui.teks(this, isi, "");
            Button bShizuku = Ui.tombol(this, isi, "Buka Shizuku",
                    v -> bukaShizuku());
            bShizuku.setContentDescription(
                    "Buka aplikasi Shizuku atau minta izin Shizuku");

            Button bPeriksa = Ui.tombol(this, isi, "Periksa Status Aplikasi",
                    v -> periksaStatusAplikasi());
            bPeriksa.setContentDescription(
                    "Periksa status keluaran suara tiap aplikasi yang dicentang");
            status = Ui.teks(this, isi, "");
        }

        Ui.tombol(this, isi, "Kembali", v -> finish());
        setContentView(Ui.layar(this, isi));
        segarkanStatusKoneksi(true);
    }
}
