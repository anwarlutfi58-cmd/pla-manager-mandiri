package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;
import com.pla.manajermandiri.mesin.MesinAudio;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinFlac;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Editor audio persis pla-Manager lama: nama berkas + satu tombol
 * Putar/Jeda, contoh 60 detik, deretan alat (Gabung, Penanda, Nada
 * Dering, Crossover 4-Way), lalu 13 tab sebagai tombol menu kelompok.
 * Satu halaman tab tampil; tombol Kembali HP kembali ke daftar tab.
 * Semua centang mati saat dibuka; alat bekerja hanya bila centang tab
 * DAN centang alat menyala. Nilai kolom dan centang tersimpan di
 * state (map) sehingga pindah tab tidak menghilangkan nilai.
 * Nol pustaka orang lain: Ui, MesinAudio, MesinBerkas, MesinMp3,
 * DekoderAudio, dan framework Android saja.
 */
public class EditorAudioActivity extends Activity {
    // ---------- berkas sumber ----------
    volatile float[] pcm;
    volatile int fs = 44100;
    String namaBerkas = "";
    String judul = "";
    boolean memuat = false;

    // ---------- state alat (bertahan saat pindah tab) ----------
    final HashMap<String, Boolean> stateCentang = new HashMap<>();
    final HashMap<String, Double> stateNilai = new HashMap<>();
    int tabTerbuka = -1;
    int ruanganIdx = 0;                 // 0 = Tanpa Ruangan
    int targetFsIdx = 2;                // 44100
    boolean arahUpDown = false;
    String hasilLoudness = "Belum diukur";
    String kunciBerkas = "";
    final HashMap<String, CheckBox> kotakCentang = new HashMap<>();
    final List<Double> penanda = new ArrayList<>();

    static final String[] NAMA_TAB = {
            "Potong", "Nada & Kecepatan", "EQ & Master", "Stereo", "Loudness",
            "Dinamika", "Resample", "Stereo Pro", "Vokal Pro", "Efek Spesial",
            "Echo & Reverb", "Fade & Noise", "🌐 3D/Spatial"};
    static final String[] RUANGAN = {
            "Tanpa Ruangan", "Studio Kecil", "Ruang Sedang", "Aula Besar", "Katedral"};
    static final int[] TARGET_FS = {22050, 32000, 44100, 48000, 88200, 96000};
    static final String[] WAY = {
            "1W Subwoofer 20–120 Hz", "2W Bass 60–250 Hz",
            "3W Menengah 300–950 Hz", "4W Tinggi 1000–16000 Hz"};
    static final String[] LABEL_EQ16 = {"31Hz", "44Hz", "60Hz", "80Hz", "150Hz",
            "250Hz", "360Hz", "460Hz", "700Hz", "900Hz", "1.5kHz", "2.5kHz",
            "4kHz", "6kHz", "8kHz", "12kHz"};

    // ---------- crossover (tersimpan di prefs) ----------
    boolean xoAktif = false;
    final double[] xoF = new double[4];
    final double[] xoV = new double[4];

    // ---------- pratinjau ----------
    volatile boolean memutar = false;
    volatile boolean jeda = false;
    volatile boolean kotor = true;
    volatile float[] hasilPutar;
    volatile int fsPutar = 44100;
    volatile int posisiFrame = 0;
    volatile AudioTrack trek;
    volatile int generasi = 0;
    final Object kunciPutar = new Object();
    final Handler handler = new Handler(Looper.getMainLooper());
    Button tombolPutar;
    TextView teksNama;
    TextView teksInfo;

    // ---------- ekspor ----------
    // Urutan format persis lama: MP3, WAV, AAC, M4A, FLAC (Lossless),
    // AIFF, MP3 VBR, Opus.
    int formatIdx = 0;
    int bitWav = 24;                    // 8/16/24/32 PCM, -32 float32, -64 float64
    int bitrate = 192;
    int lajuEkspor = 0;                 // 0 = Ikuti Sumber, seperti lama
    int mutuEkspor = 100;               // Mutu Keluaran persen, bawaan 100

