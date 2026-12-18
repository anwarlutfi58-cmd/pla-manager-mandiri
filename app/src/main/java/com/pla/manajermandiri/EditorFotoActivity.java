package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.BlurMaskFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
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
    static final int[] NILAI_WARNA = {0xFFFF0000, 0xFF0000FF, 0xFF00FF00, 0xFFFFFF00,
            0xFF000000, 0xFFFFFFFF, 0xFF800080, 0xFFFFA500, 0xFFFFC0CB, 0xFF8B4513,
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

    static final int[] NILAI_UKURAN = {14, 100, 500, 720, 1080, 1400, 2000, 4000, 6000};
    EditText kKecerahan, kKontras, kSaturasi, kTeks;
    Button tombolGosok;
    CheckBox centangKompres, centangMetadata;
    Spinner spinLebar, spinTinggi, spinPreset, spinFormat, spinFilter, spinEfek;

    int presetIdx = 0, formatIdx = 0, filterIdx = 0, efekIdx = 0;
    int lebarIdx = 5, tinggiIdx = 5; // bawaan 1400 persis lama
    boolean modeGosok = false;
    float gosokX = -1, gosokY = -1;
    int formatMassalIdx = 0;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Kepala persis lama: pratinjau memenuhi area atas, tanpa judul.
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        String path = Ui.pathDariIntent(this, "foto-masuk.jpg");
        if (path == null || path.isEmpty()) {
            Ui.tombol(this, akar, "Pilih Foto", v -> pilihGambar(20, false));
        }
        pratinjau = new ImageView(this);
        pratinjau.setAdjustViewBounds(true);
        pratinjau.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pratinjau.setContentDescription("Pratinjau foto, belum ada foto");
        akar.addView(pratinjau, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        pratinjau.setOnTouchListener((v, e) -> sentuhPratinjau(e));

        areaTab = new LinearLayout(this);
        areaTab.setOrientation(LinearLayout.VERTICAL);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(areaTab);
        akar.addView(gulir, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        buatDaftarTab();
        for (int i = 0; i < TAB.length; i++) panel[i] = buatPanel(i);
        tampilDaftarTab();

        // Footer menempel di bawah, persis lama.
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        Ui.tombol(this, footer, "Terapkan Efek", v -> terapkanEfek());
        Ui.tombol(this, footer, "Simpan Gambar", v -> simpanGambar());
        Button btnTambahan = Ui.tombol(this, footer,
                "Kolase, Massal, Dokumen", v -> dialogAlatTambahan());
        btnTambahan.setContentDescription(
                "Alat foto tambahan: kolase foto, kompres dan ubah format massal, perjelas dokumen");
        akar.addView(footer);
        setContentView(akar);

        if (path != null && !path.isEmpty()) muatDariBerkas(new File(path));
    }

    Spinner spinnerPilihan(LinearLayout p, String label, String[] pilihan,
            int terpilih, java.util.function.IntConsumer saatPilih) {
        Ui.teks(this, p, label);
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, pilihan);
        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(adapter);
        sp.setSelection(terpilih);
        sp.setContentDescription(label + ", kini " + pilihan[terpilih]);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view,
                    int posisi, long id) {
                sp.setContentDescription(label + ", kini " + pilihan[posisi]);
                saatPilih.accept(posisi);
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        p.addView(sp);
        return sp;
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
            case 0: { // Ukuran: spinner nilai persis lama
                LinearLayout p = panelBaru("Ukuran");
                String[] nilai = new String[NILAI_UKURAN.length];
                for (int i = 0; i < nilai.length; i++)
                    nilai[i] = String.valueOf(NILAI_UKURAN[i]);
                spinLebar = spinnerPilihan(p, "Lebar (piksel)", nilai, lebarIdx,
                        v -> lebarIdx = v);
                spinTinggi = spinnerPilihan(p, "Tinggi (piksel)", nilai, tinggiIdx,
                        v -> tinggiIdx = v);
                spinPreset = spinnerPilihan(p, "Preset Rasio", PRESET, presetIdx,
                        v -> presetIdx = v);
                spinFormat = spinnerPilihan(p, "Format", FORMAT, formatIdx,
                        v -> formatIdx = v);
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
                kKecerahan = Ui.kolom(this, p, "Kecerahan", "100",
                        "persen 0 sampai 200, 100 normal", null);
                kKontras = Ui.kolom(this, p, "Kontras", "100",
                        "persen 0 sampai 200, 100 normal", null);
                kSaturasi = Ui.kolom(this, p, "Saturasi (Ketebalan Warna)", "100",
                        "persen 0 sampai 200, 100 normal", null);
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
                            ? "MODE HAPUS AKTIF" : "Gosok Hapus Watermark";
                    tombolGosok.setText(label);
                    tombolGosok.setContentDescription(label);
                    Ui.toast(this, modeGosok ? "Mode Hapus Aktif" : "Mode Normal");
                });
                return p;
            }
            case 4: { // Filter: pilihan tunggal spinner, terpilih terbaca
                LinearLayout p = panelBaru("Filter");
                spinFilter = spinnerPilihan(p, "Pilih Filter Warna:", FILTER,
                        filterIdx, v -> filterIdx = v);
                return p;
            }
            default: { // Efek
                LinearLayout p = panelBaru("Efek");
                spinEfek = spinnerPilihan(p, "Pilih Efek Foto:", EFEK,
                        efekIdx, v -> efekIdx = v);
                return p;
            }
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
            List<Uri> daftar = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++)
                    daftar.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) daftar.add(data.getData());
            if (daftar.size() < 2) {
                Ui.toast(this, "Pilih minimal 2 foto untuk kolase.");
            } else {
                buatKolase(daftar.subList(0, Math.min(4, daftar.size())));
            }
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
        gantiGambar(hasil, h, w, null);
    }
    void balik() {
        if (!adaFoto()) return;
        int w = gambar.getWidth(), h = gambar.getHeight();
        int[] px = pikselDari(gambar);
        int[] hasil = new int[px.length];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) hasil[y * w + (w - 1 - x)] = px[y * w + x];
        gantiGambar(hasil, w, h, null);
    }

    // ---------- teks di tengah foto ----------
    void tambahTeks() {
        if (!adaFoto()) return;
        // Kolom teks di tab memang mati di lama; Tambah membuka dialog ini.
        EditText kolom = new EditText(this);
        kolom.setHint("Ketik teks di sini...");
        kolom.setContentDescription("Kolom teks");
        new AlertDialog.Builder(this)
                .setTitle("Tulis Teks & Pilih Warna")
                .setView(kolom)
                .setPositiveButton("Lanjut Pilih Warna", (d, w) -> {
                    String teks = kolom.getText().toString();
                    new AlertDialog.Builder(this).setTitle("Pilih Warna Teks")
                            .setItems(NAMA_WARNA, (d2, w2) -> gambarTeks(teks,
                                    NILAI_WARNA[w2], NAMA_WARNA[w2]))
                            .show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }
    void gambarTeks(String teks, int warna, String namaWarna) {
        Bitmap hasil = gambar.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(hasil);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(warna);
        p.setTextSize(hasil.getWidth() / 15f);
        p.setShadowLayer(5, 5, 5, 0xFF000000);
        c.drawText(teks, 50, hasil.getHeight() / 2f, p);
        tampilkan(hasil, "hasil edit");
        Ui.toast(this, "Teks warna " + namaWarna + " ditambahkan");
    }

    // ---------- gosok hapus watermark ----------
    boolean sentuhPratinjau(MotionEvent e) {
        if (!modeGosok || gambar == null) return false;
        int aksi = e.getActionMasked();
        if (aksi != MotionEvent.ACTION_DOWN && aksi != MotionEvent.ACTION_MOVE
                && aksi != MotionEvent.ACTION_UP) return true;
        // Pemetaan sederhana persis lama.
        float bmpX = e.getX() * gambar.getWidth()
                / Math.max(1, pratinjau.getWidth());
        float bmpY = e.getY() * gambar.getHeight()
                / Math.max(1, pratinjau.getHeight());
        if (aksi == MotionEvent.ACTION_DOWN || gosokX < 0) {
            gosokX = bmpX; gosokY = bmpY;
        }
        if (!gambar.isMutable())
            gambar = gambar.copy(Bitmap.Config.ARGB_8888, true);
        Paint p = new Paint();
        p.setColor(0x00000000);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        p.setStrokeWidth(80);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setMaskFilter(new BlurMaskFilter(40, BlurMaskFilter.Blur.NORMAL));
        new Canvas(gambar).drawLine(gosokX, gosokY, bmpX, bmpY, p);
        gosokX = bmpX; gosokY = bmpY;
        pratinjau.setImageBitmap(gambar);
        if (aksi == MotionEvent.ACTION_UP) { gosokX = -1; gosokY = -1; }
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
        // Terapkan SELALU mengubah ukuran ke spinner/preset, persis lama.
        final int lebarBaru = NILAI_UKURAN[lebarIdx];
        final int tinggiBaru;
        switch (presetIdx) {
            case 1: tinggiBaru = lebarBaru; break;
            case 2: tinggiBaru = lebarBaru * 4 / 3; break;
            case 3: tinggiBaru = lebarBaru * 6 / 4; break;
            case 4: tinggiBaru = lebarBaru * 9 / 16; break;
            default: tinggiBaru = NILAI_UKURAN[tinggiIdx]; break;
        }
        new Thread(() -> {
            try {
                int w = sumber.getWidth(), h = sumber.getHeight();
                int[] px = pikselDari(sumber);
                px = warnaLama(px, kecerahan, kontras, saturasi);
                px = terapkanFilter(px, w, h, fIdx);
                px = terapkanEfekFoto(px, w, h, eIdx);
                if (lebarBaru != w || tinggiBaru != h) {
                    px = MesinBerkas.ubahUkuran(px, w, h, lebarBaru, tinggiBaru);
                    w = lebarBaru; h = tinggiBaru;
                }
                final int[] hasilPx = px;
                final int hasilW = w, hasilH = h;
                // Pilihan warna/filter/efek/ukuran DIPERTAHANKAN, persis lama.
                runOnUiThread(() -> gantiGambar(hasilPx, hasilW, hasilH,
                        "Filter dan Efek Diterapkan!"));
            } catch (OutOfMemoryError e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Memori tidak cukup, perkecil ukuran foto dulu"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    /** Rumus warna lama: saturasi matrix dulu, lalu
     *  scale = brightness * contrast, translate = (-0.5*scale + 0.5)*255. */
    static int[] warnaLama(int[] px, double kecerahan, double kontras,
            double saturasi) {
        double sat = saturasi / 100.0;
        double scale = (kecerahan / 100.0) * (kontras / 100.0);
        double translate = (-0.5 * scale + 0.5) * 255;
        double inv = 1 - sat;
        double rR = 0.213 * inv + sat, rG = 0.715 * inv, rB = 0.072 * inv;
        double gR = 0.213 * inv, gG = 0.715 * inv + sat, gB = 0.072 * inv;
        double bR = 0.213 * inv, bG = 0.715 * inv, bB = 0.072 * inv + sat;
        return petakan(px, px.length, 1, (r, g, b, x, y) -> rgb(
                (rR * r + rG * g + rB * b) * scale + translate,
                (gR * r + gG * g + gB * b) * scale + translate,
                (bR * r + bG * g + bB * b) * scale + translate));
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
        if (idx == 2) return Build.VERSION.SDK_INT >= 30
                ? Bitmap.CompressFormat.WEBP_LOSSLESS
                : Bitmap.CompressFormat.WEBP;
        return Bitmap.CompressFormat.JPEG;
    }
    /** Daftarkan hasil ke MediaStore, persis lama. */
    void daftarMediaStore(File berkas, String mime, String jalurRelatif) {
        try {
            ContentValues nilai = new ContentValues();
            nilai.put(MediaStore.Images.Media.DISPLAY_NAME, berkas.getName());
            nilai.put(MediaStore.Images.Media.MIME_TYPE, mime);
            if (Build.VERSION.SDK_INT >= 29) {
                nilai.put(MediaStore.Images.Media.RELATIVE_PATH, jalurRelatif);
            } else {
                nilai.put(MediaStore.Images.Media.DATA, berkas.getAbsolutePath());
            }
            getContentResolver().insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, nilai);
        } catch (Exception ignored) {}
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
        new Thread(() -> {
            try {
                String nama = "EDIT_" + System.currentTimeMillis()
                        + "." + ekstensiFormat(fIdx);
                File tujuan = new File(folderHasil("Edit_Gambar"), nama);
                tulisGambar(sumber, tujuan, fIdx, mutu);
                daftarMediaStore(tujuan, "image/" + ekstensiFormat(fIdx),
                        "PlaProjects/Edit_Gambar");
                runOnUiThread(() -> {
                    Ui.toast(this, "Gambar disimpan di PlaProjects/Edit_Gambar");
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
                        pilihGambar(21, true);
                    } else if (w == 1) {
                        Ui.toast(this, "Pilih banyak foto untuk dikompres massal");
                        pilihGambar(22, true);
                    } else if (w == 2) {
                        new AlertDialog.Builder(this)
                                .setTitle("Ubah Format Massal ke")
                                .setItems(new String[]{"JPG", "PNG", "WebP"},
                                        (d2, w2) -> {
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
            // Matrix abu kontras lama: tiap kanal 0,6+0,6+0,6, geser -40.
            int[] px = petakan(pikselDari(sumber), w, h, (r, g, b, x, y) -> {
                int v = jepit255(0.6 * r + 0.6 * g + 0.6 * b - 40);
                return rgb(v, v, v);
            });
            runOnUiThread(() -> gantiGambar(px, w, h,
                    "Dokumen diperjelas (abu-abu kontras tinggi). "
                            + "Tinggal Simpan Gambar."));
        }).start();
    }
    void buatKolase(List<Uri> daftar) {
        new Thread(() -> {
            try {
                List<Bitmap> foto = new ArrayList<>();
                for (Uri uri : daftar) {
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        Bitmap bmp = dekodeFoto(bacaSemua(in), 1024);
                        if (bmp == null) throw new Exception("tidak terbaca");
                        foto.add(bmp);
                    }
                }
                int sel = 512;
                int kolom = 2;
                int baris = (foto.size() + kolom - 1) / kolom;
                Bitmap kolase = Bitmap.createBitmap(kolom * sel, baris * sel,
                        Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(kolase);
                c.drawColor(0xFFFFFFFF);
                for (int i = 0; i < foto.size(); i++) {
                    Bitmap skala = Bitmap.createScaledBitmap(foto.get(i),
                            sel, sel, true);
                    c.drawBitmap(skala, (i % kolom) * sel, (i / kolom) * sel, null);
                }
                final int n = foto.size();
                // Hasil jadi gambar editor, BELUM tersimpan sampai Simpan.
                runOnUiThread(() -> {
                    tampilkan(kolase, "kolase");
                    Ui.toast(this, "Kolase " + n
                            + " foto dibuat. Tinggal Simpan Gambar.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Foto tidak terbaca."));
            }
        }).start();
    }
    /** Massal persis lama: kompres sisi terpanjang maks 1280 mutu 80;
     *  ubah format ukuran asli mutu 80. Nama MASSAL_<millis>_<ok>. */
    void prosesMassal(List<Uri> daftar, boolean kompres) {
        final int fIdx = kompres ? formatIdx : formatMassalIdx;
        Ui.toast(this, "Memproses " + daftar.size() + " foto secara massal...");
        new Thread(() -> {
            int ok = 0;
            for (Uri uri : daftar) {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    Bitmap bmp = dekodeFoto(bacaSemua(in), kompres ? 1280 : 6000);
                    if (bmp == null) continue;
                    if (kompres) {
                        int w = bmp.getWidth(), h = bmp.getHeight();
                        int maks = Math.max(w, h);
                        if (maks > 1280) {
                            int nw = Math.max(1, w * 1280 / maks);
                            int nh = Math.max(1, h * 1280 / maks);
                            bmp = Bitmap.createScaledBitmap(bmp, nw, nh, true);
                        }
                    }
                    String nama = "MASSAL_" + System.currentTimeMillis() + "_" + ok
                            + "." + ekstensiFormat(fIdx);
                    File tujuan = new File(folderHasil("Massal"), nama);
                    tulisGambar(bmp, tujuan, fIdx, 80);
                    daftarMediaStore(tujuan, "image/" + ekstensiFormat(fIdx),
                            "PlaProjects/Massal");
                    ok++;
                } catch (Exception ignored) {}
            }
            final int jumlah = ok;
            runOnUiThread(() -> {
                Ui.toast(this, "Selesai: " + jumlah + " dari " + daftar.size()
                        + " foto tersimpan di PlaProjects/Massal");
                if (jumlah > 0) Ui.nadaSelesai(this);
            });
        }).start();
    }
}
