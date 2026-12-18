package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dekoder XBM/XPM/DDS tulisan sendiri. */
final class MesinGambarXbmXpmDds {
    private MesinGambarXbmXpmDds() {}

    // ===== XBM / XPM =====

    static MesinGambarFormat.Gambar dekodeXbm(byte[] d) throws Exception {
        String s = new String(d, StandardCharsets.US_ASCII);
        int w = angkaSesudah(s, "_width");
        int h = angkaSesudah(s, "_height");
        MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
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

    static int angkaSesudah(String s, String kata) throws Exception {
        int i = s.indexOf(kata);
        if (i < 0) throw new Exception("XBM tanpa " + kata);
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\d+").matcher(s.substring(i + kata.length()));
        if (!m.find()) throw new Exception("XBM rusak");
        return Integer.parseInt(m.group());
    }

    static MesinGambarFormat.Gambar dekodeXpm(byte[] d) throws Exception {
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
        MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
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

    static int warnaNamaXpm(String nama) {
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

    static MesinGambarFormat.Gambar dekodeDds(byte[] d) throws Exception {
        if (d.length < 128 || d[0] != 'D' || d[1] != 'D' || d[2] != 'S')
            throw new Exception("bukan DDS");
        int h = (int) MesinGambarFormat.u32le(d, 12), w = (int) MesinGambarFormat.u32le(d, 16);
        int benderaFormat = (int) MesinGambarFormat.u32le(d, 80);
        String fourcc = new String(d, 84, 4, StandardCharsets.US_ASCII);
        MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
        int i = 128;
        if (fourcc.equals("DX10")) i += 20;
        if ((benderaFormat & 0x4) != 0) { // DDPF_FOURCC
            if (fourcc.equals("DXT1")) dekodeBc(d, i, g, 1);
            else if (fourcc.equals("DXT3")) dekodeBc(d, i, g, 2);
            else if (fourcc.equals("DXT5")) dekodeBc(d, i, g, 3);
            else throw new Exception("DDS " + fourcc + " belum didukung");
            return g;
        }
        int bit = (int) MesinGambarFormat.u32le(d, 88);
        long maskR = MesinGambarFormat.u32le(d, 92), maskG = MesinGambarFormat.u32le(d, 96);
        long maskB = MesinGambarFormat.u32le(d, 100), maskA = MesinGambarFormat.u32le(d, 104);
        int bytePiksel = bit / 8;
        if (bytePiksel != 2 && bytePiksel != 3 && bytePiksel != 4)
            throw new Exception("DDS " + bit + " bit belum didukung");
        for (int p = 0; p < w * h; p++) {
            long v = 0;
            for (int k = bytePiksel - 1; k >= 0; k--)
                v = (v << 8) | (d[i + p * bytePiksel + k] & 0xFF);
            int a = maskA == 0 ? 255 : MesinGambarBmpPnm.kanalMask(v, maskA);
            g.argb[p] = (a << 24) | (MesinGambarBmpPnm.kanalMask(v, maskR) << 16)
                    | (MesinGambarBmpPnm.kanalMask(v, maskG) << 8) | MesinGambarBmpPnm.kanalMask(v, maskB);
        }
        return g;
    }

    static void dekodeBc(byte[] d, int mulai, MesinGambarFormat.Gambar g, int jenis) {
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
                int c0 = MesinGambarFormat.u16le(d, o), c1 = MesinGambarFormat.u16le(d, o + 2);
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
                long indeks = MesinGambarFormat.u32le(d, o + 4);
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

    static int rgb565(int v) {
        int r = ((v >> 11) & 0x1F) * 255 / 31;
        int g = ((v >> 5) & 0x3F) * 255 / 63;
        int b = (v & 0x1F) * 255 / 31;
        return (r << 16) | (g << 8) | b;
    }

    static int campur565(int a, int b, int bobotA, int bobotB) {
        int total = bobotA + bobotB;
        int r = (((a >> 16) & 0xFF) * bobotA + ((b >> 16) & 0xFF) * bobotB)
                / total;
        int g = (((a >> 8) & 0xFF) * bobotA + ((b >> 8) & 0xFF) * bobotB)
                / total;
        int bb = ((a & 0xFF) * bobotA + (b & 0xFF) * bobotB) / total;
        return (r << 16) | (g << 8) | bb;
    }
}
