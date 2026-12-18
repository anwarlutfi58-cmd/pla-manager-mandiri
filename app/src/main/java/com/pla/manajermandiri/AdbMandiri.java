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

/**
 * Klien ADB buatan sendiri dari nol, nol pustaka orang lain.
 *
 * Yang sungguh diimplementasikan di sini:
 *  - Pasangan kunci RSA 2048 dibuat & disimpan sendiri (java.security),
 *    di folder pribadi aplikasi (filesDir/adb_mandiri).
 *  - Protokol ADB lewat TCP: CNXN, AUTH (tanda tangan RSA PKCS#1 v1.5
 *    atas SHA-1 token, dihitung sendiri; kunci publik format Android),
 *    OPEN "shell:<perintah>", WRTE/OKAY/CLSE. Ini protokol ADB polos,
 *    yang diterima adbd yang mendengarkan tanpa TLS (mis. mode tcpip).
 *  - Penemuan port nirkabel lewat mDNS bawaan Android (NsdManager):
 *    _adb-tls-connect._tcp dan _adb-tls-pairing._tcp.
 *  - Menjalankan / memeriksa pid / menghentikan penolong PlaRouteHelper
 *    lewat perintah shell, dengan pembuktian pid benar-benar hilang.
 *  - Notifikasi berkode isian (RemoteInput) untuk alur pairing.
 *
 * Pairing nirkabel Android 11+ juga diimplementasikan dari nol:
 *  TLS 1.3 buatan sendiri (MesinTls) ke port pairing dengan
 *  sertifikat tanda tangan sendiri dari kunci RSA yang sama,
 *  material ekspor TLS 64 byte label "adb-label" digabung kode
 *  6 angka menjadi kata sandi SPAKE2 Edwards25519 buatan sendiri
 *  (MesinSpake2), lalu PeerInfo berisi kunci publik ADB dikirim
 *  terenkripsi AES-128-GCM. Sesudah terpairing, sambungan ke port
 *  _adb-tls-connect naik lewat STLS ke TLS yang sama, baru CNXN
 *  dan shell berjalan di dalamnya.
 *
 * BATAS JUJUR: SPAKE2, TLS, dan PeerInfo terbukti uji terukur di CI
 * (Alice/Bob kunci sama, kode salah gagal dekripsi, jabat tangan
 * TLS 1.3 melawan server Java dengan sertifikat klien). Yang hanya
 * bisa dibuktikan di HP Bos adalah adbd perangkatnya sendiri
 * menerima pairing dan sambungan STLS ini.
 */
public final class AdbMandiri {
    private AdbMandiri() {}

    public interface Hasil {
        /** Dipanggil dari utas latar; penerima yang mengurus utas tampilan. */
        void selesai(boolean ok, String pesan);
    }

    public interface HasilPort {
        void selesai(boolean ok, String host, int port, String pesan);
    }

    // Perintah protokol ADB (nilai 4 huruf ASCII little-endian).
    private static final int CMD_CNXN = 0x4e584e43;
    private static final int CMD_AUTH = 0x48545541;
    private static final int CMD_OPEN = 0x4e45504f;
    private static final int CMD_OKAY = 0x59414b4f;
    private static final int CMD_CLSE = 0x45534c43;
    private static final int CMD_WRTE = 0x45545257;
    private static final int CMD_STLS = 0x534c5453;
    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_RSAPUBLICKEY = 3;
    private static final int VERSI_PROTOKOL = 0x01000000;
    private static final int MAKS_DATA = 1024 * 1024;

    public static final String KUNCI_ISIAN_KODE = "kode_pairing";
    private static final String SALURAN_NOTIF = "pemisah_pairing";
    private static final int ID_NOTIF_PAIRING = 7101;

    // ---------------------------------------------------------------- kunci

    private static File folderKunci(Context c) {
        File f = new File(c.getFilesDir(), "adb_mandiri");
        f.mkdirs();
        return f;
    }

