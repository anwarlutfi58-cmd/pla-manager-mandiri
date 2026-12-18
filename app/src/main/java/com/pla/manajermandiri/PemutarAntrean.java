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
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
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

/** Bagian PemutarActivity: antrean dari intent, pulihkan sesi dan berkas dari aplikasi lain.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PemutarActivity, bukan layar/kelas tersendiri. */
abstract class PemutarAntrean extends PemutarLayar {
    /**
     * Tentukan antrean dari intent pembuka persis lama: daftar +
     * start_index dipertahankan tanpa rotasi; lagu sesi yang sama
     * dipertahankan kedudukannya; selain itu daftar dirotasi lagu
     * pilihan nomor 1. Musik yang sudah terpasang tidak dimulai
     * ulang; belum ada musik = mulai layanan.
     */
    /** Dialog kata sandi TTA terenkripsi dari layanan pemutar. */
    void dialogSandiTta(Intent intent) {
        String jalur = intent.getStringExtra("minta_sandi_tta");
        if (jalur == null) return;
        EditText kolom = new EditText(this);
        kolom.setHint("Kata sandi TTA");
        kolom.setContentDescription("Kata sandi untuk memutar "
                + "berkas TTA ini");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        kolom.setSingleLine(true);
        String pesan = intent.getStringExtra("pesan_sandi_tta");
        new AlertDialog.Builder(this)
                .setTitle("TTA Terkunci Kata Sandi")
                .setMessage(pesan != null ? pesan
                        : "Masukkan kata sandi berkas TTA ini.")
                .setView(kolom)
                .setPositiveButton("Putar", (d, w) -> {
                    java.util.List<String> daftar = daftarJalur;
                    int indeks = indeksKini;
                    if (daftar == null || daftar.isEmpty()
                            || !daftar.contains(jalur)) {
                        daftar = new ArrayList<>();
                        daftar.add(jalur);
                        indeks = 0;
                    } else {
                        indeks = daftar.indexOf(jalur);
                    }
                    PemutarService.putarDenganKataSandi(this,
                            kolom.getText().toString().toCharArray(),
                            daftar, indeks);
                })
                .setNegativeButton("Batal", (d, w) -> Ui.toast(this,
                        "Dibatalkan: TTA terkunci kata sandi, "
                                + "belum diputar."))
                .show();
    }

    void siapkanAntreanDariIntent(Intent intent, boolean awal) {
        if (intent != null
                && intent.hasExtra("minta_sandi_tta")) {
            dialogSandiTta(intent);
            return;
        }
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
                    waktuBerjalan.setText(PemutarKontrol.formatWaktu(pos));
                    waktuTotal.setText(PemutarKontrol.formatWaktu(durasi));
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
        if (intent != null
                && intent.hasExtra("minta_sandi_tta")) {
            dialogSandiTta(intent);
            return;
        }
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
}
