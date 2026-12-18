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

/** Bagian AsistenAi: inti tanya AI, perintah langsung dan perintah suara.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiIntiPerintah extends AsistenAiPintuMasuk {
    /** Tanya sekali tanpa riwayat (stateless), persis AiHelper.ask. */
    static void tanya(Activity a, String sistem, String pengguna,
                              HasilAi hasil) {
        List<String[]> pesan = new ArrayList<>();
        pesan.add(new String[]{"system", sistem});
        pesan.add(new String[]{"user", pengguna});
        kirim(a, pesan, hasil);
    }

    static void kirim(Activity a, List<String[]> pesan, HasilAi hasil) {
        new Thread(() -> {
            try {
                StringBuilder badan = new StringBuilder();
                badan.append("{\"model\":").append(GitHubApi.kutip(modelTerpilih(a)))
                        .append(",\"messages\":[");
                synchronized (pesan) {
                    for (int i = 0; i < pesan.size(); i++) {
                        if (i > 0) badan.append(',');
                        badan.append("{\"role\":").append(GitHubApi.kutip(pesan.get(i)[0]))
                                .append(",\"content\":")
                                .append(GitHubApi.kutip(pesan.get(i)[1])).append('}');
                    }
                }
                badan.append("],\"temperature\":0.4}");
                GitHubApi.Hasil h = GitHubApi.post(a, ENDPOINT, badan.toString());
                if (!h.ok()) {
                    String jelas = AsistenAiTerjemahGalat.jelaskan(h.kode, h.isi);
                    a.runOnUiThread(() -> hasil.gagal(jelas));
                    return;
                }
                String jawab = ambilJawaban(h.isi).trim();
                a.runOnUiThread(() -> hasil.sukses(jawab));
            } catch (Exception e) {
                String jelas = AsistenAiTerjemahGalat.jelaskanJaringan(e);
                a.runOnUiThread(() -> hasil.gagal(jelas));
            }
        }).start();
    }

    static void dialogGalat(Activity a, String penjelasan) {
        new AlertDialog.Builder(a).setTitle("AI Belum Bisa Dipakai")
                .setMessage(penjelasan)
                .setPositiveButton("Tutup", null).show();
    }

    static void dialogJawaban(Activity a, String judul, String isi) {
        new AlertDialog.Builder(a).setTitle(judul).setMessage(isi)
                .setPositiveButton("Tutup", null).show();
    }

    /** Isi choices[0].message.content dari jawaban GitHub Models. */
    static String ambilJawaban(String json) {
        int p = json.indexOf("\"content\"");
        if (p < 0) return "";
        return GitHubApi.ambilString(json.substring(p), "content");
    }

    // ===== Perintah langsung & suara =====
    static void dialogPerintah(Activity a, String owner, String repo) {
        EditText kolom = new EditText(a);
        kolom.setHint(owner == null
                ? "Tulis perintahmu dengan bahasa biasa"
                : "Tulis perintahmu, mis. 'buatkan catatan rilis dari commit terakhir'");
        kolom.setContentDescription("Perintah AI");
        WarnaAksen.terapkan(a, kolom);
        new AlertDialog.Builder(a).setTitle("Perintah AI Langsung")
                .setView(kolom)
                .setPositiveButton("Jalankan",
                        (d, w) -> jalankanPerintah(a, owner, repo,
                                kolom.getText().toString()))
                .setNegativeButton("Batal", null).show();
    }

    static void jalankanPerintah(Activity a, String owner, String repo,
                                         String perintah) {
        if (perintah == null || perintah.trim().isEmpty()) return;
        Toast.makeText(a, "AI memproses perintah...", Toast.LENGTH_LONG).show();
        String sistem = owner == null ? sistemUmum() : sistemProyek(owner, repo);
        String pengguna = owner == null
                ? "Perintah pengguna: " + perintah
                        + "\n\nJawab dengan penjelasan + langkah konkret memakai menu-menu PLA Manajer. Bila perintahnya membuat teks (nama, deskripsi, catatan), langsung tulis teksnya."
                : "Perintah pengguna: " + perintah
                        + "\n\nJawab dengan penjelasan + langkah konkret memakai menu-menu PLA Manajer (menu bernomor di halaman repo). Bila perintahnya adalah membuat teks (nama, deskripsi, catatan), langsung tulis teksnya.";
        tanya(a, sistem, pengguna, new HasilAi() {
            public void sukses(String jawaban) {
                dialogJawaban(a, "Jawaban AI", jawaban);
            }
            public void gagal(String penjelasan) { dialogGalat(a, penjelasan); }
        });
    }

    static void perintahSuara(Activity a, int kodeSuara,
                                      String owner, String repo) {
        try {
            Intent i = new Intent(
                    android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "id-ID");
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,
                    owner == null ? "Ucapkan perintahmu"
                            : "Ucapkan perintah untuk proyek ini");
            penerimaSuara = teks -> jalankanPerintah(a, owner, repo, teks);
            a.startActivityForResult(i, kodeSuara);
        } catch (Exception e) {
            Toast.makeText(a, "Perintah suara tidak tersedia di perangkat ini.",
                    Toast.LENGTH_LONG).show();
        }
    }
}
