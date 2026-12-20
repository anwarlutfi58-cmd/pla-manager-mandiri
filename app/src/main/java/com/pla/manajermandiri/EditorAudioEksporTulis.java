package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinAc3Ekspor;
import com.pla.manajermandiri.mesin.MesinAlac;
import com.pla.manajermandiri.mesin.MesinAliran;
import com.pla.manajermandiri.mesin.MesinApe;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinDts;
import com.pla.manajermandiri.mesin.MesinEksporPcmAliran;
import com.pla.manajermandiri.mesin.MesinFlac;
import com.pla.manajermandiri.mesin.MesinMidi;
import com.pla.manajermandiri.mesin.MesinMp2;
import com.pla.manajermandiri.mesin.MesinMp3;
import com.pla.manajermandiri.mesin.MesinMpc;
import com.pla.manajermandiri.mesin.MesinSumberPcm;
import com.pla.manajermandiri.mesin.MesinTta;
import com.pla.manajermandiri.mesin.MesinWavpack;
import com.pla.manajermandiri.mesin.MesinWmaEkspor;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/** Penulisan hasil ekspor audio BERTAHAP hemat memori: render
 * blok demi blok lewat MesinAliran (mesin yang sama dengan
 * pratinjau) ke berkas mentah sementara, lalu encode mengalir
 * dari berkas itu. Parameter yang benar-benar netral (tidak ada
 * alat aktif) mengambil jalur cepat: encode langsung dari
 * sumber di memori satu lintasan seperti Mastering Audio,
 * tanpa render, berkas mentah, dan pindai ulang, dengan hasil
 * sampel sama persis pipa render (langit lunak + gain langit
 * ditiru MesinSumberPcm.langsungNetral). Puncak/RMS hasil
 * render dihitung SAAT render, bukan dipindai ulang dari
 * berkas mentah. Gain langit/jaga level nada tetap dari
 * statistik hasil akhir, jadi render dan encode tidak
 * ditumpang-tindihkan: gain baru diketahui sesudah frame
 * terakhir dirender. Lagu berapa pun panjangnya tidak
 * ditampung utuh/salinannya di RAM dan TIDAK ada batas buatan
 * ukuran/durasi; yang membatasi hanya ruang penyimpanan
 * nyata, dan pesan gagal membedakan memori kerja aplikasi
 * dari ruang penyimpanan. Persen TalkBack monoton sampai 100
 * di kedua jalur. */
abstract class EditorAudioEksporTulis extends EditorAudioEkspor {
    private final java.util.concurrent.atomic.AtomicBoolean eksporJalan =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    volatile java.util.function.IntConsumer kemajuanEnkode;

    void laporEnkode(int persen) {
        java.util.function.IntConsumer k = kemajuanEnkode;
        if (k != null) k.accept(Math.max(0, Math.min(100, persen)));
    }

    static int bitrateAmrTepat(int kbpsLabel, boolean wb) {
        if (!wb) {
            switch (kbpsLabel) {
                case 5: return 4750;
                case 6: return 5900;
                case 7: return 6700;
                case 8: return 7950;
                case 10: return 10200;
                default: return 12200;
            }
        }
        switch (kbpsLabel) {
            case 7: return 6600;
            case 9: return 8850;
            case 12: return 12650;
            case 14: return 14250;
            case 16: return 15850;
            case 18: return 18250;
            case 20: return 19850;
            default: return 23850;
        }
    }

    static int kbpsMp2(int kbps) {
        int[] tangga = {64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384};
        int terbaik = 64;
        for (int t : tangga) if (t <= kbps) terbaik = t;
        return terbaik;
    }

