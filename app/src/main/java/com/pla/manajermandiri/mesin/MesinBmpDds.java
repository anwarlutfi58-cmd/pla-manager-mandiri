package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Varian BMP dan DDS yang belum ditangani MesinGambarFormat:
 * BMP BI_JPEG/BI_PNG (data JPEG/PNG utuh di dalam BMP), BMP
 * 2-bit dan kepala OS/2 16/64-byte, DDS BC4/BC5 (ATI1/ATI2),
 * DDS DX10 BC4/BC5/BC6H/BC7, DDS luminansi/alfa dan float16.
 * BC6H/BC7 di MesinBc67. Null bila bukan varian berkas ini.
 */
final class MesinBmpDds {
    private MesinBmpDds() {}

    static MesinGambarFormat.Gambar dekode(byte[] d) throws Exception {
        if (d.length >= 2 && d[0] == 'B' && d[1] == 'M')
            return dekodeBmpLanjut(d);
        if (d.length >= 4 && d[0] == 'D' && d[1] == 'D'
                && d[2] == 'S' && d[3] == ' ')
            return dekodeDdsLanjut(d);
        return null;
    }

    // ===== BMP lanjut =====

    private static MesinGambarFormat.Gambar dekodeBmpLanjut(byte[] d)
            throws Exception {
        if (d.length < 26) return null;
        int offsetPiksel = (int) u32le(d, 10);
        int ukuranKepala = (int) u32le(d, 14);
        // Kepala OS/2 2.x 16/64 byte: dimensi 32-bit, bit di 24.
        if (ukuranKepala == 16 || ukuranKepala == 64) {
            int w = (int) u32le(d, 18), h = (int) u32le(d, 22);
            int bit = u16le(d, 24);
            if (bit == 24 && w > 0 && h != 0) {
                boolean atasDulu = h < 0;
                h = Math.abs(h);
                MesinGambarFormat.Gambar g = buat(w, h);
                int bytePerBaris = ((w * 24 + 31) / 32) * 4;
                for (int y = 0; y < h; y++) {
                    int baris = atasDulu ? y : h - 1 - y;
                    int awal = offsetPiksel + baris * bytePerBaris;
                    for (int x = 0; x < w; x++) {
                        int o = awal + x * 3;
                        if (o + 2 >= d.length) break;
                        g.argb[y * w + x] = 0xFF000000
                                | ((d[o + 2] & 0xFF) << 16)
                                | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
                    }
                }
                return g;
            }
            return null;
        }
        if (ukuranKepala < 40 || d.length < 54) return null;
        int kompresi = (int) u32le(d, 30);
        int bit = u16le(d, 28);
        if (kompresi == 4) { // BI_JPEG: JPEG utuh di offset piksel
            return MesinJpeg.dekode(Arrays.copyOfRange(d, offsetPiksel,
                    d.length));
        }
        if (kompresi == 5) { // BI_PNG
            return MesinPng.dekode(Arrays.copyOfRange(d, offsetPiksel,
                    d.length));
        }
        if (bit == 2 && kompresi == 0) {
            int w = (int) u32le(d, 18), hMentah = (int) u32le(d, 22);
            boolean atasDulu = hMentah < 0;
            int h = Math.abs(hMentah);
            int warnaPalet = (int) u32le(d, 46);
            if (warnaPalet == 0) warnaPalet = 4;
            int[] palet = new int[4];
            Arrays.fill(palet, 0xFF000000);
            for (int i = 0; i < Math.min(4, warnaPalet); i++) {
                int o = 14 + ukuranKepala + i * 4;
                if (o + 2 < d.length)
                    palet[i] = 0xFF000000 | ((d[o + 2] & 0xFF) << 16)
                            | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
            }
            MesinGambarFormat.Gambar g = buat(w, h);
            int bytePerBaris = ((w * 2 + 31) / 32) * 4;
            for (int y = 0; y < h; y++) {
                int baris = atasDulu ? y : h - 1 - y;
                int awal = offsetPiksel + baris * bytePerBaris;
                for (int x = 0; x < w; x++) {
                    int b = d[awal + x / 4] & 0xFF;
                    g.argb[y * w + x] = palet[(b >> (6 - 2 * (x % 4))) & 3];
                }
            }
            return g;
        }
        return null; // varian biasa ditangani MesinGambarFormat
    }

    // ===== DDS lanjut =====

