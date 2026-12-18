package com.pla.manajermandiri;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import java.io.File;
import java.util.*;
/** Favorit: berkas yang ditandai favorit dari penjelajah berkas. */
public class FavoritActivity extends Activity {
    LinearLayout isi;
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        isi = new LinearLayout(this);
        setContentView(Ui.layar(this, isi));
        tampil();
    }
    void tampil() {
        isi.removeAllViews();
        Ui.judul(this, isi, "Favorit");
        Set<String> favorit = Ui.prefs(this).getStringSet("favorit", new HashSet<>());
        if (favorit.isEmpty()) Ui.teks(this, isi, "Belum ada favorit");
        List<String> urut = new ArrayList<>(favorit);
        Collections.sort(urut);
        for (String path : urut) {
            File f = new File(path);
            Ui.tombol(this, isi, f.getName(), v -> {
                Intent i = new Intent(this, BerkasActivity.class);
                i.putExtra("path", f.isDirectory() ? path : f.getParent());
                startActivity(i);
            });
            Ui.tombol(this, isi, "Hapus dari favorit: " + f.getName(), v -> {
                Set<String> s = new HashSet<>(Ui.prefs(this).getStringSet("favorit", new HashSet<>()));
                s.remove(path);
                Ui.prefs(this).edit().putStringSet("favorit", s).apply();
                tampil();
            });
        }
    }
}
