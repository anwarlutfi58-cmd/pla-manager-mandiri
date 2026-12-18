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

/** Bagian AdbMandiri: sesi pairing ADB dan paket pairing.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AdbMandiri, bukan layar/kelas tersendiri. */
abstract class AdbPairing extends AdbPairingNotifikasi {
    static void pairingLaluBuktikan(Context c, String host, int port,
                                            String kodeBersih, Hasil hasil) {
            new Thread(() -> {
                try {
                    pairingKe(c, host, port, kodeBersih);
                    Ui.prefs(c).edit().putBoolean("adb_terpairing", true).apply();
                } catch (Exception e) {
                    String m = e.getMessage();
                    hasil.selesai(false, "Pairing belum berhasil: "
                            + (m != null ? m : e.getClass().getSimpleName())
                            + ". Pastikan kode 6 angka masih tampil di Pengaturan"
                            + " Pengembang dan belum kedaluwarsa, lalu coba lagi.");
                    return;
                }
                // Buktikan sambungan sesudah pairing: cari port sambungan,
                // naik STLS, jalankan echo lewat shell.
                temukanPort(c, false, (ok2, host2, port2, pesan2) -> {
                    if (!ok2) {
                        hasil.selesai(true, "Pairing berhasil, kunci diterima perangkat."
                                + " Port sambungan belum ketemu: " + pesan2);
                        return;
                    }
                    Ui.prefs(c).edit().putString("adb_host", host2)
                            .putInt("adb_port", port2).apply();
                    jalankanPerintah(c, host2, port2, "echo PLA_PAIRING_OK",
                            (ok3, keluar) -> hasil.selesai(true,
                                    "Pairing berhasil, kunci diterima perangkat. "
                                            + (ok3 && keluar.contains("PLA_PAIRING_OK")
                                                    ? "Sambungan TLS terbukti, shell menjawab."
                                                    : "Sambungan sesudah pairing belum terbukti: "
                                                            + keluar)));
                });
            }, "adb-pairing").start();
    }

    /** Satu sesi pairing ke port pairing adbd. Melempar bila gagal. */
    static void pairingKe(Context c, String host, int port, String kode)
            throws Exception {
        KeyPair kunci = pasanganKunci(c);
        try (Socket soket = new Socket()) {
            soket.connect(new InetSocketAddress(host, port), 8000);
            soket.setSoTimeout(15000);
            com.pla.manajermandiri.mesin.MesinTls.Sambungan tls =
                    com.pla.manajermandiri.mesin.MesinTls
                            .sambung(soket, kunci, sertifikat(c));
            byte[] material = tls.eksporMaterial(
                    "adb-label\0".getBytes(StandardCharsets.UTF_8), 64);
            byte[] kodeByte = kode.getBytes(StandardCharsets.UTF_8);
            byte[] kataSandi = new byte[kodeByte.length + material.length];
            System.arraycopy(kodeByte, 0, kataSandi, 0, kodeByte.length);
            System.arraycopy(material, 0, kataSandi, kodeByte.length, material.length);

            com.pla.manajermandiri.mesin.MesinSpake2.Konteks spake =
                    new com.pla.manajermandiri.mesin.MesinSpake2.Konteks(true,
                            "adb pair client\0".getBytes(StandardCharsets.UTF_8),
                            "adb pair server\0".getBytes(StandardCharsets.UTF_8),
                            kataSandi);
            tulisPaketPairing(tls.keluar, 0, spake.buatPesan());
            byte[] pesanLawan = bacaPaketPairing(tls.masuk, 0);
            spake.prosesPesan(pesanLawan);

            byte[] peerInfo = com.pla.manajermandiri.mesin.MesinSpake2.buatPeerInfo(
                    com.pla.manajermandiri.mesin.MesinSpake2.PEER_INFO_KUNCI_RSA,
                    kunciPublikAdb((RSAPublicKey) kunci.getPublic()));
            tulisPaketPairing(tls.keluar, 1, spake.enkripsi(peerInfo));
            byte[] balasanSandi = bacaPaketPairing(tls.masuk, 1);
            try {
                spake.dekripsi(balasanSandi);
            } catch (Exception e) {
                throw new Exception("kode pairing salah atau sudah kedaluwarsa");
            }
        }
    }

    /** Kepala paket pairing: versi 1, jenis, panjang muatan big-endian. */
    static void tulisPaketPairing(OutputStream out, int jenis, byte[] muatan)
            throws Exception {
        out.write(new byte[]{1, (byte) jenis,
                (byte) (muatan.length >> 24), (byte) (muatan.length >> 16),
                (byte) (muatan.length >> 8), (byte) muatan.length});
        out.write(muatan);
        out.flush();
    }

    static byte[] bacaPaketPairing(InputStream in, int jenisHarap) throws Exception {
        byte[] kepala = bacaPenuh(in, 6);
        if (kepala[0] != 1)
            throw new Exception("versi paket pairing tidak dikenal: " + kepala[0]);
        if (kepala[1] != (byte) jenisHarap)
            throw new Exception("jenis paket pairing tidak sesuai: " + kepala[1]);
        int panjang = ((kepala[2] & 0xff) << 24) | ((kepala[3] & 0xff) << 16)
                | ((kepala[4] & 0xff) << 8) | (kepala[5] & 0xff);
        if (panjang < 0 || panjang > 65536)
            throw new Exception("panjang paket pairing tidak wajar: " + panjang);
        return bacaPenuh(in, panjang);
    }
}
