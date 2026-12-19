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
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.ViewGroup;
import com.pla.manajermandiri.mesin.MesinAudio;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Akar rantai editor audio: jembatan abstrak antar-bagian,
 * field/keadaan alat dan nilai awal kolom. Jembatan dan keadaan
 * bersama tetap terdeklarasi di berkas ini.
 * Kelas induk EditorAudioActivity, bukan kelas tersendiri. */
abstract class EditorAudioDasarKeadaan extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void gambarTab(LinearLayout isi, int tab);
    abstract void perbaruiParameterAliran();
    abstract float[] campur(float[] kering, float[] basah, double kuat);
    abstract float[] midSide(float[] in, double mid, double side);
    abstract float[] peakNormalize(float[] in, double targetDb);
    abstract float[] kompresorSendiri(float[] in, int fs, double ambangDb, double rasio, double attackMs, double releaseMs);
    abstract float[] deClick(float[] in);
    abstract float[] kurangiDengung(float[] in, int fs);
    abstract float[] agc(float[] in, int fs);
    abstract float[] hapusHeningUjung(float[] in, int fs);
    abstract float[] doubler(float[] in, int fs);
    abstract float[] whisper(float[] in, int fs);
    abstract float[] vinyl(float[] in, int fs);
    abstract float[] naikTurun(float[] in, int fs, double hz);
    abstract float[] autoTune(float[] in, int fs, double persen);
    abstract void pilihBerkas(int req);
    abstract void putarAtauJeda();
    abstract void hentikanPutar();
    abstract void dialogEkspor();
    abstract int fsMp3(int laju);
    abstract int kbpsMp3(int kbps);
    abstract void enkodeMp3VbrAliran(com.pla.manajermandiri.mesin.MesinSumberPcm.Sumber pcm, int fs, int mutu, java.io.File tujuan) throws Exception;
    abstract void enkodeAacAdts(com.pla.manajermandiri.mesin.MesinSumberPcm.Sumber pcm, int fs, int bitrate, File tujuan) throws Exception;
    abstract void mulaiGabung();
    abstract void gabungBanyak(java.util.List<android.net.Uri> daftar, boolean crossfade);
    abstract void muatPenanda();
    abstract void dialogPenanda();
    abstract void jadikanNadaDering();
    abstract void dialogCrossover();

    // ---------- berkas sumber ----------
    volatile float[] pcm;

    volatile int fs = 44100;

    String namaBerkas = "";

    String judul = "";

    boolean memuat = false;

    // ---------- state alat (bertahan saat pindah tab) ----------
    // Dibaca utas proses pratinjau/ekspor, ditulis utas layar saat
    // Bos mengetik kolom: harus aman antar-utas (HashMap biasa bisa
    // rusak/berputar tak berujung bila diubah di tengah dibaca).
    final java.util.concurrent.ConcurrentHashMap<String, Boolean>
            stateCentang = new java.util.concurrent.ConcurrentHashMap<>();

    final java.util.concurrent.ConcurrentHashMap<String, Double>
            stateNilai = new java.util.concurrent.ConcurrentHashMap<>();

    /** Satu proses berat luring dalam satu waktu (ekspor/nada
     * dering). Pratinjau tidak lagi memakai ini: pratinjau aliran
     * real time blok demi blok (MesinAliran). */
    final Object kunciProses = new Object();

    int tabTerbuka = -1;

    int ruanganIdx = 0;

                 // 0 = Tanpa Ruangan
    int targetFsIdx = 2;

                // 44100
    boolean arahUpDown = false;

    String hasilLoudness = "Belum diukur";

    String kunciBerkas = "";

    final HashMap<String, CheckBox> kotakCentang = new HashMap<>();

    final HashMap<String, android.widget.EditText> kolomNilai =
            new HashMap<>();

    /** Penjaga saat kolom nada/kecepatan ditulis ulang program
     *  (mematikan tab mengembalikan 100): penulisan itu tidak
     *  boleh menyalakan tabnya lagi. */
    boolean abaikanKolomNada = false;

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

    /** Aliran pratinjau real time yang sedang berbunyi. */
    volatile com.pla.manajermandiri.mesin.MesinAliran aliran;

    volatile AudioTrack trek;

    volatile int generasi = 0;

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
     * kolom berisi POIN, bukan nilai fisiknya. Nada dan kecepatan
     * normal tertulis 100 (Bos 20 Des 2026: di atas 100 tinggi/
     * cepat, di bawah 100 rendah/lambat), EQ normal
     * 15 (=0 dB), panning tengah 100, kompresor semua 50, Mid/Side
     * 50 (=100 persen). Konversi poin ke fisik ada di proses().
     */
    void nilaiBawaan() {
        Object[][] d = {
                {"potong_mulai", 0.0}, {"potong_selesai", 0.0},
                // Skala Bos 20 Des 2026: 0..200 normal 100;
                // 20 poin nada = 1 semitone, kecepatan
                // (poin+100)/200 = 0,50..1,50x.
                {"kecepatan", 100.0}, {"nada", 100.0},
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

    /** Poin kolom kecepatan 0..200; nilai tak sah = 100 normal. */
    double poinKecepatan() {
        return com.pla.manajermandiri.mesin.MesinKolomSaklar
                .poinNadaKecepatan(n("kecepatan"));
    }

    /** Poin kolom nada 0..200; nilai tak sah = 100 normal. */
    double poinNada() {
        return com.pla.manajermandiri.mesin.MesinKolomSaklar
                .poinNadaKecepatan(n("nada"));
    }

    /** Nada/kecepatan diatur bukan normal (poin bukan 100).
     *  Pengaturan seperti ini WAJIB terbawa pratinjau dan ekspor:
     *  mengubah kolomnya sendiri adalah perintah mengaktifkan,
     *  jadi centang tab yang tertinggal mati (tab ditutup/pindah,
     *  kotak terlepas sesudah nilai diubah) tidak boleh membuat
     *  hasil simpan sama seperti asli diam-diam. */
    boolean nadaKecepatanBukanNormal() {
        return Math.abs(poinKecepatan() - 100) > 0.001
                || Math.abs(poinNada() - 100) > 0.001;
    }

    double n(String kunci) {
        Double v = stateNilai.get(kunci);
        return v == null ? 0 : v;
    }

    /** Alat menyala hanya bila centang tab DAN centang alat menyala. */
    boolean aktif(String tab, String alat) { return c(tab) && c(alat); }

    /** Kolom/centang berubah: parameter aliran pratinjau
     * diperbarui seketika, berlaku blok berikutnya saat berbunyi
     * (real time, tanpa render ulang dan tanpa jeda). */
    void tandaiKotor() {
        perbaruiParameterAliran();
    }
}
