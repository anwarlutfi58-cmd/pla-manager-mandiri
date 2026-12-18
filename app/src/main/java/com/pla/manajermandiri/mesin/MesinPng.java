package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * Dekoder PNG tulisan sendiri: semua tipe warna (abu, RGB,
 * palet, abu+alfa, RGBA), kedalaman 1/2/4/8/16 bit, saringan
 * baris, dan selang Adam7. Inflate lewat MesinDeflate sendiri.
 * Dipakai BMP BI_PNG dan PNG di dalam ICO.
 */
final class MesinPng {
    private MesinPng() {}

    static MesinGambarFormat.Gambar dekode(byte[] d) throws Exception {
        if (d.length < 8 || (d[0] & 0xFF) != 0x89 || d[1] != 'P'
                || d[2] != 'N' || d[3] != 'G')
            throw new Exception("bukan PNG");
        int w = 0, h = 0, bit = 8, tipeWarna = 6, selang = 0;
        int[] palet = null;
        int[] alfaPalet = null;
        int[] transparan = null;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        int i = 8;
        while (i + 8 <= d.length) {
            long panjang = u32be(d, i);
            String jenis = new String(d, i + 4, 4,
                    java.nio.charset.StandardCharsets.US_ASCII);
            int isi = i + 8;
            if (isi + panjang > d.length) break;
            switch (jenis) {
                case "IHDR":
                    w = (int) u32be(d, isi);
                    h = (int) u32be(d, isi + 4);
                    bit = d[isi + 8] & 0xFF;
                    tipeWarna = d[isi + 9] & 0xFF;
                    selang = d[isi + 12] & 0xFF;
                    break;
                case "PLTE":
                    palet = new int[(int) panjang / 3];
                    for (int k = 0; k < palet.length; k++)
                        palet[k] = 0xFF000000
                                | ((d[isi + k * 3] & 0xFF) << 16)
                                | ((d[isi + k * 3 + 1] & 0xFF) << 8)
                                | (d[isi + k * 3 + 2] & 0xFF);
                    break;
                case "tRNS":
                    if (tipeWarna == 3) {
                        alfaPalet = new int[(int) panjang];
                        for (int k = 0; k < panjang; k++)
                            alfaPalet[k] = d[isi + k] & 0xFF;
                    } else {
                        transparan = new int[(int) panjang / 2];
                        for (int k = 0; k < transparan.length; k++)
                            transparan[k] = u16be(d, isi + k * 2);
                    }
                    break;
                case "IDAT":
                    idat.write(d, isi, (int) panjang);
                    break;
                case "IEND":
                    i = d.length;
                    break;
                default: break;
            }
            i = isi + (int) panjang + 4;
        }
        if (w <= 0 || h <= 0 || (long) w * h > 60_000_000)
            throw new Exception("ukuran PNG tidak wajar");
        byte[] zlib = idat.toByteArray();
        if (zlib.length < 2) throw new Exception("PNG tanpa IDAT");
        ByteArrayOutputStream mentah = new ByteArrayOutputStream();
        MesinDeflate.dekode(new ByteArrayInputStream(zlib, 2,
                zlib.length - 2), zlib.length - 2, -1, mentah);
        byte[] data = mentah.toByteArray();
        int kanal = tipeWarna == 0 || tipeWarna == 3 ? 1
                : tipeWarna == 4 ? 2 : tipeWarna == 2 ? 3 : 4;
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(w, h);
        if (selang == 0) {
            bacaLulus(data, 0, w, h, 0, 0, 1, 1, bit, kanal, tipeWarna,
                    palet, alfaPalet, transparan, g);
        } else if (selang == 1) {
            int[][] lulus = {{0,0,8,8},{4,0,8,8},{0,4,4,8},{2,0,4,4},
                    {0,2,2,4},{1,0,2,2},{0,1,1,2}};
            int posisi = 0;
            for (int[] p : lulus) {
                int pw = (w - p[0] + p[2] - 1) / p[2];
                int ph = (h - p[1] + p[3] - 1) / p[3];
                if (pw <= 0 || ph <= 0) continue;
                posisi = bacaLulus(data, posisi, pw, ph, p[0], p[1],
                        p[2], p[3], bit, kanal, tipeWarna, palet,
                        alfaPalet, transparan, g);
            }
        } else throw new Exception("selang PNG " + selang + " asing");
        return g;
    }

