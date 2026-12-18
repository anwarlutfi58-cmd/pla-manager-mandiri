package com.pla.manajermandiri;

import android.content.SharedPreferences;
import android.os.Bundle;
import java.io.File;

/** Layar editor audio. Isi terpisah per alat: EditorAudioDasar,
 * EditorAudioTab (satu metode per tab), EditorAudioProses,
 * EditorAudioEfekSendiri, EditorAudioBerkas, EditorAudioPratinjau,
 * EditorAudioEkspor, EditorAudioEnkoder, EditorAudioGabung,
 * EditorAudioPenanda, EditorAudioNadaDering, EditorAudioCrossover;
 * berkas ini hanya daur hidup layar. */
public class EditorAudioActivity extends EditorAudioCrossover {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        nilaiBawaan();
        SharedPreferences p = Ui.prefs(this);
        xoAktif = p.getBoolean("xo_aktif", false);
        for (int i = 0; i < 4; i++) {
            // Nilai tersimpan lama di luar rentang persen dijepit:
            // frekuensi 0-100, volume 0-200, keduanya dari nol.
            double f = p.getFloat("xo_f" + i, 0f);
            double v = p.getFloat("xo_v" + i, 0f);
            xoF[i] = f > 0 ? jepit(f, 0, 100) : 0;
            xoV[i] = v > 0 ? jepit(v, 0, 200) : 0;
        }
        // Ruangan mastering + contoh 60 detik + pilihan ekspor tersimpan.
        ruanganIdx = Math.max(0, Math.min(RUANGAN.length - 1,
                p.getInt("mastering_room", 0)));
        stateCentang.put("contoh60", p.getBoolean("preview_limit_60", false));
        muatPilihanEkspor(p);
        gambar();
        // Berkas masuk persis lama: extra "file_path"/"path", data
        // file://, dan ACTION_SEND EXTRA_STREAM content:// (disalin
        // Ui.pathDariIntent ke cache).
        String path = Ui.pathDariIntent(this, "shared_edit_audio.mp3");
        if (path != null && !path.isEmpty()) muatBerkas(new File(path));
    }

    public void onBackPressed() {
        if (tabTerbuka >= 0) { tabTerbuka = -1; gambar(); }
        else super.onBackPressed();
    }

    protected void onDestroy() {
        hentikanPutar();
        super.onDestroy();
    }
}
