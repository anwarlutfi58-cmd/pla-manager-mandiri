package com.pla.manajermandiri;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Bagian pratinjau Putar/Jeda real time editor audio. */
abstract class EditorAudioPratinjau extends EditorAudioBerkas {
    // ================= pratinjau Putar/Jeda real time =================
    void putarAtauJeda() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        if (memutar && !jeda) {
            jeda = true;
            AudioTrack t = trek;
            if (t != null) try { t.pause(); } catch (Exception ignored) {}
            perbaruiTombolPutar();
            return;
        }
        if (memutar && jeda) {
            if (kotor) {
                Ui.toast(this, "Memproses pratinjau...");
                new Thread(() -> {
                    try {
                        Hasil h = prosesPratinjau();
                        terapkanHasilBaru(h);
                        kotor = false;
                        lanjutPutar();
                    } catch (Exception e) {
                        runOnUiThread(() -> Ui.toast(this,
                                "Pratinjau gagal: " + e.getMessage()));
                    }
                }).start();
            } else {
                lanjutPutar();
            }
            return;
        }
        Ui.toast(this, "Memproses pratinjau...");
        final int gen = ++generasi;
        new Thread(() -> {
            try {
                Hasil h = prosesPratinjau();
                if (gen != generasi) return;
                synchronized (kunciPutar) {
                    hasilPutar = h.pcm;
                    fsPutar = h.fs;
                    posisiFrame = 0;
                }
                kotor = false;
                mulaiUtasPutar(gen);
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Pratinjau gagal: " + e.getMessage()));
            }
        }).start();
    }

    void lanjutPutar() {
        jeda = false;
        AudioTrack t = trek;
        if (t != null) try { t.play(); } catch (Exception ignored) {}
        runOnUiThread(this::perbaruiTombolPutar);
    }

    void perbaruiTombolPutar() {
        if (tombolPutar != null)
            perbaruiLabel(tombolPutar, (memutar && !jeda) ? "Jeda" : "Putar");
    }

    AudioTrack buatTrek(int laju) {
        int minBuf = AudioTrack.getMinBufferSize(laju, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT);
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(laju)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(minBuf, laju * 4))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
    }

    void mulaiUtasPutar(final int gen) {
        memutar = true;
        jeda = false;
        runOnUiThread(this::perbaruiTombolPutar);
        new Thread(() -> {
            AudioTrack t = null;
            try {
                t = buatTrek(fsPutar);
                trek = t;
                t.play();
                int blokFrame = 2048;
                while (gen == generasi && memutar) {
                    if (jeda) { Thread.sleep(60); continue; }
                    float[] buf;
                    int pos, total;
                    synchronized (kunciPutar) {
                        buf = hasilPutar;
                        pos = posisiFrame;
                        total = buf == null ? 0 : buf.length / 2;
                    }
                    if (buf == null || pos >= total) break;
                    int ambil = Math.min(blokFrame, total - pos);
                    // Trek bisa diganti saat laju sampel berubah di tengah jalan.
                    AudioTrack kini = trek;
                    if (kini != t) { t = kini; if (t == null) break; }
                    int ditulis;
                    try {
                        ditulis = t.write(buf, pos * 2, ambil * 2,
                                AudioTrack.WRITE_BLOCKING);
                    } catch (Exception e) {
                        if (trek != t) continue;   // trek diganti, lanjut trek baru
                        break;
                    }
                    if (ditulis < 0) {
                        if (trek != t) continue;
                        break;
                    }
                    synchronized (kunciPutar) {
                        // Hanya majukan bila hasil belum diganti di tengah blok.
                        if (hasilPutar == buf) posisiFrame = pos + ditulis / 2;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (gen == generasi) {
                    memutar = false;
                    jeda = false;
                    posisiFrame = 0;
                    kotor = true;
                    runOnUiThread(this::perbaruiTombolPutar);
                }
                AudioTrack t2 = gen == generasi ? trek : null;
                if (t2 != null) {
                    try { t2.stop(); } catch (Exception ignored) {}
                    try { t2.release(); } catch (Exception ignored) {}
                    if (trek == t2) trek = null;
                }
            }
        }).start();
    }

    /** Hasil proses baru saat alat diubah: posisi dijaga sebanding. */
    void terapkanHasilBaru(Hasil h) {
        synchronized (kunciPutar) {
            float[] lama = hasilPutar;
            int totalLama = lama == null ? 0 : lama.length / 2;
            int totalBaru = h.pcm.length / 2;
            if (totalLama > 0 && totalBaru > 0)
                posisiFrame = (int) ((long) posisiFrame * totalBaru / totalLama);
            else
                posisiFrame = 0;
            hasilPutar = h.pcm;
            if (h.fs != fsPutar) {
                fsPutar = h.fs;
                AudioTrack lama2 = trek;
                AudioTrack baru = buatTrek(fsPutar);
                trek = baru;
                if (memutar && !jeda) baru.play();
                if (lama2 != null) {
                    try { lama2.stop(); } catch (Exception ignored) {}
                    try { lama2.release(); } catch (Exception ignored) {}
                }
            }
        }
    }

    void hentikanPutar() {
        generasi++;
        memutar = false;
        jeda = false;
        AudioTrack t = trek;
        trek = null;
        if (t != null) {
            try { t.stop(); } catch (Exception ignored) {}
            try { t.release(); } catch (Exception ignored) {}
        }
        runOnUiThread(this::perbaruiTombolPutar);
    }

    double posisiDetik() {
        return fsPutar > 0 ? (double) posisiFrame / fsPutar : 0;
    }
}
