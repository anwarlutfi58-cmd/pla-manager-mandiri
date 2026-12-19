package com.pla.manajermandiri;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import com.pla.manajermandiri.mesin.MesinAliran;

/** Pratinjau Putar/Jeda REAL TIME editor audio, seperti Mastering
 * Audio: lagu langsung berbunyi blok demi blok lewat MesinAliran,
 * dan setiap kolom/centang yang diubah saat berbunyi berlaku pada
 * blok berikutnya. Tidak ada lagi render seluruh lagu tiap
 * ketikan (akar aplikasi keluar/terhenti dan suara tak berubah),
 * dan tidak ada centang contoh 60 detik. Ekspor tetap rantai
 * luring EditorAudioProses.proses(). */
abstract class EditorAudioPratinjau extends EditorAudioBerkas {
    void putarAtauJeda() {
        if (pcm == null || pcm.length < 2) {
            Ui.toast(this, "Pilih berkas dulu"); return;
        }
        if (memutar && !jeda) {
            jeda = true;
            AudioTrack t = trek;
            if (t != null) try { t.pause(); } catch (Exception ignored) {}
            perbaruiTombolPutar();
            return;
        }
        if (memutar && jeda) {
            // Parameter sudah selalu terkini; lanjut seketika.
            jeda = false;
            AudioTrack t = trek;
            if (t != null) try { t.play(); } catch (Exception ignored) {}
            perbaruiTombolPutar();
            return;
        }
        MesinAliran a = new MesinAliran(pcm, fs);
        a.aturParameter(buatParameter());
        a.mulaiDari(0);
        aliran = a;
        mulaiUtasPutar(++generasi);
    }

    /** Setiap perubahan kolom/centang: potret parameter baru
     * dipasang ke aliran yang sedang berbunyi, berlaku blok
     * berikutnya tanpa berhenti dan tanpa proses ulang. */
    void perbaruiParameterAliran() {
        MesinAliran a = aliran;
        if (a != null) a.aturParameter(buatParameter());
    }

    /** Potret nilai semua alat, konversi poin kolom ke fisik
     * persis rantai ekspor EditorAudioProses.proses(). */
    MesinAliran.Parameter buatParameter() {
        MesinAliran.Parameter p = new MesinAliran.Parameter();
        p.potongAktif = c("tab_potong") && n("potong_selesai") > 0;
        p.potongMulaiDetik = Math.max(0, n("potong_mulai"));
        p.potongSelesaiDetik = n("potong_selesai");
        p.declick = aktif("tab_fade", "declick_on");
        p.dengung = aktif("tab_fade", "dengung_on");
        p.desis = aktif("tab_fade", "desis_on");
        p.highpass = aktif("tab_fade", "highpass_on");
        p.watermark = c("watermark_on");
        p.hening = aktif("tab_fade", "hening_on");
        p.kompresorAktif = aktif("tab_dinamika", "kompresor_on");
        p.ambangDb = jepit(n("threshold"), 0, 100) * 0.6 - 60;
        p.rasio = 1 + jepit(n("ratio"), 0, 100) * 0.09;
        p.attackMs = jepit(jepit(n("attack"), 0, 100) * 2, 1, 200);
        p.releaseMs = jepit(jepit(n("release"), 0, 100) * 10, 50, 1000);
        p.multibandAktif = aktif("tab_dinamika", "multiband_on");
        p.intensitasMb = n("intensitas_mb");
        p.gateAktif = aktif("tab_dinamika", "gate_on");
        // Sama persis ekspor: nilai bukan normal berarti alat
        // aktif walau centang tab tertinggal mati, supaya yang
        // terdengar di pratinjau sama dengan hasil simpan.
        if (c("tab_nada") || nadaKecepatanBukanNormal()) {
            p.tempo = (poinKecepatan() + 50) / 100.0;
            p.nadaSemitone = (poinNada() - 50) / 10.0;
            p.penstabil = c("penstabil");
        }
        p.doubler = aktif("tab_vokal", "doubler_on");
        p.whisper = aktif("tab_vokal", "whisper_on");
        p.breath = aktif("tab_vokal", "breath_on");
        p.deesser = aktif("tab_vokal", "deesser_on");
        p.chorus = aktif("tab_vokal", "chorus_on");
        p.karaoke = aktif("tab_vokal", "karaoke_on");
        p.autotunePersen = aktif("tab_vokal", "autotune_on")
                ? jepit(n("autotune"), 0, 100) : 0;
        p.robot = aktif("tab_spesial", "robot_on");
        p.chipmunk = aktif("tab_spesial", "chipmunk_on");
        p.deep = aktif("tab_spesial", "deep_on");
        p.telepon = aktif("tab_spesial", "telepon_on");
        p.radio = aktif("tab_spesial", "radio_on");
        p.delapanD = aktif("tab_spesial", "delapan_d_on");
        p.tape = aktif("tab_spesial", "tape_on");
        p.vinyl = aktif("tab_spesial", "vinyl_on");
        p.volumeAktif = aktif("tab_eq", "volume_on");
        p.volumePersen = jepit(n("volume"), 0, 200);
        p.masteringPersen = aktif("tab_eq", "mastering_on")
                ? jepit(n("mastering"), 0, 100) : 0;
        p.eqAktif = aktif("tab_eq", "eq_on");
        for (int i = 0; i < 16; i++)
            p.eqDb[i] = jepit(n("eq" + i), 0, 30) - 15;
        p.limiterPersen = aktif("tab_eq", "limiter_on")
                ? jepit(n("limiter"), 0, 100) : 0;
        p.limiterPengaman = aktif("tab_eq", "limiter_pengaman");
        p.ruanganIdx = ruanganIdx;
        p.panningAktif = aktif("tab_stereo", "panning_on");
        p.panningPoin = jepit(n("panning"), 0, 200);
        p.lebarAktif = aktif("tab_stereo", "lebar_on");
        p.lebarPersen = jepit(n("lebar"), 0, 200);
        p.tukarKanal = aktif("tab_stereo", "tukar_kanal");
        p.enhancerAktif = aktif("tab_stereopro", "enhancer_on");
        p.enhancerPersen = jepit(n("enhancer"), 0, 100);
        p.widenerAktif = aktif("tab_stereopro", "widener_on");
        p.midPersen = jepit(n("mid"), 0, 100) * 2;
        p.sidePersen = jepit(n("side"), 0, 100) * 2;
        p.loudNorm = aktif("tab_loudness", "loud_norm");
        p.loudPeak = !p.loudNorm && aktif("tab_loudness", "loud_peak");
        p.loudAgc = aktif("tab_loudness", "loud_agc");
        p.ekoAktif = aktif("tab_eko", "eko_on");
        p.delayMs = n("delay");
        p.feedbackPersen = n("feedback");
        p.gemaAktif = aktif("tab_eko", "gema_on");
        p.ukuranRuangan = jepit(n("ukuran_ruangan"), 0, 100);
        p.kelembutanGema = jepit(n("kelembutan_gema"), 0, 100);
        p.tigaDAktif = c("tab_3d");
        p.rotasiHz = jepit(n("rotasi"), 0.10, 2.0);
        p.intensitas3d = jepit(n("intensitas_3d"), 0, 100);
        p.arahUpDown = arahUpDown;
        p.xoAktif = xoAktif;
        System.arraycopy(xoF, 0, p.xoF, 0, 4);
        System.arraycopy(xoV, 0, p.xoV, 0, 4);
        p.fadeAktif = aktif("tab_fade", "fade_on");
        p.fadeInDetik = jepit(n("fade_in"), 0, 10);
        p.fadeOutDetik = jepit(n("fade_out"), 0, 10);
        p.targetFs = c("tab_resample") ? TARGET_FS[targetFsIdx] : 0;
        p.sox = c("sox_on");
        return p;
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
                // Penyangga kecil: perubahan kolom cepat terdengar,
                // tidak tertahan setengah detik di AudioTrack.
                .setBufferSizeInBytes(Math.max(minBuf, 8192))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
    }

