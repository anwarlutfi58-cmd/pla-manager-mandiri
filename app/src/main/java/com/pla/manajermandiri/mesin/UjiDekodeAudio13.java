package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Uji SIPR/ACELP.NET empat mode, QCP QCELP laju penuh
 * dan setengah, serta QCP EVRC dari fixture publik
 * (korelasi lawan ffmpeg tercatat di berkas fixture),
 * ditambah paket sintetik QCELP seperempat/seperdelapan/
 * senyap dan EVRC mentah yang tidak ada di sampel.
 */
final class UjiDekodeAudio13 extends UjiMesin {
    private UjiDekodeAudio13() {}

    static void jalankan() throws Exception {
        uji(UjiDekodeAudio13Fixture.SIPR_16K, "rm", "suara.rm",
                16000, 46080, 0.044032,
                "RealMedia SIPR/ACELP.NET 16k",
                "SIPR 16k");
        uji(UjiDekodeAudio13Fixture.SIPR_6K5, "rm", "suara.rm",
                8000, 13824, 0.013421,
                "RealMedia SIPR/ACELP.NET 6k5", "SIPR 6k5");
        uji(UjiDekodeAudio13Fixture.SIPR_8K5, "rm", "suara.rm",
                8000, 13824, 0.002780,
                "RealMedia SIPR/ACELP.NET 8k5", "SIPR 8k5");
        uji(UjiDekodeAudio13Fixture.SIPR_5K0, "rm", "suara.rm",
                8000, 23040, 0.042066,
                "RealMedia SIPR/ACELP.NET 5k0", "SIPR 5k0");
        uji(UjiDekodeAudio13Fixture.QCP_PENUH, "qcp",
                "suara.qcp", 8000, 36480, 0.173122,
                "QCP QCELP 13K", "QCP QCELP laju penuh");
        uji(UjiDekodeAudio13Fixture.QCP_SETENGAH, "qcp",
                "suara.qcp", 8000, 75360, 0.200335,
                "QCP QCELP 13K", "QCP QCELP laju setengah");
        uji(UjiDekodeAudio13Fixture2.QCP_EVRC, "qcp",
                "suara.qcp", 8000, 56480, 0.034887,
                "QCP EVRC", "QCP EVRC");
        ujiSintetik();
    }

    private static void uji(String fixture, String ext,
            String namaBerkas, int fs, int frame, double rms,
            String format, String nama) throws Exception {
        byte[] isi = Base64.getDecoder().decode(fixture);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, ext);
        double kiri = rmsKanal(h.pcm, 0);
        cek(h.fs == fs && h.kanalAsli == 1
                        && h.pcm.length / 2 == frame
                        && h.format.contains(format)
                        && Math.abs(kiri - rms) < 0.00001,
                nama + " bunyi (" + h.format + ", frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f", kiri)
                        + ")");
        cek(MesinFormatAudio.bisaPutarIsi(namaBerkas, isi)
                        && MesinFormatAudio.bisaEditIsi(namaBerkas,
                                isi),
                "gerbang isi " + nama + " bisa putar+edit");
    }

    private static void ujiSintetik() throws Exception {
        // QCELP seperempat/seperdelapan/senyap tidak muncul
        // di sampel publik; paket acak berbenih tetap harus
        // menghasilkan 160 sampel berhingga per bingkai.
        List<byte[]> paket = new ArrayList<>();
        int[] ukuran = {8, 4, 1, 8, 4, 17, 35};
        int[] laju = {2, 1, 0, 2, 1, 3, 4};
        int benih = 12345;
        for (int p = 0; p < ukuran.length; p++) {
            byte[] pkt = new byte[ukuran[p]];
            pkt[0] = (byte) laju[p];
            for (int i = 1; i < pkt.length; i++) {
                benih = benih * 1103515245 + 12345;
                pkt[i] = (byte) (benih >> 16);
            }
            paket.add(pkt);
        }
        MesinDekodePcm.Hasil h = MesinQcelp.dekode(paket);
        boolean berhingga = true;
        for (float v : h.pcm)
            berhingga &= Float.isFinite(v);
        cek(h.pcm.length / 2 == 7 * 160 && berhingga
                        && rmsKanal(h.pcm, 0) > 0,
                "QCELP sintetik semua laju bunyi berhingga");
        // EVRC mentah: penuh + setengah + kuantisasi +
        // seperempat (penghapusan) + senyap.
        byte[] mentah = new byte[23 + 11 + 3 + 6 + 1];
        mentah[0] = 4;
        mentah[23] = 3;
        mentah[34] = 1;
        mentah[37] = 2;
        mentah[43] = 0;
        for (int i = 1; i < mentah.length; i++) {
            benih = benih * 1103515245 + 12345;
            if (i != 23 && i != 34 && i != 37 && i != 43)
                mentah[i] = (byte) (benih >> 16);
        }
        MesinDekodePcm.Hasil e =
                MesinDekodePcm.dekode(mentah, "evrc");
        berhingga = true;
        for (float v : e.pcm)
            berhingga &= Float.isFinite(v);
        cek(e.fs == 8000 && e.kanalAsli == 1
                        && e.pcm.length / 2 == 5 * 160
                        && e.format.contains("EVRC mentah")
                        && berhingga,
                "EVRC mentah semua laju bunyi berhingga ("
                        + e.format + ")");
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
