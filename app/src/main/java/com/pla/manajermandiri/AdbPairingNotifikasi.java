package com.pla.manajermandiri;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import java.io.Closeable;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bagian AdbMandiri: notifikasi pairing dan coba kode pairing.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AdbMandiri, bukan layar/kelas tersendiri. */
abstract class AdbPairingNotifikasi extends AdbMdns {
    // -------------------------------------------------------------- pairing

    /**
     * Posting notifikasi berkode isian untuk pairing: pengguna membuka
     * Pengaturan Pengembang, melihat kode 6 angka, mengetiknya di notifikasi
     * ini tanpa berpindah aplikasi. Kode diterima PenerimaKodePairing.
     */
    public static void tampilkanNotifikasiPairing(Context c) {
        NotificationManager nm = (NotificationManager)
                c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel saluran = new NotificationChannel(SALURAN_NOTIF,
                    "Pemisah Suara", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(saluran);
        }
        Intent maksud = new Intent(c, PemisahSuaraActivity.PenerimaKodePairing.class);
        maksud.setAction("com.pla.manajermandiri.KODE_PAIRING");
        int bendera = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent tunggu = PendingIntent.getBroadcast(c, ID_NOTIF_PAIRING, maksud, bendera);
        RemoteInput isian = new RemoteInput.Builder(KUNCI_ISIAN_KODE)
                .setLabel("Kode pairing 6 angka")
                .build();
        Notification.Action aksi = new Notification.Action.Builder(
                android.R.drawable.ic_dialog_info, "Isi Kode Pairing", tunggu)
                .addRemoteInput(isian)
                .build();
        Notification.Builder pembangun = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, SALURAN_NOTIF)
                : new Notification.Builder(c);
        Notification notif = pembangun
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Sambungkan ADB")
                .setContentText("Isi kode pairing 6 angka dari Pengaturan Pengembang")
                .addAction(aksi)
                .setOngoing(true)
                .build();
        nm.notify(ID_NOTIF_PAIRING, notif);
    }

    public static void tutupNotifikasiPairing(Context c) {
        NotificationManager nm = (NotificationManager)
                c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_NOTIF_PAIRING);
    }

    /**
     * Pairing sungguhan dengan kode 6 angka, persis alur pla-Manager lama:
     * TLS 1.3 ke port pairing, material ekspor digabung kode menjadi kata
     * sandi SPAKE2, tukar pesan SPAKE2, kirim PeerInfo kunci publik ADB
     * terenkripsi AES-128-GCM, terima PeerInfo perangkat. Dekripsi balasan
     * yang berhasil adalah bukti kode benar dan kunci kita diterima adbd.
     * Sesudah itu port sambungan dicari dan shell diuji echo.
     */
    public static void cobaKodePairing(Context c, String kode, Hasil hasil) {
        String kodeBersih = kode == null ? "" : kode.trim();
        if (kodeBersih.length() != 6) {
            hasil.selesai(false, "Kode pairing harus 6 angka.");
            return;
        }
        temukanPort(c, true, (ok, host, port, pesan) -> {
            if (!ok) {
                hasil.selesai(false, pesan);
                return;
            }
            AdbPairing.pairingLaluBuktikan(c, host, port, kodeBersih, hasil);
        });
    }

    /**
     * Pairing ke host/port pairing yang diketahui pemanggil (port
     * manual dari jendela kode, persis dialog cadangan lama): tidak
     * mencari port lewat mDNS lagi. Host kosong = 127.0.0.1.
     */
    public static void cobaKodePairing(Context c, String kode, String host,
                                       int port, Hasil hasil) {
        String kodeBersih = kode == null ? "" : kode.trim();
        if (kodeBersih.length() != 6) {
            hasil.selesai(false, "Kode pairing harus 6 angka.");
            return;
        }
        if (port < 1 || port > 65535) {
            hasil.selesai(false, "Port belum ditemukan. Biarkan jendela kode"
                    + " terbuka, atau ketik nomor portnya secara manual.");
            return;
        }
        String h = host == null || host.trim().isEmpty()
                ? "127.0.0.1" : host.trim();
        AdbPairing.pairingLaluBuktikan(c, h, port, kodeBersih, hasil);
    }
}