    private static MesinGambarFormat.Gambar dekodeDdsLanjut(byte[] d)
            throws Exception {
        if (d.length < 128) return null;
        int h = (int) u32le(d, 12), w = (int) u32le(d, 16);
        int benderaFormat = (int) u32le(d, 80);
        String fourcc = new String(d, 84, 4, StandardCharsets.US_ASCII);
        int i = 128;
        if (fourcc.equals("DX10")) {
            if (d.length < 148) throw new Exception("DDS DX10 terpotong");
            int formatDxgi = (int) u32le(d, 128);
            i += 20;
            MesinGambarFormat.Gambar g = buat(w, h);
            switch (formatDxgi) {
                case 80: case 81: // BC4_UNORM/SNORM
                    dekodeBc4(d, i, g, formatDxgi == 81, false);
                    return g;
                case 83: case 84: // BC5_UNORM/SNORM
                    dekodeBc5(d, i, g, formatDxgi == 84);
                    return g;
                case 95: case 96: // BC6H_UF16/SF16
                    MesinBc67.dekodeBc6h(d, i, g, formatDxgi == 96);
                    return g;
                case 98: case 99: // BC7_UNORM/SRGB
                    MesinBc67.dekodeBc7(d, i, g);
                    return g;
                case 71: case 72: case 73: case 74: // BC1/BC2/BC3 DX10
                    return null;
                case 28: case 29: // R8G8B8A8
                    for (int p = 0; p < w * h; p++) {
                        int o = i + p * 4;
                        g.argb[p] = ((d[o + 3] & 0xFF) << 24)
                                | ((d[o] & 0xFF) << 16)
                                | ((d[o + 1] & 0xFF) << 8) | (d[o + 2] & 0xFF);
                    }
                    return g;
                case 87: // B8G8R8A8
                    for (int p = 0; p < w * h; p++) {
                        int o = i + p * 4;
                        g.argb[p] = ((d[o + 3] & 0xFF) << 24)
                                | ((d[o + 2] & 0xFF) << 16)
                                | ((d[o + 1] & 0xFF) << 8) | (d[o] & 0xFF);
                    }
                    return g;
                case 61: // R8_UNORM
                    for (int p = 0; p < w * h; p++) {
                        int v = d[i + p] & 0xFF;
                        g.argb[p] = 0xFF000000 | (v << 16) | (v << 8) | v;
                    }
                    return g;
                case 10: // R16G16B16A16_FLOAT
                    for (int p = 0; p < w * h; p++) {
                        int o = i + p * 8;
                        int r = jepit(half(u16le(d, o)) * 255);
                        int gg = jepit(half(u16le(d, o + 2)) * 255);
                        int b = jepit(half(u16le(d, o + 4)) * 255);
                        int a = jepit(half(u16le(d, o + 6)) * 255);
                        g.argb[p] = (a << 24) | (r << 16) | (gg << 8) | b;
                    }
                    return g;
                default:
                    throw new Exception("DDS DX10 format DXGI "
                            + formatDxgi + " belum didukung");
            }
        }
        if ((benderaFormat & 0x4) != 0) { // FOURCC
            MesinGambarFormat.Gambar g = buat(w, h);
            switch (fourcc) {
                case "ATI1": case "BC4U":
                    dekodeBc4(d, i, g, false, false); return g;
                case "BC4S":
                    dekodeBc4(d, i, g, true, false); return g;
                case "ATI2": case "BC5U":
                    dekodeBc5(d, i, g, false); return g;
                case "BC5S":
                    dekodeBc5(d, i, g, true); return g;
                case "DXT1": case "DXT3": case "DXT5":
                    return null; // ditangani MesinGambarFormat
                default:
                    throw new Exception("DDS " + fourcc
                            + " belum didukung mesin sendiri");
            }
        }
        // Luminansi (0x20000) / alfa saja (0x2) / luminansi+alfa.
        int bit = (int) u32le(d, 88);
        if ((benderaFormat & 0x20000) != 0 || (benderaFormat & 0x2) != 0
                && (benderaFormat & 0x40) == 0) {
            MesinGambarFormat.Gambar g = buat(w, h);
            int bytePiksel = Math.max(1, bit / 8);
            for (int p = 0; p < w * h; p++) {
                int o = i + p * bytePiksel;
                if (o >= d.length) break;
                int v = d[o] & 0xFF;
                int a = bytePiksel >= 2 && o + 1 < d.length
                        ? d[o + 1] & 0xFF : 255;
                if ((benderaFormat & 0x20000) == 0) { a = v; v = 255; }
                g.argb[p] = (a << 24) | (v << 16) | (v << 8) | v;
            }
            return g;
        }
        return null;
    }

