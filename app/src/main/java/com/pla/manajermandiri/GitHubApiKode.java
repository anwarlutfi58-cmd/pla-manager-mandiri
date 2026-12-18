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

/** Bagian GitHubApi: pengkodean segmen path, kueri dan base64.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk GitHubApi, bukan layar/kelas tersendiri. */
abstract class GitHubApiKode extends GitHubApiPermintaan {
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
}
