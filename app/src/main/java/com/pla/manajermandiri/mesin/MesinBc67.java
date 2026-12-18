package com.pla.manajermandiri.mesin;

/**
 * Dekoder DDS BC6H (HDR float) dan BC7 (RGBA) tulisan sendiri
 * mengikuti spesifikasi format BPTC: semua mode, partisi
 * 1/2/3 subset, p-bit bersama/per-endpoint, rotasi kanal,
 * indeks ganda, endpoint delta tertransformasi BC6H.
 * Nilai HDR BC6H dijepit ke 0..1 untuk gambar 8-bit.
 */
final class MesinBc67 {
    private MesinBc67() {}

    private static final int[][] BOBOT = {
        {}, {},
        {0, 21, 43, 64},
        {0, 9, 18, 27, 37, 46, 55, 64},
        {0, 4, 9, 13, 17, 21, 26, 30, 34, 38, 43, 47, 51, 55, 60, 64},
    };

    /** Pembaca bit LSB-dulu dalam satu blok 16 byte. */
    private static final class Bit {
        private final byte[] d;
        private final int mulai;
        int posisi;
        Bit(byte[] d, int mulai) { this.d = d; this.mulai = mulai; }
        int baca(int bit) {
            int v = 0;
            for (int k = 0; k < bit; k++) {
                int p = posisi + k;
                int byteIdx = mulai + p / 8;
                int b = byteIdx < d.length
                        ? (d[byteIdx] >> (p % 8)) & 1 : 0;
                v |= b << k;
            }
            posisi += bit;
            return v;
        }
    }

    private static int interpolasi(int e0, int e1, int bobot) {
        return ((64 - bobot) * e0 + bobot * e1 + 32) >> 6;
    }

    private static int[] bacaIndeks(Bit bit, int bitIndeks,
            int[] anchor) {
        int[] indeks = new int[16];
        for (int i = 0; i < 16; i++) {
            boolean jangkar = i == 0;
            for (int a : anchor) if (i == a) jangkar = true;
            indeks[i] = bit.baca(jangkar ? bitIndeks - 1 : bitIndeks);
        }
        return indeks;
    }

    private static int[] anchorUntuk(int subset, int partisi) {
        if (subset == 2)
            return new int[]{MesinBc67Tabel.ANCHOR2[partisi]};
        if (subset == 3)
            return new int[]{MesinBc67Tabel.ANCHOR3A[partisi],
                    MesinBc67Tabel.ANCHOR3B[partisi]};
        return new int[0];
    }

    private static int subsetPiksel(int subset, int partisi, int i) {
        if (subset == 1) return 0;
        String baris = subset == 2
                ? MesinBc67Tabel.PARTISI2[partisi]
                : MesinBc67Tabel.PARTISI3[partisi];
        return baris.charAt(i) - '0';
    }

    private static void taruhBlok(MesinGambarFormat.Gambar g,
            int bx, int by, int[] piksel) {
        for (int i = 0; i < 16; i++) {
            int x = bx + i % 4, y = by + i / 4;
            if (x < g.lebar && y < g.tinggi)
                g.argb[y * g.lebar + x] = piksel[i];
        }
    }

    // ===== BC7 =====

    // Mode: subset, bitPartisi, bitRotasi, bitPilihIndeks,
    // bitWarna, bitAlfa, pPerEndpoint, pBersama, bitIndeks,
    // bitIndeks2.
    private static final int[][] MODE_BC7 = {
        {3, 4, 0, 0, 4, 0, 1, 0, 3, 0},
        {2, 6, 0, 0, 6, 0, 0, 1, 3, 0},
        {3, 6, 0, 0, 5, 0, 0, 0, 2, 0},
        {2, 6, 0, 0, 7, 0, 1, 0, 2, 0},
        {1, 0, 2, 1, 5, 6, 0, 0, 2, 3},
        {1, 0, 2, 0, 7, 8, 0, 0, 2, 2},
        {1, 0, 0, 0, 7, 7, 1, 0, 4, 0},
        {2, 6, 0, 0, 5, 5, 1, 0, 2, 0},
    };