    /** Satu blok BC4: 8 byte, 16 nilai satu kanal. */
    static int[] blokBc4(byte[] d, int o, boolean bertanda) {
        int[] tabel = new int[8];
        int a0 = d[o] & 0xFF, a1 = d[o + 1] & 0xFF;
        if (bertanda) { a0 = (byte) a0; a1 = (byte) a1; }
        tabel[0] = a0; tabel[1] = a1;
        if (a0 > a1) {
            for (int k = 1; k <= 6; k++)
                tabel[1 + k] = ((7 - k) * a0 + k * a1) / 7;
        } else {
            for (int k = 1; k <= 4; k++)
                tabel[1 + k] = ((5 - k) * a0 + k * a1) / 5;
            tabel[6] = bertanda ? -128 : 0;
            tabel[7] = bertanda ? 127 : 255;
        }
        long indeks = 0;
        for (int k = 5; k >= 0; k--)
            indeks = (indeks << 8) | (d[o + 2 + k] & 0xFF);
        int[] hasil = new int[16];
        for (int p = 0; p < 16; p++) {
            int v = tabel[(int) ((indeks >> (p * 3)) & 7)];
            hasil[p] = bertanda ? jepit((v + 128) * 255 / 255) : v;
            if (bertanda) hasil[p] = jepit((v / 127.0 * 0.5 + 0.5) * 255);
        }
        return hasil;
    }

    static void dekodeBc4(byte[] d, int mulai,
            MesinGambarFormat.Gambar g, boolean bertanda,
            boolean abaikan) {
        int i = mulai;
        for (int by = 0; by < g.tinggi; by += 4)
            for (int bx = 0; bx < g.lebar; bx += 4) {
                if (i + 8 > d.length) return;
                int[] nilai = blokBc4(d, i, bertanda);
                i += 8;
                for (int p = 0; p < 16; p++) {
                    int x = bx + p % 4, y = by + p / 4;
                    if (x >= g.lebar || y >= g.tinggi) continue;
                    int v = nilai[p];
                    g.argb[y * g.lebar + x] = 0xFF000000 | (v << 16)
                            | (v << 8) | v;
                }
            }
    }

    static void dekodeBc5(byte[] d, int mulai,
            MesinGambarFormat.Gambar g, boolean bertanda) {
        int i = mulai;
        for (int by = 0; by < g.tinggi; by += 4)
            for (int bx = 0; bx < g.lebar; bx += 4) {
                if (i + 16 > d.length) return;
                int[] r = blokBc4(d, i, bertanda);
                int[] gg = blokBc4(d, i + 8, bertanda);
                i += 16;
                for (int p = 0; p < 16; p++) {
                    int x = bx + p % 4, y = by + p / 4;
                    if (x >= g.lebar || y >= g.tinggi) continue;
                    // BC5 dua kanal (R,G); biru 0 seperti PIL/ffmpeg.
                    g.argb[y * g.lebar + x] = 0xFF000000 | (r[p] << 16)
                            | (gg[p] << 8);
                }
            }
    }

    static double half(int h) {
        int tanda = (h >> 15) & 1, exp = (h >> 10) & 0x1F;
        int mant = h & 0x3FF;
        double v;
        if (exp == 0) v = mant / 1024.0 * Math.pow(2, -14);
        else if (exp == 31) v = mant == 0 ? 1 : 0;
        else v = (1 + mant / 1024.0) * Math.pow(2, exp - 15);
        return tanda == 1 ? -v : v;
    }

    static int jepit(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    static MesinGambarFormat.Gambar buat(int w, int h) throws Exception {
        if (w <= 0 || h <= 0 || (long) w * h > 60_000_000)
            throw new Exception("ukuran gambar tidak wajar " + w + "x" + h);
        return new MesinGambarFormat.Gambar(w, h);
    }

    static int u16le(byte[] d, int o) {
        return o + 1 < d.length
                ? (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8) : 0;
    }

    static long u32le(byte[] d, int o) {
        long v = 0;
        for (int k = 3; k >= 0; k--)
            v = (v << 8) | (o + k < d.length ? d[o + k] & 0xFF : 0);
        return v;
    }
}
