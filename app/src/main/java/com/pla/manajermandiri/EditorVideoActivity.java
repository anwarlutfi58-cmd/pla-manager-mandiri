package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinMp3;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Editor video persis pla-Manager lama: di atas Putar Hasil Video, Alat
 * Video Lanjutan, Ekspor Video; pratinjau VideoView; 18 alat menu
 * kelompok. Transcode memakai MediaCodec/MediaExtractor/MediaMuxer
 * bawaan Android (mesin perkecil lama dipertahankan dan diperluas),
 * audio diolah lewat DekoderAudio + MesinMp3, SFX disintesis sendiri,
 * GIF ditulis sendiri. Nol pustaka orang. Berkas masuk lewat Intent
 * extra "path"; tanpa itu pemilih di atas.
 */
public class EditorVideoActivity extends Activity {
    static final String[] ALAT = {"Gambar", "Video", "Durasi", "Audio", "Rasio",
            "Warna", "Teks", "Kecepatan", "Volume", "Efek", "Putar", "Balik",
            "Mute", "Jadikan GIF", "Ambil Suara", "Ambil Gambar", "Kompres",
            "Putar Video"};
    static final String[] RASIO = {"16:9 (Lanskap)", "9:16 (Potret/TikTok)",
            "1:1 (Persegi)"};
    static final double[][] RASIO_NILAI = {{16, 9}, {9, 16}, {1, 1}};
    static final String[] FILTER = {"Normal", "Vintage", "Sepia", "Black & White",
            "HDR", "Cyberpunk", "Neon", "Retro", "Cinematic", "Cold", "Warm",
            "Fade", "Dramatic", "Pastel", "Glitch", "Invert"};
    static final String[] EFEK_VISUAL = {"Normal", "Hitam Putih", "Sepia", "Vintage",
            "Invert", "Vignette", "Mirror", "Pixelate", "Slow Motion", "Time-lapse"};
    static final String[] SFX = {"Tidak Ada", "Tepuk Tangan", "Hujan", "Angin",
            "Petir", "Sorak Sorai", "Sirene", "Alarm"};
    static final String[] POSISI_TEKS = {"Kiri Atas", "Tengah Atas", "Kanan Atas",
            "Kiri Tengah", "Tengah", "Kanan Tengah", "Kiri Bawah", "Tengah Bawah",
            "Kanan Bawah"};
    static final String[] NAMA_WARNA_TEKS = {"Putih", "Hitam", "Merah", "Kuning",
            "Biru", "Hijau"};
    static final int[] NILAI_WARNA_TEKS = {0xFFFFFFFF, 0xFF000000, 0xFFFF0000,
            0xFFFFFF00, 0xFF0000FF, 0xFF00C000};
    static final String[] RESOLUSI = {"400p (Hemat Data)", "720p (HD)",
            "1080p (Full HD)"};
    static final int[] RESOLUSI_TINGGI = {400, 720, 1080};

    File sumber;                 // video utama
    File hasilTerakhir;
    List<File> gambarSlideshow = new ArrayList<>();
    File audioLatar;
    VideoView pratinjau;
    TextView info, infoGambar, infoVideo, infoAudio;
    LinearLayout areaAlat, daftarAlat;
    HashMap<String, LinearLayout> panel = new HashMap<>();
    Button[] tombolAlat = new Button[ALAT.length];
    boolean panelTerbuka = false;

    EditText kDurasi, kKecerahan, kKontras, kSaturasi, kTeks, kKecepatan, kVolume;
    Button tombolFilter, tombolEfekVisual, tombolSfx, tombolPosisi, tombolWarnaTeks;
    Button[] tombolRasio = new Button[RASIO.length];

