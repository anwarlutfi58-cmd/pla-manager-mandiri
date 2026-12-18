package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pemutar penuh persis pla-Manager lama (AudioPlayerActivity):
 * Kembali, penghitung "N dari M" (awal "1 dari 1"), Bagikan Lagu,
 * Efek Suara Pemutar, judul lagu, waktu berjalan, penggeser
 * "Posisi Lagu", waktu total, Acak Lagu, Lagu Sebelumnya,
 * Putar/Jeda, Lagu Berikutnya, Ulangi (label mengikuti keadaan).
 * Antrean sesi yang sama dengan mini player dan notifikasi;
 * membuka dari mini tidak merotasi ulang nomor lagu.
 */
public class PemutarActivity extends Activity {
    TextView penghitung, judulLagu, waktuBerjalan, waktuTotal;
    SeekBar penggeser;
    Button tombolPutarJeda, tombolUlangi, tombolAcak;
    List<String> daftarJalur = new ArrayList<>();
    int indeksKini = 0;
    boolean acak;
    int modeUlangi;
    final Handler handler = new Handler(Looper.getMainLooper());

    // Efek pemutar menempel sekali per sesi audio.
    Equalizer eqPemutar;
    int sesiEq = -1;
    BassBoost bassPemutar;
    int sesiBass = -1;

    static final int[] FREK_GLOBAL = {
            20, 25, 31, 39, 49, 61, 76, 95, 119, 149, 186, 232, 290, 362, 453, 566,
            707, 883, 1100, 1380, 1720, 2150, 2690, 3360, 4200, 5250, 6560, 8200,
            10250, 12810, 16010, 20000};

    final BroadcastReceiver penerimaKeadaan = new BroadcastReceiver() {
        public void onReceive(Context ctx, Intent intent) {
            if (intent == null) return;
            if (PemutarService.AKSI_KEADAAN.equals(intent.getAction())) {
                boolean putar = intent.getBooleanExtra("extra_playing", false);
                indeksKini = intent.getIntExtra("extra_index", indeksKini);
                String judulDariLayanan = intent.getStringExtra("extra_title");
                int durasi = intent.getIntExtra("extra_duration", 0);
                int pos = intent.getIntExtra("extra_position", 0);
                perbaruiTombolPutar(putar);
                if (judulDariLayanan != null && !judulDariLayanan.isEmpty())
                    judulLagu.setText(judulDariLayanan);
                else if (indeksKini >= 0 && indeksKini < daftarJalur.size())
                    judulLagu.setText(new File(daftarJalur.get(indeksKini)).getName());
                judulLagu.setContentDescription(judulLagu.getText());
                penghitung.setText((indeksKini + 1) + " dari " + daftarJalur.size());
                penghitung.setContentDescription(penghitung.getText());
                if (durasi > 0) {
                    penggeser.setMax(durasi);
                    penggeser.setProgress(pos);
                    waktuBerjalan.setText(formatWaktu(pos));
                    waktuTotal.setText(formatWaktu(durasi));
                }
                pastikanEfekPemutar();
            } else if (PemutarService.AKSI_SELESAI.equals(intent.getAction())) {
                perbaruiTombolPutar(false);
            }
        }
    };

