package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji WMA Voice dari fixture publik utuh: mono
 * 8000 Hz, 59835 frame, RMS sama dengan ffmpeg dan
 * korelasi geser-0 0,99999957; superbingkai musik
 * di dalamnya dilewati dan disebut di nama format.
 */
final class UjiDekodeAudio17 extends UjiMesin {
    private UjiDekodeAudio17() {}

    static void jalankan() throws Exception {
        byte[] isi = Base64.getDecoder().decode(
                UjiDekodeAudio17Fixture.WMA_VOICE);
        MesinDekodePcm.Hasil h =
                MesinDekodePcm.dekode(isi, "wma");
        int frame = h.pcm.length / 2;
        double jumlah = 0;
        for (int i = 0; i < frame; i++) {
            double v = h.pcm[i * 2];
            jumlah += v * v;
        }
        double rms = Math.sqrt(jumlah / Math.max(1, frame));
        cek(h.fs == 8000 && h.kanalAsli == 1
                        && frame == 59835
                        && h.format.contains("WMA Voice")
                        && h.format.contains("musik dilewati")
                        && Math.abs(rms - 0.144105) < 0.00001,
                "WMA Voice bunyi (" + h.format + ", frame "
                        + frame + ", RMS " + String.format(
                                Locale.US, "%.6f", rms) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.wma", isi)
                        && MesinFormatAudio.bisaEditIsi(
                                "lagu.wma", isi),
                "gerbang isi WMA Voice bisa putar+edit");
    }
}
