package com.pla.manajermandiri.mesin;

/**
 * AEGIS-256 tulisan sendiri dari nol (RFC 10032), untuk
 * lapisan autentikasi cascade XChaCha20+AES+AEGIS 7-Zip ZS
 * (id 06 F1 07 06). Keadaan enam blok AES 16 byte; pembaruan
 * keadaan memakai satu ronde AES (SubBytes, ShiftRows,
 * MixColumns, XOR kunci ronde) yang S-box-nya dihitung dari
 * invers GF(2^8) dan transformasi afin AES, tanpa tabel
 * salinan dan tanpa pustaka orang lain. Dekripsi di tempat,
 * tag 32 byte diperiksa pemanggil di akhir.
 */
final class MesinAegis256 {
    private static final byte[] C0 = {
            0x00, 0x01, 0x01, 0x02, 0x03, 0x05, 0x08, 0x0D,
            0x15, 0x22, 0x37, 0x59, (byte) 0x90, (byte) 0xE9,
            0x79, 0x62};
    private static final byte[] C1 = {
            (byte) 0xDB, 0x3D, 0x18, 0x55, 0x6D, (byte) 0xC2,
            0x2F, (byte) 0xF1, 0x20, 0x11, 0x31, 0x42, 0x73,
            (byte) 0xB5, 0x28, (byte) 0xDD};
    private static final byte[] SBOX = buatSbox();

    private final byte[][] keadaan = new byte[6][16];
    private long panjangAad;
    private long panjangPesan;
    private final byte[] sisa = new byte[16];
    private int posisiSisa;
    private boolean adaSisa;

    MesinAegis256(byte[] kunci, byte[] nonce, byte[] aad) {
        for (int i = 0; i < 16; i++) {
            keadaan[0][i] = (byte) (kunci[i] ^ nonce[i]);
            keadaan[1][i] = (byte) (kunci[16 + i]
                    ^ nonce[16 + i]);
            keadaan[2][i] = C1[i];
            keadaan[3][i] = C0[i];
            keadaan[4][i] = (byte) (kunci[i] ^ C0[i]);
            keadaan[5][i] = (byte) (kunci[16 + i] ^ C1[i]);
        }
        byte[] k0n0 = new byte[16];
        byte[] k1n1 = new byte[16];
        for (int i = 0; i < 16; i++) {
            k0n0[i] = (byte) (kunci[i] ^ nonce[i]);
            k1n1[i] = (byte) (kunci[16 + i] ^ nonce[16 + i]);
        }
        byte[] k0 = java.util.Arrays.copyOf(kunci, 16);
        byte[] k1 = java.util.Arrays.copyOfRange(kunci, 16, 32);
        for (int i = 0; i < 4; i++) {
            serap(k0);
            serap(k1);
            serap(k0n0);
            serap(k1n1);
        }
        panjangAad = aad.length;
        int awal = 0;
        while (aad.length - awal >= 16) {
            serap(java.util.Arrays.copyOfRange(aad, awal,
                    awal + 16));
            awal += 16;
        }
        if (awal < aad.length) {
            byte[] bantalan = new byte[16];
            System.arraycopy(aad, awal, bantalan, 0,
                    aad.length - awal);
            serap(bantalan);
        }
    }

    /**
     * Dekripsi potongan ciphertext; plaintext ditulis ke
     * {@code keluar} (sediakan panjang+16 byte) dan jumlahnya
     * dikembalikan. Ekor kurang dari 16 byte ditahan sampai
     * potongan berikutnya atau selesaikan(), karena blok
     * sebagian hanya sah sebagai blok terakhir.
     */
    int dekripsi(byte[] data, int awal, int panjang,
            byte[] keluar) {
        panjangPesan += panjang;
        int i = awal;
        int sisaPanjang = panjang;
        int tertulis = 0;
        if (adaSisa) {
            int ambil = Math.min(16 - posisiSisa, sisaPanjang);
            System.arraycopy(data, i, sisa, posisiSisa, ambil);
            posisiSisa += ambil;
            i += ambil;
            sisaPanjang -= ambil;
            if (posisiSisa == 16) {
                byte[] polos = blokPolos(sisa, 0);
                serap(polos);
                System.arraycopy(polos, 0, keluar, 0, 16);
                tertulis = 16;
                adaSisa = false;
                posisiSisa = 0;
            } else {
                return 0;
            }
        }
        while (sisaPanjang >= 16) {
            byte[] polos = blokPolos(data, i);
            serap(polos);
            System.arraycopy(polos, 0, keluar, tertulis, 16);
            tertulis += 16;
            i += 16;
            sisaPanjang -= 16;
        }
        if (sisaPanjang > 0) {
            System.arraycopy(data, i, sisa, 0, sisaPanjang);
            posisiSisa = sisaPanjang;
            adaSisa = true;
        }
        return tertulis;
    }

