package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji WMA Pro mono dan WMA Lossless stereo dari fixture
 * publik; berkas penuh Pro mono/stereo/5.1 berkorelasi
 * 1,000000 dan Lossless persis sampel-per-sampel lawan
 * ffmpeg.
 */
final class UjiDekodeAudio16 extends UjiMesin {
    private UjiDekodeAudio16() {}

    static void jalankan() throws Exception {
        byte[] isi = Base64.getDecoder()
                .decode(UjiDekodeAudio16Fixture.WMA_PRO_MONO);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, "wma");
        double rms = 0;
        int frame = h.pcm.length / 2;
        for (int i = 0; i < frame; i++) {
            double v = h.pcm[i * 2];
            rms += v * v;
        }
        rms = Math.sqrt(rms / Math.max(1, frame));
        cek(h.fs == 16000 && h.kanalAsli == 1 && frame == 35328
                        && h.format.contains("WMA Pro")
                        && Math.abs(rms - 0.011930) < 0.00001,
                "WMA Pro bunyi (" + h.format + ", frame " + frame
                        + ", RMS " + String.format(Locale.US,
                                "%.6f", rms) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.wma", isi)
                        && MesinFormatAudio.bisaEditIsi("lagu.wma",
                                isi),
                "gerbang isi WMA Pro bisa putar+edit");
        byte[] isi2 = Base64.getDecoder().decode(
                UjiDekodeAudio16Fixture2.WMA_LOSSLESS);
        MesinDekodePcm.Hasil h2 =
                MesinDekodePcm.dekode(isi2, "wma");
        double[] rms2 = new double[2];
        int frame2 = h2.pcm.length / 2;
        for (int c = 0; c < 2; c++) {
            double jumlah = 0;
            for (int i = 0; i < frame2; i++) {
                double v = h2.pcm[i * 2 + c];
                jumlah += v * v;
            }
            rms2[c] = Math.sqrt(jumlah / Math.max(1, frame2));
        }
        cek(h2.fs == 44100 && h2.kanalAsli == 2
                        && frame2 == 10240
                        && h2.format.contains("WMA Lossless")
                        && Math.abs(rms2[0] - 0.003494) < 0.00001
                        && Math.abs(rms2[1] - 0.005428) < 0.00001,
                "WMA Lossless bunyi (" + h2.format + ", frame "
                        + frame2 + ", RMS " + String.format(
                                Locale.US, "%.6f/%.6f",
                                rms2[0], rms2[1]) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.wma", isi2)
                        && MesinFormatAudio.bisaEditIsi("lagu.wma",
                                isi2),
                "gerbang isi WMA Lossless bisa putar+edit");
    }
}
