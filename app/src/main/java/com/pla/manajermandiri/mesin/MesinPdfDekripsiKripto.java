package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bagian MesinPdfDekripsi: primitif RC4, MD5, SHA dan AES untuk dekripsi PDF.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdfDekripsi, bukan kelas tersendiri. */
abstract class MesinPdfDekripsiKripto extends MesinPdfDekripsiDasar {

    // ---------- primitif kripto ----------

    /** RC4 ditulis sendiri. */
    static byte[] rc4(byte[] kunci, byte[] data) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (kunci[i % kunci.length] & 0xFF)) & 0xFF;
            int t = s[i]; s[i] = s[j]; s[j] = t;
        }
        byte[] hasil = new byte[data.length];
        int a = 0, b = 0;
        for (int n = 0; n < data.length; n++) {
            a = (a + 1) & 0xFF;
            b = (b + s[a]) & 0xFF;
            int t = s[a]; s[a] = s[b]; s[b] = t;
            hasil[n] = (byte) (data[n] ^ s[(s[a] + s[b]) & 0xFF]);
        }
        return hasil;
    }

    static byte[] md5(byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static byte[] sha(String alg, byte[]... bagian) {
        try {
            MessageDigest md = MessageDigest.getInstance(alg);
            for (byte[] b : bagian) md.update(b);
            return md.digest();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** AES-CBC platform; bantalan PKCS7 bila diminta. */
    static byte[] aesCbc(byte[] kunci, byte[] iv, byte[] data,
                         boolean enkripsi, boolean bantalan) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance(
                    bantalan ? "AES/CBC/PKCS5Padding" : "AES/CBC/NoPadding");
            cipher.init(enkripsi ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(kunci, "AES"), new IvParameterSpec(iv));
            return cipher.doFinal(data);
        } catch (Exception e) {
            throw new IOException("AES gagal: " + e.getMessage());
        }
    }
}
