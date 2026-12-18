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

/** Bagian GitHubApi: JSON minimal buatan sendiri.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk GitHubApi, bukan layar/kelas tersendiri. */
abstract class GitHubApiJson extends GitHubApiKode {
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
}
