package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.util.*;

/**
 * Bagian ekstrak layar Berkas untuk arsip RAR multi-volume yang
 * volume berikutnya/sebelumnya tidak ada di folder yang sama:
 * dialog menyebut nama berkas yang dicari, Bos memilih berkas itu
 * lewat pemilih berkas sistem, lalu ekstrak dilanjutkan dengan
 * berkas pilihan (persis pola dialog kata sandi di BerkasZipSalin).
 */
abstract class BerkasZipVolume extends BerkasZipSalin {
    private static final int KODE_PILIH_VOLUME = 7101;

    // Keadaan ekstrak yang menunggu berkas volume pilihan.
    private File volumeArsip;
    private boolean volumeArsipFlag;
    private char[] volumeSandi;
    private Map<String, File> volumePilihan;
    private Map<String, byte[]> volumeKamus;
    private String volumeDicari;
    private boolean volumeSebelumnya;

    @Override
    void dialogVolumeBerikutnya(File f, boolean arsip, char[] sandi,
            Map<String, File> pilihan,
            Map<String, byte[]> kamusPilihan,
            MesinArsipRar7z.PerluVolumeBerikutnya perlu) {
        String arah = perlu.sebelumnya ? "sebelumnya" : "berikutnya";
        new AlertDialog.Builder(this)
                .setTitle("Perlu Berkas Bagian "
                        + (perlu.sebelumnya ? "Sebelumnya" : "Berikutnya"))
                .setMessage("Ekstrak arsip ini perlu berkas bagian "
                        + arah + " \"" + perlu.namaBerkas + "\". Berkas "
                        + "itu tidak ada di folder yang sama. Ketuk "
                        + "Pilih Berkas, lalu pilih berkas \""
                        + perlu.namaBerkas + "\" supaya ekstrak "
                        + "dilanjutkan.")
                .setPositiveButton("Pilih Berkas", (d, w) -> {
                    volumeArsip = f;
                    volumeArsipFlag = arsip;
                    volumeSandi = sandi;
                    volumePilihan = pilihan != null ? pilihan
                            : new HashMap<>();
                    volumeKamus = kamusPilihan;
                    volumeDicari = perlu.namaBerkas;
                    volumeSebelumnya = perlu.sebelumnya;
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.setType("*/*");
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    try {
                        startActivityForResult(i, KODE_PILIH_VOLUME);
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
                            "Berkas bagian " + arah + " \""
                                    + perlu.namaBerkas
                                    + "\" belum dipilih, arsip belum "
                                    + "diekstrak.",
                            3000);
                    Ui.toastPanjang(this, "Ekstrak dibatalkan: berkas "
                            + "bagian " + arah + " \"" + perlu.namaBerkas
                            + "\" belum dipilih, arsip belum diekstrak.");
                })
                .show();
    }

    @Override
    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        if (kode != KODE_PILIH_VOLUME) return;
        if (hasil != RESULT_OK || data == null || data.getData() == null
                || volumeArsip == null) {
            notifBerkas("Ekstrak dibatalkan",
                    "Berkas bagian arsip belum dipilih.", 3000);
            Ui.toastPanjang(this, "Ekstrak dibatalkan: berkas bagian "
                    + "arsip belum dipilih.");
            return;
        }
        Uri uri = data.getData();
        File arsipAwal = volumeArsip;
        boolean arsipFlag = volumeArsipFlag;
        char[] sandi = volumeSandi;
        Map<String, File> pilihan = volumePilihan;
        Map<String, byte[]> kamus = volumeKamus;
        String dicari = volumeDicari;
        boolean sebelumnya = volumeSebelumnya;
        volumeArsip = null;
        latar.execute(() -> {
            File berkasPilihan = berkasDariUri(uri, dicari);
            runOnUiThread(() -> {
                if (berkasPilihan == null || !berkasPilihan.isFile()) {
                    notifBerkas("Ekstrak gagal",
                            "Berkas pilihan tidak bisa dibaca.", 5000);
                    Ui.toastPanjang(this, "Ekstrak gagal: berkas "
                            + "pilihan tidak bisa dibaca.");
                    return;
                }
                pilihan.put(dicari, berkasPilihan);
                File mulai = arsipAwal;
                if (sebelumnya) {
                    // Berkas pilihan adalah volume yang lebih awal:
                    // ekstrak diulang dari berkas itu, volume yang
                    // tadi dibuka menjadi bagian berikutnya.
                    pilihan.put(arsipAwal.getName(), arsipAwal);
                    mulai = berkasPilihan;
                }
                ekstrakDenganSandi(mulai, arsipFlag, sandi, pilihan,
                        kamus);
            });
        });
    }

    /**
     * Uri pilihan menjadi berkas nyata: jalur aslinya dipakai bila
     * bisa diketahui (penyimpanan utama/kartu SD), supaya volume
     * besar tidak disalin; selain itu disalin ke cache aplikasi
     * seperti pola Ui.pathDariUri yang sudah ada.
     */
    File berkasDariUri(Uri uri, String namaDicari) {
        try {
            if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
                File f = new File(uri.getPath());
                if (f.isFile()) return f;
            }
            if (DocumentsContract.isDocumentUri(this, uri)
                    && "com.android.externalstorage.documents"
                            .equals(uri.getAuthority())) {
                String idDokumen = DocumentsContract.getDocumentId(uri);
                int titikDua = idDokumen.indexOf(':');
                if (titikDua > 0) {
                    String volume = idDokumen.substring(0, titikDua);
                    String jalur = idDokumen.substring(titikDua + 1);
                    File akar = "primary".equalsIgnoreCase(volume)
                            ? Environment.getExternalStorageDirectory()
                            : new File("/storage/" + volume);
                    File f = new File(akar, jalur);
                    if (f.isFile()) return f;
                }
            }
        } catch (Exception ignored) {
        }
        String jalur = Ui.pathDariUri(this, uri, namaDicari);
        return jalur != null ? new File(jalur) : null;
    }
}
