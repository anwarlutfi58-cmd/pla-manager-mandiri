package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

/**
 * PLA PDF — pembaca PDF bawaan, persis pla-Manager lama, nol pustaka:
 * halaman digambar PdfRenderer bawaan Android, teks diambil mesin
 * sendiri (MesinBerkas) dan dibuka di PLA Teks.
 *
 * PDF terkunci kata sandi BENAR-BENAR dibuka di sini: deteksi dari
 * /Encrypt di trailer sungguhan, kata sandi dipakai mendekripsi
 * (RC4/AES Standard Security di MesinBerkas), hasil dekripsi ditulis
 * ke cache lalu digambar. Kata sandi kosong dicoba dulu diam-diam
 * (PDF berenkripsi tanpa kata sandi pengguna terbuka langsung,
 * persis lama). Batal pada dialog kata sandi menutup layar.
 */
public class PdfReaderActivity extends Activity {
    private TextView tvJudul, tvInfo, tvStatus;
    private ImageView ivHalaman;
    private Button btnSebelumnya, btnBerikutnya;

    private File berkas;
    private String namaBerkas = "dokumen.pdf";
    private PdfRenderer renderer;
    private ParcelFileDescriptor deskriptor;
    private int jumlahHalaman = 0;
    private int halamanKini = 0;
    private float perbesaran = 1.0f;
    private int putaran = 0;
    private boolean kataSandiDitanyakan = false;
    private boolean hancur = false;
    /** Byte PDF yang sudah terbuka (hasil dekripsi bila terkunci). */
    private byte[] byteTerbuka;

    private final Object kunciRender = new Object();
    private volatile int tokenRender = 0;
    private Bitmap bitmapTampil;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        isi.setPadding(pad, pad, pad, pad);

        tvJudul = new TextView(this);
        tvJudul.setText("PLA PDF");
        tvJudul.setContentDescription("PLA PDF");
        tvJudul.setTextSize(18);
        tvJudul.setTypeface(Typeface.DEFAULT_BOLD);
        isi.addView(tvJudul);

        tvInfo = new TextView(this);
        tvInfo.setText("");
        tvInfo.setTextSize(15);
        isi.addView(tvInfo);

        tvStatus = new TextView(this);
        tvStatus.setText("");
        tvStatus.setTextSize(13);
        isi.addView(tvStatus);

        ivHalaman = new ImageView(this);
        ivHalaman.setContentDescription("Halaman PDF");
        ivHalaman.setAdjustViewBounds(true);
        HorizontalScrollView gulirMendatar = new HorizontalScrollView(this);
        gulirMendatar.addView(ivHalaman);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(gulirMendatar);
        isi.addView(gulir, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout baris1 = barisTombol(isi);
        btnSebelumnya = tombolBaris(baris1, "Sebelumnya", "Halaman sebelumnya",
                v -> keHalaman(halamanKini - 1));
        btnBerikutnya = tombolBaris(baris1, "Berikutnya", "Halaman berikutnya",
                v -> keHalaman(halamanKini + 1));

        LinearLayout baris2 = barisTombol(isi);
        tombolBaris(baris2, "Perbesar", "Perbesar tampilan halaman", v -> {
            perbesaran = Math.min(3.5f, perbesaran * 1.5f);
            umumkan("Perbesaran " + formatPerbesaran() + " kali");
            gambarHalaman();
        });
        tombolBaris(baris2, "Perkecil", "Perkecil tampilan halaman", v -> {
            perbesaran = Math.max(0.7f, perbesaran / 1.5f);
            umumkan("Perbesaran " + formatPerbesaran() + " kali");
            gambarHalaman();
        });
        tombolBaris(baris2, "Putar", "Putar halaman 90 derajat", v -> {
            putaran = (putaran + 90) % 360;
            umumkan("Halaman diputar, arah sekarang " + putaran + " derajat");
            gambarHalaman();
        });
        tombolBaris(baris2, "Lompat", "Lompat ke halaman tertentu",
                v -> dialogLompat());

        LinearLayout baris3 = barisTombol(isi);
        tombolBaris(baris3, "Baca Teks Halaman Ini",
                "Baca teks halaman ini di PLA Teks", v -> bacaTeks(true));
        tombolBaris(baris3, "Baca Semua Teks",
                "Baca teks seluruh dokumen di PLA Teks", v -> bacaTeks(false));

        LinearLayout baris4 = barisTombol(isi);
        tombolBaris(baris4, "Bagikan", "Bagikan berkas PDF ini", v -> bagikan());
        tombolBaris(baris4, "Buka di Aplikasi Lain",
                "Buka PDF ini dengan aplikasi lain", v -> bukaDiAplikasiLain());
        tombolBaris(baris4, "Kembali", "Kembali, tutup pembaca PDF",
                v -> finish());

        setContentView(isi);
        tentukanSumber();
    }

