package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.os.Build;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bagian bangun APK detail repo: metode/keystore/pantau build (menu 4, 11),
 * status & riwayat (5-6), log (8), artefak & lindungi tanda tangan (9-10). */
abstract class RepoDetailBangun extends RepoDetailBerkas {
    // ---------- menu 4 & 11: bangun APK / keystore ----------
    void dialogMetodeBangun() {
        String[] pilihan = {"Bangun dari File ZIP", "Bangun dari Kode yang Sudah Ada"};
        new AlertDialog.Builder(this).setTitle("Pilih Metode Bangun APK")
                .setItems(pilihan, (d, w) -> tanyaKeystore(w == 0 ? "ZIP" : "KODE"))
                .show();
    }

    void tanyaKeystore(String metode) {
        new AlertDialog.Builder(this)
                .setTitle("Kunci Keamanan (Keystore)")
                .setMessage("Gunakan kunci dari GitHub Secrets, atau buat kunci sendiri yang disimpan di aplikasi PLA?")
                .setPositiveButton("Buat Kunci Sendiri",
                        (d, w) -> dialogBuatKeystore(metode))
                .setNegativeButton("Gunakan GitHub Secrets",
                        (d, w) -> pasangWorkflowDanBangun())
                .show();
    }

    void dialogBuatKeystore(String metode) {
        LinearLayout wadah = wadahDialog();
        EditText alias = kolomDialog(wadah, "Nama Alias (contoh: mykey)");
        EditText sandi = kolomDialog(wadah, "Password Kunci");
        new AlertDialog.Builder(this).setTitle("Buat Kunci Sendiri").setView(wadah)
                .setPositiveButton("Simpan & Bangun", (d, w) -> {
                    String a = alias.getText().toString();
                    if (a.isEmpty()) a = "plakey";
                    String p = sandi.getText().toString();
                    if (p.isEmpty()) p = "password123";
                    Ui.prefs(this).edit()
                            .putString("keystore_alias", a)
                            .putString("keystore_pass", p)
                            .putBoolean("has_custom_keystore", true).apply();
                    Ui.toast(this, "Kunci disimpan. Memulai Build...");
                    pasangWorkflowDanBangun();
                })
                .setNegativeButton("Batal", null).show();
    }

    void pasangWorkflowDanBangun() {
        Ui.toast(this, "Menyiapkan workflow di GitHub...");
        latar(() -> GitHubApi.pasangWorkflow(this, repoOwner, repoName,
                MesinProyek.workflowBangun(), "Setup APK Builder Workflow"), ok -> {
            if (Boolean.TRUE.equals(ok)) {
                toastPanjang("Workflow dipasang! Memantau build sampai selesai.");
                masukAntrean();
                pantauBuild();
            } else {
                Ui.toast(this, "Gagal memasang workflow.");
            }
        });
    }

