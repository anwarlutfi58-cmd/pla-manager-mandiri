package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Bagian PemutarActivity: isi pita equalizer pada dialog efek.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarActivity, bukan layar/kelas tersendiri. */
abstract class PemutarPitaEq extends PemutarDialogEfek {
    void isiPitaEq(LinearLayout wadah) {
        wadah.removeAllViews();
        if (eqPemutar == null) {
            catatanDialog(wadah, "Equalizer pemutar belum menempel — "
                    + "saklarnya harus menyala dan ada lagu yang sedang diputar.");
            return;
        }
        short[] rentang = eqPemutar.getBandLevelRange();
        for (int i = 0; i < eqPemutar.getNumberOfBands(); i++) {
            short pita = (short) i;
            int frek = 0;
            try { frek = eqPemutar.getCenterFreq(pita) / 1000; }
            catch (Throwable ignored) {}
            String teksFrek = frek >= 1000 ? (frek / 1000) + " kHz" : frek + " Hz";
            int level = 0;
            try { level = eqPemutar.getBandLevel(pita); } catch (Throwable ignored) {}
            TextView label = new TextView(this);
            label.setText(teksFrek + " : " + Math.round(level / 100.0) + " dB");
            label.setPadding(0, 16, 0, 0);
            wadah.addView(label);
            final int frekTetap = frek;
            int dbAwal = (int) Math.round(level / 100.0);
            int dbBawah = (int) Math.ceil(rentang[0] / 100.0);
            int dbAtas = (int) Math.floor(rentang[1] / 100.0);
            EditText kolom = kolomDialog(wadah, dbBawah, dbAtas, dbAwal,
                    "Kolom Pita Equalizer Pemutar " + teksFrek
                            + ", " + dbAwal + " desibel",
                    db -> {
                        short lv = (short) Math.max(rentang[0],
                                Math.min(rentang[1], db * 100));
                        try {
                            if (eqPemutar != null)
                                eqPemutar.setBandLevel(pita, lv);
                        } catch (Throwable ignored) {}
                        if (frekTetap > 0)
                            Ui.prefs(PemutarPitaEq.this).edit()
                                    .putInt("player_eq_freq_" + frekTetap, lv)
                                    .apply();
                        label.setText(teksFrek + " : " + db + " dB");
                    });
            kolom.setEnabled(eqPemutarAktif());
        }
    }
}
