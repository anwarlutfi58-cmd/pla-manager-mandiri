package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

/**
 * Uji DST dalam DFF, AAC coupling/Main/LTP, dan ATRAC3.
 * Nilai RMS acuan dihitung dari keluaran ffmpeg untuk fixture
 * yang sama; fixture ada di UjiDekodeAudio7Fixture.
 */
final class UjiDekodeAudio7 extends UjiMesin {
    private UjiDekodeAudio7() {}

    static void jalankan() throws Exception {
        ujiDst();
        ujiAacLanjutan();
        ujiAtrac3();
    }

    private static MesinDekodePcm.Hasil dekode(String b64,
                                               String ext)
            throws Exception {
        return MesinDekodePcm.dekode(
                Base64.getDecoder().decode(b64), ext);
    }

    private static double rmsKanal(float[] pcm, int kanal,
                                   boolean paruhKedua) {
        int frame = pcm.length / 2;
        int mulai = paruhKedua ? frame / 2 : 0;
        double jumlah = 0;
        for (int i = mulai; i < frame; i++) {
            double v = pcm[i * 2 + kanal];
            jumlah += v * v;
        }
        return Math.sqrt(jumlah / Math.max(1, frame - mulai));
    }

    private static double amplitudo(float[] pcm, int fs,
                                    int kanal, double frek) {
        double w = 2 * Math.PI * frek / fs;
        double koef = 2 * Math.cos(w), s1 = 0, s2 = 0;
        int n = pcm.length / 2;
        for (int i = 0; i < n; i++) {
            double s = pcm[i * 2 + kanal] + koef * s1 - s2;
            s2 = s1;
            s1 = s;
        }
        return Math.sqrt(Math.max(0,
                s1 * s1 + s2 * s2 - koef * s1 * s2))
                / Math.max(1, n) * 2;
    }

    private static String angka(double v) {
        return String.format(Locale.US, "%.4f", v);
    }

    private static void ujiDst() throws Exception {
        MesinDekodePcm.Hasil h = dekode(
                UjiDekodeAudio7Fixture.DST_DFF, "dff");
        double kiri = rmsKanal(h.pcm, 0, true);
        double kanan = rmsKanal(h.pcm, 1, true);
        double a440 = amplitudo(h.pcm, h.fs, 0, 440);
        double a660 = amplitudo(h.pcm, h.fs, 1, 660);
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 588
                        && h.format.contains("DST")
                        && Math.abs(kiri - 0.3555) < 0.01
                        && Math.abs(kanan - 0.2831) < 0.01
                        && a440 > 0.35 && a660 > 0.28,
                "DFF DST bunyi lawan ffmpeg (" + h.format
                        + ", RMS " + angka(kiri) + "/"
                        + angka(kanan) + ", 440=" + angka(a440)
                        + ", 660=" + angka(a660) + ")");
    }

    private static void cekAac(String nama, String fixture,
                               double rmsKiri, double rmsKanan,
                               String format) throws Exception {
        MesinDekodePcm.Hasil h = dekode(fixture, "aac");
        double kiri = rmsKanal(h.pcm, 0, true);
        double kanan = rmsKanal(h.pcm, 1, true);
        cek(h.fs == 44100 && h.format.contains(format)
                        && Math.abs(kiri - rmsKiri) < 0.01
                        && Math.abs(kanan - rmsKanan) < 0.01,
                nama + " bunyi lawan ffmpeg (" + h.format
                        + ", RMS paruh kedua " + angka(kiri)
                        + "/" + angka(kanan) + ")");
    }

    private static void ujiAacLanjutan() throws Exception {
        cekAac("AAC coupling mandiri",
                UjiDekodeAudio7Fixture.AAC_CCE_MANDIRI,
                0.1169, 0.0005, "AAC");
        cekAac("AAC coupling bergantung sebelum TNS",
                UjiDekodeAudio7Fixture.AAC_CCE_TER0,
                0.1169, 0.0005, "AAC");
        cekAac("AAC coupling bergantung gain per band",
                UjiDekodeAudio7Fixture.AAC_CCE_TER1,
                0.1169, 0.0005, "AAC");
        cekAac("AAC coupling bertanda",
                UjiDekodeAudio7Fixture.AAC_CCE_TANDA,
                0.1169, 0.0073, "AAC");
        cekAac("AAC LTP", UjiDekodeAudio7Fixture.AAC_LTP,
                0.2809, 0.2809, "LTP");
        cekAac("AAC Main prediktor",
                UjiDekodeAudio7Fixture.AAC_MAIN,
                0.2866, 0.2866, "Main");
        cekAac("AAC Main tanpa prediktor",
                UjiDekodeAudio7Fixture.AAC_MAIN_TANPA,
                0.1169, 0.1169, "Main");
    }

    private static void ujiAtrac3() throws Exception {
        byte[] wav = Base64.getDecoder().decode(
                UjiDekodeAudio7Fixture.ATRAC3_WAV);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(wav,
                "wav");
        double kiri = rmsKanal(h.pcm, 0, false);
        double kanan = rmsKanal(h.pcm, 1, false);
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 40960
                        && h.format.contains("ATRAC3")
                        && Math.abs(kiri - 0.04081) < 0.002
                        && Math.abs(kanan - 0.06870) < 0.002,
                "WAV ATRAC3 bunyi lawan ffmpeg (" + h.format
                        + ", RMS " + angka(kiri) + "/"
                        + angka(kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.wav", wav)
                        && MesinFormatAudio.bisaEditIsi("lagu.wav",
                        wav),
                "gerbang isi WAV ATRAC3 bisa putar+edit");

        // Bungkus bingkai joint-stereo yang sama sebagai OMA:
        // paket 192 byte, 44100 Hz, bit joint-stereo menyala.
        ByteArrayOutputStream oma = new ByteArrayOutputStream();
        byte[] kepala = new byte[96];
        kepala[0] = 'E';
        kepala[1] = 'A';
        kepala[2] = '3';
        kepala[6] = (byte) 0xFF;
        kepala[7] = (byte) 0xFF;
        kepala[32] = 0;
        int param = (1 << 17) | (1 << 13) | 24;
        kepala[33] = (byte) (param >> 16);
        kepala[34] = (byte) (param >> 8);
        kepala[35] = (byte) param;
        oma.write(kepala);
        oma.write(Arrays.copyOfRange(wav, 60, wav.length));
        MesinDekodePcm.Hasil hOma = MesinDekodePcm.dekode(
                oma.toByteArray(), "oma");
        cek(hOma.format.contains("OMA ATRAC3")
                        && hOma.pcm.length == h.pcm.length
                        && Math.abs(rmsKanal(hOma.pcm, 0, false)
                        - kiri) < 0.0001
                        && Math.abs(rmsKanal(hOma.pcm, 1, false)
                        - kanan) < 0.0001,
                "OMA ATRAC3 joint-stereo bunyi sama WAV ("
                        + hOma.format + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.oma",
                        oma.toByteArray())
                        && MesinFormatAudio.bisaEditIsi("lagu.oma",
                        oma.toByteArray()),
                "gerbang isi OMA ATRAC3 bisa putar+edit");
    }
}
