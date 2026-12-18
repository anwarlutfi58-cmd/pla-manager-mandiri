package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.net.Uri;
import android.os.Environment;
import android.widget.EditText;
import android.widget.LinearLayout;


import java.io.File;
import java.util.Locale;

/** Bagian rilis detail repo (menu 12-13): buat/kelola rilis, unduh dan
 * ganti aset rilis. Ubah rilis hanya di berkas ini. */
abstract class RepoDetailRilis extends RepoDetailUnduhApk {
    // ---------- menu 12 & 13: rilis ----------
    void dialogSaluranRilis() {
        String[] saluran = {"Stabil (langsung terbit)", "Uji Coba (prarilis)",
                "Draf (belum terbit)"};
        new AlertDialog.Builder(this).setTitle("Saluran Rilis")
                .setItems(saluran, (d, w) -> {
                    pendingDraft = w == 2;
                    pendingPrarilis = w == 1;
                    dialogBuatRilis();
                }).show();
    }

    void dialogBuatRilis() {
        LinearLayout wadah = wadahDialog();
        EditText tag = kolomDialog(wadah, "Tag versi (contoh: v1.0.0)");
        EditText nama = kolomDialog(wadah, "Nama rilis (contoh: Rilis Perdana)");
        EditText catatan = kolomDialog(wadah, "Catatan rilis (opsional)");
        if (!pendingCatatan.isEmpty()) catatan.setText(pendingCatatan);
        new AlertDialog.Builder(this).setTitle("Buat Rilis Baru").setView(wadah)
                .setPositiveButton("Lanjut: Pilih APK", (d, w) -> {
                    String t = tag.getText().toString().trim();
                    String n = nama.getText().toString().trim();
                    if (n.isEmpty()) n = t;
                    if (t.isEmpty()) {
                        Ui.toast(this, "Tag versi wajib diisi");
                        return;
                    }
                    pendingTag = t;
                    pendingNamaRilis = n;
                    pendingCatatan = catatan.getText().toString();
                    pilihBerkas(PILIH_APK_RILIS,
                            "application/vnd.android.package-archive", false);
                })
                .setNegativeButton("Batal", null).show();
    }

    void buatRilisDanUnggah(Uri uri) {
        toastPanjang("Membuat rilis & mengunggah APK...");
        latar(() -> {
            try {
                String badan = "{\"tag_name\":" + GitHubApi.kutip(pendingTag)
                        + ",\"name\":" + GitHubApi.kutip(pendingNamaRilis)
                        + ",\"body\":" + GitHubApi.kutip(pendingCatatan)
                        + ",\"draft\":" + pendingDraft
                        + ",\"prerelease\":" + pendingPrarilis + "}";
                GitHubApi.Hasil h = GitHubApi.post(this, jalurRepo() + "/releases", badan);
                if (!h.ok()) return "Gagal membuat rilis.";
                long id = GitHubApi.ambilAngka(h.isi, "id", -1);
                if (id <= 0) return "Gagal membuat rilis.";
                byte[] data = bacaUri(uri);
                if (data == null) return "Gagal membaca APK.";
                String namaBerkas = "pla-" + pendingTag + ".apk";
                GitHubApi.Hasil unggah = GitHubApi.unggahAset(this,
                        "https://uploads.github.com/repos/" + GitHubApi.seg(repoOwner)
                                + "/" + GitHubApi.seg(repoName) + "/releases/" + id
                                + "/assets?name=" + GitHubApi.kueri(namaBerkas),
                        data, "application/vnd.android.package-archive");
                return unggah.ok()
                        ? "✅ Rilis " + pendingTag + " dibuat & APK diunggah!"
                        : "Rilis dibuat tapi gagal unggah APK.";
            } catch (Exception e) { return "Gagal membuat rilis."; }
        }, pesan -> toastPanjang(pesan));
    }

