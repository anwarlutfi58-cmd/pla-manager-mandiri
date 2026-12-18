package com.pla.manajermandiri;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bagian PengaturanActivity: diagnostik MediaStore berkas titik dan angka kategori.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk PengaturanActivity, bukan layar/kelas tersendiri. */
abstract class PengaturanDiagnostik extends PengaturanTersembunyi {
    // ===== Diagnostik MediaStore persis DotFileDiagnostics lama =====
    static boolean jalurTitik(String path) {
        if (path == null) return false;
        for (String seg : path.replace('\\', '/').split("/"))
            if (seg.length() > 1 && seg.startsWith(".")) return true;
        return false;
    }

    static boolean barisTitik(String nama, String rel, String data) {
        if (nama != null && !nama.isEmpty() && nama.startsWith(".")) return true;
        if (rel != null && !rel.isEmpty() && jalurTitik(rel)) return true;
        return data != null && !data.isEmpty() && jalurTitik(data);
    }

    String periksaBerkasTitik() {
        boolean sembunyi = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        boolean tampilSemua = !sembunyi;
        boolean adaRel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        StringBuilder sb = new StringBuilder();
        sb.append("HASIL PEMERIKSAAN BERKAS TITIK\n");
        sb.append("Waktu pemeriksaan: ").append(new SimpleDateFormat(
                "dd-MM-yyyy HH:mm:ss", Locale.US).format(new Date())).append("\n\n");
        sb.append("=== NILAI SAKLAR ===\n");
        sb.append("Nilai mentah showHiddenFiles (yang dibaca saringan): ")
                .append(tampilSemua).append("\n");
        sb.append(tampilSemua
                ? "Arti nilai mentah: saringan titik TIDAK bekerja — semua berkas ditampilkan.\n"
                : "Arti nilai mentah: saringan titik BEKERJA — berkas titik disembunyikan.\n");
        sb.append("Nilai hideDotFiles (yang ditampilkan saklar Sembunyikan): ")
                .append(sembunyi).append("\n");
        sb.append(sembunyi ? "Arti nilai saklar: saklar Sembunyikan NYALA.\n"
                : "Arti nilai saklar: saklar Sembunyikan MATI.\n");
        sb.append("Kedua nilai searah: ")
                .append(sembunyi == !tampilSemua ? "Ya" : "TIDAK — INI MASALAHNYA")
                .append(" (hideDotFiles harus selalu kebalikan showHiddenFiles).\n");
        if (tampilSemua)
            sb.append("Catatan: saklar sedang di posisi TAMPILKAN SEMUA, jadi pada pemeriksaan ini saringan titik memang tidak membuang baris apa pun. Untuk menguji penyembunyian, nyalakan saklar Sembunyikan dulu lalu periksa lagi.\n");
        sb.append("\n");
        rantaiKategori(sb, "AUDIO", MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                tampilSemua, adaRel, true);
        rantaiKategori(sb, "GAMBAR", MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                tampilSemua, adaRel, false);
        rantaiKategori(sb, "VIDEO", MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                tampilSemua, adaRel, false);
        sb.append("=== PEMINDAIAN DISK LANGSUNG — FOLDER MUSIK ===\n");
        File musikInternal = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_MUSIC);
        pindaiMusik(sb, musikInternal, "Memori telepon");
        File sd = Penyimpanan.akarSd(this);
        if (sd == null) sb.append("Kartu SD: tidak ada kartu SD yang terbaca.\n");
        else pindaiMusik(sb, new File(sd, "Music"), "Kartu SD");
        sb.append("\nSelesai. Salin seluruh teks ini dan kirimkan ke Mawar untuk dibaca hasilnya.\n");
        return sb.toString();
    }

    void rantaiKategori(StringBuilder sb, String label, Uri uri,
                        boolean tampilSemua, boolean adaRel, boolean contoh) {
        String[] proj = adaRel
                ? new String[]{MediaStore.MediaColumns.DATA,
                        MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.RELATIVE_PATH}
                : new String[]{MediaStore.MediaColumns.DATA,
                        MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE};
        int mentah = 0, namaTitik = 0, relTitik = 0, dataTitik = 0;
        List<String[]> contohBaris = new ArrayList<>();
        try (Cursor c = getContentResolver().query(uri, proj, null, null, null)) {
            if (c != null) {
                int iData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                int iNama = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
                int iRel = adaRel ? c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                while (c.moveToNext()) {
                    mentah++;
                    String nama = iNama >= 0 ? c.getString(iNama) : null;
                    String rel = iRel >= 0 ? c.getString(iRel) : null;
                    String data = iData >= 0 ? c.getString(iData) : null;
                    if (nama != null && !nama.isEmpty() && nama.startsWith(".")) namaTitik++;
                    if (rel != null && !rel.isEmpty() && jalurTitik(rel)) relTitik++;
                    if (data != null && !data.isEmpty() && jalurTitik(data)) dataTitik++;
                    if (contoh && contohBaris.size() < 5 && barisTitik(nama, rel, data))
                        contohBaris.add(new String[]{nama, rel, data,
                                String.valueOf(data != null && !data.isEmpty()
                                        && new File(data).exists())});
                }
            }
        } catch (Exception ignored) {}
        String pilihan = MediaStore.MediaColumns.SIZE + " > 0";
        if (!tampilSemua) {
            String nama = MediaStore.MediaColumns.DISPLAY_NAME;
            StringBuilder ex = new StringBuilder("(").append(nama)
                    .append(" IS NULL OR ").append(nama).append(" NOT LIKE '.%')");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                String rel = MediaStore.MediaColumns.RELATIVE_PATH;
                ex.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                        .append(" NOT LIKE '.%')");
                ex.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                        .append(" NOT LIKE '%/.%')");
            } else {
                String data = MediaStore.MediaColumns.DATA;
                ex.append(" AND (").append(data).append(" IS NULL OR ").append(data)
                        .append(" NOT LIKE '%/.%')");
            }
            pilihan += " AND (" + ex + ")";
        }
        int sesudahKueri = 0, buangAplikasi = 0, buangHilang = 0, buangTitik = 0, akhir = 0;
        try (Cursor c = getContentResolver().query(uri, proj, pilihan, null, null)) {
            if (c != null) {
                int iData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                int iNama = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
                int iRel = adaRel ? c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                while (c.moveToNext()) {
                    sesudahKueri++;
                    String data = iData >= 0 ? c.getString(iData) : null;
                    if (data == null) data = "";
                    if (data.contains("/Android/data/") || data.contains("/Android/obb/")) {
                        buangAplikasi++; continue;
                    }
                    if (data.isEmpty() || !new File(data).exists()) {
                        buangHilang++; continue;
                    }
                    String nama = iNama >= 0 ? c.getString(iNama) : null;
                    String rel = iRel >= 0 ? c.getString(iRel) : null;
                    if (!tampilSemua && barisTitik(nama, rel, data)) {
                        buangTitik++; continue;
                    }
                    akhir++;
                }
            }
        } catch (Exception ignored) {}
        sb.append("=== KATEGORI ").append(label).append(" (daftar sistem MediaStore) ===\n");
        sb.append("Jumlah baris TANPA saringan apa pun: ").append(mentah).append("\n");
        sb.append("Baris yang nama tampilannya diawali titik: ").append(namaTitik).append("\n");
        if (adaRel) sb.append("Baris yang jalur foldernya (jalur relatif) memuat folder titik: ")
                .append(relTitik).append("\n");
        else sb.append("Baris yang jalur foldernya (jalur relatif) memuat folder titik: "
                + "tidak tersedia di versi Android ini\n");
        sb.append("Baris yang alamat lengkapnya (DATA) memuat folder titik: ")
                .append(dataTitik).append("\n");
        sb.append("Jumlah sesudah saringan di tingkat kueri: ").append(sesudahKueri).append("\n");
        sb.append("Terbuang sesudah ambil karena folder aplikasi (Android/data atau Android/obb): ")
                .append(buangAplikasi).append("\n");
        sb.append("Terbuang sesudah ambil karena berkasnya sudah tidak ada di alamat DATA: ")
                .append(buangHilang).append("\n");
        sb.append("Terbuang sesudah ambil karena baris titik: ").append(buangTitik).append("\n");
        sb.append("Jumlah akhir sesudah semua saringan kode: ").append(akhir).append("\n");
        sb.append("Angka yang dipakai Beranda untuk ").append(label).append(": ")
                .append(angkaBeranda(uri)).append("\n\n");
        if (contoh) {
            sb.append("=== CONTOH BARIS TITIK DI ").append(label)
                    .append(" (paling banyak 5) ===\n");
            if (contohBaris.isEmpty())
                sb.append("Tidak ada baris titik yang ditemukan di kategori ")
                        .append(label).append(".\n");
            for (int i = 0; i < contohBaris.size(); i++) {
                String[] ex = contohBaris.get(i);
                sb.append("Contoh ").append(i + 1).append("\n");
                sb.append("Nama tampilan: ").append(ex[0] != null ? ex[0] : "(kosong)").append("\n");
                sb.append("Jalur relatif: ")
                        .append(ex[1] != null ? ex[1] : "(tidak tersedia)").append("\n");
                sb.append("Alamat DATA: ").append(ex[2] != null ? ex[2] : "(kosong)").append("\n");
                sb.append("Berkas masih ada di alamat DATA: ")
                        .append("true".equals(ex[3]) ? "Ya" : "Tidak").append("\n");
            }
            sb.append("\n");
        }
    }

    /** Angka kategori yang sama dengan hitungan Beranda (MainActivity). */
    int angkaBeranda(Uri uri) {
        boolean sembunyi = Ui.prefs(this).getBoolean("sembunyi_titik", true);
        Set<String> tersembunyi = Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
        int jumlah = 0;
        try (Cursor c = getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DISPLAY_NAME},
                MediaStore.MediaColumns.SIZE + " > 0", null, null)) {
            if (c != null) while (c.moveToNext()) {
                String path = c.getString(0);
                if (path == null || path.contains("/Android/data/")
                        || path.contains("/Android/obb/")) continue;
                if (!new File(path).exists()) continue;
                if (sembunyi && barisTitik(c.getString(2), null, path)) continue;
                if (tersembunyi.contains(path)) continue;
                jumlah++;
            }
        } catch (Exception ignored) {}
        return jumlah;
    }

    void pindaiMusik(StringBuilder sb, File akar, String label) {
        sb.append(label).append(" (").append(akar.getAbsolutePath()).append("):\n");
        if (!akar.exists() || !akar.isDirectory()) {
            sb.append("Folder Musik tidak ditemukan di tempat ini.\n");
            return;
        }
        int folderTitik = 0, berkasTitik = 0, berkasDiTitik = 0, diperiksa = 0;
        String galat = null;
        try {
            ArrayDeque<Object[]> antre = new ArrayDeque<>();
            antre.add(new Object[]{akar, 0, false});
            while (!antre.isEmpty() && diperiksa < 4000) {
                Object[] butir = antre.removeFirst();
                File item = (File) butir[0];
                int dalam = (Integer) butir[1];
                boolean diDalamTitik = (Boolean) butir[2];
                File[] anak = item.listFiles();
                if (anak == null) continue;
                for (File f : anak) {
                    if (diperiksa >= 4000) break;
                    diperiksa++;
                    boolean titik = f.getName().length() > 1 && f.getName().startsWith(".");
                    if (f.isDirectory()) {
                        if (titik) folderTitik++;
                        if (dalam < 3) antre.add(new Object[]{f, dalam + 1, diDalamTitik || titik});
                    } else {
                        if (titik) berkasTitik++;
                        else if (diDalamTitik) berkasDiTitik++;
                    }
                }
            }
        } catch (Exception e) {
            galat = e.getMessage();
        }
        sb.append("Folder berawalan titik: ").append(folderTitik).append("\n");
        sb.append("Berkas berawalan titik: ").append(berkasTitik).append("\n");
        sb.append("Berkas biasa di dalam folder titik: ").append(berkasDiTitik).append("\n");
        sb.append("Jumlah entri yang diperiksa: ").append(diperiksa).append("\n");
        if (galat != null) sb.append("Catatan: pemindaian berhenti karena ").append(galat).append("\n");
    }
}
