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

/**
 * Asisten AI persis lama (AiHelper + menu Builder/RepoDetail):
 * token GitHub pengguna sendiri ke GitHub Models, tanpa kunci API
 * terpisah. Menu umum 5 butir, menu proyek 10 butir termasuk
 * pemecah error build, penulis rilis, pemeriksa kode, pemberi
 * nama & ikon, dan penerjemah strings — semuanya benar-benar
 * membaca/menulis repo lewat GitHubApi. Perintah langsung tanpa
 * riwayat (stateless); obrolan umum dan proyek riwayatnya
 * terpisah. Jawaban dialog tanpa nada selesai.
 *
 * Cara panggil dari layar lain:
 *   AsistenAi.tampilkanUmum(this, GitHubApi.token(this));
 *   AsistenAi.tampilkanProyek(this, GitHubApi.token(this), owner, repo);
 * atau dengan kode suara layar pemanggil:
 *   AsistenAi.tampilkanUmum(this, 77);
 *   AsistenAi.tampilkanProyek(this, owner, repo, 78);
 * dan di onActivityResult:
 *   AsistenAi.hasilSuara(this, requestCode, resultCode, data, 77);
 * Parameter token hanya gerbang masuk; permintaan memakai token
 * tersimpan GitHubApi (belum ada varian token eksplisit di sana).
 */
public final class AsistenAi {
    private AsistenAi() {}

    static final String ENDPOINT =
            "https://" + "models.github.ai/inference/chat/completions";
    static final String KATALOG =
            "https://" + "models.github.ai/catalog/models";
    static final String MODEL_BAWAAN = "openai/gpt-4o-mini";

    // Daftar bawaan persis lama (bila katalog daring gagal diambil).
    static final String[][] MODEL_BAWAAN_DAFTAR = {
            {"openai/gpt-4o-mini", "GPT-4o Mini (OpenAI) — bawaan, cepat"},
            {"openai/gpt-4o", "GPT-4o (OpenAI)"},
            {"openai/gpt-4.1", "GPT-4.1 (OpenAI)"},
            {"openai/gpt-4.1-mini", "GPT-4.1 Mini (OpenAI)"},
            {"openai/gpt-4.1-nano", "GPT-4.1 Nano (OpenAI)"},
            {"openai/gpt-5", "GPT-5 (OpenAI)"},
            {"openai/gpt-5-mini", "GPT-5 Mini (OpenAI)"},
            {"openai/o3-mini", "o3-mini (OpenAI)"},
            {"meta/llama-3.3-70b-instruct", "Llama 3.3 70B (Meta)"},
            {"meta/llama-4-maverick-17b-128e-instruct-fp8", "Llama 4 Maverick (Meta)"},
            {"meta/llama-4-scout-17b-16e-instruct", "Llama 4 Scout (Meta)"},
            {"deepseek/deepseek-r1", "DeepSeek-R1 (DeepSeek)"},
            {"deepseek/deepseek-r1-0528", "DeepSeek-R1-0528 (DeepSeek)"},
            {"deepseek/deepseek-v3-0324", "DeepSeek-V3-0324 (DeepSeek)"},
            {"xai/grok-3", "Grok 3 (xAI)"},
            {"xai/grok-3-mini", "Grok 3 Mini (xAI)"},
            {"microsoft/phi-4", "Phi-4 (Microsoft)"},
            {"microsoft/phi-4-mini-instruct", "Phi-4 Mini (Microsoft)"},
            {"microsoft/phi-4-multimodal-instruct", "Phi-4 Multimodal (Microsoft)"},
            {"mistral/mistral-large-2411", "Mistral Large (Mistral AI)"},
            {"mistral/mistral-small-2503", "Mistral Small (Mistral AI)"},
            {"cohere/cohere-command-r-plus-08-2024", "Command R+ (Cohere)"},
            {"ai21/ai21-jamba-1.5-large", "Jamba 1.5 Large (AI21)"}};

    /** Jembatan panel lama; tombolnya membuka menu dialog umum. */
    public interface Penampil {
        void teks(String teks);
        EditText kolom(String label, String petunjuk, boolean banyakBaris);
        void tombol(String label, android.view.View.OnClickListener klik);
    }

