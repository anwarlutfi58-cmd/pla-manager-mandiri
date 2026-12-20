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

/** Bagian ZIP/ekstrak/lihat isi dan tempel papan salinan layar
 * Berkas. Salin/Pindah masuk papan (BerkasMenu.salinKePapan);
 * tujuan dipilih dengan pergi ke foldernya lalu ketuk Tempel. */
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
                    Ui.nadaSelesai(this, Ui.NADA_ZIP);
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
                    Ui.nadaSelesai(this, Ui.NADA_ZIP);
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
        ekstrakDenganSandi(f, arsip, null, null);
    }

    /** Dialog minta berkas volume berikutnya; di BerkasZipVolume. */
    abstract void dialogVolumeBerikutnya(File f, boolean arsip,
            char[] sandi, Map<String, File> volumePilihan,
            Map<String, byte[]> kamusPilihan,
            MesinArsipRar7z.PerluVolumeBerikutnya perlu);

    /** Dialog minta berkas kamus eksternal; di BerkasZipKamus. */
    abstract void dialogKamusEksternal(File f, boolean arsip,
            char[] sandi, Map<String, File> volumePilihan,
            Map<String, byte[]> kamusPilihan,
            MesinArsipRar7z.PerluKamusException perlu);

    void ekstrakDenganSandi(File f, boolean arsip, char[] sandi,
            Map<String, File> volumePilihan) {
        ekstrakDenganSandi(f, arsip, sandi, volumePilihan, null);
    }

    void ekstrakDenganSandi(File f, boolean arsip, char[] sandi,
            Map<String, File> volumePilihan,
            Map<String, byte[]> kamusPilihan) {
        notifBerkas("Ekstrak", f.getName(), 3000);
        latar.execute(() -> {
            File tujuan = new File(f.getParentFile(), namaTanpaEkstensi(f.getName()));
            int jumlah = 0;
            String galat = null;
            boolean perluSandi = false;
            boolean sandiSalah = false;
            MesinArsipRar7z.PerluVolumeBerikutnya perluVolume = null;
            MesinArsipRar7z.PerluKamusException perluKamus = null;
            try {
                jumlah = arsip ? MesinArsip.ekstrak(f, tujuan, sandi,
                                volumePilihan, kamusPilihan)
                        : MesinBerkas.ekstrakZip(f, tujuan);
                if (jumlah <= 0)
                    galat = "Arsip tidak berisi berkas yang bisa diekstrak.";
            } catch (MesinArsipRar7z.PerluVolumeBerikutnya e) {
                perluVolume = e;
            } catch (MesinArsipRar7z.PerluKamusException e) {
                perluKamus = e;
            } catch (MesinArsipRar7z.PerluSandiException e) {
                perluSandi = true;
            } catch (MesinArsipRar7z.SandiSalahException e) {
                sandiSalah = true;
            } catch (Exception e) {
                // Jujur: 0 berkas / varian belum terbukti gagal,
                // tanpa nada dan tanpa toast sukses.
                galat = e.getMessage() != null ? e.getMessage()
                        : "Ekstrak gagal: " + e.getClass().getSimpleName();
            }
            final String galatAkhir = galat;
            final int jumlahAkhir = jumlah;
            final boolean perluSandiAkhir = perluSandi;
            final boolean sandiSalahAkhir = sandiSalah;
            final MesinArsipRar7z.PerluVolumeBerikutnya perluVolumeAkhir =
                    perluVolume;
            final MesinArsipRar7z.PerluKamusException perluKamusAkhir =
                    perluKamus;
            runOnUiThread(() -> {
                if (perluVolumeAkhir != null) {
                    // Volume berikutnya tidak ada di folder yang
                    // sama: minta Bos memilih berkas bagian itu,
                    // lalu ekstrak dilanjutkan dengan pilihan itu.
                    dialogVolumeBerikutnya(f, arsip, sandi,
                            volumePilihan, kamusPilihan,
                            perluVolumeAkhir);
                    return;
                }
                if (perluKamusAkhir != null) {
                    // Frame di dalam arsip merujuk kamus
                    // eksternal: minta Bos memilih berkas
                    // kamusnya, lalu ekstrak dilanjutkan.
                    dialogKamusEksternal(f, arsip, sandi,
                            volumePilihan, kamusPilihan,
                            perluKamusAkhir);
                    return;
                }
                if (perluSandiAkhir || sandiSalahAkhir) {
                    // Arsip 7z AES terkunci: tanya kata sandi, nada
                    // ekstrak hanya sesudah benar-benar berhasil.
                    dialogSandiArsip(f, arsip, volumePilihan,
                            kamusPilihan,
                            sandiSalahAkhir
                            ? "Kata sandi salah \u2014 arsip ini belum bisa "
                                    + "dibuka. Coba lagi, atau batalkan."
                            : null);
                    return;
                }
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
                    Ui.nadaSelesai(this, Ui.NADA_EKSTRAK);
                    segarkanKategori();
                } else {
                    muatFolder(folderKini);
                    notifBerkas("Ekstrak selesai",
                            "Berhasil, " + jumlahAkhir + " berkas", 3000);
                }
            });
        });
    }

    void dialogSandiArsip(File f, boolean arsip,
            Map<String, File> volumePilihan,
            Map<String, byte[]> kamusPilihan, String pesanGalat) {
        EditText kolom = new EditText(this);
        kolom.setHint("Kata sandi arsip");
        kolom.setContentDescription("Kata sandi untuk membuka arsip ini");
        kolom.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        kolom.setSingleLine(true);
        AlertDialog.Builder pembangun = new AlertDialog.Builder(this)
                .setTitle("Arsip Terkunci Kata Sandi")
                .setView(kolom)
                .setPositiveButton("Ekstrak", (d, w) ->
                        ekstrakDenganSandi(f, arsip,
                                kolom.getText().toString().toCharArray(),
                                volumePilihan, kamusPilihan))
                .setNegativeButton("Batal", (d, w) -> {
                    notifBerkas("Ekstrak dibatalkan",
                            "Arsip terkunci kata sandi, belum diekstrak.",
                            3000);
                    Ui.toastPanjang(this, "Ekstrak dibatalkan: arsip "
                            + "terkunci kata sandi, belum diekstrak.");
                });
        if (pesanGalat != null) pembangun.setMessage(pesanGalat);
        pembangun.show();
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
        if (tujuan == null) {
            // Akar kategori bukan folder tujuan: papan tetap terisi,
            // arahkan ke folder tujuan di penjelajah.
            Ui.toastPanjang(this, "Pilih folder tujuan dulu di Memori "
                    + "Internal atau Kartu SD, lalu ketuk Tempel.");
            return;
        }
        mulaiTransfer(butir, tujuan, pindah, () -> {
            // Sesudah tempel berhasil papan bersih (salin maupun
            // pindah). Berhenti/gagal/semua dilewati: papan tetap
            // terisi supaya bisa dicoba di tujuan lain atau Batalkan.
            if (!BerkasTransfer.transferBerhenti
                    && BerkasTransfer.transferGagal == 0
                    && BerkasTransfer.transferSelesai > 0) {
                papanSalin.clear();
                papanPindah = false;
            }
            perbaruiBilahTempel();
            if (kategoriMode()) segarkanKategori();
            else muatFolder(folderKini);
        });
    }
}
