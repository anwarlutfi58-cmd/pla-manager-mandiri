package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Kripto enkripsi RAR tulisan sendiri (nol pustaka orang):
 * penurunan kunci RAR4 (AES-128, SHA-1 262144 putaran) dan
 * RAR5 (AES-256, PBKDF2-HMAC-SHA256), nilai periksa sandi
 * RAR5, dan CRC samaran RAR5. AES-CBC dan SHA-256 memakai
 * API platform, sama seperti {@link MesinAes7z} dan kripto
 * PDF yang sudah ada; SHA-1 RAR4 ditulis sendiri di
 * {@link MesinSha1Rar} karena perilakunya khas RAR.
 *
 * Rumus di berkas ini terverifikasi terhadap arsip nyata
 * rar 7.00 (RAR5) dan terhadap rar 7.00 sebagai pengekstrak
 * (RAR4, yang tidak lagi bisa dibuat rar 7.00), termasuk
 * perilaku lama rar29 untuk sandi RAR4 lebih dari 28 huruf
 * (lihat {@link MesinSha1Rar}) dan sandi RAR5 panjang.
 */
final class MesinEnkripsiRar {

    private MesinEnkripsiRar() {
    }

    /** Sandi RAR dipotong 127 huruf oleh RAR asli. */
    private static final int SANDI_MAKS = 127;

    /** Batas log2 iterasi PBKDF2 RAR5 yang diterima (rar menulis 15). */
    private static final int KDF5_MAKS = 22;

    static final class KunciRar4 {
        final byte[] kunci;
        final byte[] iv;

        KunciRar4(byte[] kunci, byte[] iv) {
            this.kunci = kunci;
            this.iv = iv;
        }
    }

    static final class KunciRar5 {
        final byte[] kunci;
        /** Kunci hash untuk CRC samaran (iterasi PBKDF2 +16). */
        final byte[] kunciHash;
        /** Nilai periksa sandi 8 byte (iterasi PBKDF2 +32, dilipat). */
        final byte[] periksa;

        KunciRar5(byte[] kunci, byte[] kunciHash, byte[] periksa) {
            this.kunci = kunci;
            this.kunciHash = kunciHash;
            this.periksa = periksa;
        }
    }

    /**
     * Turunkan kunci AES-128 dan IV RAR4 dari sandi dan salt
     * 8 byte (salt null = tanpa salt). Satu konteks SHA-1
     * diumpan 262144 putaran: sandi UTF-16LE + salt, lalu
     * penghitung putaran 3 byte little-endian. Byte IV ke-j adalah
     * byte terakhir ringkasan keadaan sesudah putaran
     * j*16384. Kunci adalah 16 byte pertama ringkasan akhir
     * dengan byte dibalik per kata 32 bit.
     */
    static KunciRar4 kunciRar4(char[] sandi, byte[] salt) {
        int panjang = Math.min(sandi.length, SANDI_MAKS);
        byte[] mentah = new byte[panjang * 2 + (salt == null ? 0 : salt.length)];
        for (int i = 0; i < panjang; i++) {
            mentah[i * 2] = (byte) sandi[i];
            mentah[i * 2 + 1] = (byte) (sandi[i] >>> 8);
        }
        if (salt != null)
            System.arraycopy(salt, 0, mentah, panjang * 2, salt.length);
        MesinSha1Rar sha = MesinSha1Rar.baru();
        byte[] iv = new byte[16];
        byte[] penghitung = new byte[3];
        for (int i = 0; i < 0x40000; i++) {
            sha.perbaruiRar29(mentah);
            penghitung[0] = (byte) i;
            penghitung[1] = (byte) (i >>> 8);
            penghitung[2] = (byte) (i >>> 16);
            sha.perbarui(penghitung);
            if ((i & 0x3FFF) == 0) iv[i >>> 14] = sha.ringkasan()[19];
        }
        Arrays.fill(mentah, (byte) 0);
        byte[] ringkas = sha.ringkasan();
        byte[] kunci = new byte[16];
        for (int j = 0; j < 16; j += 4) {
            kunci[j] = ringkas[j + 3];
            kunci[j + 1] = ringkas[j + 2];
            kunci[j + 2] = ringkas[j + 1];
            kunci[j + 3] = ringkas[j];
        }
        return new KunciRar4(kunci, iv);
    }

