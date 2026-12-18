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

/** Bagian AdbMandiri: protokol ADB: kirim/terima pesan dan jalankan perintah shell.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AdbMandiri, bukan layar/kelas tersendiri. */
abstract class AdbProtokol extends AdbKunci {
    static void kirim(OutputStream out, int perintah, int arg0, int arg1, byte[] data)
            throws Exception {
        if (data == null) data = new byte[0];
        int crc = 0;
        for (byte b : data) crc += b & 0xff;
        byte[] kepala = new byte[24];
        tulisU32LE(kepala, 0, perintah);
        tulisU32LE(kepala, 4, arg0);
        tulisU32LE(kepala, 8, arg1);
        tulisU32LE(kepala, 12, data.length);
        tulisU32LE(kepala, 16, crc);
        tulisU32LE(kepala, 20, perintah ^ 0xffffffffL);
        out.write(kepala);
        out.write(data);
        out.flush();
    }

    static Pesan terima(InputStream in) throws Exception {
        byte[] kepala = bacaPenuh(in, 24);
        Pesan p = new Pesan();
        p.perintah = (int) bacaU32LE(kepala, 0);
        p.arg0 = (int) bacaU32LE(kepala, 4);
        p.arg1 = (int) bacaU32LE(kepala, 8);
        int panjang = (int) bacaU32LE(kepala, 12);
        int magic = (int) bacaU32LE(kepala, 20);
        if (magic != (p.perintah ^ 0xffffffff))
            throw new Exception("magic pesan ADB tidak cocok");
        if (panjang < 0 || panjang > MAKS_DATA * 4)
            throw new Exception("panjang pesan ADB tidak wajar: " + panjang);
        p.data = panjang == 0 ? new byte[0] : bacaPenuh(in, panjang);
        return p;
    }

    static long bacaU32LE(byte[] b, int offset) {
        return (b[offset] & 0xffL) | ((b[offset + 1] & 0xffL) << 8)
                | ((b[offset + 2] & 0xffL) << 16) | ((b[offset + 3] & 0xffL) << 24);
    }

    static byte[] bacaPenuh(InputStream in, int jumlah) throws Exception {
        byte[] buf = new byte[jumlah];
        int terbaca = 0;
        while (terbaca < jumlah) {
            int n = in.read(buf, terbaca, jumlah - terbaca);
            if (n < 0) throw new Exception("sambungan diputus di tengah pesan");
            terbaca += n;
        }
        return buf;
    }

    /** Jalankan perintah shell ADB polos di utas latar. */
    public static void jalankanPerintah(Context c, String host, int port,
                                        String perintah, Hasil hasil) {
        new Thread(() -> {
            try (Sambungan s = new Sambungan(c, host, port, pasanganKunci(c))) {
                hasil.selesai(true, s.shell(perintah));
            } catch (Exception e) {
                hasil.selesai(false, sebabSambungan(e));
            }
        }, "adb-mandiri").start();
    }

    static String sebabSambungan(Exception e) {
        String m = e.getMessage();
        return "Sambungan ADB gagal: " + (m != null ? m : e.getClass().getSimpleName())
                + ". Pastikan Debugging nirkabel menyala dan sudah pairing"
                + " dengan kode 6 angka.";
    }
}
