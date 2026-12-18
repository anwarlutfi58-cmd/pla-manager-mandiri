package com.pla.manajermandiri;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.pla.manajermandiri.mesin.MesinBerkas;
import com.pla.manajermandiri.mesin.MesinPdf;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * PLA TXT ke PDF: banyak berkas teks menjadi banyak PDF atau satu PDF
 * gabungan, dengan tanda air dan kata sandi, memakai MesinPdf buatan
 * sendiri. Hasil tersimpan di folder PlaProjects/TXT_ke_PDF.
 */
public class PdfActivity extends Activity {
    private static final int PILIH_TEKS = 40;
    private static final int PILIH_PDF = 41;
    private static final String KUNCI_RIWAYAT = "pdf_riwayat_txt_ke_pdf";

    private final List<MesinPdf.Dokumen> berkasDipilih = new ArrayList<>();
    private final List<String> namaBerkas = new ArrayList<>();

    private LinearLayout daftarBerkas, daftarRiwayat, wadahPengaturan;
    private TextView hasilTerakhir, statusSunting;
    private EditText kolomJudul, kolomIsi, kolomUkuran, kolomSpasi;
    private EditText kolomPenulis, kolomTandaAir, kolomSandi;
    private CheckBox centangTebal, centangMiring, centangJudulKepala;
    private CheckBox centangNomor, centangTanggalKaki, centangTanggalNama;
    private Button tombolMode, tombolUbah;

    private boolean modeGabungan = false;
    private String ukuranKertas = "A4";
    private String orientasi = "Tegak";
    private String margin = "Sedang";
    private String perataan = "Kiri";
    private String jenisHuruf = "Biasa";

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout isi = new LinearLayout(this);
        Ui.judul(this, isi, "PLA TXT ke PDF");

        Ui.tombol(this, isi, "Pilih Berkas Teks (Bisa Banyak)", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("text/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, PILIH_TEKS);
        });

        Ui.teks(this, isi, "Berkas yang Akan Diubah");
        daftarBerkas = new LinearLayout(this);
        daftarBerkas.setOrientation(LinearLayout.VERTICAL);
        isi.addView(daftarBerkas);
        tampilkanDaftarBerkas();

        kolomJudul = kolomTeks(isi, "Judul Dokumen", false);
        kolomIsi = kolomTeks(isi, "Isi Teks", true);
        String judulAwal = getIntent().getStringExtra("judul");
        if (judulAwal != null) kolomJudul.setText(judulAwal);
        String teksAwal = getIntent().getStringExtra("teks");
        if (teksAwal != null) kolomIsi.setText(teksAwal);

        tombolMode = Ui.tombol(this, isi,
                "Mode Konversi: Banyak Berkas, Banyak PDF", v -> {
                    modeGabungan = !modeGabungan;
                    String label = modeGabungan
                            ? "Mode Konversi: Banyak Berkas, Satu PDF Gabungan"
                            : "Mode Konversi: Banyak Berkas, Banyak PDF";
                    tombolMode.setText(label);
                    tombolMode.setContentDescription(label);
                });

        Button tombolPengaturan = Ui.tombol(this, isi,
                "Pengaturan Halaman dan Teks", v -> {
                    boolean buka = wadahPengaturan.getVisibility() != View.VISIBLE;
                    wadahPengaturan.setVisibility(buka ? View.VISIBLE : View.GONE);
                    v.setContentDescription("Pengaturan Halaman dan Teks, "
                            + (buka ? "terbuka" : "tertutup"));
                });
        tombolPengaturan.setContentDescription(
                "Pengaturan Halaman dan Teks, tertutup");

        wadahPengaturan = new LinearLayout(this);
        wadahPengaturan.setOrientation(LinearLayout.VERTICAL);
        wadahPengaturan.setVisibility(View.GONE);
        isi.addView(wadahPengaturan);

