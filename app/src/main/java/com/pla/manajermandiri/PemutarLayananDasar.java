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
import android.media.AudioFocusRequest;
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
import android.os.PowerManager;

import com.pla.manajermandiri.mesin.MesinDaftar;
import com.pla.manajermandiri.mesin.MesinFormatAudio;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Bagian dasar PemutarService: field/keadaan layanan pemutar, perintah, pembaru notifikasi dan HasilPulih.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class PemutarLayananDasar extends Service {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void putarPosisiKini();
    abstract void lanjutDariJeda();
    abstract void jedaDenganSembunyiOtomatis();
    abstract void jedaKarenaFokus();
    abstract void berikutnya();
    abstract void sebelumnya();
    abstract void berhentiDanLepas();
    abstract void tampilkanNotifikasi(boolean sedangPutar);
    abstract void perbaruiKeadaanSesi(boolean sedangPutar);
    abstract void perbaruiMetadataSesi();
    abstract void siarkanKeadaan(boolean sedangPutar);

    public static final List<String> antrean = new ArrayList<>();

    public static int posisi = 0;

    public static String judul = "";

    public static boolean berbunyi = false;

    static MediaPlayer player;

    static String berkasKini = null;

    static PemutarService instance;

    public static final String AKSI_KEADAAN = "com.pla.manajermandiri.PLAYER_STATE_CHANGED";

    public static final String AKSI_SELESAI = "com.pla.manajermandiri.PLAYER_FINISHED";

    static final String KANAL = "pla_player_channel";

    static final int ID_NOTIF = 1001;

    static final String CMD_PUTAR_DAFTAR = "cmd_play_list";

    static final String CMD_PERBARUI_ANTREAN = "cmd_update_queue";

    static final String CMD_LANJUT = "cmd_resume";

    static final String AKSI_SEBELUMNYA = "com.pla.manajermandiri.NOTIF_PREV";

    static final String AKSI_PUTAR_JEDA = "com.pla.manajermandiri.NOTIF_PLAY_PAUSE";

    static final String AKSI_BERIKUTNYA = "com.pla.manajermandiri.NOTIF_NEXT";

    static final String AKSI_TUTUP = "com.pla.manajermandiri.NOTIF_CLOSE";

    // Antrean pemutar: semua format yang bisa diputar (MesinFormatAudio).
    static final Set<String> EKSTENSI_AUDIO = MesinFormatAudio.BISA_PUTAR;

    MediaSession sesiMedia;

    final Handler handler = new Handler(Looper.getMainLooper());

    HandlerThread utasPembaru;

    Handler handlerPembaru;

    int posisiAwalTertunda = 0;

    int posisiTersimpanTerakhir = -1;

    String judulMetadataTerakhir = null;

    int durasiMetadataTerakhir = -1;

    int hilangBeruntun = 0;

    /** Generasi putar: membatalkan dekode cadangan yang basi. */
    int generasiPutar = 0;

    /** Kata sandi TTA dari dialog pemutar; dipakai sekali. */
    static volatile char[] kataSandiTta;

    /** Sudah ditutup lewat Stop/Tutup: pembaru tidak boleh memposting ulang. */
    volatile boolean ditutupPengguna = false;

    // ===== Latar belakang kuat: kunci bangun + fokus audio =====
    // Tanpa kunci bangun CPU boleh tidur saat layar mati: lagu
    // tetap berbunyi dari perangkat audio, tetapi panggilan
    // selesai + menyiapkan lagu berikutnya tertunda sampai HP
    // bangun, jadi lagu selesai tidak lanjut. Kunci parsial hanya
    // dipegang selama berbunyi/dekode cadangan, dilepas jeda/
    // berhenti/akhir antrean supaya tidak boros baterai.
    PowerManager.WakeLock kunciBangun;

    void pegangKunciBangun() {
        try {
            if (kunciBangun == null) {
                PowerManager pm = (PowerManager)
                        getSystemService(POWER_SERVICE);
                if (pm == null) return;
                kunciBangun = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "pla:PemutarMusik");
                kunciBangun.setReferenceCounted(false);
            }
            if (!kunciBangun.isHeld()) kunciBangun.acquire();
        } catch (Exception ignored) {}
    }

    void lepasKunciBangun() {
        try {
            if (kunciBangun != null && kunciBangun.isHeld())
                kunciBangun.release();
        } catch (Exception ignored) {}
    }

    /** Sedang jeda karena fokus audio diambil aplikasi lain/telepon. */
    volatile boolean jedaFokusAktif = false;

    /** Jangan lepas latar depan walau jeda (jeda fokus/dekode cadangan). */
    volatile boolean tahanLatarDepan = false;

    AudioFocusRequest permintaanFokus;

    final AudioManager.OnAudioFocusChangeListener pendengarFokus =
            perubahan -> handler.post(() -> {
                if (perubahan == AudioManager.AUDIOFOCUS_GAIN) {
                    if (jedaFokusAktif && !ditutupPengguna) {
                        jedaFokusAktif = false;
                        tahanLatarDepan = false;
                        lanjutDariJeda();
                    }
                } else if (perubahan
                        == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    if (berbunyi) jedaKarenaFokus();
                } else if (perubahan == AudioManager.AUDIOFOCUS_LOSS) {
                    if (berbunyi || jedaFokusAktif) {
                        jedaFokusAktif = false;
                        tahanLatarDepan = false;
                        jedaDenganSembunyiOtomatis();
                    }
                }
                // LOSS_TRANSIENT_CAN_DUCK: sistem mengecilkan
                // suara sendiri, lagu tetap jalan.
            });

    /** Minta fokus audio; true bila diberikan. */
    boolean mintaFokusAudio() {
        try {
            AudioManager am = (AudioManager)
                    getSystemService(AUDIO_SERVICE);
            if (am == null) return false;
            if (Build.VERSION.SDK_INT >= 26) {
                if (permintaanFokus == null)
                    permintaanFokus = new AudioFocusRequest.Builder(
                            AudioManager.AUDIOFOCUS_GAIN)
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(
                                            AudioAttributes.CONTENT_TYPE_MUSIC)
                                    .build())
                            .setOnAudioFocusChangeListener(
                                    pendengarFokus, handler)
                            .setWillPauseWhenDucked(false)
                            .build();
                return am.requestAudioFocus(permintaanFokus)
                        == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            }
            return am.requestAudioFocus(pendengarFokus,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN)
                    == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } catch (Exception e) { return false; }
    }

    void lepasFokusAudio() {
        try {
            AudioManager am = (AudioManager)
                    getSystemService(AUDIO_SERVICE);
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= 26 && permintaanFokus != null)
                am.abandonAudioFocusRequest(permintaanFokus);
            else
                am.abandonAudioFocus(pendengarFokus);
        } catch (Exception ignored) {}
    }

    /**
     * Catat sedang berbunyi ke prefs: proses dimatikan sistem saat
     * berbunyi = layanan lahir ulang (START_STICKY) memulihkan
     * antrean+posisi lalu lanjut; jeda/berhenti/akhir = tidak
     * memutar sendiri.
     */
    void tandaiBerbunyi(boolean nilai) {
        try {
            Ui.prefs(this).edit()
                    .putBoolean("terakhir_berbunyi", nilai).apply();
        } catch (Exception ignored) {}
    }

    final Runnable pembaruNotif = new Runnable() {
        public void run() {
            if (berbunyi && !ditutupPengguna) {
                int durasi = PemutarLayananApi.durasiMs();
                int pos = PemutarLayananApi.posisiMs();
                if (Math.abs(pos - posisiTersimpanTerakhir) >= 5000) {
                    posisiTersimpanTerakhir = pos;
                    try {
                        Ui.prefs(PemutarLayananDasar.this).edit()
                                .putInt("terakhir_posisi_ms", pos).apply();
                    } catch (Exception ignored) {}
                }
                perbaruiKeadaanSesi(true);
                perbaruiMetadataSesi();
                tampilkanNotifikasi(true);
                siarkanKeadaan(true);
                if (handlerPembaru != null)
                    handlerPembaru.postDelayed(this, 1000);
            }
        }
    };

    final Runnable sembunyiOtomatis = () -> {
        if (!berbunyi) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.cancel(ID_NOTIF);
            sendBroadcast(new Intent(AKSI_SELESAI).setPackage(getPackageName()));
            stopSelf();
        }
    };

    // ===== Simpanan konteks antrean (LastQueueStore lama) =====

    public static final class HasilPulih {
        public final List<String> antrean;
        public final int indeks;
        HasilPulih(List<String> antrean, int indeks) {
            this.antrean = antrean;
            this.indeks = indeks;
        }
    }

    static final String BERKAS_DAFTAR = "last_played_queue.txt";

    static final AtomicInteger generasiSimpan = new AtomicInteger(0);

    static final Object kunciSimpan = new Object();
}
