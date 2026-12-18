package com.pla.manajermandiri.mesin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Dekoder TIFF lengkap tulisan sendiri: klasik + BigTIFF,
 * strip + ubin (tile), planar chunky/terpisah, kompresi tanpa,
 * CCITT 2/3/4, LZW, JPEG lama (6) dan JPEG (7), PackBits,
 * Deflate/zlib. Fotometrik putih/nol, hitam/nol, RGB, palet,
 * masker, CMYK, YCbCr, Lab. Sampel 1/2/4/8/16/32 bit, utuh,
 * bertanda, dan float. Prediktor 2 dan 3.
 */
final class MesinTiff {
    private MesinTiff() {}

    private byte[] d;
    private boolean le, besar;
    private final Map<Integer, long[]> tag = new HashMap<>();
    private final Map<Integer, byte[]> tagMentah = new HashMap<>();

    static MesinGambarFormat.Gambar dekode(byte[] data) throws Exception {
        return new MesinTiff().jalankan(data);
    }

    private MesinGambarFormat.Gambar jalankan(byte[] data) throws Exception {
        d = data;
        if (d.length < 8) throw new Exception("bukan TIFF");
        if (d[0] == 'I' && d[1] == 'I') le = true;
        else if (d[0] == 'M' && d[1] == 'M') le = false;
        else throw new Exception("bukan TIFF");
        int versi = u16(2);
        long ifd;
        if (versi == 42) { besar = false; ifd = u32(4); }
        else if (versi == 43) {
            besar = true;
            if (u16(4) != 8) throw new Exception("BigTIFF rusak");
            ifd = u64(8);
        } else throw new Exception("versi TIFF " + versi + " asing");
        bacaIfd(ifd);
        int w = (int) nilai(256, 0), h = (int) nilai(257, 0);
        if (w <= 0 || h <= 0 || (long) w * h > 60_000_000)
            throw new Exception("ukuran TIFF tidak wajar " + w + "x" + h);
        int kompresi = (int) nilai(259, 1);
        int foto = (int) nilai(262, 2);
        int sampel = (int) nilai(277, 1);
        int planar = (int) nilai(284, 1);
        long[] bitPer = tag.getOrDefault(258, new long[]{1});
        int bit = (int) bitPer[0];
        // JPEG lama: satu JPEG utuh di tag 513/514.
        if (kompresi == 6 && tag.containsKey(513)) {
            int mulai = (int) nilai(513, 0);
            int panjang = (int) nilai(514, d.length - mulai);
            return MesinJpeg.dekode(Arrays.copyOfRange(d, mulai,
                    Math.min(d.length, mulai + panjang)));
        }
        MesinGambarFormat.Gambar g = new MesinGambarFormat.Gambar(w, h);
        boolean ubin = tag.containsKey(324);
        long[] offset = tag.get(ubin ? 324 : 273);
        long[] byteHitung = tag.get(ubin ? 325 : 279);
        if (offset == null)
            throw new Exception("TIFF tanpa strip/ubin data");
        int lebarUbin = ubin ? (int) nilai(322, w) : w;
        int tinggiUbin = ubin ? (int) nilai(323, h)
                : (int) nilai(278, h);
        if (tinggiUbin <= 0) tinggiUbin = h;
        int ubinX = (w + lebarUbin - 1) / lebarUbin;
        int ubinY = (h + tinggiUbin - 1) / tinggiUbin;
        int bidang = planar == 2 ? sampel : 1;
        for (int p = 0; p < bidang; p++)
            for (int uy = 0; uy < ubinY; uy++)
                for (int ux = 0; ux < ubinX; ux++) {
                    int idx = p * ubinX * ubinY + uy * ubinX + ux;
                    if (idx >= offset.length) continue;
                    int mulai = (int) offset[idx];
                    int panjang = byteHitung != null
                            && idx < byteHitung.length
                            ? (int) byteHitung[idx] : d.length - mulai;
                    byte[] mentah = Arrays.copyOfRange(d, mulai,
                            Math.min(d.length, mulai + panjang));
                    int x0 = ux * lebarUbin, y0 = uy * tinggiUbin;
                    int ww = Math.min(lebarUbin, w - x0);
                    int hh = Math.min(tinggiUbin, h - y0);
                    isiBidang(g, mentah, kompresi, foto, sampel, planar,
                            bit, x0, y0, ww, hh, lebarUbin, tinggiUbin, p);
                }
        return g;
    }

