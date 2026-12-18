package com.pla.manajermandiri;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;


import java.io.File;
import java.util.List;

/** Layar detail repo GitHub (40 menu). Isi terpisah per kelompok menu:
 * RepoDetailDasar, RepoDetailUtama, RepoDetailBerkas, RepoDetailBangun,
 * RepoDetailUnduhApk, RepoDetailRilis, RepoDetailKelola,
 * RepoDetailLanjutan, RepoDetailWorkflow, RepoDetailAlatProfesional,
 * RepoDetailEditorKode, RepoDetailUnggahFolder; berkas ini daur hidup
 * layar dan PenerimaJadwalBuild (terdaftar di manifest). */
public class RepoDetailActivity extends RepoDetailUnggahFolder {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        repoName = getIntent().getStringExtra("repo_name");
        if (repoName == null) repoName = "";
        repoFullName = getIntent().getStringExtra("repo_full_name");
        if (repoFullName == null) repoFullName = "";
        repoPrivate = getIntent().getBooleanExtra("repo_private", false);
        repoHtmlUrl = getIntent().getStringExtra("repo_url");
        if (repoHtmlUrl == null) repoHtmlUrl = "";
        repoOwner = repoFullName.contains("/")
                ? repoFullName.substring(0, repoFullName.indexOf('/')) : "";
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        pasangAksiAi();
        tampilUtama();
        periksaPinProyek();
    }

    public void onBackPressed() {
        if ("berkas".equals(layarKini) || "kode".equals(layarKini)) tampilUtama();
        else super.onBackPressed();
    }

    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        if (AsistenAi.hasilSuara(this, kode, hasil, data, KODE_SUARA_AI)) return;
        if (hasil != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (kode == PILIH_UNGGAH) unggahBerkasDariHp(uri);
        else if (kode == PILIH_APK_RILIS) buatRilisDanUnggah(uri);
        else if (kode == PILIH_ZIP_PULIH) pulihkanDariZip(uri);
        else if (kode == PILIH_IKON) unggahIkon(uri);
        else if (kode == PILIH_GANTI_ASET) {
            Rilis r = pendingGantiRilis;
            Aset a = pendingGantiAset;
            pendingGantiRilis = null;
            pendingGantiAset = null;
            if (r != null && a != null) gantiAsetRilis(r, a, uri);
        }
    }

    /** Penerima alarm jadwal build & pengingat rilis persis lama.
     *  Terdaftar di manifest: .RepoDetailActivity$PenerimaJadwalBuild */
    public static class PenerimaJadwalBuild extends BroadcastReceiver {
        public void onReceive(Context context, Intent intent) {
            String pemilik = intent.getStringExtra("owner");
            String repo = intent.getStringExtra("repo");
            if (pemilik == null || repo == null) return;
            if ("com.pla.manajer.REMIND_RELEASE".equals(intent.getAction())) {
                notifikasiStatis(context, "Pengingat Rilis",
                        "Waktunya menyiapkan rilis untuk " + repo + ".");
                return;
            }
            if (GitHubApi.token(context).isEmpty()) return;
            final PendingResult tertunda = goAsync();
            new Thread(() -> {
                try {
                    boolean ok = picuWorkflowPertama(context, pemilik, repo);
                    notifikasiStatis(context, "Pembuatan terjadwal", ok
                            ? "Build " + repo + " dipicu sesuai jadwal."
                            : "Gagal memicu build terjadwal " + repo + ".");
                } finally {
                    tertunda.finish();
                }
            }).start();
        }

        static boolean picuWorkflowPertama(Context c, String pemilik, String repo) {
            try {
                String dasar = "/repos/" + GitHubApi.seg(pemilik) + "/"
                        + GitHubApi.seg(repo);
                GitHubApi.Hasil daftar = GitHubApi.get(c,
                        dasar + "/actions/workflows?per_page=5");
                if (!daftar.ok()) return false;
                List<String> alur = GitHubApi.objekArray(
                        GitHubApi.ambilMentah(daftar.isi, "workflows"));
                if (alur.isEmpty()) return false;
                long id = GitHubApi.ambilAngka(alur.get(0), "id", 0);
                return GitHubApi.post(c, dasar + "/actions/workflows/" + id
                        + "/dispatches", "{\"ref\":\"main\"}").kode == 204;
            } catch (Exception e) { return false; }
        }

        static void notifikasiStatis(Context c, String judul, String pesan) {
            try {
                NotificationManager nm = (NotificationManager)
                        c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (Build.VERSION.SDK_INT >= 26)
                    nm.createNotificationChannel(new NotificationChannel(
                            "pla_file_channel", "Operasi File",
                            NotificationManager.IMPORTANCE_DEFAULT));
                Notification.Builder b = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(c, "pla_file_channel")
                        : new Notification.Builder(c);
                nm.notify(1003, b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle(judul).setContentText(pesan)
                        .setAutoCancel(true).build());
            } catch (Exception ignored) {}
        }
    }
}
