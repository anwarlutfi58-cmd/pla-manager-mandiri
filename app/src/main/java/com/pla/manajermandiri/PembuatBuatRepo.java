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

/** Bagian PembuatActivity: membuat repositori, template dan status GitHub Pages.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PembuatActivity, bukan kelas tersendiri. */
abstract class PembuatBuatRepo extends PembuatRilis {

    // ---------- menu 4: Buat repositori baru ----------
    void dialogBuatRepo() {
        LinearLayout wadah = wadahDialog();
        EditText nama = kolomDialog(wadah, "Nama Repositori");
        EditText deskripsi = kolomDialog(wadah, "Deskripsi Singkat");
        new AlertDialog.Builder(this).setTitle("Buat Repositori Baru").setView(wadah)
                .setPositiveButton("Buat", (d, w) -> {
                    String n = nama.getText().toString().trim();
                    String ket = deskripsi.getText().toString().trim();
                    if (!n.isEmpty()) buatRepo(n, ket);
                })
                .setNegativeButton("Batal", null).show();
    }

    void buatRepo(String nama, String deskripsi) {
        latar(() -> {
            String badan = "{\"name\":" + GitHubApi.kutip(nama)
                    + ",\"description\":" + GitHubApi.kutip(deskripsi)
                    + ",\"private\":false}";
            return GitHubApi.post(this, "/user/repos", badan).ok();
        }, ok -> {
            if (!Boolean.TRUE.equals(ok)) {
                Ui.toast(this, "Gagal membuat repositori");
                return;
            }
            Toast.makeText(this, "Repositori '" + nama + "' berhasil dibuat!",
                    Toast.LENGTH_LONG).show();
            latar(() -> GitHubApi.loginSaya(this), pemilik -> {
                if (pemilik == null || pemilik.isEmpty()) return;
                new AlertDialog.Builder(this)
                        .setTitle("Proyek Baru dari Nol")
                        .setMessage("Pasang template pembangunan APK sekarang agar proyek '"
                                + nama + "' langsung bisa dibangun dari aplikasi?")
                        .setPositiveButton("Template Profesional", (d, w) ->
                                pasangTemplateProfesional(pemilik, nama))
                        .setNeutralButton("Template Standar", (d, w) ->
                                pasangTemplateStandar(pemilik, nama))
                        .setNegativeButton("Nanti Saja", null).show();
            });
        });
    }

    void pasangTemplateProfesional(String pemilik, String nama) {
        latar(() -> {
            boolean ok = GitHubApi.pasangWorkflow(this, pemilik, nama,
                    MesinProyek.workflowBertahap(), "Template profesional PLA");
            GitHubApi.upsertBerkas(this, pemilik, nama, "README.md",
                    GitHubApi.base64(("# " + nama
                            + "\n\nProyek dibuat dengan PLA Manajer (template profesional).\n")
                            .getBytes(StandardCharsets.UTF_8)),
                    "README template profesional");
            GitHubApi.upsertBerkas(this, pemilik, nama, ".gitignore",
                    GitHubApi.base64("*.iml\n.gradle\n/local.properties\n/build\n/app/build\n"
                            .getBytes(StandardCharsets.UTF_8)),
                    "gitignore template profesional");
            return ok;
        }, ok -> Toast.makeText(this, Boolean.TRUE.equals(ok)
                ? "Template profesional terpasang (workflow bertahap + README + .gitignore)."
                : "Gagal memasang template profesional.", Toast.LENGTH_LONG).show());
    }

    void pasangTemplateStandar(String pemilik, String nama) {
        latar(() -> GitHubApi.pasangWorkflow(this, pemilik, nama,
                MesinProyek.workflowBangun(), "Setup APK Builder Workflow"),
                ok -> Toast.makeText(this, Boolean.TRUE.equals(ok)
                        ? "Template standar terpasang & build pertama dipicu."
                        : "Gagal memasang template.", Toast.LENGTH_LONG).show());
    }

    // ---------- menu 5: Situs web (GitHub Pages), hanya status ----------
    void dialogPages() {
        EditText input = kolomDialog(null, "username/nama-repo");
        new AlertDialog.Builder(this).setTitle("Status GitHub Pages").setView(input)
                .setPositiveButton("Lihat", (d, w) -> {
                    String[] bagian = input.getText().toString().trim().split("/");
                    if (bagian.length == 2)
                        latar(() -> GitHubApi.infoPages(this, bagian[0], bagian[1]),
                                info -> new AlertDialog.Builder(this)
                                        .setTitle("GitHub Pages").setMessage(info)
                                        .setPositiveButton("Tutup", null).show());
                })
                .setNegativeButton("Batal", null).show();
    }
}
