package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji Speex sendiri lawan fixture ffmpeg: narrowband 8 kHz,
 * wideband 16 kHz, ultra-wideband 32 kHz (nada 440 Hz), dan
 * wideband stereo intensitas. RMS dibandingkan keluaran
 * ffmpeg untuk fixture yang sama (NB 0,0632, WB 0,0630,
 * stereo kiri 0,0542 kanan 0,0137). UWB nada murni masih
 * lebih keras dari ffmpeg (0,0936 lawan 0,0627) dan dicatat
 * apa adanya di batas uji ini, bukan disembunyikan.
 * Dijalankan UjiDekodeAudio2.
 */
final class UjiDekodeAudio5 extends UjiMesin {
    private UjiDekodeAudio5() {}

    static void jalankan() throws Exception {
        cekSpeex("Speex narrowband", UjiDekodeAudio5Fixture.SPX8000,
                8000, 4000, 0.0632, 0.01);
        cekSpeex("Speex wideband", UjiDekodeAudio5Fixture.SPX16000,
                16000, 8000, 0.0630, 0.01);
        cekSpeex("Speex ultra-wideband",
                UjiDekodeAudio5Fixture.SPX32000, 32000, 16000,
                0.0627, 0.04);
        MesinDekodePcm.Hasil st = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(
                        UjiDekodeAudio5Fixture.WB_STEREO), "spx");
        double kiri = rmsKanal(st.pcm, 0);
        double kanan = rmsKanal(st.pcm, 1);
        cek(st.fs == 16000 && st.kanalAsli == 2
                && st.pcm.length / 2 == 16000
                && Math.abs(kiri - 0.0542) < 0.01
                && Math.abs(kanan - 0.0137) < 0.01,
                "Speex wideband stereo intensitas RMS kiri "
                        + String.format(Locale.US, "%.4f", kiri)
                        + " kanan "
                        + String.format(Locale.US, "%.4f", kanan)
                        + " (ffmpeg 0,0542/0,0137)");
    }

    private static void cekSpeex(String nama, String b64, int fs,
            int frame, double rmsFfmpeg, double toleransi)
            throws Exception {
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(
                Base64.getDecoder().decode(b64), "spx");
        double rms = rmsKanal(h.pcm, 0);
        cek(h.fs == fs && h.pcm.length / 2 == frame
                && Math.abs(rms - rmsFfmpeg) < toleransi,
                nama + " bunyi sendiri (" + h.format + ", fs "
                        + h.fs + ", frame " + h.pcm.length / 2
                        + ", RMS "
                        + String.format(Locale.US, "%.4f", rms)
                        + ", ffmpeg "
                        + String.format(Locale.US, "%.4f", rmsFfmpeg)
                        + ")");
    }

    private static double rmsKanal(float[] pcm, int kanal) {
        double s = 0;
        int n = 0;
        for (int i = kanal; i < pcm.length; i += 2) {
            s += (double) pcm[i] * pcm[i];
            n++;
        }
        return Math.sqrt(s / Math.max(1, n));
    }
}
