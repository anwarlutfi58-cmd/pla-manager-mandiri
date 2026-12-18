package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.widget.Button;
import android.widget.LinearLayout;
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

/**
 * Manajer aplikasi persis pla-Manager lama: hitungan "N aplikasi
 * terinstal", tombol Urutkan Aplikasi (dialog 6 pilihan lama),
 * Segarkan, tab SEMUA / DIUNDUH (ditambah BUAT APK bila prefs
 * tampil_buat_apk menyala), butir nama + nama paket, ketuk membuka
 * dialog Buka / Bagikan / Hapus / Cadangkan / Tutup. Cadangan masuk
 * PlaProjects/Backup_Aplikasi/<nama>.apk dengan toast lama.
 * Nol pustaka: hanya Android bawaan.
 */
public class AplikasiActivity extends Activity {
    LinearLayout isi;
    List<ApplicationInfo> semua = new ArrayList<>();
    List<ApplicationInfo> diunduh = new ArrayList<>();
    int tab = 0; // 0 SEMUA, 1 DIUNDUH
    boolean pertamaResume = true;
    String paketMenungguHapus = null;

    // Dialog Hapus sistem tidak mengembalikan hasil; selesainya
    // didengar lewat siaran ACTION_PACKAGE_REMOVED yang cocok dengan
    // paket yang diminta dihapus (EXTRA_REPLACING = pembaruan, bukan
    // penghapusan). Batal di dialog sistem = tidak ada nada.
    final BroadcastReceiver penerimaHapus = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            String paket = i.getData() != null ? i.getData().getSchemeSpecificPart() : null;
            if (!i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                    && paket != null && paket.equals(paketMenungguHapus)) {
                paketMenungguHapus = null;
                Ui.nadaSelesai(AplikasiActivity.this);
                muat(false);
            }
        }
    };

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        IntentFilter saring = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        saring.addDataScheme("package");
        if (android.os.Build.VERSION.SDK_INT >= 33)
            registerReceiver(penerimaHapus, saring, Context.RECEIVER_NOT_EXPORTED);
        else
            registerReceiver(penerimaHapus, saring);
        gambar();
        muat(false);
    }

    protected void onDestroy() {
        try { unregisterReceiver(penerimaHapus); } catch (Exception ignored) {}
        super.onDestroy();
    }

    protected void onResume() {
        super.onResume();
        if (pertamaResume) { pertamaResume = false; return; }
        // Daftar ditanya ulang di latar; tampilan hanya ditukar bila
        // himpunan paket benar-benar berubah.
        new Thread(() -> {
            List<ApplicationInfo> segar =
                    getPackageManager().getInstalledApplications(0);
            Set<String> lama = new HashSet<>(), baru = new HashSet<>();
            for (ApplicationInfo a : semua) lama.add(a.packageName);
            for (ApplicationInfo a : segar) baru.add(a.packageName);
            if (!lama.equals(baru)) {
                pisah(segar);
                runOnUiThread(this::gambar);
            }
        }).start();
    }

    void pisah(List<ApplicationInfo> daftar) {
        semua = daftar;
        diunduh = new ArrayList<>();
        for (ApplicationInfo a : daftar)
            if ((a.flags & ApplicationInfo.FLAG_SYSTEM) == 0) diunduh.add(a);
    }

    void muat(boolean dariTombol) {
        int sebelum = semua.size();
        new Thread(() -> {
            pisah(getPackageManager().getInstalledApplications(0));
            runOnUiThread(() -> {
                gambar();
                if (dariTombol) {
                    int tambah = semua.size() - sebelum;
                    Toast.makeText(this, tambah > 0
                            ? "Disegarkan — " + tambah + " aplikasi baru ditemukan"
                            : "Disegarkan", Toast.LENGTH_SHORT).show();
                    Ui.nadaSelesai(this);
                }
            });
        }).start();
    }

    int urut() {
        int u = Ui.prefs(this).getInt("urut_aplikasi", 0);
        return u < 0 || u > 5 ? 0 : u;
    }

    List<ApplicationInfo> terurut(List<ApplicationInfo> sumber) {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> hasil = new ArrayList<>(sumber);
        // Kunci urut dihitung sekali per aplikasi, bukan tiap banding.
        Map<String, String> nama = new HashMap<>();
        Map<String, Long> kunci = new HashMap<>();
        int u = urut();
        for (ApplicationInfo a : hasil) {
            nama.put(a.packageName, pm.getApplicationLabel(a).toString().toLowerCase());
            long k = 0;
            if (u == 2 || u == 3) {
                try { k = pm.getPackageInfo(a.packageName, 0).lastUpdateTime; }
                catch (Exception ignored) {}
            } else if (u == 4 || u == 5) {
                k = new File(a.sourceDir).length();
            }
            kunci.put(a.packageName, k);
        }
        Comparator<ApplicationInfo> bandingNama = Comparator.comparing(
                a -> nama.getOrDefault(a.packageName, ""));
        switch (u) {
            case 1: hasil.sort(bandingNama.reversed()); break;
            case 2: case 4:
                hasil.sort(Comparator.comparingLong(
                        (ApplicationInfo a) -> kunci.getOrDefault(a.packageName, 0L))
                        .reversed().thenComparing(bandingNama));
                break;
            case 3: case 5:
                hasil.sort(Comparator.comparingLong(
                        (ApplicationInfo a) -> kunci.getOrDefault(a.packageName, 0L))
                        .thenComparing(bandingNama));
                break;
            default: hasil.sort(bandingNama);
        }
        return hasil;
    }

    void gambar() {
        isi.removeAllViews();
        List<ApplicationInfo> kini = tab == 1 ? diunduh : semua;
        TextView hitung = Ui.teks(this, isi, kini.size() + " aplikasi terinstal");
        hitung.setContentDescription(kini.size() + " aplikasi terinstal");
        Ui.tombol(this, isi, "Urutkan Aplikasi", v -> dialogUrut());
        Ui.tombol(this, isi, "Segarkan", v -> muat(true));
        tabTombol("SEMUA", 0);
        tabTombol("DIUNDUH", 1);
        if (Ui.prefs(this).getBoolean("tampil_buat_apk", false))
            Ui.tombol(this, isi, "BUAT APK", v ->
                    startActivity(new Intent(this, PembuatActivity.class)));
        PackageManager pm = getPackageManager();
        for (ApplicationInfo a : terurut(kini)) {
            String nama = pm.getApplicationLabel(a).toString();
            Button btn = Ui.tombol(this, isi, nama + "\n" + a.packageName,
                    v -> dialogAksi(a, nama));
            btn.setContentDescription(nama + ", " + a.packageName);
        }
        Ui.tombol(this, isi, "Kembali", v -> finish());
    }

    void tabTombol(String label, int nomor) {
        Button btn = Ui.tombol(this, isi, label, v -> { tab = nomor; gambar(); });
        btn.setContentDescription(label + (tab == nomor ? ", terpilih" : ""));
    }

    void dialogUrut() {
        String[] pilihan = {"Nama (A-Z)", "Nama (Z-A)", "Waktu Instal (Terbaru)",
                "Waktu Instal (Terlama)", "Ukuran (Terbesar)", "Ukuran (Terkecil)"};
        new AlertDialog.Builder(this).setTitle("Urutkan Aplikasi")
                .setSingleChoiceItems(pilihan, urut(), (d, w) -> {
                    Ui.prefs(this).edit().putInt("urut_aplikasi", w).apply();
                    d.dismiss();
                    gambar();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void dialogAksi(ApplicationInfo a, String nama) {
        String[] menu = {"Buka", "Bagikan", "Hapus", "Cadangkan"};
        new AlertDialog.Builder(this).setTitle(nama)
                .setItems(menu, (d, w) -> {
                    if (w == 0) {
                        Intent i = getPackageManager()
                                .getLaunchIntentForPackage(a.packageName);
                        if (i != null) startActivity(i);
                        else Ui.toast(this, "Tidak bisa dibuka");
                    } else if (w == 1) {
                        bagikan(a, nama);
                    } else if (w == 2) {
                        paketMenungguHapus = a.packageName;
                        startActivity(new Intent(Intent.ACTION_DELETE,
                                Uri.parse("package:" + a.packageName)));
                    } else {
                        cadangkan(a, nama);
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    File folderCadangan() {
        File f = new File(Environment.getExternalStorageDirectory(),
                "PlaProjects/Backup_Aplikasi");
        f.mkdirs();
        return f;
    }

    void salin(File dari, File ke) throws Exception {
        try (InputStream masuk = new FileInputStream(dari);
             OutputStream keluar = new FileOutputStream(ke)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
        }
    }

    void cadangkan(ApplicationInfo a, String nama) {
        String namaBerkas = nama.replace(" ", "_");
        File tujuan = new File(folderCadangan(), namaBerkas + ".apk");
        Toast.makeText(this, "Mencadangkan " + namaBerkas + "...",
                Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                salin(new File(a.sourceDir), tujuan);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Berhasil dicadangkan ke:\n"
                            + tujuan.getAbsolutePath(), Toast.LENGTH_LONG).show();
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }

    void bagikan(ApplicationInfo a, String nama) {
        // Tanpa FileProvider (nol pustaka, manifest tidak diubah): APK
        // disalin ke folder cadangan publik yang sama supaya aplikasi
        // penerima bisa membacanya, lalu dibagikan dari sana.
        String namaBerkas = nama.replace(" ", "_");
        File tujuan = new File(folderCadangan(), namaBerkas + ".apk");
        new Thread(() -> {
            try {
                salin(new File(a.sourceDir), tujuan);
                runOnUiThread(() -> {
                    try {
                        // Uri berkas publik: longgarkan pemeriksaan
                        // StrictMode supaya tidak melempar
                        // FileUriExposedException.
                        android.os.StrictMode.setVmPolicy(
                                new android.os.StrictMode.VmPolicy.Builder().build());
                        Intent kirim = new Intent(Intent.ACTION_SEND);
                        kirim.setType("application/vnd.android.package-archive");
                        kirim.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(tujuan));
                        kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(kirim, "Bagikan APK via"));
                        Ui.nadaSelesai(this);
                    } catch (Exception e) {
                        Ui.toast(this, "Gagal: " + e.getMessage());
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
}
