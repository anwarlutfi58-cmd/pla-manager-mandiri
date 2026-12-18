package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji ATRAC3+ stereo dari fixture publik; berkas penuh
 * 923648 frame berkorelasi 1,000000 lawan ffmpeg.
 */
final class UjiDekodeAudio15 extends UjiMesin {
    private UjiDekodeAudio15() {}

    static void jalankan() throws Exception {
        byte[] isi = Base64.getDecoder()
                .decode(UjiDekodeAudio15Fixture.ATRAC3PLUS);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, "oma");
        double kiri = rmsKanal(h.pcm, 0);
        double kanan = rmsKanal(h.pcm, 1);
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 10240
                        && h.format.contains("ATRAC3+")
                        && Math.abs(kiri - 0.009499) < 0.00001
                        && Math.abs(kanan - 0.010798) < 0.00001,
                "ATRAC3+ bunyi (" + h.format + ", frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f/%.6f",
                                kiri, kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.oma", isi)
                        && MesinFormatAudio.bisaEditIsi("lagu.oma",
                                isi),
                "gerbang isi ATRAC3+ bisa putar+edit");
    }

    private static double rmsKanal(float[] pcm, int kanal) {
        double jumlah = 0;
        int frame = pcm.length / 2;
        for (int i = 0; i < frame; i++) {
            double v = pcm[i * 2 + kanal];
            jumlah += v * v;
        }
        return Math.sqrt(jumlah / Math.max(1, frame));
    }
}
