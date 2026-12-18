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
/** Berkas ini hanya nama publik GitHubApi; isi terpisah per bagian:
 * GitHubApiDasar, GitHubApiToken, GitHubApiPermintaan, GitHubApiKode, GitHubApiJson, GitHubApiOperasi, GitHubApiBilling.
 * Perbaikan satu bagian cukup membuka berkas bagiannya saja. */
public class GitHubApi extends GitHubApiBilling {
    private GitHubApi() {}
}
