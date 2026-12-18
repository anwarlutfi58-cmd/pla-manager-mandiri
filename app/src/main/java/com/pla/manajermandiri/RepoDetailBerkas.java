package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;


import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Bagian menu berkas repo: buka/lihat/edit/ganti nama/hapus/riwayat versi
 * (menu 1) dan tambah/unggah berkas (menu 2-3). */
abstract class RepoDetailBerkas extends RepoDetailUtama {
    // ---------- menu 1: Buka berkas (layar sendiri persis lama) ----------
    void tampilBerkas(String path) {
        layarKini = "berkas";
        pathBerkasKini = path;
        isi.removeAllViews();
        setTitle(path.isEmpty() ? "Berkas: " + repoName : "Folder: " + path);
        Ui.judul(this, isi, path.isEmpty() ? "Berkas: " + repoName : "Folder: " + path);
        LinearLayout daftar = new LinearLayout(this);
        daftar.setOrientation(LinearLayout.VERTICAL);
        isi.addView(daftar, penuh());
        Ui.tombol(this, isi, "Kembali ke Menu Utama", v -> tampilUtama());
        Ui.toast(this, "Memuat...");
        latar(() -> daftarIsiRepo(path), berkas -> {
            if (!"berkas".equals(layarKini) || !path.equals(pathBerkasKini)) return;
            if (berkas == null) {
                Ui.toast(this, "Gagal memuat");
                return;
            }
            for (BerkasRepo f : berkas) {
                String label = ("dir".equals(f.jenis) ? "📁 " : "📄 ") + f.nama
                        + ("file".equals(f.jenis) ? "  " + formatUkuran(f.ukuran) : "");
                Ui.tombol(this, daftar, label, v -> {
                    if ("dir".equals(f.jenis)) tampilBerkas(f.path);
                    else pilihanBerkas(f);
                });
            }
        });
    }

    void pilihanBerkas(BerkasRepo f) {
        String[] pilihan = {
                "Lihat / Edit Isi File",
                "Ganti Nama (Rename)",
                "Salin Tautan File",
                "Lihat Riwayat Versi",
                "Hapus File"};
        new AlertDialog.Builder(this)
                .setTitle(f.nama + "\nUkuran: " + formatUkuran(f.ukuran))
                .setItems(pilihan, (d, w) -> {
                    if (w == 0) lihatEditBerkas(f);
                    else if (w == 1) gantiNamaBerkas(f);
                    else if (w == 2) {
                        String url = "https://github.com/" + repoOwner + "/" + repoName
                                + "/blob/main/" + f.path;
                        ClipboardManager cm = (ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("URL", url));
                        Ui.toast(this, "Tautan disalin");
                    } else if (w == 3) riwayatVersiBerkas(f);
                    else hapusBerkasRepo(f);
                }).show();
    }

    void lihatEditBerkas(BerkasRepo f) {
        Ui.toast(this, "Memuat isi file...");
        latar(() -> isiBerkasBase64(f.path), b64 -> {
            if (b64 == null) {
                toastPanjang("Gagal memuat (file mungkin biner/terlalu besar)");
                return;
            }
            String isiTeks;
            try {
                isiTeks = teksDariBase64(b64);
            } catch (Exception e) {
                Ui.toast(this, "File bukan teks biasa");
                return;
            }
            EditText kolom = new EditText(this);
            kolom.setText(isiTeks);
            kolom.setTextSize(13);
            WarnaAksen.terapkan(this, kolom);
            ScrollView gulir = new ScrollView(this);
            gulir.addView(kolom);
            new AlertDialog.Builder(this).setTitle("Edit: " + f.nama).setView(gulir)
                    .setPositiveButton("Simpan Perubahan", (d, w) -> {
                        String baru = kolom.getText().toString();
                        latar(() -> {
                            try {
                                String badan = "{\"message\":\"Edit via PLA Manajer\""
                                        + ",\"content\":" + GitHubApi.kutip(GitHubApi.base64(
                                                baru.getBytes(StandardCharsets.UTF_8)))
                                        + ",\"sha\":" + GitHubApi.kutip(f.sha) + "}";
                                return GitHubApi.put(this, jalurRepo() + "/contents/"
                                        + GitHubApi.pathRepo(f.path), badan).ok();
                            } catch (Exception e) { return false; }
                        }, ok -> {
                            Ui.toast(this, Boolean.TRUE.equals(ok)
                                    ? "Perubahan disimpan!" : "Gagal menyimpan");
                            if (Boolean.TRUE.equals(ok)) tampilBerkas(pathBerkasKini);
                        });
                    })
                    .setNegativeButton("Tutup", null).show();
        });
    }