    private void isiBidang(MesinGambarFormat.Gambar g, byte[] mentah,
            int kompresi, int foto, int sampel, int planar, int bit,
            int x0, int y0, int ww, int hh, int lebarBidang,
            int tinggiBidang, int bidang) throws Exception {
        if (kompresi == 7 || kompresi == 6) {
            byte[] tabel = tagMentah.get(347);
            MesinGambarFormat.Gambar potong =
                    MesinJpeg.dekodeStripTiff(tabel, mentah);
            for (int y = 0; y < hh && y < potong.tinggi; y++)
                for (int x = 0; x < ww && x < potong.lebar; x++)
                    g.argb[(y0 + y) * g.lebar + x0 + x] =
                            potong.argb[y * potong.lebar + x];
            return;
        }
        if (kompresi >= 2 && kompresi <= 4) {
            boolean lsb = nilai(266, 1) == 2;
            boolean[] hitam = MesinCcitt.dekode(mentah, kompresi,
                    (int) nilai(kompresi == 4 ? 293 : 292, 0), lsb,
                    lebarBidang, tinggiBidang);
            for (int y = 0; y < hh; y++)
                for (int x = 0; x < ww; x++) {
                    boolean hitamPiksel = hitam[y * lebarBidang + x];
                    if (foto == 0) hitamPiksel = !hitamPiksel;
                    int v = hitamPiksel ? 0 : 255;
                    g.argb[(y0 + y) * g.lebar + x0 + x] = 0xFF000000
                            | (v << 16) | (v << 8) | v;
                }
            return;
        }
        byte[] data = bukaKompresi(mentah, kompresi, lebarBidang,
                tinggiBidang, planar == 2 ? 1 : sampel, bit, foto);
        int sampelBidang = planar == 2 ? 1 : sampel;
        if ((int) nilai(317, 1) == 3 && bit >= 16)
            data = MesinTiffLanjut.prediktor3(data, lebarBidang,
                    tinggiBidang, sampelBidang, bit / 8, le);
        double[][] nilaiPiksel = bacaSampel(data, lebarBidang,
                tinggiBidang, sampelBidang, bit);
        terapkanPrediktor(nilaiPiksel, lebarBidang, tinggiBidang,
                sampelBidang, bit);
        long[] peta = tag.get(320);
        for (int y = 0; y < hh; y++)
            for (int x = 0; x < ww; x++) {
                double[] s = nilaiPiksel[y * lebarBidang + x];
                int indeks = (y0 + y) * g.lebar + x0 + x;
                if (planar == 2) {
                    // Gabung bidang demi bidang ke piksel yang ada.
                    g.argb[indeks] = gabungBidang(g.argb[indeks], bidang,
                            sampel, foto, s[0], bit);
                } else {
                    g.argb[indeks] = keArgb(s, foto, sampel, peta, bit);
                }
            }
    }

    private int gabungBidang(int lama, int bidang, int sampel, int foto,
            double nilai, int bit) {
        int v = skala(nilai, bit);
        if (foto == 0 && sampel == 1) v = 255 - v;
        if (sampel == 1) return 0xFF000000 | (v << 16) | (v << 8) | v;
        if (bidang == 0) lama = (lama & 0xFF00FFFF) | (v << 16)
                | 0xFF000000;
        else if (bidang == 1) lama = (lama & 0xFFFF00FF) | (v << 8);
        else if (bidang == 2) lama = (lama & 0xFFFFFF00) | v;
        else if (bidang == 3) lama = (lama & 0x00FFFFFF) | (v << 24);
        return lama;
    }

