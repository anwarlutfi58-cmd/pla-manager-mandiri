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

/** Bagian MesinTls: X25519 dan sertifikat sendiri DER.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinTls, bukan layar/kelas tersendiri. */
abstract class MesinTlsX25519Sertifikat extends MesinTlsDasar {
    /** X25519 (RFC 7748): skalar 32 byte, u 32 byte little-endian. */
    public static byte[] x25519(byte[] skalar, byte[] u) {
        byte[] k = skalar.clone();
        k[0] &= (byte) 248;
        k[31] &= 127;
        k[31] |= 64;
        BigInteger n = MesinSpake2.dariLittleEndian(k);
        byte[] uSalin = u.clone();
        uSalin[31] &= 127;
        BigInteger x1 = MesinSpake2.dariLittleEndian(uSalin).mod(P25519);
        BigInteger x2 = BigInteger.ONE, z2 = BigInteger.ZERO;
        BigInteger x3 = x1, z3 = BigInteger.ONE;
        int tukar = 0;
        BigInteger a24 = BigInteger.valueOf(121665);
        for (int t = 254; t >= 0; t--) {
            int bit = n.testBit(t) ? 1 : 0;
            tukar ^= bit;
            if (tukar == 1) {
                BigInteger tmp = x2; x2 = x3; x3 = tmp;
                tmp = z2; z2 = z3; z3 = tmp;
            }
            tukar = bit;
            BigInteger a = x2.add(z2).mod(P25519);
            BigInteger aa = a.multiply(a).mod(P25519);
            BigInteger b = x2.subtract(z2).mod(P25519);
            BigInteger bb = b.multiply(b).mod(P25519);
            BigInteger e = aa.subtract(bb).mod(P25519);
            BigInteger c = x3.add(z3).mod(P25519);
            BigInteger d = x3.subtract(z3).mod(P25519);
            BigInteger da = d.multiply(a).mod(P25519);
            BigInteger cb = c.multiply(b).mod(P25519);
            x3 = da.add(cb).mod(P25519).pow(2).mod(P25519);
            z3 = x1.multiply(da.subtract(cb).mod(P25519).pow(2)).mod(P25519);
            x2 = aa.multiply(bb).mod(P25519);
            z2 = e.multiply(aa.add(a24.multiply(e))).mod(P25519);
        }
        if (tukar == 1) {
            BigInteger tmp = x2; x2 = x3; x3 = tmp;
            tmp = z2; z2 = z3; z3 = tmp;
        }
        BigInteger hasil = x2.multiply(z2.modPow(P25519.subtract(BigInteger.TWO), P25519))
                .mod(P25519);
        return MesinSpake2.keLittleEndian(hasil, 32);
    }

    // ------------------------------------------------------------ sertifikat

    /**
     * Sertifikat x509 v3 tanda tangan sendiri dari pasangan kunci RSA,
     * dikodekan DER sendiri. Nama dipakai sebagai CN penerbit dan subjek.
     */
    public static byte[] buatSertifikatSendiri(KeyPair kunci, String nama) throws Exception {
        SecureRandom acak = new SecureRandom();
        byte[] serial = new byte[16];
        acak.nextBytes(serial);
        serial[0] &= 0x7f;
        if (serial[0] == 0) serial[0] = 1;
        long kini = System.currentTimeMillis();
        byte[] namaDer = derNama(nama);
        byte[] algId = derRangkaian(derOid(new int[]{1, 2, 840, 113549, 1, 1, 11}),
                new byte[]{0x05, 0x00}); // sha256WithRSAEncryption, NULL
        ByteArrayOutputStream tbs = new ByteArrayOutputStream();
        tbs.write(derKonteks(0, derBilangan(BigInteger.valueOf(2)))); // versi v3
        tbs.write(derBilangan(new BigInteger(1, serial)));
        tbs.write(algId);
        tbs.write(namaDer); // penerbit
        tbs.write(derRangkaian(derWaktu(new Date(kini - 86400000L)),
                derWaktu(new Date(kini + 10L * 365 * 86400000L))));
        tbs.write(namaDer); // subjek
        tbs.write(kunci.getPublic().getEncoded()); // SubjectPublicKeyInfo apa adanya
        byte[] tbsDer = derRangkaian(tbs.toByteArray());

        Signature tanda = Signature.getInstance("SHA256withRSA");
        tanda.initSign(kunci.getPrivate());
        tanda.update(tbsDer);
        byte[] nilaiTanda = tanda.sign();
        return derRangkaian(tbsDer, algId, derBitString(nilaiTanda));
    }

