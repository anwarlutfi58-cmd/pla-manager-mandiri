package com.pla.manajermandiri;

import com.pla.manajermandiri.mesin.MesinSumberPcm;
import java.io.File;
import java.util.Random;

/** Bagian EditorVideoActivity: audio ekspor BERTAHAP hemat
 * memori dan SFX sintesis. Trek audio didekode mengalir ke
 * berkas mentah, diubah (trim/kecepatan/balik/boomerang/
 * freeze/volume/SFX) blok demi blok ke berkas mentah hasil,
 * lalu dienkode M4A mengalir. Video berapa pun panjangnya
 * tidak ditampung utuh di RAM, tanpa batas buatan durasi. */
abstract class EditorVideoAudioSfx extends EditorVideoEnkode {

    static final class AudioMentah {
        MesinSumberPcm.BerkasMentah berkas;
        int fs = 44100;
        String catatan;
        boolean ada;
    }

    AudioMentah buatAudioMentah(double durasiKeluarDetik, boolean lengkap,
                                Setelan s) {
        AudioMentah hasil = new AudioMentah();
        boolean slideshow = lengkap && pakaiSlideshow
                && !gambarSlideshow.isEmpty();
        MesinSumberPcm.BerkasMentah sumberMentah = null;
        try {
            if (lengkap && muteAktif && !(lengkap && sfxIdx > 0)) {
                hasil.ada = false;
                return hasil;
            }
            long frameSumber = 0;
            if (slideshow && audioLatar != null) {
                sumberMentah = new MesinSumberPcm.BerkasMentah(
                        new File(getCacheDir(), "video-audio-sumber.raw"));
                DekoderAudio.InfoMentah info =
                        DekoderAudio.dekodeKeMentah(audioLatar, sumberMentah);
                hasil.fs = info.fs;
                frameSumber = sumberMentah.totalFrame();
            } else if (!slideshow && sumber != null
                    && !(lengkap && muteAktif)) {
                sumberMentah = new MesinSumberPcm.BerkasMentah(
                        new File(getCacheDir(), "video-audio-sumber.raw"));
                try {
                    DekoderAudio.InfoMentah info = DekoderAudio
                            .dekodeKeMentah(sumber, sumberMentah);
                    hasil.fs = info.fs;
                } catch (Exception gagalBawaan) {
                    DekoderAudio.Hasil h = VideoCadangan.dekodeAudio(
                            sumber, VideoCadangan.info(sumber));
                    hasil.fs = h.fs;
                    sumberMentah.mulaiTulis();
                    int pos = 0;
                    while (pos < h.pcm.length / 2) {
                        int n = Math.min(8192, h.pcm.length / 2 - pos);
                        float[] buf = new float[n * 2];
                        System.arraycopy(h.pcm, pos * 2, buf, 0, n * 2);
                        sumberMentah.tulis(buf, n);
                        pos += n;
                    }
                    sumberMentah.selesaiTulis();
                }
                frameSumber = sumberMentah.totalFrame();
            }
            // Rentang dan pemetaan posisi keluaran -> sumber.
            long mulai = 0, akhir = frameSumber;
            double kecepatan = 1.0;
            long frameKeluar;
            if (slideshow) {
                frameKeluar = Math.max(0,
                        Math.round(durasiKeluarDetik * hasil.fs));
            } else if (lengkap && sumberMentah != null) {
                mulai = (long) Math.min(frameSumber,
                        trimMulaiDetik * hasil.fs);
                akhir = trimSelesaiDetik > 0
                        ? (long) Math.min(frameSumber,
                                trimSelesaiDetik * hasil.fs)
                        : frameSumber;
                if (akhir < mulai) akhir = mulai;
                kecepatan = kecepatanEfektif(s, true);
                frameKeluar = Math.max(0,
                        Math.round((akhir - mulai) / kecepatan));
                if (efekIdx == 16) frameKeluar *= 2;      // boomerang
                if (efekIdx == 17) frameKeluar += hasil.fs; // freeze 1 dtk
            } else {
                frameKeluar = frameSumber;
            }
            long frameSfx = lengkap && sfxIdx > 0
                    ? Math.round(durasiKeluarDetik * hasil.fs) : 0;
            long frameTotal = Math.max(frameKeluar, frameSfx);
            if (frameTotal == 0) { hasil.ada = false; return hasil; }

            MesinSumberPcm.BerkasMentah keluar =
                    new MesinSumberPcm.BerkasMentah(
                            new File(getCacheDir(), "video-audio-hasil.raw"));
            keluar.mulaiTulis();
            SfxAliran sfxKiri = frameSfx > 0
                    ? new SfxAliran(sfxIdx, hasil.fs, 12345) : null;
            boolean sfxSama = sfxIdx != 2 && sfxIdx != 3 && sfxIdx != 10;
            SfxAliran sfxKanan = frameSfx > 0 && !sfxSama
                    ? new SfxAliran(sfxIdx, hasil.fs, 67890) : null;
            double volume = lengkap ? s.volume / 100.0 : 1.0;
            float[] buf = new float[8192 * 2];
            long posKeluar = 0;
            while (posKeluar < frameTotal) {
                int n = (int) Math.min(8192, frameTotal - posKeluar);
                for (int i = 0; i < n; i++) {
                    long idx = posKeluar + i;
                    double l = 0, r = 0;
                    if (sumberMentah != null && frameSumber > 0
                            && idx < frameKeluar) {
                        double posisi;
                        if (slideshow) {
                            posisi = idx % frameSumber;
                        } else if (lengkap) {
                            long idxDasar = idx;
                            boolean mundur = balikAktif;
                            long frameDasar = efekIdx == 16
                                    ? frameKeluar / 2 : frameKeluar;
                            if (efekIdx == 16 && idx >= frameDasar) {
                                idxDasar = idx - frameDasar;
                                mundur = !balikAktif;
                            }
                            if (efekIdx == 17
                                    && idx >= frameKeluar - hasil.fs) {
                                posisi = -1; // hening freeze
                            } else {
                                posisi = mundur
                                        ? akhir - 1 - idxDasar * kecepatan
                                        : mulai + idxDasar * kecepatan;
                            }
                        } else {
                            posisi = idx;
                        }
                        if (posisi >= 0) {
                            long j = Math.max(0, Math.min(
                                    frameSumber - 1, (long) posisi));
                            long j2 = Math.min(frameSumber - 1, j + 1);
                            double frac = posisi - Math.floor(posisi);
                            l = sumberMentah.sampel(j * 2) * (1 - frac)
                                    + sumberMentah.sampel(j2 * 2) * frac;
                            r = sumberMentah.sampel(j * 2 + 1) * (1 - frac)
                                    + sumberMentah.sampel(j2 * 2 + 1) * frac;
                        }
                    }
                    if (lengkap && volume != 1.0) {
                        l = jepit(l * volume, -1, 1);
                        r = jepit(r * volume, -1, 1);
                    }
                    if (sfxKiri != null && idx < frameSfx) {
                        float sl = sfxKiri.berikut();
                        float sr = sfxKanan != null
                                ? sfxKanan.berikut() : sl;
                        l = jepit(l + sl, -1, 1);
                        r = jepit(r + sr, -1, 1);
                    }
                    buf[i * 2] = (float) l;
                    buf[i * 2 + 1] = (float) r;
                }
                keluar.tulis(buf, n);
                posKeluar += n;
            }
            keluar.selesaiTulis();
            hasil.berkas = keluar;
            hasil.ada = keluar.totalFrame() > 0;
            return hasil;
        } catch (Exception e) {
            hasil.catatan = "Audio sumber tidak terbaca, hasil tanpa suara";
            hasil.ada = false;
            return hasil;
        } finally {
            if (sumberMentah != null) {
                sumberMentah.tutup();
                if (sumberMentah.berkas().exists()
                        && !sumberMentah.berkas().delete())
                    sumberMentah.berkas().deleteOnExit();
            }
        }
    }

