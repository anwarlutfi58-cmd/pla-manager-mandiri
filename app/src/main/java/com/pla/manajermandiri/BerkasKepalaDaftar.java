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
abstract class BerkasKepalaDaftar extends BerkasInstalApk {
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
        // Pintasan folder dalam pun nama layarnya penyimpanan.
        if (akar.equals(unduhan)
                || akar.startsWith(unduhan + File.separator)) return "Unduhan";
        if (sd != null && (akar.equals(sd.getAbsolutePath())
                || akar.startsWith(sd.getAbsolutePath() + File.separator)))
            return "Kartu SD";
        if (akar.equals(internal)
                || akar.startsWith(internal + File.separator))
            return "Memori Internal";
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
        // Jejak folder lama: teks 13sp, padding 8dp/6dp.
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setMinHeight(Ui.dp(this, 40));
        b.setMinimumHeight(Ui.dp(this, 40));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Ui.dp(this, 8), Ui.dp(this, 6),
                Ui.dp(this, 8), Ui.dp(this, 6));
        b.setOnClickListener(klik);
        jejak.addView(b);
        return b;
    }

    void pisahJejak(LinearLayout jejak, String teks) {
        TextView t = new TextView(this);
        t.setText(teks);
        t.setTextSize(13);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        jejak.addView(t);
    }

    /** Nama layar di kanan Kembali, konsisten semua layar berkas:
     * kategori (Gambar/Audio/Video/Dokumen), Memori Internal,
     * Kartu SD, Unduhan. Ketuk nama = kembali ke akar layar itu. */
    void tambahNamaLayar(LinearLayout baris, String namaLayar,
                         View.OnClickListener klik) {
        setTitle(namaLayar);
        TextView teksLayar = new TextView(this);
        teksLayar.setText(namaLayar);
        teksLayar.setTextSize(16);
        teksLayar.setTypeface(teksLayar.getTypeface(),
                android.graphics.Typeface.BOLD);
        teksLayar.setContentDescription(namaLayar);
        teksLayar.setPadding(Ui.dp(this, 8), 0, 0, 0);
        teksLayar.setFocusable(true);
        teksLayar.setOnClickListener(klik);
        baris.addView(teksLayar);
    }

    /** Jejak sesudah Opsi Lainnya, sama semua layar: Beranda
     * (ke Beranda aplikasi), lalu folder yang dilewati, folder
     * saat ini tebal terakhir. Nama layar tidak diulang. */
    void gambarJejakBeranda() {
        gulirJejak.setVisibility(View.VISIBLE);
        jejakBaris.removeAllViews();
        tombolJejak(jejakBaris, "Beranda", "Ke Beranda", v -> finish());
    }

    void tambahJejakKini(String label) {
        pisahJejak(jejakBaris, "›");
        TextView kini = new TextView(this);
        kini.setText(label);
        kini.setTextSize(13);
        kini.setPadding(Ui.dp(this, 8), Ui.dp(this, 6),
                Ui.dp(this, 8), Ui.dp(this, 6));
        kini.setTypeface(kini.getTypeface(), android.graphics.Typeface.BOLD);
        kini.setContentDescription(label + ", folder saat ini");
        kini.setFocusable(true);
        jejakBaris.addView(kini);
    }

    void gambarKepala() {
        wadahKepala.removeAllViews();
        if (wadahSisa != null) wadahSisa.removeAllViews();
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        Button kembali = new Button(this);
        kembali.setText("Kembali");
        kembali.setContentDescription("Kembali");
        WarnaAksen.terapkan(this, kembali);
        // Tombol kembali lama ikon 40dp; teksnya tetap, ukuran sama.
        kembali.setTextSize(12);
        kembali.setAllCaps(false);
        kembali.setMinHeight(Ui.dp(this, 40));
        kembali.setMinimumHeight(Ui.dp(this, 40));
        kembali.setMinWidth(0);
        kembali.setMinimumWidth(0);
        kembali.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        kembali.setOnClickListener(v -> tanganiKembali());
        baris.addView(kembali);
        wadahKepala.addView(baris);

        // Urutan header sama persis semua kategori dan penjelajah:
        // Kembali, nama layar, Cari, Urutkan, Opsi Lainnya,
        // Beranda (jejak) + folder dilewati. Baris Cari/Urutkan/
        // Opsi Lainnya/jejak dibangun di BerkasDasar.bangunAtas.
        if (kategoriMode()) {
            tambahNamaLayar(baris, namaKategori(),
                    v -> muatAkarKategori());
            gambarJejakBeranda();
            if (folderKategori != null)
                tambahJejakKini(folderKategori.getName());
            teksPenyimpanan = null;
            perbaruiUiPilihan();
            return;
        }

        List<File> rantai = rantaiJejak();
        String namaLayar = namaAkarPenjelajah();
        tambahNamaLayar(baris, namaLayar, v -> lompatKeTingkat(rantai, 0));
        gambarJejakBeranda();
        for (int i = 1; i < rantai.size(); i++) {
            String label = rantai.get(i).getName();
            if (i == rantai.size() - 1) {
                tambahJejakKini(label);
            } else {
                pisahJejak(jejakBaris, "›");
                final int indeks = i;
                tombolJejak(jejakBaris, label, "Ke " + label,
                        v -> lompatKeTingkat(rantai, indeks));
            }
        }
        // Sisa pemakaian sebelum folder teratas (mis. Download):
        // wadahSisa di antara baris atas dan daftar, jadi urutan
        // TalkBack ... jejak, sisa pemakaian, folder pertama.
        teksPenyimpanan = new TextView(this);
        teksPenyimpanan.setTextSize(11);
        teksPenyimpanan.setFocusable(true);
        wadahSisa.addView(teksPenyimpanan);
        String sisaLabel = "Sisa pemakaian " + namaLayar + ": belum terbaca";
        try {
            StatFs stat = new StatFs(folderKini.getAbsolutePath());
            long total = stat.getBlockSizeLong() * stat.getBlockCountLong();
            long sisa = stat.getBlockSizeLong()
                    * stat.getAvailableBlocksLong();
            if (total > 0) {
                int persenSisa = (int) Math.round(sisa * 100.0 / total);
                sisaLabel = "Sisa pemakaian " + namaLayar + ": "
                        + persenSisa + "%, sisa "
                        + MesinPenyimpanan.formatUkuran1024(sisa)
                        + " dari "
                        + MesinPenyimpanan.formatUkuran1024(total);
            }
        } catch (Exception ignored) {}
        teksPenyimpanan.setText(sisaLabel);
        teksPenyimpanan.setContentDescription(sisaLabel);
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
        // Tanpa exists() per berkas; yang hilang ditangani latar.
        List<File> hasil = new ArrayList<>();
        for (String p : ditandai) hasil.add(new File(p));
        hasil.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return hasil;
    }

    /** Perbarui satu baris tanda saja. */
    void perbaruiBarisTanda(String jalur) {
        BarisTanda b = barisTanda.get(jalur);
        if (b == null) return;
        boolean on = ditandai.contains(jalur);
        if (b.centang != null && b.centang.isChecked() != on)
            b.centang.setChecked(on);
        if (b.teksBaris != null && b.labelDasar != null)
            b.teksBaris.setContentDescription(
                    b.labelDasar + (on ? ", ditandai" : ""));
    }

    /** Cabut baris terhapus seketika, tanpa gambar ulang. */
    void cabutBarisDariDaftar(List<File> berkas) {
        Set<String> jalur = new HashSet<>();
        for (File f : berkas) jalur.add(f.getAbsolutePath());
        semuaBerkas.removeIf(f -> jalur.contains(f.getAbsolutePath()));
        berkasTerurutKini.removeIf(f -> jalur.contains(f.getAbsolutePath()));
        semuaMedia.removeIf(f -> jalur.contains(f.getAbsolutePath()));
        butirKini.removeIf(f -> jalur.contains(f.getAbsolutePath()));
        butirTersaringKategori.removeIf(
                f -> jalur.contains(f.getAbsolutePath()));
        for (String p : jalur) {
            BarisTanda b = barisTanda.remove(p);
            if (b != null && b.baris != null && wadahDaftar != null)
                wadahDaftar.removeView(b.baris);
        }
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
        // Selaraskan centang/label tampil saja.
        for (String jalur : new ArrayList<>(barisTanda.keySet()))
            perbaruiBarisTanda(jalur);
        perbaruiUiPilihan();
    }

    void mulaiTandai(File f) {
        if (kategoriMode() && f.isDirectory()) return;
        modeTandai = true;
        ditandai.add(f.getAbsolutePath());
        perbaruiBarisTanda(f.getAbsolutePath());
        perbaruiUiPilihan();
    }

    void alihTanda(File f) {
        if (kategoriMode() && f.isDirectory()) return;
        // Seketika: satu tanda = satu baris + bilah jumlah saja.
        MesinDaftar.alihTanda(ditandai, f.getAbsolutePath());
        modeTandai = !ditandai.isEmpty();
        perbaruiBarisTanda(f.getAbsolutePath());
        perbaruiUiPilihan();
    }

    void tutupModeTandai() {
        modeTandai = false;
        if (!ditandai.isEmpty()) {
            List<String> lama = new ArrayList<>(ditandai);
            ditandai.clear();
            for (String jalur : lama) perbaruiBarisTanda(jalur);
        }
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
        // Opsi Lainnya atas sembunyi saat menandai: yang tampil
        // hanya Opsi lainnya bilah tandai bawah, tidak dobel.
        btnOpsiLainnya.setVisibility(modeTandai ? View.GONE : View.VISIBLE);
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
        barisTanda.clear();
        List<File> daftar = kategoriMode() ? butirTersaringKategori : berkasTerurutKini;
        int sampai = MesinDaftar.sudahTampil(daftar.size(), halamanTampil);
        for (int i = 0; i < sampai; i++) {
            File f = daftar.get(i);
            // Baris: nama 15sp maks 2 baris, detail 12sp, centang
            // di kanan; tanpa Opsi per baris; label sekali baca.
            LinearLayout baris = new LinearLayout(this);
            baris.setOrientation(LinearLayout.HORIZONTAL);
            baris.setGravity(Gravity.CENTER_VERTICAL);
            int padBaris = Ui.dp(this, 8);
            baris.setPadding(padBaris, padBaris, padBaris, padBaris);
            BarisTanda bt = new BarisTanda();
            bt.baris = baris;
            LinearLayout teksBaris = new LinearLayout(this);
            teksBaris.setOrientation(LinearLayout.VERTICAL);
            bt.teksBaris = teksBaris;
            bt.labelDasar = labelButir(f);
            teksBaris.setContentDescription(bt.labelDasar
                    + (ditandai.contains(f.getAbsolutePath())
                            ? ", ditandai" : ""));
            teksBaris.setFocusable(true);
            teksBaris.setOnClickListener(v -> {
                if (modeTandai) alihTanda(f);
                else bukaButir(f);
            });
            teksBaris.setOnLongClickListener(v -> { mulaiTandai(f); return true; });
            LinearLayout barisNama = new LinearLayout(this);
            barisNama.setOrientation(LinearLayout.HORIZONTAL);
            barisNama.setGravity(Gravity.CENTER_VERTICAL);
            TextView nama = new TextView(this);
            nama.setText(f.getName());
            nama.setTextSize(15);
            nama.setTypeface(nama.getTypeface(), android.graphics.Typeface.BOLD);
            nama.setMaxLines(2);
            nama.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            nama.setImportantForAccessibility(
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            barisNama.addView(nama, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (f.isDirectory()) {
                Integer n = jumlahAnak.get(f.getAbsolutePath());
                if (n != null) {
                    TextView jumlah = new TextView(this);
                    jumlah.setText("(" + n + ")");
                    jumlah.setTextSize(13);
                    jumlah.setPadding(Ui.dp(this, 8), 0, 0, 0);
                    jumlah.setImportantForAccessibility(
                            View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    barisNama.addView(jumlah);
                }
            }
            teksBaris.addView(barisNama);
            if (!f.isDirectory()) {
                TextView meta = new TextView(this);
                meta.setText(metaButir(f));
                meta.setTextSize(12);
                meta.setImportantForAccessibility(
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                teksBaris.addView(meta);
            }
            baris.addView(teksBaris, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // Centang kanan sesudah nama; folder kategori tanpa.
            if (!(kategoriMode() && f.isDirectory())) {
                CheckBox centang = new CheckBox(this);
                centang.setContentDescription("Tandai " + f.getName());
                centang.setChecked(ditandai.contains(f.getAbsolutePath()));
                WarnaAksen.terapkan(this, centang);
                centang.setOnClickListener(v -> alihTanda(f));
                baris.addView(centang);
                bt.centang = centang;
            }
            wadahDaftar.addView(baris);
            barisTanda.put(f.getAbsolutePath(), bt);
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