    private int dp(int nilai) {
        return Math.round(nilai * getResources().getDisplayMetrics().density);
    }

    private LinearLayout barisTombol(LinearLayout induk) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        induk.addView(baris, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return baris;
    }

    private Button tombolBaris(LinearLayout baris, String label, String deskripsi,
                               View.OnClickListener klik) {
        Button tombol = new Button(this);
        tombol.setText(label);
        tombol.setContentDescription(deskripsi);
        WarnaAksen.terapkan(this, tombol);
        tombol.setOnClickListener(klik);
        baris.addView(tombol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return tombol;
    }

    protected void onDestroy() {
        hancur = true;
        tokenRender++;
        synchronized (kunciRender) {
            try { if (renderer != null) renderer.close(); } catch (Exception ignored) {}
            renderer = null;
            try { if (deskriptor != null) deskriptor.close(); } catch (Exception ignored) {}
            deskriptor = null;
        }
        if (bitmapTampil != null) { bitmapTampil.recycle(); bitmapTampil = null; }
        super.onDestroy();
    }

    // ===== Sumber berkas: extra "path"/"file_path" atau intent.data =====
    private void tentukanSumber() {
        String path = getIntent().getStringExtra("path");
        if (path == null) path = getIntent().getStringExtra("file_path");
        if (path != null && !path.trim().isEmpty()) {
            berkas = new File(path);
            namaBerkas = berkas.getName();
            tvJudul.setText(namaBerkas);
            tvJudul.setContentDescription(namaBerkas);
            muat("");
            return;
        }
        Uri uri = getIntent().getData();
        if (uri == null) {
            Object aliran = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
            if (aliran instanceof Uri) uri = (Uri) aliran;
        }
        if (uri != null) {
            final Uri sumber = uri;
            status("Menyiapkan berkas PDF...");
            new Thread(() -> {
                File salinan = salinUriKeCache(sumber);
                runOnUiThread(() -> {
                    if (hancur) return;
                    if (salinan == null) {
                        gagalDanTutup("Berkas PDF tidak bisa dibaca dari aplikasi pengirim.");
                        return;
                    }
                    berkas = salinan;
                    namaBerkas = salinan.getName().replaceFirst("^pla_pdf_", "");
                    tvJudul.setText(namaBerkas);
                    tvJudul.setContentDescription(namaBerkas);
                    muat("");
                });
            }).start();
            return;
        }
        gagalDanTutup("Tidak ada berkas PDF yang diberikan untuk dibuka.");
    }

    private File salinUriKeCache(Uri uri) {
        try {
            String nama = namaTampil(uri);
            if (nama == null || nama.isEmpty()) nama = "dokumen.pdf";
            String aman = nama.replaceAll("[\\\\/:*?\"<>|]", "_");
            File tujuan = new File(getCacheDir(), "pla_pdf_" + aman);
            try (InputStream masuk = getContentResolver().openInputStream(uri);
                 OutputStream keluar = new FileOutputStream(tujuan)) {
                if (masuk == null) return null;
                byte[] buf = new byte[8192];
                int n;
                while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
            }
            return tujuan;
        } catch (Exception e) {
            return null;
        }
    }

    private String namaTampil(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {}
        return null;
    }

    // ===== Buka dokumen (dengan jalur kata sandi sungguhan) =====
    private void muat(String kataSandi) {
        if (berkas == null) return;
        status("Membuka " + namaBerkas + "...");
        new Thread(() -> {
            byte[] terbuka = null;
            boolean terkunci = false;
            String galat = null;
            try {
                byte[] mentah = Files.readAllBytes(berkas.toPath());
                terkunci = MesinBerkas.pdfTerkunci(mentah);
                terbuka = terkunci
                        ? MesinBerkas.dekripsiPdf(mentah, kataSandi) : mentah;
            } catch (MesinBerkas.SandiSalahException e) {
                galat = "sandi";
            } catch (Throwable t) {
                galat = "gagal";
            }
            final byte[] terbukaAkhir = terbuka;
            final boolean terkunciAkhir = terkunci;
            final String galatAkhir = galat;
            runOnUiThread(() -> {
                if (hancur) return;
                if ("sandi".equals(galatAkhir)) {
                    status("");
                    dialogKataSandi(kataSandiDitanyakan
                            ? "Kata sandi salah — PDF ini belum bisa dibuka. Coba lagi, atau batalkan."
                            : null);
                } else if (terbukaAkhir == null) {
                    gagalDanTutup("PDF tidak bisa dibuka — berkasnya mungkin rusak atau bukan PDF yang sah.");
                } else {
                    byteTerbuka = terbukaAkhir;
                    bukaRenderer(terbukaAkhir, terkunciAkhir);
                }
            });
        }).start();
    }

    private void bukaRenderer(byte[] terbuka, boolean hasilDekripsi) {
        new Thread(() -> {
            PdfRenderer hasil = null;
            ParcelFileDescriptor pfd = null;
            String galat = null;
            try {
                File untukRenderer = berkas;
                if (hasilDekripsi && terbuka != null) {
                    // Hasil dekripsi: gambar dari salinan cache terbuka.
                    untukRenderer = new File(getCacheDir(),
                            "pla_pdf_terbuka_" + berkas.getName());
                    Files.write(untukRenderer.toPath(), terbuka);
                }
                pfd = ParcelFileDescriptor.open(untukRenderer,
                        ParcelFileDescriptor.MODE_READ_ONLY);
                hasil = new PdfRenderer(pfd);
                if (hasil.getPageCount() <= 0) {
                    galat = "kosong";
                    try { hasil.close(); } catch (Exception ignored) {}
                    try { pfd.close(); } catch (Exception ignored) {}
                    hasil = null; pfd = null;
                }
            } catch (Throwable t) {
                galat = "gagal";
                try { if (hasil != null) hasil.close(); } catch (Exception ignored) {}
                try { if (pfd != null) pfd.close(); } catch (Exception ignored) {}
                hasil = null; pfd = null;
            }
            final PdfRenderer rendererBaru = hasil;
            final ParcelFileDescriptor pfdBaru = pfd;
            final String galatAkhir = galat;
            runOnUiThread(() -> {
                if (hancur) {
                    try { if (rendererBaru != null) rendererBaru.close(); } catch (Exception ignored) {}
                    try { if (pfdBaru != null) pfdBaru.close(); } catch (Exception ignored) {}
                    return;
                }
                if (rendererBaru != null) {
                    renderer = rendererBaru;
                    deskriptor = pfdBaru;
                    jumlahHalaman = renderer.getPageCount();
                    halamanKini = 0;
                    status("");
                    umumkan("Terbuka " + namaBerkas + ", " + jumlahHalaman
                            + " halaman. Halaman 1 dari " + jumlahHalaman + ".");
                    gambarHalaman();
                } else if ("kosong".equals(galatAkhir)) {
                    gagalDanTutup("PDF ini tidak mempunyai halaman.");
                } else {
                    gagalDanTutup("PDF tidak bisa dibuka — berkasnya mungkin rusak atau bukan PDF yang sah.");
                }
            });
        }).start();
    }

    private void dialogKataSandi(String pesanGalat) {
        kataSandiDitanyakan = true;
        EditText kolom = new EditText(this);
        kolom.setHint("Kata sandi PDF");
        kolom.setContentDescription("Kata sandi untuk membuka PDF ini");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        kolom.setSingleLine(true);
        AlertDialog.Builder pembangun = new AlertDialog.Builder(this)
                .setTitle("PDF Terkunci Kata Sandi")
                .setView(kolom)
                .setPositiveButton("Buka",
                        (d, w) -> muat(kolom.getText().toString()))
                .setNegativeButton("Batal", (d, w) -> {
                    if (renderer == null) finish();
                });
        if (pesanGalat != null) pembangun.setMessage(pesanGalat);
        pembangun.show();
    }

    // ===== Navigasi & gambar halaman =====
    private void keHalaman(int indeks) {
        if (renderer == null || jumlahHalaman <= 0) return;
        int tujuan = Math.max(0, Math.min(jumlahHalaman - 1, indeks));
        if (tujuan == halamanKini) { perbaruiInfo(true); return; }
        halamanKini = tujuan;
        gambarHalaman();
    }

    private void dialogLompat() {
        if (jumlahHalaman <= 0) return;
        EditText kolom = new EditText(this);
        kolom.setHint("Nomor halaman, 1 sampai " + jumlahHalaman);
        kolom.setContentDescription("Nomor halaman tujuan, 1 sampai " + jumlahHalaman);
        kolom.setInputType(InputType.TYPE_CLASS_NUMBER);
        kolom.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Lompat ke Halaman")
                .setMessage("Dokumen ini mempunyai " + jumlahHalaman
                        + " halaman. Sekarang halaman " + (halamanKini + 1) + ".")
                .setView(kolom)
                .setPositiveButton("Pergi", (d, w) -> {
                    try {
                        int n = Integer.parseInt(kolom.getText().toString().trim());
                        keHalaman(n - 1);
                    } catch (Exception e) {
                        toast("Nomor halamannya tidak terbaca.");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void perbaruiInfo(boolean umumkan) {
        String label = jumlahHalaman > 0
                ? "Halaman " + (halamanKini + 1) + " dari " + jumlahHalaman : "";
        tvInfo.setText(label);
        ivHalaman.setContentDescription(label.isEmpty() ? "Halaman PDF" : label);
        btnSebelumnya.setEnabled(halamanKini > 0);
        btnBerikutnya.setEnabled(halamanKini < jumlahHalaman - 1);
        if (umumkan && !label.isEmpty()) umumkan(label);
    }

    private void gambarHalaman() {
        if (renderer == null || jumlahHalaman <= 0) return;
        final int token = ++tokenRender;
        final int indeks = halamanKini;
        final float zoom = perbesaran;
        final int rotasi = putaran;
        perbaruiInfo(true);
        status("Memuat halaman " + (indeks + 1) + "...");
        new Thread(() -> {
            Bitmap bmp = null;
            synchronized (kunciRender) {
                if (token == tokenRender && renderer != null && !hancur)
                    bmp = gambarSatuHalaman(indeks, zoom, rotasi);
            }
            final Bitmap hasil = bmp;
            runOnUiThread(() -> {
                if (hancur || token != tokenRender) {
                    if (hasil != null) hasil.recycle();
                    return;
                }
                status("");
                if (hasil == null) {
                    toast("Halaman ini tidak bisa digambar — coba perkecil perbesaran.");
                    return;
                }
                Bitmap lama = bitmapTampil;
                bitmapTampil = hasil;
                ivHalaman.setImageBitmap(hasil);
                if (lama != null && lama != hasil) lama.recycle();
            });
        }).start();
    }

    /** Gambar satu halaman selebar layar kali perbesaran (batas lama:
     * tinggi bitmap maks 4200, ketajaman diturunkan bila kehabisan memori). */
    private Bitmap gambarSatuHalaman(int indeks, float zoom, int rotasi) {
        PdfRenderer.Page halaman = null;
        try {
            halaman = renderer.openPage(indeks);
            int lebarLayar = Math.max(320,
                    getResources().getDisplayMetrics().widthPixels);
            // dpi lama: lebarLayar*zoom / (lebarHalamanPt/72), dibatasi 36..300.
            double dpi = (lebarLayar * zoom) / (halaman.getWidth() / 72.0);
            double tinggiPx = halaman.getHeight() / 72.0 * dpi;
            if (tinggiPx > 4200) dpi *= 4200 / tinggiPx;
            dpi = Math.max(36, Math.min(300, dpi));
            int lebar = Math.max(64, (int) Math.round(halaman.getWidth() / 72.0 * dpi));
            int tinggi = Math.max(64, (int) Math.round(halaman.getHeight() / 72.0 * dpi));
            Bitmap bmp;
            try {
                bmp = Bitmap.createBitmap(lebar, tinggi, Bitmap.Config.ARGB_8888);
            } catch (OutOfMemoryError oom) {
                bmp = Bitmap.createBitmap(Math.max(64, (int) (lebar * 0.55f)),
                        Math.max(64, (int) (tinggi * 0.55f)), Bitmap.Config.ARGB_8888);
            }
            new Canvas(bmp).drawColor(Color.WHITE);
            halaman.render(bmp, null, null,
                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            if (rotasi != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotasi);
                Bitmap diputar = Bitmap.createBitmap(bmp, 0, 0,
                        bmp.getWidth(), bmp.getHeight(), m, true);
                if (diputar != bmp) bmp.recycle();
                bmp = diputar;
            }
            return bmp;
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (halaman != null) halaman.close(); } catch (Exception ignored) {}
        }
    }

    // ===== Baca teks: ekstrak per halaman, buka di PLA Teks =====
    private void bacaTeks(boolean halamanIniSaja) {
        if (renderer == null || byteTerbuka == null) return;
        final int indeks = halamanKini;
        status(halamanIniSaja
                ? "Mengambil teks halaman " + (indeks + 1) + "..."
                : "Mengambil teks seluruh dokumen...");
        new Thread(() -> {
            String teks = null;
            boolean gagal = false;
            try {
                synchronized (kunciRender) {
                    List<String> perHalaman =
                            MesinBerkas.ekstrakTeksPdfPerHalaman(byteTerbuka);
                    if (halamanIniSaja) {
                        teks = indeks < perHalaman.size()
                                ? perHalaman.get(indeks) : "";
                    } else {
                        StringBuilder sb = new StringBuilder();
                        for (String halaman : perHalaman) {
                            if (halaman.isEmpty()) continue;
                            if (sb.length() > 0) sb.append('\n');
                            sb.append(halaman);
                        }
                        teks = sb.toString();
                    }
                }
            } catch (Throwable t) {
                gagal = true;
            }
            final String hasil = teks == null ? "" : teks;
            final boolean gagalAkhir = gagal;
            runOnUiThread(() -> {
                if (hancur) return;
                status("");
                if (gagalAkhir) {
                    toast("Teks PDF ini tidak bisa diambil.");
                    return;
                }
                if (hasil.trim().isEmpty()) {
                    new AlertDialog.Builder(this)
                            .setTitle("Tidak Ada Teks")
                            .setMessage(halamanIniSaja
                                    ? "Halaman ini tidak mempunyai teks yang bisa dibaca — kemungkinan isinya gambar atau hasil pindaian (scan). Halaman tetap bisa dilihat tampilannya di layar pembaca ini."
                                    : "Dokumen ini tidak mempunyai teks yang bisa dibaca — kemungkinan seluruh isinya gambar atau hasil pindaian (scan), bukan teks. Halaman-halamannya tetap bisa dilihat tampilannya di layar pembaca ini.")
                            .setPositiveButton("Tutup", null)
                            .show();
                    return;
                }
                try {
                    String dasar = namaBerkas;
                    if (dasar.endsWith(".pdf")) dasar = dasar.substring(0, dasar.length() - 4);
                    else if (dasar.endsWith(".PDF")) dasar = dasar.substring(0, dasar.length() - 4);
                    if (dasar.isEmpty()) dasar = "dokumen";
                    String akhiran = halamanIniSaja
                            ? "_halaman_" + (indeks + 1) : "_teks";
                    File berkasKerja = new File(getCacheDir(),
                            "pla_pdf_" + dasar + akhiran + ".txt");
                    Files.write(berkasKerja.toPath(),
                            hasil.getBytes(StandardCharsets.UTF_8));
                    umumkan("Teks dibuka di PLA Teks.");
                    Intent i = new Intent(this, TeksActivity.class);
                    i.putExtra("path", berkasKerja.getAbsolutePath());
                    startActivity(i);
                } catch (Throwable t) {
                    toast("Teks tidak bisa dibuka di PLA Teks.");
                }
            });
        }).start();
    }

    // ===== Bagikan / buka di aplikasi lain (provider persis lama) =====

    /**
     * Uri FileProvider buatan sendiri: authority ${applicationId}.provider
     * dengan akar root_semua (root-path ".", persis file_paths lama yang
     * ditambah kelompok lain), jadi jalurnya adalah jalur mutlak berkas.
     */
    static Uri uriPenyedia(Context konteks, File berkas) {
        // Penyedia ${applicationId}.provider (Ui.PenyediaBerkas)
        // membaca jalur mutlak langsung dari Uri.
        return Ui.uriBerkas(konteks, berkas);
    }

    /** Bagikan berkas persis ShareHelper lama. */
    static void bagikanBerkas(Activity aktivitas, File berkas, String mime) {
        try {
            Uri uri = uriPenyedia(aktivitas, berkas);
            Intent kirim = new Intent(Intent.ACTION_SEND);
            kirim.setType(mime);
            kirim.putExtra(Intent.EXTRA_STREAM, uri);
            kirim.setClipData(ClipData.newUri(
                    aktivitas.getContentResolver(), "File", uri));
            kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            aktivitas.startActivity(Intent.createChooser(kirim, "Bagikan File via"));
            Ui.nadaSelesai(aktivitas);
        } catch (Exception e) {
            Toast.makeText(aktivitas, "Gagal membagikan: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void bagikan() {
        if (berkas != null) bagikanBerkas(this, berkas, "application/pdf");
    }

    private void bukaDiAplikasiLain() {
        if (berkas == null) return;
        try {
            Uri uri = uriPenyedia(this, berkas);
            Intent buka = new Intent(Intent.ACTION_VIEW);
            buka.setDataAndType(uri, "application/pdf");
            buka.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(buka, "Buka PDF dengan"));
        } catch (Exception e) {
            toast("Tidak ada aplikasi lain untuk membuka PDF ini.");
        }
    }

    // ===== Utilitas =====
    private String formatPerbesaran() {
        return String.format(new Locale("id", "ID"), "%.1f", perbesaran);
    }

    private void status(String pesan) {
        tvStatus.setText(pesan);
        if (!pesan.isEmpty()) umumkan(pesan);
    }

    private void umumkan(String pesan) {
        try { tvInfo.announceForAccessibility(pesan); } catch (Exception ignored) {}
    }

    private void gagalDanTutup(String pesan) {
        status("");
        new AlertDialog.Builder(this)
                .setTitle("Belum Bisa Dibuka")
                .setMessage(pesan)
                .setPositiveButton("Tutup", (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .show();
    }

    private void toast(String pesan) {
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }
}
