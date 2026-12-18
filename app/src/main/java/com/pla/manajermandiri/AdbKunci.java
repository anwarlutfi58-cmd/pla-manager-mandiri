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

/** Bagian AdbMandiri: pasangan kunci, sertifikat, tanda tangan token dan kunci publik ADB.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AdbMandiri, bukan layar/kelas tersendiri. */
abstract class AdbKunci extends AdbDasar {
    // ---------------------------------------------------------------- kunci

    static File folderKunci(Context c) {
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

    static void tulisU32LE(byte[] b, int offset, long nilai) {
        b[offset] = (byte) nilai;
        b[offset + 1] = (byte) (nilai >> 8);
        b[offset + 2] = (byte) (nilai >> 16);
        b[offset + 3] = (byte) (nilai >> 24);
    }

    static void tulisLittleEndian(byte[] b, int offset, BigInteger nilai, int panjang) {
        byte[] be = nilai.toByteArray(); // big-endian, mungkin ada byte tanda di depan
        for (int i = 0; i < panjang; i++) {
            int dari = be.length - 1 - i;
            b[offset + i] = dari >= 0 ? be[dari] : 0;
        }
    }
}
