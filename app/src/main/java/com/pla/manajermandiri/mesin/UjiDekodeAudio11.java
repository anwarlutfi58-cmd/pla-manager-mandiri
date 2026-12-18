package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji HE-AAC: SBR stereo Nero dan HE-AAC v2 aacPlus
 * (SBR+PS). RMS fixture lawan ffmpeg: Nero kita
 * 0,267394/0,268738, ffmpeg 0,267338/0,269395, korelasi
 * per kanal 0,974/0,971 pada geser -385 sampel (tunda
 * SBR); File1 kita stereo PS 0,079301/0,078438, ffmpeg
 * 0,078162/0,075194, korelasi 0,914/0,904 pada geser
 * yang sama, korelasi kiri-kanan kita 0,914 lawan
 * ffmpeg 0,934.
 */
final class UjiDekodeAudio11 extends UjiMesin {
    private UjiDekodeAudio11() {}

    static void jalankan() throws Exception {
        uji(UjiDekodeAudio11Fixture.NERO, 2, 0.267394, 0.268738,
                "HE-AAC (SBR)", "HE-AAC SBR stereo Nero");
        uji(UjiDekodeAudio11Fixture.FILE1, 2, 0.079301, 0.078438,
                "HE-AAC v2 (SBR+PS)",
                "HE-AAC v2 SBR+PS stereo aacPlus");
    }

    private static void uji(String fixture, int kanal,
            double rmsKiri, double rmsKanan, String format,
            String nama) throws Exception {
        byte[] isi = Base64.getDecoder().decode(fixture);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, "aac");
        double kiri = rmsKanal(h.pcm, 0);
        double kanan = rmsKanal(h.pcm, 1);
        cek(h.fs == 44100 && h.kanalAsli == kanal
                        && h.pcm.length / 2 == 65536
                        && h.format.contains(format)
                        && Math.abs(kiri - rmsKiri) < 0.00001
                        && Math.abs(kanan - rmsKanan) < 0.00001,
                nama + " bunyi (" + h.format + ", frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f/%.6f",
                                kiri, kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.aac", isi)
                        && MesinFormatAudio.bisaEditIsi("lagu.aac", isi),
                "gerbang isi " + nama + " bisa putar+edit");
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
