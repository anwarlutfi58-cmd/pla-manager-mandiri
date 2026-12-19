package com.pla.manajermandiri;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;

import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinDaftar;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Bagian PemutarService: putar posisi kini, keluaran, selesai, jeda, berikut/sebelumnya dan berhenti.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarService, bukan layar/kelas tersendiri. */
abstract class PemutarLayananPutar extends PemutarLayananInti {
    void putarPosisiKini() {
        putarPosisiKini(null, false);
    }

    /**
     * sumberCadangan: berkas WAV hasil dekode sendiri untuk format
     * yang ditolak MediaPlayer (AIFF/AU/CAF/VOC/W64, AC-3/DTS
     * tanpa dekoder HP, dsb). Judul/antrean tetap berkas aslinya,
     * jadi menu, notifikasi, dan berikutnya/sebelumnya tidak berubah.
     */
    void putarPosisiKini(File sumberCadangan, boolean cadangan) {
        final int generasi = cadangan ? generasiPutar : ++generasiPutar;
        if (antrean.isEmpty() || posisi < 0 || posisi >= antrean.size()) {
            berhentiDanLepas();
            return;
        }
        ditutupPengguna = false;
        jedaFokusAktif = false;
        tahanLatarDepan = false;
        // CPU bangun + fokus audio sebelum menyiapkan lagu, supaya
        // pergantian lagu di layar mati tidak tertunda tidur CPU.
        pegangKunciBangun();
        mintaFokusAudio();
        File berkas = new File(antrean.get(posisi));
        if (!berkas.exists()) {
            if (++hilangBeruntun >= antrean.size()) { berhentiDanLepas(); return; }
            berikutnya();
            return;
        }
        hilangBeruntun = 0;
        handler.removeCallbacks(sembunyiOtomatis);
        try {
            if (player != null) { try { player.release(); } catch (Exception ignored) {} }
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setDataSource((cadangan && sumberCadangan != null
                    ? sumberCadangan : berkas).getAbsolutePath());
            player.setOnCompletionListener(mp -> handler.post(this::laguSelesai));
            player.prepare();
            terapkanKeluaranSendiri();
            player.start();
            // Sesi audio baru tiap lagu: global menyala = mesin
            // global mengikuti sesi ini (atau sesi campuran 0);
            // global mati = tempelan global dilepas dan pemutar
            // memakai efek sesi bawaannya sendiri (persis
            // PlaMediaPlayer.attach lama).
            try {
                EqualizerActivity.pastikanGlobalUntukPemutar(
                        this, player.getAudioSessionId());
            } catch (Exception ignored) {}
        } catch (Exception e) {
            if (!cadangan) {
                // MediaPlayer menolak formatnya: dekode sendiri di
                // latar lalu putar cache WAV-nya, menu tetap sama.
                cobaCadanganDekode(berkas, generasi, e);
                return;
            }
            berbunyi = false;
            lepasKunciBangun();
            lepasFokusAudio();
            tandaiBerbunyi(false);
            Ui.toast(this, "Gagal memutar: " + e.getMessage());
            tampilkanNotifikasi(false);
            return;
        }
        berbunyi = true;
        tandaiBerbunyi(true);
        berkasKini = berkas.getAbsolutePath();
        judul = berkas.getName();
        posisiTersimpanTerakhir = 0;
        try {
            SharedPreferences.Editor e = Ui.prefs(this).edit();
            e.putString("terakhir_path", berkasKini);
            e.putString("terakhir_judul", judul);
            e.putInt("terakhir_posisi_ms", 0);
            e.apply();
        } catch (Exception ignored) {}
        PemutarLayananAntreanSimpan.simpanIndeks(this, posisi, antrean.size());
        if (posisiAwalTertunda > 0) {
            try { player.seekTo(posisiAwalTertunda); } catch (Exception ignored) {}
            posisiTersimpanTerakhir = posisiAwalTertunda;
            try {
                Ui.prefs(this).edit()
                        .putInt("terakhir_posisi_ms", posisiAwalTertunda).apply();
            } catch (Exception ignored) {}
            posisiAwalTertunda = 0;
        }
        perbaruiKeadaanSesi(true);
        perbaruiMetadataSesi();
        tampilkanNotifikasi(true);
        siarkanKeadaan(true);
        mulaiPembaru();
    }

