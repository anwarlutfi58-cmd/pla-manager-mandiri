package com.pla.manajermandiri.mesin;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * ChaCha20 / HChaCha20 / XChaCha20 tulisan sendiri dari nol
 * (RFC 8439 dan draf XChaCha), untuk penyandi enkripsi plugin
 * 7-Zip ZS XChaCha20 (id 06 F1 07 02).
 *
 * Format sifat penyandi ZS terverifikasi terhadap arsip asli
 * 7-Zip ZS 26.05 (dibuat di VM, 2026-12-18): 26 byte =
 * [53 07] + nonce 24 byte, tanpa salt. Byte pertama bit 0-5 =
 * NumCyclesPower (19), bit 7/6 dan byte kedua mengikuti pengkodean
 * ukuran salt/IV 7zAES; kunci diturunkan persis seperti 7zAES
 * (SHA-256 berulang, sandi UTF-16LE + salt + penghitung), penghitung
 * blok ChaCha mulai 0. Bila salt dinyatakan ada, salt dibaca sesudah
 * dua byte kepala dan sisa sifat adalah nonce (dilengkapi nol
 * sampai 24 byte bila lebih pendek). Tanpa autentikasi, sama
 * seperti 7zAES: sandi salah ketahuan dari CRC folder/berkas.
 *
 * Varian XChaCha20-Poly1305 (id 06 F1 07 03, juga terverifikasi
 * terhadap arsip ZS asli): sifat sama ditambah tag Poly1305
 * 16 byte di ekor sifat; penghitung blok mulai 1, kunci Poly1305
 * adalah 32 byte pertama blok penghitung 0, data tambahan
 * autentikasi adalah sifat tanpa tag, dan urutan blok Poly1305
 * mengikuti kekhasan ZS (lihat MesinPoly1305). Tag diperiksa
 * saat aliran ciphertext habis; pemanggil yang tidak mau
 * melepas plaintext sebelum tag terbukti harus menampung hasil
 * ke berkas sementara dulu (Arsip7zDekode melakukannya).
 */
public final class MesinChaCha {

    private MesinChaCha() {
    }

    /** Batas NumCyclesPower yang diterima (ZS menulis 19). */
    private static final int SIKLUS_MAKS = 24;

    private static int putar(int x, int r) {
        return (x << r) | (x >>> (32 - r));
    }

    private static void rondeKuartal(int[] s, int a, int b, int c,
            int d) {
        s[a] += s[b];
        s[d] = putar(s[d] ^ s[a], 16);
        s[c] += s[d];
        s[b] = putar(s[b] ^ s[c], 12);
        s[a] += s[b];
        s[d] = putar(s[d] ^ s[a], 8);
        s[c] += s[d];
        s[b] = putar(s[b] ^ s[c], 7);
    }

    private static void duaPuluhRonde(int[] s) {
        for (int i = 0; i < 10; i++) {
            rondeKuartal(s, 0, 4, 8, 12);
            rondeKuartal(s, 1, 5, 9, 13);
            rondeKuartal(s, 2, 6, 10, 14);
            rondeKuartal(s, 3, 7, 11, 15);
            rondeKuartal(s, 0, 5, 10, 15);
            rondeKuartal(s, 1, 6, 11, 12);
            rondeKuartal(s, 2, 7, 8, 13);
            rondeKuartal(s, 3, 4, 9, 14);
        }
    }

    private static int u32le(byte[] b, int i) {
        return (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8)
                | ((b[i + 2] & 0xFF) << 16) | (b[i + 3] << 24);
    }

    private static void tulisU32le(byte[] b, int i, int nilai) {
        b[i] = (byte) nilai;
        b[i + 1] = (byte) (nilai >>> 8);
        b[i + 2] = (byte) (nilai >>> 16);
        b[i + 3] = (byte) (nilai >>> 24);
    }

    /** Keadaan awal ChaCha: konstanta, kunci, penghitung, nonce 12. */
    private static int[] keadaanAwal(byte[] kunci, int penghitung,
            byte[] nonce12) {
        int[] s = new int[16];
        s[0] = 0x61707865;
        s[1] = 0x3320646e;
        s[2] = 0x79622d32;
        s[3] = 0x6b206574;
        for (int i = 0; i < 8; i++) s[4 + i] = u32le(kunci, i * 4);
        s[12] = penghitung;
        for (int i = 0; i < 3; i++) s[13 + i] = u32le(nonce12, i * 4);
        return s;
    }

    /** Satu blok aliran kunci ChaCha20 64 byte. */
    static byte[] blokChaCha20(byte[] kunci, int penghitung,
            byte[] nonce12) {
        int[] awal = keadaanAwal(kunci, penghitung, nonce12);
        int[] s = awal.clone();
        duaPuluhRonde(s);
        byte[] hasil = new byte[64];
        for (int i = 0; i < 16; i++)
            tulisU32le(hasil, i * 4, s[i] + awal[i]);
        return hasil;
    }

