package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ContentValues;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinPdf;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Bagian dasar PdfActivity: field/keadaan bersama, tipe bersama dan penolong bersama layar PLA TXT ke PDF.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class PdfDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void segarkanLabelPengaturan();
    abstract void dialogPilihan(String judul, String[] pilihan, int kini, java.util.function.IntConsumer dipilih);
    abstract CheckBox centangTersimpan(LinearLayout wadah, String label, String kunci, String kunciLamaMandiri, boolean bawaan);
    abstract EditText kolomTeksTersimpan(LinearLayout wadah, String label, String petunjuk, String deskripsi, String kunci, String kunciLamaMandiri);
    abstract void tampilkanButir();
    abstract void mulaiUbah();
    abstract void jalankanUbah(List<Butir> sasaran, String namaGabungan);
    abstract void tampilkanHasil();
    abstract void tambahRiwayat(Hasil h);
    abstract void tampilkanRiwayat();
    abstract void suntingIsiPdf(File berkasPdf);
    static final int PILIH_TEKS = 40;
    static final int PILIH_PDF = 41;

    static final String[] NAMA_KERTAS = {"A4", "Letter", "Legal/F4"};
    static final String[] NAMA_MARGIN = {"Sempit", "Sedang", "Lebar"};
    static final String[] NAMA_MODE = {
            "Satu Berkas, Satu PDF",
            "Banyak Berkas, Banyak PDF",
            "Banyak Berkas Digabung Jadi Satu PDF"};

    static final class Butir {
        final File berkas;
        final String nama;
        Butir(File berkas, String nama) { this.berkas = berkas; this.nama = nama; }
    }

    static final class Hasil {
        final File berkas;
        final File sumber;
        final int halaman;
        Hasil(File berkas, File sumber, int halaman) {
            this.berkas = berkas; this.sumber = sumber; this.halaman = halaman;
        }
    }

    static final class Riwayat {
        String nama, path, sumber;
        int halaman;
        long waktu;
    }

    final List<Butir> daftarButir = new ArrayList<>();
    final List<Hasil> daftarHasil = new ArrayList<>();
    boolean mengubah = false;
    boolean hancur = false;

    LinearLayout wadahBerkas, wadahHasil, wadahRiwayat;
    TextView tvKosongBerkas, tvKosongRiwayat, tvKemajuan;
    Button btnMode, btnKertas, btnOrientasi, btnMargin, btnPerataan,
            btnJenisHuruf, btnUbah;
    TextView tvUkuranHuruf, tvSpasiBaris;
    SeekBar seekUkuran, seekSpasi;
    EditText kolomPenulis, kolomTandaAir, kolomSandi;
    CheckBox centangJudulKepala, centangNomor, centangTanggalKaki,
            centangTanggalNama;

    SharedPreferences prefs() {
        return Ui.prefs(this);
    }

    // Kunci pengaturan persis lama; kunci mandiri sebelumnya dibaca
    // sebagai cadangan supaya pengaturan pengguna tidak hilang.
    int prefInt(String kunci, String kunciLamaMandiri, int bawaan) {
        SharedPreferences p = prefs();
        if (p.contains(kunci)) return p.getInt(kunci, bawaan);
        return p.getInt(kunciLamaMandiri, bawaan);
    }
    boolean prefBool(String kunci, String kunciLamaMandiri, boolean bawaan) {
        SharedPreferences p = prefs();
        if (p.contains(kunci)) return p.getBoolean(kunci, bawaan);
        return p.getBoolean(kunciLamaMandiri, bawaan);
    }
    String prefTeks(String kunci, String kunciLamaMandiri) {
        SharedPreferences p = prefs();
        String v = p.getString(kunci, null);
        if (v != null) return v;
        v = p.getString(kunciLamaMandiri, "");
        return v == null ? "" : v;
    }

    static String formatSpasi(int persen) {
        return String.format(new Locale("id", "ID"), "%.1f", persen / 100f);
    }

    static void aturLabel(Button tombol, String label) {
        tombol.setText(label);
        tombol.setContentDescription(label);
    }

    static int batasi(int nilai, int min, int maks) {
        return Math.max(min, Math.min(maks, nilai));
    }

    /** Galat dengan pesan Bahasa Indonesia persis lama. */
    static final class GalatPesan extends Exception {
        GalatPesan(String pesan) { super(pesan); }
    }

    // ===== Utilitas =====
    void kemajuan(String pesan) {
        tvKemajuan.setText(pesan);
        if (!pesan.isEmpty()) umumkan(pesan);
    }

    void umumkan(String pesan) {
        if (hancur) return;
        try { tvKemajuan.announceForAccessibility(pesan); }
        catch (Exception ignored) {}
    }

    void toast(String pesan) {
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }
}