    /**
     * Aksi milik layar proyek yang tidak bisa dilakukan dari sini:
     * membuka editor kode, memakai catatan rilis untuk rilis baru,
     * dan memantau build sesudah workflow dipasang ulang. Layar
     * proyek memasangnya lewat pasangAksiProyek(...).
     */
    public interface AksiProyek {
        void bukaEditorKode(String path);
        void pakaiCatatanRilis(String catatan, boolean draf, boolean prarilis);
        void pantauBuild();
    }

    private static AksiProyek aksiProyek;

    public static void pasangAksiProyek(AksiProyek aksi) { aksiProyek = aksi; }

    // Riwayat obrolan terpisah: umum sendiri, proyek sendiri
    // (direset bila owner/repo berubah).
    private static final List<String[]> riwayatUmum = new ArrayList<>();
    private static final List<String[]> riwayatProyek = new ArrayList<>();
    private static String kunciProyek = "";

    private interface PenerimaSuara { void terima(String teks); }
    private static PenerimaSuara penerimaSuara;

    static String modelTerpilih(Activity a) {
        String m = Ui.prefs(a).getString("ai_model", null);
        if (m == null || m.isEmpty()) m = Ui.prefs(a).getString("model_ai", "");
        return (m == null || m.isEmpty()) ? MODEL_BAWAAN : m;
    }

    private static String sistemUmum() {
        return "Kamu asisten di dalam aplikasi PLA Manajer (pembuat aplikasi berbasis GitHub). Jawab Bahasa Indonesia, singkat, jelas, ramah untuk pengguna tunanetra (tanpa tabel rumit).";
    }

