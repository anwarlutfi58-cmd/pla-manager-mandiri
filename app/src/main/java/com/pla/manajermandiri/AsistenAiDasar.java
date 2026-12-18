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

/** Bagian dasar AsistenAi: endpoint, daftar model bawaan, riwayat dan antarmuka penampil/aksi proyek.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Kelas induk AsistenAi, bukan layar/kelas tersendiri. */
abstract class AsistenAiDasar {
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

    static AksiProyek aksiProyek;

    // Riwayat obrolan terpisah: umum sendiri, proyek sendiri
    // (direset bila owner/repo berubah).
    static final List<String[]> riwayatUmum = new ArrayList<>();

    static final List<String[]> riwayatProyek = new ArrayList<>();

    static String kunciProyek = "";

    interface PenerimaSuara { void terima(String teks); }

    static PenerimaSuara penerimaSuara;

    // ===== Inti tanya AI =====
    interface HasilAi {
        void sukses(String jawaban);
        void gagal(String penjelasan);
    }
}
