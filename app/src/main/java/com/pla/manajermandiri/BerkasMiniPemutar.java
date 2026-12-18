package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bagian mini player layar Berkas. Kelas induk BerkasActivity. */
abstract class BerkasMiniPemutar extends BerkasKategori {
    // ===== Mini player =====

    List<String> daftarAudioKini() {
        List<String> hasil = new ArrayList<>();
        if (kategoriMode()) {
            List<File> urut = new ArrayList<>(butirKini);
            MesinDaftar.urutkan(urut, modeUrut(), false);
            for (File f : urut)
                if (f.isFile() && EXT_AUDIO.contains(ekstensi(f)))
                    hasil.add(f.getAbsolutePath());
        } else {
            for (File f : berkasTerurutKini)
                if (f.isFile() && EXT_AUDIO.contains(ekstensi(f)))
                    hasil.add(f.getAbsolutePath());
        }
        return hasil;
    }

    void putarLewatMini(File f) {
        List<String> antrean = MesinDaftar.rotasiAntrean(
                daftarAudioKini(), f.getAbsolutePath());
        if (antrean.isEmpty()) antrean.add(f.getAbsolutePath());
        PemutarService.putarDaftar(this, antrean, 0, 0);
        bilahMini.postDelayed(this::perbaruiMini, 500);
    }

    void perbaruiMini() {
        if (bilahMini == null) return;
        String path = PemutarService.berkasKini;
        if (path != null && (PemutarService.berbunyi || PemutarService.posisiMs() > 0)) {
            bilahMini.setVisibility(View.VISIBLE);
            miniJudul.setText(new File(path).getName());
            String label = PemutarService.berbunyi ? "Jeda" : "Putar";
            miniPutar.setText(label);
            miniPutar.setContentDescription(label);
        } else {
            bilahMini.setVisibility(View.GONE);
        }
    }

    void bukaPemutarPenuhDariMini() {
        String path = PemutarService.berkasKini;
        if (path == null) return;
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            List<String> antrean = pulih != null ? pulih.antrean
                    : Collections.singletonList(path);
            int indeks = pulih != null ? pulih.indeks : 0;
            runOnUiThread(() -> {
                Intent i = new Intent(this, PemutarActivity.class);
                i.putStringArrayListExtra("file_paths", new ArrayList<>(antrean));
                i.putExtra("start_path", path);
                i.putExtra("start_index", indeks);
                startActivity(i);
            });
        }).start();
    }
}
