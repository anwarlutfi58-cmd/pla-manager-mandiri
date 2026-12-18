package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dekoder/enkoder GIF tulisan sendiri. */
final class MesinGambarGif {
    private MesinGambarGif() {}

    // ===== GIF (bingkai pertama) + enkoder GIF =====

    static MesinGambarFormat.Gambar dekodeGif(byte[] d) throws Exception {
        if (d.length < 13 || d[0] != 'G' || d[1] != 'I' || d[2] != 'F')
            throw new Exception("bukan GIF");
        int wLayar = MesinGambarFormat.u16le(d, 6), hLayar = MesinGambarFormat.u16le(d, 8);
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
            int x0 = MesinGambarFormat.u16le(d, i), y0 = MesinGambarFormat.u16le(d, i + 2);
            int w = MesinGambarFormat.u16le(d, i + 4), h = MesinGambarFormat.u16le(d, i + 6);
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
            MesinGambarFormat.Gambar g = MesinGambarFormat.buat(Math.max(wLayar, x0 + w), Math.max(hLayar, y0 + h));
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

    static int[] urutanBarisGif(int h, boolean selang) {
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

    static int[] bacaPaletGif(byte[] d, int mulai, int jumlah) {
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

    static int lewatiSubBlok(byte[] d, int i) {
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

    static int bacaBitLsb(byte[] d, int posisiBit, int lebar) {
        int nilai = 0;
        for (int i = 0; i < lebar; i++) {
            int bit = posisiBit + i;
            if (bit / 8 >= d.length) return -1;
            if (((d[bit / 8] >> (bit % 8)) & 1) != 0) nilai |= 1 << i;
        }
        return nilai;
    }

    /** Enkoder GIF satu bingkai, palet potong-tengah (median cut) 256. */
    static byte[] enkodeGif(int[] argb, int w, int h) {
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
        MesinGambarFormat.tulis16le(o, w); MesinGambarFormat.tulis16le(o, h);
        o.write(0xF7); o.write(0); o.write(0);
        for (int warna : palet) {
            o.write((warna >> 16) & 0xFF); o.write((warna >> 8) & 0xFF);
            o.write(warna & 0xFF);
        }
        o.write(0x2C);
        MesinGambarFormat.tulis16le(o, 0); MesinGambarFormat.tulis16le(o, 0); MesinGambarFormat.tulis16le(o, w); MesinGambarFormat.tulis16le(o, h);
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

    static int terdekatPalet(int[] palet, int rgb) {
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

    static int[] paletMedianCut(int[] argb) {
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

    static void tulisKodeGif(ByteArrayOutputStream o,
                                     long[] keadaan, int kode, int lebar) {
        keadaan[0] |= (long) kode << keadaan[1];
        keadaan[1] += lebar;
        while (keadaan[1] >= 8) {
            o.write((int) (keadaan[0] & 0xFF));
            keadaan[0] >>= 8;
            keadaan[1] -= 8;
        }
    }
}
