package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Environment;
import android.widget.EditText;


import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Bagian kelola repo (menu 14-24): commit, secrets, info, ZIP repo,
 * privasi, ganti nama, tautan, Pages, hapus repo. */
abstract class RepoDetailKelola extends RepoDetailRilis {
    // ---------- menu 14-24 ----------
    void dialogRiwayatCommit() {
        Ui.toast(this, "Memuat riwayat commit...");
        latar(() -> {
            try {
                GitHubApi.Hasil h = GitHubApi.get(this,
                        jalurRepo() + "/commits?per_page=30");
                if (!h.ok()) return null;
                List<String[]> daftar = new ArrayList<>();
                for (String o : GitHubApi.objekArray(h.isi)) {
                    String commit = GitHubApi.ambilMentah(o, "commit");
                    String penulis = GitHubApi.ambilMentah(commit, "author");
                    daftar.add(new String[]{
                            GitHubApi.ambilString(o, "sha"),
                            GitHubApi.ambilString(commit, "message").replace("\n", " "),
                            GitHubApi.ambilString(penulis, "date")});
                }
                return daftar;
            } catch (Exception e) { return null; }
        }, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Belum ada commit.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                String sha = daftar.get(i)[0];
                String pesan = daftar.get(i)[1];
                label[i] = (i + 1) + ". "
                        + (sha.length() > 7 ? sha.substring(0, 7) : sha) + " - "
                        + (pesan.length() > 40 ? pesan.substring(0, 40) : pesan)
                        + "\n   " + formatTanggal(daftar.get(i)[2], "dd MMM yyyy HH:mm");
            }
            new AlertDialog.Builder(this)
                    .setTitle("Riwayat Commit (" + daftar.size() + ")")
                    .setItems(label, (d, w) -> {
                        Ui.toast(this, "Memuat detail commit...");
                        String sha = daftar.get(w)[0];
                        latar(() -> GitHubApi.detailCommit(this, repoOwner, repoName, sha),
                                detail -> dialogTeks("Detail Commit", detail));
                    })
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void dialogSecrets() {
        Ui.toast(this, "Memuat secrets & variables...");
        latar(() -> GitHubApi.teksSecrets(this, repoOwner, repoName),
                teks -> dialogTeks("Secrets dan Variables", teks));
    }

    void tampilInfoRepo() {
        Ui.toast(this, "Memuat info...");
        latar(() -> GitHubApi.infoRepo(this, repoOwner, repoName),
                info -> dialogTeks("Info Repositori", info));
    }

    void unduhZipRepo() {
        toastPanjang("Mengunduh ZIP repositori...");
        latar(() -> {
            try {
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "PLA_Rilis");
                dir.mkdirs();
                File tujuan = new File(dir, repoName + ".zip");
                GitHubApi.unduhKeBerkas(this, jalurRepo() + "/zipball", tujuan);
                return tujuan;
            } catch (Exception e) { return null; }
        }, berkas -> {
            if (berkas == null) {
                toastPanjang("Gagal mengunduh ZIP.");
                return;
            }
            notifikasi("Unduhan selesai", berkas.getName());
            Ui.nadaSelesai(this, Ui.NADA_REPO_UNDUH); // titik bunyi lama: ZIP repo selesai diunduh
            new AlertDialog.Builder(this).setTitle("ZIP Berhasil Diunduh")
                    .setMessage("Lokasi: " + berkas.getAbsolutePath()
                            + "\n\nEkstrak menjadi proyek lokal di folder PlaProjects supaya bisa dikerjakan di HP?")
                    .setPositiveButton("Ekstrak ke Proyek Lokal",
                            (d, w) -> ekstrakZipKeProyek(berkas))
                    .setNegativeButton("Tutup", null).show();
        });
    }

    void ekstrakZipKeProyek(File zipBerkas) {
        toastPanjang("Mengekstrak ZIP ke proyek lokal...");
        latar(() -> {
            File sementara = new File(getCacheDir(),
                    "ekstrak_repo_" + System.currentTimeMillis());
            try {
                sementara.mkdirs();
                try (ZipInputStream zis = new ZipInputStream(
                        new FileInputStream(zipBerkas))) {
                    ZipEntry entri;
                    byte[] buf = new byte[16384];
                    while ((entri = zis.getNextEntry()) != null) {
                        File tujuan = new File(sementara, entri.getName());
                        if (entri.isDirectory()) {
                            tujuan.mkdirs();
                        } else {
                            if (tujuan.getParentFile() != null)
                                tujuan.getParentFile().mkdirs();
                            try (FileOutputStream out = new FileOutputStream(tujuan)) {
                                int n;
                                while ((n = zis.read(buf)) > 0) out.write(buf, 0, n);
                            }
                        }
                    }
                }
                File[] anak = sementara.listFiles();
                File akarIsi = (anak != null && anak.length == 1 && anak[0].isDirectory())
                        ? anak[0] : sementara;
                File akarProyek = new File(
                        Environment.getExternalStorageDirectory(), "PlaProjects");
                akarProyek.mkdirs();
                File target = new File(akarProyek, repoName);
                int n = 1;
                while (target.exists()) {
                    target = new File(akarProyek, repoName + " (" + n + ")");
                    n++;
                }
                target.mkdirs();
                int[] jumlah = {0};
                salinRekursif(akarIsi, target, jumlah);
                return new String[]{String.valueOf(jumlah[0]), target.getName()};
            } catch (Exception e) {
                return null;
            } finally {
                hapusRekursif(sementara);
            }
        }, hasil -> {
            if (hasil == null) {
                toastPanjang("Gagal mengekstrak ZIP.");
                return;
            }
            toastPanjang("Ekstrak selesai: " + hasil[0]
                    + " berkas ke PlaProjects/" + hasil[1]);
            Ui.nadaSelesai(this, Ui.NADA_EKSTRAK); // titik bunyi lama: ZIP selesai diekstrak
            dialogTeks("Ekstrak Selesai", hasil[0]
                    + " berkas diekstrak ke folder PlaProjects/" + hasil[1] + ".");
        });
    }

