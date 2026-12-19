package com.pla.manajermandiri;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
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

/** Bagian PemutarService: notifikasi, sesi media, siaran keadaan dan onDestroy.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarService, bukan layar/kelas tersendiri. */
abstract class PemutarLayananNotifikasi extends PemutarLayananPutar {
    // ===== Notifikasi + sesi =====

    PendingIntent intentAksi(String aksi, int kode) {
        Intent i = new Intent(this, PemutarService.class);
        i.setAction(aksi);
        i.setPackage(getPackageName());
        return PendingIntent.getService(this, kode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    void tampilkanNotifikasi(boolean sedangPutar) {
        if (ditutupPengguna) return;
        try {
            String nama = berkasKini != null ? new File(berkasKini).getName()
                    : (judul == null || judul.isEmpty() ? "Musik" : judul);
            int durasi = durasiMs();
            int pos = posisiMs();
            perbaruiMetadataSesi();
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
                            "Berikutnya", berikut)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                            "Tutup", tutup);
            // Kemajuan + durasi lagu tampil dan bergerak (diperbarui
            // tiap detik pembaru, dan sistem mengekstrapolasi dari
            // metadata durasi + PlaybackState posisi/kecepatan).
            if (durasi > 0) b.setProgress(durasi, Math.min(pos, durasi), false);
            // Tipe mediaPlayback dinyatakan terang (manifest sama):
            // layanan latar depan pemutar tidak diperlakukan
            // layanan latar biasa oleh penghemat baterai.
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(ID_NOTIF, b.build(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else
                startForeground(ID_NOTIF, b.build());
            if (!sedangPutar && !tahanLatarDepan) {
                // Jeda: lepas dari latar depan tetapi notifikasi tetap
                // tampil sampai sembunyi otomatis 8 detik / digeser buang.
                try { stopForeground(STOP_FOREGROUND_DETACH); }
                catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    void perbaruiKeadaanSesi(boolean sedangPutar) {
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
                            posisiMs(), sedangPutar ? 1.0f : 0.0f)
                    .build());
        } catch (Exception ignored) {}
    }

    void perbaruiMetadataSesi() {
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

    void siarkanKeadaan(boolean sedangPutar) {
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
        lepasKunciBangun();
        lepasFokusAudio();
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
}
