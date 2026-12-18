package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bagian AsistenAi: penulis rilis dari commit dan pemeriksa kode.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiRilisKode extends AsistenAiPemecahError {
    // ===== Penulis rilis dari commit =====
    static void penulisRilis(Activity a, String owner, String repo) {
        Toast.makeText(a, "AI menulis dari riwayat commit...",
                Toast.LENGTH_LONG).show();
        new Thread(() -> {
            StringBuilder commit = new StringBuilder();
            try {
                GitHubApi.Hasil h = GitHubApi.get(a, "/repos/"
                        + GitHubApi.seg(owner) + "/" + GitHubApi.seg(repo)
                        + "/commits?per_page=30");
                if (h.ok()) {
                    List<String> daftar = GitHubApi.objekArray(h.isi);
                    int ambil = Math.min(20, daftar.size());
                    for (int i = 0; i < ambil; i++) {
                        String pesan = GitHubApi.ambilString(
                                GitHubApi.ambilMentah(daftar.get(i), "commit"),
                                "message");
                        if (i > 0) commit.append('\n');
                        commit.append("• ").append(pesan.replace('\n', ' '));
                    }
                }
            } catch (Exception ignored) {}
            String teksCommit = commit.toString();
            a.runOnUiThread(() -> tanya(a, sistemProyek(owner, repo),
                    "Tulis catatan rilis (release notes) Bahasa Indonesia yang rapi dari commit berikut:\n"
                            + teksCommit + "\n\nHanya tulis catatan rilisnya saja.",
                    new HasilAi() {
                        public void sukses(String catatan) {
                            new AlertDialog.Builder(a)
                                    .setTitle("Catatan Rilis dari AI")
                                    .setMessage(catatan)
                                    .setPositiveButton("Pakai untuk Rilis Baru",
                                            (d, w) -> {
                                                String[] saluran = {
                                                        "Stabil (langsung terbit)",
                                                        "Uji Coba (prarilis)",
                                                        "Draf (belum terbit)"};
                                                new AlertDialog.Builder(a)
                                                        .setTitle("Saluran Rilis")
                                                        .setItems(saluran, (d2, yang) -> {
                                                            if (aksiProyek != null)
                                                                aksiProyek.pakaiCatatanRilis(
                                                                        catatan, yang == 2,
                                                                        yang == 1);
                                                            else
                                                                Toast.makeText(a,
                                                                        "Dialog rilis belum disambungkan dari layar proyek.",
                                                                        Toast.LENGTH_LONG).show();
                                                        }).show();
                                            })
                                    .setNegativeButton("Tutup", null).show();
                        }
                        public void gagal(String penjelasan) {
                            dialogGalat(a, penjelasan);
                        }
                    }));
        }).start();
    }

    // ===== Pemeriksa kode =====
    static void pemeriksaKode(Activity a, String owner, String repo) {
        Toast.makeText(a, "Memuat daftar berkas...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<String[]> berkas = new ArrayList<>();
            try {
                GitHubApi.Hasil h = GitHubApi.get(a, "/repos/"
                        + GitHubApi.seg(owner) + "/" + GitHubApi.seg(repo)
                        + "/contents/");
                if (h.ok()) {
                    for (String o : GitHubApi.objekArray(h.isi)) {
                        if (!"file".equals(GitHubApi.ambilString(o, "type")))
                            continue;
                        berkas.add(new String[]{
                                GitHubApi.ambilString(o, "name"),
                                GitHubApi.ambilString(o, "path")});
                    }
                }
            } catch (Exception ignored) {}
            a.runOnUiThread(() -> {
                if (berkas.isEmpty()) {
                    Toast.makeText(a, "Tidak ada berkas.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] nama = new String[berkas.size()];
                for (int i = 0; i < berkas.size(); i++) nama[i] = berkas.get(i)[0];
                new AlertDialog.Builder(a)
                        .setTitle("AI Pemeriksa Kode — Pilih Berkas")
                        .setItems(nama, (d, yang) -> {
                            String path = berkas.get(yang)[1];
                            Toast.makeText(a, "AI memeriksa " + path + "...",
                                    Toast.LENGTH_LONG).show();
                            new Thread(() -> {
                                String isi = bacaBerkasRepo(a, owner, repo, path);
                                if (isi == null || isi.isEmpty()) {
                                    a.runOnUiThread(() -> Toast.makeText(a,
                                            "Berkas tidak terbaca.",
                                            Toast.LENGTH_SHORT).show());
                                    return;
                                }
                                String potong = isi.length() > 6000
                                        ? isi.substring(0, 6000) : isi;
                                a.runOnUiThread(() -> tanya(a,
                                        sistemProyek(owner, repo),
                                        "Periksa berkas kode " + path
                                                + " berikut. Beri ringkasan fungsi, masalah yang ditemukan, dan saran perbaikan (Bahasa Indonesia sederhana):\n\n"
                                                + potong,
                                        new HasilAi() {
                                            public void sukses(String jawaban) {
                                                dialogJawaban(a,
                                                        "Hasil Periksa AI — " + path,
                                                        jawaban);
                                            }
                                            public void gagal(String penjelasan) {
                                                dialogGalat(a, penjelasan);
                                            }
                                        }));
                            }).start();
                        })
                        .setNegativeButton("Batal", null).show();
            });
        }).start();
    }
}
