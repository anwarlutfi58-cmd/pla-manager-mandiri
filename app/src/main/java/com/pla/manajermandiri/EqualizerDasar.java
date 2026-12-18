package com.pla.manajermandiri;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.audiofx.BassBoost;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Bagian dasar EqualizerActivity: field mesin equalizer/crossover, frekuensi pita dan batas way crossover.
 * Field/tipe bersama di berkas ini supaya semua bagian lain
 * membacanya dari kelas induk; ubah keadaan bersama hanya di sini.
 * Deklarasi abstrak di bawah hanya jembatan antar-bagian:
 * isinya tetap di berkas bagiannya masing-masing. */
abstract class EqualizerDasar extends Activity {
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void nyalakanInduk();
    abstract void muatKeadaan();
    abstract EditText kolom(LinearLayout isi, int nilaiAwal, String keterangan, java.util.function.IntConsumer berubah);
    abstract void gambarLabelBass();
    abstract void gambarLabelWay(int way);
    abstract void gambarLabelPita(int pita);
    abstract void segarkanSemua();
    abstract double gainPita(int pita);
    abstract double gainDiFrek(int frekHz);
    abstract boolean terapkan();

    static DynamicsProcessing dp;

    static Equalizer eqCadangan;

    static BassBoost bass;

    // Mesin global pada sesi pemutar aplikasi ini sendiri, dipakai
    // hanya bila sesi campuran global 0 tidak menempel (persis
    // PlaAudioFx.attach lama: satu lagu satu rantai).
    static DynamicsProcessing dpPemutar;

    static Equalizer eqPemutarGlobal;

    static BassBoost bassPemutarGlobal;

    static int sesiGlobalPemutar = -1;

    // 32 frekuensi pita persis pla-Manager lama.
    static final int[] FREK = {
            20, 25, 31, 39, 49, 61, 76, 95, 119, 149, 186, 232, 290, 362, 453, 566,
            707, 883, 1100, 1380, 1720, 2150, 2690, 3360, 4200, 5250, 6560, 8200,
            10250, 12810, 16010, 20000};

    static final String[] NAMA_WAY = {"Subwoofer", "Bass", "Menengah", "Tinggi"};

    // Rentang koreksi Bos 18 Des 2026: 1W 20-75, 2W 80-250,
    // 3W 300-4500, 4W 5000-20000 Hz.
    static final int[] WAY_BAWAH = {20, 80, 300, 5000};

    static final int[] WAY_ATAS = {75, 250, 4500, 20000};

    TextView status, labelBass;

    Switch saklar;

    EditText kolomBass;

    TextView[] labelFrekWay = new TextView[4];

    TextView[] labelVolWay = new TextView[4];

    EditText[] kolomFrekWay = new EditText[4];

    EditText[] kolomVolWay = new EditText[4];

    TextView[] labelPita = new TextView[32];

    EditText[] kolomPita = new EditText[32];

    boolean abaikan = false;

    int bassPersen;

    int[] frekWay = new int[4];

    int[] volWay = new int[4];

    int[] pitaDb = new int[32];

    Context konteksCadangan;
}
