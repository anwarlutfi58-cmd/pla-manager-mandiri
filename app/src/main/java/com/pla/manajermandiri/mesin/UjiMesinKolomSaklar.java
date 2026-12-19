package com.pla.manajermandiri.mesin;

import java.util.*;

/** Uji regresi temuan uji HP 18 Des 2026: crash editor audio nada/
 * kecepatan (kolom kosong/tidak sah/nilai tepi lalu pratinjau),
 * saklar tampil Pemisah Suara terpisah dari layanan, kolom
 * equalizer/crossover, dan izin terkumpul di awal. */
final class UjiMesinKolomSaklar extends UjiMesin {
    private UjiMesinKolomSaklar() {}

    static void jalankan() {
        // --- kolom: sah diterima, tidak sah ditolak (nilai lama tetap) ---
        cek(MesinKolomSaklar.parseKolom("50") == 50.0
                        && MesinKolomSaklar.parseKolom("0") == 0.0
                        && MesinKolomSaklar.parseKolom("100") == 100.0
                        && MesinKolomSaklar.parseKolom("-15") == -15.0
                        && MesinKolomSaklar.parseKolom("50,5") == 50.5
                        && MesinKolomSaklar.parseKolom(" 42 ") == 42.0,
                "kolom angka sah terbaca persis");
        String[] tidakSah = {"", " ", "-", "+", ".", "-.", "NaN", "nan",
                "Infinity", "-Infinity", "1e999", "abc", "5a", "1.2.3",
                "9".repeat(400)};
        boolean semuaDitolak = true;
        for (String s : tidakSah)
            if (MesinKolomSaklar.parseKolom(s) != null) semuaDitolak = false;
        cek(semuaDitolak && MesinKolomSaklar.parseKolom(null) == null,
                "kolom kosong/tidak sah/NaN/Infinity ditolak, bukan jadi NaN");
        cek(MesinKolomSaklar.jepitAman(
                        MesinKolomSaklar.parseKolom("9".repeat(45)), 0, 100, 50)
                        == 100,
                "kolom angka raksasa yang masih hingga dijepit ke batas, tidak crash");
        cek(MesinKolomSaklar.jepitAman(Double.NaN, 0, 100, 50) == 50
                        && MesinKolomSaklar.jepitAman(
                                Double.POSITIVE_INFINITY, 0, 100, 50) == 100
                        && MesinKolomSaklar.jepitAman(
                                Double.NEGATIVE_INFINITY, 0, 100, 50) == 0,
                "jepit aman: NaN ke cadangan normal 50, tak hingga ke batas");

        // --- skala normal 100 (Bos 20 Des 2026): pemetaan nilai ---
        cek(MesinKolomSaklar.semitoneDariPoin(100) == 0
                        && MesinKolomSaklar.semitoneDariPoin(0) == -5
                        && MesinKolomSaklar.semitoneDariPoin(200) == 5
                        && MesinKolomSaklar.semitoneDariPoin(120) == 1
                        && MesinKolomSaklar.semitoneDariPoin(80) == -1
                        && MesinKolomSaklar.semitoneDariPoin(Double.NaN) == 0,
                "skala nada normal 100: 0=-5, 80=-1, 100=asli, 120=+1, 200=+5 semitone");
        cek(MesinKolomSaklar.tempoDariPoin(100) == 1.0
                        && MesinKolomSaklar.tempoDariPoin(0) == 0.5
                        && MesinKolomSaklar.tempoDariPoin(200) == 1.5
                        && MesinKolomSaklar.tempoDariPoin(150) == 1.25
                        && MesinKolomSaklar.tempoDariPoin(50) == 0.75
                        && MesinKolomSaklar.tempoDariPoin(Double.NaN) == 1.0,
                "skala kecepatan normal 100: 0=0,50x, 50=0,75x, 100=1,00x, 150=1,25x, 200=1,50x");
        // Migrasi tersimpan skala lama 0..100 normal 50: bunyi sama.
        boolean migrasiSama = true;
        for (double lama = 0; lama <= 100; lama += 5) {
            double baru = MesinKolomSaklar.migrasiPoinLama(lama);
            if (Math.abs(MesinKolomSaklar.semitoneDariPoin(baru)
                            - (lama - 50) / 10.0) > 1e-9
                    || Math.abs(MesinKolomSaklar.tempoDariPoin(baru)
                            - (lama + 50) / 100.0) > 1e-9)
                migrasiSama = false;
        }
        cek(migrasiSama
                        && MesinKolomSaklar.migrasiPoinLama(50) == 100
                        && MesinKolomSaklar.migrasiPoinLama(Double.NaN) == 100,
                "migrasi skala lama ke normal 100: semua poin bunyinya persis sama");

        // --- urutan ketik Bos: hapus 100, ketik 12 lalu 120, Putar ---
        float[] sinyal = nada(fs, 440, 1, 0.5);
        double poinNada = 100;
        for (String ketik : new String[]{"", "12", "120"}) {
            Double v = MesinKolomSaklar.parseKolom(ketik);
            if (v != null) poinNada = v;
        }
        float[] hasilNada = MesinAudio.nadaTempo(sinyal, fs,
                MesinKolomSaklar.semitoneDariPoin(poinNada), 1.0);
        cek(poinNada == 120 && hasilNada.length == sinyal.length
                        && MesinAudio.puncak(hasilNada) > 0.1,
                "ketik kosong-12-120 lalu putar: nada +1 semitone, hasil utuh tidak kosong");
        double poinKecepatan = 100;
        for (String ketik : new String[]{"", "-", "2", "20", "200"}) {
            Double v = MesinKolomSaklar.parseKolom(ketik);
            if (v != null) poinKecepatan = v;
        }
        float[] hasilCepat = MesinAudio.nadaTempo(sinyal, fs, 0,
                MesinKolomSaklar.tempoDariPoin(poinKecepatan));
        cek(poinKecepatan == 200
                        && Math.abs(hasilCepat.length
                                / (double) sinyal.length - 0.667) < 0.01
                        && MesinAudio.puncak(hasilCepat) > 0.1,
                "ketik kosong-minus-2-20-200 lalu putar: kecepatan 1,50x durasi 0,67x");

        // --- nilai tepi dan tak sah langsung ke mesin: tidak kosong/crash ---
        double[][] kasus = {
                {Double.NaN, 1.0}, {0, Double.NaN},
                {Double.NaN, Double.NaN},
                {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY},
                {-5, 0.5}, {5, 1.5}, {-5, 1.5}, {5, 0.5}, {0, 0}};
        boolean semuaUtuh = true;
        for (double[] k : kasus) {
            float[] y = MesinAudio.nadaTempo(sinyal, fs, k[0], k[1]);
            if (y.length < 2 || MesinAudio.puncak(y) <= 0.1
                    || !Double.isFinite(MesinAudio.puncak(y)))
                semuaUtuh = false;
        }
        cek(semuaUtuh,
                "nada/kecepatan NaN/tak hingga/tepi -5..5 dan 0,50..1,50x: hasil utuh berbunyi");
        cek(Arrays.equals(MesinAudio.nadaTempo(sinyal, fs, Double.NaN,
                        Double.NaN), sinyal),
                "nada/kecepatan NaN = suara asli persis, bukan senyap/kosong");
        cek(MesinAudio.pitchFaktor(sinyal, fs, Double.NaN).length
                        == sinyal.length
                        && MesinAudio.tempo(sinyal, fs, Double.NaN).length
                                == sinyal.length,
                "pitchFaktor/tempo NaN tidak crash, durasi utuh");

        // --- saklar Pemisah Suara: tampil terpisah dari layanan ---
        cek(MesinKolomSaklar.tampilKartu(false, false, false, false, true)
                        && !MesinKolomSaklar.tampilKartu(
                                false, false, false, false, false),
                "migrasi Pemisah: kunci tampil belum ada ikut pemisah_aktif lama");
        cek(MesinKolomSaklar.tampilKartu(true, true, false, false, false),
                "matikan layanan Pemisah di menu: tombol Beranda tetap tampil");
        cek(!MesinKolomSaklar.tampilKartu(true, false, false, false, true),
                "sembunyikan tombol Pemisah dari Pengaturan: layanan tetap menyala");
        cek(MesinKolomSaklar.tampilKartu(false, false, true, true, false)
                        && !MesinKolomSaklar.tampilKartu(
                                false, false, true, false, true),
                "migrasi Equalizer: kunci tampil lama dibaca sebelum eq_enabled");

        // --- kolom equalizer/crossover: rentang dan nilai persis ---
        cek(MesinKolomSaklar.jepitIntAman(-99, -15, 15, 0) == -15
                        && MesinKolomSaklar.jepitIntAman(99, -15, 15, 0) == 15
                        && MesinKolomSaklar.jepitIntAman(0, -15, 15, 0) == 0
                        && MesinKolomSaklar.jepitIntAman(150, 0, 100, 0) == 100
                        && MesinKolomSaklar.jepitIntAman(250, 0, 200, 0) == 200
                        && MesinKolomSaklar.jepitIntAman(-1, 0, 100, 0) == 0,
                "kolom band -15..15 dB, bass/frek 0..100, volume way 0..200 dijepit");
        cek(MesinAudio.xoHzEditor(0, 0) == 20
                        && MesinAudio.xoHzEditor(0, 100) == 75
                        && MesinAudio.xoHzEditor(1, 0) == 80
                        && MesinAudio.xoHzEditor(1, 100) == 250
                        && MesinAudio.xoHzEditor(2, 0) == 300
                        && MesinAudio.xoHzEditor(2, 100) == 4500
                        && MesinAudio.xoHzEditor(3, 0) == 5000
                        && MesinAudio.xoHzEditor(3, 100) == 20000,
                "kolom crossover persen dari nol: 1W 20-75 2W 80-250 3W 300-4500 4W 5000-20000 Hz");

        // --- tandai/hapus tanda daftar besar: seketika, terukur ---
        java.util.List<String> lagu = new java.util.ArrayList<>();
        for (int i = 0; i < 5000; i++)
            lagu.add("/storage/emulated/0/Music/lagu-" + i + ".mp3");
        java.util.Set<String> tanda = new java.util.HashSet<>();
        long t0 = System.nanoTime();
        for (String jalur : lagu) MesinDaftar.alihTanda(tanda, jalur);
        long msTandai = (System.nanoTime() - t0) / 1_000_000;
        t0 = System.nanoTime();
        for (String jalur : lagu) MesinDaftar.alihTanda(tanda, jalur);
        long msHapusTanda = (System.nanoTime() - t0) / 1_000_000;
        cek(tanda.isEmpty() && msTandai < 1000 && msHapusTanda < 1000,
                "tandai 5000 lagu " + msTandai + " ms, hapus tanda 5000 lagu "
                        + msHapusTanda + " ms (satu tanda satu baris, "
                        + "daftar tidak digambar ulang)");
        java.util.Set<String> semua = MesinDaftar.saklarTandaiSemua(lagu, tanda);
        cek(semua.size() == 5000
                        && MesinDaftar.saklarTandaiSemua(lagu, semua).isEmpty(),
                "Tandai Semua 5000 lagu lalu kembali nol");

        // --- izin terkumpul di awal ---
        cek(Arrays.equals(MesinKolomSaklar.daftarIzin(33),
                        new String[]{"media", "notifikasi", "bluetooth",
                                "semua_berkas", "pasang_apk", "nada-dering"})
                        && Arrays.equals(MesinKolomSaklar.daftarIzin(31),
                                new String[]{"media", "bluetooth",
                                        "semua_berkas", "pasang_apk",
                                        "nada-dering"})
                        && Arrays.equals(MesinKolomSaklar.daftarIzin(26),
                                new String[]{"media", "pasang_apk",
                                        "nada-dering"}),
                "daftar izin awal urut persis lama, tersaring versi Android");
        cek(MesinKolomSaklar.instalBaru(1000, 1000)
                        && !MesinKolomSaklar.instalBaru(1000, 2000)
                        && !MesinKolomSaklar.instalBaru(0, 0),
                "deteksi instal baru: waktu instal sama dengan waktu update");
        cek(MesinKolomSaklar.tampilIzinAwal(false, true, false)
                        && MesinKolomSaklar.tampilIzinAwal(false, true, true)
                        && MesinKolomSaklar.tampilIzinAwal(false, false, false)
                        && !MesinKolomSaklar.tampilIzinAwal(false, false, true)
                        && !MesinKolomSaklar.tampilIzinAwal(true, true, false)
                        && !MesinKolomSaklar.tampilIzinAwal(true, false, false),
                "halaman izin sekali: instal baru selalu, update hanya bila izin belum terkumpul, penanda selesai tidak tampil lagi");
    }
}
