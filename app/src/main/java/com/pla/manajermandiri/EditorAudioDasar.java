package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.ViewGroup;
import com.pla.manajermandiri.mesin.MesinAudio;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Bagian dasar editor audio: field/keadaan alat, nilai awal kolom,
 * kerangka tampilan dan kontrol bersama (centang/kolom/tombol pilihan).
 * Nilai awal dan label bersama di berkas ini. Kelas induk EditorAudioActivity. */
abstract class EditorAudioDasar extends Activity {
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

    int ruanganIdx = 0;

                 // 0 = Tanpa Ruangan
    int targetFsIdx = 2;

                // 44100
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

    // Rentang koreksi Bos 18 Des 2026, sama persis equalizer global.
    static final String[] WAY = {
            "1W Subwoofer 20–75 Hz", "2W Bass 80–250 Hz",
            "3W Menengah 300–4500 Hz", "4W Tinggi 5000–20000 Hz"};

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

    int bitWav = 24;

                    // 8/16/24/32 PCM, -32 float32, -64 float64
    int bitrate = 192;

    int lajuEkspor = 0;

                 // 0 = Ikuti Sumber, seperti lama
    int mutuEkspor = 100;

               // Mutu Keluaran persen, bawaan 100

    static final int REQ_UTAMA = 10;

    static final int REQ_GABUNG = 11;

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
}
