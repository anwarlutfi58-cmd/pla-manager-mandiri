package com.pla.manajermandiri;

import android.app.*;
import android.content.Intent;
import android.media.MediaPlayer;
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

    public IBinder onBind(Intent i) { return null; }
    public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(
                    "musik", "Musik", NotificationManager.IMPORTANCE_LOW));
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
        PendingIntent sebelum = aksiIntent("sebelumnya", 1);
        PendingIntent putarJeda = aksiIntent(berbunyi ? "jeda" : "lanjut", 2);
        PendingIntent berikut = aksiIntent("berikutnya", 3);
        PendingIntent tutup = aksiIntent("tutup", 4);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "musik") : new Notification.Builder(this);
        b.setContentTitle(judul.isEmpty() ? "PLA Musik" : judul)
                .setContentText("Lagu " + (posisi + 1) + " dari " + antrean.size())
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_media_previous, "Sebelumnya", sebelum)
                .addAction(berbunyi ? android.R.drawable.ic_media_pause
                        : android.R.drawable.ic_media_play, berbunyi ? "Jeda" : "Putar", putarJeda)
                .addAction(android.R.drawable.ic_media_next, "Berikutnya", berikut)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tutup", tutup);
        startForeground(7, b.build());
    }
    PendingIntent aksiIntent(String aksi, int kode) {
        Intent i = new Intent(this, PemutarService.class).putExtra("aksi", aksi);
        return PendingIntent.getService(this, kode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
