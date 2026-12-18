package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.os.Environment;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;


import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Bagian unggah folder proyek detail repo (menu 40). */
abstract class RepoDetailUnggahFolder extends RepoDetailEditorKode {
    // ---------- menu 40: unggah folder proyek ----------
    void pemilihFolderUnggah() {
        File akarProyek = new File(Environment.getExternalStorageDirectory(),
                "PlaProjects");
        List<File> proyek = new ArrayList<>();
        if (akarProyek.isDirectory()) {
            File[] anak = akarProyek.listFiles();
            if (anak != null)
                for (File f : anak) if (f.isDirectory()) proyek.add(f);
            proyek.sort((a, b) -> a.getName().toLowerCase(Locale.US)
                    .compareTo(b.getName().toLowerCase(Locale.US)));
        }
        List<String> label = new ArrayList<>();
        List<Runnable> aksi = new ArrayList<>();
        for (File p : proyek) {
            label.add("Proyek: " + p.getName());
            final File folder = p;
            aksi.add(() -> konfirmasiUnggahFolder(folder));
        }
        label.add("Telusuri Memori Internal…");
        aksi.add(() -> {
            File r = Environment.getExternalStorageDirectory();
            telusuriFolder(r, r);
        });
        File sd = Penyimpanan.akarSd(this);
        if (sd != null) {
            label.add("Telusuri Kartu SD…");
            aksi.add(() -> telusuriFolder(sd, sd));
        }
        new AlertDialog.Builder(this).setTitle("Pilih Folder Proyek")
                .setItems(label.toArray(new String[0]),
                        (d, w) -> { if (w < aksi.size()) aksi.get(w).run(); })
                .setNegativeButton("Batal", null).show();
    }

    void telusuriFolder(File dir, File akar) {
        List<String> label = new ArrayList<>();
        List<Runnable> aksi = new ArrayList<>();
        label.add("Pilih folder ini (" + dir.getName() + ")");
        aksi.add(() -> konfirmasiUnggahFolder(dir));
        File induk = dir.getParentFile();
        if (induk != null && !dir.getAbsolutePath().equals(akar.getAbsolutePath())
                && dir.getAbsolutePath().startsWith(akar.getAbsolutePath())) {
            label.add("Naik ke folder atas (" + induk.getName() + ")");
            aksi.add(() -> telusuriFolder(induk, akar));
        }
        List<File> sub = new ArrayList<>();
        File[] anak = dir.listFiles();
        if (anak != null)
            for (File f : anak)
                if (f.isDirectory() && !f.getName().equals(".git")) sub.add(f);
        sub.sort((a, b) -> a.getName().toLowerCase(Locale.US)
                .compareTo(b.getName().toLowerCase(Locale.US)));
        for (File s : sub) {
            label.add(s.getName());
            final File folder = s;
            aksi.add(() -> telusuriFolder(folder, akar));
        }
        new AlertDialog.Builder(this).setTitle("Telusuri Folder: " + dir.getName())
                .setItems(label.toArray(new String[0]),
                        (d, w) -> { if (w < aksi.size()) aksi.get(w).run(); })
                .setNegativeButton("Batal", null).show();
    }

    void kumpulkanBerkas(File folder, File kini, List<String[]> hasil) {
        File[] anak = kini.listFiles();
        if (anak == null) return;
        for (File f : anak) {
            if (f.isDirectory()) {
                if (!f.getName().equals(".git")) kumpulkanBerkas(folder, f, hasil);
            } else if (f.isFile()) {
                String rel = folder.toURI().relativize(f.toURI()).getPath();
                if (rel != null && !rel.isEmpty())
                    hasil.add(new String[]{rel, f.getAbsolutePath()});
            }
        }
    }

    void konfirmasiUnggahFolder(File folder) {
        Ui.toast(this, "Memindai isi folder...");
        latar(() -> {
            List<String[]> entri = new ArrayList<>();
            if (!folder.getName().equals(".git"))
                kumpulkanBerkas(folder, folder, entri);
            entri.sort((a, b) -> a[0].toLowerCase(Locale.US)
                    .compareTo(b[0].toLowerCase(Locale.US)));
            return entri;
        }, entri -> {
            if (entri.isEmpty()) {
                toastPanjang("Folder kosong atau hanya berisi folder .git. Tidak ada berkas untuk diunggah.");
                return;
            }
            new AlertDialog.Builder(this).setTitle("Unggah Folder Proyek")
                    .setMessage("Folder: " + folder.getName()
                            + "\nLokasi: " + folder.getAbsolutePath()
                            + "\n\n" + entri.size() + " berkas akan diunggah ke repo "
                            + repoOwner + "/" + repoName
                            + ". Berkas dengan jalur yang sama di repo akan diperbarui. Isi folder .git dilewati.")
                    .setPositiveButton("Unggah",
                            (d, w) -> unggahEntriFolder(folder.getName(), entri))
                    .setNegativeButton("Batal", null).show();
        });
    }

