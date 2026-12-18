package com.pla.manajermandiri;

import android.app.*;
import android.content.Intent;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.*;
import java.io.File;
import java.util.*;

/** Pemutar musik satu antrean: ulangi, acak, notifikasi Sebelumnya/Berikutnya. */
public class PemutarService extends Service {
    public static final List<String> antrean = new ArrayList<>();
    public static int posisi = 0;
    public static String judul = "";
    public static boolean berbunyi = false;
    static MediaPlayer player;
    static PemutarService instance;
    MediaSession sesiMedia;

    public IBinder onBind(Intent i) { return null; }
    public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(
                    "musik", "Musik", NotificationManager.IMPORTANCE_LOW));
        // MediaSession persis lama: tombol headset/Bluetooth bekerja.
        sesiMedia = new MediaSession(this, "PlaMusicService");
        sesiMedia.setCallback(new MediaSession.Callback() {
            public void onPlay() { lanjut(); }
            public void onPause() { jeda(); }
            public void onSkipToNext() { berikutnya(false); }
            public void onSkipToPrevious() { sebelumnya(); }
            public void onStop() { berhenti(); stopSelf(); }
        });
        sesiMedia.setActive(true);
    }
    public int onStartCommand(Intent intent, int flags, int id) {
        String aksi = intent != null ? intent.getStringExtra("aksi") : null;
        if ("putar".equals(aksi)) putarPosisi(posisi);
        else if ("jeda".equals(aksi)) jeda();
        else if ("lanjut".equals(aksi)) lanjut();
        else if ("sebelumnya".equals(aksi)) sebelumnya();
        else if ("berikutnya".equals(aksi)) berikutnya(false);
        else if ("tutup".equals(aksi)) { berhenti(); stopSelf(); }
        return START_STICKY;
    }
    static void mulai(android.content.Context c, String aksi) {
        Intent i = new Intent(c, PemutarService.class).putExtra("aksi", aksi);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }
    void putarPosisi(int p) {
        if (antrean.isEmpty()) return;
        posisi = ((p % antrean.size()) + antrean.size()) % antrean.size();
        try {
            if (player != null) { player.release(); }
            player = new MediaPlayer();
            player.setDataSource(antrean.get(posisi));
            player.setOnCompletionListener(mp -> berikutnya(true));
            player.prepare();
            player.start();
            berbunyi = true;
            judul = new File(antrean.get(posisi)).getName();
            Ui.prefs(this).edit().putString("terakhir_judul", judul)
                    .putInt("terakhir_posisi", posisi).apply();
            notifikasi();
        } catch (Exception e) {
            berbunyi = false;
            Ui.toast(this, "Gagal memutar: " + e.getMessage());
        }
    }
    void jeda() { if (player != null && player.isPlaying()) { player.pause(); berbunyi = false; notifikasi(); } }
    void lanjut() {
        if (player != null) { player.start(); berbunyi = true; notifikasi(); }
        else putarPosisi(posisi);
    }
    void sebelumnya() { putarPosisi(posisi - 1); }
    void berikutnya(boolean selesai) {
        int mode = Ui.prefs(this).getInt("ulangi", 0); // 0 mati 1 semua 2 satu lagu
        boolean acak = Ui.prefs(this).getBoolean("acak", false);
        if (selesai && mode == 2) { putarPosisi(posisi); return; }
        if (acak && antrean.size() > 1) { putarPosisi(new Random().nextInt(antrean.size())); return; }
        if (selesai && mode == 0 && posisi >= antrean.size() - 1) { berbunyi = false; notifikasi(); return; }
        putarPosisi(posisi + 1);
    }
    void berhenti() {
        if (player != null) { try { player.stop(); } catch (Exception ignored) {} player.release(); player = null; }
        berbunyi = false;
        stopForeground(true);
    }
    void notifikasi() {
        try {
            long posisiMs = player != null ? player.getCurrentPosition() : 0;
            sesiMedia.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                            | PlaybackState.ACTION_SKIP_TO_NEXT
                            | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                            | PlaybackState.ACTION_STOP)
                    .setState(berbunyi ? PlaybackState.STATE_PLAYING
                            : PlaybackState.STATE_PAUSED, posisiMs, 1f)
                    .build());
        } catch (Exception ignored) {}
        PendingIntent sebelum = aksiIntent("sebelumnya", 1);
        PendingIntent putarJeda = aksiIntent(berbunyi ? "jeda" : "lanjut", 2);
        PendingIntent berikut = aksiIntent("berikutnya", 3);
        PendingIntent tutup = aksiIntent("tutup", 4);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "musik") : new Notification.Builder(this);
        int durasi = 0, kini = 0;
        try {
            if (player != null) { durasi = player.getDuration(); kini = player.getCurrentPosition(); }
        } catch (Exception ignored) {}
        PendingIntent buka = PendingIntent.getActivity(this, 14,
                new Intent(this, PemutarActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.setContentTitle(judul.isEmpty() ? "Musik" : judul)
                .setContentText(berbunyi && durasi > 0
                        ? formatWaktu(kini) + " / " + formatWaktu(durasi)
                        : berbunyi ? "Sedang diputar" : "Dijeda")
                .setContentIntent(buka)
                .setOngoing(berbunyi)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setStyle(new Notification.MediaStyle()
                        .setShowActionsInCompactView(0, 1, 2)
                        .setMediaSession(sesiMedia.getSessionToken()))
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_media_previous, "Sebelumnya", sebelum)
                .addAction(berbunyi ? android.R.drawable.ic_media_pause
                        : android.R.drawable.ic_media_play, berbunyi ? "Jeda" : "Putar", putarJeda)
                .addAction(android.R.drawable.ic_media_next, "Berikutnya", berikut)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tutup", tutup);
        startForeground(7, b.build());
    }
    static String formatWaktu(int ms) {
        int detik = Math.max(0, ms) / 1000;
        return String.format(java.util.Locale.US, "%02d:%02d", detik / 60, detik % 60);
    }
    PendingIntent aksiIntent(String aksi, int kode) {
        Intent i = new Intent(this, PemutarService.class).putExtra("aksi", aksi);
        return PendingIntent.getService(this, kode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
