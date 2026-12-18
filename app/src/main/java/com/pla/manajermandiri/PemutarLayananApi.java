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

/** Bagian PemutarService: API pemanggil layanan: putar daftar, perbarui antrean, perintah transport.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarService, bukan layar/kelas tersendiri. */
abstract class PemutarLayananApi extends PemutarLayananDasar {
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

    /** Simpan kata sandi TTA lalu putar antrean kini lagi. */
    public static void putarDenganKataSandi(Context c, char[] sandi,
            List<String> daftar, int indeks) {
        kataSandiTta = sandi;
        if (daftar != null && !daftar.isEmpty())
            putarDaftar(c, daftar, indeks, 0);
        else if (!antrean.isEmpty())
            putarDaftar(c, new ArrayList<>(antrean), posisi, 0);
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
}