    static byte[] derNama(String cn) throws Exception {
        byte[] nilai = derBungkus(0x0c, cn.getBytes(StandardCharsets.UTF_8)); // UTF8String
        byte[] atv = derRangkaian(derOid(new int[]{2, 5, 4, 3}), nilai);
        return derRangkaian(derBungkus(0x31, atv)); // SEQUENCE { SET { SEQUENCE } }
    }

    static byte[] derWaktu(Date d) {
        java.util.Calendar c = java.util.Calendar.getInstance(
                java.util.TimeZone.getTimeZone("UTC"));
        c.setTime(d);
        int tahun = c.get(java.util.Calendar.YEAR);
        String s = String.format(java.util.Locale.US, "%02d%02d%02d%02d%02d%02dZ",
                tahun % 100, c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.HOUR_OF_DAY),
                c.get(java.util.Calendar.MINUTE), c.get(java.util.Calendar.SECOND));
        if (tahun >= 1950 && tahun < 2050)
            return derBungkus(0x17, s.getBytes(StandardCharsets.US_ASCII)); // UTCTime
        String g = String.format(java.util.Locale.US, "%04d%s", tahun, s.substring(2));
        return derBungkus(0x18, g.getBytes(StandardCharsets.US_ASCII)); // GeneralizedTime
    }

    static byte[] derBilangan(BigInteger nilai) {
        return derBungkus(0x02, nilai.toByteArray());
    }

    static byte[] derBitString(byte[] isi) {
        byte[] b = new byte[isi.length + 1];
        System.arraycopy(isi, 0, b, 1, isi.length);
        return derBungkus(0x03, b);
    }

    static byte[] derOid(int[] bagian) {
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        isi.write(bagian[0] * 40 + bagian[1]);
        for (int i = 2; i < bagian.length; i++) {
            int v = bagian[i];
            int[] tumpuk = new int[5];
            int n = 0;
            tumpuk[n++] = v & 0x7f;
            v >>= 7;
            while (v > 0) { tumpuk[n++] = 0x80 | (v & 0x7f); v >>= 7; }
            for (int j = n - 1; j >= 0; j--) isi.write(tumpuk[j]);
        }
        return derBungkus(0x06, isi.toByteArray());
    }

    static byte[] derKonteks(int nomor, byte[] isi) {
        return derBungkus(0xa0 + nomor, isi);
    }

    static byte[] derRangkaian(byte[]... bagian) throws Exception {
        ByteArrayOutputStream isi = new ByteArrayOutputStream();
        for (byte[] b : bagian) isi.write(b);
        return derBungkus(0x30, isi.toByteArray());
    }

    static byte[] derBungkus(int tag, byte[] isi) {
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        hasil.write(tag);
        if (isi.length < 128) {
            hasil.write(isi.length);
        } else {
            int bytePanjang = 0;
            int v = isi.length;
            while (v > 0) { bytePanjang++; v >>= 8; }
            hasil.write(0x80 | bytePanjang);
            for (int i = bytePanjang - 1; i >= 0; i--)
                hasil.write((isi.length >> (8 * i)) & 0xff);
        }
        hasil.write(isi, 0, isi.length);
        return hasil.toByteArray();
    }
}
