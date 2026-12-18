package com.pla.manajermandiri;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;


import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Bagian lanjutan detail repo (menu 25-34): fork, pratinjau, pulihkan ZIP,
 * antrean, paket/versi, ikon, izin aplikasi, cabang, tanda tangan, jadwal. */
abstract class RepoDetailLanjutan extends RepoDetailKelola {
    // ---------- menu 25-34 ----------
    void dialogFork() {
        new AlertDialog.Builder(this).setTitle("Duplikat Repositori")
                .setMessage("Buat salinan (fork) repo " + repoName + " ke akunmu sendiri?")
                .setPositiveButton("Duplikat", (d, w) -> latar(() -> {
                    try {
                        int kode = GitHubApi.post(this, jalurRepo() + "/forks", "{}").kode;
                        return kode == 202 || kode == 200;
                    } catch (Exception e) { return false; }
                }, ok -> toastPanjang(Boolean.TRUE.equals(ok)
                        ? "Fork dibuat. Tunggu beberapa saat lalu cek daftar repo."
                        : "Gagal membuat fork.")))
                .setNegativeButton("Batal", null).show();
    }

    void tampilPratinjau() {
        Ui.toast(this, "Memuat pratinjau...");
        latar(() -> {
            String b64 = isiBerkasBase64("app/src/main/res/values/strings.xml");
            String namaAplikasi = "(app_name tidak ditemukan di strings.xml)";
            if (b64 != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("<string name=\"app_name\">([^<]+)</string>")
                        .matcher(teksDariBase64(b64));
                if (m.find()) namaAplikasi = m.group(1);
            }
            List<String> ikon = new ArrayList<>();
            List<BerkasRepo> isiRes = daftarIsiRepo("app/src/main/res");
            if (isiRes != null)
                for (BerkasRepo f : isiRes)
                    if (f.nama.startsWith("mipmap")) ikon.add(f.nama);
            return "Nama aplikasi: " + namaAplikasi
                    + "\nRepo: " + repoOwner + "/" + repoName
                    + "\n\nFolder ikon: "
                    + (ikon.isEmpty() ? "tidak ditemukan" : gabung(ikon, ", "))
                    + "\n\nIkon yang dipakai bernama ic_launcher di folder mipmap. Ganti lewat menu 30 (Unggah & Potong Ikon).";
        }, teks -> dialogTeks("Pratinjau Aplikasi", teks));
    }

