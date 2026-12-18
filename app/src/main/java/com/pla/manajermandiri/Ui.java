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

/** Pembantu tampilan buatan sendiri: daftar vertikal, kolom nilai, label jelas. */
public final class Ui {
    private Ui() {}
    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pla_mandiri", Context.MODE_PRIVATE);
    }
    public static ScrollView layar(Activity a, LinearLayout isi) {
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 24, 24, 24);
        ScrollView s = new ScrollView(a);
        s.addView(isi);
        return s;
    }
    public static TextView judul(Activity a, LinearLayout isi, String teks) {
        TextView t = new TextView(a);
        t.setText(teks); t.setTextSize(20);
        t.setContentDescription(teks);
        WarnaAksen.terapkanJudul(a, t);
        isi.addView(t);
        return t;
    }
    public static TextView teks(Activity a, LinearLayout isi, String teks) {
        TextView t = new TextView(a);
        t.setText(teks); t.setTextSize(16);
        isi.addView(t);
        return t;
    }
    public static Button tombol(Activity a, LinearLayout isi, String label, View.OnClickListener klik) {
        Button b = new Button(a);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(a, b);
        b.setOnClickListener(klik);
        isi.addView(b, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }
    /**
     * Centang: contentDescription = label SAJA. TalkBack mengumumkan
     * keadaan tercentang/tidak dari keadaan widgetnya sendiri, jadi
     * menambah ", tercentang" membuat keadaan terbaca DOBEL.
     */
    public static CheckBox centang(Activity a, LinearLayout isi, String label) {
        CheckBox c = new CheckBox(a);
        c.setText(label);
        WarnaAksen.terapkan(a, c);
        c.setContentDescription(label);
        c.setChecked(false); // bawaan mati, pengguna yang mencentang
        isi.addView(c);
        return c;
    }
    /**
     * Kolom nilai: langsung berlaku saat diketik, tanpa Enter.
     * Label di atas kolom menyebut nama+satuan; contentDescription
     * kolom juga nama+satuan saja (tanpa awalan "Kolom" dan tanpa
     * nilai kini yang diulang-ulang), supaya nama tidak dobel saat
     * TalkBack menyapu label lalu kolomnya.
     */
    public static EditText kolom(Activity a, LinearLayout isi, String label, String nilaiAwal,
                                 String satuan, java.util.function.DoubleConsumer berubah) {
        teks(a, isi, label + " (" + satuan + ")");
        EditText e = new EditText(a);
        e.setText(nilaiAwal);
        WarnaAksen.terapkan(a, e);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setContentDescription(label + " (" + satuan + ")");
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                try {
                    double v = Double.parseDouble(s.toString().replace(',', '.'));
                    if (berubah != null) berubah.accept(v);
                } catch (Exception ignored) {}
            }
        });
        isi.addView(e);
        return e;
    }
    public static double nilai(EditText e, double bawaan) {
        try { return Double.parseDouble(e.getText().toString().replace(',', '.')); }
        catch (Exception ex) { return bawaan; }
    }
    public static void toast(Context c, String pesan) {
        Toast.makeText(c, pesan, Toast.LENGTH_SHORT).show();
    }
    public static void toastPanjang(Context c, String pesan) {
        Toast.makeText(c, pesan, Toast.LENGTH_LONG).show();
    }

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
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if (mime == null || mime.equals("*/*")) {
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


    // ===== Pindai ulang media (MediaRescanHelper lama) =====
    // Pendamaian dua arah untuk tombol Segarkan: baris MediaStore
    // basi dihapus (hanya volume terpasang), berkas baru di disk
    // diserahkan ke pemindai per kelompok 400, batas 30 detik per
    // kelompok. Panggil dari latar; memblokir sampai selesai.

    private static final java.util.Set<String> EKSTENSI_PINDAI =
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "jpg", "jpeg", "png", "webp", "gif", "bmp",
                    "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus", "amr", "mid",
                    "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "ts",
                    "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx",
                    "csv", "epub", "rtf", "odt"));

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
        }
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
                    if (EKSTENSI_PINDAI.contains(ekstensiNama(a.getName()))
                            && terlihat.add(a.getAbsolutePath()))
                        hasil.add(a.getAbsolutePath());
                }
            }
        }
    }

    // ===== Nada selesai, persis CompletionSound lama =====
    // Lewat MediaPlayer (jalur MEDIA, volume media) dari berkas WAV
    // cache pla_selesai_v2.wav; bunyi baru MEMOTONG bunyi lama yang
    // masih berbunyi. Bukan AudioTrack USAGE_ASSISTANCE_SONIFICATION.

    private static volatile MediaPlayer pemutarNada;

    public static void nadaSelesai(Context c) {
        try {
            if (!prefs(c).getBoolean("nada_selesai", true)) return;
            File wav = pastikanWav(c);
            if (wav == null) return;
            lepasPemutarNada();
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(wav.getAbsolutePath());
            mp.setOnCompletionListener(p -> { try { p.release(); } catch (Exception ignored) {} });
            mp.setOnErrorListener((p, what, extra) -> {
                try { p.release(); } catch (Exception ignored) {}
                return true;
            });
            mp.prepare();
            pemutarNada = mp;
            mp.start();
        } catch (Exception ignored) {
            // Suara penanda tidak boleh pernah menggagalkan operasi berkas.
        }
    }

    private static void lepasPemutarNada() {
        try { if (pemutarNada != null) pemutarNada.release(); } catch (Exception ignored) {}
        pemutarNada = null;
    }

    private static File pastikanWav(Context c) {
        // Nama diberi versi (v2) supaya cache bunyi lama tidak dipakai lagi.
        File out = new File(c.getCacheDir(), "pla_selesai_v2.wav");
        if (out.exists() && out.length() > 0) return out;
        try {
            short[] pcm = com.pla.manajermandiri.mesin.MesinSuara.pcmNadaSelesai();
            int sampleRate = com.pla.manajermandiri.mesin.MesinSuara.SAMPLE_RATE;
            try (FileOutputStream fos = new FileOutputStream(out)) {
                tulisKepalaWav(fos, pcm.length * 2, sampleRate);
                byte[] bytes = new byte[pcm.length * 2];
                for (int i = 0; i < pcm.length; i++) {
                    bytes[i * 2] = (byte) (pcm[i] & 0xFF);
                    bytes[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xFF);
                }
                fos.write(bytes);
            }
            return out;
        } catch (Exception e) { return null; }
    }

    private static void tulisKepalaWav(FileOutputStream out, int dataSize,
                                       int sampleRate) throws Exception {
        int byteRate = sampleRate * 2;
        byte[] header = new byte[44];
        taruhStr(header, 0, "RIFF"); taruhInt(header, 4, 36 + dataSize);
        taruhStr(header, 8, "WAVE");
        taruhStr(header, 12, "fmt "); taruhInt(header, 16, 16);
        taruhShort(header, 20, 1); taruhShort(header, 22, 1);
        taruhInt(header, 24, sampleRate); taruhInt(header, 28, byteRate);
        taruhShort(header, 32, 2); taruhShort(header, 34, 16);
        taruhStr(header, 36, "data"); taruhInt(header, 40, dataSize);
        out.write(header);
    }
    private static void taruhStr(byte[] h, int off, String s) {
        byte[] b = s.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(b, 0, h, off, b.length);
    }
    private static void taruhInt(byte[] h, int off, int v) {
        h[off] = (byte) (v & 0xFF); h[off + 1] = (byte) ((v >> 8) & 0xFF);
        h[off + 2] = (byte) ((v >> 16) & 0xFF); h[off + 3] = (byte) ((v >> 24) & 0xFF);
    }
    private static void taruhShort(byte[] h, int off, int v) {
        h[off] = (byte) (v & 0xFF); h[off + 1] = (byte) ((v >> 8) & 0xFF);
    }
}
