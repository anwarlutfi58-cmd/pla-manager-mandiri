package com.pla.manajermandiri.mesin;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * Uji dekode audio gelombang 4: MP3 bitrate rendah (tabel
 * Huffman 2/5/7/8/10/11/13 yang dulu ditolak), MP3 LSF
 * MPEG-2/2.5, transien blok pendek LSF, Layer II (stereo dan
 * mono tabel alokasi a), Layer I, penolakan tabel Huffman 14
 * yang menurut spesifikasi tidak dipakai, dan gerbang menu
 * Putar/Edit berdasarkan isi wadah campuran. Fixture ffmpeg di
 * VM nada 440 Hz; RMS dibandingkan keluaran ffmpeg fixture yang
 * sama. Dijalankan UjiDekodeAudio2.
 */
final class UjiDekodeAudio4 extends UjiMesin {
    private UjiDekodeAudio4() {}

    static void jalankan() throws Exception {
        ujiMpegAudio();
        ujiTabel14Ditolak();
        ujiGerbangIsi();
    }

    private static double rms(float[] pcm) {
        double s = 0;
        for (float v : pcm) s += (double) v * v;
        return Math.sqrt(s / Math.max(1, pcm.length));
    }

    private static MesinDekodePcm.Hasil dekode(String b64, String ext)
            throws Exception {
        return MesinDekodePcm.dekode(
                Base64.getDecoder().decode(b64), ext);
    }

    private static void cekKasus(String nama, String b64, String ext,
                                 int fs, String format,
                                 double rmsFfmpeg, double toleransi)
            throws Exception {
        MesinDekodePcm.Hasil h = dekode(b64, ext);
        cek(h.fs == fs && h.format.equals(format)
                && Math.abs(rms(h.pcm) - rmsFfmpeg) < toleransi,
                nama + " bunyi (" + h.format + ", fs " + h.fs
                        + ", frame " + h.pcm.length / 2 + ", RMS "
                        + String.format(Locale.US, "%.4f", rms(h.pcm))
                        + " vs ffmpeg " + rmsFfmpeg + ")");
    }

    private static void ujiMpegAudio() throws Exception {
        // Campuran 440+1234+derau 32 kbps: memakai tabel Huffman
        // sisa 2/5/7/8/10/11/13.
        cekKasus("MP3 32 kbps tabel Huffman sisa",
                UjiDekodeAudio4Fixture.MP3_RENDAH, "mp3", 44100,
                "MP3", 0.2480, 0.03);
        cekKasus("MP3 LSF 22050",
                UjiDekodeAudio4Fixture.MP3_LSF22, "mp3", 22050,
                "MP3", 0.0593, 0.015);
        cekKasus("MP3 MPEG-2.5 11025 mono",
                UjiDekodeAudio4Fixture.MP3_LSF11, "mp3", 11025,
                "MP3", 0.0594, 0.02);
        cekKasus("MP3 transien blok pendek 22050",
                UjiDekodeAudio4Fixture.MP3_TRANSIEN22, "mp3", 22050,
                "MP3", 0.2373, 0.03);
        cekKasus("MP2 stereo 128 kbps",
                UjiDekodeAudio4Fixture2.MP2_STEREO, "mp2", 44100,
                "MP2", 0.0613, 0.005);
        // Mono diduplikasi ke stereo; RMS per kanal 0,0860.
        cekKasus("MP2 mono 64 kbps tabel a",
                UjiDekodeAudio4Fixture2.MP2_MONO, "mp2", 44100,
                "MP2", 0.0860, 0.005);
        cekKasus("MP1 Layer I nada 440",
                UjiDekodeAudio4Fixture2.MP1_NADA, "mp1", 44100,
                "MP1", 0.1933, 0.005);
    }