    static void dekodeBc7(byte[] d, int mulai,
            MesinGambarFormat.Gambar g) {
        int blokX = (g.lebar + 3) / 4;
        for (int by = 0; by < g.tinggi; by += 4)
            for (int bx = 0; bx < g.lebar; bx += 4)
                taruhBlok(g, bx, by, blokBc7(d,
                        mulai + ((by / 4) * blokX + bx / 4) * 16));
    }

    private static int[] blokBc7(byte[] d, int o) {
        int[] hasil = new int[16];
        if (o + 16 > d.length) return hasil;
        int byte0 = d[o] & 0xFF;
        if (byte0 == 0) return hasil; // mode cadangan: hitam jernih
        int mode = Integer.numberOfTrailingZeros(byte0);
        int[] m = MODE_BC7[mode];
        int subset = m[0];
        Bit bit = new Bit(d, o);
        bit.baca(mode + 1);
        int partisi = m[1] > 0 ? bit.baca(m[1]) : 0;
        int rotasi = m[2] > 0 ? bit.baca(m[2]) : 0;
        int pilihIndeks = m[3] > 0 ? bit.baca(m[3]) : 0;
        int jumlahEndpoint = subset * 2;
        // Endpoint: kanal mayor, lalu subset, lalu endpoint.
        int[][] mentah = new int[jumlahEndpoint][4];
        for (int kanal = 0; kanal < 3; kanal++)
            for (int e = 0; e < jumlahEndpoint; e++)
                mentah[e][kanal] = bit.baca(m[4]);
        for (int e = 0; e < jumlahEndpoint; e++)
            mentah[e][3] = m[5] > 0 ? bit.baca(m[5]) : 0;
        int[] pBit = new int[jumlahEndpoint];
        if (m[6] > 0) {
            for (int e = 0; e < jumlahEndpoint; e++)
                pBit[e] = bit.baca(1);
        } else if (m[7] > 0) {
            for (int s = 0; s < subset; s++) {
                int p = bit.baca(1);
                pBit[s * 2] = p;
                pBit[s * 2 + 1] = p;
            }
        }
        int[][] endpoint = new int[jumlahEndpoint][4];
        for (int e = 0; e < jumlahEndpoint; e++) {
            for (int kanal = 0; kanal < 3; kanal++)
                endpoint[e][kanal] = unkuantisasiBc7(mentah[e][kanal],
                        m[4], pBit[e], m[6] > 0 || m[7] > 0);
            endpoint[e][3] = m[5] > 0
                    ? unkuantisasiBc7(mentah[e][3], m[5], pBit[e],
                            m[6] > 0)
                    : 255;
        }
        int[] anchor = anchorUntuk(subset, partisi);
        int[] indeks = bacaIndeks(bit, m[8], anchor);
        int[] indeks2 = m[9] > 0 ? bacaIndeks(bit, m[9], anchor)
                : null;
        for (int i = 0; i < 16; i++) {
            int s = subsetPiksel(subset, partisi, i);
            int[] e0 = endpoint[s * 2], e1 = endpoint[s * 2 + 1];
            int indeksWarna = indeks[i], bitWarna = m[8];
            int indeksAlfa = indeks[i], bitAlfa = m[8];
            if (indeks2 != null) {
                if (pilihIndeks == 1) {
                    indeksWarna = indeks2[i]; bitWarna = m[9];
                } else {
                    indeksAlfa = indeks2[i]; bitAlfa = m[9];
                }
            }
            int bobotWarna = BOBOT[bitWarna][indeksWarna];
            int bobotAlfa = BOBOT[bitAlfa][indeksAlfa];
            int[] c = new int[4];
            for (int kanal = 0; kanal < 3; kanal++)
                c[kanal] = interpolasi(e0[kanal], e1[kanal],
                        bobotWarna);
            c[3] = interpolasi(e0[3], e1[3], bobotAlfa);
            if (rotasi > 0) {
                int tukar = c[3];
                c[3] = c[rotasi - 1];
                c[rotasi - 1] = tukar;
            }
            hasil[i] = (c[3] << 24) | (c[0] << 16) | (c[1] << 8)
                    | c[2];
        }
        return hasil;
    }

