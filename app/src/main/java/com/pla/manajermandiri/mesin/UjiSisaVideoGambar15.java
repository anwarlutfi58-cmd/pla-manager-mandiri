package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Bukti lanjutan aliran bit: RV40 dquant1 melewati P 320 ms
 * dan B sesudahnya, RV20 atmos sampai B 1189 ms, dual-prime
 * serta 16x8 MPEG-2 dari bitstream buatan sah, dan
 * data-partitioned + interlace field-prediction MPEG-4.
 * PSNR lawan JPEG referensi ffmpeg, kecuali DP MPEG-4:
 * ffmpeg sendiri melaporkan slice mismatch pada gabungan
 * DP+interlace ini, jadi yang dicek adalah mode terbaca
 * dari aliran bit dan makroblok field benar-benar terpakai.
 * Blob sama seperti UjiSisaVideoGambar14.
 */
final class UjiSisaVideoGambar15 {
    private UjiSisaVideoGambar15() {}

    private static final class Blob {
        byte[] config;
        final List<byte[]> sampel = new ArrayList<>();
    }

    private static Blob baca(String... bagianB64) {
        // Blob besar dibagi beberapa konstanta; tiap bagian
        // didekode sendiri agar tidak jadi string raksasa.
        int panjang = 0;
        byte[][] potong = new byte[bagianB64.length][];
        for (int i = 0; i < bagianB64.length; i++) {
            potong[i] = Base64.getDecoder().decode(bagianB64[i]);
            panjang += potong[i].length;
        }
        byte[] d = new byte[panjang];
        int posisi = 0;
        for (byte[] x : potong) {
            System.arraycopy(x, 0, d, posisi, x.length);
            posisi += x.length;
        }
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
        // RV40 dquant1: 13 sampel dekode I/P/B sampai B
        // 520 ms, melewati P 320 ms (MB intra4x4 di inter).
        Blob rv40 = baca(UjiSisaVideoGambar15Data1.RV40_PANJANG);
        MesinRv34 rv = new MesinRv34(false, 352, 288,
                rv40.config);
        MesinGambarFormat.Gambar g = dekodeSemua(rv, rv40);
        double p = psnr(g,
                UjiSisaVideoGambar15Data1.RV40_PANJANG_REF);
        UjiMesin.cek(rv40.sampel.size() == 13
                && rv.ptsTerakhir == 520 && p > 38,
                "rv40 dquant1 sampai B520 PSNR>38 (" + p + ")");

        // RV20 atmos: 19 sampel sampai B 1189 ms; prediktor
        // MV Annex D, kandidat kanan-atas hilang, dan
        // rounding setengah-piksel ikut terbukti.
        Blob rv20 = baca(UjiSisaVideoGambar15Data2.RV20_PANJANG_A,
                UjiSisaVideoGambar15Data2.RV20_PANJANG_B);
        g = dekodeSemua(new MesinRealVideo("rv20", 256, 192,
                rv20.config), rv20);
        p = psnr(g, UjiSisaVideoGambar15Data2.RV20_PANJANG_REF);
        UjiMesin.cek(rv20.sampel.size() == 19 && p > 36,
                "rv20 atmos sampai B1189 PSNR>36 (" + p + ")");

        // Dual-prime gambar bingkai MPEG-2: I lalu P dengan
        // dmvector tersisip per komponen vektor gerak.
        Blob m2 = baca(UjiSisaVideoGambar15Data1.M2_DUAL);
        MesinMpeg mpeg = new MesinMpeg(32, 32);
        g = dekodeSemua(mpeg, m2);
        p = psnr(g, UjiSisaVideoGambar15Data1.M2_DUAL_REF);
        UjiMesin.cek(mpeg.pakaiDualPrime > 0 && p > 40,
                "mpeg2 dual-prime bingkai PSNR>40 (" + p
                + ", dual=" + mpeg.pakaiDualPrime + ")");

        // Gambar field MPEG-2: P field pertama dual-prime,
        // P field kedua 16x8, hasil woven lawan ffmpeg.
        m2 = baca(UjiSisaVideoGambar15Data1.M2_FIELD);
        mpeg = new MesinMpeg(32, 32);
        g = dekodeSemua(mpeg, m2);
        p = psnr(g, UjiSisaVideoGambar15Data1.M2_FIELD_REF);
        UjiMesin.cek(mpeg.pakaiDualPrime > 0
                && mpeg.pakai16x8 > 0 && p > 40,
                "mpeg2 dual-prime field + 16x8 PSNR>40 (" + p
                + ", dual=" + mpeg.pakaiDualPrime
                + ", 16x8=" + mpeg.pakai16x8 + ")");

        // DP+interlace MPEG-4: I-VOP lalu P-VOP dengan dua
        // makroblok field_prediction di partisi kedua.
        Blob m4 = baca(UjiSisaVideoGambar15Data1.M4_DP_FIELD);
        MesinMpeg4 mpeg4 = new MesinMpeg4(32, 32, m4.config);
        g = dekodeSemua(mpeg4, m4);
        int fieldMb = 0;
        for (boolean x : mpeg4.fieldMb) if (x) fieldMb++;
        UjiMesin.cek(mpeg4.dataPartisi && mpeg4.interlace
                && fieldMb == 2 && g.lebar == 32
                && g.tinggi == 32,
                "mpeg4 dp+interlace field-prediction mb="
                + fieldMb);
    }
}