    void gantiNamaBerkas(BerkasRepo f) {
        EditText input = new EditText(this);
        input.setText(f.nama);
        WarnaAksen.terapkan(this, input);
        new AlertDialog.Builder(this).setTitle("Ganti Nama File").setView(input)
                .setPositiveButton("Rename", (d, w) -> {
                    String namaBaru = input.getText().toString().trim();
                    if (namaBaru.isEmpty() || namaBaru.equals(f.nama)) {
                        Ui.toast(this, "Nama tidak berubah");
                        return;
                    }
                    Ui.toast(this, "Memproses rename...");
                    latar(() -> {
                        String b64 = isiBerkasBase64(f.path);
                        if (b64 == null) return null;
                        String induk = f.path.contains("/")
                                ? f.path.substring(0, f.path.lastIndexOf('/') + 1) : "";
                        String pathBaru = induk + namaBaru;
                        try {
                            String badanBuat = "{\"message\":\"Rename file via PLA Manajer\""
                                    + ",\"content\":" + GitHubApi.kutip(b64) + "}";
                            if (!GitHubApi.put(this, jalurRepo() + "/contents/"
                                    + GitHubApi.pathRepo(pathBaru), badanBuat).ok())
                                return false;
                            String badanHapus = "{\"message\":\"Hapus file lama setelah rename\""
                                    + ",\"sha\":" + GitHubApi.kutip(f.sha) + "}";
                            return GitHubApi.minta(this, "DELETE", jalurRepo() + "/contents/"
                                    + GitHubApi.pathRepo(f.path), badanHapus).ok();
                        } catch (Exception e) { return false; }
                    }, ok -> {
                        if (ok == null) {
                            Ui.toast(this, "Gagal membaca file");
                            return;
                        }
                        Ui.toast(this, ok ? "Berhasil diganti nama!" : "Gagal rename");
                        if (ok) tampilBerkas(pathBerkasKini);
                    });
                })
                .setNegativeButton("Batal", null).show();
    }

    void hapusBerkasRepo(BerkasRepo f) {
        new AlertDialog.Builder(this).setTitle("Hapus File?")
                .setMessage("Hapus '" + f.nama + "' permanen dari repositori?")
                .setPositiveButton("HAPUS", (d, w) -> latar(() -> {
                    try {
                        String badan = "{\"message\":\"Hapus file via PLA Manajer\""
                                + ",\"sha\":" + GitHubApi.kutip(f.sha) + "}";
                        return GitHubApi.minta(this, "DELETE", jalurRepo() + "/contents/"
                                + GitHubApi.pathRepo(f.path), badan).ok();
                    } catch (Exception e) { return false; }
                }, ok -> {
                    Ui.toast(this, Boolean.TRUE.equals(ok) ? "File dihapus" : "Gagal menghapus");
                    if (Boolean.TRUE.equals(ok)) tampilBerkas(pathBerkasKini);
                }))
                .setNegativeButton("Batal", null).show();
    }

