package com.pla.manajermandiri.mesin;

import java.util.Base64;
import java.util.Locale;

/**
 * Uji gelombang 20: WishI HE-AAC SBR kanal kanan
 * (korelasi potongan fixture lawan ffmpeg kiri
 * 0,981179 kanan 0,976539; berkas penuh kanan naik
 * dari 0,899143 menjadi 0,979796 sesudah skala
 * envelope SBR dibaca per kanal), WMA Pro tanpa
 * awalan panjang (susunan ulang sendiri dari fixture
 * publik, korelasi potongan 0,9999997 lawan ffmpeg,
 * berkas penuh 0,999998), RALF mono persis sampel
 * (susunan sendiri, ffmpeg juga persis), dan
 * penolakan jujur format tertutup tanpa jalur sah:
 * ATRAC9, QCP SMV, DVF/MSV LPEC/TRC. Sampel enkoder
 * nyata ATRAC9/SMV/LPEC/TRC, AAC SSR, dan AAL
 * 33/34 belum ditemukan publik; yang terakhir dua
 * tetap pada uji sintetik gelombang sebelumnya.
 */
final class UjiDekodeAudio20 extends UjiMesin {
    private UjiDekodeAudio20() {}

    static void jalankan() throws Exception {
        ujiWishi();
        ujiWmaProNonlen();
        ujiRalfMono();
        ujiPenolakanJujur();
    }