    /** HChaCha20: subkunci 32 byte dari kunci dan nonce 16 byte. */
    static byte[] hChaCha20(byte[] kunci, byte[] nonce16) {
        int[] s = new int[16];
        s[0] = 0x61707865;
        s[1] = 0x3320646e;
        s[2] = 0x79622d32;
        s[3] = 0x6b206574;
        for (int i = 0; i < 8; i++) s[4 + i] = u32le(kunci, i * 4);
        for (int i = 0; i < 4; i++) s[12 + i] = u32le(nonce16, i * 4);
        duaPuluhRonde(s);
        byte[] hasil = new byte[32];
        int[] ambil = {0, 1, 2, 3, 12, 13, 14, 15};
        for (int i = 0; i < 8; i++)
            tulisU32le(hasil, i * 4, s[ambil[i]]);
        return hasil;
    }

    /** Aliran XChaCha20: XOR aliran masuk dengan aliran kunci. */
    private static final class AliranXChaCha extends FilterInputStream {
        private final byte[] subkunci;
        private final byte[] nonce12 = new byte[12];
        private byte[] blok = new byte[0];
        private int posBlok;
        private int penghitung;

        AliranXChaCha(InputStream masuk, byte[] kunci, byte[] nonce24) {
            super(masuk);
            this.subkunci = hChaCha20(kunci,
                    Arrays.copyOf(nonce24, 16));
            System.arraycopy(nonce24, 16, nonce12, 4, 8);
        }

        @Override public int read() throws IOException {
            byte[] satu = new byte[1];
            int n = read(satu, 0, 1);
            return n < 0 ? -1 : satu[0] & 0xFF;
        }

        @Override public int read(byte[] b, int off, int len)
                throws IOException {
            if (len == 0) return 0;
            int n = in.read(b, off, len);
            if (n < 0) return -1;
            for (int i = 0; i < n; i++) {
                if (posBlok >= blok.length) {
                    blok = blokChaCha20(subkunci, penghitung++,
                            nonce12);
                    posBlok = 0;
                }
                b[off + i] ^= blok[posBlok++];
            }
            return n;
        }
    }

    /**
     * Bungkus aliran paket terenkripsi XChaCha20 ZS menjadi aliran
     * hasil dekripsi. Sifat penyandi: dua byte kepala pengkodean
     * 7zAES, lalu salt (bila dinyatakan), lalu nonce 24 byte.
     * Sandi salah tidak terdeteksi di sini; CRC yang memeriksanya.
     */
    public static InputStream dekripsiXChaCha20(InputStream masuk,
            byte[] sifat, char[] sandi) throws IOException {
        if (masuk == null)
            throw new IOException("Aliran XChaCha20 kosong.");
        if (sandi == null)
            throw new IOException("Arsip 7z terenkripsi sandi "
                    + "(XChaCha20); sandi diperlukan.");
        if (sifat == null || sifat.length < 2)
            throw new IOException("Arsip 7z rusak (sifat XChaCha20 "
                    + "terlalu pendek).");
        int b0 = sifat[0] & 0xFF;
        int numCyclesPower = b0 & 0x3F;
        if (numCyclesPower != 0x3F && numCyclesPower > SIKLUS_MAKS)
            throw new IOException("Arsip 7z rusak (sifat XChaCha20: "
                    + "NumCyclesPower " + numCyclesPower
                    + " terlalu besar).");
        int ukuranSalt = ((b0 >>> 7) & 1) + ((sifat[1] >>> 4) & 0x0F);
        if (2 + ukuranSalt > sifat.length)
            throw new IOException("Arsip 7z rusak (sifat XChaCha20: "
                    + "salt melebihi sifat).");
        byte[] salt = Arrays.copyOfRange(sifat, 2, 2 + ukuranSalt);
        byte[] nonce = new byte[24];
        int sisaNonce = sifat.length - 2 - ukuranSalt;
        if (sisaNonce <= 0)
            throw new IOException("Arsip 7z rusak (sifat XChaCha20: "
                    + "nonce tidak ada).");
        System.arraycopy(sifat, 2 + ukuranSalt, nonce, 0,
                Math.min(24, sisaNonce));
        byte[] kunci = MesinAes7z.turunkanKunci(sandi, salt,
                numCyclesPower);
        try {
            return new AliranXChaCha(masuk, kunci, nonce);
        } finally {
            Arrays.fill(kunci, (byte) 0);
        }
    }

