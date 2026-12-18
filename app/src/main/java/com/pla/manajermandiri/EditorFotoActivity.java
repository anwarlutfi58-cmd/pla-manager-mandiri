package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Editor foto persis pla-Manager lama: pratinjau di atas, 6 tab menu
 * kelompok (Ukuran, Putar, Warna, Lainnya, Filter, Efek) satu halaman
 * tampil, tombol Kembali HP kembali ke daftar tab, di bawah Terapkan
 * Efek / Simpan Gambar / Kolase, Massal, Dokumen. Nol pustaka orang:
 * piksel diolah sendiri + MesinBerkas, codec gambar bawaan Android.
 * Berkas masuk lewat Intent extra "path"; tanpa itu pemilih di atas.
 */
public class EditorFotoActivity extends Activity {
    static final String[] TAB = {"Ukuran", "Putar", "Warna", "Lainnya", "Filter", "Efek"};
    static final String[] PRESET = {"Bebas", "1:1 (Persegi)", "3:4 (Pas Foto)",
            "4:6 (Pas Foto)", "16:9 (Video)"};
    static final double[][] PRESET_RASIO = {{0, 0}, {1, 1}, {3, 4}, {4, 6}, {16, 9}};
    static final String[] FORMAT = {"JPG", "PNG", "WEBP"};
    static final String[] NAMA_WARNA = {"Merah", "Biru", "Hijau", "Kuning", "Hitam",
            "Putih", "Ungu", "Oranye", "Pink", "Coklat", "Abu-abu", "Cyan", "Magenta",
            "Lime", "Navy", "Teal", "Gold", "Silver", "Maroon", "Olive"};
    static final int[] NILAI_WARNA = {0xFFFF0000, 0xFF0000FF, 0xFF008000, 0xFFFFFF00,
            0xFF000000, 0xFFFFFFFF, 0xFF800080, 0xFFFFA500, 0xFFFFC0CB, 0xFFA52A2A,
            0xFF808080, 0xFF00FFFF, 0xFFFF00FF, 0xFF00FF00, 0xFF000080, 0xFF008080,
            0xFFFFD700, 0xFFC0C0C0, 0xFF800000, 0xFF808000};
    static final String[] FILTER = {"Normal", "Hitam Putih", "Sepia", "Invert", "Vintage",
            "HDR", "Sharpen", "Blur", "Film Grain", "Cartoon", "Glitch", "Mirror",
            "Retro", "Cyberpunk", "Neon", "Cold", "Warm", "Fade", "Dramatic", "Pastel"};
    static final String[] EFEK = {"Normal", "Sketch", "Cartoon", "Oil Painting",
            "Pixelate", "Vignette", "Film Grain"};

    Bitmap gambar;
    ImageView pratinjau;
    TextView info;
    LinearLayout areaTab;
    LinearLayout daftarTab;
    LinearLayout[] panel = new LinearLayout[TAB.length];
    int panelTerbuka = -1;

    EditText kLebar, kTinggi, kKecerahan, kKontras, kSaturasi, kTeks;
    Button tombolPreset, tombolFormat, tombolGosok;
    CheckBox centangKompres, centangMetadata;
    Button[] tombolFilter = new Button[FILTER.length];
    Button[] tombolEfek = new Button[EFEK.length];

