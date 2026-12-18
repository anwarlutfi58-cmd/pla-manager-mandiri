package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji HE-AAC SBR kopling (tengah/balance) dari fixture
 * publik: stereo 44100 Hz, 182272 frame, RMS sama dengan
 * ffmpeg dan korelasi 0,973991/0,973475 pada geser -385.
 * Dulu dtdf balance tidak dibaca sehingga bingkai kopling
 * terpotong dan jatuh ke inti 1024 sampel.
 */
final class UjiDekodeAudio18 extends UjiMesin {
    private UjiDekodeAudio18() {}

    static void jalankan() throws Exception {
        byte[] isi = Base64.getDecoder().decode(
                UjiDekodeAudio18Fixture.SBR_KOPLING);
        MesinDekodePcm.Hasil h =
                MesinDekodePcm.dekode(isi, "aac");
        int frame = h.pcm.length / 2;
        double jumlah = 0;
        for (float v : h.pcm) jumlah += (double) v * v;
        double rms = Math.sqrt(jumlah
                / Math.max(1, h.pcm.length));
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && frame == 182272
                        && h.format.contains("HE-AAC")
                        && Math.abs(rms - 0.089220) < 0.00001,
                "SBR kopling bunyi (" + h.format + ", frame "
                        + frame + ", RMS " + String.format(
                                Locale.US, "%.6f", rms) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.aac", isi)
                        && MesinFormatAudio.bisaEditIsi(
                                "lagu.aac", isi),
                "gerbang isi SBR kopling bisa putar+edit");
    }
}
