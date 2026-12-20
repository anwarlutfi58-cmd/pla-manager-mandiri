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

/** Layar Berkas (penjelajah + kategori). Isi terpisah per bagian:
 * BerkasDasar, BerkasKepalaDaftar, BerkasPenjelajah, BerkasKategori,
 * BerkasMiniPemutar, BerkasMenu, BerkasZipSalin, BerkasTransfer;
 * berkas ini hanya daur hidup layar. */
public class BerkasActivity extends BerkasTransfer {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        kategori = getIntent().getStringExtra("kategori");
        sembunyiTitikTerakhir = sembunyiTitik();
        tersembunyiTerakhir = new HashSet<>(tersembunyi());
        bangunLayar();
        if (kategoriMode()) {
            muatAkarKategori();
        } else {
            String pathAwal = getIntent().getStringExtra("initial_path");
            if (pathAwal == null) pathAwal = getIntent().getStringExtra("path");
            if (pathAwal == null) {
                String terakhir = Ui.prefs(this).getString("last_path", "");
                pathAwal = terakhir != null && !terakhir.isEmpty()
                        && new File(terakhir).isDirectory() ? terakhir
                        : Environment.getExternalStorageDirectory().getAbsolutePath();
            }
            folderKini = new File(pathAwal);
            folderAkar = folderKini;
            String kueri = getIntent().getStringExtra("search_query");
            if (kueri != null && !kueri.isEmpty()) {
                wadahCari.setVisibility(View.VISIBLE);
                kolomCari.setText(kueri);
            }
            boolean diberikan = Build.VERSION.SDK_INT >= 30
                    ? Environment.isExternalStorageManager()
                    : checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                            == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (!diberikan) Ui.toastPanjang(this,
                    "Izin penyimpanan belum diberikan. Aktifkan lewat Pengaturan "
                    + "sistem > Aplikasi > PLA Manajer > Izin, atau buka ulang "
                    + "aplikasi dan pilih Izinkan.");
            muatFolder(folderKini);
        }
        perbaruiBilahTempel();
        daftarPenerimaMini();
        perbaruiMini();
    }

    protected void onDestroy() {
        lepasPenerimaMini();
        generasi++;
        latar.shutdownNow();
        super.onDestroy();
    }

    protected void onResume() {
        super.onResume();
        perbaruiBilahTempel();
        perbaruiMini();
        boolean titik = sembunyiTitik();
        Set<String> sembunyi = tersembunyi();
        if (titik != sembunyiTitikTerakhir || !sembunyi.equals(tersembunyiTerakhir)) {
            boolean jalurBerubah = !sembunyi.equals(tersembunyiTerakhir);
            sembunyiTitikTerakhir = titik;
            tersembunyiTerakhir = new HashSet<>(sembunyi);
            resumePertama = false;
            if (kategoriMode()) {
                if (jalurBerubah && folderKategori != null) {
                    File dir = folderKategori;
                    final int gen = ++generasi;
                    latar.execute(() -> {
                        List<File> segar = kueriSemuaMedia();
                        if (gen != generasi || isFinishing()) return;
                        runOnUiThread(() -> { semuaMedia = segar; muatFolderKategori(dir); });
                    });
                } else segarkanKategori();
            } else {
                cacheJalur = null;
                muatFolder(folderKini);
            }
            return;
        }
        if (resumePertama) { resumePertama = false; return; }
        if (kategoriMode()) {
            final int gen = ++generasi;
            latar.execute(() -> {
                List<File> segar = kueriSemuaMedia();
                if (gen != generasi || isFinishing()
                        || tandaDaftarMedia(semuaMedia).equals(
                                tandaDaftarMedia(segar))) return;
                runOnUiThread(() -> {
                    cacheMedia.put(kunciCacheMedia(), segar);
                    String awalan = kategori + "|";
                    cacheAwalKategori.keySet().removeIf(
                            k -> k.startsWith(awalan));
                    cacheIsiFolderKategori.keySet().removeIf(
                            k -> k.startsWith(awalan));
                    semuaMedia = segar;
                    if (folderKategori != null) muatFolderKategori(folderKategori);
                    else bangunAkarKategori();
                });
            });
        } else if (folderKini != null) {
            File dir = folderKini;
            latar.execute(() -> {
                Set<String> nama = new HashSet<>();
                try {
                    File[] anak = dir.listFiles();
                    if (anak != null) for (File f : anak) nama.add(f.getName());
                } catch (Exception ignored) {}
                if (isFinishing() || !nama.equals(namaAnakTerakhir))
                    runOnUiThread(() -> { if (!isFinishing()) muatFolder(dir); });
            });
        }
    }

    void tanganiKembali() {
        if (kategoriMode()) {
            if (modeTandai) { tutupModeTandai(); gambarDaftar(); return; }
            if (folderKategori != null) muatAkarKategori();
            else finish();
            return;
        }
        File induk = tumpukanNav.isEmpty() ? null : tumpukanNav.removeLast();
        if (induk == null && folderKini.getParentFile() != null
                && diDalamAkar(folderKini.getParentFile()))
            induk = folderKini.getParentFile();
        if (induk == null) { finish(); return; }
        if (wadahCari.getVisibility() == View.VISIBLE) tutupPencarian();
        tutupModeTandai();
        muatFolder(induk);
        fokusKeDaftar();
    }

    public void onBackPressed() { tanganiKembali(); }
}