    final Runnable penyegarGeser = new Runnable() {
        public void run() {
            if (PemutarService.berbunyi) {
                int kini = PemutarService.posisiMs();
                int total = PemutarService.durasiMs();
                if (total > 0) {
                    penggeser.setMax(total);
                    penggeser.setProgress(kini);
                    waktuBerjalan.setText(formatWaktu(kini));
                    waktuTotal.setText(formatWaktu(total));
                }
            }
            handler.postDelayed(this, 1000);
        }
    };

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        // Letak persis lama (activity_audio_player.xml): baris kepala
        // Kembali | N dari M | Bagikan Lagu | Efek Suara Pemutar,
        // judul, baris waktu berjalan mm:ss | penggeser Posisi Lagu |
        // waktu total mm:ss, baris Acak | Sebelumnya | Putar/Jeda |
        // Berikutnya | Ulangi. Waktu TEKS biasa, bukan kolom isian;
        // tidak ada kolom persen/durasi di mana pun di pemutar.
        LinearLayout kepala = baris(isi);
        tombolBaris(kepala, "Kembali", v -> finish(), 0f);
        penghitung = new TextView(this);
        penghitung.setText("1 dari 1");
        penghitung.setTextSize(16);
        penghitung.setContentDescription("1 dari 1");
        kepala.addView(penghitung, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tombolBaris(kepala, "Bagikan Lagu", v -> bagikanLagu(), 0f);
        tombolBaris(kepala, "Efek Suara Pemutar", v -> dialogEfek(), 0f);
        judulLagu = Ui.judul(this, isi, "");
        LinearLayout barisWaktu = baris(isi);
        waktuBerjalan = teksWaktu(barisWaktu);
        penggeser = new SeekBar(this);
        penggeser.setContentDescription("Posisi Lagu");
        barisWaktu.addView(penggeser, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        waktuTotal = teksWaktu(barisWaktu);
        LinearLayout kontrol = baris(isi);
        tombolAcak = tombolBaris(kontrol, "Acak Lagu", v -> {
            acak = !acak;
            Ui.prefs(this).edit().putBoolean("acak", acak).apply();
            Ui.toast(this, acak ? "Acak Aktif" : "Acak Mati");
        }, 1f);
        tombolBaris(kontrol, "Lagu Sebelumnya",
                v -> PemutarService.perintah(this, "sebelumnya"), 1f);
        tombolPutarJeda = tombolBaris(kontrol, "Putar atau Jeda", v -> {
            if (PemutarService.berbunyi)
                PemutarService.perintah(this, "putar_jeda");
            else
                PemutarService.perintah(this, "lanjut");
        }, 1f);
        tombolPutarJeda.setContentDescription("Putar atau Jeda");
        tombolBaris(kontrol, "Lagu Berikutnya",
                v -> PemutarService.perintah(this, "berikutnya"), 1f);
        tombolUlangi = tombolBaris(kontrol, "Ulangi Lagu", v -> {
            modeUlangi = (modeUlangi + 1) % 3;
            Ui.prefs(this).edit().putInt("ulangi", modeUlangi).apply();
            perbaruiLabelUlangi();
            Ui.toast(this, modeUlangi == 0 ? "Ulangi: Mati"
                    : modeUlangi == 1 ? "Ulangi: Semua" : "Ulangi: Lagu Ini");
        }, 1f);
        setContentView(Ui.layar(this, isi));

        modeUlangi = Ui.prefs(this).getInt("ulangi", 0);
        acak = Ui.prefs(this).getBoolean("acak", false);
        perbaruiLabelUlangi();
        mintaIzinSekali();
        daftarPenerima();
        penggeser.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                if (dariPengguna) PemutarService.lompatKe(p);
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });

