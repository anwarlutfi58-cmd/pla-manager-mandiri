package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.net.Uri;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.util.*;

/**
 * Bagian ekstrak layar Berkas untuk arsip yang frame
 * Zstandard/LZ4/LZ5/Lizard di dalamnya merujuk kamus
 * eksternal: dialog menyebut format dan ID kamusnya, Bos
 * memilih berkas kamus itu lewat pemilih berkas sistem, lalu
 * ekstrak dilanjutkan dengan kamus pilihan (persis pola dialog
 * volume di BerkasZipVolume). Kamus yang salah pilih membuat
 * dialog ini muncul lagi; Batal menghentikan ekstrak dengan
 * pesan jelas. Judul, pesan, dan tombol dialog berbahasa
 * Indonesia dan terbaca TalkBack sebagai labelnya.
 */
abstract class BerkasZipKamus extends BerkasZipVolume {
    private static final int KODE_PILIH_KAMUS = 7102;
    private static final long KAMUS_MAKS = 64L * 1024 * 1024;

    // Keadaan ekstrak yang menunggu berkas kamus pilihan.
    private File kamusArsip;
    private boolean kamusArsipFlag;
    private char[] kamusSandi;
    private Map<String, File> kamusVolume;
    private Map<String, byte[]> kamusPilihan;
    private String kamusFormat;

    @Override
    void dialogKamusEksternal(File f, boolean arsip, char[] sandi,
            Map<String, File> volumePilihan,
            Map<String, byte[]> pilihan,
            MesinArsipRar7z.PerluKamusException perlu) {
        String idTeks = perlu.idKamus != 0
                ? " (ID kamus " + perlu.idKamus + ")" : "";
        new AlertDialog.Builder(this)
                .setTitle("Perlu Berkas Kamus Eksternal")
                .setMessage("Arsip ini memakai kamus eksternal "
                        + perlu.format + idTeks + " yang tidak ikut "
                        + "di dalam arsip. Ketuk Pilih Berkas "
                        + "Kamus, lalu pilih berkas kamus "
                        + perlu.format + " itu supaya ekstrak "
                        + "dilanjutkan.")
                .setPositiveButton("Pilih Berkas Kamus", (d, w) -> {
                    kamusArsip = f;
                    kamusArsipFlag = arsip;
                    kamusSandi = sandi;
                    kamusVolume = volumePilihan;
                    kamusPilihan = pilihan != null ? pilihan
                            : new HashMap<>();
                    kamusFormat = perlu.format;
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.setType("*/*");
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    try {
                        startActivityForResult(i, KODE_PILIH_KAMUS);
                    } catch (Exception e) {
                        notifBerkas("Ekstrak dibatalkan",
                                "Pemilih berkas tidak bisa dibuka.",
                                3000);
                        Ui.toastPanjang(this, "Ekstrak dibatalkan: "
                                + "pemilih berkas tidak bisa dibuka.");
                    }
                })
                .setNegativeButton("Batal", (d, w) -> {
                    notifBerkas("Ekstrak dibatalkan",
                            "Berkas kamus " + perlu.format
                                    + " belum dipilih, arsip belum "
                                    + "diekstrak.",
                            3000);
                    Ui.toastPanjang(this, "Ekstrak dibatalkan: berkas "
                            + "kamus " + perlu.format
                            + " belum dipilih, arsip belum "
                            + "diekstrak.");
                })
                .show();
    }

    @Override
    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        if (kode != KODE_PILIH_KAMUS) return;
        if (hasil != RESULT_OK || data == null || data.getData() == null
                || kamusArsip == null) {
            notifBerkas("Ekstrak dibatalkan",
                    "Berkas kamus arsip belum dipilih.", 3000);
            Ui.toastPanjang(this, "Ekstrak dibatalkan: berkas kamus "
                    + "arsip belum dipilih.");
            return;
        }
        Uri uri = data.getData();
        File arsip = kamusArsip;
        boolean arsipFlag = kamusArsipFlag;
        char[] sandi = kamusSandi;
        Map<String, File> volume = kamusVolume;
        Map<String, byte[]> pilihan = kamusPilihan;
        String format = kamusFormat;
        kamusArsip = null;
        latar.execute(() -> {
            String galat = null;
            byte[] isiKamus = null;
            File berkasPilihan = berkasDariUri(uri,
                    "kamus-" + format.toLowerCase(Locale.US));
            if (berkasPilihan == null || !berkasPilihan.isFile()) {
                galat = "Berkas kamus pilihan tidak bisa dibaca.";
            } else if (berkasPilihan.length() == 0) {
                galat = "Berkas kamus pilihan kosong, bukan kamus "
                        + format + ".";
            } else if (berkasPilihan.length() > KAMUS_MAKS) {
                galat = "Berkas kamus pilihan terlalu besar ("
                        + berkasPilihan.length() + " byte, batas "
                        + KAMUS_MAKS + " byte).";
            } else {
                try (InputStream masuk = new BufferedInputStream(
                        new FileInputStream(berkasPilihan))) {
                    ByteArrayOutputStream tampung =
                            new ByteArrayOutputStream();
                    byte[] penyangga = new byte[65536];
                    int n;
                    while ((n = masuk.read(penyangga)) > 0)
                        tampung.write(penyangga, 0, n);
                    isiKamus = tampung.toByteArray();
                } catch (IOException e) {
                    galat = "Berkas kamus pilihan tidak bisa "
                            + "dibaca.";
                }
            }
            final String galatAkhir = galat;
            final byte[] isiAkhir = isiKamus;
            runOnUiThread(() -> {
                if (galatAkhir != null) {
                    notifBerkas("Ekstrak gagal", galatAkhir, 5000);
                    Ui.toastPanjang(this, "Ekstrak gagal: "
                            + galatAkhir);
                    return;
                }
                pilihan.put(format, isiAkhir);
                ekstrakDenganSandi(arsip, arsipFlag, sandi, volume,
                        pilihan);
            });
        });
    }
}
