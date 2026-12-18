package com.pla.manajermandiri;

import android.app.Activity;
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
 * Saklar induknya ada di Pengaturan ("Aktifkan Pemisah Suara", prefs
 * "pemisah_aktif", dikerjakan agen utama); di layar ini tidak ada saklar
 * induk, hanya centang "Pisahkan suara aplikasi" yang bawaan mati.
 *
 * Mode lanjutan ini butuh Android 12 ke atas; di bawah itu diumumkan jujur
 * dan penolong tidak dijalankan.
 */
public class PemisahSuaraActivity extends Activity {

    private MesinRute rute = new MesinRute();
    private TextView status;
    private CheckBox cPisah;
    private Button bSpeaker, bHeadset;
    private EditText kolomKode;
    private boolean pisahMenyala = false;
    private boolean abaikanCentang = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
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
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Pemisah Suara");

        cPisah = Ui.centang(this, isi, "Pisahkan suara aplikasi");
        cPisah.setChecked(pisahMenyala);
        cPisah.setContentDescription("Pisahkan suara aplikasi, "
                + (pisahMenyala ? "tercentang" : "tidak tercentang"));
        cPisah.setOnCheckedChangeListener((v, on) -> {
            v.setContentDescription("Pisahkan suara aplikasi, "
                    + (on ? "tercentang" : "tidak tercentang"));
            if (abaikanCentang) return;
            pisahMenyala = on;
            if (on) nyalakan(); else matikan();
        });

        // Keluaran pemutar aplikasi ini sendiri; tersimpan di prefs
        // "pemisah_keluaran_sendiri" (sistem/speaker/bluetooth) untuk
        // diterapkan pemutar (setPreferredDevice) oleh agen utama.
        RadioGroup grupRadio = new RadioGroup(this);
        grupRadio.setOrientation(LinearLayout.VERTICAL);
        String[] labelRadio = {"Ikuti Sistem (bawaan)", "Speaker HP", "Bluetooth"};
        String[] nilaiRadio = {"sistem", "speaker", "bluetooth"};
        String tersimpan = Ui.prefs(this).getString("pemisah_keluaran_sendiri", "sistem");
        for (int i = 0; i < labelRadio.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setText(labelRadio[i]);
            r.setContentDescription(labelRadio[i]);
            r.setId(i + 1);
            grupRadio.addView(r);
            if (nilaiRadio[i].equals(tersimpan)) grupRadio.check(i + 1);
        }
        grupRadio.setOnCheckedChangeListener((g, id) -> {
            if (id < 1 || id > nilaiRadio.length) return;
            Ui.prefs(this).edit()
                    .putString("pemisah_keluaran_sendiri", nilaiRadio[id - 1]).apply();
            umumkan("Keluaran pemutar aplikasi ini: " + labelRadio[id - 1]);
        });
        isi.addView(grupRadio);

        bSpeaker = Ui.tombol(this, isi, "Aplikasi di speaker HP",
                v -> bukaPemilih(MesinRute.SPEAKER));
        bHeadset = Ui.tombol(this, isi, "Aplikasi di Bluetooth / headset kabel",
                v -> bukaPemilih(MesinRute.HEADSET));
        segarkanTombolKelompok();

        status = Ui.teks(this, isi, "");

        Ui.tombol(this, isi, "Sambungkan ADB (Pairing)", v -> sambungkanPairing());
        Ui.tombol(this, isi, "Buka Pengaturan Pengembang", v -> bukaPengaturanPengembang());

        Ui.teks(this, isi, "Isi Kode di Dalam Aplikasi (Cadangan)");
        kolomKode = new EditText(this);
        kolomKode.setInputType(InputType.TYPE_CLASS_NUMBER);
        kolomKode.setHint("Kode pairing 6 angka");
        kolomKode.setContentDescription("Kolom kode pairing 6 angka");
        isi.addView(kolomKode);
        Ui.tombol(this, isi, "Sambungkan dengan Kode Ini", v -> {
            String kode = kolomKode.getText().toString().trim();
            umumkan("Mencoba kode pairing, tunggu sebentar.");
            AdbMandiri.cobaKodePairing(this, kode, (ok, pesan) ->
                    runOnUiThread(() -> {
                        umumkan(pesan);
                        if (ok) Ui.nadaSelesai(this);
                    }));
        });

