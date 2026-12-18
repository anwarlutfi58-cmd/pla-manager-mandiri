package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;


import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Bagian Alat Profesional detail repo (menu 37): laporan, kesiapan rilis,
 * versi otomatis, optimasi, arsip, draf, audit, cari teks, statistik. */
abstract class RepoDetailAlatProfesional extends RepoDetailWorkflow {
    // ---------- menu 37: Alat Profesional ----------
    void dialogAlatProfesional() {
        String[] pilihan = {
                "Ekspor Laporan Build (simpan teks)",
                "Kirim Status Build Terakhir",
                "Pemeriksa Kesiapan Rilis",
                "Nomor Versi Otomatis (naikkan versi)",
                "Optimasi Ukuran Otomatis (minify + shrink)",
                "Arsip Hasil Build Berlabel",
                "Mode Draf Luring (simpan otomatis & pulihkan)",
                "Audit Keamanan Proyek",
                "Cari Teks di Seluruh Proyek",
                "Statistik Proyek",
                "Pengingat Jadwal Rilis",
                "Salin Pengaturan Proyek ke Repo Lain",
                "Sunting Kode Langsung (pilih berkas)"};
        new AlertDialog.Builder(this).setTitle("Alat Profesional")
                .setItems(pilihan, (d, w) -> {
                    if (w == 0) eksporLaporan();
                    else if (w == 1) kirimStatusBuild();
                    else if (w == 2) periksaKesiapanRilis();
                    else if (w == 3) naikkanVersiOtomatis();
                    else if (w == 4) optimasiUkuran();
                    else if (w == 5) arsipBerlabel();
                    else if (w == 6) drafLuring();
                    else if (w == 7) auditKeamanan();
                    else if (w == 8) cariTeksProyek();
                    else if (w == 9) statistikProyek();
                    else if (w == 10) pengingatRilis();
                    else if (w == 11) salinPengaturan();
                    else pilihBerkasSunting();
                }).show();
    }

