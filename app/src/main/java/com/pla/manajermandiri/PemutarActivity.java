package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Pemutar penuh persis pla-Manager lama: Kembali, penghitung
 * "N dari M", Bagikan Lagu, Efek Suara Pemutar, judul lagu, waktu
 * berjalan, kolom Posisi Lagu (persen, bisa diubah untuk lompat),
 * waktu total, lalu Acak Lagu / Lagu Sebelumnya / Putar atau Jeda /
 * Lagu Berikutnya / Ulangi Lagu. Tanpa judul PLA Musik, tanpa daftar
 * antrean. Keadaan lagu dibaca dari PemutarService (antrean, posisi,
 * judul, berbunyi); lompat posisi memakai MediaPlayer service yang
 * sama (satu paket), jadi seek sungguhan.
 */
public class PemutarActivity extends Activity {
    TextView penghitung, judulLagu, waktuBerjalan, waktuTotal;
    EditText kolomPosisi;
    Button tombolPutarJeda, tombolUlangi;
    final Handler handler = new Handler(Looper.getMainLooper());
    boolean mengubahKolom; // cegah penyegaran menimpa ketikan pengguna
    Runnable lompatTertunda;

    // Efek pemutar menempel ke sesi audio MediaPlayer service.
    static Equalizer eqPemutar;
    static BassBoost bassPemutar;
    static int sesiEfek = -1;

