package com.pla.manajermandiri.mesin;

/**
 * Blok DCT MPEG-1/2: baca koefisien VLC, dekuantisasi,
 * IDCT dan penempatan residu (bingkai/field, semua kroma).
 */
final class MesinMpegBlok {
    private MesinMpegBlok() {}

    static int komponenBlok(MesinMpeg m, int b) {
        if (b < 4) return 0;
        if (m.kroma == 1) return b - 3;
        if (m.kroma == 2) return (b == 4 || b == 6) ? 1 : 2;
        return b < 8 ? 1 : 2;
    }

    static void kosongkanMb(MesinMpeg m, int mbX, int mbY) {
        boolean field = m.strukturGambar != 3;
        int paritas = field ? m.strukturGambar - 1 : 0;
        int langkahBaris = field ? 2 : 1;
        int y0 = field ? mbY * 32 + paritas : mbY * 16;
        for (int y = 0; y < 16; y++)
            java.util.Arrays.fill(m.kini[0],
                    (y0 + y * langkahBaris) * m.langkahY + mbX * 16,
                    (y0 + y * langkahBaris) * m.langkahY + mbX * 16 + 16,
                    (byte) 0);
        int lebarC = m.kroma == 3 ? 16 : 8;
        int tinggiC = m.kroma == 1 ? 8 : 16;
        int yC = field ? mbY * tinggiC * 2 + paritas : mbY * tinggiC;
        for (int c = 1; c < 3; c++)
            for (int y = 0; y < tinggiC; y++)
                java.util.Arrays.fill(m.kini[c],
                        (yC + y * langkahBaris) * m.langkahC + mbX * lebarC,
                        (yC + y * langkahBaris) * m.langkahC
                                + mbX * lebarC + lebarC, (byte) 0);
    }

