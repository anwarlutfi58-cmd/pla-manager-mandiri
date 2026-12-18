package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;

/** Uji alur salin/pindah MesinTransfer: salin berkas+folder isi
 * sama (tersembunyi dan folder kosong ikut), pindah sumber hilang
 * tujuan utuh, konflik nama tiap pilihan lama (ganti nama angka
 * menaik / lewati / untuk semua), batal berhenti dan berkas
 * setengah tersalin dibersihkan, tujuan di dalam sumber ditolak,
 * kemajuan persen bergerak sampai 100. */
final class UjiMesinTransfer extends UjiMesin {
    private UjiMesinTransfer() {}

    static void tulis(Path p, String isi) throws Exception {
        Files.createDirectories(p.getParent());
        Files.write(p, isi.getBytes(StandardCharsets.UTF_8));
    }

    static String baca(Path p) throws Exception {
        return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
    }

    static void jalankan() throws Exception {
        Path tmp = Files.createTempDirectory("uji-transfer");

        // --- Salin berkas + folder rekursif ke tujuan lain ---
        Path asal = tmp.resolve("asal");
        tulis(asal.resolve("lagu.mp3"), "isi lagu");
        tulis(asal.resolve("album/satu.txt"), "satu");
        tulis(asal.resolve("album/dalam/dua.txt"), "dua dua");
        tulis(asal.resolve("album/.tersembunyi"), "rahasia");
        Files.createDirectories(asal.resolve("album/kosong"));
        Path tujuan = tmp.resolve("tujuan");
        Files.createDirectories(tujuan);
        List<int[]> kemajuan = new ArrayList<>();
        MesinTransfer.Hasil h = MesinTransfer.jalankan(
                Arrays.asList(asal.resolve("lagu.mp3").toFile(),
                        asal.resolve("album").toFile()),
                tujuan.toFile(), false, () -> false,
                nama -> { throw new AssertionError("konflik tak terduga"); },
                (indeks, jumlah, nama, tersalin, total, baru) ->
                        kemajuan.add(new int[]{indeks, jumlah,
                                total > 0 ? (int) (tersalin * 100 / total) : 100}));
        cek(h.selesai == 4 && h.dilewati == 0 && h.gagal == 0 && !h.berhenti,
                "salin berkas+folder selesai 4 berkas");
        cek(baca(tujuan.resolve("lagu.mp3")).equals("isi lagu")
                && baca(tujuan.resolve("album/satu.txt")).equals("satu")
                && baca(tujuan.resolve("album/dalam/dua.txt")).equals("dua dua")
                && baca(tujuan.resolve("album/.tersembunyi")).equals("rahasia")
                && Files.isDirectory(tujuan.resolve("album/kosong")),
                "salin isi sama, tersembunyi dan folder kosong ikut");
        cek(Files.exists(asal.resolve("lagu.mp3"))
                && Files.exists(asal.resolve("album/satu.txt")),
                "salin sumber tetap ada");
        int persenAkhir = kemajuan.get(kemajuan.size() - 1)[2];
        boolean persenNaik = true;
        for (int i = 1; i < kemajuan.size(); i++)
            if (kemajuan.get(i)[2] < kemajuan.get(i - 1)[2]) persenNaik = false;
        cek(persenNaik && persenAkhir == 100
                && kemajuan.get(kemajuan.size() - 1)[1] == 4,
                "kemajuan persen naik sampai 100 dari 4 berkas");

        // --- Pindah: sumber hilang, tujuan utuh ---
        Path asalPindah = tmp.resolve("asalPindah");
        tulis(asalPindah.resolve("pindah.txt"), "pindah utuh");
        tulis(asalPindah.resolve("sub/anak.txt"), "anak utuh");
        Path tujuanPindah = tmp.resolve("tujuanPindah");
        Files.createDirectories(tujuanPindah);
        h = MesinTransfer.jalankan(
                Collections.singletonList(asalPindah.toFile()),
                tujuanPindah.toFile(), true, () -> false, nama -> false, null);
        cek(h.selesai == 2 && h.gagal == 0
                && baca(tujuanPindah.resolve("asalPindah/pindah.txt"))
                        .equals("pindah utuh")
                && baca(tujuanPindah.resolve("asalPindah/sub/anak.txt"))
                        .equals("anak utuh")
                && !Files.exists(asalPindah),
                "pindah sumber hilang tujuan utuh");

        // --- Konflik: Tempel Ganti Nama (angka menaik) ---
        Path asalKonflik = tmp.resolve("asalKonflik");
        tulis(asalKonflik.resolve("lagu.mp3"), "versi baru");
        Path tujuanKonflik = tmp.resolve("tujuanKonflik");
        tulis(tujuanKonflik.resolve("lagu.mp3"), "versi lama");
        tulis(tujuanKonflik.resolve("lagu (1).mp3"), "versi satu");
        h = MesinTransfer.jalankan(
                Collections.singletonList(
                        asalKonflik.resolve("lagu.mp3").toFile()),
                tujuanKonflik.toFile(), false, () -> false,
                nama -> true, null);
        cek(h.selesai == 1
                && baca(tujuanKonflik.resolve("lagu.mp3")).equals("versi lama")
                && baca(tujuanKonflik.resolve("lagu (2).mp3"))
                        .equals("versi baru"),
                "konflik ganti nama jadi lagu (2).mp3, lama tidak ditimpa");

        // --- Konflik berkas titik: tanpa ekstensi palsu ---
        Path asalTitik = tmp.resolve("asalTitik");
        tulis(asalTitik.resolve(".tersembunyi"), "baru");
        Path tujuanTitik = tmp.resolve("tujuanTitik");
        tulis(tujuanTitik.resolve(".tersembunyi"), "lama");
        h = MesinTransfer.jalankan(
                Collections.singletonList(
                        asalTitik.resolve(".tersembunyi").toFile()),
                tujuanTitik.toFile(), false, () -> false,
                nama -> true, null);
        cek(h.selesai == 1
                && baca(tujuanTitik.resolve(".tersembunyi (1)")).equals("baru")
                && baca(tujuanTitik.resolve(".tersembunyi")).equals("lama"),
                "konflik berkas titik jadi .tersembunyi (1)");

        // --- Konflik: Lewati, dan pindah yang dilewati sumbernya tetap ---
        h = MesinTransfer.jalankan(
                Collections.singletonList(
                        asalKonflik.resolve("lagu.mp3").toFile()),
                tujuanKonflik.toFile(), true, () -> false,
                nama -> false, null);
        cek(h.selesai == 0 && h.dilewati == 1
                && Files.exists(asalKonflik.resolve("lagu.mp3"))
                && baca(tujuanKonflik.resolve("lagu.mp3")).equals("versi lama"),
                "konflik lewati: tujuan utuh, sumber pindah tetap ada");

        // --- Konflik untuk semua: penanya hanya ditanya sekali
        // (keputusan semua dipegang pemanggil seperti dialog lama) ---
        Path asalSemua = tmp.resolve("asalSemua");
        tulis(asalSemua.resolve("a.txt"), "a baru");
        tulis(asalSemua.resolve("b.txt"), "b baru");
        Path tujuanSemua = tmp.resolve("tujuanSemua");
        tulis(tujuanSemua.resolve("a.txt"), "a lama");
        tulis(tujuanSemua.resolve("b.txt"), "b lama");
        AtomicInteger ditanya = new AtomicInteger();
        Boolean[] keputusanSemua = {null};
        h = MesinTransfer.jalankan(
                Arrays.asList(asalSemua.resolve("a.txt").toFile(),
                        asalSemua.resolve("b.txt").toFile()),
                tujuanSemua.toFile(), false, () -> false,
                nama -> {
                    if (keputusanSemua[0] != null) return keputusanSemua[0];
                    ditanya.incrementAndGet();
                    keputusanSemua[0] = true; // centang "untuk semua"
                    return true;
                }, null);
        cek(h.selesai == 2 && ditanya.get() == 1
                && baca(tujuanSemua.resolve("a (1).txt")).equals("a baru")
                && baca(tujuanSemua.resolve("b (1).txt")).equals("b baru"),
                "konflik untuk semua: ditanya sekali, dua-duanya ganti nama");

        // --- Batal di tengah berkas besar: berhenti, setengah
        // tersalin dibersihkan, yang sudah selesai tetap ---
        Path asalBatal = tmp.resolve("asalBatal");
        tulis(asalBatal.resolve("kecil.txt"), "kecil selesai");
        byte[] besar = new byte[2 * 1024 * 1024];
        Arrays.fill(besar, (byte) 7);
        Files.write(asalBatal.resolve("besar.bin"), besar);
        Path tujuanBatal = tmp.resolve("tujuanBatal");
        Files.createDirectories(tujuanBatal);
        AtomicBoolean berhenti = new AtomicBoolean(false);
        h = MesinTransfer.jalankan(
                Arrays.asList(asalBatal.resolve("kecil.txt").toFile(),
                        asalBatal.resolve("besar.bin").toFile()),
                tujuanBatal.toFile(), false, berhenti::get, nama -> false,
                (indeks, jumlah, nama, tersalin, total, baru) -> {
                    if (nama.equals("besar.bin") && !baru)
                        berhenti.set(true); // tombol Tutup ditekan
                });
        cek(h.berhenti && h.selesai == 1
                && baca(tujuanBatal.resolve("kecil.txt"))
                        .equals("kecil selesai")
                && !Files.exists(tujuanBatal.resolve("besar.bin"))
                && Files.exists(asalBatal.resolve("besar.bin")),
                "batal berhenti, setengah tersalin dibersihkan, selesai tetap");

        // --- Tujuan di dalam sumber sendiri ditolak ---
        Path asalDalam = tmp.resolve("asalDalam");
        tulis(asalDalam.resolve("isi.txt"), "isi");
        Path tujuanDalam = asalDalam.resolve("sub/tujuan");
        h = MesinTransfer.jalankan(
                Collections.singletonList(asalDalam.toFile()),
                tujuanDalam.toFile(), false, () -> false,
                nama -> true, null);
        cek(h.tujuanDiDalamSumber && h.selesai == 0 && h.gagal == 1
                && !Files.exists(tujuanDalam)
                && baca(asalDalam.resolve("isi.txt")).equals("isi"),
                "tujuan di dalam sumber ditolak, tidak ada yang disalin");
        h = MesinTransfer.jalankan(
                Collections.singletonList(asalDalam.toFile()),
                asalDalam.toFile(), false, () -> false, nama -> true, null);
        cek(h.tujuanDiDalamSumber && h.selesai == 0,
                "tujuan folder sumber itu sendiri ditolak");

        // --- Salin ke folder yang sama: konflik ganti nama,
        // berkas asal tidak terpotong ---
        h = MesinTransfer.jalankan(
                Collections.singletonList(asalDalam.resolve("isi.txt").toFile()),
                asalDalam.toFile(), false, () -> false, nama -> true, null);
        cek(h.selesai == 1
                && baca(asalDalam.resolve("isi.txt")).equals("isi")
                && baca(asalDalam.resolve("isi (1).txt")).equals("isi"),
                "salin ke folder sama jadi isi (1).txt, asal utuh");
    }
}
