package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;


import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Bagian dasar layar detail repo: field/keadaan, tipe Run/Artefak/Aset/
 * Rilis/BerkasRepo, pembantu dialog/latar, pemanggil API pemblokir.
 * Kelas induk RepoDetailActivity, bukan layar tersendiri. */
abstract class RepoDetailDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void tampilBerkas(String path);
    abstract void lihatEditBerkas(BerkasRepo f);
    abstract void dialogTambahBerkasTeks();
    abstract void dialogMetodeBangun();
    abstract void tanyaKeystore(String metode);
    abstract void pantauBuild();
    abstract void dialogStatusTerbaru();
    abstract void dialogRiwayatBangun();
    abstract void tampilLogBangun();
    abstract void dialogArtefak();
    abstract void dialogLindungiTandaTangan();
    abstract void unduhApkTerbaru();
    abstract void dialogSaluranRilis();
    abstract void dialogBuatRilis();
    abstract void dialogKelolaRilis();
    abstract void dialogRiwayatCommit();
    abstract void dialogSecrets();
    abstract void tampilInfoRepo();
    abstract void unduhZipRepo();
    abstract void dialogPrivasi();
    abstract void dialogGantiNamaRepo();
    abstract void salinTautan();
    abstract void bagikanTautan();
    abstract void tampilPages();
    abstract void dialogTautan();
    abstract void dialogHapusRepo();
    abstract void dialogFork();
    abstract void tampilPratinjau();
    abstract void tampilAntrean();
    abstract void dialogPaketVersi();
    abstract void dialogIzinAplikasi();
    abstract void tampilCabang();
    abstract void tampilStatusTandaTangan();
    abstract void dialogJadwal();
    abstract void dialogWorkflowProfesional();
    abstract void bandingkanBuild();
    abstract void dialogAlatProfesional();
    abstract void kirimStatusBuild();
    abstract void pengingatRilis();
    abstract void salinPengaturan();
    abstract void pilihBerkasSunting();
    abstract void tampilEditorKode(String path);
    abstract void dialogPin();
    abstract void pemilihFolderUnggah();

    String repoName = "";

    String repoFullName = "";

    String repoOwner = "";

    boolean repoPrivate = false;

    String repoHtmlUrl = "";

    LinearLayout isi;

    String layarKini = "utama";

 // utama | berkas | kode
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

    String formatUkuran(long byte_) {
        if (byte_ <= 0) return "";
        double kb = byte_ / 1024.0;
        return kb > 1024 ? String.format(Locale.US, "%.1f MB", kb / 1024)
                : String.format(Locale.US, "%.1f KB", kb);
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
}
