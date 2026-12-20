package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.webkit.MimeTypeMap;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bagian kategori media layar Berkas: muat akar/folder kategori, saring,
 * kueri MediaStore, buka butir kategori. Ubah kategori hanya di berkas ini. */
abstract class BerkasKategori extends BerkasPenjelajah {
    // ===== Muat kategori =====

    String kunciCacheMedia() {
        return kategori + "|" + sembunyiTitik() + "|" + tersembunyi().hashCode();
    }

    void muatAkarKategori() {
        folderKategori = null;
        tutupModeTandai();
        cariKategori = "";
        kolomCari.setText("");
        gambarKepala();
        // Cache hasil pindai (dari Beranda saat jumlah tampil,
        // atau pindai kategori sebelumnya): langsung dibuka,
        // tanpa loading/kueri ulang. Hanya Segarkan (paksa)
        // atau belum ada cache yang memindai lagi.
        List<File> cache = cacheMedia.get(kunciCacheMedia());
        if (cache != null && !paksaSegarKategori) {
            semuaMedia = cache;
            bangunAkarKategori();
            // Cache lama tidak boleh menyembunyikan berkas baru:
            // tampilkan cache seketika, lalu kueri ulang di latar
            // dan perbarui daftar sendiri bila isinya berubah
            // (berkas/folder baru langsung masuk tanpa menunggu
            // Segarkan manual dan tanpa loading ulang).
            final String kategoriAwal = kategori;
            final String kunciAwal = kunciCacheMedia();
            final List<File> cacheAwal = cache;
            latar.execute(() -> {
                List<File> segar = kueriSemuaMedia();
                if (isFinishing() || !kategoriAwal.equals(kategori))
                    return;
                if (tandaDaftarMedia(cacheAwal).equals(
                        tandaDaftarMedia(segar))) return;
                cacheMedia.put(kunciAwal, segar);
                String awalan = kategoriAwal + "|";
                cacheAwalKategori.keySet().removeIf(
                        k -> k.startsWith(awalan));
                cacheIsiFolderKategori.keySet().removeIf(
                        k -> k.startsWith(awalan));
                runOnUiThread(() -> {
                    if (isFinishing()
                            || !kategoriAwal.equals(kategori)) return;
                    semuaMedia = segar;
                    if (folderKategori != null)
                        muatFolderKategori(folderKategori);
                    else bangunAkarKategori();
                });
            });
            return;
        }
        paksaSegarKategori = false;
        final int gen = ++generasi;
        latar.execute(() -> {
            List<File> segar = kueriSemuaMedia();
            cacheMedia.put(kunciCacheMedia(), segar);
            if (gen != generasi || isFinishing()) return;
            runOnUiThread(() -> {
                semuaMedia = segar;
                bangunAkarKategori();
            });
        });
    }

    String kunciAwalKategori() {
        return kunciCacheMedia() + "|" + modeUrut() + "|"
                + System.identityHashCode(semuaMedia);
    }

    void terapkanAwalKategori(MesinDaftar.AwalKategori awal) {
        folderTerbaru.clear(); folderTerbaru.putAll(awal.terbaruDiDalam);
        folderUkuran.clear(); folderUkuran.putAll(awal.totalUkuran);
        jumlahAnak.clear(); jumlahAnak.putAll(awal.jumlahAnak);
        butirKini = awal.folder;
        halamanTampil = 1;
        gambarKepala();
        terapkanSaringKategori();
    }

    void bangunAkarKategori() {
        MesinDaftar.AwalKategori cacheAwal =
                cacheAwalKategori.get(kunciAwalKategori());
        if (cacheAwal != null) {
            terapkanAwalKategori(cacheAwal);
            return;
        }
        final int gen = ++generasi;
        List<File> sumber = semuaMedia;
        // Pilihan urutan tersimpan dibaca saat daftar awal dimuat,
        // supaya folder asal langsung terurut menurut pilihan itu
        // (bukan nama tetap) sejak pertama tampil.
        final int mode = modeUrut();
        latar.execute(() -> {
            boolean titik = sembunyiTitik();
            Set<String> sembunyi = tersembunyi();
            List<File> lolos = new ArrayList<>();
            for (File f : sumber) {
                if (f.getParentFile() == null) continue;
                if (titik && jalurBertitik(f.getAbsolutePath())) continue;
                if (MesinDaftar.tersembunyiOlehPengguna(f.getAbsolutePath(), sembunyi)) continue;
                lolos.add(f);
            }
            MesinDaftar.AwalKategori awal =
                    MesinDaftar.susunAwalKategori(lolos, mode);
            if (gen != generasi || isFinishing()) return;
            cacheAwalKategori.put(kunciAwalKategori(), awal);
            runOnUiThread(() -> terapkanAwalKategori(awal));
        });
    }

