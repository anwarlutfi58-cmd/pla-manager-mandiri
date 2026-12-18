package com.pla.manajermandiri.mesin;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * Dekripsi penyandi cascade 7-Zip ZS tulisan sendiri dari
 * nol: 06 F1 07 04 AES+XChaCha20-Poly1305 (AXP),
 * 06 F1 07 05 AES+XChaCha20+Ascon (AXA), dan
 * 06 F1 07 06 XChaCha20+AES+AEGIS (XAA). Terverifikasi
 * terhadap arsip asli 7-Zip ZS 26.05 (fixture tertanam).
 *
 * Sifat penyandi: byte kepala (bit 0-5 NumCyclesPower, bit 7
 * ada salt, bit 6 nonce panjang), byte kedua (ukuran salt-1
 * di bit 3-7), salt, lalu nonce/IV tiap lapisan dan tag
 * autentikasi di ekor. Urutan bidang: AXP salt, IV AES 16,
 * nonce XChaCha 16/24, tag Poly1305 16; AXA salt, IV AES,
 * nonce XChaCha 24, nonce Ascon 16/24, tag Ascon 16; XAA
 * salt, nonce XChaCha 24, IV AES, nonce AEGIS 32, tag 32.
 * Data tambahan autentikasi adalah sifat tanpa tag yang
 * disusun ulang persis dekoder ZS.
 *
 * Kunci cascade 96 byte diturunkan PBKDF2-HMAC-SHA512 dari
 * sandi UTF-16LE dan salt (2^NumCyclesPower putaran, 0x3F
 * berarti 1), lalu subkunci tiap lapisan diturunkan
 * HKDF-BLAKE2sp (expand saja) dengan info "AES-key",
 * "XChaCha20-key", "Ascon-key" atau "AEGIS-256-key".
 * AES-256-CTR-nya khas ZS: penghitung IV dinaikkan dulu
 * sebagai u32 little-endian pertama (carry ke u32 kedua)
 * sebelum tiap blok dienkripsi. XChaCha20 penghitung blok
 * mulai 1 di AXP (blok 0 untuk kunci Poly1305), mulai 0 di
 * AXA/XAA. Tag diperiksa saat aliran habis; pemanggil yang
 * tidak mau melepas plaintext sebelum tag terbukti harus
 * menampung hasil ke berkas sementara dulu
 * (Arsip7zDekode melakukannya).
 */
public final class MesinCascadeZs {
    private MesinCascadeZs() {}

    private static final int SIKLUS_MAKS = 24;

    static String nama(int jenis) {
        switch (jenis) {
            case 4: return "AES+XChaCha20-Poly1305";
            case 5: return "AES+XChaCha20+Ascon";
            case 6: return "XChaCha20+AES+AEGIS";
            default: return "cascade " + jenis;
        }
    }

    /**
     * Bungkus aliran paket terenkripsi cascade menjadi aliran
     * hasil dekripsi; membaca sampai EOF memeriksa tag dan
     * melempar SandiSalahException bila tidak cocok.
     */
    public static InputStream dekripsi(InputStream masuk,
            byte[] sifat, char[] sandi, int jenis)
            throws IOException {
        if (masuk == null)
            throw new IOException("Aliran " + nama(jenis)
                    + " kosong.");
        if (sandi == null)
            throw new IOException("Arsip 7z terenkripsi sandi ("
                    + nama(jenis) + "); sandi diperlukan.");
        Sifat s = uraiSifat(sifat, jenis);
        byte[] kunciCascade = MesinKunciCascade.pbkdf2Sha512(sandi, s.salt,
                s.numCyclesPower == 0x3F ? 1
                        : 1 << s.numCyclesPower, 96);
        try {
            return new AliranCascade(masuk, jenis, s,
                    kunciCascade);
        } finally {
            Arrays.fill(kunciCascade, (byte) 0);
        }
    }

