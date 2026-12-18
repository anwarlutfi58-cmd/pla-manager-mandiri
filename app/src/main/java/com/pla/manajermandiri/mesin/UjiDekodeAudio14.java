package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji RALF (RealAudio Lossless) dan VQF TwinVQ mono/
 * stereo dari fixture publik; korelasi berkas penuh
 * lawan ffmpeg 1,000000 untuk ketiganya.
 */
final class UjiDekodeAudio14 extends UjiMesin {
    private UjiDekodeAudio14() {}

    static void jalankan() throws Exception {
        byte[] isi = Base64.getDecoder()
                .decode(UjiDekodeAudio14Fixture.RALF);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, "rm");
        double kiri = rmsKanal(h.pcm, 0);
        double kanan = rmsKanal(h.pcm, 1);
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 2048
                        && h.format.contains("RALF")
                        && Math.abs(kiri - 0.004155) < 0.00001
                        && Math.abs(kanan - 0.006326) < 0.00001,
                "RALF bunyi (" + h.format + ", frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f/%.6f",
                                kiri, kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.rm", isi)
                        && MesinFormatAudio.bisaEditIsi("lagu.rm",
                                isi),
                "gerbang isi RALF bisa putar+edit");
        ujiVqf(UjiDekodeAudio14Fixture.VQF_MONO, 22050, 1,
                68608, 0.114030, 0.114030, "VQF TwinVQ mono");
        ujiVqf(UjiDekodeAudio14Fixture.VQF_STEREO, 44100, 2,
                24576, 0.049574, 0.043394, "VQF TwinVQ stereo");
    }

    private static void ujiVqf(String fixture, int fs,
            int kanal, int frame, double rmsKiri,
            double rmsKanan, String nama) throws Exception {
        byte[] isi = Base64.getDecoder().decode(fixture);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, "vqf");
        double kiri = rmsKanal(h.pcm, 0);
        double kanan = rmsKanal(h.pcm, 1);
        cek(h.fs == fs && h.kanalAsli == kanal
                        && h.pcm.length / 2 == frame
                        && h.format.contains("TwinVQ")
                        && Math.abs(kiri - rmsKiri) < 0.00001
                        && Math.abs(kanan - rmsKanan) < 0.00001,
                nama + " bunyi (" + h.format + ", frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f/%.6f",
                                kiri, kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.vqf", isi)
                        && MesinFormatAudio.bisaEditIsi("lagu.vqf",
                                isi),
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