    static final int REQ_UTAMA = 10;
    static final int REQ_GABUNG = 11;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        nilaiBawaan();
        SharedPreferences p = Ui.prefs(this);
        xoAktif = p.getBoolean("xo_aktif", false);
        for (int i = 0; i < 4; i++) {
            xoF[i] = p.getFloat("xo_f" + i, 0f);
            xoV[i] = p.getFloat("xo_v" + i, 0f);
        }
        // Ruangan mastering + contoh 60 detik + pilihan ekspor tersimpan.
        ruanganIdx = Math.max(0, Math.min(RUANGAN.length - 1,
                p.getInt("mastering_room", 0)));
        stateCentang.put("contoh60", p.getBoolean("preview_limit_60", false));
        muatPilihanEkspor(p);
        gambar();
        // Berkas masuk persis lama: extra "file_path"/"path", data
        // file://, dan ACTION_SEND EXTRA_STREAM content:// (disalin
        // Ui.pathDariIntent ke cache).
        String path = Ui.pathDariIntent(this, "shared_edit_audio.mp3");
        if (path != null && !path.isEmpty()) muatBerkas(new File(path));
    }

    /**
     * Nilai awal kolom PERSIS posisi penggeser pla-Manager lama
     * (layout activity_audio_editor.xml + AudioUiSetupHelper):
     * kolom berisi POIN penggeser, bukan nilai fisiknya. Nada normal
     * tertulis 50 (bukan 0), kecepatan normal 50 (=1,00x), EQ normal
     * 15 (=0 dB), panning tengah 100, kompresor semua 50, Mid/Side
     * 50 (=100 persen). Konversi poin ke fisik ada di proses().
     */
    void nilaiBawaan() {
        Object[][] d = {
                {"potong_mulai", 0.0}, {"potong_selesai", 0.0},
                // Penggeser lama max 100 progress 50; 10 poin nada =
                // 1 semitone, kecepatan (poin+50)/100 = 0,50..1,50x.
                {"kecepatan", 50.0}, {"nada", 50.0},
                {"volume", 100.0}, {"mastering", 0.0}, {"limiter", 0.0},
                // Panning penggeser max 200 progress 100 (tengah).
                {"panning", 100.0}, {"lebar", 0.0},
                // Kompresor penggeser max 100 progress 50 semua:
                // threshold -30 dB, ratio 5,5:1, attack 100 ms,
                // release 500 ms (rumus lama di proses()).
                {"threshold", 50.0}, {"ratio", 50.0}, {"attack", 50.0},
                {"release", 50.0}, {"intensitas_mb", 50.0},
                // Mid/Side penggeser max 100 progress 50 = 100 persen.
                {"enhancer", 50.0}, {"mid", 50.0}, {"side", 50.0},
                {"autotune", 0.0},
                {"delay", 1000.0}, {"feedback", 0.0},
                {"ukuran_ruangan", 50.0}, {"kelembutan_gema", 50.0},
                {"fade_in", 0.0}, {"fade_out", 0.0},
                // Rotasi lama (progress 2 + 10)/100 = 0,12 Hz.
                {"rotasi", 0.12}, {"intensitas_3d", 50.0},
        };
        for (Object[] e : d) stateNilai.put((String) e[0], (Double) e[1]);
        // EQ penggeser max 30 progress 15 (tengah = 0 dB).
        for (int i = 0; i < 16; i++) stateNilai.put("eq" + i, 15.0);
    }

    boolean c(String kunci) { return Boolean.TRUE.equals(stateCentang.get(kunci)); }
    double n(String kunci) {
        Double v = stateNilai.get(kunci);
        return v == null ? 0 : v;
    }
    /** Alat menyala hanya bila centang tab DAN centang alat menyala. */
    boolean aktif(String tab, String alat) { return c(tab) && c(alat); }

    void tandaiKotor() {
        kotor = true;
        if (memutar && !jeda) {
            handler.removeCallbacks(prosesUlangTertunda);
            handler.postDelayed(prosesUlangTertunda, 700);
        }
    }
    final Runnable prosesUlangTertunda = () -> {
        if (!memutar || jeda || pcm == null) return;
        new Thread(() -> {
            try {
                Hasil h = prosesPratinjau();
                terapkanHasilBaru(h);
                kotor = false;
            } catch (Exception ignored) {}
        }).start();
    };

    // ================= tampilan =================
    void gambar() {
        // Susunan persis lama: kepala nama berkas + tombol Putar,
        // kotak contoh 60 detik, deretan alat + tab (gulir), lalu
        // footer Proses & Simpan Audio menempel di bawah.
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        LinearLayout kepala = new LinearLayout(this);
        kepala.setOrientation(LinearLayout.HORIZONTAL);
        kepala.setPadding(24, 24, 24, 8);
        teksNama = new TextView(this);
        teksNama.setText(namaBerkas.isEmpty() ? "Nama File" : namaBerkas);
        teksNama.setTextSize(16);
        teksNama.setContentDescription(teksNama.getText());
        kepala.addView(teksNama, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tombolPutar = new Button(this);
        perbaruiLabel(tombolPutar, (memutar && !jeda) ? "Jeda" : "Putar");
        tombolPutar.setOnClickListener(v -> putarAtauJeda());
        kepala.addView(tombolPutar);
        akar.addView(kepala);

        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 8, 24, 24);
        CheckBox cb60 = centang(isi, "contoh60",
                "Putar contoh 60 detik pertama saja (lebih cepat). "
                        + "Tidak dicentang: putar seluruh berkas.");
        cb60.setContentDescription("Bila dicentang, tombol Putar hanya memutar "
                + "60 detik pertama agar cepat. Bila tidak dicentang, tombol "
                + "Putar memutar seluruh berkas. Bawaan tidak dicentang.");
        teksInfo = Ui.teks(this, isi, infoBerkas());
        if (pcm == null && !memuat) {
            Ui.tombol(this, isi, "Pilih berkas audio", v -> pilihBerkas(REQ_UTAMA));
        }
        // Deretan alat terjangkau dari mana pun, termasuk dari dalam tab.
        Button bGabung = Ui.tombol(this, isi, "Gabung Berkas Audio",
                v -> mulaiGabung());
        bGabung.setContentDescription("Gabung berkas audio");
        Button bPenanda = Ui.tombol(this, isi, "Penanda Titik Waktu",
                v -> dialogPenanda());
        bPenanda.setContentDescription("Penanda titik waktu");
        Button bDering = Ui.tombol(this, isi, "Jadikan Nada Dering",
                v -> jadikanNadaDering());
        bDering.setContentDescription(
                "Jadikan nada dering dengan semua efek aktif");
        Button bXo = Ui.tombol(this, isi, "Crossover 4-Way",
                v -> dialogCrossover());
        bXo.setContentDescription("Crossover 4-Way");
        if (tabTerbuka < 0) {
            for (int i = 0; i < NAMA_TAB.length; i++) {
                final int idx = i;
                Ui.tombol(this, isi, NAMA_TAB[i], v -> { tabTerbuka = idx; gambar(); });
            }
        } else {
            Ui.tombol(this, isi, "Kembali", v -> { tabTerbuka = -1; gambar(); });
            Ui.judul(this, isi, NAMA_TAB[tabTerbuka]);
            gambarTab(isi, tabTerbuka);
        }
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        akar.addView(gulir, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(24, 8, 24, 24);
        Ui.tombol(this, footer, "Proses & Simpan Audio", v -> dialogEkspor());
        akar.addView(footer);
        setContentView(akar);
    }

    String infoBerkas() {
        if (memuat) return "Memuat berkas...";
        if (pcm == null) return "Pilih berkas audio untuk mulai mengedit.";
        long detik = pcm.length / 2 / Math.max(1, fs);
        return "Durasi " + detik + " detik, " + fs + " Hz, stereo.";
    }

    public void onBackPressed() {
        if (tabTerbuka >= 0) { tabTerbuka = -1; gambar(); }
        else super.onBackPressed();
    }

    CheckBox centang(LinearLayout isi, String kunci, String label) {
        CheckBox cb = Ui.centang(this, isi, label);
        cb.setOnCheckedChangeListener((v, on) -> {
            if (!kunci.equals("contoh60"))
                v.setContentDescription(label + (on ? ", tercentang" : ", tidak tercentang"));
            stateCentang.put(kunci, on);
            if (kunci.equals("contoh60"))
                Ui.prefs(this).edit().putBoolean("preview_limit_60", on).apply();
            tandaiKotor();
        });
        cb.setChecked(c(kunci));
        kotakCentang.put(kunci, cb);
        return cb;
    }

    EditText kolom(LinearLayout isi, String kunci, String label, String satuan) {
        return Ui.kolom(this, isi, label, fmt(n(kunci)), satuan, v -> {
            stateNilai.put(kunci, v);
            // Persis lama: mengubah nada/kecepatan otomatis mencentang
            // kotak pengaktifnya dan mengumumkannya lewat TalkBack.
            if ((kunci.equals("kecepatan") || kunci.equals("nada"))
                    && !c("tab_nada")) {
                stateCentang.put("tab_nada", true);
                CheckBox cb = kotakCentang.get("tab_nada");
                if (cb != null) {
                    cb.setChecked(true);
                    cb.announceForAccessibility("Nada dan Kecepatan aktif");
                }
            }
            tandaiKotor();
        });
    }

    static String fmt(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e7)
            return String.valueOf((long) v);
        String s = String.format(Locale.US, "%.4f", v);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith(".")))
            s = s.substring(0, s.length() - 1);
        return s;
    }

    Button tombolPilihan(LinearLayout isi, String label, ViewKlik klik) {
        Button b = Ui.tombol(this, isi, label, v -> klik.klik((Button) v));
        return b;
    }
    interface ViewKlik { void klik(Button b); }

    void perbaruiLabel(Button b, String label) {
        b.setText(label);
        b.setContentDescription(label);
    }

    // ================= isi 13 tab persis pla-Manager lama =================
    void gambarTab(LinearLayout isi, int tab) {
        switch (tab) {
            case 0: // Potong: pemilih waktu JJ:MM:DD persis lama
                centang(isi, "tab_potong", "Aktifkan Tab Potong");
                Ui.teks(this, isi, "Waktu Mulai:");
                tombolPilihan(isi, formatJam(n("potong_mulai")), b ->
                        dialogPilihWaktu("Waktu Mulai", "potong_mulai", b));
                Ui.teks(this, isi, "Waktu Selesai:");
                tombolPilihan(isi, formatJam(n("potong_selesai")), b ->
                        dialogPilihWaktu("Waktu Selesai", "potong_selesai", b));
                break;
            case 1: // Nada & Kecepatan
                centang(isi, "tab_nada", "Aktifkan Nada dan Kecepatan");
                Ui.teks(this, isi, "Penggeser di halaman ini bekerja bila kotak "
                        + "di atas dicentang. Menggeser penggeser akan mencentang "
                        + "kotak itu sendiri, jadi boleh langsung menggeser. Nada "
                        + "mengubah tinggi rendah suara tanpa mengubah kecepatan. "
                        + "Kecepatan mengubah cepat lambat suara tanpa mengubah "
                        + "nada. Angka 50 berarti suara asli, tidak diubah.");
                Ui.teks(this, isi, "Mesin nada yang dipakai: mesin buatan sendiri. "
                        + "Nada dan kecepatan tetap bisa diubah seperti biasa.");
                CheckBox cbPenstabil = centang(isi, "penstabil",
                        "Penstabil Keras Suara setelah Nada Diubah");
                cbPenstabil.setContentDescription("Penstabil keras suara. Bila "
                        + "dicentang, keras suara diratakan sesudah nada diubah "
                        + "supaya tidak naik turun. Bawaan tidak dicentang.");
                kolom(isi, "kecepatan", "Kecepatan",
                        "poin 0 sampai 100, 50 normal sama dengan 1,00x, "
                                + "0 sama dengan 0,50x, 100 sama dengan 1,50x");
                kolom(isi, "nada", "Nada",
                        "poin 0 sampai 100, 50 normal tidak berubah, "
                                + "10 poin sama dengan 1 semitone, "
                                + "0 sama dengan -5 semitone, "
                                + "100 sama dengan +5 semitone");
                break;
            case 2: // EQ & Master
                centang(isi, "tab_eq", "Aktifkan Tab EQ & Master");
                centang(isi, "volume_on", "Aktifkan Volume");
                kolom(isi, "volume", "Volume", "persen 0 sampai 200, 100 normal");
                centang(isi, "eq_on", "Aktifkan Equalizer 16 Pita");
                for (int i = 0; i < 16; i++)
                    kolom(isi, "eq" + i, LABEL_EQ16[i],
                            "poin 0 sampai 30, 15 normal 0 dB, "
                                    + "0 sama dengan -15 dB, 30 sama dengan +15 dB");
                centang(isi, "mastering_on", "Aktifkan Mastering");
                kolom(isi, "mastering", "Mastering", "persen 0 sampai 100, 0 mati");
                centang(isi, "limiter_on", "Aktifkan Limiter");
                kolom(isi, "limiter", "Limiter", "persen 0 sampai 100, 0 mati");
                centang(isi, "limiter_pengaman",
                        "Limiter Pengaman Otomatis (hanya bekerja bila dicentang, "
                                + "saat ada dorongan gain tanpa limiter)");
                Ui.teks(this, isi, "Ruangan Mastering:");
                Button bRuangan = tombolPilihan(isi, RUANGAN[ruanganIdx], b -> {
                    ruanganIdx = (ruanganIdx + 1) % RUANGAN.length;
                    perbaruiLabel(b, RUANGAN[ruanganIdx]);
                    b.setContentDescription("Pilihan ruangan mastering, kini "
                            + RUANGAN[ruanganIdx]);
                    Ui.prefs(this).edit()
                            .putInt("mastering_room", ruanganIdx).apply();
                    tandaiKotor();
                });
                bRuangan.setContentDescription("Pilihan ruangan mastering, kini "
                        + RUANGAN[ruanganIdx]);
                break;
            case 3: // Stereo
                centang(isi, "tab_stereo", "Aktifkan Tab Stereo");
                centang(isi, "panning_on", "Aktifkan Panning");
                kolom(isi, "panning", "Panning (Kiri/Kanan)",
                        "poin 0 sampai 200, 100 tengah, 0 kiri penuh, 200 kanan penuh");
                centang(isi, "lebar_on", "Aktifkan Pelebaran Stereo");
                kolom(isi, "lebar", "Stereo Width (Pelebaran)", "persen 0 sampai 200, 0 mati");
                centang(isi, "tukar_kanal", "Tukar Kanal Kiri-Kanan (alat baru)");
                break;
            case 4: // Loudness
                centang(isi, "tab_loudness", "Aktifkan Tab Loudness");
                centang(isi, "loud_norm",
                        "Normalisasi Loudness -14 LUFS (standar Spotify/YouTube)");
                centang(isi, "loud_peak",
                        "Peak Normalize -1 dBTP (volume maksimal tanpa pecah)");
                centang(isi, "loud_agc", "AGC (Auto Gain Control — ratakan volume)");
                Ui.teks(this, isi, "Ukur Loudness Audio Asli:");
                Ui.tombol(this, isi, "Ukur Loudness", v -> ukurLoudness(isi));
                Ui.teks(this, isi, hasilLoudness);
                break;
            case 5: // Dinamika
                centang(isi, "tab_dinamika", "Aktifkan Tab Dinamika");
                centang(isi, "kompresor_on", "Compressor (kontrol dinamika)");
                kolom(isi, "threshold", "Threshold",
                        "poin 0 sampai 100, 50 sama dengan -30 dB, 0 sama dengan -60 dB, 100 sama dengan 0 dB");
                kolom(isi, "ratio", "Ratio",
                        "poin 0 sampai 100, 50 sama dengan 5,5 banding 1, 0 sama dengan 1 banding 1, 100 sama dengan 10 banding 1");
                kolom(isi, "attack", "Attack",
                        "poin 0 sampai 100, 50 sama dengan 100 ms, 100 sama dengan 200 ms");
                kolom(isi, "release", "Release",
                        "poin 0 sampai 100, 50 sama dengan 500 ms, 0 sama dengan 50 ms, 100 sama dengan 1000 ms");
                centang(isi, "multiband_on", "Multiband Compressor (3-band)");
                // Intensitas adalah milik Multiband (persis lama), bukan gate.
                kolom(isi, "intensitas_mb", "Intensitas", "persen 0 sampai 100, bawaan 50");
                centang(isi, "gate_on", "Noise Gate (Gerbang Kebisingan — alat baru)");
                break;
            case 6: // Resample
                centang(isi, "tab_resample", "Aktifkan Tab Resample");
                centang(isi, "sox_on", "Gunakan SoX High Quality Resampler");
                Ui.teks(this, isi, "Target Sample Rate:");
                Button bTargetFs = tombolPilihan(isi,
                        TARGET_FS[targetFsIdx] + " Hz", b -> {
                    targetFsIdx = (targetFsIdx + 1) % TARGET_FS.length;
                    perbaruiLabel(b, TARGET_FS[targetFsIdx] + " Hz");
                    b.setContentDescription("Target sample rate, kini "
                            + TARGET_FS[targetFsIdx] + " Hz");
                    tandaiKotor();
                });
                bTargetFs.setContentDescription("Target sample rate, kini "
                        + TARGET_FS[targetFsIdx] + " Hz");
                break;
            case 7: // Stereo Pro
                centang(isi, "tab_stereopro", "Aktifkan Tab Stereo Pro");
                centang(isi, "enhancer_on", "Stereo Enhancer (pertegas stereo)");
                kolom(isi, "enhancer", "Intensitas Enhancer", "persen 0 sampai 100, bawaan 50");
                centang(isi, "widener_on", "Stereo Widener (Mid/Side)");
                kolom(isi, "mid", "Mid Level",
                        "poin 0 sampai 100, 50 normal sama dengan 100 persen, 100 sama dengan 200 persen");
                kolom(isi, "side", "Side Level",
                        "poin 0 sampai 100, 50 normal sama dengan 100 persen, 100 sama dengan 200 persen");
                break;
            case 8: // Vokal Pro
                centang(isi, "tab_vokal", "Aktifkan Tab Vokal Pro");
                centang(isi, "doubler_on", "Vocal Doubler (Suara Berlipat Lembut)");
                centang(isi, "whisper_on", "Whisper Effect (Suara Bisik)");
                centang(isi, "breath_on", "Breath Control (Kurangi Suara Napas)");
                centang(isi, "deesser_on", "De-esser (Hilangkan Suara 'Sss' Menusuk)");
                centang(isi, "chorus_on", "Chorus (Suara Bergema Lembut)");
                centang(isi, "karaoke_on", "Karaoke (Kurangi Vokal — alat baru)");
                centang(isi, "autotune_on", "Aktifkan Auto-Tune Ringan");
                kolom(isi, "autotune", "Auto-Tune Ringan", "persen 0 sampai 100, 0 mati");
                break;
            case 9: // Efek Spesial
                centang(isi, "tab_spesial", "Aktifkan Tab Efek Spesial");
                centang(isi, "robot_on", "Robot Voice (Suara Robot)");
                centang(isi, "chipmunk_on", "Chipmunk (Suara Melengking)");
                centang(isi, "deep_on", "Deep Voice (Suara Berat/Raksasa)");
                centang(isi, "telepon_on", "Telephone Effect (Suara Telepon)");
                centang(isi, "radio_on", "Radio Effect (Suara Siaran Radio)");
                centang(isi, "delapan_d_on", "8D Audio (Suara Berputar 360°)");
                centang(isi, "tape_on", "Tape Stop (Efek Kaset Berhenti)");
                centang(isi, "vinyl_on", "Vinyl Crackle (Suara Piringan Hitam)");
                break;
            case 10: // Echo & Reverb
                centang(isi, "tab_eko", "Aktifkan Tab Echo & Reverb");
                centang(isi, "eko_on", "Aktifkan Eko (tombol Eko sendiri)");
                Ui.teks(this, isi, "--- ECHO (Mengulang) ---");
                kolom(isi, "delay", "Delay (Jeda)", "ms 0 sampai 2000, bawaan 1000");
                kolom(isi, "feedback", "Feedback (Ulangan)", "persen 0 sampai 100, 0 mati");
                centang(isi, "gema_on",
                        "Aktifkan Gema / Reverb (tombol Gema sendiri, terpisah dari Eko)");
                Ui.teks(this, isi, "--- REVERB (Gema Ruangan) ---");
                kolom(isi, "ukuran_ruangan", "Ukuran Ruangan", "persen 0 sampai 100, bawaan 50");
                kolom(isi, "kelembutan_gema", "Kelembutan Gema", "persen 0 sampai 100, bawaan 50");
                break;
            case 11: // Fade & Noise
                centang(isi, "tab_fade", "Aktifkan Tab Fade dan Noise");
                centang(isi, "fade_on", "Aktifkan Fade Masuk dan Fade Keluar");
                kolom(isi, "fade_in", "Fade In", "detik, 0 sampai 10");
                kolom(isi, "fade_out", "Fade Out", "detik, 0 sampai 10");
                centang(isi, "desis_on", "Noise Reduction (Kurangi Desis)");
                centang(isi, "highpass_on", "High Pass Filter (Hilangkan Gemuruh)");
                centang(isi, "declick_on", "De-click (Hilangkan Bunyi Klik)");
                centang(isi, "hening_on", "Silence Remover (Otomatis Hapus Hening)");
                centang(isi, "dengung_on", "Pengurang Dengung & Desis (alat baru)");
                centang(isi, "watermark_on", "Hapus Watermark Suno (Lowpass)");
                break;
            case 12: // 3D/Spatial
                Ui.judul(this, isi, "Kontrol 3D / 8D Audio");
                centang(isi, "tab_3d", "Aktifkan Efek 3D / Spatial (suara berputar)");
                kolom(isi, "rotasi", "Kecepatan Rotasi",
                        "Hz 0,10 sampai 2,00, bawaan 0,12");
                kolom(isi, "intensitas_3d", "Intensitas Gerakan", "persen 0 sampai 100, bawaan 50");
                tombolPilihan(isi, "Arah: " + (arahUpDown ? "Up-Down" : "Left-Right"), b -> {
                    arahUpDown = !arahUpDown;
                    perbaruiLabel(b, "Arah: " + (arahUpDown ? "Up-Down" : "Left-Right"));
                    tandaiKotor();
                });
                break;
        }
    }

    static String formatJam(double detik) {
        long s = Math.max(0, Math.round(detik));
        return String.format(Locale.US, "%02d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }

    /** Pemilih waktu persis lama: kolom Jam : Menit : Detik, Simpan/Batal. */
    void dialogPilihWaktu(String judul, String kunci, Button tombol) {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(48, 24, 48, 0);
        long total = Math.max(0, Math.round(n(kunci)));
        EditText eJam = new EditText(this);
        eJam.setHint("Jam");
        eJam.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        eJam.setText(String.format(Locale.US, "%02d", total / 3600));
        eJam.setContentDescription("Kolom Jam");
        isi.addView(eJam);
        EditText eMenit = new EditText(this);
        eMenit.setHint("Menit");
        eMenit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        eMenit.setText(String.format(Locale.US, "%02d", (total % 3600) / 60));
        eMenit.setContentDescription("Kolom Menit");
        isi.addView(eMenit);
        EditText eDetik = new EditText(this);
        eDetik.setHint("Detik");
        eDetik.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        eDetik.setText(String.format(Locale.US, "%02d", total % 60));
        eDetik.setContentDescription("Kolom Detik");
        isi.addView(eDetik);
        new AlertDialog.Builder(this).setTitle(judul).setView(isi)
                .setPositiveButton("Simpan", (d, w) -> {
                    int jam = angkaAman(eJam), menit = angkaAman(eMenit),
                            detik = angkaAman(eDetik);
                    double nilai = jam * 3600.0 + menit * 60.0 + detik;
                    stateNilai.put(kunci, nilai);
                    perbaruiLabel(tombol, formatJam(nilai));
                    tandaiKotor();
                })
                .setNegativeButton("Batal", null)
                .show();
    }
    static int angkaAman(EditText e) {
        try { return Math.max(0, Integer.parseInt(e.getText().toString().trim())); }
        catch (Exception ex) { return 0; }
    }

    void ukurLoudness(LinearLayout isi) {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        hasilLoudness = "Mengukur...";
        gambar();
        final float[] asli = pcm;
        final int fsAsli = fs;
        new Thread(() -> {
            try {
                // Diukur berkas ASLI, bukan hasil proses/pratinjau.
                double[] u = MesinAudio.ukurLoudness(asli, fsAsli);
                hasilLoudness = "Loudness: "
                        + String.format(Locale.US, "%.1f", u[0]) + " LUFS\n"
                        + "LRA: " + String.format(Locale.US, "%.1f", u[1]) + " LU\n"
                        + "True Peak: "
                        + String.format(Locale.US, "%.1f", u[2]) + " dBFS";
                runOnUiThread(this::gambar);
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Ukur loudness gagal: " + e.getMessage()));
            }
        }).start();
    }

    // ================= proses semua alat aktif =================
    static final class Hasil { float[] pcm; int fs; boolean adaAlat; }

    /** Pratinjau: contoh 60 detik dihitung dari AWAL POTONGAN (persis
     *  lama: -ss mulai potong lalu -t 60), bukan dari awal berkas. */
    Hasil prosesPratinjau() {
        if (!c("contoh60")) return proses(pcm, fs);
        double mulai = c("tab_potong") && n("potong_selesai") > 0
                ? Math.max(0, n("potong_mulai")) : 0;
        float[] segmen = MesinAudio.potong(pcm, fs, mulai, mulai + 60);
        // Potongan sudah diterapkan pada segmen; jangan potong dua kali.
        boolean tabPotong = c("tab_potong");
        stateCentang.put("tab_potong", false);
        try {
            Hasil h = proses(segmen, fs);
            if (h.pcm.length > 60L * h.fs * 2)
                h.pcm = MesinAudio.potong(h.pcm, h.fs, 0, 60);
            return h;
        } finally {
            stateCentang.put("tab_potong", tabPotong);
        }
    }

    Hasil proses(float[] sumber, int fsAwal) {
        float[] cur = sumber;
        int f = fsAwal;

        // Potong: centang tab adalah alatnya sendiri; persis lama,
        // potongan hanya berlaku bila Waktu Selesai bukan 00:00:00.
        if (c("tab_potong") && n("potong_selesai") > 0) {
            cur = MesinAudio.potong(cur, f, Math.max(0, n("potong_mulai")),
                    n("potong_selesai"));
            if (cur.length == 0) cur = new float[2];
        }
        // Fade & Noise: pembersihan lebih dulu (fade diterapkan di akhir).
        if (aktif("tab_fade", "declick_on")) cur = deClick(cur);
        if (aktif("tab_fade", "dengung_on")) cur = kurangiDengung(cur, f);
        if (aktif("tab_fade", "desis_on")) cur = MesinAudio.kurangiDesis(cur, f);
        if (aktif("tab_fade", "highpass_on")) cur = MesinAudio.highPass(cur, f);
        // Watermark Suno centangnya SENDIRI (tanpa gerbang tab):
        // lowpass 16 kHz sungguhan, persis lama.
        if (c("watermark_on")) cur = MesinAudio.lowPassFrek(cur, f, 16000);
        if (aktif("tab_fade", "hening_on")) cur = hapusHeningUjung(cur, f);

        // Dinamika
        if (aktif("tab_dinamika", "kompresor_on")) {
            // Poin penggeser lama -> fisik: threshold poin*0,6-60 dB,
            // ratio 1+poin*0,09, attack poin*2 ms, release poin*10 ms.
            double thPoin = jepit(n("threshold"), 0, 100);
            double raPoin = jepit(n("ratio"), 0, 100);
            double atPoin = jepit(n("attack"), 0, 100);
            double rePoin = jepit(n("release"), 0, 100);
            cur = kompresorSendiri(cur, f, thPoin * 0.6 - 60,
                    1 + raPoin * 0.09, jepit(atPoin * 2, 1, 200),
                    jepit(rePoin * 10, 50, 1000));
        }
        if (aktif("tab_dinamika", "multiband_on"))
            cur = MesinAudio.multibandIntensitas(cur, f, n("intensitas_mb"));
        if (aktif("tab_dinamika", "gate_on"))
            cur = MesinAudio.gerbangAmbang(cur, f, 0.02, 4, 5, 120);

        // Nada & Kecepatan: centang tab adalah alatnya; penstabil ikut tab.
        // Kolom berisi poin penggeser lama: kecepatan (poin+50)/100 x,
        // nada (poin-50)/10 semitone; 50/50 = asli, tidak diolah sama
        // sekali. Hasil nada/kecepatan dijaga levelnya: puncak dan RMS
        // tidak boleh melewati sebelum tahap ini (hanya diturunkan,
        // tidak pernah dinormalisasi naik).
        if (c("tab_nada")) {
            double kecepatan = (jepit(n("kecepatan"), 0, 100) + 50) / 100.0;
            double nada = (jepit(n("nada"), 0, 100) - 50) / 10.0;
            if (kecepatan != 1.0 || nada != 0) {
                double puncakAwal = MesinAudio.puncak(cur);
                double rmsAwal = MesinAudio.rms(cur);
                // SATU lintasan phase vocoder untuk nada+kecepatan
                // sekaligus (bukan tempo lalu nada dua kali olah).
                cur = MesinAudio.nadaTempo(cur, f, nada, kecepatan);
                cur = MesinAudio.jagaLevel(cur, puncakAwal, rmsAwal);
            }
            if (c("penstabil") && nada != 0)
                cur = MesinAudio.limiterLangit(agc(cur, f), 0.95, 5, 80);
        }

        // Vokal Pro
        if (aktif("tab_vokal", "doubler_on")) cur = doubler(cur, f);
        if (aktif("tab_vokal", "whisper_on")) cur = whisper(cur, f);
        if (aktif("tab_vokal", "breath_on"))
            cur = MesinAudio.gerbangAmbang(cur, f, 0.015, 3, 3, 90);
        if (aktif("tab_vokal", "deesser_on")) cur = MesinAudio.deEsser(cur, f);
        if (aktif("tab_vokal", "chorus_on")) cur = MesinAudio.chorus(cur, f);
        if (aktif("tab_vokal", "karaoke_on")) cur = MesinAudio.karaoke(cur);
        if (aktif("tab_vokal", "autotune_on") && n("autotune") > 0)
            cur = jaga(cur, autoTune(cur, f, jepit(n("autotune"), 0, 100)));

        // Efek Spesial
        if (aktif("tab_spesial", "robot_on")) cur = MesinAudio.phaser(cur, f, 0.4);
        if (aktif("tab_spesial", "chipmunk_on"))
            cur = jaga(cur, MesinAudio.pitchFaktor(cur, f, 1.5));
        if (aktif("tab_spesial", "deep_on"))
            cur = jaga(cur, MesinAudio.pitchFaktor(cur, f, 0.8));
        if (aktif("tab_spesial", "telepon_on")) cur = MesinAudio.bandpass(cur, f, 300, 3000);
        if (aktif("tab_spesial", "radio_on"))
            cur = MesinAudio.kompresorAmbang(
                    MesinAudio.volume(MesinAudio.bandpass(cur, f, 400, 3400),
                            20 * Math.log10(1.3)), f, 0.5, 4, 20, 250);
        if (aktif("tab_spesial", "delapan_d_on")) cur = MesinAudio.delapanD(cur, f, 0.125);
        // Tape Stop lama: perlambatan SELURUH berkas (atempo 0.3).
        if (aktif("tab_spesial", "tape_on"))
            cur = jaga(cur, MesinAudio.tempo(cur, f, 30));
        if (aktif("tab_spesial", "vinyl_on")) cur = vinyl(cur, f);

        // EQ & Master: volume, mastering SEBELUM EQ (persis lama),
        // EQ 16 pita sungguhan, limiter (0% tidak bekerja).
        boolean doronganGain = false;
        if (aktif("tab_eq", "volume_on")) {
            double persen = jepit(n("volume"), 0, 200);
            if (persen != 100) {
                double db = persen <= 0 ? -60 : 20 * Math.log10(persen / 100.0);
                if (db > 0) doronganGain = true;
                cur = MesinAudio.volume(cur, db);
            }
        }
        boolean masteringNyala = aktif("tab_eq", "mastering_on")
                && n("mastering") > 0;
        if (masteringNyala) {
            doronganGain = true;
            cur = MesinAudio.masteringPersen(cur, f, n("mastering"));
        }
        if (aktif("tab_eq", "eq_on")) {
            double[] db16 = new double[16];
            for (int i = 0; i < 16; i++) {
                db16[i] = jepit(n("eq" + i), 0, 30) - 15; // poin 15 = 0 dB
                if (db16[i] > 0) doronganGain = true;
            }
            cur = MesinAudio.equalizer16(cur, f, db16);
        }
        boolean limiterNyala = aktif("tab_eq", "limiter_on") && n("limiter") > 0;
        if (limiterNyala) {
            cur = MesinAudio.limiterPersen(cur, n("limiter"));
        } else if (aktif("tab_eq", "limiter_pengaman") && doronganGain) {
            cur = MesinAudio.limiterLangit(cur, 0.95, 5, 80);
        }
        // Ruangan mastering tersimpan: hanya bila mastering > 0.
        if (masteringNyala && ruanganIdx >= 1 && ruanganIdx <= 4) {
            double[][] spec = {{0.9, 12, 7500, 0.22}, {1.6, 20, 6500, 0.28},
                    {2.6, 32, 5200, 0.34}, {3.8, 45, 4200, 0.40}};
            double[] sp = spec[ruanganIdx - 1];
            cur = MesinAudio.gemaRuangan(cur, f, sp[0], (int) sp[1], sp[2], sp[3]);
        }

        // Stereo
        // Nilai netral tidak diolah sama sekali (hasil identik asli).
        if (aktif("tab_stereo", "panning_on") && jepit(n("panning"), 0, 200) != 100)
            cur = MesinAudio.panning(cur, jepit(n("panning"), 0, 200) - 100);
        if (aktif("tab_stereo", "lebar_on") && n("lebar") > 0)
            cur = MesinAudio.pelebaranStereo(cur, jepit(n("lebar"), 0, 200));
        if (aktif("tab_stereo", "tukar_kanal")) cur = MesinAudio.tukarKanal(cur);

        // Stereo Pro
        if (aktif("tab_stereopro", "enhancer_on") && n("enhancer") > 0)
            cur = MesinAudio.pelebaranStereo(cur, jepit(n("enhancer"), 0, 100));
        if (aktif("tab_stereopro", "widener_on")
                && (jepit(n("mid"), 0, 100) != 50
                        || jepit(n("side"), 0, 100) != 50))
            // Poin 50 = 100 persen (penggeser lama max 100).
            cur = midSide(cur, jepit(n("mid"), 0, 100) * 2 / 100.0,
                    jepit(n("side"), 0, 100) * 2 / 100.0);

        // Loudness
        if (aktif("tab_loudness", "loud_norm"))
            cur = MesinAudio.normalisasiLufs(cur, f, -14, -1.5);
        else if (aktif("tab_loudness", "loud_peak"))
            // Peak Normalize sesuai labelnya: puncak tepat -1 dBTP,
            // hanya bila kotak ini dicentang.
            cur = peakNormalize(cur, -1.0);
        if (aktif("tab_loudness", "loud_agc")) cur = agc(cur, f);

        // Echo & Reverb: Eko dan Gema tombolnya sendiri-sendiri.
        if (aktif("tab_eko", "eko_on"))
            cur = MesinAudio.ekoStudio(cur, f, (int) n("delay"), n("feedback"));
        if (aktif("tab_eko", "gema_on")) {
            double ukuran = jepit(n("ukuran_ruangan"), 0, 100);
            double lembut = jepit(n("kelembutan_gema"), 0, 100);
            // Ukuran 0 = senyap (tidak ada gema), persis lama.
            if (ukuran > 0) {
                double ekor = 0.4 + (ukuran / 100.0) * 2.6;
                int predelay = 8 + (int) (ukuran * 0.35);
                double lp = 9000 - lembut * 55;
                double basah = 0.15 + ukuran * 0.0035;
                cur = MesinAudio.gemaRuangan(cur, f, ekor, predelay, lp, basah);
            }
        }

        // 3D/Spatial: centang tab adalah alatnya sendiri.
        if (c("tab_3d") && n("intensitas_3d") > 0) {
            double hz = jepit(n("rotasi"), 0.10, 2.0);
            float[] basah = arahUpDown ? naikTurun(cur, f, hz)
                    : MesinAudio.delapanD(cur, f, hz);
            cur = campur(cur, basah, jepit(n("intensitas_3d"), 0, 100) / 100.0);
        }

        // Crossover 4-Way dari deretan alat (saklar tersimpan di prefs).
        if (xoAktif) {
            for (double v : xoV) if (v > 0) doronganGain = true;
            cur = MesinAudio.crossoverEditor(cur, f, xoF.clone(), xoV.clone());
        }

        // Fade di akhir rantai.
        if (aktif("tab_fade", "fade_on")
                && (n("fade_in") > 0 || n("fade_out") > 0))
            cur = MesinAudio.fade(cur, f, jepit(n("fade_in"), 0, 10),
                    jepit(n("fade_out"), 0, 10));

        // Resample: centang TAB saja sudah bekerja (persis lama);
        // SoX hanya memilih resampler bermutu tinggi.
        if (c("tab_resample")) {
            int target = TARGET_FS[targetFsIdx];
            if (target != f) {
                cur = c("sox_on")
                        ? MesinAudio.resampleBerkualitas(cur, f, target)
                        : MesinAudio.resample(cur, f, target);
                f = target;
            }
        }
        // Gain staging akhir: tanpa alat yang benar-benar mengolah,
        // cur masih referensi sumber yang sama -> hasil identik persis
        // (puncak/RMS sama, tidak disentuh). Bila ada alat mengolah,
        // penahan puncak lookahead langit -1 dBTP memastikan tidak
        // ada sampel jenuh/pecah, berapa pun gain bertumpuknya
        // (volume 200 + makeup mastering + EQ + crossover + eko).
        // Penahan hanya menurunkan puncak di atas langit; normalisasi
        // naik hanya dari kotak Loudness yang dicentang sendiri.
        Hasil h = new Hasil();
        h.adaAlat = cur != sumber;
        h.pcm = h.adaAlat
                ? MesinAudio.penahanPuncak(cur, MesinAudio.LANGIT_AMAN)
                : cur;
        h.fs = f;
        return h;
    }

    /** Jaga puncak/RMS hasil tahap nada/tempo tidak melewati masukannya. */
    static float[] jaga(float[] sebelum, float[] sesudah) {
        return MesinAudio.jagaLevel(sesudah, MesinAudio.puncak(sebelum),
                MesinAudio.rms(sebelum));
    }

    static double jepit(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
    static float[] campur(float[] kering, float[] basah, double kuat) {
        int len = Math.min(kering.length, basah.length);
        float[] out = new float[len];
        for (int i = 0; i < len; i++)
            out[i] = (float) (kering[i] * (1 - kuat) + basah[i] * kuat);
        return out;
    }
    static float[] midSide(float[] in, double mid, double side) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = (in[i] + in[i + 1]) / 2.0 * mid;
            double s = (in[i] - in[i + 1]) / 2.0 * side;
            out[i] = (float) (m + s);
            out[i + 1] = (float) (m - s);
        }
        return out;
    }
    static float[] peakNormalize(float[] in, double targetDb) {
        double puncak = MesinAudio.puncak(in);
        if (puncak <= 0) return in;
        double g = Math.pow(10, targetDb / 20.0) / puncak;
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (float) (in[i] * g);
        return out;
    }

    /** Compressor sendiri dengan attack/release dari kolom. */
    static float[] kompresorSendiri(float[] in, int fs, double ambangDb,
                                    double rasio, double attackMs, double releaseMs) {
        double ambang = Math.pow(10, ambangDb / 20.0);
        double koefSerang = Math.exp(-1.0 / (attackMs / 1000.0 * fs));
        double koefLepas = Math.exp(-1.0 / (releaseMs / 1000.0 * fs));
        float[] out = new float[in.length];
        double env = 0;
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = m > env ? koefSerang * env + (1 - koefSerang) * m
                    : koefLepas * env + (1 - koefLepas) * m;
            double g = 1;
            if (env > ambang && env > 0) {
                double lebihDb = 20 * Math.log10(env / ambang);
                g = Math.pow(10, (-lebihDb * (1 - 1.0 / rasio)) / 20.0);
            }
            out[i] = (float) (in[i] * g);
            out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }

    static float[] deClick(float[] in) {
        float[] out = in.clone();
        for (int i = 2; i + 3 < in.length; i++) {
            double lompat = Math.abs(in[i] - in[i - 2]);
            double tetangga = Math.abs(in[i + 2] - in[i - 2]);
            if (lompat > 0.35 && lompat > tetangga * 3)
                out[i] = (in[i - 2] + in[i + 2]) / 2f;
        }
        return out;
    }
    static float[] kurangiDengung(float[] in, int fs) {
        // Takik dengung listrik 50/100 Hz + penekan desis spektral -25.
        float[] cur = MesinAudio.notchFrek(in, fs, 50, 10);
        cur = MesinAudio.notchFrek(cur, fs, 100, 10);
        return MesinAudio.kurangiDesisSpektral(cur, fs, -25);
    }
    /** AGC ala dynaudnorm lama: ratakan keras per jendela berjalan. */
    static float[] agc(float[] in, int fs) {
        float[] out = new float[in.length];
        double env = 0, g = 1;
        double koef = Math.exp(-1.0 / (0.150 * fs));
        for (int i = 0; i + 1 < in.length; i += 2) {
            double m = Math.max(Math.abs(in[i]), Math.abs(in[i + 1]));
            env = koef * env + (1 - koef) * m;
            double target = env > 1e-6
                    ? Math.max(0.25, Math.min(4.0, 0.45 / Math.max(env, 0.05))) : 1;
            g += (target - g) * 0.0005;
            out[i] = (float) (in[i] * g);
            out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }
    /** Silence remover lama: hening awal/akhir saja (-50 dB, sisa 0,5 dtk). */
    static float[] hapusHeningUjung(float[] in, int fs) {
        int frames = in.length / 2;
        double ambang = Math.pow(10, -50 / 20.0);
        int awal = 0;
        while (awal < frames
                && Math.max(Math.abs(in[awal * 2]), Math.abs(in[awal * 2 + 1])) < ambang)
            awal++;
        int akhir = frames;
        while (akhir > awal
                && Math.max(Math.abs(in[(akhir - 1) * 2]),
                        Math.abs(in[(akhir - 1) * 2 + 1])) < ambang)
            akhir--;
        int sisa = fs / 2;
        awal = Math.max(0, awal - sisa);
        akhir = Math.min(frames, akhir + sisa);
        if (akhir <= awal) return in;
        float[] out = new float[(akhir - awal) * 2];
        System.arraycopy(in, awal * 2, out, 0, out.length);
        return out;
    }
    static float[] doubler(float[] in, int fs) {
        // aecho=0.85:0.35:28:0.30 persis lama.
        int tunda = Math.max(1, (int) (0.028 * fs)) * 2;
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            float d = i >= tunda ? in[i - tunda] : 0;
            out[i] = in[i] * 0.85f + d * 0.35f * 0.30f;
        }
        return out;
    }
    static float[] whisper(float[] in, int fs) {
        // highpass 1200, lowpass 7500, volume 1,4 (diperkeras) persis lama.
        float[] cur = MesinAudio.bandpass(in, fs, 1200, 7500);
        return MesinAudio.volume(cur, 20 * Math.log10(1.4));
    }
    static float[] vinyl(float[] in, int fs) {
        float[] out = new float[in.length];
        Random acak = new Random(12345);
        double klik = 0;
        for (int i = 0; i + 1 < in.length; i += 2) {
            if (acak.nextDouble() < 0.0004) klik = (acak.nextDouble() - 0.5) * 0.5;
            klik *= 0.82;
            double desis = (acak.nextDouble() - 0.5) * 0.012;
            out[i] = (float) (in[i] * 0.92 + klik + desis);
            out[i + 1] = (float) (in[i + 1] * 0.92 + klik * 0.8 + desis);
        }
        return out;
    }
    static float[] naikTurun(float[] in, int fs, double hz) {
        float[] out = new float[in.length];
        for (int i = 0; i + 1 < in.length; i += 2) {
            double t = (i / 2.0) / fs;
            double g = 0.55 + 0.45 * Math.sin(2 * Math.PI * hz * t);
            out[i] = (float) (in[i] * g);
            out[i + 1] = (float) (in[i + 1] * g);
        }
        return out;
    }

    /**
     * Auto-tune ringan sendiri: deteksi nada dasar per bingkai dengan
     * autokorelasi (diturunkan 4x), geser ke nada terdekat sebatas persen.
     */
    static float[] autoTune(float[] in, int fs, double persen) {
        int frames = in.length / 2;
        int bingkai = 8192;
        float[] out = in.clone();
        for (int awal = 0; awal + bingkai <= frames; awal += bingkai) {
            double f0 = deteksiNada(in, awal, bingkai, fs);
            if (f0 <= 0) continue;
            double midi = 69 + 12 * Math.log(f0 / 440.0) / Math.log(2);
            double selisih = Math.rint(midi) - midi;   // semitone ke nada terdekat
            double geser = selisih * persen / 100.0;
            if (Math.abs(geser) < 0.01) continue;
            float[] potong = new float[bingkai * 2];
            System.arraycopy(in, awal * 2, potong, 0, bingkai * 2);
            float[] digeser = MesinAudio.pitch(potong, fs, geser);
            System.arraycopy(digeser, 0, out, awal * 2, bingkai * 2);
        }
        return out;
    }
    static double deteksiNada(float[] in, int awalFrame, int bingkai, int fs) {
        int turun = 4;
        int n = bingkai / turun;
        double[] mono = new double[n];
        double energi = 0;
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int k = 0; k < turun; k++) {
                int idx = (awalFrame + i * turun + k) * 2;
                s += (in[idx] + in[idx + 1]) / 2.0;
            }
            mono[i] = s / turun;
            energi += mono[i] * mono[i];
        }
        if (energi / n < 1e-6) return -1;
        int fsTurun = fs / turun;
        int lagMin = Math.max(2, fsTurun / 400);
        int lagMax = Math.min(n - 1, fsTurun / 80);
        double terbaik = 0;
        int lagTerbaik = -1;
        for (int lag = lagMin; lag <= lagMax; lag++) {
            double kor = 0;
            for (int i = 0; i + lag < n; i++) kor += mono[i] * mono[i + lag];
            kor /= (n - lag);
            if (kor > terbaik) { terbaik = kor; lagTerbaik = lag; }
        }
        if (lagTerbaik < 0 || terbaik < energi / n * 0.3) return -1;
        return (double) fsTurun / lagTerbaik;
    }

    // ================= muat berkas =================
    void pilihBerkas(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("audio/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (req == REQ_GABUNG) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, req);
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_GABUNG) {
            java.util.List<Uri> daftar = new java.util.ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    daftar.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                daftar.add(data.getData());
            }
            if (daftar.size() < 2) {
                Ui.toast(this, "Pilih minimal 2 berkas audio untuk digabung.");
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Cara Menggabung")
                        .setItems(new String[]{
                                "Jeda hening 2 detik antar berkas",
                                "Pudar silang (crossfade) 2 detik"},
                                (d, w) -> gabungBanyak(daftar, w == 1))
                        .show();
            }
            return;
        }
        if (data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_UTAMA) {
            new Thread(() -> {
                try {
                    String nama = namaDariUri(uri);
                    File salin = salinUri(uri, nama);
                    DekoderAudio.Hasil h = DekoderAudio.dekode(salin);
                    runOnUiThread(() -> terimaBerkas(h, nama));
                } catch (Exception e) {
                    runOnUiThread(() -> Ui.toast(this, "Gagal memuat: " + e.getMessage()));
                }
            }).start();
        }
    }

    String namaDariUri(Uri uri) {
        try (Cursor cur = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String nama = cur.getString(0);
                if (nama != null && !nama.isEmpty()) return nama;
            }
        } catch (Exception ignored) {}
        String seg = uri.getLastPathSegment();
        return seg != null ? seg : "audio";
    }

    File salinUri(Uri uri, String nama) throws Exception {
        String ext = "";
        int titik = nama.lastIndexOf('.');
        if (titik >= 0) ext = nama.substring(titik);
        File salin = new File(getCacheDir(), "sumber-audio" + ext);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream o = new FileOutputStream(salin)) {
            if (in == null) throw new Exception("Berkas tidak bisa dibuka");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
        return salin;
    }

    void muatBerkas(File berkas) {
        memuat = true;
        gambar();
        new Thread(() -> {
            try {
                DekoderAudio.Hasil h = DekoderAudio.dekode(berkas);
                runOnUiThread(() -> {
                    terimaBerkas(h, berkas.getName());
                    kunciBerkas = berkas.getAbsolutePath();
                    muatPenanda();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    memuat = false;
                    gambar();
                    Ui.toast(this, "Gagal memuat: " + e.getMessage());
                });
            }
        }).start();
    }

    void terimaBerkas(DekoderAudio.Hasil h, String nama) {
        hentikanPutar();
        pcm = h.pcm;
        fs = h.fs;
        namaBerkas = nama;
        judul = nama;
        int titik = judul.lastIndexOf('.');
        if (titik > 0) judul = judul.substring(0, titik);
        memuat = false;
        kotor = true;
        posisiFrame = 0;
        hasilLoudness = "Belum diukur";
        kunciBerkas = nama;
        muatPenanda();
        gambar();
        Ui.toast(this, "Termuat: " + namaBerkas);
    }

    // ================= pratinjau Putar/Jeda real time =================
    void putarAtauJeda() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        if (memutar && !jeda) {
            jeda = true;
            AudioTrack t = trek;
            if (t != null) try { t.pause(); } catch (Exception ignored) {}
            perbaruiTombolPutar();
            return;
        }
        if (memutar && jeda) {
            if (kotor) {
                Ui.toast(this, "Memproses pratinjau...");
                new Thread(() -> {
                    try {
                        Hasil h = prosesPratinjau();
                        terapkanHasilBaru(h);
                        kotor = false;
                        lanjutPutar();
                    } catch (Exception e) {
                        runOnUiThread(() -> Ui.toast(this,
                                "Pratinjau gagal: " + e.getMessage()));
                    }
                }).start();
            } else {
                lanjutPutar();
            }
            return;
        }
        Ui.toast(this, "Memproses pratinjau...");
        final int gen = ++generasi;
        new Thread(() -> {
            try {
                Hasil h = prosesPratinjau();
                if (gen != generasi) return;
                synchronized (kunciPutar) {
                    hasilPutar = h.pcm;
                    fsPutar = h.fs;
                    posisiFrame = 0;
                }
                kotor = false;
                mulaiUtasPutar(gen);
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Pratinjau gagal: " + e.getMessage()));
            }
        }).start();
    }

    void lanjutPutar() {
        jeda = false;
        AudioTrack t = trek;
        if (t != null) try { t.play(); } catch (Exception ignored) {}
        runOnUiThread(this::perbaruiTombolPutar);
    }

    void perbaruiTombolPutar() {
        if (tombolPutar != null)
            perbaruiLabel(tombolPutar, (memutar && !jeda) ? "Jeda" : "Putar");
    }

    AudioTrack buatTrek(int laju) {
        int minBuf = AudioTrack.getMinBufferSize(laju, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT);
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(laju)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(minBuf, laju * 4))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
    }

    void mulaiUtasPutar(final int gen) {
        memutar = true;
        jeda = false;
        runOnUiThread(this::perbaruiTombolPutar);
        new Thread(() -> {
            AudioTrack t = null;
            try {
                t = buatTrek(fsPutar);
                trek = t;
                t.play();
                int blokFrame = 2048;
                while (gen == generasi && memutar) {
                    if (jeda) { Thread.sleep(60); continue; }
                    float[] buf;
                    int pos, total;
                    synchronized (kunciPutar) {
                        buf = hasilPutar;
                        pos = posisiFrame;
                        total = buf == null ? 0 : buf.length / 2;
                    }
                    if (buf == null || pos >= total) break;
                    int ambil = Math.min(blokFrame, total - pos);
                    // Trek bisa diganti saat laju sampel berubah di tengah jalan.
                    AudioTrack kini = trek;
                    if (kini != t) { t = kini; if (t == null) break; }
                    int ditulis;
                    try {
                        ditulis = t.write(buf, pos * 2, ambil * 2,
                                AudioTrack.WRITE_BLOCKING);
                    } catch (Exception e) {
                        if (trek != t) continue;   // trek diganti, lanjut trek baru
                        break;
                    }
                    if (ditulis < 0) {
                        if (trek != t) continue;
                        break;
                    }
                    synchronized (kunciPutar) {
                        // Hanya majukan bila hasil belum diganti di tengah blok.
                        if (hasilPutar == buf) posisiFrame = pos + ditulis / 2;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (gen == generasi) {
                    memutar = false;
                    jeda = false;
                    posisiFrame = 0;
                    kotor = true;
                    runOnUiThread(this::perbaruiTombolPutar);
                }
                AudioTrack t2 = gen == generasi ? trek : null;
                if (t2 != null) {
                    try { t2.stop(); } catch (Exception ignored) {}
                    try { t2.release(); } catch (Exception ignored) {}
                    if (trek == t2) trek = null;
                }
            }
        }).start();
    }

    /** Hasil proses baru saat alat diubah: posisi dijaga sebanding. */
    void terapkanHasilBaru(Hasil h) {
        synchronized (kunciPutar) {
            float[] lama = hasilPutar;
            int totalLama = lama == null ? 0 : lama.length / 2;
            int totalBaru = h.pcm.length / 2;
            if (totalLama > 0 && totalBaru > 0)
                posisiFrame = (int) ((long) posisiFrame * totalBaru / totalLama);
            else
                posisiFrame = 0;
            hasilPutar = h.pcm;
            if (h.fs != fsPutar) {
                fsPutar = h.fs;
                AudioTrack lama2 = trek;
                AudioTrack baru = buatTrek(fsPutar);
                trek = baru;
                if (memutar && !jeda) baru.play();
                if (lama2 != null) {
                    try { lama2.stop(); } catch (Exception ignored) {}
                    try { lama2.release(); } catch (Exception ignored) {}
                }
            }
        }
    }

    void hentikanPutar() {
        generasi++;
        memutar = false;
        jeda = false;
        AudioTrack t = trek;
        trek = null;
        if (t != null) {
            try { t.stop(); } catch (Exception ignored) {}
            try { t.release(); } catch (Exception ignored) {}
        }
        runOnUiThread(this::perbaruiTombolPutar);
    }

    double posisiDetik() {
        return fsPutar > 0 ? (double) posisiFrame / fsPutar : 0;
    }

    protected void onDestroy() {
        hentikanPutar();
        super.onDestroy();
    }

    // ================= folder hasil =================
    static File folderHasil(String sub) throws Exception {
        File f = new File(new File(Environment.getExternalStorageDirectory(),
                "PlaProjects"), sub);
        if (!f.exists() && !f.mkdirs())
            throw new Exception("Folder PlaProjects/" + sub + " tidak bisa dibuat");
        return f;
    }
    static File berkasUnik(File folder, String nama, String ext) {
        File t = new File(folder, nama + ext);
        int i = 1;
        while (t.exists()) t = new File(folder, nama + " (" + (i++) + ")" + ext);
        return t;
    }
    static String namaAman(String nama) {
        String s = nama.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return s.isEmpty() ? "Audio" : s;
    }
    /** Laju yang sanggup ditulis enkoder MP3 sendiri. */
    static int fsMp3(int laju) {
        if (laju == 32000 || laju == 44100 || laju == 48000) return laju;
        if (laju < 38000) return 32000;
        if (laju > 46000) return 48000;
        return 44100;
    }

    // ================= Proses & Simpan Audio =================
    static final String[] FORMAT_EKSPOR = {"MP3", "WAV", "AAC", "M4A",
            "FLAC (Lossless)", "AIFF", "MP3 VBR", "Opus"};
    static final String[] FORMAT_ID = {"mp3", "wav", "aac", "m4a", "flac",
            "aiff", "mp3vbr", "opus"};
    static final String[] FORMAT_EXT = {"mp3", "wav", "aac", "m4a", "flac",
            "aiff", "mp3", "opus"};
    boolean formatBit() { return formatIdx == 1 || formatIdx == 4 || formatIdx == 5; }
    boolean formatBitrate() {
        return formatIdx == 0 || formatIdx == 2 || formatIdx == 3 || formatIdx == 7;
    }
    int[] pilihanBit() {
        if (formatIdx == 4) return new int[]{16, 24};
        return new int[]{8, 16, 24, 32, -32, -64};
    }
    int[] pilihanBitrate() {
        // Tangga lengkap persis lama per format.
        if (formatIdx == 0)
            return new int[]{32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        if (formatIdx == 2 || formatIdx == 3)
            return new int[]{32, 48, 64, 80, 96, 112, 128, 160, 192, 224, 256};
        return new int[]{16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 256, 320};
    }
    int[] pilihanLaju() {
        if (formatIdx == 7) return new int[]{48000};
        if (formatIdx == 0 || formatIdx == 6)
            return new int[]{0, 8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000};
        if (formatIdx == 2 || formatIdx == 3)
            return new int[]{0, 8000, 11025, 12000, 16000, 22050, 24000, 32000,
                    44100, 48000, 64000, 88200, 96000};
        return new int[]{0, 8000, 11025, 12000, 16000, 22050, 24000, 32000,
                44100, 48000, 88200, 96000, 176400, 192000};
    }
    static boolean adaDi(int[] pilihan, int nilai) {
        for (int p : pilihan) if (p == nilai) return true;
        return false;
    }
    void sesuaikanPilihanEkspor() {
        if (!adaDi(pilihanBit(), bitWav)) bitWav = 24;
        if (formatBitrate() && !adaDi(pilihanBitrate(), bitrate)) bitrate = 192;
        if (!adaDi(pilihanLaju(), lajuEkspor))
            lajuEkspor = formatIdx == 7 ? 48000 : 0;
    }
    /** Laju sumber efektif: hasil Resample TIDAK dibatalkan ekspor. */
    int fsSumberEfektif() {
        return c("tab_resample") ? TARGET_FS[targetFsIdx] : fs;
    }
    int lajuAktualEkspor() {
        if (formatIdx == 7) return 48000;
        if (lajuEkspor != 0) return lajuEkspor;
        int sumber = fsSumberEfektif();
        return (formatIdx == 0 || formatIdx == 6) ? fsMp3(sumber) : sumber;
    }
    static String labelBit(int bit) {
        if (bit == -32) return "32-bit float";
        if (bit == -64) return "64-bit float";
        return bit + "-bit";
    }
    String rincianEkspor() {
        if (formatBit())
            return labelBit(bitWav).replace("-bit", " bit")
                    + " " + lajuAktualEkspor() + " khz";
        if (formatIdx == 6)
            return "VBR" + (lajuEkspor != 0 ? " " + lajuEkspor + " khz" : "");
        return bitrate + " kbps"
                + (lajuEkspor != 0 ? " " + lajuEkspor + " khz" : "");
    }
    String namaBawaanEkspor() {
        // Nama bawaan termasuk ekstensi, persis lama.
        return namaAman(judul.isEmpty() ? "Audio" : judul)
                + " Mastering " + rincianEkspor() + "." + FORMAT_EXT[formatIdx];
    }
    void muatPilihanEkspor(SharedPreferences p) {
        String id = p.getString("export_format_id", "mp3");
        formatIdx = 0;
        for (int i = 0; i < FORMAT_ID.length; i++)
            if (FORMAT_ID[i].equals(id)) formatIdx = i;
        String bit = p.getString("export_bit_depth", "");
        bitWav = bit.startsWith("8-") ? 8 : bit.startsWith("16-") ? 16
                : bit.startsWith("32-bit float") ? -32
                : bit.startsWith("64-bit float") ? -64
                : bit.startsWith("32-") ? 32 : 24;
        String br = p.getString("export_bitrate", "");
        try { bitrate = Integer.parseInt(br.replace("k", "")); }
        catch (Exception e) { bitrate = 192; }
        String laju = p.getString("export_sample_rate", "Ikuti Sumber");
        try { lajuEkspor = Integer.parseInt(laju); }
        catch (Exception e) { lajuEkspor = 0; }
        mutuEkspor = Math.max(0, Math.min(100, p.getInt("export_quality", 100)));
        sesuaikanPilihanEkspor();
    }
    void simpanPilihanEkspor(boolean hapusMetadata) {
        Ui.prefs(this).edit()
                .putString("export_format_id", FORMAT_ID[formatIdx])
                .putString("export_bit_depth", labelBit(bitWav))
                .putString("export_bitrate", bitrate + "k")
                .putString("export_sample_rate",
                        lajuEkspor == 0 ? "Ikuti Sumber" : String.valueOf(lajuEkspor))
                .putInt("export_quality", mutuEkspor)
                .putBoolean("export_remove_meta", hapusMetadata)
                .apply();
    }

    void dialogEkspor() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        sesuaikanPilihanEkspor();
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 24, 24, 24);
        final boolean[] namaManual = {false};
        final EditText kolomNama = new EditText(this);
        Ui.teks(this, isi, "Format:");
        Button bFormat = Ui.tombol(this, isi, FORMAT_EKSPOR[formatIdx], null);
        bFormat.setContentDescription("Format, kini " + FORMAT_EKSPOR[formatIdx]);
        TextView labelBitBaris = Ui.teks(this, isi, "Kedalaman Bit:");
        Button bBit = Ui.tombol(this, isi, labelBit(bitWav), null);
        bBit.setContentDescription("Kedalaman bit, kini " + labelBit(bitWav));
        TextView labelBitrateBaris = Ui.teks(this, isi, "Bitrate:");
        Button bBitrate = Ui.tombol(this, isi, bitrate + "k", null);
        bBitrate.setContentDescription("Bitrate, kini " + bitrate + "k");
        Ui.teks(this, isi, "Laju Sampel:");
        Button bLaju = Ui.tombol(this, isi, labelLaju(), null);
        TextView labelMutu = Ui.teks(this, isi, "Mutu Keluaran: " + mutuEkspor + "%");
        EditText kolomMutu = new EditText(this);
        kolomMutu.setText(String.valueOf(mutuEkspor));
        kolomMutu.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        kolomMutu.setContentDescription("Mutu keluaran dalam persen "
                + "0 sampai 100, kini " + mutuEkspor);
        kolomMutu.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s2, int a, int b, int c) {}
            public void onTextChanged(CharSequence s2, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s2) {
                try {
                    mutuEkspor = Math.max(0, Math.min(100,
                            Integer.parseInt(s2.toString().trim())));
                    labelMutu.setText("Mutu Keluaran: " + mutuEkspor + "%");
                    kolomMutu.setContentDescription(
                            "Mutu keluaran dalam persen 0 sampai 100, kini "
                                    + mutuEkspor);
                } catch (Exception ignored) {}
            }
        });
        isi.addView(kolomMutu);
        CheckBox cPrivasi = Ui.centang(this, isi, "Hapus Metadata Privasi");
        cPrivasi.setChecked(Ui.prefs(this)
                .getBoolean("export_remove_meta", false));
        Ui.teks(this, isi, "Simpan Sebagai (nama berkas hasil):");
        kolomNama.setText(namaBawaanEkspor());
        kolomNama.setHint("Nama berkas hasil");
        kolomNama.setContentDescription("Kolom nama berkas hasil. Nama bawaan "
                + "mengikuti judul dan format yang dipilih, tanpa angka panjang. "
                + "Boleh diganti dengan mengetik nama sendiri sebelum menyimpan.");
        kolomNama.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { namaManual[0] = true; }
        });
        isi.addView(kolomNama);
        Runnable segarkan = () -> {
            sesuaikanPilihanEkspor();
            perbaruiLabel(bFormat, FORMAT_EKSPOR[formatIdx]);
            bFormat.setContentDescription("Format, kini " + FORMAT_EKSPOR[formatIdx]);
            perbaruiLabel(bBit, labelBit(bitWav));
            bBit.setContentDescription("Kedalaman bit, kini " + labelBit(bitWav));
            perbaruiLabel(bBitrate, bitrate + "k");
            bBitrate.setContentDescription("Bitrate, kini " + bitrate + "k");
            perbaruiLabel(bLaju, labelLaju());
            // Baris yang tidak berlaku hilang sepenuhnya, persis lama.
            bBit.setVisibility(formatBit() ? View.VISIBLE : View.GONE);
            labelBitBaris.setVisibility(formatBit() ? View.VISIBLE : View.GONE);
            bBitrate.setVisibility(formatBitrate() ? View.VISIBLE : View.GONE);
            labelBitrateBaris.setVisibility(
                    formatBitrate() ? View.VISIBLE : View.GONE);
            if (!namaManual[0]) {
                kolomNama.setText(namaBawaanEkspor());
                namaManual[0] = false;
            }
        };
        segarkan.run();
        bFormat.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Format")
                .setItems(FORMAT_EKSPOR, (d, w) -> {
                    formatIdx = w;
                    // Format diganti: tangga kembali ke bawaan format itu.
                    bitWav = 24; bitrate = 192;
                    lajuEkspor = formatIdx == 7 ? 48000 : 0;
                    segarkan.run();
                }).show());
        bBit.setOnClickListener(v -> {
            int[] pilihan = pilihanBit();
            int kini = 0;
            for (int i = 0; i < pilihan.length; i++)
                if (pilihan[i] == bitWav) kini = i;
            bitWav = pilihan[(kini + 1) % pilihan.length];
            segarkan.run();
        });
        bBitrate.setOnClickListener(v -> {
            int[] pilihan = pilihanBitrate();
            int kini = 0;
            for (int i = 0; i < pilihan.length; i++)
                if (pilihan[i] == bitrate) kini = i;
            bitrate = pilihan[(kini + 1) % pilihan.length];
            segarkan.run();
        });
        bLaju.setOnClickListener(v -> {
            int[] pilihan = pilihanLaju();
            int kini = 0;
            for (int i = 0; i < pilihan.length; i++)
                if (pilihan[i] == lajuEkspor) kini = i;
            lajuEkspor = pilihan[(kini + 1) % pilihan.length];
            segarkan.run();
        });
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Ekspor Audio")
                .setView(bungkusGulir(isi))
                .create();
        Ui.tombol(this, isi, "Simpan", v -> {
            dialog.dismiss();
            simpanPilihanEkspor(cPrivasi.isChecked());
            ekspor(kolomNama.getText().toString(), cPrivasi.isChecked(),
                    namaManual[0]);
        });
        Ui.tombol(this, isi, "Batal", v -> dialog.dismiss());
        dialog.show();
    }
    String labelLaju() {
        if (formatIdx == 7) return "48000";
        if (lajuEkspor == 0) return "Ikuti Sumber";
        return String.valueOf(lajuEkspor);
    }

    ScrollView bungkusGulir(LinearLayout isi) {
        ScrollView s = new ScrollView(this);
        s.addView(isi);
        return s;
    }

    void ekspor(String nama, boolean hapusMetadata, boolean namaManual) {
        Ui.toast(this, "Memproses dan menyimpan audio...");
        final int fmt = formatIdx, bit = bitWav, br = bitrate, mutu = mutuEkspor;
        new Thread(() -> {
            try {
                Hasil h = proses(pcm, fs);
                float[] cur = h.pcm;
                int laju = h.fs;
                int lajuTujuan = lajuAktualEkspor();
                boolean lajuBerubah = lajuTujuan != laju;
                if (lajuBerubah) {
                    cur = MesinAudio.resampleBerkualitas(cur, laju, lajuTujuan);
                    laju = lajuTujuan;
                }
                // Resample sinc bisa overshoot di atas puncak proses;
                // penahan -1 dBTP sebelum enkoder agar PCM tidak jenuh.
                // Tanpa alat dan tanpa ganti laju: tidak disentuh.
                if (h.adaAlat || lajuBerubah)
                    cur = MesinAudio.penahanPuncak(cur, MesinAudio.LANGIT_AMAN);
                // Penulis format sendiri tidak menulis metadata pribadi,
                // jadi hasil selalu bersih; centang privasi tidak mengubah isi.
                File folder = folderHasil("Edit_Audio");
                String dasar;
                if (namaManual && !nama.trim().isEmpty()) {
                    dasar = namaAman(nama.trim().replaceAll(
                            "(?i)\\.(wav|mp3|aac|m4a|flac|aiff|opus|ogg|wma)$", ""));
                } else {
                    dasar = namaAman(judul.isEmpty() ? "Audio" : judul)
                            + " Mastering " + rincianEkspor();
                }
                String ext = FORMAT_EXT[fmt];
                File tujuan = berkasUnik(folder, dasar, "." + ext);
                int effKbps = Math.max(32, Math.min(320, br * mutu / 100));
                switch (fmt) {
                    case 1:
                        Files.write(tujuan.toPath(),
                                MesinBerkas.tulisWav(cur, laju, bit));
                        break;
                    case 4:
                        Files.write(tujuan.toPath(),
                                // Tingkat kompresi FLAC persis lama:
                                // Mutu Keluaran persen x 12 / 100.
                                MesinFlac.enkodeFlac(cur, laju, bit,
                                        mutu * 12 / 100));
                        break;
                    case 5:
                        Files.write(tujuan.toPath(),
                                MesinFlac.enkodeAiff(cur, laju, bit));
                        break;
                    case 0: {
                        // Enkoder MP3 sendiri MPEG-1 (32/44,1/48 kHz):
                        // laju pilihan lain disesuaikan ke yang terdekat.
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        byte[] mp3 = MesinMp3.enkode(cur, fsMp3(laju),
                                kbpsMp3(effKbps));
                        if (mp3.length == 0) throw new Exception("Hasil MP3 kosong");
                        Files.write(tujuan.toPath(), mp3);
                        break;
                    }
                    case 6: {
                        if (laju != fsMp3(laju))
                            cur = MesinAudio.penahanPuncak(
                                    MesinAudio.resampleBerkualitas(cur, laju, fsMp3(laju)),
                                    MesinAudio.LANGIT_AMAN);
                        byte[] mp3 = enkodeMp3Vbr(cur, fsMp3(laju), mutu);
                        if (mp3.length == 0) throw new Exception("Hasil MP3 kosong");
                        Files.write(tujuan.toPath(), mp3);
                        break;
                    }
                    case 2:
                        enkodeAacAdts(cur, laju, effKbps * 1000, tujuan);
                        break;
                    case 7:
                        DekoderAudio.encodeOpus(cur, 48000, effKbps * 1000, tujuan);
                        break;
                    default:
                        DekoderAudio.encodeM4a(cur, laju, effKbps * 1000, tujuan);
                        break;
                }
                if (!tujuan.exists() || tujuan.length() == 0)
                    throw new Exception("Berkas hasil kosong");
                final String pesan = "Audio berhasil diproses! Tersimpan di "
                        + "PlaProjects/Edit_Audio/" + tujuan.getName();
                runOnUiThread(() -> { Ui.toast(this, pesan); Ui.nadaSelesai(this); });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekspor gagal: " + e.getMessage()));
            }
        }).start();
    }

    /** Bitrate yang sanggup ditulis enkoder MP3 sendiri (MPEG-1). */
    static int kbpsMp3(int kbps) {
        int[] tangga = {32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
        int terbaik = 32;
        for (int t : tangga) if (t <= kbps) terbaik = t;
        return terbaik;
    }

    /** MP3 VBR mandiri: bitrate tiap potongan mengikuti energi + mutu
     *  (mutu 100 = -q:a 0 lama, mutu rendah = bitrate lebih hemat). */
    static byte[] enkodeMp3Vbr(float[] pcm, int fs, int mutu) throws Exception {
        int potongFrame = 1152 * 20;
        int frames = pcm.length / 2;
        java.io.ByteArrayOutputStream hasil = new java.io.ByteArrayOutputStream();
        int maksKbps = 96 + (int) (224 * Math.max(0, Math.min(100, mutu)) / 100.0);
        for (int mulai = 0; mulai < frames; mulai += potongFrame) {
            int ambil = Math.min(potongFrame, frames - mulai);
            float[] bagian = new float[ambil * 2];
            System.arraycopy(pcm, mulai * 2, bagian, 0, ambil * 2);
            double rms = MesinAudio.rms(bagian);
            double db = rms > 0 ? 20 * Math.log10(rms) : -60;
            double bagianMutu = Math.max(0, Math.min(1, (db + 50) / 45.0));
            int kbps = kbpsMp3((int) (96 + (maksKbps - 96) * bagianMutu));
            byte[] mp3 = MesinMp3.enkode(bagian, fs, kbps);
            hasil.write(mp3, 0, mp3.length);
        }
        return hasil.toByteArray();
    }

    /** AAC mentah (.aac) dengan kepala ADTS, encoder bawaan Android. */
    static void enkodeAacAdts(float[] pcm, int fs, int bitrate, File tujuan)
            throws Exception {
        android.media.MediaFormat format = android.media.MediaFormat
                .createAudioFormat(android.media.MediaFormat.MIMETYPE_AUDIO_AAC, fs, 2);
        format.setInteger(android.media.MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(android.media.MediaFormat.KEY_AAC_PROFILE,
                android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        android.media.MediaCodec codec = android.media.MediaCodec
                .createEncoderByType(android.media.MediaFormat.MIMETYPE_AUDIO_AAC);
        codec.configure(format, null, null,
                android.media.MediaCodec.CONFIGURE_FLAG_ENCODE);
        codec.start();
        int[] lajuTabel = {96000, 88200, 64000, 48000, 44100, 32000, 24000,
                22050, 16000, 12000, 11025, 8000};
        int idxLaju = 4;
        for (int i = 0; i < lajuTabel.length; i++)
            if (lajuTabel[i] == fs) idxLaju = i;
        android.media.MediaCodec.BufferInfo info =
                new android.media.MediaCodec.BufferInfo();
        int posisi = 0, totalFrame = pcm.length / 2;
        boolean selesaiMasuk = false, selesaiKeluar = false;
        try (OutputStream o = new FileOutputStream(tujuan)) {
            while (!selesaiKeluar) {
                if (!selesaiMasuk) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        java.nio.ByteBuffer buf = codec.getInputBuffer(idx);
                        buf.clear();
                        int maksFrame = buf.capacity() / 4;
                        int ambil = Math.min(maksFrame, totalFrame - posisi);
                        if (ambil <= 0) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    (long) totalFrame * 1000000 / fs,
                                    android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            selesaiMasuk = true;
                        } else {
                            for (int i = 0; i < ambil * 2; i++) {
                                short smp = (short) (Math.max(-1, Math.min(1,
                                        pcm[posisi * 2 + i])) * 32767);
                                buf.put((byte) (smp & 0xFF));
                                buf.put((byte) ((smp >> 8) & 0xFF));
                            }
                            codec.queueInputBuffer(idx, 0, ambil * 4,
                                    (long) posisi * 1000000 / fs, 0);
                            posisi += ambil;
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out >= 0) {
                    if ((info.flags
                            & android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        selesaiKeluar = true;
                    java.nio.ByteBuffer buf = codec.getOutputBuffer(out);
                    if (buf != null && info.size > 0 && (info.flags
                            & android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        byte[] paket = new byte[info.size];
                        buf.position(info.offset);
                        buf.limit(info.offset + info.size);
                        buf.get(paket);
                        o.write(kepalaAdts(idxLaju, paket.length + 7));
                        o.write(paket);
                    }
                    codec.releaseOutputBuffer(out, false);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception ignored) {}
            codec.release();
        }
    }
    static byte[] kepalaAdts(int idxLaju, int panjangTotal) {
        byte[] h = new byte[7];
        h[0] = (byte) 0xFF;
        h[1] = (byte) 0xF1; // MPEG-4, tanpa CRC
        h[2] = (byte) ((1 << 6) | (idxLaju << 2) | (2 >> 2)); // LC, laju, kanal
        h[3] = (byte) (((2 & 3) << 6) | (panjangTotal >> 11));
        h[4] = (byte) (panjangTotal >> 3);
        h[5] = (byte) (((panjangTotal & 7) << 5) | 0x1F);
        h[6] = (byte) 0xFC;
        return h;
    }

    // ================= Gabung Berkas Audio =================
    void mulaiGabung() {
        // Gabung berdiri dari berkas pilihan; tidak perlu berkas dimuat.
        pilihBerkas(REQ_GABUNG);
    }

    void gabungBanyak(java.util.List<Uri> daftar, boolean crossfade) {
        Ui.toast(this, "Menggabungkan " + daftar.size() + " berkas...");
        new Thread(() -> {
            try {
                java.util.List<float[]> potongan = new java.util.ArrayList<>();
                String judulPertama = "";
                for (Uri uri : daftar) {
                    String nama = namaDariUri(uri);
                    File salin = salinUri(uri, nama);
                    DekoderAudio.Hasil h = DekoderAudio.dekode(salin);
                    float[] cur = h.fs == 44100 ? h.pcm
                            : MesinAudio.resampleBerkualitas(h.pcm, h.fs, 44100);
                    potongan.add(cur);
                    if (judulPertama.isEmpty()) {
                        String n = nama.replaceFirst("\\.[^.]+$", "");
                        judulPertama = n.isEmpty() ? "Audio" : n;
                    }
                }
                float[] gabung = potongan.get(0);
                for (int i = 1; i < potongan.size(); i++)
                    gabung = crossfade ? crossfade(gabung, potongan.get(i), 44100)
                            : gabungJeda(gabung, potongan.get(i), 44100);
                gabung = MesinAudio.penahanPuncak(gabung, MesinAudio.LANGIT_AMAN);
                byte[] mp3 = MesinMp3.enkode(gabung, 44100, 192);
                if (mp3.length == 0) throw new Exception("Hasil gabungan kosong");
                File folder = folderHasil("Gabung_Audio");
                String dasar = "Gabungan " + namaAman(judulPertama);
                File tujuan = berkasUnik(folder, dasar, ".mp3");
                Files.write(tujuan.toPath(), mp3);
                final String pesan = "Berhasil digabung: PlaProjects/Gabung_Audio/"
                        + tujuan.getName();
                // Gabung tanpa bunyi selesai (persis lama).
                runOnUiThread(() -> Ui.toast(this, pesan));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gabung gagal: " + e.getMessage()));
            }
        }).start();
    }
    static float[] gabungJeda(float[] a, float[] b, int fs) {
        int jeda = fs * 2 * 2;
        float[] out = new float[a.length + jeda + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length + jeda, b.length);
        return out;
    }
    static float[] crossfade(float[] a, float[] b, int fs) {
        int tumpang = Math.min(fs * 2 * 2, Math.min(a.length, b.length));
        tumpang -= tumpang % 2;
        float[] out = new float[a.length + b.length - tumpang];
        System.arraycopy(a, 0, out, 0, a.length - tumpang);
        for (int i = 0; i < tumpang; i++) {
            double t = (double) (i / 2) / Math.max(1, tumpang / 2);
            out[a.length - tumpang + i] = (float) (a[a.length - tumpang + i] * (1 - t)
                    + b[i] * t);
        }
        System.arraycopy(b, tumpang, out, a.length, b.length - tumpang);
        return out;
    }

    // ================= Penanda Titik Waktu =================
    void muatPenanda() {
        penanda.clear();
        if (kunciBerkas.isEmpty()) return;
        String simpan = Ui.prefs(this).getString("penanda_" + kunciBerkas, "");
        if (simpan == null || simpan.isEmpty()) return;
        for (String bagian : simpan.split(",")) {
            try { penanda.add(Double.parseDouble(bagian.trim())); }
            catch (Exception ignored) {}
        }
        java.util.Collections.sort(penanda);
    }
    void simpanPenandaTersimpan() {
        if (kunciBerkas.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (double t : penanda) {
            if (sb.length() > 0) sb.append(",");
            sb.append(t);
        }
        Ui.prefs(this).edit().putString("penanda_" + kunciBerkas, sb.toString()).apply();
    }
    static String formatMenitDetik(double detik) {
        long s = Math.max(0, Math.round(detik));
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }
    void dialogPenanda() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        double posisi = posisiDetik();
        String[] pilihan = {
                "Tandai posisi pratinjau sekarang (" + formatMenitDetik(posisi) + ")",
                "Lihat semua penanda (" + penanda.size() + ")",
                "Simpan penanda ke berkas teks",
                "Hapus semua penanda"};
        new AlertDialog.Builder(this)
                .setTitle("Penanda Titik Waktu — " + namaBerkas)
                .setItems(pilihan, (d, w) -> {
                    if (w == 0) {
                        penanda.add(posisi);
                        java.util.Collections.sort(penanda);
                        simpanPenandaTersimpan();
                        Ui.toast(this, "Penanda ditambahkan di "
                                + formatMenitDetik(penanda.get(penanda.size() - 1))
                                + ". Total " + penanda.size() + ".");
                    } else if (w == 1) {
                        String isi;
                        if (penanda.isEmpty()) {
                            isi = "Belum ada penanda. Putar pratinjau lalu "
                                    + "tandai posisinya.";
                        } else {
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < penanda.size(); i++)
                                sb.append(i + 1).append(". ")
                                        .append(formatMenitDetik(penanda.get(i)))
                                        .append("\n");
                            isi = sb.toString().trim();
                        }
                        new AlertDialog.Builder(this)
                                .setTitle("Penanda Waktu").setMessage(isi)
                                .setPositiveButton("Tutup", null).show();
                    } else if (w == 2) {
                        simpanPenandaTeks();
                    } else {
                        penanda.clear();
                        simpanPenandaTersimpan();
                        Ui.toast(this, "Semua penanda dihapus.");
                    }
                }).show();
    }
    void simpanPenandaTeks() {
        try {
            File unduhan = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            if (!unduhan.exists()) unduhan.mkdirs();
            String dasar = "penanda_" + namaAman(judul.isEmpty() ? "Audio" : judul);
            File tujuan = berkasUnik(unduhan, dasar, ".txt");
            StringBuilder sb = new StringBuilder("Penanda waktu untuk ")
                    .append(namaBerkas).append("\n");
            for (double t : penanda) sb.append(formatMenitDetik(t)).append("\n");
            Files.write(tujuan.toPath(),
                    sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Ui.toast(this, "Penanda disimpan: " + tujuan.getAbsolutePath());
        } catch (Exception e) {
            Ui.toast(this, "Simpan penanda gagal: " + e.getMessage());
        }
    }

    // ================= Jadikan Nada Dering =================
    void jadikanNadaDering() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        Ui.toast(this, "Membuat nada dering...");
        new Thread(() -> {
            try {
                Hasil h = proses(pcm, fs);
                float[] siap = h.fs == 44100 ? h.pcm
                        : MesinAudio.resampleBerkualitas(h.pcm, h.fs, 44100);
                if (h.adaAlat || h.fs != 44100)
                    siap = MesinAudio.penahanPuncak(siap, MesinAudio.LANGIT_AMAN);
                int mutu = Math.max(10, Math.min(100, mutuEkspor));
                byte[] mp3 = MesinMp3.enkode(siap, 44100, kbpsMp3(192 * mutu / 100));
                if (mp3.length == 0) throw new Exception("Hasil nada dering kosong");
                File folder = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_RINGTONES);
                if (!folder.exists() && !folder.mkdirs())
                    throw new Exception("Folder Ringtones tidak bisa dibuat");
                String dasar = namaAman(judul.isEmpty() ? "Audio" : judul)
                        + " Mastering 192 kbps";
                File tujuan = berkasUnik(folder, dasar, ".mp3");
                Files.write(tujuan.toPath(), mp3);
                runOnUiThread(() -> pasangNadaDering(tujuan));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Nada dering gagal: " + e.getMessage()));
            }
        }).start();
    }

    void pasangNadaDering(File berkas) {
        if (!Settings.System.canWrite(this)) {
            Ui.toast(this, "Nada dering dibuat di folder Ringtones. Untuk "
                    + "memasang, izinkan ubah pengaturan sistem.");
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception ignored) {}
            return;
        }
        try {
            ContentValues nilai = new ContentValues();
            nilai.put(MediaStore.Audio.Media.DATA, berkas.getAbsolutePath());
            nilai.put(MediaStore.Audio.Media.TITLE,
                    berkas.getName().replace(".mp3", ""));
            nilai.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg");
            nilai.put(MediaStore.Audio.Media.IS_RINGTONE, true);
            nilai.put(MediaStore.Audio.Media.IS_NOTIFICATION, false);
            nilai.put(MediaStore.Audio.Media.IS_ALARM, false);
            nilai.put(MediaStore.Audio.Media.IS_MUSIC, false);
            Uri uri = getContentResolver().insert(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, nilai);
            if (uri == null) throw new Exception("MediaStore menolak berkas");
            RingtoneManager.setActualDefaultRingtoneUri(this,
                    RingtoneManager.TYPE_RINGTONE, uri);
            Ui.toast(this, "Nada dering dibuat dan DIPASANG sebagai nada "
                    + "dering utama.");
            Ui.nadaSelesai(this);
        } catch (Exception e) {
            Ui.toast(this, "Berkas tersimpan di Ringtones/" + berkas.getName()
                    + ", tapi memasang nada dering gagal: " + e.getMessage());
        }
    }

    // ================= Crossover 4-Way =================
    void simpanCrossover() {
        SharedPreferences.Editor e = Ui.prefs(this).edit();
        e.putBoolean("xo_aktif", xoAktif);
        for (int i = 0; i < 4; i++) {
            e.putFloat("xo_f" + i, (float) xoF[i]);
            e.putFloat("xo_v" + i, (float) xoV[i]);
        }
        e.apply();
    }

    void dialogCrossover() {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 24, 24, 24);
        Switch saklar = new Switch(this);
        saklar.setText("Aktifkan Crossover 4-Way");
        saklar.setChecked(xoAktif);
        saklar.setContentDescription("Saklar Crossover 4-Way");
        saklar.setOnCheckedChangeListener((v, on) -> {
            xoAktif = on;
            simpanCrossover();
            tandaiKotor();
            Ui.toast(this, on ? "Crossover 4-Way AKTIF" : "Crossover 4-Way MATI");
        });
        isi.addView(saklar);
        EditText[] kolomF = new EditText[4];
        EditText[] kolomV = new EditText[4];
        TextView[] bacaanHz = new TextView[4];
        Button bSegarkan = Ui.tombol(this, isi, "Segarkan", v -> {
            for (int i = 0; i < 4; i++) {
                xoF[i] = 0;
                xoV[i] = 0;
                kolomF[i].setText("0");
                kolomV[i].setText("0");
                bacaanHz[i].setText(bacaanHz(i));
            }
            // Segarkan MENYALAKAN induk (persis lama).
            xoAktif = true;
            saklar.setChecked(true);
            simpanCrossover();
            tandaiKotor();
            Ui.toast(this, "Crossover kembali 0 persen");
        });
        bSegarkan.setContentDescription("Segarkan Crossover, semua frekuensi "
                + "dan volume kembali 0 persen");
        for (int i = 0; i < 4; i++) {
            final int way = i;
            Ui.judul(this, isi, WAY[i]);
            kolomF[i] = Ui.kolom(this, isi, "Frekuensi " + WAY[i], fmt(xoF[i]),
                    "persen 0 sampai 100, 0 titik terendah way ini", v -> {
                        xoF[way] = jepit(v, 0, 100);
                        bacaanHz[way].setText(bacaanHz(way));
                        nyalakanCrossover(saklar);
                        simpanCrossover();
                        tandaiKotor();
                    });
            bacaanHz[i] = Ui.teks(this, isi, bacaanHz(i));
            kolomV[i] = Ui.kolom(this, isi, "Volume " + WAY[i], fmt(xoV[i]),
                    "persen 0 sampai 200, 0 datar tidak berubah", v -> {
                        xoV[way] = jepit(v, 0, 200);
                        nyalakanCrossover(saklar);
                        simpanCrossover();
                        tandaiKotor();
                    });
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Crossover 4-Way")
                .setView(bungkusGulir(isi))
                .create();
        Ui.tombol(this, isi, "Selesai", v -> dialog.dismiss());
        dialog.show();
    }

    void nyalakanCrossover(Switch saklar) {
        if (!xoAktif) {
            xoAktif = true;
            saklar.setChecked(true);
            Ui.toast(this, "Crossover 4-Way AKTIF");
        }
    }
    String bacaanHz(int way) {
        // Titik Hz lurus dari persen, 4W 1000-16000 (persis lama editor).
        return "Frekuensi " + WAY[way] + " " + fmt(xoF[way]) + "%, "
                + Math.round(MesinAudio.xoHzEditor(way, xoF[way])) + " Hz";
    }
}
