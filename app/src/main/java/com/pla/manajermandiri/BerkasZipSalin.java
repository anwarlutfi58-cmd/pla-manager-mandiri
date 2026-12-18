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

/** Bagian ZIP/ekstrak/lihat isi dan salin-pindah (dialog tujuan, pemilih
 * folder, tempel papan salinan) layar Berkas. */
abstract class BerkasZipSalin extends BerkasMenu {
    // ===== ZIP / ekstrak / lihat isi =====

    static String namaTanpaEkstensi(String nama) {
        int titik = nama.lastIndexOf('.');
        return titik > 0 ? nama.substring(0, titik) : nama;
    }

    void jadikanZipSatu(File f) {
        notifBerkas("Kompres ZIP", f.getName(), 3000);
        latar.execute(() -> {
            File keluar = new File(f.getParentFile(), f.getName() + ".zip");
            try { MesinBerkas.kompresZip(f, keluar); } catch (Exception ignored) {}
            runOnUiThread(() -> {
                if (kategoriMode()) {
                    notifBerkas("ZIP selesai", "Berhasil", 3000);
                    Ui.nadaSelesai(this);
                    segarkanKategori();
                } else {
                    muatFolder(folderKini);
                    notifBerkas("Kompres selesai", "Berhasil", 3000);
                }
            });
        });
    }

