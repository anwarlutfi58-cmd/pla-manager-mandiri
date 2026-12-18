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

/** Bagian AdbMandiri: penolong ADB: mulai dan hentikan penolong.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AdbMandiri, bukan layar/kelas tersendiri. */
abstract class AdbPenolong extends AdbProtokol {
    // ------------------------------------------------------------- penolong

    static String kutip(String jalur) {
        return "'" + jalur.replace("'", "'\\''") + "'";
    }

    /**
     * Nyalakan PlaRouteHelper lewat shell, lalu BUKTIKAN: berkas status
     * ditulis penolong (pid cocok) dan pid itu hidup menurut shell.
     */
    public static void mulaiPenolong(Context c, String host, int port, String jalurApk,
                                     String jalurPeta, String jalurStatus, Hasil hasil) {
        new Thread(() -> {
            try {
                File stop = new File(jalurStatus + ".stop");
                Files.deleteIfExists(stop.toPath());
                // Persetujuan Fokus Audio Ganda diteruskan ke penolong:
                // 1=setuju, 2=menolak, 0=belum memutuskan (tidak dikirim).
                int fokus = Ui.prefs(c).getInt("pemisah_multifocus", 0);
                String argFokus = fokus == 1 ? " multifocus-on"
                        : fokus == 2 ? " multifocus-off" : "";
                String perintah = "CLASSPATH=" + kutip(jalurApk)
                        + " nohup app_process /system/bin"
                        + " com.pla.manajermandiri.PlaRouteHelper"
                        + " " + kutip(jalurPeta) + " " + kutip(jalurStatus)
                        + argFokus
                        + " >/dev/null 2>&1 & echo PLA_PID:$!";
                String keluar;
                try (Sambungan s = new Sambungan(c, host, port, pasanganKunci(c))) {
                    keluar = s.shell(perintah);
                }
                int pid = -1;
                for (String baris : keluar.split("\n"))
                    if (baris.trim().startsWith("PLA_PID:"))
                        pid = Integer.parseInt(baris.trim().substring(8).trim());
                if (pid <= 0) {
                    hasil.selesai(false, "Penolong tidak memberi pid. Keluaran shell: "
                            + keluar.trim());
                    return;
                }
                // Tunggu berkas status dari pid itu (penolong menulisnya sendiri).
                com.pla.manajermandiri.mesin.MesinRute.Status st = null;
                long batas = System.currentTimeMillis() + 6000;
                while (System.currentTimeMillis() < batas) {
                    File f = new File(jalurStatus);
                    if (f.exists()) {
                        st = com.pla.manajermandiri.mesin.MesinRute.parseStatus(
                                new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                        if (st.pid == pid) break;
                        st = null;
                    }
                    Thread.sleep(400);
                }
                boolean hidup = pidHidup(c, host, port, pid);
                if (!hidup) {
                    hasil.selesai(false, "Penolong pid " + pid + " sudah tidak hidup"
                            + (st != null && !st.galat.isEmpty() ? ". Sebab: " + st.galat : "."));
                    return;
                }
                if (st == null) {
                    hasil.selesai(false, "Penolong pid " + pid + " hidup, tetapi berkas"
                            + " status belum terbaca, rute belum terbukti terpasang.");
                    return;
                }
                if (!st.galat.isEmpty()) {
                    hasil.selesai(false, "Penolong hidup, tetapi rute gagal: " + st.galat);
                    return;
                }
                hasil.selesai(true, "Penolong hidup, pid " + pid + ", "
                        + st.ruteTerpasang.size() + " rute terpasang.");
            } catch (Exception e) {
                hasil.selesai(false, sebabSambungan(e));
            }
        }, "adb-mulai-penolong").start();
    }

    /** Periksa pid lewat shell (kill -0). Melempar bila sambungan gagal. */
    static boolean pidHidup(Context c, String host, int port, int pid) throws Exception {
        try (Sambungan s = new Sambungan(c, host, port, pasanganKunci(c))) {
            String keluar = s.shell("kill -0 " + pid + " 2>/dev/null && echo HIDUP || echo MATI");
            return keluar.contains("HIDUP");
        }
    }

    /**
     * Matikan penolong dan BUKTIKAN pid-nya hilang: berkas .stop dulu
     * (berhenti bersih melepas policy), bila masih hidup kirim kill,
     * terakhir kill -9. Hasil hanya "ok" bila pid terbukti tidak ada lagi.
     * host/port boleh kosong/0 bila sambungan shell tidak diketahui;
     * pembuktiannya lalu hanya dari berkas pid yang dihapus penolong,
     * dan pesannya menyebut batas itu.
     */
    public static void hentikanPenolong(Context c, String host, int port,
                                        String jalurStatus, Hasil hasil) {
        new Thread(() -> {
            try {
                int pid = -1;
                File fPid = new File(jalurStatus + ".pid");
                if (fPid.exists()) {
                    try {
                        pid = Integer.parseInt(new String(Files.readAllBytes(fPid.toPath()),
                                StandardCharsets.UTF_8).trim());
                    } catch (Exception ignored) { }
                }
                if (pid <= 0) {
                    File fStatus = new File(jalurStatus);
                    if (fStatus.exists())
                        pid = com.pla.manajermandiri.mesin.MesinRute.parseStatus(
                                new String(Files.readAllBytes(fStatus.toPath()),
                                        StandardCharsets.UTF_8)).pid;
                }
                if (pid <= 0) {
                    hasil.selesai(true, "Penolong memang tidak jalan, tidak ada pid tercatat.");
                    return;
                }
                Files.write(new File(jalurStatus + ".stop").toPath(), new byte[0]);

                boolean bisaShell = host != null && !host.isEmpty() && port > 0;
                // Beri waktu berhenti bersih.
                long batas = System.currentTimeMillis() + 4000;
                while (System.currentTimeMillis() < batas && fPid.exists())
                    Thread.sleep(300);

                if (!bisaShell) {
                    if (!fPid.exists())
                        hasil.selesai(true, "Penolong pid " + pid + " berhenti bersih,"
                                + " berkas pid hilang. Tanpa sambungan shell, ini"
                                + " buktinya; pid tidak bisa diperiksa langsung.");
                    else
                        hasil.selesai(false, "Penolong pid " + pid + " belum berhenti dan"
                                + " tidak ada sambungan shell untuk memaksanya.");
                    return;
                }
                boolean hidup;
                try {
                    hidup = pidHidup(c, host, port, pid);
                } catch (Exception e) {
                    // Shell tidak terjangkau, tetapi penolong yang berhenti bersih
                    // menghapus berkas pid-nya sendiri; itu bukti yang ada.
                    if (!fPid.exists())
                        hasil.selesai(true, "Penolong pid " + pid + " berhenti bersih,"
                                + " berkas pid hilang. Sambungan shell tidak terjangkau,"
                                + " jadi pid tidak bisa diperiksa langsung.");
                    else
                        hasil.selesai(false, "Penolong pid " + pid + " belum terbukti mati:"
                                + " berkas pid masih ada dan shell tidak terjangkau.");
                    return;
                }
                if (!hidup) {
                    hasil.selesai(true, "Penolong pid " + pid
                            + " terbukti mati, pid sudah tidak ada.");
                    return;
                }
                try (Sambungan s = new Sambungan(c, host, port, pasanganKunci(c))) {
                    s.shell("kill " + pid + " 2>/dev/null; echo SELESAI");
                }
                Thread.sleep(1200);
                if (!pidHidup(c, host, port, pid)) {
                    hasil.selesai(true, "Penolong pid " + pid
                            + " terbukti mati sesudah kill.");
                    return;
                }
                try (Sambungan s = new Sambungan(c, host, port, pasanganKunci(c))) {
                    s.shell("kill -9 " + pid + " 2>/dev/null; echo SELESAI");
                }
                Thread.sleep(1200);
                if (!pidHidup(c, host, port, pid))
                    hasil.selesai(true, "Penolong pid " + pid
                            + " terbukti mati sesudah kill -9.");
                else
                    hasil.selesai(false, "Penolong pid " + pid
                            + " BELUM bisa dihentikan, pid masih hidup.");
            } catch (Exception e) {
                hasil.selesai(false, "Mematikan penolong belum terbukti: " + sebabSambungan(e));
            }
        }, "adb-hentikan-penolong").start();
    }
}
