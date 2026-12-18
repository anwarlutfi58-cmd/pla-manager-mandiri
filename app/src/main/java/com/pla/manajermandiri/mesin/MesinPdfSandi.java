package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Bagian MesinPdf: kata sandi PDF AES-128 dan enkripsi per objek.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinPdf, bukan kelas tersendiri. */
abstract class MesinPdfSandi extends MesinPdfTataLetak {

    static Kunci buatKunci(String kataSandi, byte[] idBerkas) {
        // Kata sandi pemilik disamakan dengan kata sandi pengguna.
        byte[] sandi = kataSandi.getBytes(StandardCharsets.ISO_8859_1);
        Kunci k = new Kunci();
        // Izin persis AccessPermission bawaan lama: semua izin
        // diberikan (~3, bit 0-1 nol). Kata sandi hanya mengunci
        // pembukaan, bukan membatasi cetak/salin/ubah sesudahnya.
        k.izin = ~3;

        // /O (Algoritme 3.3 R3): MD5 kata sandi pemilik + 50 putaran,
        // RC4 atas kata sandi pengguna terbantal, 19 putaran kunci XOR i.
        byte[] ringkas = md5(bantal(sandi));
        for (int i = 0; i < 50; i++) ringkas = md5(ringkas);
        byte[] dataO = bantal(sandi);
        for (int i = 0; i <= 19; i++)
            dataO = rc4(xorKunci(ringkas, i), dataO);
        k.o = dataO;

        // Kunci berkas (Algoritme 3.2 R3).
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulis(bahan, bantal(sandi));
        tulis(bahan, k.o);
        tulis(bahan, new byte[]{(byte) k.izin, (byte) (k.izin >> 8),
                (byte) (k.izin >> 16), (byte) (k.izin >> 24)});
        tulis(bahan, idBerkas);
        byte[] kunciBerkas = md5(bahan.toByteArray());
        for (int i = 0; i < 50; i++)
            kunciBerkas = md5(Arrays.copyOf(kunciBerkas, 16));
        k.berkas = Arrays.copyOf(kunciBerkas, 16);

        // /U (Algoritme 3.5 R3): RC4 atas MD5(bantalan + ID), 19 putaran,
        // lalu 16 byte bantalan sembarang.
        ByteArrayOutputStream bahanU = new ByteArrayOutputStream();
        tulis(bahanU, BANTALAN);
        tulis(bahanU, idBerkas);
        byte[] dataU = md5(bahanU.toByteArray());
        for (int i = 0; i <= 19; i++)
            dataU = rc4(xorKunci(k.berkas, i), dataU);
        k.u = new byte[32];
        System.arraycopy(dataU, 0, k.u, 0, 16);
        System.arraycopy(BANTALAN, 0, k.u, 16, 16);
        return k;
    }

    /**
     * Enkripsi string/stream satu objek AES-128 (AESV2): kunci objek
     * Algoritme 3.1 ditambah "sAlT", IV acak 16 byte di depan data,
     * bantalan PKCS7. Dibaca kembali oleh MesinBerkas.dekripsiPdf.
     */
    static byte[] enkripsiObjek(byte[] data, int nomorObjek, Kunci k) {
        ByteArrayOutputStream bahan = new ByteArrayOutputStream();
        tulis(bahan, k.berkas);
        tulis(bahan, new byte[]{(byte) nomorObjek, (byte) (nomorObjek >> 8),
                (byte) (nomorObjek >> 16), 0, 0});
        tulis(bahan, "sAlT".getBytes(StandardCharsets.US_ASCII));
        byte[] kunciObjek = Arrays.copyOf(md5(bahan.toByteArray()), 16);
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(kunciObjek, "AES"), new IvParameterSpec(iv));
            byte[] terenkripsi = cipher.doFinal(data);
            ByteArrayOutputStream hasil = new ByteArrayOutputStream();
            tulis(hasil, iv);
            tulis(hasil, terenkripsi);
            return hasil.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static byte[] bantal(byte[] sandi) {
        byte[] hasil = new byte[32];
        int ambil = Math.min(32, sandi.length);
        System.arraycopy(sandi, 0, hasil, 0, ambil);
        if (ambil < 32)
            System.arraycopy(BANTALAN, 0, hasil, ambil, 32 - ambil);
        return hasil;
    }

    static byte[] xorKunci(byte[] kunci, int nilai) {
        byte[] hasil = new byte[16];
        for (int i = 0; i < 16; i++) hasil[i] = (byte) (kunci[i] ^ nilai);
        return hasil;
    }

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

    static byte[] idBerkas(List<Dokumen> daftar, Opsi o) {
        StringBuilder bahan = new StringBuilder();
        for (Dokumen d : daftar)
            bahan.append(d.judul).append('\n').append(d.teks).append('\n');
        bahan.append(o.penulis == null ? "" : o.penulis);
        return md5(bahan.toString().getBytes(StandardCharsets.UTF_8));
    }

    // ---------------- Pembantu byte ----------------

    /**
     * String literal PDF "(...)": escape kurung dan garis miring terbalik,
     * byte di luar ASCII tercetak ditulis oktal. Bila kunci ada, string
     * dienkripsi dulu dengan kunci objeknya.
     */
    static byte[] stringPdf(String teks, int nomorObjek, Kunci kunci) {
        // Byte WinAnsi: euro menjadi 0x80, sisanya Latin-1.
        String bersihTeks = bersih(teks).replace('\n', ' ');
        byte[] mentah = new byte[bersihTeks.length()];
        for (int i = 0; i < bersihTeks.length(); i++) {
            char ch = bersihTeks.charAt(i);
            mentah[i] = (byte) (ch == '\u20AC' ? 0x80 : ch & 0xFF);
        }
        if (kunci != null) mentah = enkripsiObjek(mentah, nomorObjek, kunci);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write('(');
        for (byte nilai : mentah) {
            int v = nilai & 0xFF;
            if (v == '(' || v == ')' || v == '\\') {
                b.write('\\');
                b.write(v);
            } else if (v < 32 || v > 126) {
                tulis(b, ascii(String.format(Locale.US, "\\%03o", v)));
            } else {
                b.write(v);
            }
        }
        b.write(')');
        return b.toByteArray();
    }
}
