package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinProyek;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Proyek: template cepat Android/Web/Python di folder PlaProjects,
 *  daftar proyek, berkas proyek, kompres ZIP, ekstrak ZIP cadangan. */
public class ProyekActivity extends Activity {
    LinearLayout isi, panel;
    TextView status;
    String jenisDipilih = "android";
    EditText kolomNama, kolomStruktur;
    File proyekDibuka;

    static File folderPlaProjects() {
        return new File(Environment.getExternalStorageDirectory(), "PlaProjects");
    }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        Ui.judul(this, isi, "Proyek");
        status = Ui.teks(this, isi, "Pilih template, isi nama proyek, ketuk Buat Proyek Otomatis. "
                + "Proyek tersimpan di folder PlaProjects.");
        Ui.teks(this, isi, "Template Cepat:");
        Ui.tombol(this, isi, "Template Android", v -> pilihJenis("android", "Android"));
        Ui.tombol(this, isi, "Template Web", v -> pilihJenis("web", "Web"));
        Ui.tombol(this, isi, "Template Python", v -> pilihJenis("python", "Python"));
        Ui.teks(this, isi, "Nama proyek:");
        kolomNama = new EditText(this);
        kolomNama.setHint("Contoh: AplikasiSaya");
        kolomNama.setContentDescription("Kolom nama proyek");
        isi.addView(kolomNama);
        Ui.teks(this, isi, "Struktur Path (satu baris per path):");
        kolomStruktur = new EditText(this);
        kolomStruktur.setHint("Boleh kosong. Contoh baris: catatan/ide.txt");
        kolomStruktur.setContentDescription("Kolom struktur path, satu baris per path");
        kolomStruktur.setMinLines(4);
        kolomStruktur.setGravity(android.view.Gravity.TOP);
        isi.addView(kolomStruktur);
        Ui.tombol(this, isi, "Buat Proyek Otomatis", v -> buatProyek());
        Ui.tombol(this, isi, "Daftar proyek yang ada", v -> daftarProyek());
        Ui.tombol(this, isi, "Ekstrak ZIP cadangan ke PlaProjects", v -> pilihZip());
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        isi.addView(panel);
        setContentView(Ui.layar(this, isi));
        daftarProyek();
    }

    void pilihJenis(String jenis, String label) {
        jenisDipilih = jenis;
        status.setText("Template dipilih: " + label + ". Isi nama proyek lalu ketuk Buat Proyek Otomatis.");
        Ui.toast(this, "Template " + label + " dipilih");
    }
    void panelBaru(String judul) {
        panel.removeAllViews();
        Ui.judul(this, panel, judul);
    }
    void teksPanel(String teks) {
        TextView t = Ui.teks(this, panel, teks);
        t.setContentDescription(teks);
    }
    Button tombolPanel(String label, View.OnClickListener klik) {
        return Ui.tombol(this, panel, label, klik);
    }

    void buatProyek() {
        String namaMentah = kolomNama.getText().toString().trim();
        String nama = MesinProyek.bersihkanNama(namaMentah);
        if (nama.isEmpty()) { Ui.toast(this, "Isi nama proyek dulu"); return; }
        String strukturTambahan = kolomStruktur.getText().toString();
        new Thread(() -> {
            try {
                File akar = new File(folderPlaProjects(), nama);
                if (akar.exists() && akar.list() != null && akar.list().length > 0) {
                    runOnUiThread(() -> {
                        status.setText("Proyek " + nama + " sudah ada di PlaProjects, tidak ditimpa. "
                                + "Ganti nama atau buka proyek yang ada di daftar bawah.");
                        Ui.toast(this, "Proyek sudah ada, tidak ditimpa");
                    });
                    return;
                }
                LinkedHashMap<String, String> berkas =
                        MesinProyek.strukturTemplate(jenisDipilih, namaMentah);
                berkas.putAll(MesinProyek.strukturDariBaris(strukturTambahan));
                List<String> tertulis = new ArrayList<>();
                for (Map.Entry<String, String> e : berkas.entrySet()) {
                    File tujuan = new File(akar, e.getKey());
                    if (e.getValue() == null) { // folder kosong
                        tujuan.mkdirs();
                        tertulis.add("Folder " + e.getKey());
                    } else {
                        if (tujuan.getParentFile() != null) tujuan.getParentFile().mkdirs();
                        Files.write(tujuan.toPath(), e.getValue().getBytes(StandardCharsets.UTF_8));
                        tertulis.add(e.getKey());
                    }
                }
                runOnUiThread(() -> {
                    String pesan = "Proyek " + nama + " (" + jenisDipilih + ") dibuat di "
                            + akar.getAbsolutePath() + ", " + tertulis.size() + " berkas/folder.";
                    status.setText(pesan);
                    panelBaru("Proyek " + nama + " dibuat");
                    teksPanel(pesan);
                    for (String t : tertulis) teksPanel(t);
                    tombolPanel("Buka berkas proyek " + nama, v -> tampilBerkas(akar));
                    tombolPanel("Kompres proyek " + nama + " jadi ZIP", v -> kompres(akar));
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    status.setText("Gagal membuat proyek: " + e.getMessage());
                    Ui.toast(this, "Gagal: " + e.getMessage());
                });
            }
        }).start();
    }

    void daftarProyek() {
        panelBaru("Daftar proyek di PlaProjects");
        File akar = folderPlaProjects();
        File[] anak = akar.listFiles();
        List<File> proyek = new ArrayList<>();
        if (anak != null) for (File f : anak) if (f.isDirectory()) proyek.add(f);
        proyek.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        teksPanel(proyek.isEmpty()
                ? "Belum ada proyek di " + akar.getAbsolutePath()
                : proyek.size() + " proyek. Ketuk proyek untuk melihat berkasnya.");
        for (File p : proyek) {
            tombolPanel("Proyek " + p.getName(), v -> tampilBerkas(p));
        }
        // ZIP cadangan yang ada di PlaProjects
        if (anak != null) for (File f : anak) {
            if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".zip")) {
                tombolPanel("Ekstrak ZIP cadangan " + f.getName(), v -> ekstrak(f));
            }
        }
    }

    void tampilBerkas(File proyek) {
        proyekDibuka = proyek;
        panelBaru("Berkas proyek " + proyek.getName());
        List<File> semua = new ArrayList<>();
        kumpulkan(proyek, semua);
        semua.sort(Comparator.comparing(f -> relatif(proyek, f), String.CASE_INSENSITIVE_ORDER));
        teksPanel(semua.size() + " berkas. Ketuk berkas untuk membuka di Editor Teks.");
        tombolPanel("Kompres proyek " + proyek.getName() + " jadi ZIP", v -> kompres(proyek));
        tombolPanel("Kembali ke daftar proyek", v -> daftarProyek());
        for (File f : semua) {
            String rel = relatif(proyek, f);
            tombolPanel(rel + ", " + f.length() + " byte", v -> {
                Intent i = new Intent(this, TeksActivity.class);
                i.putExtra("path", f.getAbsolutePath());
                startActivity(i);
            });
        }
    }
    static void kumpulkan(File folder, List<File> hasil) {
        File[] anak = folder.listFiles();
        if (anak == null) return;
        for (File f : anak) {
            if (f.isDirectory()) kumpulkan(f, hasil);
            else hasil.add(f);
        }
    }
    static String relatif(File akar, File f) {
        String a = akar.getAbsolutePath(), p = f.getAbsolutePath();
        return p.startsWith(a) ? p.substring(a.length()).replaceFirst("^/", "") : p;
    }

    void kompres(File proyek) {
        new Thread(() -> {
            try {
                File tujuan = new File(folderPlaProjects(), proyek.getName() + ".zip");
                MesinBerkas.kompresZip(proyek, tujuan);
                runOnUiThread(() -> {
                    String pesan = "ZIP tersimpan: " + tujuan.getAbsolutePath()
                            + ", " + tujuan.length() + " byte.";
                    status.setText(pesan); teksPanel(pesan); Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Kompres gagal: " + e.getMessage()));
            }
        }).start();
    }

    void pilihZip() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(i, 41); }
        catch (Exception e) { Ui.toast(this, "Pemilih berkas tidak tersedia: " + e.getMessage()); }
    }
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 41 || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            try {
                File salin = new File(getCacheDir(), "cadangan-dipilih.zip");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream o = new FileOutputStream(salin)) {
                    if (in == null) throw new IOException("Berkas tidak bisa dibaca");
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                runOnUiThread(() -> ekstrak(salin));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal membaca ZIP: " + e.getMessage()));
            }
        }).start();
    }
    void ekstrak(File zip) {
        new AlertDialog.Builder(this)
                .setMessage("Ekstrak " + zip.getName() + " ke folder PlaProjects? "
                        + "Berkas dengan nama sama akan ditimpa.")
                .setPositiveButton("Ya, ekstrak", (d, w) -> new Thread(() -> {
                    try {
                        File tujuan = folderPlaProjects();
                        tujuan.mkdirs();
                        int n = MesinBerkas.ekstrakZip(zip, tujuan);
                        runOnUiThread(() -> {
                            String pesan = n + " berkas diekstrak ke " + tujuan.getAbsolutePath();
                            status.setText(pesan);
                            Ui.toast(this, pesan);
                            Ui.nadaSelesai(this);
                            daftarProyek();
                        });
                    } catch (Exception e) {
                        runOnUiThread(() -> Ui.toast(this, "Ekstrak gagal: " + e.getMessage()));
                    }
                }).start())
                .setNegativeButton("Batal", null).show();
    }
}