    /** Taksiran byte hasil untuk memeriksa ruang penyimpanan
     *  SEBELUM mulai, supaya gagalnya jujur soal penyimpanan. */
    private long taksiranByte(int fmt, long frame, int laju, int bit,
                              int br, int mutu) {
        double detik = laju <= 0 ? 0 : frame / (double) laju;
        switch (fmt) {
            case 1: case 5: case 11: case 12: case 13: case 14:
                return frame * 2L * (Math.abs(bit) / 8) + 4096;
            case 4: case 15: case 16: case 17: case 22:
                return frame * 2L * (Math.abs(bit) / 8) + 4096;
            case 19: return 1024 * 1024;
            default:
                return (long) (detik * Math.max(32, br * mutu / 100)
                        * 1000 / 8) + 4096;
        }
    }

    void ekspor(String nama, boolean hapusMetadata, boolean namaManual) {
        if (pcm == null || pcm.length == 0) {
            Ui.toast(this, "Pilih berkas dulu");
            return;
        }
        if (!eksporJalan.compareAndSet(false, true)) {
            Ui.toast(this, "Ekspor masih berjalan, tunggu selesai dulu");
            return;
        }
        final Potret potret = potretKeadaan();
        final int fmt = formatIdx, bit = bitWav, br = bitrate, mutu = mutuEkspor;
        final float[] sumber = pcm;
        final int fsSumber = fs;
        final String judulSnap = judul;
        final String rincianSnap = rincianEkspor();
        final int lajuTujuanSnap = lajuAktualEkspor(potret, fsSumber);
        final int fsRender = fsSumberEfektif(potret, fsSumber);
        final EditorAudioKemajuan kemajuan;
        try {
            kemajuan = EditorAudioKemajuan.tampil(this, "Memproses audio");
        } catch (Throwable t) {
            eksporJalan.set(false);
            Ui.toast(this, "Ekspor gagal: dialog kemajuan tidak bisa "
                    + "ditampilkan");
            return;
        }
        new Thread(() -> {
            File sementara = null;
            MesinSumberPcm.BerkasMentah mentah = null;
            MesinSumberPcm.BerkasMentah mentahLaju = null;
            try {
                File folder = folderHasil("Edit_Audio");
                String dasar;
                if (namaManual && !nama.trim().isEmpty()) {
                    dasar = namaAman(nama.trim().replaceAll(
                            "(?i)\\.(wav|wave|mp3|mp2|aac|adts|m4a|m4b|flac|aiff|aif|opus|ogg|oga|amr|awb|au|snd|caf|w64|voc|wma|wv|tta|alac|mid|midi|ape|mpc|ac3|dts)$", ""));
                } else {
                    dasar = namaAman(judulSnap.isEmpty() ? "Audio" : judulSnap)
                            + " Mastering " + rincianSnap;
                }
                String ext = FORMAT_EXT[fmt];
                File tujuanAkhir = berkasUnik(folder, dasar, "." + ext);
                sementara = berkasUnik(folder, dasar + ".sementara",
                        "." + ext);
                File tujuan = sementara;

                MesinAliran.Parameter par = buatParameterDari(potret);
                par.targetFs = fsRender != fsSumber ? fsRender : 0;
                // Jalur cepat hanya bila parameter terbukti
                // netral; ragu sedikit saja jalur render lama.
                final boolean jalurCepat =
                        MesinSumberPcm.parameterNetral(par);
                final int lajuAwal = jalurCepat ? fsSumber : fsRender;
                final boolean perluResample = lajuTujuanSnap != lajuAwal;

                // Ruang penyimpanan diperiksa jujur di muka:
                // berkas mentah sementara yang sungguh dipakai +
                // hasil. Jalur cepat tanpa ganti laju tidak
                // memakai berkas mentah sama sekali. Ini BUKAN
                // batas buatan; hanya ruang nyata yang ada.
                long frameSumber = sumber.length / 2L;
                long perluMentah = jalurCepat ? 0 : frameSumber * 8L;
                if (perluResample && lajuAwal > 0)
                    perluMentah += frameSumber * 8L * lajuTujuanSnap
                            / lajuAwal;
                long perlu = perluMentah
                        + taksiranByte(fmt, frameSumber, lajuTujuanSnap,
                                bit, br, mutu);
                long bebas = folder.getUsableSpace();
                if (bebas > 0 && bebas < perlu)
                    throw new IOException("ruang penyimpanan tidak cukup: "
                            + "perlu sekitar " + (perlu / 1048576)
                            + " MB, bebas " + (bebas / 1048576)
                            + " MB. Ini soal ruang penyimpanan, bukan "
                            + "memori kerja aplikasi");

                kemajuan.tahap(0, "Memproses audio");
                MesinSumberPcm.Sumber hasilRender;
                int laju = lajuAwal;
                if (jalurCepat) {
                    // Netral terbukti: langsung dari sumber, hasil
                    // sama persis render netral + gain langit,
                    // tanpa berkas mentah/pindai ulang.
                    hasilRender = MesinSumberPcm.langsungNetral(sumber);
                    if (hasilRender.totalFrame() == 0)
                        throw new IllegalStateException(
                                "hasil render kosong, berkas tidak ditulis");
                } else {
                    // ---- Render bertahap 0-55 persen ----
                    // Puncak/RMS hasil dihitung saat render dengan
                    // urutan penjumlahan sama seperti pindai
                    // puncakRms(mentah) lama, jadi gain langit/
                    // jaga level nada identik tanpa pindai ulang
                    // berkas mentah sesudahnya.
                    MesinAliran aliran = new MesinAliran(
                            MesinSumberPcm.dariArray(sumber), fsSumber);
                    aliran.aturParameter(par);
                    aliran.mulaiDari(0);
                    mentah = new MesinSumberPcm.BerkasMentah(
                            new File(getCacheDir(), "ekspor-mentah.raw"));
                    mentah.mulaiTulis();
                    float[] buf = new float[8192 * 2];
                    int persenTerakhir = -1;
                    double puncakHasil = 0, kuadratHasil = 0;
                    long frameHasil = 0;
                    while (true) {
                        int n = aliran.isiBlok(buf, 8192);
                        if (n <= 0) break;
                        mentah.tulis(buf, n);
                        for (int i = 0; i < n * 2; i++) {
                            double v = buf[i];
                            if (Math.abs(v) > puncakHasil)
                                puncakHasil = Math.abs(v);
                            kuadratHasil += v * v;
                        }
                        frameHasil += n;
                        int persen = frameSumber == 0 ? 55
                                : (int) Math.min(55,
                                        aliran.posisiSumberFrame()
                                                * 55 / frameSumber);
                        if (persen != persenTerakhir) {
                            persenTerakhir = persen;
                            kemajuan.tahap(persen, potret
                                    .nadaKecepatanBukanNormal()
                                    ? "Mengubah nada dan kecepatan"
                                    : "Memproses audio");
                        }
                    }
                    mentah.selesaiTulis();
                    if (mentah.totalFrame() == 0)
                        throw new IllegalStateException(
                                "hasil render kosong, berkas tidak ditulis");

                    // Jaga level nada/kecepatan + langit puncak
                    // (gain saja, tanpa salinan utuh). Gain ini
                    // butuh statistik hasil akhir, karena itu
                    // encode tidak ditumpang-tindihkan dengan
                    // render.
                    kemajuan.tahap(57, "Menyiapkan hasil render");
                    double[] prHasil = {puncakHasil, frameHasil == 0 ? 0
                            : Math.sqrt(kuadratHasil
                                    / (frameHasil * 2.0))};
                    double gain = 1.0;
                    if (potret.nadaKecepatanBukanNormal()) {
                        double[] prAwal =
                                MesinSumberPcm.puncakRmsArray(sumber);
                        if (prHasil[0] > 0)
                            gain = Math.min(gain, prAwal[0] / prHasil[0]);
                        if (prHasil[1] > 0 && prAwal[1] > 0)
                            gain = Math.min(gain, prAwal[1] / prHasil[1]);
                        periksaHasilNadaAliran(sumber, mentah, potret,
                                prAwal[1]);
                    }
                    if (prHasil[0] * gain > MesinAudio.LANGIT_AMAN)
                        gain = MesinAudio.LANGIT_AMAN / prHasil[0];
                    hasilRender = MesinSumberPcm.gain(mentah, gain);
                }

                // ---- Ganti laju bertahap bila perlu ----
                // Jalur lama 60-65 persen; jalur cepat 5-40 persen
                // (tidak ada tahap render), persen tetap monoton.
                if (perluResample) {
                    final int awalLaju = jalurCepat ? 5 : 60;
                    final int rentangLaju = jalurCepat ? 35 : 5;
                    kemajuan.tahap(awalLaju, "Menyiapkan hasil render");
                    mentahLaju = new MesinSumberPcm.BerkasMentah(
                            new File(getCacheDir(), "ekspor-laju.raw"));
                    MesinSumberPcm.resampleKeBerkas(hasilRender, laju,
                            lajuTujuanSnap, mentahLaju,
                            persen -> kemajuan.tahap(
                                    awalLaju + persen * rentangLaju / 100,
                                    "Menyiapkan hasil render"));
                    hasilRender = mentahLaju;
                    laju = lajuTujuanSnap;
                }

                // ---- Encode mengalir sampai 88 persen ----
                // Jalur lama 65-88; jalur cepat mulai 5 (atau 40
                // sesudah ganti laju) supaya persen TalkBack tetap
                // bergerak mengikuti encode sampai 88, lalu
                // periksa 90, selesaikan 97, berhasil 100.
                final int awalEnkode = jalurCepat
                        ? (perluResample ? 40 : 5) : 65;
                final int rentangEnkode = 88 - awalEnkode;
                int effKbps = Math.max(32, Math.min(320, br * mutu / 100));
                kemajuan.tahap(awalEnkode,
                        "Mengenkode dan menyimpan berkas "
                                + FORMAT_EKSPOR[fmt]);
                kemajuanEnkode = persenEnkode -> kemajuan.tahap(
                        awalEnkode + persenEnkode * rentangEnkode / 100,
                        "Mengenkode dan menyimpan berkas "
                                + FORMAT_EKSPOR[fmt]);
                MesinSumberPcm.Kemajuan kEnkode =
                        persen -> laporEnkode(persen);
                switch (fmt) {
                    case 1:
                        MesinEksporPcmAliran.tulisWav(hasilRender, laju,
                                bit, tujuan, kEnkode);
                        break;
                    case 4:
                        MesinFlac.enkodeFlacAliran(hasilRender, laju, bit,
                                mutu * 12 / 100, tujuan, kEnkode);
                        break;
                    case 5:
                        MesinEksporPcmAliran.tulisAiff(hasilRender, laju,
                                bit, tujuan, kEnkode);
                        break;
                    case 0:
                        MesinMp3.enkodeAliran(hasilRender, laju,
                                kbpsMp3(effKbps), tujuan, kEnkode);
                        break;
                    case 6:
                        enkodeMp3VbrAliran(hasilRender, laju, mutu, tujuan);
                        break;
                    case 2:
                        enkodeAacAdts(hasilRender, laju, effKbps * 1000,
                                tujuan);
                        break;
                    case 7:
                        DekoderAudio.encodeOpus(hasilRender, 48000,
                                effKbps * 1000, tujuan, kEnkode);
                        break;
                    case 8:
                        DekoderAudio.encodeOggVorbis(hasilRender, laju,
                                effKbps * 1000, tujuan, kEnkode);
                        break;
                    case 9:
                        DekoderAudio.encodeAmr(hasilRender, 8000,
                                bitrateAmrTepat(br, false), false, tujuan,
                                kEnkode);
                        break;
                    case 10:
                        DekoderAudio.encodeAmr(hasilRender, 16000,
                                bitrateAmrTepat(br, true), true, tujuan,
                                kEnkode);
                        break;
                    case 11:
                        MesinEksporPcmAliran.tulisAu(hasilRender, laju,
                                bit, tujuan, kEnkode);
                        break;
                    case 12:
                        MesinEksporPcmAliran.tulisCaf(hasilRender, laju,
                                bit, tujuan, kEnkode);
                        break;
                    case 13:
                        MesinEksporPcmAliran.tulisW64(hasilRender, laju,
                                bit, tujuan, kEnkode);
                        break;
                    case 14:
                        MesinEksporPcmAliran.tulisVoc(hasilRender, laju,
                                bit, tujuan, kEnkode);
                        break;
                    case 15:
                        MesinWavpack.enkodeAliran(hasilRender, laju, bit,
                                tujuan, kEnkode);
                        break;
                    case 16:
                        MesinTta.enkodeAliran(hasilRender, laju, bit,
                                tujuan, kEnkode);
                        break;
                    case 17:
                        MesinAlac.enkodeAliran(hasilRender, laju, bit,
                                tujuan, kEnkode);
                        break;
                    case 18:
                        MesinMp2.enkodeAliran(hasilRender, laju,
                                kbpsMp2(br * mutu / 100), tujuan, kEnkode);
                        break;
                    case 19:
                        MesinMidi.enkodeAliran(hasilRender, laju, tujuan,
                                kEnkode);
                        break;
                    case 20: {
                        int brAc3 = br <= 384 ? 384 : br <= 448 ? 448
                                : br <= 512 ? 512 : br <= 576 ? 576 : 640;
                        MesinAc3Ekspor.enkodeAliran(hasilRender, laju,
                                brAc3, tujuan, kEnkode);
                        break;
                    }
                    case 21: {
                        int brWma = Math.max(40, Math.min(320, br * mutu / 100));
                        MesinWmaEkspor.enkodeAliran(hasilRender, laju,
                                brWma, tujuan, kEnkode);
                        break;
                    }
                    case 22:
                        MesinApe.enkodeAliran(hasilRender, laju, bit,
                                tujuan, kEnkode);
                        break;
                    case 23: {
                        int brMpc = Math.max(32, Math.min(384, br * mutu / 100));
                        MesinMpc.enkodeAliran(hasilRender, laju, brMpc,
                                tujuan, kEnkode);
                        break;
                    }
                    case 24: {
                        int brDts = Math.max(128, Math.min(1536, br * mutu / 100));
                        MesinDts.enkodeAliran(hasilRender, laju, brDts,
                                tujuan, kEnkode);
                        break;
                    }
                    default:
                        DekoderAudio.encodeM4a(hasilRender, laju,
                                effKbps * 1000, tujuan, kEnkode);
                        break;
                }
                kemajuanEnkode = null;
                if (!tujuan.exists() || tujuan.length() == 0)
                    throw new Exception("Berkas hasil kosong");
                kemajuan.tahap(90, "Memeriksa hasil");
                periksaBerkasHasil(tujuan, fmt, hasilRender.totalFrame(),
                        laju, bit);
                kemajuan.tahap(97, "Menyelesaikan berkas");
                if (!tujuan.renameTo(tujuanAkhir)) {
                    Files.copy(tujuan.toPath(), tujuanAkhir.toPath());
                    if (!tujuan.delete()) tujuan.deleteOnExit();
                }
                sementara = null;
                if (!tujuanAkhir.exists() || tujuanAkhir.length() == 0)
                    throw new Exception("Berkas hasil kosong");
                // Langsung terdaftar MediaStore: muncul di
                // Beranda Audio tanpa restart/segarkan manual.
                Ui.daftarkanMedia(this, tujuanAkhir);
                String jalur = tujuanAkhir.getAbsolutePath();
                int potong = jalur.indexOf("/PlaProjects/");
                final String pesan = "Audio tersimpan di "
                        + (potong >= 0 ? jalur.substring(potong + 1) : jalur);
                kemajuan.berhasil(pesan, () -> Ui.nadaSelesai(
                        this, Ui.NADA_EDITOR_AUDIO));
            } catch (Throwable e) {
                if (sementara != null && sementara.exists()
                        && !sementara.delete())
                    sementara.deleteOnExit();
                String sebab;
                if (e instanceof OutOfMemoryError) {
                    sebab = "memori kerja aplikasi tidak cukup untuk "
                            + "proses ini (ini memori kerja/RAM aplikasi, "
                            + "bukan ruang penyimpanan telepon)";
                } else if (e instanceof IOException
                        && e.getMessage() != null
                        && (e.getMessage().contains("No space")
                                || e.getMessage().contains("ruang penyimpanan"))) {
                    sebab = e.getMessage().contains("ruang penyimpanan")
                            ? e.getMessage()
                            : "ruang penyimpanan tidak cukup untuk "
                                    + "menyimpan hasil (ini ruang "
                                    + "penyimpanan, bukan memori kerja "
                                    + "aplikasi)";
                } else {
                    sebab = e.getMessage() != null ? e.getMessage()
                            : e.getClass().getSimpleName();
                }
                kemajuan.gagal(sebab);
            } finally {
                kemajuanEnkode = null;
                if (mentah != null) {
                    mentah.tutup();
                    if (mentah.berkas().exists()
                            && !mentah.berkas().delete())
                        mentah.berkas().deleteOnExit();
                }
                if (mentahLaju != null) {
                    mentahLaju.tutup();
                    if (mentahLaju.berkas().exists()
                            && !mentahLaju.berkas().delete())
                        mentahLaju.berkas().deleteOnExit();
                }
                eksporJalan.set(false);
            }
        }).start();
    }

