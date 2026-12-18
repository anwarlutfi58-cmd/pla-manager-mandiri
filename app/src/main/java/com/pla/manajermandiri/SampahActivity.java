package com.pla.manajermandiri;
import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.widget.*;
import java.io.File;
import java.nio.file.*;
/** Sampah: berkas yang dihapus masuk folder .pla-sampah, bisa
 *  dikembalikan atau dihapus permanen. */
public class SampahActivity extends Activity {
    LinearLayout isi;
    static File folderSampah() {
        return new File(Environment.getExternalStorageDirectory(), ".pla-sampah");
    }
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        tampil();
    }
    void tampil() {
        isi.removeAllViews();
        Ui.judul(this, isi, "Sampah");
        File[] anak = folderSampah().listFiles();
        if (anak == null || anak.length == 0) {
            Ui.teks(this, isi, "Sampah kosong");
            return;
        }
        for (File f : anak) {
            Ui.teks(this, isi, f.getName() + ", " + f.length() + " byte");
            Ui.tombol(this, isi, "Kembalikan: " + f.getName(), v -> {
                try {
                    File tujuan = new File(Environment.getExternalStorageDirectory(), f.getName());
                    Files.move(f.toPath(), tujuan.toPath());
                    Ui.toast(this, "Dikembalikan ke Memori Internal");
                    Ui.nadaSelesai(this);
                } catch (Exception e) { Ui.toast(this, "Gagal: " + e.getMessage()); }
                tampil();
            });
            Ui.tombol(this, isi, "Hapus permanen: " + f.getName(), v -> {
                hapus(f);
                Ui.toast(this, "Dihapus permanen");
                Ui.nadaSelesai(this);
                tampil();
            });
        }
        Ui.tombol(this, isi, "Kosongkan Sampah", v -> {
            File[] semua = folderSampah().listFiles();
            if (semua != null) for (File f : semua) hapus(f);
            Ui.nadaSelesai(this);
            tampil();
        });
    }
    void hapus(File f) {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) hapus(a);
        }
        f.delete();
    }
}