    void eksporLaporan() {
        Ui.toast(this, "Menyusun laporan...");
        latar(() -> {
            List<Run> runs = daftarRun();
            if (runs == null) runs = new ArrayList<>();
            List<Rilis> rilis = daftarRilisRinci();
            if (rilis == null) rilis = new ArrayList<>();
            List<Artefak> artefak = daftarArtefak();
            if (artefak == null) artefak = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            sb.append("LAPORAN BUILD PLA MANAJER\nRepo: ").append(repoOwner).append("/")
                    .append(repoName).append("\nDibuat: ")
                    .append(new SimpleDateFormat("dd MMM yyyy HH:mm", new Locale("id"))
                            .format(new Date())).append("\n\n");
            sb.append("RIWAYAT BUILD (").append(runs.size()).append("):\n");
            for (Run r : runs)
                sb.append("• ").append(r.dibuat).append(" — ").append(r.nama)
                        .append(": ").append(r.hasil.isEmpty() ? r.status : r.hasil)
                        .append("\n");
            sb.append("\nRILIS (").append(rilis.size()).append("):\n");
            for (Rilis r : rilis)
                sb.append("• ").append(r.tag).append(" — ").append(r.nama).append("\n");
            sb.append("\nARTEFAK (").append(artefak.size()).append("):\n");
            for (Artefak a : artefak)
                sb.append("• ").append(a.nama).append(" (").append(a.ukuran / 1024)
                        .append(" KB)").append(a.kedaluwarsa ? " [kadaluwarsa]" : "")
                        .append("\n");
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "PLA_Laporan");
            dir.mkdirs();
            File f = new File(dir, "laporan_build_" + repoName + "_"
                    + System.currentTimeMillis() + ".txt");
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {}
            return new String[]{f.getAbsolutePath(), sb.toString()};
        }, hasil -> new AlertDialog.Builder(this).setTitle("Laporan Build Diekspor")
                .setMessage("Tersimpan di: " + hasil[0])
                .setPositiveButton("Bagikan", (d, w) -> {
                    Intent kirim = new Intent(Intent.ACTION_SEND);
                    kirim.setType("text/plain");
                    kirim.putExtra(Intent.EXTRA_TEXT, hasil[1]);
                    startActivity(Intent.createChooser(kirim, "Kirim Laporan Build"));
                })
                .setNegativeButton("Tutup", null).show());
    }

    void kirimStatusBuild() {
        latar(() -> runTerbaru(repoOwner, repoName), keadaan -> {
            String teks = keadaan == null
                    ? "Belum ada build untuk " + repoOwner + "/" + repoName + "."
                    : "Status build terakhir " + repoOwner + "/" + repoName + ": "
                            + keadaan.status
                            + (keadaan.hasil.isEmpty() ? "" : " (" + keadaan.hasil + ")")
                            + ", cabang " + keadaan.cabang
                            + ", mulai " + keadaan.dibuat + ".";
            Intent kirim = new Intent(Intent.ACTION_SEND);
            kirim.setType("text/plain");
            kirim.putExtra(Intent.EXTRA_TEXT, teks);
            startActivity(Intent.createChooser(kirim, "Kirim Status Build"));
        });
    }

    void periksaKesiapanRilis() {
        Ui.toast(this, "Memeriksa kesiapan rilis...");
        latar(() -> {
            List<Run> runs = daftarRun();
            List<Artefak> artefak = daftarArtefak();
            boolean manifest = isiBerkasBase64(
                    "app/src/main/AndroidManifest.xml") != null;
            boolean gradle = bacaGradle() != null;
            boolean ikon = false;
            List<BerkasRepo> isiRes = daftarIsiRepo("app/src/main/res");
            if (isiRes != null)
                for (BerkasRepo f : isiRes)
                    if (f.nama.startsWith("mipmap")) ikon = true;
            boolean terakhirOk = runs != null && !runs.isEmpty()
                    && "success".equals(runs.get(0).hasil);
            java.util.function.Function<Boolean, String> tanda =
                    ok -> ok ? "✓" : "✗";
            return "Pemeriksa Kesiapan Rilis — " + repoName + "\n\n"
                    + tanda.apply(runs != null && !runs.isEmpty())
                    + " Ada riwayat build\n"
                    + tanda.apply(terakhirOk) + " Build terakhir berhasil\n"
                    + tanda.apply(artefak != null && !artefak.isEmpty())
                    + " Ada artefak hasil build\n"
                    + tanda.apply(manifest) + " AndroidManifest.xml ada\n"
                    + tanda.apply(gradle) + " build.gradle ada\n"
                    + tanda.apply(ikon) + " Folder ikon (mipmap) ada\n\n"
                    + (terakhirOk && artefak != null && !artefak.isEmpty() && manifest
                            ? "Kesimpulan: SIAP RILIS."
                            : "Kesimpulan: belum sepenuhnya siap — perbaiki tanda ✗ dulu.");
        }, teks -> dialogTeks("Kesiapan Rilis", teks));
    }

    void naikkanVersiOtomatis() {
        Ui.toast(this, "Memuat build.gradle...");
        latar(this::bacaGradle, hasil -> {
            if (hasil == null) {
                toastPanjang("build.gradle tidak ditemukan.");
                return;
            }
            String path = hasil[0];
            String teks = hasil[1];
            int kode = 1;
            try {
                kode = Integer.parseInt(cariPola(teks, "versionCode\\s*=?\\s*(\\d+)", "1"));
            } catch (Exception ignored) {}
            String nama = cariPola(teks, "versionName\\s*=?\\s*\"([^\"]+)\"", "1.0");
            String[] bagian = nama.split("\\.");
            int terakhir = 0;
            try { terakhir = Integer.parseInt(bagian[bagian.length - 1]); }
            catch (Exception ignored) {}
            bagian[bagian.length - 1] = String.valueOf(terakhir + 1);
            String namaBaru = gabung(java.util.Arrays.asList(bagian), ".");
            final int kodeLama = kode;
            new AlertDialog.Builder(this).setTitle("Nomor Versi Otomatis")
                    .setMessage("Versi sekarang: " + nama + " (kode " + kodeLama
                            + ")\nVersi baru: " + namaBaru + " (kode " + (kodeLama + 1)
                            + ")\n\nNaikkan otomatis?")
                    .setPositiveButton("Naikkan", (d, w) -> {
                        String baru = teks.replaceAll("(versionCode\\s*=?\\s*)\\d+",
                                "$1" + (kodeLama + 1));
                        baru = baru.replaceAll("(versionName\\s*=?\\s*\")[^\"]*(\")",
                                "$1" + namaBaru + "$2");
                        final String isiBaru = baru;
                        latar(() -> GitHubApi.upsertBerkas(this, repoOwner, repoName, path,
                                GitHubApi.base64(isiBaru.getBytes(StandardCharsets.UTF_8)),
                                "Naikkan versi otomatis ke " + namaBaru
                                        + " (" + (kodeLama + 1) + ")"),
                                ok -> toastPanjang(Boolean.TRUE.equals(ok)
                                        ? "Versi dinaikkan ke " + namaBaru
                                                + " (kode " + (kodeLama + 1) + ")."
                                        : "Gagal menaikkan versi."));
                    })
                    .setNegativeButton("Batal", null).show();
        });
    }

    void optimasiUkuran() {
        new AlertDialog.Builder(this).setTitle("Optimasi Ukuran Otomatis")
                .setMessage("Mengaktifkan minifyEnabled + shrinkResources pada build rilis di build.gradle proyek ini (kode & sumber daya tak terpakai dibuang saat build, APK lebih kecil). Bisa dibatalkan dengan mengubah kembali ke false.")
                .setPositiveButton("Aktifkan", (d, w) -> latar(() -> {
                    String[] hasil = bacaGradle();
                    if (hasil == null) return null;
                    String baru = hasil[1]
                            .replace("minifyEnabled false", "minifyEnabled true")
                            .replace("isMinifyEnabled = false", "isMinifyEnabled = true")
                            .replace("shrinkResources false", "shrinkResources true")
                            .replace("isShrinkResources = false", "isShrinkResources = true");
                    boolean ok = GitHubApi.upsertBerkas(this, repoOwner, repoName,
                            hasil[0],
                            GitHubApi.base64(baru.getBytes(StandardCharsets.UTF_8)),
                            "Optimasi ukuran otomatis dari PLA Manajer");
                    return ok ? hasil[0] : "";
                }, path -> {
                    if (path == null) toastPanjang("build.gradle tidak ditemukan.");
                    else toastPanjang(path.isEmpty() ? "Gagal mengaktifkan optimasi."
                            : "Optimasi ukuran diaktifkan di " + path + ".");
                }))
                .setNegativeButton("Batal", null).show();
    }

    void arsipBerlabel() {
        EditText kolom = kolomDialog(null, "Label arsip (mis. v1.2 stabil)");
        kolom.setContentDescription("Label arsip build");
        new AlertDialog.Builder(this).setTitle("Arsip Hasil Build Berlabel")
                .setView(kolom)
                .setPositiveButton("Unduh & Arsipkan", (d, w) -> {
                    String label = kolom.getText().toString().trim()
                            .replaceAll("[^A-Za-z0-9._-]", "_");
                    if (label.isEmpty()) label = "tanpa_label";
                    final String labelAkhir = label;
                    toastPanjang("Mengunduh artefak terbaru...");
                    latar(() -> {
                        List<Artefak> daftar = daftarArtefak();
                        Artefak pilihan = null;
                        if (daftar != null)
                            for (Artefak a : daftar)
                                if (!a.kedaluwarsa) { pilihan = a; break; }
                        if (pilihan == null || pilihan.urlUnduh.isEmpty())
                            return "Tidak ada artefak untuk diarsipkan.";
                        File apk = unduhArtefakApk(pilihan);
                        if (apk == null) return "Gagal mengunduh artefak.";
                        File dir = new File(Environment.getExternalStoragePublicDirectory(
                                Environment.DIRECTORY_DOWNLOADS), "PLA_Arsip");
                        dir.mkdirs();
                        File tujuan = new File(dir, repoName + "_" + labelAkhir + ".apk");
                        try (InputStream in = new FileInputStream(apk);
                             FileOutputStream out = new FileOutputStream(tujuan)) {
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        } catch (Exception e) {
                            return "Gagal mengunduh artefak.";
                        }
                        return "Arsip tersimpan: " + tujuan.getAbsolutePath();
                    }, pesan -> toastPanjang(pesan));
                })
                .setNegativeButton("Batal", null).show();
    }

    void drafLuring() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("offline_draft", MODE_PRIVATE);
        String kunci = "draft_" + repoOwner + "_" + repoName;
        EditText kolom = new EditText(this);
        kolom.setText(prefs.getString(kunci, ""));
        kolom.setHint("Draf luring: catatan rilis / rencana versi. Tersimpan OTOMATIS di HP ini saat mengetik, tanpa internet.");
        kolom.setContentDescription("Draf luring proyek");
        kolom.setMinLines(5);
        WarnaAksen.terapkan(this, kolom);
        kolom.addTextChangedListener(new TextWatcher() {
            public void afterTextChanged(Editable s) {
                prefs.edit().putString(kunci, s == null ? "" : s.toString()).apply();
            }
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
        });
        new AlertDialog.Builder(this).setTitle("Mode Draf Luring — " + repoName)
                .setMessage("Draf tersimpan otomatis di perangkat dan dipulihkan saat dibuka lagi, walau tanpa internet.")
                .setView(kolom)
                .setPositiveButton("Terapkan ke Catatan Rilis", (d, w) -> {
                    pendingCatatan = kolom.getText().toString();
                    toastPanjang("Draf dimuat sebagai catatan rilis. Buka menu 12 untuk membuat rilisnya.");
                })
                .setNegativeButton("Tutup", null).show();
    }

    void auditKeamanan() {
        Ui.toast(this, "Mengaudit keamanan proyek...");
        latar(() -> {
            String info = GitHubApi.infoRepo(this, repoOwner, repoName);
            String secrets = GitHubApi.teksSecrets(this, repoOwner, repoName);
            int jumlahSecret = 0;
            for (String baris : secrets.split("\n"))
                if (baris.startsWith("•") && !baris.contains("belum ada")) jumlahSecret++;
            List<String> izin = new ArrayList<>();
            String b64 = isiBerkasBase64("app/src/main/AndroidManifest.xml");
            if (b64 != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("android.permission.[A-Z_]+")
                        .matcher(teksDariBase64(b64));
                while (m.find())
                    if (!izin.contains(m.group())) izin.add(m.group());
            }
            List<String> sensitif = new ArrayList<>();
            for (String p : izin)
                if (p.contains("LOCATION") || p.contains("CAMERA") || p.contains("RECORD")
                        || p.contains("SMS") || p.contains("CONTACTS"))
                    sensitif.add(p);
            StringBuilder daftarIzin = new StringBuilder();
            for (String p : izin) {
                if (daftarIzin.length() > 0) daftarIzin.append("\n");
                daftarIzin.append("• ").append(p);
            }
            return "AUDIT KEAMANAN — " + repoName + "\n\n" + info
                    + "\n\nRahasia (secrets) terdaftar: " + jumlahSecret
                    + " nama (nilai tidak pernah terbaca)."
                    + "\n\nIzin di manifest (" + izin.size() + "):\n" + daftarIzin
                    + "\n\nIzin sensitif yang perlu alasan jelas: "
                    + (sensitif.isEmpty() ? "tidak ada" : gabung(sensitif, ", "))
                    + "\n\nSaran: simpan token hanya di Secrets GitHub, aktifkan rilis bertahap (menu 12 saluran Draf/Uji Coba) untuk proyek penting.";
        }, teks -> dialogTeks("Audit Keamanan Proyek", teks));
    }

    void cariTeksProyek() {
        EditText kolom = kolomDialog(null, "Teks yang dicari di seluruh proyek");
        kolom.setContentDescription("Teks pencarian proyek");
        new AlertDialog.Builder(this).setTitle("Cari Teks di Seluruh Proyek")
                .setView(kolom)
                .setPositiveButton("Cari", (d, w) -> {
                    String q = kolom.getText().toString().trim();
                    if (q.isEmpty()) return;
                    Ui.toast(this, "Mencari \"" + q + "\"...");
                    latar(() -> {
                        try {
                            GitHubApi.Hasil h = GitHubApi.get(this,
                                    "/search/code?q=" + GitHubApi.kueri(
                                            q + " repo:" + repoOwner + "/" + repoName)
                                            + "&per_page=30");
                            if (!h.ok()) return null;
                            List<String> hasil = new ArrayList<>();
                            for (String o : GitHubApi.objekArray(
                                    GitHubApi.ambilMentah(h.isi, "items")))
                                hasil.add(GitHubApi.ambilString(o, "path"));
                            return hasil;
                        } catch (Exception e) { return null; }
                    }, hasil -> {
                        if (hasil == null || hasil.isEmpty()) {
                            toastPanjang("Tidak ditemukan (atau pencarian kode belum terindeks GitHub).");
                            return;
                        }
                        new AlertDialog.Builder(this)
                                .setTitle("Ditemukan di " + hasil.size() + " berkas")
                                .setItems(hasil.toArray(new String[0]),
                                        (d2, w2) -> tampilEditorKode(hasil.get(w2)))
                                .setNegativeButton("Tutup", null).show();
                    });
                })
                .setNegativeButton("Batal", null).show();
    }

    void statistikProyek() {
        Ui.toast(this, "Menghitung statistik...");
        latar(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                GitHubApi.Hasil bahasa = GitHubApi.get(this, jalurRepo() + "/languages");
                if (bahasa.ok()) {
                    java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("\"([^\"]+)\"\\s*:\\s*(\\d+)").matcher(bahasa.isi);
                    List<String[]> daftar = new ArrayList<>();
                    long total = 0;
                    while (m.find()) {
                        long nilai = Long.parseLong(m.group(2));
                        daftar.add(new String[]{m.group(1), String.valueOf(nilai)});
                        total += nilai;
                    }
                    if (total < 1) total = 1;
                    sb.append("Bahasa:\n");
                    for (String[] x : daftar)
                        sb.append("• ").append(x[0]).append(": ")
                                .append(Long.parseLong(x[1]) * 100 / total).append("%\n");
                }
                GitHubApi.Hasil pohon = GitHubApi.get(this,
                        jalurRepo() + "/git/trees/HEAD?recursive=1");
                if (pohon.ok()) {
                    int berkas = 0, folder = 0;
                    for (String o : GitHubApi.objekArray(
                            GitHubApi.ambilMentah(pohon.isi, "tree"))) {
                        if ("blob".equals(GitHubApi.ambilString(o, "type"))) berkas++;
                        else folder++;
                    }
                    sb.append("\nBerkas: ").append(berkas)
                            .append(", Folder: ").append(folder).append("\n");
                }
                int commit = 0;
                try {
                    GitHubApi.Hasil h = GitHubApi.get(this,
                            jalurRepo() + "/commits?per_page=30");
                    if (h.ok()) commit = GitHubApi.objekArray(h.isi).size();
                } catch (Exception ignored) {}
                sb.append("Commit (maks 100 terakhir): ").append(commit).append("\n");
                List<Rilis> rilis = daftarRilisRinci();
                sb.append("Rilis: ").append(rilis == null ? 0 : rilis.size()).append("\n");
                List<Artefak> artefak = daftarArtefak();
                sb.append("Artefak build tersimpan: ")
                        .append(artefak == null ? 0 : artefak.size()).append("\n");
            } catch (Exception e) {
                sb.append("Error: ").append(e.getMessage());
            }
            return sb.toString();
        }, teks -> dialogTeks("Statistik Proyek — " + repoName, teks));
    }
}
