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

/**
 * Layar Pemisah Suara per aplikasi, urutan persis pla-Manager lama.
 * Saklar utama "Pisahkan suara aplikasi" tersimpan di prefs
 * "pemisah_aktif" dan bekerja langsung dari layar ini, tanpa gerbang
 * Pengaturan.
 *
 * Mode lanjutan ini butuh Android 12 ke atas; di bawah itu diumumkan jujur
 * dan penolong tidak dijalankan.
 */
public class PemisahSuaraActivity extends Activity {

    private MesinRute rute = new MesinRute();
    private TextView status;
    private TextView statusPisah, statusBluetooth, statusAdb, statusShizuku;
    private Button bAdb;
    private CheckBox cPisah;
    private Button bSpeaker, bHeadset;
    private boolean pisahMenyala = false;
    private boolean abaikanCentang = false;
    private boolean pemilihTerbuka = false;
    private boolean pairingMenungguIzin = false;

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

    private File folderPemisah() {
        File dasar = getExternalFilesDir(null);
        if (dasar == null) dasar = getFilesDir();
        File f = new File(dasar, "pemisah");
        f.mkdirs();
        return f;
    }

    private File berkasPeta() { return new File(folderPemisah(), "peta.txt"); }
    private File berkasStatus() { return new File(folderPemisah(), "status.txt"); }

    private void muatRute() {
        SharedPreferences p = Ui.prefs(this);
        rute = MesinRute.dariPrefs(p.getString("pemisah_speaker_uids", ""),
                p.getString("pemisah_headset_uids", ""));
    }