    /** Frame MPEG-1 Layer III yang mengaku tabel Huffman 14. */
    private static void ujiTabel14Ditolak() {
        byte[] b = new byte[417]; // 128 kbps 44100: 417 byte
        b[0] = (byte) 0xFF; b[1] = (byte) 0xFB; // MPEG-1 L3, tanpa CRC
        b[2] = (byte) 0x90; // 128 kbps, 44100
        b[3] = 0;           // stereo
        // Info samping 32 byte: main_data_begin 9 + private 3 +
        // scfsi 8 = 20 bit, lalu granule 0 kanal 0: part23 12,
        // bigValues 9, gain 8, kompresSf 4, jendela 0, tabel
        // 14/0/0, region 0/0, preflag/skala/count1 0.
        StringBuilder bit = new StringBuilder();
        bit.append("000000000").append("000").append("00000000");
        bit.append(pad(200, 12)).append(pad(10, 9)).append(pad(100, 8));
        bit.append(pad(0, 4)).append('0');
        bit.append(pad(14, 5)).append(pad(0, 5)).append(pad(0, 5));
        bit.append(pad(0, 4)).append(pad(0, 3)).append("000");
        while (bit.length() < 32 * 8) bit.append('0');
        for (int i = 0; i < 32; i++)
            b[4 + i] = (byte) Integer.parseInt(
                    bit.substring(i * 8, i * 8 + 8), 2);
        try {
            MesinDekodePcm.dekode(b, "mp3");
            cek(false, "MP3 tabel Huffman 14 seharusnya ditolak");
        } catch (Exception e) {
            cek(e.getMessage() != null
                    && e.getMessage().contains("tidak dipakai"),
                    "MP3 tabel Huffman 14 ditolak jujur: "
                            + e.getMessage());
        }
    }

    private static String pad(int v, int n) {
        String s = Integer.toBinaryString(v);
        return "0".repeat(n - s.length()) + s;
    }

    // ===== Gerbang menu berdasarkan isi =====

    private static byte[] kepala(String b64) {
        return Base64.getDecoder().decode(b64);
    }

    private static void cekGerbang(String nama, String berkas,
                                   byte[] kepala, boolean putar,
                                   boolean edit) {
        cek(MesinFormatAudio.bisaPutarIsi(berkas, kepala) == putar
                && MesinFormatAudio.bisaEditIsi(berkas, kepala)
                        == edit,
                "gerbang isi " + nama + ": putar=" + putar
                        + " edit=" + edit);
    }

    private static byte[] asfSintetis(int tag, boolean drm) {
        // Kepala ASF + objek properti aliran (+ DRM) sintetis.
        java.io.ByteArrayOutputStream o =
                new java.io.ByteArrayOutputStream();
        byte[] kepalaAsf = {(byte) 0x30, 0x26, (byte) 0xB2, 0x75,
                (byte) 0x8E, 0x66, (byte) 0xCF, 0x11, (byte) 0xA6,
                (byte) 0xD9, 0x00, (byte) 0xAA, 0x00, 0x62,
                (byte) 0xCE, 0x6C};
        o.write(kepalaAsf, 0, 16);
        tulisLe64(o, 30 + (drm ? 24 : 0) + 24 + 54 + 18);
        tulisLe32(o, drm ? 2 : 1);
        o.write(1); o.write(2);
        if (drm) {
            byte[] g = MesinDekodeLain.guidAsf(
                    "2211b3fb-bd23-11d2-b4b7-00a0c955fc6e");
            o.write(g, 0, 16);
            tulisLe64(o, 24);
        }
        byte[] g = MesinDekodeLain.guidAsf(
                "b7dc0791-a9b7-11cf-8ee6-00c00c205365");
        o.write(g, 0, 16);
        tulisLe64(o, 24 + 54 + 18);
        o.write(new byte[54], 0, 54);
        o.write(tag & 0xFF); o.write((tag >> 8) & 0xFF);
        o.write(new byte[16], 0, 16);
        return o.toByteArray();
    }

    private static void tulisLe32(java.io.ByteArrayOutputStream o,
                                  int v) {
        for (int i = 0; i < 4; i++) o.write((v >> (8 * i)) & 0xFF);
    }

