package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dekoder TGA/PCX/ICO tulisan sendiri. */
final class MesinGambarTgaPcxIco {
    private MesinGambarTgaPcxIco() {}

    // ===== TGA =====

    static MesinGambarFormat.Gambar dekodeTga(byte[] d) {
        try {
            if (d.length < 18) return null;
            int panjangId = d[0] & 0xFF;
            int jenisPeta = d[1] & 0xFF;
            int jenis = d[2] & 0xFF;
            if (jenis != 1 && jenis != 2 && jenis != 3 && jenis != 9
                    && jenis != 10 && jenis != 11) return null;
            int awalPeta = MesinGambarFormat.u16le(d, 3), panjangPeta = MesinGambarFormat.u16le(d, 5);
            int bitPeta = d[7] & 0xFF;
            int w = MesinGambarFormat.u16le(d, 12), h = MesinGambarFormat.u16le(d, 14);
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
            MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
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
                            int idx = bit == 8 ? d[i] & 0xFF : MesinGambarFormat.u16le(d, i);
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
            if ((deskriptor & 0x20) == 0) MesinGambarBmpPnm.balikBaris(g); // asal bawah-kiri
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

    static int warnaTga(byte[] d, int o, int bit) {
        if (bit == 32)
            return ((d[o + 3] & 0xFF) << 24) | ((d[o + 2] & 0xFF) << 16)
                    | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
        if (bit == 24)
            return 0xFF000000 | ((d[o + 2] & 0xFF) << 16)
                    | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
        if (bit == 16) {
            int v = MesinGambarFormat.u16le(d, o);
            int r = ((v >> 10) & 0x1F) * 255 / 31;
            int g = ((v >> 5) & 0x1F) * 255 / 31;
            int b = (v & 0x1F) * 255 / 31;
            int a = (v & 0x8000) != 0 ? 255 : 0;
            return (a << 24) | (r << 16) | (g << 8) | b;
        }
        int v = d[o] & 0xFF;
        return 0xFF000000 | (v << 16) | (v << 8) | v;
    }

    static byte[] enkodeTga(int[] argb, int w, int h) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0); o.write(0); o.write(2);
        for (int i = 0; i < 9; i++) o.write(0);
        MesinGambarFormat.tulis16le(o, w); MesinGambarFormat.tulis16le(o, h);
        o.write(32); o.write(0x28); // 8 bit alfa, asal atas-kiri
        for (int p : argb) {
            o.write(p & 0xFF); o.write((p >> 8) & 0xFF);
            o.write((p >> 16) & 0xFF); o.write((p >> 24) & 0xFF);
        }
        return o.toByteArray();
    }

    // ===== PCX =====

    static MesinGambarFormat.Gambar dekodePcx(byte[] d) throws Exception {
        if (d.length < 128 || (d[0] & 0xFF) != 0x0A)
            throw new Exception("bukan PCX");
        int pengkodean = d[2] & 0xFF;
        int bitPerBidang = d[3] & 0xFF;
        int xMin = MesinGambarFormat.u16le(d, 4), yMin = MesinGambarFormat.u16le(d, 6);
        int xMaks = MesinGambarFormat.u16le(d, 8), yMaks = MesinGambarFormat.u16le(d, 10);
        int bidang = d[65] & 0xFF;
        int bytePerBaris = MesinGambarFormat.u16le(d, 66);
        int w = xMaks - xMin + 1, h = yMaks - yMin + 1;
        MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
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

    static MesinGambarFormat.Gambar dekodeIco(byte[] d) throws Exception {
        if (d.length < 6) throw new Exception("bukan ICO");
        int jumlah = MesinGambarFormat.u16le(d, 4);
        int terbaik = -1, ukuranTerbaik = -1;
        for (int i = 0; i < jumlah; i++) {
            int o = 6 + i * 16;
            if (o + 16 > d.length) break;
            int w = d[o] == 0 ? 256 : d[o] & 0xFF;
            int h = d[o + 1] == 0 ? 256 : d[o + 1] & 0xFF;
            if (w * h > ukuranTerbaik) { ukuranTerbaik = w * h; terbaik = o; }
        }
        if (terbaik < 0) throw new Exception("ICO kosong");
        int ukuran = (int) MesinGambarFormat.u32le(d, terbaik + 8);
        int offset = (int) MesinGambarFormat.u32le(d, terbaik + 12);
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
        int ukuranKepala = (int) MesinGambarFormat.u32le(entri, 0);
        int w = (int) MesinGambarFormat.u32le(entri, 4);
        int hGanda = (int) MesinGambarFormat.u32le(entri, 8);
        int bit = MesinGambarFormat.u16le(entri, 14);
        int h = Math.abs(hGanda) / 2;
        byte[] bmp = new byte[14 + entri.length];
        bmp[0] = 'B'; bmp[1] = 'M';
        MesinGambarFormat.tulis32leKe(bmp, 2, bmp.length);
        int warnaPalet = bit <= 8 ? 1 << bit : 0;
        MesinGambarFormat.tulis32leKe(bmp, 10, 14 + ukuranKepala + warnaPalet * 4);
        System.arraycopy(entri, 0, bmp, 14, entri.length);
        MesinGambarFormat.tulis32leKe(bmp, 14 + 8, h); // tinggi sebenarnya, asal bawah
        MesinGambarFormat.Gambar g = MesinGambarBmpPnm.dekodeBmp(bmp);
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
    static byte[] pngDalamIco(byte[] d) {
        try {
            if (d.length < 6) return null;
            int jumlah = MesinGambarFormat.u16le(d, 4);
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
            int ukuran = (int) MesinGambarFormat.u32le(d, terbaik + 8);
            int offset = (int) MesinGambarFormat.u32le(d, terbaik + 12);
            if (offset + 4 > d.length || (d[offset] & 0xFF) != 0x89
                    || d[offset + 1] != 'P') return null;
            return Arrays.copyOfRange(d, offset,
                    Math.min(d.length, offset + ukuran));
        } catch (Exception e) {
            return null;
        }
    }
}