    /**
     * Turunkan kunci AES-256 RAR5: PBKDF2-HMAC-SHA256 atas
     * sandi UTF-8 dan salt 16 byte sebanyak 2^log2Iterasi
     * iterasi. Rantai PBKDF2 yang sama diteruskan 16 iterasi
     * untuk kunci hash CRC samaran dan 16 lagi untuk bahan
     * nilai periksa sandi (dilipat XOR 32 byte menjadi 8).
     */
    static KunciRar5 kunciRar5(char[] sandi, byte[] salt, int log2Iterasi)
            throws IOException {
        if (log2Iterasi < 0 || log2Iterasi > KDF5_MAKS)
            throw new IOException("Arsip RAR5 rusak atau belum bisa "
                    + "diekstrak mesin mandiri (hitungan penurunan "
                    + "kunci 2^" + log2Iterasi + ").");
        int panjang = Math.min(sandi.length, SANDI_MAKS);
        byte[] sandiByte = new String(sandi, 0, panjang)
                .getBytes(StandardCharsets.UTF_8);
        try {
            HmacSha256 hmac = new HmacSha256(sandiByte);
            byte[] awal = new byte[salt.length + 4];
            System.arraycopy(salt, 0, awal, 0, salt.length);
            awal[salt.length + 3] = 1; // nomor blok PBKDF2 = 1, big-endian
            byte[] u = hmac.mac(awal);
            byte[] t = u.clone();
            int iterasi = 1 << log2Iterasi;
            byte[] kunci = iterasi == 1 ? t.clone() : null;
            byte[] kunciHash = null;
            for (int i = 2; i <= iterasi + 32; i++) {
                u = hmac.mac(u);
                for (int j = 0; j < 32; j++) t[j] ^= u[j];
                if (i == iterasi) kunci = t.clone();
                if (i == iterasi + 16) kunciHash = t.clone();
            }
            byte[] periksa = new byte[8];
            for (int i = 0; i < 8; i++)
                periksa[i] = (byte) (t[i] ^ t[i + 8] ^ t[i + 16] ^ t[i + 24]);
            return new KunciRar5(kunci, kunciHash, periksa);
        } finally {
            Arrays.fill(sandiByte, (byte) 0);
        }
    }

    /**
     * Periksa nilai periksa sandi RAR5 12 byte: 8 byte nilai
     * dan 4 byte pertama SHA-256 nilai itu sebagai jumlah
     * periksanya sendiri.
     */
    static boolean cocokPeriksaRar5(KunciRar5 kunci, byte[] periksa12)
            throws IOException {
        if (periksa12 == null || periksa12.length != 12) return false;
        byte[] jumlah = sha256(kunci.periksa);
        for (int i = 0; i < 8; i++)
            if (kunci.periksa[i] != periksa12[i]) return false;
        for (int i = 0; i < 4; i++)
            if (jumlah[i] != periksa12[8 + i]) return false;
        return true;
    }

    /**
     * CRC samaran RAR5: HMAC-SHA256 berkunci kunciHash atas
     * CRC32 polos 4 byte little-endian, dilipat XOR per kata
     * 32 bit little-endian menjadi satu nilai 32 bit.
     */
    static long crcSamaranRar5(byte[] kunciHash, long crcPolos)
            throws IOException {
        byte[] masuk = new byte[4];
        for (int i = 0; i < 4; i++) masuk[i] = (byte) (crcPolos >>> (8 * i));
        byte[] h = new HmacSha256(kunciHash).mac(masuk);
        long hasil = 0;
        for (int i = 0; i < 32; i += 4) {
            long kata = (h[i] & 0xFFL) | ((h[i + 1] & 0xFFL) << 8)
                    | ((h[i + 2] & 0xFFL) << 16) | ((h[i + 3] & 0xFFL) << 24);
            hasil ^= kata;
        }
        return hasil;
    }

    /** Dekripsi satu rentang blok AES-CBC tanpa bantalan. */
    static byte[] dekripsiBlok(byte[] kunci, byte[] iv, byte[] data,
            int off, int panjang) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(kunci, "AES"),
                    new IvParameterSpec(iv));
            return cipher.doFinal(data, off, panjang);
        } catch (GeneralSecurityException e) {
            throw new IOException("Dekripsi AES RAR gagal; arsip rusak "
                    + "atau sandi salah.");
        }
    }

    /** Aliran dekripsi AES-CBC untuk data berkas terenkripsi. */
    static InputStream aliranDekripsi(InputStream masuk, byte[] kunci,
            byte[] iv) throws IOException {
        return MesinAes7z.aliranDekripsiAes(masuk, kunci, iv);
    }

    private static byte[] sha256(byte[] data) throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException e) {
            throw new IOException("SHA-256 tidak tersedia untuk "
                    + "memeriksa sandi RAR5.");
        }
    }

    /** HMAC-SHA256 tulisan sendiri di atas MessageDigest platform. */
    private static final class HmacSha256 {
        private final byte[] bantalanDalam = new byte[64];
        private final byte[] bantalanLuar = new byte[64];

        HmacSha256(byte[] kunci) throws IOException {
            byte[] k = kunci.length > 64 ? sha256(kunci) : kunci;
            for (int i = 0; i < 64; i++) {
                byte b = i < k.length ? k[i] : 0;
                bantalanDalam[i] = (byte) (b ^ 0x36);
                bantalanLuar[i] = (byte) (b ^ 0x5C);
            }
        }

        byte[] mac(byte[] data) throws IOException {
            try {
                MessageDigest dalam = MessageDigest.getInstance("SHA-256");
                dalam.update(bantalanDalam);
                byte[] tengah = dalam.digest(data);
                MessageDigest luar = MessageDigest.getInstance("SHA-256");
                luar.update(bantalanLuar);
                return luar.digest(tengah);
            } catch (GeneralSecurityException e) {
                throw new IOException("SHA-256 tidak tersedia untuk "
                        + "menurunkan kunci RAR5.");
            }
        }
    }
}
