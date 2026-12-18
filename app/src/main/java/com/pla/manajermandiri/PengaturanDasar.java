package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bagian dasar PengaturanActivity: field/keadaan pengaturan dan PemeriksaIzin.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class PengaturanDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void halamanTampilan();
    abstract void halamanFitur();
    abstract void halamanTersembunyi();
    abstract String periksaBerkasTitik();
    abstract void halamanRincian();
    abstract void halamanSuara();
    abstract void halamanTeks();
    abstract void halamanIzin();
    abstract Switch saklarMentah(String label);
    abstract void saklar(String label, String cd, String kunci, boolean bawaan);
    abstract void saklarToast(String label, String cd, String kunci, boolean bawaan, String toastNyala, String toastMati, boolean panjang);

    LinearLayout isi;

    Button fabKembali;

    boolean diMenuUtama = true;

    String seksiKini = "";

    String hasilPeriksaTitik;

    // untuk tombol Salin Hasil Pemeriksaan
    final List<Runnable> penyegarIzin = new ArrayList<>();

    Runnable penyegarTersembunyi;

    // ===== Editor Teks dan Aksesibilitas =====
    static final String[] NAMA_WARNA = WarnaAksen.NAMA;

    interface PemeriksaIzin { boolean sudah(); }
}
