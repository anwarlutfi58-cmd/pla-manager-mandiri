package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji AC-3 umum: surround 5.1, mono 44,1 kHz, stereo 128k
 * coupling rendah, pink-noise, dan WAV AC-3. Fixture nyata
 * ffmpeg; korelasi penuh lawan ffmpeg 1,000000 (pink-noise
 * 0,994 karena dither acak bap 0 yang memang bebas; 5.1
 * koefisien per kanal tepat, beda hanya normalisasi+LFE).
 */
final class UjiDekodeAudio10 extends UjiMesin {
    private UjiDekodeAudio10() {}

    static void jalankan() throws Exception {
        uji(UjiDekodeAudio10Fixture.AC3_51, "ac3", 48000, 6,
                0.153087, 0.153649, "AC-3 surround 5.1 448k");
        uji(UjiDekodeAudio10Fixture.AC3_MONO441, "ac3", 44100, 1,
                0.265637, 0.265637, "AC-3 mono 44,1k");
        uji(UjiDekodeAudio10Fixture.AC3_ST128, "ac3", 48000, 2,
                0.297869, 0.297296, "AC-3 stereo 128k coupling rendah");
        uji(UjiDekodeAudio10Fixture.AC3_PINK, "ac3", 48000, 2,
                0.066726, 0.066732, "AC-3 pink-noise 192k");
        byte[] wav = Base64.getDecoder().decode(
                UjiDekodeAudio10Fixture.WAV_AC3);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(wav, "wav");
        double kiri = rmsKanal(h.pcm, 0);
        cek(h.fs == 48000 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 9216
                        && h.format.contains("WAV AC-3")
                        && Math.abs(kiri - 0.297869) < 0.00001,
                "WAV AC-3 bunyi sama mentahnya (" + h.format
                        + ", RMS " + String.format(Locale.US,
                                "%.6f", kiri) + ")");
        // ASC HE-AAC eksplisit: keluaran 48k, inti LC 24k.
        int[] ascSbr = MesinAac.bacaKonfigSpesifik(
                new byte[]{0x29, (byte) 0x93, 0x08, 0x00}, 0);
        int[] ascPs = MesinAac.bacaKonfigSpesifik(
                new byte[]{(byte) 0xE9, (byte) 0x93, 0x08, 0x00}, 0);
        cek(ascSbr != null && ascSbr[0] == 1 && ascSbr[1] == 6
                        && ascSbr[2] == 2 && ascSbr[3] == 1
                        && ascPs != null && ascPs[1] == 6
                        && ascPs[3] == 2,
                "ASC SBR/PS eksplisit inti LC 24k terbaca");
        // Gain PQF SSR sintetik: band 1 alev 2 -> faktor 2,
        // band 0 tanpa gain tidak berubah.
        MesinAacKanal.Kanal kanalSsr = new MesinAacKanal.Kanal();
        kanalSsr.info = new MesinAacBit.Info();
        kanalSsr.info.urutan = 0;
        kanalSsr.gainSsr = new int[][][]{{{2, 0}}};
        float[] nadaBand1 = new float[1024];
        float[] nadaBand0 = new float[1024];
        for (int i = 0; i < 1024; i++) {
            nadaBand1[i] = (float) (0.1 * Math.sin(
                    2 * Math.PI * 192 * i / 1024));
            nadaBand0[i] = (float) (0.1 * Math.sin(
                    2 * Math.PI * 64 * i / 1024));
        }
        MesinAacSsr.terapkan(nadaBand1, kanalSsr);
        MesinAacSsr.terapkan(nadaBand0, kanalSsr);
        double rmsBand1 = 0, rmsBand0 = 0;
        for (int i = 0; i < 1024; i++) {
            rmsBand1 += nadaBand1[i] * nadaBand1[i];
            rmsBand0 += nadaBand0[i] * nadaBand0[i];
        }
        rmsBand1 = Math.sqrt(rmsBand1 / 1024);
        rmsBand0 = Math.sqrt(rmsBand0 / 1024);
        cek(Math.abs(rmsBand1 - 0.141421) < 0.002
                        && Math.abs(rmsBand0 - 0.070711) < 0.002,
                "gain PQF SSR band1 x2, band0 tetap (RMS "
                        + String.format(Locale.US, "%.6f/%.6f",
                                rmsBand1, rmsBand0) + ")");
        byte[] adtsSsr = {(byte) 0xFF, (byte) 0xF1, (byte) 0x98, 0x40};
        byte[] adtsLc = {(byte) 0xFF, (byte) 0xF1, 0x58, 0x40};
        cek(MesinFormatAudio.bisaPutarIsi("lagu.aac", adtsSsr)
                        && MesinFormatAudio.bisaEditIsi("lagu.aac", adtsSsr)
                        && MesinFormatAudio.bisaPutarIsi("lagu.aac", adtsLc)
                        && MesinFormatAudio.bisaEditIsi("lagu.aac", adtsLc),
                "gerbang ADTS SSR dan LC terbuka");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.wav", wav)
                        && MesinFormatAudio.bisaEditIsi("lagu.wav", wav),
                "gerbang isi WAV AC-3 bisa putar+edit");
    }

    private static void uji(String fixture, String ext, int fs,
            int kanal, double rmsKiri, double rmsKanan, String nama)
            throws Exception {
        byte[] isi = Base64.getDecoder().decode(fixture);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, ext);
        double kiri = rmsKanal(h.pcm, 0);
        double kanan = rmsKanal(h.pcm, 1);
        cek(h.fs == fs && h.kanalAsli == kanal
                        && h.pcm.length / 2 == 9216
                        && h.format.contains("AC-3")
                        && Math.abs(kiri - rmsKiri) < 0.00001
                        && Math.abs(kanan - rmsKanan) < 0.00001,
                nama + " bunyi (" + h.format + ", frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f/%.6f",
                                kiri, kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu." + ext, isi)
                        && MesinFormatAudio.bisaEditIsi("lagu." + ext, isi),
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
