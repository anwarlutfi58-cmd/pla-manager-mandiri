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
        // --- Data uji persis temuan HP v1.0.41: FM Plus folder
        // Edit_Audio isi 2 paling atas lalu Download1; pla-Manager
        // Audio Download1 paling awal, Edit_Audio tidak ada.
        // Berkas Edit_Audio paling baru, jadi pada urutan waktu
        // (mode 2) folder Edit_Audio harus ada dan paling atas,
        // isi terhitung 2, Download1 sesudahnya. Termasuk format
        // ekspor WMA yang hanya DIKENALI, bukan BISA_PUTAR.
        Path pla = Files.createDirectories(tmp.resolve(
                "Android/data/com.pla.manajermandiri/files/PlaProjects/Edit_Audio"));
        Path unduh1 = Files.createDirectories(tmp.resolve("Download1"));
        File edit1 = buatBerkasUji(pla, "hasil-satu.mp3", 100, 900_000L);
        File edit2 = buatBerkasUji(pla, "hasil-dua.wma", 100, 950_000L);
        File lama1 = buatBerkasUji(unduh1, "lama.mp3", 100, 500_000L);
        MesinDaftar.AwalKategori awalEdit = MesinDaftar.susunAwalKategori(
                java.util.Arrays.asList(lama1, edit1, edit2), 2);
        cek(namaButirUji(awalEdit.folder).equals(
                        java.util.Arrays.asList("Edit_Audio", "Download1"))
                && awalEdit.jumlahAnak.get(pla.toFile().getAbsolutePath()) == 2
                && awalEdit.terbaruDiDalam.get(
                        pla.toFile().getAbsolutePath()) == 950_000L,
                "Edit_Audio isi 2 paling atas urutan waktu, Download1 sesudahnya "
                        + namaButirUji(awalEdit.folder));
        cek(MesinFormatAudio.DIKENALI.contains("wma")
                && MesinFormatAudio.DIKENALI.contains("mp3")
                && !MesinPenyimpanan.jalurAplikasiDikecualikan(
                        edit2.getAbsolutePath()),
                "format ekspor WMA dikenali audio dan tidak dikecualikan");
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
        // --- Keputusan lagu selesai -> berikutnya (mode ulangi
        // 0 mati / 1 semua / 2 lagu ini, acak mati/hidup) ---
        cek(MesinDaftar.keputusanSelesai(4, 1, 0, false, null) == 2
                && MesinDaftar.keputusanSelesai(4, 3, 0, false, null) == -1
                && MesinDaftar.keputusanSelesai(1, 0, 0, false, null) == -1
                && MesinDaftar.keputusanSelesai(0, 0, 0, false, null) == -1,
                "selesai urut ulangi mati berhenti di akhir antrean");
        cek(MesinDaftar.keputusanSelesai(4, 3, 1, false, null) == 0
                && MesinDaftar.keputusanSelesai(4, 1, 1, false, null) == 2
                && MesinDaftar.keputusanSelesai(1, 0, 1, false, null) == 0,
                "selesai ulangi semua melingkar");
        cek(MesinDaftar.keputusanSelesai(4, 2, 2, false, null) == 2
                && MesinDaftar.keputusanSelesai(4, 3, 2, true, null) == 3
                && MesinDaftar.keputusanSelesai(1, 0, 2, false, null) == 0,
                "selesai ulangi lagu ini tetap lagu sama");
        // Acak + ulangi mati: di indeks terakhir pun lanjut, tidak
        // pernah lagu sama; Random penentu membuktikan pemetaan.
        java.util.Random acakTetap = new java.util.Random() {
            public int nextInt(int batas) { return batas - 1; }
        };
        cek(MesinDaftar.keputusanSelesai(4, 3, 0, true, acakTetap) == 2
                && MesinDaftar.keputusanSelesai(4, 0, 0, true, acakTetap) == 3
                && MesinDaftar.keputusanSelesai(1, 0, 0, true, acakTetap) == -1,
                "selesai acak ulangi mati lanjut bukan lagu sama");
        boolean acakSelaluLain = true;
        for (int benih = 0; benih < 200 && acakSelaluLain; benih++)
            for (int kini = 0; kini < 5; kini++) {
                int hasil = MesinDaftar.keputusanSelesai(5, kini, 0, true,
                        new java.util.Random(benih));
                if (hasil < 0 || hasil > 4 || hasil == kini)
                    acakSelaluLain = false;
            }
        cek(acakSelaluLain,
                "selesai acak 200 benih selalu lagu lain dalam antrean");
        // Antrean tersimpan dipulihkan lalu lagu selesai: rotasi
        // mulai lagu pilihan, jalan sampai akhir, lalu berhenti.
        java.util.List<String> pulihUji = MesinDaftar.rotasiAntrean(
                antreanUji, "c.mp3");
        int jalan = 0, langkah = 0;
        while (jalan >= 0 && langkah < 10) {
            langkah++;
            jalan = MesinDaftar.keputusanSelesai(pulihUji.size(), jalan,
                    0, false, null);
        }
        cek(pulihUji.equals(java.util.Arrays.asList(
                        "c.mp3", "d.mp3", "a.mp3", "b.mp3"))
                && langkah == 4,
                "antrean pulih selesai berurutan sampai akhir");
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

        // --- Nada selesai berbeda per aktivitas ---
        String[] wajib = {MesinSuara.SALIN, MesinSuara.PINDAH,
            MesinSuara.GANTI_NAMA, MesinSuara.HAPUS, MesinSuara.KIRIM,
            MesinSuara.BUAT, MesinSuara.EKSTRAK, MesinSuara.ZIP,
            MesinSuara.EDITOR_AUDIO, MesinSuara.EDITOR_FOTO,
            MesinSuara.EDITOR_VIDEO, MesinSuara.PDF,
            MesinSuara.SEGARKAN, MesinSuara.PEMISAH,
            MesinSuara.APLIKASI, MesinSuara.SAMPAH,
            MesinSuara.REPO_UNDUH, MesinSuara.REPO_UNGGAH};
        java.util.List<String> daftarJenis =
                java.util.Arrays.asList(MesinSuara.DAFTAR_JENIS);
        cek(daftarJenis.contains(MesinSuara.UMUM)
                && daftarJenis.containsAll(java.util.Arrays.asList(wajib))
                && new java.util.HashSet<>(daftarJenis).size()
                        == daftarJenis.size(),
                "daftar jenis nada lengkap tanpa dobel " + daftarJenis);
        // Umum tetap arpeggio lama, sampel demi sampel; jenis asing
        // dan null jatuh ke umum.
        cek(java.util.Arrays.equals(nada, MesinSuara.pcmNada(MesinSuara.UMUM))
                && java.util.Arrays.equals(nada, MesinSuara.pcmNada("asing"))
                && java.util.Arrays.equals(nada, MesinSuara.pcmNada(null)),
                "nada umum persis lama, jenis asing jatuh ke umum");
        double[][] sidik = new double[MesinSuara.DAFTAR_JENIS.length][];
        for (int k = 0; k < MesinSuara.DAFTAR_JENIS.length; k++) {
            String jenis = MesinSuara.DAFTAR_JENIS[k];
            short[] pcm = MesinSuara.pcmNada(jenis);
            double detik = pcm.length / 44100.0;
            double pk = 0, kuadrat = 0;
            for (short v : pcm) {
                pk = Math.max(pk, Math.abs(v / 32768.0));
                kuadrat += (v / 32768.0) * (v / 32768.0);
            }
            double rms = Math.sqrt(kuadrat / Math.max(1, pcm.length));
            cek(pcm.length > 0 && detik >= 0.4 && detik <= 1.1
                    && pk > 0.6 && pk < 0.8 && rms > 0.03,
                    "nada " + jenis + " durasi/puncak wajar: "
                    + detik + " dtk, puncak " + pk + ", rms " + rms);
            sidik[k] = sidikNada(pcm);
        }
        // Tiap jenis harus berbeda nyata dari semua jenis lain:
        // kemiripan sidik (energi per jendela waktu x pita frekuensi)
        // pasangan paling mirip pun harus rendah.
        double miripMaks = 0;
        String pasanganMaks = "";
        for (int a = 0; a < sidik.length; a++)
            for (int b = a + 1; b < sidik.length; b++) {
                double cos = 0;
                for (int i = 0; i < sidik[a].length; i++)
                    cos += sidik[a][i] * sidik[b][i];
                if (cos > miripMaks) {
                    miripMaks = cos;
                    pasanganMaks = MesinSuara.DAFTAR_JENIS[a] + "~"
                            + MesinSuara.DAFTAR_JENIS[b];
                }
            }
        cek(miripMaks < 0.85,
                "semua nada jenis berbeda nyata, paling mirip "
                + pasanganMaks + " kemiripan " + miripMaks);
    }

    /** Sidik bunyi: energi Goertzel 11 jendela 100 ms x 24 pita
     * frekuensi log 200-2000 Hz, dinormalkan jadi vektor satuan.
     * Dua melodi yang arah/ritme/tingginya beda menghasilkan sidik
     * yang jauh; yang sama menghasilkan kemiripan 1. */
    private static double[] sidikNada(short[] pcm) {
        int jendela = 4410; // 100 ms
        double[] sidik = new double[11 * 24];
        for (int w = 0; w < 11; w++)
            for (int pita = 0; pita < 24; pita++) {
                double freq = 200 * Math.pow(10, pita / 23.0);
                double re = 0, im = 0;
                for (int i = 0; i < jendela; i++) {
                    int idx = w * jendela + i;
                    if (idx >= pcm.length) break;
                    double ph = 2 * Math.PI * freq * i / 44100.0;
                    re += pcm[idx] * Math.cos(ph);
                    im -= pcm[idx] * Math.sin(ph);
                }
                sidik[w * 24 + pita] = Math.sqrt(re * re + im * im) / jendela;
            }
        double norm = 0;
        for (double v : sidik) norm += v * v;
        norm = Math.sqrt(norm);
        if (norm > 0)
            for (int i = 0; i < sidik.length; i++) sidik[i] /= norm;
        return sidik;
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
