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

/** Bagian AsistenAi: penerjemah strings dan penjelasan kegagalan.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiTerjemahGalat extends AsistenAiNamaIkon {
    // ===== Penerjemah strings ke Inggris =====
    static void penerjemah(Activity a, String owner, String repo) {
        Toast.makeText(a, "AI menerjemahkan strings.xml...",
                Toast.LENGTH_LONG).show();
        new Thread(() -> {
            String isi = bacaBerkasRepo(a, owner, repo,
                    "app/src/main/res/values/strings.xml");
            if (isi == null) {
                a.runOnUiThread(() -> Toast.makeText(a,
                        "strings.xml tidak ditemukan.", Toast.LENGTH_LONG).show());
                return;
            }
            String potong = isi.length() > 6000 ? isi.substring(0, 6000) : isi;
            a.runOnUiThread(() -> tanya(a, sistemProyek(owner, repo),
                    "Terjemahkan nilai teks di strings.xml Android berikut ke Bahasa Inggris. Keluarkan HANYA isi XML lengkapnya (mulai <resources>), tanpa penjelasan:\n\n"
                            + potong,
                    new HasilAi() {
                        public void sukses(String jawaban) {
                            String xml = "<resources>"
                                    + sesudah(jawaban, "<resources>", jawaban);
                            int tutup = xml.indexOf("</resources>");
                            if (tutup >= 0)
                                xml = xml.substring(0, tutup) + "</resources>";
                            else
                                xml = xml + "</resources>";
                            final String xmlAkhir = xml;
                            new Thread(() -> {
                                boolean ok = tulisBerkasRepo(a, owner, repo,
                                        "app/src/main/res/values-en/strings.xml",
                                        xmlAkhir.getBytes(StandardCharsets.UTF_8),
                                        "Terjemahan Inggris dari AI");
                                a.runOnUiThread(() -> Toast.makeText(a, ok
                                                ? "Terjemahan tersimpan di values-en/strings.xml."
                                                : "Gagal menyimpan terjemahan.",
                                        Toast.LENGTH_LONG).show());
                            }).start();
                        }
                        public void gagal(String penjelasan) {
                            dialogGalat(a, penjelasan);
                        }
                    }));
        }).start();
    }

    // ===== Penjelasan kegagalan persis lama =====
    static String jelaskan(int kode, String badan) {
        String mentah = "HTTP " + kode + ". "
                + (badan == null ? "" : badan.substring(0, Math.min(200, badan.length())));
        if (kode == 401 || kode == 403)
            return "Token GitHub ditolak layanan AI (kode " + mentah + ").\n\n"
                    + "Kemungkinan token belum punya akses GitHub Models. Token klasik (ghp_) "
                    + "umumnya bisa; token halus (fine-grained) perlu izin 'Models: read'. "
                    + "Buat/atur token lewat menu token bila perlu — itu satu-satunya langkah "
                    + "yang membuka situs web.";
        if (kode == 429)
            return "Batas gratis GitHub Models tercapai untuk saat ini (kode " + mentah + ").\n\n"
                    + "Ini BUKAN kesalahan tokenmu — kuota gratisnya yang habis. Coba lagi "
                    + "nanti, atau pilih model lain yang lebih ringan di pemilih model.";
        if (kode >= 500 && kode <= 599)
            return "Layanan AI sedang bermasalah di sisi server (kode " + mentah + ").\n\n"
                    + "Ini bukan kesalahanmu dan bukan tokenmu. Coba lagi beberapa saat lagi.";
        return "Pesan dari layanan: " + mentah
                + "\n\nCoba lagi nanti; semua fitur non-AI tetap berjalan.";
    }

    static String jelaskanJaringan(Exception e) {
        String mentah = e.getMessage() == null
                ? "Jaringan tidak terjangkau" : e.getMessage();
        return "Tidak bisa menghubungi layanan AI.\n\nPesan dari perangkat: " + mentah
                + "\n\nIni masalah JARINGAN atau alamat layanan tidak ditemukan (DNS) — BUKAN "
                + "tokenmu yang ditolak. Periksa koneksi internetmu, lalu coba lagi. "
                + "Semua fitur non-AI tetap berjalan.";
    }
}