    /**
     * Selesaikan ekor tertahan ke {@code keluar} lalu hitung
     * tag 32 byte ke {@code tagKeluar}. Mengembalikan jumlah
     * byte plaintext ekor; pemanggil memeriksanya sebelum
     * melepas plaintext itu.
     */
    int selesaikan(byte[] keluar, byte[] tagKeluar) {
        int tertahan = 0;
        if (adaSisa) {
            byte[] bantalan = new byte[16];
            System.arraycopy(sisa, 0, bantalan, 0, posisiSisa);
            byte[] polos = blokPolos(bantalan, 0);
            System.arraycopy(polos, 0, keluar, 0, posisiSisa);
            tertahan = posisiSisa;
            // Plaintext blok sebagian diserap berbantalan nol.
            java.util.Arrays.fill(polos, posisiSisa, 16,
                    (byte) 0);
            serap(polos);
            adaSisa = false;
            posisiSisa = 0;
        }
        byte[] t = new byte[16];
        tulisU64le(t, 0, panjangAad << 3);
        tulisU64le(t, 8, panjangPesan << 3);
        for (int i = 0; i < 16; i++) t[i] ^= keadaan[3][i];
        for (int i = 0; i < 7; i++) serap(t);
        for (int i = 0; i < 16; i++) {
            tagKeluar[i] = (byte) (keadaan[0][i]
                    ^ keadaan[1][i] ^ keadaan[2][i]);
            tagKeluar[16 + i] = (byte) (keadaan[3][i]
                    ^ keadaan[4][i] ^ keadaan[5][i]);
        }
        return tertahan;
    }

    /** Plaintext satu blok: ciphertext XOR aliran kunci. */
    private byte[] blokPolos(byte[] data, int awal) {
        byte[] hasil = new byte[16];
        for (int i = 0; i < 16; i++)
            hasil[i] = (byte) (data[awal + i] ^ keadaan[1][i]
                    ^ keadaan[4][i] ^ keadaan[5][i]
                    ^ (keadaan[2][i] & keadaan[3][i]));
        return hasil;
    }

    /** Pembaruan keadaan AEGIS dengan satu blok pesan. */
    private void serap(byte[] blok) {
        byte[] lama5 = keadaan[5].clone();
        for (int i = 5; i >= 1; i--)
            keadaan[i] = rondeAes(keadaan[i - 1], keadaan[i]);
        keadaan[0] = rondeAes(lama5, keadaan[0]);
        for (int i = 0; i < 16; i++) keadaan[0][i] ^= blok[i];
    }

    /** Satu ronde AES: SubBytes+ShiftRows+MixColumns XOR rk. */
    private static byte[] rondeAes(byte[] masuk, byte[] rk) {
        byte[] t = new byte[16];
        for (int c = 0; c < 4; c++)
            for (int r = 0; r < 4; r++)
                t[r + 4 * c] = SBOX[masuk[r + 4 * ((c + r) & 3)]
                        & 0xFF];
        byte[] hasil = new byte[16];
        for (int c = 0; c < 4; c++) {
            int a0 = t[4 * c] & 0xFF;
            int a1 = t[4 * c + 1] & 0xFF;
            int a2 = t[4 * c + 2] & 0xFF;
            int a3 = t[4 * c + 3] & 0xFF;
            int x = a0 ^ a1 ^ a2 ^ a3;
            hasil[4 * c] = (byte) (a0 ^ x ^ kaliDua(a0 ^ a1)
                    ^ rk[4 * c]);
            hasil[4 * c + 1] = (byte) (a1 ^ x ^ kaliDua(a1 ^ a2)
                    ^ rk[4 * c + 1]);
            hasil[4 * c + 2] = (byte) (a2 ^ x ^ kaliDua(a2 ^ a3)
                    ^ rk[4 * c + 2]);
            hasil[4 * c + 3] = (byte) (a3 ^ x ^ kaliDua(a3 ^ a0)
                    ^ rk[4 * c + 3]);
        }
        return hasil;
    }

    private static int kaliDua(int x) {
        return ((x << 1) ^ ((x >> 7) * 0x1B)) & 0xFF;
    }

    /** S-box AES dihitung: invers GF(2^8) lalu transformasi afin. */
    private static byte[] buatSbox() {
        byte[] sbox = new byte[256];
        for (int i = 0; i < 256; i++) {
            int invers = 0;
            if (i != 0) {
                // i^254 dalam GF(2^8) polinomial AES 0x11B.
                int hasil = 1;
                int dasar = i;
                int pangkat = 254;
                while (pangkat > 0) {
                    if ((pangkat & 1) != 0)
                        hasil = kaliGf(hasil, dasar);
                    dasar = kaliGf(dasar, dasar);
                    pangkat >>>= 1;
                }
                invers = hasil;
            }
            int s = invers;
            for (int geser = 1; geser <= 4; geser++)
                s ^= (invers << geser) | (invers >>> (8 - geser));
            sbox[i] = (byte) ((s ^ 0x63) & 0xFF);
        }
        return sbox;
    }

    private static int kaliGf(int a, int b) {
        int hasil = 0;
        while (b != 0) {
            if ((b & 1) != 0) hasil ^= a;
            a = kaliDua(a);
            b >>>= 1;
        }
        return hasil & 0xFF;
    }

    private static void tulisU64le(byte[] b, int awal, long v) {
        for (int i = 0; i < 8; i++) {
            b[awal + i] = (byte) v;
            v >>>= 8;
        }
    }
}