    void salinRekursif(File sumber, File tujuan, int[] jumlah) throws Exception {
        File[] anak = sumber.listFiles();
        if (anak == null) return;
        for (File f : anak) {
            File t = new File(tujuan, f.getName());
            if (f.isDirectory()) {
                t.mkdirs();
                salinRekursif(f, t, jumlah);
            } else {
                try (InputStream in = new FileInputStream(f);
                     FileOutputStream out = new FileOutputStream(t)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                jumlah[0]++;
            }
        }
    }

    void hapusRekursif(File f) {
        if (f == null || !f.exists()) return;
        File[] anak = f.listFiles();
        if (anak != null) for (File x : anak) hapusRekursif(x);
        f.delete();
    }

    void dialogPrivasi() {
        new AlertDialog.Builder(this).setTitle("Ubah Status Privasi")
                .setMessage("Ubah '" + repoName + "' menjadi "
                        + (repoPrivate ? "PUBLIK" : "PRIVAT") + "?")
                .setPositiveButton("Ya, Ubah", (d, w) -> latar(() -> {
                    try {
                        return GitHubApi.patch(this, jalurRepo(),
                                "{\"private\":" + (!repoPrivate) + "}").ok();
                    } catch (Exception e) { return false; }
                }, ok -> {
                    if (Boolean.TRUE.equals(ok)) {
                        Ui.toast(this, "Berhasil diubah");
                        finish();
                    } else Ui.toast(this, "Gagal mengubah");
                }))
                .setNegativeButton("Batal", null).show();
    }

    void dialogGantiNamaRepo() {
        EditText input = new EditText(this);
        input.setText(repoName);
        WarnaAksen.terapkan(this, input);
        new AlertDialog.Builder(this).setTitle("Ganti Nama Repositori").setView(input)
                .setPositiveButton("Simpan", (d, w) -> {
                    String namaBaru = input.getText().toString().trim();
                    if (namaBaru.isEmpty() || namaBaru.equals(repoName)) return;
                    latar(() -> {
                        try {
                            return GitHubApi.patch(this, jalurRepo(),
                                    "{\"name\":" + GitHubApi.kutip(namaBaru) + "}").ok();
                        } catch (Exception e) { return false; }
                    }, ok -> {
                        if (Boolean.TRUE.equals(ok)) {
                            Ui.toast(this, "Berhasil diganti");
                            finish();
                        } else Ui.toast(this, "Gagal mengganti nama");
                    });
                })
                .setNegativeButton("Batal", null).show();
    }

    void salinTautan() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Repo URL", repoHtmlUrl));
        Ui.toast(this, "Tautan disalin");
    }

    void bagikanTautan() {
        Intent kirim = new Intent(Intent.ACTION_SEND);
        kirim.setType("text/plain");
        kirim.putExtra(Intent.EXTRA_TEXT, repoHtmlUrl);
        startActivity(Intent.createChooser(kirim, "Bagikan via"));
    }

    void tampilPages() {
        Ui.toast(this, "Memuat status Pages...");
        latar(() -> GitHubApi.infoPages(this, repoOwner, repoName),
                info -> dialogTeks("Situs Web (GitHub Pages)", info));
    }

    void dialogTautan() {
        String pages = repoName.endsWith(".github.io")
                ? "https://" + repoName
                : "https://" + repoOwner + ".github.io/" + repoName;
        // Hanya melihat tautan: menyalin sudah ada di menu 20
        // layar yang sama, tidak diulang sebagai tombol di sini.
        new AlertDialog.Builder(this).setTitle("Tautan Repositori")
                .setMessage("Repo: " + repoHtmlUrl + "\n\nSitus (Pages): " + pages)
                .setNegativeButton("Tutup", null).show();
    }

    void dialogHapusRepo() {
        EditText input = kolomDialog(null,
                "Ketik nama repo '" + repoName + "' untuk konfirmasi");
        new AlertDialog.Builder(this).setTitle("⚠️ HAPUS REPOSITORI PERMANEN")
                .setMessage("Tindakan ini TIDAK BISA dibatalkan. Semua kode, rilis, dan riwayat akan hilang selamanya.")
                .setView(input)
                .setPositiveButton("HAPUS PERMANEN", (d, w) -> {
                    if (!input.getText().toString().trim().equals(repoName)) {
                        Ui.toast(this, "Nama tidak cocok. Pembatalan.");
                        return;
                    }
                    latar(() -> {
                        try { return GitHubApi.hapus(this, jalurRepo()).ok(); }
                        catch (Exception e) { return false; }
                    }, ok -> {
                        if (Boolean.TRUE.equals(ok)) {
                            toastPanjang("Repositori dihapus");
                            finish();
                        } else toastPanjang("Gagal menghapus (cek permission token)");
                    });
                })
                .setNegativeButton("Batal", null).show();
    }
}
