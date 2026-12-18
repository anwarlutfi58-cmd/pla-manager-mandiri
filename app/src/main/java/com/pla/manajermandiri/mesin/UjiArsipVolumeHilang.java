package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Uji volume berikutnya hilang, mulai dari volume tengah,
 *  dan nama volume; dipanggil UjiArsipVolume.ujiVolumeRar. */
final class UjiArsipVolumeHilang extends UjiSisaArsip {
    private UjiArsipVolumeHilang() {}

    /** Volume berikutnya hilang: exception nama benar, lalu diberi
     *  berkas pilihan ekstrak tuntas (pola dialog antarmuka). */
    static void ujiVolumeHilang(File kerja) throws IOException {
        File sendiri = UjiArsipVolume.folderVolume(kerja, "volume-hilang");
        File awal = tulis(sendiri, "arsip.part01.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_1));
        File folderPilihan2 = UjiArsipVolume.folderVolume(kerja, "pilihan-2");
        File pilihan2 = tulis(folderPilihan2, "arsip.part02.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_2));
        File folderPilihan3 = UjiArsipVolume.folderVolume(kerja, "pilihan-3");
        File pilihan3 = tulis(folderPilihan3, "arsip.part03.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_3));
        File keluar = new File(kerja, "keluar-volume-hilang");
        Map<String, File> pilihan = new HashMap<>();
        try {
            MesinArsipRar7z.ekstrak(awal, keluar);
            periksa(false, "volume hilang (seharusnya perlu volume)");
        } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
            periksa("arsip.part02.rar".equals(e.namaBerkas)
                    && !e.sebelumnya,
                    "volume hilang minta " + e.namaBerkas);
            pilihan.put(e.namaBerkas, pilihan2);
        }
        try {
            MesinArsipRar7z.ekstrak(awal, keluar, null, pilihan);
            periksa(false, "volume hilang kedua (seharusnya perlu)");
        } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
            periksa("arsip.part03.rar".equals(e.namaBerkas)
                    && !e.sebelumnya,
                    "volume hilang kedua minta " + e.namaBerkas);
            pilihan.put(e.namaBerkas, pilihan3);
        }
        int n = MesinArsipRar7z.ekstrak(awal, keluar, null, pilihan);
        periksa(n == 2, "volume pilihan ekstrak tuntas 2 berkas "
                + "(dapat " + n + ")");
        periksaIsi(keluar, "besar.txt", UjiArsipVolume.isiBesarVolume(),
                "volume pilihan");
        periksaIsi(keluar, "utuh.txt", UjiArsipVolume.isiUtuhVolume(), "volume pilihan");

        // Nama lama hilang: .rar saja -> minta arsip.r00, lalu .r01.
        File sendiriLama = UjiArsipVolume.folderVolume(kerja, "volume-hilang-lama");
        File awalLama = tulis(sendiriLama, "arsip.rar",
                dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_LAMA_1));
        File folderR00 = UjiArsipVolume.folderVolume(kerja, "pilihan-r00");
        File pilihanR00 = tulis(folderR00, "arsip.r00",
                dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_LAMA_2));
        File folderR01 = UjiArsipVolume.folderVolume(kerja, "pilihan-r01");
        File pilihanR01 = tulis(folderR01, "arsip.r01",
                dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_LAMA_3));
        File keluarLama = new File(kerja, "keluar-volume-hilang-lama");
        Map<String, File> pilihanLama = new HashMap<>();
        try {
            MesinArsipRar7z.ekstrak(awalLama, keluarLama);
            periksa(false, "volume lama hilang (seharusnya perlu)");
        } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
            periksa("arsip.r00".equals(e.namaBerkas) && !e.sebelumnya,
                    "volume lama hilang minta " + e.namaBerkas);
            pilihanLama.put(e.namaBerkas, pilihanR00);
        }
        try {
            MesinArsipRar7z.ekstrak(awalLama, keluarLama, null,
                    pilihanLama);
            periksa(false, "volume lama hilang kedua (seharusnya perlu)");
        } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
            periksa("arsip.r01".equals(e.namaBerkas) && !e.sebelumnya,
                    "volume lama hilang kedua minta " + e.namaBerkas);
            pilihanLama.put(e.namaBerkas, pilihanR01);
        }
        int nLama = MesinArsipRar7z.ekstrak(awalLama, keluarLama, null,
                pilihanLama);
        periksa(nLama == 2, "volume lama pilihan ekstrak tuntas 2 "
                + "berkas (dapat " + nLama + ")");
        periksaIsi(keluarLama, "simpan.bin", UjiArsipVolume.isiSimpanVolume(),
                "volume lama pilihan");

        // Berkas volume salah pilih ditolak, bukan diam-diam rusak.
        Map<String, File> pilihanSalah = new HashMap<>();
        pilihanSalah.put("arsip.part02.rar", pilihan3);
        try {
            MesinArsipRar7z.ekstrak(awal,
                    new File(kerja, "keluar-volume-salah"), null,
                    pilihanSalah);
            periksa(false, "volume salah pilih (seharusnya ditolak)");
        } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
            periksa(false, "volume salah pilih malah minta "
                    + e.namaBerkas);
        } catch (IOException e) {
            periksa(true, "volume salah pilih ditolak: "
                    + e.getMessage());
        }
    }

    /** Ekstrak dimulai dari volume tengah: minta volume sebelumnya,
     *  lalu alur antarmuka mengulang dari berkas pilihan itu. */
    static void ujiVolumeTengah(File kerja) throws IOException {
        File folderTengah = UjiArsipVolume.folderVolume(kerja, "volume-tengah");
        File tengah = tulis(folderTengah, "arsip.part02.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_2));
        File folderAwal = UjiArsipVolume.folderVolume(kerja, "volume-awal");
        File awal = tulis(folderAwal, "arsip.part01.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_1));
        File folderAkhir = UjiArsipVolume.folderVolume(kerja, "volume-akhir");
        File akhir = tulis(folderAkhir, "arsip.part03.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_3));
        File keluar = new File(kerja, "keluar-volume-tengah");
        Map<String, File> pilihan = new HashMap<>();
        File mulai = tengah;
        try {
            MesinArsipRar7z.ekstrak(tengah, keluar);
            periksa(false, "volume tengah (seharusnya perlu sebelumnya)");
        } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
            periksa("arsip.part01.rar".equals(e.namaBerkas)
                    && e.sebelumnya,
                    "volume tengah minta sebelumnya " + e.namaBerkas);
            // Persis alur BerkasZipVolume: pilihan menjadi awal,
            // volume yang tadi dibuka menjadi bagian berikutnya.
            pilihan.put(e.namaBerkas, awal);
            pilihan.put(tengah.getName(), tengah);
            mulai = awal;
        }
        try {
            MesinArsipRar7z.ekstrak(mulai, keluar, null, pilihan);
            periksa(false, "volume tengah lanjut (seharusnya perlu "
                    + "part03)");
        } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
            periksa("arsip.part03.rar".equals(e.namaBerkas)
                    && !e.sebelumnya,
                    "volume tengah lanjut minta " + e.namaBerkas);
            pilihan.put(e.namaBerkas, akhir);
        }
        int n = MesinArsipRar7z.ekstrak(mulai, keluar, null, pilihan);
        periksa(n == 2, "volume tengah pilihan ekstrak tuntas 2 berkas "
                + "(dapat " + n + ")");
        periksaIsi(keluar, "besar.txt", UjiArsipVolume.isiBesarVolume(),
                "volume tengah pilihan");
        periksaIsi(keluar, "utuh.txt", UjiArsipVolume.isiUtuhVolume(),
                "volume tengah pilihan");
    }

    static void ujiNamaVolume() {
        periksa("arsip.part2.rar".equals(
                VolumeRar.namaBerikutnya("arsip.part1.rar", true)),
                "nama volume part1 -> part2");
        periksa("arsip.part02.rar".equals(
                VolumeRar.namaBerikutnya("arsip.part01.rar", true)),
                "nama volume part01 -> part02");
        periksa("arsip.part002.rar".equals(
                VolumeRar.namaBerikutnya("arsip.part001.rar", true)),
                "nama volume part001 -> part002");
        periksa("arsip.part10.rar".equals(
                VolumeRar.namaBerikutnya("arsip.part9.rar", true)),
                "nama volume part9 -> part10");
        periksa("arsip.part100.rar".equals(
                VolumeRar.namaBerikutnya("arsip.part99.rar", true)),
                "nama volume part99 -> part100");
        periksa("Arsip.Part2.RAR".equals(
                VolumeRar.namaBerikutnya("Arsip.Part1.RAR", true)),
                "nama volume huruf besar dipertahankan");
        periksa("arsip.r00".equals(
                VolumeRar.namaBerikutnya("arsip.rar", false)),
                "nama volume lama .rar -> .r00");
        periksa("arsip.part2.rar".equals(
                VolumeRar.namaBerikutnya("arsip.rar", true)),
                "nama volume gaya part .rar -> .part2.rar");
        periksa("arsip.r01".equals(
                VolumeRar.namaBerikutnya("arsip.r00", false)),
                "nama volume lama .r00 -> .r01");
        periksa("arsip.s00".equals(
                VolumeRar.namaBerikutnya("arsip.r99", false)),
                "nama volume lama .r99 -> .s00");
        periksa("arsip.r101".equals(
                VolumeRar.namaBerikutnya("arsip.r100", false)),
                "nama volume lama .r100 -> .r101");
        periksa("arsip.r99".equals(VolumeRar.namaSebelumnya("arsip.r100")),
                "nama volume sebelumnya .r100 -> .r99");
        periksa("arsip.part01.rar".equals(
                VolumeRar.namaSebelumnya("arsip.part02.rar")),
                "nama volume sebelumnya part02 -> part01");
        periksa(VolumeRar.namaSebelumnya("arsip.part1.rar") == null,
                "nama volume sebelumnya part1 tidak ada");
        periksa("arsip.rar".equals(VolumeRar.namaSebelumnya("arsip.r00")),
                "nama volume sebelumnya .r00 -> .rar");
        periksa("arsip.r99".equals(VolumeRar.namaSebelumnya("arsip.s00")),
                "nama volume sebelumnya .s00 -> .r99");
    }
}
