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

/** Bagian GitHubApi: token terenkripsi Keystore dan periksa token calon.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk GitHubApi, bukan layar/kelas tersendiri. */
abstract class GitHubApiToken extends GitHubApiDasar {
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
        HttpURLConnection k = GitHubApiPermintaan.buka(c, url, "GET", tokenCalon);
        int kode = k.getResponseCode();
        String isi = GitHubApiPermintaan.baca(kode >= 400 ? k.getErrorStream() : k.getInputStream());
        k.disconnect();
        return new Hasil(kode, isi);
    }
}
