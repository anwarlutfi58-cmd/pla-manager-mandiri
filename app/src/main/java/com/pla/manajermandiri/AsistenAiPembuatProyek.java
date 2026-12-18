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

/** Bagian AsistenAi: pembuat aplikasi proyek dan perbarui nama aplikasi.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiPembuatProyek extends AsistenAiRepoPembuat {
    // ===== Pembuat aplikasi proyek: NAMA/PAKET/README, unggah nyata =====
    static void pembuatProyek(Activity a, String owner, String repo) {
        EditText kolom = kolomDeskripsi(a);
        new AlertDialog.Builder(a)
                .setTitle("AI Pembuat Aplikasi dari Deskripsi")
                .setView(kolom)
                .setPositiveButton("Buatkan", (d, w) -> {
                    String desc = kolom.getText().toString();
                    if (desc.trim().isEmpty()) return;
                    Toast.makeText(a, "AI menyusun proyek...",
                            Toast.LENGTH_LONG).show();
                    tanya(a, sistemProyek(owner, repo),
                            "Deskripsi aplikasi: " + desc
                                    + "\n\nBuat jawaban dengan format PERSIS:\nNAMA: <nama aplikasi>\nPAKET: <nama paket, mis. com.contoh.app>\nREADME:\n<isi README.md lengkap dalam markdown>",
                            new HasilAi() {
                                public void sukses(String jawaban) {
                                    new Thread(() -> {
                                        String namaApp = cocok(jawaban, "NAMA:\\s*(.+)");
                                        if (namaApp.isEmpty()) namaApp = repo;
                                        String readme = sesudah(jawaban, "README:", jawaban);
                                        boolean okReadme = tulisBerkasRepo(a, owner, repo,
                                                "README.md",
                                                readme.getBytes(StandardCharsets.UTF_8),
                                                "README dari AI (deskripsi aplikasi)");
                                        boolean okNama = perbaruiNamaApp(a, owner, repo,
                                                namaApp, true);
                                        String pesan = "Nama aplikasi: " + namaApp
                                                + "\nREADME.md: " + (okReadme ? "terunggah" : "gagal")
                                                + "\nNama di strings.xml: "
                                                + (okNama ? "diperbarui" : "tidak ditemukan/dilewati")
                                                + "\n\nIsi lengkap jawaban AI:\n" + jawaban;
                                        a.runOnUiThread(() -> dialogJawaban(a,
                                                "Proyek Disusun AI", pesan));
                                    }).start();
                                }
                                public void gagal(String penjelasan) {
                                    dialogGalat(a, penjelasan);
                                }
                            });
                })
                .setNegativeButton("Batal", null).show();
    }

    /** Perbarui app_name di strings.xml bila berkasnya ada. */
    static boolean perbaruiNamaApp(Activity a, String owner, String repo,
                                           String namaApp, boolean tambahBilaTiada) {
        String path = "app/src/main/res/values/strings.xml";
        String isi = bacaBerkasRepo(a, owner, repo, path);
        if (isi == null) return false;
        String baru;
        if (isi.contains("app_name")) {
            baru = isi.replaceAll(
                    "(<string name=\"app_name\">)[^<]*(</string>)",
                    "$1" + Matcher.quoteReplacement(namaApp) + "$2");
        } else if (tambahBilaTiada) {
            baru = isi.replace("</resources>",
                    "    <string name=\"app_name\">" + namaApp
                            + "</string>\n</resources>");
        } else {
            return false;
        }
        return tulisBerkasRepo(a, owner, repo, path,
                baru.getBytes(StandardCharsets.UTF_8),
                "Nama aplikasi dari AI: " + namaApp);
    }
}
