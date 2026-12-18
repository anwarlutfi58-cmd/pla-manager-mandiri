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

/**
 * Manajer aplikasi persis lama: kepala hitungan + ikon Urutkan
 * Aplikasi + ikon Segarkan, tab SEMUA/DIUNDUH (BUAT APK bila saklar
 * tampil_buat_apk menyala), daftar ikon+nama+paket, Kembali menempel
 * di bawah. Urutan memakai preferensi bersama "sort_mode" (0 nama
 * A-Z, 1 Z-A, 2 terbaru, 3 terlama, 4 terbesar, 5 terkecil) — kunci
 * yang sama dipakai halaman berkas. Dialog aksi 4 kolom ikon+label
 * Buka/Bagikan/Hapus/Cadangkan persis lama.
 */
public class AplikasiActivity extends Activity {

    private static final String[] PILIHAN_URUT = {
            "Nama (A-Z)", "Nama (Z-A)", "Terbaru Diinstal",
            "Terlama Diinstal", "Ukuran Terbesar", "Ukuran Terkecil"};

    private TextView tvHitungan;
    private ImageButton btnSegarkan;
    private LinearLayout barisTab, wadahDaftar;
    private final List<ApplicationInfo> semua = new ArrayList<>();
    private final List<ApplicationInfo> diunduh = new ArrayList<>();
    private final Map<String, String> namaPaket = new HashMap<>();
    private int tab = 0; // 0 SEMUA, 1 DIUNDUH
    private boolean pertamaResume = true;
    private boolean memuat;
    private String paketMenungguHapus;

