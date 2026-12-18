package com.pla.manajermandiri;

import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import com.pla.manajermandiri.mesin.MesinPenyimpanan;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Penyimpanan sama persis pla-Manager lama (StorageHelper):
 * internal dari StorageStatsManager UUID_DEFAULT ditampilkan nominal,
 * kartu SD dari volume removable StorageManager (isRemovable,
 * directory API 30+, getPath di bawahnya), cadangan folder eksternal
 * kedua. Cara lama mandiri menebak folder /storage dan menuntut
 * canRead, sehingga kartu SD yang aman tidak terbaca.
 */
public final class Penyimpanan {
    private Penyimpanan() {}

    public static String infoInternal(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                StorageStatsManager ssm = (StorageStatsManager)
                        c.getSystemService(Context.STORAGE_STATS_SERVICE);
                long total = ssm.getTotalBytes(StorageManager.UUID_DEFAULT);
                long free = ssm.getFreeBytes(StorageManager.UUID_DEFAULT);
                if (total > 0) return MesinPenyimpanan.infoInternalNominal(total, free);
            } catch (Exception ignored) { /* jatuh ke StatFs */ }
        }
        try {
            StatFs stat = new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath());
            return MesinPenyimpanan.infoInternalNominal(stat.getTotalBytes(), stat.getAvailableBytes());
        } catch (Exception e) { return "Tidak tersedia"; }
    }

    public static String infoSd(Context c) {
        File sd = akarSd(c);
        if (sd == null) return "Tidak ada";
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                StorageManager sm = (StorageManager) c.getSystemService(Context.STORAGE_SERVICE);
                java.util.UUID uuid = null;
                for (StorageVolume v : sm.getStorageVolumes())
                    if (v.isRemovable()) { uuid = v.getStorageUuid(); break; }
                if (uuid != null) {
                    StorageStatsManager ssm = (StorageStatsManager)
                            c.getSystemService(Context.STORAGE_STATS_SERVICE);
                    long total = ssm.getTotalBytes(uuid);
                    long free = ssm.getFreeBytes(uuid);
                    if (total > 0) return MesinPenyimpanan.infoAsli(total, free);
                }
            } catch (Exception ignored) { /* jatuh ke StatFs */ }
        }
        try {
            StatFs stat = new StatFs(sd.getAbsolutePath());
            return MesinPenyimpanan.infoAsli(stat.getTotalBytes(), stat.getAvailableBytes());
        } catch (Exception e) { return "Tidak tersedia"; }
    }

    /** Akar kartu SD removable, atau null bila tidak ada. Persis lama. */
    public static File akarSd(Context c) {
        try {
            StorageManager sm = (StorageManager) c.getSystemService(Context.STORAGE_SERVICE);
            List<MesinPenyimpanan.Volume> volumes = new ArrayList<>();
            for (StorageVolume v : sm.getStorageVolumes()) {
                String dir = null;
                if (Build.VERSION.SDK_INT >= 30) {
                    File d = v.getDirectory();
                    if (d != null) dir = d.getAbsolutePath();
                } else {
                    try {
                        Object p = v.getClass().getMethod("getPath").invoke(v);
                        if (p instanceof String) dir = (String) p;
                    } catch (Exception ignored) {}
                }
                volumes.add(new MesinPenyimpanan.Volume(v.isRemovable(), v.getState(), dir));
            }
            String akar = MesinPenyimpanan.pilihAkarSd(volumes);
            if (akar != null) return new File(akar);
        } catch (Exception ignored) { /* jatuh ke cadangan */ }
        try {
            File[] dirs = c.getExternalFilesDirs(null);
            String[] paths = new String[dirs.length];
            for (int i = 0; i < dirs.length; i++)
                paths[i] = dirs[i] != null ? dirs[i].getAbsolutePath() : null;
            String akar = MesinPenyimpanan.akarSdDariFolderEksternal(paths);
            if (akar != null) return new File(akar);
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * Akar kartu SD cara lama (getExternalFilesDirs entri kedua,
     * dipotong di "/Android") — dipakai membuka Kartu SD dari
     * Beranda, nama akar penjelajah, dan tujuan Salin/Pindah,
     * persis pla-Manager lama. Cadangan: volume removable.
     */
    public static File akarSdLama(Context c) {
        try {
            File[] dirs = c.getExternalFilesDirs(null);
            String[] paths = new String[dirs.length];
            for (int i = 0; i < dirs.length; i++)
                paths[i] = dirs[i] != null ? dirs[i].getAbsolutePath() : null;
            String akar = MesinPenyimpanan.akarSdDariFolderEksternal(paths);
            if (akar != null) return new File(akar);
        } catch (Exception ignored) {}
        return akarSd(c);
    }
}
