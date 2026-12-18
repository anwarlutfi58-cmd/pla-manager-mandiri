package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Asisten AI tanpa kunci API, persis AiHelper pla-Manager lama:
 * token GitHub pengguna sendiri dipakai ke GitHub Models
 * (https://models.github.ai/inference/chat/completions, katalog
 * https://models.github.ai/catalog/models). Pilihan menunya persis
 * lama: Pilih Model AI, Perintah AI Langsung, Perintah Suara,
 * Obrolan AI, AI Pembuat Aplikasi dari Deskripsi. Kegagalan
 * dibedakan sebabnya (jaringan/token/batas gratis/server) dengan
 * penjelasan Bahasa Indonesia yang sama seperti lama.
 */
public final class AsistenAi {
    private AsistenAi() {}

    static final String ENDPOINT = "https://models.github.ai/inference/chat/completions";
    static final String KATALOG = "https://models.github.ai/catalog/models";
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

    public interface Penampil {
        void teks(String teks);
        EditText kolom(String label, String petunjuk, boolean banyakBaris);
        void tombol(String label, android.view.View.OnClickListener klik);
    }

    static String modelTerpilih(Activity a) {
        String m = Ui.prefs(a).getString("model_ai", "");
        return (m == null || m.isEmpty()) ? MODEL_BAWAAN : m;
    }

    /** Panel asisten lengkap; sistem = perintah sistem konteks layar. */
    public static void tampilkan(Activity a, LinearLayout panel, Penampil p,
                                 String sistem, int kodeSuara) {
        final List<String[]> riwayat = new ArrayList<>();
        riwayat.add(new String[]{"system", sistem});
        p.teks("Asisten AI memakai token GitHub Anda ke GitHub Models, "
                + "tanpa kunci API terpisah. Model sekarang: " + modelTerpilih(a));
        p.tombol("Pilih Model AI (saat ini: " + modelTerpilih(a) + ")",
                v -> pilihModel(a, p));
        EditText perintah = p.kolom("Perintah AI", "Tulis perintahmu dengan bahasa biasa", true);
        p.tombol("Perintah AI Langsung (ketik bahasa biasa)", v -> {
            String teks = perintah.getText().toString().trim();
            if (teks.isEmpty()) { Ui.toast(a, "Tulis perintah dulu"); return; }
            tanya(a, p, riwayat, teks, "AI memproses perintah...");
        });
        p.tombol("Perintah Suara", v -> {
            try {
                Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "id-ID");
                i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Ucapkan perintahmu");
                a.startActivityForResult(i, kodeSuara);
                // Hasil suara diteruskan layar pemanggil ke perintahSuara().
                perintahSuaraTerakhir = (teks) ->
                        tanya(a, p, riwayat, teks, "AI memproses perintah...");
            } catch (Exception e) {
                Ui.toast(a, "Perintah suara tidak tersedia di perangkat ini.");
            }
        });
        EditText obrolan = p.kolom("Pesan obrolan AI", "Pesan untuk AI", true);
        p.tombol("Obrolan AI", v -> {
            String teks = obrolan.getText().toString().trim();
            if (teks.isEmpty()) { Ui.toast(a, "Tulis pesan dulu"); return; }
            obrolan.setText("");
            p.teks("Anda: " + teks);
            tanya(a, p, riwayat, teks, "AI menjawab...");
        });
        EditText deskripsi = p.kolom("Deskripsi aplikasi",
                "Jelaskan aplikasimu, mis. 'aplikasi catatan harian sederhana dengan pengingat'",
                true);
        p.tombol("AI Pembuat Aplikasi dari Deskripsi", v -> {
            String teks = deskripsi.getText().toString().trim();
            if (teks.isEmpty()) { Ui.toast(a, "Jelaskan aplikasinya dulu"); return; }
            List<String[]> satu = new ArrayList<>();
            satu.add(new String[]{"system", sistem});
            tanya(a, p, satu, "Buatkan rancangan aplikasi Android dari deskripsi ini: "
                    + teks + ". Sebutkan nama aplikasi, fitur, layar/menu, dan langkah "
                    + "membuatnya di GitHub. Bahasa Indonesia, singkat dan jelas.",
                    "AI menyusun rancangan...");
        });
    }

    interface PenerimaSuara { void terima(String teks); }
    static PenerimaSuara perintahSuaraTerakhir;

    /** Dipanggil layar pemanggil dari onActivityResult perintah suara. */
    public static boolean hasilSuara(Activity a, int kode, int hasil, Intent data,
                                     int kodeSuara) {
        if (kode != kodeSuara) return false;
        String teks = null;
        try {
            ArrayList<String> hasilSuara = data == null ? null
                    : data.getStringArrayListExtra(
                            android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (hasilSuara != null && !hasilSuara.isEmpty()) teks = hasilSuara.get(0);
        } catch (Exception ignored) {}
        if (teks != null && !teks.isEmpty() && perintahSuaraTerakhir != null)
            perintahSuaraTerakhir.terima(teks);
        else Ui.toast(a, "Perintah suara tidak terbaca.");
        return true;
    }

    static void tanya(Activity a, Penampil p, List<String[]> riwayat,
                      String pertanyaan, String pesanSibuk) {
        if (!GitHubApi.sudahLogin(a)) {
            p.teks("AI Belum Bisa Dipakai: belum masuk GitHub. "
                    + "Tempel token GitHub dulu di PLA GitHub, lalu coba lagi.");
            return;
        }
        Ui.toast(a, pesanSibuk);
        p.teks(pesanSibuk);
        riwayat.add(new String[]{"user", pertanyaan});
        new Thread(() -> {
            try {
                StringBuilder badan = new StringBuilder();
                badan.append("{\"model\":").append(GitHubApi.kutip(modelTerpilih(a)))
                        .append(",\"messages\":[");
                for (int i = 0; i < riwayat.size(); i++) {
                    if (i > 0) badan.append(',');
                    badan.append("{\"role\":").append(GitHubApi.kutip(riwayat.get(i)[0]))
                            .append(",\"content\":")
                            .append(GitHubApi.kutip(riwayat.get(i)[1])).append('}');
                }
                badan.append("],\"temperature\":0.4}");
                GitHubApi.Hasil h = GitHubApi.post(a, ENDPOINT, badan.toString());
                if (!h.ok()) {
                    riwayat.remove(riwayat.size() - 1);
                    String jelas = jelaskan(h.kode, h.isi);
                    a.runOnUiThread(() -> {
                        p.teks("AI Belum Bisa Dipakai\n" + jelas);
                        new AlertDialog.Builder(a).setTitle("AI Belum Bisa Dipakai")
                                .setMessage(jelas)
                                .setPositiveButton("Tutup", null).show();
                    });
                    return;
                }
                String jawab = ambilJawaban(h.isi).trim();
                riwayat.add(new String[]{"assistant", jawab});
                a.runOnUiThread(() -> {
                    p.teks("Jawaban AI:\n" + jawab);
                    Ui.nadaSelesai(a);
                });
            } catch (Exception e) {
                riwayat.remove(riwayat.size() - 1);
                String jelas = jelaskanJaringan(e);
                a.runOnUiThread(() -> p.teks("AI Belum Bisa Dipakai\n" + jelas));
            }
        }).start();
    }

    /** Isi choices[0].message.content dari jawaban GitHub Models. */
    static String ambilJawaban(String json) {
        int p = json.indexOf("\"content\"");
        if (p < 0) return "";
        return GitHubApi.ambilString(json.substring(p), "content");
    }

    static void pilihModel(Activity a, Penampil p) {
        Ui.toast(a, "Mengambil daftar model...");
        new Thread(() -> {
            List<String[]> model = new ArrayList<>();
            boolean dariKatalog = false;
            try {
                GitHubApi.Hasil h = GitHubApi.get(a, KATALOG);
                if (h.ok()) {
                    for (String o : GitHubApi.objekArray(h.isi)) {
                        String id = GitHubApi.ambilString(o, "id");
                        if (id.isEmpty()) continue;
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
                    label[i] = (daftar.get(i)[0].equals(kini) ? "✓ " : "") + daftar.get(i)[1];
                new AlertDialog.Builder(a)
                        .setTitle(katalog ? "Pilih Model AI (dari katalog GitHub Models)"
                                : "Pilih Model AI (daftar bawaan — katalog daring gagal diambil)")
                        .setItems(label, (d, w) -> {
                            Ui.prefs(a).edit().putString("model_ai", daftar.get(w)[0]).apply();
                            Ui.toast(a, "Model AI: " + daftar.get(w)[1]);
                            p.teks("Model AI sekarang: " + daftar.get(w)[1]
                                    + " (" + daftar.get(w)[0] + ")");
                        })
                        .setNegativeButton("Batal", null).show();
            });
        }).start();
    }

    /** Penjelasan kegagalan persis lama, dibedakan sebabnya. */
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
        String mentah = e.getMessage() == null ? "Jaringan tidak terjangkau" : e.getMessage();
        return "Tidak bisa menghubungi layanan AI.\n\nPesan dari perangkat: " + mentah
                + "\n\nIni masalah JARINGAN atau alamat layanan tidak ditemukan (DNS) — BUKAN "
                + "tokenmu yang ditolak. Periksa koneksi internetmu, lalu coba lagi. "
                + "Semua fitur non-AI tetap berjalan.";
    }
}
