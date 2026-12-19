package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Environment;


import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** Bagian unduh APK terbaru detail repo (menu 7): unduh artefak, pasang,
 * bagikan, periksa isi dan sidik APK. */
abstract class RepoDetailUnduhApk extends RepoDetailBangun {
    // ---------- menu 7: unduh APK terbaru ----------
    void unduhApkTerbaru() {
        toastPanjang("Mencari APK terbaru...");
        latar(this::daftarArtefak, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                toastPanjang("Belum ada artefak. Bangun APK dulu (menu 4).");
                return;
            }
            Artefak pilihan = null;
            for (Artefak a : daftar)
                if (!a.kedaluwarsa && a.nama.toLowerCase(Locale.US).contains("apk")) {
                    pilihan = a;
                    break;
                }
            if (pilihan == null)
                for (Artefak a : daftar)
                    if (!a.kedaluwarsa) { pilihan = a; break; }
            if (pilihan == null || pilihan.urlUnduh.isEmpty()) {
                toastPanjang("Tidak ada APK yang bisa diunduh.");
                return;
            }
            final Artefak artefak = pilihan;
            Ui.toast(this, "Mengunduh " + artefak.nama + "...");
            latar(() -> unduhArtefakApk(artefak), berkas -> {
                if (berkas == null) {
                    toastPanjang("Gagal mengunduh APK.");
                    return;
                }
                String[] aksi = {"Instal APK", "Bagikan APK", "Periksa Isi APK",
                        "Verifikasi Sidik APK", "Tutup"};
                new AlertDialog.Builder(this).setTitle("APK Berhasil Diunduh!")
                        .setMessage("Lokasi: " + berkas.getAbsolutePath())
                        .setItems(aksi, (d, w) -> {
                            if (w == 0) pasangApk(berkas);
                            else if (w == 1) bagikanApk(berkas);
                            else if (w == 2) periksaIsiApk(berkas);
                            else if (w == 3) verifikasiSidikApk(berkas);
                        }).show();
            });
        });
    }

    File unduhArtefakApk(Artefak artefak) {
        try {
            File zipSementara = new File(getCacheDir(),
                    "artefak_" + System.currentTimeMillis() + ".zip");
            GitHubApi.unduhKeBerkas(this, artefak.urlUnduh, zipSementara);
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "PLA_APK");
            dir.mkdirs();
            try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipSementara))) {
                ZipEntry entri;
                while ((entri = zis.getNextEntry()) != null) {
                    if (!entri.isDirectory() && entri.getName().endsWith(".apk")) {
                        File tujuan = new File(dir, artefak.nama + "_"
                                + System.currentTimeMillis() + ".apk");
                        try (FileOutputStream out = new FileOutputStream(tujuan)) {
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = zis.read(buf)) > 0) out.write(buf, 0, n);
                        }
                        zipSementara.delete();
                        return tujuan;
                    }
                }
            }
            zipSementara.delete();
            return null;
        } catch (Exception e) { return null; }
    }

    void pasangApk(File berkas) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Ui.uriBerkas(this, berkas),
                    "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toastPanjang("Izinkan instal dari sumber tidak dikenal di Pengaturan.");
        }
    }

    void bagikanApk(File berkas) {
        try {
            Intent kirim = new Intent(Intent.ACTION_SEND);
            kirim.setType("application/vnd.android.package-archive");
            kirim.putExtra(Intent.EXTRA_STREAM, Ui.uriBerkas(this, berkas));
            kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(kirim, "Bagikan APK"));
            Ui.nadaSelesai(this, Ui.NADA_KIRIM_APK);
        } catch (Exception e) {
            toastPanjang("Gagal membagikan: " + e.getMessage());
        }
    }

    void periksaIsiApk(File berkas) {
        latar(() -> {
            try (ZipFile zip = new ZipFile(berkas)) {
                List<String> nama = new ArrayList<>();
                List<? extends ZipEntry> entri = Collections.list(zip.entries());
                for (ZipEntry e : entri) nama.add(e.getName());
                int dex = 0, res = 0;
                Set<String> pustaka = new LinkedHashSet<>();
                long dexKb = 0, libKb = 0, resKb = 0, asetKb = 0;
                for (ZipEntry e : entri) {
                    String n = e.getName();
                    if (n.startsWith("classes") && n.endsWith(".dex")) {
                        dex++;
                        dexKb += e.getSize() / 1024;
                    }
                    if (n.startsWith("lib/")) {
                        String[] bagian = n.split("/");
                        if (bagian.length > 1) pustaka.add(bagian[1]);
                        libKb += e.getSize() / 1024;
                    }
                    if (n.startsWith("res/")) {
                        res++;
                        resKb += e.getSize() / 1024;
                    }
                    if (n.startsWith("assets/")) asetKb += e.getSize() / 1024;
                }
                long totalKb = berkas.length() / 1024;
                long lainKb = Math.max(0, totalKb - dexKb - libKb - resKb - asetKb);
                return "Isi APK " + berkas.getName() + ":\n\n• Total berkas: " + nama.size()
                        + "\n• Berkas kode (dex): " + dex
                        + "\n• Pustaka native: "
                        + (pustaka.isEmpty() ? "tidak ada" : gabung(pustaka, ", "))
                        + "\n• Berkas tampilan (res): " + res
                        + "\n• AndroidManifest.xml: "
                        + (nama.contains("AndroidManifest.xml") ? "ada" : "tidak ada")
                        + "\n\nPETA UKURAN (total " + totalKb + " KB):"
                        + "\n• Kode (dex): " + dexKb + " KB"
                        + "\n• Pustaka native: " + libKb + " KB"
                        + "\n• Tampilan (res): " + resKb + " KB"
                        + "\n• Aset: " + asetKb + " KB"
                        + "\n• Lainnya: " + lainKb + " KB";
            } catch (Exception e) {
                return "Gagal memeriksa APK: " + e.getMessage();
            }
        }, teks -> dialogTeks("Isi APK", teks));
    }

    void verifikasiSidikApk(File berkas) {
        latar(() -> {
            try {
                java.security.MessageDigest md =
                        java.security.MessageDigest.getInstance("SHA-256");
                try (InputStream in = new FileInputStream(berkas)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
                }
                StringBuilder sha = new StringBuilder();
                for (byte b : md.digest())
                    sha.append(String.format(Locale.US, "%02x", b));
                List<String> sertifikat = new ArrayList<>();
                try (ZipFile zip = new ZipFile(berkas)) {
                    for (ZipEntry e : Collections.list(zip.entries())) {
                        String n = e.getName();
                        if (n.startsWith("META-INF/") && (n.endsWith(".RSA")
                                || n.endsWith(".DSA") || n.endsWith(".EC")))
                            sertifikat.add(n);
                    }
                }
                return "Sidik berkas APK (SHA-256):\n" + sha
                        + "\n\nSertifikat tanda tangan di dalam APK: "
                        + (sertifikat.isEmpty()
                                ? "TIDAK ditemukan (APK belum ditandatangani skema v1)"
                                : gabung(sertifikat, ", "))
                        + "\n\nCatatan: sidik ini adalah sidik BERKAS. Bila dua APK punya sidik berkas sama, isinya persis sama. Tanda tangan yang konsisten antar versi membuat pembaruan bisa dipasang di atas versi lama.";
            } catch (Exception e) {
                return "Gagal memverifikasi: " + e.getMessage();
            }
        }, teks -> dialogTeks("Verifikasi Sidik APK", teks));
    }
}
