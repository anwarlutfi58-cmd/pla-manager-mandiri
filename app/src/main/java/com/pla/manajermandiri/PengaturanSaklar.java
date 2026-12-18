package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bagian PengaturanActivity: saklar bersama pengaturan.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanSaklar extends PengaturanIzin {
    // ===== Saklar bersama (bentuk Switch, CD persis lama) =====
    Switch saklarMentah(String label) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(14);
        s.setMinHeight(dp(48));
        WarnaAksen.terapkan(this, s);
        isi.addView(s, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    void saklar(String label, String cd, String kunci, boolean bawaan) {
        saklarToast(label, cd, kunci, bawaan, null, null, false);
    }

    void saklarToast(String label, String cd, String kunci, boolean bawaan,
                     String toastNyala, String toastMati, boolean panjang) {
        Switch s = saklarMentah(label);
        if (cd != null) s.setContentDescription(cd);
        s.setChecked(Ui.prefs(this).getBoolean(kunci, bawaan));
        s.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean(kunci, on).apply();
            String pesan = on ? toastNyala : toastMati;
            if (pesan != null) {
                if (panjang) toastPanjang(pesan); else Ui.toast(this, pesan);
            }
        });
    }
}