    private int keArgb(double[] s, int foto, int sampel, long[] peta,
            int bit) {
        if (foto == 3 && peta != null) {
            int idx = (int) s[0], jumlah = peta.length / 3;
            int r = idx < jumlah ? (int) (peta[idx] >> 8) : 0;
            int gg = idx < jumlah ? (int) (peta[jumlah + idx] >> 8) : 0;
            int b = idx < jumlah ? (int) (peta[2 * jumlah + idx] >> 8) : 0;
            int a = sampel >= 2 ? skala(s[1], bit) : 255;
            return (a << 24) | (r << 16) | (gg << 8) | b;
        }
        if (foto == 5 && sampel >= 4) { // CMYK
            int c = skala(s[0], bit), m = skala(s[1], bit);
            int yv = skala(s[2], bit), k = skala(s[3], bit);
            int r = (255 - c) * (255 - k) / 255;
            int gg = (255 - m) * (255 - k) / 255;
            int b = (255 - yv) * (255 - k) / 255;
            int a = sampel >= 5 ? skala(s[4], bit) : 255;
            return (a << 24) | (r << 16) | (gg << 8) | b;
        }
        if (foto == 6 && sampel >= 3) { // YCbCr
            double yy = skala(s[0], bit);
            double cb = skala(s[1], bit) - 128;
            double cr = skala(s[2], bit) - 128;
            return 0xFF000000 | (jepit(yy + 1.402 * cr) << 16)
                    | (jepit(yy - 0.344136 * cb - 0.714136 * cr) << 8)
                    | jepit(yy + 1.772 * cb);
        }
        if (foto == 8 && sampel >= 3) { // CIELab (L 0..255 -> 0..100)
            double l = skala(s[0], bit) * 100.0 / 255;
            double a = skala(s[1], bit) - 128;
            double b = skala(s[2], bit) - 128;
            double fy = (l + 16) / 116, fx = fy + a / 500;
            double fz = fy - b / 200;
            double xr = labF(fx) * 0.95047, yr = l > 7.9996
                    ? Math.pow(fy, 3) : l / 903.3, zr = labF(fz) * 1.08883;
            double r = xr * 3.2406 + yr * -1.5372 + zr * -0.4986;
            double gg = xr * -0.9689 + yr * 1.8758 + zr * 0.0415;
            double bb = xr * 0.0557 + yr * -0.2040 + zr * 1.0570;
            return 0xFF000000 | (srgb(r) << 16) | (srgb(gg) << 8)
                    | srgb(bb);
        }
        if (sampel >= 3) {
            int r = skala(s[0], bit), gg = skala(s[1], bit);
            int b = skala(s[2], bit);
            int a = sampel >= 4 ? skala(s[3], bit) : 255;
            return (a << 24) | (r << 16) | (gg << 8) | b;
        }
        int v = skala(s[0], bit);
        if (foto == 0 || foto == 4) v = 255 - v;
        int a = sampel >= 2 ? skala(s[1], bit) : 255;
        return (a << 24) | (v << 16) | (v << 8) | v;
    }

    private static double labF(double t) {
        return t > 6.0 / 29 ? t * t * t : 3 * Math.pow(6.0 / 29, 2)
                * (t - 4.0 / 29);
    }

    private static int srgb(double v) {
        double s = v <= 0.0031308 ? 12.92 * v
                : 1.055 * Math.pow(Math.max(0, v), 1 / 2.4) - 0.055;
        return jepit(s * 255);
    }

    private static int jepit(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }

    private int skala(double v, int bit) {
        long[] format = tag.get(339);
        int f = format != null && format.length > 0 ? (int) format[0] : 1;
        if (f == 3) return jepit(v * 255); // float 0..1
        if (bit >= 32) return jepit(v / 16777216.0);
        double maks = (1L << Math.min(bit, 24)) - 1;
        if (f == 2) { // bertanda: geser ke 0..maks
            double tengah = (1L << (bit - 1));
            return jepit((v + tengah) * 255 / maks);
        }
        return jepit(v * 255 / maks);
    }

