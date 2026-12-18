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

/** Bagian dasar AplikasiActivity: field/keadaan daftar aplikasi dan penerima hapus.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class AplikasiDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void gambarTab();
    abstract void dialogUrut();
    abstract void muat(boolean dariSegarkan);
    abstract void urutkan(List<ApplicationInfo> daftar);
    abstract void tampilkanDaftar();
    abstract void dialogAksi(ApplicationInfo a);
    abstract void buka(ApplicationInfo a);
    abstract void bagikan(ApplicationInfo a);
    abstract void hapus(ApplicationInfo a);
    abstract void cadangkan(ApplicationInfo a);

    static final String[] PILIHAN_URUT = {
            "Nama (A-Z)", "Nama (Z-A)", "Terbaru Diinstal",
            "Terlama Diinstal", "Ukuran Terbesar", "Ukuran Terkecil"};

    TextView tvHitungan;

    ImageButton btnSegarkan;

    LinearLayout barisTab, wadahDaftar;

    final List<ApplicationInfo> semua = new ArrayList<>();

    final List<ApplicationInfo> diunduh = new ArrayList<>();

    final Map<String, String> namaPaket = new HashMap<>();

    int tab = 0;

    // 0 SEMUA, 1 DIUNDUH
    boolean pertamaResume = true;

    boolean memuat;

    String paketMenungguHapus;

    // Selesai hapus didengar lewat ACTION_PACKAGE_REMOVED yang cocok;
    // EXTRA_REPLACING adalah pembaruan, bukan penghapusan. Batal di
    // dialog sistem = tidak ada nada.
    final BroadcastReceiver penerimaHapus = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            String paket = i.getData() != null
                    ? i.getData().getSchemeSpecificPart() : null;
            if (!i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                    && paket != null && paket.equals(paketMenungguHapus)) {
                paketMenungguHapus = null;
                Ui.nadaSelesai(AplikasiDasar.this, Ui.NADA_APLIKASI);
                muat(false);
            }
        }
    };
}
