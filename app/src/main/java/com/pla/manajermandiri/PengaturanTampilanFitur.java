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

/** Bagian PengaturanActivity: halaman Tampilan Beranda dan Fitur dan Editor.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanTampilanFitur extends PengaturanMenu {
    // ===== Tampilan Beranda =====
    void halamanTampilan() {
        halaman("Tampilan Beranda", "tampilan");
        Ui.teks(this, isi, "Atur kartu apa saja yang tampil di Beranda sesuai keinginanmu. "
                + "Bawaan semuanya tampil; matikan saklar untuk menyembunyikan kartunya dari Beranda.");
        saklarToast("Tampilkan Kartu PLA Cloud di Beranda",
                "Saklar tampilkan kartu Cloud di Beranda", "tampil_cloud", true,
                "Kartu Cloud DITAMPILKAN di Beranda.", "Kartu Cloud DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Kartu PLA Sampah di Beranda",
                "Saklar tampilkan kartu Sampah di Beranda", "tampil_sampah", true,
                "Kartu Sampah DITAMPILKAN di Beranda.", "Kartu Sampah DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Kartu PLA Favorit di Beranda",
                "Saklar tampilkan kartu Favorit di Beranda", "tampil_favorit", true,
                "Kartu Favorit DITAMPILKAN di Beranda.", "Kartu Favorit DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Kartu PLA Proyek di Beranda",
                "Saklar tampilkan kartu Proyek di Beranda", "tampil_proyek", true,
                "Kartu Proyek DITAMPILKAN di Beranda.", "Kartu Proyek DISEMBUNYIKAN dari Beranda.", false);
        saklarToast("Tampilkan Pemutar Terakhir di Beranda",
                "Saklar tampilkan pemutar terakhir di Beranda", "mini_player", true,
                "Pemutar Terakhir DITAMPILKAN di Beranda (bila ada lagu yang terakhir diputar).",
                "Pemutar Terakhir DISEMBUNYIKAN dari Beranda.", false);
        Ui.teks(this, isi, "Bila saklar ini menyala dan ada lagu yang terakhir diputar, tombol "
                + "pemutar kecil muncul di bawah kanan Beranda sebagai pengingat. Dari tombol itu "
                + "putar bisa dilanjutkan dari posisi terakhir tanpa membuka berkasnya lagi; "
                + "mengetuk judulnya membuka pemutar penuh.");
    }

    // ===== Fitur dan Editor =====
    void halamanFitur() {
        halaman("Fitur dan Editor", "fitur");
        saklar("Tampilkan Menu Edit Gambar", null, "tampil_edit_foto", false);
        saklar("Tampilkan Menu Edit Audio", null, "tampil_edit_audio", false);
        // Bawaan MATI persis lama: Pengubah Suara bukan menu Beranda;
        // hanya tampil bila Bos menyalakan saklar ini sendiri.
        // (Beda dari Pemisah Suara: tombolnya di Suara dan Equalizer.)
        saklar("Tampilkan Menu PLA Pengubah Suara", null, "tampil_pengubah_suara", false);
        saklar("Tampilkan Menu Edit Video", null, "tampil_edit_video", false);
        saklar("Tampilkan Pembuat Aplikasi (PLA Buat APK) di Beranda & Manajer Aplikasi",
                null, "tampil_buat_apk", false);
        saklarToast("Tampilkan Menu PLA TXT ke PDF", null, "tampil_txt_pdf", false,
                "PLA TXT ke PDF AKTIF: kartunya tampil di Beranda dan pilihan Ubah ke PDF muncul di halaman berkas.",
                "PLA TXT ke PDF NONAKTIF: kartunya disembunyikan dari Beranda dan pilihan Ubah ke PDF tidak muncul di halaman berkas.",
                true);
        Ui.teks(this, isi, "NYALA = kartu PLA TXT ke PDF tampil di Beranda dan pilihan Ubah ke "
                + "PDF muncul di halaman berkas. MATI = keduanya disembunyikan.");
    }
}
