package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Date;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bagian MesinTls: RSA-PSS dan jadwal kunci HKDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinTls, bukan layar/kelas tersendiri. */
abstract class MesinTlsPssJadwal extends MesinTlsX25519Sertifikat {
    // --------------------------------------------------------------- RSA-PSS

    static byte[] mgf1Sha256(byte[] benih, int panjang) throws Exception {
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        for (int penghitung = 0; hasil.size() < panjang; penghitung++) {
            sha.reset();
            sha.update(benih);
            sha.update(new byte[]{(byte) (penghitung >> 24), (byte) (penghitung >> 16),
                    (byte) (penghitung >> 8), (byte) penghitung});
            hasil.write(sha.digest());
        }
        return Arrays.copyOf(hasil.toByteArray(), panjang);
    }

    /** Tanda tangan RSA-PSS SHA-256, garam 32 byte, MGF1-SHA256 (RFC 8017). */
    static byte[] tandaPss(RSAPrivateCrtKey kunci, byte[] pesan) throws Exception {
        int ukuran = (kunci.getModulus().bitLength() + 7) / 8;
        byte[] hashPesan = MessageDigest.getInstance("SHA-256").digest(pesan);
        byte[] garam = new byte[32];
        new SecureRandom().nextBytes(garam);
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update(new byte[8]);
        sha.update(hashPesan);
        sha.update(garam);
        byte[] h = sha.digest();
        byte[] db = new byte[ukuran - 32 - 1];
        db[db.length - 33] = 0x01;
        System.arraycopy(garam, 0, db, db.length - 32, 32);
        byte[] topeng = mgf1Sha256(h, db.length);
        for (int i = 0; i < db.length; i++) db[i] ^= topeng[i];
        db[0] &= (byte) (0xff >> (8 * ukuran - (kunci.getModulus().bitLength() - 1)));
        ByteArrayOutputStream em = new ByteArrayOutputStream();
        em.write(db);
        em.write(h);
        em.write(0xbc);
        BigInteger m = new BigInteger(1, em.toByteArray());
        BigInteger s = m.modPow(kunci.getPrivateExponent(), kunci.getModulus());
        byte[] mentah = s.toByteArray();
        byte[] hasil = new byte[ukuran];
        int salin = Math.min(mentah.length, ukuran);
        System.arraycopy(mentah, mentah.length - salin, hasil, ukuran - salin, salin);
        return hasil;
    }

    /** Periksa tanda tangan RSA-PSS SHA-256, garam 32 byte. */
    static boolean periksaPss(RSAPublicKey kunci, byte[] pesan, byte[] tanda) throws Exception {
        int ukuran = (kunci.getModulus().bitLength() + 7) / 8;
        if (tanda.length != ukuran) return false;
        BigInteger s = new BigInteger(1, tanda);
        if (s.compareTo(kunci.getModulus()) >= 0) return false;
        byte[] em = MesinSpake2.keLittleEndian(
                s.modPow(kunci.getPublicExponent(), kunci.getModulus()), ukuran);
        // keLittleEndian memberi little-endian; balikkan jadi big-endian.
        for (int i = 0, j = em.length - 1; i < j; i++, j--) {
            byte t = em[i]; em[i] = em[j]; em[j] = t;
        }
        if (em[ukuran - 1] != (byte) 0xbc) return false;
        byte[] db = Arrays.copyOf(em, ukuran - 33);
        byte[] h = Arrays.copyOfRange(em, ukuran - 33, ukuran - 1);
        int bitSisa = 8 * ukuran - (kunci.getModulus().bitLength() - 1);
        if ((db[0] & (0xff << (8 - bitSisa))) != 0) return false;
        byte[] topeng = mgf1Sha256(h, db.length);
        for (int i = 0; i < db.length; i++) db[i] ^= topeng[i];
        db[0] &= (byte) (0xff >> bitSisa);
        for (int i = 0; i < db.length - 33; i++) if (db[i] != 0) return false;
        if (db[db.length - 33] != 0x01) return false;
        byte[] garam = Arrays.copyOfRange(db, db.length - 32, db.length);
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update(new byte[8]);
        sha.update(MessageDigest.getInstance("SHA-256").digest(pesan));
        sha.update(garam);
        return MessageDigest.isEqual(sha.digest(), h);
    }

    // ------------------------------------------------------------ jadwal kunci

    static byte[] hashSha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    static byte[] hkdfEkstrak(byte[] garam, byte[] ikm) throws Exception {
        return MesinSpake2.hmacSha256(garam, ikm);
    }

    static byte[] hkdfExpandLabel(byte[] rahasia, byte[] label, byte[] konteks,
                                          int panjang) throws Exception {
        ByteArrayOutputStream info = new ByteArrayOutputStream();
        info.write((panjang >> 8) & 0xff);
        info.write(panjang & 0xff);
        byte[] labelPenuh = gabung("tls13 ".getBytes(StandardCharsets.US_ASCII), label);
        info.write(labelPenuh.length);
        info.write(labelPenuh);
        info.write(konteks.length);
        info.write(konteks);
        // HKDF-Expand dengan PRK = rahasia
        byte[] hasil = new byte[panjang];
        byte[] t = new byte[0];
        int terisi = 0, penghitung = 1;
        while (terisi < panjang) {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(rahasia, "HmacSHA256"));
            mac.update(t);
            mac.update(info.toByteArray());
            mac.update((byte) penghitung++);
            t = mac.doFinal();
            int salin = Math.min(t.length, panjang - terisi);
            System.arraycopy(t, 0, hasil, terisi, salin);
            terisi += salin;
        }
        return hasil;
    }

    static byte[] turunkanRahasia(byte[] rahasia, String label, byte[] hashTranskrip)
            throws Exception {
        return hkdfExpandLabel(rahasia, label.getBytes(StandardCharsets.US_ASCII),
                hashTranskrip, 32);
    }

    static byte[] gabung(byte[]... bagian) {
        int total = 0;
        for (byte[] b : bagian) total += b.length;
        byte[] hasil = new byte[total];
        int pos = 0;
        for (byte[] b : bagian) {
            System.arraycopy(b, 0, hasil, pos, b.length);
            pos += b.length;
        }
        return hasil;
    }
}