    /** Generator SFX mono bertahap (keadaan antar sampel dijaga,
     *  sama persis sintesis lama). */
    static final class SfxAliran {
        private final int idx, fs;
        private final Random acak;
        private double rendah = 0, rendah2 = 0, fase = 0;
        private long i = 0;

        SfxAliran(int idx, int fs, long benih) {
            this.idx = idx; this.fs = fs;
            this.acak = new Random(benih);
        }

        float berikut() {
            double t = i / (double) fs;
            i++;
            double derau = acak.nextDouble() * 2 - 1;
            double v = 0;
            switch (idx) {
                case 1: {
                    double dalam = t % 0.45;
                    rendah += 0.45 * (derau - rendah);
                    v = (derau - rendah) * Math.exp(-dalam * 22) * 0.7;
                    break;
                }
                case 2:
                    rendah += 0.22 * (derau - rendah);
                    v = rendah * 0.55;
                    break;
                case 3:
                    rendah += 0.03 * (derau - rendah);
                    rendah2 += 0.03 * (rendah - rendah2);
                    v = rendah2 * (2.2 + 1.6 * Math.sin(2 * Math.PI * 0.13 * t));
                    break;
                case 5: {
                    double dalam = t % 7.0;
                    rendah += 0.012 * (derau - rendah);
                    v = rendah * 6.0 * Math.exp(-dalam * 1.1)
                            + derau * 0.25 * Math.exp(-dalam * 9);
                    break;
                }
                case 6:
                    rendah += 0.35 * (derau - rendah);
                    rendah2 += 0.05 * (derau - rendah2);
                    v = (rendah - rendah2)
                            * (0.55 + 0.45 * Math.sin(2 * Math.PI * 4.7 * t)) * 0.8;
                    break;
                case 7: {
                    double sapu = Math.abs((t % 1.2) / 1.2 * 2 - 1);
                    double frek = 700 + 700 * (1 - sapu);
                    fase += 2 * Math.PI * frek / fs;
                    v = Math.sin(fase) * 0.22;
                    break;
                }
                case 4: {
                    double dalam = t % 1.0;
                    double denyut = Math.exp(-dalam * 18)
                            + 0.7 * Math.exp(-Math.abs(dalam - 0.22) * 22);
                    v = Math.sin(2 * Math.PI * 55 * t) * denyut * 0.55;
                    break;
                }
                case 8: {
                    double dalam = t % 1.5;
                    double klik = Math.exp(-dalam * 160)
                            + Math.exp(-Math.abs(dalam - 0.12) * 160);
                    v = derau * klik * 0.5;
                    break;
                }
                case 9: {
                    double dalam = t % 0.8;
                    double frek = 900 * Math.exp(-dalam * 14) + 180;
                    fase += 2 * Math.PI * frek / fs;
                    v = Math.sin(fase) * Math.exp(-dalam * 10) * 0.45;
                    break;
                }
                case 10: {
                    double sapu = 0.5 + 0.5 * Math.sin(2 * Math.PI * 0.35 * t);
                    rendah += (0.02 + sapu * 0.35) * (derau - rendah);
                    rendah2 += 0.02 * (derau - rendah2);
                    v = (rendah - rendah2) * 1.1;
                    break;
                }
                case 11:
                    v = (t % 0.3) < 0.15
                            ? Math.sin(2 * Math.PI * 880 * t) * 0.25 : 0;
                    break;
                default: v = 0;
            }
            return (float) jepit(v, -0.9, 0.9);
        }
    }
}
