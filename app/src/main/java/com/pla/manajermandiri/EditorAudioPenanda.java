package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.os.Environment;
import java.io.File;
import java.nio.file.Files;
import java.util.Locale;

/** Bagian Penanda Titik Waktu editor audio. */
abstract class EditorAudioPenanda extends EditorAudioGabung {
    // ================= Penanda Titik Waktu =================
    void muatPenanda() {
        penanda.clear();
        if (kunciBerkas.isEmpty()) return;
        String simpan = Ui.prefs(this).getString("penanda_" + kunciBerkas, "");
        if (simpan == null || simpan.isEmpty()) return;
        for (String bagian : simpan.split(",")) {
            try { penanda.add(Double.parseDouble(bagian.trim())); }
            catch (Exception ignored) {}
        }
        java.util.Collections.sort(penanda);
    }

    void simpanPenandaTersimpan() {
        if (kunciBerkas.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (double t : penanda) {
            if (sb.length() > 0) sb.append(",");
            sb.append(t);
        }
        Ui.prefs(this).edit().putString("penanda_" + kunciBerkas, sb.toString()).apply();
    }

    static String formatMenitDetik(double detik) {
        long s = Math.max(0, Math.round(detik));
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    void dialogPenanda() {
        if (pcm == null) { Ui.toast(this, "Pilih berkas dulu"); return; }
        double posisi = posisiDetik();
        String[] pilihan = {
                "Tandai posisi pratinjau sekarang (" + formatMenitDetik(posisi) + ")",
                "Lihat semua penanda (" + penanda.size() + ")",
                "Simpan penanda ke berkas teks",
                "Hapus semua penanda"};
        new AlertDialog.Builder(this)
                .setTitle("Penanda Titik Waktu — " + namaBerkas)
                .setItems(pilihan, (d, w) -> {
                    if (w == 0) {
                        penanda.add(posisi);
                        java.util.Collections.sort(penanda);
                        simpanPenandaTersimpan();
                        Ui.toast(this, "Penanda ditambahkan di "
                                + formatMenitDetik(penanda.get(penanda.size() - 1))
                                + ". Total " + penanda.size() + ".");
                    } else if (w == 1) {
                        String isi;
                        if (penanda.isEmpty()) {
                            isi = "Belum ada penanda. Putar pratinjau lalu "
                                    + "tandai posisinya.";
                        } else {
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < penanda.size(); i++)
                                sb.append(i + 1).append(". ")
                                        .append(formatMenitDetik(penanda.get(i)))
                                        .append("\n");
                            isi = sb.toString().trim();
                        }
                        new AlertDialog.Builder(this)
                                .setTitle("Penanda Waktu").setMessage(isi)
                                .setPositiveButton("Tutup", null).show();
                    } else if (w == 2) {
                        simpanPenandaTeks();
                    } else {
                        penanda.clear();
                        simpanPenandaTersimpan();
                        Ui.toast(this, "Semua penanda dihapus.");
                    }
                }).show();
    }

    void simpanPenandaTeks() {
        try {
            File unduhan = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            if (!unduhan.exists()) unduhan.mkdirs();
            String dasar = "penanda_" + namaAman(judul.isEmpty() ? "Audio" : judul);
            File tujuan = berkasUnik(unduhan, dasar, ".txt");
            StringBuilder sb = new StringBuilder("Penanda waktu untuk ")
                    .append(namaBerkas).append("\n");
            for (double t : penanda) sb.append(formatMenitDetik(t)).append("\n");
            Files.write(tujuan.toPath(),
                    sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Ui.toast(this, "Penanda disimpan: " + tujuan.getAbsolutePath());
        } catch (Exception e) {
            Ui.toast(this, "Simpan penanda gagal: " + e.getMessage());
        }
    }
}
