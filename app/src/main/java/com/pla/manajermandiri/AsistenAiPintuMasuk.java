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

/** Bagian AsistenAi: pasang aksi proyek, model terpilih, sistem umum/proyek, pintu masuk panel dan hasil suara.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiPintuMasuk extends AsistenAiDasar {
    public static void pasangAksiProyek(AksiProyek aksi) { aksiProyek = aksi; }

    static String modelTerpilih(Activity a) {
        String m = Ui.prefs(a).getString("ai_model", null);
        if (m == null || m.isEmpty()) m = Ui.prefs(a).getString("model_ai", "");
        return (m == null || m.isEmpty()) ? MODEL_BAWAAN : m;
    }

    static String sistemUmum() {
        return "Kamu asisten di dalam aplikasi PLA Manajer (pembuat aplikasi berbasis GitHub). Jawab Bahasa Indonesia, singkat, jelas, ramah untuk pengguna tunanetra (tanpa tabel rumit).";
    }

    static String sistemProyek(String owner, String repo) {
        return "Kamu asisten di dalam aplikasi PLA Manajer untuk proyek GitHub "
                + owner + "/" + repo
                + ". Jawab Bahasa Indonesia, singkat, jelas, ramah untuk pengguna tunanetra (tanpa tabel rumit).";
    }

    // ===== Pintu masuk publik =====
    public static void tampilkanUmum(Activity a, String token) {
        tampilkanUmum(a, 77);
    }

    public static void tampilkanUmum(Activity a, int kodeSuara) {
        String[] pilihan = {
                "Pilih Model AI (saat ini: " + modelTerpilih(a) + ")",
                "Perintah AI Langsung (ketik bahasa biasa)",
                "Perintah Suara",
                "Obrolan AI",
                "AI Pembuat Aplikasi dari Deskripsi"};
        new AlertDialog.Builder(a).setTitle("Asisten AI")
                .setItems(pilihan, (d, yang) -> {
                    switch (yang) {
                        case 0: AsistenAiObrolanModel.pilihModel(a); break;
                        case 1: AsistenAiIntiPerintah.dialogPerintah(a, null, null); break;
                        case 2: AsistenAiIntiPerintah.perintahSuara(a, kodeSuara, null, null); break;
                        case 3: AsistenAiObrolanModel.dialogObrolan(a, null, null); break;
                        case 4: AsistenAiRepoPembuat.pembuatUmum(a); break;
                    }
                }).show();
    }

    public static void tampilkanProyek(Activity a, String token,
                                       String owner, String repo) {
        tampilkanProyek(a, owner, repo, 78);
    }

    public static void tampilkanProyek(Activity a, int kodeSuara,
                                       String owner, String repo) {
        tampilkanProyek(a, owner, repo, kodeSuara);
    }

    public static void tampilkanProyek(Activity a, String owner, String repo,
                                       int kodeSuara) {
        String[] pilihan = {
                "Pilih Model AI (saat ini: " + modelTerpilih(a) + ")",
                "Perintah AI Langsung (ketik bahasa biasa)",
                "Perintah Suara",
                "Obrolan AI dalam Proyek",
                "AI Pembuat Aplikasi dari Deskripsi",
                "AI Pemecah Error Build Terakhir",
                "AI Penulis Rilis & Deskripsi (dari commit)",
                "AI Pemeriksa Kode (pilih berkas)",
                "AI Pemberi Nama & Ikon",
                "AI Penerjemah Aplikasi (strings ke Inggris)"};
        new AlertDialog.Builder(a).setTitle("Asisten AI Proyek")
                .setItems(pilihan, (d, yang) -> {
                    switch (yang) {
                        case 0: AsistenAiObrolanModel.pilihModel(a); break;
                        case 1: AsistenAiIntiPerintah.dialogPerintah(a, owner, repo); break;
                        case 2: AsistenAiIntiPerintah.perintahSuara(a, kodeSuara, owner, repo); break;
                        case 3: AsistenAiObrolanModel.dialogObrolan(a, owner, repo); break;
                        case 4: AsistenAiPembuatProyek.pembuatProyek(a, owner, repo); break;
                        case 5: AsistenAiPemecahError.pemecahError(a, owner, repo); break;
                        case 6: AsistenAiRilisKode.penulisRilis(a, owner, repo); break;
                        case 7: AsistenAiRilisKode.pemeriksaKode(a, owner, repo); break;
                        case 8: AsistenAiNamaIkon.namaDanIkon(a, owner, repo); break;
                        case 9: AsistenAiTerjemahGalat.penerjemah(a, owner, repo); break;
                    }
                }).show();
    }

    /** Panel lama: satu tombol menuju menu dialog umum persis lama. */
    public static void tampilkan(Activity a, LinearLayout panel, Penampil p,
                                 String sistem, int kodeSuara) {
        p.teks("Asisten AI memakai token GitHub Anda ke GitHub Models, "
                + "tanpa kunci API terpisah. Model sekarang: " + modelTerpilih(a));
        p.tombol("Asisten AI", v -> tampilkanUmum(a, kodeSuara));
    }

    /** Dipanggil layar pemanggil dari onActivityResult perintah suara. */
    public static boolean hasilSuara(Activity a, int kode, int hasil,
                                     Intent data, int kodeSuara) {
        if (kode != kodeSuara) return false;
        String teks = null;
        try {
            ArrayList<String> daftar = data == null ? null
                    : data.getStringArrayListExtra(
                            android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (daftar != null && !daftar.isEmpty()) teks = daftar.get(0);
        } catch (Exception ignored) {}
        if (teks != null && !teks.trim().isEmpty() && penerimaSuara != null)
            penerimaSuara.terima(teks);
        else
            Toast.makeText(a, "Perintah suara tidak terbaca.",
                    Toast.LENGTH_SHORT).show();
        return true;
    }
}
