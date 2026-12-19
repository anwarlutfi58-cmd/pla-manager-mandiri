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

/** Bagian PemutarService: simpanan konteks antrean dan pulihkan antrean.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarService, bukan layar/kelas tersendiri. */
abstract class PemutarLayananAntreanSimpan extends PemutarLayananNotifikasi {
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

    static void simpanSumber(Context c, List<String> daftar, int generasi)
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
            java.io.Writer w = new java.io.OutputStreamWriter(
                    new java.io.FileOutputStream(
                            new File(c.getFilesDir(), BERKAS_DAFTAR)),
                    "UTF-8");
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
            int idx = indeksTersimpan(p, tersimpan, pathKini);
            if (idx >= 0) return new HasilPulih(tersimpan, idx);
        }
        HasilPulih pulih = pulihDariFolder(c, pathKini);
        if (pulih != null) return pulih;
        if (tersimpan != null && !tersimpan.isEmpty()) {
            int idx = indeksTersimpan(p, tersimpan, pathKini);
            if (idx >= 0) return new HasilPulih(tersimpan, idx);
        }
        List<String> satu = new ArrayList<>();
        satu.add(pathKini);
        return new HasilPulih(satu, 0);
    }

    /**
     * Nomor lagu kini dalam antrean tersimpan: nomor tersimpan
     * didahulukan (jalur sama bisa muncul dua kali dalam antrean,
     * indexOf selalu mengenai kemunculan pertama), asalkan nomor
     * itu memang menunjuk lagu kini.
     */
    static int indeksTersimpan(SharedPreferences p,
                               List<String> tersimpan, String pathKini) {
        int idx = p.getInt("antrean_indeks", -1);
        if (idx >= 0 && idx < tersimpan.size()
                && tersimpan.get(idx).equals(pathKini))
            return idx;
        return tersimpan.indexOf(pathKini);
    }

    static HasilPulih pulihDariFolder(Context c, String pathKini) {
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

    static String folderIndukBersama(List<String> daftar) {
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
