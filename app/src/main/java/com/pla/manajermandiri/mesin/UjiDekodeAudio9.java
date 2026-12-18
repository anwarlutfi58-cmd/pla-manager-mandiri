package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji sisa audio gelombang 9: segmentasi DST antar-kanal,
 * AC-3 mentah, dan AC-3 dalam RealMedia (dnet). Fixture DST
 * memakai tabel dan data aritmetika dari bingkai DST asli,
 * tetapi kepala segmentasinya diganti bentuk umum ISO.
 */
final class UjiDekodeAudio9 extends UjiMesin {
    private UjiDekodeAudio9() {}

    static void jalankan() throws Exception {
        byte[] isi = Base64.getDecoder().decode(
                UjiDekodeAudio9Fixture.DST_SEGMENTASI);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(isi, "dff");
        double kiri = rmsKanal(h.pcm, 0);
        double kanan = rmsKanal(h.pcm, 1);
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 588
                        && h.format.contains("DST")
                        && Math.abs(kiri - 0.355878) < 0.00001
                        && Math.abs(kanan - 0.283550) < 0.00001,
                "DST segmentasi antar-kanal bunyi sama bingkai asli ("
                        + h.format + ", frame " + h.pcm.length / 2
                        + ", RMS " + String.format(Locale.US,
                                "%.6f/%.6f", kiri, kanan) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.dff", isi)
                        && MesinFormatAudio.bisaEditIsi("lagu.dff", isi),
                "gerbang isi DST segmentasi bisa putar+edit");

        byte[] ac3 = Base64.getDecoder().decode(
                UjiDekodeAudio9Fixture.AC3_STEREO);
        MesinDekodePcm.Hasil a = MesinDekodePcm.dekode(ac3, "ac3");
        double ak = rmsKanal(a.pcm, 0);
        double an = rmsKanal(a.pcm, 1);
        cek(a.fs == 48000 && a.kanalAsli == 2
                        && a.pcm.length / 2 == 12288
                        && a.format.contains("AC-3")
                        && Math.abs(ak - 0.376773) < 0.00001
                        && Math.abs(an - 0.298944) < 0.00001,
                "AC-3 mentah bunyi lawan ffmpeg korelasi 1,000000 ("
                        + a.format + ", frame " + a.pcm.length / 2
                        + ", RMS " + String.format(Locale.US,
                                "%.6f/%.6f", ak, an) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.ac3", ac3)
                        && MesinFormatAudio.bisaEditIsi("lagu.ac3", ac3),
                "gerbang isi AC-3 bisa putar+edit");

        byte[] rm = Base64.getDecoder().decode(
                UjiDekodeAudio9Fixture.RM_DNET);
        MesinDekodePcm.Hasil r = MesinDekodePcm.dekode(rm, "rm");
        double rk = rmsKanal(r.pcm, 0);
        double rn = rmsKanal(r.pcm, 1);
        cek(r.fs == 48000 && r.kanalAsli == 2
                        && r.pcm.length / 2 == 12288
                        && r.format.contains("RealMedia AC-3")
                        && Math.abs(rk - ak) < 0.000001
                        && Math.abs(rn - an) < 0.000001,
                "RealMedia dnet bunyi sama AC-3 mentah ("
                        + r.format + ", frame " + r.pcm.length / 2
                        + ", RMS " + String.format(Locale.US,
                                "%.6f/%.6f", rk, rn) + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.rm", rm)
                        && MesinFormatAudio.bisaEditIsi("lagu.rm", rm),
                "gerbang isi RealMedia dnet bisa putar+edit");

        byte[] wma = Base64.getDecoder().decode(
                UjiDekodeAudio9Fixture.WMA_LSP);
        MesinDekodePcm.Hasil w = MesinDekodePcm.dekode(wma, "wav");
        double wk = rmsKanal(w.pcm, 0);
        cek(w.fs == 44100 && w.kanalAsli == 1
                        && w.pcm.length / 2 == 14336
                        && w.format.contains("WMA 2")
                        && Math.abs(wk - 0.017676) < 0.00001,
                "WMA use_exp_vlc=0 jalur LSP bunyi lawan ffmpeg "
                        + "korelasi 1,000000 (" + w.format
                        + ", frame " + w.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f", wk) + ")");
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
