package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bagian kepala + jejak folder, pencarian, tandai, label dan gambar daftar
 * layar Berkas. Kelas induk BerkasActivity, bukan layar tersendiri. */
abstract class BerkasKepalaDaftar extends BerkasDasar {
    // ===== Kepala + jejak =====

    String namaKategori() {
        switch (kategori == null ? "" : kategori) {
            case "audio": return "Audio";
            case "video": return "Video";
            case "gambar": return "Gambar";
            case "dokumen": return "Dokumen";
            default: return "Media";
        }
    }

    String namaAkarPenjelajah() {
        String internal = Environment.getExternalStorageDirectory().getAbsolutePath();
        File sd = Penyimpanan.akarSdLama(this);
        String unduhan = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS).getAbsolutePath();
        String akar = folderAkar.getAbsolutePath();
        if (akar.equals(internal)) return "Memori Telepon";
        if (sd != null && akar.equals(sd.getAbsolutePath())) return "Kartu SD";
        if (akar.equals(unduhan)) return "Unduhan";
        return folderAkar.getName().isEmpty() ? akar : folderAkar.getName();
    }

    List<File> rantaiJejak() {
        List<File> rantai = new ArrayList<>();
        rantai.add(folderAkar);
        String akar = folderAkar.getAbsolutePath();
        String kini = folderKini.getAbsolutePath();
        if (!kini.equals(akar) && kini.startsWith(akar + File.separator)) {
            File acc = folderAkar;
            for (String seg : kini.substring(akar.length() + 1).split(File.separator)) {
                if (seg.isEmpty()) continue;
                acc = new File(acc, seg);
                rantai.add(acc);
            }
        }
        return rantai;
    }

    Button tombolJejak(LinearLayout jejak, String label, String cd,
                       View.OnClickListener klik) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(cd);
        WarnaAksen.terapkan(this, b);
        b.setOnClickListener(klik);
        jejak.addView(b);
        return b;
    }

    void pisahJejak(LinearLayout jejak, String teks) {
        TextView t = new TextView(this);
        t.setText(teks);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        jejak.addView(t);
    }

    void gambarKepala() {
        wadahKepala.removeAllViews();
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        Button kembali = new Button(this);
        kembali.setText("Kembali");
        kembali.setContentDescription("Kembali");
        WarnaAksen.terapkan(this, kembali);
        kembali.setOnClickListener(v -> tanganiKembali());
        baris.addView(kembali);
        wadahKepala.addView(baris);

        if (kategoriMode()) {
            setTitle(namaKategori());
            Ui.judul(this, wadahKepala, namaKategori());
            LinearLayout jejak = new LinearLayout(this);
            jejak.setOrientation(LinearLayout.HORIZONTAL);
            jejak.setGravity(Gravity.CENTER_VERTICAL);
            tombolJejak(jejak, "Beranda", "Beranda", v -> muatAkarKategori());
            if (folderKategori != null) {
                pisahJejak(jejak, "  ›  ");
                TextView nama = new TextView(this);
                nama.setText("📁 " + folderKategori.getName());
                nama.setTextSize(15);
                jejak.addView(nama);
            }
            wadahKepala.addView(jejak);
            teksPenyimpanan = null;
            perbaruiUiPilihan();
            return;
        }

        // Judul jendela = folder yang sedang dibuka (jejak terakhir),
        // bukan nama aplikasi.
        setTitle(folderKini.getAbsolutePath().equals(folderAkar.getAbsolutePath())
                ? namaAkarPenjelajah() : folderKini.getName());
        LinearLayout jejak = new LinearLayout(this);
        jejak.setOrientation(LinearLayout.HORIZONTAL);
        jejak.setGravity(Gravity.CENTER_VERTICAL);
        tombolJejak(jejak, "Beranda", "Ke Beranda", v -> finish());
        List<File> rantai = rantaiJejak();
        for (int i = 0; i < rantai.size(); i++) {
            pisahJejak(jejak, "›");
            String label = i == 0 ? namaAkarPenjelajah() : rantai.get(i).getName();
            if (i == rantai.size() - 1) {
                TextView kini = new TextView(this);
                kini.setText(label);
                kini.setTextSize(15);
                kini.setTypeface(kini.getTypeface(), android.graphics.Typeface.BOLD);
                kini.setContentDescription(label + ", folder saat ini");
                kini.setFocusable(true);
                jejak.addView(kini);
            } else {
                final int indeks = i;
                tombolJejak(jejak, label, "Ke " + label,
                        v -> lompatKeTingkat(rantai, indeks));
            }
        }
        wadahKepala.addView(jejak);
        teksPenyimpanan = new TextView(this);
        teksPenyimpanan.setText("0% DIGUNAKAN");
        teksPenyimpanan.setTextSize(11);
        wadahKepala.addView(teksPenyimpanan);
        try {
            StatFs stat = new StatFs(folderKini.getAbsolutePath());
            long total = stat.getBlockSizeLong() * stat.getBlockCountLong();
            long terpakai = total - stat.getBlockSizeLong() * stat.getAvailableBlocksLong();
            if (total > 0) teksPenyimpanan.setText((int) (terpakai * 100.0 / total) + "%");
        } catch (Exception ignored) {}
        perbaruiUiPilihan();
    }

    void lompatKeTingkat(List<File> rantai, int indeks) {
        File tujuan = rantai.get(indeks);
        if (tujuan.getAbsolutePath().equals(folderKini.getAbsolutePath())) return;
        if (wadahCari.getVisibility() == View.VISIBLE) tutupPencarian();
        tutupModeTandai();
        tumpukanNav.clear();
        for (int i = 0; i < indeks; i++) tumpukanNav.addLast(rantai.get(i));
        muatFolder(tujuan);
        fokusKeDaftar();
    }

    boolean diDalamAkar(File dir) {
        String akar = folderAkar.getAbsolutePath();
        String p = dir.getAbsolutePath();
        return p.equals(akar) || p.startsWith(akar + File.separator);
    }

    void fokusKeDaftar() {
        gulirDaftar.post(() -> gulirDaftar.performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    void bukaPencarian() {
        wadahCari.setVisibility(View.VISIBLE);
        kolomCari.requestFocus();
        kolomCari.post(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(kolomCari, InputMethodManager.SHOW_IMPLICIT);
            kolomCari.performAccessibilityAction(
                    AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        });
    }

    void tutupPencarian() {
        kolomCari.setText("");
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(kolomCari.getWindowToken(), 0);
        wadahCari.setVisibility(View.GONE);
        fokusKeDaftar();
    }

    // ===== Tandai =====

    List<File> berkasDitandai() {
        List<File> hasil = new ArrayList<>();
        for (String p : ditandai) {
            File f = new File(p);
            if (f.exists()) hasil.add(f);
        }
        hasil.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return hasil;
    }

    void tandaiSemua() {
        List<String> dapat = new ArrayList<>();
        if (kategoriMode()) {
            for (File f : butirKini) if (!f.isDirectory()) dapat.add(f.getAbsolutePath());
        } else {
            for (File f : berkasTerurutKini) dapat.add(f.getAbsolutePath());
        }
        boolean semua = !dapat.isEmpty() && ditandai.size() == dapat.size();
        modeTandai = true;
        ditandai.clear();
        if (!semua) ditandai.addAll(dapat);
        gambarDaftar();
        perbaruiUiPilihan();
    }

    void mulaiTandai(File f) {
        if (kategoriMode() && f.isDirectory()) return;
        modeTandai = true;
        ditandai.add(f.getAbsolutePath());
        gambarDaftar();
        perbaruiUiPilihan();
    }

    void alihTanda(File f) {
        if (kategoriMode() && f.isDirectory()) return;
        if (!ditandai.remove(f.getAbsolutePath())) ditandai.add(f.getAbsolutePath());
        modeTandai = !ditandai.isEmpty();
        gambarDaftar();
        perbaruiUiPilihan();
    }

    void tutupModeTandai() {
        modeTandai = false;
        ditandai.clear();
        perbaruiUiPilihan();
    }

    void perbaruiUiPilihan() {
        if (bilahPilihan == null) return;
        bilahPilihan.setVisibility(modeTandai ? View.VISIBLE : View.GONE);
        btnTandaiSemua.setVisibility(modeTandai ? View.VISIBLE : View.GONE);
        teksJumlahTandai.setVisibility(modeTandai ? View.VISIBLE : View.GONE);
        teksJumlahTandai.setText("(" + ditandai.size() + ")");
        teksJumlahTandai.setContentDescription(ditandai.size() + " ditandai");
        btnCari.setVisibility(modeTandai ? View.GONE : View.VISIBLE);
        btnUrutkan.setVisibility(modeTandai ? View.GONE : View.VISIBLE);
        btnSegarkan.setVisibility(modeTandai ? View.GONE : View.VISIBLE);
        if (!kategoriMode())
            btnBuatFolder.setVisibility(modeTandai ? View.GONE : View.VISIBLE);
        if (modeTandai) wadahCari.setVisibility(View.GONE);
        if (teksPenyimpanan != null)
            teksPenyimpanan.setVisibility(modeTandai ? View.GONE : View.VISIBLE);
    }

    // ===== Label + daftar =====

    String tanggalButir(File f) {
        String pola = Ui.prefs(this).getBoolean("rincian_jam", false)
                ? "dd MMM yyyy HH:mm" : "dd MMM yyyy";
        return new SimpleDateFormat(pola, Locale.getDefault())
                .format(new Date(f.lastModified()));
    }

    String labelButir(File f) {
        StringBuilder sb = new StringBuilder();
        if (f.isDirectory()) {
            sb.append("Folder ").append(f.getName());
            Integer n = jumlahAnak.get(f.getAbsolutePath());
            if (n != null) sb.append(", ").append(n).append(" item");
        } else {
            sb.append("File ").append(f.getName()).append(", ")
                    .append(MesinPenyimpanan.formatUkuran1024(f.length()));
            String format = ekstensi(f).toUpperCase(Locale.getDefault());
            if (!format.isEmpty()) sb.append(", format ").append(format);
            sb.append(", ").append(tanggalButir(f));
        }
        if (ditandai.contains(f.getAbsolutePath())) sb.append(", ditandai");
        return sb.toString();
    }

    String metaButir(File f) {
        String format = ekstensi(f).toUpperCase(Locale.getDefault());
        String ukuran = MesinPenyimpanan.formatUkuran1024(f.length());
        return format.isEmpty() ? ukuran + " • " + tanggalButir(f)
                : ukuran + " • " + format + " • " + tanggalButir(f);
    }

    void gambarDaftar() {
        wadahDaftar.removeAllViews();
        List<File> daftar = kategoriMode() ? butirTersaringKategori : berkasTerurutKini;
        int sampai = MesinDaftar.sudahTampil(daftar.size(), halamanTampil);
        for (int i = 0; i < sampai; i++) {
            File f = daftar.get(i);
            LinearLayout baris = new LinearLayout(this);
            baris.setOrientation(LinearLayout.HORIZONTAL);
            baris.setGravity(Gravity.CENTER_VERTICAL);
            if (!kategoriMode()) {
                CheckBox centang = new CheckBox(this);
                centang.setContentDescription("Tandai " + f.getName());
                centang.setChecked(ditandai.contains(f.getAbsolutePath()));
                WarnaAksen.terapkan(this, centang);
                centang.setOnClickListener(v -> alihTanda(f));
                baris.addView(centang);
            }
            Button butir = new Button(this);
            if (f.isDirectory()) {
                Integer n = jumlahAnak.get(f.getAbsolutePath());
                butir.setText(n != null ? f.getName() + " (" + n + ")" : f.getName());
            } else {
                butir.setText(f.getName() + "\n" + metaButir(f));
            }
            butir.setContentDescription(labelButir(f));
            WarnaAksen.terapkan(this, butir);
            butir.setOnClickListener(v -> {
                if (modeTandai) alihTanda(f);
                else bukaButir(f);
            });
            butir.setOnLongClickListener(v -> { mulaiTandai(f); return true; });
            baris.addView(butir, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (!kategoriMode()) {
                Button opsi = new Button(this);
                opsi.setText("Opsi lainnya");
                opsi.setContentDescription("Opsi lainnya");
                WarnaAksen.terapkan(this, opsi);
                opsi.setOnClickListener(v -> menuBerkas(f));
                baris.addView(opsi);
            }
            wadahDaftar.addView(baris);
        }
        if (MesinDaftar.masihAda(daftar.size(), halamanTampil)) {
            int sisa = daftar.size() - sampai;
            Ui.tombol(this, wadahDaftar, "Muat berikutnya, masih " + sisa + " berkas",
                    v -> { halamanTampil++; gambarDaftar(); });
        }
        perbaruiBilahTempel();
        perbaruiMini();
    }
}
