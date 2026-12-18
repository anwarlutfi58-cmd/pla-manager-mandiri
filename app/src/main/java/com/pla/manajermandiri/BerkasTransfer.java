package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bagian mesin transfer salin/pindah layar Berkas: kemajuan, konflik nama,
 * dialog proses, notifikasi operasi. Ubah transfer hanya di berkas ini. */
abstract class BerkasTransfer extends BerkasZipVolume {
    // ===== Mesin transfer (FileTransferManager lama) =====

    static volatile boolean transferBerjalan = false;

    static volatile boolean transferBerhenti = false;

    static volatile int transferGagal = 0;

    static volatile int transferSelesai = 0;

    /** Persen terakhir yang digambar; pembaruan per potongan 64 KB
     * ditipiskan jadi hanya saat persen berubah, supaya berkas
     * besar tidak membanjiri utas layar. */
    static volatile int persenTerakhir = -1;

    static WeakReference<BerkasActivity> tuanTransfer;

    static AlertDialog dialogProses;

    static TextView teksProses;

    static ProgressBar bilahProses;

    static volatile boolean dialogProsesTampil = false;

    static int tonggakTerakhir = 0;

    static Boolean keputusanSemua = null;

 // true ganti nama, false lewati
    static boolean transferPindahKini = false;

    void mulaiTransfer(List<File> sumber, File folderTujuan, boolean pindah,
                       Runnable selesai) {
        if (transferBerjalan) {
            Ui.toastPanjang(this,
                    "Masih ada proses salin/pindah yang berjalan. Tunggu sampai selesai.");
            return;
        }
        List<File> ada = new ArrayList<>();
        for (File f : sumber) if (f.exists()) ada.add(f);
        if (ada.isEmpty()) {
            Ui.toast(this, "Tidak ada berkas yang bisa ditempel.");
            transferBerhenti = false;
            transferGagal = 0;
            transferSelesai = 0;
            if (selesai != null) selesai.run();
            return;
        }
        // Tujuan di dalam folder sumber akan berputar tanpa akhir;
        // perbandingan kanonis di mesin (alias jalur ikut kena).
        if (MesinTransfer.tujuanDiDalamSumber(ada, folderTujuan)) {
            Ui.toastPanjang(this, "Folder tujuan berada di dalam folder yang disalin.");
            transferBerhenti = false;
            transferGagal = ada.size();
            transferSelesai = 0;
            if (selesai != null) selesai.run();
            return;
        }
        tuanTransfer = new WeakReference<>((BerkasActivity) this);
        transferPindahKini = pindah;
        transferBerjalan = true;
        transferBerhenti = false;
        tonggakTerakhir = 0;
        persenTerakhir = -1;
        keputusanSemua = null;
        tampilDialogProses(pindah);
        new Thread(() -> {
            int[] hasil;
            try {
                hasil = jalankanTransfer(ada, folderTujuan, pindah);
            } catch (Exception e) {
                hasil = new int[]{0, 0, ada.size()};
            }
            int[] akhir = hasil;
            runOnUiThread(() -> {
                transferBerjalan = false;
                transferGagal = akhir[2];
                transferSelesai = akhir[0];
                boolean sedangTampil = dialogProsesTampil;
                tutupDialogProses();
                selesaiTransferUi(akhir, pindah, sedangTampil);
                // Layar mungkin sudah ditutup saat proses disembunyikan
                // di latar: segarkan daftar boleh gagal, papan salinan
                // dan nada di atas tetap sudah beres.
                if (selesai != null) try { selesai.run(); }
                catch (Exception ignored) {}
            });
        }).start();
    }

    /** Mesinnya MesinTransfer (murni, teruji di UjiMesinTransfer);
     * di sini hanya label dari/ke, penanya konflik dialog, dan
     * kemajuan ke kotak proses. */
    int[] jalankanTransfer(List<File> sumber, File folderTujuan, boolean pindah) {
        String labelDari = labelPenyimpanan(
                sumber.get(0).getParentFile() != null
                        ? sumber.get(0).getParentFile() : sumber.get(0));
        String labelKe = labelPenyimpanan(folderTujuan);
        MesinTransfer.Hasil h = MesinTransfer.jalankan(sumber, folderTujuan,
                pindah, () -> transferBerhenti,
                nama -> keputusanSemua != null ? keputusanSemua
                        : tanyaKonflik(nama),
                (indeks, jumlah, nama, tersalin, total, berkasBaru) ->
                        perbaruiProses(indeks, jumlah, nama,
                                labelDari, labelKe, tersalin, total,
                                berkasBaru));
        return new int[]{h.selesai, h.dilewati, h.gagal};
    }