    private static String sistemProyek(String owner, String repo) {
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
                        case 0: pilihModel(a); break;
                        case 1: dialogPerintah(a, null, null); break;
                        case 2: perintahSuara(a, kodeSuara, null, null); break;
                        case 3: dialogObrolan(a, null, null); break;
                        case 4: pembuatUmum(a); break;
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
                        case 0: pilihModel(a); break;
                        case 1: dialogPerintah(a, owner, repo); break;
                        case 2: perintahSuara(a, kodeSuara, owner, repo); break;
                        case 3: dialogObrolan(a, owner, repo); break;
                        case 4: pembuatProyek(a, owner, repo); break;
                        case 5: pemecahError(a, owner, repo); break;
                        case 6: penulisRilis(a, owner, repo); break;
                        case 7: pemeriksaKode(a, owner, repo); break;
                        case 8: namaDanIkon(a, owner, repo); break;
                        case 9: penerjemah(a, owner, repo); break;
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

    // ===== Inti tanya AI =====
    private interface HasilAi {
        void sukses(String jawaban);
        void gagal(String penjelasan);
    }

    /** Tanya sekali tanpa riwayat (stateless), persis AiHelper.ask. */
    private static void tanya(Activity a, String sistem, String pengguna,
                              HasilAi hasil) {
        List<String[]> pesan = new ArrayList<>();
        pesan.add(new String[]{"system", sistem});
        pesan.add(new String[]{"user", pengguna});
        kirim(a, pesan, hasil);
    }

    private static void kirim(Activity a, List<String[]> pesan, HasilAi hasil) {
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
                    String jelas = jelaskan(h.kode, h.isi);
                    a.runOnUiThread(() -> hasil.gagal(jelas));
                    return;
                }
                String jawab = ambilJawaban(h.isi).trim();
                a.runOnUiThread(() -> hasil.sukses(jawab));
            } catch (Exception e) {
                String jelas = jelaskanJaringan(e);
                a.runOnUiThread(() -> hasil.gagal(jelas));
            }
        }).start();
    }

    private static void dialogGalat(Activity a, String penjelasan) {
        new AlertDialog.Builder(a).setTitle("AI Belum Bisa Dipakai")
                .setMessage(penjelasan)
                .setPositiveButton("Tutup", null).show();
    }

    private static void dialogJawaban(Activity a, String judul, String isi) {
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
    private static void dialogPerintah(Activity a, String owner, String repo) {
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

    private static void jalankanPerintah(Activity a, String owner, String repo,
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

    private static void perintahSuara(Activity a, int kodeSuara,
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

    // ===== Obrolan (riwayat terpisah umum vs proyek) =====
    private static void dialogObrolan(Activity a, String owner, String repo) {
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
    private static void pilihModel(Activity a) {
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

    // ===== Pembantu repo (benang latar) =====
    private static String bacaBerkasRepo(Activity a, String owner, String repo,
                                         String path) {
        try {
            GitHubApi.Hasil h = GitHubApi.get(a, "/repos/" + GitHubApi.seg(owner)
                    + "/" + GitHubApi.seg(repo) + "/contents/"
                    + GitHubApi.pathRepo(path));
            if (!h.ok()) return null;
            return GitHubApi.isiBerkasTeks(h.isi);
        } catch (Exception e) { return null; }
    }

    private static boolean tulisBerkasRepo(Activity a, String owner, String repo,
                                           String path, byte[] isi, String pesan) {
        return GitHubApi.upsertBerkas(a, owner, repo, path,
                GitHubApi.base64(isi), pesan);
    }

    private static String sesudah(String teks, String penanda, String cadangan) {
        int p = teks.indexOf(penanda);
        return p < 0 ? cadangan : teks.substring(p + penanda.length());
    }

    private static String cocok(String teks, String pola) {
        Matcher m = Pattern.compile(pola).matcher(teks);
        return m.find() ? m.group(1).trim() : "";
    }

    private static EditText kolomDeskripsi(Activity a) {
        EditText kolom = new EditText(a);
        kolom.setHint("Jelaskan aplikasimu, mis. 'aplikasi catatan harian sederhana dengan pengingat'");
        kolom.setContentDescription("Deskripsi aplikasi");
        kolom.setMinLines(3);
        WarnaAksen.terapkan(a, kolom);
        return kolom;
    }

    // ===== Pembuat aplikasi umum: NAMA/REPO/README + buat repo =====
    private static void pembuatUmum(Activity a) {
        EditText kolom = kolomDeskripsi(a);
        new AlertDialog.Builder(a)
                .setTitle("AI Pembuat Aplikasi dari Deskripsi")
                .setView(kolom)
                .setPositiveButton("Buatkan", (d, w) -> {
                    String desc = kolom.getText().toString();
                    if (desc.trim().isEmpty()) return;
                    Toast.makeText(a, "AI menyusun rancangan...",
                            Toast.LENGTH_LONG).show();
                    tanya(a, sistemUmum(),
                            "Deskripsi aplikasi: " + desc
                                    + "\n\nBuat jawaban dengan format PERSIS:\nNAMA: <nama aplikasi>\nREPO: <nama repositori, huruf kecil dan tanda hubung>\nREADME:\n<isi README.md lengkap dalam markdown>",
                            new HasilAi() {
                                public void sukses(String jawaban) {
                                    String slug = cocok(jawaban,
                                            "REPO:\\s*([A-Za-z0-9._-]+)");
                                    AlertDialog.Builder b = new AlertDialog.Builder(a)
                                            .setTitle("Rancangan dari AI")
                                            .setMessage(jawaban)
                                            .setNegativeButton("Tutup", null);
                                    if (!slug.isEmpty())
                                        b.setPositiveButton(
                                                "Buat Repositori '" + slug + "'",
                                                (d2, w2) -> buatRepo(a, slug, desc));
                                    b.show();
                                }
                                public void gagal(String penjelasan) {
                                    dialogGalat(a, penjelasan);
                                }
                            });
                })
                .setNegativeButton("Batal", null).show();
    }

    private static void buatRepo(Activity a, String nama, String desc) {
        new Thread(() -> {
            boolean sukses;
            try {
                String badan = "{\"name\":" + GitHubApi.kutip(nama)
                        + ",\"description\":" + GitHubApi.kutip(desc)
                        + ",\"private\":false}";
                sukses = GitHubApi.post(a, "/user/repos", badan).ok();
            } catch (Exception e) { sukses = false; }
            if (!sukses) {
                a.runOnUiThread(() -> Toast.makeText(a,
                        "Gagal membuat repositori", Toast.LENGTH_SHORT).show());
                return;
            }
            String owner = GitHubApi.loginSaya(a);
            a.runOnUiThread(() -> {
                Toast.makeText(a, "Repositori '" + nama + "' berhasil dibuat!",
                        Toast.LENGTH_LONG).show();
                if (owner.isEmpty()) return;
                new AlertDialog.Builder(a)
                        .setTitle("Proyek Baru dari Nol")
                        .setMessage("Pasang template pembangunan APK sekarang agar proyek '"
                                + nama + "' langsung bisa dibangun dari aplikasi?")
                        .setPositiveButton("Template Profesional", (d, w) ->
                                new Thread(() -> {
                                    boolean ok = GitHubApi.pasangWorkflow(a, owner, nama,
                                            MesinProyek.workflowBertahap(),
                                            "Template profesional PLA");
                                    tulisBerkasRepo(a, owner, nama, "README.md",
                                            ("# " + nama + "\n\nProyek dibuat dengan PLA Manajer (template profesional).\n")
                                                    .getBytes(StandardCharsets.UTF_8),
                                            "README template profesional");
                                    tulisBerkasRepo(a, owner, nama, ".gitignore",
                                            "*.iml\n.gradle\n/local.properties\n/build\n/app/build\n"
                                                    .getBytes(StandardCharsets.UTF_8),
                                            "gitignore template profesional");
                                    a.runOnUiThread(() -> Toast.makeText(a, ok
                                                    ? "Template profesional terpasang (workflow bertahap + README + .gitignore)."
                                                    : "Gagal memasang template profesional.",
                                            Toast.LENGTH_LONG).show());
                                }).start())
                        .setNeutralButton("Template Standar", (d, w) ->
                                new Thread(() -> {
                                    boolean ok = GitHubApi.pasangWorkflow(a, owner, nama,
                                            MesinProyek.workflowBangun(),
                                            "Setup APK Builder Workflow");
                                    a.runOnUiThread(() -> Toast.makeText(a, ok
                                                    ? "Template standar terpasang & build pertama dipicu."
                                                    : "Gagal memasang template.",
                                            Toast.LENGTH_LONG).show());
                                }).start())
                        .setNegativeButton("Nanti Saja", null).show();
            });
        }).start();
    }

    // ===== Pembuat aplikasi proyek: NAMA/PAKET/README, unggah nyata =====
    private static void pembuatProyek(Activity a, String owner, String repo) {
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
    private static boolean perbaruiNamaApp(Activity a, String owner, String repo,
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

    // ===== Pemecah error build terakhir =====
    private static String logBuildTerakhir(Activity a, String owner, String repo) {
        try {
            GitHubApi.Hasil runs = GitHubApi.get(a, "/repos/" + GitHubApi.seg(owner)
                    + "/" + GitHubApi.seg(repo) + "/actions/runs?per_page=1");
            if (!runs.ok()) return "Gagal mengambil run.";
            String larikRun = GitHubApi.ambilMentah(runs.isi, "workflow_runs");
            List<String> daftarRun = GitHubApi.objekArray(larikRun);
            if (daftarRun.isEmpty()) return "Belum ada build.";
            long runId = GitHubApi.ambilAngka(daftarRun.get(0), "id", 0);
            GitHubApi.Hasil jobs = GitHubApi.get(a, "/repos/" + GitHubApi.seg(owner)
                    + "/" + GitHubApi.seg(repo) + "/actions/runs/" + runId + "/jobs");
            if (!jobs.ok()) return "Gagal mengambil jobs.";
            List<String> daftarJob = GitHubApi.objekArray(
                    GitHubApi.ambilMentah(jobs.isi, "jobs"));
            if (daftarJob.isEmpty()) return "Tidak ada job.";
            long jobId = GitHubApi.ambilAngka(daftarJob.get(0), "id", 0);
            String namaJob = GitHubApi.ambilString(daftarJob.get(0), "name");
            File sementara = new File(a.getCacheDir(), "pla_log_build.txt");
            try {
                GitHubApi.unduhKeBerkas(a, "/repos/" + GitHubApi.seg(owner)
                        + "/" + GitHubApi.seg(repo) + "/actions/jobs/" + jobId
                        + "/logs", sementara);
            } catch (Exception e) {
                return "Log belum tersedia (build mungkin masih berjalan).";
            }
            String penuh = new String(Files.readAllBytes(sementara.toPath()),
                    StandardCharsets.UTF_8);
            String ekor = penuh.length() > 4000
                    ? penuh.substring(penuh.length() - 4000) : penuh;
            return "Job: " + namaJob + "\n\n...potongan akhir log...\n" + ekor;
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }

    private static void pemecahError(Activity a, String owner, String repo) {
        Toast.makeText(a, "AI membaca log build terakhir...",
                Toast.LENGTH_LONG).show();
        new Thread(() -> {
            String log = logBuildTerakhir(a, owner, repo);
            String potong = log.length() > 6000 ? log.substring(0, 6000) : log;
            a.runOnUiThread(() -> tanya(a, sistemProyek(owner, repo),
                    "Ini log build yang gagal:\n" + potong
                            + "\n\nJelaskan penyebabnya dengan bahasa sederhana, lalu langkah perbaikannya satu per satu. Akhiri dengan baris: BERKAS: <path berkas yang paling mungkin salah, atau ->",
                    new HasilAi() {
                        public void sukses(String jawaban) {
                            String berkas = cocok(jawaban, "BERKAS:\\s*(\\S+)");
                            AlertDialog.Builder b = new AlertDialog.Builder(a)
                                    .setTitle("AI Pemecah Error Build")
                                    .setMessage(jawaban)
                                    .setNegativeButton("Tutup", null);
                            if (!berkas.isEmpty() && !berkas.equals("-")
                                    && berkas.endsWith(".yml")) {
                                b.setPositiveButton(
                                        "Perbaiki Otomatis: Pasang Ulang Workflow",
                                        (d, w) -> new Thread(() -> {
                                            boolean ok = GitHubApi.pasangWorkflow(
                                                    a, owner, repo,
                                                    MesinProyek.workflowBangun(),
                                                    "Setup APK Builder Workflow");
                                            a.runOnUiThread(() -> {
                                                Toast.makeText(a, ok
                                                                ? "Workflow dipasang ulang & build dipicu."
                                                                : "Gagal memasang ulang workflow.",
                                                        Toast.LENGTH_LONG).show();
                                                if (ok && aksiProyek != null)
                                                    aksiProyek.pantauBuild();
                                            });
                                        }).start());
                            } else if (!berkas.isEmpty() && !berkas.equals("-")) {
                                b.setPositiveButton("Buka Berkas di Editor Kode",
                                        (d, w) -> {
                                            if (aksiProyek != null)
                                                aksiProyek.bukaEditorKode(berkas);
                                            else
                                                Toast.makeText(a,
                                                        "Editor kode belum disambungkan dari layar proyek.",
                                                        Toast.LENGTH_LONG).show();
                                        });
                            }
                            b.show();
                        }
                        public void gagal(String penjelasan) {
                            dialogGalat(a, penjelasan);
                        }
                    }));
        }).start();
    }

    // ===== Penulis rilis dari commit =====
    private static void penulisRilis(Activity a, String owner, String repo) {
        Toast.makeText(a, "AI menulis dari riwayat commit...",
                Toast.LENGTH_LONG).show();
        new Thread(() -> {
            StringBuilder commit = new StringBuilder();
            try {
                GitHubApi.Hasil h = GitHubApi.get(a, "/repos/"
                        + GitHubApi.seg(owner) + "/" + GitHubApi.seg(repo)
                        + "/commits?per_page=30");
                if (h.ok()) {
                    List<String> daftar = GitHubApi.objekArray(h.isi);
                    int ambil = Math.min(20, daftar.size());
                    for (int i = 0; i < ambil; i++) {
                        String pesan = GitHubApi.ambilString(
                                GitHubApi.ambilMentah(daftar.get(i), "commit"),
                                "message");
                        if (i > 0) commit.append('\n');
                        commit.append("• ").append(pesan.replace('\n', ' '));
                    }
                }
            } catch (Exception ignored) {}
            String teksCommit = commit.toString();
            a.runOnUiThread(() -> tanya(a, sistemProyek(owner, repo),
                    "Tulis catatan rilis (release notes) Bahasa Indonesia yang rapi dari commit berikut:\n"
                            + teksCommit + "\n\nHanya tulis catatan rilisnya saja.",
                    new HasilAi() {
                        public void sukses(String catatan) {
                            new AlertDialog.Builder(a)
                                    .setTitle("Catatan Rilis dari AI")
                                    .setMessage(catatan)
                                    .setPositiveButton("Pakai untuk Rilis Baru",
                                            (d, w) -> {
                                                String[] saluran = {
                                                        "Stabil (langsung terbit)",
                                                        "Uji Coba (prarilis)",
                                                        "Draf (belum terbit)"};
                                                new AlertDialog.Builder(a)
                                                        .setTitle("Saluran Rilis")
                                                        .setItems(saluran, (d2, yang) -> {
                                                            if (aksiProyek != null)
                                                                aksiProyek.pakaiCatatanRilis(
                                                                        catatan, yang == 2,
                                                                        yang == 1);
                                                            else
                                                                Toast.makeText(a,
                                                                        "Dialog rilis belum disambungkan dari layar proyek.",
                                                                        Toast.LENGTH_LONG).show();
                                                        }).show();
                                            })
                                    .setNegativeButton("Tutup", null).show();
                        }
                        public void gagal(String penjelasan) {
                            dialogGalat(a, penjelasan);
                        }
                    }));
        }).start();
    }

    // ===== Pemeriksa kode =====
    private static void pemeriksaKode(Activity a, String owner, String repo) {
        Toast.makeText(a, "Memuat daftar berkas...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<String[]> berkas = new ArrayList<>();
            try {
                GitHubApi.Hasil h = GitHubApi.get(a, "/repos/"
                        + GitHubApi.seg(owner) + "/" + GitHubApi.seg(repo)
                        + "/contents/");
                if (h.ok()) {
                    for (String o : GitHubApi.objekArray(h.isi)) {
                        if (!"file".equals(GitHubApi.ambilString(o, "type")))
                            continue;
                        berkas.add(new String[]{
                                GitHubApi.ambilString(o, "name"),
                                GitHubApi.ambilString(o, "path")});
                    }
                }
            } catch (Exception ignored) {}
            a.runOnUiThread(() -> {
                if (berkas.isEmpty()) {
                    Toast.makeText(a, "Tidak ada berkas.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] nama = new String[berkas.size()];
                for (int i = 0; i < berkas.size(); i++) nama[i] = berkas.get(i)[0];
                new AlertDialog.Builder(a)
                        .setTitle("AI Pemeriksa Kode — Pilih Berkas")
                        .setItems(nama, (d, yang) -> {
                            String path = berkas.get(yang)[1];
                            Toast.makeText(a, "AI memeriksa " + path + "...",
                                    Toast.LENGTH_LONG).show();
                            new Thread(() -> {
                                String isi = bacaBerkasRepo(a, owner, repo, path);
                                if (isi == null || isi.isEmpty()) {
                                    a.runOnUiThread(() -> Toast.makeText(a,
                                            "Berkas tidak terbaca.",
                                            Toast.LENGTH_SHORT).show());
                                    return;
                                }
                                String potong = isi.length() > 6000
                                        ? isi.substring(0, 6000) : isi;
                                a.runOnUiThread(() -> tanya(a,
                                        sistemProyek(owner, repo),
                                        "Periksa berkas kode " + path
                                                + " berikut. Beri ringkasan fungsi, masalah yang ditemukan, dan saran perbaikan (Bahasa Indonesia sederhana):\n\n"
                                                + potong,
                                        new HasilAi() {
                                            public void sukses(String jawaban) {
                                                dialogJawaban(a,
                                                        "Hasil Periksa AI — " + path,
                                                        jawaban);
                                            }
                                            public void gagal(String penjelasan) {
                                                dialogGalat(a, penjelasan);
                                            }
                                        }));
                            }).start();
                        })
                        .setNegativeButton("Batal", null).show();
            });
        }).start();
    }

    // ===== Pemberi nama & ikon huruf =====
    private static void namaDanIkon(Activity a, String owner, String repo) {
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

    private static void pasangNamaIkon(Activity a, String owner, String repo,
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

    // ===== Penerjemah strings ke Inggris =====
    private static void penerjemah(Activity a, String owner, String repo) {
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