    /** Hasil nada/kecepatan bukan normal harus terbukti berbeda
     *  terukur dari sumbernya (durasi mengikuti tempo dan/atau
     *  beda PCM nyata pada contoh tersebar), tanpa menampung
     *  salinan utuh. */
    private static void periksaHasilNadaAliran(float[] sumber,
            MesinSumberPcm.Sumber hasil, Potret potret, double rmsAwal) {
        double kecepatan = com.pla.manajermandiri.mesin
                .MesinKolomSaklar.tempoDariPoin(potret.poinKecepatan());
        long frameSumber = sumber.length / 2L;
        long frameHasil = hasil.totalFrame();
        if (frameHasil == 0)
            throw new IllegalStateException("hasil mengubah nada dan "
                    + "kecepatan kosong, berkas tidak ditulis");
        long tumpang = Math.min(frameSumber, frameHasil);
        long langkah = Math.max(1, tumpang / 100000);
        double bedaKuadrat = 0, bedaTerbesar = 0;
        long contoh = 0;
        for (long i = 0; i < tumpang; i += langkah) {
            for (int c = 0; c < 2; c++) {
                double beda = hasil.sampel(i * 2 + c) - sumber[(int) i * 2 + c];
                bedaKuadrat += beda * beda;
                bedaTerbesar = Math.max(bedaTerbesar, Math.abs(beda));
                contoh++;
            }
        }
        double rmsBeda = contoh == 0 ? 0 : Math.sqrt(bedaKuadrat / contoh);
        boolean senyap = rmsAwal < 1e-6;
        boolean pcmBedaNyata = !senyap
                && rmsBeda > Math.max(1e-5, rmsAwal * 0.01);
        double rasioDurasi = frameSumber == 0 ? 1
                : (double) frameHasil / frameSumber;
        double toleransi = Math.max(0.03, 8192.0 / Math.max(1, frameSumber));
        boolean durasiSesuai = Math.abs(rasioDurasi - 1.0 / kecepatan)
                <= toleransi;
        boolean identik = frameHasil == frameSumber
                && bedaTerbesar <= 1e-6 && !senyap;
        boolean tempoTidakMasuk = Math.abs(kecepatan - 1.0) >= 0.02
                && !durasiSesuai && !pcmBedaNyata && !senyap;
        if (identik || tempoTidakMasuk)
            throw new IllegalStateException("pengaturan nada dan "
                    + "kecepatan tidak masuk ke hasil render (hasil "
                    + "sama seperti asli), berkas tidak ditulis");
    }

