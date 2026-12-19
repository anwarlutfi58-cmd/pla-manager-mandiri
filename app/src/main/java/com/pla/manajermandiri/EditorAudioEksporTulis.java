package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinAc3Ekspor;
import com.pla.manajermandiri.mesin.MesinAlac;
import com.pla.manajermandiri.mesin.MesinApe;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinDts;
import com.pla.manajermandiri.mesin.MesinFlac;
import com.pla.manajermandiri.mesin.MesinMidi;
import com.pla.manajermandiri.mesin.MesinMp2;
import com.pla.manajermandiri.mesin.MesinMp3;
import com.pla.manajermandiri.mesin.MesinMpc;
import com.pla.manajermandiri.mesin.MesinTta;
import com.pla.manajermandiri.mesin.MesinTulisPcm;
import com.pla.manajermandiri.mesin.MesinWavpack;
import com.pla.manajermandiri.mesin.MesinWmaEkspor;
import java.io.File;
import java.nio.file.Files;

/** Penulisan hasil ekspor audio: menjalankan proses, resample,
 * penahan puncak, lalu enkoder sesuai format pilihan dialog. */
abstract class EditorAudioEksporTulis extends EditorAudioEkspor {
    /** Satu ekspor pada satu waktu: dua utas ekspor bersamaan
     *  menggandakan salinan lagu penuh di memori dan membunuh
     *  aplikasi (OOM) sebelum berkas sempat tertulis. */
    private final java.util.concurrent.atomic.AtomicBoolean eksporJalan =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    /** Kemajuan encode 0..100 untuk enkoder berpotongan (MP3 VBR,
     *  AAC di EditorAudioEnkoder): dari posisi frame nyata yang
     *  sudah dienkode. Dipasang utas ekspor, dilepas sesudahnya. */
    volatile java.util.function.IntConsumer kemajuanEnkode;

    void laporEnkode(int persen) {
        java.util.function.IntConsumer k = kemajuanEnkode;
        if (k != null) k.accept(Math.max(0, Math.min(100, persen)));
    }

    /** Label kbps dialog -> bitrate AMR tepat yang dikenal encoder. */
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

