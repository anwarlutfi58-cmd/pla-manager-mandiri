package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Bagian PembuatActivity: melihat rilis repositori dan mengunduh asetnya.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PembuatActivity, bukan kelas tersendiri. */
abstract class PembuatRilis extends PembuatMenu {

    // ---------- menu 3: Lihat rilis repositori ----------
    void dialogLihatRilis() {
        EditText input = kolomDialog(null, "username/nama-repo");
        new AlertDialog.Builder(this).setTitle("Lihat Rilis Repositori").setView(input)
                .setPositiveButton("Lihat", (d, w) -> {
                    String repo = input.getText().toString().trim();
                    if (!repo.isEmpty()) ambilRilis(repo);
                })
                .setNegativeButton("Batal", null).show();
    }

    void ambilRilis(String repoPenuh) {
        Ui.toast(this, "Mengambil rilis...");
        latar(() -> {
            GitHubApi.Hasil h = GitHubApi.get(this, "/repos/" + repoPenuh + "/releases");
            if (!h.ok()) return null;
            List<String> label = new ArrayList<>();
            for (String o : GitHubApi.objekArray(h.isi))
                label.add(GitHubApi.ambilString(o, "tag_name") + " - "
                        + GitHubApi.ambilString(o, "name"));
            return label;
        }, label -> {
            if (label == null) {
                Ui.toast(this, "Gagal mengambil rilis");
            } else if (label.isEmpty()) {
                Ui.toast(this, "Tidak ada rilis");
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Rilis " + repoPenuh)
                        .setItems(label.toArray(new String[0]),
                                (d, w) -> detailRilis(repoPenuh))
                        .setPositiveButton("Tutup", null).show();
            }
        });
    }

    void detailRilis(String repoPenuh) {
        String[] bagian = repoPenuh.split("/");
        if (bagian.length != 2) return;
        latar(() -> {
            GitHubApi.Hasil h = GitHubApi.get(this,
                    "/repos/" + GitHubApi.seg(bagian[0]) + "/" + GitHubApi.seg(bagian[1])
                            + "/releases");
            if (!h.ok()) return null;
            return GitHubApi.objekArray(h.isi);
        }, rilis -> {
            if (rilis == null || rilis.isEmpty()) {
                Ui.toast(this, "Tidak ada detail rilis.");
                return;
            }
            String[] label = new String[rilis.size()];
            for (int i = 0; i < rilis.size(); i++)
                label[i] = GitHubApi.ambilString(rilis.get(i), "tag_name") + " - "
                        + GitHubApi.ambilString(rilis.get(i), "name");
            new AlertDialog.Builder(this).setTitle("Pilih Rilis")
                    .setItems(label, (d, w) -> tampilRilis(rilis.get(w)))
                    .setNegativeButton("Batal", null).show();
        });
    }

    void tampilRilis(String rilis) {
        String judul = GitHubApi.ambilString(rilis, "tag_name") + " - "
                + GitHubApi.ambilString(rilis, "name");
        String catatan = GitHubApi.ambilString(rilis, "body");
        if (catatan.isEmpty()) catatan = "(tanpa catatan rilis)";
        List<String> aset = GitHubApi.objekArray(GitHubApi.ambilMentah(rilis, "assets"));
        if (aset.isEmpty()) {
            new AlertDialog.Builder(this).setTitle(judul).setMessage(catatan)
                    .setPositiveButton("Tutup", null).show();
            return;
        }
        String[] label = new String[aset.size()];
        for (int i = 0; i < aset.size(); i++)
            label[i] = GitHubApi.ambilString(aset.get(i), "name") + " ("
                    + (GitHubApi.ambilAngka(aset.get(i), "size", 0) / 1024) + " KB)";
        new AlertDialog.Builder(this).setTitle(judul)
                .setMessage(catatan + "\n\nKetuk aset untuk mengunduh di dalam aplikasi:")
                .setItems(label, (d, w) -> unduhAset(aset.get(w)))
                .setPositiveButton("Tutup", null).show();
    }

    void unduhAset(String aset) {
        String nama = GitHubApi.ambilString(aset, "name");
        String url = GitHubApi.ambilString(aset, "url");
        Toast.makeText(this, "Mengunduh " + nama + "...", Toast.LENGTH_LONG).show();
        latar(() -> {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "PLA_Rilis");
            dir.mkdirs();
            File tujuan = new File(dir, nama);
            GitHubApi.unduhKeBerkas(this, url, tujuan);
            return tujuan;
        }, berkas -> Toast.makeText(this,
                berkas != null ? "Terunduh: " + berkas.getAbsolutePath() : "Gagal mengunduh",
                Toast.LENGTH_LONG).show());
    }
}