    int rasioIdx = 0, filterIdx = 0, efekIdx = 0, sfxIdx = 0;
    int posisiTeksIdx = 4, warnaTeksIdx = 0;
    int resolusiIdx = 1, fpsEkspor = 30;
    boolean balikAktif = false, muteAktif = false, gifAktif = false;
    boolean lanskap = false;
    boolean pakaiSlideshow = false; // pilihan media terakhir yang berlaku
    double trimMulaiDetik = 0, trimSelesaiDetik = -1; // -1 = sampai habis

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Editor Video");
        Ui.tombol(this, isi, "▶️ Putar Hasil Video", v -> putarHasil());
        Ui.tombol(this, isi, "🔧 Alat Video Lanjutan (Potong/Mute/GIF)",
                v -> dialogAlatLanjutan());
        Ui.tombol(this, isi, "📤 Ekspor Video", v -> dialogEkspor());
        String path = getIntent() == null ? null : getIntent().getStringExtra("path");
        if (path == null || path.isEmpty()) {
            Ui.tombol(this, isi, "Pilih Video", v -> pilih(50, "video/*", false));
        }
        info = Ui.teks(this, isi, "Belum ada media dipilih");
        pratinjau = new VideoView(this);
        pratinjau.setContentDescription("Pratinjau video");
        isi.addView(pratinjau, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 620));

        areaAlat = new LinearLayout(this);
        areaAlat.setOrientation(LinearLayout.VERTICAL);
        isi.addView(areaAlat);
        buatPanelSemua();
        buatDaftarAlat();
        tampilDaftarAlat();
        setContentView(Ui.layar(this, isi));

        if (path != null && !path.isEmpty()) {
            sumber = new File(path);
            segarkanInfoVideo();
        }
    }

    public void onBackPressed() {
        if (panelTerbuka) tampilDaftarAlat();
        else super.onBackPressed();
    }
    protected void onPause() {
        super.onPause();
        try { if (pratinjau != null && pratinjau.isPlaying()) pratinjau.pause(); }
        catch (Exception ignored) {}
    }

    // ---------- daftar 18 alat + panel ----------
    void buatDaftarAlat() {
        daftarAlat = new LinearLayout(this);
        daftarAlat.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < ALAT.length; i++) {
            final int idx = i;
            tombolAlat[i] = Ui.tombol(this, daftarAlat, ALAT[i],
                    v -> ketukAlat(ALAT[idx]));
        }
    }
    void tampilDaftarAlat() {
        panelTerbuka = false;
        areaAlat.removeAllViews();
        areaAlat.addView(daftarAlat);
    }
    void tampilPanel(String nama) {
        panelTerbuka = true;
        areaAlat.removeAllViews();
        areaAlat.addView(panel.get(nama));
    }
    LinearLayout panelBaru(String judul) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        Ui.judul(this, p, judul);
        Ui.tombol(this, p, "Kembali", v -> tampilDaftarAlat());
        panel.put(judul, p);
        return p;
    }
    void ketukAlat(String nama) {
        switch (nama) {
            case "Putar": gantiOrientasi(); break;
            case "Balik":
                balikAktif = !balikAktif;
                segarkanSaklar();
                Ui.toast(this, balikAktif ? "Reverse Aktif" : "Reverse Dimatikan");
                break;
            case "Mute":
                muteAktif = !muteAktif;
                segarkanSaklar();
                Ui.toast(this, muteAktif ? "Mute Aktif" : "Mute Dimatikan");
                break;
            case "Jadikan GIF":
                gifAktif = !gifAktif;
                segarkanSaklar();
                Ui.toast(this, gifAktif ? "Mode GIF Aktif" : "Mode GIF Dimatikan");
                break;
            case "Ambil Suara": ambilSuara(); break;
            case "Ambil Gambar": ambilGambar(); break;
            case "Kompres": kompresVideo(); break;
            case "Putar Video": putarVideo90(); break;
            default: tampilPanel(nama); break;
        }
    }
    void segarkanSaklar() {
        for (int i = 0; i < ALAT.length; i++) {
            boolean aktif = (ALAT[i].equals("Balik") && balikAktif)
                    || (ALAT[i].equals("Mute") && muteAktif)
                    || (ALAT[i].equals("Jadikan GIF") && gifAktif);
            String label = aktif ? ALAT[i] + " (Aktif)" : ALAT[i];
            tombolAlat[i].setText(label);
            tombolAlat[i].setContentDescription(label);
        }
    }
    void gantiOrientasi() {
        lanskap = !lanskap;
        setRequestedOrientation(lanskap
                ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        Ui.toast(this, lanskap ? "Orientasi Lanskap" : "Orientasi Potret");
    }

    void buatPanelSemua() {
        LinearLayout p;
        p = panelBaru("Gambar");
        infoGambar = Ui.teks(this, p, "Belum ada gambar slideshow");
        Ui.tombol(this, p, "Pilih Gambar", v -> pilih(51, "image/*", true));

        p = panelBaru("Video");
        infoVideo = Ui.teks(this, p, "Belum ada video dipilih");
        Ui.tombol(this, p, "Pilih Video", v -> pilih(50, "video/*", false));

        p = panelBaru("Durasi");
        kDurasi = Ui.kolom(this, p, "Durasi per Gambar (Detik)", "3", "detik", null);

        p = panelBaru("Audio");
        infoAudio = Ui.teks(this, p, "Belum ada audio");
        Ui.tombol(this, p, "Pilih Audio", v -> pilih(52, "audio/*", false));

        p = panelBaru("Rasio");
        for (int i = 0; i < RASIO.length; i++) {
            final int ri = i;
            tombolRasio[i] = Ui.tombol(this, p, labelPilihan(RASIO[i], i == 0),
                    v -> { rasioIdx = ri; segarkanRasio(); });
        }

        p = panelBaru("Warna");
        kKecerahan = Ui.kolom(this, p, "Kecerahan", "100", "persen", null);
        kKontras = Ui.kolom(this, p, "Kontras", "100", "persen", null);
        kSaturasi = Ui.kolom(this, p, "Saturasi (Ketebalan Warna)", "100",
                "persen", null);
        tombolFilter = Ui.tombol(this, p,
                "Pilih Filter Warna (CapCut Style): " + FILTER[filterIdx], v ->
                        new AlertDialog.Builder(this)
                                .setTitle("Pilih Filter Warna (CapCut Style)")
                                .setItems(FILTER, (d, w) -> {
                                    filterIdx = w;
                                    tombolFilter.setText(
                                            "Pilih Filter Warna (CapCut Style): "
                                                    + FILTER[w]);
                                }).show());

        p = panelBaru("Teks");
        kTeks = new EditText(this);
        kTeks.setHint("Tulis teks watermark...");
        kTeks.setContentDescription("Kolom teks watermark");
        p.addView(kTeks);
        tombolPosisi = Ui.tombol(this, p, "Posisi Teks: " + POSISI_TEKS[posisiTeksIdx],
                v -> new AlertDialog.Builder(this).setTitle("Posisi Teks")
                        .setItems(POSISI_TEKS, (d, w) -> {
                            posisiTeksIdx = w;
                            tombolPosisi.setText("Posisi Teks: " + POSISI_TEKS[w]);
                        }).show());
        tombolWarnaTeks = Ui.tombol(this, p,
                "Warna Teks: " + NAMA_WARNA_TEKS[warnaTeksIdx], v ->
                        new AlertDialog.Builder(this).setTitle("Warna Teks")
                                .setItems(NAMA_WARNA_TEKS, (d, w) -> {
                                    warnaTeksIdx = w;
                                    tombolWarnaTeks.setText(
                                            "Warna Teks: " + NAMA_WARNA_TEKS[w]);
                                }).show());

        p = panelBaru("Kecepatan");
        kKecepatan = Ui.kolom(this, p, "Kecepatan Video", "1.0", "kali", null);

        p = panelBaru("Volume");
        kVolume = Ui.kolom(this, p, "Volume Audio", "100", "persen", null);

        p = panelBaru("Efek");
        tombolEfekVisual = Ui.tombol(this, p, "Efek Visual: " + EFEK_VISUAL[efekIdx],
                v -> new AlertDialog.Builder(this).setTitle("Efek Visual")
                        .setItems(EFEK_VISUAL, (d, w) -> {
                            efekIdx = w;
                            tombolEfekVisual.setText("Efek Visual: "
                                    + EFEK_VISUAL[w]);
                        }).show());
        tombolSfx = Ui.tombol(this, p, "Efek Suara (SFX): " + SFX[sfxIdx], v ->
                new AlertDialog.Builder(this).setTitle("Efek Suara (SFX)")
                        .setItems(SFX, (d, w) -> {
                            sfxIdx = w;
                            tombolSfx.setText("Efek Suara (SFX): " + SFX[w]);
                        }).show());
    }
    String labelPilihan(String nama, boolean terpilih) {
        return terpilih ? "✓ " + nama : nama;
    }
    void segarkanRasio() {
        for (int i = 0; i < RASIO.length; i++) {
            tombolRasio[i].setText(labelPilihan(RASIO[i], i == rasioIdx));
            tombolRasio[i].setContentDescription(RASIO[i]
                    + (i == rasioIdx ? ", terpilih" : ""));
        }
    }

    // ---------- pemilih berkas ----------
    void pilih(int kode, String tipe, boolean banyak) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType(tipe);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (banyak) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, kode);
    }
    File salinUri(Uri uri, String namaCache) throws Exception {
        File tujuan = new File(getCacheDir(), namaCache);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream o = new FileOutputStream(tujuan)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
        return tujuan;
    }
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        new Thread(() -> {
            try {
                if (req == 50 && data.getData() != null) {
                    sumber = salinUri(data.getData(), "video-sumber.mp4");
                    pakaiSlideshow = false;
                    runOnUiThread(this::segarkanInfoVideo);
                } else if (req == 51) {
                    List<Uri> daftar = new ArrayList<>();
                    ClipData clip = data.getClipData();
                    if (clip != null) {
                        for (int i = 0; i < clip.getItemCount(); i++)
                            daftar.add(clip.getItemAt(i).getUri());
                    } else if (data.getData() != null) daftar.add(data.getData());
                    gambarSlideshow.clear();
                    pakaiSlideshow = true;
                    for (int i = 0; i < daftar.size(); i++)
                        gambarSlideshow.add(salinUri(daftar.get(i),
                                "slideshow-" + i + ".img"));
                    runOnUiThread(() -> {
                        infoGambar.setText(gambarSlideshow.size()
                                + " gambar slideshow dipilih");
                        info.setText(gambarSlideshow.size()
                                + " gambar slideshow, siap diekspor jadi video");
                        Ui.toast(this, gambarSlideshow.size() + " gambar dipilih");
                    });
                } else if (req == 52 && data.getData() != null) {
                    String mime = getContentResolver().getType(data.getData());
                    String ext = mime != null && mime.contains("wav") ? ".wav"
                            : mime != null && mime.contains("mpeg") ? ".mp3" : ".m4a";
                    audioLatar = salinUri(data.getData(), "audio-latar" + ext);
                    runOnUiThread(() -> {
                        infoAudio.setText("Audio latar dipilih");
                        Ui.toast(this, "Audio latar dipilih");
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this, "Gagal: " + e.getMessage()));
            }
        }).start();
    }
    void segarkanInfoVideo() {
        if (sumber == null) return;
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(sumber.getAbsolutePath());
            String dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            String w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            r.release();
            String ket = "Video " + sumber.getName() + ", " + w + " kali " + h
                    + ", " + (Long.parseLong(dur) / 1000) + " detik";
            info.setText(ket);
            infoVideo.setText(ket);
            pratinjau.setVideoPath(sumber.getAbsolutePath());
            pratinjau.setContentDescription("Pratinjau " + ket);
        } catch (Exception e) {
            info.setText("Video " + sumber.getName());
            infoVideo.setText("Video " + sumber.getName());
            pratinjau.setVideoPath(sumber.getAbsolutePath());
        }
    }
    boolean adaVideo() {
        if (sumber == null) { Ui.toast(this, "Pilih video dulu"); return false; }
        return true;
    }
    void putarHasil() {
        File putar = hasilTerakhir != null && hasilTerakhir.exists()
                ? hasilTerakhir : sumber;
        if (putar == null) {
            Ui.toast(this, gambarSlideshow.isEmpty()
                    ? "Belum ada media dipilih"
                    : "Slideshow belum diekspor, ketuk Ekspor Video dulu");
            return;
        }
        pratinjau.setVideoPath(putar.getAbsolutePath());
        pratinjau.start();
        Ui.toast(this, "Memutar " + putar.getName());
    }

    // ---------- alat lanjutan & dialog ekspor ----------
    void dialogAlatLanjutan() {
        String[] alat = {"Potong Video (Trim)", "Hapus Suara (Mute)",
                "Percepat Video 2x", "Jadikan GIF"};
        new AlertDialog.Builder(this).setTitle("Alat Video Lanjutan")
                .setItems(alat, (d, w) -> {
                    if (w == 0) dialogTrim();
                    else if (w == 1) {
                        muteAktif = true; segarkanSaklar();
                        Ui.toast(this, "Mute Aktif");
                    } else if (w == 2) {
                        kKecepatan.setText("2.0");
                        Ui.toast(this, "Kecepatan video 2x, berlaku saat ekspor");
                    } else {
                        gifAktif = true; segarkanSaklar();
                        Ui.toast(this, "Mode GIF Aktif");
                    }
                }).show();
    }
    static String formatJam(double detik) {
        long s = Math.max(0, Math.round(detik));
        return String.format(Locale.US, "%02d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }
    static double parseJam(String teks) {
        if (teks == null) return -1;
        teks = teks.trim();
        if (teks.isEmpty()) return -1;
        String[] bagian = teks.split(":");
        double hasil = 0;
        for (String b : bagian) hasil = hasil * 60 + Double.parseDouble(b.trim());
        return hasil;
    }
    void dialogTrim() {
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(48, 24, 48, 0);
        TextView t1 = new TextView(this);
        t1.setText("Mulai (JJ:MM:DD)");
        isi.addView(t1);
        EditText eMulai = new EditText(this);
        eMulai.setText(formatJam(trimMulaiDetik));
        eMulai.setContentDescription("Kolom mulai potong, format jam menit detik");
        isi.addView(eMulai);
        TextView t2 = new TextView(this);
        t2.setText("Selesai (JJ:MM:DD, kosong = sampai habis)");
        isi.addView(t2);
        EditText eSelesai = new EditText(this);
        if (trimSelesaiDetik > 0) eSelesai.setText(formatJam(trimSelesaiDetik));
        eSelesai.setContentDescription("Kolom selesai potong, format jam menit detik");
        isi.addView(eSelesai);
        new AlertDialog.Builder(this).setTitle("Potong Video (Trim)")
                .setView(isi)
                .setPositiveButton("Simpan", (d, w) -> {
                    try {
                        double mulai = parseJam(eMulai.getText().toString());
                        double selesai = parseJam(eSelesai.getText().toString());
                        if (mulai < 0) mulai = 0;
                        if (selesai > 0 && selesai <= mulai) {
                            Ui.toast(this, "Selesai harus sesudah mulai");
                            return;
                        }
                        trimMulaiDetik = mulai;
                        trimSelesaiDetik = selesai;
                        Ui.toast(this, "Potongan " + formatJam(mulai) + " sampai "
                                + (selesai > 0 ? formatJam(selesai) : "habis")
                                + ", berlaku saat ekspor");
                    } catch (Exception e) {
                        Ui.toast(this, "Format waktu salah, contoh 00:01:30");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }
    void dialogEkspor() {
        if (sumber == null && gambarSlideshow.isEmpty()) {
            Ui.toast(this, "Pilih video atau gambar slideshow dulu");
            return;
        }
        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(48, 24, 48, 0);
        Button bResolusi = new Button(this);
        bResolusi.setText("Resolusi: " + RESOLUSI[resolusiIdx]);
        bResolusi.setOnClickListener(v -> {
            resolusiIdx = (resolusiIdx + 1) % RESOLUSI.length;
            bResolusi.setText("Resolusi: " + RESOLUSI[resolusiIdx]);
        });
        isi.addView(bResolusi);
        Button bFps = new Button(this);
        bFps.setText("FPS: " + fpsEkspor);
        bFps.setOnClickListener(v -> {
            fpsEkspor = fpsEkspor == 30 ? 60 : 30;
            bFps.setText("FPS: " + fpsEkspor);
        });
        isi.addView(bFps);
        new AlertDialog.Builder(this).setTitle("Pengaturan Ekspor Video")
                .setView(isi)
                .setPositiveButton("Mulai Ekspor", (d, w) -> mulaiEksporUtama())
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------- ambil suara / gambar ----------
    void ambilSuara() {
        if (!adaVideo()) return;
        new AlertDialog.Builder(this).setTitle("Ambil Suara")
                .setItems(new String[]{"MP3", "WAV"}, (d, w) -> {
                    boolean mp3 = w == 0;
                    Ui.toast(this, "Mengambil suara...");
                    new Thread(() -> {
                        try {
                            DekoderAudio.Hasil h = DekoderAudio.dekode(sumber);
                            File tujuan = berkasUnik(folderHasil("Ambil_Suara"),
                                    "SUARA_", mp3 ? "mp3" : "wav");
                            byte[] data = mp3
                                    ? MesinMp3.enkode(h.pcm, h.fs, 128)
                                    : MesinBerkas.tulisWav(h.pcm, h.fs, 16);
                            try (OutputStream o = new FileOutputStream(tujuan)) {
                                o.write(data);
                            }
                            runOnUiThread(() -> {
                                Ui.toast(this, "Suara tersimpan di "
                                        + "PlaProjects/Ambil_Suara/"
                                        + tujuan.getName());
                                Ui.nadaSelesai(this);
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> Ui.toast(this,
                                    "Ambil suara gagal: " + e.getMessage()));
                        }
                    }).start();
                }).show();
    }
    void ambilGambar() {
        if (!adaVideo()) return;
        EditText e = new EditText(this);
        e.setText("0");
        e.setHint("Detik ke berapa");
        e.setContentDescription("Kolom detik pengambilan gambar");
        new AlertDialog.Builder(this).setTitle("Ambil Gambar pada Detik")
                .setView(e)
                .setPositiveButton("Ambil", (d, w) -> {
                    double detik;
                    try { detik = Double.parseDouble(
                            e.getText().toString().replace(',', '.')); }
                    catch (Exception ex) { detik = 0; }
                    final double dtk = Math.max(0, detik);
                    new Thread(() -> {
                        MediaMetadataRetriever r = new MediaMetadataRetriever();
                        try {
                            r.setDataSource(sumber.getAbsolutePath());
                            Bitmap bmp = r.getFrameAtTime((long) (dtk * 1000000),
                                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                            if (bmp == null) throw new Exception(
                                    "bingkai tidak ditemukan pada detik itu");
                            File tujuan = berkasUnik(folderHasil("Ambil_Gambar"),
                                    "GAMBAR_", "jpg");
                            try (OutputStream o = new FileOutputStream(tujuan)) {
                                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 92, o))
                                    throw new Exception("gagal menulis JPG");
                            }
                            runOnUiThread(() -> {
                                Ui.toast(this, "Gambar tersimpan di "
                                        + "PlaProjects/Ambil_Gambar/"
                                        + tujuan.getName());
                                Ui.nadaSelesai(this);
                            });
                        } catch (Exception ex) {
                            runOnUiThread(() -> Ui.toast(this,
                                    "Ambil gambar gagal: " + ex.getMessage()));
                        } finally {
                            try { r.release(); } catch (Exception ignored) {}
                        }
                    }).start();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------- folder & nama hasil ----------
    static File folderHasil(String sub) {
        File f = new File(new File(Environment.getExternalStorageDirectory(),
                "PlaProjects"), sub);
        f.mkdirs();
        return f;
    }
    static File berkasUnik(File folder, String awalan, String ekstensi) {
        String cap = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(new Date());
        File f = new File(folder, awalan + cap + "." + ekstensi);
        int i = 1;
        while (f.exists()) {
            f = new File(folder, awalan + cap + "_" + i + "." + ekstensi);
            i++;
        }
        return f;
    }

    // ---------- pintu masuk ekspor ----------
    void mulaiEksporUtama() {
        int tinggi = RESOLUSI_TINGGI[resolusiIdx];
        int lebar = (int) Math.round(tinggi * RASIO_NILAI[rasioIdx][0]
                / RASIO_NILAI[rasioIdx][1]);
        if (lebar > 1920) { tinggi = tinggi * 1920 / lebar; lebar = 1920; }
        lebar = genap(lebar); tinggi = genap(tinggi);
        if (gifAktif) {
            if (lebar > 480) { tinggi = genap(tinggi * 480 / lebar); lebar = 480; }
            File tujuan = berkasUnik(folderHasil("Edit_Video"), "EDIT_VIDEO_", "gif");
            jalankanEkspor(tujuan, lebar, tinggi, 10, true, false, true);
        } else {
            File tujuan = berkasUnik(folderHasil("Edit_Video"), "EDIT_VIDEO_", "mp4");
            jalankanEkspor(tujuan, lebar, tinggi, fpsEkspor, true, false, false);
        }
    }
    void kompresVideo() {
        if (!adaVideo()) return;
        int[] ukuran = ukuranSumber();
        int tinggi = 480;
        int lebar = genap(ukuran[0] * tinggi / Math.max(1, ukuran[1]));
        File tujuan = berkasUnik(folderHasil("Kompres_Video"), "KOMPRES_", "mp4");
        jalankanEkspor(tujuan, lebar, tinggi, 30, false, false, false);
    }
    void putarVideo90() {
        if (!adaVideo()) return;
        int[] ukuran = ukuranSumber();
        int lebar = genap(Math.min(1280, ukuran[1]));
        int tinggi = genap(lebar * ukuran[0] / Math.max(1, ukuran[1]));
        File tujuan = berkasUnik(folderHasil("Putar_Video"), "PUTAR_", "mp4");
        jalankanEkspor(tujuan, lebar, tinggi, 30, false, true, false);
    }
    int[] ukuranSumber() {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(sumber.getAbsolutePath());
            int w = Integer.parseInt(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = Integer.parseInt(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String rot = r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if ("90".equals(rot) || "270".equals(rot)) { int t = w; w = h; h = t; }
            return new int[]{Math.max(2, w), Math.max(2, h)};
        } catch (Exception e) {
            return new int[]{1280, 720};
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }
    static int genap(int v) { return Math.max(2, v / 2 * 2); }
    double durasiSumberDetik() {
        if (sumber == null) return 0;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(sumber.getAbsolutePath());
            return Long.parseLong(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION)) / 1000.0;
        } catch (Exception e) {
            return 0;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    /**
     * Ekspor satu pekerjaan: video sumber atau slideshow gambar.
     * lengkap=true memakai semua setelan panel (trim, kecepatan, balik,
     * mute, warna, filter, efek, teks, volume, SFX); lengkap=false
     * polos untuk Kompres dan Putar Video.
     */
    void jalankanEkspor(File tujuan, int lebar, int tinggi, int fps,
                        boolean lengkap, boolean putar90, boolean gif) {
        Ui.toast(this, gif ? "Membuat GIF..." : "Mengekspor video...");
        final Setelan setelan = ambilSetelan(); // dibaca di utas tampilan
        new Thread(() -> {
            String catatan = null;
            try {
                PenyediaBingkai penyedia = buatPenyedia(lebar, tinggi, fps,
                        lengkap, putar90, setelan);
                if (gif) {
                    tulisGif(penyedia, tujuan);
                } else {
                    File videoTemp = new File(getCacheDir(), "ekspor-video.mp4");
                    encodeVideo(penyedia, videoTemp, fps);
                    AudioHasil audio = buatAudio(penyedia.durasiKeluarDetik,
                            lengkap, setelan);
                    catatan = audio.catatan;
                    if (audio.pcm != null && audio.pcm.length > 0) {
                        File audioTemp = new File(getCacheDir(), "ekspor-audio.m4a");
                        DekoderAudio.encodeM4a(audio.pcm, audio.fs, 128000,
                                audioTemp);
                        gabungTrek(videoTemp, audioTemp, tujuan);
                    } else {
                        salinBerkas(videoTemp, tujuan);
                    }
                }
                if (tujuan.length() <= 0) throw new Exception("hasil kosong");
                hasilTerakhir = tujuan;
                final String cat = catatan;
                runOnUiThread(() -> {
                    Ui.toast(this, "Tersimpan di PlaProjects/"
                            + tujuan.getParentFile().getName() + "/"
                            + tujuan.getName()
                            + (cat != null ? ". " + cat : ""));
                    Ui.nadaSelesai(this);
                    if (!gif) pratinjau.setVideoPath(tujuan.getAbsolutePath());
                });
            } catch (OutOfMemoryError e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Memori tidak cukup, turunkan resolusi ekspor"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Ekspor gagal: " + e.getMessage()));
            }
        }).start();
    }
    static void salinBerkas(File dari, File ke) throws Exception {
        try (InputStream in = new FileInputStream(dari);
             OutputStream o = new FileOutputStream(ke)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
    }

    // ---------- penyedia bingkai ekspor ----------
    static class Setelan {
        double kecerahan = 100, kontras = 100, saturasi = 100;
        double kecepatan = 1.0, volume = 100, durasiPerGambar = 3;
        String teks = "";
    }
    Setelan ambilSetelan() {
        Setelan s = new Setelan();
        s.kecerahan = jepit(Ui.nilai(kKecerahan, 100), 0, 200);
        s.kontras = jepit(Ui.nilai(kKontras, 100), 0, 200);
        s.saturasi = jepit(Ui.nilai(kSaturasi, 100), 0, 200);
        s.kecepatan = jepit(Ui.nilai(kKecepatan, 1.0), 0.1, 8);
        s.volume = jepit(Ui.nilai(kVolume, 100), 0, 300);
        s.durasiPerGambar = jepit(Ui.nilai(kDurasi, 3), 0.2, 60);
        s.teks = kTeks.getText().toString().trim();
        return s;
    }
    double kecepatanEfektif(Setelan s, boolean lengkap) {
        if (!lengkap) return 1.0;
        double k = s.kecepatan;
        if (efekIdx == 8) k *= 0.5;       // Slow Motion
        else if (efekIdx == 9) k *= 4.0;  // Time-lapse
        return Math.max(0.05, k);
    }

    abstract class PenyediaBingkai {
        int lebar, tinggi, fps;
        long totalBingkai;
        double durasiKeluarDetik;
        abstract Bitmap bingkai(long indeks) throws Exception;
        void tutup() {}
    }

    PenyediaBingkai buatPenyedia(int lebar, int tinggi, int fps, boolean lengkap,
                                 boolean putar90, Setelan s) throws Exception {
        boolean slideshow = lengkap && pakaiSlideshow && !gambarSlideshow.isEmpty();
        if (slideshow) {
            final List<File> daftar = new ArrayList<>(gambarSlideshow);
            final Bitmap[] cache = new Bitmap[daftar.size()];
            PenyediaBingkai p = new PenyediaBingkai() {
                Bitmap bingkai(long indeks) throws Exception {
                    double perGambar = s.durasiPerGambar;
                    int gi = (int) Math.min(daftar.size() - 1,
                            indeks / (double) fps / perGambar);
                    if (balikAktif) gi = daftar.size() - 1 - gi; // Reverse
                    if (cache[gi] == null) {
                        Bitmap mentah = dekodeGambarBerkas(daftar.get(gi), 1600);
                        if (mentah == null) throw new Exception(
                                "gambar slideshow tidak terbaca");
                        cache[gi] = olahBingkai(mentah, lebar, tinggi, true,
                                false, s);
                    }
                    return cache[gi];
                }
            };
            p.lebar = lebar; p.tinggi = tinggi; p.fps = fps;
            p.durasiKeluarDetik = daftar.size() * s.durasiPerGambar;
            p.totalBingkai = Math.max(1, Math.round(p.durasiKeluarDetik * fps));
            return p;
        }
        if (sumber == null) throw new Exception("tidak ada video sumber");
        final MediaMetadataRetriever r = new MediaMetadataRetriever();
        r.setDataSource(sumber.getAbsolutePath());
        long durasiMs = Long.parseLong(r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION));
        final long mulaiUs = lengkap ? (long) (trimMulaiDetik * 1000000) : 0;
        long akhirUs = durasiMs * 1000;
        if (lengkap && trimSelesaiDetik > 0)
            akhirUs = Math.min(akhirUs, (long) (trimSelesaiDetik * 1000000));
        if (akhirUs <= mulaiUs) { r.release(); throw new Exception(
                "potongan video kosong"); }
        final long akhirTetap = akhirUs;
        final double kecepatan = kecepatanEfektif(s, lengkap);
        final boolean balik = lengkap && balikAktif;
        final Bitmap[] terakhir = new Bitmap[1];
        PenyediaBingkai p = new PenyediaBingkai() {
            Bitmap bingkai(long indeks) {
                double keluarDetik = indeks / (double) fps;
                long waktuSumberUs = balik
                        ? akhirTetap - (long) (keluarDetik * kecepatan * 1000000)
                        : mulaiUs + (long) (keluarDetik * kecepatan * 1000000);
                waktuSumberUs = Math.max(0, Math.min(akhirTetap - 1, waktuSumberUs));
                Bitmap mentah = r.getFrameAtTime(waktuSumberUs,
                        MediaMetadataRetriever.OPTION_CLOSEST);
                if (mentah == null) {
                    if (terakhir[0] != null) return terakhir[0];
                    mentah = Bitmap.createBitmap(lebar, tinggi,
                            Bitmap.Config.ARGB_8888);
                    return mentah;
                }
                Bitmap hasil = olahBingkai(mentah, lebar, tinggi, lengkap,
                        putar90, s);
                terakhir[0] = hasil;
                return hasil;
            }
            void tutup() { try { r.release(); } catch (Exception ignored) {} }
        };
        p.lebar = lebar; p.tinggi = tinggi; p.fps = fps;
        p.durasiKeluarDetik = (akhirTetap - mulaiUs) / 1000000.0 / kecepatan;
        if (p.durasiKeluarDetik > 1800) {
            r.release();
            throw new Exception("video lebih dari 30 menit, potong dulu "
                    + "lewat Alat Video Lanjutan");
        }
        p.totalBingkai = Math.max(1, Math.round(p.durasiKeluarDetik * fps));
        return p;
    }
    static Bitmap dekodeGambarBerkas(File f, int maksSisi) {
        BitmapFactory.Options batas = new BitmapFactory.Options();
        batas.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), batas);
        if (batas.outWidth <= 0) return null;
        int sampel = 1;
        while (Math.max(batas.outWidth, batas.outHeight) / (sampel * 2) >= maksSisi)
            sampel *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sampel;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
    }

    /** Potong tengah ke rasio tujuan / putar 90, lalu warna+filter+efek+teks. */
    Bitmap olahBingkai(Bitmap mentah, int lebar, int tinggi, boolean lengkap,
                       boolean putar90, Setelan s) {
        Bitmap keluar = Bitmap.createBitmap(lebar, tinggi, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(keluar);
        if (putar90) {
            Matrix m = new Matrix();
            m.postRotate(90);
            float skala = Math.max(lebar / (float) mentah.getHeight(),
                    tinggi / (float) mentah.getWidth());
            m.postScale(skala, skala);
            m.postTranslate(lebar / 2f, tinggi / 2f);
            // titik tengah sumber dipindah ke titik tengah tujuan
            Matrix geser = new Matrix();
            geser.postTranslate(-mentah.getWidth() / 2f, -mentah.getHeight() / 2f);
            geser.postConcat(m);
            c.drawBitmap(mentah, geser, new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            double rasioTujuan = lebar / (double) tinggi;
            double rasioSumber = mentah.getWidth() / (double) mentah.getHeight();
            Rect sumberRect;
            if (rasioSumber > rasioTujuan) {
                int w = (int) (mentah.getHeight() * rasioTujuan);
                int x = (mentah.getWidth() - w) / 2;
                sumberRect = new Rect(x, 0, x + w, mentah.getHeight());
            } else {
                int h = (int) (mentah.getWidth() / rasioTujuan);
                int y = (mentah.getHeight() - h) / 2;
                sumberRect = new Rect(0, y, mentah.getWidth(), y + h);
            }
            c.drawBitmap(mentah, sumberRect, new Rect(0, 0, lebar, tinggi),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
        }
        if (!lengkap) return keluar;
        boolean warnaBerubah = s.kecerahan != 100 || s.kontras != 100
                || s.saturasi != 100;
        if (warnaBerubah || filterIdx != 0 || (efekIdx >= 1 && efekIdx <= 7)) {
            int[] px = new int[lebar * tinggi];
            keluar.getPixels(px, 0, lebar, 0, 0, lebar, tinggi);
            if (warnaBerubah) {
                px = MesinBerkas.terangKontras(px, (s.kecerahan - 100) * 1.27,
                        s.kontras / 100.0);
                if (s.saturasi != 100) px = saturasiPiksel(px, s.saturasi / 100.0);
            }
            px = filterVideo(px, lebar, tinggi, filterIdx);
            px = efekVideo(px, lebar, tinggi, efekIdx);
            keluar.setPixels(px, 0, lebar, 0, 0, lebar, tinggi);
        }
        if (!s.teks.isEmpty()) gambarWatermark(keluar, s.teks);
        return keluar;
    }
    void gambarWatermark(Bitmap bmp, String teks) {
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(NILAI_WARNA_TEKS[warnaTeksIdx]);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        float ukuran = Math.max(18f, bmp.getHeight() / 14f);
        p.setTextSize(ukuran);
        while (p.measureText(teks) > bmp.getWidth() * 0.92f && ukuran > 10f) {
            ukuran *= 0.9f;
            p.setTextSize(ukuran);
        }
        int bayangan = NILAI_WARNA_TEKS[warnaTeksIdx] == 0xFF000000
                ? 0xFFFFFFFF : 0xFF000000;
        p.setShadowLayer(ukuran / 12f, 0, 0, bayangan);
        int kolom = posisiTeksIdx % 3, baris = posisiTeksIdx / 3;
        float pad = bmp.getWidth() * 0.03f;
        float x;
        if (kolom == 0) { p.setTextAlign(Paint.Align.LEFT); x = pad; }
        else if (kolom == 1) { p.setTextAlign(Paint.Align.CENTER); x = bmp.getWidth() / 2f; }
        else { p.setTextAlign(Paint.Align.RIGHT); x = bmp.getWidth() - pad; }
        Paint.FontMetrics fm = p.getFontMetrics();
        float y;
        if (baris == 0) y = pad - fm.ascent;
        else if (baris == 1) y = bmp.getHeight() / 2f - (fm.ascent + fm.descent) / 2f;
        else y = bmp.getHeight() - pad - fm.descent;
        c.drawText(teks, x, y, p);
    }

    // ---------- piksel video ----------
    static double jepit(double v, double min, double maks) {
        return Math.max(min, Math.min(maks, v));
    }
    static int jepit255(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v)));
    }
    interface UbahPiksel { int ubah(int r, int g, int b, int x, int y); }
    static int[] petakan(int[] px, int w, int h, UbahPiksel u) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                out[y * w + x] = (p & 0xFF000000)
                        | (u.ubah((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF, x, y)
                                & 0xFFFFFF);
            }
        return out;
    }
    static int rgb(double r, double g, double b) {
        return (jepit255(r) << 16) | (jepit255(g) << 8) | jepit255(b);
    }
    static double abu(int r, int g, int b) { return 0.299 * r + 0.587 * g + 0.114 * b; }
    static int[] saturasiPiksel(int[] px, double faktor) {
        return petakan(px, px.length, 1, (r, g, b, x, y) -> {
            double a = abu(r, g, b);
            return rgb(a + (r - a) * faktor, a + (g - a) * faktor,
                    a + (b - a) * faktor);
        });
    }
    static int[] posterize(int[] px, int tingkat) {
        return petakan(px, px.length, 1, (r, g, b, x, y) -> rgb(
                Math.round(r / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1),
                Math.round(g / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1),
                Math.round(b / 255.0 * (tingkat - 1)) * 255.0 / (tingkat - 1)));
    }
    static int[] vignette(int[] px, int w, int h, double kuat) {
        double cx = w / 2.0, cy = h / 2.0;
        double maks = Math.sqrt(cx * cx + cy * cy);
        return petakan(px, w, h, (r, g, b, x, y) -> {
            double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy)) / maks;
            double f = 1 - kuat * d * d;
            return rgb(r * f, g * f, b * f);
        });
    }
    static int[] hitamPutih(int[] px, int w, int h) {
        return petakan(px, w, h, (r, g, b, x, y) -> {
            int a = jepit255(abu(r, g, b)); return rgb(a, a, a);
        });
    }
    static int[] sepia(int[] px, int w, int h) {
        return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                r * 0.393 + g * 0.769 + b * 0.189,
                r * 0.349 + g * 0.686 + b * 0.168,
                r * 0.272 + g * 0.534 + b * 0.131));
    }
    static int[] vintage(int[] px, int w, int h) {
        int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                (r * 0.6 + g * 0.4) * 0.95 + 18,
                (r * 0.3 + g * 0.6 + b * 0.1) * 0.9 + 12,
                (g * 0.3 + b * 0.6) * 0.8 + 5));
        return vignette(s, w, h, 0.45);
    }
    static int[] invert(int[] px, int w, int h) {
        return petakan(px, w, h, (r, g, b, x, y) -> rgb(255 - r, 255 - g, 255 - b));
    }
    /** Filter CapCut Style ringkas, per piksel sungguhan. */
    static int[] filterVideo(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 0: return px; // Normal
            case 1: return vintage(px, w, h);
            case 2: return sepia(px, w, h);
            case 3: return hitamPutih(px, w, h); // Black & White
            case 4: { // HDR aproksimasi
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        kurvaS(r), kurvaS(g), kurvaS(b)));
                return saturasiPiksel(s, 1.35);
            }
            case 5: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.15 + b * 0.25, g * 0.75 + b * 0.2,
                    b * 1.25 + r * 0.2)); // Cyberpunk
            case 6: return saturasiPiksel(posterize(
                    MesinBerkas.terangKontras(px, 18, 1.15), 8), 1.7); // Neon
            case 7: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.85 + 32, g * 0.8 + 24, b * 0.7 + 28)); // Retro
            case 8: { // Cinematic: teal-oranye, kontras lembut
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 1.08 + 6, g * 1.0, b * 0.92 + 14));
                return vignette(saturasiPiksel(s, 0.9), w, h, 0.35);
            }
            case 9: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 0.88, g * 0.97, b * 1.18 + 8)); // Cold
            case 10: return petakan(px, w, h, (r, g, b, x, y) -> rgb(
                    r * 1.16 + 10, g * 1.02, b * 0.82)); // Warm
            case 11: { // Fade
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.78 + 42, g * 0.78 + 42, b * 0.78 + 42));
                return saturasiPiksel(s, 0.75);
            }
            case 12: return saturasiPiksel(
                    MesinBerkas.terangKontras(px, -28, 1.45), 0.8); // Dramatic
            case 13: { // Pastel
                int[] s = petakan(px, w, h, (r, g, b, x, y) -> rgb(
                        r * 0.72 + 64, g * 0.72 + 64, b * 0.72 + 64));
                return saturasiPiksel(s, 0.65);
            }
            case 14: { // Glitch
                int[] out = new int[px.length];
                int geser = Math.max(2, w / 60);
                for (int y = 0; y < h; y++) {
                    int s = (y / 24) % 3 == 0 ? geser * 2 : geser;
                    for (int x = 0; x < w; x++) {
                        int p = px[y * w + x];
                        int pr = px[y * w + Math.min(w - 1, x + s)];
                        int pb = px[y * w + Math.max(0, x - s)];
                        out[y * w + x] = (p & 0xFF000000)
                                | (((pr >> 16) & 0xFF) << 16)
                                | (p & 0xFF00) | (pb & 0xFF);
                    }
                }
                return out;
            }
            case 15: return invert(px, w, h);
            default: return px;
        }
    }
    static double kurvaS(int v) {
        double t = v / 255.0;
        return (t * t * (3 - 2 * t) * 0.6 + t * 0.4) * 255;
    }
    static int[] efekVideo(int[] px, int w, int h, int idx) {
        switch (idx) {
            case 1: return hitamPutih(px, w, h);
            case 2: return sepia(px, w, h);
            case 3: return vintage(px, w, h);
            case 4: return invert(px, w, h);
            case 5: return vignette(px, w, h, 0.75);
            case 6: { // Mirror
                int[] out = new int[px.length];
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        out[y * w + x] = px[y * w + (w - 1 - x)];
                return out;
            }
            case 7: { // Pixelate
                int blok = Math.max(6, Math.min(w, h) / 60);
                int[] out = new int[px.length];
                for (int by = 0; by < h; by += blok)
                    for (int bx = 0; bx < w; bx += blok) {
                        long sr = 0, sg = 0, sb = 0;
                        int n = 0;
                        for (int y = by; y < Math.min(h, by + blok); y++)
                            for (int x = bx; x < Math.min(w, bx + blok); x++) {
                                int p = px[y * w + x];
                                sr += (p >> 16) & 0xFF; sg += (p >> 8) & 0xFF;
                                sb += p & 0xFF; n++;
                            }
                        int warna = rgb(sr / (double) n, sg / (double) n,
                                sb / (double) n);
                        for (int y = by; y < Math.min(h, by + blok); y++)
                            for (int x = bx; x < Math.min(w, bx + blok); x++)
                                out[y * w + x] = (px[y * w + x] & 0xFF000000)
                                        | warna;
                    }
                return out;
            }
            default: return px; // Normal, Slow Motion, Time-lapse
        }
    }

    // ---------- encode video (mesin perkecil lama, diperluas) ----------
    void encodeVideo(PenyediaBingkai penyedia, File tujuan, int fps) throws Exception {
        int lebar = penyedia.lebar, tinggi = penyedia.tinggi;
        int bitrate = (int) jepit((double) lebar * tinggi * fps * 0.12,
                400000, 12000000);
        MediaCodec codec = null;
        boolean fleksibel = false;
        int[] formatWarna = {MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible};
        Exception gagalTerakhir = null;
        for (int f : formatWarna) {
            try {
                MediaFormat format = MediaFormat.createVideoFormat(
                        MediaFormat.MIMETYPE_VIDEO_AVC, lebar, tinggi);
                format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
                format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT, f);
                codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                fleksibel = f == MediaCodecInfo.CodecCapabilities
                        .COLOR_FormatYUV420Flexible;
                break;
            } catch (Exception e) {
                gagalTerakhir = e;
                if (codec != null) { try { codec.release(); } catch (Exception ignored) {} }
                codec = null;
            }
        }
        if (codec == null) throw new Exception("encoder H.264 tidak tersedia: "
                + (gagalTerakhir == null ? "" : gagalTerakhir.getMessage()));
        codec.start();
        MediaMuxer muxer = new MediaMuxer(tujuan.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int trekMux = -1;
        boolean muxJalan = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long terkirim = 0;
        boolean selesai = false;
        int tanpaKemajuan = 0;
        try {
            while (!selesai) {
                boolean maju = false;
                if (terkirim <= penyedia.totalBingkai) {
                    int idx = codec.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        maju = true;
                        if (terkirim == penyedia.totalBingkai) {
                            codec.queueInputBuffer(idx, 0, 0,
                                    terkirim * 1000000 / fps,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        } else {
                            Bitmap bmp = penyedia.bingkai(terkirim);
                            if (fleksibel) tulisYuvFleksibel(codec, idx, bmp);
                            else {
                                ByteBuffer buf = codec.getInputBuffer(idx);
                                buf.clear();
                                tulisYuv(bmp, buf);
                            }
                            codec.queueInputBuffer(idx, 0, lebar * tinggi * 3 / 2,
                                    terkirim * 1000000 / fps, 0);
                        }
                        terkirim++;
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trekMux = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    muxJalan = true;
                    maju = true;
                } else if (out >= 0) {
                    maju = true;
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        selesai = true;
                    ByteBuffer buf = codec.getOutputBuffer(out);
                    if (buf != null && info.size > 0 && muxJalan
                            && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        buf.position(info.offset);
                        buf.limit(info.offset + info.size);
                        muxer.writeSampleData(trekMux, buf, info);
                    }
                    codec.releaseOutputBuffer(out, false);
                }
                tanpaKemajuan = maju ? 0 : tanpaKemajuan + 1;
                if (tanpaKemajuan > 3000)
                    throw new Exception("encoder berhenti merespons");
            }
        } finally {
            penyedia.tutup();
            try { codec.stop(); } catch (Exception ignored) {}
            codec.release();
            if (muxJalan) muxer.stop();
            muxer.release();
        }
    }
    static void tulisYuv(Bitmap bmp, ByteBuffer buf) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int r = (px[i] >> 16) & 0xFF, g = (px[i] >> 8) & 0xFF, b = px[i] & 0xFF;
            buf.put((byte) jepit255(0.299 * r + 0.587 * g + 0.114 * b));
        }
        for (int y = 0; y < h; y += 2) for (int x = 0; x < w; x += 2) {
            int p = px[y * w + x];
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            buf.put((byte) jepit255(128 - 0.169 * r - 0.331 * g + 0.5 * b));
            buf.put((byte) jepit255(128 + 0.5 * r - 0.419 * g - 0.081 * b));
        }
    }
    static void tulisYuvFleksibel(MediaCodec codec, int idx, Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        Image gambar = codec.getInputImage(idx);
        if (gambar == null) return;
        Image.Plane[] bidang = gambar.getPlanes();
        ByteBuffer yBuf = bidang[0].getBuffer();
        int yBaris = bidang[0].getRowStride(), yPiksel = bidang[0].getPixelStride();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                yBuf.put(y * yBaris + x * yPiksel,
                        (byte) jepit255(0.299 * r + 0.587 * g + 0.114 * b));
            }
        for (int c = 1; c <= 2; c++) {
            ByteBuffer cBuf = bidang[c].getBuffer();
            int cBaris = bidang[c].getRowStride(), cPiksel = bidang[c].getPixelStride();
            for (int y = 0; y < h / 2; y++)
                for (int x = 0; x < w / 2; x++) {
                    int p = px[(y * 2) * w + x * 2];
                    int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                    double v = c == 1 ? 128 - 0.169 * r - 0.331 * g + 0.5 * b
                            : 128 + 0.5 * r - 0.419 * g - 0.081 * b;
                    cBuf.put(y * cBaris + x * cPiksel, (byte) jepit255(v));
                }
        }
    }
    /** Gabung trek video + audio, sampel disisipkan menurut waktu. */
    static void gabungTrek(File berkasVideo, File berkasAudio, File tujuan)
            throws Exception {
        MediaExtractor[] exs = {new MediaExtractor(), new MediaExtractor()};
        exs[0].setDataSource(berkasVideo.getAbsolutePath());
        exs[1].setDataSource(berkasAudio.getAbsolutePath());
        MediaMuxer muxer = new MediaMuxer(tujuan.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean jalan = false;
        try {
            int[][] trekMux = new int[2][];
            for (int s = 0; s < 2; s++) {
                trekMux[s] = new int[exs[s].getTrackCount()];
                for (int i = 0; i < exs[s].getTrackCount(); i++) {
                    trekMux[s][i] = muxer.addTrack(exs[s].getTrackFormat(i));
                    exs[s].selectTrack(i);
                }
            }
            muxer.start();
            jalan = true;
            ByteBuffer[] buf = {ByteBuffer.allocate(1024 * 1024),
                    ByteBuffer.allocate(1024 * 1024)};
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean[] habis = {false, false};
            while (!habis[0] || !habis[1]) {
                int pilihSumber;
                if (habis[0]) pilihSumber = 1;
                else if (habis[1]) pilihSumber = 0;
                else pilihSumber = exs[0].getSampleTime() <= exs[1].getSampleTime()
                        ? 0 : 1;
                MediaExtractor ex = exs[pilihSumber];
                int trek = ex.getSampleTrackIndex();
                if (trek < 0) { habis[pilihSumber] = true; continue; }
                buf[pilihSumber].clear();
                int n = ex.readSampleData(buf[pilihSumber], 0);
                if (n < 0) { habis[pilihSumber] = true; continue; }
                info.offset = 0;
                info.size = n;
                info.presentationTimeUs = Math.max(0, ex.getSampleTime());
                info.flags = ex.getSampleFlags();
                muxer.writeSampleData(trekMux[pilihSumber][trek],
                        buf[pilihSumber], info);
                ex.advance();
            }
        } finally {
            if (jalan) muxer.stop();
            muxer.release();
            exs[0].release();
            exs[1].release();
        }
    }

    // ---------- audio ekspor + SFX sintesis ----------
    static class AudioHasil {
        float[] pcm;
        int fs = 44100;
        String catatan;
    }
    AudioHasil buatAudio(double durasiKeluarDetik, boolean lengkap, Setelan s) {
        AudioHasil hasil = new AudioHasil();
        boolean slideshow = lengkap && pakaiSlideshow && !gambarSlideshow.isEmpty();
        float[] dasar = null;
        if (durasiKeluarDetik > 600) {
            hasil.catatan = "Audio dilewati karena lebih dari 10 menit";
            return hasil;
        }
        try {
            if (lengkap && muteAktif) {
                dasar = null;
            } else if (slideshow) {
                if (audioLatar != null) {
                    DekoderAudio.Hasil h = DekoderAudio.dekode(audioLatar);
                    hasil.fs = h.fs;
                    int frameKeluar = (int) (durasiKeluarDetik * h.fs);
                    int frameSumber = Math.max(1, h.pcm.length / 2);
                    dasar = new float[frameKeluar * 2];
                    for (int i = 0; i < frameKeluar; i++) {
                        int j = (i % frameSumber) * 2;
                        dasar[i * 2] = h.pcm[j];
                        dasar[i * 2 + 1] = h.pcm[j + 1];
                    }
                }
            } else if (sumber != null && durasiSumberDetik() > 900) {
                // DekoderAudio membaca seluruh trek ke memori; video sangat
                // panjang dilewati audionya agar tidak kehabisan memori.
                hasil.catatan = "Audio dilewati karena video lebih dari 15 menit";
            } else if (sumber != null) {
                DekoderAudio.Hasil h = DekoderAudio.dekode(sumber);
                hasil.fs = h.fs;
                if (lengkap) {
                    int frameSumber = h.pcm.length / 2;
                    int mulai = (int) Math.min(frameSumber,
                            trimMulaiDetik * h.fs);
                    int akhir = trimSelesaiDetik > 0
                            ? (int) Math.min(frameSumber, trimSelesaiDetik * h.fs)
                            : frameSumber;
                    if (akhir < mulai) akhir = mulai;
                    double kecepatan = kecepatanEfektif(s, true);
                    int frameKeluar = Math.max(0,
                            (int) ((akhir - mulai) / kecepatan));
                    dasar = new float[frameKeluar * 2];
                    for (int i = 0; i < frameKeluar; i++) {
                        double posisi = balikAktif
                                ? akhir - 1 - i * kecepatan
                                : mulai + i * kecepatan;
                        int j = (int) Math.max(0, Math.min(frameSumber - 1, posisi));
                        int j2 = Math.min(frameSumber - 1, j + 1);
                        double frac = posisi - Math.floor(posisi);
                        for (int c = 0; c < 2; c++)
                            dasar[i * 2 + c] = (float) (h.pcm[j * 2 + c] * (1 - frac)
                                    + h.pcm[j2 * 2 + c] * frac);
                    }
                } else {
                    dasar = h.pcm;
                }
            }
        } catch (Exception e) {
            hasil.catatan = "Audio sumber tidak terbaca, hasil tanpa suara";
            dasar = null;
        }
        if (dasar != null && lengkap) {
            double volume = s.volume / 100.0;
            if (volume != 1.0)
                for (int i = 0; i < dasar.length; i++)
                    dasar[i] = (float) jepit(dasar[i] * volume, -1, 1);
        }
        if (lengkap && sfxIdx > 0) {
            int frameKeluar = (int) (durasiKeluarDetik * hasil.fs);
            float[] sfx = buatSfx(sfxIdx, hasil.fs, frameKeluar);
            if (dasar == null) {
                dasar = sfx;
            } else {
                int frameDasar = dasar.length / 2;
                int frameTotal = Math.max(frameDasar, frameKeluar);
                float[] campur = new float[frameTotal * 2];
                System.arraycopy(dasar, 0, campur, 0, dasar.length);
                for (int i = 0; i < Math.min(frameTotal, frameKeluar) * 2; i++)
                    campur[i] = (float) jepit(campur[i] + sfx[i], -1, 1);
                dasar = campur;
            }
        }
        hasil.pcm = dasar;
        return hasil;
    }
    /** SFX disintesis sendiri dari nol, stereo. */
    static float[] buatSfx(int idx, int fs, int frame) {
        float[] out = new float[frame * 2];
        boolean samaKeduaKanal = idx != 2 && idx != 3; // hujan/angin beda kanal
        float[] kiri = sfxMono(idx, fs, frame, 12345);
        float[] kanan = samaKeduaKanal ? kiri : sfxMono(idx, fs, frame, 67890);
        for (int i = 0; i < frame; i++) {
            out[i * 2] = kiri[i];
            out[i * 2 + 1] = kanan[i];
        }
        return out;
    }
    static float[] sfxMono(int idx, int fs, int frame, long benih) {
        float[] out = new float[frame];
        Random acak = new Random(benih);
        double rendah = 0, rendah2 = 0, fase = 0;
        for (int i = 0; i < frame; i++) {
            double t = i / (double) fs;
            double derau = acak.nextDouble() * 2 - 1;
            double v = 0;
            switch (idx) {
                case 1: { // Tepuk Tangan: letupan derau berulang
                    double dalam = t % 0.45;
                    rendah += 0.45 * (derau - rendah);
                    v = (derau - rendah) * Math.exp(-dalam * 22) * 0.7;
                    break;
                }
                case 2: // Hujan: derau lolos-rendah tetap
                    rendah += 0.22 * (derau - rendah);
                    v = rendah * 0.55;
                    break;
                case 3: // Angin: derau sangat rendah, gain bergelombang lambat
                    rendah += 0.03 * (derau - rendah);
                    rendah2 += 0.03 * (rendah - rendah2);
                    v = rendah2 * (2.2 + 1.6 * Math.sin(2 * Math.PI * 0.13 * t));
                    break;
                case 4: { // Petir: gemuruh rendah meledak lalu meluruh
                    double dalam = t % 7.0;
                    rendah += 0.012 * (derau - rendah);
                    v = rendah * 6.0 * Math.exp(-dalam * 1.1)
                            + derau * 0.25 * Math.exp(-dalam * 9);
                    break;
                }
                case 5: // Sorak Sorai: derau pita tengah bergelombang
                    rendah += 0.35 * (derau - rendah);
                    rendah2 += 0.05 * (derau - rendah2);
                    v = (rendah - rendah2)
                            * (0.55 + 0.45 * Math.sin(2 * Math.PI * 4.7 * t)) * 0.8;
                    break;
                case 6: { // Sirene: sapuan nada naik-turun
                    double sapu = Math.abs((t % 1.2) / 1.2 * 2 - 1);
                    double frek = 700 + 700 * (1 - sapu);
                    fase += 2 * Math.PI * frek / fs;
                    v = Math.sin(fase) * 0.22;
                    break;
                }
                case 7: // Alarm: bunyi putus-putus
                    v = (t % 0.3) < 0.15
                            ? Math.sin(2 * Math.PI * 880 * t) * 0.25 : 0;
                    break;
                default: v = 0;
            }
            out[i] = (float) jepit(v, -0.9, 0.9);
        }
        return out;
    }

    // ---------- GIF tulis sendiri ----------
    void tulisGif(PenyediaBingkai penyedia, File tujuan) throws Exception {
        try {
            if (penyedia.durasiKeluarDetik > 30)
                throw new Exception("GIF maksimal 30 detik, potong dulu "
                        + "lewat Alat Video Lanjutan");
            int lebar = Math.min(480, penyedia.lebar);
            int tinggi = Math.max(2, penyedia.tinggi * lebar / penyedia.lebar);
            try (OutputStream o = new java.io.BufferedOutputStream(
                    new FileOutputStream(tujuan))) {
                o.write("GIF89a".getBytes("US-ASCII"));
                tulisLe16(o, lebar); tulisLe16(o, tinggi);
                o.write(0xF7); o.write(0); o.write(0); // palet global 256 warna
                for (int i = 0; i < 256; i++) {
                    o.write(((i >> 5) & 7) * 255 / 7);
                    o.write(((i >> 2) & 7) * 255 / 7);
                    o.write((i & 3) * 255 / 3);
                }
                // NETSCAPE2.0: putar tanpa henti
                o.write(0x21); o.write(0xFF); o.write(11);
                o.write("NETSCAPE2.0".getBytes("US-ASCII"));
                o.write(3); o.write(1); tulisLe16(o, 0); o.write(0);
                int jeda = Math.max(2, 100 / penyedia.fps); // per seratus detik
                for (long f = 0; f < penyedia.totalBingkai; f++) {
                    Bitmap bmp = penyedia.bingkai(f);
                    if (bmp.getWidth() != lebar || bmp.getHeight() != tinggi)
                        bmp = Bitmap.createScaledBitmap(bmp, lebar, tinggi, true);
                    int[] px = new int[lebar * tinggi];
                    bmp.getPixels(px, 0, lebar, 0, 0, lebar, tinggi);
                    byte[] indeks = new byte[px.length];
                    for (int i = 0; i < px.length; i++)
                        indeks[i] = (byte) indeksPaletGif(px[i]);
                    o.write(0x21); o.write(0xF9); o.write(4); o.write(0);
                    tulisLe16(o, jeda); o.write(0); o.write(0);
                    o.write(0x2C);
                    tulisLe16(o, 0); tulisLe16(o, 0);
                    tulisLe16(o, lebar); tulisLe16(o, tinggi);
                    o.write(0);
                    o.write(8); // ukuran kode minimum LZW
                    lzwGif(indeks, o);
                    o.write(0); // penutup sub-blok
                }
                o.write(0x3B);
            }
        } finally {
            penyedia.tutup();
        }
    }
    static void tulisLe16(OutputStream o, int v) throws Exception {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }
    // MULAI-UJI-GIF (murni Java, diuji terpisah dari Android)
    static int indeksPaletGif(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return ((r >> 5) << 5) | ((g >> 5) << 2) | (b >> 6);
    }
    /** LZW GIF, kode minimum 8 bit, keluaran sub-blok maks 255 byte. */
    static void lzwGif(byte[] indeks, OutputStream o) throws Exception {
        final int clear = 256, eoi = 257;
        HashMap<Integer, Integer> tabel = new HashMap<>();
        int[] keadaan = {258, 9, 0, 0}; // kodeBerikut, ukuranKode, penampungBit, jumlahBit
        java.io.ByteArrayOutputStream blok = new java.io.ByteArrayOutputStream();
        // penyalur kode -> bit LSB -> sub-blok
        class Penulis {
            void tulis(int kode) throws Exception {
                keadaan[2] |= kode << keadaan[3];
                keadaan[3] += keadaan[1];
                while (keadaan[3] >= 8) {
                    blok.write(keadaan[2] & 0xFF);
                    keadaan[2] >>>= 8;
                    keadaan[3] -= 8;
                    if (blok.size() == 255) {
                        o.write(255);
                        blok.writeTo(o);
                        blok.reset();
                    }
                }
            }
            void pancarkan(int kode) throws Exception {
                tulis(kode);
                if (keadaan[0] > (1 << keadaan[1]) - 1 && keadaan[1] < 12)
                    keadaan[1]++;
            }
        }
        Penulis p = new Penulis();
        p.pancarkan(clear);
        int awalan = indeks.length > 0 ? indeks[0] & 0xFF : 0;
        for (int i = 1; i < indeks.length; i++) {
            int k = indeks[i] & 0xFF;
            int kunci = (awalan << 8) | k;
            Integer ada = tabel.get(kunci);
            if (ada != null) {
                awalan = ada;
            } else {
                p.pancarkan(awalan);
                if (keadaan[0] < 4096) {
                    tabel.put(kunci, keadaan[0]++);
                } else {
                    p.tulis(clear);
                    tabel.clear();
                    keadaan[0] = 258;
                    keadaan[1] = 9;
                }
                awalan = k;
            }
        }
        if (indeks.length > 0) p.pancarkan(awalan);
        p.tulis(eoi);
        if (keadaan[3] > 0) blok.write(keadaan[2] & 0xFF);
        if (blok.size() > 0) {
            o.write(blok.size());
            blok.writeTo(o);
        }
    }
    // SELESAI-UJI-GIF
}
