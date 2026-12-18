package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Uji gabungan RAR multi-volume + enkripsi sandi;
 *  dijalankan UjiSisaArsip.main, fixture di
 *  FixtureArsipVolumeEnkripsi. */
final class UjiArsipVolumeEnkripsi extends UjiSisaArsip {
    private UjiArsipVolumeEnkripsi() {}

    /**
     * Gabungan multi-volume + enkripsi sandi (sandi
     * SandiUji123): RAR4/RAR5 berkas terenkripsi (-p) dan
     * kepala terenkripsi (-hp), berkas tersimpan simpan.txt
     * terbelah di byte 1000 data sandinya (bukan kelipatan 16,
     * jadi aliran AES-CBC harus disambung antar volume).
     * Fixture dibangun byte demi byte sesuai format dan
     * terbukti diekstrak 7-Zip 23.01 asli dengan sandi yang
     * sama, isi byte-per-byte sama dan CRC ec929c58. Tanpa
     * sandi perlu-sandi, sandi salah sandi-salah, volume
     * kedua hilang perlu-volume lalu tuntas dengan berkas
     * pilihan, dan mulai dari volume kedua perlu volume
     * sebelumnya (kepala terenkripsi: perlu-sandi dulu).
     */
    static void ujiVolumeEnkripsiRar(File kerja) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 60; i++)
            sb.append("Baris uji gabungan volume dan enkripsi "
                    + "rar mandiri.\n");
        byte[] isi = sb.toString().getBytes(StandardCharsets.UTF_8);
        String[][] fixture = {
                {"RAR4 berkas terenkripsi multi-volume",
                        FixtureArsipVolumeEnkripsi.FIXTURE_RAR4_P_VOLUME_1, FixtureArsipVolumeEnkripsi.FIXTURE_RAR4_P_VOLUME_2},
                {"RAR4 kepala terenkripsi multi-volume",
                        FixtureArsipVolumeEnkripsi.FIXTURE_RAR4_HP_VOLUME_1, FixtureArsipVolumeEnkripsi.FIXTURE_RAR4_HP_VOLUME_2},
                {"RAR5 berkas terenkripsi multi-volume",
                        FixtureArsipVolumeEnkripsi.FIXTURE_RAR5_P_VOLUME_1, FixtureArsipVolumeEnkripsi.FIXTURE_RAR5_P_VOLUME_2},
                {"RAR5 kepala terenkripsi multi-volume",
                        FixtureArsipVolumeEnkripsi.FIXTURE_RAR5_HP_VOLUME_1, FixtureArsipVolumeEnkripsi.FIXTURE_RAR5_HP_VOLUME_2}};
        int nomor = 0;
        for (String[] f : fixture) {
            nomor++;
            String label = f[0];
            File folder = UjiArsipVolume.folderVolume(kerja, "volume-enkripsi-" + nomor);
            File awal = tulis(folder, "arsip.part1.rar", dariBase64(f[1]));
            tulis(folder, "arsip.part2.rar", dariBase64(f[2]));
            try {
                MesinArsipRar7z.ekstrak(awal,
                        new File(kerja, "keluar-volume-enkripsi-tanpa-"
                                + nomor));
                periksa(false, label + " tanpa sandi (seharusnya "
                        + "perlu sandi)");
            } catch (MesinArsipRar7z.PerluSandiException e) {
                periksa(e.getMessage().contains("kata sandi"),
                        label + " tanpa sandi perlu-sandi: "
                                + e.getMessage());
            }
            try {
                MesinArsipRar7z.ekstrak(awal,
                        new File(kerja, "keluar-volume-enkripsi-salah-"
                                + nomor), "SandiSalah123".toCharArray());
                periksa(false, label + " sandi salah (seharusnya "
                        + "sandi-salah)");
            } catch (MesinArsipRar7z.SandiSalahException e) {
                periksa(true, label + " sandi salah sandi-salah: "
                        + e.getMessage());
            }
            File tujuan = new File(kerja,
                    "keluar-volume-enkripsi-" + nomor);
            int n = MesinArsipRar7z.ekstrak(awal, tujuan,
                    "SandiUji123".toCharArray());
            periksa(n == 1, label + " jumlah berkas 1 (dapat " + n + ")");
            periksaIsi(tujuan, "simpan.txt", isi, label);
            periksaCrc(tujuan, "simpan.txt", isi.length, 0xEC929C58L,
                    label);

            // Volume kedua hilang: sandi benar tetap meminta
            // volume berikutnya, lalu tuntas dengan pilihan.
            File sendiri = UjiArsipVolume.folderVolume(kerja,
                    "volume-enkripsi-hilang-" + nomor);
            File awalSendiri = tulis(sendiri, "arsip.part1.rar",
                    dariBase64(f[1]));
            File folderPilihan = UjiArsipVolume.folderVolume(kerja,
                    "volume-enkripsi-pilihan-" + nomor);
            File pilihan = tulis(folderPilihan, "arsip.part2.rar",
                    dariBase64(f[2]));
            try {
                MesinArsipRar7z.ekstrak(awalSendiri,
                        new File(kerja, "keluar-volume-enkripsi-hilang-"
                                + nomor), "SandiUji123".toCharArray());
                periksa(false, label + " volume hilang (seharusnya "
                        + "perlu volume)");
            } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
                periksa("arsip.part2.rar".equals(e.namaBerkas)
                        && !e.sebelumnya,
                        label + " volume hilang perlu arsip.part2.rar: "
                                + e.getMessage());
            }
            Map<String, File> volumePilihan = new HashMap<>();
            volumePilihan.put("arsip.part2.rar", pilihan);
            File tujuanPilihan = new File(kerja,
                    "keluar-volume-enkripsi-pilihan-" + nomor);
            int nPilihan = MesinArsipRar7z.ekstrak(awalSendiri,
                    tujuanPilihan, "SandiUji123".toCharArray(),
                    volumePilihan);
            periksa(nPilihan == 1, label + " berkas pilihan jumlah "
                    + "berkas 1 (dapat " + nPilihan + ")");
            periksaIsi(tujuanPilihan, "simpan.txt", isi,
                    label + " berkas pilihan");

            // Mulai dari volume kedua: perlu volume sebelumnya.
            // Kepala terenkripsi meminta sandi lebih dulu karena
            // kepalanya belum bisa dibaca tanpa sandi.
            File tengah = new File(folder, "arsip.part2.rar");
            if (label.contains("kepala")) {
                try {
                    MesinArsipRar7z.ekstrak(tengah,
                            new File(kerja, "keluar-volume-enkripsi-"
                                    + "tengah-tanpa-" + nomor));
                    periksa(false, label + " dari volume kedua tanpa "
                            + "sandi (seharusnya perlu sandi)");
                } catch (MesinArsipRar7z.PerluSandiException e) {
                    periksa(true, label + " dari volume kedua tanpa "
                            + "sandi perlu-sandi: " + e.getMessage());
                }
            }
            try {
                MesinArsipRar7z.ekstrak(tengah,
                        new File(kerja, "keluar-volume-enkripsi-tengah-"
                                + nomor), "SandiUji123".toCharArray());
                periksa(false, label + " dari volume kedua "
                        + "(seharusnya perlu volume sebelumnya)");
            } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
                periksa("arsip.part1.rar".equals(e.namaBerkas)
                        && e.sebelumnya,
                        label + " dari volume kedua perlu "
                                + "arsip.part1.rar sebelumnya: "
                                + e.getMessage());
            }
        }
    }
}