    int presetIdx = 0, formatIdx = 0, filterIdx = 0, efekIdx = 0;
    boolean ukuranDiubah = false, modeGosok = false;
    int formatMassalIdx = 0;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Editor Foto");
        info = Ui.teks(this, isi, "Belum ada foto dipilih");
        String path = Ui.pathDariIntent(this, "foto-masuk.jpg");
        if (path == null || path.isEmpty()) {
            Ui.tombol(this, isi, "Pilih Foto", v -> pilihGambar(20, false));
        }
        pratinjau = new ImageView(this);
        pratinjau.setAdjustViewBounds(true);
        pratinjau.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pratinjau.setContentDescription("Pratinjau foto, belum ada foto");
        isi.addView(pratinjau, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 720));
        pratinjau.setOnTouchListener((v, e) -> sentuhPratinjau(e));

        areaTab = new LinearLayout(this);
        areaTab.setOrientation(LinearLayout.VERTICAL);
        isi.addView(areaTab);
        buatDaftarTab();
        for (int i = 0; i < TAB.length; i++) panel[i] = buatPanel(i);
        tampilDaftarTab();

        Ui.tombol(this, isi, "Terapkan Efek", v -> terapkanEfek());
        Ui.tombol(this, isi, "Simpan Gambar", v -> simpanGambar());
        android.widget.Button btnTambahan = Ui.tombol(this, isi,
                "Kolase, Massal, Dokumen", v -> dialogAlatTambahan());
        btnTambahan.setContentDescription(
                "Alat foto tambahan: kolase foto, kompres dan ubah format massal, perjelas dokumen");
        setContentView(Ui.layar(this, isi));

        if (path != null && !path.isEmpty()) muatDariBerkas(new File(path));
    }

    public void onBackPressed() {
        if (panelTerbuka >= 0) tampilDaftarTab();
        else super.onBackPressed();
    }

    // ---------- tab menu kelompok ----------
    void buatDaftarTab() {
        daftarTab = new LinearLayout(this);
        daftarTab.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < TAB.length; i++) {
            final int idx = i;
            Ui.tombol(this, daftarTab, TAB[i], v -> tampilPanel(idx));
        }
    }
    void tampilDaftarTab() {
        panelTerbuka = -1;
        areaTab.removeAllViews();
        areaTab.addView(daftarTab);
    }
    void tampilPanel(int idx) {
        panelTerbuka = idx;
        areaTab.removeAllViews();
        areaTab.addView(panel[idx]);
    }
    LinearLayout panelBaru(String judul) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        Ui.judul(this, p, judul);
        Ui.tombol(this, p, "Kembali", v -> tampilDaftarTab());
        return p;
    }

    LinearLayout buatPanel(int idx) {
        switch (idx) {
            case 0: { // Ukuran
                LinearLayout p = panelBaru("Ukuran");
                kLebar = Ui.kolom(this, p, "Lebar", "1400", "piksel", v -> {
                    ukuranDiubah = true;
                    if (presetIdx > 0 && kTinggi != null) {
                        int tinggi = (int) Math.round(Math.max(16, v)
                                * PRESET_RASIO[presetIdx][1]
                                / PRESET_RASIO[presetIdx][0]);
                        kTinggi.setText(String.valueOf(Math.max(16, tinggi)));
                    }
                });
                kTinggi = Ui.kolom(this, p, "Tinggi", "1400", "piksel",
                        v -> ukuranDiubah = true);
                tombolPreset = Ui.tombol(this, p, "Preset Rasio: " + PRESET[presetIdx],
                        v -> {
                            presetIdx = (presetIdx + 1) % PRESET.length;
                            tombolPreset.setText("Preset Rasio: " + PRESET[presetIdx]);
                            tombolPreset.setContentDescription(
                                    "Preset Rasio: " + PRESET[presetIdx]);
                            if (presetIdx > 0) {
                                int lebar = Math.max(16, (int) Ui.nilai(kLebar, 1400));
                                int tinggi = (int) Math.round(lebar
                                        * PRESET_RASIO[presetIdx][1]
                                        / PRESET_RASIO[presetIdx][0]);
                                kTinggi.setText(String.valueOf(Math.max(16, tinggi)));
                            }
                            ukuranDiubah = true;
                        });
                tombolFormat = Ui.tombol(this, p, "Format: " + FORMAT[formatIdx], v -> {
                    formatIdx = (formatIdx + 1) % FORMAT.length;
                    tombolFormat.setText("Format: " + FORMAT[formatIdx]);
                    tombolFormat.setContentDescription("Format: " + FORMAT[formatIdx]);
                });
                centangKompres = Ui.centang(this, p, "Kompres Ukuran File (Hemat Memori)");
                return p;
            }
            case 1: { // Putar
                LinearLayout p = panelBaru("Putar");
                Ui.tombol(this, p, "Putar Kiri", v -> putar(false));
                Ui.tombol(this, p, "Putar Kanan", v -> putar(true));
                Ui.tombol(this, p, "Balik", v -> balik());
                return p;
            }
            case 2: { // Warna
                LinearLayout p = panelBaru("Warna");
                kKecerahan = Ui.kolom(this, p, "Kecerahan", "100", "persen", null);
                kKontras = Ui.kolom(this, p, "Kontras", "100", "persen", null);
                kSaturasi = Ui.kolom(this, p, "Saturasi (Ketebalan Warna)", "100",
                        "persen", null);
                Ui.teks(this, p, "Nilai 0 sampai 200, 100 berarti normal. "
                        + "Berlaku saat Terapkan Efek diketuk.");
                return p;
            }
            case 3: { // Lainnya
                LinearLayout p = panelBaru("Lainnya");
                Ui.teks(this, p, "Teks pada foto");
                kTeks = new EditText(this);
                kTeks.setHint("Tulis teks...");
                kTeks.setContentDescription("Kolom teks pada foto");
                p.addView(kTeks);
                Ui.tombol(this, p, "Tambah", v -> tambahTeks());
                centangMetadata = Ui.centang(this, p,
                        "Hapus Metadata Privasi (Lokasi GPS & Kamera)");
                tombolGosok = Ui.tombol(this, p, "Gosok Hapus Watermark", v -> {
                    modeGosok = !modeGosok;
                    String label = modeGosok
                            ? "Gosok Hapus Watermark (Aktif)"
                            : "Gosok Hapus Watermark";
                    tombolGosok.setText(label);
                    tombolGosok.setContentDescription(label);
                    Ui.toast(this, modeGosok
                            ? "Mode gosok aktif, ketuk pratinjau pada watermark "
                                    + "untuk mengaburkannya"
                            : "Mode gosok dimatikan");
                });
                return p;
            }
            case 4: { // Filter
                LinearLayout p = panelBaru("Filter");
                Ui.teks(this, p, "Pilih Filter Warna:");
                for (int i = 0; i < FILTER.length; i++) {
                    final int fi = i;
                    tombolFilter[i] = Ui.tombol(this, p, labelPilihan(FILTER[i], i == 0),
                            v -> { filterIdx = fi; segarkanPilihan(); });
                }
                return p;
            }
            default: { // Efek
                LinearLayout p = panelBaru("Efek");
                Ui.teks(this, p, "Pilih Efek Foto:");
                for (int i = 0; i < EFEK.length; i++) {
                    final int ei = i;
                    tombolEfek[i] = Ui.tombol(this, p, labelPilihan(EFEK[i], i == 0),
                            v -> { efekIdx = ei; segarkanPilihan(); });
                }
                return p;
            }
        }
    }
    String labelPilihan(String nama, boolean terpilih) {
        return terpilih ? "✓ " + nama : nama;
    }
    void segarkanPilihan() {
        for (int i = 0; i < FILTER.length; i++) {
            tombolFilter[i].setText(labelPilihan(FILTER[i], i == filterIdx));
            tombolFilter[i].setContentDescription(FILTER[i]
                    + (i == filterIdx ? ", terpilih" : ""));
        }
        for (int i = 0; i < EFEK.length; i++) {
            tombolEfek[i].setText(labelPilihan(EFEK[i], i == efekIdx));
            tombolEfek[i].setContentDescription(EFEK[i]
                    + (i == efekIdx ? ", terpilih" : ""));
        }
    }

    // ---------- muat foto ----------
    void pilihGambar(int kode, boolean banyak) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (banyak) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, kode);
    }
    void muatDariBerkas(File f) {
        new Thread(() -> {
            try {
                byte[] data = bacaBerkas(f);
                Bitmap bmp = dekodeFoto(data, 2400);
                if (bmp == null) throw new Exception("foto tidak terbaca");
                runOnUiThread(() -> tampilkan(bmp, f.getName()));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal memuat foto: " + e.getMessage()));
            }
        }).start();
    }
    static byte[] bacaBerkas(File f) throws Exception {
        try (InputStream in = new java.io.FileInputStream(f)) {
            return bacaSemua(in);
        }
    }
    static byte[] bacaSemua(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        return o.toByteArray();
    }
    /** Dekode dengan batas sisi terpanjang + putar sesuai EXIF kamera. */
    static Bitmap dekodeFoto(byte[] data, int maksSisi) {
        BitmapFactory.Options batas = new BitmapFactory.Options();
        batas.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, batas);
        if (batas.outWidth <= 0 || batas.outHeight <= 0) return null;
        int sampel = 1;
        while (Math.max(batas.outWidth, batas.outHeight) / (sampel * 2) >= maksSisi)
            sampel *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sampel;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (bmp == null) return null;
        try {
            ExifInterface exif = new ExifInterface(new ByteArrayInputStream(data));
            int orientasi = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            Matrix m = new Matrix();
            switch (orientasi) {
                case ExifInterface.ORIENTATION_ROTATE_90: m.postRotate(90); break;
                case ExifInterface.ORIENTATION_ROTATE_180: m.postRotate(180); break;
                case ExifInterface.ORIENTATION_ROTATE_270: m.postRotate(270); break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: m.postScale(1, -1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE:
                    m.postRotate(90); m.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_TRANSVERSE:
                    m.postRotate(270); m.postScale(-1, 1); break;
                default: break;
            }
            if (!m.isIdentity()) {
                Bitmap hasil = Bitmap.createBitmap(bmp, 0, 0,
                        bmp.getWidth(), bmp.getHeight(), m, true);
                if (hasil != bmp) bmp.recycle();
                bmp = hasil;
            }
        } catch (Exception ignored) {}
        if (bmp.getConfig() != Bitmap.Config.ARGB_8888) {
            Bitmap salin = bmp.copy(Bitmap.Config.ARGB_8888, true);
            if (salin != null) { bmp.recycle(); bmp = salin; }
        }
        return bmp;
    }
    void tampilkan(Bitmap bmp, String nama) {
        gambar = bmp;
        pratinjau.setImageBitmap(bmp);
        String ket = "Foto " + nama + ", " + bmp.getWidth() + " kali "
                + bmp.getHeight() + " piksel";
        info.setText(ket);
        pratinjau.setContentDescription("Pratinjau " + ket);
    }
    boolean adaFoto() {
        if (gambar == null) { Ui.toast(this, "Pilih foto dulu"); return false; }
        return true;
    }
    static int[] pikselDari(Bitmap bmp) {
        int[] px = new int[bmp.getWidth() * bmp.getHeight()];
        bmp.getPixels(px, 0, bmp.getWidth(), 0, 0, bmp.getWidth(), bmp.getHeight());
        return px;
    }
    void gantiGambar(int[] px, int w, int h, String pesan) {
        Bitmap bmp = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        tampilkan(bmp, "hasil edit");
        if (pesan != null) Ui.toast(this, pesan);
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == 20) {
            Uri uri = data.getData();
            if (uri == null) return;
            new Thread(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    Bitmap bmp = dekodeFoto(bacaSemua(in), 2400);
                    if (bmp == null) throw new Exception("foto tidak terbaca");
                    runOnUiThread(() -> tampilkan(bmp, "pilihan"));
                } catch (Exception e) {
                    runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
                }
            }).start();
        } else if (req == 21) {
            Uri uri = data.getData();
            if (uri != null) buatKolase(uri);
        } else if (req == 22 || req == 23) {
            List<Uri> daftar = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++)
                    daftar.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) daftar.add(data.getData());
            if (!daftar.isEmpty()) prosesMassal(daftar, req == 22);
        }
    }

    // ---------- putar / balik langsung ----------
    void putar(boolean kanan) {
        if (!adaFoto()) return;
        int w = gambar.getWidth(), h = gambar.getHeight();
        int[] px = pikselDari(gambar);
        // MesinBerkas.putar90 memutar searah jarum jam; kiri = tiga kali kanan.
        int[] hasil = MesinBerkas.putar90(px, w, h);
        if (!kanan) {
            hasil = MesinBerkas.putar90(hasil, h, w);
            hasil = MesinBerkas.putar90(hasil, w, h);
        }
        gantiGambar(hasil, h, w, kanan ? "Diputar ke kanan" : "Diputar ke kiri");
    }
    void balik() {
        if (!adaFoto()) return;
        int w = gambar.getWidth(), h = gambar.getHeight();
        int[] px = pikselDari(gambar);
        int[] hasil = new int[px.length];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) hasil[y * w + (w - 1 - x)] = px[y * w + x];
        gantiGambar(hasil, w, h, "Foto dibalik");
    }

    // ---------- teks di tengah foto ----------
    void tambahTeks() {
        if (!adaFoto()) return;
        String teks = kTeks.getText().toString().trim();
        if (teks.isEmpty()) { Ui.toast(this, "Tulis teksnya dulu"); return; }
        new AlertDialog.Builder(this).setTitle("Pilih Warna Teks")
                .setItems(NAMA_WARNA, (d, w) -> gambarTeks(teks, NILAI_WARNA[w],
                        NAMA_WARNA[w]))
                .show();
    }
    void gambarTeks(String teks, int warna, String namaWarna) {
        Bitmap hasil = gambar.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(hasil);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(warna);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        float ukuran = Math.max(24f, hasil.getWidth() / 12f);
        p.setTextSize(ukuran);
        while (p.measureText(teks) > hasil.getWidth() * 0.9f && ukuran > 12f) {
            ukuran *= 0.9f;
            p.setTextSize(ukuran);
        }
        int bayangan = warna == 0xFF000000 ? 0xFFFFFFFF : 0xFF000000;
        p.setShadowLayer(ukuran / 12f, 0, 0, bayangan);
        Paint.FontMetrics fm = p.getFontMetrics();
        float y = hasil.getHeight() / 2f - (fm.ascent + fm.descent) / 2f;
        c.drawText(teks, hasil.getWidth() / 2f, y, p);
        tampilkan(hasil, "hasil edit");
        Ui.toast(this, "Teks warna " + namaWarna + " ditambahkan di tengah foto");
    }

    // ---------- gosok hapus watermark ----------
    boolean sentuhPratinjau(MotionEvent e) {
        if (!modeGosok || gambar == null) return false;
        if (e.getAction() != MotionEvent.ACTION_DOWN) return true;
        float[] titik = {e.getX(), e.getY()};
        Matrix invers = new Matrix();
        if (pratinjau.getImageMatrix().invert(invers)) invers.mapPoints(titik);
        int w = gambar.getWidth(), h = gambar.getHeight();
        int cx = (int) titik[0], cy = (int) titik[1];
        if (cx < 0 || cx >= w || cy < 0 || cy >= h) { cx = w / 2; cy = h / 2; }
        int r = Math.max(40, Math.min(w, h) / 6);
        Rect wilayah = new Rect(Math.max(0, cx - r), Math.max(0, cy - r),
                Math.min(w, cx + r), Math.min(h, cy + r));
        Bitmap hasil = gambar.copy(Bitmap.Config.ARGB_8888, true);
        Bitmap potong = Bitmap.createBitmap(hasil, wilayah.left, wilayah.top,
                wilayah.width(), wilayah.height());
        int kecilW = Math.max(1, wilayah.width() / 12);
        int kecilH = Math.max(1, wilayah.height() / 12);
        Bitmap kabur = Bitmap.createScaledBitmap(
                Bitmap.createScaledBitmap(potong, kecilW, kecilH, true),
                wilayah.width(), wilayah.height(), true);
        new Canvas(hasil).drawBitmap(kabur, wilayah.left, wilayah.top, null);
        tampilkan(hasil, "hasil edit");
        Ui.toast(this, "Wilayah watermark dikaburkan");
        return true;
    }

    // ---------- terapkan warna + filter + efek + ukuran ----------
    void terapkanEfek() {
        if (!adaFoto()) return;
        final Bitmap sumber = gambar;
        final double kecerahan = jepit(Ui.nilai(kKecerahan, 100), 0, 200);
        final double kontras = jepit(Ui.nilai(kKontras, 100), 0, 200);
        final double saturasi = jepit(Ui.nilai(kSaturasi, 100), 0, 200);
        final int fIdx = filterIdx, eIdx = efekIdx;
        final boolean ubahUkuran = ukuranDiubah;
        final int lebarBaru = (int) jepit(Ui.nilai(kLebar, 1400), 16, 4000);
        final int tinggiBaru = (int) jepit(Ui.nilai(kTinggi, 1400), 16, 4000);
        Ui.toast(this, "Menerapkan efek...");
        new Thread(() -> {
            try {
                int w = sumber.getWidth(), h = sumber.getHeight();
                int[] px = pikselDari(sumber);
                // Warna: kecerahan 100 = normal, digeser -127..+127.
                px = MesinBerkas.terangKontras(px, (kecerahan - 100) * 1.27,
                        kontras / 100.0);
                if (saturasi != 100) px = saturasiPiksel(px, saturasi / 100.0);
                px = terapkanFilter(px, w, h, fIdx);
                px = terapkanEfekFoto(px, w, h, eIdx);
                if (ubahUkuran && (lebarBaru != w || tinggiBaru != h)) {
                    px = MesinBerkas.ubahUkuran(px, w, h, lebarBaru, tinggiBaru);
                    w = lebarBaru; h = tinggiBaru;
                }
                final int[] hasilPx = px;
                final int hasilW = w, hasilH = h;
                runOnUiThread(() -> {
                    gantiGambar(hasilPx, hasilW, hasilH,
                            "Efek diterapkan: filter " + FILTER[fIdx]
                                    + ", efek " + EFEK[eIdx]);
                    // Setelan dikembalikan normal agar Terapkan berikutnya
                    // tidak menumpuk perubahan yang sama dua kali.
                    kKecerahan.setText("100");
                    kKontras.setText("100");
                    kSaturasi.setText("100");
                    filterIdx = 0; efekIdx = 0; segarkanPilihan();
                    ukuranDiubah = false;
                });
            } catch (OutOfMemoryError e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Memori tidak cukup, perkecil ukuran foto dulu"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    static double jepit(double v, double min, double maks) {
        return Math.max(min, Math.min(maks, v));
    }
    static int jepit255(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }
    interface UbahPiksel { int ubah(int r, int g, int b, int x, int y); }
    static int[] petakan(int[] px, int w, int h, UbahPiksel u) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                out[y * w + x] = (p & 0xFF000000)
                        | (u.ubah((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF, x, y)
                                & 0xFFFFFF);
            }
        }
        return out;
    }
    static int rgb(double r, double g, double b) {
        return (jepit255(r) << 16) | (jepit255(g) << 8) | jepit255(b);
    }
    static double abu(int r, int g, int b) { return 0.299 * r + 0.587 * g + 0.114 * b; }
    static int[] saturasiPiksel(int[] px, double faktor) {
        int w = px.length; // w/h tidak penting untuk peta per piksel ini
        return petakan(px, w, 1, (r, g, b, x, y) -> {
            double a = abu(r, g, b);
            return rgb(a + (r - a) * faktor, a + (g - a) * faktor,
                    a + (b - a) * faktor);
        });
    }
    static int[] posterize(int[] px, int tingkat) {
        return petakan(px, px.length, 1, (r, g, b, x, y) -> rgb(
                Math.round(r / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1),
                Math.round(g / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1),
                Math.round(b / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1)));
    }
    /** Blur kotak terpisah (horizontal lalu vertikal), radius piksel. */
    static int[] blurKotak(int[] px, int w, int h, int radius) {
        if (radius < 1) return px;
        int[] tmp = new int[px.length];
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                long sr = 0, sg = 0, sb = 0;
                int n = 0;
                for (int dx = -radius; dx <= radius; dx++) {
                    int xx = Math.max(0, Math.min(w - 1, x + dx));
                    int p = px[y * w + xx];
                    sr += (p >> 16) & 0xFF; sg += (p >> 8) & 0xFF; sb += p & 0xFF;
                    n++;
                }
                tmp[y * w + x] = (px[y * w + x] & 0xFF000000)
                        | rgb(sr / (double) n, sg / (double) n, sb / (double) n);
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                long sr = 0, sg = 0, sb = 0;
                int n = 0;
                for (int dy = -radius; dy <= radius; dy++) {
                    int yy = Math.max(0, Math.min(h - 1, y + dy));
                    int p = tmp[yy * w + x];
                    sr += (p >> 16) & 0xFF; sg += (p >> 8) & 0xFF; sb += p & 0xFF;
                    n++;
                }
                out[y * w + x] = (tmp[y * w + x] & 0xFF000000)
                        | rgb(sr / (double) n, sg / (double) n, sb / (double) n);
            }
        }
        return out;
    }
    static int[] konvolusi(int[] px, int w, int h, double[] kernel, double pembagi) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double sr = 0, sg = 0, sb = 0;
                int k = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++, k++) {
                        int xx = Math.max(0, Math.min(w - 1, x + dx));
                        int yy = Math.max(0, Math.min(h - 1, y + dy));
                        int p = px[yy * w + xx];
                        sr += ((p >> 16) & 0xFF) * kernel[k];
                        sg += ((p >> 8) & 0xFF) * kernel[k];
                        sb += (p & 0xFF) * kernel[k];
                    }
                }
                out[y * w + x] = (px[y * w + x] & 0xFF000000)
                        | rgb(sr / pembagi, sg / pembagi, sb / pembagi);
            }
        }
        return out;
    }
    static int[] grain(int[] px, int kuat) {
        Random acak = new Random();
        return petakan(px, px.length, 1, (r, g, b, x, y) -> {
            int n = acak.nextInt(kuat * 2 + 1) - kuat;
            return rgb(r + n, g + n, b + n);
        });
    }
    static int[] vignette(int[] px, int w, int h, double kuat) {
        double cx = w / 2.0, cy = h / 2.0;
        double maks = Math.sqrt(cx * cx + cy * cy);
        return petakan(px, w, h, (r, g, b, x, y) -> {
            double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy)) / maks;
            double f = 1 - kuat * d * d;
            return rgb(r * f, g * f, b * f);
        });
    }
    static int[] tepiGelap(int[] px, int w, int h, double ambang) {
        int[] out = px.clone();
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int p = px[y * w + x];
                double a = abu((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF);
                int pk = px[y * w + x + 1], pb = px[(y + 1) * w + x];
                double ak = abu((pk >> 16) & 0xFF, (pk >> 8) & 0xFF, pk & 0xFF);
                double ab = abu((pb >> 16) & 0xFF, (pb >> 8) & 0xFF, pb & 0xFF);
                if (Math.abs(a - ak) + Math.abs(a - ab) > ambang)
                    out[y * w + x] = (p & 0xFF000000) | rgb(
                            ((p >> 16) & 0xFF) * 0.25, ((p >> 8) & 0xFF) * 0.25,
                            (p & 0xFF) * 0.25);
            }
        }
        return out;
    }

    /** 20 filter warna, dihitung per piksel sungguhan (aproksimasi jujur). */
    static int[] terapkanFilter(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 0: return px; // Normal
            case 1: return petakan(px, w, h, (r, g, b, x, y) -> {
                int a = jepit255(abu(r, g, b)); return rgb(a, a, a);
            }); // Hitam Putih
            case 2: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.393 + g * 0.769 + b * 0.189,
                    r * 0.349 + g * 0.686 + b * 0.168,
                    r * 0.272 + g * 0.534 + b * 0.131)); // Sepia
            case 3: return petakan(px, w, h, (r, g, b, x, y) ->
                    rgb(255 - r, 255 - g, 255 - b)); // Invert
            case 4: { // Vintage: sepia ringan + pudar + vignette lembut
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        (r * 0.6 + g * 0.4) * 0.95 + 18,
                        (r * 0.3 + g * 0.6 + b * 0.1) * 0.9 + 12,
                        (g * 0.3 + b * 0.6) * 0.8 + 5));
                return vignette(s, w, h, 0.45);
            }
            case 5: { // HDR aproksimasi: kurva S + saturasi naik
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        kurvaS(r), kurvaS(g), kurvaS(b)));
                return saturasiPiksel(s, 1.35);
            }
            case 6: return konvolusi(px, w, h,
                    new double[]{0, -1, 0, -1, 5, -1, 0, -1, 0}, 1); // Sharpen
            case 7: return blurKotak(px, w, h, 3); // Blur
            case 8: return grain(px, 22); // Film Grain
            case 9: return saturasiPiksel(posterize(px, 6), 1.3); // Cartoon
            case 10: { // Glitch: kanal merah/biru digeser berlawanan per baris
                int[] out = new int[px.length];
                int geser = Math.max(2, w / 60);
                for (int y = 0; y < h; y++) {
                    int s = (y / 24) % 3 == 0 ? geser * 2 : geser;
                    for (int x = 0; x < w; x++) {
                        int p = px[y * w + x];
                        int pr = px[y * w + Math.min(w - 1, x + s)];
                        int pb = px[y * w + Math.max(0, x - s)];
                        out[y * w + x] = (p & 0xFF000000)
                                | (((pr >> 16) & 0xFF) << 16)
                                | (p & 0xFF00) | (pb & 0xFF);
                    }
                }
                return out;
            }
            case 11: { // Mirror
                int[] out = new int[px.length];
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        out[y * w + x] = px[y * w + (w - 1 - x)];
                return out;
            }
            case 12: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.85 + 32, g * 0.8 + 24, b * 0.7 + 28)); // Retro
            case 13: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.15 + b * 0.25, g * 0.75 + b * 0.2,
                    b * 1.25 + r * 0.2)); // Cyberpunk
            case 14: return saturasiPiksel(posterize(
                    MesinBerkas.terangKontras(px, 18, 1.15), 8), 1.7); // Neon
            case 15: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.88, g * 0.97, b * 1.18 + 8)); // Cold
            case 16: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.16 + 10, g * 1.02, b * 0.82)); // Warm
            case 17: { // Fade: hitam terangkat, warna melembut
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.78 + 42, g * 0.78 + 42, b * 0.78 + 42));
                return saturasiPiksel(s, 0.75);
            }
            case 18: { // Dramatic: kontras keras, warna ditahan
                int[] s = MesinBerkas.terangKontras(px, -28, 1.45);
                return saturasiPiksel(s, 0.8);
            }
            case 19: { // Pastel: terang, lembut, saturasi rendah
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.72 + 64, g * 0.72 + 64, b * 0.72 + 64));
                return saturasiPiksel(s, 0.65);
            }
            default: return px;
        }
    }
    static double kurvaS(int v) {
        double t = v / 255.0;
        return (t * t * (3 - 2 * t) * 0.6 + t * 0.4) * 255;
    }

    /** 7 efek foto. */
    static int[] terapkanEfekFoto(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 0: return px; // Normal
            case 1: { // Sketch: abu, tepi jadi garis pensil di kertas putih
                int[] out = new int[px.length];
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int p = px[y * w + x];
                        double a = abu((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF);
                        int pk = px[y * w + Math.min(w - 1, x + 1)];
                        int pb = px[Math.min(h - 1, y + 1) * w + x];
                        double ak = abu((pk >> 16) & 0xFF, (pk >> 8) & 0xFF, pk & 0xFF);
                        double ab = abu((pb >> 16) & 0xFF, (pb >> 8) & 0xFF, pb & 0xFF);
                        double tepi = Math.min(255,
                                (Math.abs(a - ak) + Math.abs(a - ab)) * 2.2);
                        int kertas = jepit255(248 - tepi - (255 - a) * 0.12);
                        out[y * w + x] = (p & 0xFF000000) | rgb(kertas, kertas, kertas);
                    }
                }
                return out;
            }
            case 2: // Cartoon: posterize + saturasi + tepi gelap
                return tepiGelap(saturasiPiksel(posterize(px, 5), 1.35), w, h, 42);
            case 3: // Oil Painting aproksimasi: blur + kuantisasi warna
                return posterize(blurKotak(px, w, h, 3), 7);
            case 4: { // Pixelate: blok rata-rata
                int blok = Math.max(6, Math.min(w, h) / 60);
                int[] out = new int[px.length];
                for (int by = 0; by < h; by += blok) {
                    for (int bx = 0; bx < w; bx += blok) {
                        long sr = 0, sg = 0, sb = 0;
                        int n = 0;
                        for (int y = by; y < Math.min(h, by + blok); y++)
                            for (int x = bx; x < Math.min(w, bx + blok); x++) {
                                int p = px[y * w + x];
                                sr += (p >> 16) & 0xFF; sg += (p >> 8) & 0xFF;
                                sb += p & 0xFF; n++;
                            }
                        int warna = rgb(sr / (double) n, sg / (double) n,
                                sb / (double) n);
                        for (int y = by; y < Math.min(h, by + blok); y++)
                            for (int x = bx; x < Math.min(w, bx + blok); x++)
                                out[y * w + x] = (px[y * w + x] & 0xFF000000) | warna;
                    }
                }
                return out;
            }
            case 5: return vignette(px, w, h, 0.75); // Vignette
            case 6: return grain(px, 26); // Film Grain
            default: return px;
        }
    }

    // ---------- simpan ----------
    static File folderHasil(String sub) {
        File f = new File(new File(Environment.getExternalStorageDirectory(),
                "PlaProjects"), sub);
        f.mkdirs();
        return f;
    }
    static String capWaktu() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
    }
    static File berkasUnik(File folder, String awalan, String ekstensi) {
        File f = new File(folder, awalan + capWaktu() + "." + ekstensi);
        int i = 1;
        while (f.exists()) {
            f = new File(folder, awalan + capWaktu() + "_" + i + "." + ekstensi);
            i++;
        }
        return f;
    }
    static Bitmap.CompressFormat formatKompres(int idx) {
        if (idx == 1) return Bitmap.CompressFormat.PNG;
        if (idx == 2) return Bitmap.CompressFormat.WEBP;
        return Bitmap.CompressFormat.JPEG;
    }
    static String ekstensiFormat(int idx) {
        return idx == 1 ? "png" : idx == 2 ? "webp" : "jpg";
    }
    static void tulisGambar(Bitmap bmp, File tujuan, int formatIdx, int mutu)
            throws Exception {
        try (OutputStream o = new FileOutputStream(tujuan)) {
            if (!bmp.compress(formatKompres(formatIdx), mutu, o))
                throw new Exception("codec gambar menolak format "
                        + FORMAT[formatIdx]);
        }
        if (tujuan.length() <= 0) throw new Exception("hasil kosong");
    }
    void simpanGambar() {
        if (!adaFoto()) return;
        final Bitmap sumber = gambar;
        final int fIdx = formatIdx;
        final int mutu = centangKompres.isChecked() ? 50 : 100;
        final boolean hapusMetadata = centangMetadata.isChecked();
        new Thread(() -> {
            try {
                File tujuan = berkasUnik(folderHasil("Edit_Gambar"), "EDIT_",
                        ekstensiFormat(fIdx));
                // Bitmap digambar ulang dari piksel, jadi berkas hasil tidak
                // membawa EXIF (GPS/kamera) sama sekali; centang metadata
                // menegaskan penghapusan itu ke pengguna.
                tulisGambar(sumber, tujuan, fIdx, mutu);
                runOnUiThread(() -> {
                    Ui.toast(this, "Gambar tersimpan di PlaProjects/Edit_Gambar/"
                            + tujuan.getName()
                            + (hapusMetadata ? ". Metadata privasi dihapus." : ""));
                    Ui.nadaSelesai(this);
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Simpan gagal: " + e.getMessage()));
            }
        }).start();
    }

    // ---------- kolase, massal, dokumen ----------
    void dialogAlatTambahan() {
        String[] alat = {"Kolase Foto (2-4 foto jadi satu)",
                "Kompres & Ubah Ukuran Massal",
                "Ubah Format Massal (JPG/PNG/WebP)",
                "Perjelas Dokumen (foto ini)"};
        new AlertDialog.Builder(this).setTitle("Alat Foto Tambahan")
                .setItems(alat, (d, w) -> {
                    if (w == 0) {
                        if (adaFoto()) {
                            Ui.toast(this, "Pilih foto kedua untuk kolase");
                            pilihGambar(21, false);
                        }
                    } else if (w == 1) {
                        Ui.toast(this, "Pilih banyak foto untuk dikompres massal");
                        pilihGambar(22, true);
                    } else if (w == 2) {
                        new AlertDialog.Builder(this)
                                .setTitle("Ubah Format Massal (JPG/PNG/WebP)")
                                .setItems(FORMAT, (d2, w2) -> {
                                    formatMassalIdx = w2;
                                    Ui.toast(this, "Pilih banyak foto, diubah ke "
                                            + FORMAT[w2]);
                                    pilihGambar(23, true);
                                }).show();
                    } else perjelasDokumen();
                }).show();
    }
    void perjelasDokumen() {
        if (!adaFoto()) return;
        final Bitmap sumber = gambar;
        new Thread(() -> {
            int w = sumber.getWidth(), h = sumber.getHeight();
            int[] px = MesinBerkas.terangKontras(pikselDari(sumber), 25, 1.45);
            runOnUiThread(() -> gantiGambar(px, w, h,
                    "Dokumen diperjelas, ketuk Simpan Gambar untuk menyimpan"));
        }).start();
    }
    void buatKolase(Uri kedua) {
        final Bitmap pertama = gambar;
        if (pertama == null) { Ui.toast(this, "Pilih foto dulu"); return; }
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(kedua)) {
                Bitmap foto2 = dekodeFoto(bacaSemua(in), 1600);
                if (foto2 == null) throw new Exception("foto kedua tidak terbaca");
                int lebar = Math.min(1400,
                        Math.max(pertama.getWidth(), foto2.getWidth()));
                Bitmap atas = skalaLebar(pertama, lebar);
                Bitmap bawah = skalaLebar(foto2, lebar);
                Bitmap kolase = Bitmap.createBitmap(lebar,
                        atas.getHeight() + bawah.getHeight(),
                        Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(kolase);
                c.drawBitmap(atas, 0, 0, null);
                c.drawBitmap(bawah, 0, atas.getHeight(), null);
                File tujuan = berkasUnik(folderHasil("Edit_Gambar"), "KOLASE_", "jpg");
                tulisGambar(kolase, tujuan, 0, 92);
                runOnUiThread(() -> {
                    tampilkan(kolase, "kolase");
                    Ui.toast(this, "Kolase tersimpan di PlaProjects/Edit_Gambar/"
                            + tujuan.getName());
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Kolase gagal: " + e.getMessage()));
            }
        }).start();
    }
    static Bitmap skalaLebar(Bitmap bmp, int lebar) {
        if (bmp.getWidth() == lebar) return bmp;
        int tinggi = Math.max(1, bmp.getHeight() * lebar / bmp.getWidth());
        return Bitmap.createScaledBitmap(bmp, lebar, tinggi, true);
    }
    /** Massal: kompres+perkecil ke kotak 1400 mutu 50, atau ubah format saja. */
    void prosesMassal(List<Uri> daftar, boolean kompres) {
        final int fIdx = kompres ? formatIdx : formatMassalIdx;
        Ui.toast(this, "Memproses " + daftar.size() + " foto...");
        new Thread(() -> {
            int berhasil = 0;
            String cap = capWaktu();
            for (int i = 0; i < daftar.size(); i++) {
                try (InputStream in = getContentResolver()
                        .openInputStream(daftar.get(i))) {
                    Bitmap bmp = dekodeFoto(bacaSemua(in), kompres ? 1400 : 2400);
                    if (bmp == null) continue;
                    if (kompres) {
                        int w = bmp.getWidth(), h = bmp.getHeight();
                        int maks = Math.max(w, h);
                        if (maks > 1400) {
                            int nw = Math.max(1, w * 1400 / maks);
                            int nh = Math.max(1, h * 1400 / maks);
                            bmp = Bitmap.createBitmap(MesinBerkas.ubahUkuran(
                                    pikselDari(bmp), w, h, nw, nh), nw, nh,
                                    Bitmap.Config.ARGB_8888);
                        }
                    }
                    File tujuan = new File(folderHasil("Massal"),
                            "EDIT_" + cap + "_" + (i + 1) + "."
                                    + ekstensiFormat(fIdx));
                    tulisGambar(bmp, tujuan, fIdx, kompres ? 50 : 100);
                    berhasil++;
                } catch (Exception ignored) {}
            }
            final int jumlah = berhasil;
            runOnUiThread(() -> {
                Ui.toast(this, jumlah + " dari " + daftar.size()
                        + " foto tersimpan di PlaProjects/Massal");
                if (jumlah > 0) Ui.nadaSelesai(this);
            });
        }).start();
    }
}
