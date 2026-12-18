package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Uji daftar/urutan/antrean, ekstrak gagal jujur, daftar lagu besar, nada selesai.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinDaftar extends UjiMesin {
    private UjiMesinDaftar() {}
    static void jalankan() throws Exception {
        Path tmp = Files.createTempDirectory("uji-daftar");
        // --- Daftar: urutan folder asal, rotasi antrean, tandai semua ---
        java.util.List<String> folderAsal = new java.util.ArrayList<>(
                java.util.Arrays.asList("/x/Beta", "/x/alpha", "/x/Gamma"));
        java.util.Map<String, Long> terbaru = new java.util.HashMap<>();
        terbaru.put("/x/Beta", 300L);
        terbaru.put("/x/alpha", 100L);
        terbaru.put("/x/Gamma", 200L);
        java.util.Map<String, Long> totalUkuran = new java.util.HashMap<>();
        totalUkuran.put("/x/Beta", 10L);
        totalUkuran.put("/x/alpha", 30L);
        totalUkuran.put("/x/Gamma", 20L);
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 2);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/Beta", "/x/Gamma", "/x/alpha")),
                "folder asal tanggal berkas terbaru di dalam " + folderAsal);
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 3);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/alpha", "/x/Gamma", "/x/Beta")),
                "folder asal tanggal terlama");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 4);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/alpha", "/x/Gamma", "/x/Beta")),
                "folder asal total ukuran terbesar");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 5);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/Beta", "/x/Gamma", "/x/alpha")),
                "folder asal total ukuran terkecil");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 0);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/alpha", "/x/Beta", "/x/Gamma")),
                "folder asal nama A-Z");
        MesinDaftar.urutkanFolderAsal(folderAsal, terbaru, totalUkuran, 1);
        cek(folderAsal.equals(java.util.Arrays.asList(
                        "/x/Gamma", "/x/Beta", "/x/alpha")),
                "folder asal nama Z-A");

        // --- Daftar AWAL tiap kategori mengikuti pilihan urutan ---
        // Data contoh audio/gambar/video/dokumen/unduhan: urutan nama,
        // waktu, dan ukuran sengaja dibuat berbeda semua, tanggal
        // foldernya sendiri dibuat menyesatkan (Alpha paling baru),
        // dan masukan berkas diacak — daftar awal harus mengikuti
        // mode pilihan, bukan nama tetap.
        String[][] kategoriUji = {
                {"audio", "mp3"}, {"gambar", "jpg"}, {"video", "mp4"},
                {"dokumen", "pdf"}, {"unduhan", "apk"}};
        for (String[] kat : kategoriUji) {
            Path dasar = tmp.resolve("awal-" + kat[0]);
            Path alpha = Files.createDirectories(dasar.resolve("Alpha"));
            Path beta = Files.createDirectories(dasar.resolve("Beta"));
            Path gamma = Files.createDirectories(dasar.resolve("Gamma"));
            File zeta = buatBerkasUji(alpha, "zeta." + kat[1], 10, 300_000L);
            File alfa = buatBerkasUji(beta, "alfa." + kat[1], 30, 100_000L);
            File midi = buatBerkasUji(beta, "midi." + kat[1], 1, 200_000L);
            File betaF = buatBerkasUji(gamma, "beta." + kat[1], 20, 400_000L);
            // Tanggal folder menyesatkan: bukan ini yang dipakai.
            alpha.toFile().setLastModified(999_000L);
            beta.toFile().setLastModified(888_000L);
            gamma.toFile().setLastModified(111_000L);
            java.util.List<File> berkasKat =
                    java.util.Arrays.asList(betaF, zeta, midi, alfa);
            // Folder asal: terbaru Gamma(400) Alpha(300) Beta(200);
            // terlama kebalikannya; ukuran terbesar Beta(31) Gamma(20)
            // Alpha(10), terkecil kebalikannya; nama A-Z/Z-A.
            String[][] harapFolder = {
                    {"Alpha", "Beta", "Gamma"}, {"Gamma", "Beta", "Alpha"},
                    {"Gamma", "Alpha", "Beta"}, {"Beta", "Alpha", "Gamma"},
                    {"Beta", "Gamma", "Alpha"}, {"Alpha", "Gamma", "Beta"}};
            for (int mode = 0; mode <= 5; mode++) {
                MesinDaftar.AwalKategori awal =
                        MesinDaftar.susunAwalKategori(berkasKat, mode);
                cek(namaButirUji(awal.folder).equals(
                                java.util.Arrays.asList(harapFolder[mode])),
                        "daftar awal " + kat[0] + " mode " + mode
                                + " folder " + namaButirUji(awal.folder));
                if (mode == 2) cek(
                        awal.jumlahAnak.get(beta.toFile().getAbsolutePath()) == 2
                        && awal.terbaruDiDalam.get(
                                beta.toFile().getAbsolutePath()) == 200_000L
                        && awal.totalUkuran.get(
                                beta.toFile().getAbsolutePath()) == 31L,
                        "daftar awal " + kat[0]
                                + " hitungan/terbaru/ukuran isi Beta");
            }
            // Daftar berkas awalnya (isi folder / penjelajah): nama,
            // terbaru, terlama, terbesar, terkecil.
            String[][] harapBerkas = {
                    {"alfa." + kat[1], "beta." + kat[1],
                            "midi." + kat[1], "zeta." + kat[1]},
                    {"zeta." + kat[1], "midi." + kat[1],
                            "beta." + kat[1], "alfa." + kat[1]},
                    {"beta." + kat[1], "zeta." + kat[1],
                            "midi." + kat[1], "alfa." + kat[1]},
                    {"alfa." + kat[1], "midi." + kat[1],
                            "zeta." + kat[1], "beta." + kat[1]},
                    {"alfa." + kat[1], "beta." + kat[1],
                            "zeta." + kat[1], "midi." + kat[1]},
                    {"midi." + kat[1], "zeta." + kat[1],
                            "beta." + kat[1], "alfa." + kat[1]}};
            for (int mode = 0; mode <= 5; mode++) {
                java.util.List<File> urut = new java.util.ArrayList<>(berkasKat);
                MesinDaftar.urutkan(urut, mode, false);
                cek(namaButirUji(urut).equals(
                                java.util.Arrays.asList(harapBerkas[mode])),
                        "daftar berkas awal " + kat[0] + " mode " + mode
                                + " " + namaButirUji(urut));
            }
            // Penjelajah (Unduhan): folder di depan, lalu berkas
            // terbaru di atas pada mode waktu terbaru.
            java.util.List<File> campur = new java.util.ArrayList<>(berkasKat);
            campur.add(gamma.toFile());
            MesinDaftar.urutkan(campur, 2, true);
            cek(campur.get(0).isDirectory()
                    && namaButirUji(campur.subList(1, campur.size())).equals(
                            java.util.Arrays.asList(harapBerkas[2])),
                    "penjelajah " + kat[0] + " folder depan + terbaru");
        }
        java.util.List<String> antreanUji =
                java.util.Arrays.asList("a.mp3", "b.mp3", "c.mp3", "d.mp3");
        cek(MesinDaftar.rotasiAntrean(antreanUji, "c.mp3").equals(
                        java.util.Arrays.asList("c.mp3", "d.mp3", "a.mp3", "b.mp3"))
                && MesinDaftar.rotasiAntrean(antreanUji, "a.mp3")
                        .equals(antreanUji)
                && MesinDaftar.rotasiAntrean(antreanUji, "tidak-ada.mp3")
                        .equals(antreanUji)
                && MesinDaftar.rotasiAntrean(
                        java.util.Collections.emptyList(), "a.mp3").isEmpty(),
                "rotasi antrean mulai lagu pilihan");
        cek(MesinDaftar.indeksBerikutnya(4, 3, false, null) == 0
                && MesinDaftar.indeksBerikutnya(4, 1, false, null) == 2
                && MesinDaftar.indeksSebelumnya(4, 0, false, null) == 3
                && MesinDaftar.indeksSebelumnya(4, 2, false, null) == 1,
                "indeks berikut sebelum melingkar");
        // Saklar Tandai Semua: sebagian -> semua, semua -> kosong.
        java.util.Set<String> sebagian = new java.util.HashSet<>(
                java.util.Collections.singletonList("a.mp3"));
        cek(MesinDaftar.saklarTandaiSemua(antreanUji, sebagian)
                        .equals(new java.util.HashSet<>(antreanUji))
                && MesinDaftar.saklarTandaiSemua(antreanUji,
                        new java.util.HashSet<>(antreanUji)).isEmpty()
                && MesinDaftar.saklarTandaiSemua(antreanUji, null)
                        .equals(new java.util.HashSet<>(antreanUji))
                && MesinDaftar.saklarTandaiSemua(
                        java.util.Collections.emptyList(), sebagian).isEmpty(),
                "saklar tandai semua dua arah");
        cek(MesinDaftar.ekstensiNama("Lagu.MP3").equals("mp3")
                && MesinDaftar.ekstensiNama("tanpa-ekstensi").isEmpty()
                && MesinDaftar.dokumenDari("a.pdf", null)
                && MesinDaftar.dokumenDari("a.bin", "application/pdf")
                && !MesinDaftar.dokumenDari("a.mp3", "audio/mpeg")
                && MesinDaftar.diFolderUnduhanAkar(
                        "/storage/emulated/0/Download/a.pdf")
                && MesinDaftar.diFolderUnduhanAkar(
                        "/storage/1234-ABCD/Downloads/a.pdf")
                && !MesinDaftar.diFolderUnduhanAkar(
                        "/storage/emulated/0/Musik/Download/a.pdf")
                && MesinDaftar.tersembunyiOlehPengguna("/x/rahasia/a.txt",
                        new java.util.HashSet<>(
                                java.util.Collections.singletonList("/x/rahasia")))
                && !MesinDaftar.tersembunyiOlehPengguna("/x/rahasia2/a.txt",
                        new java.util.HashSet<>(
                                java.util.Collections.singletonList("/x/rahasia"))),
                "dokumen unduhan akar dan tersembunyi pengguna");

        // --- Ekstrak gagal jujur: ZIP kosong, RAR, 7z asli ---
        Path zipKosong = tmp.resolve("kosong.zip");
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(
                Files.newOutputStream(zipKosong))) { }
        boolean zipKosongGagal = false;
        try {
            MesinBerkas.ekstrakZip(zipKosong.toFile(),
                    tmp.resolve("keluar-kosong").toFile());
        } catch (IOException e) {
            zipKosongGagal = true;
        }
        cek(zipKosongGagal, "ZIP kosong ekstrak gagal bukan sukses");
        Path rar = tmp.resolve("uji.rar");
        Files.write(rar, new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00});
        String galatRar = "";
        try {
            MesinArsip.ekstrak(rar.toFile(), tmp.resolve("keluar-rar").toFile());
        } catch (IOException e) {
            galatRar = e.getMessage();
        }
        cek(galatRar.contains("RAR"), "RAR asli gagal jujur: " + galatRar);
        Path tujuhZ = tmp.resolve("uji.7z");
        Files.write(tujuhZ, new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF,
                0x27, 0x1C, 0x00, 0x04});
        String galat7z = "";
        try {
            MesinArsip.ekstrak(tujuhZ.toFile(),
                    tmp.resolve("keluar-7z").toFile());
        } catch (IOException e) {
            galat7z = e.getMessage();
        }
        cek(galat7z.contains("7z"), "7z asli gagal jujur: " + galat7z);

        // --- Daftar lagu besar bertahap: 20000 lagu, halaman 200 ---
        java.util.List<String> lagu = new java.util.ArrayList<>();
        for (int i = 0; i < 20000; i++) lagu.add("lagu-" + i + ".mp3");
        cek(MesinDaftar.halaman(lagu, 0).size() == 200
                && MesinDaftar.halaman(lagu, 99).size() == 200
                && MesinDaftar.halaman(lagu, 100).isEmpty(),
                "20000 lagu digambar 200 per halaman, 100 halaman");
        cek(MesinDaftar.sudahTampil(7065, 1) == 200 && MesinDaftar.masihAda(7065, 1)
                && MesinDaftar.sudahTampil(7065, 36) == 7065 && !MesinDaftar.masihAda(7065, 36),
                "7065 lagu tampil bertahap sampai habis");

        // --- Nada selesai persis lama: 1,05 detik, 4 nada C mayor ---
        short[] nada = MesinSuara.pcmNadaSelesai();
        cek(nada.length == 44100 * 1050 / 1000, "nada selesai 1,05 detik persis lama");
        double puncak = 0;
        for (short v : nada) puncak = Math.max(puncak, Math.abs(v / 32768.0));
        cek(Math.abs(puncak - 0.72) < 0.01, "puncak nada selesai 0,72 persis lama " + puncak);
        // Energi tiap nada di jendelanya sendiri (Goertzel sederhana)
        double[][] jendela = {{0, 523.25}, {130, 659.25}, {260, 783.99}, {390, 1046.50}};
        for (double[] j : jendela) {
            int mulai = (int) (44100 * j[0] / 1000);
            double re = 0, im = 0;
            for (int i = mulai; i < Math.min(nada.length, mulai + 4410); i++) {
                double ph = 2 * Math.PI * j[1] * (i - mulai) / 44100.0;
                re += nada[i] * Math.cos(ph); im -= nada[i] * Math.sin(ph);
            }
            double energi = Math.sqrt(re * re + im * im) / 4410;
            cek(energi > 500, "nada " + j[1] + " Hz berbunyi di " + (int) j[0] + " ms energi " + (int) energi);
        }
    }

    /** Berkas contoh berukuran dan bertanggal pasti untuk uji urutan. */
    private static File buatBerkasUji(Path folder, String nama,
                                      int ukuran, long waktu) throws Exception {
        Path p = folder.resolve(nama);
        Files.write(p, new byte[ukuran]);
        File f = p.toFile();
        if (!f.setLastModified(waktu))
            throw new AssertionError("GAGAL: setLastModified " + p);
        return f;
    }

    private static java.util.List<String> namaButirUji(
            java.util.List<File> daftar) {
        java.util.List<String> nama = new java.util.ArrayList<>();
        for (File f : daftar) nama.add(f.getName());
        return nama;
    }
}
