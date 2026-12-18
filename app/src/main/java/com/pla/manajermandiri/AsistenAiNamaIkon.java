package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bagian AsistenAi: pemberi nama dan ikon huruf.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiNamaIkon extends AsistenAiRilisKode {
    // ===== Pemberi nama & ikon huruf =====
    static void namaDanIkon(Activity a, String owner, String repo) {
        EditText kolom = new EditText(a);
        kolom.setHint("Tema aplikasimu, mis. 'pijat panggilan Lamongan'");
        kolom.setContentDescription("Tema aplikasi");
        WarnaAksen.terapkan(a, kolom);
        new AlertDialog.Builder(a).setTitle("AI Pemberi Nama & Ikon")
                .setView(kolom)
                .setPositiveButton("Minta Saran", (d, w) -> {
                    String tema = kolom.getText().toString();
                    if (tema.trim().isEmpty()) return;
                    Toast.makeText(a, "AI memikirkan nama...",
                            Toast.LENGTH_SHORT).show();
                    tanya(a, sistemProyek(owner, repo),
                            "Tema aplikasi: " + tema
                                    + "\n\nBeri 5 saran nama aplikasi (satu per baris, hanya namanya saja, tanpa nomor).",
                            new HasilAi() {
                                public void sukses(String jawaban) {
                                    List<String> nama = new ArrayList<>();
                                    for (String baris : jawaban.split("\n")) {
                                        String bersih = baris.trim()
                                                .replaceAll("^[•\\- ]+", "").trim();
                                        if (!bersih.isEmpty()) nama.add(bersih);
                                        if (nama.size() == 5) break;
                                    }
                                    if (nama.isEmpty()) {
                                        Toast.makeText(a, "AI tidak memberi saran.",
                                                Toast.LENGTH_SHORT).show();
                                        return;
                                    }
                                    new AlertDialog.Builder(a)
                                            .setTitle("Pilih Nama (ikon huruf akan dibuat)")
                                            .setItems(nama.toArray(new String[0]),
                                                    (d2, yang) -> pasangNamaIkon(a, owner,
                                                            repo, nama.get(yang)))
                                            .setNegativeButton("Batal", null).show();
                                }
                                public void gagal(String penjelasan) {
                                    dialogGalat(a, penjelasan);
                                }
                            });
                })
                .setNegativeButton("Batal", null).show();
    }

    static void pasangNamaIkon(Activity a, String owner, String repo,
                                       String dipilih) {
        new Thread(() -> {
            StringBuilder inisial = new StringBuilder();
            for (String kata : dipilih.split(" ")) {
                if (kata.isEmpty()) continue;
                inisial.append(Character.toUpperCase(kata.charAt(0)));
                if (inisial.length() == 2) break;
            }
            if (inisial.length() == 0) inisial.append('A');
            Bitmap bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
            Canvas kanvas = new Canvas(bmp);
            kanvas.drawColor(Color.rgb(25, 118, 210));
            Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
            cat.setColor(Color.WHITE);
            cat.setTextSize(220f);
            cat.setFakeBoldText(true);
            cat.setTextAlign(Paint.Align.CENTER);
            kanvas.drawText(inisial.toString(), 256f, 330f, cat);
            ByteArrayOutputStream aliran = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.PNG, 100, aliran);
            boolean ok = tulisBerkasRepo(a, owner, repo,
                    "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
                    aliran.toByteArray(), "Ikon huruf dari AI: " + dipilih);
            perbaruiNamaApp(a, owner, repo, dipilih, false);
            a.runOnUiThread(() -> Toast.makeText(a, ok
                            ? "Nama '" + dipilih + "' dipasang + ikon huruf terunggah."
                            : "Gagal mengunggah ikon.",
                    Toast.LENGTH_LONG).show());
        }).start();
    }
}
