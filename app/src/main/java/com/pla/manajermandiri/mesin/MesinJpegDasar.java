package com.pla.manajermandiri.mesin;

import java.util.*;

/**
 * Dekoder JPEG Huffman 8 bit tulisan sendiri: sekuensial
 * (baseline/extended) dan progresif (seleksi spektral serta
 * aproksimasi berturut-turut DC/AC pertama dan penyempurnaan,
 * termasuk EOBRUN), sampling komponen 4:4:4/4:2:2/4:2:0,
 * abu-abu, CMYK/YCCK Adobe, penanda restart, IDCT, dan ubah
 * YCbCr ke ARGB. Koefisien tiap blok disimpan antar-pindaian
 * progresif lalu dirender sekali di akhir. JPEG aritmetik dan
 * 12 bit disebut apa adanya lewat pengecualian. Dipakai
 * lapisan BGjp/FGjp DjVu.
 */
final class MesinJpegDasar {
    private MesinJpegDasar() {}

    static final int[] ZIGZAG = {
            0, 1, 8, 16, 9, 2, 3, 10, 17, 24, 32, 25, 18, 11, 4, 5,
            12, 19, 26, 33, 40, 48, 41, 34, 27, 20, 13, 6, 7, 14, 21,
            28, 35, 42, 49, 56, 57, 50, 43, 36, 29, 22, 15, 23, 30,
            37, 44, 51, 58, 59, 52, 45, 38, 31, 39, 46, 53, 60, 61,
            54, 47, 55, 62, 63};

    static final class Komponen {
        int id, h, v, tabelQ, tabelDc, tabelAc, dc;
        int lebar, tinggi; // sampel komponen ini
        int blokX, blokY; // blok termasuk bantalan MCU
        byte[] sampel;
        int[][] koef; // per blok, 64 koefisien urutan zigzag
    }

    static final class TabelHuffman {
        final int[] kodeMin = new int[17];
        final int[] kodeMaks = new int[17];
        final int[] indeksNilai = new int[17];
        int[] nilai;
    }

    static final class PembacaBit {
        final byte[] d;
        int pos, bitBuf, bitIsi;
        PembacaBit(byte[] d, int pos) { this.d = d; this.pos = pos; }

        int bit() throws Exception {
            if (bitIsi == 0) {
                if (pos >= d.length)
                    throw new Exception("aliran JPEG terpotong");
                int b = d[pos++] & 0xFF;
                if (b == 0xFF) {
                    // FF00 = byte FF asli; lewati isian FF.
                    while (pos < d.length && (d[pos] & 0xFF) == 0xFF)
                        pos++;
                    if (pos < d.length && d[pos] == 0) pos++;
                    else if (pos < d.length)
                        throw new Exception(
                                "penanda JPEG tak terduga di aliran");
                }
                bitBuf = b;
                bitIsi = 8;
            }
            bitIsi--;
            return (bitBuf >>> bitIsi) & 1;
        }

        int bitBanyak(int n) throws Exception {
            int v = 0;
            for (int i = 0; i < n; i++) v = (v << 1) | bit();
            return v;
        }

        void sejajarkanKeByte() { bitIsi = 0; }

        /** Lewati penanda restart FFD0-FFD7 di batas interval. */
        void lewatiRestart() {
            sejajarkanKeByte();
            while (pos + 1 < d.length && (d[pos] & 0xFF) == 0xFF
                    && (d[pos + 1] & 0xF8) == 0xD0)
                pos += 2;
        }
    }

