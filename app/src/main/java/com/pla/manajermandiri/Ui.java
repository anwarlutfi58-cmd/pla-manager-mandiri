package com.pla.manajermandiri;

import android.app.Activity;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.*;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.util.Locale;

/**
 * Pembantu tampilan buatan sendiri: daftar vertikal, kolom nilai,
 * label jelas. Ukuran bawaan PERSIS pla-Manager lama (diukur dari
 * res/layout lama, bukan kira-kira): padding layar 16dp
 * (activity_main/settings/audio_editor/audio_player), judul bagian
 * 18sp tebal (Penyimpanan/Kategori/Fitur Utama, judul Media),
 * teks label 14sp, tombol 14sp setinggi 48dp (tombol alat editor
 * lama; MaterialButton lama 14sp), kolom isian 14sp padding 12dp
 * (kolom cari lama). Jangan diperbesar lagi: Bos 18 Des 2026
 * menilai tampilan mandiri besar-besar dibanding lama yang rapi.
 */
/** Berkas ini hanya nama publik Ui dan PenyediaBerkas (nama
 * Ui$PenyediaBerkas dipakai AndroidManifest, jadi tetap di sini);
 * isi lain terpisah per bagian: UiTampilan, UiBerkas, UiPindai, UiNada.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public final class Ui extends UiNada {
    private Ui() {}

    /** ContentProvider berkas: hanya baca, jalur dari Uri itu sendiri. */
    public static class PenyediaBerkas extends ContentProvider {
        public boolean onCreate() { return true; }

        private File berkasDari(Uri uri) {
            String path = uri.getPath();
            return path == null ? null : new File(path);
        }

        public Cursor query(Uri uri, String[] projection, String selection,
                            String[] selectionArgs, String sortOrder) {
            File f = berkasDari(uri);
            String[] kolom = projection != null ? projection
                    : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            MatrixCursor c = new MatrixCursor(kolom);
            if (f != null) {
                Object[] baris = new Object[kolom.length];
                for (int i = 0; i < kolom.length; i++) {
                    if (OpenableColumns.DISPLAY_NAME.equals(kolom[i])) baris[i] = f.getName();
                    else if (OpenableColumns.SIZE.equals(kolom[i])) baris[i] = f.length();
                    else baris[i] = null;
                }
                c.addRow(baris);
            }
            return c;
        }

        public String getType(Uri uri) {
            File f = berkasDari(uri);
            return f == null ? "*/*" : mimeDariEkstensi(ekstensiNama(f.getName()));
        }

        public ParcelFileDescriptor openFile(Uri uri, String mode)
                throws FileNotFoundException {
            File f = berkasDari(uri);
            if (f == null || !f.isFile()) throw new FileNotFoundException(uri.toString());
            int m = ParcelFileDescriptor.MODE_READ_ONLY;
            if (mode != null && mode.contains("w"))
                m = ParcelFileDescriptor.MODE_READ_WRITE;
            return ParcelFileDescriptor.open(f, m);
        }

        public Uri insert(Uri uri, ContentValues values) { return null; }
        public int delete(Uri uri, String selection, String[] args) { return 0; }
        public int update(Uri uri, ContentValues values, String selection,
                          String[] args) { return 0; }
    }
}
