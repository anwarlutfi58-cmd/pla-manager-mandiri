package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Penurunan kunci cascade 7-Zip ZS tulisan sendiri:
 * PBKDF2-HMAC-SHA512 (sandi UTF-16LE) menjadi kunci cascade
 * 96 byte, lalu HKDF-BLAKE2sp expand menjadi subkunci tiap
 * lapisan. SHA-512 memakai API platform seperti SHA-256
 * penurunan kunci 7zAES yang sudah ada; HMAC, PBKDF2, dan
 * HKDF-nya ditulis sendiri.
 */
final class MesinKunciCascade {
    private MesinKunciCascade() {}

    /** PBKDF2-HMAC-SHA512, sandi sebagai byte UTF-16LE. */
    static byte[] pbkdf2Sha512(char[] sandi, byte[] salt,
            int putaran, int panjangKunci) throws IOException {
        byte[] sandiByte = new byte[sandi.length * 2];
        for (int i = 0; i < sandi.length; i++) {
            sandiByte[i * 2] = (byte) sandi[i];
            sandiByte[i * 2 + 1] = (byte) (sandi[i] >>> 8);
        }
        try {
            HmacSha512 hmac = new HmacSha512(sandiByte);
            byte[] hasil = new byte[panjangKunci];
            int tertulis = 0;
            for (int blok = 1; tertulis < panjangKunci; blok++) {
                byte[] masukan = Arrays.copyOf(salt,
                        salt.length + 4);
                for (int i = 0; i < 4; i++)
                    masukan[salt.length + i] =
                            (byte) (blok >>> (24 - 8 * i));
                byte[] u = hmac.hitung(masukan);
                byte[] t = u.clone();
                for (int i = 1; i < putaran; i++) {
                    u = hmac.hitung(u);
                    for (int j = 0; j < t.length; j++)
                        t[j] ^= u[j];
                }
                int ambil = Math.min(64, panjangKunci - tertulis);
                System.arraycopy(t, 0, hasil, tertulis, ambil);
                tertulis += ambil;
            }
            return hasil;
        } finally {
            Arrays.fill(sandiByte, (byte) 0);
        }
    }

    /** HMAC-SHA512 dengan keadaan ipad/opad yang digandakan. */
    private static final class HmacSha512 {
        private final MessageDigest dalam;
        private final MessageDigest luar;
        private final byte[] kunciBantalan;

        HmacSha512(byte[] kunci) throws IOException {
            try {
                byte[] efektif = kunci.length > 128
                        ? MessageDigest.getInstance("SHA-512")
                                .digest(kunci)
                        : kunci;
                kunciBantalan = new byte[128];
                System.arraycopy(efektif, 0, kunciBantalan, 0,
                        efektif.length);
                dalam = MessageDigest.getInstance("SHA-512");
                luar = MessageDigest.getInstance("SHA-512");
            } catch (GeneralSecurityException e) {
                throw new IOException("SHA-512 tidak tersedia "
                        + "untuk kunci cascade 7-Zip ZS.");
            }
        }

        byte[] hitung(byte[] pesan) throws IOException {
            try {
                MessageDigest d = ganda(dalam, 0x36);
                d.update(pesan);
                MessageDigest l = ganda(luar, 0x5C);
                l.update(d.digest());
                return l.digest();
            } catch (GeneralSecurityException e) {
                throw new IOException("SHA-512 tidak tersedia "
                        + "untuk kunci cascade 7-Zip ZS.");
            }
        }

        private MessageDigest ganda(MessageDigest dasar, int pad)
                throws GeneralSecurityException {
            MessageDigest salinan;
            try {
                salinan = (MessageDigest) dasar.clone();
            } catch (CloneNotSupportedException e) {
                salinan = MessageDigest.getInstance("SHA-512");
            }
            byte[] bantalan = new byte[128];
            for (int i = 0; i < 128; i++)
                bantalan[i] = (byte) (kunciBantalan[i] ^ pad);
            salinan.update(bantalan);
            return salinan;
        }
    }

    /** HKDF-BLAKE2sp expand: HMAC-BLAKE2sp berinfo. */
    static byte[] hkdfBlake2sp(byte[] prk, String info,
            int panjang) {
        byte[] kunci = prk.length > 64
                ? MesinBlake2sp.hash(prk) : prk;
        byte[] ipad = new byte[64];
        byte[] opad = new byte[64];
        Arrays.fill(ipad, (byte) 0x36);
        Arrays.fill(opad, (byte) 0x5C);
        for (int i = 0; i < kunci.length; i++) {
            ipad[i] ^= kunci[i];
            opad[i] ^= kunci[i];
        }
        byte[] infoByte = info.getBytes(StandardCharsets.US_ASCII);
        byte[] hasil = new byte[panjang];
        byte[] sebelum = new byte[0];
        int tertulis = 0;
        for (int i = 1; tertulis < panjang; i++) {
            byte[] dalam = MesinBlake2sp.hash(ipad, sebelum,
                    infoByte, new byte[]{(byte) i});
            sebelum = MesinBlake2sp.hash(opad, dalam);
            int ambil = Math.min(32, panjang - tertulis);
            System.arraycopy(sebelum, 0, hasil, tertulis, ambil);
            tertulis += ambil;
        }
        return hasil;
    }
}