        tombolBerganti(wadahPengaturan, "Ukuran Kertas",
                new String[]{"A4", "A5", "Letter", "Legal"}, 0,
                nilai -> ukuranKertas = nilai);
        tombolBerganti(wadahPengaturan, "Orientasi",
                new String[]{"Tegak", "Mendatar"}, 0,
                nilai -> orientasi = nilai);
        tombolBerganti(wadahPengaturan, "Margin",
                new String[]{"Kecil", "Sedang", "Besar"}, 1,
                nilai -> margin = nilai);
        tombolBerganti(wadahPengaturan, "Perataan Teks",
                new String[]{"Kiri", "Tengah", "Kanan", "Rata"}, 0,
                nilai -> perataan = nilai);
        tombolBerganti(wadahPengaturan, "Jenis Huruf",
                new String[]{"Biasa", "Times", "Courier"}, 0,
                nilai -> jenisHuruf = nilai);
        centangTebal = Ui.centang(this, wadahPengaturan, "Huruf Tebal");
        centangMiring = Ui.centang(this, wadahPengaturan, "Huruf Miring");
        kolomUkuran = Ui.kolom(this, wadahPengaturan, "Ukuran Huruf", "11",
                "poin", null);
        kolomSpasi = Ui.kolom(this, wadahPengaturan, "Spasi Baris", "1,15",
                "kali", null);
        centangJudulKepala = Ui.centang(this, wadahPengaturan,
                "Judul Dokumen sebagai Kepala Halaman Pertama");
        centangNomor = Ui.centang(this, wadahPengaturan,
                "Nomor Halaman di Kaki (Halaman X dari Y)");
        centangTanggalKaki = Ui.centang(this, wadahPengaturan,
                "Tanggal Pembuatan di Kaki Halaman");
        centangTanggalNama = Ui.centang(this, wadahPengaturan,
                "Tambahkan Tanggal pada Nama Hasil");
        kolomPenulis = kolomTeks(wadahPengaturan,
                "Nama Penulis (untuk data PDF, boleh kosong)", false);
        kolomTandaAir = kolomTeks(wadahPengaturan,
                "Tanda Air Teks (boleh kosong)", false);
        kolomSandi = kolomTeks(wadahPengaturan,
                "Kata Sandi PDF (boleh kosong, tidak disimpan)", false);
        kolomSandi.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        tombolUbah = Ui.tombol(this, isi, "Ubah ke PDF Sekarang",
                v -> ubahKePdf());

        Ui.teks(this, isi, "Hasil Terakhir");
        hasilTerakhir = Ui.teks(this, isi, "Belum ada hasil");

        Ui.teks(this, isi, "Riwayat Hasil");
        daftarRiwayat = new LinearLayout(this);
        daftarRiwayat.setOrientation(LinearLayout.VERTICAL);
        isi.addView(daftarRiwayat);
        tampilkanRiwayat();