    void muatFolderKategori(File dir) {
        folderKategori = dir;
        tutupModeTandai();
        cariKategori = "";
        kolomCari.setText("");
        gambarKepala();
        String kunciIsi = kunciAwalKategori() + "|" + dir.getAbsolutePath();
        List<File> cacheIsi = cacheIsiFolderKategori.get(kunciIsi);
        if (cacheIsi != null && !paksaSegarKategori) {
            butirKini = cacheIsi;
            jumlahAnak.clear();
            halamanTampil = 1;
            gambarKepala();
            terapkanSaringKategori();
            return;
        }
        final int gen = ++generasi;
        final int mode = modeUrut();
        latar.execute(() -> {
            boolean titik = sembunyiTitik();
            Set<String> sembunyi = tersembunyi();
            List<File> isi = new ArrayList<>();
            for (File f : semuaMedia) {
                File induk = f.getParentFile();
                if (induk == null || !induk.getAbsolutePath().equals(dir.getAbsolutePath()))
                    continue;
                if (titik && jalurBertitik(f.getAbsolutePath())) continue;
                if (MesinDaftar.tersembunyiOlehPengguna(f.getAbsolutePath(), sembunyi)) continue;
                isi.add(f);
            }
            // Isi folder terurut pilihan tersimpan sejak dimuat,
            // sama seperti daftar awal kategorinya.
            MesinDaftar.urutkan(isi, mode, false);
            if (gen != generasi || isFinishing()) return;
            cacheIsiFolderKategori.put(kunciIsi, isi);
            runOnUiThread(() -> {
                butirKini = isi;
                jumlahAnak.clear();
                halamanTampil = 1;
                gambarKepala();
                terapkanSaringKategori();
            });
        });
    }

    void terapkanSaringKategori() {
        String q = cariKategori.toLowerCase(Locale.US);
        List<File> tersaring = new ArrayList<>();
        for (File f : butirKini)
            if (q.isEmpty() || f.getName().toLowerCase(Locale.US).contains(q))
                tersaring.add(f);
        if (folderKategori == null) {
            List<String> jalur = new ArrayList<>();
            Map<String, File> perJalur = new HashMap<>();
            for (File f : tersaring) {
                jalur.add(f.getAbsolutePath());
                perJalur.put(f.getAbsolutePath(), f);
            }
            MesinDaftar.urutkanFolderAsal(jalur, folderTerbaru, folderUkuran, modeUrut());
            butirTersaringKategori = new ArrayList<>();
            for (String p : jalur) butirTersaringKategori.add(perJalur.get(p));
        } else {
            MesinDaftar.urutkan(tersaring, modeUrut(), false);
            butirTersaringKategori = tersaring;
        }
        halamanTampil = 1;
        gambarDaftar();
    }

    void segarkanKategori() {
        // Segarkan = satu-satunya jalan memindai ulang kategori;
        // buka biasa memakai cache hasil pindai.
        tutupModeTandai();
        paksaSegarKategori = true;
        String awalan = kategori + "|";
        cacheAwalKategori.keySet().removeIf(k -> k.startsWith(awalan));
        cacheIsiFolderKategori.keySet().removeIf(k -> k.startsWith(awalan));
        if (folderKategori != null) {
            File dir = folderKategori;
            final int gen = ++generasi;
            latar.execute(() -> {
                List<File> segar = kueriSemuaMedia();
                cacheMedia.put(kunciCacheMedia(), segar);
                if (gen != generasi || isFinishing()) return;
                runOnUiThread(() -> {
                    semuaMedia = segar;
                    paksaSegarKategori = false;
                    muatFolderKategori(dir);
                });
            });
        } else muatAkarKategori();
    }