    void masukAntrean() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("build_queue", MODE_PRIVATE);
        Set<String> set = new HashSet<>(prefs.getStringSet("queue", new HashSet<>()));
        set.add(repoOwner + "/" + repoName);
        prefs.edit().putStringSet("queue", set).apply();
    }

    void pantauBuild() {
        long mulai = System.currentTimeMillis();
        TextView tv = new TextView(this);
        tv.setText("Menunggu build dimulai di GitHub...\nSudah berjalan: 00:00");
        tv.setPadding(dp(24), dp(16), dp(24), dp(6));
        tv.setContentDescription("Status menunggu pembangunan APK");
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Pembangunan APK Berjalan").setView(tv)
                .setNegativeButton("Tutup (build tetap berjalan)", null).create();
        dlg.show();
        new Thread(() -> {
            String selesai = null;
            while (selesai == null) {
                try { Thread.sleep(5000); } catch (Exception e) { return; }
                long lewat = (System.currentTimeMillis() - mulai) / 1000;
                String mmss = String.format(Locale.US, "%02d:%02d", lewat / 60, lewat % 60);
                Run keadaan = runTerbaru(repoOwner, repoName);
                if (keadaan != null && "completed".equals(keadaan.status)) {
                    selesai = keadaan.hasil.isEmpty() ? "selesai" : keadaan.hasil;
                    final String hasil = selesai;
                    runOnUiThread(() -> tv.setText("Build selesai: "
                            + hasil.toUpperCase(Locale.US)
                            + "\nTotal durasi tunggu: " + mmss));
                } else {
                    final String status = keadaan != null ? keadaan.status : "menunggu";
                    runOnUiThread(() -> tv.setText("Build sedang berjalan di GitHub (status: "
                            + status + ")...\nSudah berjalan: " + mmss));
                }
                if (!dlg.isShowing() && selesai == null) break;
            }
            if (selesai == null) return;
            final String hasil = selesai;
            notifikasi("Pembangunan APK selesai",
                    "Hasil: " + hasil.toUpperCase(Locale.US) + " untuk " + repoName);
            String uji = "";
            if ("success".equals(hasil)) {
                List<Artefak> artefak = daftarArtefak();
                boolean adaApk = false;
                if (artefak != null)
                    for (Artefak a : artefak)
                        if (!a.kedaluwarsa && a.ukuran > 0) adaApk = true;
                uji = "\n\nUji dasar otomatis: artefak hasil build "
                        + (adaApk ? "ADA dan tidak kosong — LOLOS"
                                  : "tidak ditemukan — PERIKSA menu 9") + ".";
            }
            final String ujiAkhir = uji;
            runOnUiThread(() -> {
                if (isFinishing() || !dlg.isShowing()) return;
                new AlertDialog.Builder(this).setTitle("Pembangunan Selesai")
                        .setMessage("Hasil: " + hasil.toUpperCase(Locale.US) + ujiAkhir
                                + "\n\nUnduh hasilnya dari menu 7 (Unduh APK terbaru) — tetap di dalam aplikasi.")
                        .setPositiveButton("Tutup", (d, w) -> dlg.dismiss())
                        .setNeutralButton("Kirim Status", (d, w) -> kirimStatusBuild())
                        .show();
            });
        }).start();
    }

    // ---------- menu 5 & 6: status & riwayat build ----------
    void dialogStatusTerbaru() {
        Ui.toast(this, "Memuat status...");
        latar(this::daftarRun, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Belum ada build.");
                return;
            }
            List<Run> terbaru = daftar.subList(0, Math.min(3, daftar.size()));
            String[] label = new String[terbaru.size()];
            for (int i = 0; i < terbaru.size(); i++) {
                Run r = terbaru.get(i);
                label[i] = (i + 1) + ". " + r.nama + "\n   Status: " + r.status
                        + " | Hasil: " + (r.hasil.isEmpty() ? "berjalan" : r.hasil);
            }
            new AlertDialog.Builder(this).setTitle("Status Build Terbaru")
                    .setItems(label, (d, w) -> detailRun(terbaru.get(w)))
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void dialogRiwayatBangun() {
        Ui.toast(this, "Memuat riwayat...");
        latar(this::daftarRun, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Belum ada build.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                Run r = daftar.get(i);
                label[i] = (i + 1) + ". " + r.nama + " - "
                        + (r.hasil.isEmpty() ? r.status : r.hasil);
            }
            new AlertDialog.Builder(this)
                    .setTitle("Riwayat Pembangunan (" + daftar.size() + ")")
                    .setItems(label, (d, w) -> detailRun(daftar.get(w)))
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void detailRun(Run r) {
        new AlertDialog.Builder(this).setTitle(r.nama)
                .setMessage("Status: " + r.status + "\nHasil: "
                        + (r.hasil.isEmpty() ? "masih berjalan" : r.hasil)
                        + "\nDibuat: " + r.dibuat
                        + "\n\nDetail lengkap langkah build ada di menu 8 (Lihat workflow dan log) — semua di dalam aplikasi.")
                .setPositiveButton("Jalankan Ulang", (d, w) -> latar(() -> {
                    try {
                        return GitHubApi.post(this, jalurRepo() + "/actions/runs/"
                                + r.id + "/rerun", "{}").kode == 201;
                    } catch (Exception e) { return false; }
                }, ok -> {
                    toastPanjang(Boolean.TRUE.equals(ok)
                            ? "Build dijalankan ulang." : "Gagal menjalankan ulang.");
                    if (Boolean.TRUE.equals(ok)) pantauBuild();
                }))
                .setNeutralButton("Batalkan Build", (d, w) -> latar(() -> {
                    try {
                        return GitHubApi.post(this, jalurRepo() + "/actions/runs/"
                                + r.id + "/cancel", "{}").kode == 202;
                    } catch (Exception e) { return false; }
                }, ok -> toastPanjang(Boolean.TRUE.equals(ok)
                        ? "Permintaan batal dikirim."
                        : "Gagal membatalkan (mungkin sudah selesai).")))
                .setNegativeButton("Tutup", null).show();
    }

    // ---------- menu 8: log build terakhir + penjelasan ----------
    void tampilLogBangun() {
        toastPanjang("Mengambil log build...");
        latar(() -> {
            try {
                GitHubApi.Hasil runs = GitHubApi.get(this,
                        jalurRepo() + "/actions/runs?per_page=1");
                if (!runs.ok()) return "Gagal mengambil run.";
                List<String> daftarRun = GitHubApi.objekArray(
                        GitHubApi.ambilMentah(runs.isi, "workflow_runs"));
                if (daftarRun.isEmpty()) return "Belum ada build.";
                long runId = GitHubApi.ambilAngka(daftarRun.get(0), "id", 0);
                GitHubApi.Hasil jobs = GitHubApi.get(this,
                        jalurRepo() + "/actions/runs/" + runId + "/jobs");
                if (!jobs.ok()) return "Gagal mengambil jobs.";
                List<String> daftarJob = GitHubApi.objekArray(
                        GitHubApi.ambilMentah(jobs.isi, "jobs"));
                if (daftarJob.isEmpty()) return "Tidak ada job.";
                long jobId = GitHubApi.ambilAngka(daftarJob.get(0), "id", 0);
                String namaJob = GitHubApi.ambilString(daftarJob.get(0), "name");
                GitHubApi.Hasil log = GitHubApi.get(this,
                        jalurRepo() + "/actions/jobs/" + jobId + "/logs");
                if (!log.ok())
                    return "Log belum tersedia (build mungkin masih berjalan).";
                String penuh = log.isi;
                String ekor = penuh.length() > 4000
                        ? penuh.substring(penuh.length() - 4000) : penuh;
                return "Job: " + namaJob + "\n\n...potongan akhir log...\n" + ekor;
            } catch (Exception e) { return "Error: " + e.getMessage(); }
        }, log -> {
            String jelas = MesinProyek.jelaskanLog(log);
            dialogTeks("Log Build Terakhir",
                    jelas.isEmpty() ? log : jelas + "\n\n----- LOG ASLI -----\n" + log);
        });
    }

    // ---------- menu 9 & 10 ----------
    void dialogArtefak() {
        Ui.toast(this, "Memuat artefak...");
        latar(this::daftarArtefak, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Tidak ada artefak.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                Artefak a = daftar.get(i);
                label[i] = (i + 1) + ". " + a.nama + " (" + (a.ukuran / 1024) + " KB)"
                        + (a.kedaluwarsa ? " [KADALUARSA]" : "");
            }
            new AlertDialog.Builder(this)
                    .setTitle("Artefak Build (" + daftar.size() + ") - Ketuk untuk hapus")
                    .setItems(label, (d, w) -> {
                        Artefak target = daftar.get(w);
                        new AlertDialog.Builder(this).setTitle("Hapus Artefak?")
                                .setMessage("Hapus '" + target.nama + "' permanen?")
                                .setPositiveButton("HAPUS", (d2, w2) -> latar(() -> {
                                    try {
                                        return GitHubApi.hapus(this, jalurRepo()
                                                + "/actions/artifacts/" + target.id).ok();
                                    } catch (Exception e) { return false; }
                                }, ok -> Ui.toast(this, Boolean.TRUE.equals(ok)
                                        ? "Berhasil dihapus" : "Gagal menghapus")))
                                .setNegativeButton("Batal", null).show();
                    })
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void dialogLindungiTandaTangan() {
        String pesan = "Agar APK tidak bisa ditandatangani ulang oleh orang lain:\n\n"
                + "1. Simpan kunci (keystore) di GitHub Secrets, JANGAN di repo publik.\n"
                + "2. Gunakan password kuat untuk keystore.\n"
                + "3. Jangan pernah membagikan file .jks/.keystore.\n"
                + "4. Aktifkan \"App Signing by Google Play\" jika publish ke Play Store.\n\n"
                + "PLA Manajer menyimpan kunci lokal di folder privat aplikasi (aman).";
        new AlertDialog.Builder(this).setTitle("Lindungi dari Tanda Tangan Ulang")
                .setMessage(pesan)
                .setPositiveButton("Lihat Secrets & Variables", (d, w) -> dialogSecrets())
                .setNegativeButton("Tutup", null).show();
    }
}
