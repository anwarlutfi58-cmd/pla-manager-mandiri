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

/** Bagian AsistenAi: pembantu repo dan pembuat aplikasi umum.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiRepoPembuat extends AsistenAiObrolanModel {
    // ===== Pembantu repo (benang latar) =====
    static String bacaBerkasRepo(Activity a, String owner, String repo,
                                         String path) {
        try {
            GitHubApi.Hasil h = GitHubApi.get(a, "/repos/" + GitHubApi.seg(owner)
                    + "/" + GitHubApi.seg(repo) + "/contents/"
                    + GitHubApi.pathRepo(path));
            if (!h.ok()) return null;
            return GitHubApi.isiBerkasTeks(h.isi);
        } catch (Exception e) { return null; }
    }

    static boolean tulisBerkasRepo(Activity a, String owner, String repo,
                                           String path, byte[] isi, String pesan) {
        return GitHubApi.upsertBerkas(a, owner, repo, path,
                GitHubApi.base64(isi), pesan);
    }

    static String sesudah(String teks, String penanda, String cadangan) {
        int p = teks.indexOf(penanda);
        return p < 0 ? cadangan : teks.substring(p + penanda.length());
    }

    static String cocok(String teks, String pola) {
        Matcher m = Pattern.compile(pola).matcher(teks);
        return m.find() ? m.group(1).trim() : "";
    }

    static EditText kolomDeskripsi(Activity a) {
        EditText kolom = new EditText(a);
        kolom.setHint("Jelaskan aplikasimu, mis. 'aplikasi catatan harian sederhana dengan pengingat'");
        kolom.setContentDescription("Deskripsi aplikasi");
        kolom.setMinLines(3);
        WarnaAksen.terapkan(a, kolom);
        return kolom;
    }

    // ===== Pembuat aplikasi umum: NAMA/REPO/README + buat repo =====
    static void pembuatUmum(Activity a) {
        EditText kolom = kolomDeskripsi(a);
        new AlertDialog.Builder(a)
                .setTitle("AI Pembuat Aplikasi dari Deskripsi")
                .setView(kolom)
                .setPositiveButton("Buatkan", (d, w) -> {
                    String desc = kolom.getText().toString();
                    if (desc.trim().isEmpty()) return;
                    Toast.makeText(a, "AI menyusun rancangan...",
                            Toast.LENGTH_LONG).show();
                    tanya(a, sistemUmum(),
                            "Deskripsi aplikasi: " + desc
                                    + "\n\nBuat jawaban dengan format PERSIS:\nNAMA: <nama aplikasi>\nREPO: <nama repositori, huruf kecil dan tanda hubung>\nREADME:\n<isi README.md lengkap dalam markdown>",
                            new HasilAi() {
                                public void sukses(String jawaban) {
                                    String slug = cocok(jawaban,
                                            "REPO:\\s*([A-Za-z0-9._-]+)");
                                    AlertDialog.Builder b = new AlertDialog.Builder(a)
                                            .setTitle("Rancangan dari AI")
                                            .setMessage(jawaban)
                                            .setNegativeButton("Tutup", null);
                                    if (!slug.isEmpty())
                                        b.setPositiveButton(
                                                "Buat Repositori '" + slug + "'",
                                                (d2, w2) -> buatRepo(a, slug, desc));
                                    b.show();
                                }
                                public void gagal(String penjelasan) {
                                    dialogGalat(a, penjelasan);
                                }
                            });
                })
                .setNegativeButton("Batal", null).show();
    }

    static void buatRepo(Activity a, String nama, String desc) {
        new Thread(() -> {
            boolean sukses;
            try {
                String badan = "{\"name\":" + GitHubApi.kutip(nama)
                        + ",\"description\":" + GitHubApi.kutip(desc)
                        + ",\"private\":false}";
                sukses = GitHubApi.post(a, "/user/repos", badan).ok();
            } catch (Exception e) { sukses = false; }
            if (!sukses) {
                a.runOnUiThread(() -> Toast.makeText(a,
                        "Gagal membuat repositori", Toast.LENGTH_SHORT).show());
                return;
            }
            String owner = GitHubApi.loginSaya(a);
            a.runOnUiThread(() -> {
                Toast.makeText(a, "Repositori '" + nama + "' berhasil dibuat!",
                        Toast.LENGTH_LONG).show();
                if (owner.isEmpty()) return;
                new AlertDialog.Builder(a)
                        .setTitle("Proyek Baru dari Nol")
                        .setMessage("Pasang template pembangunan APK sekarang agar proyek '"
                                + nama + "' langsung bisa dibangun dari aplikasi?")
                        .setPositiveButton("Template Profesional", (d, w) ->
                                new Thread(() -> {
                                    boolean ok = GitHubApi.pasangWorkflow(a, owner, nama,
                                            MesinProyek.workflowBertahap(),
                                            "Template profesional PLA");
                                    tulisBerkasRepo(a, owner, nama, "README.md",
                                            ("# " + nama + "\n\nProyek dibuat dengan PLA Manajer (template profesional).\n")
                                                    .getBytes(StandardCharsets.UTF_8),
                                            "README template profesional");
                                    tulisBerkasRepo(a, owner, nama, ".gitignore",
                                            "*.iml\n.gradle\n/local.properties\n/build\n/app/build\n"
                                                    .getBytes(StandardCharsets.UTF_8),
                                            "gitignore template profesional");
                                    a.runOnUiThread(() -> Toast.makeText(a, ok
                                                    ? "Template profesional terpasang (workflow bertahap + README + .gitignore)."
                                                    : "Gagal memasang template profesional.",
                                            Toast.LENGTH_LONG).show());
                                }).start())
                        .setNeutralButton("Template Standar", (d, w) ->
                                new Thread(() -> {
                                    boolean ok = GitHubApi.pasangWorkflow(a, owner, nama,
                                            MesinProyek.workflowBangun(),
                                            "Setup APK Builder Workflow");
                                    a.runOnUiThread(() -> Toast.makeText(a, ok
                                                    ? "Template standar terpasang & build pertama dipicu."
                                                    : "Gagal memasang template.",
                                            Toast.LENGTH_LONG).show());
                                }).start())
                        .setNegativeButton("Nanti Saja", null).show();
            });
        }).start();
    }
}
