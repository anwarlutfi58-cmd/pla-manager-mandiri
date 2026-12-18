package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Uji RAR multi-volume (terkompresi, solid, tersimpan,
 *  nama lama); dijalankan UjiSisaArsip.main. Fixture di
 *  FixtureArsipVolumeRar5 dan FixtureArsipVolumeRar4,
 *  volume hilang/tengah di UjiArsipVolumeHilang. */
final class UjiArsipVolume extends UjiSisaArsip {
    private UjiArsipVolume() {}

    // ---------- RAR multi-volume ----------

    /** Isi besar.txt fixture volume (sama dengan pembuat fixture). */
    static byte[] isiBesarVolume() {
        StringBuilder sb = new StringBuilder();
        int s = 123456789;
        for (int i = 0; i < 500; i++) {
            s = s * 1103515245 + 12345;
            sb.append("Baris ").append(i).append(" kata")
                    .append((s >>> 16) % 100000)
                    .append(" pijat lutfi anwar lamongan ")
                    .append((s >>> 8) % 997).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] isiSolidKeduaVolume() {
        StringBuilder sb = new StringBuilder();
        int s = 987654321;
        for (int i = 0; i < 400; i++) {
            s = s * 1103515245 + 12345;
            sb.append("Baris ").append(i).append(" kata")
                    .append((s >>> 16) % 100000)
                    .append(" pijat lutfi anwar lamongan ")
                    .append((s >>> 8) % 997).append(" lanjutan\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] isiUtuhVolume() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 30; i++)
            sb.append("Catatan utuh nomor ").append(i)
                    .append(" untuk volume lanjut.\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] isiSimpanVolume() {
        byte[] b = new byte[5000];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) ((i * 37 + 11) & 0xFF);
        return b;
    }

    static byte[] isiKecilSimpanVolume() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 15; i++)
            sb.append("Kecil tersimpan ").append(i).append(".\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static byte[] isiHaloVolume() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append("halo dunia\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    static File folderVolume(File kerja, String nama) {
        File folder = new File(kerja, nama);
        folder.mkdirs();
        return folder;
    }

    static void ujiVolumeRar(File kerja) throws IOException {
        // RAR5 terkompresi terbelah 3 volume + utuh.txt utuh di
        // volume terakhir (fixture rar 7.00 -ma5 -v2048b).
        File rar5 = folderVolume(kerja, "volume-rar5");
        tulis(rar5, "arsip.part01.rar", dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_1));
        tulis(rar5, "arsip.part02.rar", dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_2));
        tulis(rar5, "arsip.part03.rar", dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_VOLUME_3));
        File keluarRar5 = new File(kerja, "keluar-volume-rar5");
        int nRar5 = MesinArsipRar7z.ekstrak(
                new File(rar5, "arsip.part01.rar"), keluarRar5);
        periksa(nRar5 == 2, "RAR5 multi-volume jumlah berkas 2 (dapat "
                + nRar5 + ")");
        periksaIsi(keluarRar5, "besar.txt", isiBesarVolume(),
                "RAR5 multi-volume terbelah");
        periksaCrc(keluarRar5, "besar.txt", isiBesarVolume().length,
                crc32(isiBesarVolume()), "RAR5 multi-volume terbelah");
        periksaIsi(keluarRar5, "utuh.txt", isiUtuhVolume(),
                "RAR5 multi-volume utuh di volume lanjut");

        // RAR5 solid terbelah 5 volume: besar.txt terbelah,
        // solid-kedua.txt mulai di volume 3 lalu terbelah, utuh.txt
        // solid utuh di volume terakhir.
        File solid5 = folderVolume(kerja, "volume-rar5-solid");
        tulis(solid5, "arsip.part01.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SOLID_VOLUME_1));
        tulis(solid5, "arsip.part02.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SOLID_VOLUME_2));
        tulis(solid5, "arsip.part03.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SOLID_VOLUME_3));
        tulis(solid5, "arsip.part04.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SOLID_VOLUME_4));
        tulis(solid5, "arsip.part05.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SOLID_VOLUME_5));
        File keluarSolid5 = new File(kerja, "keluar-volume-rar5-solid");
        int nSolid5 = MesinArsipRar7z.ekstrak(
                new File(solid5, "arsip.part01.rar"), keluarSolid5);
        periksa(nSolid5 == 3, "RAR5 solid multi-volume jumlah berkas 3 "
                + "(dapat " + nSolid5 + ")");
        periksaIsi(keluarSolid5, "besar.txt", isiBesarVolume(),
                "RAR5 solid multi-volume");
        periksaIsi(keluarSolid5, "solid-kedua.txt",
                isiSolidKeduaVolume(), "RAR5 solid multi-volume");
        periksaCrc(keluarSolid5, "solid-kedua.txt",
                isiSolidKeduaVolume().length,
                crc32(isiSolidKeduaVolume()),
                "RAR5 solid multi-volume");
        periksaIsi(keluarSolid5, "utuh.txt", isiUtuhVolume(),
                "RAR5 solid multi-volume");

        // RAR5 tersimpan terbelah 3 volume + berkas utuh di akhir.
        File simpan5 = folderVolume(kerja, "volume-rar5-simpan");
        tulis(simpan5, "arsip.part1.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SIMPAN_VOLUME_1));
        tulis(simpan5, "arsip.part2.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SIMPAN_VOLUME_2));
        tulis(simpan5, "arsip.part3.rar",
                dariBase64(FixtureArsipVolumeRar5.FIXTURE_RAR5_SIMPAN_VOLUME_3));
        File keluarSimpan5 = new File(kerja, "keluar-volume-rar5-simpan");
        int nSimpan5 = MesinArsipRar7z.ekstrak(
                new File(simpan5, "arsip.part1.rar"), keluarSimpan5);
        periksa(nSimpan5 == 2, "RAR5 tersimpan multi-volume jumlah "
                + "berkas 2 (dapat " + nSimpan5 + ")");
        periksaIsi(keluarSimpan5, "simpan.bin", isiSimpanVolume(),
                "RAR5 tersimpan multi-volume terbelah");
        periksaCrc(keluarSimpan5, "simpan.bin", isiSimpanVolume().length,
                crc32(isiSimpanVolume()),
                "RAR5 tersimpan multi-volume terbelah");
        periksaIsi(keluarSimpan5, "kecil-simpan.txt",
                isiKecilSimpanVolume(),
                "RAR5 tersimpan multi-volume utuh di volume lanjut");

        // RAR4 terkompresi terbelah 2 volume + utuh.txt utuh di
        // volume 2 (data paket LZ asli rar CLI; set lolos rar t).
        File rar4 = folderVolume(kerja, "volume-rar4");
        tulis(rar4, "arsip.part1.rar", dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_VOLUME_1));
        tulis(rar4, "arsip.part2.rar", dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_VOLUME_2));
        File keluarRar4 = new File(kerja, "keluar-volume-rar4");
        int nRar4 = MesinArsipRar7z.ekstrak(
                new File(rar4, "arsip.part1.rar"), keluarRar4);
        periksa(nRar4 == 2, "RAR4 multi-volume jumlah berkas 2 (dapat "
                + nRar4 + ")");
        periksaIsi(keluarRar4, "data/kecil.txt", isiHaloVolume(),
                "RAR4 multi-volume terbelah");
        periksaCrc(keluarRar4, "data/kecil.txt", isiHaloVolume().length,
                crc32(isiHaloVolume()), "RAR4 multi-volume terbelah");
        periksaIsi(keluarRar4, "utuh.txt", isiUtuhVolume(),
                "RAR4 multi-volume utuh di volume lanjut");

        // RAR4 tersimpan nama lama .rar/.r00/.r01.
        File lama = folderVolume(kerja, "volume-rar4-lama");
        tulis(lama, "arsip.rar", dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_LAMA_1));
        tulis(lama, "arsip.r00", dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_LAMA_2));
        tulis(lama, "arsip.r01", dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_LAMA_3));
        File keluarLama = new File(kerja, "keluar-volume-rar4-lama");
        int nLama = MesinArsipRar7z.ekstrak(
                new File(lama, "arsip.rar"), keluarLama);
        periksa(nLama == 2, "RAR4 nama lama multi-volume jumlah berkas "
                + "2 (dapat " + nLama + ")");
        periksaIsi(keluarLama, "simpan.bin", isiSimpanVolume(),
                "RAR4 nama lama terbelah");
        periksaCrc(keluarLama, "simpan.bin", isiSimpanVolume().length,
                crc32(isiSimpanVolume()), "RAR4 nama lama terbelah");
        periksaIsi(keluarLama, "kecil-simpan.txt",
                isiKecilSimpanVolume(),
                "RAR4 nama lama utuh di volume lanjut");

        // RAR4 solid: kecil LZ terbelah, kedua PPM solid utuh di
        // volume 2, utuh tersimpan solid.
        File solid4 = folderVolume(kerja, "volume-rar4-solid");
        tulis(solid4, "arsip.part1.rar",
                dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_SOLID_VOLUME_1));
        tulis(solid4, "arsip.part2.rar",
                dariBase64(FixtureArsipVolumeRar4.FIXTURE_RAR4_SOLID_VOLUME_2));
        File keluarSolid4 = new File(kerja, "keluar-volume-rar4-solid");
        int nSolid4 = MesinArsipRar7z.ekstrak(
                new File(solid4, "arsip.part1.rar"), keluarSolid4);
        periksa(nSolid4 == 3, "RAR4 solid multi-volume jumlah berkas 3 "
                + "(dapat " + nSolid4 + ")");
        periksaIsi(keluarSolid4, "data/kecil.txt", isiHaloVolume(),
                "RAR4 solid multi-volume terbelah");
        periksaIsi(keluarSolid4, "data/kedua.txt", isiHaloVolume(),
                "RAR4 solid multi-volume");
        periksaIsi(keluarSolid4, "utuh.txt", isiUtuhVolume(),
                "RAR4 solid multi-volume");

        UjiArsipVolumeHilang.ujiVolumeHilang(kerja);
        UjiArsipVolumeHilang.ujiVolumeTengah(kerja);
        UjiArsipVolumeHilang.ujiNamaVolume();
    }
}
