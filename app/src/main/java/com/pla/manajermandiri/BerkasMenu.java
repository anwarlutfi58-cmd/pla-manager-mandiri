package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bagian menu berkas layar Berkas: menu per jenis dan menu banyak, bagikan.
 * Ganti nama dan hapus ada di BerkasMenuHapus. Ubah menu berkas hanya di
 * berkas ini. */
abstract class BerkasMenu extends BerkasMenuHapus {
    // ===== Menu per jenis persis FileMenuHelper lama =====

    List<String> opsiMenu(File f) {
        String ext = ekstensi(f);
        List<String> opsi = new ArrayList<>();
        if (f.isDirectory()) {
            opsi.addAll(Arrays.asList("Buka", "Ganti Nama", "Salin", "Pindah",
                    "Sembunyikan", "Hapus", "Jadikan ZIP",
                    "Buat Pintasan Layar Beranda"));
        } else if (audioBisaPutar(f)) {
            // Isi menentukan: MIDI hanya Putar; wadah campuran
            // hanya bila codec di dalamnya terbukti bisa.
            opsi.add("Putar Musik");
            opsi.add("Bagikan");
            if (audioBisaEdit(f)) opsi.add("Edit Audio");
            opsi.addAll(Arrays.asList("Ganti Nama", "Salin", "Pindah",
                    "Sembunyikan", "Hapus", "Jadikan ZIP"));
        } else {
            opsi.addAll(Arrays.asList("Buka", "Bagikan", "Ganti Nama", "Salin",
                    "Pindah", "Sembunyikan", "Hapus"));
            if (ext.equals("zip")) {
                opsi.add("Ekstrak ZIP");
                opsi.add("Lihat Isi ZIP");
            } else if (ext.equals("rar") || ext.equals("7z")
                    || ext.equals("tar") || ext.equals("gz")
                    || ext.equals("tgz") || ext.equals("zst")
                    || ext.equals("zstd") || ext.equals("lz4")
                    || ext.equals("lz5") || ext.equals("liz")) {
                opsi.add("Ekstrak Arsip");
            } else if (EXT_GAMBAR.contains(ext)) {
                opsi.add("Edit Gambar");
            } else if (EXT_VIDEO.contains(ext)) {
                opsi.add("Edit Video");
            } else if (ext.equals("apk")) {
                opsi.add("Instal APK");
            } else if (EXT_KODE.contains(ext)) {
                opsi.add("Edit Kode/Teks");
            } else if (MesinFormat.DOKUMEN_BISA_BACA.contains(ext)) {
                opsi.add("Baca Dokumen");
            }
            if (Ui.prefs(this).getBoolean("tampil_txt_pdf", false)
                    && MesinFormat.teksBisaEdit(f.getName()))
                opsi.add("Ubah ke PDF");
            opsi.add("Jadikan ZIP");
        }
        return opsi;
    }

