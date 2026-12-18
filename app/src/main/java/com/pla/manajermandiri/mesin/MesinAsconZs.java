package com.pla.manajermandiri.mesin;

/**
 * Ascon-128a bentuk 7-Zip ZS tulisan sendiri dari nol, untuk
 * lapisan autentikasi cascade AES+XChaCha20+Ascon (id
 * 06 F1 07 05). Keadaan lima kata 64 bit dimuat little-endian
 * persis enkoder ZS: IV 0x00001000808C0001, kunci dan nonce
 * 16 byte sebagai kata little-endian, bantalan byte 0x01
 * sesudah data, pemisah domain bit tertinggi kata terakhir,
 * permutasi 12 ronde di awal/akhir dan 8 ronde antar blok
 * laju 16 byte. Dekripsi di tempat: ciphertext diganti
 * plaintext-nya (hasil lapisan AES+XChaCha20), tag 16 byte
 * diperiksa di akhir oleh pemanggil.
 */
final class MesinAsconZs {
    private final long[] keadaan = new long[5];
    private final long kunciRendah;
    private final long kunciTinggi;
    private final byte[] sisa = new byte[16];
    private int posisiSisa;
    private boolean selesai;

    MesinAsconZs(byte[] kunci, byte[] nonce, byte[] aad) {
        kunciRendah = le64(kunci, 0);
        kunciTinggi = le64(kunci, 8);
        keadaan[0] = 0x00001000808C0001L;
        keadaan[1] = kunciRendah;
        keadaan[2] = kunciTinggi;
        keadaan[3] = le64(nonce, 0);
        keadaan[4] = le64(nonce, 8);
        permutasi(12);
        keadaan[3] ^= kunciRendah;
        keadaan[4] ^= kunciTinggi;
        if (aad.length > 0) {
            int awal = 0;
            while (aad.length - awal >= 16) {
                keadaan[0] ^= le64(aad, awal);
                keadaan[1] ^= le64(aad, awal + 8);
                permutasi(8);
                awal += 16;
            }
            int sisaAad = aad.length - awal;
            if (sisaAad >= 8) {
                keadaan[0] ^= le64(aad, awal);
                keadaan[1] ^= 1L << ((sisaAad - 8) * 8);
                if (sisaAad > 8)
                    keadaan[1] ^= leSebagian(aad, awal + 8,
                            sisaAad - 8);
            } else {
                keadaan[0] ^= 1L << (sisaAad * 8);
                if (sisaAad > 0)
                    keadaan[0] ^= leSebagian(aad, awal, sisaAad);
            }
            permutasi(8);
        }
        keadaan[4] ^= 0x80L << 56;
    }

    /** Dekripsi potongan ciphertext di tempat. */
    void dekripsi(byte[] data, int awal, int panjang) {
        int i = awal;
        int sisaPanjang = panjang;
        if (posisiSisa > 0) {
            int ambil = Math.min(16 - posisiSisa, sisaPanjang);
            for (int j = 0; j < ambil; j++) {
                byte cipher = data[i + j];
                data[i + j] = (byte) (sisa[posisiSisa + j]
                        ^ cipher);
                sisa[posisiSisa + j] = cipher;
            }
            // Keadaan laju menjadi ciphertext blok ini.
            tulisLe64(keadaan, 0, sisa, 0);
            tulisLe64(keadaan, 1, sisa, 8);
            posisiSisa += ambil;
            i += ambil;
            sisaPanjang -= ambil;
            if (posisiSisa == 16) {
                permutasi(8);
                posisiSisa = 0;
            }
        }
        while (sisaPanjang >= 16) {
            long c0 = le64(data, i);
            long c1 = le64(data, i + 8);
            tulisLe64(data, i, keadaan[0] ^ c0);
            tulisLe64(data, i + 8, keadaan[1] ^ c1);
            keadaan[0] = c0;
            keadaan[1] = c1;
            permutasi(8);
            i += 16;
            sisaPanjang -= 16;
        }
        if (sisaPanjang > 0) {
            tulisLe64(sisa, 0, keadaan[0]);
            tulisLe64(sisa, 8, keadaan[1]);
            for (int j = 0; j < sisaPanjang; j++) {
                byte cipher = data[i + j];
                data[i + j] = (byte) (sisa[j] ^ cipher);
                sisa[j] = cipher;
            }
            tulisLe64(keadaan, 0, sisa, 0);
            tulisLe64(keadaan, 1, sisa, 8);
            posisiSisa = sisaPanjang;
        }
    }