    static MesinGambarFormat.Gambar dekode(byte[] d) throws Exception {
        if (d == null || d.length < 4 || (d[0] & 0xFF) != 0xFF
                || (d[1] & 0xFF) != 0xD8)
            throw new Exception("bukan berkas JPEG");
        int[][] tabelQ = new int[4][];
        TabelHuffman[] tabelDc = new TabelHuffman[4];
        TabelHuffman[] tabelAc = new TabelHuffman[4];
        List<Komponen> komponen = new ArrayList<>();
        int lebar = 0, tinggi = 0, restart = 0, transformAdobe = -1;
        boolean adaPindaian = false;
        int i = 2;
        while (i + 4 <= d.length) {
            if ((d[i] & 0xFF) != 0xFF) { i++; continue; }
            int penanda = d[i + 1] & 0xFF;
            if (penanda == 0xD9) break;
            if (penanda == 0x01 || (penanda >= 0xD0 && penanda <= 0xD8)) {
                i += 2;
                continue;
            }
            int panjang = be16(d, i + 2);
            if (panjang < 2 || i + 2 + panjang > d.length)
                throw new Exception("segmen JPEG terpotong");
            int isi = i + 4;
            int akhir = i + 2 + panjang;
            switch (penanda) {
                case 0xDB: { // DQT
                    int p = isi;
                    while (p < akhir) {
                        int pq = (d[p] >>> 4) & 0xF, tq = d[p] & 0xF;
                        p++;
                        int[] q = new int[64];
                        for (int k = 0; k < 64; k++) {
                            if (pq == 0) q[ZIGZAG[k]] = d[p++] & 0xFF;
                            else { q[ZIGZAG[k]] = be16(d, p); p += 2; }
                        }
                        if (tq < 4) tabelQ[tq] = q;
                    }
                    break;
                }
                case 0xC4: { // DHT
                    int p = isi;
                    while (p < akhir) {
                        int jenis = (d[p] >>> 4) & 0xF, id = d[p] & 0xF;
                        p++;
                        int[] hitung = new int[17];
                        int total = 0;
                        for (int k = 1; k <= 16; k++) {
                            hitung[k] = d[p++] & 0xFF;
                            total += hitung[k];
                        }
                        TabelHuffman t = new TabelHuffman();
                        t.nilai = new int[total];
                        for (int k = 0; k < total; k++)
                            t.nilai[k] = d[p++] & 0xFF;
                        int kode = 0, indeks = 0;
                        for (int k = 1; k <= 16; k++) {
                            if (hitung[k] > 0) {
                                t.kodeMin[k] = kode;
                                t.indeksNilai[k] = indeks;
                                kode += hitung[k];
                                t.kodeMaks[k] = kode - 1;
                                indeks += hitung[k];
                            } else {
                                t.kodeMaks[k] = -1;
                            }
                            kode <<= 1;
                        }
                        if (id < 4) {
                            if (jenis == 0) tabelDc[id] = t;
                            else tabelAc[id] = t;
                        }
                    }
                    break;
                }
                case 0xDD: // DRI
                    restart = be16(d, isi);
                    break;
                case 0xEE: // APP14 Adobe
                    if (panjang >= 14 && d[isi] == 'A' && d[isi + 1] == 'd')
                        transformAdobe = d[isi + 11] & 0xFF;
                    break;
                case 0xC0: case 0xC1: case 0xC2: { // SOF0/1/2
                    int bit = d[isi] & 0xFF;
                    if (bit != 8)
                        throw new Exception("JPEG " + bit
                                + " bit belum didekode mesin sendiri");
                    tinggi = be16(d, isi + 1);
                    lebar = be16(d, isi + 3);
                    int jumlah = d[isi + 5] & 0xFF;
                    komponen.clear();
                    for (int k = 0; k < jumlah; k++) {
                        Komponen c = new Komponen();
                        c.id = d[isi + 6 + k * 3] & 0xFF;
                        c.h = (d[isi + 7 + k * 3] >>> 4) & 0xF;
                        c.v = d[isi + 7 + k * 3] & 0xF;
                        c.tabelQ = d[isi + 8 + k * 3] & 0xF;
                        komponen.add(c);
                    }
                    siapkanKomponen(lebar, tinggi, komponen);
                    break;
                }
                case 0xC3: case 0xC5: case 0xC6: case 0xC7:
                case 0xC9: case 0xCA: case 0xCB:
                case 0xCD: case 0xCE: case 0xCF:
                    throw new Exception("JPEG jenis SOF 0x"
                            + Integer.toHexString(penanda).toUpperCase()
                            + " belum didekode mesin sendiri");
                case 0xDA: { // SOS: satu pindaian entropi
                    int jumlah = d[isi] & 0xFF;
                    List<Komponen> pindai = new ArrayList<>();
                    for (int k = 0; k < jumlah; k++) {
                        int id = d[isi + 1 + k * 2] & 0xFF;
                        int tabel = d[isi + 2 + k * 2] & 0xFF;
                        for (Komponen c : komponen)
                            if (c.id == id) {
                                c.tabelDc = (tabel >>> 4) & 0xF;
                                c.tabelAc = tabel & 0xF;
                                pindai.add(c);
                            }
                    }
                    int ekor = isi + 1 + jumlah * 2;
                    int ss = d[ekor] & 0xFF, se = d[ekor + 1] & 0xFF;
                    int ah = (d[ekor + 2] >>> 4) & 0xF;
                    int al = d[ekor + 2] & 0xF;
                    PembacaBit bit = new PembacaBit(d, akhir);
                    MesinJpegPindaian.dekode(bit, lebar, tinggi,
                            komponen, pindai, tabelDc, tabelAc,
                            restart, ss, se, ah, al);
                    adaPindaian = true;
                    bit.sejajarkanKeByte();
                    i = bit.pos;
                    continue;
                }
                default:
                    break;
            }
            i = akhir;
        }
        if (!adaPindaian)
            throw new Exception("aliran gambar JPEG tidak ditemukan");
        return render(lebar, tinggi, komponen, tabelQ, transformAdobe);
    }