    /** Pasangan kunci kita; dibuat sekali lalu dipakai terus. */
    public static synchronized KeyPair pasanganKunci(Context c) throws Exception {
        File fPribadi = new File(folderKunci(c), "kunci_pribadi.pkcs8");
        File fPublik = new File(folderKunci(c), "kunci_publik.x509");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        if (fPribadi.exists() && fPublik.exists()) {
            return new KeyPair(
                    kf.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(fPublik.toPath()))),
                    kf.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(fPribadi.toPath()))));
        }
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair kp = gen.generateKeyPair();
        Files.write(fPribadi.toPath(), kp.getPrivate().getEncoded());
        Files.write(fPublik.toPath(), kp.getPublic().getEncoded());
        return kp;
    }

    /** Sertifikat x509 tanda tangan sendiri dari kunci yang sama, disimpan sekali. */
    public static synchronized byte[] sertifikat(Context c) throws Exception {
        File f = new File(folderKunci(c), "sertifikat.der");
        if (f.exists()) {
            byte[] lama = Files.readAllBytes(f.toPath());
            try {
                java.security.cert.Certificate sert = java.security.cert.CertificateFactory
                        .getInstance("X.509").generateCertificate(
                                new java.io.ByteArrayInputStream(lama));
                // Kunci di sertifikat harus sama dengan kunci PeerInfo pairing.
                if (java.util.Arrays.equals(sert.getPublicKey().getEncoded(),
                        pasanganKunci(c).getPublic().getEncoded())) return lama;
            } catch (Exception abaikan) {
                // Sertifikat rusak/basi: buat ulang di bawah.
            }
        }
        byte[] der = com.pla.manajermandiri.mesin.MesinTls
                .buatSertifikatSendiri(pasanganKunci(c), "pla@mandiri");
        Files.write(f.toPath(), der);
        return der;
    }

    /**
     * Tanda tangan token AUTH: RSA PKCS#1 v1.5 atas DigestInfo SHA-1(token),
     * dihitung sendiri dengan pangkat modular (m^d mod n).
     */
    static byte[] tandaTanganToken(RSAPrivateCrtKey kunci, byte[] token) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-1").digest(token);
        // Awalan DigestInfo SHA-1: SEQUENCE { SEQUENCE { OID sha1, NULL }, OCTET STRING }
        byte[] awalan = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
                0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};
        int ukuran = (kunci.getModulus().bitLength() + 7) / 8;
        byte[] em = new byte[ukuran];
        em[0] = 0x00;
        em[1] = 0x01;
        int isi = awalan.length + hash.length;
        int pad = ukuran - isi - 3;
        for (int i = 0; i < pad; i++) em[2 + i] = (byte) 0xff;
        em[2 + pad] = 0x00;
        System.arraycopy(awalan, 0, em, 3 + pad, awalan.length);
        System.arraycopy(hash, 0, em, 3 + pad + awalan.length, hash.length);
        BigInteger m = new BigInteger(1, em);
        BigInteger s = m.modPow(kunci.getPrivateExponent(), kunci.getModulus());
        byte[] mentah = s.toByteArray();
        byte[] hasil = new byte[ukuran];
        int salin = Math.min(mentah.length, ukuran);
        System.arraycopy(mentah, mentah.length - salin, hasil, ukuran - salin, salin);
        return hasil;
    }

    /**
     * Kunci publik format Android untuk AUTH RSAPUBLICKEY:
     * struct { u32 len_kata; u32 n0inv; u8 modulus[256] LE; u8 rr[256] LE; i32 eksponen }
     * lalu Base64 + " pla@mandiri\0".
     */
    static byte[] kunciPublikAdb(RSAPublicKey kunci) {
        BigInteger n = kunci.getModulus();
        int kata = (n.bitLength() + 31) / 32;              // 64 untuk RSA 2048
        BigInteger dua32 = BigInteger.ONE.shiftLeft(32);
        // n0inv = -(n^-1) mod 2^32
        BigInteger n0inv = n.modInverse(dua32).negate().mod(dua32);
        // rr = (2^(kata*32))^2 mod n
        BigInteger rr = BigInteger.ONE.shiftLeft(kata * 64).mod(n);
        byte[] struct = new byte[4 + 4 + kata * 4 + kata * 4 + 4];
        tulisU32LE(struct, 0, kata);
        tulisU32LE(struct, 4, n0inv.longValue());
        tulisLittleEndian(struct, 8, n, kata * 4);
        tulisLittleEndian(struct, 8 + kata * 4, rr, kata * 4);
        tulisU32LE(struct, 8 + kata * 8, kunci.getPublicExponent().longValue());
        String teks = Base64.encodeToString(struct, Base64.NO_WRAP) + " pla@mandiri\0";
        return teks.getBytes(StandardCharsets.UTF_8);
    }

    private static void tulisU32LE(byte[] b, int offset, long nilai) {
        b[offset] = (byte) nilai;
        b[offset + 1] = (byte) (nilai >> 8);
        b[offset + 2] = (byte) (nilai >> 16);
        b[offset + 3] = (byte) (nilai >> 24);
    }

    private static void tulisLittleEndian(byte[] b, int offset, BigInteger nilai, int panjang) {
        byte[] be = nilai.toByteArray(); // big-endian, mungkin ada byte tanda di depan
        for (int i = 0; i < panjang; i++) {
            int dari = be.length - 1 - i;
            b[offset + i] = dari >= 0 ? be[dari] : 0;
        }
    }

    // ------------------------------------------------------------- protokol

    private static final class Pesan {
        int perintah, arg0, arg1;
        byte[] data = new byte[0];
    }

    private static void kirim(OutputStream out, int perintah, int arg0, int arg1, byte[] data)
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

    private static Pesan terima(InputStream in) throws Exception {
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

    private static long bacaU32LE(byte[] b, int offset) {
        return (b[offset] & 0xffL) | ((b[offset + 1] & 0xffL) << 8)
                | ((b[offset + 2] & 0xffL) << 16) | ((b[offset + 3] & 0xffL) << 24);
    }

    private static byte[] bacaPenuh(InputStream in, int jumlah) throws Exception {
        byte[] buf = new byte[jumlah];
        int terbaca = 0;
        while (terbaca < jumlah) {
            int n = in.read(buf, terbaca, jumlah - terbaca);
            if (n < 0) throw new Exception("sambungan diputus di tengah pesan");
            terbaca += n;
        }
        return buf;
    }

    /**
     * Satu sambungan ADB yang sudah lolos CNXN. Bila adbd menjawab
     * STLS (port nirkabel), sambungan naik ke TLS 1.3 buatan sendiri
     * dengan sertifikat hasil pairing, lalu CNXN diulang di dalamnya.
     * Bila adbd menjawab AUTH (port polos), tanda tangan RSA dipakai.
     */
    private static final class Sambungan implements Closeable {
        final Socket soket;
        InputStream masuk;
        OutputStream keluar;

        Sambungan(Context c, String host, int port, KeyPair kunci) throws Exception {
            soket = new Socket();
            soket.connect(new InetSocketAddress(host, port), 8000);
            soket.setSoTimeout(15000);
            masuk = soket.getInputStream();
            keluar = soket.getOutputStream();
            kirim(keluar, CMD_CNXN, VERSI_PROTOKOL, MAKS_DATA,
                    "host::\0".getBytes(StandardCharsets.UTF_8));
            boolean sudahKirimPublik = false;
            boolean sudahTls = false;
            for (int putaran = 0; putaran < 8; putaran++) {
                Pesan p = terima(masuk);
                if (p.perintah == CMD_CNXN) return; // tersambung
                if (p.perintah == CMD_STLS && !sudahTls) {
                    kirim(keluar, CMD_STLS, VERSI_PROTOKOL, 0, null);
                    com.pla.manajermandiri.mesin.MesinTls.Sambungan tls =
                            com.pla.manajermandiri.mesin.MesinTls
                                    .sambung(soket, kunci, sertifikat(c));
                    masuk = tls.masuk;
                    keluar = tls.keluar;
                    sudahTls = true;
                    kirim(keluar, CMD_CNXN, VERSI_PROTOKOL, MAKS_DATA,
                            "host::\0".getBytes(StandardCharsets.UTF_8));
                    continue;
                }
                if (p.perintah == CMD_AUTH && p.arg0 == AUTH_TOKEN) {
                    if (!sudahKirimPublik && putaran > 0) {
                        // Tanda tangan ditolak: tawarkan kunci publik (perangkat
                        // mungkin menampilkan permintaan izin).
                        kirim(keluar, CMD_AUTH, AUTH_RSAPUBLICKEY, 0,
                                kunciPublikAdb((RSAPublicKey) kunci.getPublic()));
                        sudahKirimPublik = true;
                    } else {
                        kirim(keluar, CMD_AUTH, AUTH_SIGNATURE, 0,
                                tandaTanganToken((RSAPrivateCrtKey) kunci.getPrivate(), p.data));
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
            kirim(keluar, CMD_OPEN, idLokal, 0,
                    ("shell:" + perintah + "\0").getBytes(StandardCharsets.UTF_8));
            StringBuilder hasil = new StringBuilder();
            int idJauh = 0;
            long batas = System.currentTimeMillis() + 20000;
            while (System.currentTimeMillis() < batas) {
                Pesan p = terima(masuk);
                if (p.perintah == CMD_OKAY) {
                    idJauh = p.arg0;
                } else if (p.perintah == CMD_WRTE) {
                    idJauh = p.arg0;
                    hasil.append(new String(p.data, StandardCharsets.UTF_8));
                    kirim(keluar, CMD_OKAY, idLokal, idJauh, null);
                } else if (p.perintah == CMD_CLSE) {
                    kirim(keluar, CMD_CLSE, idLokal, p.arg0, null);
                    return hasil.toString();
                }
            }
            throw new Exception("perintah shell tidak selesai tepat waktu");
        }

        public void close() {
            try { soket.close(); } catch (Exception ignored) { }
        }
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

    private static String sebabSambungan(Exception e) {
        String m = e.getMessage();
        return "Sambungan ADB gagal: " + (m != null ? m : e.getClass().getSimpleName())
                + ". Pastikan Debugging nirkabel menyala dan sudah pairing"
                + " dengan kode 6 angka.";
    }

    // ------------------------------------------------------------- penolong

    private static String kutip(String jalur) {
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
    private static boolean pidHidup(Context c, String host, int port, int pid) throws Exception {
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
            pairingLaluBuktikan(c, host, port, kodeBersih, hasil);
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
        pairingLaluBuktikan(c, h, port, kodeBersih, hasil);
    }

    private static void pairingLaluBuktikan(Context c, String host, int port,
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
    private static void pairingKe(Context c, String host, int port, String kode)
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
    private static void tulisPaketPairing(OutputStream out, int jenis, byte[] muatan)
            throws Exception {
        out.write(new byte[]{1, (byte) jenis,
                (byte) (muatan.length >> 24), (byte) (muatan.length >> 16),
                (byte) (muatan.length >> 8), (byte) muatan.length});
        out.write(muatan);
        out.flush();
    }

    private static byte[] bacaPaketPairing(InputStream in, int jenisHarap) throws Exception {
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
