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

/** Bagian dasar GitHubApi: alamat dasar, kunci token dan tipe Hasil.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk GitHubApi, bukan layar/kelas tersendiri. */
abstract class GitHubApiDasar {
    public static final String DASAR = "https://api.github.com";

    static final String KUNCI_ENC = "github_token_enc";

    static final String KUNCI_POLOS = "github_token";

    static final String ALIAS_KUNCI = "pla_github_token_key";

    public static final class Hasil {
        public final int kode;
        public final String isi;
        Hasil(int kode, String isi) { this.kode = kode; this.isi = isi == null ? "" : isi; }
        public boolean ok() { return kode >= 200 && kode < 300; }
        /** Pesan error bahasa Indonesia + sebab dari GitHub bila ada. */
        public String pesanError() {
            String sebab = GitHubApiJson.ambilString(isi, "message");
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
}
