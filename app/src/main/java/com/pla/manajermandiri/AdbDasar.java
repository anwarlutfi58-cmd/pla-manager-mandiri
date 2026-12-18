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

/** Bagian dasar AdbMandiri: antarmuka hasil, konstanta protokol dan tipe Pesan/Sambungan ADB.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk AdbMandiri, bukan layar/kelas tersendiri. */
abstract class AdbDasar {
    public interface Hasil {
        /** Dipanggil dari utas latar; penerima yang mengurus utas tampilan. */
        void selesai(boolean ok, String pesan);
    }

    public interface HasilPort {
        void selesai(boolean ok, String host, int port, String pesan);
    }

    // Perintah protokol ADB (nilai 4 huruf ASCII little-endian).
    static final int CMD_CNXN = 0x4e584e43;

    static final int CMD_AUTH = 0x48545541;

    static final int CMD_OPEN = 0x4e45504f;

    static final int CMD_OKAY = 0x59414b4f;

    static final int CMD_CLSE = 0x45534c43;

    static final int CMD_WRTE = 0x45545257;

    static final int CMD_STLS = 0x534c5453;

    static final int AUTH_TOKEN = 1;

    static final int AUTH_SIGNATURE = 2;

    static final int AUTH_RSAPUBLICKEY = 3;

    static final int VERSI_PROTOKOL = 0x01000000;

    static final int MAKS_DATA = 1024 * 1024;

    public static final String KUNCI_ISIAN_KODE = "kode_pairing";

    static final String SALURAN_NOTIF = "pemisah_pairing";

    static final int ID_NOTIF_PAIRING = 7101;

    // ------------------------------------------------------------- protokol

    static final class Pesan {
        int perintah, arg0, arg1;
        byte[] data = new byte[0];
    }

    /**
     * Satu sambungan ADB yang sudah lolos CNXN. Bila adbd menjawab
     * STLS (port nirkabel), sambungan naik ke TLS 1.3 buatan sendiri
     * dengan sertifikat hasil pairing, lalu CNXN diulang di dalamnya.
     * Bila adbd menjawab AUTH (port polos), tanda tangan RSA dipakai.
     */
    static final class Sambungan implements Closeable {
        final Socket soket;
        InputStream masuk;
        OutputStream keluar;

        Sambungan(Context c, String host, int port, KeyPair kunci) throws Exception {
            soket = new Socket();
            soket.connect(new InetSocketAddress(host, port), 8000);
            soket.setSoTimeout(15000);
            masuk = soket.getInputStream();
            keluar = soket.getOutputStream();
            AdbProtokol.kirim(keluar, CMD_CNXN, VERSI_PROTOKOL, MAKS_DATA,
                    "host::\0".getBytes(StandardCharsets.UTF_8));
            boolean sudahKirimPublik = false;
            boolean sudahTls = false;
            for (int putaran = 0; putaran < 8; putaran++) {
                Pesan p = AdbProtokol.terima(masuk);
                if (p.perintah == CMD_CNXN) return; // tersambung
                if (p.perintah == CMD_STLS && !sudahTls) {
                    AdbProtokol.kirim(keluar, CMD_STLS, VERSI_PROTOKOL, 0, null);
                    com.pla.manajermandiri.mesin.MesinTls.Sambungan tls =
                            com.pla.manajermandiri.mesin.MesinTls
                                    .sambung(soket, kunci, AdbKunci.sertifikat(c));
                    masuk = tls.masuk;
                    keluar = tls.keluar;
                    sudahTls = true;
                    AdbProtokol.kirim(keluar, CMD_CNXN, VERSI_PROTOKOL, MAKS_DATA,
                            "host::\0".getBytes(StandardCharsets.UTF_8));
                    continue;
                }
                if (p.perintah == CMD_AUTH && p.arg0 == AUTH_TOKEN) {
                    if (!sudahKirimPublik && putaran > 0) {
                        // Tanda tangan ditolak: tawarkan kunci publik (perangkat
                        // mungkin menampilkan permintaan izin).
                        AdbProtokol.kirim(keluar, CMD_AUTH, AUTH_RSAPUBLICKEY, 0,
                                AdbKunci.kunciPublikAdb((RSAPublicKey) kunci.getPublic()));
                        sudahKirimPublik = true;
                    } else {
                        AdbProtokol.kirim(keluar, CMD_AUTH, AUTH_SIGNATURE, 0,
                                AdbKunci.tandaTanganToken((RSAPrivateCrtKey) kunci.getPrivate(), p.data));
                    }
                    continue;
                }
                throw new Exception("jawaban ADB tidak dikenal: "
                        + Integer.toHexString(p.perintah));
            }
            throw new Exception("AUTH ADB tidak selesai, kunci belum diizinkan di perangkat");
        }

        /** Jalankan satu perintah shell, kembalikan seluruh keluarannya. */
        String shell(String perintah) throws Exception {
            int idLokal = 1;
            AdbProtokol.kirim(keluar, CMD_OPEN, idLokal, 0,
                    ("shell:" + perintah + "\0").getBytes(StandardCharsets.UTF_8));
            StringBuilder hasil = new StringBuilder();
            int idJauh = 0;
            long batas = System.currentTimeMillis() + 20000;
            while (System.currentTimeMillis() < batas) {
                Pesan p = AdbProtokol.terima(masuk);
                if (p.perintah == CMD_OKAY) {
                    idJauh = p.arg0;
                } else if (p.perintah == CMD_WRTE) {
                    idJauh = p.arg0;
                    hasil.append(new String(p.data, StandardCharsets.UTF_8));
                    AdbProtokol.kirim(keluar, CMD_OKAY, idLokal, idJauh, null);
                } else if (p.perintah == CMD_CLSE) {
                    AdbProtokol.kirim(keluar, CMD_CLSE, idLokal, p.arg0, null);
                    return hasil.toString();
                }
            }
            throw new Exception("perintah shell tidak selesai tepat waktu");
        }

        public void close() {
            try { soket.close(); } catch (Exception ignored) { }
        }
    }
}
