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

/** Bagian EditorFotoActivity: daur hidup layar, daftar tab dan panel alat foto.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorFotoActivity, bukan layar/kelas tersendiri. */
abstract class EditorFotoPanel extends EditorFotoDasar {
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
}
