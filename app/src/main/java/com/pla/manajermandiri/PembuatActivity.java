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

/**
 * PLA GitHub persis pla-Manager lama: keadaan belum login dan sudah
 * login saling menggantikan (tidak tampil bersama), 13 menu, tombol
 * Kembali di akhir guliran, semua hasil berupa dialog (bukan panel di
 * bawah daftar, hasil tidak menumpuk). Token hanya disimpan terenkripsi
 * sesudah terbukti sah ke /user. Tanpa bunyi tambahan.
 */
public class PembuatActivity extends Activity {
    LinearLayout isi;
    LinearLayout layoutLogin;
    LinearLayout layoutMain;
    EditText kolomToken;
    static final int KODE_SUARA_AI = 77;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        Ui.judul(this, isi, "PLA GitHub");

        layoutLogin = new LinearLayout(this);
        layoutLogin.setOrientation(LinearLayout.VERTICAL);
        isi.addView(layoutLogin, penuh());
        Ui.teks(this, layoutLogin, "Masukkan Personal Access Token GitHub Anda:");
        kolomToken = new EditText(this);
        kolomToken.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        WarnaAksen.terapkan(this, kolomToken);
        layoutLogin.addView(kolomToken, penuh());
        Button masuk = Ui.tombol(this, layoutLogin, "Simpan & Login", v -> {
            String token = kolomToken.getText().toString().trim();
            if (token.isEmpty()) Ui.toast(this, "Token tidak boleh kosong");
            else periksaDanSimpanToken(token);
        });
        masuk.setMinHeight(dp(60));
        Button buatToken = Ui.tombol(this, layoutLogin, "Buat Token di Web GitHub",
                v -> bukaHalamanToken());
        buatToken.setMinHeight(dp(60));

        layoutMain = new LinearLayout(this);
        layoutMain.setOrientation(LinearLayout.VERTICAL);
        isi.addView(layoutMain, penuh());
        bangunMenu();

        Button kembali = Ui.tombol(this, isi, "Kembali", v -> finish());
        kembali.setMinHeight(dp(60));

