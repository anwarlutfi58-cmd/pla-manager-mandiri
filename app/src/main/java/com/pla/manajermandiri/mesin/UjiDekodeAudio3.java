package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * Uji dekode audio gelombang 3: MMF urutan nada FM/MA format
 * 0/1/2 dan MP3 di Awa, OMA LPCM/MP3, ASF MP3, serta penolakan
 * jujur WMA2, RealAudio 14.4, ATRAC3 rusak, dan OMA terenkripsi,
 * serta Speex narrowband ffmpeg yang kini bunyi sendiri.
 * Fixture di UjiDekodeAudio3Fixture (ffmpeg di VM untuk
 * ASF/WMA/Speex/RealAudio; SMAF/EA3 disusun menurut
 * spesifikasinya). RMS MP3 dibandingkan keluaran ffmpeg untuk
 * fixture yang sama (0,0970). Dijalankan UjiDekodeAudio2.
 */
final class UjiDekodeAudio3 extends UjiMesin {
    private UjiDekodeAudio3() {}

    static void jalankan() throws Exception {
        ujiMmfFm();
        ujiMp3DalamWadah();
        ujiOmaLpcm();
        ujiDitolakJujur();
    }

    private static double rms(float[] pcm) {
        double s = 0;
        for (float v : pcm) s += (double) v * v;
        return Math.sqrt(s / Math.max(1, pcm.length));
    }

    private static double amplitudoNada(float[] pcm, int fs, double f,
                                        int mulaiFrame, int frame) {
        double w = 2 * Math.PI * f / fs;
        double koef = 2 * Math.cos(w), s1 = 0, s2 = 0;
        int n = Math.min(frame, pcm.length / 2 - mulaiFrame);
        for (int i = 0; i < n; i++) {
            double s = pcm[(mulaiFrame + i) * 2] + koef * s1 - s2;
            s2 = s1; s1 = s;
        }
        return Math.sqrt(Math.max(0, s1 * s1 + s2 * s2
                - koef * s1 * s2)) / Math.max(1, n) * 2;
    }

    private static void cekNada(String nama, MesinDekodePcm.Hasil h,
                                double frek, int mulaiFrame, int frame,
                                double rmsMin) {
        double a = amplitudoNada(h.pcm, h.fs, frek, mulaiFrame, frame);
        double a2 = amplitudoNada(h.pcm, h.fs, frek * 2,
                mulaiFrame, frame);
        cek(rms(h.pcm) > rmsMin && a > a2,
                nama + " bunyi nada " + (int) frek + " (" + h.format
                        + ", fs " + h.fs + ", frame " + h.pcm.length / 2
                        + ", RMS " + String.format(Locale.US, "%.4f",
                        rms(h.pcm)) + ", nada="
                        + String.format(Locale.US, "%.4f", a) + ")");
    }

    private static MesinDekodePcm.Hasil dekode(String b64, String ext)
            throws Exception {
        return MesinDekodePcm.dekode(
                Base64.getDecoder().decode(b64), ext);
    }

    private static void ujiMmfFm() throws Exception {
        // Nada A4 (440) 0,5 dtk lalu B4 (494) 0,5 dtk.
        String[][] kasus = {
                {UjiDekodeAudio3Fixture.MMF_FM2, "format 2"},
                {UjiDekodeAudio3Fixture.MMF_FM1, "format 1 Huffman"},
                {UjiDekodeAudio3Fixture.MMF_FM0, "format 0 Handy"}};
        for (String[] k : kasus) {
            MesinDekodePcm.Hasil h = dekode(k[0], "mmf");
            cek(h.fs == 44100 && h.pcm.length / 2 > 44100,
                    "MMF FM " + k[1] + " render >1 dtk: "
                            + h.pcm.length / 2 + " frame");
            cekNada("MMF FM " + k[1] + " A4", h, 440, 4410, 17640,
                    0.02);
            cekNada("MMF FM " + k[1] + " B4", h, 494, 26460, 17640,
                    0.02);
        }
    }