    /** Aliran XChaCha20-Poly1305: dekripsi + periksa tag di EOF. */
    private static final class AliranPoly extends FilterInputStream {
        private final byte[] subkunci;
        private final byte[] nonce12 = new byte[12];
        private final MesinPoly1305 poly;
        private final byte[] tagHarap;
        private byte[] blok = new byte[0];
        private int posBlok;
        private int penghitung = 1;
        private boolean terverifikasi;

        AliranPoly(InputStream masuk, byte[] kunci, byte[] nonce24,
                byte[] aad, byte[] tagHarap) {
            super(masuk);
            this.subkunci = hChaCha20(kunci,
                    Arrays.copyOf(nonce24, 16));
            System.arraycopy(nonce24, 16, nonce12, 4, 8);
            byte[] blokNol = blokChaCha20(subkunci, 0, nonce12);
            this.poly = new MesinPoly1305(
                    Arrays.copyOf(blokNol, 32), aad);
            Arrays.fill(blokNol, (byte) 0);
            this.tagHarap = tagHarap;
        }

        @Override public int read() throws IOException {
            byte[] satu = new byte[1];
            int n = read(satu, 0, 1);
            return n < 0 ? -1 : satu[0] & 0xFF;
        }

        @Override public int read(byte[] b, int off, int len)
                throws IOException {
            if (len == 0) return 0;
            int n = in.read(b, off, len);
            if (n < 0) {
                if (!terverifikasi) {
                    terverifikasi = true;
                    byte[] tag = poly.selesai();
                    int beda = 0;
                    for (int i = 0; i < 16; i++)
                        beda |= tag[i] ^ tagHarap[i];
                    if (beda != 0)
                        throw new MesinArsipRar7z.SandiSalahException(
                                "Kata sandi arsip salah atau arsip "
                                        + "XChaCha20-Poly1305 rusak "
                                        + "(tag autentikasi tidak "
                                        + "cocok); arsip belum bisa "
                                        + "dibuka.");
                }
                return -1;
            }
            poly.perbarui(b, off, n);
            for (int i = 0; i < n; i++) {
                if (posBlok >= blok.length) {
                    blok = blokChaCha20(subkunci, penghitung++,
                            nonce12);
                    posBlok = 0;
                }
                b[off + i] ^= blok[posBlok++];
            }
            return n;
        }
    }

    /**
     * Bungkus aliran paket XChaCha20-Poly1305 ZS. Sifat: dua byte
     * kepala pengkodean 7zAES (ukuran salt dan ukuran nonce-1
     * terkode di dalamnya), salt, nonce, lalu tag 16 byte.
     * Membaca sampai EOF memeriksa tag; tag tidak cocok melempar
     * SandiSalahException.
     */
    public static InputStream dekripsiXChaCha20Poly1305(
            InputStream masuk, byte[] sifat, char[] sandi)
            throws IOException {
        if (masuk == null)
            throw new IOException("Aliran XChaCha20-Poly1305 "
                    + "kosong.");
        if (sandi == null)
            throw new IOException("Arsip 7z terenkripsi sandi "
                    + "(XChaCha20-Poly1305); sandi diperlukan.");
        if (sifat == null || sifat.length < 2)
            throw new IOException("Arsip 7z rusak (sifat "
                    + "XChaCha20-Poly1305 terlalu pendek).");
        int b0 = sifat[0] & 0xFF;
        int numCyclesPower = b0 & 0x3F;
        if (numCyclesPower != 0x3F && numCyclesPower > SIKLUS_MAKS)
            throw new IOException("Arsip 7z rusak (sifat "
                    + "XChaCha20-Poly1305: NumCyclesPower "
                    + numCyclesPower + " terlalu besar).");
        int ukuranSalt = ((b0 >>> 7) & 1) + (sifat[1] >>> 4);
        int ukuranNonce = ((b0 >>> 6) & 1) * 16
                + (sifat[1] & 0x0F) + 1;
        if (ukuranNonce > 24
                || 2 + ukuranSalt + ukuranNonce + 16
                        != sifat.length)
            throw new IOException("Arsip 7z rusak (sifat "
                    + "XChaCha20-Poly1305: ukuran salt/nonce/tag "
                    + "tidak cocok dengan panjang sifat "
                    + sifat.length + ").");
        byte[] salt = Arrays.copyOfRange(sifat, 2, 2 + ukuranSalt);
        byte[] nonce = new byte[24];
        System.arraycopy(sifat, 2 + ukuranSalt, nonce, 0,
                ukuranNonce);
        byte[] aad = Arrays.copyOf(sifat, sifat.length - 16);
        byte[] tag = Arrays.copyOfRange(sifat, sifat.length - 16,
                sifat.length);
        byte[] kunci = MesinAes7z.turunkanKunci(sandi, salt,
                numCyclesPower);
        try {
            return new AliranPoly(masuk, kunci, nonce, aad, tag);
        } finally {
            Arrays.fill(kunci, (byte) 0);
        }
    }
}
