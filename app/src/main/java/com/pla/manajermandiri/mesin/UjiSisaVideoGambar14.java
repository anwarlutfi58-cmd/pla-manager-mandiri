package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Bukti aliran bit nyata: RV30/RV40 sampel publik Real,
 * VP61 predator, RV20 bingkai B sampel Real asli, serta
 * sprite/GMC, OBMC, dan prediksi field MPEG-2 dari aliran
 * bit hasil encoder. PSNR lawan referensi ffmpeg (JPEG).
 * Blob fixture: panjang config 2 byte, config, jumlah
 * sampel 1 byte, tiap sampel panjang 3 byte + data.
 */
final class UjiSisaVideoGambar14 {
    private UjiSisaVideoGambar14() {}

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

    private static MesinGambarFormat.Gambar dekodeSemua(
            MesinVideoDekoder dekoder, Blob b) throws Exception {
        MesinGambarFormat.Gambar g = null;
        for (int i = 0; i < b.sampel.size(); i++)
            g = dekoder.dekode(b.sampel.get(i), i == 0);
        return g;
    }

    static void jalankan() throws Exception {
        // RV30 sample.rm: I/P/B sampai P 533 ms.
        Blob rv30 = baca(UjiSisaVideoGambar14Data1.RV30);
        MesinGambarFormat.Gambar g = dekodeSemua(
                new MesinRv34(true, 352, 240, rv30.config), rv30);
        double p = psnr(g, UjiSisaVideoGambar14Data1.RV30_REF);
        UjiMesin.cek(g.lebar == 352 && g.tinggi == 240 && p > 32,
                "rv30 sampel publik I/P/B PSNR>32 (" + p + ")");

        // RV40 dquant1.rm: I/P/B sampai B 200 ms.
        Blob rv40 = baca(UjiSisaVideoGambar14Data1.RV40);
        g = dekodeSemua(new MesinRv34(false, 352, 288,
                rv40.config), rv40);
        p = psnr(g, UjiSisaVideoGambar14Data1.RV40_REF);
        UjiMesin.cek(g.lebar == 352 && g.tinggi == 288 && p > 36,
                "rv40 sampel publik I/P/B PSNR>36 (" + p + ")");

        // RV20 ffrv20-buggy-atmos_small.rm: I/P lalu B tampil
        // di antara keduanya (slice/MBA sampel Real asli).
        Blob rv20 = baca(UjiSisaVideoGambar14Data2.RV20);
        g = dekodeSemua(new MesinRealVideo("rv20", 256, 192,
                rv20.config), rv20);
        p = psnr(g, UjiSisaVideoGambar14Data2.RV20_REF);
        UjiMesin.cek(g.lebar == 256 && g.tinggi == 192 && p > 25,
                "rv20 bingkai B sampel asli PSNR>25 (" + p + ")");

        // VP61 predator2_vp61.avi: I + 9 P boolean adaptif.
        Blob vp61 = baca(UjiSisaVideoGambar14Data2.VP61);
        g = dekodeSemua(new MesinVp6(320, 240, true, false), vp61);
        p = psnr(g, UjiSisaVideoGambar14Data2.VP61_REF);
        UjiMesin.cek(g.lebar == 320 && g.tinggi == 240 && p > 36,
                "vp61 predator boolean adaptif PSNR>36 (" + p + ")");

        // Sprite/GMC MPEG-4: S-VOP dari aliran bit libxvid.
        Blob gmc = baca(UjiSisaVideoGambar14Data3.GMC);
        MesinMpeg4 m4 = new MesinMpeg4(96, 64, gmc.config);
        g = dekodeSemua(m4, gmc);
        p = psnr(g, UjiSisaVideoGambar14Data3.GMC_REF);
        UjiMesin.cek(m4.spriteUsage == 2 && m4.titikWarp == 3
                && p > 30,
                "sprite gmc aliran bit PSNR>30 (" + p + ")");

        // OBMC MPEG-4: obmc_disable=0 di VOL aliran bit.
        Blob obmc = baca(UjiSisaVideoGambar14Data3.OBMC);
        m4 = new MesinMpeg4(96, 64, obmc.config);
        g = dekodeSemua(m4, obmc);
        int obmcMb = 0;
        for (boolean x : m4.obmcMb) if (x) obmcMb++;
        p = psnr(g, UjiSisaVideoGambar14Data3.OBMC_REF);
        UjiMesin.cek(!m4.obmcMati && obmcMb > 0 && p > 28,
                "obmc aliran bit PSNR>28 (" + p + ", mb="
                + obmcMb + ")");

        // Prediksi field MPEG-2 interlace dari aliran bit.
        Blob m2 = baca(UjiSisaVideoGambar14Data3.M2FIELD);
        MesinMpeg mpeg = new MesinMpeg(96, 64);
        g = dekodeSemua(mpeg, m2);
        p = psnr(g, UjiSisaVideoGambar14Data3.M2FIELD_REF);
        UjiMesin.cek(mpeg.pakaiField > 0 && p > 28,
                "mpeg2 field aliran bit PSNR>28 (" + p
                + ", field=" + mpeg.pakaiField + ")");
    }
}
