package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Uji WAV bolak-balik, PDF tulis+ekstrak, ZIP, foto piksel.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinBerkas extends UjiMesin {
    private UjiMesinBerkas() {}
    static void jalankan() throws Exception {
        // WAV bolak-balik 16/24/float
        for (int bit : new int[]{16, 24, 32}) {
            byte[] w = MesinBerkas.tulisWav(a440, fs, bit);
            MesinBerkas.Wav baca = MesinBerkas.bacaWav(w);
            cek(baca.fs == fs && Math.abs(MesinAudio.rms(baca.pcm) - MesinAudio.rms(a440)) < 0.01,
                    "WAV " + bit + "bit bolak-balik ukuran " + w.length);
        }
        // PDF tulis + ekstrak
        byte[] pdf = MesinBerkas.teksKePdf("Judul Uji", "Baris pertama isi dokumen.\nBaris kedua.");
        cek(new String(pdf, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-") && pdf.length > 500,
                "PDF tertulis " + pdf.length + " byte");
        String teksPdf = MesinBerkas.ekstrakTeksPdf(pdf);
        cek(teksPdf.contains("Baris pertama"), "teks PDF terbaca kembali");
        // ZIP bolak-balik + anti zip-slip
        Path tmp = Files.createTempDirectory("uji-pla");
        Path folder = tmp.resolve("isi"); Files.createDirectories(folder);
        Files.write(folder.resolve("a.txt"), "halo pla".getBytes(StandardCharsets.UTF_8));
        File zip = tmp.resolve("uji.zip").toFile();
        MesinBerkas.kompresZip(folder.toFile(), zip);
        Path keluar = tmp.resolve("keluar"); Files.createDirectories(keluar);
        int n = MesinBerkas.ekstrakZip(zip, keluar.toFile());
        cek(n == 1 && new String(Files.readAllBytes(keluar.resolve("isi/a.txt")),
                StandardCharsets.UTF_8).equals("halo pla"), "ZIP kompres ekstrak bolak-balik");
        // Foto piksel
        int[] px = new int[100];
        Arrays.fill(px, 0xFF646464);
        int[] cerah = MesinBerkas.terangKontras(px, 50, 1.0);
        cek(((cerah[0] >> 16) & 0xFF) == 150, "foto terang +50");
        cek(MesinBerkas.putar90(px, 10, 10).length == 100, "foto putar 90");
        cek(MesinBerkas.potongTengah(px, 10, 10, 50).length == 25, "foto potong tengah 50 persen");
        cek(MesinBerkas.ubahUkuran(px, 10, 10, 5, 5).length == 25, "foto ubah ukuran");
    }
}