    /**
     * Salin aliran terautentikasi (Poly1305/cascade) ke
     * keluaran lewat berkas sementara: plaintext hanya
     * diteruskan sesudah tag di EOF terbukti cocok dan
     * ukurannya persis ukuran folder.
     */
    static void salinTerautentikasi(InputStream terbuka,
            long ukuranKeluar, OutputStream keluar, String nama)
            throws IOException {
        File sementara = File.createTempFile("pla-auth-", ".tmp");
        try {
            long total = 0;
            byte[] penyangga = new byte[16384];
            try (OutputStream tmp = new BufferedOutputStream(
                    new FileOutputStream(sementara), 65536)) {
                int n;
                while ((n = terbuka.read(penyangga)) >= 0) {
                    tmp.write(penyangga, 0, n);
                    total += n;
                    if (total > ukuranKeluar)
                        throw new IOException("Arsip 7z rusak "
                                + "(hasil " + nama + " melebihi "
                                + "ukuran folder).");
                }
            }
            if (total != ukuranKeluar)
                throw new IOException("Arsip 7z rusak (hasil "
                        + nama + " " + total + " byte, "
                        + "seharusnya " + ukuranKeluar + " byte).");
            try (InputStream tmpMasuk = new BufferedInputStream(
                    new FileInputStream(sementara), 65536)) {
                MesinArsipRar7z.salinTepat(tmpMasuk, keluar,
                        ukuranKeluar);
            }
        } finally {
            sementara.delete();
        }
    }

    /** Bidang sifat penyandi cascade yang sudah diurai. */
    private static final class Sifat {
        int numCyclesPower;
        byte[] salt = new byte[0];
        byte[] ivAes = new byte[16];
        byte[] nonceXc = new byte[24];
        int panjangNonceXc;
        byte[] nonceLain = new byte[32];
        byte[] aad;
        byte[] tag;
    }

    private static Sifat uraiSifat(byte[] sifat, int jenis)
            throws IOException {
        String nama = nama(jenis);
        if (sifat == null || sifat.length < 2)
            throw new IOException("Arsip 7z rusak (sifat " + nama
                    + " terlalu pendek).");
        int b0 = sifat[0] & 0xFF;
        Sifat s = new Sifat();
        s.numCyclesPower = b0 & 0x3F;
        if (s.numCyclesPower != 0x3F
                && s.numCyclesPower > SIKLUS_MAKS)
            throw new IOException("Arsip 7z rusak (sifat " + nama
                    + ": NumCyclesPower " + s.numCyclesPower
                    + " terlalu besar).");
        boolean adaSalt = (b0 & 0x80) != 0;
        int tipeNonce = (b0 >>> 6) & 1;
        int ukuranSalt = adaSalt
                ? (((sifat[1] >>> 3) & 0x1F) + 1) : 0;
        int ukuranNonce = tipeNonce == 0 ? 16 : 24;
        int ukuranTag = jenis == 6 ? 32 : 16;
        int ukuranBidang;
        if (jenis == 4) {
            ukuranBidang = 16 + ukuranNonce;
        } else if (jenis == 5) {
            ukuranBidang = 16 + 24 + ukuranNonce;
        } else {
            if (tipeNonce == 0)
                throw new IOException("Arsip 7z rusak (sifat "
                        + nama + ": nonce AEGIS harus panjang).");
            ukuranBidang = 24 + 16 + 32;
        }
        int ukuranMin = 2 + ukuranSalt + ukuranBidang;
        int sisaTag = sifat.length - ukuranMin;
        if (sisaTag != 0 && sisaTag != ukuranTag)
            throw new IOException("Arsip 7z rusak (sifat " + nama
                    + ": ukuran salt/nonce/tag tidak cocok "
                    + "dengan panjang sifat " + sifat.length
                    + ").");
        int pos = 2;
        s.salt = Arrays.copyOfRange(sifat, pos,
                pos + ukuranSalt);
        pos += ukuranSalt;
        if (jenis == 6) {
            System.arraycopy(sifat, pos, s.nonceXc, 0, 24);
            s.panjangNonceXc = 24;
            pos += 24;
            System.arraycopy(sifat, pos, s.ivAes, 0, 16);
            pos += 16;
            System.arraycopy(sifat, pos, s.nonceLain, 0, 32);
            pos += 32;
        } else {
            System.arraycopy(sifat, pos, s.ivAes, 0, 16);
            pos += 16;
            int panjangXc = jenis == 4 ? ukuranNonce : 24;
            System.arraycopy(sifat, pos, s.nonceXc, 0,
                    panjangXc);
            s.panjangNonceXc = panjangXc;
            pos += panjangXc;
            if (jenis == 5) {
                System.arraycopy(sifat, pos, s.nonceLain, 0,
                        Math.min(16, ukuranNonce));
                pos += ukuranNonce;
            }
        }
        s.tag = sisaTag == ukuranTag
                ? Arrays.copyOfRange(sifat, pos, pos + ukuranTag)
                : new byte[ukuranTag];
        // AAD disusun ulang persis dekoder ZS, bukan salinan
        // sifat mentah: byte kedua hanya menyatakan salt.
        java.io.ByteArrayOutputStream aad =
                new java.io.ByteArrayOutputStream();
        aad.write(s.numCyclesPower | (adaSalt ? 0x80 : 0)
                | (tipeNonce << 6));
        aad.write(adaSalt ? ((ukuranSalt - 1) << 3) & 0xF8 : 0);
        aad.write(s.salt, 0, s.salt.length);
        if (jenis == 6) {
            aad.write(s.nonceXc, 0, 24);
            aad.write(s.ivAes, 0, 16);
            aad.write(s.nonceLain, 0, 32);
        } else {
            aad.write(s.ivAes, 0, 16);
            aad.write(s.nonceXc, 0, s.panjangNonceXc);
            if (jenis == 5) aad.write(s.nonceLain, 0, 16);
        }
        s.aad = aad.toByteArray();
        return s;
    }