    final Runnable penyegar = new Runnable() {
        public void run() {
            segarkan();
            handler.postDelayed(this, 1000);
        }
    };

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        terimaBerkasMasuk(getIntent());
        LinearLayout isi = new LinearLayout(this);
        Ui.tombol(this, isi, "Kembali", v -> finish());
        penghitung = Ui.teks(this, isi, "");
        Ui.tombol(this, isi, "Bagikan Lagu", v -> bagikan());
        Ui.tombol(this, isi, "Efek Suara Pemutar", v -> dialogEfek());
        judulLagu = Ui.judul(this, isi, "");
        waktuBerjalan = Ui.teks(this, isi, "00:00");
        kolomPosisi = Ui.kolom(this, isi, "Posisi Lagu", "0", "persen", persen -> {
            if (mengubahKolom) return; // penyegaran otomatis, bukan ketikan
            // Tunggu ketikan selesai (800 ms) supaya mengetik "50"
            // tidak lompat ke 5 persen dulu.
            if (lompatTertunda != null) handler.removeCallbacks(lompatTertunda);
            lompatTertunda = () -> lompatKePersen(persen);
            handler.postDelayed(lompatTertunda, 800);
        });
        waktuTotal = Ui.teks(this, isi, "00:00");
        Ui.tombol(this, isi, "Acak Lagu", v -> {
            boolean baru = !Ui.prefs(this).getBoolean("acak", false);
            Ui.prefs(this).edit().putBoolean("acak", baru).apply();
            Ui.toast(this, baru ? "Acak Aktif" : "Acak Mati");
        });
        Ui.tombol(this, isi, "Lagu Sebelumnya", v -> {
            PemutarService.mulai(this, "sebelumnya");
            segarkanTertunda();
        });
        tombolPutarJeda = Ui.tombol(this, isi, "Putar atau Jeda", v -> {
            PemutarService.mulai(this, PemutarService.berbunyi ? "jeda" : "lanjut");
            segarkanTertunda();
        });
        Ui.tombol(this, isi, "Lagu Berikutnya", v -> {
            PemutarService.mulai(this, "berikutnya");
            segarkanTertunda();
        });
        tombolUlangi = Ui.tombol(this, isi, "Ulangi Lagu", v -> {
            int m = (Ui.prefs(this).getInt("ulangi", 0) + 1) % 3;
            Ui.prefs(this).edit().putInt("ulangi", m).apply();
            segarkanLabelUlangi();
            Ui.toast(this, m == 0 ? "Ulangi: Mati" : m == 1 ? "Ulangi: Semua" : "Ulangi: Lagu Ini");
        });
        setContentView(Ui.layar(this, isi));
        segarkanLabelUlangi();
        segarkan();
    }

    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        terimaBerkasMasuk(i);
        segarkan();
    }

    /**
     * "Buka dengan"/"Bagikan" audio dari aplikasi lain, persis
     * AudioPlayerActivity lama (PLA Musik, singleTop): satu berkas
     * langsung diputar; banyak berkas jadi antrean dari yang pertama.
     */
    void terimaBerkasMasuk(Intent i) {
        try {
            if (i == null) return;
            java.util.List<String> jalur = new java.util.ArrayList<>();
            if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
                java.util.ArrayList<android.net.Uri> uris =
                        i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if (uris != null) for (android.net.Uri u : uris) {
                    String p = Ui.pathDariUri(this, u, "lagu-masuk.mp3");
                    if (p != null) jalur.add(p);
                }
            } else if (i.getData() != null
                    || i.getParcelableExtra(Intent.EXTRA_STREAM) instanceof android.net.Uri) {
                String p = Ui.pathDariIntent(this, "lagu-masuk.mp3");
                if (p != null) jalur.add(p);
            }
            if (jalur.isEmpty()) return;
            PemutarService.antrean.clear();
            PemutarService.antrean.addAll(jalur);
            PemutarService.posisi = 0;
            PemutarService.mulai(this, "putar");
        } catch (Exception ignored) {}
    }

    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(penyegar);
        handler.postDelayed(penyegar, 500);
        segarkan();
    }

    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(penyegar);
        if (lompatTertunda != null) handler.removeCallbacks(lompatTertunda);
    }

    void segarkanTertunda() {
        handler.postDelayed(this::segarkan, 350);
    }

    void segarkanLabelUlangi() {
        int m = Ui.prefs(this).getInt("ulangi", 0);
        String label = m == 0 ? "Ulangi Mati" : m == 1 ? "Ulangi Semua" : "Ulangi Lagu Ini";
        tombolUlangi.setText(label);
        tombolUlangi.setContentDescription(label);
    }

    void segarkan() {
        int total = PemutarService.antrean.size();
        String hitung = total == 0 ? "0 dari 0"
                : (PemutarService.posisi + 1) + " dari " + total;
        penghitung.setText(hitung);
        penghitung.setContentDescription(hitung);
        String judul = PemutarService.judul == null ? "" : PemutarService.judul;
        judulLagu.setText(judul);
        judulLagu.setContentDescription(judul);
        String labelPutar = PemutarService.berbunyi ? "Jeda" : "Putar";
        tombolPutarJeda.setText(labelPutar);
        tombolPutarJeda.setContentDescription("Putar atau Jeda, kini " + labelPutar);
        int kini = 0, durasi = 0;
        try {
            MediaPlayer p = PemutarService.player;
            if (p != null) {
                durasi = p.getDuration();
                kini = p.getCurrentPosition();
            }
        } catch (Exception ignored) { /* player belum siap/sudah dilepas */ }
        waktuBerjalan.setText(formatWaktu(kini));
        waktuBerjalan.setContentDescription("Waktu berjalan " + formatWaktu(kini));
        waktuTotal.setText(formatWaktu(Math.max(durasi, 0)));
        waktuTotal.setContentDescription("Waktu total " + formatWaktu(Math.max(durasi, 0)));
        if (!kolomPosisi.hasFocus() && durasi > 0) {
            int persen = (int) Math.round(kini * 100.0 / durasi);
            mengubahKolom = true;
            if (!kolomPosisi.getText().toString().equals(String.valueOf(persen)))
                kolomPosisi.setText(String.valueOf(persen));
            mengubahKolom = false;
            kolomPosisi.setContentDescription("Kolom Posisi Lagu, kini " + persen + " persen");
        }
    }

    void lompatKePersen(double persen) {
        if (mengubahKolom) return;
        try {
            MediaPlayer p = PemutarService.player;
            if (p == null || p.getDuration() <= 0) {
                Ui.toast(this, "Belum ada lagu yang diputar");
                return;
            }
            double aman = Math.max(0, Math.min(100, persen));
            p.seekTo((int) (p.getDuration() * aman / 100.0));
            segarkan();
        } catch (Exception e) {
            Ui.toast(this, "Gagal lompat posisi: " + e.getMessage());
        }
    }

    static String formatWaktu(int ms) {
        int s = Math.max(0, ms) / 1000;
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    /** Bagikan berkas lagu kini lewat uri media HP (tanpa pustaka). */
    void bagikan() {
        try {
            if (PemutarService.antrean.isEmpty()) {
                Ui.toast(this, "Belum ada lagu yang diputar");
                return;
            }
            String path = PemutarService.antrean.get(
                    Math.max(0, Math.min(PemutarService.posisi,
                            PemutarService.antrean.size() - 1)));
            Uri uri = uriMedia(path);
            if (uri == null) {
                Ui.toast(this, "Gagal membagikan: berkas tidak terdaftar di media HP");
                return;
            }
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("audio/*");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Bagikan Lagu via"));
        } catch (Exception e) {
            Ui.toast(this, "Gagal: " + e.getMessage());
        }
    }

    Uri uriMedia(String path) {
        Cursor c = null;
        try {
            c = getContentResolver().query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Audio.Media._ID},
                    MediaStore.Audio.Media.DATA + "=?", new String[]{path}, null);
            if (c != null && c.moveToFirst())
                return Uri.withAppendedPath(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        String.valueOf(c.getLong(0)));
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    /** Dialog Efek Suara Pemutar: mengikuti Equalizer Global. */
    void dialogEfek() {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(50, 20, 50, 20);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);

        Ui.teks(this, isi, "Menu ini menyesuaikan Equalizer Global secara otomatis: "
                + "bila Equalizer Global menyala, pemutar mengikuti setelan Equalizer "
                + "Global; bila mati, pemutar memakai equalizer bawaan Android miliknya sendiri.");
        Ui.tombol(this, isi, "Buka Layar Equalizer Global", v ->
                startActivity(new Intent(this, EqualizerActivity.class)));

        CheckBox saklarEq = Ui.centang(this, isi, "Aktifkan Equalizer Pemutar");
        saklarEq.setChecked(Ui.prefs(this).getBoolean("player_eq_aktif", false));
        saklarEq.setContentDescription("Aktifkan Equalizer Pemutar"
                + (saklarEq.isChecked() ? ", tercentang" : ", tidak tercentang"));
        saklarEq.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean("player_eq_aktif", on).apply();
            v.setContentDescription("Aktifkan Equalizer Pemutar"
                    + (on ? ", tercentang" : ", tidak tercentang"));
            terapkanEfek(on, Ui.prefs(this).getBoolean("player_bass_aktif", false));
        });

        CheckBox saklarBass = Ui.centang(this, isi, "Aktifkan Penguat Bass Pemutar");
        saklarBass.setChecked(Ui.prefs(this).getBoolean("player_bass_aktif", false));
        saklarBass.setContentDescription("Aktifkan Penguat Bass Pemutar"
                + (saklarBass.isChecked() ? ", tercentang" : ", tidak tercentang"));
        saklarBass.setOnCheckedChangeListener((v, on) -> {
            Ui.prefs(this).edit().putBoolean("player_bass_aktif", on).apply();
            v.setContentDescription("Aktifkan Penguat Bass Pemutar"
                    + (on ? ", tercentang" : ", tidak tercentang"));
            terapkanEfek(Ui.prefs(this).getBoolean("player_eq_aktif", false), on);
        });
        int bassPersen = Ui.prefs(this).getInt("player_bass_persen", 0);
        Ui.kolom(this, isi, "Bass Pemutar", String.valueOf(bassPersen), "persen", nilai -> {
            int aman = (int) Math.max(0, Math.min(100, Math.round(nilai)));
            Ui.prefs(this).edit().putInt("player_bass_persen", aman).apply();
            terapkanEfek(Ui.prefs(this).getBoolean("player_eq_aktif", false),
                    Ui.prefs(this).getBoolean("player_bass_aktif", false));
        });

        new AlertDialog.Builder(this)
                .setTitle("Efek Suara Pemutar")
                .setView(gulir)
                .setPositiveButton("Tutup", null)
                .show();
    }

    /** Tempel/lepas efek ke sesi audio pemutar; jujur bila belum ada lagu. */
    void terapkanEfek(boolean eqOn, boolean bassOn) {
        try {
            MediaPlayer p = PemutarService.player;
            if (p == null) {
                if (eqOn) Ui.toast(this, "Putar lagu dulu agar Equalizer Pemutar bisa menempel.");
                else if (bassOn) Ui.toast(this, "Putar lagu dulu agar Penguat Bass Pemutar bisa menempel.");
                return;
            }
            int sesi = p.getAudioSessionId();
            if (sesi != sesiEfek) {
                if (eqPemutar != null) { eqPemutar.release(); eqPemutar = null; }
                if (bassPemutar != null) { bassPemutar.release(); bassPemutar = null; }
                sesiEfek = sesi;
            }
            if (eqOn) {
                if (eqPemutar == null) eqPemutar = new Equalizer(0, sesi);
                eqPemutar.setEnabled(true);
            } else if (eqPemutar != null) {
                eqPemutar.setEnabled(false);
            }
            if (bassOn) {
                if (bassPemutar == null) bassPemutar = new BassBoost(0, sesi);
                int persen = Ui.prefs(this).getInt("player_bass_persen", 0);
                bassPemutar.setStrength((short) (Math.max(0, Math.min(100, persen)) * 10));
                bassPemutar.setEnabled(true);
            } else if (bassPemutar != null) {
                bassPemutar.setEnabled(false);
            }
        } catch (Exception e) {
            Ui.toast(this, "Efek pemutar gagal: " + e.getMessage());
        }
    }
}