    private double[][] bacaSampel(byte[] data, int w, int h, int sampel,
            int bit) {
        double[][] hasil = new double[w * h][sampel];
        long[] format = tag.get(339);
        int f = format != null && format.length > 0 ? (int) format[0] : 1;
        for (int y = 0; y < h; y++) {
            long bitPosisiBaris = (long) y * ((w * sampel * bit + 7) / 8) * 8;
            for (int x = 0; x < w; x++)
                for (int s = 0; s < sampel; s++) {
                    long p = bitPosisiBaris + (long) (x * sampel + s) * bit;
                    hasil[y * w + x][s] = bacaSatu(data, p, bit, f);
                }
        }
        return hasil;
    }

    private double bacaSatu(byte[] data, long bitPosisi, int bit, int f) {
        if (bit == 8) {
            int i = (int) (bitPosisi / 8);
            int v = i < data.length ? data[i] & 0xFF : 0;
            return f == 2 ? (byte) v : v;
        }
        if (bit == 16 || bit == 32 || bit == 64) {
            int i = (int) (bitPosisi / 8), n = bit / 8;
            long v = 0;
            for (int k = 0; k < n; k++) {
                int idx = le ? i + k : i + n - 1 - k;
                v |= (long) (idx < data.length ? data[idx] & 0xFF : 0)
                        << (k * 8);
            }
            if (f == 3 && bit == 64)
                return Double.longBitsToDouble(v);
            if (f == 3 && bit == 32)
                return Float.intBitsToFloat((int) v);
            if (f == 3 && bit == 16) return halfKeFloat((int) v);
            if (f == 2) return bit == 16 ? (short) v
                    : bit == 32 ? (int) v : (double) v;
            return v;
        }
        // Bit kemas MSB dulu (1/2/4/12...), FillOrder berlaku.
        boolean lsb = nilai(266, 1) == 2;
        long v = 0;
        for (int k = 0; k < bit; k++) {
            long p = bitPosisi + k;
            int byteIdx = (int) (p / 8);
            int dalam = (int) (p % 8);
            int b = byteIdx < data.length
                    ? (data[byteIdx] >> (lsb ? dalam : 7 - dalam)) & 1 : 0;
            v = (v << 1) | b;
        }
        return v;
    }

    private static double halfKeFloat(int h) {
        int tanda = (h >> 15) & 1, exp = (h >> 10) & 0x1F;
        int mant = h & 0x3FF;
        double v;
        if (exp == 0) v = mant / 1024.0 * Math.pow(2, -14);
        else if (exp == 31) v = mant == 0 ? Double.POSITIVE_INFINITY
                : Double.NaN;
        else v = (1 + mant / 1024.0) * Math.pow(2, exp - 15);
        return tanda == 1 ? -v : v;
    }

    private void terapkanPrediktor(double[][] px, int w, int h,
            int sampel, int bit) {
        int prediktor = (int) nilai(317, 1);
        if (prediktor != 2) return; // 3 ditangani di tingkat byte
        double modulus = bit >= 32 ? 4294967296.0 : (1L << bit);
        for (int y = 0; y < h; y++)
            for (int x = 1; x < w; x++)
                for (int s = 0; s < sampel; s++) {
                    double v = px[y * w + x][s] + px[y * w + x - 1][s];
                    if (bit < 32) v %= modulus;
                    px[y * w + x][s] = v;
                }
    }

