package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Uji MP3, FLAC, AIFF, Ogg/Opus, resample.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinFormatAudio extends UjiMesin {
    private UjiMesinFormatAudio() {}
    static void jalankan() throws Exception {
        // MP3 encoder sendiri: header, bitrate, durasi, ukuran berisi
        byte[] mp3 = MesinMp3.enkode(a440, fs, 192);
        MesinMp3.Info infoMp3 = MesinMp3.periksa(mp3);
        cek(mp3.length > 20000 && infoMp3.kbps == 192 && infoMp3.fs == fs
                && Math.abs(infoMp3.detik - 1.0) < 0.05,
                "MP3 192kbps tertulis " + mp3.length + " byte durasi " + infoMp3.detik);
        byte[] mp3kecil = MesinMp3.enkode(a440, fs, 128);
        cek(mp3kecil.length < mp3.length, "MP3 128kbps lebih kecil dari 192kbps");
        cek(infoMp3.layer == 3, "MP3 Layer III bukan Layer I");
        // MP3 MS joint stereo: materi stereo berkorelasi memakai
        // mode joint, dua frame pertama semode (pembaca MP3
        // membuang frame pertama bila mode frame kedua berbeda),
        // dan hasil dekode dekoder sendiri mirip aslinya.
        float[] stereoKorelasi = new float[fs * 2 * 2];
        for (int i = 0; i < fs * 2; i++) {
            double t = i / (double) fs;
            double v = 0.35 * Math.sin(2 * Math.PI * 220 * t)
                    + 0.18 * Math.sin(2 * Math.PI * 440 * t)
                    + 0.08 * Math.sin(2 * Math.PI * 880 * t);
            stereoKorelasi[i * 2] = (float) v;
            stereoKorelasi[i * 2 + 1] = (float) (v * 0.9);
        }
        byte[] mp3Ms = MesinMp3.enkode(stereoKorelasi, fs, 192);
        int modeFrame0 = (mp3Ms[3] >> 6) & 3;
        int byteFrame0 = 144 * 192 * 1000 / fs
                + ((mp3Ms[2] >> 1) & 1);
        int modeFrame1 = (mp3Ms[byteFrame0 + 3] >> 6) & 3;
        cek(modeFrame0 == 1 && ((mp3Ms[3] >> 4) & 3) == 2
                && modeFrame1 == modeFrame0,
                "MP3 MS joint stereo frame awal semode: mode "
                        + modeFrame0 + "/" + modeFrame1);
        MesinDekodePcm.Hasil dekMs = MesinDekodeMp3.dekode(mp3Ms, "mp3");
        double korTerbaik = -1;
        for (int geser = 0; geser < 2000; geser += 7) {
            double xy = 0, xx = 0, yy = 0;
            for (int i = fs / 2; i < fs / 2 + 4000; i++) {
                double a = stereoKorelasi[i * 2];
                double b = dekMs.pcm[(i + geser) * 2];
                xy += a * b; xx += a * a; yy += b * b;
            }
            korTerbaik = Math.max(korTerbaik, xy / Math.sqrt(xx * yy));
        }
        cek(dekMs.fs == fs && korTerbaik > 0.98,
                "MP3 MS dekode sendiri korelasi " + korTerbaik);
        // FLAC mandiri 16/24-bit: marker, STREAMINFO, ukuran berisi
        for (int bit : new int[]{16, 24}) {
            byte[] fl = MesinFlac.enkodeFlac(a440, fs, bit);
            cek(fl.length > 1000 && fl[0] == 'f' && fl[1] == 'L' && fl[2] == 'a' && fl[3] == 'C',
                    "FLAC " + bit + "bit tertulis " + fl.length + " byte");
        }
        // FLAC tingkat kompresi 0-12 (Mutu Keluaran x 12 / 100):
        // tingkat tinggi tidak lebih besar, di luar rentang dijepit.
        byte[] flac0 = MesinFlac.enkodeFlac(a440, fs, 16, 0);
        byte[] flac12 = MesinFlac.enkodeFlac(a440, fs, 16, 12);
        cek(flac0[0] == 'f' && flac12[0] == 'f' && flac12.length <= flac0.length,
                "FLAC tingkat 12 tidak lebih besar dari tingkat 0: "
                        + flac12.length + " <= " + flac0.length);
        cek(Arrays.equals(MesinFlac.enkodeFlac(a440, fs, 16, -5), flac0)
                && Arrays.equals(MesinFlac.enkodeFlac(a440, fs, 16, 99), flac12),
                "FLAC tingkat di luar 0-12 dijepit");
        // AIFF mandiri 8/16/24/32/float: FORM/AIFF(AIFC), ukuran berisi
        for (int bit : new int[]{8, 16, 24, 32, -32, -64}) {
            byte[] ai = MesinFlac.enkodeAiff(a440, fs, bit);
            String kepala = new String(ai, 0, 4, StandardCharsets.US_ASCII);
            cek(ai.length > 1000 && kepala.equals("FORM"),
                    "AIFF bit " + bit + " tertulis " + ai.length + " byte");
        }
        // Muxer Ogg/Opus mandiri: OpusHead terbaca, halaman OggS, CRC ada
        java.util.List<byte[]> paketUji = new java.util.ArrayList<>();
        paketUji.add(new byte[300]);
        paketUji.add(new byte[120]);
        byte[] ogg = MesinOgg.bungkusOpus(paketUji, 48000, 2, 960);
        String oggTeks = new String(ogg, StandardCharsets.ISO_8859_1);
        cek(ogg.length > 500 && oggTeks.startsWith("OggS") && oggTeks.contains("OpusHead")
                && oggTeks.contains("OpusTags"), "Ogg Opus tertulis " + ogg.length + " byte");
        // Resample untuk MP3
        cek(Math.abs(MesinAudio.resample(a440, fs, 48000).length - 48000 * 2) < 4,
                "resample 44100 ke 48000");
        ujiFormatAudioLengkap();
    }

    /**
     * Cakupan format audio melebihi lama: daftar putar/edit harus
     * memuat semua ekstensi lama, AIFF hasil ekspor sendiri harus
     * bisa dimuat kembali, dan wadah AU/CAF/W64/VOC bolak-balik
     * tulis-dekode dengan RMS yang sama.
     */
    private static void ujiFormatAudioLengkap() throws Exception {
        cek(MesinFormatAudio.BISA_PUTAR.containsAll(
                MesinFormatAudio.KATEGORI_LAMA),
                "bisa putar memuat 9 ekstensi kategori lama");
        cek(MesinFormatAudio.BISA_EDIT.containsAll(
                MesinFormatAudio.MENU_LAMA),
                "bisa edit memuat 7 ekstensi menu lama");
        cek(MesinFormatAudio.BISA_PUTAR.size() > 30
                && MesinFormatAudio.DIKENALI.size() > 100,
                "cakupan audio melebihi lama: putar "
                        + MesinFormatAudio.BISA_PUTAR.size()
                        + ", dikenali " + MesinFormatAudio.DIKENALI.size());
        cek(!MesinFormatAudio.bisaEdit("lagu.mid")
                && MesinFormatAudio.bisaPutar("lagu.mid"),
                "MIDI bisa diputar, tidak diklaim bisa diedit PCM");
        cek(MesinFormatAudio.dikenali("lagu.wma")
                && !MesinFormatAudio.bisaPutar("lagu.wma")
                && "audio/x-ms-wma".equals(
                        MesinFormatAudio.mimeDariEkstensi("wma")),
                "WMA dikenali+MIME benar, tidak diklaim bisa diputar");
        cek("aiff".equals(MesinFormatAudio.kenaliDariKepala(
                MesinFlac.enkodeAiff(a440, fs, 16))),
                "kepala AIFF dikenali dari isi");
        cek("amr".equals(MesinFormatAudio.kenaliDariKepala(
                MesinFormatAudio.kepalaAmr(false)))
                && "awb".equals(MesinFormatAudio.kenaliDariKepala(
                        MesinFormatAudio.kepalaAmr(true))),
                "kepala AMR/AMR-WB dikenali");

        double rmsAsal = rms(a440);
        // AIFF ekspor sendiri dimuat kembali dekoder sendiri.
        for (int bit : new int[]{16, 24, -32}) {
            MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(
                    MesinFlac.enkodeAiff(a440, fs, bit));
            cek(h.fs == fs && h.pcm.length == a440.length
                    && Math.abs(rms(h.pcm) - rmsAsal) < 0.01,
                    "AIFF " + bit + "bit bolak-balik, RMS " + rms(h.pcm));
        }
        // AU/CAF/W64 semua kedalaman, VOC 8/16.
        for (int bit : new int[]{8, 16, 24, 32, -32, -64}) {
            cekBolakBalik("AU " + bit, MesinTulisPcm.tulisAu(a440, fs, bit),
                    rmsAsal);
            cekBolakBalik("CAF " + bit, MesinTulisPcm.tulisCaf(a440, fs, bit),
                    rmsAsal);
            cekBolakBalik("W64 " + bit, MesinTulisPcm.tulisW64(a440, fs, bit),
                    rmsAsal);
        }
        cekBolakBalik("VOC 8", MesinTulisPcm.tulisVoc(a440, fs, 8), rmsAsal);
        cekBolakBalik("VOC 16", MesinTulisPcm.tulisVoc(a440, fs, 16), rmsAsal);

        // Muxer Ogg Vorbis: 3 header + paket, halaman BOS/EOS ada,
        // pecahKepalaVorbis bolak-balik.
        List<byte[]> kepala = Arrays.asList(
                gabungUji(new byte[]{1}, "vorbis".getBytes(
                        StandardCharsets.US_ASCII)),
                gabungUji(new byte[]{3}, "vorbis".getBytes(
                        StandardCharsets.US_ASCII)),
                gabungUji(new byte[]{5}, "vorbis".getBytes(
                        StandardCharsets.US_ASCII)));
        byte[] oggVorbis = MesinOgg.bungkusVorbis(kepala,
                Arrays.asList(new byte[100], new byte[50]),
                Arrays.asList(1024L, 2048L));
        String teksVorbis = new String(oggVorbis, StandardCharsets.ISO_8859_1);
        cek(teksVorbis.startsWith("OggS") && teksVorbis.contains("vorbis"),
                "Ogg Vorbis tertulis " + oggVorbis.length + " byte");
        ByteArrayOutputStream csd = new ByteArrayOutputStream();
        csd.write(2);
        csd.write(kepala.get(0).length);
        csd.write(kepala.get(1).length);
        for (byte[] h : kepala) csd.write(h);
        List<byte[]> pecah = MesinOgg.pecahKepalaVorbis(csd.toByteArray());
        cek(pecah != null && pecah.size() == 3
                && Arrays.equals(pecah.get(2), kepala.get(2)),
                "pecahKepalaVorbis bolak-balik");
    }

    private static void cekBolakBalik(String nama, byte[] berkas,
                                      double rmsAsal) throws Exception {
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas);
        cek(h.fs == fs && h.pcm.length == a440.length
                && Math.abs(rms(h.pcm) - rmsAsal) < 0.01,
                nama + " bolak-balik " + berkas.length
                        + " byte, RMS " + rms(h.pcm));
    }

    private static double rms(float[] pcm) {
        double s = 0;
        for (float v : pcm) s += (double) v * v;
        return Math.sqrt(s / Math.max(1, pcm.length));
    }
}
