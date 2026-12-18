package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.pla.manajermandiri.mesin.MesinDaftar;
import com.pla.manajermandiri.mesin.MesinPenyimpanan;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** Bagian dasar MainActivity: field/keadaan Beranda, penerima mini player dan kode izin.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class BerandaDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void mulaiGrid();
    abstract Button tombolKartu(String label, View.OnClickListener klik);
    abstract Button tombolMiniBeranda(String label, View.OnClickListener klik);
    abstract Button kartuFitur(String label, String kunci, Boolean bawaan, View.OnClickListener klik);
    abstract void selaraskanKartu();
    abstract void kategori(String nama, String kunci);
    abstract void buka(Class<?> kelas);
    abstract void bukaPenjelajah(String path);
    abstract void bukaKartuSd();
    abstract void pilihBerkas(String mime, int kode);
    abstract void mintaIzinPenyimpananPertama();
    abstract boolean mungkinTampilIzinPemasanganBaru();
    abstract void segarkanPenyimpanan();
    abstract void muatStatistikKategori();
    abstract Map<String, long[]> hitungSemuaKategori();
    abstract void segarkanDariTombol();
    abstract void segarkanMini();
    abstract void ketukPutarMini();
    abstract void bukaPemutarPenuhDariBeranda();

    LinearLayout isi;

    Button btnSegarkan, btnInternal, btnSd, btnAplikasi;

    final Map<String, Button> btnKategori = new HashMap<>();

    LinearLayout miniBar;

    TextView miniJudul, miniAntrean;

    Button miniPutar;

    final ExecutorService latarPenyimpanan = Executors.newSingleThreadExecutor();

    final ExecutorService latarKategori = Executors.newSingleThreadExecutor();

    Future<?> tugasPenyimpanan;

    Future<?> tugasKategori;

    final AtomicInteger generasiPenyimpanan = new AtomicInteger();

    final AtomicInteger generasiKategori = new AtomicInteger();

    boolean segarkanBerjalan = false;

    // Mini ditutup untuk sesi ini: sembunyi sampai lagu lain diputar.
    static String miniDitutupJalur = "";

    String miniSembuhJalur = "";

    String miniSembuhSatuJalur = "";

    boolean penerimaTerdaftar = false;

    static final int KODE_IZIN_MEDIA = 61;

    static final int KODE_PILIH_GAMBAR = 62;

    static final int KODE_PILIH_AUDIO = 63;

    final BroadcastReceiver penerimaMini = new BroadcastReceiver() {
        public void onReceive(Context ctx, Intent intent) {
            if (intent == null) return;
            if (PemutarService.AKSI_KEADAAN.equals(intent.getAction())
                    || PemutarService.AKSI_SELESAI.equals(intent.getAction()))
                segarkanMini();
        }
    };

    final Map<String, Button> kartu = new HashMap<>();

    final Map<String, Boolean> kartuBawaan = new HashMap<>();

    /** bawaan null = saklar tampil terpisah bermigrasi dari keadaan
     * layanan lama (Equalizer/Pemisah Suara, pola yang sama). */
    // Grid menu Beranda persis lama: 3 kolom, kartu padding 8dp,
    // ikon buatan sendiri 40dp (penyimpanan 48dp) di atas label
    // 12sp, label dan urutannya sama. Dulu tiap menu tombol
    // selebar layar bertumpuk sehingga Beranda terlihat besar.
    LinearLayout barisGridKini;

    int isiGridKini;

    static final Set<String> EKSTENSI_PINDAI = new HashSet<>(java.util.Arrays.asList(
            "jpg", "jpeg", "png", "webp", "gif", "bmp",
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus", "amr", "mid",
            "mp2", "mp1", "mpa", "adts", "m4b", "m4r", "oga", "awb",
            "midi", "kar", "mka", "weba", "3ga", "ac3", "eac3", "dts",
            "aiff", "aif", "aifc", "au", "snd", "caf", "voc", "w64",
            "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts",
            "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
            "csv", "epub", "rtf", "odt"));
}
