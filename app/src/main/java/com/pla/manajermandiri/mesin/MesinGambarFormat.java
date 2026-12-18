package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dekoder/enkoder gambar tulisan sendiri untuk format yang tidak
 * (selalu) bisa BitmapFactory Android: BMP, GIF (bingkai pertama),
 * TIFF, PPM/PGM/PBM, TGA, PCX, ICO/CUR, XBM, XPM, DDS (tanpa
 * kompresi + BC1/BC2/BC3). Format arus utama jpg/png/webp/heic/avif
 * tetap lewat BitmapFactory bawaan HP di EditorFotoMuat.
 *
 * Enkoder sendiri: BMP, PPM, TIFF, GIF, TGA — melengkapi simpan
 * JPG/PNG/WEBP lama. Piksel selalu ARGB int[] baris-atas-dulu.
 */
public final class MesinGambarFormat {
    private MesinGambarFormat() {}

    public static final class Gambar {
        public int lebar, tinggi;
        public int[] argb;
        Gambar(int w, int h) {
            lebar = w; tinggi = h; argb = new int[w * h];
        }
    }

    private static final int MAKS_PIKSEL = 60_000_000;

    /** Dekode menurut isi berkas; null bila bukan format mesin ini. */
    public static Gambar dekode(byte[] d) {
        if (d == null || d.length < 8) return null;
        try {
            String jenis = MesinFormat.kenaliDariKepala(d);
            switch (jenis) {
                case "bmp": return dekodeBmp(d);
                case "gif": return dekodeGif(d);
                case "tiff": return dekodeTiff(d);
                case "pnm": return dekodePnm(d);
                case "ico": case "cur":
                    try { return dekodeIco(d); }
                    catch (Exception e) { return dekodeTga(d); }
                case "dds": return dekodeDds(d);
                case "pcx": return dekodePcx(d);
                default:
                    if (d[0] == '#' && d.length > 10
                            && new String(d, 0, Math.min(d.length, 64),
                                    StandardCharsets.US_ASCII)
                                    .contains("define")) return dekodeXbm(d);
                    if (new String(d, 0, Math.min(d.length, 64),
                            StandardCharsets.US_ASCII).contains("XPM"))
                        return dekodeXpm(d);
                    Gambar tga = dekodeTga(d);
                    if (tga != null) return tga;
                    return null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static Gambar buat(int w, int h) throws Exception {
        if (w <= 0 || h <= 0 || (long) w * h > MAKS_PIKSEL)
            throw new Exception("ukuran gambar tidak wajar " + w + "x" + h);
        return new Gambar(w, h);
    }

    // ===== BMP =====

    static Gambar dekodeBmp(byte[] d) throws Exception {
        if (d.length < 54 || d[0] != 'B' || d[1] != 'M')
            throw new Exception("bukan BMP");
        int offsetPiksel = (int) u32le(d, 10);
        int ukuranKepala = (int) u32le(d, 14);
        int w, h, bit, kompresi = 0, warnaPalet = 0;
        if (ukuranKepala == 12) { // BITMAPCOREHEADER
            w = u16le(d, 18); h = u16le(d, 20); bit = u16le(d, 24);
        } else {
            w = (int) u32le(d, 18); h = (int) u32le(d, 22);
            bit = u16le(d, 28); kompresi = (int) u32le(d, 30);
            warnaPalet = (int) u32le(d, 46);
        }
        boolean atasDulu = h < 0;
        h = Math.abs(h);
        Gambar g = buat(w, h);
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
            maskR = u32le(d, 54); maskG = u32le(d, 58); maskB = u32le(d, 62);
            if (ukuranKepala >= 108) maskA = u32le(d, 66);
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
                        long v = bit == 16 ? u16le(d, awal + x * 2)
                                : u32le(d, awal + x * 4);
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

    private static int kanalMask(long v, long mask) {
        if (mask == 0) return 0;
        int geser = Long.numberOfTrailingZeros(mask);
        long maks = mask >> geser;
        long nilai = (v & mask) >> geser;
        return maks == 0 ? 0 : (int) (nilai * 255 / maks);
    }

    private static void dekodeBmpRle(byte[] d, int mulai, Gambar g,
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

    private static void balikBaris(Gambar g) {
        int[] tmp = new int[g.lebar];
        for (int y = 0; y < g.tinggi / 2; y++) {
            System.arraycopy(g.argb, y * g.lebar, tmp, 0, g.lebar);
            System.arraycopy(g.argb, (g.tinggi - 1 - y) * g.lebar,
                    g.argb, y * g.lebar, g.lebar);
            System.arraycopy(tmp, 0, g.argb,
                    (g.tinggi - 1 - y) * g.lebar, g.lebar);
        }
    }

    public static byte[] enkodeBmp(int[] argb, int w, int h) {
        int bytePerBaris = ((w * 32 + 31) / 32) * 4;
        int ukuranData = bytePerBaris * h;
        ByteArrayOutputStream o = new ByteArrayOutputStream(54 + ukuranData);
        o.write('B'); o.write('M');
        tulis32le(o, 54 + ukuranData); tulis16le(o, 0); tulis16le(o, 0);
        tulis32le(o, 54);
        tulis32le(o, 40); tulis32le(o, w); tulis32le(o, h);
        tulis16le(o, 1); tulis16le(o, 32);
        tulis32le(o, 0); tulis32le(o, ukuranData);
        tulis32le(o, 2835); tulis32le(o, 2835);
        tulis32le(o, 0); tulis32le(o, 0);
        for (int y = h - 1; y >= 0; y--)
            for (int x = 0; x < w; x++) {
                int p = argb[y * w + x];
                o.write(p & 0xFF); o.write((p >> 8) & 0xFF);
                o.write((p >> 16) & 0xFF); o.write((p >> 24) & 0xFF);
            }
        return o.toByteArray();
    }

    // ===== PNM (PPM/PGM/PBM) =====

    static Gambar dekodePnm(byte[] d) throws Exception {
        if (d.length < 2 || d[0] != 'P' || d[1] < '1' || d[1] > '6')
            throw new Exception("bukan PNM");
        int jenis = d[1] - '0';
        int[] posisi = {2};
        int w = angkaPnm(d, posisi), h = angkaPnm(d, posisi);
        int maks = jenis == 1 || jenis == 4 ? 1 : angkaPnm(d, posisi);
        Gambar g = buat(w, h);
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

    private static int skala(int v, int maks) {
        return maks <= 0 ? 0 : Math.min(255, v * 255 / maks);
    }

    private static int angkaPnm(byte[] d, int[] posisi) throws Exception {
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

    public static byte[] enkodePpm(int[] argb, int w, int h) {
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

    // ===== GIF (bingkai pertama) + enkoder GIF =====

    static Gambar dekodeGif(byte[] d) throws Exception {
        if (d.length < 13 || d[0] != 'G' || d[1] != 'I' || d[2] != 'F')
            throw new Exception("bukan GIF");
        int wLayar = u16le(d, 6), hLayar = u16le(d, 8);
        int kemas = d[10] & 0xFF;
        int i = 13;
        int[] paletGlobal = null;
        if ((kemas & 0x80) != 0) {
            int jumlah = 1 << ((kemas & 7) + 1);
            paletGlobal = bacaPaletGif(d, i, jumlah);
            i += jumlah * 3;
        }
        int transparan = -1;
        while (i < d.length) {
            int penanda = d[i++] & 0xFF;
            if (penanda == 0x3B) break;
            if (penanda == 0x21) { // ekstensi
                int label = d[i++] & 0xFF;
                if (label == 0xF9) {
                    int ukuran = d[i] & 0xFF;
                    if (ukuran >= 4 && (d[i + 1] & 1) != 0)
                        transparan = d[i + 4] & 0xFF;
                    i += 1 + ukuran;
                    if (i < d.length && d[i] == 0) i++;
                } else {
                    i = lewatiSubBlok(d, i);
                }
                continue;
            }
            if (penanda != 0x2C) throw new Exception("GIF rusak");
            int x0 = u16le(d, i), y0 = u16le(d, i + 2);
            int w = u16le(d, i + 4), h = u16le(d, i + 6);
            int kemasGambar = d[i + 8] & 0xFF;
            i += 9;
            int[] palet = paletGlobal;
            if ((kemasGambar & 0x80) != 0) {
                int jumlah = 1 << ((kemasGambar & 7) + 1);
                palet = bacaPaletGif(d, i, jumlah);
                i += jumlah * 3;
            }
            if (palet == null) throw new Exception("GIF tanpa palet");
            int kodeMin = d[i++] & 0xFF;
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            while (i < d.length) {
                int ukuran = d[i++] & 0xFF;
                if (ukuran == 0) break;
                data.write(d, i, Math.min(ukuran, d.length - i));
                i += ukuran;
            }
            int[] indeks = dekodeLzwGif(data.toByteArray(), kodeMin, w * h);
            Gambar g = buat(Math.max(wLayar, x0 + w), Math.max(hLayar, y0 + h));
            boolean selang = (kemasGambar & 0x40) != 0;
            int[] urutanBaris = urutanBarisGif(h, selang);
            for (int y = 0; y < h; y++) {
                int barisTujuan = y0 + urutanBaris[y];
                for (int x = 0; x < w; x++) {
                    int idx = indeks[y * w + x];
                    int warna = idx < palet.length ? palet[idx] : 0xFF000000;
                    if (idx == transparan) warna &= 0x00FFFFFF;
                    g.argb[barisTujuan * g.lebar + x0 + x] = warna;
                }
            }
            return g;
        }
        throw new Exception("bingkai GIF tidak ditemukan");
    }

    private static int[] urutanBarisGif(int h, boolean selang) {
        int[] urutan = new int[h];
        if (!selang) {
            for (int i = 0; i < h; i++) urutan[i] = i;
            return urutan;
        }
        int p = 0;
        int[][] pola = {{0, 8}, {4, 8}, {2, 4}, {1, 2}};
        for (int[] langkah : pola)
            for (int y = langkah[0]; y < h; y += langkah[1])
                urutan[p++] = y;
        return urutan;
    }

    private static int[] bacaPaletGif(byte[] d, int mulai, int jumlah) {
        int[] palet = new int[256];
        Arrays.fill(palet, 0xFF000000);
        for (int i = 0; i < jumlah; i++) {
            int o = mulai + i * 3;
            if (o + 2 >= d.length) break;
            palet[i] = 0xFF000000 | ((d[o] & 0xFF) << 16)
                    | ((d[o + 1] & 0xFF) << 8) | (d[o + 2] & 0xFF);
        }
        return palet;
    }

    private static int lewatiSubBlok(byte[] d, int i) {
        while (i < d.length) {
            int ukuran = d[i++] & 0xFF;
            if (ukuran == 0) break;
            i += ukuran;
        }
        return i;
    }

    static int[] dekodeLzwGif(byte[] data, int kodeMin, int jumlahPiksel) {
        int[] hasil = new int[jumlahPiksel];
        int bersih = 1 << kodeMin, selesai = bersih + 1;
        List<int[]> kamus = new ArrayList<>();
        int lebarKode = kodeMin + 1;
        int posisiBit = 0, terisi = 0;
        int[] sebelumnya = null;
        while (terisi < jumlahPiksel) {
            int kode = bacaBitLsb(data, posisiBit, lebarKode);
            if (kode < 0) break;
            posisiBit += lebarKode;
            if (kode == bersih) {
                kamus.clear();
                for (int k = 0; k < bersih; k++) kamus.add(new int[]{k});
                kamus.add(null); kamus.add(null); // bersih, selesai
                lebarKode = kodeMin + 1;
                sebelumnya = null;
                continue;
            }
            if (kode == selesai) break;
            int[] entri;
            if (kode < kamus.size() && kamus.get(kode) != null) {
                entri = kamus.get(kode);
            } else if (sebelumnya != null) {
                entri = Arrays.copyOf(sebelumnya, sebelumnya.length + 1);
                entri[sebelumnya.length] = sebelumnya[0];
            } else break;
            for (int v : entri) {
                if (terisi < jumlahPiksel) hasil[terisi++] = v;
            }
            if (sebelumnya != null && kamus.size() < 4096) {
                int[] baru = Arrays.copyOf(sebelumnya, sebelumnya.length + 1);
                baru[sebelumnya.length] = entri[0];
                kamus.add(baru);
                if (kamus.size() == (1 << lebarKode) && lebarKode < 12)
                    lebarKode++;
            }
            sebelumnya = entri;
        }
        return hasil;
    }

    private static int bacaBitLsb(byte[] d, int posisiBit, int lebar) {
        int nilai = 0;
        for (int i = 0; i < lebar; i++) {
            int bit = posisiBit + i;
            if (bit / 8 >= d.length) return -1;
            if (((d[bit / 8] >> (bit % 8)) & 1) != 0) nilai |= 1 << i;
        }
        return nilai;
    }

    /** Enkoder GIF satu bingkai, palet potong-tengah (median cut) 256. */
    public static byte[] enkodeGif(int[] argb, int w, int h) {
        int[] palet = paletMedianCut(argb);
        int[] indeks = new int[argb.length];
        Map<Integer, Integer> cache = new HashMap<>();
        for (int i = 0; i < argb.length; i++) {
            int rgb = argb[i] & 0xFFFFFF;
            Integer idx = cache.get(rgb);
            if (idx == null) {
                idx = terdekatPalet(palet, rgb);
                cache.put(rgb, idx);
            }
            indeks[i] = idx;
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] kepala = "GIF89a".getBytes(StandardCharsets.US_ASCII);
        o.write(kepala, 0, kepala.length);
        tulis16le(o, w); tulis16le(o, h);
        o.write(0xF7); o.write(0); o.write(0);
        for (int warna : palet) {
            o.write((warna >> 16) & 0xFF); o.write((warna >> 8) & 0xFF);
            o.write(warna & 0xFF);
        }
        o.write(0x2C);
        tulis16le(o, 0); tulis16le(o, 0); tulis16le(o, w); tulis16le(o, h);
        o.write(0);
        o.write(8); // kode minimum 8 bit
        byte[] lzw = enkodeLzwGif(indeks, 8);
        for (int i = 0; i < lzw.length; i += 255) {
            int n = Math.min(255, lzw.length - i);
            o.write(n);
            o.write(lzw, i, n);
        }
        o.write(0);
        o.write(0x3B);
        return o.toByteArray();
    }

    private static int terdekatPalet(int[] palet, int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int terbaik = 0, jarakTerbaik = Integer.MAX_VALUE;
        for (int i = 0; i < palet.length; i++) {
            int dr = r - ((palet[i] >> 16) & 0xFF);
            int dg = g - ((palet[i] >> 8) & 0xFF);
            int db = b - (palet[i] & 0xFF);
            int jarak = dr * dr + dg * dg + db * db;
            if (jarak < jarakTerbaik) { jarakTerbaik = jarak; terbaik = i; }
        }
        return terbaik;
    }

    private static int[] paletMedianCut(int[] argb) {
        List<int[]> kotak = new ArrayList<>();
        int langkah = Math.max(1, argb.length / 65536);
        List<Integer> sampel = new ArrayList<>();
        for (int i = 0; i < argb.length; i += langkah)
            sampel.add(argb[i] & 0xFFFFFF);
        int[] awal = new int[sampel.size()];
        for (int i = 0; i < awal.length; i++) awal[i] = sampel.get(i);
        kotak.add(awal);
        while (kotak.size() < 256) {
            int pilih = -1, rentangTerbaik = -1, kanalTerbaik = 0;
            for (int i = 0; i < kotak.size(); i++) {
                int[] isi = kotak.get(i);
                if (isi.length < 2) continue;
                for (int kanal = 0; kanal < 3; kanal++) {
                    int min = 255, maks = 0, geser = 16 - kanal * 8;
                    for (int v : isi) {
                        int c = (v >> geser) & 0xFF;
                        min = Math.min(min, c); maks = Math.max(maks, c);
                    }
                    if (maks - min > rentangTerbaik) {
                        rentangTerbaik = maks - min;
                        pilih = i; kanalTerbaik = kanal;
                    }
                }
            }
            if (pilih < 0 || rentangTerbaik == 0) break;
            int[] isi = kotak.remove(pilih);
            final int geser = 16 - kanalTerbaik * 8;
            Integer[] urut = new Integer[isi.length];
            for (int i = 0; i < isi.length; i++) urut[i] = isi[i];
            Arrays.sort(urut, (a, b) -> Integer.compare(
                    (a >> geser) & 0xFF, (b >> geser) & 0xFF));
            int tengah = isi.length / 2;
            int[] kiri = new int[tengah], kanan = new int[isi.length - tengah];
            for (int i = 0; i < tengah; i++) kiri[i] = urut[i];
            for (int i = tengah; i < isi.length; i++) kanan[i - tengah] = urut[i];
            kotak.add(kiri); kotak.add(kanan);
        }
        int[] palet = new int[256];
        for (int i = 0; i < 256; i++) {
            if (i >= kotak.size()) { palet[i] = 0; continue; }
            long r = 0, g = 0, b = 0;
            for (int v : kotak.get(i)) {
                r += (v >> 16) & 0xFF; g += (v >> 8) & 0xFF; b += v & 0xFF;
            }
            int n = Math.max(1, kotak.get(i).length);
            palet[i] = ((int) (r / n) << 16) | ((int) (g / n) << 8)
                    | (int) (b / n);
        }
        return palet;
    }

    static byte[] enkodeLzwGif(int[] indeks, int kodeMin) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int bersih = 1 << kodeMin, selesai = bersih + 1;
        Map<Long, Integer> kamus = new HashMap<>();
        int berikut = selesai + 1;
        int lebarKode = kodeMin + 1;
        long penyangga = 0;
        int bitIsi = 0;
        // Tulis kode bersih dulu.
        long[] keadaan = {0, 0};
        tulisKodeGif(o, keadaan, bersih, lebarKode);
        int awalan = indeks.length > 0 ? indeks[0] : 0;
        for (int i = 1; i < indeks.length; i++) {
            int k = indeks[i];
            long kunci = ((long) awalan << 8) | k;
            Integer ada = kamus.get(kunci);
            if (ada != null) {
                awalan = ada;
            } else {
                tulisKodeGif(o, keadaan, awalan, lebarKode);
                if (berikut < 4096) {
                    kamus.put(kunci, berikut++);
                    if (berikut - 1 == (1 << lebarKode) && lebarKode < 12)
                        lebarKode++;
                } else {
                    tulisKodeGif(o, keadaan, bersih, lebarKode);
                    kamus.clear();
                    berikut = selesai + 1;
                    lebarKode = kodeMin + 1;
                }
                awalan = k;
            }
        }
        if (indeks.length > 0) tulisKodeGif(o, keadaan, awalan, lebarKode);
        tulisKodeGif(o, keadaan, selesai, lebarKode);
        if (keadaan[1] > 0) o.write((int) (keadaan[0] & 0xFF));
        return o.toByteArray();
    }

    private static void tulisKodeGif(ByteArrayOutputStream o,
                                     long[] keadaan, int kode, int lebar) {
        keadaan[0] |= (long) kode << keadaan[1];
        keadaan[1] += lebar;
        while (keadaan[1] >= 8) {
            o.write((int) (keadaan[0] & 0xFF));
            keadaan[0] >>= 8;
            keadaan[1] -= 8;
        }
    }

    // ===== TIFF =====

    static Gambar dekodeTiff(byte[] d) throws Exception {
        boolean le;
        if (d[0] == 'I' && d[1] == 'I') le = true;
        else if (d[0] == 'M' && d[1] == 'M') le = false;
        else throw new Exception("bukan TIFF");
        if (u16(d, 2, le) != 42) throw new Exception("TIFF BigTIFF belum didukung");
        int ifd = (int) u32(d, 4, le);
        Map<Integer, long[]> tag = new HashMap<>();
        Map<Integer, int[]> tagTipe = new HashMap<>();
        int jumlah = u16(d, ifd, le);
        for (int i = 0; i < jumlah; i++) {
            int o = ifd + 2 + i * 12;
            int kode = u16(d, o, le);
            int tipe = u16(d, o + 2, le);
            long hitung = u32(d, o + 4, le);
            int ukuranTipe = tipe == 3 ? 2 : tipe == 4 || tipe == 9 ? 4
                    : tipe == 5 || tipe == 10 ? 8 : 1;
            long totalByte = hitung * ukuranTipe;
            int nilaiOffset = totalByte <= 4 ? o + 8 : (int) u32(d, o + 8, le);
            long[] nilai = new long[(int) Math.min(hitung, 100000)];
            for (int k = 0; k < nilai.length; k++) {
                int p = nilaiOffset + k * ukuranTipe;
                if (p + ukuranTipe > d.length) break;
                nilai[k] = ukuranTipe == 2 ? u16(d, p, le)
                        : ukuranTipe == 4 ? u32(d, p, le)
                        : ukuranTipe == 8 ? u32(d, p, le) : d[p] & 0xFF;
            }
            tag.put(kode, nilai);
            tagTipe.put(kode, new int[]{tipe});
        }
        int w = (int) nilaiTag(tag, 256, 0);
        int h = (int) nilaiTag(tag, 257, 0);
        int kompresi = (int) nilaiTag(tag, 259, 1);
        int foto = (int) nilaiTag(tag, 262, 2);
        long[] bitPerSampel = tag.getOrDefault(258, new long[]{8});
        int sampelPerPiksel = (int) nilaiTag(tag, 277, 1);
        int barisPerStrip = (int) nilaiTag(tag, 278, h);
        if (barisPerStrip <= 0) barisPerStrip = h;
        long[] offsetStrip = tag.get(273);
        long[] byteStrip = tag.get(279);
        if (offsetStrip == null) {
            // Ubin (tile) belum didukung; jujur, bukan hasil salah.
            throw new Exception("TIFF berubin (tile) belum didukung");
        }
        int prediktor = (int) nilaiTag(tag, 317, 1);
        long[] petaWarna = tag.get(320);
        Gambar g = buat(w, h);
        int bit = (int) bitPerSampel[0];
        for (int s = 0; s < offsetStrip.length; s++) {
            int y0 = s * barisPerStrip;
            int baris = Math.min(barisPerStrip, h - y0);
            if (baris <= 0) break;
            int mulai = (int) offsetStrip[s];
            int panjang = byteStrip != null && s < byteStrip.length
                    ? (int) byteStrip[s] : d.length - mulai;
            byte[] mentah = Arrays.copyOfRange(d, mulai,
                    Math.min(d.length, mulai + panjang));
            byte[] data = bukaKompresiTiff(mentah, kompresi);
            isiStripTiff(g, data, y0, baris, bit, sampelPerPiksel,
                    foto, petaWarna, le, prediktor);
        }
        return g;
    }

    private static long nilaiTag(Map<Integer, long[]> tag, int kode,
                                 long bawaan) {
        long[] v = tag.get(kode);
        return v == null || v.length == 0 ? bawaan : v[0];
    }

    private static byte[] bukaKompresiTiff(byte[] data, int kompresi)
            throws Exception {
        switch (kompresi) {
            case 1: return data;
            case 5: return dekodeLzwTiff(data);
            case 32773: return dekodePackBits(data);
            default:
                throw new Exception("kompresi TIFF " + kompresi
                        + " belum didukung mesin sendiri");
        }
    }

    static byte[] dekodePackBits(byte[] data) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int i = 0;
        while (i < data.length) {
            int n = data[i++];
            if (n >= 0 && n <= 127) {
                int jumlah = n + 1;
                o.write(data, i, Math.min(jumlah, data.length - i));
                i += jumlah;
            } else if (n >= -127 && n <= -1) {
                if (i < data.length) {
                    int b = data[i++];
                    for (int k = 0; k < 1 - n; k++) o.write(b);
                }
            }
        }
        return o.toByteArray();
    }

    static byte[] dekodeLzwTiff(byte[] data) {
        // LZW TIFF: kode MSB-first, bersih=256, selesai=257, awal 9 bit,
        // lebar naik lebih awal (early change).
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        List<byte[]> kamus = new ArrayList<>();
        int lebar = 9, posisiBit = 0;
        byte[] sebelumnya = null;
        while (true) {
            int kode = bacaBitMsb(data, posisiBit, lebar);
            if (kode < 0) break;
            posisiBit += lebar;
            if (kode == 256) {
                kamus.clear();
                for (int k = 0; k < 256; k++) kamus.add(new byte[]{(byte) k});
                kamus.add(null); kamus.add(null);
                lebar = 9;
                sebelumnya = null;
                continue;
            }
            if (kode == 257) break;
            byte[] entri;
            if (kode < kamus.size() && kamus.get(kode) != null) {
                entri = kamus.get(kode);
            } else if (sebelumnya != null) {
                entri = Arrays.copyOf(sebelumnya, sebelumnya.length + 1);
                entri[sebelumnya.length] = sebelumnya[0];
            } else break;
            o.write(entri, 0, entri.length);
            if (sebelumnya != null && kamus.size() < 4096) {
                byte[] baru = Arrays.copyOf(sebelumnya, sebelumnya.length + 1);
                baru[sebelumnya.length] = entri[0];
                kamus.add(baru);
                if (kamus.size() + 1 == (1 << lebar) && lebar < 12) lebar++;
            }
            sebelumnya = entri;
        }
        return o.toByteArray();
    }

    private static int bacaBitMsb(byte[] d, int posisiBit, int lebar) {
        int nilai = 0;
        for (int i = 0; i < lebar; i++) {
            int bit = posisiBit + i;
            if (bit / 8 >= d.length) return -1;
            nilai = (nilai << 1) | ((d[bit / 8] >> (7 - bit % 8)) & 1);
        }
        return nilai;
    }

    private static void isiStripTiff(Gambar g, byte[] data, int y0,
            int baris, int bit, int sampel, int foto, long[] petaWarna,
            boolean le, int prediktor) {
        int w = g.lebar;
        int[] nilaiBaris = new int[w * sampel];
        for (int y = 0; y < baris; y++) {
            int bitPosisi = y * w * sampel * bit;
            for (int i = 0; i < w * sampel; i++) {
                nilaiBaris[i] = bacaSampelTiff(data, bitPosisi + i * bit,
                        bit, le);
                if (prediktor == 2 && i >= sampel)
                    nilaiBaris[i] = (nilaiBaris[i] + nilaiBaris[i - sampel])
                            & ((1 << Math.min(bit, 16)) - 1);
            }
            int maks = (1 << Math.min(bit, 16)) - 1;
            for (int x = 0; x < w; x++) {
                int p;
                if (foto == 3 && petaWarna != null) { // palet
                    int idx = nilaiBaris[x * sampel];
                    int jumlah = petaWarna.length / 3;
                    int r = idx < jumlah ? (int) (petaWarna[idx] >> 8) : 0;
                    int gg = idx < jumlah
                            ? (int) (petaWarna[jumlah + idx] >> 8) : 0;
                    int b = idx < jumlah
                            ? (int) (petaWarna[2 * jumlah + idx] >> 8) : 0;
                    p = 0xFF000000 | (r << 16) | (gg << 8) | b;
                } else if (sampel >= 3) {
                    int r = skala(nilaiBaris[x * sampel], maks);
                    int gg = skala(nilaiBaris[x * sampel + 1], maks);
                    int b = skala(nilaiBaris[x * sampel + 2], maks);
                    int a = sampel >= 4
                            ? skala(nilaiBaris[x * sampel + 3], maks) : 255;
                    p = (a << 24) | (r << 16) | (gg << 8) | b;
                } else {
                    int v = skala(nilaiBaris[x * sampel], maks);
                    if (foto == 0) v = 255 - v; // putih = 0
                    int a = sampel >= 2
                            ? skala(nilaiBaris[x * sampel + 1], maks) : 255;
                    p = (a << 24) | (v << 16) | (v << 8) | v;
                }
                g.argb[(y0 + y) * w + x] = p;
            }
        }
    }

    private static int bacaSampelTiff(byte[] d, int bitPosisi, int bit,
                                      boolean le) {
        if (bit == 8) {
            int i = bitPosisi / 8;
            return i < d.length ? d[i] & 0xFF : 0;
        }
        if (bit == 16) {
            int i = bitPosisi / 8;
            return i + 1 < d.length ? u16(d, i, le) : 0;
        }
        int nilai = 0;
        for (int i = 0; i < bit; i++) {
            int p = bitPosisi + i;
            if (p / 8 >= d.length) break;
            nilai = (nilai << 1) | ((d[p / 8] >> (7 - p % 8)) & 1);
        }
        return nilai;
    }

    public static byte[] enkodeTiff(int[] argb, int w, int h) {
        // TIFF little-endian tanpa kompresi, RGB 8 bit, satu strip.
        int jumlahTag = 9;
        int offsetIfd = 8;
        int offsetBit = offsetIfd + 2 + jumlahTag * 12 + 4;
        int offsetData = offsetBit + 6;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write('I'); o.write('I'); tulis16le(o, 42); tulis32le(o, offsetIfd);
        tulis16le(o, jumlahTag);
        tagTiff(o, 256, 4, 1, w);
        tagTiff(o, 257, 4, 1, h);
        tagTiff(o, 258, 3, 3, offsetBit);
        tagTiff(o, 259, 3, 1, 1);
        tagTiff(o, 262, 3, 1, 2);
        tagTiff(o, 273, 4, 1, offsetData);
        tagTiff(o, 277, 3, 1, 3);
        tagTiff(o, 278, 4, 1, h);
        tagTiff(o, 279, 4, 1, w * h * 3);
        tulis32le(o, 0);
        tulis16le(o, 8); tulis16le(o, 8); tulis16le(o, 8);
        for (int p : argb) {
            o.write((p >> 16) & 0xFF); o.write((p >> 8) & 0xFF);
            o.write(p & 0xFF);
        }
        return o.toByteArray();
    }

    private static void tagTiff(ByteArrayOutputStream o, int kode, int tipe,
                                int hitung, int nilai) {
        tulis16le(o, kode); tulis16le(o, tipe); tulis32le(o, hitung);
        if (tipe == 3 && hitung == 1) { tulis16le(o, nilai); tulis16le(o, 0); }
        else tulis32le(o, nilai);
    }

    // ===== TGA =====

    static Gambar dekodeTga(byte[] d) {
        try {
            if (d.length < 18) return null;
            int panjangId = d[0] & 0xFF;
            int jenisPeta = d[1] & 0xFF;
            int jenis = d[2] & 0xFF;
            if (jenis != 1 && jenis != 2 && jenis != 3 && jenis != 9
                    && jenis != 10 && jenis != 11) return null;
            int awalPeta = u16le(d, 3), panjangPeta = u16le(d, 5);
            int bitPeta = d[7] & 0xFF;
            int w = u16le(d, 12), h = u16le(d, 14);
            int bit = d[16] & 0xFF;
            int deskriptor = d[17] & 0xFF;
            if (w == 0 || h == 0 || (bit != 8 && bit != 16 && bit != 24
                    && bit != 32)) return null;
            // Ekor TGA v2 memperkuat keyakinan; tanpa ekor tetap terima
            // bila ukuran data cocok.
            boolean adaEkor = d.length >= 26 && new String(d, d.length - 18,
                    16, StandardCharsets.US_ASCII)
                    .startsWith("TRUEVISION-XFILE");
            int i = 18 + panjangId;
            int[] palet = new int[Math.max(1, panjangPeta)];
            if (jenisPeta == 1) {
                int bytePeta = (bitPeta + 7) / 8;
                for (int k = 0; k < panjangPeta; k++) {
                    palet[k] = warnaTga(d, i + k * bytePeta, bitPeta);
                }
                i += panjangPeta * bytePeta;
            }
            if (!adaEkor && jenis < 9) {
                long perlu = (long) w * h * ((bit + 7) / 8);
                if (i + perlu > d.length) return null;
            }
            Gambar g = buat(w, h);
            boolean rle = jenis >= 9;
            int bytePiksel = (bit + 7) / 8;
            int terisi = 0;
            while (terisi < w * h && i < d.length) {
                int jumlah = 1;
                boolean paketRle = false;
                if (rle) {
                    int kepala = d[i++] & 0xFF;
                    jumlah = (kepala & 0x7F) + 1;
                    paketRle = (kepala & 0x80) != 0;
                }
                for (int k = 0; k < jumlah && terisi < w * h; k++) {
                    if (k == 0 || !paketRle) {
                        int p;
                        if (jenis == 1 || jenis == 9) {
                            int idx = bit == 8 ? d[i] & 0xFF : u16le(d, i);
                            p = idx - awalPeta >= 0
                                    && idx - awalPeta < palet.length
                                    ? palet[idx - awalPeta] : 0xFF000000;
                        } else if (jenis == 3 || jenis == 11) {
                            int v = d[i] & 0xFF;
                            p = 0xFF000000 | (v << 16) | (v << 8) | v;
                        } else {
                            p = warnaTga(d, i, bit);
                        }
                        g.argb[terisi] = p;
                        i += bytePiksel;
                    } else {
                        g.argb[terisi] = g.argb[terisi - 1];
                    }
                    terisi++;
                }
            }
            if ((deskriptor & 0x20) == 0) balikBaris(g); // asal bawah-kiri
            if ((deskriptor & 0x10) != 0) { // asal kanan: balik kolom
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w / 2; x++) {
                        int t = g.argb[y * w + x];
                        g.argb[y * w + x] = g.argb[y * w + w - 1 - x];
                        g.argb[y * w + w - 1 - x] = t;
                    }
            }
            return g;
        } catch (Exception e) {
            return null;
        }
    }

    private static int warnaTga(byte[] d, int o, int bit) {
        if (bit == 32)
            return ((d[o + 3] & 0xFF) << 24) | ((d[o + 2] & 0xFF) << 16)
                    | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
        if (bit == 24)
            return 0xFF000000 | ((d[o + 2] & 0xFF) << 16)
                    | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
        if (bit == 16) {
            int v = u16le(d, o);
            int r = ((v >> 10) & 0x1F) * 255 / 31;
            int g = ((v >> 5) & 0x1F) * 255 / 31;
            int b = (v & 0x1F) * 255 / 31;
            int a = (v & 0x8000) != 0 ? 255 : 0;
            return (a << 24) | (r << 16) | (g << 8) | b;
        }
        int v = d[o] & 0xFF;
        return 0xFF000000 | (v << 16) | (v << 8) | v;
    }

    public static byte[] enkodeTga(int[] argb, int w, int h) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0); o.write(0); o.write(2);
        for (int i = 0; i < 9; i++) o.write(0);
        tulis16le(o, w); tulis16le(o, h);
        o.write(32); o.write(0x28); // 8 bit alfa, asal atas-kiri
        for (int p : argb) {
            o.write(p & 0xFF); o.write((p >> 8) & 0xFF);
            o.write((p >> 16) & 0xFF); o.write((p >> 24) & 0xFF);
        }
        return o.toByteArray();
    }

    // ===== PCX =====

    static Gambar dekodePcx(byte[] d) throws Exception {
        if (d.length < 128 || (d[0] & 0xFF) != 0x0A)
            throw new Exception("bukan PCX");
        int pengkodean = d[2] & 0xFF;
        int bitPerBidang = d[3] & 0xFF;
        int xMin = u16le(d, 4), yMin = u16le(d, 6);
        int xMaks = u16le(d, 8), yMaks = u16le(d, 10);
        int bidang = d[65] & 0xFF;
        int bytePerBaris = u16le(d, 66);
        int w = xMaks - xMin + 1, h = yMaks - yMin + 1;
        Gambar g = buat(w, h);
        int totalBidang = bidang * bytePerBaris;
        byte[] baris = new byte[totalBidang];
        int i = 128;
        int[] palet = new int[256];
        // Palet 256 warna di ekor berkas (penanda 0x0C).
        if (d.length > 769 && (d[d.length - 769] & 0xFF) == 0x0C) {
            for (int k = 0; k < 256; k++) {
                int o = d.length - 768 + k * 3;
                palet[k] = 0xFF000000 | ((d[o] & 0xFF) << 16)
                        | ((d[o + 1] & 0xFF) << 8) | (d[o + 2] & 0xFF);
            }
        } else {
            for (int k = 0; k < 16; k++) {
                int o = 16 + k * 3;
                palet[k] = 0xFF000000 | ((d[o] & 0xFF) << 16)
                        | ((d[o + 1] & 0xFF) << 8) | (d[o + 2] & 0xFF);
            }
            for (int k = 16; k < 256; k++)
                palet[k] = 0xFF000000 | (k << 16) | (k << 8) | k;
        }
        for (int y = 0; y < h; y++) {
            int terisi = 0;
            while (terisi < totalBidang && i < d.length) {
                int b = d[i++] & 0xFF;
                if (pengkodean == 1 && (b & 0xC0) == 0xC0) {
                    int jumlah = b & 0x3F;
                    int nilai = i < d.length ? d[i++] & 0xFF : 0;
                    for (int k = 0; k < jumlah && terisi < totalBidang; k++)
                        baris[terisi++] = (byte) nilai;
                } else {
                    baris[terisi++] = (byte) b;
                }
            }
            for (int x = 0; x < w; x++) {
                int p;
                if (bidang >= 3 && bitPerBidang == 8) {
                    int r = baris[x] & 0xFF;
                    int gg = baris[bytePerBaris + x] & 0xFF;
                    int b = baris[2 * bytePerBaris + x] & 0xFF;
                    p = 0xFF000000 | (r << 16) | (gg << 8) | b;
                } else if (bidang == 1 && bitPerBidang == 8) {
                    p = palet[baris[x] & 0xFF];
                } else if (bitPerBidang == 1) {
                    int idx = 0;
                    for (int bidangKe = 0; bidangKe < bidang; bidangKe++) {
                        int b = baris[bidangKe * bytePerBaris + x / 8] & 0xFF;
                        if (((b >> (7 - x % 8)) & 1) != 0) idx |= 1 << bidangKe;
                    }
                    p = palet[idx];
                } else {
                    throw new Exception("PCX bidang " + bidang + " bit "
                            + bitPerBidang + " belum didukung");
                }
                g.argb[y * w + x] = p;
            }
        }
        return g;
    }

    // ===== ICO/CUR (entri BMP atau PNG) =====

    static Gambar dekodeIco(byte[] d) throws Exception {
        if (d.length < 6) throw new Exception("bukan ICO");
        int jumlah = u16le(d, 4);
        int terbaik = -1, ukuranTerbaik = -1;
        for (int i = 0; i < jumlah; i++) {
            int o = 6 + i * 16;
            if (o + 16 > d.length) break;
            int w = d[o] == 0 ? 256 : d[o] & 0xFF;
            int h = d[o + 1] == 0 ? 256 : d[o + 1] & 0xFF;
            if (w * h > ukuranTerbaik) { ukuranTerbaik = w * h; terbaik = o; }
        }
        if (terbaik < 0) throw new Exception("ICO kosong");
        int ukuran = (int) u32le(d, terbaik + 8);
        int offset = (int) u32le(d, terbaik + 12);
        byte[] entri = Arrays.copyOfRange(d, offset,
                Math.min(d.length, offset + ukuran));
        if (entri.length >= 4 && (entri[0] & 0xFF) == 0x89
                && entri[1] == 'P') {
            // PNG di dalam ICO: serahkan ke BitmapFactory lewat penanda
            // khusus — mesin murni tidak mendekode PNG.
            throw new Exception("ICO berisi PNG");
        }
        // Entri BMP ICO: kepala DIB tanpa kepala berkas, tinggi ganda
        // (gambar + masker AND). Bungkus jadi BMP biasa lalu dekode.
        int ukuranKepala = (int) u32le(entri, 0);
        int w = (int) u32le(entri, 4);
        int hGanda = (int) u32le(entri, 8);
        int bit = u16le(entri, 14);
        int h = Math.abs(hGanda) / 2;
        byte[] bmp = new byte[14 + entri.length];
        bmp[0] = 'B'; bmp[1] = 'M';
        tulis32leKe(bmp, 2, bmp.length);
        int warnaPalet = bit <= 8 ? 1 << bit : 0;
        tulis32leKe(bmp, 10, 14 + ukuranKepala + warnaPalet * 4);
        System.arraycopy(entri, 0, bmp, 14, entri.length);
        tulis32leKe(bmp, 14 + 8, h); // tinggi sebenarnya, asal bawah
        Gambar g = dekodeBmp(bmp);
        // Masker AND sesudah piksel: bit 1 = transparan (untuk bit<32).
        if (bit < 32) {
            int bytePiksel = ((w * bit + 31) / 32) * 4 * h;
            int awalMasker = ukuranKepala + warnaPalet * 4 + bytePiksel;
            int byteMaskerBaris = ((w + 31) / 32) * 4;
            for (int y = 0; y < h; y++) {
                int barisMasker = h - 1 - y;
                for (int x = 0; x < w; x++) {
                    int o = awalMasker + barisMasker * byteMaskerBaris + x / 8;
                    if (o < entri.length
                            && ((entri[o] >> (7 - x % 8)) & 1) != 0)
                        g.argb[y * w + x] &= 0x00FFFFFF;
                }
            }
        }
        return g;
    }

    /** Byte PNG di dalam ICO (entri terbesar), null bila entri BMP. */
    public static byte[] pngDalamIco(byte[] d) {
        try {
            if (d.length < 6) return null;
            int jumlah = u16le(d, 4);
            int terbaik = -1, ukuranTerbaik = -1;
            for (int i = 0; i < jumlah; i++) {
                int o = 6 + i * 16;
                if (o + 16 > d.length) break;
                int w = d[o] == 0 ? 256 : d[o] & 0xFF;
                int h = d[o + 1] == 0 ? 256 : d[o + 1] & 0xFF;
                if (w * h > ukuranTerbaik) {
                    ukuranTerbaik = w * h; terbaik = o;
                }
            }
            if (terbaik < 0) return null;
            int ukuran = (int) u32le(d, terbaik + 8);
            int offset = (int) u32le(d, terbaik + 12);
            if (offset + 4 > d.length || (d[offset] & 0xFF) != 0x89
                    || d[offset + 1] != 'P') return null;
            return Arrays.copyOfRange(d, offset,
                    Math.min(d.length, offset + ukuran));
        } catch (Exception e) {
            return null;
        }
    }

    // ===== XBM / XPM =====

    static Gambar dekodeXbm(byte[] d) throws Exception {
        String s = new String(d, StandardCharsets.US_ASCII);
        int w = angkaSesudah(s, "_width");
        int h = angkaSesudah(s, "_height");
        Gambar g = buat(w, h);
        int kurung = s.indexOf('{');
        String isi = kurung < 0 ? s : s.substring(kurung);
        List<Integer> byteDaftar = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("0[xX][0-9a-fA-F]+").matcher(isi);
        while (m.find()) byteDaftar.add(Integer.parseInt(
                m.group().substring(2), 16));
        int bytePerBaris = (w + 7) / 8;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int idx = y * bytePerBaris + x / 8;
                int b = idx < byteDaftar.size() ? byteDaftar.get(idx) : 0;
                int v = ((b >> (x % 8)) & 1) != 0 ? 0 : 255;
                g.argb[y * w + x] = 0xFF000000 | (v << 16) | (v << 8) | v;
            }
        return g;
    }

    private static int angkaSesudah(String s, String kata) throws Exception {
        int i = s.indexOf(kata);
        if (i < 0) throw new Exception("XBM tanpa " + kata);
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\d+").matcher(s.substring(i + kata.length()));
        if (!m.find()) throw new Exception("XBM rusak");
        return Integer.parseInt(m.group());
    }

    static Gambar dekodeXpm(byte[] d) throws Exception {
        String s = new String(d, StandardCharsets.UTF_8);
        List<String> barisKutip = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\"([^\"]*)\"").matcher(s);
        while (m.find()) barisKutip.add(m.group(1));
        if (barisKutip.isEmpty()) throw new Exception("XPM kosong");
        String[] kepala = barisKutip.get(0).trim().split("\\s+");
        int w = Integer.parseInt(kepala[0]);
        int h = Integer.parseInt(kepala[1]);
        int jumlahWarna = Integer.parseInt(kepala[2]);
        int perPiksel = Integer.parseInt(kepala[3]);
        Map<String, Integer> warna = new HashMap<>();
        for (int i = 0; i < jumlahWarna && 1 + i < barisKutip.size(); i++) {
            String baris = barisKutip.get(1 + i);
            String kunci = baris.substring(0, perPiksel);
            String sisa = baris.substring(perPiksel).trim();
            int nilai = 0xFF000000;
            java.util.regex.Matcher cm = java.util.regex.Pattern
                    .compile("c\\s+(#[0-9a-fA-F]+|\\S+)").matcher(sisa);
            if (cm.find()) {
                String c = cm.group(1);
                if (c.startsWith("#")) {
                    String hex = c.substring(1);
                    if (hex.length() == 6)
                        nilai = 0xFF000000 | Integer.parseInt(hex, 16);
                    else if (hex.length() == 3) {
                        int r = Integer.parseInt(hex.substring(0, 1), 16) * 17;
                        int gg = Integer.parseInt(hex.substring(1, 2), 16) * 17;
                        int b = Integer.parseInt(hex.substring(2, 3), 16) * 17;
                        nilai = 0xFF000000 | (r << 16) | (gg << 8) | b;
                    }
                } else if (c.equalsIgnoreCase("none")) {
                    nilai = 0;
                } else {
                    nilai = warnaNamaXpm(c);
                }
            }
            warna.put(kunci, nilai);
        }
        Gambar g = buat(w, h);
        for (int y = 0; y < h; y++) {
            int idx = 1 + jumlahWarna + y;
            String baris = idx < barisKutip.size() ? barisKutip.get(idx) : "";
            for (int x = 0; x < w; x++) {
                String kunci = baris.length() >= (x + 1) * perPiksel
                        ? baris.substring(x * perPiksel, (x + 1) * perPiksel)
                        : "";
                Integer nilai = warna.get(kunci);
                g.argb[y * w + x] = nilai == null ? 0xFF000000 : nilai;
            }
        }
        return g;
    }

    private static int warnaNamaXpm(String nama) {
        switch (nama.toLowerCase(java.util.Locale.US)) {
            case "black": return 0xFF000000;
            case "white": return 0xFFFFFFFF;
            case "red": return 0xFFFF0000;
            case "green": return 0xFF00FF00;
            case "blue": return 0xFF0000FF;
            case "yellow": return 0xFFFFFF00;
            case "cyan": return 0xFF00FFFF;
            case "magenta": return 0xFFFF00FF;
            case "gray": case "grey": return 0xFF808080;
            default: return 0xFF000000;
        }
    }

    // ===== DDS (tanpa kompresi + BC1/BC2/BC3) =====

    static Gambar dekodeDds(byte[] d) throws Exception {
        if (d.length < 128 || d[0] != 'D' || d[1] != 'D' || d[2] != 'S')
            throw new Exception("bukan DDS");
        int h = (int) u32le(d, 12), w = (int) u32le(d, 16);
        int benderaFormat = (int) u32le(d, 80);
        String fourcc = new String(d, 84, 4, StandardCharsets.US_ASCII);
        Gambar g = buat(w, h);
        int i = 128;
        if (fourcc.equals("DX10")) i += 20;
        if ((benderaFormat & 0x4) != 0) { // DDPF_FOURCC
            if (fourcc.equals("DXT1")) dekodeBc(d, i, g, 1);
            else if (fourcc.equals("DXT3")) dekodeBc(d, i, g, 2);
            else if (fourcc.equals("DXT5")) dekodeBc(d, i, g, 3);
            else throw new Exception("DDS " + fourcc + " belum didukung");
            return g;
        }
        int bit = (int) u32le(d, 88);
        long maskR = u32le(d, 92), maskG = u32le(d, 96);
        long maskB = u32le(d, 100), maskA = u32le(d, 104);
        int bytePiksel = bit / 8;
        if (bytePiksel != 2 && bytePiksel != 3 && bytePiksel != 4)
            throw new Exception("DDS " + bit + " bit belum didukung");
        for (int p = 0; p < w * h; p++) {
            long v = 0;
            for (int k = bytePiksel - 1; k >= 0; k--)
                v = (v << 8) | (d[i + p * bytePiksel + k] & 0xFF);
            int a = maskA == 0 ? 255 : kanalMask(v, maskA);
            g.argb[p] = (a << 24) | (kanalMask(v, maskR) << 16)
                    | (kanalMask(v, maskG) << 8) | kanalMask(v, maskB);
        }
        return g;
    }

    private static void dekodeBc(byte[] d, int mulai, Gambar g, int jenis) {
        int ukuranBlok = jenis == 1 ? 8 : 16;
        int i = mulai;
        for (int by = 0; by < g.tinggi; by += 4) {
            for (int bx = 0; bx < g.lebar; bx += 4) {
                if (i + ukuranBlok > d.length) return;
                int[] alfa = new int[16];
                Arrays.fill(alfa, 255);
                int o = i;
                if (jenis == 2) { // BC2: alfa 4 bit per piksel
                    for (int p = 0; p < 16; p++) {
                        int b = d[o + p / 2] & 0xFF;
                        alfa[p] = ((p % 2 == 0 ? b & 0xF : b >> 4) * 255) / 15;
                    }
                    o += 8;
                } else if (jenis == 3) { // BC3: alfa terinterpolasi
                    int a0 = d[o] & 0xFF, a1 = d[o + 1] & 0xFF;
                    int[] tabel = new int[8];
                    tabel[0] = a0; tabel[1] = a1;
                    if (a0 > a1) {
                        for (int k = 1; k <= 6; k++)
                            tabel[1 + k] = ((7 - k) * a0 + k * a1) / 7;
                    } else {
                        for (int k = 1; k <= 4; k++)
                            tabel[1 + k] = ((5 - k) * a0 + k * a1) / 5;
                        tabel[6] = 0; tabel[7] = 255;
                    }
                    long bitAlfa = 0;
                    for (int k = 5; k >= 0; k--)
                        bitAlfa = (bitAlfa << 8) | (d[o + 2 + k] & 0xFF);
                    for (int p = 0; p < 16; p++)
                        alfa[p] = tabel[(int) ((bitAlfa >> (p * 3)) & 7)];
                    o += 8;
                }
                int c0 = u16le(d, o), c1 = u16le(d, o + 2);
                int[] warna = new int[4];
                warna[0] = rgb565(c0);
                warna[1] = rgb565(c1);
                if (c0 > c1 || jenis != 1) {
                    warna[2] = campur565(warna[0], warna[1], 2, 1);
                    warna[3] = campur565(warna[0], warna[1], 1, 2);
                } else {
                    warna[2] = campur565(warna[0], warna[1], 1, 1);
                    warna[3] = 0; // transparan BC1
                }
                long indeks = u32le(d, o + 4);
                for (int p = 0; p < 16; p++) {
                    int x = bx + p % 4, y = by + p / 4;
                    if (x >= g.lebar || y >= g.tinggi) continue;
                    int idx = (int) ((indeks >> (p * 2)) & 3);
                    int warnaPiksel = warna[idx];
                    int a = jenis == 1 && idx == 3 && c0 <= c1
                            ? 0 : alfa[p];
                    g.argb[y * g.lebar + x] = (a << 24)
                            | (warnaPiksel & 0xFFFFFF);
                }
                i += ukuranBlok;
            }
        }
    }

    private static int rgb565(int v) {
        int r = ((v >> 11) & 0x1F) * 255 / 31;
        int g = ((v >> 5) & 0x3F) * 255 / 63;
        int b = (v & 0x1F) * 255 / 31;
        return (r << 16) | (g << 8) | b;
    }

    private static int campur565(int a, int b, int bobotA, int bobotB) {
        int total = bobotA + bobotB;
        int r = (((a >> 16) & 0xFF) * bobotA + ((b >> 16) & 0xFF) * bobotB)
                / total;
        int g = (((a >> 8) & 0xFF) * bobotA + ((b >> 8) & 0xFF) * bobotB)
                / total;
        int bb = ((a & 0xFF) * bobotA + (b & 0xFF) * bobotB) / total;
        return (r << 16) | (g << 8) | bb;
    }

    // ===== Pembantu biner =====

    static int u16le(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8);
    }

    static long u32le(byte[] d, int o) {
        return (d[o] & 0xFFL) | ((d[o + 1] & 0xFFL) << 8)
                | ((d[o + 2] & 0xFFL) << 16) | ((d[o + 3] & 0xFFL) << 24);
    }

    private static int u16(byte[] d, int o, boolean le) {
        return le ? u16le(d, o) : ((d[o] & 0xFF) << 8) | (d[o + 1] & 0xFF);
    }

    private static long u32(byte[] d, int o, boolean le) {
        return le ? u32le(d, o)
                : ((long) (d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16)
                        | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }

    private static void tulis16le(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF);
    }

    private static void tulis32le(ByteArrayOutputStream o, long v) {
        o.write((int) (v & 0xFF)); o.write((int) ((v >> 8) & 0xFF));
        o.write((int) ((v >> 16) & 0xFF)); o.write((int) ((v >> 24) & 0xFF));
    }

    private static void tulis32leKe(byte[] d, int o, long v) {
        d[o] = (byte) v; d[o + 1] = (byte) (v >> 8);
        d[o + 2] = (byte) (v >> 16); d[o + 3] = (byte) (v >> 24);
    }
}