    /** Bitrate MP2 stereo terdekat tidak melebihi permintaan. */
    static int kbpsMp2(int kbps) {
        int[] tangga = {64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384};
        int terbaik = 64;
        for (int t : tangga) if (t <= kbps) terbaik = t;
        return terbaik;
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
        // Potret SEMUA keadaan di utas layar sebelum utas ekspor
        // mulai: pilihan format DAN seluruh centang/nilai alat.
        // Render memakai potret itu saja; keadaan hidup yang
        // berubah di tengah jalan tidak lagi bisa membuat hasil
        // sama seperti asli. Nilai nada/kecepatan bukan normal
        // dipaksa aktif di potret (lihat potretKeadaan).
        final Potret potret = potretKeadaan();
        final int fmt = formatIdx, bit = bitWav, br = bitrate, mutu = mutuEkspor;
        final float[] sumber = pcm;
        final int fsSumber = fs;
        final String judulSnap = judul;
        final String rincianSnap = rincianEkspor();
        final int lajuTujuanSnap = lajuAktualEkspor(potret, fsSumber);
        // Dialog kemajuan persen terbaca TalkBack, tidak bisa
        // ditutup sembarangan sampai selesai/gagal. Toast saja
        // dulu tidak terlihat tanda berjalannya sama sekali.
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
            try {
                // Persen keseluruhan nyata per tahap: render
                // 0-60 (per kelompok alat), siapkan 60-65, encode
                // dan tulis 65-88, periksa hasil 90-97, selesai
                // 100. Persen tidak digerakkan pewaktu.
                Hasil h = proses(sumber, fsSumber, false, potret,
                        (persenRender, tahap) -> kemajuan.tahap(
                                persenRender * 60 / 100, tahap));
                // Pagar akhir: nada/kecepatan bukan normal tetapi
                // render mengembalikan sumber yang sama persis.
                if (potret.nadaKecepatanBukanNormal()
                        && h.pcm == sumber)
                    throw new IllegalStateException("pengaturan nada "
                            + "dan kecepatan tidak masuk ke hasil "
                            + "render (hasil sama seperti asli), "
                            + "berkas tidak ditulis");
                kemajuan.tahap(60, "Menyiapkan hasil render");
                float[] cur = h.pcm;
                int laju = h.fs;
                int lajuTujuan = lajuTujuanSnap;
                boolean lajuBerubah = lajuTujuan != laju;
                if (lajuBerubah) {
                    cur = MesinAudio.resampleBerkualitas(cur, laju, lajuTujuan);
                    laju = lajuTujuan;
                }
                // Resample sinc bisa overshoot di atas puncak proses;
                // penahan -1 dBTP sebelum enkoder agar PCM tidak jenuh.
                // Tanpa alat dan tanpa ganti laju: tidak disentuh.
                if (h.adaAlat || lajuBerubah)
                    cur = MesinAudio.penahanPuncak(cur, MesinAudio.LANGIT_AMAN);
                // Penulis format sendiri tidak menulis metadata pribadi,
                // jadi hasil selalu bersih; centang privasi tidak mengubah isi.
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
                // Tulis ke berkas sementara dulu (ekstensi tetap
                // sama supaya muxer Android tidak bingung), baru
                // diganti nama sesudah terbukti utuh: berkas hasil
                // tidak pernah berupa potongan setengah jadi, dan
                // kegagalan di tengah tidak meninggalkan berkas
                // rusak yang tampak seperti hasil.
                File tujuanAkhir = berkasUnik(folder, dasar, "." + ext);
                sementara = berkasUnik(folder, dasar + ".sementara",
                        "." + ext);
                File tujuan = sementara;
                int effKbps = Math.max(32, Math.min(320, br * mutu / 100));
                kemajuan.tahap(65, "Mengenkode dan menyimpan berkas "
                        + FORMAT_EKSPOR[fmt]);
                // Enkoder berpotongan melaporkan frame nyata;
                // enkoder satu lintasan persennya diam di tahap
                // ini (pengingat TalkBack tetap berbunyi berkala).
                kemajuanEnkode = persenEnkode -> kemajuan.tahap(
                        65 + persenEnkode * 23 / 100,
                        "Mengenkode dan menyimpan berkas "
                                + FORMAT_EKSPOR[fmt]);
                switch (fmt) {
                    case 1:
                        Files.write(tujuan.toPath(),
                                MesinBerkas.tulisWav(cur, laju, bit));
                        break;
                    case 4:
                        Files.write(tujuan.toPath(),
                                // Tingkat kompresi FLAC persis lama:
                                // Mutu Keluaran persen x 12 / 100.
                                MesinFlac.enkodeFlac(cur, laju, bit,
                                        mutu * 12 / 100));
                        break;
                    case 5:
                        Files.write(tujuan.toPath(),
                                MesinFlac.enkodeAiff(cur, laju, bit));
                        break;
                    case 0: {
                        // Enkoder MP3 sendiri MPEG-1 (32/44,1/48 kHz):
                        // laju pilihan lain disesuaikan ke yang terdekat.
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        byte[] mp3 = MesinMp3.enkode(cur, fsMp3(laju),
                                kbpsMp3(effKbps));
                        if (mp3.length == 0) throw new Exception("Hasil MP3 kosong");
                        Files.write(tujuan.toPath(), mp3);
                        break;
                    }
                    case 6: {
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        byte[] mp3 = enkodeMp3Vbr(cur, fsMp3(laju), mutu);
                        if (mp3.length == 0) throw new Exception("Hasil MP3 kosong");
                        Files.write(tujuan.toPath(), mp3);
                        break;
                    }
                    case 2:
                        enkodeAacAdts(cur, laju, effKbps * 1000, tujuan);
                        break;
                    case 7:
                        DekoderAudio.encodeOpus(cur, 48000, effKbps * 1000, tujuan);
                        break;
                    case 8:
                        DekoderAudio.encodeOggVorbis(cur, laju,
                                effKbps * 1000, tujuan);
                        break;
                    case 9:
                        DekoderAudio.encodeAmr(cur, 8000,
                                bitrateAmrTepat(br, false), false, tujuan);
                        break;
                    case 10:
                        DekoderAudio.encodeAmr(cur, 16000,
                                bitrateAmrTepat(br, true), true, tujuan);
                        break;
                    case 11:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisAu(cur, laju, bit));
                        break;
                    case 12:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisCaf(cur, laju, bit));
                        break;
                    case 13:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisW64(cur, laju, bit));
                        break;
                    case 14:
                        Files.write(tujuan.toPath(),
                                MesinTulisPcm.tulisVoc(cur, laju, bit));
                        break;
                    case 15:
                        Files.write(tujuan.toPath(),
                                MesinWavpack.enkode(cur, laju, bit));
                        break;
                    case 16:
                        Files.write(tujuan.toPath(),
                                MesinTta.enkode(cur, laju, bit));
                        break;
                    case 17:
                        Files.write(tujuan.toPath(),
                                MesinAlac.enkode(cur, laju, bit));
                        break;
                    case 18: {
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        byte[] mp2 = MesinMp2.enkode(cur, fsMp3(laju),
                                kbpsMp2(br * mutu / 100));
                        if (mp2.length == 0) throw new Exception("Hasil MP2 kosong");
                        Files.write(tujuan.toPath(), mp2);
                        break;
                    }
                    case 19:
                        // MIDI adalah partitur melodi satu suara,
                        // bukan gelombang suara aslinya.
                        Files.write(tujuan.toPath(),
                                MesinMidi.enkode(cur, laju));
                        break;
                    case 20: {
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        int brAc3 = br <= 384 ? 384 : br <= 448 ? 448
                                : br <= 512 ? 512 : br <= 576 ? 576 : 640;
                        byte[] ac3 = MesinAc3Ekspor.enkode(cur, fsMp3(laju), brAc3);
                        if (ac3.length == 0) throw new Exception("Hasil AC-3 kosong");
                        Files.write(tujuan.toPath(), ac3);
                        break;
                    }
                    case 21: {
                        int lajuWma = laju == 48000 ? 48000 : 44100;
                        if (laju != lajuWma)
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, lajuWma),
                                    MesinAudio.LANGIT_AMAN);
                        int brWma = Math.max(40, Math.min(320, br * mutu / 100));
                        byte[] wma = MesinWmaEkspor.enkode(cur, lajuWma, brWma);
                        if (wma.length == 0) throw new Exception("Hasil WMA kosong");
                        Files.write(tujuan.toPath(), wma);
                        break;
                    }
                    case 22:
                        Files.write(tujuan.toPath(),
                                MesinApe.enkode(cur, laju, bit));
                        break;
                    case 23: {
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        int brMpc = Math.max(32, Math.min(384, br * mutu / 100));
                        byte[] mpc = MesinMpc.enkode(cur, fsMp3(laju), brMpc);
                        if (mpc.length == 0) throw new Exception("Hasil MPC kosong");
                        Files.write(tujuan.toPath(), mpc);
                        break;
                    }
                    case 24: {
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        int brDts = Math.max(128, Math.min(1536, br * mutu / 100));
                        byte[] dts = MesinDts.enkode(cur, fsMp3(laju), brDts);
                        if (dts.length == 0) throw new Exception("Hasil DTS kosong");
                        Files.write(tujuan.toPath(), dts);
                        break;
                    }
                    default:
                        DekoderAudio.encodeM4a(cur, laju, effKbps * 1000, tujuan);
                        break;
                }
                kemajuanEnkode = null;
                if (!tujuan.exists() || tujuan.length() == 0)
                    throw new Exception("Berkas hasil kosong");
                kemajuan.tahap(88, "Menyimpan berkas");
                // Verifikasi dekode balik format utama: berkas
                // yang tidak bisa dibuka lagi bukan hasil.
                // Salinan proses dilepas dulu supaya memori cukup.
                if (fmt == 0 || fmt == 1 || fmt == 4 || fmt == 5
                        || fmt == 6) {
                    kemajuan.tahap(90, "Memeriksa hasil");
                    cur = null;
                    h.pcm = null;
                    DekoderAudio.Hasil balik = DekoderAudio.dekode(tujuan);
                    if (balik.pcm == null || balik.pcm.length == 0)
                        throw new Exception(
                                "Berkas hasil tidak bisa didekode balik");
                }
                kemajuan.tahap(97, "Menyelesaikan berkas");
                if (!tujuan.renameTo(tujuanAkhir)) {
                    Files.copy(tujuan.toPath(), tujuanAkhir.toPath());
                    if (!tujuan.delete()) tujuan.deleteOnExit();
                }
                sementara = null;
                if (!tujuanAkhir.exists() || tujuanAkhir.length() == 0)
                    throw new Exception("Berkas hasil kosong");
                String jalur = tujuanAkhir.getAbsolutePath();
                int potong = jalur.indexOf("/PlaProjects/");
                final String pesan = "Audio tersimpan di "
                        + (potong >= 0 ? jalur.substring(potong + 1) : jalur);
                kemajuan.berhasil(pesan, () -> Ui.nadaSelesai(
                        this, Ui.NADA_EDITOR_AUDIO));
            } catch (Throwable e) {
                // Throwable, bukan hanya Exception: Error seperti
                // OutOfMemoryError dari salinan lagu penuh dulu
                // membunuh aplikasi begitu saja (keluar sendiri,
                // berkas tidak ada, tanpa kabar). Sekarang gagal
                // dilaporkan jujur dan aplikasi tetap hidup.
                if (sementara != null && sementara.exists()
                        && !sementara.delete())
                    sementara.deleteOnExit();
                String sebab = e instanceof OutOfMemoryError
                        ? "memori tidak cukup untuk berkas sebesar ini"
                        : e.getMessage() != null ? e.getMessage()
                        : e.getClass().getSimpleName();
                kemajuan.gagal(sebab);
            } finally {
                kemajuanEnkode = null;
                eksporJalan.set(false);
            }
        }).start();
    }
}