    // Selesai hapus didengar lewat ACTION_PACKAGE_REMOVED yang cocok;
    // EXTRA_REPLACING adalah pembaruan, bukan penghapusan. Batal di
    // dialog sistem = tidak ada nada.
    private final BroadcastReceiver penerimaHapus = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            String paket = i.getData() != null
                    ? i.getData().getSchemeSpecificPart() : null;
            if (!i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                    && paket != null && paket.equals(paketMenungguHapus)) {
                paketMenungguHapus = null;
                Ui.nadaSelesai(AplikasiActivity.this);
                muat(false);
            }
        }
    };

    private int dp(float nilai) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, nilai, getResources().getDisplayMetrics()));
    }

    private int modeUrut() {
        SharedPreferences p = Ui.prefs(this);
        if (p.contains("sort_mode")) return p.getInt("sort_mode", 0);
        return p.getInt("urut_aplikasi", 0);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Kepala: hitungan | ikon Urutkan | ikon Segarkan.
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setGravity(Gravity.CENTER_VERTICAL);
        kepala.setPadding(dp(12), dp(8), dp(12), dp(8));
        tvHitungan = new TextView(this);
        tvHitungan.setText("0 aplikasi");
        tvHitungan.setContentDescription("0 aplikasi");
        tvHitungan.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvHitungan.setTypeface(Typeface.DEFAULT_BOLD);
        kepala.addView(tvHitungan, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton btnUrut = tombolIkon(ikonUrut(), "Urutkan Aplikasi", 40);
        btnUrut.setOnClickListener(v -> dialogUrut());
        kepala.addView(btnUrut);
        btnSegarkan = tombolIkon(ikonSegarkan(), "Segarkan", 40);
        btnSegarkan.setOnClickListener(v -> muat(true));
        kepala.addView(btnSegarkan);
        root.addView(kepala);

        barisTab = new LinearLayout(this);
        barisTab.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(barisTab);

        ScrollView gulung = new ScrollView(this);
        wadahDaftar = new LinearLayout(this);
        wadahDaftar.setOrientation(LinearLayout.VERTICAL);
        gulung.addView(wadahDaftar);
        root.addView(gulung, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Kembali menempel di bawah, bukan sesudah ratusan aplikasi.
        Button btnKembali = new Button(this);
        btnKembali.setText("Kembali");
        btnKembali.setAllCaps(false);
        btnKembali.setContentDescription("Kembali");
        WarnaAksen.terapkan(this, btnKembali);
        btnKembali.setOnClickListener(v -> finish());
        root.addView(btnKembali, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        gambarTab();

        IntentFilter saring = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        saring.addDataScheme("package");
        if (android.os.Build.VERSION.SDK_INT >= 33)
            registerReceiver(penerimaHapus, saring, Context.RECEIVER_NOT_EXPORTED);
        else
            registerReceiver(penerimaHapus, saring);
        muat(false);
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(penerimaHapus); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pertamaResume) { pertamaResume = false; return; }
        // Gambar ulang hanya bila himpunan paket berubah.
        new Thread(() -> {
            Set<String> kini = new HashSet<>();
            try {
                for (ApplicationInfo a : getPackageManager()
                        .getInstalledApplications(0)) kini.add(a.packageName);
            } catch (Exception ignored) {}
            Set<String> lama = new HashSet<>();
            synchronized (semua) {
                for (ApplicationInfo a : semua) lama.add(a.packageName);
            }
            if (!kini.equals(lama)) runOnUiThread(() -> muat(false));
        }).start();
    }

    private ImageButton tombolIkon(Bitmap ikon, String deskripsi, int ukuranDp) {
        ImageButton tombol = new ImageButton(this);
        tombol.setImageDrawable(new BitmapDrawable(getResources(), ikon));
        tombol.setContentDescription(deskripsi);
        tombol.setBackground(null);
        tombol.setLayoutParams(new LinearLayout.LayoutParams(dp(ukuranDp), dp(ukuranDp)));
        return tombol;
    }

    private Bitmap ikonUrut() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        float[] lebar = {0.72f, 0.5f, 0.3f};
        for (int i = 0; i < 3; i++) {
            float y = ukuran * (0.26f + i * 0.24f);
            kanvas.drawLine(ukuran * 0.14f, y, ukuran * (0.14f + lebar[i]), y, cat);
        }
        return bmp;
    }

    private Bitmap ikonSegarkan() {
        int ukuran = dp(24);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(WarnaAksen.warna(this));
        cat.setStyle(Paint.Style.STROKE);
        cat.setStrokeWidth(dp(2.5f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        float m = ukuran * 0.16f;
        kanvas.drawArc(m, m, ukuran - m, ukuran - m, -40, 290, false, cat);
        Path kepala = new Path();
        float cx = ukuran * 0.78f, cy = ukuran * 0.2f;
        kepala.moveTo(cx - dp(5), cy - dp(1));
        kepala.lineTo(cx + dp(2), cy - dp(6));
        kepala.lineTo(cx + dp(3), cy + dp(5));
        kepala.close();
        Paint isi = new Paint(Paint.ANTI_ALIAS_FLAG);
        isi.setColor(WarnaAksen.warna(this));
        kanvas.drawPath(kepala, isi);
        return bmp;
    }

    private void gambarTab() {
        barisTab.removeAllViews();
        tambahTab("SEMUA", 0);
        tambahTab("DIUNDUH", 1);
        if (Ui.prefs(this).getBoolean("tampil_buat_apk", false)) {
            Button buat = new Button(this);
            buat.setText("BUAT APK");
            buat.setAllCaps(false);
            buat.setContentDescription("BUAT APK");
            WarnaAksen.terapkan(this, buat);
            buat.setOnClickListener(v -> {
                startActivity(new Intent(this, PembuatActivity.class));
                // Kembali ke tab SEMUA persis lama.
                tab = 0;
                gambarTab();
                tampilkanDaftar();
            });
            barisTab.addView(buat, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private void tambahTab(String label, int nilaiTab) {
        Button tombol = new Button(this);
        tombol.setText(label);
        tombol.setAllCaps(false);
        tombol.setContentDescription(label + (tab == nilaiTab ? ", dipilih" : ""));
        WarnaAksen.terapkan(this, tombol);
        tombol.setOnClickListener(v -> {
            tab = nilaiTab;
            gambarTab();
            tampilkanDaftar();
        });
        barisTab.addView(tombol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void dialogUrut() {
        new AlertDialog.Builder(this)
                .setTitle("Urutkan Aplikasi")
                .setSingleChoiceItems(PILIHAN_URUT,
                        Math.max(0, Math.min(5, modeUrut())), (d, yang) -> {
                            Ui.prefs(this).edit().putInt("sort_mode", yang).apply();
                            d.dismiss();
                            urutkan(semua);
                            urutkan(diunduh);
                            tampilkanDaftar();
                        })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void muat(boolean dariSegarkan) {
        if (memuat) return;
        memuat = true;
        if (dariSegarkan) btnSegarkan.setEnabled(false);
        final int jumlahLama;
        synchronized (semua) { jumlahLama = semua.size(); }
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> hasilSemua = new ArrayList<>();
            List<ApplicationInfo> hasilDiunduh = new ArrayList<>();
            Map<String, String> nama = new HashMap<>();
            try {
                for (ApplicationInfo a : pm.getInstalledApplications(0)) {
                    hasilSemua.add(a);
                    if ((a.flags & ApplicationInfo.FLAG_SYSTEM) == 0)
                        hasilDiunduh.add(a);
                    CharSequence label = pm.getApplicationLabel(a);
                    nama.put(a.packageName, label == null ? a.packageName
                            : label.toString());
                }
            } catch (Exception ignored) {}
            synchronized (semua) {
                semua.clear(); semua.addAll(hasilSemua);
                diunduh.clear(); diunduh.addAll(hasilDiunduh);
                namaPaket.clear(); namaPaket.putAll(nama);
                urutkan(semua);
                urutkan(diunduh);
            }
            runOnUiThread(() -> {
                memuat = false;
                btnSegarkan.setEnabled(true);
                tampilkanDaftar();
                if (dariSegarkan) {
                    int baru = hasilSemua.size() - jumlahLama;
                    Toast.makeText(this, baru > 0
                                    ? "Disegarkan — " + baru + " aplikasi baru ditemukan"
                                    : "Disegarkan",
                            Toast.LENGTH_SHORT).show();
                    Ui.nadaSelesai(this);
                }
            });
        }).start();
    }

    private String nama(ApplicationInfo a) {
        String n = namaPaket.get(a.packageName);
        return n == null ? a.packageName : n;
    }

    private long waktuInstal(ApplicationInfo a) {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(a.packageName, 0);
            return pi.firstInstallTime;
        } catch (Exception e) { return 0; }
    }

    private long ukuranApk(ApplicationInfo a) {
        try { return new File(a.sourceDir).length(); }
        catch (Exception e) { return 0; }
    }

    private void urutkan(List<ApplicationInfo> daftar) {
        Comparator<ApplicationInfo> banding;
        switch (modeUrut()) {
            case 1:
                banding = (x, y) -> nama(y).compareToIgnoreCase(nama(x));
                break;
            case 2:
                banding = (x, y) -> Long.compare(waktuInstal(y), waktuInstal(x));
                break;
            case 3:
                banding = (x, y) -> Long.compare(waktuInstal(x), waktuInstal(y));
                break;
            case 4:
                banding = (x, y) -> Long.compare(ukuranApk(y), ukuranApk(x));
                break;
            case 5:
                banding = (x, y) -> Long.compare(ukuranApk(x), ukuranApk(y));
                break;
            default:
                banding = (x, y) -> nama(x).compareToIgnoreCase(nama(y));
        }
        daftar.sort(banding);
    }

    private void tampilkanDaftar() {
        List<ApplicationInfo> daftar = tab == 1 ? diunduh : semua;
        tvHitungan.setText(daftar.size() + " aplikasi terinstal");
        tvHitungan.setContentDescription(tvHitungan.getText());
        wadahDaftar.removeAllViews();
        PackageManager pm = getPackageManager();
        for (ApplicationInfo a : daftar) {
            LinearLayout baris = new LinearLayout(this);
            baris.setOrientation(LinearLayout.HORIZONTAL);
            baris.setGravity(Gravity.CENTER_VERTICAL);
            baris.setPadding(dp(12), dp(12), dp(12), dp(12));
            baris.setClickable(true);
            baris.setFocusable(true);
            baris.setContentDescription(nama(a) + ", " + a.packageName);
            ImageView ikon = new ImageView(this);
            ikon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            baris.addView(ikon, new LinearLayout.LayoutParams(dp(48), dp(48)));
            // Ikon dimuat di latar supaya daftar ratusan aplikasi
            // tidak berat di utas utama.
            final String paket = a.packageName;
            new Thread(() -> {
                try {
                    Drawable gambar = pm.getApplicationIcon(paket);
                    runOnUiThread(() -> ikon.setImageDrawable(gambar));
                } catch (Exception ignored) {}
            }).start();
            LinearLayout teks = new LinearLayout(this);
            teks.setOrientation(LinearLayout.VERTICAL);
            teks.setPadding(dp(12), 0, 0, 0);
            teks.setImportantForAccessibility(
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            TextView tvNama = new TextView(this);
            tvNama.setText(nama(a));
            tvNama.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            tvNama.setTypeface(Typeface.DEFAULT_BOLD);
            teks.addView(tvNama);
            TextView tvPaket = new TextView(this);
            tvPaket.setText(a.packageName);
            tvPaket.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            teks.addView(tvPaket);
            baris.addView(teks, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            baris.setOnClickListener(v -> dialogAksi(a));
            wadahDaftar.addView(baris);
        }
    }

    // ===== Dialog aksi 4 kolom persis lama =====
    private void dialogAksi(ApplicationInfo a) {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.HORIZONTAL);
        isi.setPadding(dp(8), dp(16), dp(8), dp(8));
        AlertDialog[] pegangan = new AlertDialog[1];
        isi.addView(kolomAksi("Buka", 0xFF4CAF50, () -> {
            buka(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        isi.addView(kolomAksi("Bagikan", 0xFF2196F3, () -> {
            bagikan(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        isi.addView(kolomAksi("Hapus", 0xFFF44336, () -> {
            hapus(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        isi.addView(kolomAksi("Cadangkan", 0xFFFF9800, () -> {
            cadangkan(a);
            if (pegangan[0] != null) pegangan[0].dismiss();
        }));
        pegangan[0] = new AlertDialog.Builder(this)
                .setTitle(nama(a))
                .setView(isi)
                .setNegativeButton("Tutup", null)
                .show();
    }

    private LinearLayout kolomAksi(String label, int warna, Runnable aksi) {
        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        kolom.setGravity(Gravity.CENTER);
        kolom.setClickable(true);
        kolom.setFocusable(true);
        kolom.setContentDescription(label);
        kolom.setPadding(dp(4), dp(8), dp(4), dp(8));
        ImageView ikon = new ImageView(this);
        ikon.setImageDrawable(new BitmapDrawable(getResources(), ikonAksi(label, warna)));
        ikon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        kolom.addView(ikon, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView teks = new TextView(this);
        teks.setText(label);
        teks.setGravity(Gravity.CENTER);
        teks.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        kolom.addView(teks);
        kolom.setOnClickListener(v -> aksi.run());
        kolom.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return kolom;
    }

    private Bitmap ikonAksi(String label, int warna) {
        int ukuran = dp(40);
        Bitmap bmp = Bitmap.createBitmap(ukuran, ukuran, Bitmap.Config.ARGB_8888);
        Canvas kanvas = new Canvas(bmp);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(warna);
        kanvas.drawCircle(ukuran / 2f, ukuran / 2f, ukuran * 0.46f, cat);
        Paint putih = new Paint(Paint.ANTI_ALIAS_FLAG);
        putih.setColor(0xFFFFFFFF);
        putih.setStyle(Paint.Style.STROKE);
        putih.setStrokeWidth(dp(3));
        putih.setStrokeCap(Paint.Cap.ROUND);
        float c = ukuran / 2f, r = ukuran * 0.2f;
        switch (label) {
            case "Buka": {
                Path segitiga = new Path();
                segitiga.moveTo(c - r * 0.6f, c - r);
                segitiga.lineTo(c + r, c);
                segitiga.lineTo(c - r * 0.6f, c + r);
                segitiga.close();
                Paint isiPutih = new Paint(Paint.ANTI_ALIAS_FLAG);
                isiPutih.setColor(0xFFFFFFFF);
                kanvas.drawPath(segitiga, isiPutih);
                break;
            }
            case "Bagikan":
                kanvas.drawLine(c, c + r, c, c - r, putih);
                kanvas.drawLine(c - r * 0.7f, c - r * 0.3f, c, c - r, putih);
                kanvas.drawLine(c + r * 0.7f, c - r * 0.3f, c, c - r, putih);
                kanvas.drawLine(c - r, c + r, c + r, c + r, putih);
                break;
            case "Hapus":
                kanvas.drawLine(c - r, c - r, c + r, c + r, putih);
                kanvas.drawLine(c + r, c - r, c - r, c + r, putih);
                break;
            default: // Cadangkan: panah turun ke alas
                kanvas.drawLine(c, c - r, c, c + r * 0.6f, putih);
                kanvas.drawLine(c - r * 0.7f, c, c, c + r * 0.7f, putih);
                kanvas.drawLine(c + r * 0.7f, c, c, c + r * 0.7f, putih);
                kanvas.drawLine(c - r, c + r, c + r, c + r, putih);
        }
        return bmp;
    }

    private void buka(ApplicationInfo a) {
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

    private String namaUnderscore(ApplicationInfo a) {
        return nama(a).replaceAll("[^A-Za-z0-9]+", "_");
    }

    private void bagikan(ApplicationInfo a) {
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
                        Ui.nadaSelesai(this);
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

    private void hapus(ApplicationInfo a) {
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

    private void cadangkan(ApplicationInfo a) {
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
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Gagal: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private static void salin(File dari, File ke) throws java.io.IOException {
        try (InputStream masuk = new FileInputStream(dari);
             OutputStream keluar = new FileOutputStream(ke)) {
            byte[] penyangga = new byte[65536];
            int n;
            while ((n = masuk.read(penyangga)) > 0) keluar.write(penyangga, 0, n);
        }
    }
}
