package com.pla.manajermandiri.mesin;

/**
 * SHA-1 tulisan sendiri untuk penurunan kunci RAR4. Ditulis
 * sendiri (bukan MessageDigest) karena KDF RAR4 perlu membaca
 * ringkasan keadaan di tengah aliran tanpa mengakhirinya
 * (untuk byte IV tiap 16384 putaran), yang tidak diberikan
 * MessageDigest secara portabel.
 *
 * Perilaku lama rar29 (lihat {@link #perbaruiRar29}) juga
 * ditiru di sini, jadi sandi RAR4 lebih dari 28 huruf (raw
 * sandi UTF-16LE + salt 8 byte melewati satu blok 64 byte)
 * menghasilkan kunci yang sama dengan RAR asli; terbukti
 * pada fixture sandi 29, 40, dan 100 huruf yang dibuka
 * rar 7.00 asli dan mesin ini sama-sama (UjiSisaArsip).
 */
final class MesinSha1Rar {
    private final int[] h = {
            0x67452301, 0xEFCDAB89, 0x98BADCFE, 0x10325476, 0xC3D2E1F0};
    private final byte[] buf = new byte[64];
    private int bufIsi;
    private long total;

    private MesinSha1Rar() {
    }

    static MesinSha1Rar baru() {
        return new MesinSha1Rar();
    }

    private MesinSha1Rar salin() {
        MesinSha1Rar s = new MesinSha1Rar();
        System.arraycopy(h, 0, s.h, 0, h.length);
        System.arraycopy(buf, 0, s.buf, 0, buf.length);
        s.bufIsi = bufIsi;
        s.total = total;
        return s;
    }

    /** Umpan data (sumber tidak diubah). */
    void perbarui(byte[] data) {
        proses(data, false);
    }

    /**
     * Umpan raw sandi+salt KDF RAR4 dengan perilaku lama
     * rar29: sumber {@code data} IKUT DIUBAH di tempat.
     * Blok 64 byte pertama yang melengkapi buffer konteks
     * disalin ke buffer itu, jadi sumbernya utuh; tetapi
     * setiap blok penuh berikutnya yang diambil langsung
     * dari {@code data} ditimpa balik sesudah transformasi
     * dengan 16 kata jadwal terakhir transformasi itu
     * (W64..W79), masing-masing ditulis little-endian.
     * Putaran KDF berikutnya karena itu mengumpan raw yang
     * sudah berubah, bukan sandi+salt asli lagi. Inilah
     * sebabnya kunci RAR4 menyimpang dari SHA-1 standar
     * hanya bila raw melewati 64 byte (sandi bersalt lebih
     * dari 28 huruf) dan penyelarasan buffer pada suatu
     * putaran membuat blok langsung itu terjadi; raw
     * 64 byte atau kurang tidak pernah punya blok langsung,
     * jadi tidak pernah berubah.
     */
    void perbaruiRar29(byte[] data) {
        proses(data, true);
    }

    private void proses(byte[] data, boolean rar29) {
        int j = bufIsi;
        total += data.length;
        int i;
        if (j + data.length > 63) {
            i = 64 - j;
            System.arraycopy(data, 0, buf, j, i);
            transformasi(buf, 0);
            for (; i + 63 < data.length; i += 64) {
                int[] w = transformasi(data, i);
                if (rar29) {
                    for (int k = 0; k < 16; k++) {
                        int kata = w[64 + k];
                        int p = i + k * 4;
                        data[p] = (byte) kata;
                        data[p + 1] = (byte) (kata >>> 8);
                        data[p + 2] = (byte) (kata >>> 16);
                        data[p + 3] = (byte) (kata >>> 24);
                    }
                }
            }
            j = 0;
        } else {
            i = 0;
        }
        if (data.length > i) {
            System.arraycopy(data, i, buf, j, data.length - i);
            bufIsi = j + data.length - i;
        } else {
            bufIsi = 0;
        }
    }

    /** Ringkasan 20 byte keadaan sekarang; aliran bisa diteruskan. */
    byte[] ringkasan() {
        MesinSha1Rar s = salin();
        long bit = s.total * 8;
        s.perbarui(new byte[]{(byte) 0x80});
        while (s.bufIsi != 56) s.perbarui(new byte[]{0});
        byte[] panjang = new byte[8];
        for (int i = 7; i >= 0; i--) {
            panjang[i] = (byte) bit;
            bit >>>= 8;
        }
        // Tempel panjang langsung ke buffer (tanpa menghitung total).
        System.arraycopy(panjang, 0, s.buf, 56, 8);
        s.transformasi(s.buf, 0);
        byte[] hasil = new byte[20];
        for (int i = 0; i < 5; i++) {
            hasil[i * 4] = (byte) (s.h[i] >>> 24);
            hasil[i * 4 + 1] = (byte) (s.h[i] >>> 16);
            hasil[i * 4 + 2] = (byte) (s.h[i] >>> 8);
            hasil[i * 4 + 3] = (byte) s.h[i];
        }
        return hasil;
    }

    /** Transformasi satu blok; mengembalikan 80 kata jadwalnya. */
    private int[] transformasi(byte[] blok, int off) {
        int[] w = new int[80];
        for (int i = 0; i < 16; i++) {
            int p = off + i * 4;
            w[i] = ((blok[p] & 0xFF) << 24) | ((blok[p + 1] & 0xFF) << 16)
                    | ((blok[p + 2] & 0xFF) << 8) | (blok[p + 3] & 0xFF);
        }
        for (int i = 16; i < 80; i++) {
            int x = w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16];
            w[i] = (x << 1) | (x >>> 31);
        }
        int a = h[0], b = h[1], c = h[2], d = h[3], e = h[4];
        for (int i = 0; i < 80; i++) {
            int f, k;
            if (i < 20) {
                f = (b & c) | (~b & d);
                k = 0x5A827999;
            } else if (i < 40) {
                f = b ^ c ^ d;
                k = 0x6ED9EBA1;
            } else if (i < 60) {
                f = (b & c) | (b & d) | (c & d);
                k = 0x8F1BBCDC;
            } else {
                f = b ^ c ^ d;
                k = 0xCA62C1D6;
            }
            int tmp = ((a << 5) | (a >>> 27)) + f + e + k + w[i];
            e = d;
            d = c;
            c = (b << 30) | (b >>> 2);
            b = a;
            a = tmp;
        }
        h[0] += a;
        h[1] += b;
        h[2] += c;
        h[3] += d;
        h[4] += e;
        return w;
    }
}