    private static void siapkanKomponen(int lebar, int tinggi,
                                        List<Komponen> komponen)
            throws Exception {
        if (lebar <= 0 || tinggi <= 0 || komponen.isEmpty()
                || (long) lebar * tinggi > 60_000_000L)
            throw new Exception("ukuran JPEG tidak wajar");
        int hMaks = 1, vMaks = 1;
        for (Komponen c : komponen) {
            hMaks = Math.max(hMaks, c.h);
            vMaks = Math.max(vMaks, c.v);
        }
        int mcuX = (lebar + hMaks * 8 - 1) / (hMaks * 8);
        int mcuY = (tinggi + vMaks * 8 - 1) / (vMaks * 8);
        for (Komponen c : komponen) {
            c.lebar = (lebar * c.h + hMaks - 1) / hMaks;
            c.tinggi = (tinggi * c.v + vMaks - 1) / vMaks;
            c.blokX = mcuX * c.h;
            c.blokY = mcuY * c.v;
            c.sampel = new byte[c.lebar * c.tinggi];
            c.koef = new int[c.blokX * c.blokY][64];
            c.dc = 0;
        }
    }

    static int hMaks(List<Komponen> komponen) {
        int m = 1;
        for (Komponen c : komponen) m = Math.max(m, c.h);
        return m;
    }

    static int vMaks(List<Komponen> komponen) {
        int m = 1;
        for (Komponen c : komponen) m = Math.max(m, c.v);
        return m;
    }

    private static MesinGambarFormat.Gambar render(
            int lebar, int tinggi, List<Komponen> komponen,
            int[][] tabelQ, int transformAdobe) throws Exception {
        int[] blok = new int[64];
        for (Komponen c : komponen) {
            int[] q = tabelQ[c.tabelQ];
            if (q == null)
                throw new Exception("tabel kuantisasi JPEG hilang");
            int blokSampelX = (c.lebar + 7) / 8;
            int blokSampelY = (c.tinggi + 7) / 8;
            for (int by = 0; by < blokSampelY; by++) {
                for (int bx = 0; bx < blokSampelX; bx++) {
                    int[] koef = c.koef[by * c.blokX + bx];
                    for (int k = 0; k < 64; k++)
                        blok[ZIGZAG[k]] = koef[k] * q[ZIGZAG[k]];
                    idct(blok);
                    tulisBlok(c, blok, bx * 8, by * 8);
                }
            }
        }
        return keArgb(lebar, tinggi, komponen, transformAdobe);
    }

    static int simbol(PembacaBit bit, TabelHuffman t) throws Exception {
        if (t == null) throw new Exception("tabel Huffman JPEG hilang");
        int kode = bit.bit();
        for (int panjang = 1; panjang <= 16; panjang++) {
            if (t.kodeMaks[panjang] >= 0 && kode <= t.kodeMaks[panjang])
                return t.nilai[t.indeksNilai[panjang]
                        + kode - t.kodeMin[panjang]];
            kode = (kode << 1) | bit.bit();
        }
        throw new Exception("kode Huffman JPEG tidak sah");
    }

    /** Terima nilai bertanda kategori bit (komplemen satu JPEG). */
    static int terima(PembacaBit bit, int kategori) throws Exception {
        int v = bit.bitBanyak(kategori);
        if (v < (1 << (kategori - 1))) v -= (1 << kategori) - 1;
        return v;
    }

