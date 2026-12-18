package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dekoder/enkoder TIFF tulisan sendiri. */
final class MesinGambarTiff {
    private MesinGambarTiff() {}

    // ===== TIFF =====

    static MesinGambarFormat.Gambar dekodeTiff(byte[] d) throws Exception {
        boolean le;
        if (d[0] == 'I' && d[1] == 'I') le = true;
        else if (d[0] == 'M' && d[1] == 'M') le = false;
        else throw new Exception("bukan TIFF");
        if (MesinGambarFormat.u16(d, 2, le) != 42) throw new Exception("TIFF BigTIFF belum didukung");
        int ifd = (int) MesinGambarFormat.u32(d, 4, le);
        Map<Integer, long[]> tag = new HashMap<>();
        Map<Integer, int[]> tagTipe = new HashMap<>();
        int jumlah = MesinGambarFormat.u16(d, ifd, le);
        for (int i = 0; i < jumlah; i++) {
            int o = ifd + 2 + i * 12;
            int kode = MesinGambarFormat.u16(d, o, le);
            int tipe = MesinGambarFormat.u16(d, o + 2, le);
            long hitung = MesinGambarFormat.u32(d, o + 4, le);
            int ukuranTipe = tipe == 3 ? 2 : tipe == 4 || tipe == 9 ? 4
                    : tipe == 5 || tipe == 10 ? 8 : 1;
            long totalByte = hitung * ukuranTipe;
            int nilaiOffset = totalByte <= 4 ? o + 8 : (int) MesinGambarFormat.u32(d, o + 8, le);
            long[] nilai = new long[(int) Math.min(hitung, 100000)];
            for (int k = 0; k < nilai.length; k++) {
                int p = nilaiOffset + k * ukuranTipe;
                if (p + ukuranTipe > d.length) break;
                nilai[k] = ukuranTipe == 2 ? MesinGambarFormat.u16(d, p, le)
                        : ukuranTipe == 4 ? MesinGambarFormat.u32(d, p, le)
                        : ukuranTipe == 8 ? MesinGambarFormat.u32(d, p, le) : d[p] & 0xFF;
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
        MesinGambarFormat.Gambar g = MesinGambarFormat.buat(w, h);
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

    static long nilaiTag(Map<Integer, long[]> tag, int kode,
                                 long bawaan) {
        long[] v = tag.get(kode);
        return v == null || v.length == 0 ? bawaan : v[0];
    }

    static byte[] bukaKompresiTiff(byte[] data, int kompresi)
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

    static int bacaBitMsb(byte[] d, int posisiBit, int lebar) {
        int nilai = 0;
        for (int i = 0; i < lebar; i++) {
            int bit = posisiBit + i;
            if (bit / 8 >= d.length) return -1;
            nilai = (nilai << 1) | ((d[bit / 8] >> (7 - bit % 8)) & 1);
        }
        return nilai;
    }

    static void isiStripTiff(MesinGambarFormat.Gambar g, byte[] data, int y0,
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
                    int r = MesinGambarBmpPnm.skala(nilaiBaris[x * sampel], maks);
                    int gg = MesinGambarBmpPnm.skala(nilaiBaris[x * sampel + 1], maks);
                    int b = MesinGambarBmpPnm.skala(nilaiBaris[x * sampel + 2], maks);
                    int a = sampel >= 4
                            ? MesinGambarBmpPnm.skala(nilaiBaris[x * sampel + 3], maks) : 255;
                    p = (a << 24) | (r << 16) | (gg << 8) | b;
                } else {
                    int v = MesinGambarBmpPnm.skala(nilaiBaris[x * sampel], maks);
                    if (foto == 0) v = 255 - v; // putih = 0
                    int a = sampel >= 2
                            ? MesinGambarBmpPnm.skala(nilaiBaris[x * sampel + 1], maks) : 255;
                    p = (a << 24) | (v << 16) | (v << 8) | v;
                }
                g.argb[(y0 + y) * w + x] = p;
            }
        }
    }

    static int bacaSampelTiff(byte[] d, int bitPosisi, int bit,
                                      boolean le) {
        if (bit == 8) {
            int i = bitPosisi / 8;
            return i < d.length ? d[i] & 0xFF : 0;
        }
        if (bit == 16) {
            int i = bitPosisi / 8;
            return i + 1 < d.length ? MesinGambarFormat.u16(d, i, le) : 0;
        }
        int nilai = 0;
        for (int i = 0; i < bit; i++) {
            int p = bitPosisi + i;
            if (p / 8 >= d.length) break;
            nilai = (nilai << 1) | ((d[p / 8] >> (7 - p % 8)) & 1);
        }
        return nilai;
    }

    static byte[] enkodeTiff(int[] argb, int w, int h) {
        // TIFF little-endian tanpa kompresi, RGB 8 bit, satu strip.
        int jumlahTag = 9;
        int offsetIfd = 8;
        int offsetBit = offsetIfd + 2 + jumlahTag * 12 + 4;
        int offsetData = offsetBit + 6;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write('I'); o.write('I'); MesinGambarFormat.tulis16le(o, 42); MesinGambarFormat.tulis32le(o, offsetIfd);
        MesinGambarFormat.tulis16le(o, jumlahTag);
        tagTiff(o, 256, 4, 1, w);
        tagTiff(o, 257, 4, 1, h);
        tagTiff(o, 258, 3, 3, offsetBit);
        tagTiff(o, 259, 3, 1, 1);
        tagTiff(o, 262, 3, 1, 2);
        tagTiff(o, 273, 4, 1, offsetData);
        tagTiff(o, 277, 3, 1, 3);
        tagTiff(o, 278, 4, 1, h);
        tagTiff(o, 279, 4, 1, w * h * 3);
        MesinGambarFormat.tulis32le(o, 0);
        MesinGambarFormat.tulis16le(o, 8); MesinGambarFormat.tulis16le(o, 8); MesinGambarFormat.tulis16le(o, 8);
        for (int p : argb) {
            o.write((p >> 16) & 0xFF); o.write((p >> 8) & 0xFF);
            o.write(p & 0xFF);
        }
        return o.toByteArray();
    }

    static void tagTiff(ByteArrayOutputStream o, int kode, int tipe,
                                int hitung, int nilai) {
        MesinGambarFormat.tulis16le(o, kode); MesinGambarFormat.tulis16le(o, tipe); MesinGambarFormat.tulis32le(o, hitung);
        if (tipe == 3 && hitung == 1) { MesinGambarFormat.tulis16le(o, nilai); MesinGambarFormat.tulis16le(o, 0); }
        else MesinGambarFormat.tulis32le(o, nilai);
    }
}
