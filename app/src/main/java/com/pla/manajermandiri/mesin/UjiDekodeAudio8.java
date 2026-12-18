package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji WMA 1/2, RealAudio 14.4K/28.8K, dan Cook. Nilai RMS acuan
 * dihitung dari keluaran ffmpeg untuk fixture yang sama;
 * fixture ada di UjiDekodeAudio8Fixture dan Fixture2.
 */
final class UjiDekodeAudio8 extends UjiMesin {
    private UjiDekodeAudio8() {}

    static void jalankan() throws Exception {
        cekBerkas("WMA 2 mono", UjiDekodeAudio8Fixture.WMA2_MONO,
                "wma", 22050, 1, "WMA 2", 0.08643, 0.08643);
        cekBerkas("WMA 1 8 kHz", UjiDekodeAudio8Fixture.WMA1_8K,
                "wma", 8000, 1, "WMA 1", 0.08618, 0.08618);
        cekBerkas("RealAudio 14.4K",
                UjiDekodeAudio8Fixture.RA144_RM,
                "rm", 8000, 1, "14.4K", 0.04303, 0.04303);
        cekBerkas("RealAudio 28.8K",
                UjiDekodeAudio8Fixture3.RA288_RM,
                "rm", 8000, 1, "28.8K", 0.02887, 0.02887);
        cekBerkas("Cook 32 kbps",
                UjiDekodeAudio8Fixture2.COOK_RM,
                "rm", 44100, 2, "Cook", 0.14727, 0.14978);
    }

    private static void cekBerkas(String nama, String fixture,
            String ext, int fs, int kanal, String format,
            double rmsKiri, double rmsKanan) throws Exception {
        byte[] isi = Base64.getDecoder().decode(fixture);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, ext);
        double kiri = rmsParuhKedua(h.pcm, 0);
        double kanan = rmsParuhKedua(h.pcm, 1);
        cek(h.fs == fs && h.kanalAsli == kanal
                        && h.format.contains(format)
                        && Math.abs(kiri - rmsKiri) < 0.005
                        && Math.abs(kanan - rmsKanan) < 0.005,
                nama + " bunyi lawan ffmpeg (" + h.format
                        + ", RMS paruh kedua "
                        + String.format(Locale.US, "%.5f/%.5f",
                                kiri, kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu." + ext, isi)
                        && MesinFormatAudio.bisaEditIsi(
                                "lagu." + ext, isi),
                "gerbang isi " + nama + " bisa putar+edit");
    }

    private static double rmsParuhKedua(float[] pcm, int kanal) {
        int frame = pcm.length / 2;
        double jumlah = 0;
        for (int i = frame / 2; i < frame; i++) {
            double v = pcm[i * 2 + kanal];
            jumlah += v * v;
        }
        return Math.sqrt(jumlah / Math.max(1, frame - frame / 2));
    }
}