        segarkanKeadaan();
    }

    int dp(int nilai) {
        return (int) (nilai * getResources().getDisplayMetrics().density + 0.5f);
    }

    LinearLayout.LayoutParams penuh() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    void segarkanKeadaan() {
        boolean login = GitHubApi.sudahLogin(this);
        layoutLogin.setVisibility(login ? View.GONE : View.VISIBLE);
        layoutMain.setVisibility(login ? View.VISIBLE : View.GONE);
    }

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

    Button menu(String label, View.OnClickListener klik) {
        Button b = Ui.tombol(this, layoutMain, label, klik);
        b.setMinHeight(dp(60));
        return b;
    }

    void bukaHalamanToken() {
        startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/settings/tokens/new")));
    }

    void periksaDanSimpanToken(String tokenCalon) {
        new Thread(() -> {
            boolean sah;
            try {
                sah = GitHubApi.getDenganToken(this, "/user", tokenCalon).ok();
            } catch (Exception e) { sah = false; }
            final boolean hasil = sah;
            runOnUiThread(() -> {
                if (hasil) {
                    GitHubApi.simpanToken(this, tokenCalon);
                    segarkanKeadaan();
                    Ui.toast(this, "Login Berhasil!");
                } else {
                    Toast.makeText(this, "Token tidak valid atau tidak ada internet",
                            Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    // ---------- pembantu dialog & latar ----------
    interface KerjaLatar<T> { T jalan() throws Exception; }
    interface Selesai<T> { void terima(T hasil); }

    <T> void latar(KerjaLatar<T> kerja, Selesai<T> selesai) {
        new Thread(() -> {
            T hasil;
            try { hasil = kerja.jalan(); } catch (Exception e) { hasil = null; }
            final T akhir = hasil;
            runOnUiThread(() -> { if (!isFinishing()) selesai.terima(akhir); });
        }).start();
    }

    EditText kolomDialog(LinearLayout wadah, String petunjuk) {
        EditText e = new EditText(this);
        e.setHint(petunjuk);
        WarnaAksen.terapkan(this, e);
        if (wadah != null) wadah.addView(e, penuh());
        return e;
    }

    LinearLayout wadahDialog() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(24), dp(10), dp(24), dp(10));
        return l;
    }

    void bukaDetailRepo(String nama, String namaPenuh, boolean privat, String url) {
        Intent i = new Intent(this, RepoDetailActivity.class);
        i.putExtra("repo_name", nama);
        i.putExtra("repo_full_name", namaPenuh);
        i.putExtra("repo_private", privat);
        i.putExtra("repo_url", url);
        startActivity(i);
    }

    static final class Repo {
        String nama, namaPenuh, url;
        boolean privat;
        long bintang;
    }

    static Repo bacaRepo(String objek) {
        Repo r = new Repo();
        r.nama = GitHubApi.ambilString(objek, "name");
        r.namaPenuh = GitHubApi.ambilString(objek, "full_name");
        r.privat = GitHubApi.ambilBoolean(objek, "private", false);
        r.url = GitHubApi.ambilString(objek, "html_url");
        r.bintang = GitHubApi.ambilAngka(objek, "stargazers_count", 0);
        return r;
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

    // ---------- menu 3: Lihat rilis repositori ----------
    void dialogLihatRilis() {
        EditText input = kolomDialog(null, "username/nama-repo");
        new AlertDialog.Builder(this).setTitle("Lihat Rilis Repositori").setView(input)
                .setPositiveButton("Lihat", (d, w) -> {
                    String repo = input.getText().toString().trim();
                    if (!repo.isEmpty()) ambilRilis(repo);
                })
                .setNegativeButton("Batal", null).show();
    }

    void ambilRilis(String repoPenuh) {
        Ui.toast(this, "Mengambil rilis...");
        latar(() -> {
            GitHubApi.Hasil h = GitHubApi.get(this, "/repos/" + repoPenuh + "/releases");
            if (!h.ok()) return null;
            List<String> label = new ArrayList<>();
            for (String o : GitHubApi.objekArray(h.isi))
                label.add(GitHubApi.ambilString(o, "tag_name") + " - "
                        + GitHubApi.ambilString(o, "name"));
            return label;
        }, label -> {
            if (label == null) {
                Ui.toast(this, "Gagal mengambil rilis");
            } else if (label.isEmpty()) {
                Ui.toast(this, "Tidak ada rilis");
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Rilis " + repoPenuh)
                        .setItems(label.toArray(new String[0]),
                                (d, w) -> detailRilis(repoPenuh))
                        .setPositiveButton("Tutup", null).show();
            }
        });
    }

    void detailRilis(String repoPenuh) {
        String[] bagian = repoPenuh.split("/");
        if (bagian.length != 2) return;
        latar(() -> {
            GitHubApi.Hasil h = GitHubApi.get(this,
                    "/repos/" + GitHubApi.seg(bagian[0]) + "/" + GitHubApi.seg(bagian[1])
                            + "/releases");
            if (!h.ok()) return null;
            return GitHubApi.objekArray(h.isi);
        }, rilis -> {
            if (rilis == null || rilis.isEmpty()) {
                Ui.toast(this, "Tidak ada detail rilis.");
                return;
            }
            String[] label = new String[rilis.size()];
            for (int i = 0; i < rilis.size(); i++)
                label[i] = GitHubApi.ambilString(rilis.get(i), "tag_name") + " - "
                        + GitHubApi.ambilString(rilis.get(i), "name");
            new AlertDialog.Builder(this).setTitle("Pilih Rilis")
                    .setItems(label, (d, w) -> tampilRilis(rilis.get(w)))
                    .setNegativeButton("Batal", null).show();
        });
    }

    void tampilRilis(String rilis) {
        String judul = GitHubApi.ambilString(rilis, "tag_name") + " - "
                + GitHubApi.ambilString(rilis, "name");
        String catatan = GitHubApi.ambilString(rilis, "body");
        if (catatan.isEmpty()) catatan = "(tanpa catatan rilis)";
        List<String> aset = GitHubApi.objekArray(GitHubApi.ambilMentah(rilis, "assets"));
        if (aset.isEmpty()) {
            new AlertDialog.Builder(this).setTitle(judul).setMessage(catatan)
                    .setPositiveButton("Tutup", null).show();
            return;
        }
        String[] label = new String[aset.size()];
        for (int i = 0; i < aset.size(); i++)
            label[i] = GitHubApi.ambilString(aset.get(i), "name") + " ("
                    + (GitHubApi.ambilAngka(aset.get(i), "size", 0) / 1024) + " KB)";
        new AlertDialog.Builder(this).setTitle(judul)
                .setMessage(catatan + "\n\nKetuk aset untuk mengunduh di dalam aplikasi:")
                .setItems(label, (d, w) -> unduhAset(aset.get(w)))
                .setPositiveButton("Tutup", null).show();
    }

    void unduhAset(String aset) {
        String nama = GitHubApi.ambilString(aset, "name");
        String url = GitHubApi.ambilString(aset, "url");
        Toast.makeText(this, "Mengunduh " + nama + "...", Toast.LENGTH_LONG).show();
        latar(() -> {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "PLA_Rilis");
            dir.mkdirs();
            File tujuan = new File(dir, nama);
            GitHubApi.unduhKeBerkas(this, url, tujuan);
            return tujuan;
        }, berkas -> Toast.makeText(this,
                berkas != null ? "Terunduh: " + berkas.getAbsolutePath() : "Gagal mengunduh",
                Toast.LENGTH_LONG).show());
    }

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

    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        AsistenAi.hasilSuara(this, kode, hasil, data, KODE_SUARA_AI);
    }
}
