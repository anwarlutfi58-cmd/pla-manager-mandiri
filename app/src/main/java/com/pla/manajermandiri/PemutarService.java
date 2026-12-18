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

/**
 * Pemutar musik satu antrean, persis MusicPlaybackService +
 * PlaMediaPlayer + LastQueueStore lama:
 * - antrean dimulai lagu pilihan (rotasi dilakukan pemanggil),
 * - ulangi/acak dibaca segar dari prefs (sumber kebenaran tunggal),
 *   acak berlaku juga untuk Sebelumnya,
 * - lagu terakhir + antrean utuh + nomor + posisi tersimpan, pulih
 *   sesudah proses mati (konteks folder dibangun ulang, sumber lain
 *   disimpan sebagai daftar eksplisit di berkas pribadi),
 * - notifikasi saluran "Pemutar Musik", aksi Sebelumnya/Putar-Jeda/
 *   Berikutnya, teks waktu diperbarui tiap detik, geser buang =
 *   tutup, jeda hilang sesudah 8 detik,
 * - MediaSession metadata judul+durasi dan seek.
 */
public class PemutarService extends Service {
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

    private static final String CMD_PUTAR_DAFTAR = "cmd_play_list";
    private static final String CMD_PERBARUI_ANTREAN = "cmd_update_queue";
    private static final String CMD_LANJUT = "cmd_resume";
    private static final String AKSI_SEBELUMNYA = "com.pla.manajermandiri.NOTIF_PREV";
    private static final String AKSI_PUTAR_JEDA = "com.pla.manajermandiri.NOTIF_PLAY_PAUSE";
    private static final String AKSI_BERIKUTNYA = "com.pla.manajermandiri.NOTIF_NEXT";
    private static final String AKSI_TUTUP = "com.pla.manajermandiri.NOTIF_CLOSE";

