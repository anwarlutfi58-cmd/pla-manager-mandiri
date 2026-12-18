package com.pla.manajermandiri;
import android.app.*;
import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
/** Manajer aplikasi: daftar, buka, copot, cadangkan APK. */
public class AplikasiActivity extends Activity {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Aplikasi");
        setContentView(Ui.layar(this, isi));
        new Thread(() -> {
            List<ApplicationInfo> daftar = getPackageManager()
                    .getInstalledApplications(PackageManager.GET_META_DATA);
            daftar.sort(Comparator.comparing(a ->
                    getPackageManager().getApplicationLabel(a).toString().toLowerCase()));
            runOnUiThread(() -> {
                Ui.teks(this, isi, daftar.size() + " aplikasi");
                for (ApplicationInfo a : daftar) {
                    String nama = getPackageManager().getApplicationLabel(a).toString();
                    Button btn = Ui.tombol(this, isi, nama, v -> menu(a, nama));
                    btn.setContentDescription(nama + ", ketuk untuk pilihan");
                }
            });
        }).start();
    }
    void menu(ApplicationInfo a, String nama) {
        String[] menu = {"Buka", "Copot pemasangan", "Cadangkan APK"};
        new AlertDialog.Builder(this).setTitle(nama)
                .setItems(menu, (d, w) -> {
                    if (w == 0) {
                        Intent i = getPackageManager().getLaunchIntentForPackage(a.packageName);
                        if (i != null) startActivity(i);
                        else Ui.toast(this, "Aplikasi tidak bisa dibuka");
                    } else if (w == 1) {
                        startActivity(new Intent(Intent.ACTION_DELETE,
                                Uri.parse("package:" + a.packageName)));
                    } else new Thread(() -> {
                        try {
                            File folder = new File(Environment.getExternalStorageDirectory(),
                                    "PlaMandiri/cadangan-apk");
                            folder.mkdirs();
                            File tujuan = new File(folder, a.packageName + ".apk");
                            Files.copy(new File(a.sourceDir).toPath(), tujuan.toPath(),
                                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            runOnUiThread(() -> {
                                Ui.toast(this, "APK dicadangkan " + tujuan.getAbsolutePath());
                                Ui.nadaSelesai(this);
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
                        }
                    }).start();
                }).show();
    }
}