    void pulihkanDariZip(Uri uri) {
        toastPanjang("Memulihkan proyek dari ZIP... ini bisa lama.");
        latar(() -> {
            int ok = 0, gagal = 0;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 ZipInputStream zis = new ZipInputStream(in)) {
                ZipEntry entri;
                while ((entri = zis.getNextEntry()) != null) {
                    if (!entri.isDirectory()) {
                        String mentah = entri.getName();
                        String[] bagian = mentah.split("/");
                        String path = mentah;
                        if (bagian.length > 1 && bagian[0].contains("-")) {
                            StringBuilder sb = new StringBuilder();
                            for (int i = 1; i < bagian.length; i++) {
                                if (i > 1) sb.append('/');
                                sb.append(bagian[i]);
                            }
                            path = sb.toString();
                        }
                        if (!path.isEmpty() && !path.startsWith(".git")) {
                            ByteArrayOutputStream out = new ByteArrayOutputStream();
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = zis.read(buf)) > 0) out.write(buf, 0, n);
                            boolean berhasil = GitHubApi.upsertBerkas(this, repoOwner,
                                    repoName, path, GitHubApi.base64(out.toByteArray()),
                                    "Pulihkan proyek dari cadangan ZIP");
                            if (berhasil) ok++; else gagal++;
                        }
                    }
                    zis.closeEntry();
                }
            } catch (Exception ignored) {}
            return new int[]{ok, gagal};
        }, hasil -> toastPanjang("Pemulihan selesai: " + hasil[0]
                + " berkas terunggah, " + hasil[1] + " gagal."));
    }

    void tampilAntrean() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("build_queue", MODE_PRIVATE);
        Set<String> set = prefs.getStringSet("queue", new HashSet<>());
        if (set == null || set.isEmpty()) {
            dialogTeks("Antrean Pembuatan",
                    "Antrean kosong. Bangun APK dari menu 4 untuk menambahkan.");
            return;
        }
        Ui.toast(this, "Memeriksa antrean...");
        List<String> daftar = new ArrayList<>(set);
        latar(() -> {
            StringBuilder sb = new StringBuilder();
            for (String butir : daftar) {
                String[] bagian = butir.split("/");
                if (bagian.length == 2) {
                    Run keadaan = runTerbaru(bagian[0], bagian[1]);
                    sb.append("• ").append(butir).append(": ")
                            .append(keadaan != null ? keadaan.status : "tidak diketahui");
                    if (keadaan != null && !keadaan.hasil.isEmpty())
                        sb.append(" (").append(keadaan.hasil).append(")");
                    sb.append("\n");
                }
            }
            return sb.toString();
        }, teks -> new AlertDialog.Builder(this).setTitle("Antrean Pembuatan")
                .setMessage(teks)
                .setPositiveButton("Tutup", null)
                .setNeutralButton("Bersihkan Antrean",
                        (d, w) -> prefs.edit().remove("queue").apply())
                .show());
    }

    /** Baca app/build.gradle lalu .kts; kembalikan {path, teks} atau null. */
    String[] bacaGradle() {
        String b64 = isiBerkasBase64("app/build.gradle");
        if (b64 != null) return new String[]{"app/build.gradle", teksDariBase64(b64)};
        b64 = isiBerkasBase64("app/build.gradle.kts");
        if (b64 != null) return new String[]{"app/build.gradle.kts", teksDariBase64(b64)};
        return null;
    }

    String cariPola(String teks, String pola, String bawaan) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(pola).matcher(teks);
        return m.find() ? m.group(1) : bawaan;
    }

    void dialogPaketVersi() {
        Ui.toast(this, "Memuat build.gradle...");
        latar(this::bacaGradle, hasil -> {
            if (hasil == null) {
                toastPanjang("app/build.gradle tidak ditemukan.");
                return;
            }
            String path = hasil[0];
            String teks = hasil[1];
            String idPaket = cariPola(teks, "applicationId\\s*=?\\s*\"([^\"]+)\"", "");
            String kodeVersi = cariPola(teks, "versionCode\\s*=?\\s*(\\d+)", "1");
            String namaVersi = cariPola(teks, "versionName\\s*=?\\s*\"([^\"]+)\"", "1.0");
            LinearLayout wadah = wadahDialog();
            EditText kolomId = new EditText(this);
            kolomId.setText(idPaket);
            kolomId.setHint("Nama paket (applicationId)");
            kolomId.setContentDescription("Nama paket aplikasi");
            WarnaAksen.terapkan(this, kolomId);
            wadah.addView(kolomId, penuh());
            EditText kolomKode = new EditText(this);
            kolomKode.setText(kodeVersi);
            kolomKode.setHint("Kode versi (angka)");
            kolomKode.setInputType(InputType.TYPE_CLASS_NUMBER);
            kolomKode.setContentDescription("Kode versi");
            WarnaAksen.terapkan(this, kolomKode);
            wadah.addView(kolomKode, penuh());
            EditText kolomNama = new EditText(this);
            kolomNama.setText(namaVersi);
            kolomNama.setHint("Nama versi (mis. 1.1)");
            kolomNama.setContentDescription("Nama versi");
            WarnaAksen.terapkan(this, kolomNama);
            wadah.addView(kolomNama, penuh());
            new AlertDialog.Builder(this).setTitle("Nama Paket & Versi").setView(wadah)
                    .setPositiveButton("Simpan", (d, w) -> {
                        String baru = teks;
                        if (!idPaket.isEmpty())
                            baru = baru.replace(idPaket, kolomId.getText().toString().trim());
                        baru = baru.replaceAll("(versionCode\\s*=?\\s*)\\d+",
                                "$1" + kolomKode.getText().toString().trim());
                        baru = baru.replaceAll("(versionName\\s*=?\\s*\")[^\"]*(\")",
                                "$1" + kolomNama.getText().toString().trim() + "$2");
                        final String isiBaru = baru;
                        latar(() -> GitHubApi.upsertBerkas(this, repoOwner, repoName, path,
                                GitHubApi.base64(isiBaru.getBytes(StandardCharsets.UTF_8)),
                                "Atur nama paket & versi dari PLA Manajer"),
                                ok -> toastPanjang(Boolean.TRUE.equals(ok)
                                        ? "Nama paket & versi disimpan."
                                        : "Gagal menyimpan."));
                    })
                    .setNegativeButton("Batal", null).show();
        });
    }

    void unggahIkon(Uri uri) {
        Ui.toast(this, "Memproses ikon (potong persegi)...");
        latar(() -> {
            try {
                Bitmap bmp;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    bmp = BitmapFactory.decodeStream(in);
                }
                if (bmp == null) throw new Exception("gambar tidak terbaca");
                int sisi = Math.min(bmp.getWidth(), bmp.getHeight());
                Bitmap potong = Bitmap.createBitmap(bmp,
                        (bmp.getWidth() - sisi) / 2, (bmp.getHeight() - sisi) / 2,
                        sisi, sisi);
                Bitmap skala = Bitmap.createScaledBitmap(potong, 512, 512, true);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                skala.compress(Bitmap.CompressFormat.PNG, 100, out);
                String b64 = GitHubApi.base64(out.toByteArray());
                boolean ok1 = GitHubApi.upsertBerkas(this, repoOwner, repoName,
                        "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png", b64,
                        "Ganti ikon aplikasi dari PLA Manajer");
                boolean ok2 = GitHubApi.upsertBerkas(this, repoOwner, repoName,
                        "app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png", b64,
                        "Ganti ikon bulat aplikasi dari PLA Manajer");
                return (ok1 || ok2) ? "Ikon terunggah (terpotong persegi 512x512)."
                        : "Gagal mengunggah ikon.";
            } catch (Exception e) {
                return "Gagal: " + e.getMessage();
            }
        }, pesan -> toastPanjang(pesan));
    }

    void dialogIzinAplikasi() {
        Ui.toast(this, "Memuat AndroidManifest...");
        latar(() -> isiBerkasBase64("app/src/main/AndroidManifest.xml"), b64 -> {
            if (b64 == null) {
                toastPanjang("AndroidManifest.xml tidak ditemukan.");
                return;
            }
            String teks = teksDariBase64(b64);
            String[][] semua = {
                    {"android.permission.INTERNET", "Internet"},
                    {"android.permission.ACCESS_NETWORK_STATE", "Status jaringan"},
                    {"android.permission.CAMERA", "Kamera"},
                    {"android.permission.RECORD_AUDIO", "Rekam suara (mikrofon)"},
                    {"android.permission.READ_EXTERNAL_STORAGE", "Baca penyimpanan"},
                    {"android.permission.WRITE_EXTERNAL_STORAGE", "Tulis penyimpanan"},
                    {"android.permission.ACCESS_FINE_LOCATION", "Lokasi presisi"},
                    {"android.permission.VIBRATE", "Getar"},
                    {"android.permission.WAKE_LOCK", "Cegah layar tidur"},
                    {"android.permission.FOREGROUND_SERVICE", "Layanan latar depan"},
                    {"android.permission.POST_NOTIFICATIONS", "Notifikasi"}};
            String[] label = new String[semua.length];
            boolean[] centang = new boolean[semua.length];
            for (int i = 0; i < semua.length; i++) {
                label[i] = semua[i][1];
                centang[i] = teks.contains(semua[i][0]);
            }
            new AlertDialog.Builder(this).setTitle("Atur Izin Aplikasi")
                    .setMultiChoiceItems(label, centang,
                            (d, w, dipilih) -> centang[w] = dipilih)
                    .setPositiveButton("Simpan", (d, w) -> {
                        String baru = teks;
                        for (String[] izin : semua)
                            baru = baru.replaceAll(
                                    "\\s*<uses-permission[^>]*"
                                            + java.util.regex.Pattern.quote(izin[0])
                                            + "[^>]*/>", "");
                        StringBuilder sisip = new StringBuilder();
                        for (int i = 0; i < semua.length; i++)
                            if (centang[i]) {
                                if (sisip.length() > 0) sisip.append("\n    ");
                                sisip.append("<uses-permission android:name=\"")
                                        .append(semua[i][0]).append("\" />");
                            }
                        if (sisip.length() > 0)
                            baru = baru.replace("<application",
                                    "    " + sisip + "\n    <application");
                        final String isiBaru = baru;
                        latar(() -> GitHubApi.upsertBerkas(this, repoOwner, repoName,
                                "app/src/main/AndroidManifest.xml",
                                GitHubApi.base64(isiBaru.getBytes(StandardCharsets.UTF_8)),
                                "Atur izin aplikasi dari PLA Manajer"),
                                ok -> toastPanjang(Boolean.TRUE.equals(ok)
                                        ? "Izin aplikasi disimpan."
                                        : "Gagal menyimpan izin."));
                    })
                    .setNegativeButton("Batal", null).show();
        });
    }

    void tampilCabang() {
        Ui.toast(this, "Memuat cabang...");
        latar(() -> {
            try {
                GitHubApi.Hasil h = GitHubApi.get(this,
                        jalurRepo() + "/branches?per_page=100");
                if (!h.ok()) return null;
                List<String> daftar = new ArrayList<>();
                for (String o : GitHubApi.objekArray(h.isi))
                    daftar.add(GitHubApi.ambilString(o, "name"));
                return daftar;
            } catch (Exception e) { return null; }
        }, daftar -> {
            String pesan;
            if (daftar == null || daftar.isEmpty()) {
                pesan = "Tidak ada data cabang.";
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < daftar.size(); i++) {
                    if (i > 0) sb.append("\n");
                    sb.append(i + 1).append(". ").append(daftar.get(i));
                }
                pesan = sb.toString();
            }
            dialogTeks("Daftar Cabang (Branch)", pesan);
        });
    }

    void tampilStatusTandaTangan() {
        Ui.toast(this, "Memeriksa status tanda tangan...");
        latar(() -> GitHubApi.teksSecrets(this, repoOwner, repoName), teks -> {
            String rendah = teks.toLowerCase(Locale.US);
            boolean ada = rendah.contains("keystore") || rendah.contains("signing")
                    || rendah.contains("key_");
            String pesan = "Status tanda tangan repo ini: "
                    + (ada ? "keystore/rahasia penandatanganan TERDETEKSI di Secrets."
                           : "belum ada rahasia keystore terdeteksi.")
                    + "\n\nMenu 10 melindungi aplikasi dari tanda tangan ulang dan menu 11 mengunci aplikasi ke satu tanda tangan — keduanya mengelola sisi GitHub-nya dari dalam aplikasi."
                    + "\n\nCatatan jujur: membuat berkas keystore BARU dari nol di HP tidak bisa dilakukan di dalam aplikasi ini karena Android tidak menyediakan alat pembuat sertifikat (keytool) dan proyek ini tidak membawa pustaka kriptografi sertifikat; keystore dibuat sekali di komputer/GitHub Actions, sesudah itu seluruh pengelolaannya berjalan di aplikasi."
                    + "\n\n" + teks;
            dialogTeks("Tanda Tangan Aplikasi", pesan);
        });
    }

    void dialogJadwal() {
        String[] pilihan = {"1 jam lagi", "6 jam lagi", "Besok pukul 07.00"};
        new AlertDialog.Builder(this).setTitle("Jadwalkan Pembuatan")
                .setItems(pilihan, (d, w) -> {
                    long sekarang = System.currentTimeMillis();
                    long picu;
                    if (w == 0) picu = sekarang + 3600000L;
                    else if (w == 1) picu = sekarang + 6 * 3600000L;
                    else {
                        Calendar cal = Calendar.getInstance();
                        cal.add(Calendar.DAY_OF_YEAR, 1);
                        cal.set(Calendar.HOUR_OF_DAY, 7);
                        cal.set(Calendar.MINUTE, 0);
                        cal.set(Calendar.SECOND, 0);
                        picu = cal.getTimeInMillis();
                    }
                    pasangAlarm(picu, null, (repoOwner + repoName).hashCode());
                    String fmt = new SimpleDateFormat("dd MMM yyyy HH:mm",
                            new Locale("id")).format(new Date(picu));
                    toastPanjang("Pembuatan dijadwalkan: " + fmt
                            + ". Aplikasi akan memicu build GitHub pada jam itu.");
                }).show();
    }

    void pasangAlarm(long picu, String aksi, int kode) {
        Intent i = new Intent(this, RepoDetailActivity.PenerimaJadwalBuild.class);
        if (aksi != null) i.setAction(aksi);
        i.putExtra("owner", repoOwner);
        i.putExtra("repo", repoName);
        PendingIntent pi = PendingIntent.getBroadcast(this, kode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, picu, pi);
    }
}
