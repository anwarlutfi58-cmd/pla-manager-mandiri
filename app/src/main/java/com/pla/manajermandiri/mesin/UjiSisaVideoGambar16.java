package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Bukti VP6 sisa: Huffman, interlaced, VP6F, VP6A dari sampel
 * publik sah. Huffman: g36.vp6 (fate-suite ea-vp6) bingkai
 * 10-21, semua Huffman, Y bit-exact lawan ffmpeg. Interlaced:
 * interlaced32x32.avi (fate-suite vp6) 80 bingkai, semua
 * selang-seling, Y bit-exact. VP6F: clip1024.flv (fate-suite
 * flash-vp6) 20 bingkai. VP6A: 300x180-Scr-f8-056alpha.mov
 * (fate-suite flash-vp6) 15 bingkai, warna + alfa. PSNR lawan
 * JPEG referensi ffmpeg bingkai terakhir fixture.
 * Blob sama seperti UjiSisaVideoGambar14.
 */
final class UjiSisaVideoGambar16 {
    private UjiSisaVideoGambar16() {}

    private static final class Blob {
        byte[] config;
        final List<byte[]> sampel = new ArrayList<>();
    }

    private static Blob baca(String b64) {
        byte[] d = Base64.getDecoder().decode(b64);
        Blob b = new Blob();
        int cl = ((d[0] & 0xFF) << 8) | (d[1] & 0xFF);
        b.config = Arrays.copyOfRange(d, 2, 2 + cl);
        int q = 2 + cl;
        int n = d[q++] & 0xFF;
        for (int i = 0; i < n; i++) {
            int ln = ((d[q] & 0xFF) << 16)
                    | ((d[q + 1] & 0xFF) << 8) | (d[q + 2] & 0xFF);
            q += 3;
            b.sampel.add(Arrays.copyOfRange(d, q, q + ln));
            q += ln;
        }
        return b;
    }

    private static double psnr(MesinGambarFormat.Gambar g,
            String refB64) throws Exception {
        MesinGambarFormat.Gambar r = MesinJpeg.dekode(
                Base64.getDecoder().decode(refB64));
        double mse = 0;
        for (int i = 0; i < g.argb.length; i++) {
            int dr = ((g.argb[i] >> 16) & 0xFF)
                    - ((r.argb[i] >> 16) & 0xFF);
            int dg = ((g.argb[i] >> 8) & 0xFF)
                    - ((r.argb[i] >> 8) & 0xFF);
            int db = (g.argb[i] & 0xFF) - (r.argb[i] & 0xFF);
            mse += dr * dr + dg * dg + db * db;
        }
        mse /= g.argb.length * 3.0;
        return mse == 0 ? 999 : 10 * Math.log10(65025 / mse);
    }

    private static double psnrAlfa(MesinGambarFormat.Gambar g,
            String refB64) throws Exception {
        MesinGambarFormat.Gambar r = MesinJpeg.dekode(
                Base64.getDecoder().decode(refB64));
        double mse = 0;
        for (int i = 0; i < g.argb.length; i++) {
            int d = (g.argb[i] >>> 24)
                    - ((r.argb[i] >> 16) & 0xFF);
            mse += d * d;
        }
        mse /= g.argb.length;
        return mse == 0 ? 999 : 10 * Math.log10(65025 / mse);
    }

    /** Dekode semua; hasil[0]=gambar, [1]=jml Huffman, [2]=jml il. */
    private static Object[] dekodeSemua(MesinVp6 dekoder, Blob b)
            throws Exception {
        MesinGambarFormat.Gambar g = null;
        int huff = 0, il = 0;
        for (int i = 0; i < b.sampel.size(); i++) {
            g = dekoder.dekode(b.sampel.get(i), i == 0);
            if (dekoder.pakaiHuffman) huff++;
            if (dekoder.selangSeling != 0) il++;
        }
        return new Object[] {g, huff, il};
    }

    static void jalankan() throws Exception {
        // VP6 Huffman: g36 bingkai 10-21, 12/12 Huffman.
        Blob huff = baca(UjiSisaVideoGambar16Data1.HUFF);
        Object[] h = dekodeSemua(
                new MesinVp6(192, 192, true, false), huff);
        MesinGambarFormat.Gambar g =
                (MesinGambarFormat.Gambar) h[0];
        double p = psnr(g, UjiSisaVideoGambar16Data2.HUFF_REF);
        UjiMesin.cek((Integer) h[1] == 12 && p > 36,
                "vp6 huffman g36 12 bingkai PSNR>36 (" + p + ")");

        // VP6 interlaced: 80/80 selang-seling.
        Blob il = baca(UjiSisaVideoGambar16Data3.IL);
        Object[] s = dekodeSemua(
                new MesinVp6(32, 32, true, false), il);
        g = (MesinGambarFormat.Gambar) s[0];
        p = psnr(g, UjiSisaVideoGambar16Data2.IL_REF);
        UjiMesin.cek((Integer) s[2] == 80 && p > 36,
                "vp6 interlaced 80 bingkai PSNR>36 (" + p + ")");

        // VP6F Flash: clip1024 20 bingkai, config penyesuaian.
        Blob vp6f = baca(UjiSisaVideoGambar16Data2.VP6F);
        MesinVp6 d6f = new MesinVp6(112, 80, false, false);
        if (vp6f.config.length == 1) {
            d6f.potongLebar = (vp6f.config[0] & 0xFF) >> 4;
            d6f.potongTinggi = vp6f.config[0] & 0x0F;
        }
        Object[] f = dekodeSemua(d6f, vp6f);
        g = (MesinGambarFormat.Gambar) f[0];
        p = psnr(g, UjiSisaVideoGambar16Data2.VP6F_REF);
        UjiMesin.cek(g.lebar == 112 && g.tinggi == 80 && p > 36,
                "vp6f clip1024 PSNR>36 (" + p + ")");

        // Potong VP6F: ukuran tampil kosong + penyesuaian
        // lebar 10 mengurangi lebar tampil dari lebar kode.
        MesinVp6 potong = new MesinVp6(0, 0, false, false);
        potong.potongLebar = 10;
        MesinGambarFormat.Gambar gp =
                potong.dekode(vp6f.sampel.get(0), true);
        UjiMesin.cek(gp.lebar == 102 && gp.tinggi == 80,
                "vp6f potong penyesuaian lebar");

        // VP6A alfa: warna + kanal alfa 15 bingkai.
        Blob vp6a = baca(UjiSisaVideoGambar16Data2.VP6A);
        Object[] a = dekodeSemua(
                new MesinVp6(300, 180, false, true), vp6a);
        g = (MesinGambarFormat.Gambar) a[0];
        p = psnr(g, UjiSisaVideoGambar16Data3.VP6A_REF);
        double pa = psnrAlfa(g,
                UjiSisaVideoGambar16Data3.VP6A_ALFA_REF);
        UjiMesin.cek(g.lebar == 300 && g.tinggi == 180
                && p > 36 && pa > 30,
                "vp6a warna PSNR>36 (" + p + ") alfa>30 ("
                + pa + ")");
    }
}