    /** Simpan kelompok ke prefs + tulis berkas peta (penolong yang jalan
     *  membaca perubahan berkas ini lalu menerapkan ulang sendiri). */
    private void simpanRute() {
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

    private void bangunLayar() {
        pemilihTerbuka = false;
        LinearLayout isi = new LinearLayout(this);
        setTitle("Pemisah Suara");
        TextView judul = Ui.judul(this, isi, "Pemisah Suara");
        judul.setContentDescription("Layar Pemisah Suara");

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
                // Saklar utama tersimpan, tanpa gerbang Pengaturan.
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

    /** Terapkan pilihan keluaran ke pemutar yang sedang jalan sekarang.
     *  PemutarService menerapkan prefs yang sama tiap lagu mulai/
     *  berganti dan tiap lanjut dari jeda. */
    private void terapkanKeluaranPemutar(String nilai) {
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
    private void tanyaFokusGandaLaluNyalakan() {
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
    private String ringkasanKelompok(String kelompok) {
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

    private void segarkanTombolKelompok() {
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

    /** Tombol ADB: belum berpasangan = alur notifikasi kode; sudah
     *  berpasangan = Sambung Ulang ADB (cari port sambungan lalu
     *  buktikan shell menjawab echo). */
    private void tombolAdb() {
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
    private void dialogCadangan() {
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
                                    Ui.nadaSelesai(this);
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

    private boolean shizukuTerpasang() {
        try {
            getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Buka aplikasi Shizuku bila ada; jujur bila tidak terpasang.
     *  Tanpa pustaka Shizuku, izin/keberjalanannya tidak bisa
     *  diperiksa dari sini — status hanya mengaku terpasang/tidak. */
    private void bukaShizuku() {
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

    private void umumkan(String pesan) {
        if (status != null) {
            status.setText(pesan);
            status.announceForAccessibility(pesan);
        }
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }

    /** Status terpisah persis lama: pemisahan, Bluetooth, ADB,
     *  Shizuku — masing-masing barisnya sendiri. */
    private void segarkanStatusKoneksi(boolean awal) {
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

        aturTeks(statusShizuku, shizukuTerpasang()
                ? "Shizuku: terpasang di HP ini. Ketuk Buka Shizuku untuk "
                        + "membukanya; jalan utama mode ini tetap ADB bawaan."
                : "Shizuku: tidak terpasang. Tidak apa-apa — jalan utama "
                        + "mode ini adalah ADB bawaan di atas, Shizuku hanya "
                        + "cadangan.");
        segarkanTombolKelompok();
    }

    private void aturTeks(TextView t, String teks) {
        if (t == null) return;
        t.setText(teks);
        t.setContentDescription(teks);
    }

    private String namaBluetoothTersambung() {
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

    private MesinRute.Status bacaStatus() {
        try {
            File f = berkasStatus();
            if (!f.exists()) return null;
            return MesinRute.parseStatus(new String(
                    Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------- pemilih

    private static final class AplikasiPilihan {
        final int uid;
        final String nama;
        AplikasiPilihan(int uid, String nama) { this.uid = uid; this.nama = nama; }
    }

    private List<AplikasiPilihan> daftarAplikasi() {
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

    private String namaDariUid(int uid) {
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
    private void bukaPemilih(String kelompok) {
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

    // ------------------------------------------------------- nyala / mati

    private void gagalNyalakan(String pesan) {
        abaikanCentang = true;
        if (cPisah != null) cPisah.setChecked(false);
        abaikanCentang = false;
        pisahMenyala = false;
        Ui.prefs(this).edit().putBoolean("pemisah_aktif", false).apply();
        umumkan(pesan);
    }

    private void nyalakan() {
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

    private void matikan() {
        umumkan("Mematikan penolong, memeriksa pid-nya benar-benar hilang.");
        String host = Ui.prefs(this).getString("adb_host", "");
        int port = Ui.prefs(this).getInt("adb_port", 0);
        AdbMandiri.hentikanPenolong(this, host, port,
                berkasStatus().getAbsolutePath(),
                (ok, pesan) -> runOnUiThread(() -> umumkan(
                        (ok ? "Pemisah suara mati. " : "Pemisah suara belum mati. ") + pesan)));
    }

    // -------------------------------------------------------------- pairing

    private void sambungkanPairing() {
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

    private void lanjutPairing() {
        AdbMandiri.tampilkanNotifikasiPairing(this);
        Toast.makeText(this, "Notifikasi berisi kolom kode sudah dipasang. "
                + "Sekarang dibuka Pengaturan Pengembang: buka Debugging "
                + "Nirkabel, nyalakan, tampilkan kode penyambungan, lalu "
                + "tarik tirai notifikasi dan ketik kodenya di notifikasi "
                + "PLA Manajer — jangan keluar dari layar kode itu.",
                Toast.LENGTH_LONG).show();
        bukaPengaturanPengembang();
    }

    private void bukaPengaturanPengembang() {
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

    // --------------------------------------------------------------- status

    private void periksaStatusAplikasi() {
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

    private String barisStatus(int uid, String targetLabel, int tipeTarget,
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
    private java.util.Map<Integer, Integer> perangkatAktifPerUid() {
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

    private boolean adaHeadsetKabel() {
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

    private static String namaPerangkat(int tipe) {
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

    // ------------------------------------------------------------- receiver

    /**
     * Penerima kode pairing dari notifikasi berkode isian.
     * Daftarkan di manifest sebagai:
     *   <receiver android:name=".PemisahSuaraActivity$PenerimaKodePairing"
     *       android:exported="false"/>
     */
    public static class PenerimaKodePairing extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Bundle hasil = RemoteInput.getResultsFromIntent(intent);
            CharSequence kode = hasil != null
                    ? hasil.getCharSequence(AdbMandiri.KUNCI_ISIAN_KODE) : null;
            if (kode == null || kode.toString().trim().isEmpty()) return;
            final PendingResult tertunda = goAsync();
            AdbMandiri.cobaKodePairing(context, kode.toString().trim(), (ok, pesan) -> {
                if (ok) Ui.nadaSelesai(context);
                AdbMandiri.tutupNotifikasiPairing(context);
                NotificationManager nm = (NotificationManager)
                        context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    Notification.Builder pembangun = Build.VERSION.SDK_INT >= 26
                            ? new Notification.Builder(context, "pemisah_pairing")
                            : new Notification.Builder(context);
                    nm.notify(7102, pembangun
                            .setSmallIcon(android.R.drawable.ic_dialog_info)
                            .setContentTitle("Sambungkan ADB")
                            .setContentText(pesan)
                            .setStyle(new Notification.BigTextStyle().bigText(pesan))
                            .build());
                }
                tertunda.finish();
            });
        }
    }
}