    void unggahEntriFolder(String namaFolder, List<String[]> entri) {
        unggahBerhenti = false;
        LinearLayout wadah = new LinearLayout(this);
        wadah.setOrientation(LinearLayout.VERTICAL);
        wadah.setPadding(dp(28), dp(16), dp(28), dp(4));
        teksKemajuanUnggah = new TextView(this);
        teksKemajuanUnggah.setText("Menyiapkan unggahan…");
        teksKemajuanUnggah.setTextSize(15);
        teksKemajuanUnggah.setContentDescription("Kemajuan unggahan");
        wadah.addView(teksKemajuanUnggah, penuh());
        bilahKemajuanUnggah = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bilahKemajuanUnggah.setMax(100);
        bilahKemajuanUnggah.setProgress(0);
        bilahKemajuanUnggah.setContentDescription("Bilah kemajuan unggahan");
        LinearLayout.LayoutParams lp = penuh();
        lp.topMargin = dp(12);
        wadah.addView(bilahKemajuanUnggah, lp);
        dialogUnggah = new AlertDialog.Builder(this)
                .setTitle("Mengunggah folder " + namaFolder)
                .setView(wadah)
                .setPositiveButton("Sembunyikan", (d, w) -> { /* tetap jalan */ })
                .setNegativeButton("Berhenti", (d, w) -> unggahBerhenti = true)
                .setCancelable(false).create();
        dialogUnggah.show();
        new Thread(() -> {
            int ok = 0;
            List<String> gagal = new ArrayList<>();
            boolean berhenti = false;
            for (int i = 0; i < entri.size(); i++) {
                if (unggahBerhenti) { berhenti = true; break; }
                String rel = entri.get(i)[0];
                File berkas = new File(entri.get(i)[1]);
                final int nomor = i + 1;
                final int persen = entri.isEmpty() ? 0 : (i * 100) / entri.size();
                runOnUiThread(() -> {
                    if (teksKemajuanUnggah != null) {
                        teksKemajuanUnggah.setText("Berkas " + nomor + " dari "
                                + entri.size() + ": " + rel + "\nKe: " + repoOwner
                                + "/" + repoName + " (" + persen + "%)");
                        String namaSaja = rel.contains("/")
                                ? rel.substring(rel.lastIndexOf('/') + 1) : rel;
                        teksKemajuanUnggah.announceForAccessibility(
                                "Berkas " + nomor + " dari " + entri.size()
                                        + ": " + namaSaja);
                    }
                    if (bilahKemajuanUnggah != null)
                        bilahKemajuanUnggah.setProgress(persen);
                });
                if (berkas.length() > 1000000L) {
                    gagal.add(rel + " — berkas terlalu besar (batas unggah sekitar 1 MB per berkas)");
                    continue;
                }
                byte[] data;
                try (InputStream in = new FileInputStream(berkas);
                     ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    data = out.toByteArray();
                } catch (Exception e) {
                    gagal.add(rel + " — berkas tidak bisa dibaca");
                    continue;
                }
                boolean berhasil = GitHubApi.upsertBerkas(this, repoOwner, repoName,
                        rel, GitHubApi.base64(data), "Unggah folder proyek dari aplikasi");
                if (berhasil) ok++;
                else gagal.add(rel + " — gagal terhubung ke GitHub (periksa internet atau izin token)");
            }
            final int okAkhir = ok;
            final boolean berhentiAkhir = berhenti;
            runOnUiThread(() -> {
                if (dialogUnggah != null) {
                    try { dialogUnggah.dismiss(); } catch (Exception ignored) {}
                    dialogUnggah = null;
                }
                teksKemajuanUnggah = null;
                bilahKemajuanUnggah = null;
                if (isFinishing()) return;
                StringBuilder sb = new StringBuilder();
                sb.append("Berhasil diunggah: ").append(okAkhir).append(" dari ")
                        .append(entri.size()).append(" berkas ke repo ")
                        .append(repoOwner).append("/").append(repoName).append(".");
                if (berhentiAkhir)
                    sb.append("\nUnggahan dihentikan olehmu. Berkas yang sudah terunggah tetap tinggal di repo.");
                if (!gagal.isEmpty()) {
                    sb.append("\n\nGagal/dilewati (").append(gagal.size()).append("):");
                    for (int i = 0; i < Math.min(12, gagal.size()); i++)
                        sb.append("\n• ").append(gagal.get(i));
                    if (gagal.size() > 12)
                        sb.append("\n• …dan ").append(gagal.size() - 12)
                                .append(" berkas lainnya");
                }
                new AlertDialog.Builder(this)
                        .setTitle(berhentiAkhir ? "Unggahan Dihentikan" : "Unggahan Selesai")
                        .setMessage(sb.toString())
                        .setPositiveButton("Tutup", null).show();
                toastPanjang("Unggah folder: " + okAkhir + " berhasil, "
                        + gagal.size() + " gagal.");
                if (!berhentiAkhir && gagal.isEmpty() && okAkhir > 0)
                    Ui.nadaSelesai(this, Ui.NADA_REPO_UNGGAH); // titik bunyi lama: unggah folder bersih
            });
        }).start();
    }
}