    void cobaCadanganDekode(File berkas, int generasi, Exception sebab) {
        final int posisiSaat = posisi;
        tahanLatarDepan = true;
        tampilkanNotifikasi(berbunyi);
        new Thread(() -> {
            char[] sandi = kataSandiTta;
            kataSandiTta = null;
            try {
                DekoderAudio.Hasil h = DekoderAudio.dekode(berkas,
                        sandi);
                File cache = new File(getCacheDir(),
                        "pemutar-cadangan.wav");
                Files.write(cache.toPath(),
                        MesinBerkas.tulisWav(h.pcm, h.fs, 16));
                handler.post(() -> {
                    if (generasi != generasiPutar || ditutupPengguna)
                        return;
                    if (posisi != posisiSaat || antrean.isEmpty()
                            || posisi >= antrean.size()
                            || !antrean.get(posisi).equals(
                                    berkas.getAbsolutePath()))
                        return;
                    putarPosisiKini(cache, true);
                });
            } catch (com.pla.manajermandiri.mesin.MesinDekodeOpsi
                    .PerluKataSandiException e) {
                handler.post(() -> {
                    if (generasi != generasiPutar) return;
                    berbunyi = false;
                    tahanLatarDepan = false;
                    lepasKunciBangun();
                    lepasFokusAudio();
                    tandaiBerbunyi(false);
                    tampilkanNotifikasi(false);
                    Intent i = new Intent(this,
                            PemutarActivity.class);
                    i.putExtra("minta_sandi_tta",
                            berkas.getAbsolutePath());
                    i.putExtra("pesan_sandi_tta", e.getMessage());
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(i);
                });
            } catch (Exception e) {
                handler.post(() -> {
                    if (generasi != generasiPutar) return;
                    berbunyi = false;
                    tahanLatarDepan = false;
                    lepasKunciBangun();
                    lepasFokusAudio();
                    tandaiBerbunyi(false);
                    Ui.toast(this, "Gagal memutar: " + e.getMessage());
                    tampilkanNotifikasi(false);
                });
            } finally {
                if (sandi != null)
                    java.util.Arrays.fill(sandi, '\0');
            }
        }).start();
    }

    /**
     * Keluaran pemutar aplikasi ini sendiri dari Pemisah Suara
     * (prefs "pemisah_keluaran_sendiri": sistem/speaker/bluetooth),
     * diterapkan tiap lagu mulai/berganti dan tiap lanjut dari jeda,
     * karena MediaPlayer dibuat baru tiap lagu.
     */
    void terapkanKeluaranSendiri() {
        if (Build.VERSION.SDK_INT < 28 || player == null) return;
        try {
            String nilai = Ui.prefs(this)
                    .getString("pemisah_keluaran_sendiri", "sistem");
            if (nilai == null || nilai.equals("sistem")) {
                player.setPreferredDevice(null);
                return;
            }
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            AudioDeviceInfo tujuan = null;
            if (am != null)
                for (AudioDeviceInfo d
                        : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                    int t = d.getType();
                    if (nilai.equals("speaker")
                            && t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) tujuan = d;
                    if (nilai.equals("bluetooth")
                            && (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                            || t == AudioDeviceInfo.TYPE_BLE_HEADSET
                            || t == AudioDeviceInfo.TYPE_HEARING_AID)) tujuan = d;
                }
            player.setPreferredDevice(tujuan);
        } catch (Exception ignored) { }
    }

    void laguSelesai() {
        perbaruiKeadaanSesi(false);
        siarkanKeadaan(false);
        int mode = Ui.prefs(this).getInt("ulangi", 0);
        boolean acak = Ui.prefs(this).getBoolean("acak", false);
        int berikut = MesinDaftar.keputusanSelesai(
                antrean.size(), posisi, mode, acak, new Random());
        if (berikut < 0) {
            // Akhir antrean sungguhan (ulangi mati, bukan acak).
            jedaDenganSembunyiOtomatis();
            return;
        }
        posisi = berikut;
        putarPosisiKini();
    }

    void lanjutDariJeda() {
        if (berbunyi) { tampilkanNotifikasi(true); return; }
        jedaFokusAktif = false;
        tahanLatarDepan = false;
        pegangKunciBangun();
        mintaFokusAudio();
        handler.removeCallbacks(sembunyiOtomatis);
        if (!terpasang() && !antrean.isEmpty()) {
            posisiAwalTertunda = Ui.prefs(this).getInt("terakhir_posisi_ms", 0);
            putarPosisiKini();
            return;
        }
        terapkanKeluaranSendiri();
        try { if (player != null) player.start(); } catch (Exception ignored) {}
        try {
            if (player != null)
                EqualizerActivity.pastikanGlobalUntukPemutar(
                        this, player.getAudioSessionId());
        } catch (Exception ignored) {}
        berbunyi = player != null;
        tandaiBerbunyi(berbunyi);
        if (!berbunyi) { lepasKunciBangun(); lepasFokusAudio(); }
        perbaruiKeadaanSesi(berbunyi);
        tampilkanNotifikasi(berbunyi);
        siarkanKeadaan(berbunyi);
        if (berbunyi) mulaiPembaru();
    }

