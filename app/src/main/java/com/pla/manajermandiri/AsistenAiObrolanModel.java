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

/** Bagian AsistenAi: dialog obrolan dan pemilih model.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiObrolanModel extends AsistenAiIntiPerintah {
    // ===== Obrolan (riwayat terpisah umum vs proyek) =====
    static void dialogObrolan(Activity a, String owner, String repo) {
        EditText kolom = new EditText(a);
        kolom.setHint(owner == null ? "Pesan untuk AI"
                : "Pesan untuk AI tentang proyek ini");
        kolom.setContentDescription("Pesan obrolan AI");
        WarnaAksen.terapkan(a, kolom);
        new AlertDialog.Builder(a)
                .setTitle(owner == null ? "Obrolan AI" : "Obrolan AI — " + repo)
                .setView(kolom)
                .setPositiveButton("Kirim", (d, w) -> {
                    String teks = kolom.getText().toString();
                    if (teks.trim().isEmpty()) return;
                    List<String[]> riwayat;
                    if (owner == null) {
                        riwayat = riwayatUmum;
                        synchronized (riwayat) {
                            if (riwayat.isEmpty())
                                riwayat.add(new String[]{"system", sistemUmum()});
                            riwayat.add(new String[]{"user", teks});
                        }
                    } else {
                        riwayat = riwayatProyek;
                        synchronized (riwayat) {
                            if (!kunciProyek.equals(owner + "/" + repo)) {
                                riwayat.clear();
                                kunciProyek = owner + "/" + repo;
                            }
                            if (riwayat.isEmpty())
                                riwayat.add(new String[]{"system",
                                        sistemProyek(owner, repo)});
                            riwayat.add(new String[]{"user", teks});
                        }
                    }
                    Toast.makeText(a, "AI menjawab...", Toast.LENGTH_SHORT).show();
                    kirim(a, riwayat, new HasilAi() {
                        public void sukses(String jawaban) {
                            synchronized (riwayat) {
                                riwayat.add(new String[]{"assistant", jawaban});
                            }
                            new AlertDialog.Builder(a).setTitle("AI")
                                    .setMessage(jawaban)
                                    .setPositiveButton("Lanjut Mengobrol",
                                            (d2, w2) -> dialogObrolan(a, owner, repo))
                                    .setNegativeButton("Tutup", null).show();
                        }
                        public void gagal(String penjelasan) {
                            // Pesan pengguna tetap di riwayat, persis lama.
                            dialogGalat(a, penjelasan);
                        }
                    });
                })
                .setNegativeButton("Tutup", null).show();
    }

    // ===== Pemilih model: katalog disaring hanya keluaran teks =====
    static void pilihModel(Activity a) {
        Toast.makeText(a, "Mengambil daftar model...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<String[]> model = new ArrayList<>();
            boolean dariKatalog = false;
            try {
                GitHubApi.Hasil h = GitHubApi.get(a, KATALOG);
                if (h.ok()) {
                    String isi = h.isi.trim();
                    String larik = isi;
                    if (!isi.startsWith("[")) {
                        String mentah = GitHubApi.ambilMentah(isi, "models");
                        larik = mentah == null ? "" : mentah;
                    }
                    for (String o : GitHubApi.objekArray(larik)) {
                        String id = GitHubApi.ambilString(o, "id");
                        if (id.isEmpty()) continue;
                        String modalitas =
                                GitHubApi.ambilMentah(o, "supported_output_modalities");
                        if (modalitas != null && !modalitas.isEmpty()
                                && !modalitas.contains("\"text\""))
                            continue;
                        String nama = GitHubApi.ambilString(o, "name");
                        String penerbit = GitHubApi.ambilString(o, "publisher");
                        model.add(new String[]{id, (nama.isEmpty() ? id : nama)
                                + (penerbit.isEmpty() ? "" : " (" + penerbit + ")")});
                    }
                    dariKatalog = !model.isEmpty();
                }
            } catch (Exception ignored) {}
            if (!dariKatalog) {
                model.clear();
                for (String[] m : MODEL_BAWAAN_DAFTAR) model.add(m);
            }
            final boolean katalog = dariKatalog;
            final List<String[]> daftar = model;
            a.runOnUiThread(() -> {
                String kini = modelTerpilih(a);
                String[] label = new String[daftar.size()];
                for (int i = 0; i < daftar.size(); i++)
                    label[i] = (daftar.get(i)[0].equals(kini) ? "✓ " : "")
                            + daftar.get(i)[1];
                new AlertDialog.Builder(a)
                        .setTitle(katalog
                                ? "Pilih Model AI (dari katalog GitHub Models)"
                                : "Pilih Model AI (daftar bawaan — katalog daring gagal diambil)")
                        .setItems(label, (d, w) -> {
                            Ui.prefs(a).edit()
                                    .putString("ai_model", daftar.get(w)[0]).apply();
                            Toast.makeText(a, "Model AI: " + daftar.get(w)[1],
                                    Toast.LENGTH_LONG).show();
                        })
                        .setNegativeButton("Batal", null).show();
            });
        }).start();
    }
}
