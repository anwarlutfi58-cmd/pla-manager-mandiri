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
/** Berkas ini hanya nama publik AplikasiActivity; isi terpisah per bagian:
 * AplikasiDasar, AplikasiLayar, AplikasiTabUrut, AplikasiDaftar, AplikasiAksiDialog, AplikasiAksi.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public class AplikasiActivity extends AplikasiAksi {
}
