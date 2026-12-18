package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Uji terukur mesin mandiri. Dijalankan di CI sebelum build APK. */
public final class UjiMesin {
    static int lulus = 0;
    static void cek(boolean ok, String nama) {
        if (!ok) throw new AssertionError("GAGAL: " + nama);
        lulus++; System.out.println("LULUS " + nama);
    }
    static float[] nada(int fs, double f, double detik, double amp) {
        int n = (int) (fs * detik);
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) {
            float v = (float) (amp * Math.sin(2 * Math.PI * f * i / fs));
            o[i * 2] = v; o[i * 2 + 1] = v;
        }
        return o;
    }
    public static void main(String[] args) throws Exception {
        int fs = 44100;
        float[] bass = nada(fs, 60, 1, 0.5);
        float[] tinggi = nada(fs, 8000, 1, 0.5);

        // Volume
        cek(Math.abs(MesinAudio.rms(MesinAudio.volume(bass, 6)) / MesinAudio.rms(bass) - 2) < 0.05,
                "volume +6dB dua kali");
        // EQ: pita rendah naik, wilayah tinggi tidak ikut
        double[] eq = {12, 0, 0, 0, 0};
        double naikBass = MesinAudio.energiFrek(MesinAudio.equalizer(bass, fs, eq), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double ikutTinggi = MesinAudio.energiFrek(MesinAudio.equalizer(tinggi, fs, eq), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(naikBass > 1.8, "EQ 60Hz +12 naik terukur " + naikBass);
        cek(ikutTinggi < 1.3, "EQ rendah tidak mengangkat tinggi " + ikutTinggi);
        // Bass boost
        cek(MesinAudio.rms(MesinAudio.bassBoost(bass, fs, 12)) > MesinAudio.rms(bass) * 1.8,
                "bass boost naik");
        // Crossover: semua nol datar; 1W volume naik hanya bass
        double[] f0 = {0,0,0,0}, v0 = {0,0,0,0};
        cek(Arrays.equals(MesinAudio.crossover(bass, fs, f0, v0), bass), "crossover nol datar persis");
        double[] v1 = {100,0,0,0};
        double[] f1 = {100,0,0,0};
        double xoBass = MesinAudio.energiFrek(MesinAudio.crossover(bass, fs, f1, v1), fs, 60)
                / MesinAudio.energiFrek(bass, fs, 60);
        double xoTinggi = MesinAudio.energiFrek(MesinAudio.crossover(tinggi, fs, f1, v1), fs, 8000)
                / MesinAudio.energiFrek(tinggi, fs, 8000);
        cek(xoBass > 1.6, "crossover 1W mengangkat bass " + xoBass);
        cek(xoTinggi < 1.2, "crossover 1W tidak mengangkat tinggi " + xoTinggi);
        cek(Math.abs(MesinAudio.xoFrekuensi(0, 0) - 20) < 0.01
                && Math.abs(MesinAudio.xoFrekuensi(0, 100) - 120) < 0.01
                && Math.abs(MesinAudio.xoFrekuensi(3, 100) - 20000) < 1,
                "rentang crossover 1W 20-120 4W s.d. 20000");
        // Gema: ada ekor sesudah bunyi berhenti
        float[] pendek = nada(fs, 440, 0.1, 0.5);
        float[] panjang = Arrays.copyOf(pendek, fs * 2);
        float[] bergema = MesinAudio.gema(panjang, fs, 200, 0.5, 0.6);
        double ekor = 0; for (int i = fs; i < bergema.length; i++) ekor = Math.max(ekor, Math.abs(bergema[i]));
        cek(ekor > 0.05, "gema menghasilkan ekor " + ekor);
        // Pitch naik oktaf: energi pindah 440 -> 880
        float[] a440 = nada(fs, 440, 1, 0.5);
        float[] naik = MesinAudio.pitch(a440, fs, 12);
        cek(MesinAudio.energiFrek(naik, fs, 880) > MesinAudio.energiFrek(naik, fs, 440),
                "pitch +12 semitone pindah ke 880Hz");
        cek(naik.length == a440.length, "pitch durasi tetap");
        // Tempo 200% separuh durasi
        cek(Math.abs(MesinAudio.tempo(a440, fs, 200).length - a440.length / 2) < 4096,
                "tempo 200 persen separuh durasi");
        // Potong + gabung
        cek(MesinAudio.potong(a440, fs, 0.25, 0.75).length == fs, "potong 0,5 detik persis");
        cek(MesinAudio.gabung(a440, a440).length == a440.length * 2, "gabung dua kali");
        // Mastering: RMS target dan langit-langit
        float[] mast = MesinAudio.mastering(bass, -14, -1);
        double rmsDb = 20 * Math.log10(MesinAudio.rms(mast));
        cek(Math.abs(rmsDb + 14) < 2.5, "mastering RMS dekat -14dB: " + rmsDb);
        cek(MesinAudio.puncak(mast) <= Math.pow(10, -1 / 20.0) + 0.01, "mastering langit-langit -1dB");
        // Robot mengubah bunyi
        cek(!Arrays.equals(MesinAudio.robot(a440, fs, 50), a440), "robot mengubah bunyi");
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
        // MP3 encoder sendiri: header, bitrate, durasi, ukuran berisi
        byte[] mp3 = MesinMp3.enkode(a440, fs, 192);
        MesinMp3.Info infoMp3 = MesinMp3.periksa(mp3);
        cek(mp3.length > 20000 && infoMp3.kbps == 192 && infoMp3.fs == fs
                && Math.abs(infoMp3.detik - 1.0) < 0.05,
                "MP3 192kbps tertulis " + mp3.length + " byte durasi " + infoMp3.detik);
        byte[] mp3kecil = MesinMp3.enkode(a440, fs, 128);
        cek(mp3kecil.length < mp3.length, "MP3 128kbps lebih kecil dari 192kbps");
        // Resample untuk MP3
        cek(Math.abs(MesinAudio.resample(a440, fs, 48000).length - 48000 * 2) < 4,
                "resample 44100 ke 48000");
        // TXT ke PDF berwatermark + gabung + kata sandi
        MesinPdf.Opsi opsiPdf = new MesinPdf.Opsi();
        opsiPdf.tandaAir = "PIJAT LUTFI ANWAR";
        opsiPdf.nomorHalaman = true;
        opsiPdf.penulis = "Lutfi Anwar";
        byte[] pdfWm = MesinPdf.buatPdfSatu("Daftar Harga", "Pijat satu jam enam puluh ribu.", opsiPdf);
        String mentahPdf = new String(pdfWm, StandardCharsets.ISO_8859_1);
        cek(mentahPdf.contains("(PIJAT LUTFI ANWAR) Tj"), "tanda air diagonal tertulis");
        cek(mentahPdf.contains("(Halaman 1 dari 1)"), "footer Halaman X dari Y");
        cek(mentahPdf.contains("Lutfi Anwar"), "metadata penulis tertulis");
        java.util.List<MesinPdf.Dokumen> duaDok = java.util.Arrays.asList(
                new MesinPdf.Dokumen("Satu", "Isi dokumen satu."),
                new MesinPdf.Dokumen("Dua", "Isi dokumen dua."));
        cek(MesinPdf.hitungHalaman(duaDok, opsiPdf) == 2, "gabung dua dokumen dua halaman");
        MesinPdf.Opsi opsiSandi = new MesinPdf.Opsi();
        opsiSandi.kataSandi = "rahasia123";
        byte[] pdfSandi = MesinPdf.buatPdfSatu("Rahasia", "Isi rahasia.", opsiSandi);
        String mentahSandi = new String(pdfSandi, StandardCharsets.ISO_8859_1);
        cek(mentahSandi.contains("/Encrypt") && !mentahSandi.contains("Isi rahasia"),
                "PDF kata sandi terenkripsi, isi tidak terbaca mentah");
        // Pemisah suara: peta rute satu aplikasi satu kelompok, bt+wired sekaligus
        MesinRute rute = new MesinRute();
        rute.tetapkan(10001, MesinRute.SPEAKER);
        rute.tetapkan(10002, MesinRute.HEADSET);
        rute.tetapkan(10001, MesinRute.HEADSET);
        String teksPeta = rute.keTeksPeta();
        cek(teksPeta.contains("bt:10001") && teksPeta.contains("wired:10001")
                && !teksPeta.contains("speaker:10001"),
                "peta rute konflik pindah kelompok, bt dan wired sekaligus");
        MesinRute ruteBaca = MesinRute.parsePeta(teksPeta);
        cek(ruteBaca.jumlah() == 2 && MesinRute.HEADSET.equals(ruteBaca.kelompok(10002)),
                "peta rute bolak-balik");
        // Pembuat aplikasi: template proyek, workflow, PIN
        java.util.Map<String, String> templateAndroid =
                MesinProyek.strukturTemplate("Android", "Aplikasi Uji");
        cek(templateAndroid.containsKey("app/build.gradle.kts")
                && templateAndroid.toString().contains("assembleRelease"),
                "template Android berisi gradle dan workflow bangun APK");
        cek(MesinProyek.workflowYaml("Aplikasi Uji").contains("assembleRelease"),
                "workflow YAML berisi assembleRelease");
        String hashPin = MesinProyek.hashPin("123456", "garam-uji");
        cek(MesinProyek.pinCocok("123456", "garam-uji", hashPin)
                && !MesinProyek.pinCocok("654321", "garam-uji", hashPin),
                "PIN proyek cocok dan salah ditolak");
        System.out.println("SEMUA UJI MESIN LULUS: " + lulus);
    }
}