    private static void ujiMp3DalamWadah() throws Exception {
        String[][] kasus = {
                {UjiDekodeAudio3Fixture.MMF_MP3, "mmf", "MMF Awa MP3"},
                {UjiDekodeAudio3Fixture.OMA_MP3, "oma", "OMA MP3"},
                {UjiDekodeAudio3Fixture.ASF_MP3, "wma", "ASF MP3"}};
        for (String[] k : kasus) {
            MesinDekodePcm.Hasil h = dekode(k[0], k[1]);
            cek(h.fs == 44100 && h.format.contains("MP3"),
                    k[2] + " dikenali: " + h.format);
            cekNada(k[2], h, 440, 4410, 17640, 0.05);
            // RMS ffmpeg untuk fixture shine yang sama: 0,0970.
            cek(Math.abs(rms(h.pcm) - 0.0970) < 0.005,
                    k[2] + " RMS dekat ffmpeg: " + rms(h.pcm));
        }
    }

    private static void ujiOmaLpcm() throws Exception {
        MesinDekodePcm.Hasil h = dekode(
                UjiDekodeAudio3Fixture.OMA_LPCM, "oma");
        cek(h.fs == 44100 && h.kanalAsli == 2
                && h.pcm.length / 2 == 2205,
                "OMA LPCM 2205 frame stereo: " + h.format);
        cekNada("OMA LPCM", h, 440, 0, 2205, 0.1);
    }

    private static void cekPesan(String nama, byte[] berkas, String ext,
                                 String harusAda) {
        try {
            MesinDekodePcm.dekode(berkas, ext);
            cek(false, nama + " seharusnya ditolak jujur");
        } catch (Exception e) {
            cek(e.getMessage() != null
                    && e.getMessage().contains(harusAda),
                    nama + " ditolak dengan pesan: " + e.getMessage());
        }
    }

    private static void ujiDitolakJujur() throws Exception {
        MesinDekodePcm.Hasil wma = dekode(
                UjiDekodeAudio3Fixture.WMA2, "wma");
        cek(wma.format.contains("WMA 2") && wma.pcm.length > 0,
                "WMA 2 ffmpeg bunyi sendiri: " + wma.format
                        + ", frame " + wma.pcm.length / 2);
        MesinDekodePcm.Hasil spx = dekode(
                UjiDekodeAudio3Fixture.SPX, "spx");
        cek(spx.fs == 8000 && spx.format.contains("Speex narrowband")
                && spx.pcm.length / 2 >= 2080,
                "Speex ffmpeg bunyi sendiri: " + spx.format
                        + ", frame " + spx.pcm.length / 2);
        cekNada("Speex ffmpeg", spx, 440, 400, 1600, 0.03);
        MesinDekodePcm.Hasil ra = dekode(
                UjiDekodeAudio3Fixture.RA144, "ra");
        cek(ra.format.contains("14.4K") && ra.pcm.length > 0,
                "RealAudio 14.4 ffmpeg bunyi sendiri: "
                        + ra.format + ", frame "
                        + ra.pcm.length / 2);
        cekPesan("OMA ATRAC3 rusak",
                Base64.getDecoder().decode(
                        UjiDekodeAudio3Fixture.OMA_ATRAC3), "oma",
                "ATRAC3 rusak");
        cekPesan("OMA terenkripsi",
                Base64.getDecoder().decode(
                        UjiDekodeAudio3Fixture.OMA_ENC), "oma",
                "OpenMG");
        cekPesan("DVF", "MS_VOICE\0\0\0\0SONY"
                .getBytes(StandardCharsets.US_ASCII), "dvf", "LPEC");
        cekPesan("ATRAC9 RIFF", "RIFF\0\0\0\0WAVEfmt "
                .getBytes(StandardCharsets.US_ASCII), "at9", "ATRAC9");
    }
}
