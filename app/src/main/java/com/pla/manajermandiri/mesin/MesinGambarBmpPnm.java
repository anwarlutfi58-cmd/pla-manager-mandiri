package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dekoder/enkoder BMP dan PNM tulisan sendiri. */
final class MesinGambarBmpPnm {
    private MesinGambarBmpPnm() {}

    // ===== BMP =====

    static MesinGambarFormat.Gambar dekodeBmp(byte[] d) throws Exception {
        if (d.length < 54 || d[0] != 'B' || d[1] != 'M')
            throw new Exception("bukan BMP");
        int offsetPiksel = (int) MesinGambarFormat.u32le(d, 10);
        int ukuranKepala = (int) MesinGambarFormat.u32le(d, 14);
        int w, h, bit, kompresi = 0, warnaPalet = 0;
        if (ukuranKepala == 12) { // BITMAPCOREHEADER
            w = MesinGambarFormat.u16le(d, 18); h = MesinGambarFormat.u16le(d, 20); bit = MesinGambarFormat.u16le(d, 24);
        } else {
            w = (int) MesinGambarFormat.u32le(d, 18); h = (int) MesinGambarFormat.u32le(d, 22);
            bit = MesinGambarFormat.u16le(d, 28); kompresi = (int) MesinGambarFormat.u32le(d, 30);
            warnaPalet = (int) MesinGambarFormat.u32le(d, 46);
        }
        boolean atasDulu = h < 0;
        h = Math.abs(h);
        MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
        int[] palet = new int[256];
        int entriPalet = ukuranKepala == 12 ? 3 : 4;
        int jumlahPalet = bit <= 8
                ? (warnaPalet > 0 ? warnaPalet : 1 << bit) : 0;
        int awalPalet = 14 + ukuranKepala;
        for (int i = 0; i < jumlahPalet && i < 256; i++) {
            int o = awalPalet + i * entriPalet;
            if (o + 2 >= d.length) break;
            palet[i] = 0xFF000000 | ((d[o + 2] & 0xFF) << 16)
                    | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
        }
        long maskR = 0x7C00, maskG = 0x03E0, maskB = 0x001F, maskA = 0;
        if (kompresi == 3 && ukuranKepala >= 40) { // BI_BITFIELDS
            maskR = MesinGambarFormat.u32le(d, 54); maskG = MesinGambarFormat.u32le(d, 58); maskB = MesinGambarFormat.u32le(d, 62);
            if (ukuranKepala >= 108) maskA = MesinGambarFormat.u32le(d, 66);
        } else if (bit == 32) {
            maskR = 0x00FF0000; maskG = 0x0000FF00; maskB = 0x000000FF;
            maskA = 0xFF000000L;
        } else if (bit == 16) {
            maskR = 0x7C00; maskG = 0x03E0; maskB = 0x001F;
        }
        if (kompresi == 1 || kompresi == 2) { // RLE8 / RLE4
            dekodeBmpRle(d, offsetPiksel, g, palet, kompresi == 2);
            if (!atasDulu) balikBaris(g);
            return g;
        }
        if (kompresi != 0 && kompresi != 3)
            throw new Exception("kompresi BMP " + kompresi + " belum didukung");
        int bytePerBaris = ((w * bit + 31) / 32) * 4;
        for (int y = 0; y < h; y++) {
            int barisSumber = atasDulu ? y : h - 1 - y;
            int awal = offsetPiksel + barisSumber * bytePerBaris;
            for (int x = 0; x < w; x++) {
                int p;
                switch (bit) {
                    case 1: case 4: case 8: {
                        int idx;
                        if (bit == 8) idx = d[awal + x] & 0xFF;
                        else if (bit == 4) {
                            int b = d[awal + x / 2] & 0xFF;
                            idx = (x % 2 == 0) ? b >> 4 : b & 0xF;
                        } else {
                            int b = d[awal + x / 8] & 0xFF;
                            idx = (b >> (7 - x % 8)) & 1;
                        }
                        p = palet[idx];
                        break;
                    }
                    case 16: case 32: {
                        long v = bit == 16 ? MesinGambarFormat.u16le(d, awal + x * 2)
                                : MesinGambarFormat.u32le(d, awal + x * 4);
                        int a = maskA == 0 ? 255 : kanalMask(v, maskA);
                        p = (a << 24) | (kanalMask(v, maskR) << 16)
                                | (kanalMask(v, maskG) << 8)
                                | kanalMask(v, maskB);
                        break;
                    }
                    case 24: {
                        int o = awal + x * 3;
                        p = 0xFF000000 | ((d[o + 2] & 0xFF) << 16)
                                | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
                        break;
                    }
                    default:
                        throw new Exception("BMP " + bit + " bit belum didukung");
                }
                g.argb[y * w + x] = p;
            }
        }
        return g;
    }