    /** Opsi Lainnya di sebelah Urutkan: Segarkan dan Buat Folder
     *  Baru saja. Di mode kategori Buat Folder Baru tidak ada
     *  (bukan penjelajah folder), tinggal Segarkan. Tombol ini
     *  disembunyikan saat menandai, jadi tidak dobel dengan
     *  Opsi lainnya bilah tandai bawah. */
    void dialogOpsiLainnya() {
        String[] opsi = kategoriMode()
                ? new String[]{"Segarkan"}
                : new String[]{"Segarkan", "Buat Folder Baru"};
        new AlertDialog.Builder(this).setTitle("Opsi Lainnya")
                .setItems(opsi, (d, w) -> {
                    if (opsi[w].equals("Segarkan")) segarkanDariTombol();
                    else dialogBuatFolderBaru();
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    void menuBerkas(File f) {
        // Opsi Lainnya dari bilah tandai bawah: isinya hanya pilihan lain
        // yang belum ada di bilah bawah. Salin, Pindah, Ganti Nama, Hapus
        // sudah ada di bilah bawah, tidak diulang di sini (Bos 15:24 WIB).
        List<String> opsi = opsiMenu(f);
        opsi.removeAll(Arrays.asList("Salin", "Pindah", "Ganti Nama", "Hapus"));
        new AlertDialog.Builder(this).setTitle(f.getName())
                .setItems(opsi.toArray(new String[0]),
                        (d, w) -> { aksiMenu(f, opsi.get(w)); tutupModeTandai(); gambarDaftar(); })
                .setNegativeButton("Tutup", null)
                .show();
    }

    void aksiMenu(File f, String aksi) {
        switch (aksi) {
            case "Buka": bukaButir(f); break;
            case "Putar Musik": putarLewatMini(f); break;
            case "Bagikan": bagikanSatu(f); break;
            case "Edit Audio": bukaEditor(EditorAudioActivity.class, f); break;
            case "Edit Gambar": bukaEditor(EditorFotoActivity.class, f); break;
            case "Edit Video": bukaEditor(EditorVideoActivity.class, f); break;
            case "Edit Kode/Teks":
                startActivity(new Intent(this, TeksActivity.class)
                        .putExtra("path", f.getAbsolutePath()));
                break;
            case "Baca Dokumen":
                startActivity(new Intent(this, TeksActivity.class)
                        .putExtra("path", f.getAbsolutePath())
                        .putExtra("dokumen_baca", true));
                break;
            case "Ubah ke PDF": {
                Intent i = new Intent(this, PdfActivity.class);
                i.putStringArrayListExtra("paths",
                        new ArrayList<>(Collections.singletonList(f.getAbsolutePath())));
                startActivity(i);
                break;
            }
            case "Instal APK": instalApk(f); break;
            case "Ekstrak ZIP": ekstrakSatu(f, false); break;
            case "Ekstrak Arsip": ekstrakSatu(f, true); break;
            case "Lihat Isi ZIP": lihatIsiZip(f); break;
            case "Buat Pintasan Layar Beranda": buatPintasan(f); break;
            case "Ganti Nama":
                if (kategoriMode()) dialogGantiNamaKategori(f);
                else dialogGantiNamaPenjelajah(f);
                break;
            case "Salin": salinSatuKePapan(f, false); break;
            case "Pindah": salinSatuKePapan(f, true); break;
            case "Sembunyikan": sembunyikanSatu(f); break;
            case "Hapus":
                if (kategoriMode())
                    konfirmasiHapusKategori(Collections.singletonList(f));
                else dialogHapusPenjelajah(Collections.singletonList(f));
                break;
            case "Jadikan ZIP": jadikanZipSatu(f); break;
        }
    }

    void salinSatuKePapan(File f, boolean pindah) {
        salinKePapan(Collections.singletonList(f), pindah);
    }

    /** Salin/Pindah (satu berkas, banyak tanda, folder) masuk papan
     * salinan tingkat aplikasi: pengguna lalu pergi sendiri memilih
     * tujuan — Memori Telepon atau Kartu SD, masuk folder mana pun
     * di dalamnya termasuk akar — dan ketuk Tempel di bilah bawah.
     * Papan bertahan pindah layar/menu sampai ditempel atau Batalkan. */
    void salinKePapan(List<File> berkas, boolean pindah) {
        papanSalin.clear();
        for (File f : berkas) papanSalin.add(f.getAbsolutePath());
        papanPindah = pindah;
        perbaruiBilahTempel();
        String awalan = pindah ? "Siap pindah: " : "Disalin: ";
        if (berkas.size() == 1) {
            Ui.toast(this, kategoriMode()
                    ? awalan + berkas.get(0).getName()
                            + ". Buka folder tujuan di Penjelajah Berkas, lalu ketuk Tempel."
                    : awalan + berkas.get(0).getName());
        } else {
            Ui.toastPanjang(this, awalan + berkas.size() + " berkas. "
                    + "Buka folder tujuan di Memori Telepon atau Kartu SD, "
                    + "lalu ketuk Tempel.");
        }
    }

    void sembunyikanSatu(File f) {
        Set<String> s = new HashSet<>(tersembunyi());
        s.add(f.getAbsolutePath());
        Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
        tersembunyiTerakhir = new HashSet<>(s);
        Ui.toastPanjang(this, "Disembunyikan. Buka Pengaturan Berkas "
                + "Tersembunyi untuk menampilkannya lagi.");
        if (kategoriMode()) segarkanKategori();
        else { cacheJalur = null; muatFolder(folderKini); }
    }

    void instalApk(File f) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Ui.uriBerkas(this, f),
                    "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Ui.toast(this, "Izinkan instal dari sumber tidak dikenal");
        }
    }

    void buatPintasan(File folder) {
        try {
            Intent i = new Intent(this, BerkasActivity.class);
            i.setAction(Intent.ACTION_MAIN);
            i.putExtra("initial_path", folder.getAbsolutePath());
            android.content.pm.ShortcutManager sm =
                    getSystemService(android.content.pm.ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported())
                throw new Exception("tidak didukung");
            android.content.pm.ShortcutInfo info =
                    new android.content.pm.ShortcutInfo.Builder(this,
                            "shortcut_" + folder.getName() + "_"
                                    + System.currentTimeMillis())
                            .setShortLabel(folder.getName())
                            .setLongLabel("Buka folder " + folder.getName())
                            .setIcon(android.graphics.drawable.Icon
                                    .createWithResource(this,
                                            android.R.drawable.ic_menu_myplaces))
                            .setIntent(i)
                            .build();
            sm.requestPinShortcut(info, null);
            Ui.toast(this, "Pintasan '" + folder.getName() + "' ditambahkan");
        } catch (Exception e) {
            Ui.toast(this, "Gagal: " + e.getMessage());
        }
    }

    // ===== Bagikan =====

    void bagikanSatu(File f) {
        try {
            Uri uri = Ui.uriBerkas(this, f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(Ui.mimeDariEkstensi(ekstensi(f)));
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.setClipData(ClipData.newUri(getContentResolver(), "File", uri));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Bagikan File via"));
            Ui.nadaKirim(this, f.getName());
        } catch (Exception e) {
            Ui.toastPanjang(this, "Gagal membagikan: " + e.getMessage());
        }
    }

    void bagikanBanyak(List<File> berkas) {
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (File f : berkas) {
                if (!kategoriMode() && !f.isFile()) continue;
                uris.add(Ui.uriBerkas(this, f));
            }
            if (!kategoriMode() && uris.isEmpty()) {
                Ui.toast(this, "Tidak ada file");
                return;
            }
            Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.setType("*/*");
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Bagikan via"));
            Ui.nadaKirim(this, berkas.isEmpty() ? ""
                    : berkas.get(0).getName());
        } catch (Exception e) {
            Ui.toast(this, "Gagal: " + e.getMessage());
        }
    }

    // ===== Menu banyak =====

    void menuBanyak(List<File> berkas) {
        List<String> opsi = new ArrayList<>(Arrays.asList(
                "Bagikan Semua", "Jadikan ZIP Bersama", "Sembunyikan Semua"));
        List<File> berkasTeks = new ArrayList<>();
        for (File f : berkas)
            if (f.isFile() && MesinFormat.teksBisaEdit(f.getName())) berkasTeks.add(f);
        if (Ui.prefs(this).getBoolean("tampil_txt_pdf", false)
                && !berkasTeks.isEmpty())
            opsi.add("Ubah ke PDF");
        opsi.add("Batalkan Tanda");
        String judul = kategoriMode() ? "Opsi (" + berkas.size() + ")"
                : "Opsi Lainnya (" + berkas.size() + " item)";
        new AlertDialog.Builder(this).setTitle(judul)
                .setItems(opsi.toArray(new String[0]), (d, w) -> {
                    switch (opsi.get(w)) {
                        case "Bagikan Semua": bagikanBanyak(berkas); break;
                        case "Jadikan ZIP Bersama": jadikanZipBersama(berkas); break;
                        case "Sembunyikan Semua": sembunyikanBanyak(berkas); break;
                        case "Ubah ke PDF": {
                            ArrayList<String> jalur = new ArrayList<>();
                            for (File f : berkasTeks) jalur.add(f.getAbsolutePath());
                            Intent i = new Intent(this, PdfActivity.class);
                            i.putStringArrayListExtra("paths", jalur);
                            startActivity(i);
                            tutupModeTandai();
                            gambarDaftar();
                            break;
                        }
                        default:
                            tutupModeTandai();
                            gambarDaftar();
                    }
                })
                .show();
    }

    void sembunyikanBanyak(List<File> berkas) {
        Set<String> s = new HashSet<>(tersembunyi());
        for (File f : berkas) s.add(f.getAbsolutePath());
        Ui.prefs(this).edit().putStringSet("tersembunyi", s).apply();
        tersembunyiTerakhir = new HashSet<>(s);
        Ui.toast(this, berkas.size() + " item disembunyikan. Buka Pengaturan "
                + "Berkas Tersembunyi untuk menampilkannya lagi.");
        if (kategoriMode()) segarkanKategori();
        else { cacheJalur = null; tutupModeTandai(); muatFolder(folderKini); }
    }

}
