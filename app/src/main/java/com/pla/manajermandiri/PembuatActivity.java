package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinProyek;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

/** PLA GitHub: masuk dengan token, 13 menu persis pla-Manager lama.
 *  Semua lewat GitHub REST API; error ditampilkan jelas bahasa Indonesia. */
public class PembuatActivity extends Activity {
    LinearLayout isi, panel;
    TextView status;
    EditText kolomToken;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        Ui.judul(this, isi, "PLA GitHub");
        status = Ui.teks(this, isi, GitHubApi.sudahLogin(this)
                ? "Token tersimpan di HP ini (tidak ditampilkan). Ketuk menu di bawah."
                : "Belum masuk. Tempel token GitHub lalu ketuk Simpan & Login.");
        Ui.teks(this, isi, "Masukkan Personal Access Token GitHub Anda:");
        kolomToken = new EditText(this);
        kolomToken.setContentDescription("Kolom token GitHub");
        kolomToken.setHint("Tempel token di sini");
        kolomToken.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        isi.addView(kolomToken);
        Ui.tombol(this, isi, "Simpan & Login", v -> simpanLogin());
        Ui.tombol(this, isi, "Buat Token di Web GitHub", v -> bukaWebToken());
        String[] menu = {
                "1. Repositori saya", "2. Cari repositori", "3. Lihat rilis repositori",
                "4. Buat repositori baru", "5. Situs web (GitHub Pages)",
                "6. Salin token saya", "7. Buat token di web",
                "8. Pengaturan bangun APK", "9. Tema tampilan",
                "10. Pusat Bantuan (luring, tanpa internet)",
                "11. Pengaturan: Pemakaian, Limit & Langganan",
                "12. Asisten AI (tanpa kunci API)", "13. Keluar akun"};
        for (int i = 0; i < menu.length; i++) {
            final int nomor = i + 1;
            Ui.tombol(this, isi, menu[i], v -> bukaMenu(nomor));
        }
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        isi.addView(panel);
        setContentView(Ui.layar(this, isi));
        terapkanTema();
        if (GitHubApi.sudahLogin(this)) verifikasiToken(false);
    }

    // ---------- pembantu panel ----------
    void panelBaru(String judul) {
        panel.removeAllViews();
        Ui.judul(this, panel, judul);
        status.setText(judul);
    }
    void teksPanel(String teks) {
        TextView t = Ui.teks(this, panel, teks);
        t.setContentDescription(teks);
    }
    EditText kolomPanel(String label, String petunjuk, String awal, boolean banyakBaris) {
        Ui.teks(this, panel, label);
        EditText e = new EditText(this);
        e.setHint(petunjuk);
        e.setContentDescription("Kolom " + label);
        if (awal != null) e.setText(awal);
        if (banyakBaris) {
            e.setMinLines(6);
            e.setGravity(android.view.Gravity.TOP);
        }
        panel.addView(e, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }
    Button tombolPanel(String label, View.OnClickListener klik) {
        return Ui.tombol(this, panel, label, klik);
    }
    interface KerjaApi { void jalan() throws Exception; }
    /** Jalankan kerja jaringan di utas latar; error selalu ditampilkan. */
    void latar(String pesanSibuk, KerjaApi kerja) {
        status.setText(pesanSibuk);
        Ui.toast(this, pesanSibuk);
        new Thread(() -> {
            try { kerja.jalan(); }
            catch (Exception e) {
                String pesan = "Gagal: " + (e.getMessage() == null
                        ? "tidak ada sambungan internet" : e.getMessage());
                runOnUiThread(() -> { status.setText(pesan); teksPanel(pesan); Ui.toast(this, pesan); });
            }
        }).start();
    }
    void tampilError(GitHubApi.Hasil h) {
        runOnUiThread(() -> {
            String pesan = h.pesanError();
            status.setText(pesan);
            teksPanel(pesan);
            Ui.toast(this, pesan);
        });
    }
    boolean wajibLogin() {
        if (GitHubApi.sudahLogin(this)) return true;
        panelBaru("Belum masuk");
        teksPanel("Menu ini butuh token GitHub. Tempel token di kolom atas lalu ketuk Simpan & Login, "
                + "atau buat token lewat tombol Buat Token di Web GitHub.");
        return false;
    }
    void bukaRepo(String owner, String repo) {
        Intent i = new Intent(this, RepoDetailActivity.class);
        i.putExtra("owner", owner);
        i.putExtra("repo", repo);
        startActivity(i);
    }
    void bukaBrowser(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { Ui.toast(this, "Tidak ada peramban untuk membuka " + url); }
    }
    void salin(String label, String teks) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, teks));
        Ui.toast(this, label + " tersalin");
        status.setText(label + " tersalin");
    }
    static String ukuran(long b) {
        if (b < 1024) return b + " byte";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        return String.format(Locale.US, "%.1f MB", b / 1048576.0);
    }

    // ---------- masuk / keluar ----------
    void bukaWebToken() {
        bukaBrowser("https://github.com/settings/tokens/new?scopes=repo,workflow,delete_repo"
                + "&description=PLA%20Manajer%20Mandiri");
        status.setText("Peramban dibuka ke halaman buat token GitHub. "
                + "Izin repo, workflow, dan delete_repo sudah tercentang di alamatnya.");
    }
    void simpanLogin() {
        String t = kolomToken.getText().toString().trim();
        if (t.isEmpty()) { Ui.toast(this, "Kolom token masih kosong"); return; }
        Ui.prefs(this).edit().putString("github_token", t).apply();
        kolomToken.setText("");
        verifikasiToken(true);
    }
    void verifikasiToken(boolean baruSimpan) {
        latar("Memeriksa token ke GitHub...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, "/user");
            if (h.ok()) {
                String login = GitHubApi.ambilString(h.isi, "login");
                Ui.prefs(this).edit().putString("github_login", login).apply();
                runOnUiThread(() -> {
                    status.setText("Masuk sebagai " + login + ". Token tersimpan di HP ini.");
                    Ui.toast(this, "Masuk sebagai " + login);
                    Ui.nadaSelesai(this);
                });
            } else if (h.kode == 401) {
                Ui.prefs(this).edit().remove("github_token").remove("github_login").apply();
                runOnUiThread(() -> {
                    status.setText(h.pesanError() + " Token yang salah sudah dihapus dari HP ini.");
                    Ui.toast(this, "Token ditolak GitHub");
                });
            } else {
                runOnUiThread(() -> status.setText((baruSimpan
                        ? "Token tersimpan, tetapi pemeriksaan gagal. " : "Pemeriksaan token gagal. ")
                        + h.pesanError()));
            }
        });
    }

    void bukaMenu(int nomor) {
        switch (nomor) {
            case 1: menuRepoSaya(); break;
            case 2: menuCariRepo(); break;
            case 3: menuLihatRilis(); break;
            case 4: menuBuatRepo(); break;
            case 5: menuPages(); break;
            case 6:
                if (!wajibLogin()) return;
                salin("Token GitHub", GitHubApi.token(this));
                panelBaru("6. Salin token saya");
                teksPanel("Token sudah tersalin ke papan klip. Hati-hati, siapa pun yang memegang "
                        + "token ini bisa masuk ke akun GitHub Anda.");
                break;
            case 7:
                panelBaru("7. Buat token di web");
                teksPanel("Halaman buat token klasik GitHub akan dibuka di peramban, dengan izin repo, "
                        + "workflow, dan delete_repo. Setelah token jadi, salin dan tempel di kolom token di atas.");
                tombolPanel("Buka halaman buat token GitHub", v -> bukaWebToken());
                break;
            case 8: menuPengaturanBangun(); break;
            case 9: menuTema(); break;
            case 10:
                panelBaru("10. Pusat Bantuan (luring, tanpa internet)");
                teksPanel(MesinProyek.teksBantuan());
                break;
            case 11: menuPemakaian(); break;
            case 12: menuAsisten(); break;
            case 13: menuKeluar(); break;
        }
    }

    // ---------- 1 repo saya ----------
    int filterRepo = 0; // 0 semua, 1 hanya publik, 2 hanya privat
    List<String> repoTerakhir = new ArrayList<>();

    void menuRepoSaya() {
        if (!wajibLogin()) return;
        panelBaru("1. Repositori saya");
        teksPanel("Memuat daftar repositori dari GitHub...");
        latar("Memuat repositori saya...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this,
                    "/user/repos?per_page=100&sort=updated&affiliation=owner,collaborator,organization_member");
            if (!h.ok()) { tampilError(h); return; }
            repoTerakhir = GitHubApi.objekArray(h.isi);
            runOnUiThread(this::gambarDaftarRepo);
        });
    }
    void gambarDaftarRepo() {
        panelBaru("1. Repositori saya");
        String[] namaFilter = {"Semua", "Hanya Publik", "Hanya Privat"};
        tombolPanel("Filter: " + namaFilter[filterRepo], v -> {
            new AlertDialog.Builder(this).setTitle("Filter Repositori")
                    .setItems(new String[]{"Semua Repositori", "Hanya Publik", "Hanya Privat"},
                            (d, w) -> { filterRepo = w; gambarDaftarRepo(); })
                    .setNegativeButton("Batal", null).show();
        });
        tombolPanel("Segarkan daftar", v -> menuRepoSaya());
        int tampil = 0;
        for (String r : repoTerakhir) {
            boolean privat = GitHubApi.ambilBoolean(r, "private", false);
            if (filterRepo == 1 && privat) continue;
            if (filterRepo == 2 && !privat) continue;
            tampil++;
        }
        teksPanel(tampil + " repositori (" + namaFilter[filterRepo]
                + "). Ketuk repo untuk membuka 40 menu repo.");
        if (repoTerakhir.isEmpty()) teksPanel("Belum ada repositori. Buat lewat menu 4.");
        for (String r : repoTerakhir) {
            boolean privat = GitHubApi.ambilBoolean(r, "private", false);
            if (filterRepo == 1 && privat) continue;
            if (filterRepo == 2 && !privat) continue;
            tombolRepo(r);
        }
    }
    void tombolRepo(String jsonRepo) {
        String penuh = GitHubApi.ambilString(jsonRepo, "full_name");
        String owner = GitHubApi.ambilString(GitHubApi.ambilMentah(jsonRepo, "owner"), "login");
        String nama = GitHubApi.ambilString(jsonRepo, "name");
        boolean privat = GitHubApi.ambilBoolean(jsonRepo, "private", false);
        String bahasa = GitHubApi.ambilString(jsonRepo, "language");
        String label = penuh + (privat ? ", privat" : ", publik")
                + (bahasa.isEmpty() ? "" : ", bahasa " + bahasa);
        tombolPanel(label, v -> bukaRepo(owner, nama));
    }

    // ---------- 2 cari repo ----------
    void menuCariRepo() {
        panelBaru("2. Cari repositori");
        EditText kata = kolomPanel("Kata kunci pencarian", "Contoh: pla manager", "", false);
        tombolPanel("Cari di GitHub", v -> {
            String q = kata.getText().toString().trim();
            if (q.isEmpty()) { Ui.toast(this, "Isi kata kunci dulu"); return; }
            latar("Mencari repositori " + q + "...", () -> {
                GitHubApi.Hasil h = GitHubApi.get(this,
                        "/search/repositories?q=" + GitHubApi.kueri(q) + "&per_page=30");
                if (!h.ok()) { tampilError(h); return; }
                long total = GitHubApi.ambilAngka(h.isi, "total_count", 0);
                List<String> items = GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "items"));
                runOnUiThread(() -> {
                    teksPanel("Ditemukan " + total + " repositori, ditampilkan " + items.size() + ".");
                    for (String r : items) tombolRepo(r);
                });
            });
        });
    }

    // ---------- 3 lihat rilis ----------
    void menuLihatRilis() {
        panelBaru("3. Lihat rilis repositori");
        EditText owner = kolomPanel("Pemilik repo (owner)", "Contoh: anwarlutfi58-cmd",
                Ui.prefs(this).getString("github_login", ""), false);
        EditText repo = kolomPanel("Nama repo", "Contoh: pla-store", "", false);
        tombolPanel("Lihat rilis", v -> {
            String o = owner.getText().toString().trim(), r = repo.getText().toString().trim();
            if (o.isEmpty() || r.isEmpty()) { Ui.toast(this, "Isi pemilik dan nama repo"); return; }
            latar("Memuat rilis " + o + "/" + r + "...", () -> {
                GitHubApi.Hasil h = GitHubApi.get(this, "/repos/" + GitHubApi.seg(o)
                        + "/" + GitHubApi.seg(r) + "/releases?per_page=30");
                if (!h.ok()) { tampilError(h); return; }
                List<String> rilis = GitHubApi.objekArray(h.isi);
                runOnUiThread(() -> {
                    teksPanel(rilis.size() + " rilis di " + o + "/" + r + ". Ketuk rilis untuk asetnya.");
                    for (String rel : rilis) {
                        String tag = GitHubApi.ambilString(rel, "tag_name");
                        String nama = GitHubApi.ambilString(rel, "name");
                        List<String> aset = GitHubApi.objekArray(GitHubApi.ambilMentah(rel, "assets"));
                        tombolPanel("Rilis " + tag + (nama.isEmpty() ? "" : ", " + nama)
                                + ", " + aset.size() + " aset", v2 -> {
                            teksPanel("Aset rilis " + tag + ":");
                            if (aset.isEmpty()) teksPanel("Rilis ini tidak punya aset berkas.");
                            for (String a : aset) {
                                String namaAset = GitHubApi.ambilString(a, "name");
                                long uk = GitHubApi.ambilAngka(a, "size", 0);
                                String urlApi = GitHubApi.ambilString(a, "url");
                                tombolPanel("Unduh " + namaAset + ", " + ukuran(uk),
                                        v3 -> unduhAset(urlApi, namaAset));
                            }
                        });
                    }
                });
            });
        });
    }
    void unduhAset(String urlApi, String namaAset) {
        latar("Mengunduh " + namaAset + "...", () -> {
            File tujuan = new File(new File(Environment.getExternalStorageDirectory(), "PlaProjects"),
                    namaAset);
            long n = GitHubApi.unduhKeBerkas(this, urlApi, tujuan);
            runOnUiThread(() -> {
                String pesan = "Terunduh " + namaAset + ", " + ukuran(n)
                        + ", tersimpan di " + tujuan.getAbsolutePath();
                status.setText(pesan); teksPanel(pesan); Ui.nadaSelesai(this);
            });
        });
    }

    // ---------- 4 buat repo ----------
    void menuBuatRepo() {
        if (!wajibLogin()) return;
        panelBaru("4. Buat repositori baru");
        EditText nama = kolomPanel("Nama repositori baru", "Huruf, angka, strip, garis bawah", "", false);
        EditText desk = kolomPanel("Keterangan (boleh kosong)", "Keterangan repo", "", false);
        CheckBox privat = Ui.centang(this, panel, "Repositori privat");
        CheckBox readme = Ui.centang(this, panel, "Buat README awal (repo tidak kosong)");
        tombolPanel("Buat repositori", v -> {
            String n = nama.getText().toString().trim();
            if (!MesinProyek.namaRepoSah(n)) {
                Ui.toast(this, "Nama repo tidak sah: hanya huruf, angka, titik, strip, garis bawah");
                return;
            }
            String badan = "{\"name\":" + GitHubApi.kutip(n)
                    + ",\"description\":" + GitHubApi.kutip(desk.getText().toString().trim())
                    + ",\"private\":" + privat.isChecked()
                    + ",\"auto_init\":" + readme.isChecked() + "}";
            latar("Membuat repositori " + n + "...", () -> {
                GitHubApi.Hasil h = GitHubApi.post(this, "/user/repos", badan);
                if (!h.ok()) { tampilError(h); return; }
                String penuh = GitHubApi.ambilString(h.isi, "full_name");
                String owner = GitHubApi.ambilString(GitHubApi.ambilMentah(h.isi, "owner"), "login");
                runOnUiThread(() -> {
                    teksPanel("Repositori " + penuh + " berhasil dibuat.");
                    tombolPanel("Buka " + penuh, v2 -> bukaRepo(owner, n));
                    Ui.nadaSelesai(this);
                });
            });
        });
    }

    // ---------- 5 Pages ----------
    void menuPages() {
        if (!wajibLogin()) return;
        panelBaru("5. Situs web (GitHub Pages)");
        EditText owner = kolomPanel("Pemilik repo (owner)", "Pemilik repo",
                Ui.prefs(this).getString("github_login", ""), false);
        EditText repo = kolomPanel("Nama repo", "Nama repo", "", false);
        tombolPanel("Lihat status situs web", v -> {
            String[] or = ambilOwnerRepo(owner, repo); if (or == null) return;
            latar("Memeriksa GitHub Pages...", () -> {
                GitHubApi.Hasil h = GitHubApi.get(this, jalurPages(or));
                if (!h.ok()) { tampilError(h); return; }
                String url = GitHubApi.ambilString(h.isi, "html_url");
                String st = GitHubApi.ambilString(h.isi, "status");
                runOnUiThread(() -> {
                    teksPanel("Situs web aktif: " + url + (st.isEmpty() ? "" : ", status " + st));
                    tombolPanel("Buka situs web di peramban", v2 -> bukaBrowser(url));
                    tombolPanel("Salin alamat situs web", v2 -> salin("Alamat situs web", url));
                });
            });
        });
        tombolPanel("Aktifkan situs web dari cabang main", v -> {
            String[] or = ambilOwnerRepo(owner, repo); if (or == null) return;
            latar("Mengaktifkan GitHub Pages...", () -> {
                GitHubApi.Hasil h = GitHubApi.post(this, jalurPages(or),
                        "{\"source\":{\"branch\":\"main\",\"path\":\"/\"}}");
                if (!h.ok()) { tampilError(h); return; }
                String url = GitHubApi.ambilString(h.isi, "html_url");
                runOnUiThread(() -> teksPanel("Situs web diaktifkan: " + url
                        + ". Tunggu beberapa menit sampai bisa dibuka."));
            });
        });
        tombolPanel("Nonaktifkan situs web", v -> {
            String[] or = ambilOwnerRepo(owner, repo); if (or == null) return;
            konfirmasi("Nonaktifkan GitHub Pages untuk " + or[0] + "/" + or[1] + "?", () ->
                    latar("Menonaktifkan GitHub Pages...", () -> {
                        GitHubApi.Hasil h = GitHubApi.hapus(this, jalurPages(or));
                        if (!h.ok()) { tampilError(h); return; }
                        runOnUiThread(() -> teksPanel("Situs web dinonaktifkan."));
                    }));
        });
    }
    String jalurPages(String[] or) {
        return "/repos/" + GitHubApi.seg(or[0]) + "/" + GitHubApi.seg(or[1]) + "/pages";
    }
    String[] ambilOwnerRepo(EditText owner, EditText repo) {
        String o = owner.getText().toString().trim(), r = repo.getText().toString().trim();
        if (o.isEmpty() || r.isEmpty()) { Ui.toast(this, "Isi pemilik dan nama repo"); return null; }
        return new String[]{o, r};
    }
    void konfirmasi(String pesan, Runnable ya) {
        new AlertDialog.Builder(this).setMessage(pesan)
                .setPositiveButton("Ya", (d, w) -> ya.run())
                .setNegativeButton("Batal", null).show();
    }

    // ---------- 8 pengaturan bangun ----------
    void menuPengaturanBangun() {
        panelBaru("8. Pengaturan bangun APK");
        EditText cabang = kolomPanel("Cabang untuk membangun (branch)", "main",
                Ui.prefs(this).getString("branch_bangun", "main"), false);
        String yamlTersimpan = Ui.prefs(this).getString("workflow_yaml", "");
        EditText yaml = kolomPanel("Isi workflow bangun APK (YAML)", "Workflow YAML",
                yamlTersimpan.isEmpty() ? MesinProyek.workflowYaml("aplikasi") : yamlTersimpan, true);
        tombolPanel("Simpan pengaturan bangun", v -> {
            Ui.prefs(this).edit()
                    .putString("branch_bangun", cabang.getText().toString().trim().isEmpty()
                            ? "main" : cabang.getText().toString().trim())
                    .putString("workflow_yaml", yaml.getText().toString()).apply();
            Ui.toast(this, "Pengaturan bangun tersimpan");
            teksPanel("Pengaturan bangun tersimpan. Workflow ini dipasang ke repo lewat menu 4 di dalam repo.");
            Ui.nadaSelesai(this);
        });
        tombolPanel("Pakai workflow bawaan PLA", v -> {
            yaml.setText(MesinProyek.workflowYaml("aplikasi"));
            Ui.toast(this, "Workflow bawaan dimuat, ketuk Simpan pengaturan bangun");
        });
    }

    // ---------- 9 tema ----------
    void menuTema() {
        panelBaru("9. Tema tampilan");
        String kini = Ui.prefs(this).getString("tema_tampilan", "sistem");
        teksPanel("Tema sekarang: " + namaTema(kini));
        for (String[] t : new String[][]{{"terang", "Tema Terang"}, {"gelap", "Tema Gelap"},
                {"sistem", "Tema Ikuti Sistem"}}) {
            tombolPanel(t[1], v -> {
                Ui.prefs(this).edit().putString("tema_tampilan", t[0]).apply();
                terapkanTema();
                teksPanel("Tema tersimpan: " + t[1] + " dan diterapkan di layar ini.");
                Ui.toast(this, t[1] + " tersimpan");
            });
        }
    }
    String namaTema(String t) {
        return "terang".equals(t) ? "Terang" : "gelap".equals(t) ? "Gelap" : "Ikuti Sistem";
    }
    /** Terapkan tema tersimpan ke layar ini (latar + warna teks). */
    void terapkanTema() {
        String t = Ui.prefs(this).getString("tema_tampilan", "sistem");
        boolean gelap = "gelap".equals(t) || ("sistem".equals(t)
                && (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES);
        int latarWarna = gelap ? Color.rgb(18, 18, 18) : Color.WHITE;
        int teksWarna = gelap ? Color.WHITE : Color.BLACK;
        isi.setBackgroundColor(latarWarna);
        warnai(isi, teksWarna);
    }
    void warnai(View v, int warna) {
        if (v instanceof TextView && !(v instanceof Button) && !(v instanceof EditText))
            ((TextView) v).setTextColor(warna);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) warnai(g.getChildAt(i), warna);
        }
    }

    // ---------- 11 pemakaian ----------
    void menuPemakaian() {
        if (!wajibLogin()) return;
        panelBaru("11. Pengaturan: Pemakaian, Limit & Langganan");
        latar("Memuat pemakaian dan limit GitHub...", () -> {
            GitHubApi.Hasil user = GitHubApi.get(this, "/user");
            GitHubApi.Hasil rate = GitHubApi.get(this, "/rate_limit");
            if (!user.ok()) { tampilError(user); return; }
            if (!rate.ok()) { tampilError(rate); return; }
            String login = GitHubApi.ambilString(user.isi, "login");
            String paket = GitHubApi.ambilString(GitHubApi.ambilMentah(user.isi, "plan"), "name");
            long repoPublik = GitHubApi.ambilAngka(user.isi, "public_repos", 0);
            long repoPrivat = GitHubApi.ambilAngka(user.isi, "total_private_repos", 0);
            String core = GitHubApi.ambilMentah(GitHubApi.ambilMentah(rate.isi, "resources"), "core");
            String search = GitHubApi.ambilMentah(GitHubApi.ambilMentah(rate.isi, "resources"), "search");
            long sisa = GitHubApi.ambilAngka(core, "remaining", 0);
            long batas = GitHubApi.ambilAngka(core, "limit", 0);
            long reset = GitHubApi.ambilAngka(core, "reset", 0);
            long sisaCari = GitHubApi.ambilAngka(search, "remaining", 0);
            long batasCari = GitHubApi.ambilAngka(search, "limit", 0);
            String jamReset = new SimpleDateFormat("HH:mm", Locale.US)
                    .format(new Date(reset * 1000L));
            runOnUiThread(() -> {
                teksPanel("Akun: " + login);
                teksPanel("Langganan/paket: " + (paket.isEmpty() ? "tidak terbaca dari GitHub" : paket));
                teksPanel("Repositori publik: " + repoPublik + ", privat: " + repoPrivat);
                teksPanel("Limit API utama: sisa " + sisa + " dari " + batas
                        + " panggilan, reset pukul " + jamReset);
                teksPanel("Limit pencarian: sisa " + sisaCari + " dari " + batasCari + " per menit");
                teksPanel("Catatan jujur: menit GitHub Actions dan penyimpanan paket tidak "
                        + "diberikan GitHub lewat token biasa, jadi tidak ditampilkan di sini. "
                        + "Lihat di web GitHub menu Settings, Billing.");
                tombolPanel("Buka halaman billing GitHub di peramban",
                        v -> bukaBrowser("https://github.com/settings/billing"));
            });
        });
    }

    // ---------- 12 asisten ----------
    void menuAsisten() {
        panelBaru("12. Asisten AI (tanpa kunci API)");
        AsistenAi.tampilkan(this, panel, penampilAi(),
                "Kamu asisten di dalam aplikasi PLA Manajer (pembuat aplikasi berbasis "
                        + "GitHub). Jawab Bahasa Indonesia, singkat, jelas, ramah untuk "
                        + "pengguna tunanetra (tanpa tabel rumit).", 77);
    }
    AsistenAi.Penampil penampilAi() {
        return new AsistenAi.Penampil() {
            public void teks(String t) { teksPanel(t); }
            public EditText kolom(String label, String petunjuk, boolean banyak) {
                return kolomPanel(label, petunjuk, "", banyak);
            }
            public void tombol(String label, View.OnClickListener klik) {
                tombolPanel(label, klik);
            }
        };
    }
    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        AsistenAi.hasilSuara(this, kode, hasil, data, 77);
    }

    // ---------- 13 keluar ----------
    void menuKeluar() {
        panelBaru("13. Keluar akun");
        if (!GitHubApi.sudahLogin(this)) {
            teksPanel("Belum ada akun yang masuk di HP ini.");
            return;
        }
        String login = Ui.prefs(this).getString("github_login", "");
        teksPanel("Keluar akan menghapus token dari HP ini"
                + (login.isEmpty() ? "" : " (akun " + login + ")")
                + ". Repositori di GitHub tidak ikut terhapus.");
        tombolPanel("Keluar akun, hapus token dari HP ini", v ->
                konfirmasi("Keluar akun dan hapus token dari HP ini?", () -> {
                    Ui.prefs(this).edit().remove("github_token").remove("github_login").apply();
                    status.setText("Sudah keluar. Token terhapus dari HP ini.");
                    teksPanel("Sudah keluar akun. Untuk masuk lagi, tempel token dan ketuk Simpan & Login.");
                    Ui.toast(this, "Sudah keluar akun");
                }));
    }
}