    private byte[] bukaKompresi(byte[] data, int kompresi, int w,
            int h, int sampel, int bit, int foto) throws Exception {
        switch (kompresi) {
            case 1: return data;
            case 5: return MesinGambarFormat.dekodeLzwTiff(data);
            case 32773: return MesinGambarFormat.dekodePackBits(data);
            case 8: case 32946: { // Deflate zlib (kepala 0x78) / mentah
                int mulai = data.length > 2 && (data[0] & 0xFF) == 0x78
                        ? 2 : 0;
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                MesinDeflate.dekode(new ByteArrayInputStream(data, mulai,
                        data.length - mulai), data.length - mulai, -1, o);
                return o.toByteArray();
            }
            case 32809: // ThunderScan 4-bit
                return MesinTiffLanjut.thunderScan(data, w, h);
            case 34712: case 33003: case 33004: case 33005:
                return MesinTiffJpeg2000.buka(data, w, h, sampel,
                        bit, le);
            default:
                throw new Exception("kompresi TIFF " + kompresi
                        + " belum didukung mesin sendiri");
        }
    }

    private void bacaIfd(long ifd) throws Exception {
        int jumlah, ukuranEntri;
        if (besar) { jumlah = (int) u64(ifd); ukuranEntri = 20; }
        else { jumlah = u16((int) ifd); ukuranEntri = 12; }
        long dasar = ifd + (besar ? 8 : 2);
        for (int i = 0; i < jumlah; i++) {
            long o = dasar + (long) i * ukuranEntri;
            int kode = u16(o), tipe = u16(o + 2);
            long hitung = besar ? u64(o + 4) : u32(o + 4);
            int ukuranTipe = ukuranTipe(tipe);
            long total = hitung * ukuranTipe;
            long nilaiOffset;
            int ambang = besar ? 8 : 4;
            if (total <= ambang) nilaiOffset = o + (besar ? 12 : 8);
            else nilaiOffset = besar ? u64(o + 12) : u32(o + 8);
            long[] nilai = new long[(int) Math.min(hitung, 1_000_000)];
            for (int k = 0; k < nilai.length; k++) {
                long p = nilaiOffset + (long) k * ukuranTipe;
                nilai[k] = bacaNilai(p, tipe);
            }
            tag.put(kode, nilai);
            if (kode == 347 && total <= 10_000_000) {
                tagMentah.put(kode, Arrays.copyOfRange(d,
                        (int) nilaiOffset,
                        (int) Math.min(d.length, nilaiOffset + total)));
            }
        }
    }

    private static int ukuranTipe(int tipe) {
        switch (tipe) {
            case 3: case 8: return 2;
            case 4: case 9: case 11: case 13: return 4;
            case 5: case 10: case 12: case 16: case 17: case 18:
                return 8;
            default: return 1;
        }
    }

    private long bacaNilai(long p, int tipe) {
        switch (tipe) {
            case 3: case 8: return u16(p);
            case 4: case 9: case 11: case 13: return u32(p);
            case 16: case 17: case 18: return u64(p);
            case 5: case 10: { // rasional: pembilang saja cukup di sini
                long atas = u32(p), bawah = u32(p + 4);
                return bawah == 0 ? 0 : atas / bawah;
            }
            default:
                return p < d.length ? d[(int) p] & 0xFF : 0;
        }
    }

    private long nilai(int kode, long bawaan) {
        long[] v = tag.get(kode);
        return v == null || v.length == 0 ? bawaan : v[0];
    }

    private int u16(long o) {
        if (o + 1 >= d.length) return 0;
        int i = (int) o;
        return le ? (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8)
                : ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF);
    }

    private long u32(long o) {
        if (o + 3 >= d.length) return 0;
        int i = (int) o;
        long v = 0;
        for (int k = 0; k < 4; k++)
            v |= (long) (d[le ? i + k : i + 3 - k] & 0xFF) << (k * 8);
        return v;
    }

    private long u64(long o) {
        if (o + 7 >= d.length) return 0;
        int i = (int) o;
        long v = 0;
        for (int k = 0; k < 8; k++)
            v |= (long) (d[le ? i + k : i + 7 - k] & 0xFF) << (k * 8);
        return v;
    }
}
