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

import com.pla.manajermandiri.mesin.MesinDaftar;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Bagian PemutarService: daur hidup layanan dan tangani transport.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarService, bukan layar/kelas tersendiri. */
abstract class PemutarLayananInti extends PemutarLayananApi {
    // ===== Layanan =====

    public IBinder onBind(Intent i) { return null; }

    public void onCreate() {
        super.onCreate();
        instance = (PemutarService) this;
        buatKanal();
        utasPembaru = new HandlerThread("PlaNotifUpdater");
        utasPembaru.start();
        handlerPembaru = new Handler(utasPembaru.getLooper());
        sesiMedia = new MediaSession(this, "PlaMusicService");
        sesiMedia.setCallback(new MediaSession.Callback() {
            public void onPlay() { kirimTransport(CMD_LANJUT); }
            public void onPause() { jedaDenganSembunyiOtomatis(); }
            public void onSkipToNext() { kirimTransport(AKSI_BERIKUTNYA); }
            public void onSkipToPrevious() { kirimTransport(AKSI_SEBELUMNYA); }
            public void onSeekTo(long pos) { lompatKe((int) pos); }
            public void onStop() { berhentiDanLepas(); }
        });
        sesiMedia.setActive(true);
    }

    void buatKanal() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(KANAL) != null) return;
        NotificationChannel kanal = new NotificationChannel(
                KANAL, "Pemutar Musik", NotificationManager.IMPORTANCE_LOW);
        kanal.setDescription("Kontrol pemutar musik");
        kanal.setShowBadge(false);
        kanal.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(kanal);
    }

    public int onStartCommand(Intent intent, int flags, int id) {
        // Intent kosong = layanan lahir ulang sesudah proses
        // dimatikan sistem/penghemat baterai (START_STICKY):
        // pulihkan antrean+posisi tersimpan dan lanjut sendiri
        // bila saat mati sedang berbunyi.
        if (intent == null) {
            pulihkanSesudahMati();
            return START_STICKY;
        }
        String aksi = intent.getAction();
        if (aksi == null && intent != null) {
            // Jalan lama: extra "aksi".
            String lama = intent.getStringExtra("aksi");
            if (lama != null) { mulai(this, lama); return START_NOT_STICKY; }
        }
        if (CMD_PUTAR_DAFTAR.equals(aksi)) {
            ArrayList<String> daftar = intent.getStringArrayListExtra("extra_paths");
            synchronized (antrean) {
                antrean.clear();
                if (daftar != null) antrean.addAll(daftar);
            }
            posisi = intent.getIntExtra("extra_start_index", 0);
            posisiAwalTertunda = intent.getIntExtra("extra_start_position", 0);
            PemutarLayananAntreanSimpan.simpanKonteksAntrean(this, new ArrayList<>(antrean), posisi);
            hilangBeruntun = 0;
            putarPosisiKini();
        } else if (CMD_PERBARUI_ANTREAN.equals(aksi)) {
            ArrayList<String> daftar = intent.getStringArrayListExtra("extra_paths");
            int indeks = intent.getIntExtra("extra_start_index", 0);
            if (daftar != null && !daftar.isEmpty()
                    && indeks >= 0 && indeks < daftar.size()
                    && (berkasKini == null || daftar.get(indeks).equals(berkasKini))) {
                synchronized (antrean) {
                    antrean.clear();
                    antrean.addAll(daftar);
                }
                posisi = indeks;
                PemutarLayananAntreanSimpan.simpanKonteksAntrean(this, new ArrayList<>(antrean), posisi);
                PemutarLayananAntreanSimpan.simpanIndeks(this, posisi, antrean.size());
                siarkanKeadaan(berbunyi);
            }
            // Layanan latar depan harus menampilkan notifikasi.
            tampilkanNotifikasi(berbunyi);
        } else if (AKSI_TUTUP.equals(aksi)) {
            berhentiDanLepas();
            return START_NOT_STICKY;
        } else if (aksi != null) {
            kirimTransport(aksi);
        } else {
            pulihkanSesudahMati();
        }
        // STICKY: dimatikan sistem saat berbunyi = lahir ulang
        // dengan intent kosong, lalu pulihkanSesudahMati lanjut.
        // Berhenti atas perintah pengguna (stopSelf) tidak lahir lagi.
        return START_STICKY;
    }

    /**
     * Lahir ulang sesudah proses mati: antrean utuh + nomor lagu
     * + posisi ms dari simpanan, lalu putar lagi dari posisi itu.
     * Saat mati sedang jeda/berhenti: tidak memutar sendiri,
     * layanan berhenti lagi (antrean tetap bisa dipulihkan
     * perintah transport berikutnya).
     */
    void pulihkanSesudahMati() {
        if (berbunyi) { tampilkanNotifikasi(true); return; }
        if (!Ui.prefs(this).getBoolean("terakhir_berbunyi", false)) {
            stopSelf();
            return;
        }
        ditutupPengguna = false;
        pegangKunciBangun();
        // Notifikasi latar depan segera, judul lagu terakhir,
        // selagi antrean dibangun ulang di latar.
        if (berkasKini == null)
            judul = Ui.prefs(this).getString("terakhir_judul", "");
        tampilkanNotifikasi(true);
        final String path = Ui.prefs(this).getString("terakhir_path", "");
        final int posisiAwal = Ui.prefs(this)
                .getInt("terakhir_posisi_ms", 0);
        new Thread(() -> {
            HasilPulih pulih = null;
            try {
                if (path != null && !path.isEmpty())
                    pulih = PemutarLayananAntreanSimpan
                            .pulihkanAntrean(this, path);
            } catch (Exception ignored) {}
            HasilPulih hasil = pulih;
            handler.post(() -> {
                if (ditutupPengguna || berbunyi) return;
                if (hasil == null || hasil.antrean.isEmpty()) {
                    berhentiDanLepas();
                    return;
                }
                synchronized (antrean) {
                    antrean.clear();
                    antrean.addAll(hasil.antrean);
                }
                posisi = hasil.indeks;
                posisiAwalTertunda = posisiAwal;
                if (mintaFokusAudio()) {
                    putarPosisiKini();
                } else {
                    // Fokus ditahan telepon/aplikasi lain: tampil
                    // dijeda, lanjut sendiri saat fokus kembali.
                    berkasKini = antrean.get(posisi);
                    judul = new File(berkasKini).getName();
                    jedaFokusAktif = true;
                    tahanLatarDepan = true;
                    lepasKunciBangun();
                    perbaruiKeadaanSesi(false);
                    tampilkanNotifikasi(false);
                    siarkanKeadaan(false);
                }
            });
        }).start();
    }

    /**
     * Perintah transport dengan penyembuhan antrean: antrean kosong
     * (layanan/proses lahir ulang) dipulihkan dulu dari konteks
     * tersimpan di latar, baru perintah dijalankan.
     */
    void kirimTransport(String aksi) {
        if (!antrean.isEmpty()) { tanganiTransport(aksi); return; }
        // Antrean kosong = layanan baru lahir: notifikasi latar
        // depan segera (kewajiban startForegroundService), baru
        // antrean dipulihkan di latar.
        ditutupPengguna = false;
        if (berkasKini == null)
            judul = Ui.prefs(this).getString("terakhir_judul", "");
        tampilkanNotifikasi(berbunyi);
        new Thread(() -> {
            HasilPulih pulih = null;
            try {
                String path = berkasKini != null ? berkasKini
                        : Ui.prefs(this).getString("terakhir_path", "");
                if (path != null && !path.isEmpty())
                    pulih = PemutarLayananAntreanSimpan.pulihkanAntrean(this, path);
            } catch (Exception ignored) {}
            HasilPulih hasil = pulih;
            handler.post(() -> {
                if (antrean.isEmpty() && hasil != null) {
                    synchronized (antrean) {
                        antrean.clear();
                        antrean.addAll(hasil.antrean);
                    }
                    posisi = hasil.indeks;
                }
                tanganiTransport(aksi);
            });
        }).start();
    }

    void tanganiTransport(String aksi) {
        switch (aksi) {
            case CMD_LANJUT: lanjutDariJeda(); break;
            case AKSI_PUTAR_JEDA:
                if (berbunyi) jedaDenganSembunyiOtomatis();
                else lanjutDariJeda();
                break;
            case AKSI_BERIKUTNYA: berikutnya(); break;
            case AKSI_SEBELUMNYA: sebelumnya(); break;
            default: tampilkanNotifikasi(berbunyi); break;
        }
    }
}