    private static void ujiWishi() throws Exception {
        byte[] isi = Base64.getDecoder().decode(
                UjiDekodeAudio20Fixture.WISHI_SBR);
        MesinDekodePcm.Hasil h =
                MesinDekodePcm.dekode(isi, "aac");
        double kiri = rmsKanal(h.pcm, 0);
        double kanan = rmsKanal(h.pcm, 1);
        cek(h.fs == 44100 && h.kanalAsli == 2
                        && h.pcm.length / 2 == 59392
                        && Math.abs(kiri - 0.314894) < 0.00001
                        && Math.abs(kanan - 0.303576) < 0.00001,
                "WishI SBR kanan tidak meledak (frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US,
                                "%.6f/%.6f", kiri, kanan)
                        + ")");
    }

    private static void ujiWmaProNonlen() throws Exception {
        byte[] isi = Base64.getDecoder().decode(
                UjiDekodeAudio20Fixture.WMA_PRO_NONLEN);
        MesinDekodePcm.Hasil h =
                MesinDekodePcm.dekode(isi, "wma");
        double rms = rmsKanal(h.pcm, 0);
        cek(h.fs == 16000 && h.kanalAsli == 1
                        && h.pcm.length / 2 == 37888
                        && h.format.contains("WMA Pro")
                        && Math.abs(rms - 0.011626) < 0.00001,
                "WMA Pro tanpa awalan panjang bunyi ("
                        + h.format + ", frame "
                        + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.6f", rms)
                        + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.wma", isi)
                        && MesinFormatAudio.bisaEditIsi(
                                "lagu.wma", isi),
                "gerbang isi WMA Pro non-len bisa putar+edit");
    }

    private static void ujiRalfMono() throws Exception {
        byte[] isi = Base64.getDecoder().decode(
                UjiDekodeAudio20Fixture.RALF_MONO);
        MesinDekodePcm.Hasil h =
                MesinDekodePcm.dekode(isi, "rm");
        boolean persis = h.pcm.length / 2 == 256;
        for (int i = 0; persis && i < 256; i++) {
            int v = (int) (12000 * Math.sin(
                    2 * Math.PI * 440 * i / 44100));
            if (i == 0) v = 0;
            else if (i == 1) v = 32767;
            else if (i == 2) v = -32768;
            else if (i == 3) v = -1;
            else if (i == 4) v = 1;
            float harap = v / 32768.0f;
            persis = h.pcm[i * 2] == harap
                    && h.pcm[i * 2 + 1] == harap;
        }
        cek(h.fs == 44100 && h.kanalAsli == 1 && persis
                        && h.format.contains("RALF"),
                "RALF mono persis 256 sampel (" + h.format
                        + ", frame " + h.pcm.length / 2 + ")");
        cek(MesinFormatAudio.bisaPutarIsi("lagu.rm", isi)
                        && MesinFormatAudio.bisaEditIsi(
                                "lagu.rm", isi),
                "gerbang isi RALF mono bisa putar+edit");
    }

    /**
     * Format tertutup tanpa spesifikasi/sampel sah:
     * dikenali rinciannya, ditolak apa adanya, gerbang
     * putar tertutup, tidak ada bunyi karangan.
     */
    private static void ujiPenolakanJujur() {
        // ATRAC9 WAVE_FORMAT_EXTENSIBLE + GUID Sony.
        byte[] at9 = new byte[12 + 8 + 40 + 8];
        System.arraycopy("RIFF".getBytes(), 0, at9, 0, 4);
        System.arraycopy("WAVE".getBytes(), 0, at9, 8, 4);
        System.arraycopy("fmt ".getBytes(), 0, at9, 12, 4);
        at9[16] = 40;
        at9[20] = (byte) 0xFE;
        at9[21] = (byte) 0xFF; // extensible
        at9[22] = 2;
        at9[24] = (byte) (48000 & 0xFF);
        at9[25] = (byte) ((48000 >> 8) & 0xFF);
        at9[26] = (byte) ((48000 >> 16) & 0xFF);
        at9[33] = 0x10; // blok 4096
        byte[] guid = {(byte) 0xD2, 0x42, (byte) 0xE1, 0x47,
                (byte) 0xBA, 0x36, (byte) 0x8D, 0x4D,
                (byte) 0x88, (byte) 0xFC, 0x61, 0x65,
                0x4F, (byte) 0x8C, (byte) 0x83, 0x6C};
        System.arraycopy(guid, 0, at9, 44, 16);
        String pesanAt9 = pesanGalat(at9, "at9");
        cek(pesanAt9.contains("ATRAC9")
                        && pesanAt9.contains("48000 Hz")
                        && pesanAt9.contains("belum punya"),
                "ATRAC9 extensible ditolak jujur: "
                        + pesanAt9);
        cek(!MesinFormatAudio.bisaPutarIsi("suara.at9", at9),
                "gerbang isi ATRAC9 tertutup");

        // QCP SMV: GUID RFC 3625 di dalam wadah RIFF.
        byte[] smv = new byte[128];
        System.arraycopy("RIFF".getBytes(), 0, smv, 0, 4);
        System.arraycopy("QLCM".getBytes(), 0, smv, 8, 4);
        byte[] guidSmv = {(byte) 0x75, 0x2B, 0x7C,
                (byte) 0x8D, (byte) 0x97, (byte) 0xA7,
                0x49, (byte) 0xED, (byte) 0x98, 0x5E,
                (byte) 0xD5, 0x3C, (byte) 0x8C,
                (byte) 0xC7, 0x5F, (byte) 0x84};
        System.arraycopy(guidSmv, 0, smv, 36, 16);
        String pesanSmv = pesanGalat(smv, "qcp");
        cek(pesanSmv.contains("SMV")
                        && pesanSmv.contains("belum punya"),
                "QCP SMV ditolak jujur: " + pesanSmv);
        cek(!MesinFormatAudio.bisaPutarIsi("suara.qcp", smv),
                "gerbang isi QCP SMV tertutup");

        // Kepala DVF/MSV seperti sampel publik Sony:
        // MS_VOICE, mode, lalu nama perusahaan.
        for (String ext : new String[]{"dvf", "msv"}) {
            byte[] isi = new byte[64];
            System.arraycopy("MS_VOICE".getBytes(), 0,
                    isi, 0, 8);
            isi[11] = 0x50;
            isi[13] = (byte) (ext.equals("dvf") ? 2 : 1);
            System.arraycopy("SONY CORPORATION".getBytes(),
                    0, isi, 16, 16);
            String pesan = pesanGalat(isi, ext);
            cek(pesan.contains("LPEC")
                            && pesan.contains("tertutup"),
                    ext.toUpperCase()
                            + " LPEC/TRC ditolak jujur: "
                            + pesan);
            cek(!MesinFormatAudio.bisaPutarIsi(
                            "rekam." + ext, isi),
                    "gerbang isi " + ext.toUpperCase()
                            + " tertutup");
        }
    }

    private static String pesanGalat(byte[] isi, String ext) {
        try {
            MesinDekodePcm.dekode(isi, ext);
            return "";
        } catch (Exception e) {
            return e.getMessage() == null
                    ? "" : e.getMessage();
        }
    }

    private static double rmsKanal(float[] pcm, int kanal) {
        double jumlah = 0;
        int n = pcm.length / 2;
        for (int i = 0; i < n; i++) {
            double v = pcm[i * 2 + kanal];
            jumlah += v * v;
        }
        return Math.sqrt(jumlah / Math.max(1, n));
    }
}
