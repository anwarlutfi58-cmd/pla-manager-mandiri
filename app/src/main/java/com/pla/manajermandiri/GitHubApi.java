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

/** Klien GitHub REST API buatan sendiri: HttpURLConnection + JSON minimal.
 *  Token disimpan TERENKRIPSI AES-GCM dengan kunci Android Keystore
 *  (persis TokenStore pla-Manager lama): prefs kunci "github_token_enc"
 *  berisi Base64(IV 12 byte + hasil enkripsi), alias kunci
 *  "pla_github_token_key". Nilai teks biasa lama "github_token" tetap
 *  terbaca sekali lalu dimigrasi ke bentuk terenkripsi. Token tidak
 *  pernah ditulis ke log. */
public final class GitHubApi {
    private GitHubApi() {}
    public static final String DASAR = "https://api.github.com";
    static final String KUNCI_ENC = "github_token_enc";
    static final String KUNCI_POLOS = "github_token";
    static final String ALIAS_KUNCI = "pla_github_token_key";

    static SecretKey kunciKeystore() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        KeyStore.Entry entri = ks.getEntry(ALIAS_KUNCI, null);
        if (entri instanceof KeyStore.SecretKeyEntry)
            return ((KeyStore.SecretKeyEntry) entri).getSecretKey();
        KeyGenerator gen = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS_KUNCI,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return gen.generateKey();
    }

    /** Simpan token terenkripsi; token kosong = hapus. Hanya dipanggil
     *  sesudah token terbukti sah (pemeriksaan /user berhasil). */
    public static void simpanToken(Context c, String token) {
        SharedPreferences prefs = Ui.prefs(c);
        String t = token == null ? "" : token.trim();
        try {
            if (t.isEmpty()) {
                prefs.edit().remove(KUNCI_ENC).remove(KUNCI_POLOS).apply();
                return;
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, kunciKeystore());
            byte[] iv = cipher.getIV();
            byte[] data = cipher.doFinal(t.getBytes(StandardCharsets.UTF_8));
            byte[] gabung = new byte[iv.length + data.length];
            System.arraycopy(iv, 0, gabung, 0, iv.length);
            System.arraycopy(data, 0, gabung, iv.length, data.length);
            prefs.edit()
                    .putString(KUNCI_ENC, Base64.encodeToString(gabung, Base64.NO_WRAP))
                    .remove(KUNCI_POLOS)
                    .apply();
        } catch (Exception e) {
            // Cadangan terakhir persis lama: simpan biasa agar fitur tetap jalan.
            prefs.edit().putString(KUNCI_POLOS, t).apply();
        }
    }

    public static void hapusToken(Context c) { simpanToken(c, ""); }

    public static String token(Context c) {
        SharedPreferences prefs = Ui.prefs(c);
        String enc = prefs.getString(KUNCI_ENC, null);
        if (enc != null && !enc.isEmpty()) {
            try {
                byte[] gabung = Base64.decode(enc, Base64.DEFAULT);
                byte[] iv = java.util.Arrays.copyOfRange(gabung, 0, 12);
                byte[] data = java.util.Arrays.copyOfRange(gabung, 12, gabung.length);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, kunciKeystore(),
                        new GCMParameterSpec(128, iv));
                return new String(cipher.doFinal(data), StandardCharsets.UTF_8).trim();
            } catch (Exception e) { /* jatuh ke nilai lama */ }
        }
        String polos = prefs.getString(KUNCI_POLOS, "");
        if (polos == null) polos = "";
        polos = polos.trim();
        if (!polos.isEmpty()) simpanToken(c, polos); // migrasi ke terenkripsi
        return polos;
    }
    public static boolean sudahLogin(Context c) { return !token(c).isEmpty(); }

    /** GET memakai token calon (belum disimpan) — untuk memeriksa token
     *  sah ke /user sebelum disimpan, persis lama. */
    public static Hasil getDenganToken(Context c, String jalur, String tokenCalon)
            throws IOException {
        String url = jalur.startsWith("http") ? jalur : DASAR + jalur;
        HttpURLConnection k = buka(c, url, "GET", tokenCalon);
        int kode = k.getResponseCode();
        String isi = baca(kode >= 400 ? k.getErrorStream() : k.getInputStream());
        k.disconnect();
        return new Hasil(kode, isi);
    }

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

    public static double ambilDesimal(String json, String kunci, double bawaan) {
        int p = posisiNilai(json, kunci);
        if (p < 0) return bawaan;
        int j = p;
        if (j < json.length() && json.charAt(j) == '-') j++;
        while (j < json.length() && (Character.isDigit(json.charAt(j))
                || json.charAt(j) == '.' || json.charAt(j) == 'e'
                || json.charAt(j) == 'E' || json.charAt(j) == '+'
                || json.charAt(j) == '-')) j++;
        try { return Double.parseDouble(json.substring(p, j)); }
        catch (Exception e) { return bawaan; }
    }

    // ---------- operasi bersama persis GithubApiHelper lama ----------
    // Semua memblokir: panggil dari benang latar.

    public static String loginSaya(Context c) {
        try {
            Hasil h = get(c, "/user");
            if (!h.ok()) return "";
            String login = ambilString(h.isi, "login");
            return login == null ? "" : login;
        } catch (Exception e) { return ""; }
    }

    /** Buat/ubah berkas repo: sha dicari otomatis. */
    public static boolean upsertBerkas(Context c, String pemilik, String repo,
                                       String path, String isiBase64, String pesan) {
        try {
            String sha = "";
            Hasil cek = get(c, "/repos/" + seg(pemilik) + "/" + seg(repo)
                    + "/contents/" + pathRepo(path));
            if (cek.ok()) sha = ambilString(cek.isi, "sha");
            String badan = "{\"message\":" + kutip(pesan)
                    + ",\"content\":" + kutip(isiBase64)
                    + (sha.isEmpty() ? "" : ",\"sha\":" + kutip(sha)) + "}";
            return put(c, "/repos/" + seg(pemilik) + "/" + seg(repo)
                    + "/contents/" + pathRepo(path), badan).ok();
        } catch (Exception e) { return false; }
    }

    /** Pasang workflow ke .github/workflows/build.yml (persis lama). */
    public static boolean pasangWorkflow(Context c, String pemilik, String repo,
                                         String yaml, String pesan) {
        return upsertBerkas(c, pemilik, repo, ".github/workflows/build.yml",
                base64(yaml.getBytes(StandardCharsets.UTF_8)), pesan);
    }

    /** Status GitHub Pages saja (tanpa aktif/nonaktif), teks persis lama. */
    public static String infoPages(Context c, String pemilik, String repo) {
        try {
            Hasil h = get(c, "/repos/" + seg(pemilik) + "/" + seg(repo) + "/pages");
            if (h.kode == 404)
                return "GitHub Pages BELUM aktif untuk repo ini.\n\n"
                        + "Aktifkan lewat pembuatan token? Bukan — Pages diaktifkan dari "
                        + "pengaturan repo; alamat situsnya nanti: https://"
                        + pemilik + ".github.io/" + repo + "/";
            if (!h.ok()) return "Gagal memuat status Pages (kode " + h.kode + ").";
            String sumber = ambilMentah(h.isi, "source");
            String cabang = ambilString(sumber, "branch");
            String jalur = ambilString(sumber, "path");
            String status = ambilString(h.isi, "status");
            return "GitHub Pages AKTIF\n\nAlamat situs: " + ambilString(h.isi, "html_url")
                    + "\nStatus: " + (status.isEmpty() ? "-" : status)
                    + "\nSumber: " + (cabang.isEmpty() ? "-" : cabang)
                    + " / " + (jalur.isEmpty() ? "/" : jalur)
                    + "\nHTTPS: " + ambilBoolean(h.isi, "https_enforced", false);
        } catch (Exception e) { return "Error: " + e.getMessage(); }
    }

    /** Secrets (nama saja) + Variables (nama=nilai), teks persis lama. */
    public static String teksSecrets(Context c, String pemilik, String repo) {
        StringBuilder sb = new StringBuilder();
        try {
            Hasil h = get(c, "/repos/" + seg(pemilik) + "/" + seg(repo)
                    + "/actions/secrets?per_page=100");
            sb.append("SECRETS (hanya nama; nilai rahasia tidak bisa dibaca di mana pun):\n");
            if (h.ok()) {
                List<String> daftar = objekArray(ambilMentah(h.isi, "secrets"));
                if (daftar.isEmpty()) sb.append("• (belum ada)\n");
                else for (String o : daftar)
                    sb.append("• ").append(ambilString(o, "name")).append("\n");
            } else sb.append("• Gagal memuat (kode ").append(h.kode).append(")\n");
        } catch (Exception e) { sb.append("• Error: ").append(e.getMessage()).append("\n"); }
        try {
            Hasil h = get(c, "/repos/" + seg(pemilik) + "/" + seg(repo)
                    + "/actions/variables?per_page=100");
            sb.append("\nVARIABLES:\n");
            if (h.ok()) {
                List<String> daftar = objekArray(ambilMentah(h.isi, "variables"));
                if (daftar.isEmpty()) sb.append("• (belum ada)\n");
                else for (String o : daftar)
                    sb.append("• ").append(ambilString(o, "name")).append(" = ")
                            .append(ambilString(o, "value")).append("\n");
            } else sb.append("• Gagal memuat (kode ").append(h.kode).append(")\n");
        } catch (Exception e) { sb.append("• Error: ").append(e.getMessage()).append("\n"); }
        return sb.toString();
    }

    /** Info repo satu teks persis lama (menu 16). */
    public static String infoRepo(Context c, String pemilik, String repo) {
        try {
            Hasil h = get(c, "/repos/" + seg(pemilik) + "/" + seg(repo));
            if (!h.ok()) return "Gagal mengambil info repo.";
            String deskripsi = ambilString(h.isi, "description");
            String cabang = ambilString(h.isi, "default_branch");
            String dibuat = ambilString(h.isi, "created_at");
            String update = ambilString(h.isi, "pushed_at");
            return "Nama: " + ambilString(h.isi, "full_name")
                    + "\nDeskripsi: " + (deskripsi.isEmpty() ? "-" : deskripsi)
                    + "\nStatus: " + (ambilBoolean(h.isi, "private", false) ? "Privat" : "Publik")
                    + "\nBranch utama: " + (cabang.isEmpty() ? "main" : cabang)
                    + "\nBintang: " + ambilAngka(h.isi, "stargazers_count", 0)
                    + "\nFork: " + ambilAngka(h.isi, "forks_count", 0)
                    + "\nUkuran: " + ambilAngka(h.isi, "size", 0) + " KB"
                    + "\nDibuat: " + (dibuat.isEmpty() ? "-" : dibuat)
                    + "\nUpdate terakhir: " + (update.isEmpty() ? "-" : update);
        } catch (Exception e) { return "Error: " + e.getMessage(); }
    }

    /** Detail satu commit persis lama (menu 14). */
    public static String detailCommit(Context c, String pemilik, String repo, String sha) {
        try {
            Hasil h = get(c, "/repos/" + seg(pemilik) + "/" + seg(repo)
                    + "/commits/" + seg(sha));
            if (!h.ok()) return "Gagal memuat commit (kode " + h.kode + ").";
            String commit = ambilMentah(h.isi, "commit");
            String penulis = ambilMentah(commit, "author");
            String statistik = ambilMentah(h.isi, "stats");
            List<String> berkas = objekArray(ambilMentah(h.isi, "files"));
            String shaPenuh = ambilString(h.isi, "sha");
            StringBuilder sb = new StringBuilder();
            sb.append("Commit: ")
                    .append(shaPenuh.length() > 7 ? shaPenuh.substring(0, 7) : shaPenuh)
                    .append("\n");
            sb.append("Pesan: ").append(ambilString(commit, "message")).append("\n");
            sb.append("Penulis: ").append(ambilString(penulis, "name"))
                    .append(" (").append(ambilString(penulis, "date")).append(")\n");
            if (!statistik.isEmpty())
                sb.append("Perubahan: +").append(ambilAngka(statistik, "additions", 0))
                        .append(" / -").append(ambilAngka(statistik, "deletions", 0))
                        .append(" (total ").append(ambilAngka(statistik, "total", 0))
                        .append(")\n");
            if (!berkas.isEmpty()) {
                sb.append("\nBerkas berubah (").append(berkas.size()).append("):\n");
                for (String f : berkas)
                    sb.append("• ").append(ambilString(f, "filename")).append(" (")
                            .append(ambilString(f, "status")).append(")\n");
            }
            return sb.toString();
        } catch (Exception e) { return "Error: " + e.getMessage(); }
    }

    /** Pemakaian, limit & langganan persis lama (menu 11 halaman utama). */
    public static String pemakaianBilling(Context c) {
        String login = loginSaya(c);
        if (login.isEmpty()) return "Tidak bisa membaca akun dari token.";
        StringBuilder sb = new StringBuilder();
        try {
            Hasil pengguna = get(c, "/user");
            if (pengguna.ok()) {
                String paket = ambilString(ambilMentah(pengguna.isi, "plan"), "name");
                sb.append("Paket langganan saat ini: ")
                        .append(paket.isEmpty() ? "free" : paket).append("\n\n");
            }
            Hasil aksi = get(c, "/users/" + seg(login) + "/settings/billing/actions");
            if (aksi.ok()) {
                double terpakai = ambilDesimal(aksi.isi, "total_minutes_used", 0);
                double jatah = ambilDesimal(aksi.isi, "included_minutes", 0);
                double berbayar = ambilDesimal(aksi.isi, "total_paid_minutes_used", 0);
                double sisa = Math.max(0, jatah - terpakai);
                int persen = jatah > 0 ? (int) (terpakai * 100 / jatah) : 0;
                sb.append("PEMAKAIAN GITHUB ACTIONS (build):\n");
                sb.append("• Terpakai: ").append((int) terpakai)
                        .append(" menit dari jatah ").append((int) jatah)
                        .append(" menit (").append(persen).append("%)\n");
                sb.append("• Sisa kuota: ").append((int) sisa).append(" menit\n");
                sb.append("• Menit berbayar (di luar jatah): ")
                        .append((int) berbayar).append(" menit\n");
                if (jatah <= 0)
                    sb.append("• Status limit: paket ini tidak memberi jatah menit gratis.\n");
                else if (terpakai >= jatah)
                    sb.append("• Status limit: SUDAH MELEWATI batas jatah — build berikutnya bisa ditagih/dibatasi.\n");
                else if (persen >= 80)
                    sb.append("• Status limit: MENDEKATI batas (sudah ")
                            .append(persen).append("%).\n");
                else sb.append("• Status limit: aman, masih jauh dari batas.\n");
            } else {
                sb.append("Pemakaian Actions tidak terbaca (HTTP ").append(aksi.kode)
                        .append("). Pada sebagian akun pribadi, GitHub hanya menampilkan "
                                + "angka ini di halaman Billing situs.\n");
            }
            Hasil simpan = get(c, "/users/" + seg(login)
                    + "/settings/billing/shared-storage");
            if (simpan.ok()) {
                double pakaiGb = ambilDesimal(simpan.isi,
                        "total_gigabytes_bandwidth_used", 0);
                double jatahGb = ambilDesimal(simpan.isi,
                        "included_gigabytes_bandwidth", 0);
                double sisaGb = Math.max(0, jatahGb - pakaiGb);
                sb.append("\nPENYIMPANAN BERSAMA (artefak & rilis):\n");
                sb.append("• Terpakai: ")
                        .append(String.format(Locale.US, "%.2f", pakaiGb))
                        .append(" GB dari ")
                        .append(String.format(Locale.US, "%.0f", jatahGb)).append(" GB\n");
                sb.append("• Sisa: ")
                        .append(String.format(Locale.US, "%.2f", sisaGb)).append(" GB\n");
            }
        } catch (Exception e) { sb.append("Error: ").append(e.getMessage()); }
        return sb.toString();
    }
}
