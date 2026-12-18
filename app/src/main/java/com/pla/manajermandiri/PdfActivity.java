package com.pla.manajermandiri;
import android.app.Activity;
import android.content.Intent;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.widget.*;
import com.pla.manajermandiri.mesin.MesinBerkas;
import java.io.*;
import java.nio.file.Files;
/** PDF mandiri: TXT ke PDF tulisan sendiri, baca halaman, ekstrak teks. */
public class PdfActivity extends Activity {
    TextView info;
    EditText kolomTeks, kolomJudul;
    String path;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "PDF");
        path = getIntent().getStringExtra("path");
        info = Ui.teks(this, isi, path != null ? path : "Belum ada PDF");
        kolomJudul = new EditText(this);
        kolomJudul.setHint("Judul dokumen");
        kolomJudul.setContentDescription("Kolom judul dokumen");
        isi.addView(kolomJudul);
        kolomTeks = new EditText(this);
        kolomTeks.setHint("Isi teks");
        kolomTeks.setContentDescription("Kolom isi teks untuk PDF");
        kolomTeks.setMinLines(8);
        kolomTeks.setGravity(android.view.Gravity.TOP);
        String teksAwal = getIntent().getStringExtra("teks");
        if (teksAwal != null) kolomTeks.setText(teksAwal);
        isi.addView(kolomTeks);
        Ui.tombol(this, isi, "Buat PDF dari teks", v -> buatPdf());
        Ui.tombol(this, isi, "Pilih berkas PDF", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("application/pdf"); i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 40);
        });
        Ui.tombol(this, isi, "Baca jumlah halaman PDF", v -> bacaHalaman());
        Ui.tombol(this, isi, "Ekstrak teks PDF", v -> ekstrak());
        setContentView(Ui.layar(this, isi));
    }
    void buatPdf() {
        new Thread(() -> {
            try {
                byte[] pdf = MesinBerkas.teksKePdf(kolomJudul.getText().toString(),
                        kolomTeks.getText().toString());
                File folder = new File(Environment.getExternalStorageDirectory(), "PlaMandiri");
                folder.mkdirs();
                File tujuan = new File(folder, "dokumen.pdf");
                Files.write(tujuan.toPath(), pdf);
                path = tujuan.getAbsolutePath();
                runOnUiThread(() -> {
                    info.setText("PDF tersimpan " + path + ", " + pdf.length + " byte");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 40 || res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            try {
                File salin = new File(getCacheDir(), "pilihan.pdf");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream o = new FileOutputStream(salin)) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                path = salin.getAbsolutePath();
                runOnUiThread(() -> info.setText("PDF dipilih, ketuk Baca atau Ekstrak"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    void bacaHalaman() {
        if (path == null) { Ui.toast(this, "Pilih PDF dulu"); return; }
        new Thread(() -> {
            try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(
                    new File(path), ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer r = new PdfRenderer(fd)) {
                int n = r.getPageCount();
                runOnUiThread(() -> info.setText("PDF berisi " + n + " halaman"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Baca gagal: " + e.getMessage()));
            }
        }).start();
    }
    void ekstrak() {
        if (path == null) { Ui.toast(this, "Pilih PDF dulu"); return; }
        new Thread(() -> {
            try {
                String teks = MesinBerkas.ekstrakTeksPdf(
                        Files.readAllBytes(new File(path).toPath()));
                runOnUiThread(() -> {
                    kolomTeks.setText(teks);
                    info.setText("Teks terekstrak " + teks.length() + " huruf");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekstrak gagal: " + e.getMessage()));
            }
        }).start();
    }
}
