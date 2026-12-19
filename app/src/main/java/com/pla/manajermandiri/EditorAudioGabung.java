package com.pla.manajermandiri;

import android.net.Uri;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Bagian Gabung Berkas Audio editor audio. */
abstract class EditorAudioGabung extends EditorAudioEnkoder {
    // ================= Gabung Berkas Audio =================
    void mulaiGabung() {
        // Gabung berdiri dari berkas pilihan; tidak perlu berkas dimuat.
        pilihBerkas(REQ_GABUNG);
    }

    void gabungBanyak(java.util.List<Uri> daftar, boolean crossfade) {
        Ui.toast(this, "Menggabungkan " + daftar.size() + " berkas...");
        new Thread(() -> {
            try {
                java.util.List<float[]> potongan = new java.util.ArrayList<>();
                String judulPertama = "";
                for (Uri uri : daftar) {
                    String nama = namaDariUri(uri);
                    File salin = salinUri(uri, nama);
                    DekoderAudio.Hasil h = DekoderAudio.dekode(salin);
                    float[] cur = h.fs == 44100 ? h.pcm
                            : MesinAudio.resampleBerkualitas(h.pcm, h.fs, 44100);
                    potongan.add(cur);
                    if (judulPertama.isEmpty()) {
                        String n = nama.replaceFirst("\\.[^.]+$", "");
                        judulPertama = n.isEmpty() ? "Audio" : n;
                    }
                }
                float[] gabung = potongan.get(0);
                for (int i = 1; i < potongan.size(); i++)
                    gabung = crossfade ? crossfade(gabung, potongan.get(i), 44100)
                            : gabungJeda(gabung, potongan.get(i), 44100);
                gabung = MesinAudio.penahanPuncak(gabung, MesinAudio.LANGIT_AMAN);
                byte[] mp3 = MesinMp3.enkode(gabung, 44100, 192);
                if (mp3.length == 0) throw new Exception("Hasil gabungan kosong");
                File folder = folderHasil("Gabung_Audio");
                String dasar = "Gabungan " + namaAman(judulPertama);
                File tujuan = berkasUnik(folder, dasar, ".mp3");
                Files.write(tujuan.toPath(), mp3);
                if (!tujuan.isFile() || tujuan.length() == 0)
                    throw new Exception("Berkas hasil gabungan tidak tertulis");
                final String pesan = "Berhasil digabung: PlaProjects/Gabung_Audio/"
                        + tujuan.getName();
                // Gabung tanpa bunyi selesai (persis lama).
                runOnUiThread(() -> Ui.toast(this, pesan));
            } catch (Throwable e) {
                String sebab = e instanceof OutOfMemoryError
                        ? "memori tidak cukup" : String.valueOf(e.getMessage());
                runOnUiThread(() -> Ui.toast(this, "Gabung gagal: " + sebab));
            }
        }).start();
    }

    static float[] gabungJeda(float[] a, float[] b, int fs) {
        int jeda = fs * 2 * 2;
        float[] out = new float[a.length + jeda + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length + jeda, b.length);
        return out;
    }

    static float[] crossfade(float[] a, float[] b, int fs) {
        int tumpang = Math.min(fs * 2 * 2, Math.min(a.length, b.length));
        tumpang -= tumpang % 2;
        float[] out = new float[a.length + b.length - tumpang];
        System.arraycopy(a, 0, out, 0, a.length - tumpang);
        for (int i = 0; i < tumpang; i++) {
            double t = (double) (i / 2) / Math.max(1, tumpang / 2);
            out[a.length - tumpang + i] = (float) (a[a.length - tumpang + i] * (1 - t)
                    + b[i] * t);
        }
        System.arraycopy(b, tumpang, out, a.length, b.length - tumpang);
        return out;
    }
}