    /** Tag 16 byte sesudah semua ciphertext didekripsi. */
    byte[] tag() {
        if (!selesai) {
            selesai = true;
            if (posisiSisa > 0 && posisiSisa < 16) {
                if (posisiSisa < 8)
                    keadaan[0] ^= 1L << (posisiSisa * 8);
                else
                    keadaan[1] ^= 1L << ((posisiSisa - 8) * 8);
            } else {
                keadaan[0] ^= 1L;
            }
            keadaan[2] ^= kunciRendah;
            keadaan[3] ^= kunciTinggi;
            permutasi(12);
            keadaan[3] ^= kunciRendah;
            keadaan[4] ^= kunciTinggi;
        }
        byte[] hasil = new byte[16];
        tulisLe64(hasil, 0, keadaan[3]);
        tulisLe64(hasil, 8, keadaan[4]);
        return hasil;
    }

    private void permutasi(int ronde) {
        int[] konstanta = {0xF0, 0xE1, 0xD2, 0xC3, 0xB4, 0xA5,
                0x96, 0x87, 0x78, 0x69, 0x5A, 0x4B};
        for (int r = 12 - ronde; r < 12; r++) {
            long x0 = keadaan[0];
            long x1 = keadaan[1];
            long x2 = keadaan[2] ^ konstanta[r];
            long x3 = keadaan[3];
            long x4 = keadaan[4];
            x0 ^= x4;
            x4 ^= x3;
            x2 ^= x1;
            long t0 = x0 ^ (~x1 & x2);
            long t2 = x2 ^ (~x3 & x4);
            long t4 = x4 ^ (~x0 & x1);
            long t1 = x1 ^ (~x2 & x3);
            long t3 = x3 ^ (~x4 & x0);
            t1 ^= t0;
            t3 ^= t2;
            t0 ^= t4;
            t2 = ~t2;
            keadaan[0] = t0 ^ putar(t0, 19) ^ putar(t0, 28);
            keadaan[1] = t1 ^ putar(t1, 61) ^ putar(t1, 39);
            keadaan[2] = t2 ^ putar(t2, 1) ^ putar(t2, 6);
            keadaan[3] = t3 ^ putar(t3, 10) ^ putar(t3, 17);
            keadaan[4] = t4 ^ putar(t4, 7) ^ putar(t4, 41);
        }
    }

    private static long putar(long x, int r) {
        return (x >>> r) | (x << (64 - r));
    }

    static long le64(byte[] b, int awal) {
        long nilai = 0;
        for (int i = 7; i >= 0; i--)
            nilai = (nilai << 8) | (b[awal + i] & 0xFFL);
        return nilai;
    }

    private static long leSebagian(byte[] b, int awal,
            int panjang) {
        long nilai = 0;
        for (int i = panjang - 1; i >= 0; i--)
            nilai = (nilai << 8) | (b[awal + i] & 0xFFL);
        return nilai;
    }

    private static void tulisLe64(byte[] b, int awal, long nilai) {
        for (int i = 0; i < 8; i++) {
            b[awal + i] = (byte) nilai;
            nilai >>>= 8;
        }
    }

    private static void tulisLe64(long[] kata, int indeks,
            byte[] b, int awal) {
        kata[indeks] = le64(b, awal);
    }
}
