package com.pla.manajermandiri;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * Layanan Equalizer Global, persis GlobalEqualizerService lama:
 * menjaga efek equalizer tetap hidup di latar dengan notifikasi
 * "Equalizer Global Aktif" dan tombol "Matikan Equalizer".
 */
public class EqualizerService extends Service {
    static final String AKSI_MATIKAN = "com.pla.manajermandiri.MATIKAN_EQUALIZER";

    public IBinder onBind(Intent i) { return null; }

    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && AKSI_MATIKAN.equals(intent.getAction())) {
            Ui.prefs(this).edit().putBoolean("eq_enabled", false).apply();
            EqualizerActivity.matikanEfek();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        String kanal = "equalizer_global";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(kanal) == null)
                nm.createNotificationChannel(new NotificationChannel(kanal,
                        "Equalizer Global", NotificationManager.IMPORTANCE_LOW));
        }
        Intent buka = new Intent(this, EqualizerActivity.class);
        PendingIntent piBuka = PendingIntent.getActivity(this, 0, buka,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent matikan = new Intent(this, EqualizerService.class).setAction(AKSI_MATIKAN);
        PendingIntent piMatikan = PendingIntent.getService(this, 1, matikan,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, kanal)
                : new Notification.Builder(this);
        Notification n = b.setContentTitle("Equalizer Global Aktif")
                .setContentText("Equalizer 32 band bekerja untuk semua aplikasi")
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentIntent(piBuka)
                .addAction(new Notification.Action.Builder(null,
                        "Matikan Equalizer", piMatikan).build())
                .setOngoing(true)
                .build();
        startForeground(41, n);
        return START_STICKY;
    }
}