    void mulaiUtasPutar(final int gen) {
        memutar = true;
        jeda = false;
        runOnUiThread(this::perbaruiTombolPutar);
        new Thread(() -> {
            AudioTrack t = null;
            int lajuTrek = 0;
            float[] buf = new float[2048 * 2];
            try {
                while (gen == generasi && memutar) {
                    if (jeda) { Thread.sleep(60); continue; }
                    MesinAliran a = aliran;
                    if (a == null) break;
                    int laju = a.fsKeluaran();
                    if (t == null || laju != lajuTrek) {
                        // Target resample diganti saat berbunyi:
                        // trek dibuat ulang pada laju baru, aliran
                        // dan posisi lagu tidak mulai dari awal.
                        AudioTrack baru = buatTrek(laju);
                        baru.play();
                        if (t != null) {
                            try { t.stop(); } catch (Exception ignored) {}
                            try { t.release(); } catch (Exception ignored) {}
                        }
                        t = baru;
                        lajuTrek = laju;
                        trek = t;
                    }
                    int frame = a.isiBlok(buf, 2048);
                    if (frame <= 0) break;
                    int ditulis = 0;
                    while (ditulis < frame && gen == generasi && memutar) {
                        if (jeda) { Thread.sleep(60); continue; }
                        int n = t.write(buf, ditulis * 2,
                                (frame - ditulis) * 2,
                                AudioTrack.WRITE_BLOCKING);
                        if (n < 0) throw new Exception("AudioTrack " + n);
                        ditulis += n / 2;
                    }
                }
            } catch (Throwable e) {
                // Termasuk OutOfMemoryError: editor tetap terbuka,
                // tidak keluar/terhenti.
                if (gen == generasi)
                    runOnUiThread(() -> Ui.toast(this,
                            "Pratinjau berhenti: " + e.getMessage()));
            } finally {
                if (gen == generasi) {
                    memutar = false;
                    jeda = false;
                    runOnUiThread(this::perbaruiTombolPutar);
                }
                if (t != null) {
                    try { t.stop(); } catch (Exception ignored) {}
                    try { t.release(); } catch (Exception ignored) {}
                    if (trek == t) trek = null;
                }
            }
        }).start();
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
        MesinAliran a = aliran;
        return a != null ? a.posisiDetik() : 0;
    }
}
