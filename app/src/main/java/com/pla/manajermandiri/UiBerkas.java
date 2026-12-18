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

/** Bagian berkas Ui: jalur dari Intent/Uri, Uri berkas, mime dan
 * ekstensi nama. Ubah urusan berkas masuk hanya di berkas ini.
 * Kelas induk Ui, bukan kelas tersendiri. */
abstract class UiBerkas extends UiTampilan {
    /**
     * Jalur berkas dari Intent aplikasi lain ("Buka dengan"/"Bagikan",
     * persis pla-Manager lama): extra "path"/"file_path" dipakai apa
     * adanya; data file:// dipakai jalurnya; data/EXTRA_STREAM
     * content:// disalin ke cache aplikasi (nama asli dipertahankan)
     * lalu jalurnya dikembalikan. Null bila tidak ada berkas masuk.
     */
    public static String pathDariIntent(Activity a, String namaCadangan) {
        try {
            android.content.Intent i = a.getIntent();
            if (i == null) return null;
            String p = i.getStringExtra("path");
            if (p == null || p.isEmpty()) p = i.getStringExtra("file_path");
            if (p != null && !p.isEmpty()) return p;
            android.net.Uri uri = i.getData();
            if (uri == null) {
                Object aliran = i.getParcelableExtra(android.content.Intent.EXTRA_STREAM);
                if (aliran instanceof android.net.Uri) uri = (android.net.Uri) aliran;
            }
            if (uri == null) return null;
            return pathDariUri(a, uri, namaCadangan);
        } catch (Exception e) { return null; }
    }

    /** Satu Uri masuk menjadi jalur berkas nyata (salin ke cache bila perlu). */
    public static String pathDariUri(Activity a, android.net.Uri uri, String namaCadangan) {
        try {
            if (uri == null) return null;
            if ("file".equals(uri.getScheme()) && uri.getPath() != null
                    && new java.io.File(uri.getPath()).exists())
                return uri.getPath();
            String nama = namaTampilan(a, uri);
            if (nama == null || nama.isEmpty()) nama = namaCadangan;
            nama = nama.replaceAll("[^A-Za-z0-9._-]", "_");
            java.io.File tujuan = new java.io.File(a.getCacheDir(), "masuk-" + nama);
            try (java.io.InputStream in = a.getContentResolver().openInputStream(uri);
                 java.io.OutputStream out = new java.io.FileOutputStream(tujuan)) {
                if (in == null) return null;
                byte[] buf = new byte[16384]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return tujuan.getAbsolutePath();
        } catch (Exception e) { return null; }
    }

    static String namaTampilan(Activity a, android.net.Uri uri) {
        android.database.Cursor c = null;
        try {
            c = a.getContentResolver().query(uri,
                    new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                    null, null, null);
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        } finally { if (c != null) c.close(); }
        String seg = uri.getLastPathSegment();
        return seg == null ? null : seg;
    }

    // ===== Penyedia berkas sendiri (pengganti FileProvider pustaka) =====
    // Uri content://<paket>.provider/<jalur mutlak terenkode> untuk
    // Bagikan/Buka/Instal APK, persis peran FileProvider lama dengan
    // akar root_semua di res/xml/file_paths.xml. Nol pustaka orang lain.

    public static Uri uriBerkas(Context c, File f) {
        return new Uri.Builder()
                .scheme("content")
                .authority(c.getPackageName() + ".provider")
                .path(f.getAbsolutePath())
                .build();
    }

    /** MIME dari ekstensi, dengan cadangan persis ShareHelper lama. */
    public static String mimeDariEkstensi(String ekstensi) {
        String ext = ekstensi == null ? "" : ekstensi.toLowerCase(Locale.US);
        // Peta MIME sendiri dulu (docx/xlsx/pptx/odt/epub/mkv/flv/ts/
        // heic/avif/tiff/dll yang MimeTypeMap Android sering kosong
        // atau terlalu umum seperti application/msword untuk docx).
        String mimeSendiri =
                com.pla.manajermandiri.mesin.MesinFormat
                        .mimeDariEkstensi(ext);
        if (mimeSendiri != null) return mimeSendiri;
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if (mime == null || mime.equals("*/*")) {
            // Audio yang tidak dikenal MimeTypeMap Android
            // (aiff/au/caf/voc/w64/ape/wv/tta/dsb): MIME sendiri.
            String mimeAudio =
                    com.pla.manajermandiri.mesin.MesinFormatAudio
                            .mimeDariEkstensi(ext);
            if (mimeAudio != null) return mimeAudio;
            switch (ext) {
                case "zip": return "application/zip";
                case "apk": return "application/vnd.android.package-archive";
                case "rar": return "application/x-rar-compressed";
                case "pdf": return "application/pdf";
                case "doc": case "docx": return "application/msword";
                case "xls": case "xlsx": return "application/vnd.ms-excel";
                case "ppt": case "pptx": return "application/vnd.ms-powerpoint";
                case "txt": return "text/plain";
                case "xml": return "text/xml";
                case "kt": return "text/x-kotlin";
                default: return "*/*";
            }
        }
        return mime;
    }

    public static String ekstensiNama(String nama) {
        if (nama == null) return "";
        int titik = nama.lastIndexOf('.');
        if (titik <= 0 || titik == nama.length() - 1) return "";
        return nama.substring(titik + 1).toLowerCase(Locale.US);
    }
}