    /** Periksa hasil tanpa mendekode utuh ke RAM: kepala format
     *  dan ukuran/durasi dari kepala/frame dibaca bertahap. */
    private static void periksaBerkasHasil(File f, int fmt, long frame,
                                           int laju, int bit)
            throws Exception {
        long ukuran = f.length();
        if (ukuran == 0) throw new Exception("Berkas hasil kosong");
        byte[] kepala = new byte[64];
        int terbaca;
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            terbaca = in.read(kepala);
        }
        if (terbaca < 4) throw new Exception("Berkas hasil terlalu kecil");
        String sihir = new String(kepala, 0, 4,
                java.nio.charset.StandardCharsets.US_ASCII);
        switch (fmt) {
            case 1: { // WAV: RIFF + ukuran data sesuai frame
                if (!sihir.equals("RIFF"))
                    throw new Exception("Hasil WAV tidak terbaca kepalanya");
                long dataLen = (kepala[40] & 0xFFL)
                        | ((kepala[41] & 0xFFL) << 8)
                        | ((kepala[42] & 0xFFL) << 16)
                        | ((kepala[43] & 0xFFL) << 24);
                long harap = frame * 2L * (Math.abs(bit) / 8);
                if (dataLen != (harap & 0xFFFFFFFFL) || ukuran < 44 + harap)
                    throw new Exception("Hasil WAV tidak utuh: data "
                            + dataLen + " dari " + harap + " byte");
                break;
            }
            case 4:
                if (!sihir.equals("fLaC"))
                    throw new Exception("Hasil FLAC tidak terbaca kepalanya");
                break;
            case 0: case 6: { // MP3: pindai frame bertahap
                long frameMp3 = 0;
                try (java.io.InputStream in =
                        new java.io.BufferedInputStream(
                                new java.io.FileInputStream(f), 65536)) {
                    byte[] h = new byte[4];
                    while (true) {
                        int n = 0;
                        while (n < 4) {
                            int r = in.read(h, n, 4 - n);
                            if (r < 0) break;
                            n += r;
                        }
                        if (n < 4) break;
                        int hdr = ((h[0] & 0xFF) << 24)
                                | ((h[1] & 0xFF) << 16)
                                | ((h[2] & 0xFF) << 8) | (h[3] & 0xFF);
                        if ((hdr >>> 21) != 0x7FF) break;
                        int idxBr = (hdr >> 12) & 15;
                        int idxFs = (hdr >> 10) & 3;
                        int pad = (hdr >> 9) & 1;
                        int[] tabel = {0, 32, 40, 48, 56, 64, 80, 96, 112,
                                128, 160, 192, 224, 256, 320};
                        int[] fss = {44100, 48000, 32000};
                        if (idxBr == 0 || idxBr == 15 || idxFs == 3) break;
                        int byteFrame = 144 * tabel[idxBr] * 1000
                                / fss[idxFs] + pad;
                        long sisa = byteFrame - 4;
                        while (sisa > 0) {
                            long lewati = in.skip(sisa);
                            if (lewati <= 0) {
                                if (in.read() < 0) break;
                                lewati = 1;
                            }
                            sisa -= lewati;
                        }
                        frameMp3++;
                    }
                }
                long harapFrame = (frame + 1151) / 1152;
                if (frameMp3 < harapFrame - 1)
                    throw new Exception("Hasil MP3 tidak utuh: "
                            + frameMp3 + " dari " + harapFrame + " frame");
                break;
            }
            default:
                break;
        }
    }
}