        Ui.tombol(this, isi, "Periksa Status Aplikasi", v -> periksaStatusAplikasi());
        Ui.tombol(this, isi, "Matikan dan Periksa Penolong", v -> {
            if (cPisah.isChecked()) {
                abaikanCentang = true;
                cPisah.setChecked(false);
                abaikanCentang = false;
                pisahMenyala = false;
            }
            matikan();
        });

        setContentView(Ui.layar(this, isi));
        segarkanStatusKoneksi(true);
    }

    private void segarkanTombolKelompok() {
        if (bSpeaker != null) {
            String t = "Aplikasi di speaker HP, "
                    + rute.daftar(MesinRute.SPEAKER).size() + " aplikasi";
            bSpeaker.setText(t);
            bSpeaker.setContentDescription(t);
        }
        if (bHeadset != null) {
            String t = "Aplikasi di Bluetooth / headset kabel, "
                    + rute.daftar(MesinRute.HEADSET).size() + " aplikasi";
            bHeadset.setText(t);
            bHeadset.setContentDescription(t);
        }
    }

    private void umumkan(String pesan) {
        if (status != null) {
            status.setText(pesan);
            status.announceForAccessibility(pesan);
        }
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }

    /** Status koneksi perangkat + penolong, terbaca di layar. */
    private void segarkanStatusKoneksi(boolean awal) {
        if (status == null) return;
        StringBuilder sb = new StringBuilder();
        if (!Ui.prefs(this).getBoolean("pemisah_aktif", false))
            sb.append("Pemisah Suara belum diaktifkan di Pengaturan. ");
        if (Build.VERSION.SDK_INT < 31)
            sb.append("Mode lanjutan ini butuh Android 12 ke atas; HP ini Android ")
                    .append(Build.VERSION.RELEASE).append(", jadi rute per aplikasi ")
                    .append("belum bisa dijalankan di sini. ");
        sb.append(perangkatTersambung()).append(' ');
        MesinRute.Status st = bacaStatus();
        if (st == null || st.pid <= 0) {
            sb.append("Penolong tidak jalan.");
        } else if (System.currentTimeMillis() - st.waktu > 15000) {
            sb.append("Penolong terakhir melapor lama sekali, pid ").append(st.pid)
                    .append(", mungkin sudah mati.");
        } else {
            sb.append("Penolong jalan, pid ").append(st.pid).append(", ")
                    .append(st.ruteTerpasang.size()).append(" rute terpasang.");
            if (!st.galat.isEmpty()) sb.append(" Galat: ").append(st.galat);
        }
        status.setText(sb.toString());
        if (!awal) status.announceForAccessibility(sb.toString());
    }

    private String perangkatTersambung() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return "Perangkat keluaran tidak terbaca.";
            boolean bt = false, kabel = false;
            for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        || t == AudioDeviceInfo.TYPE_BLE_HEADSET
                        || t == AudioDeviceInfo.TYPE_HEARING_AID) bt = true;
                if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET
                        || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                        || t == AudioDeviceInfo.TYPE_USB_HEADSET) kabel = true;
            }
            if (bt && kabel) return "Bluetooth dan headset kabel tersambung.";
            if (bt) return "Bluetooth tersambung.";
            if (kabel) return "Headset kabel tersambung.";
            return "Bluetooth dan headset kabel tidak tersambung.";
        } catch (Exception e) {
            return "Perangkat keluaran tidak terbaca.";
        }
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
            if (ai.packageName.equals(getPackageName())) continue; // aplikasi ini sendiri dilewati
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
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, speaker ? "Aplikasi di speaker HP"
                : "Aplikasi di Bluetooth / headset kabel");
        TextView info = Ui.teks(this, isi, "");
        Ui.tombol(this, isi, "Selesai", v -> bangunLayar());
        for (AplikasiPilihan ap : daftarAplikasi()) {
            CheckBox c = Ui.centang(this, isi, ap.nama);
            boolean masuk = kelompok.equals(rute.kelompok(ap.uid));
            c.setChecked(masuk);
            c.setContentDescription(ap.nama + (masuk ? ", tercentang" : ", tidak tercentang"));
            c.setOnCheckedChangeListener((v, on) -> {
                v.setContentDescription(ap.nama + (on ? ", tercentang" : ", tidak tercentang"));
                if (on) rute.tetapkan(ap.uid, kelompok);   // keluar dari kelompok lain
                else rute.hapus(ap.uid);
                simpanRute();
                String pesan = ap.nama + (on
                        ? (speaker ? " masuk kelompok speaker HP."
                                   : " masuk kelompok Bluetooth / headset kabel.")
                        : " dikeluarkan dari kelompok ini.");
                info.setText(pesan);
                info.announceForAccessibility(pesan);
            });
        }
        Ui.tombol(this, isi, "Selesai", v -> bangunLayar());
        setContentView(Ui.layar(this, isi));
        status = null; // layar utama dibangun ulang saat Selesai
    }

    // ------------------------------------------------------- nyala / mati

    private void gagalNyalakan(String pesan) {
        abaikanCentang = true;
        if (cPisah != null) cPisah.setChecked(false);
        abaikanCentang = false;
        pisahMenyala = false;
        umumkan(pesan);
    }

    private void nyalakan() {
        if (!Ui.prefs(this).getBoolean("pemisah_aktif", false)) {
            gagalNyalakan("Pemisah Suara belum diaktifkan di Pengaturan, "
                    + "nyalakan dulu saklar Aktifkan Pemisah Suara di sana.");
            return;
        }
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
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 71);
        }
        AdbMandiri.tampilkanNotifikasiPairing(this);
        umumkan("Notifikasi kode pairing sudah diposting. Buka Pengaturan "
                + "Pengembang, pilih pairing dengan kode, lalu isi 6 angkanya "
                + "di notifikasi itu.");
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
                umumkan("Pengaturan tidak bisa dibuka dari sini.");
            }
        }
    }

    // --------------------------------------------------------------- status

    private void periksaStatusAplikasi() {
        MesinRute.Status st = bacaStatus();
        StringBuilder sb = new StringBuilder();
        if (rute.kosong()) {
            sb.append("Belum ada aplikasi di kelompok mana pun.");
        } else if (st == null || st.pid <= 0) {
            sb.append("Penolong tidak jalan, rute belum terpasang untuk aplikasi mana pun.");
        } else {
            boolean segar = System.currentTimeMillis() - st.waktu <= 15000;
            sb.append(segar ? "Penolong jalan, pid " + st.pid + ". "
                            : "Laporan penolong sudah lama, pid " + st.pid + ". ");
            if (!st.galat.isEmpty()) sb.append("Galat: ").append(st.galat).append(' ');
            for (int uid : rute.daftar(MesinRute.SPEAKER))
                sb.append(namaDariUid(uid)).append(" di speaker HP: ")
                        .append(st.terpasang(uid, MesinRute.SPEAKER)
                                ? "rute terpasang. " : "rute belum terpasang. ");
            for (int uid : rute.daftar(MesinRute.HEADSET))
                sb.append(namaDariUid(uid)).append(" di Bluetooth / headset kabel: ")
                        .append(st.terpasang(uid, MesinRute.HEADSET)
                                ? "rute terpasang. " : "rute belum terpasang. ");
        }
        umumkan(sb.toString().trim());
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