    private static void idct(int[] blok) {
        double[] tmp = new double[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                double jumlah = 0;
                for (int u = 0; u < 8; u++) {
                    double cu = u == 0 ? Math.sqrt(0.5) : 1;
                    jumlah += cu * blok[y * 8 + u]
                            * Math.cos((2 * x + 1) * u * Math.PI / 16);
                }
                tmp[y * 8 + x] = jumlah / 2;
            }
        }
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                double jumlah = 0;
                for (int v = 0; v < 8; v++) {
                    double cv = v == 0 ? Math.sqrt(0.5) : 1;
                    jumlah += cv * tmp[v * 8 + x]
                            * Math.cos((2 * y + 1) * v * Math.PI / 16);
                }
                blok[y * 8 + x] = (int) Math.round(jumlah / 2) + 128;
            }
        }
    }

    private static void tulisBlok(Komponen c, int[] blok, int x0, int y0) {
        for (int y = 0; y < 8; y++) {
            int yy = y0 + y;
            if (yy >= c.tinggi) break;
            for (int x = 0; x < 8; x++) {
                int xx = x0 + x;
                if (xx >= c.lebar) break;
                c.sampel[yy * c.lebar + xx] =
                        (byte) Math.max(0, Math.min(255, blok[y * 8 + x]));
            }
        }
    }

    private static int sampel(Komponen c, int x, int y, int lebar,
                              int tinggi) {
        int sx = Math.min(c.lebar - 1, x * c.lebar / lebar);
        int sy = Math.min(c.tinggi - 1, y * c.tinggi / tinggi);
        return c.sampel[sy * c.lebar + sx] & 0xFF;
    }

    private static MesinGambarFormat.Gambar keArgb(
            int lebar, int tinggi, List<Komponen> komponen,
            int transformAdobe) {
        MesinGambarFormat.Gambar g =
                new MesinGambarFormat.Gambar(lebar, tinggi);
        for (int y = 0; y < tinggi; y++) {
            for (int x = 0; x < lebar; x++) {
                int r, gg, b;
                if (komponen.size() == 1) {
                    r = gg = b = sampel(komponen.get(0), x, y, lebar, tinggi);
                } else if (komponen.size() >= 4) {
                    int c0 = sampel(komponen.get(0), x, y, lebar, tinggi);
                    int c1 = sampel(komponen.get(1), x, y, lebar, tinggi);
                    int c2 = sampel(komponen.get(2), x, y, lebar, tinggi);
                    int c3 = sampel(komponen.get(3), x, y, lebar, tinggi);
                    if (transformAdobe == 2) { // YCCK -> CMYK -> RGB
                        int[] rgb = ycbcr(c0, c1, c2);
                        r = rgb[0] * c3 / 255;
                        gg = rgb[1] * c3 / 255;
                        b = rgb[2] * c3 / 255;
                    } else { // CMYK Adobe terbalik
                        r = c0 * c3 / 255;
                        gg = c1 * c3 / 255;
                        b = c2 * c3 / 255;
                    }
                } else {
                    int yy = sampel(komponen.get(0), x, y, lebar, tinggi);
                    int cb = sampel(komponen.get(1), x, y, lebar, tinggi);
                    int cr = sampel(komponen.get(2), x, y, lebar, tinggi);
                    if (transformAdobe == 0) { // RGB langsung
                        r = yy; gg = cb; b = cr;
                    } else {
                        int[] rgb = ycbcr(yy, cb, cr);
                        r = rgb[0]; gg = rgb[1]; b = rgb[2];
                    }
                }
                g.argb[y * lebar + x] = 0xFF000000
                        | (jepit(r) << 16) | (jepit(gg) << 8) | jepit(b);
            }
        }
        return g;
    }

    private static int[] ycbcr(int y, int cb, int cr) {
        return new int[]{
                (int) Math.round(y + 1.402 * (cr - 128)),
                (int) Math.round(y - 0.34414 * (cb - 128)
                        - 0.71414 * (cr - 128)),
                (int) Math.round(y + 1.772 * (cb - 128))};
    }

    private static int jepit(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static int be16(byte[] d, int i) {
        return ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF);
    }
}