    private static int bacaLulus(byte[] data, int posisi, int pw, int ph,
            int xAwal, int yAwal, int langkahX, int langkahY, int bit,
            int kanal, int tipeWarna, int[] palet, int[] alfaPalet,
            int[] transparan, MesinGambarFormat.Gambar g) {
        int bitPerPiksel = kanal * bit;
        int bytePerBaris = (pw * bitPerPiksel + 7) / 8;
        int bytePerPikselSaring = Math.max(1, bitPerPiksel / 8);
        byte[] barisSebelum = new byte[bytePerBaris];
        for (int y = 0; y < ph; y++) {
            if (posisi >= data.length) break;
            int saring = data[posisi++] & 0xFF;
            byte[] baris = Arrays.copyOfRange(data, posisi,
                    Math.min(data.length, posisi + bytePerBaris));
            if (baris.length < bytePerBaris)
                baris = Arrays.copyOf(baris, bytePerBaris);
            posisi += bytePerBaris;
            for (int x = 0; x < bytePerBaris; x++) {
                int kiri = x >= bytePerPikselSaring
                        ? baris[x - bytePerPikselSaring] & 0xFF : 0;
                int atas = barisSebelum[x] & 0xFF;
                int kiriAtas = x >= bytePerPikselSaring
                        ? barisSebelum[x - bytePerPikselSaring] & 0xFF : 0;
                int tambah;
                switch (saring) {
                    case 1: tambah = kiri; break;
                    case 2: tambah = atas; break;
                    case 3: tambah = (kiri + atas) / 2; break;
                    case 4: tambah = paeth(kiri, atas, kiriAtas); break;
                    default: tambah = 0; break;
                }
                baris[x] = (byte) ((baris[x] & 0xFF) + tambah);
            }
            barisSebelum = baris;
            for (int x = 0; x < pw; x++) {
                int[] s = new int[kanal];
                for (int k = 0; k < kanal; k++)
                    s[k] = sampel(baris, x * kanal + k, bit);
                int gx = xAwal + x * langkahX;
                int gy = yAwal + y * langkahY;
                g.argb[gy * g.lebar + gx] = keArgb(s, bit, tipeWarna,
                        palet, alfaPalet, transparan);
            }
        }
        return posisi;
    }

    private static int sampel(byte[] baris, int indeks, int bit) {
        if (bit == 8) return baris[indeks] & 0xFF;
        if (bit == 16) return ((baris[indeks * 2] & 0xFF) << 8)
                | (baris[indeks * 2 + 1] & 0xFF);
        int bitPosisi = indeks * bit;
        int b = baris[bitPosisi / 8] & 0xFF;
        int geser = 8 - bit - (bitPosisi % 8);
        return (b >> geser) & ((1 << bit) - 1);
    }

    private static int skala(int v, int bit) {
        if (bit == 8) return v;
        if (bit == 16) return v >> 8;
        int maks = (1 << bit) - 1;
        return v * 255 / maks;
    }

    private static int keArgb(int[] s, int bit, int tipeWarna,
            int[] palet, int[] alfaPalet, int[] transparan) {
        switch (tipeWarna) {
            case 0: {
                int v = skala(s[0], bit);
                int a = transparan != null && transparan.length > 0
                        && s[0] == transparan[0] ? 0 : 255;
                return (a << 24) | (v << 16) | (v << 8) | v;
            }
            case 3: {
                int idx = s[0];
                int warna = palet != null && idx < palet.length
                        ? palet[idx] : 0xFF000000;
                int a = alfaPalet != null && idx < alfaPalet.length
                        ? alfaPalet[idx] : 255;
                return (a << 24) | (warna & 0xFFFFFF);
            }
            case 4: {
                int v = skala(s[0], bit), a = skala(s[1], bit);
                return (a << 24) | (v << 16) | (v << 8) | v;
            }
            case 2: {
                int a = transparan != null && transparan.length >= 3
                        && s[0] == transparan[0] && s[1] == transparan[1]
                        && s[2] == transparan[2] ? 0 : 255;
                return (a << 24) | (skala(s[0], bit) << 16)
                        | (skala(s[1], bit) << 8) | skala(s[2], bit);
            }
            default:
                return (skala(s[3], bit) << 24)
                        | (skala(s[0], bit) << 16)
                        | (skala(s[1], bit) << 8) | skala(s[2], bit);
        }
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a), pb = Math.abs(p - b);
        int pc = Math.abs(p - c);
        return pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
    }

    private static long u32be(byte[] d, int o) {
        long v = 0;
        for (int k = 0; k < 4; k++)
            v = (v << 8) | (o + k < d.length ? d[o + k] & 0xFF : 0);
        return v;
    }

    private static int u16be(byte[] d, int o) {
        return ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }
}
