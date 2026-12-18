package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinProyek;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

/** Detail repo: 40 menu persis pla-Manager lama, urutan sama.
 *  Nyata lewat GitHub REST API + lokal; bila API menolak, sebab ditampilkan. */
public class RepoDetailActivity extends Activity {
    String owner = "", repo = "";
    String cabangBawaan = "main";
    LinearLayout isi, panel;
    TextView status, judulView;
    long rilisTerakhirId = -1;
    String rilisTerakhirTag = "";

    interface PilihBerkas { void terima(String nama, byte[] data); }
    PilihBerkas aksiPilihBerkas;
    interface KerjaApi { void jalan() throws Exception; }

    static final String[] MENU = {
            "1. Buka berkas", "2. Tambah berkas (ketik teks)",
            "3. Pindah Arah / Unggah berkas dari HP", "4. Bangun APK dari repo ini",
            "5. Cek status pembangunan APK", "6. Riwayat pembangunan",
            "7. Unduh APK terbaru", "8. Lihat workflow dan log", "9. Hapus artefak",
            "10. Lindungi dari tanda tangan ulang", "11. Kunci terikat tanda tangan",
            "12. Buat rilis & unggah APK", "13. Daftar rilis & hapus rilis",
            "14. Riwayat commit (lihat & kembalikan)", "15. Secrets dan Variables",
            "16. Info repositori", "17. Unduh repositori (ZIP)",
            "18. Ubah status privasi", "19. Ganti nama repositori",
            "20. Salin tautan repositori", "21. Bagikan tautan repositori",
            "22. Situs web (GitHub Pages)", "23. Tautan repositori (lihat & salin)",
            "24. Hapus repositori", "25. Duplikat repositori (fork)",
            "26. Pratinjau ikon & nama aplikasi", "27. Pulihkan proyek dari ZIP cadangan",
            "28. Antrean pembuatan", "29. Atur nama paket & versi aplikasi",
            "30. Unggah & potong ikon aplikasi", "31. Atur izin aplikasi",
            "32. Daftar cabang (branch)", "33. Tanda tangan aplikasi (status)",
            "34. Jadwalkan pembuatan", "35. Workflow Profesional (bertahap, varian, cache, lingkungan)",
            "36. Bandingkan Dua Build", "37. Alat Profesional (laporan, audit, versi, arsip, draf)",
            "38. Asisten AI Proyek (tanpa kunci API)", "39. Kunci Proyek dengan PIN",
            "40. Unggah Folder Proyek ke Repo"};

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        owner = nilaiExtra("owner");
        repo = nilaiExtra("repo");
        if ((owner.isEmpty() || repo.isEmpty())) {
            String penuh = nilaiExtra("full_name");
            int garis = penuh.indexOf('/');
            if (garis > 0) { owner = penuh.substring(0, garis); repo = penuh.substring(garis + 1); }
        }
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        if (owner.isEmpty() || repo.isEmpty()) {
            Ui.judul(this, isi, "Repositori");
            Ui.teks(this, isi, "Repo tidak disebutkan. Buka repo dari menu 1. Repositori saya di PLA GitHub.");
            return;
        }
        String hashPin = Ui.prefs(this).getString(kunciPin(), "");
        if (!hashPin.isEmpty()) tampilKunciPin();
        else tampilUtama();
    }
    String nilaiExtra(String kunci) {
        String v = getIntent() == null ? null : getIntent().getStringExtra(kunci);
        return v == null ? "" : v.trim();
    }
    String kunciPin() { return "pin_hash_" + owner + "/" + repo; }
    String kunciGaramPin() { return "pin_garam_" + owner + "/" + repo; }

    void tampilKunciPin() {
        isi.removeAllViews();
        Ui.judul(this, isi, owner + "/" + repo);
        Ui.teks(this, isi, "Proyek ini dikunci PIN. Masukkan PIN untuk membuka 40 menu repo.");
        EditText pin = new EditText(this);
        pin.setContentDescription("Kolom PIN proyek");
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        isi.addView(pin);
        Ui.tombol(this, isi, "Buka kunci proyek", v -> {
            String garam = Ui.prefs(this).getString(kunciGaramPin(), "");
            String hash = Ui.prefs(this).getString(kunciPin(), "");
            if (MesinProyek.pinCocok(pin.getText().toString(), garam, hash)) tampilUtama();
            else Ui.toast(this, "PIN salah");
        });
    }

    void tampilUtama() {
        isi.removeAllViews();
        judulView = Ui.judul(this, isi, owner + "/" + repo);
        status = Ui.teks(this, isi, GitHubApi.sudahLogin(this)
                ? "Ketuk menu di bawah. Hasil tampil di bawah daftar menu."
                : "Belum masuk GitHub. Menu salin/bagikan/tautan tetap bisa, menu API butuh token di PLA GitHub.");
        for (int i = 0; i < MENU.length; i++) {
            final int nomor = i + 1;
            Ui.tombol(this, isi, MENU[i], v -> bukaMenu(nomor));
        }
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        isi.addView(panel);
        // cabang bawaan + pengingat jadwal yang sudah lewat
        if (GitHubApi.sudahLogin(this)) new Thread(() -> {
            try {
                GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo());
                if (h.ok()) {
                    String cb = GitHubApi.ambilString(h.isi, "default_branch");
                    if (!cb.isEmpty()) cabangBawaan = cb;
                }
            } catch (Exception ignored) {}
        }).start();
        String jadwal = Ui.prefs(this).getString("jadwal_" + owner + "/" + repo, "");
        if (!jadwal.isEmpty()) {
            try {
                Date waktu = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(jadwal);
                if (waktu != null && waktu.before(new Date()))
                    status.setText("Jadwal pembuatan " + jadwal + " sudah lewat. "
                            + "Buka menu 34 untuk menjalankan sekarang.");
            } catch (Exception ignored) {}
        }
    }

    // ---------- pembantu umum ----------
    String jalurRepo() {
        return "/repos/" + GitHubApi.seg(owner) + "/" + GitHubApi.seg(repo);
    }
    String tautanWeb() { return "https://github.com/" + owner + "/" + repo; }
    File folderPlaProjects() {
        File f = new File(Environment.getExternalStorageDirectory(), "PlaProjects");
        f.mkdirs();
        return f;
    }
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
        if (banyakBaris) { e.setMinLines(6); e.setGravity(android.view.Gravity.TOP); }
        panel.addView(e, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }
    Button tombolPanel(String label, View.OnClickListener klik) {
        return Ui.tombol(this, panel, label, klik);
    }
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
            status.setText(pesan); teksPanel(pesan); Ui.toast(this, pesan);
        });
    }
    void tampilPesan(String pesan) {
        runOnUiThread(() -> { status.setText(pesan); teksPanel(pesan); Ui.toast(this, pesan); });
    }
    boolean wajibLogin() {
        if (GitHubApi.sudahLogin(this)) return true;
        panelBaru("Belum masuk GitHub");
        teksPanel("Menu ini butuh token GitHub. Kembali ke PLA GitHub, tempel token, ketuk Simpan & Login.");
        return false;
    }
    void konfirmasi(String pesan, Runnable ya) {
        new AlertDialog.Builder(this).setMessage(pesan)
                .setPositiveButton("Ya", (d, w) -> ya.run())
                .setNegativeButton("Batal", null).show();
    }
    void salin(String label, String teks) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, teks));
        Ui.toast(this, label + " tersalin");
        status.setText(label + " tersalin: " + teks);
    }
    void bukaBrowser(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { Ui.toast(this, "Tidak ada peramban untuk membuka " + url); }
    }
    static String ukuran(long b) {
        if (b < 1024) return b + " byte";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        return String.format(Locale.US, "%.1f MB", b / 1048576.0);
    }
    static String tanggalRapi(String iso) {
        if (iso == null || iso.isEmpty()) return "";
        try {
            SimpleDateFormat masuk = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            masuk.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = masuk.parse(iso);
            return new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("id", "ID")).format(d);
        } catch (Exception e) { return iso; }
    }
    static long epochIso(String iso) {
        try {
            SimpleDateFormat masuk = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            masuk.setTimeZone(TimeZone.getTimeZone("UTC"));
            return masuk.parse(iso).getTime();
        } catch (Exception e) { return 0; }
    }

    /** Unggah/timpa satu berkas lewat contents API. Null bila berhasil,
     *  selain itu pesan error Indonesia. Panggil dari utas latar. */
    String unggahBerkasRepo(String path, byte[] data, String pesanCommit) throws Exception {
        String jalur = jalurRepo() + "/contents/" + GitHubApi.pathRepo(path);
        String sha = "";
        GitHubApi.Hasil cek = GitHubApi.get(this, jalur);
        if (cek.ok() && cek.isi.trim().startsWith("{"))
            sha = GitHubApi.ambilString(cek.isi, "sha");
        String badan = "{\"message\":" + GitHubApi.kutip(pesanCommit)
                + ",\"content\":" + GitHubApi.kutip(GitHubApi.base64(data))
                + (sha.isEmpty() ? "" : ",\"sha\":" + GitHubApi.kutip(sha)) + "}";
        GitHubApi.Hasil h = GitHubApi.put(this, jalur, badan);
        return h.ok() ? null : h.pesanError();
    }
    /** Isi teks berkas repo; null + error di [1] bila gagal. Utas latar. */
    String[] ambilBerkasTeks(String path) throws Exception {
        GitHubApi.Hasil h = GitHubApi.get(this,
                jalurRepo() + "/contents/" + GitHubApi.pathRepo(path));
        if (!h.ok()) return new String[]{null, h.pesanError(), ""};
        if (h.isi.trim().startsWith("["))
            return new String[]{null, path + " adalah folder, bukan berkas.", ""};
        String isiTeks = GitHubApi.isiBerkasTeks(h.isi);
        String sha = GitHubApi.ambilString(h.isi, "sha");
        if (isiTeks.isEmpty() && GitHubApi.ambilAngka(h.isi, "size", 0) > 1024 * 1024)
            return new String[]{null, "Berkas " + path + " terlalu besar untuk dibaca lewat contents API "
                    + "(batas GitHub 1 MB untuk isi). Unduh repo sebagai ZIP lewat menu 17.", sha};
        return new String[]{isiTeks, null, sha};
    }
    void unduhKePlaProjects(String jalurAtauUrl, String namaBerkas) {
        latar("Mengunduh " + namaBerkas + "...", () -> {
            File tujuan = new File(folderPlaProjects(), namaBerkas);
            long n = GitHubApi.unduhKeBerkas(this, jalurAtauUrl, tujuan);
            tampilPesan("Terunduh " + namaBerkas + ", " + ukuran(n)
                    + ", tersimpan di " + tujuan.getAbsolutePath());
            runOnUiThread(() -> Ui.nadaSelesai(this));
        });
    }
    void pilihBerkasDariHp(PilihBerkas aksi) {
        aksiPilihBerkas = aksi;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(i, 51); }
        catch (Exception e) { Ui.toast(this, "Pemilih berkas tidak tersedia: " + e.getMessage()); }
    }
    void hasilPilihBerkas(int req, int res, Intent data) {
        if (req != 51 || res != RESULT_OK || data == null || data.getData() == null
                || aksiPilihBerkas == null) return;
        Uri uri = data.getData();
        PilihBerkas aksi = aksiPilihBerkas;
        aksiPilihBerkas = null;
        new Thread(() -> {
            try {
                String nama = "berkas";
                try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (idx >= 0 && c.getString(idx) != null) nama = c.getString(idx);
                    }
                }
                byte[] isiBerkas;
                try (InputStream in = getContentResolver().openInputStream(uri);
                     ByteArrayOutputStream o = new ByteArrayOutputStream()) {
                    if (in == null) throw new IOException("Berkas tidak bisa dibaca");
                    byte[] buf = new byte[16384]; int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                    isiBerkas = o.toByteArray();
                }
                String namaAkhir = nama;
                runOnUiThread(() -> aksi.terima(namaAkhir, isiBerkas));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal membaca berkas: " + e.getMessage()));
            }
        }).start();
    }

    void bukaMenu(int nomor) {
        switch (nomor) {
            case 1: menuBukaBerkas(""); break;
            case 2: menuTambahBerkas(); break;
            case 3: menuUnggahDariHp(); break;
            case 4: menuBangunApk(); break;
            case 5: menuStatusBangun(); break;
            case 6: menuRiwayatBangun(); break;
            case 7: menuUnduhApkTerbaru(); break;
            case 8: menuWorkflowLog(); break;
            case 9: menuHapusArtefak(); break;
            case 10: menuLindungiTandaTangan(); break;
            case 11: menuKunciTandaTangan(); break;
            case 12: menuBuatRilis(); break;
            case 13: menuDaftarRilis(); break;
            case 14: menuRiwayatCommit(); break;
            case 15: menuSecretsVariables(); break;
            case 16: menuInfoRepo(); break;
            case 17:
                if (!wajibLogin()) return;
                panelBaru(MENU[16]);
                teksPanel("Mengunduh seluruh repo sebagai ZIP ke PlaProjects.");
                unduhKePlaProjects(jalurRepo() + "/zipball/" + GitHubApi.seg(cabangBawaan),
                        repo + ".zip");
                break;
            case 18: menuPrivasi(); break;
            case 19: menuGantiNama(); break;
            case 20:
                panelBaru(MENU[19]);
                salin("Tautan repositori", tautanWeb());
                teksPanel("Tautan tersalin: " + tautanWeb());
                break;
            case 21: {
                panelBaru(MENU[20]);
                Intent kirim = new Intent(Intent.ACTION_SEND);
                kirim.setType("text/plain");
                kirim.putExtra(Intent.EXTRA_TEXT, tautanWeb());
                startActivity(Intent.createChooser(kirim, "Bagikan tautan repositori"));
                break;
            }
            case 22: menuPages(); break;
            case 23: menuTautan(); break;
            case 24: menuHapusRepo(); break;
            case 25: menuFork(); break;
            case 26: menuPratinjau(); break;
            case 27: menuPulihkanZip(); break;
            case 28: menuAntrean(); break;
            case 29: menuPaketVersi(); break;
            case 30: menuIkon(); break;
            case 31: menuIzin(); break;
            case 32: menuCabang(); break;
            case 33: menuStatusTandaTangan(); break;
            case 34: menuJadwal(); break;
            case 35: menuWorkflowProfesional(); break;
            case 36: menuBandingkanBuild(); break;
            case 37: menuAlatProfesional(); break;
            case 38: menuAsistenProyek(); break;
            case 39: menuPin(); break;
            case 40: menuUnggahFolder(); break;
        }
    }

    // ---------- 1 buka berkas ----------
    void menuBukaBerkas(String pathAwal) {
        if (!wajibLogin()) return;
        panelBaru(MENU[0] + (pathAwal.isEmpty() ? " (akar repo)" : ": " + pathAwal));
        EditText kolomPath = kolomPanel("Path folder/berkas (kosong = akar repo)",
                "Contoh: app/src/main", pathAwal, false);
        tombolPanel("Tampilkan isi path ini", v -> muatIsiPath(kolomPath.getText().toString().trim()));
        if (!pathAwal.isEmpty())
            tombolPanel("Naik ke folder atas", v -> {
                int garis = pathAwal.lastIndexOf('/');
                menuBukaBerkas(garis < 0 ? "" : pathAwal.substring(0, garis));
            });
        muatIsiPath(pathAwal);
    }
    void muatIsiPath(String path) {
        latar("Memuat isi " + (path.isEmpty() ? "akar repo" : path) + "...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/contents/"
                    + GitHubApi.pathRepo(path));
            if (!h.ok()) { tampilError(h); return; }
            if (h.isi.trim().startsWith("[")) {
                List<String> entri = GitHubApi.objekArray(h.isi);
                runOnUiThread(() -> {
                    teksPanel(entri.size() + " isi di " + (path.isEmpty() ? "akar repo" : path)
                            + ". Ketuk folder untuk masuk, ketuk berkas untuk pilihan.");
                    for (String e : entri) {
                        String nama = GitHubApi.ambilString(e, "name");
                        String tipe = GitHubApi.ambilString(e, "type");
                        String p = GitHubApi.ambilString(e, "path");
                        long uk = GitHubApi.ambilAngka(e, "size", 0);
                        if ("dir".equals(tipe))
                            tombolPanel("Folder " + nama, v -> menuBukaBerkas(p));
                        else
                            tombolPanel("Berkas " + nama + ", " + ukuran(uk),
                                    v -> pilihanBerkas(p, GitHubApi.ambilString(e, "sha")));
                    }
                });
            } else {
                runOnUiThread(() -> pilihanBerkas(path, GitHubApi.ambilString(h.isi, "sha")));
            }
        });
    }
    void pilihanBerkas(String path, String sha) {
        teksPanel("Berkas dipilih: " + path);
        tombolPanel("Lihat isi " + path, v -> latar("Memuat isi " + path + "...", () -> {
            String[] hasil = ambilBerkasTeks(path);
            if (hasil[0] == null) { tampilPesan(hasil[1]); return; }
            runOnUiThread(() -> {
                teksPanel("Isi " + path + ":");
                teksPanel(hasil[0].isEmpty() ? "(berkas kosong)" : hasil[0]);
            });
        }));
        tombolPanel("Simpan " + path + " ke PlaProjects", v -> latar("Mengunduh " + path + "...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/contents/"
                    + GitHubApi.pathRepo(path));
            if (!h.ok()) { tampilError(h); return; }
            byte[] data = GitHubApi.dariBase64(GitHubApi.ambilString(h.isi, "content"));
            String nama = path.substring(path.lastIndexOf('/') + 1);
            File tujuan = new File(folderPlaProjects(), nama);
            Files.write(tujuan.toPath(), data);
            tampilPesan("Tersimpan di " + tujuan.getAbsolutePath() + ", " + ukuran(data.length));
        }));
        tombolPanel("Hapus berkas " + path + " dari repo", v ->
                konfirmasi("Hapus berkas " + path + " dari repo? Ini membuat commit penghapusan.", () ->
                        latar("Menghapus " + path + "...", () -> {
                            String shaPakai = sha;
                            if (shaPakai == null || shaPakai.isEmpty()) {
                                GitHubApi.Hasil cek = GitHubApi.get(this, jalurRepo()
                                        + "/contents/" + GitHubApi.pathRepo(path));
                                if (!cek.ok()) { tampilError(cek); return; }
                                shaPakai = GitHubApi.ambilString(cek.isi, "sha");
                            }
                            GitHubApi.Hasil h = GitHubApi.minta(this, "DELETE",
                                    jalurRepo() + "/contents/" + GitHubApi.pathRepo(path),
                                    "{\"message\":" + GitHubApi.kutip("Hapus " + path)
                                            + ",\"sha\":" + GitHubApi.kutip(shaPakai) + "}");
                            if (!h.ok()) { tampilError(h); return; }
                            tampilPesan("Berkas " + path + " terhapus dari repo.");
                        })));
    }

    // ---------- 2 tambah berkas ketik ----------
    void menuTambahBerkas() {
        if (!wajibLogin()) return;
        panelBaru(MENU[1]);
        EditText path = kolomPanel("Path berkas di repo", "Contoh: catatan.txt atau docs/baca.txt", "", false);
        EditText isiBerkas = kolomPanel("Isi berkas (ketik teks)", "Isi berkas", "", true);
        EditText pesan = kolomPanel("Pesan commit", "Tambah berkas", "Tambah berkas dari PLA", false);
        tombolPanel("Unggah berkas teks ke repo", v -> {
            String p = path.getText().toString().trim();
            if (p.isEmpty()) { Ui.toast(this, "Isi path berkas dulu"); return; }
            latar("Mengunggah " + p + "...", () -> {
                String err = unggahBerkasRepo(p,
                        isiBerkas.getText().toString().getBytes(StandardCharsets.UTF_8),
                        pesan.getText().toString().trim().isEmpty()
                                ? "Tambah " + p : pesan.getText().toString().trim());
                if (err != null) tampilPesan("Gagal mengunggah " + p + ": " + err);
                else { tampilPesan("Berkas " + p + " terunggah ke repo."); runOnUiThread(() -> Ui.nadaSelesai(this)); }
            });
        });
    }

    // ---------- 3 unggah dari HP ----------
    void menuUnggahDariHp() {
        if (!wajibLogin()) return;
        panelBaru(MENU[2]);
        teksPanel("Pilih berkas dari HP, lalu berkas diunggah ke repo ini. "
                + "Berkas lama dengan path sama akan ditimpa (commit baru).");
        EditText folder = kolomPanel("Folder tujuan di repo (boleh kosong = akar)",
                "Contoh: app/src/main/assets", "", false);
        tombolPanel("Pilih berkas dari HP lalu unggah", v -> pilihBerkasDariHp((nama, data) -> {
            String f = folder.getText().toString().trim();
            String path = f.isEmpty() ? nama : f.replaceAll("/+$", "") + "/" + nama;
            latar("Mengunggah " + path + " (" + ukuran(data.length) + ")...", () -> {
                String err = unggahBerkasRepo(path, data, "Unggah " + path + " dari HP");
                if (err != null) tampilPesan("Gagal mengunggah " + path + ": " + err);
                else { tampilPesan("Berkas " + path + " terunggah, " + ukuran(data.length) + "."); runOnUiThread(() -> Ui.nadaSelesai(this)); }
            });
        }));
    }

    // ---------- 4 bangun APK ----------
    void menuBangunApk() {
        if (!wajibLogin()) return;
        panelBaru(MENU[3]);
        EditText cabang = kolomPanel("Cabang yang dibangun (branch)", "main",
                Ui.prefs(this).getString("branch_bangun", cabangBawaan), false);
        teksPanel("Pilih workflow yang akan dijalankan. Bila belum ada workflow bangun APK, "
                + "pasang dulu workflow dari pengaturan bangun (menu 8 PLA GitHub) atau bawaan PLA.");
        tombolPanel("Tampilkan workflow repo ini", v -> latar("Memuat workflow...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/actions/workflows");
            if (!h.ok()) { tampilError(h); return; }
            List<String> wfs = GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "workflows"));
            runOnUiThread(() -> {
                if (wfs.isEmpty()) teksPanel("Repo ini belum punya workflow. Ketuk Pasang workflow bangun APK di bawah.");
                for (String wf : wfs) {
                    long id = GitHubApi.ambilAngka(wf, "id", 0);
                    String nama = GitHubApi.ambilString(wf, "name");
                    String path = GitHubApi.ambilString(wf, "path");
                    String keadaan = GitHubApi.ambilString(wf, "state");
                    tombolPanel("Jalankan workflow " + nama + " (" + path + ", " + keadaan + ")",
                            v2 -> jalankanWorkflow(id, nama, cabang.getText().toString().trim()));
                }
            });
        }));
        tombolPanel("Pasang workflow bangun APK ke repo ini", v -> {
            String yaml = Ui.prefs(this).getString("workflow_yaml", "");
            if (yaml.isEmpty()) yaml = MesinProyek.workflowYaml(repo);
            final String yamlAkhir = yaml;
            konfirmasi("Pasang/timpa .github/workflows/bangun-apk.yml di repo ini?", () ->
                    latar("Memasang workflow bangun APK...", () -> {
                        String err = unggahBerkasRepo(".github/workflows/bangun-apk.yml",
                                yamlAkhir.getBytes(StandardCharsets.UTF_8),
                                "Pasang workflow bangun APK dari PLA");
                        if (err != null) tampilPesan("Gagal memasang workflow: " + err);
                        else tampilPesan("Workflow bangun APK terpasang. Ketuk Tampilkan workflow repo ini, "
                                + "lalu Jalankan. Catatan: GitHub kadang butuh beberapa detik mengenali workflow baru.");
                    }));
        });
    }
    void jalankanWorkflow(long id, String nama, String cabang) {
        String ref = cabang.isEmpty() ? cabangBawaan : cabang;
        latar("Menjalankan workflow " + nama + " di cabang " + ref + "...", () -> {
            GitHubApi.Hasil h = GitHubApi.post(this,
                    jalurRepo() + "/actions/workflows/" + id + "/dispatches",
                    "{\"ref\":" + GitHubApi.kutip(ref) + "}");
            if (!h.ok()) { tampilError(h); return; }
            tampilPesan("Workflow " + nama + " dijalankan di cabang " + ref
                    + ". Cek menu 5 untuk statusnya.");
            runOnUiThread(() -> Ui.nadaSelesai(this));
        });
    }

    // ---------- 5 status, 6 riwayat, 8 workflow & log ----------
    List<String> muatRuns(int jumlah) throws Exception {
        GitHubApi.Hasil h = GitHubApi.get(this,
                jalurRepo() + "/actions/runs?per_page=" + jumlah);
        if (!h.ok()) throw new IOException(h.pesanError());
        return GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "workflow_runs"));
    }
    String labelRun(String run) {
        long nomor = GitHubApi.ambilAngka(run, "run_number", 0);
        String nama = GitHubApi.ambilString(run, "name");
        String statusRun = GitHubApi.ambilString(run, "status");
        String kesimpulan = GitHubApi.ambilString(run, "conclusion");
        String cabang = GitHubApi.ambilString(run, "head_branch");
        String dibuat = tanggalRapi(GitHubApi.ambilString(run, "created_at"));
        return "Pembangunan #" + nomor + " " + nama + ", status " + statusRun
                + (kesimpulan.isEmpty() ? "" : ", hasil " + kesimpulan)
                + ", cabang " + cabang + ", " + dibuat;
    }
    void menuStatusBangun() {
        if (!wajibLogin()) return;
        panelBaru(MENU[4]);
        latar("Memuat status pembangunan terbaru...", () -> {
            List<String> runs = muatRuns(5);
            runOnUiThread(() -> {
                if (runs.isEmpty()) { teksPanel("Belum ada pembangunan. Jalankan lewat menu 4."); return; }
                teksPanel("Pembangunan terbaru: " + labelRun(runs.get(0)));
                for (String run : runs) teksPanel(labelRun(run));
                tombolPanel("Segarkan status", v -> menuStatusBangun());
            });
        });
    }
    void menuRiwayatBangun() {
        if (!wajibLogin()) return;
        panelBaru(MENU[5]);
        latar("Memuat riwayat pembangunan...", () -> {
            List<String> runs = muatRuns(20);
            runOnUiThread(() -> {
                teksPanel(runs.size() + " pembangunan terakhir. Ketuk untuk langkah-langkahnya.");
                for (String run : runs) {
                    long id = GitHubApi.ambilAngka(run, "id", 0);
                    tombolPanel(labelRun(run), v -> tampilJobs(id));
                }
            });
        });
    }
    void tampilJobs(long runId) {
        latar("Memuat langkah pembangunan " + runId + "...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/actions/runs/" + runId + "/jobs");
            if (!h.ok()) { tampilError(h); return; }
            List<String> jobs = GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "jobs"));
            runOnUiThread(() -> {
                teksPanel("Langkah pembangunan " + runId + ":");
                for (String job : jobs) {
                    teksPanel("Pekerjaan " + GitHubApi.ambilString(job, "name")
                            + ", status " + GitHubApi.ambilString(job, "status")
                            + ", hasil " + GitHubApi.ambilString(job, "conclusion"));
                    for (String langkah : GitHubApi.objekArray(GitHubApi.ambilMentah(job, "steps")))
                        teksPanel("- " + GitHubApi.ambilString(langkah, "name")
                                + ": " + GitHubApi.ambilString(langkah, "status")
                                + " " + GitHubApi.ambilString(langkah, "conclusion"));
                }
                tombolPanel("Unduh log pembangunan ini (ZIP) ke PlaProjects",
                        v -> unduhKePlaProjects(jalurRepo() + "/actions/runs/" + runId + "/logs",
                                repo + "-log-" + runId + ".zip"));
            });
        });
    }
    void menuWorkflowLog() {
        if (!wajibLogin()) return;
        panelBaru(MENU[7]);
        latar("Memuat workflow dan pembangunan...", () -> {
            GitHubApi.Hasil hw = GitHubApi.get(this, jalurRepo() + "/actions/workflows");
            if (!hw.ok()) { tampilError(hw); return; }
            List<String> wfs = GitHubApi.objekArray(GitHubApi.ambilMentah(hw.isi, "workflows"));
            List<String> runs = muatRuns(10);
            runOnUiThread(() -> {
                teksPanel(wfs.size() + " workflow:");
                for (String wf : wfs)
                    teksPanel("- " + GitHubApi.ambilString(wf, "name") + " ("
                            + GitHubApi.ambilString(wf, "path") + ", "
                            + GitHubApi.ambilString(wf, "state") + ")");
                teksPanel("Pembangunan terakhir, ketuk untuk langkah dan log:");
                for (String run : runs) {
                    long id = GitHubApi.ambilAngka(run, "id", 0);
                    tombolPanel(labelRun(run), v -> tampilJobs(id));
                }
            });
        });
    }

    // ---------- 7 unduh APK terbaru ----------
    void menuUnduhApkTerbaru() {
        if (!wajibLogin()) return;
        panelBaru(MENU[6]);
        latar("Mencari APK terbaru dari rilis dan artefak...", () -> {
            GitHubApi.Hasil hr = GitHubApi.get(this, jalurRepo() + "/releases?per_page=5");
            List<String> rilis = hr.ok() ? GitHubApi.objekArray(hr.isi) : new ArrayList<>();
            GitHubApi.Hasil ha = GitHubApi.get(this, jalurRepo() + "/actions/artifacts?per_page=10");
            List<String> artefak = ha.ok()
                    ? GitHubApi.objekArray(GitHubApi.ambilMentah(ha.isi, "artifacts"))
                    : new ArrayList<>();
            runOnUiThread(() -> {
                boolean ada = false;
                for (String rel : rilis) {
                    String tag = GitHubApi.ambilString(rel, "tag_name");
                    for (String aset : GitHubApi.objekArray(GitHubApi.ambilMentah(rel, "assets"))) {
                        String nama = GitHubApi.ambilString(aset, "name");
                        if (!nama.toLowerCase(Locale.US).endsWith(".apk")) continue;
                        ada = true;
                        String url = GitHubApi.ambilString(aset, "url");
                        long uk = GitHubApi.ambilAngka(aset, "size", 0);
                        tombolPanel("Unduh APK rilis " + tag + ": " + nama + ", " + ukuran(uk),
                                v -> unduhKePlaProjects(url, nama));
                    }
                }
                for (String art : artefak) {
                    if (GitHubApi.ambilBoolean(art, "expired", false)) continue;
                    ada = true;
                    long id = GitHubApi.ambilAngka(art, "id", 0);
                    String nama = GitHubApi.ambilString(art, "name");
                    long uk = GitHubApi.ambilAngka(art, "size_in_bytes", 0);
                    tombolPanel("Unduh artefak " + nama + " (ZIP berisi APK), " + ukuran(uk),
                            v -> unduhKePlaProjects(jalurRepo() + "/actions/artifacts/" + id + "/zip",
                                    nama + ".zip"));
                }
                if (!ada) teksPanel("Belum ada APK di rilis maupun artefak. Bangun dulu lewat menu 4, "
                        + "atau buat rilis lewat menu 12.");
            });
        });
    }

    // ---------- 9 hapus artefak ----------
    void menuHapusArtefak() {
        if (!wajibLogin()) return;
        panelBaru(MENU[8]);
        latar("Memuat artefak...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/actions/artifacts?per_page=30");
            if (!h.ok()) { tampilError(h); return; }
            List<String> artefak = GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "artifacts"));
            runOnUiThread(() -> {
                teksPanel(artefak.size() + " artefak. Ketuk Hapus pada artefak yang mau dibuang.");
                for (String art : artefak) {
                    long id = GitHubApi.ambilAngka(art, "id", 0);
                    String nama = GitHubApi.ambilString(art, "name");
                    long uk = GitHubApi.ambilAngka(art, "size_in_bytes", 0);
                    boolean kedaluwarsa = GitHubApi.ambilBoolean(art, "expired", false);
                    tombolPanel("Hapus artefak " + nama + ", " + ukuran(uk)
                            + (kedaluwarsa ? ", sudah kedaluwarsa" : ""), v ->
                            konfirmasi("Hapus artefak " + nama + "? Tidak bisa dikembalikan.", () ->
                                    latar("Menghapus artefak " + nama + "...", () -> {
                                        GitHubApi.Hasil hd = GitHubApi.hapus(this,
                                                jalurRepo() + "/actions/artifacts/" + id);
                                        if (!hd.ok()) { tampilError(hd); return; }
                                        tampilPesan("Artefak " + nama + " terhapus.");
                                    })));
                }
            });
        });
    }

    // ---------- 10 lindungi tanda tangan ulang, 11 kunci terikat ----------
    String kunciSidikJari() { return "sidik_jari_" + owner + "/" + repo; }
    void menuLindungiTandaTangan() {
        panelBaru(MENU[9]);
        teksPanel("Jujur: GitHub dan aplikasi ini tidak bisa mencegah orang menandatangani ulang "
                + "APK yang sudah mereka unduh. Perlindungan nyata: kunci penandatangan (keystore) "
                + "tetap rahasia, dan sidik jari SHA-256 sertifikat Anda dicatat supaya APK asli "
                + "bisa dibedakan dari APK palsu hasil tanda tangan ulang.");
        String sidik = Ui.prefs(this).getString(kunciSidikJari(), "");
        teksPanel(sidik.isEmpty() ? "Sidik jari sertifikat belum dicatat untuk repo ini."
                : "Sidik jari sertifikat tercatat: " + sidik);
        EditText kolomSidik = kolomPanel("Sidik jari SHA-256 sertifikat Anda",
                "Contoh: AB:CD:...", sidik, false);
        tombolPanel("Simpan sidik jari sertifikat", v -> {
            Ui.prefs(this).edit().putString(kunciSidikJari(),
                    kolomSidik.getText().toString().trim()).apply();
            teksPanel("Sidik jari tersimpan di HP ini untuk repo " + owner + "/" + repo + ".");
            Ui.nadaSelesai(this);
        });
        if (GitHubApi.sudahLogin(this)) {
            tombolPanel("Periksa aset rilis (nama, ukuran, sidik berkas dari GitHub)", v ->
                    latar("Memeriksa aset rilis...", () -> {
                        GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/releases?per_page=5");
                        if (!h.ok()) { tampilError(h); return; }
                        List<String> rilis = GitHubApi.objekArray(h.isi);
                        runOnUiThread(() -> {
                            if (rilis.isEmpty()) teksPanel("Belum ada rilis.");
                            for (String rel : rilis) {
                                teksPanel("Rilis " + GitHubApi.ambilString(rel, "tag_name") + ":");
                                for (String aset : GitHubApi.objekArray(
                                        GitHubApi.ambilMentah(rel, "assets"))) {
                                    String digest = GitHubApi.ambilString(aset, "digest");
                                    teksPanel("- " + GitHubApi.ambilString(aset, "name") + ", "
                                            + ukuran(GitHubApi.ambilAngka(aset, "size", 0))
                                            + (digest.isEmpty() ? ", GitHub tidak memberi sidik berkas"
                                            : ", sidik berkas " + digest));
                                }
                            }
                        });
                    }));
            tombolPanel("Tulis catatan perlindungan ke repo (PERLINDUNGAN.txt)", v ->
                    konfirmasi("Tulis PERLINDUNGAN.txt ke repo berisi peringatan tanda tangan ulang?", () ->
                            latar("Menulis catatan perlindungan...", () -> {
                                String isiCatatan = "PERLINDUNGAN TANDA TANGAN\n"
                                        + "APK resmi " + owner + "/" + repo + " hanya dari rilis repo ini.\n"
                                        + "Sidik jari SHA-256 sertifikat resmi: "
                                        + Ui.prefs(this).getString(kunciSidikJari(), "(belum dicatat)") + "\n"
                                        + "APK dengan sidik jari berbeda adalah hasil tanda tangan ulang pihak lain.\n";
                                String err = unggahBerkasRepo("PERLINDUNGAN.txt",
                                        isiCatatan.getBytes(StandardCharsets.UTF_8),
                                        "Catatan perlindungan tanda tangan");
                                if (err != null) tampilPesan("Gagal menulis catatan: " + err);
                                else tampilPesan("PERLINDUNGAN.txt tertulis di repo.");
                            })));
        }
    }
    void menuKunciTandaTangan() {
        panelBaru(MENU[10]);
        String paketTerikat = Ui.prefs(this).getString("paket_terikat_" + owner + "/" + repo, "");
        String sidik = Ui.prefs(this).getString(kunciSidikJari(), "");
        teksPanel("Kunci terikat tanda tangan mengikat nama paket aplikasi dengan sidik jari "
                + "sertifikat penandatangan, supaya jelas APK mana yang resmi.");
        teksPanel("Nama paket terikat: " + (paketTerikat.isEmpty() ? "belum dicatat" : paketTerikat));
        teksPanel("Sidik jari terikat: " + (sidik.isEmpty() ? "belum dicatat, isi di menu 10" : sidik));
        EditText kolomPaket = kolomPanel("Nama paket aplikasi", "Contoh: com.pla.aplikasi", paketTerikat, false);
        tombolPanel("Simpan ikatan nama paket", v -> {
            Ui.prefs(this).edit().putString("paket_terikat_" + owner + "/" + repo,
                    kolomPaket.getText().toString().trim()).apply();
            teksPanel("Nama paket terikat tersimpan.");
            Ui.nadaSelesai(this);
        });
        if (GitHubApi.sudahLogin(this))
            tombolPanel("Periksa secret kunci tanda tangan di GitHub", v ->
                    periksaSecretTandaTangan());
    }
    void periksaSecretTandaTangan() {
        latar("Memeriksa nama secret di GitHub...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/actions/secrets?per_page=100");
            if (!h.ok()) { tampilError(h); return; }
            List<String> secrets = GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "secrets"));
            List<String> nama = new ArrayList<>();
            for (String s : secrets) nama.add(GitHubApi.ambilString(s, "name"));
            String[] dicari = {"KEYSTORE", "SIGNING", "KEY_ALIAS", "KEY_PASSWORD", "STORE_PASSWORD"};
            runOnUiThread(() -> {
                teksPanel("Secret yang ada (nama saja, nilai tidak pernah bisa dibaca): "
                        + (nama.isEmpty() ? "tidak ada" : String.join(", ", nama)));
                for (String d : dicari) {
                    boolean ada = false;
                    for (String n : nama) if (n.toUpperCase(Locale.US).contains(d)) ada = true;
                    teksPanel(d + ": " + (ada ? "ada secret yang cocok" : "belum ada"));
                }
            });
        });
    }

    // ---------- 12 buat rilis & unggah APK ----------
    void menuBuatRilis() {
        if (!wajibLogin()) return;
        panelBaru(MENU[11]);
        EditText tag = kolomPanel("Tag rilis", "Contoh: v1.0.0", "", false);
        EditText nama = kolomPanel("Nama rilis (boleh kosong)", "Contoh: Rilis pertama", "", false);
        EditText catatan = kolomPanel("Catatan rilis", "Apa yang berubah di rilis ini", "", true);
        CheckBox draf = Ui.centang(this, panel, "Simpan sebagai draf");
        CheckBox prarilis = Ui.centang(this, panel, "Tandai prarilis (pre-release)");
        tombolPanel("Buat rilis", v -> {
            String t = tag.getText().toString().trim();
            if (t.isEmpty()) { Ui.toast(this, "Isi tag rilis dulu, contoh v1.0.0"); return; }
            String badan = "{\"tag_name\":" + GitHubApi.kutip(t)
                    + ",\"name\":" + GitHubApi.kutip(nama.getText().toString().trim())
                    + ",\"body\":" + GitHubApi.kutip(catatan.getText().toString())
                    + ",\"draft\":" + draf.isChecked()
                    + ",\"prerelease\":" + prarilis.isChecked() + "}";
            latar("Membuat rilis " + t + "...", () -> {
                GitHubApi.Hasil h = GitHubApi.post(this, jalurRepo() + "/releases", badan);
                if (!h.ok()) { tampilError(h); return; }
                rilisTerakhirId = GitHubApi.ambilAngka(h.isi, "id", -1);
                rilisTerakhirTag = t;
                String url = GitHubApi.ambilString(h.isi, "html_url");
                runOnUiThread(() -> {
                    teksPanel("Rilis " + t + " dibuat: " + url);
                    teksPanel("Sekarang ketuk tombol unggah APK di bawah untuk menambah aset.");
                    Ui.nadaSelesai(this);
                });
            });
        });
        tombolPanel("Pilih APK dari HP dan unggah ke rilis terakhir", v -> {
            if (rilisTerakhirId < 0) {
                Ui.toast(this, "Buat rilis dulu, atau pilih rilis di menu 13");
                teksPanel("Belum ada rilis yang dibuat di layar ini. Ketuk Buat rilis dulu.");
                return;
            }
            pilihBerkasDariHp((namaBerkas, data) -> {
                String url = "https://uploads.github.com" + jalurRepo() + "/releases/"
                        + rilisTerakhirId + "/assets?name=" + GitHubApi.kueri(namaBerkas);
                latar("Mengunggah " + namaBerkas + " ke rilis " + rilisTerakhirTag + "...", () -> {
                    String tipe = namaBerkas.toLowerCase(Locale.US).endsWith(".apk")
                            ? "application/vnd.android.package-archive" : "application/octet-stream";
                    GitHubApi.Hasil h = GitHubApi.unggahAset(this, url, data, tipe);
                    if (!h.ok()) { tampilError(h); return; }
                    tampilPesan("Aset " + namaBerkas + " terunggah ke rilis " + rilisTerakhirTag
                            + ", " + ukuran(data.length) + ".");
                    runOnUiThread(() -> Ui.nadaSelesai(this));
                });
            });
        });
    }

    // ---------- 13 daftar & hapus rilis ----------
    void menuDaftarRilis() {
        if (!wajibLogin()) return;
        panelBaru(MENU[12]);
        latar("Memuat daftar rilis...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/releases?per_page=30");
            if (!h.ok()) { tampilError(h); return; }
            List<String> rilis = GitHubApi.objekArray(h.isi);
            runOnUiThread(() -> {
                teksPanel(rilis.size() + " rilis.");
                for (String rel : rilis) {
                    long id = GitHubApi.ambilAngka(rel, "id", 0);
                    String tag = GitHubApi.ambilString(rel, "tag_name");
                    String nama = GitHubApi.ambilString(rel, "name");
                    boolean draf = GitHubApi.ambilBoolean(rel, "draft", false);
                    List<String> aset = GitHubApi.objekArray(GitHubApi.ambilMentah(rel, "assets"));
                    teksPanel("Rilis " + tag + (nama.isEmpty() ? "" : ", " + nama)
                            + (draf ? ", draf" : "") + ", " + aset.size() + " aset, "
                            + tanggalRapi(GitHubApi.ambilString(rel, "created_at")));
                    for (String a : aset) {
                        String namaAset = GitHubApi.ambilString(a, "name");
                        String url = GitHubApi.ambilString(a, "url");
                        tombolPanel("Unduh aset " + namaAset + " dari rilis " + tag,
                                v -> unduhKePlaProjects(url, namaAset));
                    }
                    tombolPanel("Unggah APK ke rilis " + tag, v -> {
                        rilisTerakhirId = id;
                        rilisTerakhirTag = tag;
                        menuBuatRilis();
                        teksPanel("Rilis " + tag + " dipilih. Ketuk Pilih APK dari HP dan unggah.");
                    });
                    tombolPanel("Hapus rilis " + tag, v ->
                            konfirmasi("Hapus rilis " + tag + "? Tag-nya tetap ada, asetnya hilang.", () ->
                                    latar("Menghapus rilis " + tag + "...", () -> {
                                        GitHubApi.Hasil hd = GitHubApi.hapus(this,
                                                jalurRepo() + "/releases/" + id);
                                        if (!hd.ok()) { tampilError(hd); return; }
                                        tampilPesan("Rilis " + tag + " terhapus. Tag tetap ada di repo.");
                                    })));
                }
            });
        });
    }

    // ---------- 14 riwayat commit ----------
    void menuRiwayatCommit() {
        if (!wajibLogin()) return;
        panelBaru(MENU[13]);
        latar("Memuat riwayat commit...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/commits?per_page=30");
            if (!h.ok()) { tampilError(h); return; }
            List<String> commits = GitHubApi.objekArray(h.isi);
            runOnUiThread(() -> {
                teksPanel(commits.size() + " commit terakhir. Ketuk commit untuk pilihan kembalikan.");
                for (String c : commits) {
                    String sha = GitHubApi.ambilString(c, "sha");
                    String objekCommit = GitHubApi.ambilMentah(c, "commit");
                    String pesan = GitHubApi.ambilString(objekCommit, "message");
                    String baris1 = pesan.split("\n")[0];
                    String penulis = GitHubApi.ambilString(
                            GitHubApi.ambilMentah(objekCommit, "author"), "name");
                    String tanggal = GitHubApi.ambilString(
                            GitHubApi.ambilMentah(objekCommit, "author"), "date");
                    tombolPanel("Commit " + sha.substring(0, Math.min(7, sha.length()))
                            + ": " + baris1 + ", oleh " + penulis + ", " + tanggalRapi(tanggal),
                            v -> pilihanCommit(sha, baris1));
                }
            });
        });
    }
    void pilihanCommit(String sha, String pesan) {
        teksPanel("Commit dipilih: " + sha + " (" + pesan + ")");
        tombolPanel("Lihat berkas yang berubah di commit ini", v ->
                latar("Memuat rincian commit...", () -> {
                    GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/commits/" + sha);
                    if (!h.ok()) { tampilError(h); return; }
                    List<String> berkas = GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "files"));
                    runOnUiThread(() -> {
                        teksPanel(berkas.size() + " berkas berubah:");
                        for (String f : berkas)
                            teksPanel("- " + GitHubApi.ambilString(f, "filename") + " ("
                                    + GitHubApi.ambilString(f, "status") + ", +"
                                    + GitHubApi.ambilAngka(f, "additions", 0) + " -"
                                    + GitHubApi.ambilAngka(f, "deletions", 0) + ")");
                    });
                }));
        tombolPanel("Buat cabang cadangan dari commit ini (aman)", v -> {
            String namaCabang = "cadangan-" + sha.substring(0, Math.min(7, sha.length()));
            latar("Membuat cabang " + namaCabang + "...", () -> {
                GitHubApi.Hasil h = GitHubApi.post(this, jalurRepo() + "/git/refs",
                        "{\"ref\":" + GitHubApi.kutip("refs/heads/" + namaCabang)
                                + ",\"sha\":" + GitHubApi.kutip(sha) + "}");
                if (!h.ok()) { tampilError(h); return; }
                tampilPesan("Cabang " + namaCabang + " dibuat dari commit ini.");
            });
        });
        tombolPanel("Kembalikan cabang " + cabangBawaan + " ke commit ini (paksa)", v ->
                konfirmasi("PERINGATAN: cabang " + cabangBawaan + " dipaksa mundur ke commit "
                        + sha.substring(0, Math.min(7, sha.length()))
                        + ". Commit sesudahnya hilang dari cabang ini. Lanjut?", () ->
                        latar("Mengembalikan cabang " + cabangBawaan + "...", () -> {
                            GitHubApi.Hasil h = GitHubApi.patch(this,
                                    jalurRepo() + "/git/refs/heads/" + GitHubApi.pathRepo(cabangBawaan),
                                    "{\"sha\":" + GitHubApi.kutip(sha) + ",\"force\":true}");
                            if (!h.ok()) { tampilError(h); return; }
                            tampilPesan("Cabang " + cabangBawaan + " dikembalikan ke commit "
                                    + sha.substring(0, Math.min(7, sha.length())) + ".");
                        })));
    }

    // ---------- 15 secrets & variables ----------
    void menuSecretsVariables() {
        if (!wajibLogin()) return;
        panelBaru(MENU[14]);
        teksPanel("Nilai secret tidak pernah bisa dibaca kembali dari GitHub, hanya namanya. "
                + "Membuat secret baru harus lewat web GitHub karena GitHub mewajibkan enkripsi "
                + "khusus (libsodium) yang tidak ditanam di aplikasi ringan ini. "
                + "Variables bisa dibuat, diubah, dan dihapus dari sini.");
        tombolPanel("Tampilkan secrets dan variables", v -> latar("Memuat secrets dan variables...", () -> {
            GitHubApi.Hasil hs = GitHubApi.get(this, jalurRepo() + "/actions/secrets?per_page=100");
            GitHubApi.Hasil hv = GitHubApi.get(this, jalurRepo() + "/actions/variables?per_page=100");
            runOnUiThread(() -> {
                if (!hs.ok()) teksPanel("Secrets gagal dimuat: " + hs.pesanError());
                else {
                    List<String> secrets = GitHubApi.objekArray(GitHubApi.ambilMentah(hs.isi, "secrets"));
                    teksPanel(secrets.size() + " secret:");
                    for (String s : secrets) {
                        String nama = GitHubApi.ambilString(s, "name");
                        tombolPanel("Hapus secret " + nama, v2 ->
                                konfirmasi("Hapus secret " + nama + "?", () ->
                                        latar("Menghapus secret " + nama + "...", () -> {
                                            GitHubApi.Hasil hd = GitHubApi.hapus(this, jalurRepo()
                                                    + "/actions/secrets/" + GitHubApi.seg(nama));
                                            if (!hd.ok()) { tampilError(hd); return; }
                                            tampilPesan("Secret " + nama + " terhapus.");
                                        })));
                    }
                }
                if (!hv.ok()) teksPanel("Variables gagal dimuat: " + hv.pesanError());
                else {
                    List<String> vars = GitHubApi.objekArray(GitHubApi.ambilMentah(hv.isi, "variables"));
                    teksPanel(vars.size() + " variable:");
                    for (String var : vars) {
                        String nama = GitHubApi.ambilString(var, "name");
                        String nilai = GitHubApi.ambilString(var, "value");
                        teksPanel("- " + nama + " = " + nilai);
                        tombolPanel("Hapus variable " + nama, v2 ->
                                konfirmasi("Hapus variable " + nama + "?", () ->
                                        latar("Menghapus variable " + nama + "...", () -> {
                                            GitHubApi.Hasil hd = GitHubApi.hapus(this, jalurRepo()
                                                    + "/actions/variables/" + GitHubApi.seg(nama));
                                            if (!hd.ok()) { tampilError(hd); return; }
                                            tampilPesan("Variable " + nama + " terhapus.");
                                        })));
                    }
                }
            });
        }));
        EditText namaVar = kolomPanel("Nama variable baru", "Contoh: NAMA_APLIKASI", "", false);
        EditText nilaiVar = kolomPanel("Nilai variable", "Nilai variable", "", false);
        tombolPanel("Buat variable", v -> {
            String n = namaVar.getText().toString().trim();
            if (n.isEmpty()) { Ui.toast(this, "Isi nama variable"); return; }
            latar("Membuat variable " + n + "...", () -> {
                GitHubApi.Hasil h = GitHubApi.post(this, jalurRepo() + "/actions/variables",
                        "{\"name\":" + GitHubApi.kutip(n) + ",\"value\":"
                                + GitHubApi.kutip(nilaiVar.getText().toString()) + "}");
                if (!h.ok()) { tampilError(h); return; }
                tampilPesan("Variable " + n + " dibuat.");
            });
        });
        tombolPanel("Buat secret baru di web GitHub", v ->
                bukaBrowser(tautanWeb() + "/settings/secrets/actions/new"));
    }

    // ---------- 16 info repo ----------
    void menuInfoRepo() {
        if (!wajibLogin()) return;
        panelBaru(MENU[15]);
        latar("Memuat info repositori...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo());
            if (!h.ok()) { tampilError(h); return; }
            String j = h.isi;
            cabangBawaan = GitHubApi.ambilString(j, "default_branch");
            runOnUiThread(() -> {
                teksPanel("Nama: " + GitHubApi.ambilString(j, "full_name"));
                teksPanel("Keterangan: " + GitHubApi.ambilString(j, "description"));
                teksPanel("Status: " + (GitHubApi.ambilBoolean(j, "private", false) ? "privat" : "publik"));
                teksPanel("Cabang bawaan: " + cabangBawaan);
                teksPanel("Bahasa utama: " + GitHubApi.ambilString(j, "language"));
                teksPanel("Ukuran repo: " + ukuran(GitHubApi.ambilAngka(j, "size", 0) * 1024));
                teksPanel("Bintang: " + GitHubApi.ambilAngka(j, "stargazers_count", 0)
                        + ", fork: " + GitHubApi.ambilAngka(j, "forks_count", 0)
                        + ", isu terbuka: " + GitHubApi.ambilAngka(j, "open_issues_count", 0));
                teksPanel("Dibuat: " + tanggalRapi(GitHubApi.ambilString(j, "created_at"))
                        + ", terakhir diubah: " + tanggalRapi(GitHubApi.ambilString(j, "updated_at")));
                teksPanel("Tautan: " + GitHubApi.ambilString(j, "html_url"));
                String lisensi = GitHubApi.ambilString(GitHubApi.ambilMentah(j, "license"), "name");
                teksPanel("Lisensi: " + (lisensi.isEmpty() ? "tidak ada" : lisensi));
            });
        });
    }

    // ---------- 18 privasi ----------
    void menuPrivasi() {
        if (!wajibLogin()) return;
        panelBaru(MENU[17]);
        latar("Memeriksa status privasi...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo());
            if (!h.ok()) { tampilError(h); return; }
            boolean privat = GitHubApi.ambilBoolean(h.isi, "private", false);
            runOnUiThread(() -> {
                teksPanel("Status sekarang: " + (privat ? "privat" : "publik"));
                tombolPanel(privat ? "Jadikan publik" : "Jadikan privat", v ->
                        konfirmasi("Ubah repo ini menjadi " + (privat ? "publik" : "privat") + "?", () ->
                                latar("Mengubah status privasi...", () -> {
                                    GitHubApi.Hasil hp = GitHubApi.patch(this, jalurRepo(),
                                            "{\"private\":" + !privat + "}");
                                    if (!hp.ok()) { tampilError(hp); return; }
                                    tampilPesan("Repo sekarang " + (!privat ? "privat" : "publik") + ".");
                                })));
                teksPanel("Catatan: GitHub Pages dari repo privat butuh paket berbayar; "
                        + "bila ditolak, sebab dari GitHub ditampilkan apa adanya.");
            });
        });
    }

    // ---------- 19 ganti nama ----------
    void menuGantiNama() {
        if (!wajibLogin()) return;
        panelBaru(MENU[18]);
        EditText namaBaru = kolomPanel("Nama repo baru", "Nama baru", repo, false);
        tombolPanel("Ganti nama repositori", v -> {
            String n = namaBaru.getText().toString().trim();
            if (!MesinProyek.namaRepoSah(n)) {
                Ui.toast(this, "Nama tidak sah: hanya huruf, angka, titik, strip, garis bawah");
                return;
            }
            konfirmasi("Ganti nama repo menjadi " + n + "? Tautan lama akan dialihkan GitHub.", () ->
                    latar("Mengganti nama repo...", () -> {
                        GitHubApi.Hasil h = GitHubApi.patch(this, jalurRepo(),
                                "{\"name\":" + GitHubApi.kutip(n) + "}");
                        if (!h.ok()) { tampilError(h); return; }
                        repo = GitHubApi.ambilString(h.isi, "name");
                        runOnUiThread(() -> {
                            judulView.setText(owner + "/" + repo);
                            judulView.setContentDescription(owner + "/" + repo);
                            teksPanel("Nama repo sekarang " + owner + "/" + repo
                                    + ". Tautan: " + tautanWeb());
                            Ui.nadaSelesai(this);
                        });
                    }));
        });
    }

    // ---------- 22 Pages ----------
    void menuPages() {
        if (!wajibLogin()) return;
        panelBaru(MENU[21]);
        String jalur = jalurRepo() + "/pages";
        tombolPanel("Lihat status situs web", v -> latar("Memeriksa GitHub Pages...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalur);
            if (!h.ok()) { tampilError(h); return; }
            String url = GitHubApi.ambilString(h.isi, "html_url");
            String st = GitHubApi.ambilString(h.isi, "status");
            runOnUiThread(() -> {
                teksPanel("Situs web aktif: " + url + (st.isEmpty() ? "" : ", status " + st));
                tombolPanel("Buka situs web di peramban", v2 -> bukaBrowser(url));
                tombolPanel("Salin alamat situs web", v2 -> salin("Alamat situs web", url));
            });
        }));
        EditText cabang = kolomPanel("Cabang sumber situs web", "main", cabangBawaan, false);
        tombolPanel("Aktifkan situs web dari cabang ini", v ->
                latar("Mengaktifkan GitHub Pages...", () -> {
                    String cb = cabang.getText().toString().trim();
                    GitHubApi.Hasil h = GitHubApi.post(this, jalur,
                            "{\"source\":{\"branch\":" + GitHubApi.kutip(cb.isEmpty() ? "main" : cb)
                                    + ",\"path\":\"/\"}}");
                    if (!h.ok()) { tampilError(h); return; }
                    tampilPesan("Situs web diaktifkan: " + GitHubApi.ambilString(h.isi, "html_url")
                            + ". Tunggu beberapa menit sampai bisa dibuka.");
                }));
        tombolPanel("Nonaktifkan situs web", v ->
                konfirmasi("Nonaktifkan GitHub Pages repo ini?", () ->
                        latar("Menonaktifkan GitHub Pages...", () -> {
                            GitHubApi.Hasil h = GitHubApi.hapus(this, jalur);
                            if (!h.ok()) { tampilError(h); return; }
                            tampilPesan("Situs web dinonaktifkan.");
                        })));
    }

    // ---------- 23 tautan ----------
    void menuTautan() {
        panelBaru(MENU[22]);
        String[][] tautan = {
                {"Tautan web repo", tautanWeb()},
                {"Tautan klon HTTPS", tautanWeb() + ".git"},
                {"Tautan klon SSH", "git@github.com:" + owner + "/" + repo + ".git"},
                {"Tautan rilis", tautanWeb() + "/releases"},
                {"Tautan Actions (pembangunan)", tautanWeb() + "/actions"},
                {"Tautan API", "https://api.github.com/repos/" + owner + "/" + repo}};
        for (String[] t : tautan) {
            teksPanel(t[0] + ": " + t[1]);
            tombolPanel("Salin " + t[0].toLowerCase(Locale.US), v -> salin(t[0], t[1]));
        }
    }

    // ---------- 24 hapus repo ----------
    void menuHapusRepo() {
        if (!wajibLogin()) return;
        panelBaru(MENU[23]);
        teksPanel("PERINGATAN: menghapus repo bersifat permanen, semua berkas, rilis, dan riwayat hilang. "
                + "Unduh ZIP cadangan dulu lewat menu 17. Token harus punya izin delete_repo.");
        EditText ketik = kolomPanel("Ketik nama repo persis untuk pengaman: " + repo,
                "Ketik " + repo, "", false);
        tombolPanel("Hapus repositori permanen", v -> {
            if (!ketik.getText().toString().trim().equals(repo)) {
                Ui.toast(this, "Nama yang diketik tidak sama persis, penghapusan dibatalkan");
                teksPanel("Penghapusan dibatalkan: nama yang diketik tidak sama persis dengan " + repo + ".");
                return;
            }
            konfirmasi("Benar-benar hapus permanen repo " + owner + "/" + repo + "?", () ->
                    latar("Menghapus repo " + owner + "/" + repo + "...", () -> {
                        GitHubApi.Hasil h = GitHubApi.hapus(this, jalurRepo());
                        if (!h.ok()) { tampilError(h); return; }
                        runOnUiThread(() -> {
                            Ui.toast(this, "Repo " + repo + " terhapus permanen");
                            finish();
                        });
                    }));
        });
    }

    // ---------- 25 fork ----------
    void menuFork() {
        if (!wajibLogin()) return;
        panelBaru(MENU[24]);
        teksPanel("Duplikat (fork) membuat salinan repo ini ke akun Anda di GitHub.");
        tombolPanel("Duplikat repositori ini (fork)", v ->
                konfirmasi("Fork repo " + owner + "/" + repo + " ke akun Anda?", () ->
                        latar("Menduplikat repo...", () -> {
                            GitHubApi.Hasil h = GitHubApi.post(this, jalurRepo() + "/forks", "{}");
                            if (!h.ok()) { tampilError(h); return; }
                            String penuh = GitHubApi.ambilString(h.isi, "full_name");
                            String ownerBaru = GitHubApi.ambilString(
                                    GitHubApi.ambilMentah(h.isi, "owner"), "login");
                            String namaBaru = GitHubApi.ambilString(h.isi, "name");
                            runOnUiThread(() -> {
                                teksPanel("Fork dibuat: " + penuh
                                        + ". GitHub mungkin butuh beberapa saat menyalin isinya.");
                                tombolPanel("Buka fork " + penuh, v2 -> {
                                    Intent i = new Intent(this, RepoDetailActivity.class);
                                    i.putExtra("owner", ownerBaru);
                                    i.putExtra("repo", namaBaru);
                                    startActivity(i);
                                });
                                Ui.nadaSelesai(this);
                            });
                        })));
    }

    // ---------- 26 pratinjau ikon & nama ----------
    void menuPratinjau() {
        panelBaru(MENU[25]);
        String namaSimpan = Ui.prefs(this).getString("nama_app_" + owner + "/" + repo, repo);
        String paketSimpan = Ui.prefs(this).getString("paket_terikat_" + owner + "/" + repo, "");
        EditText namaApp = kolomPanel("Nama aplikasi di layar utama", "Nama aplikasi", namaSimpan, false);
        EditText paketApp = kolomPanel("Nama paket aplikasi", "Contoh: com.pla.aplikasi", paketSimpan, false);
        tombolPanel("Tampilkan pratinjau", v -> {
            String n = namaApp.getText().toString().trim();
            String p = paketApp.getText().toString().trim();
            Ui.prefs(this).edit().putString("nama_app_" + owner + "/" + repo, n)
                    .putString("paket_terikat_" + owner + "/" + repo, p).apply();
            teksPanel("Pratinjau layar utama: ikon aplikasi, di bawahnya nama \"" + n + "\""
                    + (p.isEmpty() ? "" : ", nama paket " + p)
                    + ". TalkBack akan membacanya sebagai \"" + n + "\".");
            teksPanel("Ini pratinjau nama. Berkas ikon di repo dicek dengan tombol di bawah; "
                    + "gambar ikon tidak dinilai dari layar ini.");
        });
        if (GitHubApi.sudahLogin(this))
            tombolPanel("Baca nama aplikasi dari AndroidManifest.xml repo", v ->
                    latar("Membaca AndroidManifest.xml...", () -> {
                        String[] hasil = ambilBerkasTeks("app/src/main/AndroidManifest.xml");
                        if (hasil[0] == null) { tampilPesan(hasil[1]); return; }
                        Matcher m = Pattern.compile("android:label=\"([^\"]*)\"").matcher(hasil[0]);
                        String label = m.find() ? m.group(1) : "";
                        Matcher mp = Pattern.compile("package=\"([^\"]*)\"").matcher(hasil[0]);
                        String paketManifest = mp.find() ? mp.group(1) : "";
                        runOnUiThread(() -> {
                            teksPanel("Label di manifest: " + (label.isEmpty() ? "tidak ditemukan" : label));
                            if (!paketManifest.isEmpty())
                                teksPanel("Paket di manifest: " + paketManifest);
                            if (!label.isEmpty() && !label.startsWith("@"))
                                namaApp.setText(label);
                        });
                    }));
    }

    // ---------- 27 pulihkan ZIP ----------
    void menuPulihkanZip() {
        panelBaru(MENU[26]);
        File tujuan = new File(folderPlaProjects(), repo + "-pulih");
        teksPanel("ZIP cadangan diekstrak ke " + tujuan.getAbsolutePath()
                + ". Berkas nama sama di folder itu akan ditimpa.");
        tombolPanel("Pilih ZIP cadangan dari HP lalu pulihkan", v ->
                pilihBerkasDariHp((nama, data) -> new Thread(() -> {
                    try {
                        File zipSementara = new File(getCacheDir(), "pulih.zip");
                        Files.write(zipSementara.toPath(), data);
                        tujuan.mkdirs();
                        int n = MesinBerkas.ekstrakZip(zipSementara, tujuan);
                        tampilPesan(n + " berkas dipulihkan ke " + tujuan.getAbsolutePath()
                                + ". Unggah kembali ke repo lewat menu 40 bila perlu.");
                        runOnUiThread(() -> Ui.nadaSelesai(this));
                    } catch (Exception e) {
                        tampilPesan("Pulihkan gagal: " + e.getMessage());
                    }
                }).start()));
        File[] anak = folderPlaProjects().listFiles();
        if (anak != null) for (File f : anak) {
            if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".zip")) {
                tombolPanel("Pulihkan dari " + f.getName() + " di PlaProjects", v ->
                        konfirmasi("Ekstrak " + f.getName() + " ke " + tujuan.getAbsolutePath() + "?", () ->
                                new Thread(() -> {
                                    try {
                                        tujuan.mkdirs();
                                        int n = MesinBerkas.ekstrakZip(f, tujuan);
                                        tampilPesan(n + " berkas dipulihkan ke " + tujuan.getAbsolutePath());
                                        runOnUiThread(() -> Ui.nadaSelesai(this));
                                    } catch (Exception e) {
                                        tampilPesan("Pulihkan gagal: " + e.getMessage());
                                    }
                                }).start()));
            }
        }
    }

    // ---------- 28 antrean pembuatan ----------
    String kunciAntrean() { return "antrean_" + owner + "/" + repo; }
    List<String> bacaAntrean() {
        String s = Ui.prefs(this).getString(kunciAntrean(), "");
        List<String> hasil = new ArrayList<>();
        if (!s.isEmpty()) for (String baris : s.split("\n")) if (!baris.trim().isEmpty()) hasil.add(baris);
        return hasil;
    }
    void simpanAntrean(List<String> antrean) {
        Ui.prefs(this).edit().putString(kunciAntrean(), String.join("\n", antrean)).apply();
    }
    void menuAntrean() {
        panelBaru(MENU[27]);
        teksPanel("Antrean tersimpan lokal di HP ini. Jujur: antrean tidak berjalan sendiri "
                + "saat aplikasi tertutup; ketuk Jalankan pada antrean untuk membangunnya.");
        EditText cabang = kolomPanel("Cabang antrean baru", "main", cabangBawaan, false);
        tombolPanel("Tambah antrean pembuatan", v -> {
            List<String> antrean = bacaAntrean();
            String cb = cabang.getText().toString().trim();
            String waktu = new SimpleDateFormat("d MMM yyyy HH:mm", new Locale("id", "ID"))
                    .format(new Date());
            antrean.add((cb.isEmpty() ? cabangBawaan : cb) + "|" + waktu);
            simpanAntrean(antrean);
            menuAntrean();
            teksPanel("Antrean ditambah. Total antrean: " + antrean.size());
        });
        List<String> antrean = bacaAntrean();
        teksPanel(antrean.size() + " antrean menunggu.");
        for (int i = 0; i < antrean.size(); i++) {
            final int idx = i;
            String[] bagian = antrean.get(i).split("\\|", 2);
            String cb = bagian[0];
            teksPanel("Antrean " + (i + 1) + ": cabang " + cb
                    + (bagian.length > 1 ? ", ditambah " + bagian[1] : ""));
            tombolPanel("Jalankan antrean " + (i + 1) + " (cabang " + cb + ")", v -> {
                if (!wajibLogin()) return;
                latar("Menjalankan antrean cabang " + cb + "...", () -> {
                    GitHubApi.Hasil hw = GitHubApi.get(this, jalurRepo() + "/actions/workflows");
                    if (!hw.ok()) { tampilError(hw); return; }
                    List<String> wfs = GitHubApi.objekArray(GitHubApi.ambilMentah(hw.isi, "workflows"));
                    if (wfs.isEmpty()) {
                        tampilPesan("Repo belum punya workflow. Pasang lewat menu 4 dulu.");
                        return;
                    }
                    long id = GitHubApi.ambilAngka(wfs.get(0), "id", 0);
                    GitHubApi.Hasil h = GitHubApi.post(this,
                            jalurRepo() + "/actions/workflows/" + id + "/dispatches",
                            "{\"ref\":" + GitHubApi.kutip(cb) + "}");
                    if (!h.ok()) { tampilError(h); return; }
                    List<String> sisa = bacaAntrean();
                    if (idx < sisa.size()) sisa.remove(idx);
                    simpanAntrean(sisa);
                    tampilPesan("Antrean cabang " + cb + " dijalankan dan dikeluarkan dari antrean. "
                            + "Cek status di menu 5.");
                });
            });
            tombolPanel("Hapus antrean " + (i + 1), v -> {
                List<String> sisa = bacaAntrean();
                if (idx < sisa.size()) sisa.remove(idx);
                simpanAntrean(sisa);
                menuAntrean();
            });
        }
        if (!antrean.isEmpty())
            tombolPanel("Bersihkan semua antrean", v -> {
                simpanAntrean(new ArrayList<>());
                menuAntrean();
            });
    }

    // ---------- 29 nama paket & versi ----------
    void menuPaketVersi() {
        if (!wajibLogin()) return;
        panelBaru(MENU[28]);
        EditText pathGradle = kolomPanel("Path berkas gradle aplikasi", "app/build.gradle.kts",
                "app/build.gradle.kts", false);
        EditText paket = kolomPanel("Nama paket (applicationId)", "Contoh: com.pla.aplikasi", "", false);
        EditText kodeVersi = kolomPanel("versionCode (angka, harus naik tiap rilis)", "Contoh: 2", "", false);
        EditText namaVersi = kolomPanel("versionName", "Contoh: 1.1", "", false);
        final String[] isiGradle = {null};
        tombolPanel("Baca nama paket dan versi dari repo", v ->
                latar("Membaca " + pathGradle.getText().toString().trim() + "...", () -> {
                    String[] hasil = ambilBerkasTeks(pathGradle.getText().toString().trim());
                    if (hasil[0] == null) { tampilPesan(hasil[1]); return; }
                    isiGradle[0] = hasil[0];
                    String p = cariPola(hasil[0], "applicationId\\s*=\\s*\"([^\"]*)\"");
                    String vc = cariPola(hasil[0], "versionCode\\s*=\\s*(\\d+)");
                    String vn = cariPola(hasil[0], "versionName\\s*=\\s*\"([^\"]*)\"");
                    runOnUiThread(() -> {
                        paket.setText(p); kodeVersi.setText(vc); namaVersi.setText(vn);
                        teksPanel("Terbaca: paket " + p + ", versionCode " + vc
                                + ", versionName " + vn + ". Ubah lalu ketuk Terapkan.");
                    });
                }));
        tombolPanel("Terapkan nama paket dan versi ke repo", v -> {
            if (isiGradle[0] == null) {
                Ui.toast(this, "Baca dulu dari repo supaya tidak menimpa isi gradle");
                teksPanel("Ketuk Baca nama paket dan versi dari repo dulu.");
                return;
            }
            String baru = isiGradle[0];
            String p = paket.getText().toString().trim();
            String vc = kodeVersi.getText().toString().trim();
            String vn = namaVersi.getText().toString().trim();
            if (!p.isEmpty())
                baru = baru.replaceAll("applicationId\\s*=\\s*\"[^\"]*\"",
                        "applicationId = \"" + p + "\"");
            if (!vc.isEmpty() && vc.matches("\\d+"))
                baru = baru.replaceAll("versionCode\\s*=\\s*\\d+", "versionCode = " + vc);
            if (!vn.isEmpty())
                baru = baru.replaceAll("versionName\\s*=\\s*\"[^\"]*\"",
                        "versionName = \"" + vn + "\"");
            if (baru.equals(isiGradle[0])) {
                teksPanel("Tidak ada yang berubah, atau pola applicationId/versionCode/versionName "
                        + "tidak ditemukan di berkas gradle itu.");
                return;
            }
            final String isiBaru = baru;
            String path = pathGradle.getText().toString().trim();
            konfirmasi("Tulis perubahan paket/versi ke " + path + " di repo?", () ->
                    latar("Menulis " + path + "...", () -> {
                        String err = unggahBerkasRepo(path, isiBaru.getBytes(StandardCharsets.UTF_8),
                                "Atur nama paket dan versi dari PLA");
                        if (err != null) tampilPesan("Gagal menulis: " + err);
                        else {
                            isiGradle[0] = isiBaru;
                            tampilPesan("Nama paket " + p + ", versionCode " + vc
                                    + ", versionName " + vn + " tertulis di repo.");
                        }
                    }));
        });
    }
    static String cariPola(String teks, String pola) {
        Matcher m = Pattern.compile(pola).matcher(teks == null ? "" : teks);
        return m.find() ? m.group(1) : "";
    }

    // ---------- 30 ikon ----------
    void menuIkon() {
        if (!wajibLogin()) return;
        panelBaru(MENU[29]);
        teksPanel("Pilih gambar dari HP. Gambar dipotong tengah menjadi persegi, "
                + "diubah ke 512x512 piksel, disimpan PNG, lalu diunggah ke repo.");
        EditText pathIkon = kolomPanel("Path ikon di repo", "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
                "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png", false);
        tombolPanel("Pilih gambar ikon dari HP, potong, lalu unggah", v ->
                pilihBerkasDariHp((nama, data) -> new Thread(() -> {
                    try {
                        Bitmap asli = BitmapFactory.decodeByteArray(data, 0, data.length);
                        if (asli == null) {
                            tampilPesan("Berkas " + nama + " bukan gambar yang bisa dibaca.");
                            return;
                        }
                        int sisi = Math.min(asli.getWidth(), asli.getHeight());
                        Bitmap persegi = Bitmap.createBitmap(asli,
                                (asli.getWidth() - sisi) / 2, (asli.getHeight() - sisi) / 2,
                                sisi, sisi);
                        Bitmap kecil = Bitmap.createScaledBitmap(persegi, 512, 512, true);
                        ByteArrayOutputStream o = new ByteArrayOutputStream();
                        kecil.compress(Bitmap.CompressFormat.PNG, 100, o);
                        byte[] png = o.toByteArray();
                        File lokal = new File(folderPlaProjects(), repo + "-ikon-512.png");
                        Files.write(lokal.toPath(), png);
                        String path = pathIkon.getText().toString().trim();
                        String err = unggahBerkasRepo(path, png, "Unggah ikon aplikasi dari PLA");
                        if (err != null) tampilPesan("Ikon terpotong dan tersimpan di "
                                + lokal.getAbsolutePath() + ", tetapi unggah gagal: " + err);
                        else {
                            tampilPesan("Ikon 512x512 terunggah ke " + path
                                    + " dan tersimpan di " + lokal.getAbsolutePath());
                            runOnUiThread(() -> Ui.nadaSelesai(this));
                        }
                    } catch (Exception e) {
                        tampilPesan("Gagal memproses ikon: " + e.getMessage());
                    }
                }).start()));
    }

    // ---------- 31 izin aplikasi ----------
    void menuIzin() {
        if (!wajibLogin()) return;
        panelBaru(MENU[30]);
        EditText pathManifest = kolomPanel("Path AndroidManifest.xml", "app/src/main/AndroidManifest.xml",
                "app/src/main/AndroidManifest.xml", false);
        final String[] isiManifest = {null};
        tombolPanel("Baca daftar izin dari manifest repo", v ->
                latar("Membaca manifest...", () -> {
                    String[] hasil = ambilBerkasTeks(pathManifest.getText().toString().trim());
                    if (hasil[0] == null) { tampilPesan(hasil[1]); return; }
                    isiManifest[0] = hasil[0];
                    List<String> izin = daftarIzin(hasil[0]);
                    runOnUiThread(() -> {
                        teksPanel(izin.size() + " izin di manifest:");
                        for (String z : izin) {
                            teksPanel("- " + z);
                            tombolPanel("Hapus izin " + namaPendekIzin(z), v2 ->
                                    konfirmasi("Hapus izin " + z + " dari manifest?", () ->
                                            tulisManifest(pathManifest.getText().toString().trim(),
                                                    hapusIzinDariManifest(isiManifest[0], z),
                                                    "Hapus izin " + namaPendekIzin(z), isiManifest)));
                        }
                    });
                }));
        EditText izinBaru = kolomPanel("Izin baru (nama pendek atau lengkap)",
                "Contoh: INTERNET atau android.permission.CAMERA", "", false);
        tombolPanel("Tambah izin ke manifest repo", v -> {
            if (isiManifest[0] == null) {
                Ui.toast(this, "Baca manifest dulu");
                teksPanel("Ketuk Baca daftar izin dari manifest repo dulu.");
                return;
            }
            String z = izinBaru.getText().toString().trim().toUpperCase(Locale.US);
            if (z.isEmpty()) { Ui.toast(this, "Isi izin baru"); return; }
            if (!z.contains(".")) z = "android.permission." + z;
            final String izinAkhir = z;
            if (isiManifest[0].contains(izinAkhir)) {
                teksPanel("Izin " + izinAkhir + " sudah ada di manifest.");
                return;
            }
            konfirmasi("Tambah izin " + izinAkhir + " ke manifest?", () ->
                    tulisManifest(pathManifest.getText().toString().trim(),
                            tambahIzinKeManifest(isiManifest[0], izinAkhir),
                            "Tambah izin " + namaPendekIzin(izinAkhir), isiManifest));
        });
    }
    static List<String> daftarIzin(String manifest) {
        List<String> hasil = new ArrayList<>();
        Matcher m = Pattern.compile("<uses-permission[^>]*android:name=\"([^\"]*)\"")
                .matcher(manifest == null ? "" : manifest);
        while (m.find()) hasil.add(m.group(1));
        return hasil;
    }
    static String namaPendekIzin(String izin) {
        int titik = izin.lastIndexOf('.');
        return titik < 0 ? izin : izin.substring(titik + 1);
    }
    static String tambahIzinKeManifest(String manifest, String izin) {
        String baris = "    <uses-permission android:name=\"" + izin + "\"/>\n";
        int posApp = manifest.indexOf("<application");
        if (posApp >= 0) return manifest.substring(0, posApp) + baris + "    "
                + manifest.substring(posApp);
        int posTutup = manifest.lastIndexOf("</manifest>");
        if (posTutup >= 0) return manifest.substring(0, posTutup) + baris + manifest.substring(posTutup);
        return manifest + "\n" + baris;
    }
    static String hapusIzinDariManifest(String manifest, String izin) {
        return manifest.replaceAll("(?m)^.*<uses-permission[^>]*android:name=\""
                + Pattern.quote(izin) + "\"[^>]*/>\\s*\\n?", "");
    }
    void tulisManifest(String path, String isiBaru, String pesanCommit, String[] penampung) {
        latar("Menulis manifest ke repo...", () -> {
            String err = unggahBerkasRepo(path, isiBaru.getBytes(StandardCharsets.UTF_8), pesanCommit);
            if (err != null) tampilPesan("Gagal menulis manifest: " + err);
            else {
                penampung[0] = isiBaru;
                tampilPesan("Manifest tertulis di repo. Ketuk Baca daftar izin untuk memastikan.");
            }
        });
    }

    // ---------- 32 cabang ----------
    void menuCabang() {
        if (!wajibLogin()) return;
        panelBaru(MENU[31]);
        latar("Memuat daftar cabang...", () -> {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/branches?per_page=100");
            if (!h.ok()) { tampilError(h); return; }
            List<String> cabang = GitHubApi.objekArray(h.isi);
            runOnUiThread(() -> {
                teksPanel(cabang.size() + " cabang. Cabang bawaan: " + cabangBawaan);
                for (String c : cabang) {
                    String nama = GitHubApi.ambilString(c, "name");
                    boolean terlindung = GitHubApi.ambilBoolean(c, "protected", false);
                    teksPanel("- Cabang " + nama + (nama.equals(cabangBawaan) ? " (bawaan)" : "")
                            + (terlindung ? ", terlindung" : ""));
                    if (!nama.equals(cabangBawaan))
                        tombolPanel("Hapus cabang " + nama, v ->
                                konfirmasi("Hapus cabang " + nama + "?", () ->
                                        latar("Menghapus cabang " + nama + "...", () -> {
                                            GitHubApi.Hasil hd = GitHubApi.hapus(this, jalurRepo()
                                                    + "/git/refs/heads/" + GitHubApi.pathRepo(nama));
                                            if (!hd.ok()) { tampilError(hd); return; }
                                            tampilPesan("Cabang " + nama + " terhapus.");
                                        })));
                }
            });
        });
        EditText cabangBaru = kolomPanel("Nama cabang baru", "Contoh: fitur-baru", "", false);
        EditText dariCabang = kolomPanel("Dibuat dari cabang", "main", cabangBawaan, false);
        tombolPanel("Buat cabang baru", v -> {
            String n = cabangBaru.getText().toString().trim();
            String dari = dariCabang.getText().toString().trim();
            if (n.isEmpty()) { Ui.toast(this, "Isi nama cabang baru"); return; }
            latar("Membuat cabang " + n + "...", () -> {
                GitHubApi.Hasil ref = GitHubApi.get(this, jalurRepo() + "/git/ref/heads/"
                        + GitHubApi.pathRepo(dari.isEmpty() ? cabangBawaan : dari));
                if (!ref.ok()) { tampilError(ref); return; }
                String sha = GitHubApi.ambilString(GitHubApi.ambilMentah(ref.isi, "object"), "sha");
                GitHubApi.Hasil h = GitHubApi.post(this, jalurRepo() + "/git/refs",
                        "{\"ref\":" + GitHubApi.kutip("refs/heads/" + n)
                                + ",\"sha\":" + GitHubApi.kutip(sha) + "}");
                if (!h.ok()) { tampilError(h); return; }
                tampilPesan("Cabang " + n + " dibuat dari " + dari + ".");
            });
        });
    }

    // ---------- 33 status tanda tangan ----------
    void menuStatusTandaTangan() {
        panelBaru(MENU[32]);
        String sidik = Ui.prefs(this).getString(kunciSidikJari(), "");
        String paket = Ui.prefs(this).getString("paket_terikat_" + owner + "/" + repo, "");
        teksPanel("Sidik jari sertifikat tercatat: " + (sidik.isEmpty() ? "belum, isi di menu 10" : sidik));
        teksPanel("Nama paket terikat: " + (paket.isEmpty() ? "belum, isi di menu 11" : paket));
        if (!GitHubApi.sudahLogin(this)) {
            teksPanel("Masuk GitHub untuk memeriksa secret dan workflow tanda tangan.");
            return;
        }
        tombolPanel("Periksa secret kunci tanda tangan", v -> periksaSecretTandaTangan());
        tombolPanel("Periksa workflow bangun memakai tanda tangan", v ->
                latar("Membaca workflow bangun-apk.yml...", () -> {
                    String[] hasil = ambilBerkasTeks(".github/workflows/bangun-apk.yml");
                    if (hasil[0] == null) { tampilPesan(hasil[1]); return; }
                    String y = hasil[0].toLowerCase(Locale.US);
                    boolean adaSecret = y.contains("secrets.");
                    boolean adaKeystore = y.contains("keystore") || y.contains("signing");
                    runOnUiThread(() -> {
                        teksPanel("Workflow menyebut Secrets: " + (adaSecret ? "ya" : "tidak"));
                        teksPanel("Workflow menyebut keystore/signing: " + (adaKeystore ? "ya" : "tidak"));
                        teksPanel(adaSecret && adaKeystore
                                ? "Workflow tampaknya menandatangani APK dengan kunci dari Secrets."
                                : "Workflow belum tampak menandatangani APK rilis dengan kunci sendiri. "
                                + "APK assembleRelease tanpa signingConfig memakai kunci debug, "
                                + "jangan disebar sebagai rilis resmi.");
                    });
                }));
    }

    // ---------- 34 jadwal ----------
    void menuJadwal() {
        panelBaru(MENU[33]);
        String kunci = "jadwal_" + owner + "/" + repo;
        String tersimpan = Ui.prefs(this).getString(kunci, "");
        teksPanel(tersimpan.isEmpty() ? "Belum ada jadwal pembuatan."
                : "Jadwal tersimpan: " + tersimpan);
        teksPanel("Jujur: jadwal tersimpan lokal di HP ini dan tidak berjalan sendiri saat "
                + "aplikasi tertutup. Saat layar repo dibuka dan waktunya lewat, aplikasi "
                + "mengingatkan, lalu Anda ketuk Jalankan sekarang. Jadwal sungguhan di GitHub "
                + "bisa ditulis sebagai cron di workflow YAML.");
        EditText waktu = kolomPanel("Waktu jadwal (tahun-bulan-tanggal jam:menit)",
                "Contoh: 2026-12-20 07:00", tersimpan, false);
        tombolPanel("Simpan jadwal pembuatan", v -> {
            String w = waktu.getText().toString().trim();
            try {
                new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(w);
            } catch (Exception e) {
                Ui.toast(this, "Format waktu salah, contoh 2026-12-20 07:00");
                return;
            }
            Ui.prefs(this).edit().putString(kunci, w).apply();
            teksPanel("Jadwal tersimpan: " + w);
            Ui.nadaSelesai(this);
        });
        tombolPanel("Jalankan pembuatan sekarang", v -> {
            if (!wajibLogin()) return;
            latar("Menjalankan workflow pertama repo ini...", () -> {
                GitHubApi.Hasil hw = GitHubApi.get(this, jalurRepo() + "/actions/workflows");
                if (!hw.ok()) { tampilError(hw); return; }
                List<String> wfs = GitHubApi.objekArray(GitHubApi.ambilMentah(hw.isi, "workflows"));
                if (wfs.isEmpty()) { tampilPesan("Repo belum punya workflow. Pasang lewat menu 4."); return; }
                long id = GitHubApi.ambilAngka(wfs.get(0), "id", 0);
                GitHubApi.Hasil h = GitHubApi.post(this,
                        jalurRepo() + "/actions/workflows/" + id + "/dispatches",
                        "{\"ref\":" + GitHubApi.kutip(cabangBawaan) + "}");
                if (!h.ok()) { tampilError(h); return; }
                Ui.prefs(this).edit().remove(kunci).apply();
                tampilPesan("Pembangunan dijalankan, jadwal dibersihkan. Cek menu 5.");
            });
        });
        tombolPanel("Hapus jadwal", v -> {
            Ui.prefs(this).edit().remove(kunci).apply();
            teksPanel("Jadwal dihapus.");
        });
    }

    // ---------- 35 workflow profesional ----------
    void menuWorkflowProfesional() {
        if (!wajibLogin()) return;
        panelBaru(MENU[34]);
        CheckBox bertahap = Ui.centang(this, panel, "Bertahap: uji dulu, baru bangun");
        CheckBox varian = Ui.centang(this, panel, "Varian: bangun debug dan release");
        CheckBox cache = Ui.centang(this, panel, "Cache Gradle");
        CheckBox lingkungan = Ui.centang(this, panel, "Lingkungan production");
        tombolPanel("Lihat YAML workflow profesional", v -> {
            String yaml = MesinProyek.workflowProfesional(bertahap.isChecked(), varian.isChecked(),
                    cache.isChecked(), lingkungan.isChecked());
            teksPanel(yaml);
        });
        tombolPanel("Pasang workflow profesional ke repo", v -> {
            String yaml = MesinProyek.workflowProfesional(bertahap.isChecked(), varian.isChecked(),
                    cache.isChecked(), lingkungan.isChecked());
            konfirmasi("Pasang/timpa .github/workflows/profesional.yml di repo ini?", () ->
                    latar("Memasang workflow profesional...", () -> {
                        String err = unggahBerkasRepo(".github/workflows/profesional.yml",
                                yaml.getBytes(StandardCharsets.UTF_8),
                                "Pasang workflow profesional dari PLA");
                        if (err != null) tampilPesan("Gagal memasang: " + err);
                        else tampilPesan("Workflow profesional terpasang. Jalankan lewat menu 4.");
                    }));
        });
    }

    // ---------- 36 bandingkan dua build ----------
    void menuBandingkanBuild() {
        if (!wajibLogin()) return;
        panelBaru(MENU[35]);
        EditText idA = kolomPanel("ID pembangunan pertama", "ID dari riwayat menu 6", "", false);
        EditText idB = kolomPanel("ID pembangunan kedua", "ID dari riwayat menu 6", "", false);
        tombolPanel("Isi otomatis dua pembangunan terakhir", v ->
                latar("Memuat dua pembangunan terakhir...", () -> {
                    List<String> runs = muatRuns(2);
                    if (runs.size() < 2) { tampilPesan("Pembangunan kurang dari dua, belum bisa dibandingkan."); return; }
                    runOnUiThread(() -> {
                        idA.setText(String.valueOf(GitHubApi.ambilAngka(runs.get(0), "id", 0)));
                        idB.setText(String.valueOf(GitHubApi.ambilAngka(runs.get(1), "id", 0)));
                        teksPanel("Terisi: " + labelRun(runs.get(0)) + " dan " + labelRun(runs.get(1)));
                    });
                }));
        tombolPanel("Bandingkan dua build", v -> {
            String a = idA.getText().toString().trim(), b = idB.getText().toString().trim();
            if (!a.matches("\\d+") || !b.matches("\\d+")) {
                Ui.toast(this, "Isi ID pembangunan berupa angka");
                return;
            }
            latar("Membandingkan pembangunan " + a + " dan " + b + "...", () -> {
                GitHubApi.Hasil ha = GitHubApi.get(this, jalurRepo() + "/actions/runs/" + a);
                GitHubApi.Hasil hb = GitHubApi.get(this, jalurRepo() + "/actions/runs/" + b);
                if (!ha.ok()) { tampilError(ha); return; }
                if (!hb.ok()) { tampilError(hb); return; }
                runOnUiThread(() -> {
                    teksPanel("Build A: " + ringkasRun(ha.isi));
                    teksPanel("Build B: " + ringkasRun(hb.isi));
                    long durA = durasiRun(ha.isi), durB = durasiRun(hb.isi);
                    if (durA > 0 && durB > 0)
                        teksPanel("Selisih lama: A " + (durA / 1000) + " detik, B " + (durB / 1000)
                                + " detik, beda " + Math.abs(durA - durB) / 1000 + " detik.");
                    String shaA = GitHubApi.ambilString(ha.isi, "head_sha");
                    String shaB = GitHubApi.ambilString(hb.isi, "head_sha");
                    teksPanel(shaA.equals(shaB)
                            ? "Kedua build dari commit yang sama."
                            : "Commit berbeda: A " + shaA.substring(0, Math.min(7, shaA.length()))
                            + ", B " + shaB.substring(0, Math.min(7, shaB.length())) + ".");
                });
            });
        });
    }
    String ringkasRun(String run) {
        return "#" + GitHubApi.ambilAngka(run, "run_number", 0) + " "
                + GitHubApi.ambilString(run, "name") + ", status "
                + GitHubApi.ambilString(run, "status") + ", hasil "
                + GitHubApi.ambilString(run, "conclusion") + ", cabang "
                + GitHubApi.ambilString(run, "head_branch") + ", mulai "
                + tanggalRapi(GitHubApi.ambilString(run, "created_at"));
    }
    long durasiRun(String run) {
        long mulai = epochIso(GitHubApi.ambilString(run, "run_started_at"));
        if (mulai == 0) mulai = epochIso(GitHubApi.ambilString(run, "created_at"));
        long selesai = epochIso(GitHubApi.ambilString(run, "updated_at"));
        return (mulai > 0 && selesai > mulai) ? selesai - mulai : 0;
    }

    // ---------- 37 alat profesional ----------
    void menuAlatProfesional() {
        if (!wajibLogin()) return;
        panelBaru(MENU[36]);
        tombolPanel("Laporan repo (simpan ke PlaProjects)", v ->
                latar("Menyusun laporan repo...", () -> {
                    GitHubApi.Hasil info = GitHubApi.get(this, jalurRepo());
                    if (!info.ok()) { tampilError(info); return; }
                    List<String> runs = new ArrayList<>();
                    try { runs = muatRuns(5); } catch (Exception ignored) {}
                    GitHubApi.Hasil hr = GitHubApi.get(this, jalurRepo() + "/releases?per_page=5");
                    List<String> rilis = hr.ok() ? GitHubApi.objekArray(hr.isi) : new ArrayList<>();
                    StringBuilder lap = new StringBuilder();
                    lap.append("LAPORAN REPO ").append(owner).append('/').append(repo).append('\n');
                    lap.append("Tanggal: ").append(new SimpleDateFormat("d MMM yyyy HH:mm",
                            new Locale("id", "ID")).format(new Date())).append('\n');
                    lap.append("Status: ").append(GitHubApi.ambilBoolean(info.isi, "private", false)
                            ? "privat" : "publik").append('\n');
                    lap.append("Cabang bawaan: ").append(GitHubApi.ambilString(info.isi, "default_branch")).append('\n');
                    lap.append("Bahasa: ").append(GitHubApi.ambilString(info.isi, "language")).append('\n');
                    lap.append("Ukuran: ").append(ukuran(GitHubApi.ambilAngka(info.isi, "size", 0) * 1024)).append('\n');
                    lap.append("\nPembangunan terakhir:\n");
                    for (String run : runs) lap.append("- ").append(labelRun(run)).append('\n');
                    lap.append("\nRilis terakhir:\n");
                    for (String rel : rilis)
                        lap.append("- ").append(GitHubApi.ambilString(rel, "tag_name")).append(' ')
                                .append(GitHubApi.ambilString(rel, "name")).append('\n');
                    File tujuan = new File(folderPlaProjects(), "laporan-" + repo + ".txt");
                    Files.write(tujuan.toPath(), lap.toString().getBytes(StandardCharsets.UTF_8));
                    String teksLaporan = lap.toString();
                    runOnUiThread(() -> {
                        teksPanel(teksLaporan);
                        teksPanel("Laporan tersimpan di " + tujuan.getAbsolutePath());
                        tombolPanel("Salin laporan repo", v2 -> salin("Laporan repo", teksLaporan));
                    });
                }));
        tombolPanel("Audit berkas wajib repo", v -> latar("Mengaudit berkas wajib...", () -> {
            String[] wajib = {"README.md", ".gitignore", ".github/workflows/bangun-apk.yml",
                    "app/src/main/AndroidManifest.xml", "app/build.gradle.kts", "settings.gradle.kts"};
            StringBuilder hasil = new StringBuilder();
            for (String path : wajib) {
                GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/contents/"
                        + GitHubApi.pathRepo(path));
                hasil.append(h.ok() ? "Ada: " : "Tidak ada: ").append(path).append('\n');
            }
            String teksHasil = hasil.toString();
            runOnUiThread(() -> teksPanel("Hasil audit berkas wajib:\n" + teksHasil));
        }));
        tombolPanel("Lihat versi aplikasi dari gradle", v -> menuPaketVersi());
        tombolPanel("Arsip repo (unduh ZIP)", v ->
                unduhKePlaProjects(jalurRepo() + "/zipball/" + GitHubApi.seg(cabangBawaan),
                        repo + "-arsip.zip"));
        EditText tagDraf = kolomPanel("Tag draf rilis", "Contoh: v1.1.0-draf", "", false);
        tombolPanel("Buat draf rilis", v -> {
            String t = tagDraf.getText().toString().trim();
            if (t.isEmpty()) { Ui.toast(this, "Isi tag draf rilis"); return; }
            latar("Membuat draf rilis " + t + "...", () -> {
                GitHubApi.Hasil h = GitHubApi.post(this, jalurRepo() + "/releases",
                        "{\"tag_name\":" + GitHubApi.kutip(t) + ",\"draft\":true}");
                if (!h.ok()) { tampilError(h); return; }
                rilisTerakhirId = GitHubApi.ambilAngka(h.isi, "id", -1);
                rilisTerakhirTag = t;
                tampilPesan("Draf rilis " + t + " dibuat. Unggah APK lewat menu 12, "
                        + "lalu terbitkan dari menu 13 atau web GitHub.");
            });
        });
    }

    // ---------- 38 asisten proyek ----------
    void menuAsistenProyek() {
        panelBaru(MENU[37]);
        AsistenAi.tampilkan(this, panel, new AsistenAi.Penampil() {
            public void teks(String t) { teksPanel(t); }
            public EditText kolom(String label, String petunjuk, boolean banyak) {
                return kolomPanel(label, petunjuk, "", banyak);
            }
            public void tombol(String label, android.view.View.OnClickListener klik) {
                tombolPanel(label, klik);
            }
        }, "Kamu asisten di dalam aplikasi PLA Manajer untuk proyek GitHub "
                + owner + "/" + repo + ". Jawab Bahasa Indonesia, singkat, jelas, "
                + "ramah untuk pengguna tunanetra (tanpa tabel rumit).", 78);
    }
    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        if (AsistenAi.hasilSuara(this, kode, hasil, data, 78)) return;
        hasilPilihBerkas(kode, hasil, data);
    }

    // ---------- 39 PIN ----------
    void menuPin() {
        panelBaru(MENU[38]);
        boolean adaPin = !Ui.prefs(this).getString(kunciPin(), "").isEmpty();
        teksPanel(adaPin ? "Proyek ini sudah dikunci PIN. PIN diminta setiap membuka repo ini."
                : "Proyek ini belum dikunci PIN.");
        teksPanel("PIN disimpan sebagai hash bergaram, bukan PIN asli. "
                + "Bila PIN lupa, jalan satu-satunya menghapus data aplikasi.");
        EditText pinBaru = kolomPanel("PIN baru (angka, minimal 4 digit)", "PIN baru", "", false);
        pinBaru.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        tombolPanel(adaPin ? "Ganti PIN proyek" : "Kunci proyek dengan PIN ini", v -> {
            String pin = pinBaru.getText().toString().trim();
            if (pin.length() < 4 || !pin.matches("\\d+")) {
                Ui.toast(this, "PIN harus angka minimal 4 digit");
                return;
            }
            byte[] garamByte = new byte[16];
            new SecureRandom().nextBytes(garamByte);
            StringBuilder garam = new StringBuilder();
            for (byte b : garamByte) garam.append(String.format(Locale.US, "%02x", b));
            Ui.prefs(this).edit()
                    .putString(kunciGaramPin(), garam.toString())
                    .putString(kunciPin(), MesinProyek.hashPin(pin, garam.toString()))
                    .apply();
            teksPanel("PIN tersimpan. Lain kali membuka repo ini, PIN akan diminta.");
            Ui.nadaSelesai(this);
        });
        if (adaPin) {
            EditText pinLama = kolomPanel("PIN lama untuk menghapus kunci", "PIN lama", "", false);
            pinLama.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            tombolPanel("Hapus kunci PIN proyek", v -> {
                String garam = Ui.prefs(this).getString(kunciGaramPin(), "");
                String hash = Ui.prefs(this).getString(kunciPin(), "");
                if (!MesinProyek.pinCocok(pinLama.getText().toString().trim(), garam, hash)) {
                    Ui.toast(this, "PIN lama salah, kunci tidak dihapus");
                    return;
                }
                Ui.prefs(this).edit().remove(kunciPin()).remove(kunciGaramPin()).apply();
                teksPanel("Kunci PIN dihapus. Repo ini terbuka tanpa PIN.");
                Ui.nadaSelesai(this);
            });
        }
    }

    // ---------- 40 unggah folder proyek ----------
    void menuUnggahFolder() {
        if (!wajibLogin()) return;
        panelBaru(MENU[39]);
        File akar = folderPlaProjects();
        File[] anak = akar.listFiles();
        List<File> folder = new ArrayList<>();
        if (anak != null) for (File f : anak) if (f.isDirectory()) folder.add(f);
        folder.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        teksPanel(folder.isEmpty()
                ? "Belum ada folder proyek di " + akar.getAbsolutePath()
                + ". Buat proyek dulu di layar Proyek."
                : folder.size() + " folder proyek di PlaProjects. Ketuk folder untuk mengunggah "
                + "semua berkasnya ke repo " + owner + "/" + repo + ". "
                + "Folder .git dan build dilewati. Laporan berhasil/gagal per berkas.");
        for (File f : folder)
            tombolPanel("Unggah folder proyek " + f.getName() + " ke repo", v ->
                    konfirmasi("Unggah semua berkas folder " + f.getName()
                            + " ke repo " + owner + "/" + repo + "? Berkas sama akan ditimpa.", () ->
                            unggahFolderRekursif(f)));
    }
    void unggahFolderRekursif(File folderProyek) {
        latar("Mengunggah folder " + folderProyek.getName() + " ke repo...", () -> {
            List<File> semua = new ArrayList<>();
            kumpulkanBerkas(folderProyek, semua);
            List<String> laporan = new ArrayList<>();
            int berhasil = 0, gagal = 0, dilewati = 0;
            for (File f : semua) {
                String rel = folderProyek.toPath().relativize(f.toPath()).toString()
                        .replace(File.separatorChar, '/');
                if (f.length() > 25L * 1024 * 1024) {
                    dilewati++;
                    laporan.add("DILEWATI " + rel + ": " + ukuran(f.length())
                            + " terlalu besar untuk contents API");
                    continue;
                }
                try {
                    byte[] data = Files.readAllBytes(f.toPath());
                    String err = unggahBerkasRepo(rel, data,
                            "Unggah " + rel + " dari folder proyek PLA");
                    if (err == null) { berhasil++; laporan.add("BERHASIL " + rel); }
                    else { gagal++; laporan.add("GAGAL " + rel + ": " + err); }
                } catch (Exception e) {
                    gagal++;
                    laporan.add("GAGAL " + rel + ": " + e.getMessage());
                }
            }
            String ringkas = "Unggah folder " + folderProyek.getName() + " selesai: "
                    + berhasil + " berhasil, " + gagal + " gagal, " + dilewati + " dilewati, "
                    + "dari " + semua.size() + " berkas.";
            final int gagalAkhir = gagal;
            runOnUiThread(() -> {
                teksPanel(ringkas);
                for (String baris : laporan) teksPanel(baris);
                status.setText(ringkas);
                if (gagalAkhir == 0) Ui.nadaSelesai(this);
            });
        });
    }
    static void kumpulkanBerkas(File folder, List<File> hasil) {
        File[] anak = folder.listFiles();
        if (anak == null) return;
        Arrays.sort(anak, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File f : anak) {
            if (f.isDirectory()) {
                String n = f.getName();
                if (n.equals(".git") || n.equals("build") || n.equals(".gradle")) continue;
                kumpulkanBerkas(f, hasil);
            } else hasil.add(f);
        }
    }
}
