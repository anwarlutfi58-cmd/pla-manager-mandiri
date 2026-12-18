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

/** Bagian dasar MesinPdfDekripsi: konteks sandi dan kamus enkripsi PDF.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk MesinPdfDekripsi, bukan kelas tersendiri. */
abstract class MesinPdfDekripsiDasar extends MesinPdfDasar {
    static final byte[] BANTALAN = {
            0x28, (byte) 0xBF, 0x4E, 0x5E, 0x4E, 0x75, (byte) 0x8A, 0x41,
            0x64, 0x00, 0x4E, 0x56, (byte) 0xFF, (byte) 0xFA, 0x01, 0x08,
            0x2E, 0x2E, 0x00, (byte) 0xB6, (byte) 0xD0, 0x68, 0x3E, (byte) 0x80,
            0x2F, 0x0C, (byte) 0xA9, (byte) 0xFE, 0x64, 0x53, 0x69, 0x7A};

    /** Kamus /Encrypt dari trailer/xref, atau null bila tidak terkunci. */
    static String kamusEnkripsi(byte[] pdf, Map<Integer, Objek> objek) {
        String trailer = kamusTrailer(pdf, objek);
        String dariTrailer = kamusEnkripsiDari(trailer, objek);
        if (dariTrailer != null) return dariTrailer;
        // Hibrida: trailer ada tetapi /Encrypt hanya di xref stream.
        for (Objek o : objek.values())
            if ("XRef".equals(namaDariKamus(o.kamus, "Type"))) {
                String k = kamusEnkripsiDari(o.kamus, objek);
                if (k != null) return k;
            }
        return null;
    }

    static String kamusEnkripsiDari(String kamus, Map<Integer, Objek> objek) {
        if (kamus == null || kamus.isEmpty()) return null;
        int[] ref = refDariKamus(kamus, "Encrypt");
        if (ref != null) {
            Objek o = objek.get(ref[0]);
            return o == null ? "" : o.kamus;
        }
        int idx = kamus.indexOf("/Encrypt");
        if (idx >= 0) {
            int buka = kamus.indexOf("<<", idx);
            if (buka >= 0) return potongKamus(kamus, buka);
        }
        return null;
    }

    /** Elemen pertama /ID trailer (byte), atau kosong. */
    static byte[] idBerkasPdf(byte[] pdf, Map<Integer, Objek> objek) {
        String trailer = kamusTrailer(pdf, objek);
        int idx = trailer.indexOf("/ID");
        if (idx < 0) return new byte[0];
        int i = idx + 3;
        while (i < trailer.length() && trailer.charAt(i) != '<' && trailer.charAt(i) != '(') i++;
        if (i >= trailer.length()) return new byte[0];
        if (trailer.charAt(i) == '(') return bacaStringLiteral(trailer, i, null);
        if (i + 1 < trailer.length() && trailer.charAt(i + 1) == '<') return new byte[0];
        int tutup = trailer.indexOf('>', i);
        return tutup < 0 ? new byte[0] : hexKeByte(trailer.substring(i + 1, tutup));
    }

    // ---------- Standard Security: buka kunci ----------

    static final class KonteksSandi {
        int v, r, panjangKunci; // byte
        byte[] kunciBerkas;
        String saringAliran = "Identity";
        String saringString = "Identity";
        Map<String, String> metodeSaring = new HashMap<>();
        boolean enkripsiMetadata = true;
        int nomorObjekEnkripsi = -1;
    }
}