    String labelPenyimpanan(File f) {
        String internal = Environment.getExternalStorageDirectory().getAbsolutePath();
        File sd = Penyimpanan.akarSdLama(this);
        return MesinPenyimpanan.labelPenyimpanan(f.getAbsolutePath(), internal,
                sd != null ? sd.getAbsolutePath() : null);
    }

    Boolean tanyaKonflik(String namaBerkas) {
        BerkasActivity tuan = tuanTransfer != null ? tuanTransfer.get() : null;
        if (tuan == null || tuan.isFinishing() || tuan.isDestroyed()) return null;
        CountDownLatch tunggu = new CountDownLatch(1);
        Boolean[] jawaban = {null};
        tuan.runOnUiThread(() -> {
          try {
            if (!dialogProsesTampil) tuan.tampilDialogProses(transferPindahKini);
            CheckBox kotak = new CheckBox(tuan);
            kotak.setText("Lakukan untuk semua yang namanya sama");
            kotak.setChecked(false);
            kotak.setPadding(50, 24, 50, 8);
            kotak.setContentDescription("Lakukan untuk semua yang namanya sama");
            LinearLayout wadah = new LinearLayout(tuan);
            wadah.setOrientation(LinearLayout.VERTICAL);
            wadah.setPadding(50, 16, 50, 0);
            TextView teks = new TextView(tuan);
            teks.setText("Di folder tujuan sudah ada berkas bernama sama persis. "
                    + "Berkas lama TIDAK akan ditimpa. Pilih Tempel Ganti Nama "
                    + "untuk tetap menempel dengan nama diakhiri angka, atau "
                    + "Lewati untuk tidak menempelkan berkas ini.");
            teks.setTextSize(14);
            wadah.addView(teks);
            wadah.addView(kotak);
            new AlertDialog.Builder(tuan)
                    .setTitle("Nama sama: " + namaBerkas)
                    .setView(wadah)
                    .setPositiveButton("Tempel Ganti Nama", (d, w) -> {
                        if (kotak.isChecked()) keputusanSemua = true;
                        jawaban[0] = true;
                        tunggu.countDown();
                    })
                    .setNegativeButton("Lewati", (d, w) -> {
                        if (kotak.isChecked()) keputusanSemua = false;
                        jawaban[0] = false;
                        tunggu.countDown();
                    })
                    .setCancelable(false)
                    .show();
          } catch (Exception e) {
            // Layar sudah pergi: anggap Lewati, jangan menggantung.
            tunggu.countDown();
          }
        });
        // Tunggu jawaban, tapi jangan menggantung selamanya bila
        // layar ditutup selagi dialog tampil: berkas dilewati.
        try {
            while (!tunggu.await(300, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                BerkasActivity kini = tuanTransfer != null
                        ? tuanTransfer.get() : null;
                if (kini == null || kini.isFinishing() || kini.isDestroyed()
                        || transferBerhenti)
                    return null;
            }
        } catch (Exception ignored) {}
        return jawaban[0];
    }

    void tampilDialogProses(boolean pindah) {
        transferPindahKini = pindah;
        if (isFinishing() || isDestroyed()) return;
        runOnUiThread(() -> {
            try {
                tutupDialogProses();
                LinearLayout wadah = new LinearLayout(this);
                wadah.setOrientation(LinearLayout.VERTICAL);
                wadah.setPadding(56, 32, 56, 8);
                TextView tv = new TextView(this);
                tv.setText("Menyiapkan…");
                tv.setTextSize(15);
                tv.setContentDescription("Kemajuan proses");
                ProgressBar bar = new ProgressBar(this, null,
                        android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                bar.setProgress(0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = 24;
                bar.setLayoutParams(lp);
                bar.setContentDescription("Bilah kemajuan");
                wadah.addView(tv);
                wadah.addView(bar);
                teksProses = tv;
                bilahProses = bar;
                AlertDialog d = new AlertDialog.Builder(this)
                        .setTitle(pindah ? "Memindahkan berkas" : "Menyalin berkas")
                        .setView(wadah)
                        .setPositiveButton("Sembunyikan",
                                (dialog, w) -> dialogProsesTampil = false)
                        .setNegativeButton("Tutup",
                                (dialog, w) -> transferBerhenti = true)
                        .setCancelable(false)
                        .create();
                d.setOnDismissListener(dialog -> dialogProsesTampil = false);
                dialogProses = d;
                d.show();
                dialogProsesTampil = true;
            } catch (Exception ignored) {}
        });
    }

    void tutupDialogProses() {
        try { if (dialogProses != null) dialogProses.dismiss(); }
        catch (Exception ignored) {}
        dialogProses = null;
        dialogProsesTampil = false;
        teksProses = null;
        bilahProses = null;
    }

    void perbaruiProses(int indeks, int jumlah, String nama, String dari,
                        String ke, long tersalin, long total, boolean umumkanBerkas) {
        int persen = total > 0
                ? (int) Math.max(0, Math.min(100, tersalin * 100 / total)) : 100;
        // Per potongan 64 KB berkas besar bisa ribuan panggilan;
        // gambar ulang hanya saat persen berubah atau ganti berkas.
        if (!umumkanBerkas && persen == persenTerakhir) return;
        persenTerakhir = persen;
        BerkasActivity tuan = tuanTransfer != null ? tuanTransfer.get() : null;
        if (tuan == null) return;
        tuan.runOnUiThread(() -> {
            if (teksProses == null) return;
            teksProses.setText("Berkas " + indeks + " dari " + jumlah + ": " + nama
                    + "\nDari: " + dari + "\nKe: " + ke + "\n"
                    + MesinPenyimpanan.formatUkuran1024(tersalin) + " dari "
                    + MesinPenyimpanan.formatUkuran1024(total)
                    + " (" + persen + "%)");
            if (bilahProses != null) bilahProses.setProgress(persen);
            if (umumkanBerkas)
                teksProses.announceForAccessibility(
                        "Berkas " + indeks + " dari " + jumlah + ": " + nama);
            int tonggak = persen / 25;
            if (tonggak > tonggakTerakhir) {
                tonggakTerakhir = tonggak;
                if (persen >= 25 && persen <= 99)
                    teksProses.announceForAccessibility(
                            "Kemajuan " + persen + " persen");
            }
        });
    }

    void selesaiTransferUi(int[] hasil, boolean pindah, boolean dialogSedangTampil) {
        String kata = pindah ? "dipindah" : "disalin";
        String judul, pesan;
        if (transferBerhenti) {
            judul = "Proses dihentikan";
            pesan = hasil[0] + " berkas sudah " + kata + " sebelum dihentikan.";
        } else if (hasil[2] > 0) {
            judul = "Selesai dengan catatan";
            pesan = hasil[0] + " berkas " + kata + ", " + hasil[1]
                    + " dilewati, " + hasil[2] + " gagal.";
        } else {
            judul = "Selesai";
            pesan = hasil[1] > 0
                    ? hasil[0] + " berkas berhasil " + kata + ", " + hasil[1] + " dilewati."
                    : hasil[0] + " berkas berhasil " + kata + ".";
        }
        if (!isFinishing()) Ui.toastPanjang(this, judul + ". " + pesan);
        if (!dialogSedangTampil) notifBerkas(judul, pesan, 5000);
        if (!transferBerhenti && hasil[2] == 0 && hasil[0] > 0)
            Ui.nadaSelesai(this, pindah ? Ui.NADA_PINDAH : Ui.NADA_SALIN);
        keputusanSemua = null;
    }

    // ===== Notifikasi operasi berkas (NotificationHelper lama) =====

    void notifBerkas(String judul, String pesan, long sembunyiMs) {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26
                    && nm.getNotificationChannel("pla_file_channel") == null) {
                NotificationChannel kanal = new NotificationChannel(
                        "pla_file_channel", "Operasi File",
                        NotificationManager.IMPORTANCE_DEFAULT);
                kanal.setDescription("Notifikasi operasi file");
                kanal.setShowBadge(false);
                nm.createNotificationChannel(kanal);
            }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, "pla_file_channel")
                    : new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.ic_menu_save)
                    .setContentTitle(judul)
                    .setContentText(pesan)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true);
            nm.notify(1003, b.build());
            if (sembunyiMs > 0)
                new Handler(Looper.getMainLooper()).postDelayed(
                        () -> nm.cancel(1003), sembunyiMs);
        } catch (Exception ignored) {}
    }
}
