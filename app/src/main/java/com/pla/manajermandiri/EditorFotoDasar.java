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

/** Bagian dasar EditorFotoActivity: field/keadaan alat foto, daftar tab/preset/filter/efek dan UbahPiksel.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class EditorFotoDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void pilihGambar(int kode, boolean banyak);
    abstract void muatDariBerkas(File f);
    abstract void putar(boolean kanan);
    abstract void balik();
    abstract void tambahTeks();
    abstract boolean sentuhPratinjau(MotionEvent e);
    abstract void terapkanEfek();
    abstract void simpanGambar();
    abstract void dialogAlatTambahan();
    abstract void buatKolase(List<Uri> daftar);
    abstract void prosesMassal(List<Uri> daftar, boolean kompres);

    static final String[] TAB = {"Ukuran", "Putar", "Warna", "Lainnya", "Filter", "Efek"};

    static final String[] PRESET = {"Bebas", "1:1 (Persegi)", "3:4 (Pas Foto)",
            "4:6 (Pas Foto)", "16:9 (Video)"};

    static final double[][] PRESET_RASIO = {{0, 0}, {1, 1}, {3, 4}, {4, 6}, {16, 9}};

    static final String[] FORMAT = {"JPG", "PNG", "WEBP", "BMP",
            "GIF", "TIFF", "TGA", "PPM"};

    // Tanpa "Lime": nilainya persis sama dengan "Hijau" (0xFF00FF00),
    // jadi satu warna tidak muncul dua kali dengan nama berbeda.
    static final String[] NAMA_WARNA = {"Merah", "Biru", "Hijau", "Kuning", "Hitam",
            "Putih", "Ungu", "Oranye", "Pink", "Coklat", "Abu-abu", "Cyan", "Magenta",
            "Navy", "Teal", "Gold", "Silver", "Maroon", "Olive"};

    static final int[] NILAI_WARNA = {0xFFFF0000, 0xFF0000FF, 0xFF00FF00, 0xFFFFFF00,
            0xFF000000, 0xFFFFFFFF, 0xFF800080, 0xFFFFA500, 0xFFFFC0CB, 0xFF8B4513,
            0xFF808080, 0xFF00FFFF, 0xFFFF00FF, 0xFF000080, 0xFF008080,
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

    int lebarIdx = 5, tinggiIdx = 5;

    // bawaan 1400 persis lama
    boolean modeGosok = false;

    float gosokX = -1, gosokY = -1;

    int formatMassalIdx = 0;

    interface UbahPiksel { int ubah(int r, int g, int b, int x, int y); }
}
