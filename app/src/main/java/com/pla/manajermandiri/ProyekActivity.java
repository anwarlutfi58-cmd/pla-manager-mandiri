package com.pla.manajermandiri;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.File;

/**
 * Manajer Proyek persis pla-Manager lama: kolom Nama Proyek, Template
 * Cepat (Android/Web/Python sejajar) yang MENIMPA isi kolom struktur,
 * kolom Struktur Path, tombol Buat Proyek Otomatis, FAB Kembali kanan
 * bawah. Nama dan struktur sama-sama wajib; berkas hasil kosong;
 * proyek senama digabung; berhasil toast panjang lalu layar ditutup.
 * Tanpa daftar proyek/ZIP/bunyi tambahan.
 */
public class ProyekActivity extends Activity {
    EditText kolomNama;
    EditText kolomStruktur;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        isi.setPadding(pad, pad, pad, dp(96));
        setTitle("PLA Proyek");
        Ui.judul(this, isi, "PLA Proyek");

        kolomNama = new EditText(this);
        kolomNama.setHint("Nama Proyek");
        WarnaAksen.terapkan(this, kolomNama);
        isi.addView(kolomNama, penuh());

        Ui.teks(this, isi, "Template Cepat:").setTextSize(13);
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        isi.addView(baris, penuh());
        tombolTemplate(baris, "Android", MesinProyek.TEMPLATE_ANDROID);
        tombolTemplate(baris, "Web", MesinProyek.TEMPLATE_WEB);
        tombolTemplate(baris, "Python", MesinProyek.TEMPLATE_PYTHON);

        Ui.teks(this, isi, "Struktur Path (satu baris per path):").setTextSize(13);
        kolomStruktur = new EditText(this);
        kolomStruktur.setHint("app/build.gradle\napp/src/main/java/com/pla/agent/PlAiEngine.kt");
        kolomStruktur.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        kolomStruktur.setGravity(Gravity.TOP | Gravity.START);
        kolomStruktur.setTypeface(android.graphics.Typeface.MONOSPACE);
        WarnaAksen.terapkan(this, kolomStruktur);
        LinearLayout.LayoutParams lpStruktur = penuh();
        lpStruktur.height = dp(200);
        isi.addView(kolomStruktur, lpStruktur);

        Ui.tombol(this, isi, "Buat Proyek Otomatis", v -> {
            String nama = kolomNama.getText().toString().trim();
            String jalur = kolomStruktur.getText().toString().trim();
            if (nama.isEmpty() || jalur.isEmpty()) {
                Ui.toast(this, "Isi nama proyek & path");
                return;
            }
            buatProyek(nama, jalur);
        });

        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        FrameLayout akar = new FrameLayout(this);
        akar.addView(gulir, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Button fab = new Button(this);
        fab.setText("Kembali");
        fab.setContentDescription("Kembali");
        fab.setTextSize(14);
        fab.setAllCaps(false);
        fab.setMinHeight(dp(56));
        WarnaAksen.terapkan(this, fab);
        fab.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.setMargins(dp(16), dp(16), dp(16), dp(16));
        akar.addView(fab, lp);
        setContentView(akar);
    }

    int dp(int nilai) {
        return (int) (nilai * getResources().getDisplayMetrics().density + 0.5f);
    }

    LinearLayout.LayoutParams penuh() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    void tombolTemplate(LinearLayout baris, String label, String struktur) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(this, b);
        Ui.rapikanTombol(this, b);
        // Template hanya mengisi/menimpa kolom struktur, tanpa toast.
        b.setOnClickListener(v -> kolomStruktur.setText(struktur));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginEnd(dp(4));
        baris.addView(b, lp);
    }

    void buatProyek(String nama, String jalur) {
        new Thread(() -> {
            File akar = new File(Environment.getExternalStorageDirectory(),
                    "PlaProjects/" + nama);
            akar.mkdirs();
            for (String baris : jalur.split("\n")) {
                if (baris.trim().isEmpty()) continue;
                buatJalur(akar, baris);
            }
            runOnUiThread(() -> {
                Toast.makeText(this, "Proyek '" + nama + "' dibuat!",
                        Toast.LENGTH_LONG).show();
                finish();
            });
        }).start();
    }

    /** Persis FileUtils.createSmartPath lama: berkas/folder kosong,
     *  yang sudah ada dibiarkan (digabung, tidak ditimpa isinya). */
    static void buatJalur(File dasar, String path) {
        String bersih = path.trim();
        while (bersih.startsWith("/")) bersih = bersih.substring(1);
        while (bersih.endsWith("/") && bersih.length() > 1)
            bersih = bersih.substring(0, bersih.length() - 1);
        if (bersih.isEmpty()) return;
        File target = new File(dasar, bersih);
        File induk = target.getParentFile();
        if (induk != null && !induk.exists()) induk.mkdirs();
        try {
            if (!target.exists()) {
                if (path.endsWith("/")) target.mkdirs();
                else target.createNewFile();
            }
        } catch (Exception ignored) {}
    }
}
