package com.pla.manajermandiri.mesin;

/**
 * BLAKE2sp tulisan sendiri dari nol (RFC 7693 bagian pohon
 * BLAKE2s paralel): delapan daun BLAKE2s (fanout 8, kedalaman
 * 2, panjang dalam 32) menerima blok 64 byte bergiliran,
 * daun terakhir ditandai simpul terakhir, lalu akar
 * (node_offset 0, kedalaman simpul 1) menghash gabungan
 * delapan digest daun. Dipakai HKDF-BLAKE2sp penurunan kunci
 * cascade 7-Zip ZS; nol pustaka orang lain. Masukan di sini
 * selalu pendek (kunci/info HKDF), jadi API-nya sekali jalan
 * atas gabungan potongan byte.
 */
final class MesinBlake2sp {
    private MesinBlake2sp() {}

    private static final int[] IV = {
            0x6A09E667, 0xBB67AE85, 0x3C6EF372, 0xA54FF53A,
            0x510E527F, 0x9B05688C, 0x1F83D9AB, 0x5BE0CD19};
    private static final int[][] SIGMA = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15},
            {14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3},
            {11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4},
            {7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8},
            {9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13},
            {2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9},
            {12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11},
            {13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10},
            {6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5},
            {10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0}};

    /** Digest BLAKE2sp 32 byte dari gabungan potongan masukan. */
    static byte[] hash(byte[]... potongan) {
        int total = 0;
        for (byte[] p : potongan) total += p.length;
        byte[] data = new byte[total];
        int pos = 0;
        for (byte[] p : potongan) {
            System.arraycopy(p, 0, data, pos, p.length);
            pos += p.length;
        }
        byte[] gabunganDaun = new byte[8 * 32];
        for (int daun = 0; daun < 8; daun++) {
            // Blok 64 byte nomor daun, daun+8, daun+16, ...
            int jumlahBlok = 0;
            for (int awal = daun * 64; awal < total; awal += 512)
                jumlahBlok++;
            byte[] isiDaun = new byte[jumlahBlok * 64];
            int panjangDaun = 0;
            for (int awal = daun * 64; awal < total; awal += 512) {
                int ambil = Math.min(64, total - awal);
                System.arraycopy(data, awal, isiDaun,
                        panjangDaun, ambil);
                panjangDaun += ambil;
            }
            byte[] digest = blake2sPohon(isiDaun, panjangDaun,
                    daun, 0, daun == 7);
            System.arraycopy(digest, 0, gabunganDaun, daun * 32,
                    32);
        }
        return blake2sPohon(gabunganDaun, gabunganDaun.length,
                0, 1, true);
    }

    /**
     * Satu BLAKE2s parameter pohon BLAKE2sp: digest 32,
     * fanout 8, kedalaman 2, panjang daun 0, node_offset dan
     * node_depth sesuai argumen, panjang dalam 32.
     */
    private static byte[] blake2sPohon(byte[] data, int panjang,
            int nodeOffset, int nodeDepth, boolean simpulTerakhir) {
        int[] h = IV.clone();
        h[0] ^= 32 | (8 << 16) | (2 << 24);
        h[2] ^= nodeOffset;
        h[3] ^= (nodeDepth << 16) | (32 << 24);
        int awal = 0;
        long terkompresi = 0;
        while (true) {
            int sisa = panjang - awal;
            boolean terakhir = sisa <= 64;
            int ambil = terakhir ? sisa : 64;
            byte[] blok = new byte[64];
            System.arraycopy(data, awal, blok, 0, ambil);
            terkompresi += ambil;
            kompres(h, blok, terkompresi, terakhir,
                    terakhir && simpulTerakhir);
            if (terakhir) break;
            awal += 64;
        }
        byte[] hasil = new byte[32];
        for (int i = 0; i < 8; i++)
            for (int j = 0; j < 4; j++)
                hasil[i * 4 + j] = (byte) (h[i] >>> (8 * j));
        return hasil;
    }

    private static void kompres(int[] h, byte[] blok, long t,
            boolean terakhir, boolean simpulTerakhir) {
        int[] m = new int[16];
        for (int i = 0; i < 16; i++)
            m[i] = (blok[i * 4] & 0xFF)
                    | ((blok[i * 4 + 1] & 0xFF) << 8)
                    | ((blok[i * 4 + 2] & 0xFF) << 16)
                    | (blok[i * 4 + 3] << 24);
        int[] v = new int[16];
        System.arraycopy(h, 0, v, 0, 8);
        System.arraycopy(IV, 0, v, 8, 8);
        v[12] ^= (int) t;
        v[13] ^= (int) (t >>> 32);
        if (terakhir) v[14] = ~v[14];
        if (simpulTerakhir) v[15] = ~v[15];
        for (int ronde = 0; ronde < 10; ronde++) {
            int[] s = SIGMA[ronde];
            campur(v, 0, 4, 8, 12, m[s[0]], m[s[1]]);
            campur(v, 1, 5, 9, 13, m[s[2]], m[s[3]]);
            campur(v, 2, 6, 10, 14, m[s[4]], m[s[5]]);
            campur(v, 3, 7, 11, 15, m[s[6]], m[s[7]]);
            campur(v, 0, 5, 10, 15, m[s[8]], m[s[9]]);
            campur(v, 1, 6, 11, 12, m[s[10]], m[s[11]]);
            campur(v, 2, 7, 8, 13, m[s[12]], m[s[13]]);
            campur(v, 3, 4, 9, 14, m[s[14]], m[s[15]]);
        }
        for (int i = 0; i < 8; i++) h[i] ^= v[i] ^ v[i + 8];
    }

    private static void campur(int[] v, int a, int b, int c,
            int d, int x, int y) {
        v[a] = v[a] + v[b] + x;
        v[d] = putar(v[d] ^ v[a], 16);
        v[c] = v[c] + v[d];
        v[b] = putar(v[b] ^ v[c], 12);
        v[a] = v[a] + v[b] + y;
        v[d] = putar(v[d] ^ v[a], 8);
        v[c] = v[c] + v[d];
        v[b] = putar(v[b] ^ v[c], 7);
    }

    private static int putar(int x, int r) {
        return (x >>> r) | (x << (32 - r));
    }
}
