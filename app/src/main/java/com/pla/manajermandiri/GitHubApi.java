package com.pla.manajermandiri;

import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Klien GitHub REST API buatan sendiri: HttpURLConnection + JSON minimal.
 *  Token dibaca dari prefs kunci "github_token", tidak pernah ditulis ke log. */
public final class GitHubApi {
    private GitHubApi() {}
    public static final String DASAR = "https://api.github.com";

    public static String token(Context c) {
        String t = Ui.prefs(c).getString("github_token", "");
        return t == null ? "" : t.trim();
    }
    public static boolean sudahLogin(Context c) { return !token(c).isEmpty(); }

    public static final class Hasil {
        public final int kode;
        public final String isi;
        Hasil(int kode, String isi) { this.kode = kode; this.isi = isi == null ? "" : isi; }
        public boolean ok() { return kode >= 200 && kode < 300; }
        /** Pesan error bahasa Indonesia + sebab dari GitHub bila ada. */
        public String pesanError() {
            String sebab = ambilString(isi, "message");
            String awal;
            if (kode == 401) awal = "Token ditolak GitHub (401). Token salah, kedaluwarsa, atau sudah dicabut.";
            else if (kode == 403) awal = "GitHub menolak (403). Mungkin batas API habis atau izin token kurang.";
            else if (kode == 404) awal = "Tidak ditemukan di GitHub (404). Repo/berkas tidak ada atau token tidak punya akses.";
            else if (kode == 409) awal = "Bentrok di GitHub (409), mis. repo kosong atau berkas berubah.";
            else if (kode == 422) awal = "GitHub menolak data (422), mis. nama sudah dipakai atau isi tidak sah.";
            else awal = "GitHub menjawab kode " + kode + ".";
            return sebab.isEmpty() ? awal : awal + " Sebab dari GitHub: " + sebab;
        }
    }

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
        String t = token(c);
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