    void jadikanZipBersama(List<File> berkas) {
        if (kategoriMode()) {
            notifBerkas("Kompres ZIP", berkas.size() + " file...", 3000);
            latar.execute(() -> {
                File folderKeluar = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS);
                File keluar = new File(folderKeluar,
                        "PLA_" + System.currentTimeMillis() + ".zip");
                try (ZipOutputStream z = new ZipOutputStream(
                        new BufferedOutputStream(new FileOutputStream(keluar)))) {
                    for (File f : berkas) {
                        if (!f.isFile()) continue;
                        z.putNextEntry(new ZipEntry(f.getName()));
                        try (InputStream masuk = new FileInputStream(f)) {
                            byte[] buf = new byte[65536];
                            int n;
                            while ((n = masuk.read(buf)) > 0) z.write(buf, 0, n);
                        }
                        z.closeEntry();
                    }
                } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    notifBerkas("ZIP selesai", keluar.getName(), 3000);
                    Ui.nadaSelesai(this);
                    tutupModeTandai();
                    gambarDaftar();
                });
            });
        } else {
            notifBerkas("Kompres ZIP", berkas.size() + " item...", 3000);
            latar.execute(() -> {
                File keluar = new File(folderKini,
                        "PLA_" + System.currentTimeMillis() + ".zip");
                try (ZipOutputStream z = new ZipOutputStream(
                        new BufferedOutputStream(new FileOutputStream(keluar)))) {
                    for (File f : berkas) zipTambah(z, f, "");
                } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    muatFolder(folderKini);
                    notifBerkas("ZIP selesai", keluar.getName(), 3000);
                    tutupModeTandai();
                });
            });
        }
    }

    static void zipTambah(ZipOutputStream z, File f, String dasar) throws IOException {
        String nama = dasar.isEmpty() ? f.getName() : dasar + "/" + f.getName();
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) zipTambah(z, a, nama);
        } else {
            z.putNextEntry(new ZipEntry(nama));
            try (InputStream masuk = new FileInputStream(f)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = masuk.read(buf)) > 0) z.write(buf, 0, n);
            }
            z.closeEntry();
        }
    }

    void ekstrakSatu(File f, boolean arsip) {
        notifBerkas("Ekstrak", f.getName(), 3000);
        latar.execute(() -> {
            File tujuan = new File(f.getParentFile(), namaTanpaEkstensi(f.getName()));
            int jumlah = 0;
            String galat = null;
            try {
                jumlah = arsip ? MesinArsip.ekstrak(f, tujuan)
                        : MesinBerkas.ekstrakZip(f, tujuan);
                if (jumlah <= 0)
                    galat = "Arsip tidak berisi berkas yang bisa diekstrak.";
            } catch (Exception e) {
                // Jujur: 0 berkas / RAR / 7z asli gagal, tanpa nada
                // dan tanpa toast sukses.
                galat = e.getMessage() != null ? e.getMessage()
                        : "Ekstrak gagal: " + e.getClass().getSimpleName();
            }
            final String galatAkhir = galat;
            final int jumlahAkhir = jumlah;
            runOnUiThread(() -> {
                if (galatAkhir != null) {
                    notifBerkas("Ekstrak gagal", galatAkhir, 5000);
                    Ui.toastPanjang(this, "Ekstrak gagal: " + galatAkhir);
                    if (kategoriMode()) segarkanKategori();
                    else muatFolder(folderKini);
                    return;
                }
                if (kategoriMode()) {
                    notifBerkas("Ekstrak selesai",
                            "Berhasil, " + jumlahAkhir + " berkas", 3000);
                    Ui.nadaSelesai(this);
                    segarkanKategori();
                } else {
                    muatFolder(folderKini);
                    notifBerkas("Ekstrak selesai",
                            "Berhasil, " + jumlahAkhir + " berkas", 3000);
                }
            });
        });
    }

    void lihatIsiZip(File f) {
        latar.execute(() -> {
            List<String> entri = new ArrayList<>();
            try (ZipInputStream z = new ZipInputStream(
                    new BufferedInputStream(new FileInputStream(f)))) {
                ZipEntry e;
                while ((e = z.getNextEntry()) != null && entri.size() < 100) {
                    entri.add(e.getName());
                    z.closeEntry();
                }
            } catch (Exception ex) {
                entri.clear();
                entri.add("Gagal membaca ZIP");
            }
            runOnUiThread(() -> {
                String judul = kategoriMode() ? "Isi " + f.getName()
                        : "Isi " + f.getName() + " (" + entri.size() + ")";
                new AlertDialog.Builder(this).setTitle(judul)
                        .setItems(entri.toArray(new String[0]), null)
                        .setPositiveButton("Tutup", null)
                        .show();
            });
        });
    }

    // ===== Salin/Pindah dialog tujuan + pemilih folder =====

    void dialogSalinPindahPenjelajah(List<File> berkas, boolean pindah) {
        String[] opsi = {"Memori Internal", "Kartu SD", "Folder Saat Ini"};
        new AlertDialog.Builder(this)
                .setTitle((pindah ? "Pindah " : "Salin ") + berkas.size() + " item ke...")
                .setItems(opsi, (d, w) -> {
                    File akar;
                    if (w == 0) akar = Environment.getExternalStorageDirectory();
                    else if (w == 1) akar = Penyimpanan.akarSdLama(this);
                    else akar = folderKini;
                    if (akar == null) {
                        Ui.toast(this, "Kartu SD tidak ditemukan");
                        return;
                    }
                    tampilPemilihFolder(akar, dipilih ->
                            mulaiTransfer(berkas, dipilih, pindah,
                                    () -> muatFolder(folderKini)));
                })
                .show();
    }

    void salinPindahKategori(List<File> berkas, boolean pindah) {
        String[] opsi = {"Memori Internal", "Kartu SD", "Folder Unduhan"};
        new AlertDialog.Builder(this)
                .setTitle((pindah ? "Pindah " : "Salin ") + berkas.size() + " file ke...")
                .setItems(opsi, (d, w) -> {
                    File akar;
                    if (w == 0) akar = Environment.getExternalStorageDirectory();
                    else if (w == 1) akar = Penyimpanan.akarSdLama(this);
                    else akar = Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS);
                    if (akar == null) {
                        Ui.toast(this, "Tujuan tidak tersedia");
                        return;
                    }
                    tampilPemilihFolder(akar, dipilih ->
                            mulaiTransfer(berkas, dipilih, pindah,
                                    this::segarkanKategori));
                })
                .show();
    }

    interface PemilihFolder { void dipilih(File folder); }

    void tampilPemilihFolder(File mulai, PemilihFolder pemilih) {
        String akarInternal = Environment.getExternalStorageDirectory().getAbsolutePath();
        File sd = Penyimpanan.akarSdLama(this);
        String akarSd = sd != null ? sd.getAbsolutePath() : null;
        String batas;
        if (mulai.getAbsolutePath().equals(akarInternal)
                || mulai.getAbsolutePath().startsWith(akarInternal + "/"))
            batas = akarInternal;
        else if (akarSd != null && (mulai.getAbsolutePath().equals(akarSd)
                || mulai.getAbsolutePath().startsWith(akarSd + "/")))
            batas = akarSd;
        else batas = mulai.getAbsolutePath();

        final File[] kini = {mulai};
        List<File> entri = new ArrayList<>(); // null = naik
        List<String> label = new ArrayList<>();
        float kepadatan = getResources().getDisplayMetrics().density;
        TextView teksJalur = new TextView(this);
        teksJalur.setTextSize(14);
        teksJalur.setPadding((int) (16 * kepadatan), (int) (12 * kepadatan),
                (int) (16 * kepadatan), (int) (4 * kepadatan));
        ListView daftar = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, label);
        daftar.setAdapter(adapter);
        LinearLayout wadah = new LinearLayout(this);
        wadah.setOrientation(LinearLayout.VERTICAL);
        wadah.addView(teksJalur);
        wadah.addView(daftar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (getResources().getDisplayMetrics().heightPixels * 0.45)));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Pilih Folder Tujuan")
                .setView(wadah)
                .setPositiveButton("Pilih folder ini", (d, w) -> pemilih.dipilih(kini[0]))
                .setNegativeButton("Batal", null)
                .create();
        Runnable[] muatUlang = new Runnable[1];
        muatUlang[0] = () -> {
            File dir = kini[0];
            String labelJalur = MesinPenyimpanan.labelPenyimpanan(
                    dir.getAbsolutePath(), akarInternal, akarSd);
            teksJalur.setText("Folder sekarang: " + labelJalur);
            teksJalur.setContentDescription("Folder sekarang: " + labelJalur
                    + ". Ketuk nama folder untuk masuk ke dalamnya, atau ketuk "
                    + "tombol Pilih folder ini untuk memakai folder ini.");
            latar.execute(() -> {
                boolean titik = sembunyiTitik();
                Set<String> sembunyi = tersembunyi();
                List<File> sub = new ArrayList<>();
                File[] anak = dir.listFiles();
                if (anak != null) for (File a : anak) {
                    if (!a.isDirectory()) continue;
                    if (titik && jalurBertitik(a.getAbsolutePath())) continue;
                    if (MesinDaftar.tersembunyiOlehPengguna(a.getAbsolutePath(), sembunyi))
                        continue;
                    sub.add(a);
                }
                sub.sort((a, b) -> a.getName().toLowerCase(Locale.US)
                        .compareTo(b.getName().toLowerCase(Locale.US)));
                runOnUiThread(() -> {
                    if (!kini[0].equals(dir)) return;
                    entri.clear();
                    label.clear();
                    if (!dir.getAbsolutePath().equals(batas)
                            && dir.getParentFile() != null) {
                        entri.add(null);
                        label.add("Naik ke folder atas");
                    }
                    for (File a : sub) { entri.add(a); label.add(a.getName()); }
                    adapter.notifyDataSetChanged();
                });
            });
        };
        daftar.setOnItemClickListener((parent, view, posisi, id) -> {
            File tujuan = posisi < entri.size() ? entri.get(posisi) : null;
            if (tujuan == null) {
                if (kini[0].getParentFile() != null) kini[0] = kini[0].getParentFile();
            } else kini[0] = tujuan;
            muatUlang[0].run();
        });
        muatUlang[0].run();
        dialog.show();
    }

    // ===== Tempel papan salinan =====

    void tempelDiSini() {
        if (papanSalin.isEmpty()) return;
        List<File> butir = new ArrayList<>();
        for (String p : papanSalin) butir.add(new File(p));
        boolean pindah = papanPindah;
        boolean ada = false;
        for (File f : butir) if (f.exists()) { ada = true; break; }
        if (!ada) {
            papanSalin.clear();
            papanPindah = false;
            perbaruiBilahTempel();
            Ui.toast(this, "Berkas yang disalin sudah tidak ada");
            return;
        }
        File tujuan = kategoriMode() ? folderKategori : folderKini;
        if (tujuan == null) return;
        mulaiTransfer(butir, tujuan, pindah, () -> {
            if (pindah && !BerkasTransfer.transferBerhenti && BerkasTransfer.transferGagal == 0) {
                papanSalin.clear();
                papanPindah = false;
            }
            perbaruiBilahTempel();
            if (kategoriMode()) segarkanKategori();
            else muatFolder(folderKini);
        });
    }
}