    void dialogKelolaRilis() {
        Ui.toast(this, "Memuat rilis...");
        latar(this::daftarRilisRinci, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Belum ada rilis.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                Rilis r = daftar.get(i);
                label[i] = (i + 1) + ". " + r.tag + " - "
                        + (r.nama.isEmpty() ? "(tanpa nama)" : r.nama);
            }
            new AlertDialog.Builder(this)
                    .setTitle("Daftar Rilis (" + daftar.size() + ") - Ketuk untuk hapus")
                    .setNeutralButton("Rollback: Hapus Rilis Terbaru", (d, w) -> {
                        Rilis terbaru = daftar.get(0);
                        new AlertDialog.Builder(this).setTitle("Rollback Rilis")
                                .setMessage("Hapus rilis terbaru '" + terbaru.tag
                                        + "' agar rilis sebelumnya menjadi yang terbaru lagi? Tag versi tidak ikut terhapus.")
                                .setPositiveButton("Ya, Rollback", (d2, w2) ->
                                        hapusRilis(terbaru, true))
                                .setNegativeButton("Batal", null).show();
                    })
                    .setItems(label, (d, w) -> {
                        Rilis target = daftar.get(w);
                        new AlertDialog.Builder(this).setTitle("Rilis " + target.tag)
                                .setMessage("Pilih tindakan untuk rilis ini — semua di dalam aplikasi.")
                                .setPositiveButton("Lihat & Unduh Aset",
                                        (d2, w2) -> detailRilisKelola(target))
                                .setNegativeButton("Batal", null)
                                .setNeutralButton("HAPUS",
                                        (d2, w2) -> hapusRilis(target, false))
                                .show();
                    })
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void hapusRilis(Rilis r, boolean rollback) {
        latar(() -> {
            try {
                return GitHubApi.hapus(this, jalurRepo() + "/releases/" + r.id).ok();
            } catch (Exception e) { return false; }
        }, ok -> {
            if (rollback)
                toastPanjang(Boolean.TRUE.equals(ok)
                        ? "Rollback selesai: rilis " + r.tag + " dihapus."
                        : "Gagal rollback.");
            else
                Ui.toast(this, Boolean.TRUE.equals(ok) ? "Rilis dihapus" : "Gagal menghapus");
        });
    }

    void detailRilisKelola(Rilis r) {
        String catatan = r.catatan.isEmpty() ? "(tanpa catatan rilis)" : r.catatan;
        if (r.aset.isEmpty()) {
            dialogTeks(r.tag + " - " + r.nama,
                    catatan + "\n\nRilis ini tidak punya berkas aset.");
            return;
        }
        String[] label = new String[r.aset.size()];
        for (int i = 0; i < r.aset.size(); i++) {
            Aset a = r.aset.get(i);
            label[i] = a.nama + " (" + (a.ukuran / 1024) + " KB, diunduh "
                    + a.unduhan + "x)";
        }
        new AlertDialog.Builder(this).setTitle(r.tag + " - " + r.nama)
                .setMessage(catatan + "\n\nKetuk aset untuk mengunduh di dalam aplikasi:")
                .setItems(label, (d, w) -> {
                    Aset aset = r.aset.get(w);
                    String[] aksi = {"Unduh berkas ini", "Ganti berkas ini",
                            "Hapus berkas ini"};
                    new AlertDialog.Builder(this).setTitle(aset.nama)
                            .setItems(aksi, (d2, w2) -> {
                                if (w2 == 0) unduhAsetRilis(aset);
                                else if (w2 == 1) {
                                    pendingGantiRilis = r;
                                    pendingGantiAset = aset;
                                    pilihBerkas(PILIH_GANTI_ASET, "*/*", true);
                                } else {
                                    latar(() -> {
                                        try {
                                            return GitHubApi.hapus(this, jalurRepo()
                                                    + "/releases/assets/" + aset.id).ok();
                                        } catch (Exception e) { return false; }
                                    }, ok -> toastPanjang(Boolean.TRUE.equals(ok)
                                            ? "Berkas dihapus dari rilis."
                                            : "Gagal menghapus berkas."));
                                }
                            }).show();
                })
                .setPositiveButton("Tutup", null).show();
    }

    void unduhAsetRilis(Aset aset) {
        toastPanjang("Mengunduh " + aset.nama + "...");
        latar(() -> {
            try {
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "PLA_Rilis");
                dir.mkdirs();
                File tujuan = new File(dir, aset.nama);
                GitHubApi.unduhKeBerkas(this, aset.url, tujuan);
                return tujuan;
            } catch (Exception e) { return null; }
        }, berkas -> {
            if (berkas == null) {
                toastPanjang("Gagal mengunduh aset.");
                return;
            }
            notifikasi("Unduhan selesai", berkas.getName());
            Ui.nadaSelesai(this, Ui.NADA_REPO_UNDUH); // titik bunyi lama: aset rilis selesai diunduh
            boolean apk = berkas.getName().toLowerCase(Locale.US).endsWith(".apk");
            String[] aksi = apk
                    ? new String[]{"Instal APK", "Bagikan APK", "Periksa Isi APK", "Tutup"}
                    : new String[]{"Tutup"};
            new AlertDialog.Builder(this).setTitle("Berhasil Diunduh")
                    .setMessage("Lokasi: " + berkas.getAbsolutePath())
                    .setItems(aksi, (d, w) -> {
                        if (!apk) return;
                        if (w == 0) pasangApk(berkas);
                        else if (w == 1) bagikanApk(berkas);
                        else if (w == 2) periksaIsiApk(berkas);
                    }).show();
        });
    }

    void gantiAsetRilis(Rilis rilis, Aset aset, Uri uri) {
        toastPanjang("Mengganti berkas rilis...");
        latar(() -> {
            try {
                byte[] data = bacaUri(uri);
                if (data == null) throw new Exception("berkas tidak terbaca");
                boolean hapus = GitHubApi.hapus(this,
                        jalurRepo() + "/releases/assets/" + aset.id).ok();
                if (!hapus) return false;
                return GitHubApi.unggahAset(this,
                        rilis.urlUnggah + "?name=" + GitHubApi.kueri(aset.nama),
                        data, "application/octet-stream").ok();
            } catch (Exception e) { return null; }
        }, ok -> {
            if (ok == null) toastPanjang("Gagal: berkas tidak terbaca");
            else toastPanjang(ok ? "Berkas rilis '" + aset.nama + "' berhasil diganti."
                    : "Gagal mengganti berkas rilis.");
        });
    }
}
