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

/** Bagian PembuatActivity: menu utama, daftar repositori saya dan cari repositori.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PembuatActivity, bukan kelas tersendiri. */
abstract class PembuatMenu extends PembuatMasuk {

    void bangunMenu() {
        menu("1. Repositori saya", v -> ambilRepoSaya());
        menu("2. Cari repositori", v -> dialogCari());
        menu("3. Lihat rilis repositori", v -> dialogLihatRilis());
        menu("4. Buat repositori baru", v -> dialogBuatRepo());
        menu("5. Situs web (GitHub Pages)", v -> dialogPages());
        menu("6. Salin token saya", v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("GitHub Token", GitHubApi.token(this)));
            Ui.toast(this, "Token disalin ke clipboard");
        });
        menu("7. Buat token di web", v -> bukaHalamanToken());
        menu("8. Pengaturan bangun APK", v -> dialogPengaturanBangun());
        menu("9. Tema tampilan", v -> Ui.toast(this, "Tema: Mengikuti Sistem"));
        menu("10. Pusat Bantuan (luring, tanpa internet)", v ->
                new AlertDialog.Builder(this).setTitle("Pusat Bantuan (Luring)")
                        .setMessage(MesinProyek.teksBantuan())
                        .setPositiveButton("Tutup", null).show());
        menu("11. Pengaturan: Pemakaian, Limit & Langganan", v -> tampilPemakaian());
        Button ai = menu("12. Asisten AI (tanpa kunci API)",
                v -> AsistenAi.tampilkanUmum(this, KODE_SUARA_AI));
        ai.setContentDescription("Asisten AI, menu nomor 12");
        menu("13. Keluar akun", v -> {
            GitHubApi.hapusToken(this);
            kolomToken.setText("");
            segarkanKeadaan();
            Ui.toast(this, "Berhasil Logout");
        });
    }

    // ---------- menu 1: Repositori saya ----------
    void ambilRepoSaya() {
        Ui.toast(this, "Mengambil data...");
        latar(() -> {
            GitHubApi.Hasil h = GitHubApi.get(this, "/user/repos?per_page=100&sort=updated");
            if (!h.ok()) return null;
            List<Repo> daftar = new ArrayList<>();
            for (String o : GitHubApi.objekArray(h.isi)) daftar.add(bacaRepo(o));
            return daftar;
        }, daftar -> {
            if (daftar == null) {
                Ui.toast(this, "Gagal mengambil data repo");
            } else if (daftar.isEmpty()) {
                Ui.toast(this, "Belum ada repositori.");
            } else {
                String[] label = new String[daftar.size()];
                for (int i = 0; i < daftar.size(); i++)
                    label[i] = daftar.get(i).nama
                            + (daftar.get(i).privat ? " [Privat]" : " [Publik]");
                new AlertDialog.Builder(this)
                        .setTitle("Repositori Saya (" + daftar.size() + ")")
                        .setItems(label, (d, w) -> {
                            Repo r = daftar.get(w);
                            bukaDetailRepo(r.nama, r.namaPenuh, r.privat, r.url);
                        })
                        .setPositiveButton("Tutup", null).show();
            }
        });
    }

    // ---------- menu 2: Cari repositori ----------
    void dialogCari() {
        EditText input = kolomDialog(null, "Kata kunci repo");
        new AlertDialog.Builder(this).setTitle("Cari Repositori GitHub").setView(input)
                .setPositiveButton("Cari", (d, w) -> {
                    String kata = input.getText().toString().trim();
                    if (!kata.isEmpty()) cariRepo(kata);
                })
                .setNegativeButton("Batal", null).show();
    }

    void cariRepo(String kata) {
        Ui.toast(this, "Mencari...");
        latar(() -> {
            GitHubApi.Hasil h = GitHubApi.get(this, "/search/repositories?q="
                    + GitHubApi.kueri(kata) + "&per_page=15");
            if (!h.ok()) return null;
            List<Repo> daftar = new ArrayList<>();
            for (String o : GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "items")))
                daftar.add(bacaRepo(o));
            return daftar;
        }, daftar -> {
            if (daftar == null) {
                Ui.toast(this, "Pencarian gagal");
            } else if (daftar.isEmpty()) {
                Ui.toast(this, "Tidak ditemukan");
            } else {
                String[] label = new String[daftar.size()];
                for (int i = 0; i < daftar.size(); i++)
                    label[i] = daftar.get(i).namaPenuh + "\n⭐ " + daftar.get(i).bintang;
                new AlertDialog.Builder(this)
                        .setTitle("Hasil Pencarian: " + kata)
                        .setItems(label, (d, w) -> {
                            Repo r = daftar.get(w);
                            bukaDetailRepo(r.nama, r.namaPenuh, r.privat, r.url);
                        })
                        .setPositiveButton("Tutup", null).show();
            }
        });
    }
}
