package com.pla.manajermandiri.mesin;

import java.math.BigInteger;

/**
 * Poly1305 tulisan sendiri (RFC 8439) dengan urutan blok persis
 * penyandi XChaCha20-Poly1305 7-Zip ZS (terverifikasi terhadap
 * arsip ZS asli): blok penuh data tambahan (AAD) diproses
 * lebih dulu, lalu blok penuh ciphertext, sesudah itu sisa AAD
 * dan sisa ciphertext masing-masing dibantali byte 0x01 lalu
 * nol sampai 16 byte tanpa bit tinggi, terakhir blok panjang
 * (panjang AAD dan ciphertext, u64 LE) dengan bit tinggi.
 * Urutan ini berbeda dari AEAD RFC 8439 biasa (bantalan nol
 * AAD/ciphertext sebelum blok panjang), jadi harus diikuti
 * apa adanya supaya tag arsip ZS cocok.
 *
 * Hitungan modulo 2^130-5 memakai lima limb 26 bit; hanya
 * langkah akhir (pilih h atau h-p, tambah pad) yang memakai
 * BigInteger sekali jalan.
 */
final class MesinPoly1305 {
    private static final long TOPENG = (1L << 26) - 1;

    private final long[] r = new long[5];
    private final long[] h = new long[5];
    private final byte[] pad = new byte[16];
    private final byte[] sisaAad = new byte[16];
    private final int panjangSisaAad;
    private final long panjangAad;
    private final byte[] sisaCipher = new byte[16];
    private int panjangSisaCipher;
    private long panjangCipher;

    /**
     * @param kunciPoly 32 byte pertama blok ChaCha penghitung 0
     * @param aad data tambahan (sifat penyandi tanpa tag)
     */
    MesinPoly1305(byte[] kunciPoly, byte[] aad) {
        // r = clamp(le128(kunci[0..15])): byte 3,7,11,15 &= 15,
        // byte 4,8,12 &= 252.
        byte[] rb = new byte[16];
        System.arraycopy(kunciPoly, 0, rb, 0, 16);
        for (int i : new int[]{3, 7, 11, 15}) rb[i] &= 15;
        for (int i : new int[]{4, 8, 12}) rb[i] &= (byte) 252;
        long rendah = le64(rb, 0);
        long tinggi = le64(rb, 8);
        r[0] = rendah & TOPENG;
        r[1] = (rendah >>> 26) & TOPENG;
        r[2] = ((rendah >>> 52) | (tinggi << 12)) & TOPENG;
        r[3] = (tinggi >>> 14) & TOPENG;
        r[4] = tinggi >>> 40;
        System.arraycopy(kunciPoly, 16, pad, 0, 16);
        panjangAad = aad.length;
        int penuh = aad.length & ~15;
        for (int i = 0; i < penuh; i += 16)
            prosesBlok(aad, i, true);
        panjangSisaAad = aad.length - penuh;
        System.arraycopy(aad, penuh, sisaAad, 0, panjangSisaAad);
    }

    /** Umpan ciphertext (boleh berkali-kali, ukuran bebas). */
    void perbarui(byte[] data, int awal, int panjang) {
        panjangCipher += panjang;
        int i = awal;
        int sisa = panjang;
        if (panjangSisaCipher > 0) {
            int ambil = Math.min(16 - panjangSisaCipher, sisa);
            System.arraycopy(data, i, sisaCipher,
                    panjangSisaCipher, ambil);
            panjangSisaCipher += ambil;
            i += ambil;
            sisa -= ambil;
            if (panjangSisaCipher == 16) {
                prosesBlok(sisaCipher, 0, true);
                panjangSisaCipher = 0;
            }
        }
        while (sisa >= 16) {
            prosesBlok(data, i, true);
            i += 16;
            sisa -= 16;
        }
        if (sisa > 0) {
            System.arraycopy(data, i, sisaCipher, 0, sisa);
            panjangSisaCipher = sisa;
        }
    }

    /** Tag 16 byte sesudah semua ciphertext diumpan. */
    byte[] selesai() {
        if (panjangSisaAad > 0)
            prosesSisa(sisaAad, panjangSisaAad);
        if (panjangSisaCipher > 0)
            prosesSisa(sisaCipher, panjangSisaCipher);
        byte[] blokPanjang = new byte[16];
        tulisU64le(blokPanjang, 0, panjangAad);
        tulisU64le(blokPanjang, 8, panjangCipher);
        prosesBlok(blokPanjang, 0, true);
        // h dalam limb 26 bit -> bilangan, lalu (h mod p) + pad.
        BigInteger nilai = BigInteger.ZERO;
        for (int i = 4; i >= 0; i--)
            nilai = nilai.shiftLeft(26)
                    .add(BigInteger.valueOf(h[i]));
        BigInteger p = BigInteger.ONE.shiftLeft(130)
                .subtract(BigInteger.valueOf(5));
        nilai = nilai.mod(p);
        byte[] padTerbalik = new byte[17];
        for (int i = 0; i < 16; i++)
            padTerbalik[16 - i] = pad[i];
        nilai = nilai.add(new BigInteger(padTerbalik));
        byte[] tag = new byte[16];
        for (int i = 0; i < 16; i++) {
            tag[i] = (byte) nilai.longValue();
            nilai = nilai.shiftRight(8);
        }
        return tag;
    }

    /** Sisa kurang dari 16 byte: bantalan 0x01 lalu nol. */
    private void prosesSisa(byte[] sisa, int panjang) {
        byte[] blok = new byte[16];
        System.arraycopy(sisa, 0, blok, 0, panjang);
        blok[panjang] = 1;
        prosesBlok(blok, 0, false);
    }

    /** h = (h + blok + (bitTinggi ? 2^128 : 0)) * r mod p. */
    private void prosesBlok(byte[] blok, int awal,
            boolean bitTinggi) {
        long rendah = le64(blok, awal);
        long tinggi = le64(blok, awal + 8);
        h[0] += rendah & TOPENG;
        h[1] += (rendah >>> 26) & TOPENG;
        h[2] += ((rendah >>> 52) | (tinggi << 12)) & TOPENG;
        h[3] += (tinggi >>> 14) & TOPENG;
        h[4] += (tinggi >>> 40) + (bitTinggi ? 1L << 24 : 0);
        long[] d = new long[5];
        for (int i = 0; i < 5; i++) {
            long jumlah = 0;
            for (int j = 0; j < 5; j++) {
                if (j <= i) {
                    jumlah += h[j] * r[i - j];
                } else {
                    // Limb hasil >= 5 melipat dengan faktor 5
                    // karena 2^130 = 5 (mod p).
                    jumlah += 5 * h[j] * r[i - j + 5];
                }
            }
            d[i] = jumlah;
        }
        long bawa = 0;
        for (int i = 0; i < 5; i++) {
            long nilai = d[i] + bawa;
            h[i] = nilai & TOPENG;
            bawa = nilai >>> 26;
        }
        h[0] += 5 * bawa;
        bawa = h[0] >>> 26;
        h[0] &= TOPENG;
        h[1] += bawa;
    }

    private static long le64(byte[] b, int awal) {
        long nilai = 0;
        for (int i = 7; i >= 0; i--)
            nilai = (nilai << 8) | (b[awal + i] & 0xFFL);
        return nilai;
    }

    private static void tulisU64le(byte[] b, int awal, long nilai) {
        for (int i = 0; i < 8; i++) {
            b[awal + i] = (byte) nilai;
            nilai >>>= 8;
        }
    }
}