    /** Aliran dekripsi cascade dengan periksa tag di EOF. */
    private static final class AliranCascade
            extends FilterInputStream {
        private final int jenis;
        private final byte[] tagHarap;
        private final Cipher aes;
        private final byte[] penghitungAes;
        private byte[] aliranAes = new byte[0];
        private int posAes;
        private final byte[] subkunciXc;
        private final byte[] nonceXc12 = new byte[12];
        private byte[] blokXc = new byte[0];
        private int posXc;
        private int penghitungXc;
        private MesinPoly1305 poly;
        private MesinAsconZs ascon;
        private MesinAegis256 aegis;
        private byte[] antrean = new byte[0];
        private int posAntrean;
        private boolean habis;
        private boolean terverifikasi;

        AliranCascade(InputStream masuk, int jenis, Sifat s,
                byte[] kunciCascade) throws IOException {
            super(masuk);
            this.jenis = jenis;
            this.tagHarap = s.tag;
            byte[] kunciAes = MesinKunciCascade.hkdfBlake2sp(kunciCascade,
                    "AES-key", 32);
            byte[] kunciXc = MesinKunciCascade.hkdfBlake2sp(kunciCascade,
                    "XChaCha20-key", 32);
            try {
                aes = Cipher.getInstance("AES/ECB/NoPadding");
                aes.init(Cipher.ENCRYPT_MODE,
                        new SecretKeySpec(kunciAes, "AES"));
            } catch (GeneralSecurityException e) {
                throw new IOException("AES tidak tersedia untuk "
                        + "cascade 7-Zip ZS.");
            } finally {
                Arrays.fill(kunciAes, (byte) 0);
            }
            penghitungAes = s.ivAes.clone();
            subkunciXc = MesinChaCha.hChaCha20(kunciXc,
                    Arrays.copyOf(s.nonceXc, 16));
            Arrays.fill(kunciXc, (byte) 0);
            System.arraycopy(s.nonceXc, 16, nonceXc12, 4, 8);
            if (jenis == 4) {
                penghitungXc = 1;
                byte[] blokNol = MesinChaCha.blokChaCha20(
                        subkunciXc, 0, nonceXc12);
                poly = new MesinPoly1305(
                        Arrays.copyOf(blokNol, 32), s.aad);
                Arrays.fill(blokNol, (byte) 0);
            } else if (jenis == 5) {
                byte[] kunciAscon = MesinKunciCascade.hkdfBlake2sp(kunciCascade,
                        "Ascon-key", 16);
                ascon = new MesinAsconZs(kunciAscon,
                        Arrays.copyOf(s.nonceLain, 16), s.aad);
                Arrays.fill(kunciAscon, (byte) 0);
            } else {
                byte[] kunciAegis = MesinKunciCascade.hkdfBlake2sp(kunciCascade,
                        "AEGIS-256-key", 32);
                aegis = new MesinAegis256(kunciAegis,
                        s.nonceLain, s.aad);
                Arrays.fill(kunciAegis, (byte) 0);
            }
        }

        @Override public int read() throws IOException {
            byte[] satu = new byte[1];
            int n = read(satu, 0, 1);
            return n < 0 ? -1 : satu[0] & 0xFF;
        }

        @Override public int read(byte[] b, int off, int len)
                throws IOException {
            if (len == 0) return 0;
            while (posAntrean >= antrean.length) {
                if (habis) return -1;
                isiAntrean();
            }
            int ambil = Math.min(len,
                    antrean.length - posAntrean);
            System.arraycopy(antrean, posAntrean, b, off, ambil);
            posAntrean += ambil;
            return ambil;
        }

        /** Baca satu potongan ciphertext dan dekripsi ke antrean. */
        private void isiAntrean() throws IOException {
            byte[] potongan = new byte[16384];
            int n = in.read(potongan);
            if (n < 0) {
                habis = true;
                selesaikanTag();
                return;
            }
            if (jenis == 4) {
                poly.perbarui(potongan, 0, n);
                xorXChaCha(potongan, n);
                xorAesCtr(potongan, n);
                antrean = Arrays.copyOf(potongan, n);
            } else if (jenis == 5) {
                ascon.dekripsi(potongan, 0, n);
                xorXChaCha(potongan, n);
                xorAesCtr(potongan, n);
                antrean = Arrays.copyOf(potongan, n);
            } else {
                byte[] keluar = new byte[n + 16];
                int tertulis = aegis.dekripsi(potongan, 0, n,
                        keluar);
                xorAesCtr(keluar, tertulis);
                xorXChaCha(keluar, tertulis);
                antrean = Arrays.copyOf(keluar, tertulis);
            }
            posAntrean = 0;
        }

        /** Periksa tag; ekor AEGIS masuk antrean sesudah sah. */
        private void selesaikanTag() throws IOException {
            if (terverifikasi) return;
            terverifikasi = true;
            byte[] tag;
            byte[] ekor = new byte[16];
            int panjangEkor = 0;
            if (jenis == 4) {
                tag = poly.selesai();
            } else if (jenis == 5) {
                tag = ascon.tag();
            } else {
                tag = new byte[32];
                panjangEkor = aegis.selesaikan(ekor, tag);
            }
            int beda = 0;
            for (int i = 0; i < tag.length; i++)
                beda |= tag[i] ^ tagHarap[i];
            if (beda != 0)
                throw new MesinArsipRar7z.SandiSalahException(
                        "Kata sandi arsip salah atau arsip "
                                + nama(jenis) + " rusak (tag "
                                + "autentikasi tidak cocok); "
                                + "arsip belum bisa dibuka.");
            if (panjangEkor > 0) {
                xorAesCtr(ekor, panjangEkor);
                xorXChaCha(ekor, panjangEkor);
                antrean = Arrays.copyOf(ekor, panjangEkor);
                posAntrean = 0;
                habis = false;
                // Antrean ekor habis lalu EOF sungguhan.
            }
        }


        private void xorXChaCha(byte[] data, int panjang) {
            for (int i = 0; i < panjang; i++) {
                if (posXc >= blokXc.length) {
                    blokXc = MesinChaCha.blokChaCha20(
                            subkunciXc, penghitungXc++, nonceXc12);
                    posXc = 0;
                }
                data[i] ^= blokXc[posXc++];
            }
        }

        /** AES-CTR khas ZS: penghitung dinaikkan sebelum blok. */
        private void xorAesCtr(byte[] data, int panjang)
                throws IOException {
            for (int i = 0; i < panjang; i++) {
                if (posAes >= aliranAes.length) {
                    long rendah = le32(penghitungAes, 0) + 1;
                    tulisLe32(penghitungAes, 0, rendah);
                    if (rendah > 0xFFFFFFFFL)
                        tulisLe32(penghitungAes, 4,
                                le32(penghitungAes, 4) + 1);
                    try {
                        aliranAes = aes.doFinal(penghitungAes);
                    } catch (GeneralSecurityException e) {
                        throw new IOException("Dekripsi AES "
                                + "cascade 7-Zip ZS gagal.");
                    }
                    posAes = 0;
                }
                data[i] ^= aliranAes[posAes++];
            }
        }

        private static long le32(byte[] b, int awal) {
            return (b[awal] & 0xFFL)
                    | ((b[awal + 1] & 0xFFL) << 8)
                    | ((b[awal + 2] & 0xFFL) << 16)
                    | ((b[awal + 3] & 0xFFL) << 24);
        }

        private static void tulisLe32(byte[] b, int awal,
                long nilai) {
            for (int i = 0; i < 4; i++) {
                b[awal + i] = (byte) nilai;
                nilai >>>= 8;
            }
        }
    }
}
