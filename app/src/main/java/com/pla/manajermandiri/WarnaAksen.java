package com.pla.manajermandiri;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Warna aksen aplikasi: 20 warna SAMA PERSIS pla-Manager lama
 * (AccentColors + colors.xml accent01..accent20 beserta warna teks
 * di atasnya). Dipilih di Pengaturan > Editor Teks dan
 * Aksesibilitas > Warna Aksen Aplikasi, disimpan di prefs kunci
 * "warna_aksen", dan diterapkan ke SELURUH aplikasi: tombol,
 * saklar/centang/radio aktif, penggeser, bilah kemajuan, kolom isian,
 * dan judul — lewat Ui (semua layar) dan PlaAppMandiri (tampilan
 * yang dibuat langsung oleh layar, termasuk dialog layar itu).
 * Warna teks isi tidak berubah, persis lama.
 */
public final class WarnaAksen {
    private WarnaAksen() {}

    public static final String[] NAMA = {
            "Biru", "Merah", "Merah Muda", "Ungu", "Biru Dongker", "Biru Muda",
            "Toska", "Hijau", "Hijau Muda", "Hijau Lumut", "Kuning", "Oranye",
            "Cokelat", "Abu-abu", "Hitam", "Putih", "Emas", "Perak", "Magenta", "Marun"};

    // Nilai persis colors.xml lama (accentNN dan accentNN_on).
    static final int[] WARNA = {
            0xFF5B8DEF, 0xFFD32F2F, 0xFFEC407A, 0xFF8E24AA, 0xFF283593,
            0xFF039BE5, 0xFF00897B, 0xFF43A047, 0xFF7CB342, 0xFF827717,
            0xFFF9A825, 0xFFF57C00, 0xFF6D4C41, 0xFF757575, 0xFF212121,
            0xFFFAFAFA, 0xFFC49000, 0xFF90A4AE, 0xFFC51162, 0xFF8E1414};
    static final int[] WARNA_TEKS = {
            0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF,
            0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF1A1C1E, 0xFFFFFFFF,
            0xFF1A1C1E, 0xFF1A1C1E, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF,
            0xFF1A1C1E, 0xFF1A1C1E, 0xFF1A1C1E, 0xFFFFFFFF, 0xFFFFFFFF};

    public static int indeks(Context c) {
        int i = Ui.prefs(c).getInt("warna_aksen", 0);
        return (i < 0 || i >= WARNA.length) ? 0 : i;
    }
    public static int warna(Context c) { return WARNA[indeks(c)]; }
    public static int warnaTeks(Context c) { return WARNA_TEKS[indeks(c)]; }

    /** Terapkan aksen ke satu tampilan bila jenisnya memakai aksen. */
    public static void terapkan(Context c, View v) {
        int aksen = warna(c);
        int teks = warnaTeks(c);
        try {
            if (v instanceof Button) {
                Button b = (Button) v;
                b.setBackgroundTintList(ColorStateList.valueOf(aksen));
                b.setTextColor(teks);
            } else if (v instanceof CheckBox || v instanceof RadioButton
                    || v instanceof Switch) {
                ((CompoundButton) v).setButtonTintList(ColorStateList.valueOf(aksen));
            } else if (v instanceof SeekBar) {
                SeekBar s = (SeekBar) v;
                s.setProgressTintList(ColorStateList.valueOf(aksen));
                s.setThumbTintList(ColorStateList.valueOf(aksen));
            } else if (v instanceof ProgressBar) {
                ProgressBar p = (ProgressBar) v;
                p.setProgressTintList(ColorStateList.valueOf(aksen));
                p.setIndeterminateTintList(ColorStateList.valueOf(aksen));
            } else if (v instanceof EditText) {
                ((EditText) v).setBackgroundTintList(ColorStateList.valueOf(aksen));
            }
        } catch (Exception ignored) { /* pewarnaan tidak boleh menggagalkan layar */ }
    }

    /** Judul layar memakai warna aksen (kepala halaman lama). */
    public static void terapkanJudul(Context c, TextView t) {
        // Putih/Hitam tetap terbaca: judul memakai aksen, kecuali
        // Putih yang nyaris sama dengan latar — pakai teks gelap lama.
        int i = indeks(c);
        t.setTextColor(i == 15 ? 0xFF1A1C1E : WARNA[i]);
    }

    /** Sapu seluruh pohon tampilan layar dan terapkan aksen. */
    public static void terapkanPohon(Context c, View akar) {
        if (akar == null) return;
        terapkan(c, akar);
        if (akar instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) akar;
            for (int i = 0; i < g.getChildCount(); i++)
                terapkanPohon(c, g.getChildAt(i));
        }
    }

    static int gelapkan(int warna, float faktor) {
        return Color.rgb(
                (int) (Color.red(warna) * faktor),
                (int) (Color.green(warna) * faktor),
                (int) (Color.blue(warna) * faktor));
    }
}
