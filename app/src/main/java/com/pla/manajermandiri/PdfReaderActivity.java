package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * PLA PDF — pembaca PDF bawaan, persis pla-Manager lama, tetapi nol
 * pustaka: halaman digambar android.graphics.pdf.PdfRenderer bawaan
 * Android, teks diambil MesinBerkas.ekstrakTeksPdf buatan sendiri.
 *
 * Batasan jujur: PdfRenderer tidak mendukung PDF berkatasandi. PDF
 * terkunci menampilkan dialog "PDF Terkunci Kata Sandi" seperti lama,
 * tetapi kata sandi yang dimasukkan tidak bisa dipakai di pembaca
 * bawaan ini — pengguna ditawari membuka lewat aplikasi lain.
 */
public class PdfReaderActivity extends Activity {
    private TextView tvJudul, tvInfo, tvStatus;
    private ImageView ivHalaman;
    private Button btnSebelumnya, btnBerikutnya;

    private File berkas;
    private String namaBerkas = "PLA PDF";
    private PdfRenderer renderer;
    private ParcelFileDescriptor deskriptor;
    private int jumlahHalaman = 0;
    private int halamanKini = 0;
    private float perbesaran = 1.0f;
    private int putaran = 0;
    private boolean terkunci = false;
    private boolean hancur = false;

    private final Object kunciRender = new Object();
    private volatile int tokenRender = 0;
    private Bitmap bitmapTampil;

