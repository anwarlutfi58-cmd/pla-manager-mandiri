package com.pla.manajermandiri.mesin;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Uji peta rute pemisah suara dan pembuat aplikasi.
 * Dijalankan UjiMesin.main dengan urutan yang sama seperti semula;
 * penghitung dan pembantu bersama di UjiMesin. */
final class UjiMesinRuteProyek extends UjiMesin {
    private UjiMesinRuteProyek() {}
    static void jalankan() throws Exception {
        // Pemisah suara: peta rute satu aplikasi satu kelompok, bt+wired sekaligus
        MesinRute rute = new MesinRute();
        rute.tetapkan(10001, MesinRute.SPEAKER);
        rute.tetapkan(10002, MesinRute.HEADSET);
        rute.tetapkan(10001, MesinRute.HEADSET);
        String teksPeta = rute.keTeksPeta();
        cek(teksPeta.contains("bt:10001") && teksPeta.contains("wired:10001")
                && !teksPeta.contains("speaker:10001"),
                "peta rute konflik pindah kelompok, bt dan wired sekaligus");
        MesinRute ruteBaca = MesinRute.parsePeta(teksPeta);
        cek(ruteBaca.jumlah() == 2 && MesinRute.HEADSET.equals(ruteBaca.kelompok(10002)),
                "peta rute bolak-balik");
        // Pembuat aplikasi: template proyek, workflow, PIN (API baru)
        cek(MesinProyek.TEMPLATE_ANDROID.contains("app/build.gradle.kts")
                && MesinProyek.TEMPLATE_ANDROID.contains("AndroidManifest.xml")
                && MesinProyek.TEMPLATE_WEB.contains("index.html")
                && MesinProyek.TEMPLATE_PYTHON.contains("src/main.py")
                && !MesinProyek.TEMPLATE_ANDROID.equals(MesinProyek.TEMPLATE_WEB),
                "template Android/Web/Python persis lama");
        cek(MesinProyek.workflowBangun().contains("assembleRelease")
                && MesinProyek.workflowBangun().contains("secrets.KEYSTORE_BASE64"),
                "workflow bangun assembleRelease + secrets tanda tangan");
        cek(MesinProyek.workflowBertahap().contains("needs: periksa")
                && MesinProyek.workflowBertahap().contains("assembleRelease"),
                "workflow bertahap periksa lalu bangun");
        cek(MesinProyek.workflowVarian().contains("variant: [Debug, Release]")
                && MesinProyek.workflowVarian().contains("assemble${{ matrix.variant }}"),
                "workflow varian matrix Debug Release");
        cek(MesinProyek.workflowCache().contains("actions/cache")
                && MesinProyek.workflowCache().contains("assembleRelease"),
                "workflow cache Gradle");
        cek(MesinProyek.workflowLingkungan().contains("inputs.lingkungan")
                && MesinProyek.workflowLingkungan()
                        .contains("options: [pengembangan, pengujian, produksi]"),
                "workflow lingkungan pilihan produksi");
        cek(MesinProyek.workflowHemat().contains("cancel-in-progress: true")
                && !MesinProyek.workflowHemat().contains("push:"),
                "workflow hemat manual saja batalkan antrean lama");
        String hashPin = MesinProyek.hashPin("123456");
        cek(hashPin.length() == 64 && hashPin.matches("[0-9a-f]{64}")
                && hashPin.equals(MesinProyek.hashPin("123456"))
                && !hashPin.equals(MesinProyek.hashPin("654321"))
                && MesinProyek.hashPin(null).equals(MesinProyek.hashPin("")),
                "hash PIN satu argumen SHA-256 stabil dan beda per PIN");
        cek(MesinProyek.jelaskanLog("Compilation error e: file: Main.kt")
                .contains("KESALAHAN DI KODE")
                && MesinProyek.jelaskanLog("BUILD SUCCESS").contains("BERHASIL")
                && MesinProyek.jelaskanLog("log asing").isEmpty()
                && MesinProyek.teksBantuan().contains("PUSAT BANTUAN"),
                "penjelasan log dan teks bantuan persis lama");
    }
}