    List<File> kueriSemuaMedia() {
        List<File> hasil = new ArrayList<>();
        try {
            Uri uri;
            Set<String> saringEkstensi = null;
            switch (kategori) {
                case "gambar": uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI; break;
                case "audio": uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; break;
                case "video": uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI; break;
                default:
                    uri = MediaStore.Files.getContentUri("external");
                    saringEkstensi = MesinDaftar.EKSTENSI_HALAMAN_DOKUMEN;
                    break;
            }
            boolean titik = sembunyiTitik();
            Set<String> sembunyi = tersembunyi();
            boolean adaRel = Build.VERSION.SDK_INT >= 29;
            List<String> proyeksi = new ArrayList<>(Arrays.asList(
                    MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.SIZE));
            if (adaRel) proyeksi.add(MediaStore.MediaColumns.RELATIVE_PATH);
            String seleksi = null;
            if (titik) {
                String nama = MediaStore.MediaColumns.DISPLAY_NAME;
                StringBuilder sb = new StringBuilder(
                        "(" + nama + " IS NULL OR " + nama + " NOT LIKE '.%')");
                if (adaRel) {
                    String rel = MediaStore.MediaColumns.RELATIVE_PATH;
                    sb.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                            .append(" NOT LIKE '.%')");
                    sb.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                            .append(" NOT LIKE '%/.%')");
                } else {
                    String data = MediaStore.MediaColumns.DATA;
                    sb.append(" AND (").append(data).append(" IS NULL OR ").append(data)
                            .append(" NOT LIKE '%/.%')");
                }
                seleksi = sb.toString();
            }
            try (Cursor c = getContentResolver().query(uri,
                    proyeksi.toArray(new String[0]), seleksi, null, null)) {
                if (c != null) {
                    int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                    int idxNama = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
                    int idxUkuran = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
                    int idxRel = adaRel ? c.getColumnIndex(
                            MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                    while (c.moveToNext()) {
                        String path = idxData >= 0 ? c.getString(idxData) : null;
                        long ukuran = idxUkuran >= 0 ? c.getLong(idxUkuran) : 0;
                        if (path == null || path.isEmpty() || ukuran <= 0) continue;
                        String nama = idxNama >= 0 ? c.getString(idxNama) : "";
                        if (saringEkstensi != null
                                && !saringEkstensi.contains(
                                        MesinDaftar.ekstensiNama(nama))) continue;
                        if (MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                        String rel = idxRel >= 0 ? c.getString(idxRel) : null;
                        if (titik && MesinPenyimpanan.barisTersembunyi(nama, rel, path))
                            continue;
                        if (MesinDaftar.tersembunyiOlehPengguna(path, sembunyi)) continue;
                        hasil.add(new File(path));
                    }
                }
            }
        } catch (Exception ignored) {}
        if ("audio".equals(kategori)) tambahAudioDariFiles(hasil);
        tambahHasilEditorDariDisk(hasil);
        hasil.removeIf(f -> !f.exists());
        return hasil;
    }

    /** Tanda isi daftar: jalur + waktu ubah + ukuran, supaya
     * berkas baru/berubah terdeteksi walau jumlahnya sama. */
    static Set<String> tandaDaftarMedia(List<File> daftar) {
        Set<String> tanda = new HashSet<>();
        if (daftar != null) for (File f : daftar)
            tanda.add(f.getAbsolutePath() + "|" + f.lastModified()
                    + "|" + f.length());
        return tanda;
    }

    /** Gabungkan hasil editor langsung dari disk (PlaProjects,
     * termasuk Edit_Audio di folder khusus aplikasi) ke daftar
     * kategori. Inilah yang menjamin folder/berkas hasil editor
     * SELALU ada dan berkas baru langsung masuk, tidak menunggu
     * pemindai MediaStore dan tidak dibuang saringan
     * Android/data. Urutan waktu sesudahnya memakai berkas
     * terbaru di dalam folder, jadi folder berisi berkas paling
     * baru tampil paling atas. */
    void tambahHasilEditorDariDisk(List<File> hasil) {
        Set<String> ekstensi;
        switch (kategori) {
            case "audio":
                ekstensi = MesinFormatAudio.DIKENALI; break;
            case "gambar":
                ekstensi = MesinFormat.GAMBAR_BISA_EDIT; break;
            case "video":
                ekstensi = MesinFormat.VIDEO_BISA_EDIT; break;
            default:
                ekstensi = MesinDaftar.EKSTENSI_HALAMAN_DOKUMEN; break;
        }
        Set<String> sudahAda = new HashSet<>();
        for (File f : hasil) sudahAda.add(f.getAbsolutePath());
        for (File f : Ui.daftarHasilEditor(this, ekstensi,
                sembunyiTitik(), tersembunyi()))
            if (sudahAda.add(f.getAbsolutePath())) hasil.add(f);
    }

    /**
     * Format audio yang tidak masuk tabel Audio MediaStore
     * (AIFF/AU/CAF/VOC/W64/MKA/AC-3/dsb: pemindai Android tidak
     * mengenalnya sebagai audio) tetap muncul di kategori Audio
     * lewat tabel Files, disaring ekstensi bisa-putar. Saringan
     * titik/sembunyi sama seperti kueri utama.
     */
    void tambahAudioDariFiles(List<File> hasil) {
        try {
            Set<String> sudahAda = new HashSet<>();
            for (File f : hasil) sudahAda.add(f.getAbsolutePath());
            StringBuilder seleksi = new StringBuilder("(");
            boolean pertama = true;
            for (String ext : MesinFormatAudio.DIKENALI) {
                if (MesinFormatAudio.KATEGORI_LAMA.contains(ext)) continue;
                if (!pertama) seleksi.append(" OR ");
                pertama = false;
                seleksi.append(MediaStore.MediaColumns.DATA)
                        .append(" LIKE '%.").append(ext).append("'");
            }
            seleksi.append(")");
            boolean titik = sembunyiTitik();
            Set<String> sembunyi = tersembunyi();
            try (Cursor c = getContentResolver().query(
                    MediaStore.Files.getContentUri("external"),
                    new String[]{MediaStore.MediaColumns.DATA,
                            MediaStore.MediaColumns.DISPLAY_NAME,
                            MediaStore.MediaColumns.SIZE},
                    seleksi.toString(), null, null)) {
                if (c == null) return;
                int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                int idxNama = c.getColumnIndex(
                        MediaStore.MediaColumns.DISPLAY_NAME);
                int idxUkuran = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
                while (c.moveToNext()) {
                    String path = idxData >= 0 ? c.getString(idxData) : null;
                    long ukuran = idxUkuran >= 0 ? c.getLong(idxUkuran) : 0;
                    if (path == null || path.isEmpty() || ukuran <= 0
                            || sudahAda.contains(path)) continue;
                    String nama = idxNama >= 0 ? c.getString(idxNama) : "";
                    if (!MesinFormatAudio.DIKENALI.contains(
                            MesinDaftar.ekstensiNama(nama))) continue;
                    if (MesinPenyimpanan.jalurAplikasiDikecualikan(path))
                        continue;
                    if (titik && MesinPenyimpanan.barisTersembunyi(
                            nama, null, path)) continue;
                    if (MesinDaftar.tersembunyiOlehPengguna(path, sembunyi))
                        continue;
                    hasil.add(new File(path));
                    sudahAda.add(path);
                }
            }
        } catch (Exception ignored) {}
    }

    void bukaKategori(File f) {
        if (f.isDirectory()) { muatFolderKategori(f); return; }
        String ext = ekstensi(f);
        if (audioBisaPutar(f)) {
            putarLewatMini(f);
        } else if (EXT_GAMBAR.contains(ext)) {
            bukaEditor(EditorFotoActivity.class, f);
        } else if (EXT_VIDEO.contains(ext)) {
            bukaEditor(EditorVideoActivity.class, f);
        } else if (ext.equals("pdf")) {
            startActivity(new Intent(this, PdfReaderActivity.class)
                    .putExtra("path", f.getAbsolutePath()));
        } else if (MesinFormat.teksBisaEdit(f.getName())) {
            startActivity(new Intent(this, TeksActivity.class)
                    .putExtra("path", f.getAbsolutePath()));
        } else if (MesinFormat.DOKUMEN_BISA_BACA.contains(ext)) {
            startActivity(new Intent(this, TeksActivity.class)
                    .putExtra("path", f.getAbsolutePath())
                    .putExtra("dokumen_baca", true));
        } else {
            bukaEksternalKategori(f);
        }
    }

    void bukaEksternalKategori(File f) {
        if (ekstensi(f).equals("apk")) {
            instalApkLengkap(f);
            return;
        }
        try {
            Uri uri = Ui.uriBerkas(this, f);
            String mime = Ui.mimeDariEkstensi(ekstensi(f));
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Buka dengan"));
        } catch (Exception e) {
            Ui.toast(this, "Gagal buka file");
        }
    }
}
