package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Kamus statis Brotli lengkap (RFC 7932 pasal 8, Lampiran A dan B):
 * 122.784 byte kata kamus dan 121 transformasi kata.
 *
 * Data kata disimpan terkompresi: urutan byte kamus dibalik lalu
 * dikompresi Brotli kualitas 9 (54.109 byte) dan dikodekan basis-92
 * dalam DataKamusBrotli1/2 (67.640 karakter). Aliran itu terbukti
 * tidak memakai rujukan kamus (dekoder kita menolak rujukan kamus
 * dalam mode bootstrap), sehingga dekoder Brotli kita sendiri dapat
 * membongkarnya tanpa kamus, lalu urutannya dibalik lagi. Tidak ada
 * pustaka orang lain yang dipakai.
 */
final class KamusBrotli {
    static final int UKURAN_KAMUS = 122784;
    private static final int UKURAN_TERKOMPRESI = 54109;
    // Jumlah bit indeks kata per panjang kata 0..24 (NDBITS).
    private static final int[] BIT_INDEKS = {
            0, 0, 0, 0, 10, 10, 11, 11, 10, 10, 10, 10, 10,
            9, 9, 8, 7, 7, 8, 7, 7, 6, 6, 5, 5};
    private static final int[] OFFSET_KATA = new int[25];

    static {
        int offset = 0;
        for (int panjang = 0; panjang < 25; panjang++) {
            OFFSET_KATA[panjang] = offset;
            if (panjang >= 4)
                offset += panjang * (1 << BIT_INDEKS[panjang]);
        }
    }

    private static volatile byte[] kamus;

    private KamusBrotli() {
    }

    private static byte[] kamus() throws IOException {
        byte[] hasil = kamus;
        if (hasil == null) {
            synchronized (KamusBrotli.class) {
                hasil = kamus;
                if (hasil == null) {
                    hasil = bongkar();
                    kamus = hasil;
                }
            }
        }
        return hasil;
    }

    private static byte[] bongkar() throws IOException {
        byte[] terkompresi = dekodeBasis92();
        ByteArrayOutputStream keluar = new ByteArrayOutputStream(UKURAN_KAMUS);
        // Bootstrap: dekode tanpa kamus; aliran ini tidak boleh
        // mengandung rujukan kamus (diperiksa Dekoder).
        DekoderBrotli.dekode(new ByteArrayInputStream(terkompresi),
                terkompresi.length, UKURAN_KAMUS, keluar, false);
        byte[] hasil = keluar.toByteArray();
        if (hasil.length != UKURAN_KAMUS)
            throw new IOException("Kamus Brotli bawaan rusak.");
        for (int i = 0, j = hasil.length - 1; i < j; i++, j--) {
            byte tukar = hasil[i];
            hasil[i] = hasil[j];
            hasil[j] = tukar;
        }
        return hasil;
    }

    private static byte[] dekodeBasis92() {
        StringBuilder sb = new StringBuilder(67640);
        for (String s : DataKamusBrotli1.DATA) sb.append(s);
        for (String s : DataKamusBrotli2.DATA) sb.append(s);
        byte[] hasil = new byte[UKURAN_TERKOMPRESI];
        int pos = 0;
        for (int i = 0; i + 5 <= sb.length() && pos < hasil.length; i += 5) {
            long nilai = 0;
            for (int j = 0; j < 5; j++) {
                char c = sb.charAt(i + j);
                int digit = c - 33;
                if (c > '"') digit--; // '"' dilewati dalam alfabet
                if (c > '\\') digit--; // '\\' dilewati dalam alfabet
                nilai = nilai * 92 + digit;
            }
            for (int j = 3; j >= 0 && pos + j < hasil.length; j--)
                hasil[pos + j] = (byte) (nilai >>> (8 * (3 - j)));
            pos += 4;
        }
        return hasil;
    }

    /**
     * Kata kamus untuk panjang salin dan id kata. Hasil ditulis ke
     * tujuan mulai pos; mengembalikan jumlah byte hasil transformasi.
     */
    static int kata(int panjang, int idKata, byte[] tujuan, int pos)
            throws IOException {
        if (panjang < 4 || panjang > 24)
            throw new IOException("Panjang kata kamus Brotli tidak sah.");
        int indeks = idKata & ((1 << BIT_INDEKS[panjang]) - 1);
        int idTransformasi = idKata >> BIT_INDEKS[panjang];
        if (idTransformasi > 120)
            throw new IOException("Transformasi kamus Brotli tidak sah.");
        byte[] kamus = kamus();
        int awalKata = OFFSET_KATA[panjang] + indeks * panjang;
        byte[] kata = new byte[panjang];
        System.arraycopy(kamus, awalKata, kata, 0, panjang);
        return terapkan(idTransformasi, kata, tujuan, pos);
    }

