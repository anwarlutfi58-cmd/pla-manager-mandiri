package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.database.Cursor;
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
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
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

/** Bagian EditorVideoActivity: daur hidup layar, daftar 18 alat dan semua panel alat.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk EditorVideoActivity, bukan layar/kelas tersendiri. */
abstract class EditorVideoPanel extends EditorVideoDasar {
    // -1 = sampai habis

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "Video Studio Pro");
        Ui.tombol(this, isi, "▶️ Putar Hasil Video", v -> putarHasil());
        Ui.tombol(this, isi, "🔧 Alat Video Lanjutan (Potong/Percepat)",
                v -> dialogAlatLanjutan());
        Ui.tombol(this, isi, "📤 Ekspor Video", v -> dialogEkspor());
        String path = Ui.pathDariIntent(this, "video-masuk.mp4");
        // Tanpa tombol Pilih Video tersendiri di atas: memilih video
        // sudah ada di daftar alat layar yang sama (alat "Video"),
        // satu jalan saja supaya tidak dobel.
        info = Ui.teks(this, isi, "Belum ada media dipilih");
        pratinjau = new VideoView(this);
        pratinjau.setContentDescription("Pratinjau video");
        isi.addView(pratinjau, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 220)));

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
            // Keterangan TalkBack khusus persis lama, sisanya label saja.
            if (ALAT[i].equals("Ambil Suara"))
                tombolAlat[i].setContentDescription("Ambil suara saja dari video");
            else if (ALAT[i].equals("Ambil Gambar"))
                tombolAlat[i].setContentDescription("Ambil gambar dari video");
            else if (ALAT[i].equals("Kompres"))
                tombolAlat[i].setContentDescription("Kompres ukuran video");
            else if (ALAT[i].equals("Putar Video"))
                tombolAlat[i].setContentDescription("Putar video 90 derajat");
            else if (ALAT[i].equals("Putar"))
                tombolAlat[i].setContentDescription("Putar orientasi layar");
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
            case "Gambar": pilih(51, "image/*", true); break;
            case "Video": pilih(50, "video/*", false); break;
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
            // Keterangan TalkBack khusus dipertahankan (tidak ditimpa
            // label): "Putar" (orientasi) dan "Putar Video" (90
            // derajat) fungsinya beda, harus terbaca beda.
            String keterangan;
            switch (ALAT[i]) {
                case "Putar": keterangan = "Putar orientasi layar"; break;
                case "Putar Video": keterangan = "Putar video 90 derajat"; break;
                case "Ambil Suara": keterangan = "Ambil suara saja dari video"; break;
                case "Ambil Gambar": keterangan = "Ambil gambar dari video"; break;
                case "Kompres": keterangan = "Kompres ukuran video"; break;
                default: keterangan = label;
            }
            tombolAlat[i].setContentDescription(aktif
                    ? keterangan + ", aktif" : keterangan);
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
        Ui.teks(this, p, "Durasi per Gambar (Detik):");
        kDurasi = Ui.kolom(this, p, "Durasi per Gambar (Detik)", "3",
                "detik, bawaan 3", null);

        p = panelBaru("Audio");
        infoAudio = Ui.teks(this, p, "Belum ada audio");
        Ui.tombol(this, p, "Pilih Audio", v -> pilih(52, "audio/*", false));

        p = panelBaru("Rasio");
        Ui.teks(this, p, "Rasio: ");
        for (int i = 0; i < RASIO.length; i++) {
            final int ri = i;
            tombolRasio[i] = Ui.tombol(this, p, labelPilihan(RASIO[i], i == 0),
                    v -> { rasioIdx = ri; segarkanRasio(); });
        }

        p = panelBaru("Warna");
        kKecerahan = Ui.kolom(this, p, "Kecerahan", "100",
                "persen 0 sampai 200, 100 normal", null);
        kKontras = Ui.kolom(this, p, "Kontras", "100",
                "persen 0 sampai 200, 100 normal", null);
        kSaturasi = Ui.kolom(this, p, "Saturasi (Ketebalan Warna)", "100",
                "persen 0 sampai 200, 100 normal", null);
        tombolFilter = Ui.tombol(this, p,
                "Pilih Filter Warna (CapCut Style): " + FILTER[filterIdx], v ->
                        new AlertDialog.Builder(this)
                                .setTitle("Pilih Filter Warna (CapCut Style)")
                                .setItems(FILTER, (d, w) -> {
                                    filterIdx = w;
                                    tombolFilter.setText(
                                            "Pilih Filter Warna (CapCut Style): "
                                                    + FILTER[w]);
                                    tombolFilter.setContentDescription(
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
                            tombolPosisi.setContentDescription(
                                    "Posisi Teks: " + POSISI_TEKS[w]);
                        }).show());
        tombolWarnaTeks = Ui.tombol(this, p,
                "Warna Teks: " + NAMA_WARNA_TEKS[warnaTeksIdx], v ->
                        new AlertDialog.Builder(this).setTitle("Warna Teks")
                                .setItems(NAMA_WARNA_TEKS, (d, w) -> {
                                    warnaTeksIdx = w;
                                    tombolWarnaTeks.setText(
                                            "Warna Teks: " + NAMA_WARNA_TEKS[w]);
                                    tombolWarnaTeks.setContentDescription(
                                            "Warna Teks: " + NAMA_WARNA_TEKS[w]);
                                }).show());

        p = panelBaru("Kecepatan");
        kKecepatan = Ui.kolom(this, p, "Kecepatan Video", "100",
                "persen 0 sampai 200, 100 normal", null);

        p = panelBaru("Volume");
        kVolume = Ui.kolom(this, p, "Volume Audio", "100",
                "persen 0 sampai 200, 100 normal", null);

        p = panelBaru("Efek");
        tombolEfekVisual = Ui.tombol(this, p, "Efek Visual: " + EFEK_VISUAL[efekIdx],
                v -> new AlertDialog.Builder(this).setTitle("Efek Visual")
                        .setItems(EFEK_VISUAL, (d, w) -> {
                            efekIdx = w;
                            tombolEfekVisual.setText("Efek Visual: "
                                    + EFEK_VISUAL[w]);
                            tombolEfekVisual.setContentDescription(
                                    "Efek Visual: " + EFEK_VISUAL[w]);
                        }).show());
        tombolSfx = Ui.tombol(this, p, "Efek Suara (SFX): " + SFX[sfxIdx], v ->
                new AlertDialog.Builder(this).setTitle("Efek Suara (SFX)")
                        .setItems(SFX, (d, w) -> {
                            sfxIdx = w;
                            tombolSfx.setText("Efek Suara (SFX): " + SFX[w]);
                            tombolSfx.setContentDescription(
                                    "Efek Suara (SFX): " + SFX[w]);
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
}