    static final Set<String> EKSTENSI_AUDIO = new HashSet<>(java.util.Arrays.asList(
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus"));

    private MediaSession sesiMedia;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private HandlerThread utasPembaru;
    private Handler handlerPembaru;
    private int posisiAwalTertunda = 0;
    private int posisiTersimpanTerakhir = -1;
    private String judulMetadataTerakhir = null;
    private int durasiMetadataTerakhir = -1;
    private int hilangBeruntun = 0;

    private final Runnable pembaruNotif = new Runnable() {
        public void run() {
            if (berbunyi) {
                int durasi = durasiMs();
                int pos = posisiMs();
                if (Math.abs(pos - posisiTersimpanTerakhir) >= 5000) {
                    posisiTersimpanTerakhir = pos;
                    try {
                        Ui.prefs(PemutarService.this).edit()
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

    private final Runnable sembunyiOtomatis = () -> {
        if (!berbunyi) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.cancel(ID_NOTIF);
            sendBroadcast(new Intent(AKSI_SELESAI).setPackage(getPackageName()));
            stopSelf();
        }
    };

    // ===== API pemanggil =====

    static void mulaiLayanan(Context c, Intent i) {
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    /** Putar daftar antrean mulai indeks itu, posisi awal ms (0 = awal). */
    public static void putarDaftar(Context c, List<String> daftar, int indeks,
                                   int posisiAwalMs) {
        Intent i = new Intent(c, PemutarService.class);
        i.setAction(CMD_PUTAR_DAFTAR);
        i.putStringArrayListExtra("extra_paths", new ArrayList<>(daftar));
        i.putExtra("extra_start_index", indeks);
        i.putExtra("extra_start_position", posisiAwalMs);
        mulaiLayanan(c, i);
    }

    /** Ganti antrean sesi berjalan tanpa menginterupsi lagu sekarang. */
    public static void perbaruiAntrean(Context c, List<String> daftar, int indeks) {
        Intent i = new Intent(c, PemutarService.class);
        i.setAction(CMD_PERBARUI_ANTREAN);
        i.putStringArrayListExtra("extra_paths", new ArrayList<>(daftar));
        i.putExtra("extra_start_index", indeks);
        mulaiLayanan(c, i);
    }

    /** Perintah transport: putar_jeda, lanjut, jeda, berikutnya, sebelumnya, tutup. */
    public static void perintah(Context c, String aksi) {
        Intent i = new Intent(c, PemutarService.class);
        switch (aksi) {
            case "lanjut": i.setAction(CMD_LANJUT); break;
            case "jeda": i.setAction(AKSI_PUTAR_JEDA); break;
            case "berikutnya": i.setAction(AKSI_BERIKUTNYA); break;
            case "sebelumnya": i.setAction(AKSI_SEBELUMNYA); break;
            case "tutup": i.setAction(AKSI_TUTUP); break;
            default: i.setAction(AKSI_PUTAR_JEDA); break;
        }
        mulaiLayanan(c, i);
    }

    /** Jalan lama tetap bekerja. */
    static void mulai(Context c, String aksi) {
        switch (aksi) {
            case "putar": putarDaftar(c, new ArrayList<>(antrean), posisi, 0); break;
            case "jeda": perintah(c, "jeda"); break;
            case "lanjut": perintah(c, "lanjut"); break;
            case "sebelumnya": perintah(c, "sebelumnya"); break;
            case "berikutnya": perintah(c, "berikutnya"); break;
            case "tutup": perintah(c, "tutup"); break;
            default: perintah(c, "putar_jeda"); break;
        }
    }

    public static boolean terpasang() { return player != null && berkasKini != null; }

    public static int posisiMs() {
        try { return player != null ? player.getCurrentPosition() : 0; }
        catch (Exception e) { return 0; }
    }

    public static int durasiMs() {
        try { return player != null ? player.getDuration() : 0; }
        catch (Exception e) { return 0; }
    }

    public static void lompatKe(int ms) {
        try { if (player != null) player.seekTo(ms); } catch (Exception ignored) {}
        PemutarService s = instance;
        if (s != null) {
            s.perbaruiKeadaanSesi(berbunyi);
            s.tampilkanNotifikasi(berbunyi);
            s.siarkanKeadaan(berbunyi);
        }
    }

    // ===== Layanan =====

    public IBinder onBind(Intent i) { return null; }

    public void onCreate() {
        super.onCreate();
        instance = this;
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

    private void buatKanal() {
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
        String aksi = intent != null ? intent.getAction() : null;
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
            simpanKonteksAntrean(this, new ArrayList<>(antrean), posisi);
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
                simpanKonteksAntrean(this, new ArrayList<>(antrean), posisi);
                simpanIndeks(this, posisi, antrean.size());
                siarkanKeadaan(berbunyi);
            }
            // Layanan latar depan harus menampilkan notifikasi.
            tampilkanNotifikasi(berbunyi);
        } else if (AKSI_TUTUP.equals(aksi)) {
            berhentiDanLepas();
        } else if (aksi != null) {
            kirimTransport(aksi);
        }
        return START_NOT_STICKY;
    }

    /**
     * Perintah transport dengan penyembuhan antrean: antrean kosong
     * (layanan/proses lahir ulang) dipulihkan dulu dari konteks
     * tersimpan di latar, baru perintah dijalankan.
     */
    private void kirimTransport(String aksi) {
        if (!antrean.isEmpty()) { tanganiTransport(aksi); return; }
        new Thread(() -> {
            HasilPulih pulih = null;
            try {
                String path = berkasKini != null ? berkasKini
                        : Ui.prefs(this).getString("terakhir_path", "");
                if (path != null && !path.isEmpty())
                    pulih = pulihkanAntrean(this, path);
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

    private void tanganiTransport(String aksi) {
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

    private void putarPosisiKini() {
        if (antrean.isEmpty() || posisi < 0 || posisi >= antrean.size()) {
            berhentiDanLepas();
            return;
        }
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
            player.setDataSource(berkas.getAbsolutePath());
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
            berbunyi = false;
            Ui.toast(this, "Gagal memutar: " + e.getMessage());
            tampilkanNotifikasi(false);
            return;
        }
        berbunyi = true;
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
        simpanIndeks(this, posisi, antrean.size());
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

    /**
     * Keluaran pemutar aplikasi ini sendiri dari Pemisah Suara
     * (prefs "pemisah_keluaran_sendiri": sistem/speaker/bluetooth),
     * diterapkan tiap lagu mulai/berganti dan tiap lanjut dari jeda,
     * karena MediaPlayer dibuat baru tiap lagu.
     */
    private void terapkanKeluaranSendiri() {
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

    private void laguSelesai() {
        perbaruiKeadaanSesi(false);
        siarkanKeadaan(false);
        int mode = Ui.prefs(this).getInt("ulangi", 0);
        if (mode == 2) putarPosisiKini();
        else if (mode == 1) berikutnya();
        else if (posisi < antrean.size() - 1) berikutnya();
        else jedaDenganSembunyiOtomatis();
    }

    private void lanjutDariJeda() {
        if (berbunyi) { tampilkanNotifikasi(true); return; }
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
        perbaruiKeadaanSesi(berbunyi);
        tampilkanNotifikasi(berbunyi);
        siarkanKeadaan(berbunyi);
        if (berbunyi) mulaiPembaru();
    }

    private void jedaDenganSembunyiOtomatis() {
        berhentiPembaru();
        try {
            int pos = posisiMs();
            posisiTersimpanTerakhir = pos;
            Ui.prefs(this).edit().putInt("terakhir_posisi_ms", pos).apply();
        } catch (Exception ignored) {}
        try { if (player != null && player.isPlaying()) player.pause(); }
        catch (Exception ignored) {}
        berbunyi = false;
        perbaruiKeadaanSesi(false);
        tampilkanNotifikasi(false);
        siarkanKeadaan(false);
        handler.removeCallbacks(sembunyiOtomatis);
        handler.postDelayed(sembunyiOtomatis, 8000L);
    }

    private void berikutnya() {
        if (antrean.isEmpty()) return;
        boolean acak = Ui.prefs(this).getBoolean("acak", false);
        posisi = MesinDaftar.indeksBerikutnya(antrean.size(), posisi, acak, new Random());
        putarPosisiKini();
    }

    private void sebelumnya() {
        if (antrean.isEmpty()) return;
        boolean acak = Ui.prefs(this).getBoolean("acak", false);
        posisi = MesinDaftar.indeksSebelumnya(antrean.size(), posisi, acak, new Random());
        putarPosisiKini();
    }

    private void berhentiDanLepas() {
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

    private void mulaiPembaru() {
        if (handlerPembaru == null) return;
        handlerPembaru.removeCallbacks(pembaruNotif);
        handlerPembaru.postDelayed(pembaruNotif, 1000);
    }

    private void berhentiPembaru() {
        if (handlerPembaru != null) handlerPembaru.removeCallbacks(pembaruNotif);
    }

    // ===== Notifikasi + sesi =====

    private PendingIntent intentAksi(String aksi, int kode) {
        Intent i = new Intent(this, PemutarService.class);
        i.setAction(aksi);
        i.setPackage(getPackageName());
        return PendingIntent.getService(this, kode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void tampilkanNotifikasi(boolean sedangPutar) {
        try {
            String nama = berkasKini != null ? new File(berkasKini).getName()
                    : (judul == null || judul.isEmpty() ? "Musik" : judul);
            int durasi = durasiMs();
            int pos = posisiMs();
            perbaruiKeadaanSesi(sedangPutar);
            PendingIntent sebelum = intentAksi(AKSI_SEBELUMNYA, 10);
            PendingIntent putarJeda = intentAksi(AKSI_PUTAR_JEDA, 11);
            PendingIntent berikut = intentAksi(AKSI_BERIKUTNYA, 12);
            PendingIntent tutup = intentAksi(AKSI_TUTUP, 13);
            PendingIntent buka = PendingIntent.getActivity(this, 14,
                    new Intent(this, PemutarActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, KANAL)
                    : new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentTitle(nama)
                    .setContentText(sedangPutar && durasi > 0
                            ? formatWaktu(pos) + " / " + formatWaktu(durasi)
                            : sedangPutar ? "Sedang diputar" : "Dijeda")
                    .setContentIntent(buka)
                    .setDeleteIntent(tutup)
                    .setOngoing(sedangPutar)
                    .setOnlyAlertOnce(true)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setCategory(Notification.CATEGORY_TRANSPORT)
                    .setStyle(new Notification.MediaStyle()
                            .setShowActionsInCompactView(0, 1, 2)
                            .setMediaSession(sesiMedia != null
                                    ? sesiMedia.getSessionToken() : null))
                    .addAction(android.R.drawable.ic_media_previous,
                            "Sebelumnya", sebelum)
                    .addAction(sedangPutar ? android.R.drawable.ic_media_pause
                                    : android.R.drawable.ic_media_play,
                            sedangPutar ? "Jeda" : "Putar", putarJeda)
                    .addAction(android.R.drawable.ic_media_next,
                            "Berikutnya", berikut);
            startForeground(ID_NOTIF, b.build());
            if (!sedangPutar) {
                // Jeda: lepas dari latar depan tetapi notifikasi tetap
                // tampil sampai sembunyi otomatis 8 detik / digeser buang.
                try { stopForeground(STOP_FOREGROUND_DETACH); }
                catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    private void perbaruiKeadaanSesi(boolean sedangPutar) {
        if (sesiMedia == null) return;
        try {
            sesiMedia.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY
                            | PlaybackState.ACTION_PAUSE
                            | PlaybackState.ACTION_PLAY_PAUSE
                            | PlaybackState.ACTION_SKIP_TO_NEXT
                            | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                            | PlaybackState.ACTION_STOP
                            | PlaybackState.ACTION_SEEK_TO)
                    .setState(sedangPutar ? PlaybackState.STATE_PLAYING
                                    : PlaybackState.STATE_PAUSED,
                            posisiMs(), 1.0f)
                    .build());
        } catch (Exception ignored) {}
    }

    private void perbaruiMetadataSesi() {
        if (sesiMedia == null) return;
        String nama = berkasKini != null ? new File(berkasKini).getName() : "Musik";
        int durasi = durasiMs();
        if (nama.equals(judulMetadataTerakhir) && durasi == durasiMetadataTerakhir)
            return;
        judulMetadataTerakhir = nama;
        durasiMetadataTerakhir = durasi;
        try {
            sesiMedia.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, nama)
                    .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, nama)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, durasi)
                    .build());
        } catch (Exception ignored) {}
    }

    private void siarkanKeadaan(boolean sedangPutar) {
        Intent i = new Intent(AKSI_KEADAAN);
        i.setPackage(getPackageName());
        i.putExtra("extra_playing", sedangPutar);
        i.putExtra("extra_index", posisi);
        i.putExtra("extra_title", berkasKini != null
                ? new File(berkasKini).getName() : "");
        i.putExtra("extra_duration", durasiMs());
        i.putExtra("extra_position", posisiMs());
        sendBroadcast(i);
    }

    static String formatWaktu(int ms) {
        int detik = Math.max(0, ms) / 1000;
        return String.format(Locale.US, "%02d:%02d", detik / 60, detik % 60);
    }

    public void onDestroy() {
        berhentiPembaru();
        handler.removeCallbacksAndMessages(null);
        if (utasPembaru != null) {
            try { utasPembaru.quitSafely(); } catch (Exception ignored) {}
            utasPembaru = null;
            handlerPembaru = null;
        }
        if (sesiMedia != null) {
            try { sesiMedia.release(); } catch (Exception ignored) {}
            sesiMedia = null;
        }
        if (instance == this) instance = null;
        super.onDestroy();
    }

    // ===== Simpanan konteks antrean (LastQueueStore lama) =====

    public static final class HasilPulih {
        public final List<String> antrean;
        public final int indeks;
        HasilPulih(List<String> antrean, int indeks) {
            this.antrean = antrean;
            this.indeks = indeks;
        }
    }

    private static final String BERKAS_DAFTAR = "last_played_queue.txt";
    private static final AtomicInteger generasiSimpan = new AtomicInteger(0);
    private static final Object kunciSimpan = new Object();

    static void simpanKonteksAntrean(Context c, List<String> daftar, int indeks) {
        if (daftar == null || daftar.isEmpty()) return;
        Context app = c.getApplicationContext();
        List<String> potret = new ArrayList<>(daftar);
        int generasi = generasiSimpan.incrementAndGet();
        try {
            Ui.prefs(app).edit()
                    .putInt("antrean_indeks",
                            Math.max(0, Math.min(indeks, potret.size() - 1)))
                    .putInt("antrean_total", potret.size())
                    .putString("antrean_pertama", potret.get(0))
                    .apply();
        } catch (Exception ignored) {}
        new Thread(() -> {
            try { simpanSumber(app, potret, generasi); } catch (Exception ignored) {}
        }).start();
    }

    private static void simpanSumber(Context c, List<String> daftar, int generasi)
            throws Exception {
        synchronized (kunciSimpan) {
            if (generasi != generasiSimpan.get()) return;
            SharedPreferences p = Ui.prefs(c);
            String folder = folderIndukBersama(daftar);
            if (folder != null) {
                List<String> dibangun = bangunAntreanFolder(c, folder,
                        daftar.get(0), p.getInt("sort_mode", 0), "");
                if (dibangun.equals(daftar)) {
                    p.edit().putString("antrean_sumber", "folder")
                            .putString("antrean_folder", folder)
                            .putInt("antrean_urut", p.getInt("sort_mode", 0))
                            .apply();
                    return;
                }
            }
            java.io.FileWriter w = new java.io.FileWriter(
                    new File(c.getFilesDir(), BERKAS_DAFTAR));
            try {
                for (int i = 0; i < daftar.size(); i++) {
                    if (i > 0) w.write("\n");
                    w.write(daftar.get(i));
                }
            } finally { w.close(); }
            p.edit().putString("antrean_sumber", "list")
                    .putString("antrean_folder", "").apply();
        }
    }

    static void simpanIndeks(Context c, int indeks, int total) {
        try {
            SharedPreferences.Editor e = Ui.prefs(c).edit()
                    .putInt("antrean_indeks", Math.max(0, indeks));
            if (total > 0) e.putInt("antrean_total", total);
            e.apply();
        } catch (Exception ignored) {}
    }

    /**
     * Bangun ulang antrean terakhir untuk lagu itu. Panggil dari
     * latar. Null bila berkasnya sendiri sudah hilang.
     */
    public static HasilPulih pulihkanAntrean(Context c, String pathKini) {
        if (pathKini == null || pathKini.isEmpty()
                || !new File(pathKini).exists()) return null;
        SharedPreferences p = Ui.prefs(c);
        List<String> tersimpan = null;
        try {
            String sumber = p.getString("antrean_sumber", "");
            if ("folder".equals(sumber)) {
                String folder = p.getString("antrean_folder", "");
                if (folder != null && !folder.isEmpty()
                        && new File(folder).isDirectory())
                    tersimpan = bangunAntreanFolder(c, folder,
                            p.getString("antrean_pertama", ""),
                            p.getInt("antrean_urut", 0), "");
            } else if ("list".equals(sumber)) {
                File f = new File(c.getFilesDir(), BERKAS_DAFTAR);
                if (f.exists()) {
                    tersimpan = new ArrayList<>();
                    for (String baris : new String(
                            java.nio.file.Files.readAllBytes(f.toPath()),
                            "UTF-8").split("\n")) {
                        String bersih = baris.trim();
                        if (!bersih.isEmpty()) tersimpan.add(bersih);
                    }
                }
            }
        } catch (Exception ignored) {}
        if (tersimpan != null && tersimpan.size() > 1) {
            int idx = tersimpan.indexOf(pathKini);
            if (idx >= 0) return new HasilPulih(tersimpan, idx);
        }
        HasilPulih pulih = pulihDariFolder(c, pathKini);
        if (pulih != null) return pulih;
        if (tersimpan != null && !tersimpan.isEmpty()) {
            int idx = tersimpan.indexOf(pathKini);
            if (idx >= 0) return new HasilPulih(tersimpan, idx);
        }
        List<String> satu = new ArrayList<>();
        satu.add(pathKini);
        return new HasilPulih(satu, 0);
    }

    private static HasilPulih pulihDariFolder(Context c, String pathKini) {
        String folder = new File(pathKini).getParent();
        if (folder == null || !new File(folder).isDirectory()) return null;
        SharedPreferences p = Ui.prefs(c);
        List<String> antreanFolder = bangunAntreanFolder(c, folder, "",
                p.getInt("sort_mode", 0), pathKini);
        if (antreanFolder.size() <= 1) return null;
        int idx = antreanFolder.indexOf(pathKini);
        if (idx < 0) return null;
        synchronized (kunciSimpan) {
            generasiSimpan.incrementAndGet();
            p.edit().putString("antrean_sumber", "folder")
                    .putString("antrean_folder", folder)
                    .putInt("antrean_urut", p.getInt("sort_mode", 0))
                    .putString("antrean_pertama", antreanFolder.get(0))
                    .putInt("antrean_indeks", idx)
                    .putInt("antrean_total", antreanFolder.size())
                    .apply();
        }
        return new HasilPulih(antreanFolder, idx);
    }

    private static String folderIndukBersama(List<String> daftar) {
        String induk = new File(daftar.get(0)).getParent();
        if (induk == null) return null;
        for (String path : daftar)
            if (!induk.equals(new File(path).getParent())) return null;
        return induk;
    }

    /**
     * Daftar audio satu folder urutan kanonis sortMode + saringan
     * tersembunyi yang sama, dirotasi supaya laguPertama nomor 1.
     * laguPertama kosong = tanpa rotasi. selaluIkut tidak pernah
     * tersaring keluar dari antreannya sendiri.
     */
    static List<String> bangunAntreanFolder(Context c, String folderPath,
                                            String laguPertama, int modeUrut,
                                            String selaluIkut) {
        SharedPreferences p = Ui.prefs(c);
        boolean sembunyiTitik = p.getBoolean("sembunyi_titik", true);
        Set<String> tersembunyi = p.getStringSet("tersembunyi", new HashSet<>());
        List<File> berkas = new ArrayList<>();
        File[] anak = new File(folderPath).listFiles();
        if (anak != null) for (File f : anak) {
            if (!f.isFile()) continue;
            if (!EKSTENSI_AUDIO.contains(MesinDaftar.ekstensiNama(f.getName())))
                continue;
            if (!f.getAbsolutePath().equals(selaluIkut)) {
                if (sembunyiTitik && jalurBertitik(f.getAbsolutePath())) continue;
                if (MesinDaftar.tersembunyiOlehPengguna(
                        f.getAbsolutePath(), tersembunyi)) continue;
            }
            berkas.add(f);
        }
        MesinDaftar.urutkan(berkas, modeUrut, false);
        List<String> jalur = new ArrayList<>();
        for (File f : berkas) jalur.add(f.getAbsolutePath());
        if (laguPertama == null || laguPertama.isEmpty()) return jalur;
        return MesinDaftar.rotasiAntrean(jalur, laguPertama);
    }

    static boolean jalurBertitik(String path) {
        for (String seg : path.replace('\\', '/').split("/"))
            if (seg.length() > 1 && seg.startsWith(".")) return true;
        return false;
    }
}