    private static int unkuantisasiBc7(int v, int bit, int pBit,
            boolean adaP) {
        int hasil = v << (8 - bit);
        int terisi = bit;
        if (adaP && bit < 8) {
            if (pBit != 0) hasil |= 1 << (7 - bit);
            terisi = bit + 1;
        }
        while (terisi < 8) {
            hasil |= hasil >> terisi;
            terisi *= 2;
        }
        return hasil & 0xFF;
    }

    // ===== BC6H =====

    // Mode BC6H: nomor mode -> {transformasi, bitPartisi,
    // bitEndpoint, deltaR, deltaG, deltaB}.
    private static final int[][] MODE_BC6H = new int[32][];
    private static final String[] FORMAT_BC6H = new String[32];
    static {
        MODE_BC6H[0] = new int[]{1, 5, 10, 5, 5, 5};
        MODE_BC6H[1] = new int[]{1, 5, 7, 6, 6, 6};
        MODE_BC6H[2] = new int[]{1, 5, 11, 5, 4, 4};
        MODE_BC6H[6] = new int[]{1, 5, 11, 4, 5, 4};
        MODE_BC6H[10] = new int[]{1, 5, 11, 4, 4, 5};
        MODE_BC6H[14] = new int[]{1, 5, 9, 5, 5, 5};
        MODE_BC6H[18] = new int[]{1, 5, 8, 6, 5, 5};
        MODE_BC6H[22] = new int[]{1, 5, 8, 5, 6, 5};
        MODE_BC6H[26] = new int[]{1, 5, 8, 5, 5, 6};
        MODE_BC6H[30] = new int[]{0, 5, 6, 6, 6, 6};
        MODE_BC6H[3] = new int[]{0, 0, 10, 10, 10, 10};
        MODE_BC6H[7] = new int[]{1, 0, 11, 9, 9, 9};
        MODE_BC6H[11] = new int[]{1, 0, 12, 8, 8, 8};
        MODE_BC6H[15] = new int[]{1, 0, 16, 4, 4, 4};
        // Tata letak bit: "r0:9-0,g2:4" = variabel:bitTinggi-rendah.
        FORMAT_BC6H[0] = "m:1-0,g2:4,b2:4,b3:4,r0:9-0,g0:9-0,b0:9-0,"
                + "r1:4-0,g3:4,g2:3-0,g1:4-0,b3:0,g3:3-0,b1:4-0,"
                + "b3:1,b2:3-0,r2:4-0,b3:2,r3:4-0,b3:3";
        FORMAT_BC6H[1] = "m:1-0,g2:5,g3:4,g3:5,r0:6-0,b3:0,b3:1,"
                + "b2:4,g0:6-0,b2:5,b3:2,g2:4,b0:6-0,b3:3,b3:5,"
                + "b3:4,r1:5-0,g2:3-0,g1:5-0,g3:3-0,b1:5-0,b2:3-0,"
                + "r2:5-0,r3:5-0";
        FORMAT_BC6H[2] = "m:4-0,r0:9-0,g0:9-0,b0:9-0,r1:4-0,r0:10,"
                + "g2:3-0,g1:3-0,g0:10,b3:0,g3:3-0,b1:3-0,b0:10,"
                + "b3:1,b2:3-0,r2:4-0,b3:2,r3:4-0,b3:3";
        FORMAT_BC6H[6] = "m:4-0,r0:9-0,g0:9-0,b0:9-0,r1:3-0,r0:10,"
                + "g3:4,g2:3-0,g1:4-0,g0:10,g3:3-0,b1:3-0,b0:10,"
                + "b3:1,b2:3-0,r2:3-0,b3:0,b3:2,r3:3-0,g2:4,b3:3";
        FORMAT_BC6H[10] = "m:4-0,r0:9-0,g0:9-0,b0:9-0,r1:3-0,"
                + "r0:10,b2:4,g2:3-0,g1:3-0,g0:10,b3:0,g3:3-0,"
                + "b1:4-0,b0:10,b2:3-0,r2:3-0,b3:1,b3:2,r3:3-0,"
                + "b3:4,b3:3";
        FORMAT_BC6H[14] = "m:4-0,r0:8-0,b2:4,g0:8-0,g2:4,b0:8-0,"
                + "b3:4,r1:4-0,g3:4,g2:3-0,g1:4-0,b3:0,g3:3-0,"
                + "b1:4-0,b3:1,b2:3-0,r2:4-0,b3:2,r3:4-0,b3:3";
        FORMAT_BC6H[18] = "m:4-0,r0:7-0,g3:4,b2:4,g0:7-0,b3:2,"
                + "g2:4,b0:7-0,b3:3,b3:4,r1:5-0,g2:3-0,g1:4-0,"
                + "b3:0,g3:3-0,b1:4-0,b3:1,b2:3-0,r2:5-0,r3:5-0";
        FORMAT_BC6H[22] = "m:4-0,r0:7-0,b3:0,b2:4,g0:7-0,g2:5,"
                + "g2:4,b0:7-0,g3:5,b3:4,r1:4-0,g3:4,g2:3-0,"
                + "g1:5-0,g3:3-0,b1:4-0,b3:1,b2:3-0,r2:4-0,b3:2,"
                + "r3:4-0,b3:3";
        FORMAT_BC6H[26] = "m:4-0,r0:7-0,b3:1,b2:4,g0:7-0,b2:5,"
                + "g2:4,b0:7-0,b3:5,b3:4,r1:4-0,g3:4,g2:3-0,"
                + "g1:4-0,b3:0,g3:3-0,b1:5-0,b2:3-0,r2:4-0,b3:2,"
                + "r3:4-0,b3:3";
        FORMAT_BC6H[30] = "m:4-0,r0:5-0,g3:4,b3:0,b3:1,b2:4,"
                + "g0:5-0,g2:5,b2:5,b3:2,g2:4,b0:5-0,g3:5,b3:3,"
                + "b3:5,b3:4,r1:5-0,g2:3-0,g1:5-0,g3:3-0,b1:5-0,"
                + "b2:3-0,r2:5-0,r3:5-0";
        FORMAT_BC6H[3] = "m:4-0,r0:9-0,g0:9-0,b0:9-0,r1:9-0,"
                + "g1:9-0,b1:9-0";
        FORMAT_BC6H[7] = "m:4-0,r0:9-0,g0:9-0,b0:9-0,r1:8-0,r0:10,"
                + "g1:8-0,g0:10,b1:8-0,b0:10";
        FORMAT_BC6H[11] = "m:4-0,r0:9-0,g0:9-0,b0:9-0,r1:7-0,"
                + "r0:10-11,g1:7-0,g0:10-11,b1:7-0,b0:10-11";
        FORMAT_BC6H[15] = "m:4-0,r0:9-0,g0:9-0,b0:9-0,r1:3-0,"
                + "r0:10-15,g1:3-0,g0:10-15,b1:3-0,b0:10-15";
    }

