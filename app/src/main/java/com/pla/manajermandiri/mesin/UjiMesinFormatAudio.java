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
    }
}
