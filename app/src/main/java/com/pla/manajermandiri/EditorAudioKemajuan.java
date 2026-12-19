package com.pla.manajermandiri;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Dialog kemajuan Simpan editor audio: persen nyata mengikuti
 * tahap render/encode/tulis/verifikasi, terbaca TalkBack.
 *
 * Persen hanya maju bila tahap pekerjaan selesai (dilaporkan
 * pemanggil), tidak pernah digerakkan pewaktu. Pengumuman
 * TalkBack hemat: tiap kelipatan 10 persen atau ganti tahap,
 * ditambah pengingat "masih bekerja" bila satu tahap lama
 * (mis. encode MP3 satu lintasan) melewati 20 detik tanpa
 * pengumuman. Dialog tidak bisa dibatalkan/ditutup sembarangan
 * selama bekerja; berhasil diumumkan 100 persen + lokasi lalu
 * dialog menutup sendiri, gagal diumumkan sebabnya dan tombol
 * Tutup muncul supaya pesan tidak terlewat. */
final class EditorAudioKemajuan {
    private final Activity layar;
    private final AlertDialog dialog;
    private final TextView teksTahap;
    private final ProgressBar bilah;
    private final Handler penangan = new Handler(Looper.getMainLooper());
    private String tahapTerakhir = "";
    private int persenTerakhir = -1;
    private int kelompokTerakhir = -1;
    private long umumTerakhirMs = 0;
    private boolean selesai = false;

    private final Runnable pengingat = new Runnable() {
        public void run() {
            if (selesai) return;
            long kini = System.currentTimeMillis();
            if (kini - umumTerakhirMs >= 20000) {
                umumkan("Masih " + kecilAwal(tahapTerakhir) + ", "
                        + Math.max(0, persenTerakhir)
                        + " persen. Mohon tunggu.");
            }
            penangan.postDelayed(this, 5000);
        }
    };

    private EditorAudioKemajuan(Activity layar, AlertDialog dialog,
                                TextView teksTahap, ProgressBar bilah) {
        this.layar = layar;
        this.dialog = dialog;
        this.teksTahap = teksTahap;
        this.bilah = bilah;
    }

    static EditorAudioKemajuan tampil(Activity layar, String tahapAwal) {
        LinearLayout isi = new LinearLayout(layar);
        isi.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(layar, 20);
        isi.setPadding(pad, Ui.dp(layar, 8), pad, Ui.dp(layar, 8));
        TextView teks = new TextView(layar);
        teks.setTextSize(16);
        teks.setFocusable(true);
        isi.addView(teks);
        ProgressBar bilah = new ProgressBar(layar, null,
                android.R.attr.progressBarStyleHorizontal);
        bilah.setMax(100);
        bilah.setProgress(0);
        bilah.setFocusable(false);
        bilah.setContentDescription("Bilah kemajuan menyimpan audio");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(layar, 12);
        isi.addView(bilah, lp);
        AlertDialog dialog = new AlertDialog.Builder(layar)
                .setTitle("Menyimpan Audio")
                .setView(isi)
                .setCancelable(false)
                // Tombol Tutup hanya muncul bila gagal.
                .setPositiveButton("Tutup", (d, w) -> d.dismiss())
                .create();
        dialog.setCanceledOnTouchOutside(false);
        EditorAudioKemajuan k = new EditorAudioKemajuan(
                layar, dialog, teks, bilah);
        k.terapkan(0, tahapAwal, false);
        dialog.show();
        Button tutup = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (tutup != null) tutup.setVisibility(View.GONE);
        // Fokus ke teks tahap: TalkBack membaca tahap + persen
        // pertama dari fokus ini, tanpa pengumuman dobel.
        teks.post(teks::requestFocus);
        k.umumTerakhirMs = System.currentTimeMillis();
        k.penangan.postDelayed(k.pengingat, 5000);
        return k;
    }

    /** Laporkan persen tahap nyata (0..99 selama bekerja; 100
     *  hanya lewat berhasil). Aman dipanggil dari utas latar. */
    void tahap(int persen, String tahap) {
        layar.runOnUiThread(() -> terapkan(
                Math.max(0, Math.min(99, persen)), tahap, true));
    }

    private void terapkan(int persen, String tahap, boolean umumkan) {
        if (selesai || layar.isFinishing() || layar.isDestroyed())
            return;
        // Persen tidak pernah mundur.
        persen = Math.max(persen, persenTerakhir);
        boolean gantiTahap = !tahap.equals(tahapTerakhir);
        persenTerakhir = persen;
        tahapTerakhir = tahap;
        bilah.setProgress(persen);
        teksTahap.setText(tahap + "... " + persen + " persen");
        int kelompok = persen / 10;
        if (umumkan && (kelompok > kelompokTerakhir || gantiTahap))
            umumkan(tahap + ", " + persen + " persen");
        kelompokTerakhir = Math.max(kelompokTerakhir, kelompok);
    }

    void berhasil(String pesan, Runnable sesudahTutup) {
        layar.runOnUiThread(() -> {
            if (selesai) return;
            selesai = true;
            penangan.removeCallbacks(pengingat);
            persenTerakhir = 100;
            bilah.setProgress(100);
            String teks = "100 persen. Berhasil. " + pesan;
            teksTahap.setText(teks);
            umumkan(teks);
            // Beri waktu pengumuman selesai dibaca sebelum tutup.
            penangan.postDelayed(() -> {
                tutupDialog();
                if (sesudahTutup != null) sesudahTutup.run();
            }, 1800);
        });
    }

    void gagal(String sebab) {
        layar.runOnUiThread(() -> {
            if (selesai) return;
            selesai = true;
            penangan.removeCallbacks(pengingat);
            String teks = "Ekspor gagal pada "
                    + Math.max(0, persenTerakhir) + " persen: " + sebab;
            teksTahap.setText(teks);
            umumkan(teks);
            Button tutup = dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE);
            if (tutup != null) {
                tutup.setVisibility(View.VISIBLE);
                tutup.post(tutup::requestFocus);
            }
        });
    }

    private void umumkan(String teks) {
        umumTerakhirMs = System.currentTimeMillis();
        teksTahap.announceForAccessibility(teks);
    }

    private void tutupDialog() {
        try {
            if (dialog.isShowing() && !layar.isFinishing()
                    && !layar.isDestroyed())
                dialog.dismiss();
        } catch (Throwable ignored) {}
    }

    private static String kecilAwal(String s) {
        if (s == null || s.isEmpty()) return "menyimpan audio";
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