        siapkanAntreanDariIntent(getIntent(), true);
    }


    /** Baris mendatar persis susunan lama (kepala/waktu/kontrol). */
    LinearLayout baris(LinearLayout isi) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(android.view.Gravity.CENTER_VERTICAL);
        isi.addView(b, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return b;
    }

    Button tombolBaris(LinearLayout baris, String label,
                       View.OnClickListener klik, float bobot) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(8, 8, 8, 8);
        WarnaAksen.terapkan(this, b);
        b.setOnClickListener(klik);
        baris.addView(b, bobot > 0
                ? new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, bobot)
                : new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
        return b;
    }

    /** Waktu mm:ss: teks baca-saja, bukan kolom yang bisa diketik. */
    TextView teksWaktu(LinearLayout baris) {
        TextView t = new TextView(this);
        t.setText("00:00");
        t.setTextSize(16);
        t.setFocusable(false);
        baris.addView(t, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return t;
    }

    /**
     * Tentukan antrean dari intent pembuka persis lama: daftar +
     * start_index dipertahankan tanpa rotasi; lagu sesi yang sama
     * dipertahankan kedudukannya; selain itu daftar dirotasi lagu
     * pilihan nomor 1. Musik yang sudah terpasang tidak dimulai
     * ulang; belum ada musik = mulai layanan.
     */
    void siapkanAntreanDariIntent(Intent intent, boolean awal) {
        String jalurMulai = intent != null ? intent.getStringExtra("start_path") : null;
        ArrayList<String> daftar = intent != null
                ? intent.getStringArrayListExtra("file_paths") : null;
        if (daftar == null || daftar.isEmpty()) {
            ArrayList<String> luar = jalurDariAplikasiLain(intent);
            if (luar != null && !luar.isEmpty()) {
                daftar = luar;
                jalurMulai = luar.get(0);
            }
        }
        daftarJalur = daftar != null ? new ArrayList<>(daftar) : new ArrayList<>();
        int indeksMulai = intent != null ? intent.getIntExtra("start_index", -1) : -1;
        if (indeksMulai >= 0 && indeksMulai < daftarJalur.size()) {
            indeksKini = indeksMulai;
        } else if (jalurMulai != null
                && jalurMulai.equals(PemutarService.berkasKini)
                && daftarJalur.contains(jalurMulai)) {
            indeksKini = daftarJalur.indexOf(jalurMulai);
        } else {
            if (jalurMulai != null && !daftarJalur.isEmpty()) {
                int i = daftarJalur.indexOf(jalurMulai);
                if (i > 0) daftarJalur = com.pla.manajermandiri.mesin.MesinDaftar
                        .rotasiAntrean(daftarJalur, jalurMulai);
            }
            indeksKini = 0;
        }

        if (PemutarService.berbunyi || PemutarService.posisiMs() > 0) {
            perbaruiTombolPutar(PemutarService.berbunyi);
            if (PemutarService.berkasKini != null) {
                judulLagu.setText(new File(PemutarService.berkasKini).getName());
                judulLagu.setContentDescription(judulLagu.getText());
                int durasi = PemutarService.durasiMs();
                int pos = PemutarService.posisiMs();
                if (durasi > 0) {
                    penggeser.setMax(durasi);
                    penggeser.setProgress(pos);
                    waktuBerjalan.setText(formatWaktu(pos));
                    waktuTotal.setText(formatWaktu(durasi));
                }
            }
            int totalSimpanan = Ui.prefs(this).getInt("antrean_total", 0);
            String hitung = daftarJalur.size() > 1
                    ? (indeksKini + 1) + " dari " + daftarJalur.size()
                    : totalSimpanan > 0
                            ? (Ui.prefs(this).getInt("antrean_indeks", 0) + 1)
                                    + " dari " + totalSimpanan
                            : (indeksKini + 1) + " dari " + daftarJalur.size();
            penghitung.setText(hitung);
            penghitung.setContentDescription(hitung);
            pastikanEfekPemutar();
            sembuhkanAntreanSesi();
        } else if (awal || !daftarJalur.isEmpty()) {
            if (!daftarJalur.isEmpty()) {
                judulLagu.setText(new File(daftarJalur.get(
                        Math.min(indeksKini, daftarJalur.size() - 1))).getName());
                judulLagu.setContentDescription(judulLagu.getText());
                penghitung.setText((indeksKini + 1) + " dari " + daftarJalur.size());
                penghitung.setContentDescription(penghitung.getText());
            }
            mulaiLayananPutar(intent);
        }
    }

    /** Antrean sesi masih satu/kosong: pulihkan utuh, naikkan di tempat. */
    void sembuhkanAntreanSesi() {
        String pathKini = PemutarService.berkasKini;
        if (pathKini == null) return;
        if (daftarJalur.size() <= 1) {
            new Thread(() -> {
                PemutarService.HasilPulih pulih = null;
                try { pulih = PemutarService.pulihkanAntrean(this, pathKini); }
                catch (Exception ignored) {}
                if (pulih != null && pulih.antrean.size() > 1) {
                    PemutarService.HasilPulih hasil = pulih;
                    runOnUiThread(() -> {
                        daftarJalur = new ArrayList<>(hasil.antrean);
                        indeksKini = hasil.indeks;
                        penghitung.setText((indeksKini + 1) + " dari "
                                + daftarJalur.size());
                        penghitung.setContentDescription(penghitung.getText());
                    });
                    PemutarService.perbaruiAntrean(this, hasil.antrean, hasil.indeks);
                }
            }).start();
        } else {
            int idx = daftarJalur.indexOf(pathKini);
            if (idx >= 0 && Ui.prefs(this).getInt("antrean_total", 0) < daftarJalur.size()) {
                indeksKini = idx;
                penghitung.setText((indeksKini + 1) + " dari " + daftarJalur.size());
                penghitung.setContentDescription(penghitung.getText());
                PemutarService.perbaruiAntrean(this, daftarJalur, idx);
            }
        }
    }

    void mulaiLayananPutar(Intent intent) {
        if (daftarJalur.isEmpty()) return;
        int posisiAwal = intent != null
                ? intent.getIntExtra("start_position_ms", 0) : 0;
        PemutarService.putarDaftar(this, daftarJalur, indeksKini, posisiAwal);
    }

    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        ArrayList<String> luar = jalurDariAplikasiLain(intent);
        if (luar != null && !luar.isEmpty()) {
            daftarJalur = new ArrayList<>(luar);
            indeksKini = 0;
            judulLagu.setText(new File(luar.get(0)).getName());
            judulLagu.setContentDescription(judulLagu.getText());
            penghitung.setText("1 dari " + luar.size());
            penghitung.setContentDescription(penghitung.getText());
            PemutarService.putarDaftar(this, daftarJalur, 0, 0);
            return;
        }
        String sp = intent.getStringExtra("start_path");
        ArrayList<String> pl = intent.getStringArrayListExtra("file_paths");
        if (sp != null && pl != null && !pl.isEmpty()
                && !sp.equals(PemutarService.berkasKini)) {
            int indeksMulai = intent.getIntExtra("start_index", -1);
            if (indeksMulai >= 0 && indeksMulai < pl.size()) {
                daftarJalur = new ArrayList<>(pl);
                indeksKini = indeksMulai;
            } else {
                daftarJalur = com.pla.manajermandiri.mesin.MesinDaftar
                        .rotasiAntrean(pl, sp);
                indeksKini = 0;
            }
            PemutarService.putarDaftar(this, daftarJalur, indeksKini,
                    intent.getIntExtra("start_position_ms", 0));
        }
    }

    /** Berkas dari aplikasi lain: VIEW data / SEND / SEND_MULTIPLE. */
    ArrayList<String> jalurDariAplikasiLain(Intent intent) {
        if (intent == null) return null;
        List<Uri> uris = new ArrayList<>();
        String aksi = intent.getAction();
        if (Intent.ACTION_VIEW.equals(aksi)) {
            if (intent.getData() != null) uris.add(intent.getData());
        } else if (Intent.ACTION_SEND.equals(aksi)) {
            Object aliran = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (aliran instanceof Uri) uris.add((Uri) aliran);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(aksi)) {
            ArrayList<Uri> daftar = intent.getParcelableArrayListExtra(
                    Intent.EXTRA_STREAM);
            if (daftar != null) uris.addAll(daftar);
        } else {
            return null;
        }
        if (uris.isEmpty()) return null;
        ArrayList<String> jalur = new ArrayList<>();
        for (Uri u : uris) {
            File f = imporUriBagikan(u);
            if (f != null) jalur.add(f.getAbsolutePath());
        }
        return jalur.isEmpty() ? null : jalur;
    }

    /** Salin Uri kiriman ke cache/pemutar_bagikan, nama asli dipertahankan. */
    File imporUriBagikan(Uri uri) {
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            File f = new File(uri.getPath());
            if (f.exists()) return f;
        }
        try {
            String nama = null;
            android.database.Cursor c = null;
            try {
                c = getContentResolver().query(uri, null, null, null, null);
                if (c != null) {
                    int idx = c.getColumnIndex(
                            android.provider.OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0 && c.moveToFirst()) nama = c.getString(idx);
                }
            } finally { if (c != null) c.close(); }
            if (nama == null || nama.trim().isEmpty()) {
                String seg = uri.getLastPathSegment();
                if (seg != null) {
                    int garis = seg.lastIndexOf('/');
                    nama = garis >= 0 ? seg.substring(garis + 1) : seg;
                }
            }
            if (nama == null || nama.trim().isEmpty()) nama = "Audio dibagikan.mp3";
            String aman = nama.replaceAll("[\\\\/:*?\"<>|]", "_");
            File dir = new File(getCacheDir(), "pemutar_bagikan");
            dir.mkdirs();
            File keluar = new File(dir, aman);
            try (java.io.InputStream masuk =
                         getContentResolver().openInputStream(uri);
                 FileOutputStream tujuan = new FileOutputStream(keluar)) {
                if (masuk == null) return null;
                byte[] buf = new byte[16384];
                int n;
                while ((n = masuk.read(buf)) > 0) tujuan.write(buf, 0, n);
            }
            return keluar.length() > 0 ? keluar : null;
        } catch (Exception e) { return null; }
    }

    void mintaIzinSekali() {
        android.content.SharedPreferences p =
                getSharedPreferences("PlaPrefs", MODE_PRIVATE);
        if (p.getBoolean("permissions_requested", false)) return;
        p.edit().putBoolean("permissions_requested", true).apply();
        List<String> perlu = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            perlu.add(Manifest.permission.POST_NOTIFICATIONS);
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(
                Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED)
            perlu.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (!perlu.isEmpty())
            requestPermissions(perlu.toArray(new String[0]), 100);
    }

    void daftarPenerima() {
        IntentFilter f = new IntentFilter();
        f.addAction(PemutarService.AKSI_KEADAAN);
        f.addAction(PemutarService.AKSI_SELESAI);
        if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(penerimaKeadaan, f, Context.RECEIVER_NOT_EXPORTED);
        else
            registerReceiver(penerimaKeadaan, f);
    }

    void perbaruiTombolPutar(boolean putar) {
        String label = putar ? "Jeda" : "Putar";
        tombolPutarJeda.setText(label);
        tombolPutarJeda.setContentDescription(label);
    }

    void perbaruiLabelUlangi() {
        String label = modeUlangi == 0 ? "Ulangi Mati"
                : modeUlangi == 1 ? "Ulangi Semua" : "Ulangi Lagu Ini";
        tombolUlangi.setText(label);
        tombolUlangi.setContentDescription(label);
    }

    static String formatWaktu(int ms) {
        int s = Math.max(0, ms) / 1000;
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    protected void onResume() {
        super.onResume();
        perbaruiTombolPutar(PemutarService.berbunyi);
        if (PemutarService.berkasKini != null) {
            judulLagu.setText(new File(PemutarService.berkasKini).getName());
            judulLagu.setContentDescription(judulLagu.getText());
            int durasi = PemutarService.durasiMs();
            int pos = PemutarService.posisiMs();
            if (durasi > 0) {
                penggeser.setMax(durasi);
                penggeser.setProgress(pos);
                waktuBerjalan.setText(formatWaktu(pos));
                waktuTotal.setText(formatWaktu(durasi));
            }
        }
        pastikanEfekPemutar();
        handler.removeCallbacks(penyegarGeser);
        handler.postDelayed(penyegarGeser, 500);
    }

    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(penerimaKeadaan); } catch (Exception ignored) {}
        lepasEqPemutar();
        lepasBassPemutar();
        super.onDestroy();
    }

    /** Bagikan Lagu: FileProvider sendiri, audio/*, "Bagikan Lagu via". */
    void bagikanLagu() {
        if (PemutarService.berkasKini == null) return;
        try {
            File berkas = new File(PemutarService.berkasKini);
            Uri uri = Ui.uriBerkas(this, berkas);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("audio/*");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Bagikan Lagu via"));
        } catch (Exception e) {
            Ui.toast(this, "Gagal: " + e.getMessage());
        }
    }

    // ===== Efek Suara Pemutar =====

    // Kunci persis lama (Prefs.kt): player_eq_enabled,
    // player_bass_enabled, player_bass_strength (0-1000),
    // eq_bass_boost (0-1000); kunci mandiri lama
    // (player_eq_aktif/player_bass_aktif/player_bass_persen/
    // eq_bass_persen) dibaca sebagai migrasi dan ikut ditulis.
    boolean eqPemutarAktif() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("player_eq_enabled")
                ? p.getBoolean("player_eq_enabled", false)
                : p.getBoolean("player_eq_aktif", false);
    }
    boolean bassPemutarAktif() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("player_bass_enabled")
                ? p.getBoolean("player_bass_enabled", false)
                : p.getBoolean("player_bass_aktif", false);
    }
    int bassPemutarPersen() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("player_bass_strength")
                ? Math.max(0, Math.min(1000,
                        p.getInt("player_bass_strength", 0))) / 10
                : Math.max(0, Math.min(100, p.getInt("player_bass_persen", 0)));
    }
    int bassGlobalPersen() {
        android.content.SharedPreferences p = Ui.prefs(this);
        return p.contains("eq_bass_boost")
                ? Math.max(0, Math.min(1000, p.getInt("eq_bass_boost", 0))) / 10
                : Math.max(0, Math.min(100, p.getInt("eq_bass_persen", 0)));
    }

    void pastikanEfekPemutar() {
        // Global menyala: pemutar mengikuti global — mesin global
        // ditempelkan (sesi campuran 0, atau sesi pemutar ini bila
        // sesi 0 tidak menempel, persis PlaAudioFx.attach lama) dan
        // efek sesi bawaan pemutar berdiri. Global mati: tempelan
        // global dilepas, efek bawaan pemutar yang bekerja.
        if (Ui.prefs(this).getBoolean("eq_enabled", false))
            EqualizerActivity.pastikanGlobalUntukPemutar(this, sesiAudioKini());
        else
            EqualizerActivity.lepasGlobalDariPemutar();
        pastikanEqPemutar();
        pastikanBassPemutar();
    }

    void pastikanEqPemutar() {
        // Equalizer Global menyala: EQ pemutar tidak ikut menempel.
        if (Ui.prefs(this).getBoolean("eq_enabled", false)) {
            lepasEqPemutar();
            return;
        }
        if (!eqPemutarAktif()) {
            lepasEqPemutar();
            return;
        }
        int sesi = sesiAudioKini();
        if (sesi <= 0) return;
        if (eqPemutar != null && sesiEq == sesi) {
            try { eqPemutar.setEnabled(true); } catch (Throwable ignored) {}
            return;
        }
        lepasEqPemutar();
        sesiEq = sesi;
        try {
            eqPemutar = new Equalizer(0, sesi);
            eqPemutar.setEnabled(true);
            for (int i = 0; i < eqPemutar.getNumberOfBands(); i++) {
                short pita = (short) i;
                int frek = 0;
                try { frek = eqPemutar.getCenterFreq(pita) / 1000; }
                catch (Throwable ignored) {}
                if (frek > 0 && Ui.prefs(this).contains("player_eq_freq_" + frek)) {
                    try {
                        eqPemutar.setBandLevel(pita, (short) Ui.prefs(this)
                                .getInt("player_eq_freq_" + frek, 0));
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable t) { eqPemutar = null; }
    }

    void lepasEqPemutar() {
        try { if (eqPemutar != null) eqPemutar.release(); } catch (Throwable ignored) {}
        eqPemutar = null;
        sesiEq = -1;
    }

    void pastikanBassPemutar() {
        if (Ui.prefs(this).getBoolean("eq_enabled", false)) {
            lepasBassPemutar();
            return;
        }
        if (!bassPemutarAktif()) {
            lepasBassPemutar();
            return;
        }
        int sesi = sesiAudioKini();
        if (sesi <= 0) return;
        if (bassPemutar != null && sesiBass == sesi) {
            try { bassPemutar.setEnabled(true); } catch (Throwable ignored) {}
            terapkanKekuatanBass();
            return;
        }
        lepasBassPemutar();
        sesiBass = sesi;
        try {
            bassPemutar = new BassBoost(0, sesi);
            bassPemutar.setEnabled(true);
        } catch (Throwable t) { bassPemutar = null; }
        terapkanKekuatanBass();
    }

    void terapkanKekuatanBass() {
        if (bassPemutar == null) return;
        try {
            if (bassPemutar.getStrengthSupported())
                bassPemutar.setStrength((short) Math.max(0, Math.min(1000,
                        bassPemutarPersen() * 10)));
        } catch (Throwable ignored) {}
    }

    void lepasBassPemutar() {
        try { if (bassPemutar != null) bassPemutar.release(); }
        catch (Throwable ignored) {}
        bassPemutar = null;
        sesiBass = -1;
    }

    int sesiAudioKini() {
        try {
            return PemutarService.player != null
                    ? PemutarService.player.getAudioSessionId() : 0;
        } catch (Exception e) { return 0; }
    }

    TextView kepalaDialog(LinearLayout isi, String teks) {
        TextView t = new TextView(this);
        t.setText(teks);
        t.setTextSize(16);
        t.setPadding(0, 28, 0, 4);
        t.setContentDescription(teks);
        isi.addView(t);
        return t;
    }

    TextView catatanDialog(LinearLayout isi, String teks) {
        TextView t = new TextView(this);
        t.setText(teks);
        t.setTextSize(12);
        t.setPadding(0, 0, 0, 8);
        isi.addView(t);
        return t;
    }

    /**
     * Dialog Efek Suara Pemutar persis lama: Equalizer Global
     * menyala = penggeser global itu sendiri (32 pita + Bass Boost
     * Global, simpanan sama) + tombol layar global; mati =
     * Equalizer Pemutar + Penguat Bass Pemutar saja.
     */
    void dialogEfek() {
        ScrollView gulir = new ScrollView(this);
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(50, 20, 50, 20);
        gulir.addView(isi);

        catatanDialog(isi, "Menu ini menyesuaikan Equalizer Global secara "
                + "otomatis: bila Equalizer Global menyala, pemutar mengikuti "
                + "setelan Equalizer Global; bila mati, pemutar memakai "
                + "equalizer bawaan Android miliknya sendiri.");

        if (Ui.prefs(this).getBoolean("eq_enabled", false)) {
            kepalaDialog(isi, "Mengikuti Equalizer Global");
            catatanDialog(isi, "Equalizer Global sedang MENYALA. Suara pemutar "
                    + "ini diproses oleh Equalizer Global, dan penggeser di "
                    + "bawah ini adalah setelan Equalizer Global itu sendiri — "
                    + "menggesernya mengubah setelan global saat itu juga. "
                    + "Equalizer Pemutar dan Penguat Bass Pemutar TIDAK ikut "
                    + "bekerja dalam keadaan ini, agar satu lagu tidak "
                    + "diproses dua kali.");
            TextView status = new TextView(this);
            status.setText("Status: Equalizer Global MENYALA — pemutar "
                    + "mengikuti Equalizer Global");
            status.setContentDescription(status.getText());
            status.setPadding(0, 4, 0, 4);
            isi.addView(status);

            int bassPersen = bassGlobalPersen();
            TextView labelBass = new TextView(this);
            labelBass.setText("Bass Boost Global: " + bassPersen + "%");
            labelBass.setPadding(0, 16, 0, 0);
            isi.addView(labelBass);
            SeekBar geserBass = new SeekBar(this);
            geserBass.setMax(1000);
            geserBass.setProgress(bassPersen * 10);
            geserBass.setContentDescription(
                    "Penggeser Bass Boost Global, " + bassPersen + " persen");
            geserBass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                    if (!dariPengguna) return;
                    Ui.prefs(PemutarActivity.this).edit()
                            .putInt("eq_bass_boost", p)
                            .putInt("eq_bass_persen", p / 10).apply();
                    EqualizerActivity.terapkanDariPrefs(PemutarActivity.this);
                    labelBass.setText("Bass Boost Global: " + (p / 10) + "%");
                    sb.setContentDescription("Penggeser Bass Boost Global, "
                            + (p / 10) + " persen");
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            isi.addView(geserBass);

            for (int frek : FREK_GLOBAL) {
                String teksFrek = frek >= 1000 ? (frek / 1000) + " kHz" : frek + " Hz";
                int db = Ui.prefs(this).getInt("eq_band_" + frek, 0);
                TextView label = new TextView(this);
                label.setText(teksFrek + " : " + db + " dB");
                label.setPadding(0, 16, 0, 0);
                isi.addView(label);
                SeekBar geser = new SeekBar(this);
                geser.setMax(30);
                geser.setProgress(db + 15);
                geser.setContentDescription("Pita Equalizer Global " + teksFrek
                        + ", " + db + " desibel");
                geser.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                        if (!dariPengguna) return;
                        int dbBaru = p - 15;
                        Ui.prefs(PemutarActivity.this).edit()
                                .putInt("eq_band_" + frek, dbBaru).apply();
                        EqualizerActivity.terapkanDariPrefs(PemutarActivity.this);
                        label.setText(teksFrek + " : " + dbBaru + " dB");
                        sb.setContentDescription("Pita Equalizer Global "
                                + teksFrek + ", " + dbBaru + " desibel");
                    }
                    public void onStartTrackingTouch(SeekBar sb) {}
                    public void onStopTrackingTouch(SeekBar sb) {}
                });
                isi.addView(geser);
            }
            Ui.tombol(this, isi, "Buka Layar Equalizer Global", v ->
                    startActivity(new Intent(this, EqualizerActivity.class)));
        } else {
            kepalaDialog(isi, "Equalizer Pemutar");
            catatanDialog(isi, "Hanya untuk musik yang diputar di aplikasi "
                    + "ini. Menggeser pita langsung mengubah bunyi saat itu "
                    + "juga, selagi lagu diputar.");
            LinearLayout wadahPita = new LinearLayout(this);
            wadahPita.setOrientation(LinearLayout.VERTICAL);
            Switch saklarEq = new Switch(this);
            saklarEq.setText("Aktifkan Equalizer Pemutar");
            saklarEq.setContentDescription("Saklar Equalizer Pemutar");
            saklarEq.setChecked(eqPemutarAktif());
            isi.addView(saklarEq);
            isi.addView(wadahPita);
            isiPitaEq(wadahPita);
            saklarEq.setOnCheckedChangeListener((v, on) -> {
                Ui.prefs(this).edit().putBoolean("player_eq_enabled", on)
                        .putBoolean("player_eq_aktif", on).apply();
                if (on) {
                    pastikanEqPemutar();
                    if (eqPemutar == null)
                        Ui.toast(this, "Putar lagu dulu agar Equalizer Pemutar "
                                + "bisa menempel.");
                } else {
                    lepasEqPemutar();
                }
                isiPitaEq(wadahPita);
            });

            kepalaDialog(isi, "Penguat Bass Pemutar");
            catatanDialog(isi, "Hanya untuk musik yang diputar di aplikasi "
                    + "ini. Menggeser kekuatan langsung mengubah bunyi saat "
                    + "itu juga.");
            Switch saklarBass = new Switch(this);
            saklarBass.setText("Aktifkan Penguat Bass Pemutar");
            saklarBass.setContentDescription("Saklar Penguat Bass Pemutar");
            saklarBass.setChecked(bassPemutarAktif());
            isi.addView(saklarBass);
            int bassPersen = bassPemutarPersen();
            TextView labelBass = new TextView(this);
            labelBass.setText("Bass Pemutar: " + bassPersen + "%");
            labelBass.setPadding(0, 12, 0, 0);
            isi.addView(labelBass);
            SeekBar geserBass = new SeekBar(this);
            geserBass.setMax(100);
            geserBass.setProgress(bassPersen);
            geserBass.setEnabled(bassPemutarAktif());
            geserBass.setContentDescription(
                    "Penggeser Bass Pemutar, " + bassPersen + " persen");
            geserBass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                    if (!dariPengguna) return;
                    Ui.prefs(PemutarActivity.this).edit()
                            .putInt("player_bass_strength", p * 10)
                            .putInt("player_bass_persen", p).apply();
                    terapkanKekuatanBass();
                    labelBass.setText("Bass Pemutar: " + p + "%");
                    sb.setContentDescription("Penggeser Bass Pemutar, "
                            + p + " persen");
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            isi.addView(geserBass);
            saklarBass.setOnCheckedChangeListener((v, on) -> {
                Ui.prefs(this).edit().putBoolean("player_bass_enabled", on)
                        .putBoolean("player_bass_aktif", on).apply();
                if (on) {
                    pastikanBassPemutar();
                    if (bassPemutar == null)
                        Ui.toast(this, "Putar lagu dulu agar Penguat Bass "
                                + "Pemutar bisa menempel.");
                } else {
                    lepasBassPemutar();
                }
                geserBass.setEnabled(on);
            });
        }

        new AlertDialog.Builder(this)
                .setTitle("Efek Suara Pemutar")
                .setView(gulir)
                .setPositiveButton("Tutup", null)
                .show();
    }

    void isiPitaEq(LinearLayout wadah) {
        wadah.removeAllViews();
        if (eqPemutar == null) {
            catatanDialog(wadah, "Equalizer pemutar belum menempel — "
                    + "saklarnya harus menyala dan ada lagu yang sedang diputar.");
            return;
        }
        short[] rentang = eqPemutar.getBandLevelRange();
        for (int i = 0; i < eqPemutar.getNumberOfBands(); i++) {
            short pita = (short) i;
            int frek = 0;
            try { frek = eqPemutar.getCenterFreq(pita) / 1000; }
            catch (Throwable ignored) {}
            String teksFrek = frek >= 1000 ? (frek / 1000) + " kHz" : frek + " Hz";
            int level = 0;
            try { level = eqPemutar.getBandLevel(pita); } catch (Throwable ignored) {}
            TextView label = new TextView(this);
            label.setText(teksFrek + " : " + Math.round(level / 100.0) + " dB");
            label.setPadding(0, 16, 0, 0);
            wadah.addView(label);
            SeekBar geser = new SeekBar(this);
            geser.setMax(rentang[1] - rentang[0]);
            geser.setProgress(level - rentang[0]);
            geser.setEnabled(eqPemutarAktif());
            geser.setContentDescription("Pita Equalizer Pemutar " + teksFrek
                    + ", " + Math.round(level / 100.0) + " desibel");
            final int frekTetap = frek;
            geser.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int p, boolean dariPengguna) {
                    if (!dariPengguna) return;
                    short lv = (short) (p + rentang[0]);
                    try { if (eqPemutar != null) eqPemutar.setBandLevel(pita, lv); }
                    catch (Throwable ignored) {}
                    if (frekTetap > 0)
                        Ui.prefs(PemutarActivity.this).edit()
                                .putInt("player_eq_freq_" + frekTetap, lv).apply();
                    label.setText(teksFrek + " : " + Math.round(lv / 100.0) + " dB");
                    sb.setContentDescription("Pita Equalizer Pemutar " + teksFrek
                            + ", " + Math.round(lv / 100.0) + " desibel");
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            wadah.addView(geser);
        }
    }
}
