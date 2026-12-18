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

    // Penerima siaran keadaan pemutar, sama seperti Beranda awal
    // (MainActivity.penerimaMini): layanan menyiarkan keadaan tiap
    // detik selama berbunyi dan pada tiap perubahan. Tanpa ini
    // layar Berkas hanya memeriksa SEKALI 500 ms sesudah ketuk;
    // bila layanan belum selesai mulai (berkas SD besar, layanan
    // baru lahir), pemeriksaan itu melihat keadaan kosong dan
    // mini player tidak pernah muncul di layar ini — Bos harus
    // keluar ke Beranda awal dulu (keluhan 18 Des 2026). Lama
    // memeriksa di onResume dan 500 ms sesudah putar; di sini
    // keduanya dipertahankan DITAMBAH siaran ini dan tampil
    // seketika di bawah, supaya mini pasti muncul di layar
    // penjelajah SD/internal dan daftar kategori juga.
    final BroadcastReceiver penerimaMiniBerkas = new BroadcastReceiver() {
        public void onReceive(Context ctx, Intent intent) {
            if (intent == null) return;
            if (PemutarService.AKSI_KEADAAN.equals(intent.getAction())
                    || PemutarService.AKSI_SELESAI.equals(intent.getAction()))
                perbaruiMini();
        }
    };
    boolean penerimaMiniTerdaftar = false;

    void daftarPenerimaMini() {
        if (penerimaMiniTerdaftar) return;
        try {
            IntentFilter f = new IntentFilter();
            f.addAction(PemutarService.AKSI_KEADAAN);
            f.addAction(PemutarService.AKSI_SELESAI);
            if (Build.VERSION.SDK_INT >= 33)
                registerReceiver(penerimaMiniBerkas, f,
                        Context.RECEIVER_NOT_EXPORTED);
            else
                registerReceiver(penerimaMiniBerkas, f);
            penerimaMiniTerdaftar = true;
        } catch (Exception ignored) {}
    }

    void lepasPenerimaMini() {
        if (!penerimaMiniTerdaftar) return;
        try { unregisterReceiver(penerimaMiniBerkas); }
        catch (Exception ignored) {}
        penerimaMiniTerdaftar = false;
    }

    void putarLewatMini(File f) {
        List<String> antrean = MesinDaftar.rotasiAntrean(
                daftarAudioKini(), f.getAbsolutePath());
        if (antrean.isEmpty()) antrean.add(f.getAbsolutePath());
        miniJalurKetuk = f.getAbsolutePath();
        PemutarService.putarDaftar(this, antrean, 0, 0);
        // Tampil seketika dengan judul lagu yang diketuk, persis
        // maksud lama (ketuk lagu -> mini muncul); keadaan layanan
        // menyusul lewat siaran dan pemeriksaan 500 ms lama.
        if (bilahMini != null) {
            bilahMini.setVisibility(View.VISIBLE);
            miniJudul.setText(f.getName());
            miniJudul.setContentDescription(f.getName());
            miniPutar.setText("Jeda");
            miniPutar.setContentDescription("Jeda");
            bilahMini.postDelayed(this::perbaruiMini, 500);
            bilahMini.postDelayed(this::perbaruiMini, 1500);
        }
    }

    void perbaruiMini() {
        if (bilahMini == null) return;
        String path = PemutarService.berkasKini;
        if (path != null && (PemutarService.berbunyi || PemutarService.posisiMs() > 0)) {
            bilahMini.setVisibility(View.VISIBLE);
            miniJudul.setText(new File(path).getName());
            miniJudul.setContentDescription(new File(path).getName());
            String label = PemutarService.berbunyi ? "Jeda" : "Putar";
            miniPutar.setText(label);
            miniPutar.setContentDescription(label);
        } else {
            bilahMini.setVisibility(View.GONE);
        }
    }

    String miniJalurKetuk;

    void bukaPemutarPenuhDariMini() {
        // Lagu sesi yang sama; bila layanan belum sempat mencatat
        // berkas kini, lagu yang barusan diketuk yang dibuka.
        String path = PemutarService.berkasKini != null
                ? PemutarService.berkasKini : miniJalurKetuk;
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