    private TextToSpeech tts;
    private boolean ttsSiap = false;
    private String teksMenungguBacakan;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);

        tvJudul = Ui.judul(this, isi, "PLA PDF");
        tvInfo = Ui.teks(this, isi, "");
        tvStatus = Ui.teks(this, isi, "");

        ivHalaman = new ImageView(this);
        ivHalaman.setContentDescription("Halaman PDF");
        ivHalaman.setAdjustViewBounds(true);
        isi.addView(ivHalaman);

        btnSebelumnya = Ui.tombol(this, isi, "Sebelumnya",
                v -> keHalaman(halamanKini - 1));
        btnSebelumnya.setContentDescription("Halaman sebelumnya");
        btnBerikutnya = Ui.tombol(this, isi, "Berikutnya",
                v -> keHalaman(halamanKini + 1));
        btnBerikutnya.setContentDescription("Halaman berikutnya");
        Button btnPerbesar = Ui.tombol(this, isi, "Perbesar", v -> {
            perbesaran = Math.min(3.5f, perbesaran * 1.5f);
            umumkan("Perbesaran " + formatPerbesaran() + " kali");
            gambarHalaman();
        });
        btnPerbesar.setContentDescription("Perbesar tampilan halaman");
        Button btnPerkecil = Ui.tombol(this, isi, "Perkecil", v -> {
            perbesaran = Math.max(0.7f, perbesaran / 1.5f);
            umumkan("Perbesaran " + formatPerbesaran() + " kali");
            gambarHalaman();
        });
        btnPerkecil.setContentDescription("Perkecil tampilan halaman");
        Button btnPutar = Ui.tombol(this, isi, "Putar", v -> {
            putaran = (putaran + 90) % 360;
            umumkan("Halaman diputar, arah sekarang " + putaran + " derajat");
            gambarHalaman();
        });
        btnPutar.setContentDescription("Putar halaman 90 derajat");
        Button btnLompat = Ui.tombol(this, isi, "Lompat", v -> dialogLompat());
        btnLompat.setContentDescription("Lompat ke halaman tertentu");
        Button btnBacaHalaman = Ui.tombol(this, isi, "Baca teks halaman ini di PLA Teks",
                v -> bacaTeks(true));
        btnBacaHalaman.setContentDescription("Baca teks halaman ini");
        Button btnBacaSemua = Ui.tombol(this, isi, "Baca teks seluruh dokumen di PLA Teks",
                v -> bacaTeks(false));
        btnBacaSemua.setContentDescription("Baca teks seluruh dokumen");
        Button btnBagikan = Ui.tombol(this, isi, "Bagikan", v -> bagikan());
        btnBagikan.setContentDescription("Bagikan berkas PDF ini");
        Button btnLain = Ui.tombol(this, isi, "Buka di Aplikasi Lain",
                v -> bukaDiAplikasiLain());
        btnLain.setContentDescription("Buka PDF ini dengan aplikasi lain");
        Button btnKembali = Ui.tombol(this, isi, "Kembali", v -> finish());
        btnKembali.setContentDescription("Kembali, tutup pembaca PDF");

        setContentView(Ui.layar(this, isi));
        siapkanTts();
        tentukanSumber();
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
        if (tts != null) { try { tts.stop(); tts.shutdown(); } catch (Exception ignored) {} }
        super.onDestroy();
    }

    // ===== Sumber berkas: extra "path" atau intent.data dari aplikasi lain =====
    private void tentukanSumber() {
        String path = getIntent().getStringExtra("path");
        if (path == null) path = getIntent().getStringExtra("file_path");
        if (path != null && !path.trim().isEmpty()) {
            berkas = new File(path);
            namaBerkas = berkas.getName();
            tvJudul.setText(namaBerkas);
            tvJudul.setContentDescription(namaBerkas);
            bukaPdf();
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
                    bukaPdf();
                });
            }).start();
            return;
        }
        status("Tidak ada berkas PDF yang diberikan untuk dibuka.");
        perbaruiInfo(false);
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

    // ===== Buka dokumen =====
    private void bukaPdf() {
        if (berkas == null) return;
        status("Membuka " + namaBerkas + "...");
        new Thread(() -> {
            PdfRenderer hasil = null;
            ParcelFileDescriptor pfd = null;
            String galat = null;
            try {
                pfd = ParcelFileDescriptor.open(berkas,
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
            // PdfRenderer gagal membuka PDF berkatasandi; periksa penanda
            // /Encrypt supaya pesannya jujur, bukan "berkas rusak".
            final boolean adaSandi = galatAkhir != null && berkasTerkunci(berkas);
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
                } else if (adaSandi) {
                    terkunci = true;
                    status("PDF ini terkunci kata sandi.");
                    perbaruiInfo(false);
                    dialogTerkunci();
                } else {
                    gagalDanTutup("PDF tidak bisa dibuka — berkasnya mungkin rusak atau bukan PDF yang sah.");
                }
            });
        }).start();
    }

    /** Cari penanda /Encrypt di berkas tanpa memuat seluruhnya ke memori. */
    private static boolean berkasTerkunci(File f) {
        byte[] penanda = "/Encrypt".getBytes(StandardCharsets.US_ASCII);
        try (InputStream masuk = Files.newInputStream(f.toPath())) {
            byte[] buf = new byte[65536];
            int cocok = 0;
            int n;
            while ((n = masuk.read(buf)) > 0) {
                for (int i = 0; i < n; i++) {
                    if (buf[i] == penanda[cocok]) {
                        cocok++;
                        if (cocok == penanda.length) return true;
                    } else {
                        cocok = buf[i] == penanda[0] ? 1 : 0;
                    }
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void dialogTerkunci() {
        EditText kolom = new EditText(this);
        kolom.setHint("Kata sandi PDF");
        kolom.setContentDescription("Kata sandi untuk membuka PDF ini");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        kolom.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("PDF Terkunci Kata Sandi")
                .setMessage("PDF ini terkunci kata sandi. Pembaca bawaan PLA PDF"
                        + " belum bisa membuka PDF berkatasandi, jadi kata sandi"
                        + " yang dimasukkan di sini tidak bisa dipakai untuk"
                        + " membukanya. PDF ini bisa dibuka lewat aplikasi lain.")
                .setView(kolom)
                .setPositiveButton("Buka", (d, w) -> dialogTawarkanAplikasiLain())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void dialogTawarkanAplikasiLain() {
        new AlertDialog.Builder(this)
                .setTitle("PDF Terkunci Kata Sandi")
                .setMessage("Kata sandi tidak bisa dipakai di pembaca bawaan"
                        + " PLA PDF. Buka PDF ini di aplikasi lain untuk"
                        + " memasukkan kata sandinya di sana?")
                .setPositiveButton("Buka di Aplikasi Lain",
                        (d, w) -> bukaDiAplikasiLain())
                .setNegativeButton("Tutup", null)
                .show();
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
        btnSebelumnya.setEnabled(halamanKini > 0);
        btnBerikutnya.setEnabled(halamanKini < jumlahHalaman - 1);
        if (umumkan && !label.isEmpty()) umumkan(label);
    }

    private void gambarHalaman() {
        if (renderer == null || jumlahHalaman <= 0) { perbaruiInfo(false); return; }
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

    /** Gambar satu halaman selebar layar kali perbesaran; kegagalan
     * (termasuk kehabisan memori) diturunkan ketajamannya sekali. */
    private Bitmap gambarSatuHalaman(int indeks, float zoom, int rotasi) {
        PdfRenderer.Page halaman = null;
        try {
            halaman = renderer.openPage(indeks);
            int lebarLayar = Math.max(320,
                    getResources().getDisplayMetrics().widthPixels);
            int lebar = Math.round(lebarLayar * zoom);
            int tinggi = Math.round(lebar * (float) halaman.getHeight()
                    / Math.max(1, halaman.getWidth()));
            if (tinggi > 4200) {
                lebar = Math.round(lebar * 4200f / tinggi);
                tinggi = 4200;
            }
            lebar = Math.max(64, Math.min(3000, lebar));
            tinggi = Math.max(64, Math.min(4200, tinggi));
            Bitmap bmp;
            try {
                bmp = Bitmap.createBitmap(lebar, tinggi, Bitmap.Config.ARGB_8888);
            } catch (OutOfMemoryError oom) {
                bmp = Bitmap.createBitmap(Math.max(64, lebar / 2),
                        Math.max(64, tinggi / 2), Bitmap.Config.ARGB_8888);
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

    // ===== Baca teks: tampilkan dan bacakan =====
    private void bacaTeks(boolean halamanIniSaja) {
        if (berkas == null || !berkas.isFile()) {
            toast("Tidak ada berkas PDF yang dibuka.");
            return;
        }
        if (terkunci) {
            dialogTawarkanAplikasiLain();
            return;
        }
        final int indeks = halamanKini;
        status(halamanIniSaja
                ? "Mengambil teks halaman " + (indeks + 1) + "..."
                : "Mengambil teks seluruh dokumen...");
        new Thread(() -> {
            String teks = null;
            boolean terpisahPerHalaman = true;
            try {
                byte[] pdf = Files.readAllBytes(berkas.toPath());
                if (halamanIniSaja) {
                    List<String> perStream = teksPerStream(pdf);
                    if (perStream.size() == jumlahHalaman && jumlahHalaman > 0) {
                        teks = perStream.get(indeks);
                    } else {
                        // Isi per halaman tidak bisa dipisahkan dengan pasti
                        // dari PDF ini; tampilkan seluruh teks, jangan menebak.
                        terpisahPerHalaman = false;
                        teks = MesinBerkas.ekstrakTeksPdf(pdf);
                    }
                } else {
                    teks = MesinBerkas.ekstrakTeksPdf(pdf);
                }
            } catch (Throwable t) {
                teks = null;
            }
            final String hasil = teks == null ? "" : teks.trim();
            final boolean terpisah = terpisahPerHalaman;
            runOnUiThread(() -> {
                if (hancur) return;
                status("");
                if (hasil.isEmpty()) {
                    new AlertDialog.Builder(this)
                            .setTitle("Tidak Ada Teks")
                            .setMessage(halamanIniSaja
                                    ? "Halaman ini tidak mempunyai teks yang bisa dibaca — kemungkinan isinya gambar atau hasil pindaian (scan). Halaman tetap bisa dilihat tampilannya di layar pembaca ini."
                                    : "Dokumen ini tidak mempunyai teks yang bisa dibaca — kemungkinan seluruh isinya gambar atau hasil pindaian (scan), bukan teks. Halaman-halamannya tetap bisa dilihat tampilannya di layar pembaca ini.")
                            .setPositiveButton("Tutup", null)
                            .show();
                    return;
                }
                String judul = halamanIniSaja && terpisah
                        ? "Teks Halaman " + (indeks + 1)
                        : "Teks Seluruh Dokumen";
                String tampil = hasil;
                if (halamanIniSaja && !terpisah)
                    tampil = "Teks per halaman tidak bisa dipisahkan dari PDF"
                            + " ini, yang ditampilkan teks seluruh dokumen.\n\n"
                            + hasil;
                tampilkanDanBacakan(judul, tampil, hasil);
            });
        }).start();
    }

    /**
     * Teks tiap stream isi PDF, memakai MesinBerkas.ekstrakTeksPdf per
     * potongan stream. Pada PDF buatan MesinPdf (dan umumnya PDF teks)
     * satu stream isi = satu halaman, urut halaman.
     */
    private static List<String> teksPerStream(byte[] pdf) {
        List<String> hasil = new ArrayList<>();
        String mentah = new String(pdf, StandardCharsets.ISO_8859_1);
        int idx = 0;
        while (true) {
            int s = mentah.indexOf("stream", idx);
            if (s < 0) break;
            // Lewati kata "endstream" yang ikut tertangkap pencarian.
            if (s >= 3 && mentah.regionMatches(s - 3, "end", 0, 3)) {
                idx = s + 6;
                continue;
            }
            int e = mentah.indexOf("endstream", s);
            if (e < 0) break;
            byte[] potongan = new byte[e + 9 - s];
            System.arraycopy(pdf, s, potongan, 0, potongan.length);
            String teks = MesinBerkas.ekstrakTeksPdf(potongan).trim();
            if (!teks.isEmpty()) hasil.add(teks);
            idx = e + 9;
        }
        return hasil;
    }

    private void tampilkanDanBacakan(String judul, String tampil, String dibacakan) {
        TextView tv = new TextView(this);
        tv.setText(tampil);
        tv.setTextSize(16);
        tv.setTextIsSelectable(true);
        tv.setContentDescription(judul);
        tv.setPadding(48, 32, 48, 32);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(tv);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(judul)
                .setView(gulir)
                .setPositiveButton("Tutup", (d, w) -> berhentiMembaca())
                .setNeutralButton("Bacakan", null)
                .setNegativeButton("Berhenti", null)
                .setOnCancelListener(d -> berhentiMembaca())
                .create();
        dialog.show();
        // Bacakan/ Berhenti tidak menutup dialog.
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener(v -> bacakan(dibacakan));
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setOnClickListener(v -> berhentiMembaca());
        bacakan(dibacakan);
    }

    private void siapkanTts() {
        try {
            tts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    int hasil = tts.setLanguage(new Locale("id", "ID"));
                    if (hasil == TextToSpeech.LANG_MISSING_DATA
                            || hasil == TextToSpeech.LANG_NOT_SUPPORTED)
                        tts.setLanguage(Locale.getDefault());
                    ttsSiap = true;
                    if (teksMenungguBacakan != null) {
                        String menunggu = teksMenungguBacakan;
                        teksMenungguBacakan = null;
                        bacakan(menunggu);
                    }
                }
            });
        } catch (Exception ignored) {
            tts = null;
        }
    }

    private void bacakan(String teks) {
        if (teks == null || teks.trim().isEmpty()) return;
        if (tts == null) {
            toast("Pembaca suara tidak tersedia di HP ini, teks tetap ditampilkan.");
            return;
        }
        if (!ttsSiap) {
            teksMenungguBacakan = teks;
            return;
        }
        try {
            tts.stop();
            // TTS membatasi panjang satu ucapan; kirim per potongan.
            int maks = Math.max(500, TextToSpeech.getMaxSpeechInputLength() - 100);
            int awal = 0;
            int nomor = 0;
            while (awal < teks.length()) {
                int akhir = Math.min(teks.length(), awal + maks);
                if (akhir < teks.length()) {
                    int potong = teks.lastIndexOf('\n', akhir);
                    if (potong <= awal) potong = teks.lastIndexOf(' ', akhir);
                    if (potong > awal) akhir = potong;
                }
                String potongan = teks.substring(awal, akhir).trim();
                if (!potongan.isEmpty())
                    tts.speak(potongan,
                            nomor == 0 ? TextToSpeech.QUEUE_FLUSH
                                    : TextToSpeech.QUEUE_ADD,
                            null, "pla_pdf_" + nomor);
                nomor++;
                awal = akhir;
            }
        } catch (Exception e) {
            toast("Teks tidak bisa dibacakan, teks tetap ditampilkan.");
        }
    }

    private void berhentiMembaca() {
        teksMenungguBacakan = null;
        try { if (tts != null) tts.stop(); } catch (Exception ignored) {}
    }

    // ===== Bagikan / buka di aplikasi lain =====
    private void bagikan() {
        if (berkas == null || !berkas.isFile()) {
            toast("Tidak ada berkas PDF yang dibuka.");
            return;
        }
        new Thread(() -> {
            Uri uri = uriKonten(this, berkas);
            runOnUiThread(() -> {
                if (hancur) return;
                try {
                    Intent kirim = new Intent(Intent.ACTION_SEND);
                    kirim.setType("application/pdf");
                    kirim.putExtra(Intent.EXTRA_STREAM, uri);
                    kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(kirim, "Bagikan"));
                } catch (Exception e) {
                    toast("Tidak ada aplikasi untuk membagikan PDF ini.");
                }
            });
        }).start();
    }

    private void bukaDiAplikasiLain() {
        if (berkas == null || !berkas.isFile()) {
            toast("Tidak ada berkas PDF yang dibuka.");
            return;
        }
        new Thread(() -> {
            Uri uri = uriKonten(this, berkas);
            runOnUiThread(() -> {
                if (hancur) return;
                try {
                    Intent buka = new Intent(Intent.ACTION_VIEW);
                    buka.setDataAndType(uri, "application/pdf");
                    buka.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(buka, "Buka PDF dengan"));
                } catch (Exception e) {
                    toast("Tidak ada aplikasi lain untuk membuka PDF ini.");
                }
            });
        }).start();
    }

    /**
     * Uri content:// untuk berkas lokal tanpa FileProvider/pustaka:
     * cari dulu di MediaStore, bila belum terdaftar salin ke folder
     * Download lewat MediaStore (Android 10+). Terakhir Uri berkas.
     */
    static Uri uriKonten(Context konteks, File berkas) {
        try {
            Uri koleksi = MediaStore.Files.getContentUri("external");
            try (Cursor c = konteks.getContentResolver().query(koleksi,
                    new String[]{MediaStore.MediaColumns._ID},
                    MediaStore.MediaColumns.DATA + "=?",
                    new String[]{berkas.getAbsolutePath()}, null)) {
                if (c != null && c.moveToFirst())
                    return Uri.withAppendedPath(koleksi, String.valueOf(c.getLong(0)));
            }
        } catch (Exception ignored) {}
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                ContentValues nilai = new ContentValues();
                nilai.put(MediaStore.MediaColumns.DISPLAY_NAME, berkas.getName());
                nilai.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                nilai.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download");
                Uri uri = konteks.getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, nilai);
                if (uri != null) {
                    try (InputStream masuk = Files.newInputStream(berkas.toPath());
                         OutputStream keluar = konteks.getContentResolver()
                                 .openOutputStream(uri)) {
                        if (keluar != null) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
                            return uri;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        return Uri.fromFile(berkas);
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