        Ui.teks(this, isi, "Sunting PDF Hasil");
        Ui.tombol(this, isi, "Pilih PDF untuk Disunting Teksnya", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("application/pdf");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, PILIH_PDF);
        });
        statusSunting = Ui.teks(this, isi, "Belum ada PDF dipilih untuk disunting");

        setContentView(Ui.layar(this, isi));

        String path = getIntent().getStringExtra("path");
        if (path != null && path.toLowerCase(Locale.US).endsWith(".pdf")) {
            File berkas = new File(path);
            if (berkas.isFile()) suntingDariBerkas(berkas, berkas.getName());
        }
    }

    /** Kolom teks berlabel jelas untuk TalkBack. */
    private EditText kolomTeks(LinearLayout wadah, String label, boolean banyakBaris) {
        Ui.teks(this, wadah, label);
        EditText e = new EditText(this);
        e.setHint(label);
        e.setContentDescription("Kolom " + label);
        if (banyakBaris) {
            e.setMinLines(8);
            e.setGravity(Gravity.TOP);
            e.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
        wadah.addView(e);
        return e;
    }

    /** Tombol pilihan yang berganti nilai setiap diketuk. */
    private void tombolBerganti(LinearLayout wadah, String awalan,
                                String[] pilihan, int awal,
                                java.util.function.Consumer<String> berubah) {
        int[] indeks = {awal};
        Button tombol = Ui.tombol(this, wadah, awalan + ": " + pilihan[awal],
                v -> {
                    indeks[0] = (indeks[0] + 1) % pilihan.length;
                    String label = awalan + ": " + pilihan[indeks[0]];
                    ((Button) v).setText(label);
                    v.setContentDescription(label);
                    berubah.accept(pilihan[indeks[0]]);
                });
        tombol.setContentDescription(awalan + ": " + pilihan[awal]);
    }

    private void tampilkanDaftarBerkas() {
        daftarBerkas.removeAllViews();
        if (namaBerkas.isEmpty()) {
            Ui.teks(this, daftarBerkas,
                    "Belum ada berkas dipilih, ketik isi teks di bawah");
            return;
        }
        for (int i = 0; i < namaBerkas.size(); i++) {
            final int indeks = i;
            String label = namaBerkas.get(i)
                    + ", ketuk untuk menghapus dari daftar";
            Ui.tombol(this, daftarBerkas, label, v -> {
                berkasDipilih.remove(indeks);
                namaBerkas.remove(indeks);
                tampilkanDaftarBerkas();
            });
        }
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == PILIH_TEKS) {
            List<Uri> daftarUri = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++)
                    daftarUri.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                daftarUri.add(data.getData());
            }
            if (!daftarUri.isEmpty()) bacaBerkasTeks(daftarUri);
        } else if (req == PILIH_PDF && data.getData() != null) {
            suntingDariUri(data.getData());
        }
    }

    private void bacaBerkasTeks(List<Uri> daftarUri) {
        new Thread(() -> {
            List<MesinPdf.Dokumen> dokumenBaru = new ArrayList<>();
            List<String> namaBaru = new ArrayList<>();
            String galat = null;
            for (Uri uri : daftarUri) {
                try {
                    String nama = namaTampil(uri);
                    String teks = new String(bacaSemua(uri),
                            StandardCharsets.UTF_8);
                    dokumenBaru.add(new MesinPdf.Dokumen(
                            tanpaEkstensi(nama), teks));
                    namaBaru.add(nama);
                } catch (Exception e) {
                    galat = e.getMessage();
                }
            }
            String galatAkhir = galat;
            runOnUiThread(() -> {
                berkasDipilih.addAll(dokumenBaru);
                namaBerkas.addAll(namaBaru);
                tampilkanDaftarBerkas();
                if (!namaBaru.isEmpty())
                    Ui.toast(this, namaBaru.size() + " berkas teks dipilih");
                else
                    Ui.toast(this, "Gagal membaca berkas: " + galatAkhir);
            });
        }).start();
    }

    private byte[] bacaSemua(Uri uri) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            if (in == null) throw new Exception("berkas tidak bisa dibuka");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toByteArray();
        }
    }

    private String namaTampil(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String nama = c.getString(0);
                if (nama != null && !nama.isEmpty()) return nama;
            }
        } catch (Exception ignored) {}
        String segmen = uri.getLastPathSegment();
        return segmen == null || segmen.isEmpty() ? "dokumen.txt" : segmen;
    }

    private static String tanpaEkstensi(String nama) {
        int titik = nama.lastIndexOf('.');
        return titik > 0 ? nama.substring(0, titik) : nama;
    }

    private MesinPdf.Opsi bacaOpsi() {
        MesinPdf.Opsi o = new MesinPdf.Opsi();
        o.ukuranKertas = ukuranKertas;
        o.mendatar = orientasi.equals("Mendatar");
        o.margin = margin;
        o.perataan = perataan;
        o.jenisHuruf = jenisHuruf;
        o.tebal = centangTebal.isChecked();
        o.miring = centangMiring.isChecked();
        o.ukuranHuruf = Math.max(6, Math.min(48, Ui.nilai(kolomUkuran, 11)));
        o.spasiBaris = Math.max(0.8, Math.min(3.0, Ui.nilai(kolomSpasi, 1.15)));
        o.judulKepala = centangJudulKepala.isChecked();
        o.nomorHalaman = centangNomor.isChecked();
        o.tanggalKaki = centangTanggalKaki.isChecked();
        o.penulis = kolomPenulis.getText().toString().trim();
        o.tandaAir = kolomTandaAir.getText().toString().trim();
        o.kataSandi = kolomSandi.getText().toString();
        return o;
    }

    private void ubahKePdf() {
        List<MesinPdf.Dokumen> dokumen = new ArrayList<>(berkasDipilih);
        if (dokumen.isEmpty()) {
            String judul = kolomJudul.getText().toString().trim();
            String teks = kolomIsi.getText().toString();
            if (teks.trim().isEmpty()) {
                Ui.toast(this, "Pilih berkas teks atau ketik isi teks dulu");
                return;
            }
            dokumen.add(new MesinPdf.Dokumen(
                    judul.isEmpty() ? "Dokumen" : judul, teks));
        }
        MesinPdf.Opsi opsi = bacaOpsi();
        boolean gabungan = modeGabungan;
        boolean tanggalNama = centangTanggalNama.isChecked();
        tombolUbah.setEnabled(false);
        hasilTerakhir.setText("Sedang mengubah ke PDF");
        new Thread(() -> {
            try {
                File folder = new File(Environment.getExternalStorageDirectory(),
                        "PlaProjects/TXT_ke_PDF");
                if (!folder.isDirectory() && !folder.mkdirs())
                    throw new Exception("folder PlaProjects/TXT_ke_PDF"
                            + " tidak bisa dibuat");
                List<File> hasil = new ArrayList<>();
                if (gabungan && dokumen.size() > 1) {
                    byte[] pdf = MesinPdf.buatPdf(dokumen, opsi);
                    hasil.add(simpan(folder,
                            dokumen.get(0).judul + "_gabungan",
                            tanggalNama, pdf));
                } else {
                    for (MesinPdf.Dokumen dok : dokumen) {
                        byte[] pdf = MesinPdf.buatPdfSatu(
                                dok.judul, dok.teks, opsi);
                        hasil.add(simpan(folder, dok.judul, tanggalNama, pdf));
                    }
                }
                runOnUiThread(() -> {
                    tombolUbah.setEnabled(true);
                    kolomSandi.setText("");
                    tambahRiwayat(hasil);
                    File terakhir = hasil.get(hasil.size() - 1);
                    if (hasil.size() == 1) {
                        hasilTerakhir.setText(terakhir.getName() + ", "
                                + formatUkuran(terakhir.length())
                                + ", tersimpan di " + terakhir.getAbsolutePath());
                    } else {
                        hasilTerakhir.setText(hasil.size()
                                + " PDF tersimpan di " + folder.getAbsolutePath()
                                + ", terakhir " + terakhir.getName() + ", "
                                + formatUkuran(terakhir.length()));
                    }
                    Ui.toast(this, "Selesai, " + hasil.size()
                            + " PDF tersimpan di PlaProjects/TXT_ke_PDF");
                    Ui.nadaSelesai(this);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    tombolUbah.setEnabled(true);
                    hasilTerakhir.setText("Gagal mengubah ke PDF");
                    Ui.toast(this, "Gagal: " + e.getMessage());
                });
            }
        }).start();
    }

    private File simpan(File folder, String judul, boolean tanggalNama,
                        byte[] pdf) throws Exception {
        String dasar = namaAman(judul);
        if (tanggalNama)
            dasar += "_" + new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    .format(new Date());
        File tujuan = new File(folder, dasar + ".pdf");
        int nomor = 2;
        while (tujuan.exists())
            tujuan = new File(folder, dasar + " (" + nomor++ + ").pdf");
        Files.write(tujuan.toPath(), pdf);
        return tujuan;
    }

    private static String namaAman(String judul) {
        String nama = judul == null ? "" : judul.trim()
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        if (nama.length() > 80) nama = nama.substring(0, 80).trim();
        return nama.isEmpty() ? "Dokumen" : nama;
    }

    private static String formatUkuran(long byteUkuran) {
        if (byteUkuran < 1024) return byteUkuran + " byte";
        return String.format(new Locale("id", "ID"), "%.1f KB",
                byteUkuran / 1024.0);
    }

    // ---------------- Riwayat hasil (tersimpan di prefs) ----------------

    private void tambahRiwayat(List<File> hasil) {
        List<String[]> baris = bacaRiwayat();
        List<String[]> baru = new ArrayList<>();
        for (File f : hasil)
            baru.add(new String[]{f.getName(),
                    String.valueOf(f.length()), f.getAbsolutePath()});
        for (String[] lama : baris) {
            boolean sama = false;
            for (String[] b : baru) if (b[2].equals(lama[2])) sama = true;
            if (!sama) baru.add(lama);
        }
        while (baru.size() > 30) baru.remove(baru.size() - 1);
        StringBuilder simpan = new StringBuilder();
        for (String[] b : baru)
            simpan.append(b[0]).append('\t').append(b[1]).append('\t')
                    .append(b[2]).append('\n');
        Ui.prefs(this).edit().putString(KUNCI_RIWAYAT, simpan.toString()).apply();
        tampilkanRiwayat();
    }

    private List<String[]> bacaRiwayat() {
        List<String[]> baris = new ArrayList<>();
        String mentah = Ui.prefs(this).getString(KUNCI_RIWAYAT, "");
        if (mentah == null) return baris;
        for (String satu : mentah.split("\n")) {
            String[] bagian = satu.split("\t", -1);
            if (bagian.length == 3 && !bagian[0].isEmpty()) baris.add(bagian);
        }
        return baris;
    }

    private void tampilkanRiwayat() {
        daftarRiwayat.removeAllViews();
        List<String[]> baris = bacaRiwayat();
        if (baris.isEmpty()) {
            Ui.teks(this, daftarRiwayat, "Belum ada riwayat hasil");
            return;
        }
        for (String[] b : baris) {
            long ukuran = 0;
            try { ukuran = Long.parseLong(b[1]); } catch (Exception ignored) {}
            String label = b[0] + ", " + formatUkuran(ukuran)
                    + ", ketuk untuk menyunting teksnya";
            Ui.tombol(this, daftarRiwayat, label,
                    v -> suntingDariBerkas(new File(b[2]), b[0]));
        }
    }

    // ---------------- Sunting PDF hasil ----------------

    private void suntingDariBerkas(File berkas, String nama) {
        if (!berkas.isFile()) {
            Ui.toast(this, "Berkas hasil tidak ditemukan: " + nama);
            statusSunting.setText("Berkas hasil tidak ditemukan: " + nama);
            return;
        }
        new Thread(() -> {
            try {
                byte[] pdf = Files.readAllBytes(berkas.toPath());
                runOnUiThread(() -> tampilkanTeksSuntingan(pdf, nama));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Gagal membaca PDF: " + e.getMessage()));
            }
        }).start();
    }

    private void suntingDariUri(Uri uri) {
        new Thread(() -> {
            try {
                String nama = namaTampil(uri);
                byte[] pdf = bacaSemua(uri);
                runOnUiThread(() -> tampilkanTeksSuntingan(pdf, nama));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.toast(this,
                        "Gagal membaca PDF: " + e.getMessage()));
            }
        }).start();
    }

    private void tampilkanTeksSuntingan(byte[] pdf, String nama) {
        String mentah = new String(pdf, StandardCharsets.ISO_8859_1);
        if (mentah.contains("/Encrypt")) {
            statusSunting.setText(nama
                    + " berkatasandi, teksnya tidak bisa diekstrak");
            Ui.toast(this, "PDF berkatasandi, teks tidak bisa diekstrak");
            return;
        }
        String teks = MesinBerkas.ekstrakTeksPdf(pdf);
        StringBuilder bersih = new StringBuilder();
        for (String baris : teks.split("\n")) {
            if (baris.trim().matches("Halaman \\d+ dari \\d+")) continue;
            bersih.append(baris).append('\n');
        }
        kolomJudul.setText(tanpaEkstensi(nama));
        kolomIsi.setText(bersih.toString().trim());
        statusSunting.setText("Teks dari " + nama
                + " siap disunting di kolom Isi Teks");
        Ui.nadaSelesai(this);
    }
}
