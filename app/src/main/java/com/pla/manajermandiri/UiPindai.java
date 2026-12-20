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

/** Bagian pindai Ui: pindai ulang media dan pendamaian MediaStore
 * dengan disk. Ubah pindai media hanya di berkas ini.
 * Kelas induk Ui, bukan kelas tersendiri. */
abstract class UiPindai extends UiBerkas {
    // ===== Pindai ulang media (MediaRescanHelper lama) =====
    // Pendamaian dua arah untuk tombol Segarkan: baris MediaStore
    // basi dihapus (hanya volume terpasang), berkas baru di disk
    // diserahkan ke pemindai per kelompok 400, batas 30 detik per
    // kelompok. Panggil dari latar; memblokir sampai selesai.

    private static final java.util.Set<String> EKSTENSI_PINDAI =
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "jpg", "jpeg", "png", "webp", "gif", "bmp",
                    "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus", "amr", "mid",
                    "mp2", "mp1", "mpa", "adts", "m4b", "m4r", "oga", "awb",
                    "midi", "kar", "mka", "weba", "3ga", "ac3", "eac3", "dts",
                    "aiff", "aif", "aifc", "au", "snd", "caf", "voc", "w64",
                    "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts",
                    "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
                    "csv", "epub", "rtf", "odt"));

    /** Ekstensi yang didaftarkan ke MediaStore: semua kategori
     * Beranda (gambar/audio/video/dokumen), termasuk hasil
     * editor format langka (wma/ape/wv/tta/mpc/tiff/wmv/dsb). */
    static boolean ekstensiDipindai(String ext) {
        return EKSTENSI_PINDAI.contains(ext)
                || com.pla.manajermandiri.mesin.MesinFormatAudio
                        .BISA_PUTAR.contains(ext)
                || com.pla.manajermandiri.mesin.MesinFormat
                        .GAMBAR_BISA_EDIT.contains(ext)
                || com.pla.manajermandiri.mesin.MesinFormat
                        .VIDEO_BISA_EDIT.contains(ext)
                || com.pla.manajermandiri.mesin.MesinDaftar
                        .EKSTENSI_HALAMAN_DOKUMEN.contains(ext);
    }

    /** Daftarkan berkas baru/hasil editor ke MediaStore saat itu
     * juga, supaya langsung muncul di Beranda/kategori sesudah
     * segarkan tanpa restart. Pemindai sistem dulu; bila
     * pemindai menolak (format langka), sisipkan baris koleksi
     * yang benar menunjuk berkas aslinya. Cache kategori
     * dibersihkan supaya daftar berikutnya segar. */
    public static void daftarkanMedia(Context c, File... berkas) {
        if (c == null || berkas == null) return;
        java.util.List<String> jalur = new java.util.ArrayList<>();
        for (File f : berkas)
            if (f != null && f.isFile() && f.length() > 0)
                jalur.add(f.getAbsolutePath());
        if (jalur.isEmpty()) return;
        BerkasDasar.cacheMedia.clear();
        BerkasDasar.cacheAwalKategori.clear();
        BerkasDasar.cacheIsiFolderKategori.clear();
        // Sisipkan baris MediaStore SEKARANG juga, jangan menunggu
        // pemindai sistem: pemindai bisa menolak/menunda folder
        // khusus aplikasi (Android/data/.../PlaProjects), dan
        // selama barisnya belum ada berkas baru tidak masuk daftar
        // kategori. sisipMediaStore memperbarui baris jalur sama,
        // jadi pemindai sesudahnya tidak membuat dobel.
        for (String path : jalur) sisipMediaStore(c, new File(path));
        try {
            android.media.MediaScannerConnection.scanFile(c,
                    jalur.toArray(new String[0]), null,
                    (path, uri) -> {
                        if (uri == null) sisipMediaStore(c, new File(path));
                        BerkasDasar.cacheMedia.clear();
                        BerkasDasar.cacheAwalKategori.clear();
                        BerkasDasar.cacheIsiFolderKategori.clear();
                    });
        } catch (Exception ignored) {}
    }

    /** Sisipkan baris MediaStore untuk berkas asli (cadangan
     * pemindai): koleksi menurut jenisnya, DATA jalur asli,
     * ukuran dan waktu ubah asli. Baris lama jalur sama
     * diperbarui, tidak dobel. */
    static void sisipMediaStore(Context c, File f) {
        try {
            if (!f.isFile() || f.length() <= 0) return;
            String ext = ekstensiNama(f.getName());
            Uri koleksi;
            if (com.pla.manajermandiri.mesin.MesinFormatAudio
                    .DIKENALI.contains(ext)
                    || com.pla.manajermandiri.mesin.MesinFormat
                            .KATEGORI_AUDIO.contains(ext))
                koleksi = android.provider.MediaStore.Audio.Media
                        .EXTERNAL_CONTENT_URI;
            else if (com.pla.manajermandiri.mesin.MesinFormat
                    .GAMBAR_BISA_EDIT.contains(ext))
                koleksi = android.provider.MediaStore.Images.Media
                        .EXTERNAL_CONTENT_URI;
            else if (com.pla.manajermandiri.mesin.MesinFormat
                    .VIDEO_BISA_EDIT.contains(ext))
                koleksi = android.provider.MediaStore.Video.Media
                        .EXTERNAL_CONTENT_URI;
            else
                koleksi = android.provider.MediaStore.Files
                        .getContentUri("external");
            ContentValues nilai = new ContentValues();
            nilai.put(android.provider.MediaStore.MediaColumns.DATA,
                    f.getAbsolutePath());
            nilai.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                    f.getName());
            nilai.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,
                    mimeDariEkstensi(ext));
            nilai.put(android.provider.MediaStore.MediaColumns.SIZE,
                    f.length());
            nilai.put(android.provider.MediaStore.MediaColumns
                    .DATE_MODIFIED, f.lastModified() / 1000);
            int diubah = c.getContentResolver().update(koleksi, nilai,
                    android.provider.MediaStore.MediaColumns.DATA + "=?",
                    new String[]{f.getAbsolutePath()});
            if (diubah <= 0)
                c.getContentResolver().insert(koleksi, nilai);
        } catch (Exception ignored) {}
    }

    /** Berkas hasil editor di disk (PlaProjects akar volume +
     * folder khusus aplikasi + folder dalam), disaring ekstensi
     * kategori. Daftar kategori menggabungkan ini langsung dari
     * disk, jadi berkas baru SELALU ada di daftar walau baris
     * MediaStore-nya belum/ tidak pernah dibuat pemindai sistem
     * (folder Android/data sering tidak dipindai). */
    public static java.util.List<File> daftarHasilEditor(
            Context c, java.util.Set<String> ekstensi,
            boolean sembunyiTitik, java.util.Set<String> tersembunyi) {
        java.util.List<File> hasil = new java.util.ArrayList<>();
        java.util.Set<String> terlihat = new java.util.HashSet<>();
        java.util.List<File> akar = new java.util.ArrayList<>();
        try {
            akar.add(new File(android.os.Environment
                    .getExternalStorageDirectory(), "PlaProjects"));
        } catch (Exception ignored) {}
        try {
            File khusus = c.getExternalFilesDir(null);
            if (khusus != null) akar.add(new File(khusus, "PlaProjects"));
            File[] semua = c.getExternalFilesDirs(null);
            if (semua != null) for (File d : semua)
                if (d != null) akar.add(new File(d, "PlaProjects"));
        } catch (Exception ignored) {}
        try { akar.add(new File(c.getFilesDir(), "PlaProjects")); }
        catch (Exception ignored) {}
        for (File a : akar) telusuriHasilEditor(a, ekstensi,
                sembunyiTitik, tersembunyi, hasil, terlihat);
        return hasil;
    }

    private static void telusuriHasilEditor(File mulai,
            java.util.Set<String> ekstensi, boolean sembunyiTitik,
            java.util.Set<String> tersembunyi,
            java.util.List<File> hasil,
            java.util.Set<String> terlihat) {
        if (mulai == null || !mulai.isDirectory()) return;
        java.util.ArrayDeque<File> tumpukan = new java.util.ArrayDeque<>();
        tumpukan.addLast(mulai);
        while (!tumpukan.isEmpty() && hasil.size() < 200000) {
            File dir = tumpukan.removeLast();
            File[] anak;
            try { anak = dir.listFiles(); } catch (Exception e) { anak = null; }
            if (anak == null) continue;
            for (File a : anak) {
                if (a.isDirectory()) {
                    if (sembunyiTitik && a.getName().startsWith(".")
                            && a.getName().length() > 1) continue;
                    tumpukan.addLast(a);
                } else if (a.isFile() && a.length() > 0
                        && ekstensi.contains(ekstensiNama(a.getName()))
                        && terlihat.add(a.getAbsolutePath())) {
                    if (sembunyiTitik && com.pla.manajermandiri.mesin
                            .MesinPenyimpanan.barisTersembunyi(
                                    a.getName(), null, a.getAbsolutePath()))
                        continue;
                    if (com.pla.manajermandiri.mesin.MesinDaftar
                            .tersembunyiOlehPengguna(
                                    a.getAbsolutePath(), tersembunyi))
                        continue;
                    hasil.add(a);
                }
            }
        }
    }

    static boolean sudahTerindeks(Context c, String path) {
        try (Cursor k = c.getContentResolver().query(
                android.provider.MediaStore.Files.getContentUri("external"),
                new String[]{android.provider.MediaStore.MediaColumns._ID},
                android.provider.MediaStore.MediaColumns.DATA + "=?",
                new String[]{path}, null)) {
            return k != null && k.moveToFirst();
        } catch (Exception e) { return false; }
    }

    public static void pindaiUlangMedia(Context c) {
        java.util.List<String> untukDipindai = damaiMedia(c);
        for (int mulai = 0; mulai < untukDipindai.size(); mulai += 400) {
            java.util.List<String> kelompok = untukDipindai.subList(mulai,
                    Math.min(untukDipindai.size(), mulai + 400));
            String[] jalur = kelompok.toArray(new String[0]);
            java.util.concurrent.CountDownLatch selesai =
                    new java.util.concurrent.CountDownLatch(jalur.length);
            try {
                android.media.MediaScannerConnection.scanFile(c, jalur, null,
                        (path, uri) -> selesai.countDown());
                selesai.await(30, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception ignored) {}
            // Yang ditolak pemindai (format langka hasil editor)
            // tetap didaftarkan langsung, supaya segarkan benar-
            // benar memunculkannya di Beranda/kategori.
            for (String path : jalur) {
                File f = new File(path);
                if (f.isFile() && !sudahTerindeks(c, path))
                    sisipMediaStore(c, f);
            }
        }
        BerkasDasar.cacheMedia.clear();
        BerkasDasar.cacheAwalKategori.clear();
        BerkasDasar.cacheIsiFolderKategori.clear();
    }

    private static java.util.List<String> damaiMedia(Context c) {
        java.util.List<String> jalurDisk = kumpulkanJalurDisk(c);
        java.util.Set<String> setDisk = new java.util.HashSet<>(jalurDisk);
        java.util.Map<String, Long> terindeks = new java.util.HashMap<>();
        Uri uriBerkas = android.provider.MediaStore.Files.getContentUri("external");
        try (Cursor kursor = c.getContentResolver().query(uriBerkas,
                new String[]{android.provider.MediaStore.MediaColumns._ID,
                        android.provider.MediaStore.MediaColumns.DATA},
                null, null, null)) {
            if (kursor != null) {
                int idxId = kursor.getColumnIndex(
                        android.provider.MediaStore.MediaColumns._ID);
                int idxData = kursor.getColumnIndex(
                        android.provider.MediaStore.MediaColumns.DATA);
                while (kursor.moveToNext()) {
                    String path = idxData >= 0 ? kursor.getString(idxData) : null;
                    if (path != null && !path.isEmpty() && idxId >= 0)
                        terindeks.put(path, kursor.getLong(idxId));
                }
            }
        } catch (Exception ignored) {}
        java.util.List<String> untukDipindai = new java.util.ArrayList<>();
        if (!terindeks.isEmpty()) {
            for (java.util.Map.Entry<String, Long> e : terindeks.entrySet()) {
                String path = e.getKey();
                if (setDisk.contains(path)) continue;
                if (new File(path).exists()) continue;
                if (path.contains("/Android/data/")
                        || path.contains("/Android/obb/")) continue;
                if (!volumeTerpasang(path)) continue;
                try {
                    c.getContentResolver().delete(
                            android.content.ContentUris.withAppendedId(
                                    uriBerkas, e.getValue()), null, null);
                } catch (Exception ignored) {}
                untukDipindai.add(path);
            }
        }
        for (String path : jalurDisk)
            if (!terindeks.containsKey(path)) untukDipindai.add(path);
        return untukDipindai;
    }

    private static boolean volumeTerpasang(String path) {
        if (!path.startsWith("/storage/")) return false;
        String sisa = path.substring("/storage/".length());
        int garis = sisa.indexOf('/');
        String pertama = garis >= 0 ? sisa.substring(0, garis) : sisa;
        String akar;
        if (pertama.equals("emulated")) {
            String sisa2 = sisa.substring("emulated/".length());
            int garis2 = sisa2.indexOf('/');
            String kedua = garis2 >= 0 ? sisa2.substring(0, garis2) : sisa2;
            akar = "/storage/emulated/" + kedua;
        } else {
            akar = "/storage/" + pertama;
        }
        try { return new File(akar).isDirectory(); }
        catch (Exception e) { return false; }
    }

    private static java.util.List<String> kumpulkanJalurDisk(Context c) {
        java.util.List<String> hasil = new java.util.ArrayList<>();
        java.util.Set<String> terlihat = new java.util.HashSet<>();
        java.util.List<File> akarVolume = new java.util.ArrayList<>();
        try {
            akarVolume.add(android.os.Environment.getExternalStorageDirectory());
        } catch (Exception ignored) {}
        File sd = Penyimpanan.akarSdLama(c);
        if (sd != null && !akarVolume.contains(sd)) akarVolume.add(sd);
        for (File akar : akarVolume) {
            File sendiri = new File(akar, "PlaProjects");
            if (sendiri.isDirectory()) telusuriDisk(sendiri, hasil, terlihat);
        }
        for (File akar : akarVolume) telusuriDisk(akar, hasil, terlihat);
        return hasil;
    }

    private static void telusuriDisk(File mulai, java.util.List<String> hasil,
                                     java.util.Set<String> terlihat) {
        java.util.ArrayDeque<File> tumpukan = new java.util.ArrayDeque<>();
        tumpukan.addLast(mulai);
        while (!tumpukan.isEmpty() && hasil.size() < 200000) {
            File dir = tumpukan.removeLast();
            File[] anak;
            try { anak = dir.listFiles(); } catch (Exception e) { anak = null; }
            if (anak == null) continue;
            for (File a : anak) {
                if (hasil.size() >= 200000) break;
                if (a.isDirectory()) {
                    String p = a.getAbsolutePath();
                    if (p.endsWith("/Android/data") || p.endsWith("/Android/obb"))
                        continue;
                    String nama = a.getName();
                    if (nama.length() > 1 && nama.startsWith(".")) continue;
                    try {
                        if (new File(a, ".nomedia").exists()) continue;
                    } catch (Exception ignored) {}
                    tumpukan.addLast(a);
                } else if (a.isFile()) {
                    if (ekstensiDipindai(ekstensiNama(a.getName()))
                            && terlihat.add(a.getAbsolutePath()))
                        hasil.add(a.getAbsolutePath());
                }
            }
        }
    }

}