    static void tambahBlok(MesinMpeg m, double[] koef, int mbX, int mbY, int b,
            boolean dctField) {
        MesinJpegRakit.idct(koef);
        int komponen = komponenBlok(m,b);
        byte[] bidang = m.kini[komponen];
        int langkah = komponen == 0 ? m.langkahY : m.langkahC;
        int[] p = posisiBlok(m,mbX, mbY, b, dctField);
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8; x++) {
                int indeks = (p[1] + y * p[2]) * langkah + p[0] + x;
                if (indeks < 0 || indeks >= bidang.length) continue;
                int v = (bidang[indeks] & 0xFF)
                        + (int) Math.round(koef[y * 8 + x]);
                bidang[indeks] = (byte) Math.max(0, Math.min(255, v));
            }
    }

    static int[] posisiBlok(MesinMpeg m, int mbX, int mbY, int b,
            boolean dctField) {
        boolean field = m.strukturGambar != 3;
        int paritas = field ? m.strukturGambar - 1 : 0;
        int komponen = komponenBlok(m,b);
        if (komponen == 0 || m.kroma == 3) {
            int sub = b % 4;
            if (field)
                return new int[]{mbX * 16 + (sub % 2) * 8,
                        (mbY * 16 + (sub / 2) * 8) * 2 + paritas, 2};
            if (dctField)
                return new int[]{mbX * 16 + (sub % 2) * 8,
                        mbY * 16 + (sub / 2), 2};
            return new int[]{mbX * 16 + (sub % 2) * 8,
                    mbY * 16 + (sub / 2) * 8, 1};
        }
        if (m.kroma == 1) {
            if (field)
                return new int[]{mbX * 8, mbY * 16 + paritas, 2};
            return new int[]{mbX * 8, mbY * 8, 1};
        }
        // 4:2:2: blok 4/5 separuh atas, 6/7 separuh bawah.
        int bawah = b >= 6 ? 1 : 0;
        if (field)
            return new int[]{mbX * 8,
                    (mbY * 16 + bawah * 8) * 2 + paritas, 2};
        if (dctField)
            return new int[]{mbX * 8, mbY * 16 + bawah, 2};
        return new int[]{mbX * 8, mbY * 16 + bawah * 8, 1};
    }

    static int dekuant(MesinMpeg m, int level, int posisi, boolean intra,
            int skala) {
        int q = (intra ? m.kuantIntra : m.kuantNon)[posisi];
        int v;
        if (m.mpeg2) {
            int k = intra ? 0 : level > 0 ? 1 : -1;
            v = (2 * level + k) * q * skala / 32;
        } else if (intra) {
            v = 2 * level * q * skala / 16;
        } else {
            v = (2 * Math.abs(level) + 1) * q * skala / 16;
            if (level < 0) v = -v;
        }
        v = Math.max(-2048, Math.min(2047, v));
        // MPEG-1: paksa ganjil. MPEG-2 memakai kontrol
        // mismatch per blok di bacaBlok.
        if (!m.mpeg2 && v != 0 && (v & 1) == 0)
            v += v > 0 ? -1 : 1;
        return v;
    }

    static int bacaBlok(MesinMpeg m, MesinBit bit, boolean intra, int blok,
            int predDc, int skala, double[] koef) throws Exception {
        int[] pindai = m.mpeg2 && m.pindaiAlt
                ? MesinMpegTabel.PINDAI_ALT : MesinMpegTabel.ZIGZAG;
        int indeks = 0;
        if (intra) {
            int ukuran = m.nilaiVlc(bit, komponenBlok(m,blok) == 0
                    ? MesinMpegTabel.DC_LUMA
                    : MesinMpegTabel.DC_KROMA, "ukuran DC MPEG rusak");
            int selisih = 0;
            if (ukuran > 0) {
                int v = bit.baca(ukuran);
                selisih = v >= (1 << (ukuran - 1))
                        ? v : v - (1 << ukuran) + 1;
            }
            predDc += selisih;
            koef[0] = predDc * (m.mpeg2 ? 8 >> m.presisiDc : 8);
            indeks = 1;
        }
        boolean tabelSatu = m.mpeg2 && intra && m.formatVlcIntra == 1;
        int[][] tabel = tabelSatu
                ? MesinMpegTabel.DCT1 : MesinMpegTabel.DCT0;
        boolean pertama = !intra;
        while (true) {
            if (!pertama && bit.intip(tabelSatu ? 4 : 2)
                    == (tabelSatu ? 0b0110 : 0b10)) {
                bit.lewati(tabelSatu ? 4 : 2);
                break;
            }
            int run, level;
            if (pertama && bit.intip(1) == 1) {
                bit.lewati(1);
                run = 0;
                level = bit.baca(1) == 1 ? -1 : 1;
            } else if (bit.intip(6) == 1) {
                bit.lewati(6);
                run = bit.baca(6);
                if (m.mpeg2) {
                    level = bit.baca(12);
                    if (level >= 2048) level -= 4096;
                } else {
                    int v = bit.baca(8);
                    if (v == 0) level = bit.baca(8);
                    else if (v == 128) level = bit.baca(8) - 256;
                    else level = v > 128 ? v - 256 : v;
                }
            } else {
                int i = bit.vlc(tabel);
                if (i < 0)
                    throw new Exception("koefisien DCT MPEG rusak");
                run = tabel[i][2];
                level = tabel[i][3];
                if (bit.baca(1) == 1) level = -level;
            }
            pertama = false;
            indeks += run;
                if (indeks > 63)
                throw new Exception("koefisien MPEG melampaui blok");
            koef[pindai[indeks]] = dekuant(m,level, pindai[indeks],
                    intra, skala);
            indeks++;
            if (indeks >= 64) {
                if (bit.intip(tabelSatu ? 4 : 2)
                        == (tabelSatu ? 0b0110 : 0b10))
                    bit.lewati(tabelSatu ? 4 : 2);
                break;
            }
        }
        if (m.mpeg2) {
            // Kontrol mismatch: jumlah koefisien genap ->
            // balik bit terbawah koefisien terakhir [7][7].
            long jumlah = 0;
            for (double k : koef) jumlah += (long) k;
            if ((jumlah & 1) == 0)
                koef[63] = ((int) koef[63]) ^ 1;
        }
        return predDc;
    }
}
