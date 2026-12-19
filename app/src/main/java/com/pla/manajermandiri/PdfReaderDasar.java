package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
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
import java.util.List;
import java.util.Locale;

/** Bagian dasar PdfReaderActivity: field/keadaan bersama, penolong layar dan penyedia berkas pembaca PDF.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class PdfReaderDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void muat(String kataSandi);
    abstract void keHalaman(int indeks);
    abstract void dialogLompat();
    abstract void gambarHalaman();
    abstract void bacaTeks(boolean halamanIniSaja);
    abstract void bagikan();
    abstract void bukaDiAplikasiLain();
    TextView tvJudul, tvInfo, tvStatus;
    ImageView ivHalaman;
    Button btnSebelumnya, btnBerikutnya;

    File berkas;
    String namaBerkas = "dokumen.pdf";
    PdfRenderer renderer;
    ParcelFileDescriptor deskriptor;
    int jumlahHalaman = 0;
    int halamanKini = 0;
    float perbesaran = 1.0f;
    int putaran = 0;
    boolean kataSandiDitanyakan = false;
    boolean hancur = false;
    /** Byte PDF yang sudah terbuka (hasil dekripsi bila terkunci). */
    byte[] byteTerbuka;

    final Object kunciRender = new Object();
    volatile int tokenRender = 0;
    Bitmap bitmapTampil;

    int dp(int nilai) {
        return Math.round(nilai * getResources().getDisplayMetrics().density);
    }

    LinearLayout barisTombol(LinearLayout induk) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        induk.addView(baris, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return baris;
    }

    Button tombolBaris(LinearLayout baris, String label, String deskripsi,
                               View.OnClickListener klik) {
        Button tombol = new Button(this);
        tombol.setText(label);
        tombol.setContentDescription(deskripsi);
        WarnaAksen.terapkan(this, tombol);
        Ui.rapikanTombol(this, tombol);
        tombol.setOnClickListener(klik);
        baris.addView(tombol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return tombol;
    }

    // ===== Bagikan / buka di aplikasi lain (provider persis lama) =====

    /**
     * Uri FileProvider buatan sendiri: authority ${applicationId}.provider
     * dengan akar root_semua (root-path ".", persis file_paths lama yang
     * ditambah kelompok lain), jadi jalurnya adalah jalur mutlak berkas.
     */
    static Uri uriPenyedia(Context konteks, File berkas) {
        // Penyedia ${applicationId}.provider (Ui.PenyediaBerkas)
        // membaca jalur mutlak langsung dari Uri.
        return Ui.uriBerkas(konteks, berkas);
    }

    /** Bagikan berkas persis ShareHelper lama. */
    static void bagikanBerkas(Activity aktivitas, File berkas, String mime) {
        try {
            Uri uri = uriPenyedia(aktivitas, berkas);
            Intent kirim = new Intent(Intent.ACTION_SEND);
            kirim.setType(mime);
            kirim.putExtra(Intent.EXTRA_STREAM, uri);
            kirim.setClipData(ClipData.newUri(
                    aktivitas.getContentResolver(), "File", uri));
            kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            aktivitas.startActivity(Intent.createChooser(kirim, "Bagikan File via"));
            Ui.nadaSelesai(aktivitas, Ui.NADA_KIRIM_DOKUMEN);
        } catch (Exception e) {
            Toast.makeText(aktivitas, "Gagal membagikan: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    // ===== Utilitas =====
    String formatPerbesaran() {
        return String.format(new Locale("id", "ID"), "%.1f", perbesaran);
    }

    void status(String pesan) {
        tvStatus.setText(pesan);
        if (!pesan.isEmpty()) umumkan(pesan);
    }

    void umumkan(String pesan) {
        try { tvInfo.announceForAccessibility(pesan); } catch (Exception ignored) {}
    }

    void gagalDanTutup(String pesan) {
        status("");
        new AlertDialog.Builder(this)
                .setTitle("Belum Bisa Dibuka")
                .setMessage(pesan)
                .setPositiveButton("Tutup", (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .show();
    }

    void toast(String pesan) {
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }
}
