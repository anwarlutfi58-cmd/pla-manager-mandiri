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

/** Bagian PembuatActivity: pengaturan bangun otomatis, pemakaian dan paket GitHub.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PembuatActivity, bukan kelas tersendiri. */
abstract class PembuatBangun extends PembuatBuatRepo {

    // ---------- menu 8: Pengaturan bangun APK ----------
    void dialogPengaturanBangun() {
        String[] pilihan = {
                "Pasang Workflow Build di Semua Repo",
                "Info Cara Kerja Build Otomatis",
                "Buka Dokumentasi GitHub Actions"};
        new AlertDialog.Builder(this).setTitle("Pengaturan Build APK")
                .setItems(pilihan, (d, w) -> {
                    if (w == 0) pasangWorkflowPilihRepo();
                    else if (w == 1) new AlertDialog.Builder(this)
                            .setTitle("Cara Kerja Build")
                            .setMessage("Cara kerja Build APK otomatis di PLA Manajer:\n\n"
                                    + "1. PLA memasang file workflow (.yml) ke repo kamu via API.\n"
                                    + "2. Workflow menjalankan Gradle di server GitHub (gratis).\n"
                                    + "3. Hasil APK diunggah sebagai \"Artefak\" & \"Rilis\".\n"
                                    + "4. Kamu unduh APK langsung dari menu 7 di halaman repo.\n\n"
                                    + "Tidak butuh laptop. Semua berjalan di cloud GitHub.\n"
                                    + "Build biasanya selesai dalam 2-5 menit.")
                            .setPositiveButton("Mengerti", null).show();
                    else new AlertDialog.Builder(this)
                            .setTitle("Tentang GitHub Actions")
                            .setMessage("GitHub Actions adalah mesin build otomatis GitHub:\n\n"
                                    + "• Workflow adalah berkas .yml di folder .github/workflows repo.\n"
                                    + "• Setiap push atau pemicu manual menjalankan build di server GitHub.\n"
                                    + "• Hasilnya berupa Artefak (berkas unduhan) dan/atau Rilis.\n"
                                    + "• Di PLA Manajer semua itu bisa dipantau dan diunduh dari menu repo (menu 5, 6, 7, 8) tanpa membuka situs.")
                            .setPositiveButton("Tutup", null).show();
                }).show();
    }

    void pasangWorkflowPilihRepo() {
        Ui.toast(this, "Mengambil daftar repo...");
        latar(() -> {
            GitHubApi.Hasil h = GitHubApi.get(this, "/user/repos?per_page=100");
            if (!h.ok()) return null;
            List<String> nama = new ArrayList<>();
            for (String o : GitHubApi.objekArray(h.isi))
                nama.add(GitHubApi.ambilString(o, "name"));
            return nama;
        }, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Gagal mengambil repo");
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("Pilih Repo untuk Dipasangi Workflow")
                    .setItems(daftar.toArray(new String[0]), (d, w) -> {
                        String repo = daftar.get(w);
                        latar(() -> GitHubApi.loginSaya(this), pemilik -> {
                            if (pemilik == null || pemilik.isEmpty()) {
                                Ui.toast(this, "Gagal deteksi pemilik");
                                return;
                            }
                            Ui.toast(this, "Memasang workflow di " + repo + "...");
                            latar(() -> GitHubApi.pasangWorkflow(this, pemilik, repo,
                                    MesinProyek.workflowBangun(), "Setup APK Builder Workflow"),
                                    ok -> Toast.makeText(this, Boolean.TRUE.equals(ok)
                                            ? "✅ Workflow terpasang di " + repo
                                            : "❌ Gagal memasang",
                                            Toast.LENGTH_LONG).show());
                        });
                    })
                    .setNegativeButton("Batal", null).show();
        });
    }

    // ---------- menu 11: Pemakaian, Limit & Langganan ----------
    void tampilPemakaian() {
        Ui.toast(this, "Memeriksa pemakaian & limit...");
        latar(() -> GitHubApi.pemakaianBilling(this), teks -> {
            TextView tv = new TextView(this);
            tv.setText(teks);
            tv.setPadding(dp(24), dp(16), dp(24), dp(6));
            tv.setContentDescription(teks.replace("\n", ". "));
            new AlertDialog.Builder(this)
                    .setTitle("Pemakaian, Limit & Langganan")
                    .setView(tv)
                    .setPositiveButton("Lihat Paket & Upgrade", (d, w) -> dialogPaket())
                    .setNegativeButton("Tutup", null).show();
        });
    }

    void dialogPaket() {
        String teks = "PILIHAN PAKET GITHUB (ringkasan; harga pasti & pembayaran ada di halaman penagihan GitHub):\n\n"
                + "• Free — $0. Untuk pribadi: repo publik tanpa batas, 2.000 menit Actions/bulan, penyimpanan artefak 500 MB.\n"
                + "• Pro — sekitar $4/bulan. 3.000 menit Actions/bulan, penyimpanan 1 GB, alat repo pribadi lebih lengkap.\n"
                + "• Team — sekitar $4/pengguna/bulan. Untuk tim: 3.000 menit Actions, aturan cabang & peninjau kode.\n"
                + "• Enterprise — mulai sekitar $21/pengguna/bulan. Keamanan & dukungan tingkat perusahaan, 50.000 menit Actions.\n\n"
                + "Catatan jujur: GitHub TIDAK menyediakan pembelian/upgrade langganan lewat API — tidak ada endpoint untuk membayar. Jadi tombol Upgrade di bawah membuka halaman penagihan resmi GitHub untuk langkah PEMBAYARAN saja (sama seperti membuat token: satu-satunya langkah yang memang wajib di luar aplikasi). Semua pengecekan pemakaian, limit, dan sisa kuota berjalan penuh di dalam aplikasi.";
        new AlertDialog.Builder(this)
                .setTitle("Paket Langganan GitHub")
                .setMessage(teks)
                .setPositiveButton("Upgrade di Halaman Penagihan GitHub", (d, w) ->
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/settings/billing"))))
                .setNegativeButton("Tutup", null).show();
    }
}
