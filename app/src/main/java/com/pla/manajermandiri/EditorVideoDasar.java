package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Bagian dasar EditorVideoActivity: field/keadaan alat, daftar nama alat/filter/efek/SFX dan tipe bersama (Setelan, PenyediaBingkai, UbahPiksel, AudioHasil).
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class EditorVideoDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void pilih(int kode, String tipe, boolean banyak);
    abstract void segarkanInfoVideo();
    abstract void putarHasil();
    abstract void dialogAlatLanjutan();
    abstract void dialogEkspor();
    abstract void ambilSuara();
    abstract void ambilGambar();
    abstract void mulaiEksporUtama();
    abstract void kompresVideo();
    abstract void putarVideo90();
    abstract Setelan ambilSetelan();
    abstract PenyediaBingkai buatPenyedia(int lebar, int tinggi, int fps, boolean lengkap, boolean putar90, Setelan s) throws Exception;
    abstract Bitmap olahBingkai(Bitmap mentah, int lebar, int tinggi, boolean lengkap, boolean putar90, Setelan s);
    abstract void encodeVideo(PenyediaBingkai penyedia, File tujuan, int fps) throws Exception;
    abstract EditorVideoAudioSfx.AudioMentah buatAudioMentah(double durasiKeluarDetik, boolean lengkap, Setelan s);
    abstract void tulisGif(PenyediaBingkai penyedia, File tujuan) throws Exception;

    static final String[] ALAT = {"Gambar", "Video", "Durasi", "Audio", "Rasio",
            "Warna", "Teks", "Kecepatan", "Volume", "Efek", "Putar", "Balik",
            "Mute", "Jadikan GIF", "Ambil Suara", "Ambil Gambar", "Kompres",
            "Putar Video"};

    static final String[] RASIO = {"16:9 (Lanskap)", "9:16 (Potret/TikTok)",
            "1:1 (Persegi)"};

    static final double[][] RASIO_NILAI = {{16, 9}, {9, 16}, {1, 1}};

    static final String[] FILTER = {"Normal", "Kulit Halus Pro",
            "Wajah Cerah Natural", "Mata Tajam & Glowing", "Bibir Merah Alami",
            "Rona Pipi Soft", "Anti-Keriput Halus", "Ton Warna Sinematik",
            "Glow Kulit Premium", "Vintage", "Sepia", "Black & White", "HDR",
            "Cyberpunk", "Neon", "Retro", "Cinematic", "Cold", "Warm", "Fade",
            "Dramatic", "Pastel", "Glitch", "Invert"};

    static final String[] EFEK_VISUAL = {"Normal", "Hitam Putih", "Sepia",
            "Vintage", "Invert", "Vignette", "Glitch/VHS", "Mirror", "Cartoon",
            "Sketch", "Oil Painting", "Pixelate", "Blur Area",
            "Blur Background", "Slow Motion", "Time-lapse", "Boomerang",
            "Freeze Frame", "Speed Ramping"};

    static final String[] SFX = {"Tidak Ada", "Tepuk Tangan", "Hujan", "Angin",
            "Suara Hati (Detak)", "Petir", "Sorak Sorai", "Sirene",
            "Klik Kamera", "Bunyi Pop", "Whoosh", "Alarm"};

    static final String[] POSISI_TEKS = {"Kiri Atas", "Tengah Atas", "Kanan Atas",
            "Kiri Tengah", "Tengah", "Kanan Tengah", "Kiri Bawah", "Tengah Bawah",
            "Kanan Bawah"};

    static final String[] NAMA_WARNA_TEKS = {"Putih", "Hitam", "Kuning", "Merah",
            "Biru", "Hijau"};

    static final int[] NILAI_WARNA_TEKS = {0xFFFFFFFF, 0xFF000000, 0xFFFFFF00,
            0xFFFF0000, 0xFF0000FF, 0xFF00C000};

    static final String[] RESOLUSI = {"400p (Hemat Data)", "720p (HD)",
            "1080p (Full HD)"};

    // 400p lama memetakan 640x360; tinggi 360/720/1080, lebar dari rasio.
    static final int[] RESOLUSI_TINGGI = {360, 720, 1080};

    File sumber;

    // video utama
    File hasilTerakhir;

    List<File> gambarSlideshow = new ArrayList<>();

    File audioLatar;

    VideoView pratinjau;

    TextView info, infoGambar, infoVideo, infoAudio;

    LinearLayout areaAlat, daftarAlat;

    HashMap<String, LinearLayout> panel = new HashMap<>();

    Button[] tombolAlat = new Button[ALAT.length];

    boolean panelTerbuka = false;

    EditText kDurasi, kKecerahan, kKontras, kSaturasi, kTeks, kKecepatan, kVolume;

    Button tombolFilter, tombolEfekVisual, tombolSfx, tombolPosisi, tombolWarnaTeks;

    Button[] tombolRasio = new Button[RASIO.length];

    int rasioIdx = 0, filterIdx = 0, efekIdx = 0, sfxIdx = 0;

    int posisiTeksIdx = 0, warnaTeksIdx = 0;

    int resolusiIdx = 0, fpsEkspor = 30;

    boolean balikAktif = false, muteAktif = false, gifAktif = false, cepat2x = false;

    boolean lanskap = false;

    boolean pakaiSlideshow = false;

    // pilihan media terakhir yang berlaku
    double trimMulaiDetik = 0, trimSelesaiDetik = -1;

    // ---------- penyedia bingkai ekspor ----------
    static class Setelan {
        double kecerahan = 100, kontras = 100, saturasi = 100;
        double kecepatan = 1.0, volume = 100, durasiPerGambar = 3;
        String teks = "";
    }

    abstract class PenyediaBingkai {
        int lebar, tinggi, fps;
        long totalBingkai;
        double durasiKeluarDetik;
        abstract Bitmap bingkai(long indeks) throws Exception;
        void tutup() {}
    }

    interface UbahPiksel { int ubah(int r, int g, int b, int x, int y); }

    // ---------- audio ekspor + SFX sintesis ----------
    static class AudioHasil {
        float[] pcm;
        int fs = 44100;
        String catatan;
    }
}
