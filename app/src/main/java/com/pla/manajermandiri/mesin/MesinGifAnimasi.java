package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * GIF animasi semua bingkai tulisan sendiri: komposit layar
 * logis penuh per bingkai, cara buang (disposal) 0-3, jeda,
 * transparansi, palet lokal/global, selang, dan pengulangan
 * NETSCAPE2.0. LZW memakai MesinGambarFormat.dekodeLzwGif.
 */
public final class MesinGifAnimasi {
    private MesinGifAnimasi() {}

    public static final class Bingkai {
        public MesinGambarFormat.Gambar gambar;
        public int jedaMs;
    }

    public static final class Hasil {
        public int lebar, tinggi, ulang; // ulang 0 = tanpa henti
        public final List<Bingkai> bingkai = new ArrayList<>();
    }

    public static Hasil dekode(byte[] d) throws Exception {
        if (d.length < 13 || d[0] != 'G' || d[1] != 'I' || d[2] != 'F')
            throw new Exception("bukan GIF");
        Hasil hasil = new Hasil();
        hasil.lebar = MesinGambarFormat.u16le(d, 6);
        hasil.tinggi = MesinGambarFormat.u16le(d, 8);
        if (hasil.lebar <= 0 || hasil.tinggi <= 0
                || (long) hasil.lebar * hasil.tinggi > 60_000_000)
            throw new Exception("ukuran GIF tidak wajar");
        int kemas = d[10] & 0xFF;
        int i = 13;
        int[] paletGlobal = null;
        if ((kemas & 0x80) != 0) {
            int jumlah = 1 << ((kemas & 7) + 1);
            paletGlobal = bacaPalet(d, i, jumlah);
            i += jumlah * 3;
        }
        int[] kanvas = new int[hasil.lebar * hasil.tinggi];
        int[] sebelumBuang = null;
        int transparan = -1, jedaMs = 0, buang = 0;
        int buangX = 0, buangY = 0, buangW = 0, buangH = 0;
        int buangTertunda = 0;
        int latar = 0;
        while (i < d.length) {
            int penanda = d[i++] & 0xFF;
            if (penanda == 0x3B) break;
            if (penanda == 0x21) {
                if (i >= d.length) break;
                int label = d[i++] & 0xFF;
                if (label == 0xF9) {
                    int ukuran = d[i] & 0xFF;
                    if (ukuran >= 4) {
                        int bendera = d[i + 1] & 0xFF;
                        buang = (bendera >> 2) & 7;
                        jedaMs = MesinGambarFormat.u16le(d, i + 2) * 10;
                        transparan = (bendera & 1) != 0
                                ? d[i + 4] & 0xFF : -1;
                    }
                    i += 1 + ukuran;
                    if (i < d.length && d[i] == 0) i++;
                } else if (label == 0xFF) {
                    int ukuran = d[i] & 0xFF;
                    String aplikasi = new String(d, i + 1,
                            Math.min(ukuran, d.length - i - 1),
                            java.nio.charset.StandardCharsets.US_ASCII);
                    i += 1 + ukuran;
                    // Sub-blok: NETSCAPE2.0 berisi [1, ulangLo, ulangHi]
                    while (i < d.length) {
                        int n = d[i++] & 0xFF;
                        if (n == 0) break;
                        if (aplikasi.startsWith("NETSCAPE") && n >= 3
                                && d[i] == 1)
                            hasil.ulang = MesinGambarFormat.u16le(d, i + 1);
                        i += n;
                    }
                } else {
                    i = lewatiSubBlok(d, i);
                }
                continue;
            }
            if (penanda != 0x2C) throw new Exception("GIF rusak");
            int x0 = MesinGambarFormat.u16le(d, i);
            int y0 = MesinGambarFormat.u16le(d, i + 2);
            int w = MesinGambarFormat.u16le(d, i + 4);
            int h = MesinGambarFormat.u16le(d, i + 6);
            int kemasGambar = d[i + 8] & 0xFF;
            i += 9;
            int[] palet = paletGlobal;
            if ((kemasGambar & 0x80) != 0) {
                int jumlah = 1 << ((kemasGambar & 7) + 1);
                palet = bacaPalet(d, i, jumlah);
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
            // Terapkan pembuangan bingkai sebelumnya.
            if (buangTertunda == 3 && sebelumBuang != null) {
                kanvas = sebelumBuang.clone();
            } else if (buangTertunda == 2) {
                for (int y = buangY; y < buangY + buangH; y++)
                    for (int x = buangX; x < buangX + buangW; x++)
                        if (x < hasil.lebar && y < hasil.tinggi)
                            kanvas[y * hasil.lebar + x] = latar;
            }
            sebelumBuang = kanvas.clone();
            int[] indeks = MesinGambarFormat.dekodeLzwGif(
                    data.toByteArray(), kodeMin, w * h);
            boolean selang = (kemasGambar & 0x40) != 0;
            int[] urutan = urutanBaris(h, selang);
            for (int y = 0; y < h; y++) {
                int tujuanY = y0 + urutan[y];
                if (tujuanY >= hasil.tinggi) continue;
                for (int x = 0; x < w; x++) {
                    int tujuanX = x0 + x;
                    if (tujuanX >= hasil.lebar) continue;
                    int idx = indeks[y * w + x];
                    if (idx == transparan) continue;
                    kanvas[tujuanY * hasil.lebar + tujuanX] =
                            idx < palet.length ? palet[idx] : 0xFF000000;
                }
            }
            Bingkai b = new Bingkai();
            b.gambar = new MesinGambarFormat.Gambar(hasil.lebar,
                    hasil.tinggi);
            b.gambar.argb = kanvas.clone();
            b.jedaMs = jedaMs;
            hasil.bingkai.add(b);
            buangX = x0; buangY = y0; buangW = w; buangH = h;
            buangTertunda = buang;
            buang = 0;
            jedaMs = 0;
            transparan = -1;
            if (hasil.bingkai.size() > 10000)
                throw new Exception("GIF terlalu banyak bingkai");
        }
        if (hasil.bingkai.isEmpty())
            throw new Exception("bingkai GIF tidak ditemukan");
        return hasil;
    }

    private static int[] urutanBaris(int h, boolean selang) {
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

    private static int[] bacaPalet(byte[] d, int mulai, int jumlah) {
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
}