    static void dekodeBc6h(byte[] d, int mulai,
            MesinGambarFormat.Gambar g, boolean bertanda) {
        int blokX = (g.lebar + 3) / 4;
        for (int by = 0; by < g.tinggi; by += 4)
            for (int bx = 0; bx < g.lebar; bx += 4)
                taruhBlok(g, bx, by, blokBc6h(d,
                        mulai + ((by / 4) * blokX + bx / 4) * 16,
                        bertanda));
    }

    private static int[] blokBc6h(byte[] d, int o, boolean bertanda) {
        int[] hasil = new int[16];
        java.util.Arrays.fill(hasil, 0xFF000000);
        if (o + 16 > d.length) return hasil;
        int mode = (d[o] & 3) < 2 ? d[o] & 3 : d[o] & 0x1F;
        if (MODE_BC6H[mode] == null) return hasil;
        int[] m = MODE_BC6H[mode];
        boolean transformasi = m[0] == 1;
        int bitPartisi = m[1], bitEndpoint = m[2];
        int subset = bitPartisi > 0 ? 2 : 1;
        int[][] variabel = new int[4][3];
        Bit bit = new Bit(d, o);
        for (String bidang : FORMAT_BC6H[mode].split(",")) {
            String[] bagian = bidang.split(":");
            String nama = bagian[0];
            String[] rentang = bagian[1].split("-");
            int tinggi = Integer.parseInt(rentang[0]);
            int rendahBit = rentang.length > 1
                    ? Integer.parseInt(rentang[1]) : tinggi;
            int jumlah = Math.abs(tinggi - rendahBit) + 1;
            int v = bit.baca(jumlah);
            if (nama.equals("m")) continue;
            int kanal = nama.charAt(0) == 'r' ? 0
                    : nama.charAt(0) == 'g' ? 1 : 2;
            int endpoint = nama.charAt(1) - '0';
            // a>=b: bit blok berurutan ke v[b..a]; a<b terbalik
            // ke v[b..a] menurun.
            for (int k = 0; k < jumlah; k++)
                if (((v >> k) & 1) != 0)
                    variabel[endpoint][kanal] |= 1 << (tinggi >= rendahBit
                            ? rendahBit + k : rendahBit - k);
        }
        int partisi = bitPartisi > 0 ? bit.baca(bitPartisi) : 0;
        int[][] endpoint = new int[subset * 2][3];
        for (int e = 0; e < subset * 2; e++)
            for (int kanal = 0; kanal < 3; kanal++) {
                int v = variabel[e][kanal];
                if (e == 0) {
                    if (bertanda) v = perluasTanda(v, bitEndpoint);
                } else {
                    int bitDelta = m[3 + kanal];
                    if (bertanda || transformasi)
                        v = perluasTanda(v, bitDelta);
                    if (transformasi) {
                        v = (variabel[0][kanal] + v)
                                & ((1 << bitEndpoint) - 1);
                        if (bertanda)
                            v = perluasTanda(v, bitEndpoint);
                    }
                }
                endpoint[e][kanal] = unkuantisasiBc6h(v, bitEndpoint,
                        bertanda);
            }
        int bitIndeks = subset == 2 ? 3 : 4;
        int[] indeks = bacaIndeks(bit, bitIndeks,
                anchorUntuk(subset, partisi));
        for (int i = 0; i < 16; i++) {
            int s = subsetPiksel(subset, partisi, i);
            int bobot = BOBOT[bitIndeks][indeks[i]];
            int[] c = new int[3];
            for (int kanal = 0; kanal < 3; kanal++) {
                int unq = interpolasi(endpoint[s * 2][kanal],
                        endpoint[s * 2 + 1][kanal], bobot);
                c[kanal] = keByteHdr(unq, bertanda);
            }
            hasil[i] = 0xFF000000 | (c[0] << 16) | (c[1] << 8) | c[2];
        }
        return hasil;
    }

