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

/** Bagian AdbMandiri: mDNS: temukan port ADB.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AdbMandiri, bukan layar/kelas tersendiri. */
abstract class AdbMdns extends AdbPenolong {
    // ----------------------------------------------------------------- mDNS

    /**
     * Cari port nirkabel lewat mDNS bawaan Android.
     * pairing=true  -> _adb-tls-pairing._tcp
     * pairing=false -> _adb-tls-connect._tcp
     */
    public static void temukanPort(Context c, boolean pairing, HasilPort hasil) {
        String jenis = pairing ? "_adb-tls-pairing._tcp" : "_adb-tls-connect._tcp";
        NsdManager nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) {
            hasil.selesai(false, "", 0, "Layanan penemuan jaringan tidak ada di HP ini.");
            return;
        }
        WifiManager wifi = (WifiManager) c.getApplicationContext()
                .getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock kunci = null;
        try {
            if (wifi != null) {
                kunci = wifi.createMulticastLock("pla-pemisah");
                kunci.setReferenceCounted(false);
                kunci.acquire();
            }
        } catch (Exception ignored) { }
        final WifiManager.MulticastLock kunciAkhir = kunci;
        AtomicBoolean selesai = new AtomicBoolean(false);
        Handler penangan = new Handler(Looper.getMainLooper());

        NsdManager.DiscoveryListener pendengar = new NsdManager.DiscoveryListener() {
            public void onDiscoveryStarted(String t) { }
            public void onDiscoveryStopped(String t) { }
            public void onStartDiscoveryFailed(String t, int kode) {
                akhiri(false, "", 0, "Penemuan port gagal dimulai, kode " + kode + ".");
            }
            public void onStopDiscoveryFailed(String t, int kode) { }
            public void onServiceLost(NsdServiceInfo info) { }
            public void onServiceFound(NsdServiceInfo info) {
                nsd.resolveService(info, new NsdManager.ResolveListener() {
                    public void onResolveFailed(NsdServiceInfo i, int kode) { }
                    public void onServiceResolved(NsdServiceInfo i) {
                        String host = i.getHost() != null ? i.getHost().getHostAddress() : "";
                        // Layanan di HP ini sendiri: sambung lewat loopback,
                        // lebih pasti daripada alamat Wi-Fi yang bisa berubah.
                        try {
                            java.util.Enumeration<java.net.NetworkInterface> antarmuka =
                                    java.net.NetworkInterface.getNetworkInterfaces();
                            while (antarmuka.hasMoreElements()) {
                                java.util.Enumeration<java.net.InetAddress> alamat =
                                        antarmuka.nextElement().getInetAddresses();
                                while (alamat.hasMoreElements())
                                    if (host.equals(alamat.nextElement().getHostAddress()))
                                        host = "127.0.0.1";
                            }
                        } catch (Exception ignored) { }
                        akhiri(true, host, i.getPort(),
                                "Port " + (pairing ? "pairing" : "sambungan")
                                        + " ketemu di " + host + " port " + i.getPort() + ".");
                    }
                });
            }
            void akhiri(boolean ok, String host, int port, String pesan) {
                if (!selesai.compareAndSet(false, true)) return;
                try { nsd.stopServiceDiscovery(this); } catch (Exception ignored) { }
                if (kunciAkhir != null && kunciAkhir.isHeld()) kunciAkhir.release();
                hasil.selesai(ok, host, port, pesan);
            }
        };
        penangan.postDelayed(() -> {
            if (!selesai.compareAndSet(false, true)) return;
            try { nsd.stopServiceDiscovery(pendengar); } catch (Exception ignored) { }
            if (kunciAkhir != null && kunciAkhir.isHeld()) kunciAkhir.release();
            hasil.selesai(false, "", 0, "Port " + (pairing ? "pairing" : "sambungan")
                    + " tidak ketemu. Pastikan Debugging nirkabel menyala dan Wi-Fi tersambung.");
        }, 10000);
        try {
            nsd.discoverServices(jenis, NsdManager.PROTOCOL_DNS_SD, pendengar);
        } catch (Exception e) {
            if (selesai.compareAndSet(false, true)) {
                if (kunciAkhir != null && kunciAkhir.isHeld()) kunciAkhir.release();
                hasil.selesai(false, "", 0, "Penemuan port gagal: " + e.getMessage());
            }
        }
    }
}