    static int kanalMask(long v, long mask) {
        if (mask == 0) return 0;
        int geser = Long.numberOfTrailingZeros(mask);
        long maks = mask >> geser;
        long nilai = (v & mask) >> geser;
        return maks == 0 ? 0 : (int) (nilai * 255 / maks);
    }

    static void dekodeBmpRle(byte[] d, int mulai, MesinGambarFormat.Gambar g,
                                     int[] palet, boolean rle4) {
        Arrays.fill(g.argb, 0xFF000000);
        int x = 0, y = 0, i = mulai;
        while (i + 1 < d.length && y < g.tinggi) {
            int jumlah = d[i++] & 0xFF;
            int nilai = d[i++] & 0xFF;
            if (jumlah > 0) {
                for (int k = 0; k < jumlah; k++) {
                    int idx = rle4 ? (k % 2 == 0 ? nilai >> 4 : nilai & 0xF)
                            : nilai;
                    if (x < g.lebar) g.argb[y * g.lebar + x] = palet[idx];
                    x++;
                }
            } else if (nilai == 0) { x = 0; y++; }
            else if (nilai == 1) break;
            else if (nilai == 2) {
                if (i + 1 < d.length) { x += d[i++] & 0xFF; y += d[i++] & 0xFF; }
            } else {
                int baca = rle4 ? (nilai + 1) / 2 : nilai;
                for (int k = 0; k < nilai; k++) {
                    int idx;
                    if (rle4) {
                        int b = d[i + k / 2] & 0xFF;
                        idx = k % 2 == 0 ? b >> 4 : b & 0xF;
                    } else idx = d[i + k] & 0xFF;
                    if (x < g.lebar && y < g.tinggi)
                        g.argb[y * g.lebar + x] = palet[idx];
                    x++;
                }
                i += baca + (baca % 2);
            }
        }
    }

    static void balikBaris(MesinGambarFormat.Gambar g) {
        int[] tmp = new int[g.lebar];
        for (int y = 0; y < g.tinggi / 2; y++) {
            System.arraycopy(g.argb, y * g.lebar, tmp, 0, g.lebar);
            System.arraycopy(g.argb, (g.tinggi - 1 - y) * g.lebar,
                    g.argb, y * g.lebar, g.lebar);
            System.arraycopy(tmp, 0, g.argb,
                    (g.tinggi - 1 - y) * g.lebar, g.lebar);
        }
    }

    static byte[] enkodeBmp(int[] argb, int w, int h) {
        int bytePerBaris = ((w * 32 + 31) / 32) * 4;
        int ukuranData = bytePerBaris * h;
        ByteArrayOutputStream o = new ByteArrayOutputStream(54 + ukuranData);
        o.write('B'); o.write('M');
        MesinGambarFormat.tulis32le(o, 54 + ukuranData); MesinGambarFormat.tulis16le(o, 0); MesinGambarFormat.tulis16le(o, 0);
        MesinGambarFormat.tulis32le(o, 54);
        MesinGambarFormat.tulis32le(o, 40); MesinGambarFormat.tulis32le(o, w); MesinGambarFormat.tulis32le(o, h);
        MesinGambarFormat.tulis16le(o, 1); MesinGambarFormat.tulis16le(o, 32);
        MesinGambarFormat.tulis32le(o, 0); MesinGambarFormat.tulis32le(o, ukuranData);
        MesinGambarFormat.tulis32le(o, 2835); MesinGambarFormat.tulis32le(o, 2835);
        MesinGambarFormat.tulis32le(o, 0); MesinGambarFormat.tulis32le(o, 0);
        for (int y = h - 1; y >= 0; y--)
            for (int x = 0; x < w; x++) {
                int p = argb[y * w + x];
                o.write(p & 0xFF); o.write((p >> 8) & 0xFF);
                o.write((p >> 16) & 0xFF); o.write((p >> 24) & 0xFF);
            }
        return o.toByteArray();
    }

