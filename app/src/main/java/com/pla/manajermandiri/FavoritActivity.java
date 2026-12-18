package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Favorit persis pla-Manager lama: tanpa judul, tanpa teks kosong,
 * hanya daftar + Kembali. Butir: nama + jalur + Hapus; ketuk butir
 * membuka foldernya (folder favorit dibuka sendiri, berkas favorit
 * membuka folder induknya di penjelajah berkas).
 */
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
        Set<String> favorit = Ui.prefs(this)
                .getStringSet("favorit", new HashSet<>());
        List<String> urut = new ArrayList<>(favorit);
        Collections.sort(urut, String.CASE_INSENSITIVE_ORDER);
        for (String jalur : urut) {
            File f = new File(jalur);
            Button butir = Ui.tombol(this, isi, f.getName() + "\n" + jalur, v -> {
                Intent i = new Intent(this, BerkasActivity.class);
                i.putExtra("path", f.isDirectory() ? jalur : f.getParent());
                startActivity(i);
            });
            butir.setContentDescription(f.getName() + ", " + jalur);
            Button hapus = Ui.tombol(this, isi, "Hapus", v -> {
                Set<String> s = new HashSet<>(Ui.prefs(this)
                        .getStringSet("favorit", new HashSet<>()));
                s.remove(jalur);
                Ui.prefs(this).edit().putStringSet("favorit", s).apply();
                tampil();
            });
            hapus.setContentDescription("Hapus " + f.getName() + " dari favorit");
        }
        Ui.tombol(this, isi, "Kembali", v -> finish());
    }
}
