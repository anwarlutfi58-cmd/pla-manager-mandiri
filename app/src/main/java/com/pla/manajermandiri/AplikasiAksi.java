package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bagian AplikasiActivity: buka, bagikan, hapus dan cadangkan aplikasi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AplikasiActivity, bukan layar/kelas tersendiri. */
abstract class AplikasiAksi extends AplikasiAksiDialog {
    void buka(ApplicationInfo a) {
        Intent jalan = getPackageManager().getLaunchIntentForPackage(a.packageName);
        if (jalan == null) {
            Toast.makeText(this, "Tidak bisa dibuka", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(jalan);
        } catch (Exception e) {
            Toast.makeText(this, "Tidak bisa dibuka", Toast.LENGTH_SHORT).show();
        }
    }

    String namaUnderscore(ApplicationInfo a) {
        return nama(a).replaceAll("[^A-Za-z0-9]+", "_");
    }

    void bagikan(ApplicationInfo a) {
        new Thread(() -> {
            try {
                File tujuan = new File(getCacheDir(), namaUnderscore(a) + ".apk");
                salin(new File(a.sourceDir), tujuan);
                Uri uri = PdfReaderActivity.uriPenyedia(this, tujuan);
                runOnUiThread(() -> {
                    try {
                        Intent kirim = new Intent(Intent.ACTION_SEND);
                        kirim.setType("application/vnd.android.package-archive");
                        kirim.putExtra(Intent.EXTRA_STREAM, uri);
                        kirim.setClipData(ClipData.newRawUri("APK", uri));
                        kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(kirim, "Bagikan APK via"));
                        Ui.nadaSelesai(this, Ui.NADA_KIRIM_APK);
                    } catch (Exception e) {
                        Toast.makeText(this, "Gagal: " + e.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Gagal: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    void hapus(ApplicationInfo a) {
        paketMenungguHapus = a.packageName;
        try {
            Intent hapus = new Intent(Intent.ACTION_DELETE,
                    Uri.parse("package:" + a.packageName));
            startActivity(hapus);
        } catch (Exception e) {
            paketMenungguHapus = null;
            Toast.makeText(this, "Gagal: " + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    void cadangkan(ApplicationInfo a) {
        Toast.makeText(this, "Mencadangkan " + namaUnderscore(a) + "...",
                Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File folder = new File(Environment.getExternalStorageDirectory(),
                        "PlaProjects/Backup_Aplikasi");
                folder.mkdirs();
                File tujuan = new File(folder, namaUnderscore(a) + ".apk");
                salin(new File(a.sourceDir), tujuan);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Berhasil dicadangkan ke:\n"
                                    + tujuan.getAbsolutePath(),
                            Toast.LENGTH_LONG).show();
                    Ui.nadaSelesai(this, Ui.NADA_APLIKASI);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Gagal: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    static void salin(File dari, File ke) throws java.io.IOException {
        try (InputStream masuk = new FileInputStream(dari);
             OutputStream keluar = new FileOutputStream(ke)) {
            byte[] penyangga = new byte[65536];
            int n;
            while ((n = masuk.read(penyangga)) > 0) keluar.write(penyangga, 0, n);
        }
    }
}