    private static int perluasTanda(int v, int bit) {
        int geser = 32 - bit;
        return (v << geser) >> geser;
    }

    private static int unkuantisasiBc6h(int x, int bitEndpoint,
            boolean bertanda) {
        if (!bertanda) {
            if (bitEndpoint >= 15) return x;
            if (x == 0) return 0;
            if (x == (1 << bitEndpoint) - 1) return 0xFFFF;
            return ((x << 15) + 0x4000) >> (bitEndpoint - 1);
        }
        if (bitEndpoint >= 16) return x;
        int tanda = x < 0 ? -1 : 1;
        int a = Math.abs(x);
        int unq;
        if (a == 0) unq = 0;
        else if (a >= (1 << (bitEndpoint - 1)) - 1) unq = 0x7FFF;
        else unq = ((a << 15) + 0x4000) >> (bitEndpoint - 1);
        return tanda * unq;
    }

    /** Nilai terinterpolasi -> half float -> byte terjepit 0..1. */
    private static int keByteHdr(int unq, boolean bertanda) {
        int half;
        if (!bertanda) {
            half = (unq * 31) >> 6;
        } else {
            int tanda = unq < 0 ? 0x8000 : 0;
            half = tanda | ((Math.abs(unq) * 31) >> 5);
        }
        double v = MesinBmpDds.half(half & 0xFFFF);
        return MesinBmpDds.jepit(v * 255);
    }
}