    // ---------- pengkodean ----------
    /** Satu segmen path aman (owner, repo, nama berkas). */
    public static String seg(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8")
                    .replace("+", "%20").replace("%2F", "/");
        } catch (Exception e) { return s == null ? "" : s; }
    }
    /** Path berkas repo: tiap segmen dikode, garis miring dipertahankan. */
    public static String pathRepo(String path) {
        String[] bagian = (path == null ? "" : path).split("/", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bagian.length; i++) {
            if (i > 0) sb.append('/');
            try { sb.append(URLEncoder.encode(bagian[i], "UTF-8").replace("+", "%20")); }
            catch (Exception e) { sb.append(bagian[i]); }
        }
        return sb.toString();
    }
    public static String kueri(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Exception e) { return ""; }
    }
    public static String base64(byte[] data) {
        return Base64.encodeToString(data, Base64.NO_WRAP);
    }
    public static byte[] dariBase64(String s) {
        return Base64.decode(s == null ? "" : s.replaceAll("\\s", ""), Base64.DEFAULT);
    }

    // ---------- JSON minimal buatan sendiri ----------
    public static String kutip(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (ch < 0x20) sb.append(String.format(Locale.US, "\\u%04x", (int) ch));
                    else sb.append(ch);
            }
        }
        return sb.append('"').toString();
    }
    /** Posisi sesudah `"kunci":` pertama, atau -1. */
    static int posisiNilai(String json, String kunci) {
        if (json == null) return -1;
        String pola = "\"" + kunci + "\"";
        int i = 0;
        while (true) {
            i = json.indexOf(pola, i);
            if (i < 0) return -1;
            int j = i + pola.length();
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
            if (j < json.length() && json.charAt(j) == ':') {
                j++;
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                return j;
            }
            i = j;
        }
    }
    /** Nilai string pertama untuk kunci; "" bila tidak ada/null. */
    public static String ambilString(String json, String kunci) {
        int p = posisiNilai(json, kunci);
        if (p < 0 || p >= json.length() || json.charAt(p) != '"') return "";
        StringBuilder sb = new StringBuilder();
        for (int i = p + 1; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (ch == '"') break;
            if (ch == '\\' && i + 1 < json.length()) {
                char e = json.charAt(++i);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case '/': sb.append('/'); break;
                    case 'u':
                        if (i + 4 < json.length()) {
                            try {
                                sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (Exception ex) { sb.append('u'); }
                        } else sb.append('u');
                        break;
                    default: sb.append(e);
                }
            } else sb.append(ch);
        }
        return sb.toString();
    }
    public static long ambilAngka(String json, String kunci, long bawaan) {
        int p = posisiNilai(json, kunci);
        if (p < 0) return bawaan;
        int j = p;
        if (j < json.length() && json.charAt(j) == '-') j++;
        while (j < json.length() && (Character.isDigit(json.charAt(j)) || json.charAt(j) == '.')) j++;
        try { return (long) Double.parseDouble(json.substring(p, j)); }
        catch (Exception e) { return bawaan; }
    }
    public static boolean ambilBoolean(String json, String kunci, boolean bawaan) {
        int p = posisiNilai(json, kunci);
        if (p < 0) return bawaan;
        if (json.startsWith("true", p)) return true;
        if (json.startsWith("false", p)) return false;
        return bawaan;
    }
    /** Teks mentah objek/array bersarang untuk kunci, mis. "owner", "items". */
    public static String ambilMentah(String json, String kunci) {
        int p = posisiNilai(json, kunci);
        if (p < 0 || p >= json.length()) return "";
        char buka = json.charAt(p);
        if (buka != '{' && buka != '[') return "";
        int akhir = akhirStruktur(json, p);
        return akhir < 0 ? "" : json.substring(p, akhir + 1);
    }
    static int akhirStruktur(String json, int mulai) {
        int dalam = 0;
        boolean dalamString = false, lolos = false;
        for (int i = mulai; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (dalamString) {
                if (lolos) lolos = false;
                else if (ch == '\\') lolos = true;
                else if (ch == '"') dalamString = false;
            } else if (ch == '"') dalamString = true;
            else if (ch == '{' || ch == '[') dalam++;
            else if (ch == '}' || ch == ']') { if (--dalam == 0) return i; }
        }
        return -1;
    }
    /** Pecah array JSON menjadi daftar teks tiap objek tingkat atas. */
    public static List<String> objekArray(String jsonArray) {
        List<String> hasil = new ArrayList<>();
        if (jsonArray == null) return hasil;
        int i = jsonArray.indexOf('[');
        if (i < 0) return hasil;
        i++;
        while (i < jsonArray.length()) {
            while (i < jsonArray.length()
                    && (Character.isWhitespace(jsonArray.charAt(i)) || jsonArray.charAt(i) == ',')) i++;
            if (i >= jsonArray.length() || jsonArray.charAt(i) == ']') break;
            if (jsonArray.charAt(i) == '{') {
                int akhir = akhirStruktur(jsonArray, i);
                if (akhir < 0) break;
                hasil.add(jsonArray.substring(i, akhir + 1));
                i = akhir + 1;
            } else {
                // nilai bukan objek: lewati sampai koma tingkat atas
                int dalam = 0; boolean dalamString = false, lolos = false;
                while (i < jsonArray.length()) {
                    char ch = jsonArray.charAt(i);
                    if (dalamString) {
                        if (lolos) lolos = false;
                        else if (ch == '\\') lolos = true;
                        else if (ch == '"') dalamString = false;
                    } else if (ch == '"') dalamString = true;
                    else if (ch == '{' || ch == '[') dalam++;
                    else if (ch == '}' || ch == ']') { if (dalam == 0) break; dalam--; }
                    else if (ch == ',' && dalam == 0) break;
                    i++;
                }
            }
        }
        return hasil;
    }
    /** Isi berkas repo dari jawaban contents API (base64) sebagai teks. */
    public static String isiBerkasTeks(String jsonContents) {
        String b64 = ambilString(jsonContents, "content");
        if (b64.isEmpty()) return "";
        try { return new String(dariBase64(b64), StandardCharsets.UTF_8); }
        catch (Exception e) { return ""; }
    }
}
