package com.pla.manajermandiri;

import android.net.Uri;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinMp3;
import com.pla.manajermandiri.mesin.MesinSumberPcm;
import java.io.File;

/** Bagian Gabung Berkas Audio editor audio, bertahap hemat
 * memori: tiap berkas didekode mengalir ke berkas mentah,
 * digabung blok demi blok (jeda/crossfade), lalu MP3 mengalir.
 * Berapa pun panjang/total berkasnya tidak ditampung utuh. */
abstract class EditorAudioGabung extends EditorAudioEnkoder {
    void mulaiGabung() {
        pilihBerkas(REQ_GABUNG);
    }

    void gabungBanyak(java.util.List<Uri> daftar, boolean crossfade) {
        Ui.toast(this, "Menggabungkan " + daftar.size() + " berkas...");
        new Thread(() -> {
            MesinSumberPcm.BerkasMentah gabung = null;
            try {
                String judulPertama = "";
                gabung = new MesinSumberPcm.BerkasMentah(
                        new File(getCacheDir(), "gabung-hasil.raw"));
                gabung.mulaiTulis();
                long frameGabung = 0;
                float[] ekorSebelumnya = null; // untuk crossfade
                for (int idx = 0; idx < daftar.size(); idx++) {
                    Uri uri = daftar.get(idx);
                    String nama = namaDariUri(uri);
                    if (judulPertama.isEmpty()) {
                        String n = nama.replaceFirst("\\.[^.]+$", "");
                        judulPertama = n.isEmpty() ? "Audio" : n;
                    }
                    File salin = salinUri(uri, nama);
                    MesinSumberPcm.BerkasMentah potongan =
                            new MesinSumberPcm.BerkasMentah(new File(
                                    getCacheDir(), "gabung-potongan.raw"));
                    MesinSumberPcm.BerkasMentah potongan44 = null;
                    try {
                        DekoderAudio.InfoMentah info = DekoderAudio
                                .dekodeKeMentah(salin, potongan);
                        MesinSumberPcm.Sumber sumberPotongan = potongan;
                        if (info.fs != 44100) {
                            potongan44 = new MesinSumberPcm.BerkasMentah(
                                    new File(getCacheDir(),
                                            "gabung-44100.raw"));
                            MesinSumberPcm.resampleKeBerkas(potongan,
                                    info.fs, 44100, potongan44, null);
                            sumberPotongan = potongan44;
                        }
                        long framePotongan = sumberPotongan.totalFrame();
                        if (idx > 0 && !crossfade) {
                            // Jeda 2 detik senyap.
                            float[] senyap = new float[8192 * 2];
                            long sisa = 44100L * 2;
                            while (sisa > 0) {
                                int n = (int) Math.min(8192, sisa);
                                gabung.tulis(senyap, n);
                                sisa -= n;
                            }
                            frameGabung += 44100L * 2;
                        }
                        long tumpang = 0;
                        if (idx > 0 && crossfade && ekorSebelumnya != null)
                            tumpang = Math.min(ekorSebelumnya.length / 2L,
                                    framePotongan);
                        // Tulis potongan; tahan ekor 2 detik terakhir
                        // untuk crossfade berkas berikutnya.
                        long tahan = crossfade && idx + 1 < daftar.size()
                                ? Math.min(44100L * 2,
                                        Math.max(0, framePotongan - tumpang))
                                : 0;
                        long tulisSampai = framePotongan - tahan;
                        float[] buf = new float[8192 * 2];
                        long pos = 0;
                        if (tumpang > 0) {
                            // Kelebihan ekor tertahan (potongan ini
                            // lebih pendek) ditulis apa adanya dulu.
                            long ekorFrame = ekorSebelumnya.length / 2L;
                            if (ekorFrame > tumpang) {
                                int lebih = (int) (ekorFrame - tumpang);
                                float[] kepala = new float[lebih * 2];
                                System.arraycopy(ekorSebelumnya, 0,
                                        kepala, 0, lebih * 2);
                                gabung.tulis(kepala, lebih);
                                frameGabung += lebih;
                                float[] sisaEkor = new float[(int) tumpang * 2];
                                System.arraycopy(ekorSebelumnya, lebih * 2,
                                        sisaEkor, 0, (int) tumpang * 2);
                                ekorSebelumnya = sisaEkor;
                            }
                            // Campur awal potongan dengan ekor tertahan.
                            float[] awal = new float[(int) tumpang * 2];
                            sumberPotongan.baca(0, awal, (int) tumpang);
                            for (int i = 0; i < tumpang; i++) {
                                double t = (double) i
                                        / Math.max(1, tumpang);
                                buf[i * 2] = (float) (ekorSebelumnya[i * 2]
                                        * (1 - t) + awal[i * 2] * t);
                                buf[i * 2 + 1] = (float)
                                        (ekorSebelumnya[i * 2 + 1] * (1 - t)
                                                + awal[i * 2 + 1] * t);
                            }
                            gabung.tulis(buf, (int) tumpang);
                            frameGabung += tumpang;
                            pos = tumpang;
                            ekorSebelumnya = null;
                        }
                        while (pos < tulisSampai) {
                            int n = (int) Math.min(8192, tulisSampai - pos);
                            sumberPotongan.baca(pos, buf, n);
                            gabung.tulis(buf, n);
                            frameGabung += n;
                            pos += n;
                        }
                        if (tahan > 0) {
                            ekorSebelumnya = new float[(int) tahan * 2];
                            sumberPotongan.baca(framePotongan - tahan,
                                    ekorSebelumnya, (int) tahan);
                            // Ekor belum dihitung frameGabung sampai
                            // dicampur/ditulis berikutnya.
                        }
                    } finally {
                        potongan.tutup();
                        if (potongan.berkas().exists()
                                && !potongan.berkas().delete())
                            potongan.berkas().deleteOnExit();
                        if (potongan44 != null) {
                            potongan44.tutup();
                            if (potongan44.berkas().exists()
                                    && !potongan44.berkas().delete())
                                potongan44.berkas().deleteOnExit();
                        }
                    }
                }
                if (ekorSebelumnya != null) {
                    gabung.tulis(ekorSebelumnya, ekorSebelumnya.length / 2);
                    frameGabung += ekorSebelumnya.length / 2;
                }
                gabung.selesaiTulis();
                if (gabung.totalFrame() == 0)
                    throw new Exception("Hasil gabungan kosong");
                double[] pr = MesinSumberPcm.puncakRms(gabung);
                double gain = pr[0] > MesinAudio.LANGIT_AMAN
                        ? MesinAudio.LANGIT_AMAN / pr[0] : 1.0;
                File folder = folderHasil("Gabung_Audio");
                String dasar = "Gabungan " + namaAman(judulPertama);
                File tujuan = berkasUnik(folder, dasar, ".mp3");
                MesinMp3.enkodeAliran(MesinSumberPcm.gain(gabung, gain),
                        44100, 192, tujuan, null);
                if (!tujuan.isFile() || tujuan.length() == 0)
                    throw new Exception("Berkas hasil gabungan tidak tertulis");
                final String pesan = "Berhasil digabung: PlaProjects/Gabung_Audio/"
                        + tujuan.getName();
                runOnUiThread(() -> Ui.toast(this, pesan));
            } catch (Throwable e) {
                String sebab = e instanceof OutOfMemoryError
                        ? "memori kerja aplikasi tidak cukup (bukan ruang "
                                + "penyimpanan)"
                        : String.valueOf(e.getMessage());
                runOnUiThread(() -> Ui.toast(this, "Gabung gagal: " + sebab));
            } finally {
                if (gabung != null) {
                    gabung.tutup();
                    if (gabung.berkas().exists()
                            && !gabung.berkas().delete())
                        gabung.berkas().deleteOnExit();
                }
            }
        }).start();
    }
}
