package com.pla.manajermandiri;

import android.app.AlertDialog;
import android.os.Build;

import com.pla.manajermandiri.mesin.MesinProyek;

import java.text.SimpleDateFormat;
import java.util.Locale;

/** Bagian workflow profesional dan bandingkan build (menu 35-36). */
abstract class RepoDetailWorkflow extends RepoDetailLanjutan {
    // ---------- menu 35 & 36 ----------
    void dialogWorkflowProfesional() {
        String[] pilihan = {
                "Jalur Build Bertahap (periksa → bangun → terbitkan)",
                "Build Varian Bersamaan (Debug + Release paralel)",
                "Cache Build Cerdas (Gradle disimpan antar build)",
                "Pilih Lingkungan Build (pengembangan/pengujian/produksi)",
                "Mode Hemat Build (manual saja + cache + batalkan antrean lama)"};
        new AlertDialog.Builder(this).setTitle("Workflow Profesional")
                .setItems(pilihan, (d, w) -> {
                    String yaml;
                    if (w == 0) yaml = MesinProyek.workflowBertahap();
                    else if (w == 1) yaml = MesinProyek.workflowVarian();
                    else if (w == 2) yaml = MesinProyek.workflowCache();
                    else if (w == 3) yaml = MesinProyek.workflowLingkungan();
                    else yaml = MesinProyek.workflowHemat();
                    toastPanjang("Memasang workflow...");
                    latar(() -> GitHubApi.pasangWorkflow(this, repoOwner, repoName, yaml,
                            "Pasang workflow profesional dari PLA Manajer"), ok -> {
                        toastPanjang(Boolean.TRUE.equals(ok)
                                ? "Workflow terpasang & build dipicu oleh push ini."
                                : "Gagal memasang workflow.");
                        if (Boolean.TRUE.equals(ok)) {
                            masukAntrean();
                            pantauBuild();
                        }
                    });
                }).show();
    }

    void bandingkanBuild() {
        Ui.toast(this, "Memuat riwayat build...");
        latar(this::daftarRun, daftar -> {
            if (daftar == null || daftar.size() < 2) {
                toastPanjang("Perlu minimal 2 build untuk dibandingkan.");
                return;
            }
            String[] label = new String[daftar.size()];
            for (int i = 0; i < daftar.size(); i++) {
                Run r = daftar.get(i);
                label[i] = "#" + r.id + " • " + r.dibuat + " • "
                        + (r.hasil.isEmpty() ? r.status : r.hasil);
            }
            new AlertDialog.Builder(this).setTitle("Pilih Build PERTAMA")
                    .setItems(label, (d, pertama) ->
                            new AlertDialog.Builder(this).setTitle("Pilih Build KEDUA")
                                    .setItems(label, (d2, kedua) -> {
                                        if (pertama == kedua) {
                                            Ui.toast(this, "Pilih dua build yang berbeda.");
                                            return;
                                        }
                                        latar(() -> new Run[]{
                                                runById(daftar.get(pertama).id),
                                                runById(daftar.get(kedua).id)}, pasangan -> {
                                            String pesan = "BUILD PERTAMA (#"
                                                    + daftar.get(pertama).id + ")\nHasil: "
                                                    + hasilRun(pasangan[0])
                                                    + "\nDurasi: " + durasiRun(pasangan[0])
                                                    + "\nCabang: " + cabangRun(pasangan[0])
                                                    + "\n\nBUILD KEDUA (#"
                                                    + daftar.get(kedua).id + ")\nHasil: "
                                                    + hasilRun(pasangan[1])
                                                    + "\nDurasi: " + durasiRun(pasangan[1])
                                                    + "\nCabang: " + cabangRun(pasangan[1]);
                                            dialogTeks("Perbandingan Dua Build", pesan);
                                        });
                                    }).show())
                    .show();
        });
    }

    String hasilRun(Run r) {
        if (r == null) return "-";
        return r.hasil.isEmpty() ? r.status : r.hasil;
    }

    String cabangRun(Run r) {
        return r == null || r.cabang.isEmpty() ? "-" : r.cabang;
    }

    String durasiRun(Run r) {
        if (r == null) return "-";
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",
                    Locale.US);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            long detik = (f.parse(r.diubah).getTime() - f.parse(r.dibuat).getTime()) / 1000;
            return (detik / 60) + " menit " + (detik % 60) + " detik";
        } catch (Exception e) { return "-"; }
    }
}
