package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Detail repo persis pla-Manager lama: kepala "Repo: <nama>" +
 * "Status: Privat/Publik\nNama lengkap: ...", 40 menu dialog persis
 * lama, tombol Kembali di akhir. Menu 1 membuka layar Berkas repo,
 * sunting kode Alat Profesional membuka layar editor bernomor baris.
 * Bunyi selesai hanya di titik lama: ZIP repo diunduh/diekstrak,
 * unggah folder selesai bersih, aset rilis diunduh.
 */
public class RepoDetailActivity extends Activity {
    String repoName = "";
    String repoFullName = "";
    String repoOwner = "";
    boolean repoPrivate = false;
    String repoHtmlUrl = "";
    LinearLayout isi;
    String layarKini = "utama"; // utama | berkas | kode
    String pathBerkasKini = "";

    static final int PILIH_UNGGAH = 3;
    static final int PILIH_APK_RILIS = 12;
    static final int PILIH_ZIP_PULIH = 27;
    static final int PILIH_IKON = 30;
    static final int PILIH_GANTI_ASET = 31;
    static final int KODE_SUARA_AI = 78;

    String pendingTag = "", pendingNamaRilis = "", pendingCatatan = "";
    boolean pendingDraft = false, pendingPrarilis = false;
    Rilis pendingGantiRilis;
    Aset pendingGantiAset;
    volatile boolean unggahBerhenti = false;
    AlertDialog dialogUnggah;
    TextView teksKemajuanUnggah;
    ProgressBar bilahKemajuanUnggah;

