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
    String hasilLoudness = "";
    final List<Double> penanda = new ArrayList<>();

    static final String[] NAMA_TAB = {
            "Potong", "Nada & Kecepatan", "EQ & Master", "Stereo", "Loudness",
            "Dinamika", "Resample", "Stereo Pro", "Vokal Pro", "Efek Spesial",
            "Echo & Reverb", "Fade & Noise", "🌐 3D/Spatial"};
    static final String[] RUANGAN = {
            "Tanpa Ruangan", "Studio Kecil", "Ruang Sedang", "Aula Besar", "Katedral"};
    static final int[] TARGET_FS = {22050, 32000, 44100, 48000, 88200, 96000};
    static final String[] WAY = {
            "1W Subwoofer 20-120 Hz", "2W Bass 60-250 Hz",
            "3W Menengah 300-950 Hz", "4W Tinggi 1000-20000 Hz"};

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
    int formatIdx = 0;                  // 0 MP3, 1 WAV, 2 FLAC, 3 AIFF, 4 M4A, 5 Opus
    int bitWav = 24;                    // 8/16/24/32 PCM, -32 float32, -64 float64
    int bitrate = 192;
    int lajuEkspor = 0;                 // 0 = Ikuti Sumber, seperti lama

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
        gambar();
        String path = getIntent() != null ? getIntent().getStringExtra("path") : null;
        if (path != null && !path.isEmpty()) muatBerkas(new File(path));
    }

    void nilaiBawaan() {
        Object[][] d = {
                {"potong_mulai", 0.0}, {"potong_selesai", 0.0},
                {"kecepatan", 1.0}, {"nada", 0.0},
                {"volume", 100.0}, {"mastering", 0.0}, {"limiter", 0.0},
                {"panning", 0.0}, {"lebar", 0.0},
                {"threshold", -30.0}, {"ratio", 5.5}, {"attack", 100.0},
                {"release", 500.0}, {"intensitas_gate", 50.0},
                {"enhancer", 50.0}, {"mid", 100.0}, {"side", 100.0},
                {"autotune", 0.0},
                {"delay", 1000.0}, {"feedback", 0.0},
                {"ukuran_ruangan", 50.0}, {"kelembutan_gema", 50.0},
                {"fade_in", 0.0}, {"fade_out", 0.0},
                {"rotasi", 0.12}, {"intensitas_3d", 50.0},
        };
        for (Object[] e : d) stateNilai.put((String) e[0], (Double) e[1]);
        for (int i = 0; i < 16; i++) stateNilai.put("eq" + i, 0.0);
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
                Hasil h = proses(sumberPratinjau(), fs);
                terapkanHasilBaru(h);
                kotor = false;
            } catch (Exception ignored) {}
        }).start();
    };

    // ================= tampilan =================
    void gambar() {
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Editor Audio");
        teksNama = Ui.teks(this, isi,
                namaBerkas.isEmpty() ? "Belum ada berkas audio" : namaBerkas);
        teksInfo = Ui.teks(this, isi, infoBerkas());
        if (pcm == null && !memuat) {
            Ui.tombol(this, isi, "Pilih berkas audio", v -> pilihBerkas(REQ_UTAMA));
        }
        tombolPutar = Ui.tombol(this, isi, (memutar && !jeda) ? "Jeda" : "Putar",
                v -> putarAtauJeda());
        centang(isi, "contoh60",
                "Putar contoh 60 detik pertama saja (lebih cepat). "
                        + "Tidak dicentang: putar seluruh berkas.");
        if (tabTerbuka < 0) {
            Ui.tombol(this, isi, "Gabung Berkas Audio", v -> mulaiGabung());
            Ui.tombol(this, isi, "Penanda Titik Waktu", v -> dialogPenanda());
            Ui.tombol(this, isi, "Jadikan Nada Dering", v -> jadikanNadaDering());
            Ui.tombol(this, isi, "Crossover 4-Way", v -> dialogCrossover());
            for (int i = 0; i < NAMA_TAB.length; i++) {
                final int idx = i;
                Ui.tombol(this, isi, NAMA_TAB[i], v -> { tabTerbuka = idx; gambar(); });
            }
        } else {
            Ui.tombol(this, isi, "Kembali", v -> { tabTerbuka = -1; gambar(); });
            Ui.judul(this, isi, NAMA_TAB[tabTerbuka]);
            gambarTab(isi, tabTerbuka);
        }
        Ui.tombol(this, isi, "Proses & Simpan Audio", v -> dialogEkspor());
        setContentView(Ui.layar(this, isi));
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
            v.setContentDescription(label + (on ? ", tercentang" : ", tidak tercentang"));
            stateCentang.put(kunci, on);
            tandaiKotor();
        });
        cb.setChecked(c(kunci));
        return cb;
    }

    EditText kolom(LinearLayout isi, String kunci, String label, String satuan) {
        return Ui.kolom(this, isi, label, fmt(n(kunci)), satuan, v -> {
            stateNilai.put(kunci, v);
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
            case 0: // Potong
                centang(isi, "tab_potong", "Aktifkan Tab Potong");
                kolom(isi, "potong_mulai", "Waktu Mulai", "detik");
                kolom(isi, "potong_selesai", "Waktu Selesai", "detik, 0 sampai habis");
                break;
            case 1: // Nada & Kecepatan
                centang(isi, "tab_nada", "Aktifkan Nada dan Kecepatan");
                centang(isi, "penstabil", "Penstabil Keras Suara setelah Nada Diubah");
                kolom(isi, "kecepatan", "Kecepatan", "x (0.50-1.50)");
                kolom(isi, "nada", "Nada", "semitone (-5 sampai 5)");
                break;
            case 2: // EQ & Master
                centang(isi, "tab_eq", "Aktifkan Tab EQ & Master");
                centang(isi, "volume_on", "Aktifkan Volume");
                kolom(isi, "volume", "Volume", "persen");
                centang(isi, "eq_on", "Aktifkan Equalizer 16 Pita");
                for (int i = 0; i < 16; i++)
                    kolom(isi, "eq" + i, "EQ " + labelFrek(eqFrek(i)), "dB");
                centang(isi, "mastering_on", "Aktifkan Mastering");
                kolom(isi, "mastering", "Mastering", "persen");
                centang(isi, "limiter_on", "Aktifkan Limiter");
                kolom(isi, "limiter", "Limiter", "persen");
                centang(isi, "limiter_pengaman",
                        "Limiter Pengaman Otomatis (hanya bekerja bila dicentang, "
                                + "saat ada dorongan gain tanpa limiter)");
                tombolPilihan(isi, "Ruangan Mastering: " + RUANGAN[ruanganIdx], b -> {
                    ruanganIdx = (ruanganIdx + 1) % RUANGAN.length;
                    perbaruiLabel(b, "Ruangan Mastering: " + RUANGAN[ruanganIdx]);
                    tandaiKotor();
                });
                break;
            case 3: // Stereo
                centang(isi, "tab_stereo", "Aktifkan Tab Stereo");
                centang(isi, "panning_on", "Aktifkan Panning");
                kolom(isi, "panning", "Panning (Kiri/Kanan)", "-100 kiri sampai 100 kanan");
                centang(isi, "lebar_on", "Aktifkan Pelebaran Stereo");
                kolom(isi, "lebar", "Stereo Width (Pelebaran)", "persen");
                centang(isi, "tukar_kanal", "Tukar Kanal Kiri-Kanan (alat baru)");
                break;
            case 4: // Loudness
                centang(isi, "tab_loudness", "Aktifkan Tab Loudness");
                centang(isi, "loud_norm",
                        "Normalisasi Loudness -14 LUFS (standar Spotify/YouTube)");
                centang(isi, "loud_peak",
                        "Peak Normalize -1 dBTP (volume maksimal tanpa pecah)");
                centang(isi, "loud_agc", "AGC (Auto Gain Control — ratakan volume)");
                Ui.tombol(this, isi, "Ukur Loudness", v -> ukurLoudness(isi));
                if (!hasilLoudness.isEmpty()) Ui.teks(this, isi, hasilLoudness);
                break;
            case 5: // Dinamika
                centang(isi, "tab_dinamika", "Aktifkan Tab Dinamika");
                centang(isi, "kompresor_on", "Compressor (kontrol dinamika)");
                kolom(isi, "threshold", "Threshold", "dB");
                kolom(isi, "ratio", "Ratio", "banding 1");
                kolom(isi, "attack", "Attack", "ms");
                kolom(isi, "release", "Release", "ms");
                centang(isi, "multiband_on", "Multiband Compressor (3-band)");
                centang(isi, "gate_on", "Noise Gate (Gerbang Kebisingan — alat baru)");
                kolom(isi, "intensitas_gate", "Intensitas", "persen");
                break;
            case 6: // Resample
                centang(isi, "tab_resample", "Aktifkan Tab Resample");
                centang(isi, "sox_on", "Gunakan SoX High Quality Resampler");
                tombolPilihan(isi, "Target Sample Rate: " + TARGET_FS[targetFsIdx], b -> {
                    targetFsIdx = (targetFsIdx + 1) % TARGET_FS.length;
                    perbaruiLabel(b, "Target Sample Rate: " + TARGET_FS[targetFsIdx]);
                    tandaiKotor();
                });
                break;
            case 7: // Stereo Pro
                centang(isi, "tab_stereopro", "Aktifkan Tab Stereo Pro");
                centang(isi, "enhancer_on", "Stereo Enhancer (pertegas stereo)");
                kolom(isi, "enhancer", "Intensitas Enhancer", "persen");
                centang(isi, "widener_on", "Stereo Widener (Mid/Side)");
                kolom(isi, "mid", "Mid Level", "persen");
                kolom(isi, "side", "Side Level", "persen");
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
                kolom(isi, "autotune", "Auto-Tune Ringan", "persen");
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
                kolom(isi, "delay", "Delay (Jeda)", "ms");
                kolom(isi, "feedback", "Feedback (Ulangan)", "persen");
                centang(isi, "gema_on",
                        "Aktifkan Gema / Reverb (tombol Gema sendiri, terpisah dari Eko)");
                kolom(isi, "ukuran_ruangan", "Ukuran Ruangan", "persen");
                kolom(isi, "kelembutan_gema", "Kelembutan Gema", "persen");
                break;
            case 11: // Fade & Noise
                centang(isi, "tab_fade", "Aktifkan Tab Fade dan Noise");
                centang(isi, "fade_on", "Aktifkan Fade Masuk dan Fade Keluar");
                kolom(isi, "fade_in", "Fade In", "detik");
                kolom(isi, "fade_out", "Fade Out", "detik");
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
                kolom(isi, "rotasi", "Kecepatan Rotasi", "Hz");
                kolom(isi, "intensitas_3d", "Intensitas Gerakan", "persen");
                tombolPilihan(isi, "Arah: " + (arahUpDown ? "Up-Down" : "Left-Right"), b -> {
                    arahUpDown = !arahUpDown;
                    perbaruiLabel(b, "Arah: " + (arahUpDown ? "Up-Down" : "Left-Right"));
                    tandaiKotor();
                });
                break;
        }
    }

    /** 16 pita EQ dari 31 Hz sampai 12 kHz, jarak logaritmik. */
    static double eqFrek(int i) {
        return 31.0 * Math.pow(12000.0 / 31.0, i / 15.0);
    }
    static String labelFrek(double f) {
        if (f >= 1000) {
            double k = f / 1000.0;
            return (k == Math.rint(k) ? String.valueOf((long) k) : fmt(k)) + " kHz";
        }
        return Math.round(f) + " Hz";
    }

    void ukurLoudness(LinearLayout isi) {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        Ui.toast(this, "Mengukur loudness...");
        new Thread(() -> {
            try {
                Hasil h = proses(sumberPratinjau(), fs);
                double loud = MesinAudio.loudnessDb(h.pcm);
                double puncak = MesinAudio.puncak(h.pcm);
                double puncakDb = puncak > 0 ? 20 * Math.log10(puncak) : -70;
                hasilLoudness = "Hasil ukur loudness: "
                        + String.format(Locale.US, "%.1f", loud)
                        + " LUFS (perkiraan), puncak "
                        + String.format(Locale.US, "%.1f", puncakDb) + " dB.";
                runOnUiThread(() -> { gambar(); Ui.toast(this, hasilLoudness); });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ukur loudness gagal: " + e.getMessage()));
            }
        }).start();
    }

    // ================= proses semua alat aktif =================
    static final class Hasil { float[] pcm; int fs; }

    float[] sumberPratinjau() {
        if (pcm == null) return new float[0];
        return c("contoh60") ? MesinAudio.potong(pcm, fs, 0, 60) : pcm;
    }

    Hasil proses(float[] sumber, int fsAwal) {
        float[] cur = sumber;
        int f = fsAwal;

        // Potong: centang tab adalah alatnya sendiri.
        if (c("tab_potong")) {
            cur = MesinAudio.potong(cur, f, Math.max(0, n("potong_mulai")),
                    n("potong_selesai"));
            if (cur.length == 0) cur = new float[2];
        }
        // Fade & Noise: pembersihan lebih dulu (fade diterapkan di akhir).
        if (aktif("tab_fade", "declick_on")) cur = deClick(cur);
        if (aktif("tab_fade", "dengung_on")) cur = kurangiDengung(cur, f);
        if (aktif("tab_fade", "desis_on")) cur = MesinAudio.kurangiDesis(cur, f);
        if (aktif("tab_fade", "highpass_on")) cur = MesinAudio.highPass(cur, f);
        if (aktif("tab_fade", "watermark_on"))
            cur = MesinAudio.equalizer(cur, f, new double[]{0, 0, 0, -3, -15});
        if (aktif("tab_fade", "hening_on")) cur = MesinAudio.hapusHening(cur, f);

        // Dinamika
        if (aktif("tab_dinamika", "kompresor_on"))
            cur = kompresorSendiri(cur, f, n("threshold"),
                    Math.max(1, n("ratio")), Math.max(0.1, n("attack")),
                    Math.max(1, n("release")));
        if (aktif("tab_dinamika", "multiband_on")) cur = multiband(cur, f);
        if (aktif("tab_dinamika", "gate_on"))
            cur = MesinAudio.gerbangNoise(cur, f, jepit(n("intensitas_gate"), 0, 100));

        // Nada & Kecepatan: centang tab adalah alatnya; penstabil ikut tab.
        if (c("tab_nada")) {
            double kerasSebelum = MesinAudio.loudnessDb(cur);
            double kecepatan = jepit(n("kecepatan"), 0.50, 1.50);
            if (kecepatan != 1.0) cur = MesinAudio.tempo(cur, f, kecepatan * 100);
            double nada = jepit(n("nada"), -5, 5);
            if (nada != 0) cur = MesinAudio.pitch(cur, f, nada);
            if (c("penstabil")) cur = MesinAudio.normalisasi(cur, kerasSebelum);
        }

        // Vokal Pro
        if (aktif("tab_vokal", "doubler_on")) cur = doubler(cur, f);
        if (aktif("tab_vokal", "whisper_on")) cur = whisper(cur, f);
        if (aktif("tab_vokal", "breath_on"))
            cur = MesinAudio.gerbangNoise(MesinAudio.deEsser(cur, f), f, 25);
        if (aktif("tab_vokal", "deesser_on")) cur = MesinAudio.deEsser(cur, f);
        if (aktif("tab_vokal", "chorus_on")) cur = MesinAudio.chorus(cur, f);
        if (aktif("tab_vokal", "karaoke_on")) cur = MesinAudio.karaoke(cur);
        if (aktif("tab_vokal", "autotune_on") && n("autotune") > 0)
            cur = autoTune(cur, f, jepit(n("autotune"), 0, 100));

        // Efek Spesial
        if (aktif("tab_spesial", "robot_on")) cur = MesinAudio.robot(cur, f, 50);
        if (aktif("tab_spesial", "chipmunk_on")) cur = MesinAudio.pitch(cur, f, 7);
        if (aktif("tab_spesial", "deep_on")) cur = MesinAudio.pitch(cur, f, -7);
        if (aktif("tab_spesial", "telepon_on")) cur = MesinAudio.bandpass(cur, f, 300, 3400);
        if (aktif("tab_spesial", "radio_on"))
            cur = MesinAudio.kompresor(MesinAudio.bandpass(cur, f, 100, 8000), f, -24, 4);
        if (aktif("tab_spesial", "delapan_d_on")) cur = MesinAudio.delapanD(cur, f, 0.12);
        if (aktif("tab_spesial", "tape_on")) cur = tapeStop(cur, f);
        if (aktif("tab_spesial", "vinyl_on")) cur = vinyl(cur, f);

        // EQ & Master
        boolean doronganGain = false;
        if (aktif("tab_eq", "volume_on")) {
            double persen = Math.max(0, n("volume"));
            double db = persen <= 0 ? -60 : 20 * Math.log10(persen / 100.0);
            if (db > 0) doronganGain = true;
            cur = MesinAudio.volume(cur, db);
        }
        if (aktif("tab_eq", "eq_on")) {
            double[] db5 = petakanEq16();
            for (double d : db5) if (d > 0) doronganGain = true;
            cur = MesinAudio.equalizer(cur, f, db5);
        }
        if (aktif("tab_eq", "mastering_on")) {
            doronganGain = true;
            double kuat = jepit(n("mastering"), 0, 100) / 100.0;
            float[] basah = MesinAudio.mastering(cur, -14, -1);
            cur = campur(cur, basah, kuat);
        }
        // Ruangan mastering: pilihan selain "Tanpa Ruangan" adalah alatnya.
        if (c("tab_eq") && ruanganIdx > 0) {
            int[] tunda = {0, 80, 150, 280, 450};
            double[] umpan = {0, 0.25, 0.35, 0.45, 0.55};
            double[] campuran = {0, 0.18, 0.28, 0.40, 0.50};
            cur = MesinAudio.gema(cur, f, tunda[ruanganIdx],
                    umpan[ruanganIdx], campuran[ruanganIdx]);
        }
        boolean limiterNyala = aktif("tab_eq", "limiter_on");
        if (limiterNyala) {
            double langit = -12.0 * jepit(n("limiter"), 0, 100) / 100.0;
            cur = MesinAudio.limiter(cur, langit);
        }

        // Stereo
        if (aktif("tab_stereo", "panning_on"))
            cur = MesinAudio.panning(cur, jepit(n("panning"), -100, 100));
        if (aktif("tab_stereo", "lebar_on"))
            cur = MesinAudio.pelebaranStereo(cur, n("lebar"));
        if (aktif("tab_stereo", "tukar_kanal")) cur = MesinAudio.tukarKanal(cur);

        // Stereo Pro
        if (aktif("tab_stereopro", "enhancer_on"))
            cur = MesinAudio.pelebaranStereo(cur, jepit(n("enhancer"), 0, 100));
        if (aktif("tab_stereopro", "widener_on"))
            cur = midSide(cur, n("mid") / 100.0, n("side") / 100.0);

        // Loudness
        if (aktif("tab_loudness", "loud_norm")) cur = MesinAudio.normalisasi(cur, -14);
        if (aktif("tab_loudness", "loud_peak")) cur = peakNormalize(cur, -1);
        if (aktif("tab_loudness", "loud_agc"))
            cur = MesinAudio.normalisasi(MesinAudio.kompresor(cur, f, -24, 3), -16);

        // Echo & Reverb: Eko dan Gema tombolnya sendiri-sendiri.
        if (aktif("tab_eko", "eko_on"))
            cur = MesinAudio.eko(cur, f, (int) Math.max(1, n("delay")),
                    jepit(n("feedback"), 0, 90));
        if (aktif("tab_eko", "gema_on")) {
            double ukuran = jepit(n("ukuran_ruangan"), 0, 100);
            double lembut = jepit(n("kelembutan_gema"), 0, 100);
            cur = MesinAudio.gema(cur, f, (int) (60 + ukuran * 3),
                    0.2 + ukuran / 100.0 * 0.5, lembut / 100.0 * 0.6);
        }

        // 3D/Spatial: centang tab adalah alatnya sendiri.
        if (c("tab_3d")) {
            double hz = Math.max(0.01, n("rotasi"));
            float[] basah = arahUpDown ? naikTurun(cur, f, hz)
                    : MesinAudio.delapanD(cur, f, hz);
            cur = campur(cur, basah, jepit(n("intensitas_3d"), 0, 100) / 100.0);
        }

        // Crossover 4-Way dari deretan alat (saklar tersimpan di prefs).
        if (xoAktif) {
            for (double v : xoV) if (v > 0) doronganGain = true;
            cur = MesinAudio.crossover(cur, f, xoF.clone(), xoV.clone());
        }

        // Limiter pengaman otomatis: hanya bila dicentang, ada dorongan
        // gain, dan limiter biasa tidak menyala.
        if (aktif("tab_eq", "limiter_pengaman") && doronganGain && !limiterNyala)
            cur = MesinAudio.limiter(cur, -1);

        // Fade di akhir rantai.
        if (aktif("tab_fade", "fade_on"))
            cur = MesinAudio.fade(cur, f, Math.max(0, n("fade_in")),
                    Math.max(0, n("fade_out")));

        // Resample: centang tab DAN centang alat; laju hasil berubah.
        if (aktif("tab_resample", "sox_on")) {
            int target = TARGET_FS[targetFsIdx];
            if (target != f) {
                cur = MesinAudio.resample(cur, f, target);
                f = target;
            }
        }
        Hasil h = new Hasil();
        h.pcm = cur;
        h.fs = f;
        return h;
    }

    /** 16 pita kolom dipetakan berbobot log ke 5 pita mesin. */
    double[] petakanEq16() {
        double[] db5 = new double[5];
        for (int p = 0; p < 5; p++) {
            double jumlah = 0, bobot = 0;
            for (int i = 0; i < 16; i++) {
                double jarak = Math.abs(Math.log(eqFrek(i) / MesinAudio.EQ_FREK[p])
                        / Math.log(2));
                double w = Math.max(0, 1 - jarak);
                jumlah += n("eq" + i) * w;
                bobot += w;
            }
            db5[p] = bobot > 0 ? jumlah / bobot : 0;
        }
        return db5;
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

    /** Multiband 3-band: pisah rendah/tengah/tinggi satu-kutub, kompres, gabung. */
    static float[] multiband(float[] in, int fs) {
        float[] rendah = tapisRendah(in, fs, 250);
        float[] sampai1000 = tapisRendah(in, fs, 1000);
        float[] tengah = new float[in.length];
        float[] tinggi = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            tengah[i] = sampai1000[i] - rendah[i];
            tinggi[i] = in[i] - sampai1000[i];
        }
        rendah = MesinAudio.kompresor(rendah, fs, -24, 3);
        tengah = MesinAudio.kompresor(tengah, fs, -24, 3);
        tinggi = MesinAudio.kompresor(tinggi, fs, -24, 3);
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++)
            out[i] = rendah[i] + tengah[i] + tinggi[i];
        return out;
    }
    static float[] tapisRendah(float[] in, int fs, double frek) {
        double a = 1 - Math.exp(-2 * Math.PI * frek / fs);
        float[] out = new float[in.length];
        double yl = 0, yr = 0;
        for (int i = 0; i + 1 < in.length; i += 2) {
            yl += a * (in[i] - yl);
            yr += a * (in[i + 1] - yr);
            out[i] = (float) yl;
            out[i + 1] = (float) yr;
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
        // Redam wilayah dengung listrik rendah + gerbang desis lembut.
        float[] cur = MesinAudio.equalizer(in, fs, new double[]{-12, -4, 0, 0, -4});
        return MesinAudio.gerbangNoise(cur, fs, 20);
    }
    static float[] doubler(float[] in, int fs) {
        int tunda = Math.max(1, (int) (0.018 * fs)) * 2;
        float[] out = new float[in.length];
        for (int i = 0; i < in.length; i++) {
            float d = i >= tunda ? in[i - tunda] : 0;
            out[i] = in[i] * 0.7f + d * 0.45f;
        }
        return out;
    }
    static float[] whisper(float[] in, int fs) {
        float[] cur = MesinAudio.bandpass(in, fs, 1000, 8000);
        return MesinAudio.gerbangNoise(MesinAudio.volume(cur, -6), fs, 15);
    }
    static float[] tapeStop(float[] in, int fs) {
        int frames = in.length / 2;
        int ekor = Math.min(frames, (int) (1.5 * fs));
        if (ekor < 2) return in;
        int awal = frames - ekor;
        float[] out = new float[in.length];
        System.arraycopy(in, 0, out, 0, awal * 2);
        double pos = awal;
        for (int i = awal; i < frames; i++) {
            double t = (double) (i - awal) / ekor;
            double laju = 1.0 - 0.92 * t;      // makin lambat sampai hampir berhenti
            int s = Math.min(frames - 1, (int) pos);
            out[i * 2] = in[s * 2];
            out[i * 2 + 1] = in[s * 2 + 1];
            pos += laju;
        }
        return out;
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
        startActivityForResult(i, req);
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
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
        } else if (req == REQ_GABUNG) {
            dialogCaraGabung(uri);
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
                runOnUiThread(() -> terimaBerkas(h, berkas.getName()));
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
        if (n("potong_selesai") <= 0)
            stateNilai.put("potong_selesai", (double) (pcm.length / 2 / Math.max(1, fs)));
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
                        Hasil h = proses(sumberPratinjau(), fs);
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
                Hasil h = proses(sumberPratinjau(), fs);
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
        int i = 2;
        while (t.exists()) t = new File(folder, nama + " (" + (i++) + ")" + ext);
        return t;
    }
    static String namaAman(String nama) {
        String s = nama.replaceAll("[\\\\/:*?\"<>|]", " ").trim();
        return s.isEmpty() ? "Hasil Edit Audio" : s;
    }
    /** Laju yang sanggup ditulis enkoder MP3 sendiri. */
    static int fsMp3(int laju) {
        if (laju == 32000 || laju == 44100 || laju == 48000) return laju;
        if (laju < 38000) return 32000;
        if (laju > 46000) return 48000;
        return 44100;
    }

    // ================= Proses & Simpan Audio =================
    static final String[] FORMAT_EKSPOR = {"MP3", "WAV", "FLAC", "AIFF", "M4A", "Opus"};
    boolean formatBit() { return formatIdx == 1 || formatIdx == 2 || formatIdx == 3; }
    int[] pilihanBit() {
        if (formatIdx == 2) return new int[]{16, 24};
        return new int[]{8, 16, 24, 32, -32, -64};
    }
    int[] pilihanBitrate() {
        if (formatIdx == 0) return new int[]{32, 64, 96, 128, 160, 192, 224, 256, 320};
        if (formatIdx == 4) return new int[]{64, 96, 128, 160, 192, 224, 256};
        return new int[]{16, 32, 64, 96, 128, 160, 192, 256, 320};
    }
    int[] pilihanLaju() {
        if (formatIdx == 5) return new int[]{48000};
        if (formatIdx == 0) return new int[]{0, 32000, 44100, 48000};
        if (formatIdx == 4)
            return new int[]{0, 8000, 11025, 16000, 22050, 32000, 44100, 48000, 88200, 96000};
        return new int[]{0, 8000, 11025, 16000, 22050, 32000, 44100, 48000,
                88200, 96000, 176400, 192000};
    }
    static boolean adaDi(int[] pilihan, int nilai) {
        for (int p : pilihan) if (p == nilai) return true;
        return false;
    }
    void sesuaikanPilihanEkspor() {
        if (!adaDi(pilihanBit(), bitWav)) bitWav = 24;
        if (!adaDi(pilihanBitrate(), bitrate)) bitrate = 192;
        if (!adaDi(pilihanLaju(), lajuEkspor))
            lajuEkspor = formatIdx == 5 ? 48000 : 0;
    }
    int lajuAktualEkspor() {
        if (formatIdx == 5) return 48000;
        if (lajuEkspor != 0) return lajuEkspor;
        return formatIdx == 0 ? fsMp3(fs) : fs;
    }
    static String labelBit(int bit) {
        if (bit == -32) return "float 32";
        if (bit == -64) return "float 64";
        return bit + "";
    }
    String rincianEkspor() {
        if (formatBit()) return labelBit(bitWav) + " bit " + lajuAktualEkspor() + " khz";
        return bitrate + " kbps";
    }
    String namaBawaanEkspor() {
        return (judul.isEmpty() ? "Audio" : judul) + " Mastering " + rincianEkspor();
    }

    void dialogEkspor() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        sesuaikanPilihanEkspor();
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 24, 24, 24);
        final boolean[] namaManual = {false};
        final EditText kolomNama = new EditText(this);
        Button bFormat = Ui.tombol(this, isi, "Format: " + FORMAT_EKSPOR[formatIdx], null);
        Button bBit = Ui.tombol(this, isi, "Kedalaman Bit: " + labelBit(bitWav) + "-bit", null);
        Button bBitrate = Ui.tombol(this, isi, "Bitrate: " + bitrate + " kbps", null);
        Button bLaju = Ui.tombol(this, isi, labelLaju(), null);
        CheckBox cPrivasi = Ui.centang(this, isi, "Hapus Metadata Privasi");
        Ui.teks(this, isi, "Simpan Sebagai (nama berkas hasil)");
        kolomNama.setText(namaBawaanEkspor());
        kolomNama.setContentDescription("Kolom Simpan Sebagai (nama berkas hasil), kini "
                + kolomNama.getText());
        kolomNama.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { namaManual[0] = true; }
        });
        isi.addView(kolomNama);
        Runnable segarkan = () -> {
            sesuaikanPilihanEkspor();
            perbaruiLabel(bFormat, "Format: " + FORMAT_EKSPOR[formatIdx]);
            perbaruiLabel(bBit, "Kedalaman Bit: " + labelBit(bitWav) + "-bit");
            perbaruiLabel(bBitrate, "Bitrate: " + bitrate + " kbps");
            perbaruiLabel(bLaju, labelLaju());
            bBit.setVisibility(formatBit() ? android.view.View.VISIBLE
                    : android.view.View.GONE);
            bBitrate.setVisibility(formatBit() ? android.view.View.GONE
                    : android.view.View.VISIBLE);
            if (!namaManual[0]) {
                kolomNama.setText(namaBawaanEkspor());
                namaManual[0] = false;
            }
        };
        segarkan.run();
        bFormat.setOnClickListener(v -> {
            formatIdx = (formatIdx + 1) % FORMAT_EKSPOR.length;
            segarkan.run();
        });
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
            ekspor(kolomNama.getText().toString(), cPrivasi.isChecked());
        });
        Ui.tombol(this, isi, "Batal", v -> dialog.dismiss());
        dialog.show();
    }
    String labelLaju() {
        if (formatIdx == 5) return "Laju Sampel: 48000 Hz";
        if (lajuEkspor == 0) return "Laju Sampel: Ikuti Sumber (" + lajuAktualEkspor() + " Hz)";
        return "Laju Sampel: " + lajuEkspor + " Hz";
    }

    ScrollView bungkusGulir(LinearLayout isi) {
        ScrollView s = new ScrollView(this);
        s.addView(isi);
        return s;
    }

    void ekspor(String nama, boolean hapusMetadata) {
        Ui.toast(this, "Memproses dan menyimpan audio...");
        new Thread(() -> {
            try {
                Hasil h = proses(pcm, fs);
                float[] cur = h.pcm;
                int laju = h.fs;
                int lajuTujuan = lajuAktualEkspor();
                if (lajuTujuan != laju) {
                    cur = MesinAudio.resample(cur, laju, lajuTujuan);
                    laju = lajuTujuan;
                }
                // Penulis format sendiri tidak menulis metadata pribadi,
                // jadi hasil selalu bersih; centang privasi tidak mengubah isi.
                File folder = folderHasil("Edit_Audio");
                String dasar = namaAman(nama);
                File tujuan;
                String catatan = "";
                if (formatIdx == 1) {
                    tujuan = berkasUnik(folder, dasar, ".wav");
                    Files.write(tujuan.toPath(), MesinBerkas.tulisWav(cur, laju, bitWav));
                } else if (formatIdx == 2) {
                    tujuan = berkasUnik(folder, dasar, ".flac");
                    Files.write(tujuan.toPath(), MesinFlac.enkodeFlac(cur, laju, bitWav));
                } else if (formatIdx == 3) {
                    tujuan = berkasUnik(folder, dasar, ".aiff");
                    Files.write(tujuan.toPath(), MesinFlac.enkodeAiff(cur, laju, bitWav));
                } else if (formatIdx == 0) {
                    byte[] mp3 = MesinMp3.enkode(cur, laju, bitrate);
                    if (mp3.length == 0) throw new Exception("Hasil MP3 kosong");
                    tujuan = berkasUnik(folder, dasar, ".mp3");
                    Files.write(tujuan.toPath(), mp3);
                } else if (formatIdx == 5) {
                    tujuan = berkasUnik(folder, dasar, ".opus");
                    DekoderAudio.encodeOpus(cur, 48000, bitrate * 1000, tujuan);
                } else {
                    tujuan = berkasUnik(folder, dasar, ".m4a");
                    DekoderAudio.encodeM4a(cur, laju, bitrate * 1000, tujuan);
                }
                if (!tujuan.exists() || tujuan.length() == 0)
                    throw new Exception("Berkas hasil kosong");
                final String pesan = "Tersimpan di PlaProjects/Edit_Audio/"
                        + tujuan.getName() + ", " + tujuan.length() + " byte." + catatan;
                runOnUiThread(() -> { Ui.toast(this, pesan); Ui.nadaSelesai(this); });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Ekspor gagal: " + e.getMessage()));
            }
        }).start();
    }

    // ================= Gabung Berkas Audio =================
    void mulaiGabung() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        pilihBerkas(REQ_GABUNG);
    }

    void dialogCaraGabung(Uri uriKedua) {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 24, 24, 24);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Cara Menggabung")
                .setView(bungkusGulir(isi))
                .create();
        Ui.tombol(this, isi, "Jeda hening 2 detik", v -> {
            dialog.dismiss();
            gabung(uriKedua, false);
        });
        Ui.tombol(this, isi, "Pudar silang 2 detik", v -> {
            dialog.dismiss();
            gabung(uriKedua, true);
        });
        Ui.tombol(this, isi, "Batal", v -> dialog.dismiss());
        dialog.show();
    }

    void gabung(Uri uriKedua, boolean pudarSilang) {
        Ui.toast(this, "Menggabung berkas audio...");
        new Thread(() -> {
            try {
                String namaKedua = namaDariUri(uriKedua);
                File salin = salinUri(uriKedua, namaKedua);
                DekoderAudio.Hasil h2 = DekoderAudio.dekode(salin);
                float[] kedua = h2.fs == fs ? h2.pcm
                        : MesinAudio.resample(h2.pcm, h2.fs, fs);
                float[] hasil;
                int jedaFrame = 2 * fs;
                if (pudarSilang) {
                    int silang = Math.min(jedaFrame,
                            Math.min(pcm.length, kedua.length) / 2);
                    hasil = new float[pcm.length + kedua.length - silang * 2];
                    System.arraycopy(pcm, 0, hasil, 0, pcm.length);
                    for (int i = 0; i < silang; i++) {
                        double t = silang <= 1 ? 1 : (double) i / (silang - 1);
                        int pos = (pcm.length / 2 - silang + i) * 2;
                        hasil[pos] = (float) (pcm[pos] * (1 - t) + kedua[i * 2] * t);
                        hasil[pos + 1] = (float) (pcm[pos + 1] * (1 - t)
                                + kedua[i * 2 + 1] * t);
                    }
                    System.arraycopy(kedua, silang * 2, hasil, pcm.length,
                            kedua.length - silang * 2);
                } else {
                    hasil = MesinAudio.gabung(
                            MesinAudio.gabung(pcm, new float[jedaFrame * 2]), kedua);
                }
                int lajuMp3 = fsMp3(fs);
                float[] siap = lajuMp3 == fs ? hasil
                        : MesinAudio.resample(hasil, fs, lajuMp3);
                byte[] mp3 = MesinMp3.enkode(siap, lajuMp3, 192);
                if (mp3.length == 0) throw new Exception("Hasil gabungan kosong");
                File folder = folderHasil("Gabung_Audio");
                String dasar = namaAman((judul.isEmpty() ? "Audio" : judul) + " Gabungan");
                File tujuan = berkasUnik(folder, dasar, ".mp3");
                Files.write(tujuan.toPath(), mp3);
                final String pesan = "Gabungan tersimpan di PlaProjects/Gabung_Audio/"
                        + tujuan.getName() + ", " + tujuan.length() + " byte.";
                runOnUiThread(() -> { Ui.toast(this, pesan); Ui.nadaSelesai(this); });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gabung gagal: " + e.getMessage()));
            }
        }).start();
    }

    // ================= Penanda Titik Waktu =================
    void dialogPenanda() {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(24, 24, 24, 24);
        TextView status = Ui.teks(this, isi, teksPenanda());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Penanda Titik Waktu")
                .setView(bungkusGulir(isi))
                .create();
        Ui.tombol(this, isi, "Tandai posisi sekarang", v -> {
            double detik = posisiDetik();
            penanda.add(detik);
            status.setText(teksPenanda());
            Ui.toast(this, "Penanda ditambah pada " + fmt(detik) + " detik");
        });
        Ui.tombol(this, isi, "Lihat penanda", v -> {
            status.setText(teksPenanda());
            Ui.toast(this, teksPenanda());
        });
        Ui.tombol(this, isi, "Simpan penanda ke teks", v -> simpanPenanda());
        Ui.tombol(this, isi, "Hapus semua penanda", v -> {
            penanda.clear();
            status.setText(teksPenanda());
            Ui.toast(this, "Semua penanda dihapus");
        });
        Ui.tombol(this, isi, "Tutup", v -> dialog.dismiss());
        dialog.show();
    }

    String teksPenanda() {
        if (penanda.isEmpty()) return "Belum ada penanda.";
        StringBuilder sb = new StringBuilder("Penanda: ");
        for (int i = 0; i < penanda.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(i + 1).append(". ").append(fmt(penanda.get(i))).append(" detik");
        }
        return sb.toString();
    }

    void simpanPenanda() {
        if (penanda.isEmpty()) { Ui.toast(this, "Belum ada penanda"); return; }
        new Thread(() -> {
            try {
                File folder = folderHasil("Edit_Audio");
                String dasar = namaAman((judul.isEmpty() ? "Audio" : judul) + " Penanda");
                File tujuan = berkasUnik(folder, dasar, ".txt");
                StringBuilder sb = new StringBuilder();
                sb.append("Penanda ").append(namaBerkas).append('\n');
                for (int i = 0; i < penanda.size(); i++)
                    sb.append(i + 1).append(". ").append(fmt(penanda.get(i)))
                            .append(" detik\n");
                Files.write(tujuan.toPath(),
                        sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                final String pesan = "Penanda tersimpan di PlaProjects/Edit_Audio/"
                        + tujuan.getName();
                runOnUiThread(() -> { Ui.toast(this, pesan); Ui.nadaSelesai(this); });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Simpan penanda gagal: " + e.getMessage()));
            }
        }).start();
    }

    // ================= Jadikan Nada Dering =================
    void jadikanNadaDering() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        Ui.toast(this, "Membuat nada dering...");
        new Thread(() -> {
            try {
                Hasil h = proses(pcm, fs);
                int lajuMp3 = fsMp3(h.fs);
                float[] siap = lajuMp3 == h.fs ? h.pcm
                        : MesinAudio.resample(h.pcm, h.fs, lajuMp3);
                byte[] mp3 = MesinMp3.enkode(siap, lajuMp3, 192);
                if (mp3.length == 0) throw new Exception("Hasil nada dering kosong");
                File folder = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_RINGTONES);
                if (!folder.exists() && !folder.mkdirs())
                    throw new Exception("Folder Ringtones tidak bisa dibuat");
                String dasar = namaAman(judul.isEmpty() ? "Nada Dering" : judul);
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
            Ui.toast(this, "Berkas tersimpan di Ringtones/" + berkas.getName()
                    + ". Beri izin ubah pengaturan sistem dulu supaya bisa "
                    + "dipasang sebagai nada dering.");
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
            Ui.toast(this, "Nada dering terpasang: " + berkas.getName());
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
        saklar.setContentDescription("Aktifkan Crossover 4-Way, "
                + (xoAktif ? "menyala" : "mati"));
        saklar.setOnCheckedChangeListener((v, on) -> {
            xoAktif = on;
            v.setContentDescription("Aktifkan Crossover 4-Way, "
                    + (on ? "menyala" : "mati"));
            simpanCrossover();
            tandaiKotor();
        });
        isi.addView(saklar);
        EditText[] kolomF = new EditText[4];
        EditText[] kolomV = new EditText[4];
        TextView[] bacaanHz = new TextView[4];
        Ui.tombol(this, isi, "Segarkan", v -> {
            for (int i = 0; i < 4; i++) {
                xoF[i] = 0;
                xoV[i] = 0;
                kolomF[i].setText("0");
                kolomV[i].setText("0");
                bacaanHz[i].setText(bacaanHz(i));
            }
            simpanCrossover();
            tandaiKotor();
            Ui.toast(this, "Crossover nol semua");
        });
        for (int i = 0; i < 4; i++) {
            final int way = i;
            Ui.judul(this, isi, WAY[i]);
            kolomF[i] = Ui.kolom(this, isi, "Frekuensi " + WAY[i], fmt(xoF[i]),
                    "persen", v -> {
                        xoF[way] = jepit(v, 0, 100);
                        bacaanHz[way].setText(bacaanHz(way));
                        simpanCrossover();
                        tandaiKotor();
                    });
            bacaanHz[i] = Ui.teks(this, isi, bacaanHz(i));
            kolomV[i] = Ui.kolom(this, isi, "Volume " + WAY[i], fmt(xoV[i]),
                    "persen (0-200)", v -> {
                        xoV[way] = jepit(v, 0, 200);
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

    String bacaanHz(int way) {
        return "Frekuensi " + WAY[way] + ": "
                + Math.round(MesinAudio.xoFrekuensi(way, xoF[way])) + " Hz";
    }
}
