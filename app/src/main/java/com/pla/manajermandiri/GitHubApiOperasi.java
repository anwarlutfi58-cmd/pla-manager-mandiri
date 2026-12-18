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

/** Bagian GitHubApi: operasi repo bersama: berkas, workflow, Pages, secrets, info repo dan commit.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk GitHubApi, bukan layar/kelas tersendiri. */
abstract class GitHubApiOperasi extends GitHubApiJson {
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
}