    private static int terapkan(int id, byte[] kata, byte[] tujuan, int pos) {
        int n = pos;
        String awalan = AWALAN[id];
        for (int i = 0; i < awalan.length(); i++)
            tujuan[n++] = (byte) awalan.charAt(i);
        int jenis = JENIS[id];
        int dari = 0;
        int sampai = kata.length;
        if (jenis == 1) { // FermentFirst
            ferment(kata, 0);
        } else if (jenis == 2) { // FermentAll
            int i = 0;
            while (i < kata.length) i += ferment(kata, i);
        } else if (jenis >= 3 && jenis <= 11) { // OmitFirst1..9
            dari = Math.min(kata.length, jenis - 2);
        } else if (jenis >= 12) { // OmitLast1..9
            sampai = Math.max(0, kata.length - (jenis - 11));
        }
        for (int i = dari; i < sampai; i++) tujuan[n++] = kata[i];
        String akhiran = AKHIRAN[id];
        for (int i = 0; i < akhiran.length(); i++)
            tujuan[n++] = (byte) akhiran.charAt(i);
        return n - pos;
    }

    private static int ferment(byte[] kata, int pos) {
        int b = kata[pos] & 0xFF;
        if (b < 192) {
            if (b >= 97 && b <= 122) kata[pos] ^= 32;
            return 1;
        } else if (b < 224) {
            if (pos + 1 < kata.length) kata[pos + 1] ^= 32;
            return 2;
        } else {
            if (pos + 2 < kata.length) kata[pos + 2] ^= 5;
            return 3;
        }
    }

    private static final String[] AWALAN = {
            "", "", " ", "", "", "",
            " ", "s ", "", "", "", "",
            "", ", ", "", " ", "", "",
            "e ", "", "", "", "", "",
            "", "", "", "", "", "",
            " ", "", ".", " ", "", "",
            "", "", "", "", "", " the ",
            "", "", "", "", "", "",
            "", "", "", "", " ", "",
            "", "", "", "", "", "",
            "", "", " the ", "", "", " ",
            "", ".", "", "", "", " ",
            ".com/", " the ", "", "", "", ".",
            "", "", "", " ", "", " ",
            "", " ", "", "", "", " ",
            "", " ", "", "", "", "",
            " ", "", " ", "", "", "",
            "\u00c2\u00a0", " ", "", "", "", "",
            "", " ", " ", " ", "", "",
            "", " ", "", " ", "", " ",
            " ",
    };
    private static final String[] AKHIRAN = {
            "", " ", " ", "", " ", " the ",
            "", " ", " of ", "", " and ", "",
            "", " ", ", ", " ", " in ", " to ",
            " ", "\"", ".", "\">", "\n", "",
            "]", " for ", "", "", " a ", " that ",
            "", ". ", "", ", ", "", " with ",
            "'", " from ", " by ", "", "", "",
            "", ". The ", "", " on ", " as ", " is ",
            "", "ing ", "\n\t", ":", ". ", "ed ",
            "", "", "", "(", ", ", "",
            " at ", "ly ", " of ", "", "", ", ",
            "\"", "(", " ", "\">", "=\"", ".",
            "", " of the ", "'", ". This ", ",", " ",
            "(", ".", " not ", "=\"", "er ", " ",
            "al ", "", "='", "\"", ". ", "(",
            "ful ", ". ", "ive ", "less ", "'", "est ",
            ".", "\">", "='", ",", "ize ", ".",
            "", ",", "=\"", "=\"", "ous ", ", ",
            "='", ",", "=\"", ", ", ",", "(",
            ". ", ".", "='", ". ", "=\"", "='",
            "='",
    };
    private static final byte[] JENIS = {
            0,0,0,3,1,0,0,0,0,1,0,4,12,0,0,1,0,0,0,0,
            0,0,0,14,0,0,5,13,0,0,1,0,0,0,6,0,0,0,0,7,
            8,0,15,0,2,0,0,0,18,12,0,0,0,0,11,9,17,0,1,19,
            0,0,0,16,20,1,1,0,2,1,0,0,0,0,1,0,0,0,1,1,
            0,0,0,2,0,2,0,2,1,0,0,1,0,0,2,0,1,2,0,1,
            0,2,0,0,1,2,0,2,1,1,2,2,2,2,2,2,2,2,1,2,
            1,
    };
}
