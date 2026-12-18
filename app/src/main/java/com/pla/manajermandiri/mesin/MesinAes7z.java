package com.pla.manajermandiri.mesin;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Dekripsi penyandi AES-256 7z (id 06 F1 07 01): AES-256-CBC dengan
 * kunci diturunkan dari sandi memakai SHA-256 berulang sesuai
 * spesifikasi 7z. Penurunan kunci ditulis sendiri; AES-CBC memakai
 * javax.crypto (API platform, sama seperti AES PDF yang sudah ada).
 *
 * Sifat penyandi (terverifikasi terhadap arsip nyata 7z dan py7zr,
 * yang menulis 53 0f + IV 16 byte, salt kosong), mengikuti
 * spesifikasi 7zAES: ukuranSalt = bit7 byte pertama + nibble atas
 * byte kedua, ukuranIv = bit6 byte pertama + nibble bawah byte
 * kedua, bit 0-5 byte pertama = NumCyclesPower, diikuti salt lalu
 * IV (dilengkapi nol sampai 16 byte bila lebih pendek).
 */
public final class MesinAes7z {

    private MesinAes7z() {
    }

    /** Batas NumCyclesPower yang diterima (7z menulis 19). */
    private static final int SIKLUS_MAKS = 24;

    /**
     * Turunkan kunci 32 byte dari sandi.
     *
     * Satu konteks SHA-256 diumpan berulang 2^NumCyclesPower kali:
     * sandi UTF-16LE + salt + penghitung 8 byte little-endian yang
     * naik tiap putaran. NumCyclesPower 0x3F berarti tanpa hash:
     * kunci adalah sandi UTF-16LE + salt dilengkapi nol ke 32 byte.
     */
    static byte[] turunkanKunci(char[] sandi, byte[] salt,
            int numCyclesPower) throws IOException {
        byte[] sandiByte = new byte[sandi.length * 2];
        for (int i = 0; i < sandi.length; i++) {
            sandiByte[i * 2] = (byte) sandi[i];
            sandiByte[i * 2 + 1] = (byte) (sandi[i] >>> 8);
        }
        try {
            if (numCyclesPower == 0x3F) {
                byte[] kunci = new byte[32];
                int ambil = Math.min(32, sandiByte.length);
                System.arraycopy(sandiByte, 0, kunci, 0, ambil);
                if (ambil < 32)
                    System.arraycopy(salt, 0, kunci, ambil,
                            Math.min(32 - ambil, salt.length));
                return kunci;
            }
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] penghitung = new byte[8];
            long putaran = 1L << numCyclesPower;
            for (long i = 0; i < putaran; i++) {
                sha.update(sandiByte);
                sha.update(salt);
                long nilai = i;
                for (int k = 0; k < 8; k++) {
                    penghitung[k] = (byte) nilai;
                    nilai >>>= 8;
                }
                sha.update(penghitung);
            }
            return sha.digest();
        } catch (GeneralSecurityException e) {
            throw new IOException("SHA-256 tidak tersedia untuk "
                    + "menurunkan kunci AES 7z.");
        } finally {
            Arrays.fill(sandiByte, (byte) 0);
        }
    }

    /** Aliran hasil dekripsi AES-CBC tanpa bantalan PKCS. */
    private static final class AliranDekripsi extends FilterInputStream {
        private final Cipher cipher;
        private final byte[] masukBuf = new byte[8192];
        private byte[] keluarBuf = new byte[0];
        private int posKeluar;
        private boolean habis;

        AliranDekripsi(InputStream masuk, Cipher cipher) {
            super(masuk);
            this.cipher = cipher;
        }

        @Override public int read() throws IOException {
            if (posKeluar >= keluarBuf.length) {
                byte[] satu = new byte[1];
                int n = read(satu, 0, 1);
                return n < 0 ? -1 : satu[0] & 0xFF;
            }
            return keluarBuf[posKeluar++] & 0xFF;
        }

        @Override public int read(byte[] b, int off, int len)
                throws IOException {
            if (len == 0) return 0;
            while (posKeluar >= keluarBuf.length) {
                if (habis) return -1;
                int n = in.read(masukBuf);
                try {
                    if (n < 0) {
                        keluarBuf = cipher.doFinal();
                        habis = true;
                    } else {
                        keluarBuf = cipher.update(masukBuf, 0, n);
                        if (keluarBuf == null) keluarBuf = new byte[0];
                    }
                } catch (GeneralSecurityException e) {
                    throw new IOException("Dekripsi AES 7z gagal; "
                            + "arsip rusak atau sandi salah.");
                }
                posKeluar = 0;
            }
            int ambil = Math.min(len, keluarBuf.length - posKeluar);
            System.arraycopy(keluarBuf, posKeluar, b, off, ambil);
            posKeluar += ambil;
            return ambil;
        }
    }

    /**
     * Bungkus aliran paket terenkripsi menjadi aliran hasil dekripsi.
     * Bantalan nol di akhir hasil dekripsi dibiarkan; pemanggil wajib
     * membatasi bacaan pada ukuran keluar penyandi AES (dari
     * ukuranKeluarPenyandi folder). Sandi salah tidak terdeteksi di
     * sini; CRC folder/berkas yang memeriksanya.
     *
     * @param masuk aliran paket terenkripsi
     * @param sifat sifat penyandi AES dari kepala 7z
     * @param sandi sandi pengguna (tidak diubah/dihapus di sini)
     */
    public static InputStream dekripsi(InputStream masuk, byte[] sifat,
            char[] sandi) throws IOException {
        if (masuk == null)
            throw new IOException("Aliran AES 7z kosong.");
        if (sandi == null)
            throw new IOException("Arsip 7z terenkripsi sandi "
                    + "(AES-256); sandi diperlukan.");
        if (sifat == null || sifat.length < 1)
            throw new IOException("Arsip 7z rusak (sifat AES kosong).");
        int b0 = sifat[0] & 0xFF;
        int numCyclesPower = b0 & 0x3F;
        if (sifat.length < 2)
            throw new IOException("Arsip 7z rusak (sifat AES terlalu "
                    + "pendek).");
        int ukuranSalt = ((b0 >>> 7) & 1) + ((sifat[1] >>> 4) & 0x0F);
        int ukuranIv = ((b0 >>> 6) & 1) + (sifat[1] & 0x0F);
        int awalSalt = 2;
        if (2 + ukuranSalt + ukuranIv != sifat.length) {
            // Bentuk lama tanpa byte ukuran: salt 8 byte, sisa IV.
            ukuranSalt = 8;
            ukuranIv = sifat.length - 1 - ukuranSalt;
            awalSalt = 1;
            if (ukuranIv < 0 || ukuranIv > 16)
                throw new IOException("Arsip 7z rusak (sifat AES: "
                        + "ukuran salt/IV tidak masuk akal).");
        }
        if (numCyclesPower != 0x3F && numCyclesPower > SIKLUS_MAKS)
            throw new IOException("Arsip 7z rusak (sifat AES: "
                    + "NumCyclesPower " + numCyclesPower
                    + " terlalu besar).");
        byte[] salt = Arrays.copyOfRange(sifat, awalSalt,
                awalSalt + ukuranSalt);
        byte[] iv = new byte[16];
        System.arraycopy(sifat, awalSalt + ukuranSalt, iv, 0, ukuranIv);
        byte[] kunci = turunkanKunci(sandi, salt, numCyclesPower);
        try {
            return aliranDekripsiAes(masuk, kunci, iv);
        } finally {
            Arrays.fill(kunci, (byte) 0);
        }
    }

    /**
     * Dekripsi penyandi AES256CBC bawaan 7-Zip (id 06 F0 01 81):
     * AES-256-CBC tanpa penurunan kunci sandi ("ciphers without
     * hashing" di Methods.txt). 7-Zip sendiri menolak penyandi ini
     * sebagai penyandi folder 7z (terbukti di VM: "Unsupported
     * Method" untuk semua bentuk sifat yang dicoba, dan -mem=
     * aes256cbc tidak diterima 7-Zip ZS), jadi tidak ada format
     * sifat arsip resmi yang terverifikasi. Bentuk yang didukung
     * mesin mandiri: sifat 48 byte = kunci 32 byte + IV 16 byte.
     * Bantalan nol di akhir dibiarkan; pemanggil membatasi bacaan
     * pada ukuran keluar penyandi.
     */
    public static InputStream dekripsiAes256CbcMentah(
            InputStream masuk, byte[] sifat) throws IOException {
        if (masuk == null)
            throw new IOException("Aliran AES256CBC kosong.");
        if (sifat == null || sifat.length != 48)
            throw new IOException("Arsip 7z rusak (sifat AES256CBC "
                    + (sifat == null ? 0 : sifat.length)
                    + " byte; yang didukung 48 byte kunci+IV).");
        byte[] kunci = Arrays.copyOfRange(sifat, 0, 32);
        byte[] iv = Arrays.copyOfRange(sifat, 32, 48);
        try {
            return aliranDekripsiAes(masuk, kunci, iv);
        } finally {
            Arrays.fill(kunci, (byte) 0);
        }
    }

    /**
     * Bungkus aliran terenkripsi AES-CBC (kunci 16/24/32 byte)
     * menjadi aliran hasil dekripsi tanpa bantalan. Dipakai
     * bersama oleh 7z AES dan enkripsi RAR.
     */
    static InputStream aliranDekripsiAes(InputStream masuk, byte[] kunci,
            byte[] iv) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(kunci, "AES"),
                    new IvParameterSpec(iv));
            return new AliranDekripsi(masuk, cipher);
        } catch (GeneralSecurityException e) {
            throw new IOException("AES-CBC tidak tersedia untuk "
                    + "membuka arsip terenkripsi.");
        }
    }
}