    // ===== PNM (PPM/PGM/PBM) =====

    static MesinGambarFormat.Gambar dekodePnm(byte[] d) throws Exception {
        if (d.length < 2 || d[0] != 'P' || d[1] < '1' || d[1] > '6')
            throw new Exception("bukan PNM");
        int jenis = d[1] - '0';
        int[] posisi = {2};
        int w = angkaPnm(d, posisi), h = angkaPnm(d, posisi);
        int maks = jenis == 1 || jenis == 4 ? 1 : angkaPnm(d, posisi);
        MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
        if (jenis <= 3) { // ASCII
            for (int i = 0; i < w * h; i++) {
                if (jenis == 3) {
                    int r = skala(angkaPnm(d, posisi), maks);
                    int gg = skala(angkaPnm(d, posisi), maks);
                    int b = skala(angkaPnm(d, posisi), maks);
                    g.argb[i] = 0xFF000000 | (r << 16) | (gg << 8) | b;
                } else {
                    int v = jenis == 1
                            ? (angkaPnm(d, posisi) == 0 ? 255 : 0)
                            : skala(angkaPnm(d, posisi), maks);
                    g.argb[i] = 0xFF000000 | (v << 16) | (v << 8) | v;
                }
            }
            return g;
        }
        int i = posisi[0];
        if (i < d.length && (d[i] == '\r' || d[i] == '\n' || d[i] == ' '))
            i += (d[i] == '\r' && i + 1 < d.length && d[i + 1] == '\n') ? 2 : 1;
        if (jenis == 4) {
            int bytePerBaris = (w + 7) / 8;
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int b = d[i + y * bytePerBaris + x / 8] & 0xFF;
                    int v = ((b >> (7 - x % 8)) & 1) == 0 ? 255 : 0;
                    g.argb[y * w + x] = 0xFF000000 | (v << 16) | (v << 8) | v;
                }
        } else {
            int kanal = jenis == 6 ? 3 : 1;
            int bytePerSampel = maks > 255 ? 2 : 1;
            for (int p = 0; p < w * h; p++) {
                int[] v = new int[kanal];
                for (int c = 0; c < kanal; c++) {
                    int nilai = bytePerSampel == 2
                            ? ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF)
                            : d[i] & 0xFF;
                    i += bytePerSampel;
                    v[c] = skala(nilai, maks);
                }
                g.argb[p] = kanal == 3
                        ? 0xFF000000 | (v[0] << 16) | (v[1] << 8) | v[2]
                        : 0xFF000000 | (v[0] << 16) | (v[0] << 8) | v[0];
            }
        }
        return g;
    }

    static int skala(int v, int maks) {
        return maks <= 0 ? 0 : Math.min(255, v * 255 / maks);
    }

    static int angkaPnm(byte[] d, int[] posisi) throws Exception {
        int i = posisi[0];
        while (i < d.length) {
            if (d[i] == '#') { while (i < d.length && d[i] != '\n') i++; }
            else if (Character.isWhitespace((char) d[i])) i++;
            else break;
        }
        int nilai = 0;
        boolean ada = false;
        while (i < d.length && d[i] >= '0' && d[i] <= '9') {
            nilai = nilai * 10 + (d[i++] - '0');
            ada = true;
        }
        if (!ada) throw new Exception("kepala PNM rusak");
        posisi[0] = i;
        return nilai;
    }

    static byte[] enkodePpm(int[] argb, int w, int h) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] kepala = ("P6\n" + w + " " + h + "\n255\n")
                .getBytes(StandardCharsets.US_ASCII);
        o.write(kepala, 0, kepala.length);
        for (int p : argb) {
            o.write((p >> 16) & 0xFF); o.write((p >> 8) & 0xFF);
            o.write(p & 0xFF);
        }
        return o.toByteArray();
    }
}
