package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import java.io.*;
import java.util.*;

/** Instal APK dengan pilihan penginstal LENGKAP: semua
 * penginstal yang terdaftar untuk ACTION_VIEW dan
 * ACTION_INSTALL_PACKAGE berkas APK ditampilkan (chooser
 * sistem hanya menampilkan penangan ACTION_VIEW, di HP Bos
 * hanya dua, penginstal lain tidak muncul), lalu pilihan
 * "Sekali ini saja" atau "Selalu" seperti resolver sistem:
 * Selalu diingat dan instal berikutnya langsung memakai
 * penginstal itu tanpa ditanya lagi, Sekali ini saja hanya
 * untuk instal ini. Tidak ada paket yang dipaksa. */
abstract class BerkasInstalApk extends BerkasDasar {
    private static final String MIME_APK =
            "application/vnd.android.package-archive";
    private static final String PREF_PENGINSTAL =
            "penginstal_apk_selalu";

    private Intent intentInstal(File f, String aksi) {
        Uri uri = Ui.uriBerkas(this, f);
        Intent i = new Intent(aksi);
        i.setDataAndType(uri, MIME_APK);
        i.addCategory(Intent.CATEGORY_DEFAULT);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(f.getName(), uri));
        return i;
    }

    /** Semua penginstal APK terdaftar, tanpa duplikat dan
     * tanpa aplikasi ini sendiri. */
    List<ResolveInfo> daftarPenginstal(File f) {
        Map<String, ResolveInfo> unik = new LinkedHashMap<>();
        for (String aksi : new String[]{Intent.ACTION_VIEW,
                Intent.ACTION_INSTALL_PACKAGE}) {
            List<ResolveInfo> hasil = getPackageManager()
                    .queryIntentActivities(intentInstal(f, aksi),
                            PackageManager.MATCH_ALL);
            for (ResolveInfo r : hasil) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(getPackageName())) continue;
                unik.putIfAbsent(pkg + "/" + r.activityInfo.name, r);
            }
        }
        return new ArrayList<>(unik.values());
    }

    private void jalankanPenginstal(File f, ResolveInfo r) {
        try {
            Intent i = intentInstal(f, Intent.ACTION_VIEW);
            i.setComponent(new ComponentName(
                    r.activityInfo.packageName, r.activityInfo.name));
            startActivity(i);
        } catch (Exception e) {
            Ui.toast(this, "Izinkan instal dari sumber tidak dikenal");
        }
    }

    void instalApkLengkap(File f) {
        List<ResolveInfo> daftar = daftarPenginstal(f);
        if (daftar.isEmpty()) {
            Ui.toast(this, "Tidak ada aplikasi penginstal APK");
            return;
        }
        String selalu = Ui.prefs(this).getString(PREF_PENGINSTAL, null);
        if (selalu != null) {
            for (ResolveInfo r : daftar)
                if ((r.activityInfo.packageName + "/"
                        + r.activityInfo.name).equals(selalu)) {
                    jalankanPenginstal(f, r);
                    return;
                }
        }
        if (daftar.size() == 1) {
            jalankanPenginstal(f, daftar.get(0));
            return;
        }
        PackageManager pm = getPackageManager();
        String[] label = new String[daftar.size()];
        for (int i = 0; i < daftar.size(); i++)
            label[i] = String.valueOf(daftar.get(i).loadLabel(pm));
        new AlertDialog.Builder(this)
                .setTitle("Instal APK dengan")
                .setItems(label, (d, w) -> {
                    ResolveInfo r = daftar.get(w);
                    new AlertDialog.Builder(this)
                            .setTitle(label[w])
                            .setItems(new String[]{
                                    "Sekali ini saja", "Selalu"},
                                    (d2, w2) -> {
                                        if (w2 == 1)
                                            Ui.prefs(this).edit()
                                                    .putString(
                                                            PREF_PENGINSTAL,
                                                            r.activityInfo
                                                                    .packageName
                                                                    + "/"
                                                                    + r.activityInfo
                                                                            .name)
                                                    .apply();
                                        jalankanPenginstal(f, r);
                                    })
                            .setNegativeButton("Batal", null)
                            .show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }
}