    void riwayatVersiBerkas(BerkasRepo f) {
        Ui.toast(this, "Mengambil riwayat...");
        latar(() -> {
            try {
                GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo()
                        + "/commits?path=" + GitHubApi.kueri(f.path));
                if (!h.ok()) return null;
                List<String[]> daftar = new ArrayList<>();
                for (String o : GitHubApi.objekArray(h.isi)) {
                    String penulis = GitHubApi.ambilMentah(
                            GitHubApi.ambilMentah(o, "commit"), "author");
                    daftar.add(new String[]{GitHubApi.ambilString(o, "sha"),
                            GitHubApi.ambilString(penulis, "date")});
                }
                return daftar;
            } catch (Exception e) { return null; }
        }, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Tidak ada riwayat");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                String sha = daftar.get(i)[0];
                label[i] = (i + 1) + ". Versi: "
                        + (sha.length() > 7 ? sha.substring(0, 7) : sha)
                        + " | " + formatTanggal(daftar.get(i)[1], "dd MMM yyyy, HH:mm");
            }
            new AlertDialog.Builder(this).setTitle("Riwayat: " + f.nama)
                    .setItems(label, (d, w) -> {
                        String sha = daftar.get(w)[0];
                        new AlertDialog.Builder(this)
                                .setTitle("Kembalikan ke Versi Ini?")
                                .setMessage("File akan dikembalikan ke versi "
                                        + (sha.length() > 7 ? sha.substring(0, 7) : sha)
                                        + ". Versi saat ini akan tertimpa.")
                                .setPositiveButton("Ya, Kembalikan",
                                        (d2, w2) -> kembalikanVersi(f, sha))
                                .setNegativeButton("Batal", null).show();
                    })
                    .setNegativeButton("Tutup", null).show();
        });
    }

    void kembalikanVersi(BerkasRepo f, String shaLama) {
        Ui.toast(this, "Mengembalikan versi...");
        latar(() -> {
            String isiLama = isiBerkasBase64Ref(f.path, shaLama);
            if (isiLama == null) return null;
            String shaKini = f.sha;
            List<BerkasRepo> kini = daftarIsiRepo(pathBerkasKini);
            if (kini != null)
                for (BerkasRepo x : kini)
                    if (x.path.equals(f.path)) shaKini = x.sha;
            try {
                String badan = "{\"message\":"
                        + GitHubApi.kutip("Revert ke " + shaLama + " via PLA Manajer")
                        + ",\"content\":" + GitHubApi.kutip(isiLama)
                        + ",\"sha\":" + GitHubApi.kutip(shaKini) + "}";
                return GitHubApi.put(this, jalurRepo() + "/contents/"
                        + GitHubApi.pathRepo(f.path), badan).ok();
            } catch (Exception e) { return false; }
        }, ok -> {
            if (ok == null) {
                Ui.toast(this, "Gagal mengambil versi lama");
                return;
            }
            Ui.toast(this, ok ? "Berhasil dikembalikan!" : "Gagal mengembalikan");
            if (ok) tampilBerkas(pathBerkasKini);
        });
    }

    // ---------- menu 2 & 3: tambah/unggah berkas ----------
    void dialogTambahBerkasTeks() {
        LinearLayout wadah = wadahDialog();
        EditText nama = kolomDialog(wadah, "Nama file (contoh: catatan.txt)");
        EditText isiTeks = kolomDialog(wadah, "Isi teks...");
        new AlertDialog.Builder(this).setTitle("Tambah Berkas Teks").setView(wadah)
                .setPositiveButton("Unggah", (d, w) -> {
                    String n = nama.getText().toString().trim();
                    String teks = isiTeks.getText().toString();
                    if (n.isEmpty()) return;
                    latar(() -> unggahKeRepo(n, teks.getBytes(StandardCharsets.UTF_8)),
                            ok -> Ui.toast(this, Boolean.TRUE.equals(ok)
                                    ? "Berhasil diunggah!" : "Gagal mengunggah"));
                })
                .setNegativeButton("Batal", null).show();
    }

    void unggahBerkasDariHp(Uri uri) {
        Ui.toast(this, "Mengunggah...");
        latar(() -> {
            String nama = namaUri(uri, "file_" + System.currentTimeMillis());
            byte[] data = bacaUri(uri);
            if (data == null) return null;
            return unggahKeRepo(nama, data);
        }, ok -> {
            if (ok == null) Ui.toast(this, "Error: berkas tidak terbaca");
            else Ui.toast(this, ok ? "Berhasil diunggah!" : "Gagal mengunggah");
        });
    }
}