    private static void tulisLe64(java.io.ByteArrayOutputStream o,
                                  long v) {
        for (int i = 0; i < 8; i++) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    private static byte[] omaSintetis(int idCodec, int idEnkripsi) {
        byte[] b = new byte[96];
        System.arraycopy("EA3".getBytes(StandardCharsets.US_ASCII),
                0, b, 0, 3);
        b[6] = (byte) (idEnkripsi >> 8);
        b[7] = (byte) idEnkripsi;
        b[32] = (byte) idCodec;
        return b;
    }

    private static byte[] dffSintetis(boolean dst) {
        java.io.ByteArrayOutputStream o =
                new java.io.ByteArrayOutputStream();
        tulisAscii(o, "FRM8"); tulisBe64(o, 100); tulisAscii(o, "DSD ");
        tulisAscii(o, "PROP"); tulisBe64(o, 4 + 12 + 4);
        tulisAscii(o, "SND ");
        tulisAscii(o, "CMPR"); tulisBe64(o, 4);
        tulisAscii(o, dst ? "DST " : "DSD ");
        tulisAscii(o, dst ? "DST " : "DSD "); tulisBe64(o, 4);
        o.write(new byte[4], 0, 4);
        return o.toByteArray();
    }

    private static void tulisAscii(java.io.ByteArrayOutputStream o,
                                   String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        o.write(b, 0, b.length);
    }

    private static void tulisBe64(java.io.ByteArrayOutputStream o,
                                  long v) {
        for (int i = 7; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    private static byte[] wavSintetis(int fmt) {
        byte[] b = new byte[44];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII),
                0, b, 0, 4);
        System.arraycopy("WAVEfmt ".getBytes(StandardCharsets.US_ASCII),
                0, b, 8, 8);
        b[16] = 16;
        b[20] = (byte) fmt; b[21] = (byte) (fmt >> 8);
        b[22] = 2; b[24] = (byte) 0x44; b[25] = (byte) 0xAC;
        return b;
    }

    private static void ujiGerbangIsi() {
        cekGerbang("ASF berisi MP3", "lagu.wma",
                asfSintetis(0x55, false), true, true);
        cekGerbang("ASF berisi PCM", "lagu.asf",
                asfSintetis(0x01, false), true, true);
        cekGerbang("ASF berisi WMA2", "lagu.wma",
                asfSintetis(0x161, false), true, true);
        cekGerbang("ASF DRM berisi MP3", "lagu.wma",
                asfSintetis(0x55, true), false, false);
        cekGerbang("OMA LPCM", "lagu.oma", omaSintetis(4, -1),
                true, true);
        cekGerbang("OMA MP3", "lagu.aa3", omaSintetis(3, -128),
                true, true);
        cekGerbang("OMA ATRAC3", "lagu.oma", omaSintetis(0, -1),
                true, true);
        cekGerbang("OMA AAC", "lagu.oma", omaSintetis(2, -1),
                true, true);
        cekGerbang("OMA terenkripsi", "lagu.oma",
                omaSintetis(4, 1), false, false);
        cekGerbang("DFF DSD mentah", "lagu.dff", dffSintetis(false),
                true, true);
        cekGerbang("DFF DST", "lagu.dff", dffSintetis(true),
                true, true);
        cekGerbang("WAV MP3", "lagu.wav", wavSintetis(0x55),
                true, true);
        cekGerbang("WAV WMA", "lagu.wav", wavSintetis(0x161),
                true, true);
        cekGerbang("MIDI hanya putar", "lagu.mid",
                "MThd\0\0\0\6\0\1".getBytes(StandardCharsets.US_ASCII),
                true, false);
        cekGerbang("salah ekstensi isi MP3", "lagu.bin",
                kepala(UjiDekodeAudio4Fixture.MP3_RENDAH),
                true, true);
        cekGerbang("Ogg Speex", "lagu.ogg",
                kepala(UjiDekodeAudio3Fixture.SPX), true, true);
        cekGerbang("ekstensi gambar tidak dioverride", "foto.jpg",
                kepala(UjiDekodeAudio4Fixture.MP3_RENDAH),
                false, false);
        cek(MesinFormatAudio.mimeDariEkstensi("asf")
                .equals("audio/x-ms-asf")
                && !MesinFormatAudio.bisaPutar("lagu.wma"),
                "asf dikenali+MIME, ekstensi wma tetap tidak bisa");
    }
}
