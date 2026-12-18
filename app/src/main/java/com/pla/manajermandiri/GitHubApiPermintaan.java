package com.pla.manajermandiri;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.util.*;

/** Bagian GitHubApi: permintaan HTTP GitHub, unduh dan unggah aset.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk GitHubApi, bukan layar/kelas tersendiri. */
abstract class GitHubApiPermintaan extends GitHubApiToken {
    /** Permintaan umum. jalur boleh "/user/repos" atau URL penuh. badanJson boleh null. */
    public static Hasil minta(Context c, String metode, String jalur, String badanJson)
            throws IOException {
        String url = jalur.startsWith("http") ? jalur : DASAR + jalur;
        HttpURLConnection k = buka(c, url, metode);
        if (badanJson != null) {
            k.setDoOutput(true);
            k.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] b = badanJson.getBytes(StandardCharsets.UTF_8);
            k.setFixedLengthStreamingMode(b.length);
            try (OutputStream o = k.getOutputStream()) { o.write(b); }
        }
        int kode = k.getResponseCode();
        String isi = baca(kode >= 400 ? k.getErrorStream() : k.getInputStream());
        k.disconnect();
        return new Hasil(kode, isi);
    }

    static HttpURLConnection buka(Context c, String url, String metode) throws IOException {
        return buka(c, url, metode, null);
    }

    static HttpURLConnection buka(Context c, String url, String metode,
                                  String tokenPakai) throws IOException {
        HttpURLConnection k = (HttpURLConnection) new URL(url).openConnection();
        k.setRequestMethod(metode);
        k.setConnectTimeout(30000);
        boolean models = url.contains("models.github.ai");
        k.setReadTimeout(models ? 90000 : 60000);
        k.setInstanceFollowRedirects(false);
        k.setRequestProperty("Accept",
                models ? "application/json" : "application/vnd.github+json");
        k.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        k.setRequestProperty("User-Agent", "PLA-Manajer-Mandiri");
        String t = tokenPakai != null ? tokenPakai.trim() : token(c);
        if (!t.isEmpty()) k.setRequestProperty("Authorization", "Bearer " + t);
        return k;
    }

    static String baca(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream s = in; ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192]; int n;
            while ((n = s.read(buf)) > 0) o.write(buf, 0, n);
            return o.toString("UTF-8");
        }
    }

    public static Hasil get(Context c, String jalur) throws IOException {
        return minta(c, "GET", jalur, null);
    }

    public static Hasil post(Context c, String jalur, String badan) throws IOException {
        return minta(c, "POST", jalur, badan);
    }

    public static Hasil put(Context c, String jalur, String badan) throws IOException {
        return minta(c, "PUT", jalur, badan);
    }

    public static Hasil patch(Context c, String jalur, String badan) throws IOException {
        return minta(c, "PATCH", jalur, badan);
    }

    public static Hasil hapus(Context c, String jalur) throws IOException {
        return minta(c, "DELETE", jalur, null);
    }

    /** Unduh ke berkas, mengikuti pengalihan GitHub (artefak/ZIP) tanpa
     *  meneruskan token ke alamat tujuan pengalihan. Mengembalikan byte. */
    public static long unduhKeBerkas(Context c, String jalur, File tujuan) throws IOException {
        String url = jalur.startsWith("http") ? jalur : DASAR + jalur;
        for (int lompat = 0; lompat < 6; lompat++) {
            HttpURLConnection k = buka(c, url, "GET");
            k.setRequestProperty("Accept", "application/octet-stream");
            int kode = k.getResponseCode();
            if (kode == 301 || kode == 302 || kode == 303 || kode == 307 || kode == 308) {
                String lokasi = k.getHeaderField("Location");
                k.disconnect();
                if (lokasi == null) throw new IOException("GitHub mengalihkan tanpa alamat tujuan");
                // alamat bertanda tangan: unduh polos, tanpa token
                return unduhPolos(lokasi, tujuan);
            }
            if (kode < 200 || kode >= 300) {
                String isi = baca(k.getErrorStream());
                k.disconnect();
                throw new IOException(new Hasil(kode, isi).pesanError());
            }
            long total = salin(k.getInputStream(), tujuan);
            k.disconnect();
            return total;
        }
        throw new IOException("Terlalu banyak pengalihan dari GitHub");
    }

    static long unduhPolos(String url, File tujuan) throws IOException {
        HttpURLConnection k = (HttpURLConnection) new URL(url).openConnection();
        k.setConnectTimeout(30000);
        k.setReadTimeout(120000);
        k.setRequestProperty("User-Agent", "PLA-Manajer-Mandiri");
        int kode = k.getResponseCode();
        if (kode < 200 || kode >= 300) {
            k.disconnect();
            throw new IOException("Unduhan gagal, kode " + kode);
        }
        long total = salin(k.getInputStream(), tujuan);
        k.disconnect();
        return total;
    }

    static long salin(InputStream in, File tujuan) throws IOException {
        if (tujuan.getParentFile() != null) tujuan.getParentFile().mkdirs();
        long total = 0;
        try (InputStream s = in; OutputStream o = new BufferedOutputStream(new FileOutputStream(tujuan))) {
            byte[] buf = new byte[16384]; int n;
            while ((n = s.read(buf)) > 0) { o.write(buf, 0, n); total += n; }
        }
        return total;
    }

    /** Unggah aset rilis (biner) ke uploads.github.com. */
    public static Hasil unggahAset(Context c, String urlUnggah, byte[] data, String tipe)
            throws IOException {
        HttpURLConnection k = buka(c, urlUnggah, "POST");
        k.setDoOutput(true);
        k.setRequestProperty("Content-Type", tipe);
        k.setFixedLengthStreamingMode(data.length);
        try (OutputStream o = k.getOutputStream()) { o.write(data); }
        int kode = k.getResponseCode();
        String isi = baca(kode >= 400 ? k.getErrorStream() : k.getInputStream());
        k.disconnect();
        return new Hasil(kode, isi);
    }
}