    void jedaDenganSembunyiOtomatis() {
        berhentiPembaru();
        try {
            int pos = posisiMs();
            posisiTersimpanTerakhir = pos;
            Ui.prefs(this).edit().putInt("terakhir_posisi_ms", pos).apply();
        } catch (Exception ignored) {}
        try { if (player != null && player.isPlaying()) player.pause(); }
        catch (Exception ignored) {}
        berbunyi = false;
        jedaFokusAktif = false;
        tahanLatarDepan = false;
        lepasKunciBangun();
        lepasFokusAudio();
        tandaiBerbunyi(false);
        perbaruiKeadaanSesi(false);
        tampilkanNotifikasi(false);
        siarkanKeadaan(false);
        handler.removeCallbacks(sembunyiOtomatis);
        handler.postDelayed(sembunyiOtomatis, 8000L);
    }

    /**
     * Jeda karena fokus audio diambil sementara (telepon/aplikasi
     * lain): lagu berhenti, tetapi layanan tetap latar depan dan
     * notifikasi tetap tampil, fokus tidak dilepas supaya saat
     * fokus kembali lagu lanjut sendiri dari posisi yang sama.
     * terakhir_berbunyi tetap true: proses dimatikan saat jeda
     * fokus pun pulih dan lanjut.
     */
    void jedaKarenaFokus() {
        berhentiPembaru();
        try {
            int pos = posisiMs();
            posisiTersimpanTerakhir = pos;
            Ui.prefs(this).edit().putInt("terakhir_posisi_ms", pos).apply();
        } catch (Exception ignored) {}
        try { if (player != null && player.isPlaying()) player.pause(); }
        catch (Exception ignored) {}
        berbunyi = false;
        jedaFokusAktif = true;
        tahanLatarDepan = true;
        lepasKunciBangun();
        perbaruiKeadaanSesi(false);
        tampilkanNotifikasi(false);
        siarkanKeadaan(false);
    }

    void berikutnya() {
        if (antrean.isEmpty()) return;
        boolean acak = Ui.prefs(this).getBoolean("acak", false);
        posisi = MesinDaftar.indeksBerikutnya(antrean.size(), posisi, acak, new Random());
        putarPosisiKini();
    }

    void sebelumnya() {
        if (antrean.isEmpty()) return;
        boolean acak = Ui.prefs(this).getBoolean("acak", false);
        posisi = MesinDaftar.indeksSebelumnya(antrean.size(), posisi, acak, new Random());
        putarPosisiKini();
    }

    void berhentiDanLepas() {
        // Stop/Tutup persis lama: berhenti, notifikasi hilang,
        // sesi nonaktif, layanan berhenti. Bendera ditutup mencegah
        // pembaru yang sedang jalan memposting notifikasi lagi.
        ditutupPengguna = true;
        jedaFokusAktif = false;
        tahanLatarDepan = false;
        lepasKunciBangun();
        lepasFokusAudio();
        tandaiBerbunyi(false);
        generasiPutar++;
        berhentiPembaru();
        handler.removeCallbacks(sembunyiOtomatis);
        try { Ui.prefs(this).edit().putInt("terakhir_posisi_ms", 0).apply(); }
        catch (Exception ignored) {}
        posisiTersimpanTerakhir = 0;
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
        berbunyi = false;
        berkasKini = null;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID_NOTIF);
        judulMetadataTerakhir = null;
        durasiMetadataTerakhir = -1;
        if (sesiMedia != null) sesiMedia.setActive(false);
        siarkanKeadaan(false);
        try { stopForeground(true); } catch (Exception ignored) {}
        stopSelf();
    }

    void mulaiPembaru() {
        if (handlerPembaru == null) return;
        handlerPembaru.removeCallbacks(pembaruNotif);
        handlerPembaru.postDelayed(pembaruNotif, 1000);
    }

    void berhentiPembaru() {
        if (handlerPembaru != null) handlerPembaru.removeCallbacks(pembaruNotif);
    }
}
