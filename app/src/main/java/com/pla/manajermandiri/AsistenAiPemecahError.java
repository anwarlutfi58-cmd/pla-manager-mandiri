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

/** Bagian AsistenAi: log build terakhir dan pemecah error build.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiPemecahError extends AsistenAiPembuatProyek {
    // ===== Pemecah error build terakhir =====
    static String logBuildTerakhir(Activity a, String owner, String repo) {
        try {
            GitHubApi.Hasil runs = GitHubApi.get(a, "/repos/" + GitHubApi.seg(owner)
                    + "/" + GitHubApi.seg(repo) + "/actions/runs?per_page=1");
            if (!runs.ok()) return "Gagal mengambil run.";
            String larikRun = GitHubApi.ambilMentah(runs.isi, "workflow_runs");
            List<String> daftarRun = GitHubApi.objekArray(larikRun);
            if (daftarRun.isEmpty()) return "Belum ada build.";
            long runId = GitHubApi.ambilAngka(daftarRun.get(0), "id", 0);
            GitHubApi.Hasil jobs = GitHubApi.get(a, "/repos/" + GitHubApi.seg(owner)
                    + "/" + GitHubApi.seg(repo) + "/actions/runs/" + runId + "/jobs");
            if (!jobs.ok()) return "Gagal mengambil jobs.";
            List<String> daftarJob = GitHubApi.objekArray(
                    GitHubApi.ambilMentah(jobs.isi, "jobs"));
            if (daftarJob.isEmpty()) return "Tidak ada job.";
            long jobId = GitHubApi.ambilAngka(daftarJob.get(0), "id", 0);
            String namaJob = GitHubApi.ambilString(daftarJob.get(0), "name");
            File sementara = new File(a.getCacheDir(), "pla_log_build.txt");
            try {
                GitHubApi.unduhKeBerkas(a, "/repos/" + GitHubApi.seg(owner)
                        + "/" + GitHubApi.seg(repo) + "/actions/jobs/" + jobId
                        + "/logs", sementara);
            } catch (Exception e) {
                return "Log belum tersedia (build mungkin masih berjalan).";
            }
            String penuh = new String(Files.readAllBytes(sementara.toPath()),
                    StandardCharsets.UTF_8);
            String ekor = penuh.length() > 4000
                    ? penuh.substring(penuh.length() - 4000) : penuh;
            return "Job: " + namaJob + "\n\n...potongan akhir log...\n" + ekor;
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    static void pemecahError(Activity a, String owner, String repo) {
        Toast.makeText(a, "AI membaca log build terakhir...",
                Toast.LENGTH_LONG).show();
        new Thread(() -> {
            String log = logBuildTerakhir(a, owner, repo);
            String potong = log.length() > 6000 ? log.substring(0, 6000) : log;
            a.runOnUiThread(() -> tanya(a, sistemProyek(owner, repo),
                    "Ini log build yang gagal:\n" + potong
                            + "\n\nJelaskan penyebabnya dengan bahasa sederhana, lalu langkah perbaikannya satu per satu. Akhiri dengan baris: BERKAS: <path berkas yang paling mungkin salah, atau ->",
                    new HasilAi() {
                        public void sukses(String jawaban) {
                            String berkas = cocok(jawaban, "BERKAS:\\s*(\\S+)");
                            AlertDialog.Builder b = new AlertDialog.Builder(a)
                                    .setTitle("AI Pemecah Error Build")
                                    .setMessage(jawaban)
                                    .setNegativeButton("Tutup", null);
                            if (!berkas.isEmpty() && !berkas.equals("-")
                                    && berkas.endsWith(".yml")) {
                                b.setPositiveButton(
                                        "Perbaiki Otomatis: Pasang Ulang Workflow",
                                        (d, w) -> new Thread(() -> {
                                            boolean ok = GitHubApi.pasangWorkflow(
                                                    a, owner, repo,
                                                    MesinProyek.workflowBangun(),
                                                    "Setup APK Builder Workflow");
                                            a.runOnUiThread(() -> {
                                                Toast.makeText(a, ok
                                                                ? "Workflow dipasang ulang & build dipicu."
                                                                : "Gagal memasang ulang workflow.",
                                                        Toast.LENGTH_LONG).show();
                                                if (ok && aksiProyek != null)
                                                    aksiProyek.pantauBuild();
                                            });
                                        }).start());
                            } else if (!berkas.isEmpty() && !berkas.equals("-")) {
                                b.setPositiveButton("Buka Berkas di Editor Kode",
                                        (d, w) -> {
                                            if (aksiProyek != null)
                                                aksiProyek.bukaEditorKode(berkas);
                                            else
                                                Toast.makeText(a,
                                                        "Editor kode belum disambungkan dari layar proyek.",
                                                        Toast.LENGTH_LONG).show();
                                        });
                            }
                            b.show();
                        }
                        public void gagal(String penjelasan) {
                            dialogGalat(a, penjelasan);
                        }
                    }));
        }).start();
    }
}