    static final class Run {
        long id; String nama, status, hasil, dibuat, diubah, cabang;
    }
    static final class Artefak {
        long id; String nama, urlUnduh; long ukuran; boolean kedaluwarsa;
    }
    static final class Aset {
        long id; String nama, url; long ukuran; long unduhan;
    }
    static final class Rilis {
        long id; String tag, nama, catatan, urlUnggah;
        List<Aset> aset = new ArrayList<>();
    }
    static final class BerkasRepo {
        String nama, path, jenis, sha; long ukuran;
    }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        repoName = getIntent().getStringExtra("repo_name");
        if (repoName == null) repoName = "";
        repoFullName = getIntent().getStringExtra("repo_full_name");
        if (repoFullName == null) repoFullName = "";
        repoPrivate = getIntent().getBooleanExtra("repo_private", false);
        repoHtmlUrl = getIntent().getStringExtra("repo_url");
        if (repoHtmlUrl == null) repoHtmlUrl = "";
        repoOwner = repoFullName.contains("/")
                ? repoFullName.substring(0, repoFullName.indexOf('/')) : "";
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        pasangAksiAi();
        tampilUtama();
        periksaPinProyek();
    }

    public void onBackPressed() {
        if ("berkas".equals(layarKini) || "kode".equals(layarKini)) tampilUtama();
        else super.onBackPressed();
    }

    int dp(int nilai) {
        return (int) (nilai * getResources().getDisplayMetrics().density + 0.5f);
    }

    LinearLayout.LayoutParams penuh() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    void toastPanjang(String pesan) {
        Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
    }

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

    void dialogTeks(String judul, String pesan) {
        new AlertDialog.Builder(this).setTitle(judul).setMessage(pesan)
                .setPositiveButton("Tutup", null).show();
    }

    void notifikasi(String judul, String pesan) {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel(
                        "pla_file_channel", "Operasi File",
                        NotificationManager.IMPORTANCE_DEFAULT));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, "pla_file_channel")
                    : new Notification.Builder(this);
            nm.notify(1003, b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(judul).setContentText(pesan)
                    .setAutoCancel(true).build());
        } catch (Exception ignored) {}
    }

    // ---------- layar utama 40 menu ----------
    void tampilUtama() {
        layarKini = "utama";
        isi.removeAllViews();
        Ui.judul(this, isi, "Repo: " + repoName);
        Ui.teks(this, isi, "Status: " + (repoPrivate ? "Privat" : "Publik")
                + "\nNama lengkap: " + repoFullName);
        menu("1. Buka berkas", v -> tampilBerkas(""));
        menu("2. Tambah berkas (ketik teks)", v -> dialogTambahBerkasTeks());
        menu("3. Pindah Arah / Unggah berkas dari HP", v -> pilihBerkas(PILIH_UNGGAH, "*/*", false));
        menu("4. Bangun APK dari repo ini", v -> dialogMetodeBangun());
        menu("5. Cek status pembangunan APK", v -> dialogStatusTerbaru());
        menu("6. Riwayat pembangunan", v -> dialogRiwayatBangun());
        menu("7. Unduh APK terbaru", v -> unduhApkTerbaru());
        menu("8. Lihat workflow dan log", v -> tampilLogBangun());
        menu("9. Hapus artefak", v -> dialogArtefak());
        menu("10. Lindungi dari tanda tangan ulang", v -> dialogLindungiTandaTangan());
        menu("11. Kunci terikat tanda tangan", v -> tanyaKeystore("MANUAL"));
        menu("12. Buat rilis & unggah APK", v -> dialogSaluranRilis());
        menu("13. Daftar rilis & hapus rilis", v -> dialogKelolaRilis());
        menu("14. Riwayat commit (lihat & kembalikan)", v -> dialogRiwayatCommit());
        menu("15. Secrets dan Variables", v -> dialogSecrets());
        menu("16. Info repositori", v -> tampilInfoRepo());
        menu("17. Unduh repositori (ZIP)", v -> unduhZipRepo());
        menu("18. Ubah status privasi", v -> dialogPrivasi());
        menu("19. Ganti nama repositori", v -> dialogGantiNamaRepo());
        menu("20. Salin tautan repositori", v -> salinTautan());
        menu("21. Bagikan tautan repositori", v -> bagikanTautan());
        menu("22. Situs web (GitHub Pages)", v -> tampilPages());
        menu("23. Tautan repositori (lihat & salin)", v -> dialogTautan());
        menu("24. Hapus repositori", v -> dialogHapusRepo());
        menu("25. Duplikat repositori (fork)", v -> dialogFork());
        menu("26. Pratinjau ikon & nama aplikasi", v -> tampilPratinjau());
        menu("27. Pulihkan proyek dari ZIP cadangan",
                v -> pilihBerkas(PILIH_ZIP_PULIH, null, true));
        menu("28. Antrean pembuatan", v -> tampilAntrean());
        menu("29. Atur nama paket & versi aplikasi", v -> dialogPaketVersi());
        menu("30. Unggah & potong ikon aplikasi", v -> pilihBerkas(PILIH_IKON, "image/*", false));
        menu("31. Atur izin aplikasi", v -> dialogIzinAplikasi());
        menu("32. Daftar cabang (branch)", v -> tampilCabang());
        menu("33. Tanda tangan aplikasi (status)", v -> tampilStatusTandaTangan());
        menu("34. Jadwalkan pembuatan", v -> dialogJadwal());
        menu("35. Workflow Profesional (bertahap, varian, cache, lingkungan)",
                v -> dialogWorkflowProfesional());
        menu("36. Bandingkan Dua Build", v -> bandingkanBuild());
        menu("37. Alat Profesional (laporan, audit, versi, arsip, draf)",
                v -> dialogAlatProfesional());
        menu("38. Asisten AI Proyek (tanpa kunci API)", v -> {
            pasangAksiAi(); // pastikan aksi menunjuk layar ini
            AsistenAi.tampilkanProyek(this, repoOwner, repoName, KODE_SUARA_AI);
        });
        menu("39. Kunci Proyek dengan PIN", v -> dialogPin());
        menu("40. Unggah Folder Proyek ke Repo", v -> pemilihFolderUnggah());
        Ui.tombol(this, isi, "Kembali", v -> finish());
    }

    /**
     * Sambungkan Asisten AI ke layar ini: editor kode (menu 1),
     * dialog rilis (menu 12, saluran sudah dipilih di Asisten),
     * dan pemantau build (menu 4).
     */
    void pasangAksiAi() {
        AsistenAi.pasangAksiProyek(new AsistenAi.AksiProyek() {
            public void bukaEditorKode(String path) {
                String bersih = path == null ? "" : path.trim();
                while (bersih.startsWith("/")) bersih = bersih.substring(1);
                if (bersih.isEmpty()) {
                    Ui.toast(RepoDetailActivity.this,
                            "Path berkas dari AI kosong.");
                    return;
                }
                final String pathBerkas = bersih;
                Ui.toast(RepoDetailActivity.this, "Memuat isi file...");
                latar(() -> {
                    try {
                        GitHubApi.Hasil h = GitHubApi.get(
                                RepoDetailActivity.this,
                                jalurRepo() + "/contents/"
                                        + GitHubApi.pathRepo(pathBerkas));
                        if (!h.ok()) return null;
                        BerkasRepo f = new BerkasRepo();
                        f.path = pathBerkas;
                        f.nama = GitHubApi.ambilString(h.isi, "name");
                        if (f.nama.isEmpty())
                            f.nama = pathBerkas.substring(
                                    pathBerkas.lastIndexOf('/') + 1);
                        f.jenis = GitHubApi.ambilString(h.isi, "type");
                        f.ukuran = GitHubApi.ambilAngka(h.isi, "size", 0);
                        f.sha = GitHubApi.ambilString(h.isi, "sha");
                        return f;
                    } catch (Exception e) {
                        return null;
                    }
                }, f -> {
                    if (f == null || !"file".equals(f.jenis)) {
                        toastPanjang("Berkas " + pathBerkas
                                + " tidak ditemukan di repo.");
                        return;
                    }
                    lihatEditBerkas(f);
                });
            }

            public void pakaiCatatanRilis(String catatan, boolean draf,
                                          boolean prarilis) {
                pendingCatatan = catatan == null ? "" : catatan;
                pendingDraft = draf;
                pendingPrarilis = prarilis;
                dialogBuatRilis();
            }

            public void pantauBuild() {
                RepoDetailActivity.this.pantauBuild();
            }
        });
    }

    void menu(String label, View.OnClickListener klik) {
        Ui.tombol(this, isi, label, klik);
    }

    void pilihBerkas(int kode, String tipe, boolean dokumen) {
        try {
            Intent i = new Intent(dokumen ? Intent.ACTION_OPEN_DOCUMENT
                    : Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            if (kode == PILIH_ZIP_PULIH) {
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"application/zip", "application/x-zip-compressed"});
            } else if (kode == PILIH_GANTI_ASET) {
                i.setType("*/*");
            } else {
                i.setType(tipe);
            }
            startActivityForResult(i, kode);
        } catch (Exception e) {
            Ui.toast(this, "Pemilih berkas tidak tersedia.");
        }
    }

    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        if (AsistenAi.hasilSuara(this, kode, hasil, data, KODE_SUARA_AI)) return;
        if (hasil != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (kode == PILIH_UNGGAH) unggahBerkasDariHp(uri);
        else if (kode == PILIH_APK_RILIS) buatRilisDanUnggah(uri);
        else if (kode == PILIH_ZIP_PULIH) pulihkanDariZip(uri);
        else if (kode == PILIH_IKON) unggahIkon(uri);
        else if (kode == PILIH_GANTI_ASET) {
            Rilis r = pendingGantiRilis;
            Aset a = pendingGantiAset;
            pendingGantiRilis = null;
            pendingGantiAset = null;
            if (r != null && a != null) gantiAsetRilis(r, a, uri);
        }
    }

    byte[] bacaUri(Uri uri) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) return null;
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    String namaUri(Uri uri, String cadangan) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.getString(idx) != null) return c.getString(idx);
            }
        } catch (Exception ignored) {
        } finally { if (c != null) c.close(); }
        return cadangan;
    }

    // ---------- pemanggil API pemblokir (benang latar) ----------
    String jalurRepo() {
        return "/repos/" + GitHubApi.seg(repoOwner) + "/" + GitHubApi.seg(repoName);
    }

    List<Run> daftarRun() {
        try {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/actions/runs?per_page=20");
            if (!h.ok()) return null;
            List<Run> daftar = new ArrayList<>();
            for (String o : GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "workflow_runs")))
                daftar.add(bacaRun(o));
            return daftar;
        } catch (Exception e) { return null; }
    }

    Run bacaRun(String o) {
        Run r = new Run();
        r.id = GitHubApi.ambilAngka(o, "id", 0);
        r.nama = GitHubApi.ambilString(o, "name");
        if (r.nama.isEmpty()) r.nama = "Build";
        r.status = GitHubApi.ambilString(o, "status");
        r.hasil = GitHubApi.ambilString(o, "conclusion");
        r.dibuat = GitHubApi.ambilString(o, "created_at");
        r.diubah = GitHubApi.ambilString(o, "updated_at");
        r.cabang = GitHubApi.ambilString(o, "head_branch");
        return r;
    }

    Run runTerbaru(String pemilik, String repo) {
        try {
            GitHubApi.Hasil h = GitHubApi.get(this, "/repos/" + GitHubApi.seg(pemilik)
                    + "/" + GitHubApi.seg(repo) + "/actions/runs?per_page=1");
            if (!h.ok()) return null;
            List<String> daftar = GitHubApi.objekArray(
                    GitHubApi.ambilMentah(h.isi, "workflow_runs"));
            return daftar.isEmpty() ? null : bacaRun(daftar.get(0));
        } catch (Exception e) { return null; }
    }

    Run runById(long id) {
        try {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/actions/runs/" + id);
            return h.ok() ? bacaRun(h.isi) : null;
        } catch (Exception e) { return null; }
    }

    List<Artefak> daftarArtefak() {
        try {
            GitHubApi.Hasil h = GitHubApi.get(this,
                    jalurRepo() + "/actions/artifacts?per_page=30");
            if (!h.ok()) return null;
            List<Artefak> daftar = new ArrayList<>();
            for (String o : GitHubApi.objekArray(GitHubApi.ambilMentah(h.isi, "artifacts"))) {
                Artefak a = new Artefak();
                a.id = GitHubApi.ambilAngka(o, "id", 0);
                a.nama = GitHubApi.ambilString(o, "name");
                a.ukuran = GitHubApi.ambilAngka(o, "size_in_bytes", 0);
                a.kedaluwarsa = GitHubApi.ambilBoolean(o, "expired", false);
                a.urlUnduh = GitHubApi.ambilString(o, "archive_download_url");
                daftar.add(a);
            }
            return daftar;
        } catch (Exception e) { return null; }
    }

    List<Rilis> daftarRilisRinci() {
        try {
            GitHubApi.Hasil h = GitHubApi.get(this, jalurRepo() + "/releases");
            if (!h.ok()) return null;
            List<Rilis> daftar = new ArrayList<>();
            for (String o : GitHubApi.objekArray(h.isi)) {
                Rilis r = new Rilis();
                r.id = GitHubApi.ambilAngka(o, "id", 0);
                r.tag = GitHubApi.ambilString(o, "tag_name");
                r.nama = GitHubApi.ambilString(o, "name");
                r.catatan = GitHubApi.ambilString(o, "body");
                String unggah = GitHubApi.ambilString(o, "upload_url");
                int kurung = unggah.indexOf('{');
                r.urlUnggah = kurung >= 0 ? unggah.substring(0, kurung) : unggah;
                for (String ao : GitHubApi.objekArray(GitHubApi.ambilMentah(o, "assets"))) {
                    Aset a = new Aset();
                    a.id = GitHubApi.ambilAngka(ao, "id", 0);
                    a.nama = GitHubApi.ambilString(ao, "name");
                    a.ukuran = GitHubApi.ambilAngka(ao, "size", 0);
                    a.unduhan = GitHubApi.ambilAngka(ao, "download_count", 0);
                    a.url = GitHubApi.ambilString(ao, "url");
                    r.aset.add(a);
                }
                daftar.add(r);
            }
            return daftar;
        } catch (Exception e) { return null; }
    }

    List<BerkasRepo> daftarIsiRepo(String path) {
        try {
            GitHubApi.Hasil h = GitHubApi.get(this,
                    jalurRepo() + "/contents/" + GitHubApi.pathRepo(path));
            if (!h.ok()) return null;
            List<BerkasRepo> daftar = new ArrayList<>();
            for (String o : GitHubApi.objekArray(h.isi)) {
                BerkasRepo f = new BerkasRepo();
                f.nama = GitHubApi.ambilString(o, "name");
                f.path = GitHubApi.ambilString(o, "path");
                f.jenis = GitHubApi.ambilString(o, "type");
                f.ukuran = GitHubApi.ambilAngka(o, "size", 0);
                f.sha = GitHubApi.ambilString(o, "sha");
                daftar.add(f);
            }
            return daftar;
        } catch (Exception e) { return null; }
    }

    String isiBerkasBase64(String path) {
        return isiBerkasBase64Ref(path, null);
    }

    String isiBerkasBase64Ref(String path, String ref) {
        try {
            String jalur = jalurRepo() + "/contents/" + GitHubApi.pathRepo(path)
                    + (ref == null ? "" : "?ref=" + GitHubApi.kueri(ref));
            GitHubApi.Hasil h = GitHubApi.get(this, jalur);
            if (!h.ok()) return null;
            String b64 = GitHubApi.ambilString(h.isi, "content");
            return b64.isEmpty() ? null : b64.replace("\n", "");
        } catch (Exception e) { return null; }
    }

    String teksDariBase64(String b64) {
        return new String(GitHubApi.dariBase64(b64), StandardCharsets.UTF_8);
    }

    boolean unggahKeRepo(String path, byte[] data) {
        return GitHubApi.upsertBerkas(this, repoOwner, repoName, path,
                GitHubApi.base64(data), "Upload dari Aplikasi");
    }

    // ---------- menu 1: Buka berkas (layar sendiri persis lama) ----------
    void tampilBerkas(String path) {
        layarKini = "berkas";
        pathBerkasKini = path;
        isi.removeAllViews();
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

    String formatUkuran(long byte_) {
        if (byte_ <= 0) return "";
        double kb = byte_ / 1024.0;
        return kb > 1024 ? String.format(Locale.US, "%.1f MB", kb / 1024)
                : String.format(Locale.US, "%.1f KB", kb);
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

    static String gabung(java.util.Collection<String> daftar, String pemisah) {
        StringBuilder sb = new StringBuilder();
        for (String x : daftar) {
            if (sb.length() > 0) sb.append(pemisah);
            sb.append(x);
        }
        return sb.toString();
    }

    String formatTanggal(String iso, String pola) {
        try {
            Date t = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).parse(iso);
            return new SimpleDateFormat(pola, Locale.getDefault()).format(t);
        } catch (Exception e) { return iso; }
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

    // ---------- menu 4 & 11: bangun APK / keystore ----------
    void dialogMetodeBangun() {
        String[] pilihan = {"Bangun dari File ZIP", "Bangun dari Kode yang Sudah Ada"};
        new AlertDialog.Builder(this).setTitle("Pilih Metode Bangun APK")
                .setItems(pilihan, (d, w) -> tanyaKeystore(w == 0 ? "ZIP" : "KODE"))
                .show();
    }

    void tanyaKeystore(String metode) {
        new AlertDialog.Builder(this)
                .setTitle("Kunci Keamanan (Keystore)")
                .setMessage("Gunakan kunci dari GitHub Secrets, atau buat kunci sendiri yang disimpan di aplikasi PLA?")
                .setPositiveButton("Buat Kunci Sendiri",
                        (d, w) -> dialogBuatKeystore(metode))
                .setNegativeButton("Gunakan GitHub Secrets",
                        (d, w) -> pasangWorkflowDanBangun())
                .show();
    }

    void dialogBuatKeystore(String metode) {
        LinearLayout wadah = wadahDialog();
        EditText alias = kolomDialog(wadah, "Nama Alias (contoh: mykey)");
        EditText sandi = kolomDialog(wadah, "Password Kunci");
        new AlertDialog.Builder(this).setTitle("Buat Kunci Sendiri").setView(wadah)
                .setPositiveButton("Simpan & Bangun", (d, w) -> {
                    String a = alias.getText().toString();
                    if (a.isEmpty()) a = "plakey";
                    String p = sandi.getText().toString();
                    if (p.isEmpty()) p = "password123";
                    Ui.prefs(this).edit()
                            .putString("keystore_alias", a)
                            .putString("keystore_pass", p)
                            .putBoolean("has_custom_keystore", true).apply();
                    Ui.toast(this, "Kunci disimpan. Memulai Build...");
                    pasangWorkflowDanBangun();
                })
                .setNegativeButton("Batal", null).show();
    }

    void pasangWorkflowDanBangun() {
        Ui.toast(this, "Menyiapkan workflow di GitHub...");
        latar(() -> GitHubApi.pasangWorkflow(this, repoOwner, repoName,
                MesinProyek.workflowBangun(), "Setup APK Builder Workflow"), ok -> {
            if (Boolean.TRUE.equals(ok)) {
                toastPanjang("Workflow dipasang! Memantau build sampai selesai.");
                masukAntrean();
                pantauBuild();
            } else {
                Ui.toast(this, "Gagal memasang workflow.");
            }
        });
    }

    void masukAntrean() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("build_queue", MODE_PRIVATE);
        Set<String> set = new HashSet<>(prefs.getStringSet("queue", new HashSet<>()));
        set.add(repoOwner + "/" + repoName);
        prefs.edit().putStringSet("queue", set).apply();
    }

    void pantauBuild() {
        long mulai = System.currentTimeMillis();
        TextView tv = new TextView(this);
        tv.setText("Menunggu build dimulai di GitHub...\nSudah berjalan: 00:00");
        tv.setPadding(dp(24), dp(16), dp(24), dp(6));
        tv.setContentDescription("Status menunggu pembangunan APK");
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Pembangunan APK Berjalan").setView(tv)
                .setNegativeButton("Tutup (build tetap berjalan)", null).create();
        dlg.show();
        new Thread(() -> {
            String selesai = null;
            while (selesai == null) {
                try { Thread.sleep(5000); } catch (Exception e) { return; }
                long lewat = (System.currentTimeMillis() - mulai) / 1000;
                String mmss = String.format(Locale.US, "%02d:%02d", lewat / 60, lewat % 60);
                Run keadaan = runTerbaru(repoOwner, repoName);
                if (keadaan != null && "completed".equals(keadaan.status)) {
                    selesai = keadaan.hasil.isEmpty() ? "selesai" : keadaan.hasil;
                    final String hasil = selesai;
                    runOnUiThread(() -> tv.setText("Build selesai: "
                            + hasil.toUpperCase(Locale.US)
                            + "\nTotal durasi tunggu: " + mmss));
                } else {
                    final String status = keadaan != null ? keadaan.status : "menunggu";
                    runOnUiThread(() -> tv.setText("Build sedang berjalan di GitHub (status: "
                            + status + ")...\nSudah berjalan: " + mmss));
                }
                if (!dlg.isShowing() && selesai == null) break;
            }
            if (selesai == null) return;
            final String hasil = selesai;
            notifikasi("Pembangunan APK selesai",
                    "Hasil: " + hasil.toUpperCase(Locale.US) + " untuk " + repoName);
            String uji = "";
            if ("success".equals(hasil)) {
                List<Artefak> artefak = daftarArtefak();
                boolean adaApk = false;
                if (artefak != null)
                    for (Artefak a : artefak)
                        if (!a.kedaluwarsa && a.ukuran > 0) adaApk = true;
                uji = "\n\nUji dasar otomatis: artefak hasil build "
                        + (adaApk ? "ADA dan tidak kosong — LOLOS"
                                  : "tidak ditemukan — PERIKSA menu 9") + ".";
            }
            final String ujiAkhir = uji;
            runOnUiThread(() -> {
                if (isFinishing() || !dlg.isShowing()) return;
                new AlertDialog.Builder(this).setTitle("Pembangunan Selesai")
                        .setMessage("Hasil: " + hasil.toUpperCase(Locale.US) + ujiAkhir
                                + "\n\nUnduh hasilnya dari menu 7 (Unduh APK terbaru) — tetap di dalam aplikasi.")
                        .setPositiveButton("Tutup", (d, w) -> dlg.dismiss())
                        .setNeutralButton("Kirim Status", (d, w) -> kirimStatusBuild())
                        .show();
            });
        }).start();
    }

    // ---------- menu 5 & 6: status & riwayat build ----------
    void dialogStatusTerbaru() {
        Ui.toast(this, "Memuat status...");
        latar(this::daftarRun, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Belum ada build.");
                return;
            }
            List<Run> terbaru = daftar.subList(0, Math.min(3, daftar.size()));
            String[] label = new String[terbaru.size()];
            for (int i = 0; i < terbaru.size(); i++) {
                Run r = terbaru.get(i);
                label[i] = (i + 1) + ". " + r.nama + "\n   Status: " + r.status
                        + " | Hasil: " + (r.hasil.isEmpty() ? "berjalan" : r.hasil);
            }
            new AlertDialog.Builder(this).setTitle("Status Build Terbaru")
                    .setItems(label, (d, w) -> detailRun(terbaru.get(w)))
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void dialogRiwayatBangun() {
        Ui.toast(this, "Memuat riwayat...");
        latar(this::daftarRun, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Belum ada build.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                Run r = daftar.get(i);
                label[i] = (i + 1) + ". " + r.nama + " - "
                        + (r.hasil.isEmpty() ? r.status : r.hasil);
            }
            new AlertDialog.Builder(this)
                    .setTitle("Riwayat Pembangunan (" + daftar.size() + ")")
                    .setItems(label, (d, w) -> detailRun(daftar.get(w)))
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void detailRun(Run r) {
        new AlertDialog.Builder(this).setTitle(r.nama)
                .setMessage("Status: " + r.status + "\nHasil: "
                        + (r.hasil.isEmpty() ? "masih berjalan" : r.hasil)
                        + "\nDibuat: " + r.dibuat
                        + "\n\nDetail lengkap langkah build ada di menu 8 (Lihat workflow dan log) — semua di dalam aplikasi.")
                .setPositiveButton("Jalankan Ulang", (d, w) -> latar(() -> {
                    try {
                        return GitHubApi.post(this, jalurRepo() + "/actions/runs/"
                                + r.id + "/rerun", "{}").kode == 201;
                    } catch (Exception e) { return false; }
                }, ok -> {
                    toastPanjang(Boolean.TRUE.equals(ok)
                            ? "Build dijalankan ulang." : "Gagal menjalankan ulang.");
                    if (Boolean.TRUE.equals(ok)) pantauBuild();
                }))
                .setNeutralButton("Batalkan Build", (d, w) -> latar(() -> {
                    try {
                        return GitHubApi.post(this, jalurRepo() + "/actions/runs/"
                                + r.id + "/cancel", "{}").kode == 202;
                    } catch (Exception e) { return false; }
                }, ok -> toastPanjang(Boolean.TRUE.equals(ok)
                        ? "Permintaan batal dikirim."
                        : "Gagal membatalkan (mungkin sudah selesai).")))
                .setNegativeButton("Tutup", null).show();
    }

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
        } catch (Exception e) {
            toastPanjang("Gagal membagikan: " + e.getMessage());
        }
    }

    void periksaIsiApk(File berkas) {
        latar(() -> {
            try (ZipFile zip = new ZipFile(berkas)) {
                List<String> nama = new ArrayList<>();
                List<ZipEntry> entri = Collections.list(zip.entries());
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

    // ---------- menu 8: log build terakhir + penjelasan ----------
    void tampilLogBangun() {
        toastPanjang("Mengambil log build...");
        latar(() -> {
            try {
                GitHubApi.Hasil runs = GitHubApi.get(this,
                        jalurRepo() + "/actions/runs?per_page=1");
                if (!runs.ok()) return "Gagal mengambil run.";
                List<String> daftarRun = GitHubApi.objekArray(
                        GitHubApi.ambilMentah(runs.isi, "workflow_runs"));
                if (daftarRun.isEmpty()) return "Belum ada build.";
                long runId = GitHubApi.ambilAngka(daftarRun.get(0), "id", 0);
                GitHubApi.Hasil jobs = GitHubApi.get(this,
                        jalurRepo() + "/actions/runs/" + runId + "/jobs");
                if (!jobs.ok()) return "Gagal mengambil jobs.";
                List<String> daftarJob = GitHubApi.objekArray(
                        GitHubApi.ambilMentah(jobs.isi, "jobs"));
                if (daftarJob.isEmpty()) return "Tidak ada job.";
                long jobId = GitHubApi.ambilAngka(daftarJob.get(0), "id", 0);
                String namaJob = GitHubApi.ambilString(daftarJob.get(0), "name");
                GitHubApi.Hasil log = GitHubApi.get(this,
                        jalurRepo() + "/actions/jobs/" + jobId + "/logs");
                if (!log.ok())
                    return "Log belum tersedia (build mungkin masih berjalan).";
                String penuh = log.isi;
                String ekor = penuh.length() > 4000
                        ? penuh.substring(penuh.length() - 4000) : penuh;
                return "Job: " + namaJob + "\n\n...potongan akhir log...\n" + ekor;
            } catch (Exception e) { return "Error: " + e.getMessage(); }
        }, log -> {
            String jelas = MesinProyek.jelaskanLog(log);
            dialogTeks("Log Build Terakhir",
                    jelas.isEmpty() ? log : jelas + "\n\n----- LOG ASLI -----\n" + log);
        });
    }

    // ---------- menu 9 & 10 ----------
    void dialogArtefak() {
        Ui.toast(this, "Memuat artefak...");
        latar(this::daftarArtefak, daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Tidak ada artefak.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                Artefak a = daftar.get(i);
                label[i] = (i + 1) + ". " + a.nama + " (" + (a.ukuran / 1024) + " KB)"
                        + (a.kedaluwarsa ? " [KADALUARSA]" : "");
            }
            new AlertDialog.Builder(this)
                    .setTitle("Artefak Build (" + daftar.size() + ") - Ketuk untuk hapus")
                    .setItems(label, (d, w) -> {
                        Artefak target = daftar.get(w);
                        new AlertDialog.Builder(this).setTitle("Hapus Artefak?")
                                .setMessage("Hapus '" + target.nama + "' permanen?")
                                .setPositiveButton("HAPUS", (d2, w2) -> latar(() -> {
                                    try {
                                        return GitHubApi.hapus(this, jalurRepo()
                                                + "/actions/artifacts/" + target.id).ok();
                                    } catch (Exception e) { return false; }
                                }, ok -> Ui.toast(this, Boolean.TRUE.equals(ok)
                                        ? "Berhasil dihapus" : "Gagal menghapus")))
                                .setNegativeButton("Batal", null).show();
                    })
                    .setPositiveButton("Tutup", null).show();
        });
    }

    void dialogLindungiTandaTangan() {
        String pesan = "Agar APK tidak bisa ditandatangani ulang oleh orang lain:\n\n"
                + "1. Simpan kunci (keystore) di GitHub Secrets, JANGAN di repo publik.\n"
                + "2. Gunakan password kuat untuk keystore.\n"
                + "3. Jangan pernah membagikan file .jks/.keystore.\n"
                + "4. Aktifkan \"App Signing by Google Play\" jika publish ke Play Store.\n\n"
                + "PLA Manajer menyimpan kunci lokal di folder privat aplikasi (aman).";
        new AlertDialog.Builder(this).setTitle("Lindungi dari Tanda Tangan Ulang")
                .setMessage(pesan)
                .setPositiveButton("Lihat Secrets & Variables", (d, w) -> dialogSecrets())
                .setNegativeButton("Tutup", null).show();
    }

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
            Ui.nadaSelesai(this); // titik bunyi lama: aset rilis selesai diunduh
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
            Ui.nadaSelesai(this); // titik bunyi lama: ZIP repo selesai diunduh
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
            Ui.nadaSelesai(this); // titik bunyi lama: ZIP selesai diekstrak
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
        new AlertDialog.Builder(this).setTitle("Tautan Repositori")
                .setMessage("Repo: " + repoHtmlUrl + "\n\nSitus (Pages): " + pages)
                .setPositiveButton("Salin Tautan Repo", (d, w) -> salinTautan())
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
        Intent i = new Intent(this, PenerimaJadwalBuild.class);
        if (aksi != null) i.setAction(aksi);
        i.putExtra("owner", repoOwner);
        i.putExtra("repo", repoName);
        PendingIntent pi = PendingIntent.getBroadcast(this, kode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, picu, pi);
    }

    /** Penerima alarm jadwal build & pengingat rilis persis lama.
     *  Terdaftar di manifest: .RepoDetailActivity$PenerimaJadwalBuild */
    public static class PenerimaJadwalBuild extends BroadcastReceiver {
        public void onReceive(Context context, Intent intent) {
            String pemilik = intent.getStringExtra("owner");
            String repo = intent.getStringExtra("repo");
            if (pemilik == null || repo == null) return;
            if ("com.pla.manajer.REMIND_RELEASE".equals(intent.getAction())) {
                notifikasiStatis(context, "Pengingat Rilis",
                        "Waktunya menyiapkan rilis untuk " + repo + ".");
                return;
            }
            if (GitHubApi.token(context).isEmpty()) return;
            final PendingResult tertunda = goAsync();
            new Thread(() -> {
                try {
                    boolean ok = picuWorkflowPertama(context, pemilik, repo);
                    notifikasiStatis(context, "Pembuatan terjadwal", ok
                            ? "Build " + repo + " dipicu sesuai jadwal."
                            : "Gagal memicu build terjadwal " + repo + ".");
                } finally {
                    tertunda.finish();
                }
            }).start();
        }

        static boolean picuWorkflowPertama(Context c, String pemilik, String repo) {
            try {
                String dasar = "/repos/" + GitHubApi.seg(pemilik) + "/"
                        + GitHubApi.seg(repo);
                GitHubApi.Hasil daftar = GitHubApi.get(c,
                        dasar + "/actions/workflows?per_page=5");
                if (!daftar.ok()) return false;
                List<String> alur = GitHubApi.objekArray(
                        GitHubApi.ambilMentah(daftar.isi, "workflows"));
                if (alur.isEmpty()) return false;
                long id = GitHubApi.ambilAngka(alur.get(0), "id", 0);
                return GitHubApi.post(c, dasar + "/actions/workflows/" + id
                        + "/dispatches", "{\"ref\":\"main\"}").kode == 204;
            } catch (Exception e) { return false; }
        }

        static void notifikasiStatis(Context c, String judul, String pesan) {
            try {
                NotificationManager nm = (NotificationManager)
                        c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (Build.VERSION.SDK_INT >= 26)
                    nm.createNotificationChannel(new NotificationChannel(
                            "pla_file_channel", "Operasi File",
                            NotificationManager.IMPORTANCE_DEFAULT));
                Notification.Builder b = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(c, "pla_file_channel")
                        : new Notification.Builder(c);
                nm.notify(1003, b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle(judul).setContentText(pesan)
                        .setAutoCancel(true).build());
            } catch (Exception ignored) {}
        }
    }

    // ---------- menu 35 & 36 ----------
    void dialogWorkflowProfesional() {
        String[] pilihan = {
                "Jalur Build Bertahap (periksa → bangun → terbitkan)",
                "Build Varian Bersamaan (Debug + Release paralel)",
                "Cache Build Cerdas (Gradle disimpan antar build)",
                "Pilih Lingkungan Build (pengembangan/pengujian/produksi)",
                "Mode Hemat Build (manual saja + cache + batalkan antrean lama)"};
        new AlertDialog.Builder(this).setTitle("Workflow Profesional")
                .setItems(pilihan, (d, w) -> {
                    String yaml;
                    if (w == 0) yaml = MesinProyek.workflowBertahap();
                    else if (w == 1) yaml = MesinProyek.workflowVarian();
                    else if (w == 2) yaml = MesinProyek.workflowCache();
                    else if (w == 3) yaml = MesinProyek.workflowLingkungan();
                    else yaml = MesinProyek.workflowHemat();
                    toastPanjang("Memasang workflow...");
                    latar(() -> GitHubApi.pasangWorkflow(this, repoOwner, repoName, yaml,
                            "Pasang workflow profesional dari PLA Manajer"), ok -> {
                        toastPanjang(Boolean.TRUE.equals(ok)
                                ? "Workflow terpasang & build dipicu oleh push ini."
                                : "Gagal memasang workflow.");
                        if (Boolean.TRUE.equals(ok)) {
                            masukAntrean();
                            pantauBuild();
                        }
                    });
                }).show();
    }

    void bandingkanBuild() {
        Ui.toast(this, "Memuat riwayat build...");
        latar(this::daftarRun, daftar -> {
            if (daftar == null || daftar.size() < 2) {
                toastPanjang("Perlu minimal 2 build untuk dibandingkan.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                Run r = daftar.get(i);
                label[i] = "#" + r.id + " • " + r.dibuat + " • "
                        + (r.hasil.isEmpty() ? r.status : r.hasil);
            }
            new AlertDialog.Builder(this).setTitle("Pilih Build PERTAMA")
                    .setItems(label, (d, pertama) ->
                            new AlertDialog.Builder(this).setTitle("Pilih Build KEDUA")
                                    .setItems(label, (d2, kedua) -> {
                                        if (pertama == kedua) {
                                            Ui.toast(this, "Pilih dua build yang berbeda.");
                                            return;
                                        }
                                        latar(() -> new Run[]{
                                                runById(daftar.get(pertama).id),
                                                runById(daftar.get(kedua).id)}, pasangan -> {
                                            String pesan = "BUILD PERTAMA (#"
                                                    + daftar.get(pertama).id + ")\nHasil: "
                                                    + hasilRun(pasangan[0])
                                                    + "\nDurasi: " + durasiRun(pasangan[0])
                                                    + "\nCabang: " + cabangRun(pasangan[0])
                                                    + "\n\nBUILD KEDUA (#"
                                                    + daftar.get(kedua).id + ")\nHasil: "
                                                    + hasilRun(pasangan[1])
                                                    + "\nDurasi: " + durasiRun(pasangan[1])
                                                    + "\nCabang: " + cabangRun(pasangan[1]);
                                            dialogTeks("Perbandingan Dua Build", pesan);
                                        });
                                    }).show())
                    .show();
        });
    }

    String hasilRun(Run r) {
        if (r == null) return "-";
        return r.hasil.isEmpty() ? r.status : r.hasil;
    }

    String cabangRun(Run r) {
        return r == null || r.cabang.isEmpty() ? "-" : r.cabang;
    }

    String durasiRun(Run r) {
        if (r == null) return "-";
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",
                    Locale.US);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            long detik = (f.parse(r.diubah).getTime() - f.parse(r.dibuat).getTime()) / 1000;
            return (detik / 60) + " menit " + (detik % 60) + " detik";
        } catch (Exception e) { return "-"; }
    }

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

    void pengingatRilis() {
        String[] pilihan = {"Besok", "3 hari lagi", "7 hari lagi"};
        new AlertDialog.Builder(this).setTitle("Pengingat Jadwal Rilis")
                .setItems(pilihan, (d, w) -> {
                    int hari = new int[]{1, 3, 7}[w];
                    long picu = System.currentTimeMillis() + hari * 24 * 3600000L;
                    pasangAlarm(picu, "com.pla.manajer.REMIND_RELEASE",
                            ("remind" + repoOwner + repoName).hashCode());
                    toastPanjang("Pengingat rilis dipasang " + hari
                            + " hari lagi untuk " + repoName + ".");
                }).show();
    }

    void salinPengaturan() {
        EditText kolom = kolomDialog(null, "Repo tujuan (format: pemilik/nama-repo)");
        kolom.setContentDescription("Repo tujuan salin pengaturan");
        new AlertDialog.Builder(this).setTitle("Salin Pengaturan Proyek")
                .setView(kolom)
                .setPositiveButton("Salin", (d, w) -> {
                    String[] bagian = kolom.getText().toString().trim().split("/");
                    if (bagian.length != 2) {
                        Ui.toast(this, "Format harus pemilik/nama-repo.");
                        return;
                    }
                    toastPanjang("Menyalin workflow & build.gradle...");
                    latar(() -> {
                        int ok = 0;
                        for (String path : new String[]{".github/workflows/build.yml",
                                "app/build.gradle", "gradle.properties"}) {
                            String isiB64 = isiBerkasBase64(path);
                            if (isiB64 == null) continue;
                            if (GitHubApi.upsertBerkas(this, bagian[0], bagian[1], path,
                                    isiB64, "Salin pengaturan dari "
                                            + repoOwner + "/" + repoName))
                                ok++;
                        }
                        return ok;
                    }, ok -> toastPanjang("Selesai: " + ok
                            + " berkas pengaturan tersalin ke " + bagian[1] + "."));
                })
                .setNegativeButton("Batal", null).show();
    }

    void pilihBerkasSunting() {
        Ui.toast(this, "Memuat daftar berkas...");
        latar(() -> daftarIsiRepo(""), daftar -> {
            if (daftar == null || daftar.isEmpty()) {
                Ui.toast(this, "Tidak ada berkas.");
                return;
            }
            List<BerkasRepo> berkasSaja = new ArrayList<>();
            for (BerkasRepo f : daftar)
                if ("file".equals(f.jenis)) berkasSaja.add(f);
            String[] label = new String[berkasSaja.size()];
            for (int i = 0; i < berkasSaja.size(); i++) label[i] = berkasSaja.get(i).nama;
            new AlertDialog.Builder(this).setTitle("Pilih Berkas untuk Disunting")
                    .setItems(label, (d, w) -> tampilEditorKode(berkasSaja.get(w).path))
                    .setNegativeButton("Batal", null).show();
        });
    }

    /** Layar Sunting Kode Langsung persis lama: judul path, status,
     *  nomor baris, kolom kode, Simpan, Kembali. */
    void tampilEditorKode(String path) {
        layarKini = "kode";
        isi.removeAllViews();
        Ui.judul(this, isi, path);
        TextView status = Ui.teks(this, isi, "Memuat berkas...");
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        isi.addView(baris, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));
        TextView nomorBaris = new TextView(this);
        nomorBaris.setText("1");
        nomorBaris.setGravity(android.view.Gravity.TOP | android.view.Gravity.END);
        baris.addView(nomorBaris, new LinearLayout.LayoutParams(
                dp(48), ViewGroup.LayoutParams.MATCH_PARENT));
        EditText kolomKode = new EditText(this);
        kolomKode.setContentDescription("Isi kode berkas");
        kolomKode.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        kolomKode.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        WarnaAksen.terapkan(this, kolomKode);
        baris.addView(kolomKode, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        Button simpan = Ui.tombol(this, isi, "Simpan", v -> {
            String teks = kolomKode.getText().toString();
            status.setText("Menyimpan...");
            latar(() -> GitHubApi.upsertBerkas(this, repoOwner, repoName, path,
                    GitHubApi.base64(teks.getBytes(StandardCharsets.UTF_8)),
                    "Sunting langsung dari PLA Manajer: " + path), ok -> {
                status.setText(Boolean.TRUE.equals(ok) ? "Tersimpan." : "Gagal menyimpan.");
                toastPanjang(Boolean.TRUE.equals(ok)
                        ? path + " tersimpan ke GitHub."
                        : "Gagal menyimpan " + path + ".");
                if (Boolean.TRUE.equals(ok)) tampilUtama();
            });
        });
        simpan.setContentDescription("Simpan berkas ke GitHub");
        Button kembali = Ui.tombol(this, isi, "Kembali", v -> tampilUtama());
        kembali.setContentDescription("Kembali");
        latar(() -> isiBerkasBase64(path), b64 -> {
            if (!"kode".equals(layarKini)) return;
            if (b64 == null) {
                status.setText("Gagal memuat berkas.");
                toastPanjang("Gagal memuat " + path);
                return;
            }
            String teks = teksDariBase64(b64);
            kolomKode.setText(teks);
            perbaruiNomorBaris(nomorBaris, teks);
            status.setText("Siap disunting: " + teks.split("\n", -1).length + " baris");
            kolomKode.addTextChangedListener(new TextWatcher() {
                public void afterTextChanged(Editable s) {
                    perbaruiNomorBaris(nomorBaris, s == null ? "" : s.toString());
                }
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
            });
        });
    }

    void perbaruiNomorBaris(TextView nomor, String teks) {
        int jumlah = 1;
        for (int i = 0; i < teks.length(); i++)
            if (teks.charAt(i) == '\n') jumlah++;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= jumlah; i++) {
            if (i > 1) sb.append("\n");
            sb.append(i);
        }
        nomor.setText(sb.toString());
    }

    // ---------- menu 39: PIN proyek global persis lama ----------
    void dialogPin() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("project_pin", MODE_PRIVATE);
        String hash = prefs.getString("pin_hash", null);
        boolean adaPin = hash != null && !hash.isEmpty();
        EditText kolom = new EditText(this);
        kolom.setHint(adaPin ? "PIN baru (atau kosongkan lewat tombol Hapus)"
                : "Buat PIN proyek (angka/huruf)");
        kolom.setContentDescription("PIN proyek");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        WarnaAksen.terapkan(this, kolom);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Kunci Proyek dengan PIN")
                .setMessage(adaPin
                        ? "Proyek ini SUDAH terkunci PIN. PIN diminta setiap membuka halaman repo ini."
                        : "Pasang PIN agar halaman proyek ini tidak bisa dibuka sembarang orang.")
                .setView(kolom)
                .setPositiveButton("Simpan PIN", (d, w) -> {
                    String pin = kolom.getText().toString();
                    if (pin.length() >= 4) {
                        prefs.edit().putString("pin_hash", MesinProyek.hashPin(pin))
                                .apply();
                        Ui.toast(this, "PIN proyek dipasang.");
                    } else {
                        Ui.toast(this, "PIN minimal 4 karakter.");
                    }
                })
                .setNegativeButton("Batal", null);
        if (adaPin)
            b.setNeutralButton("Hapus PIN", (d, w) -> {
                prefs.edit().remove("pin_hash").apply();
                Ui.toast(this, "PIN proyek dihapus.");
            });
        b.show();
    }

    void periksaPinProyek() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("project_pin", MODE_PRIVATE);
        String hash = prefs.getString("pin_hash", null);
        if (hash == null || hash.isEmpty()) return;
        EditText kolom = new EditText(this);
        kolom.setHint("Masukkan PIN proyek");
        kolom.setContentDescription("Masukkan PIN proyek");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        WarnaAksen.terapkan(this, kolom);
        new AlertDialog.Builder(this).setTitle("Proyek Terkunci")
                .setMessage("Masukkan PIN untuk membuka proyek " + repoName + ".")
                .setView(kolom)
                .setCancelable(false)
                .setPositiveButton("Buka", (d, w) -> {
                    if (!MesinProyek.hashPin(kolom.getText().toString()).equals(hash)) {
                        toastPanjang("PIN salah. Halaman ditutup.");
                        finish();
                    }
                })
                .setNegativeButton("Tutup", (d, w) -> finish())
                .show();
    }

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
                    Ui.nadaSelesai(this); // titik bunyi lama: unggah folder bersih
            });
        }).start();
    }
}
