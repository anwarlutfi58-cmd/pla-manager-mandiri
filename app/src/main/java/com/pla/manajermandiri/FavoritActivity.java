package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Favorit persis pla-Manager lama: tanpa judul, tanpa teks kosong,
 * hanya daftar (nama + jalur + Hapus) dan Kembali menempel bawah.
 * Terbaru dulu. Ketuk folder membuka penjelajah (folder terakhir),
 * ketuk berkas membuka editor teks/kode — persis lama. Hapus tanpa
 * toast dan tanpa bunyi.
 */
public class FavoritActivity extends Activity {
    LinearLayout isi;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("PLA Favorit");
        isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        // Daftar lama padding bawah 100dp (ruang tombol Kembali
        // melayang), sisi 16dp.
        int padDaftar = Ui.dp(this, 16);
        isi.setPadding(padDaftar, padDaftar, padDaftar, Ui.dp(this, 100));
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        FrameLayout akar = new FrameLayout(this);
        akar.addView(gulir, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        Button kembali = new Button(this);
        kembali.setText("Kembali");
        kembali.setContentDescription("Kembali");
        WarnaAksen.terapkan(this, kembali);
        Ui.rapikanTombol(this, kembali);
        kembali.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        int marginKembali = Ui.dp(this, 16);
        lp.setMargins(marginKembali, marginKembali,
                marginKembali, marginKembali);
        akar.addView(kembali, lp);
        setContentView(akar);
        tampil();
    }

    /** Daftar favorit terbaru dulu: catatan berwaktu, lalu set lama. */
    List<String> daftarFavorit() {
        Set<String> catatan = Ui.prefs(this)
                .getStringSet("favorit_waktu", new HashSet<>());
        List<String[]> berwaktu = new ArrayList<>();
        Set<String> sudah = new HashSet<>();
        for (String baris : catatan) {
            int pisah = baris.indexOf('\t');
            if (pisah <= 0) continue;
            String jalur = baris.substring(pisah + 1);
            berwaktu.add(new String[]{baris.substring(0, pisah), jalur});
            sudah.add(jalur);
        }
        berwaktu.sort((a, b) -> Long.compare(
                parseLong(b[0]), parseLong(a[0])));
        List<String> hasil = new ArrayList<>();
        for (String[] e : berwaktu) hasil.add(e[1]);
        List<String> lama = new ArrayList<>(Ui.prefs(this)
                .getStringSet("favorit", new HashSet<>()));
        lama.removeAll(sudah);
        Collections.sort(lama, String.CASE_INSENSITIVE_ORDER);
        hasil.addAll(lama);
        return hasil;
    }

    static long parseLong(String s) {
        try { return Long.parseLong(s); } catch (Exception e) { return 0; }
    }

    void tampil() {
        isi.removeAllViews();
        for (String jalur : daftarFavorit()) {
            File f = new File(jalur);
            Button butir = Ui.tombol(this, isi, f.getName() + "\n" + jalur, v -> {
                if (f.isDirectory()) {
                    // Persis lama: penjelajah tanpa extra (folder terakhir).
                    startActivity(new Intent(this, BerkasActivity.class));
                } else {
                    Intent i = new Intent(this, TeksActivity.class);
                    i.putExtra("path", jalur);
                    startActivity(i);
                }
            });
            butir.setContentDescription(f.getName() + ", " + jalur);
            Button hapus = Ui.tombol(this, isi, "Hapus", v -> {
                Set<String> s = new HashSet<>(Ui.prefs(this)
                        .getStringSet("favorit", new HashSet<>()));
                s.remove(jalur);
                Set<String> w = new HashSet<>(Ui.prefs(this)
                        .getStringSet("favorit_waktu", new HashSet<>()));
                w.removeIf(baris -> baris.endsWith("\t" + jalur));
                Ui.prefs(this).edit()
                        .putStringSet("favorit", s)
                        .putStringSet("favorit_waktu", w)
                        .apply();
                tampil();
            });
            // Label TalkBack menyebut berkasnya: tiap butir tombol
            // Hapusnya sama, tanpa nama tidak bisa dibedakan.
            hapus.setContentDescription("Hapus " + f.getName() + " dari Favorit");
        }
    }
}
