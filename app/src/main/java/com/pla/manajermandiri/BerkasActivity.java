package com.pla.manajermandiri;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.*;
import com.pla.manajermandiri.mesin.*;
import java.io.*;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/**
 * Penjelajah + kategori persis pla-Manager lama (FileManagerActivity,
 * MediaManagerActivity, FileAdapter, FileMenuHelper,
 * FileActionsHelper, FileTransferManager). Penjelajah: centang
 * "Tandai <nama>" + "Opsi lainnya", jejak Beranda › akar › folder
 * (akar Download = "Unduhan"), bilah bawah menempel
 * Salin/Pindahkan/Ganti Nama/Hapus/Lainnya, bilah tempel menempel.
 * Kategori: tanpa centang/titik-tiga, tandai tekan tahan, folder
 * asal "(N)", kepala Kembali+judul+jejak Beranda › folder, bilah
 * Salin/Pindah/Ganti Nama/Hapus/Lainnya, hapus selalu permanen.
 * Urutan satu preferensi sort_mode 0-5; folder asal kategori
 * tanggal = berkas terbaru di dalamnya, ukuran = total isi.
 */
public class BerkasActivity extends Activity {
    LinearLayout wadahKepala, wadahAtas, wadahDaftar, wadahBawah;
    LinearLayout bilahMini, bilahPilihan, bilahTempel, wadahCari;
    ScrollView gulirDaftar;
    Button btnTandaiSemua, btnCari, btnUrutkan, btnSegarkan, btnBuatFolder;
    Button btnTempel, miniPutar;
    TextView teksJumlahTandai, teksPenyimpanan, miniJudul;
    EditText kolomCari;

    File folderKini, folderAkar, folderKategori;
    final ArrayDeque<File> tumpukanNav = new ArrayDeque<>();
    List<File> semuaBerkas = new ArrayList<>(), berkasTerurutKini = new ArrayList<>();
    Set<String> namaAnakTerakhir = new HashSet<>();
    String kategori, cariKategori = "";
    List<File> semuaMedia = new ArrayList<>(), butirKini = new ArrayList<>();
    List<File> butirTersaringKategori = new ArrayList<>();
    final Map<String, Long> folderTerbaru = new HashMap<>(), folderUkuran = new HashMap<>();
    final Map<String, Integer> jumlahAnak = new HashMap<>();
    final Set<String> ditandai = new HashSet<>();
    boolean modeTandai = false, resumePertama = true, sembunyiTitikTerakhir;
    Set<String> tersembunyiTerakhir = new HashSet<>();
    int halamanTampil = 1;
    final ExecutorService latar = Executors.newSingleThreadExecutor();
    volatile int generasi = 0;

    static final List<String> papanSalin = new ArrayList<>();
    static boolean papanPindah = false;
    static String cacheJalur = null;
    static List<File> cacheButir = new ArrayList<>();
    static Map<String, Integer> cacheHitungan = new HashMap<>();
    static final Map<String, List<File>> cacheMedia = new HashMap<>();

    static final Set<String> EXT_AUDIO = new HashSet<>(Arrays.asList(
            "mp3", "wav", "aac", "m4a", "ogg", "flac", "opus"));
    static final Set<String> EXT_GAMBAR = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "webp", "bmp"));
    static final Set<String> EXT_VIDEO = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "avi", "mov", "webm"));
    static final Set<String> EXT_KODE = new HashSet<>(Arrays.asList(
            "kt", "java", "py", "js", "html", "css", "json", "md", "xml",
            "gradle", "kts", "txt", "properties", "yml", "yaml", "cpp", "c", "h"));

    boolean kategoriMode() { return kategori != null; }
    int modeUrut() { return Ui.prefs(this).getInt("sort_mode", 0); }
    boolean sembunyiTitik() { return Ui.prefs(this).getBoolean("sembunyi_titik", true); }
    Set<String> tersembunyi() {
        return Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>());
    }
    static String ekstensi(File f) { return MesinDaftar.ekstensiNama(f.getName()); }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        kategori = getIntent().getStringExtra("kategori");
        sembunyiTitikTerakhir = sembunyiTitik();
        tersembunyiTerakhir = new HashSet<>(tersembunyi());
        bangunLayar();
        if (kategoriMode()) {
            muatAkarKategori();
        } else {
            String pathAwal = getIntent().getStringExtra("initial_path");
            if (pathAwal == null) pathAwal = getIntent().getStringExtra("path");
            if (pathAwal == null) {
                String terakhir = Ui.prefs(this).getString("last_path", "");
                pathAwal = terakhir != null && !terakhir.isEmpty()
                        && new File(terakhir).isDirectory() ? terakhir
                        : Environment.getExternalStorageDirectory().getAbsolutePath();
            }
            folderKini = new File(pathAwal);
            folderAkar = folderKini;
            String kueri = getIntent().getStringExtra("search_query");
            if (kueri != null && !kueri.isEmpty()) {
                wadahCari.setVisibility(View.VISIBLE);
                kolomCari.setText(kueri);
            }
            boolean diberikan = Build.VERSION.SDK_INT >= 30
                    ? Environment.isExternalStorageManager()
                    : checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                            == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (!diberikan) Ui.toastPanjang(this,
                    "Izin penyimpanan belum diberikan. Aktifkan lewat Pengaturan "
                    + "sistem > Aplikasi > PLA Manajer > Izin, atau buka ulang "
                    + "aplikasi dan pilih Izinkan.");
            muatFolder(folderKini);
        }
        perbaruiBilahTempel();
        perbaruiMini();
    }

    protected void onDestroy() {
        generasi++;
        latar.shutdownNow();
        super.onDestroy();
    }

    protected void onResume() {
        super.onResume();
        perbaruiBilahTempel();
        perbaruiMini();
        boolean titik = sembunyiTitik();
        Set<String> sembunyi = tersembunyi();
        if (titik != sembunyiTitikTerakhir || !sembunyi.equals(tersembunyiTerakhir)) {
            boolean jalurBerubah = !sembunyi.equals(tersembunyiTerakhir);
            sembunyiTitikTerakhir = titik;
            tersembunyiTerakhir = new HashSet<>(sembunyi);
            resumePertama = false;
            if (kategoriMode()) {
                if (jalurBerubah && folderKategori != null) {
                    File dir = folderKategori;
                    final int gen = ++generasi;
                    latar.execute(() -> {
                        List<File> segar = kueriSemuaMedia();
                        if (gen != generasi || isFinishing()) return;
                        runOnUiThread(() -> { semuaMedia = segar; muatFolderKategori(dir); });
                    });
                } else segarkanKategori();
            } else {
                cacheJalur = null;
                muatFolder(folderKini);
            }
            return;
        }
        if (resumePertama) { resumePertama = false; return; }
        if (kategoriMode()) {
            final int gen = ++generasi;
            latar.execute(() -> {
                List<File> segar = kueriSemuaMedia();
                Set<String> lama = new HashSet<>(), baru = new HashSet<>();
                for (File f : semuaMedia) lama.add(f.getAbsolutePath());
                for (File f : segar) baru.add(f.getAbsolutePath());
                if (gen != generasi || isFinishing() || lama.equals(baru)) return;
                runOnUiThread(() -> {
                    cacheMedia.put(kunciCacheMedia(), segar);
                    semuaMedia = segar;
                    if (folderKategori != null) muatFolderKategori(folderKategori);
                    else bangunAkarKategori();
                });
            });
        } else if (folderKini != null) {
            File dir = folderKini;
            latar.execute(() -> {
                Set<String> nama = new HashSet<>();
                try {
                    File[] anak = dir.listFiles();
                    if (anak != null) for (File f : anak) nama.add(f.getName());
                } catch (Exception ignored) {}
                if (isFinishing() || !nama.equals(namaAnakTerakhir))
                    runOnUiThread(() -> { if (!isFinishing()) muatFolder(dir); });
            });
        }
    }

    // ===== Kerangka layar =====

    void bangunLayar() {
        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        wadahKepala = wadahVertikal(8, 4);
        kolom.addView(wadahKepala);
        wadahAtas = wadahVertikal(0, 0);
        kolom.addView(wadahAtas);
        bangunAtas();
        wadahDaftar = wadahVertikal(16, 8);
        gulirDaftar = new ScrollView(this);
        gulirDaftar.addView(wadahDaftar);
        kolom.addView(gulirDaftar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        wadahBawah = wadahVertikal(0, 0);
        kolom.addView(wadahBawah);
        bangunMini();
        bangunBilahPilihan();
        FrameLayout akar = new FrameLayout(this);
        akar.addView(kolom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bangunBilahTempel(akar);
        setContentView(akar);
    }

    LinearLayout wadahVertikal(int padSamping, int padAtasBawah) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(padSamping, padAtasBawah, padSamping, padAtasBawah);
        return l;
    }

    Button tombolBaris(LinearLayout baris, String label, View.OnClickListener klik) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(this, b);
        b.setOnClickListener(klik);
        baris.addView(b, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return b;
    }

    void bangunAtas() {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        btnTandaiSemua = tombolBaris(baris, "Tandai Semua", v -> tandaiSemua());
        btnTandaiSemua.setVisibility(View.GONE);
        teksJumlahTandai = new TextView(this);
        teksJumlahTandai.setText("(0)");
        teksJumlahTandai.setContentDescription("0 ditandai");
        teksJumlahTandai.setPadding(8, 0, 8, 0);
        teksJumlahTandai.setVisibility(View.GONE);
        baris.addView(teksJumlahTandai);
        btnCari = tombolBaris(baris, "Cari", v -> {
            if (wadahCari.getVisibility() == View.VISIBLE) tutupPencarian();
            else bukaPencarian();
        });
        btnUrutkan = tombolBaris(baris, "Urutkan", v -> dialogUrutkan());
        btnSegarkan = tombolBaris(baris, "Segarkan", v -> segarkanDariTombol());
        btnBuatFolder = tombolBaris(baris, "Buat Folder", v -> dialogBuatBaru());
        if (kategoriMode()) btnBuatFolder.setVisibility(View.GONE);
        wadahAtas.addView(baris);

        wadahCari = new LinearLayout(this);
        wadahCari.setOrientation(LinearLayout.HORIZONTAL);
        wadahCari.setGravity(Gravity.CENTER_VERTICAL);
        wadahCari.setVisibility(View.GONE);
        kolomCari = new EditText(this);
        kolomCari.setHint(kategoriMode() ? "Cari..." : "Cari berkas...");
        kolomCari.setContentDescription("Kolom pencarian");
        kolomCari.setSingleLine(true);
        kolomCari.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (kategoriMode()) {
                    cariKategori = s.toString();
                    terapkanSaringKategori();
                } else segarkanDaftarPenjelajah();
            }
            public void afterTextChanged(Editable s) {}
        });
        wadahCari.addView(kolomCari, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button tutupCari = new Button(this);
        tutupCari.setText("Tutup Pencarian");
        tutupCari.setContentDescription("Tutup Pencarian");
        WarnaAksen.terapkan(this, tutupCari);
        tutupCari.setOnClickListener(v -> tutupPencarian());
        wadahCari.addView(tutupCari);
        wadahAtas.addView(wadahCari);
    }

    void bangunMini() {
        bilahMini = wadahVertikal(16, 8);
        bilahMini.setVisibility(View.GONE);
        miniJudul = new TextView(this);
        miniJudul.setTextSize(16);
        miniJudul.setOnClickListener(v -> bukaPemutarPenuhDariMini());
        bilahMini.addView(miniJudul);
        miniPutar = Ui.tombol(this, bilahMini, "Putar atau Jeda", v -> {
            PemutarService.perintah(this, "putar_jeda");
            miniPutar.postDelayed(this::perbaruiMini, 300);
        });
        Ui.tombol(this, bilahMini, "Tutup Pemutar", v -> {
            PemutarService.perintah(this, "tutup");
            bilahMini.setVisibility(View.GONE);
        });
        wadahBawah.addView(bilahMini);
    }

    void bangunBilahPilihan() {
        bilahPilihan = new LinearLayout(this);
        bilahPilihan.setOrientation(LinearLayout.HORIZONTAL);
        bilahPilihan.setVisibility(View.GONE);
        tombolBaris(bilahPilihan, "Salin", v -> {
            List<File> f = berkasDitandai();
            if (f.isEmpty()) return;
            if (kategoriMode()) salinPindahKategori(f, false);
            else { dialogSalinPindahPenjelajah(f, false); tutupModeTandai(); }
        });
        tombolBaris(bilahPilihan, kategoriMode() ? "Pindah" : "Pindahkan", v -> {
            List<File> f = berkasDitandai();
            if (f.isEmpty()) return;
            if (kategoriMode()) salinPindahKategori(f, true);
            else { dialogSalinPindahPenjelajah(f, true); tutupModeTandai(); }
        });
        tombolBaris(bilahPilihan, "Ganti Nama", v -> {
            List<File> f = berkasDitandai();
            if (f.isEmpty()) return;
            if (kategoriMode()) dialogGantiNamaKategori(f.get(0));
            else { dialogGantiNamaPenjelajah(f.get(0)); tutupModeTandai(); }
        });
        tombolBaris(bilahPilihan, "Hapus", v -> {
            List<File> f = berkasDitandai();
            if (f.isEmpty()) return;
            if (kategoriMode()) konfirmasiHapusKategori(f);
            else dialogHapusPenjelajah(f);
        });
        tombolBaris(bilahPilihan, "Lainnya", v -> {
            List<File> f = berkasDitandai();
            if (f.size() == 1) menuBerkas(f.get(0));
            else if (f.size() > 1) menuBanyak(f);
        });
        wadahBawah.addView(bilahPilihan);
    }

    void bangunBilahTempel(FrameLayout akar) {
        bilahTempel = new LinearLayout(this);
        bilahTempel.setOrientation(LinearLayout.HORIZONTAL);
        bilahTempel.setPadding(16, 8, 16, 8);
        bilahTempel.setVisibility(View.GONE);
        btnTempel = new Button(this);
        btnTempel.setText("Tempel");
        WarnaAksen.terapkan(this, btnTempel);
        btnTempel.setOnClickListener(v -> tempelDiSini());
        bilahTempel.addView(btnTempel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button batal = new Button(this);
        batal.setText("Batalkan");
        batal.setContentDescription("Batalkan salinan yang menunggu");
        WarnaAksen.terapkan(this, batal);
        batal.setOnClickListener(v -> {
            papanSalin.clear();
            papanPindah = false;
            perbaruiBilahTempel();
            Ui.toast(this, "Salinan dibatalkan");
        });
        bilahTempel.addView(batal, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        akar.addView(bilahTempel, lp);
    }

    void perbaruiBilahTempel() {
        if (bilahTempel == null) return;
        boolean tampil = !papanSalin.isEmpty()
                && (!kategoriMode() || folderKategori != null);
        bilahTempel.setVisibility(tampil ? View.VISIBLE : View.GONE);
        if (tampil) {
            String label = "Tempel (" + papanSalin.size() + " berkas)";
            btnTempel.setText(label);
            btnTempel.setContentDescription(label + " di folder ini");
        }
    }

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

    void tanganiKembali() {
        if (kategoriMode()) {
            if (modeTandai) { tutupModeTandai(); gambarDaftar(); return; }
            if (folderKategori != null) muatAkarKategori();
            else finish();
            return;
        }
        File induk = tumpukanNav.isEmpty() ? null : tumpukanNav.removeLast();
        if (induk == null && folderKini.getParentFile() != null
                && diDalamAkar(folderKini.getParentFile()))
            induk = folderKini.getParentFile();
        if (induk == null) { finish(); return; }
        if (wadahCari.getVisibility() == View.VISIBLE) tutupPencarian();
        tutupModeTandai();
        muatFolder(induk);
        fokusKeDaftar();
    }

    public void onBackPressed() { tanganiKembali(); }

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

    // ===== Muat penjelajah =====

    void muatFolder(File dir) {
        if (!dir.exists()) dir.mkdirs();
        folderKini = dir;
        Ui.prefs(this).edit().putString("last_path", dir.getAbsolutePath()).apply();
        tutupModeTandai();
        halamanTampil = 1;
        gambarKepala();
        if (dir.getAbsolutePath().equals(cacheJalur) && !cacheButir.isEmpty()) {
            semuaBerkas = cacheButir;
            namaAnakTerakhir = new HashSet<>();
            for (File f : cacheButir) namaAnakTerakhir.add(f.getName());
            jumlahAnak.clear();
            jumlahAnak.putAll(cacheHitungan);
            segarkanDaftarPenjelajah();
        }
        final int gen = ++generasi;
        latar.execute(() -> {
            List<File> berkas = daftarIsiFolder(dir);
            if (gen != generasi || isFinishing() || !dir.equals(folderKini)) return;
            runOnUiThread(() -> {
                semuaBerkas = berkas;
                namaAnakTerakhir = new HashSet<>();
                for (File f : berkas) namaAnakTerakhir.add(f.getName());
                segarkanDaftarPenjelajah();
            });
            Map<String, Integer> hitungan = hitungIsiSubfolder(berkas);
            if (gen != generasi || isFinishing() || !dir.equals(folderKini)) return;
            runOnUiThread(() -> {
                jumlahAnak.clear();
                jumlahAnak.putAll(hitungan);
                cacheJalur = dir.getAbsolutePath();
                cacheButir = berkas;
                cacheHitungan = hitungan;
                segarkanDaftarPenjelajah();
            });
        });
    }

    List<File> daftarIsiFolder(File dir) {
        File[] anak = dir.listFiles();
        List<File> hasil = anak == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(anak));
        hasil.sort((a, b) -> {
            if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
            return a.getName().toLowerCase(Locale.US)
                    .compareTo(b.getName().toLowerCase(Locale.US));
        });
        return hasil;
    }

    Map<String, Integer> hitungIsiSubfolder(List<File> berkas) {
        boolean titik = sembunyiTitik();
        Set<String> sembunyi = tersembunyi();
        Map<String, Integer> peta = new HashMap<>();
        for (File f : berkas) if (f.isDirectory()) {
            File[] anak = f.listFiles();
            int n = 0;
            if (anak != null) for (File a : anak) {
                if (titik && jalurBertitik(a.getAbsolutePath())) continue;
                if (MesinDaftar.tersembunyiOlehPengguna(a.getAbsolutePath(), sembunyi)) continue;
                n++;
            }
            peta.put(f.getAbsolutePath(), n);
        }
        return peta;
    }

    static boolean jalurBertitik(String path) {
        for (String seg : path.replace('\\', '/').split("/"))
            if (seg.length() > 1 && seg.startsWith(".")) return true;
        return false;
    }

    void segarkanDaftarPenjelajah() {
        String q = kolomCari.getText() == null ? ""
                : kolomCari.getText().toString().toLowerCase(Locale.US);
        boolean titik = sembunyiTitik();
        Set<String> sembunyi = tersembunyi();
        List<File> terlihat = new ArrayList<>();
        for (File f : semuaBerkas) {
            if (titik && jalurBertitik(f.getAbsolutePath())) continue;
            if (MesinDaftar.tersembunyiOlehPengguna(f.getAbsolutePath(), sembunyi)) continue;
            if (!q.isEmpty() && !f.getName().toLowerCase(Locale.US).contains(q)) continue;
            terlihat.add(f);
        }
        MesinDaftar.urutkan(terlihat, modeUrut(), true);
        berkasTerurutKini = terlihat;
        halamanTampil = 1;
        gambarDaftar();
    }

    // ===== Muat kategori =====

    String kunciCacheMedia() {
        return kategori + "|" + sembunyiTitik() + "|" + tersembunyi().hashCode();
    }

    void muatAkarKategori() {
        folderKategori = null;
        tutupModeTandai();
        cariKategori = "";
        kolomCari.setText("");
        gambarKepala();
        final int gen = ++generasi;
        latar.execute(() -> {
            List<File> cache = cacheMedia.get(kunciCacheMedia());
            if (cache != null && gen == generasi && !isFinishing())
                runOnUiThread(() -> { semuaMedia = cache; bangunAkarKategori(); });
            List<File> segar = kueriSemuaMedia();
            cacheMedia.put(kunciCacheMedia(), segar);
            if (gen != generasi || isFinishing()) return;
            runOnUiThread(() -> {
                if (segar != cache) { semuaMedia = segar; bangunAkarKategori(); }
            });
        });
    }

    void bangunAkarKategori() {
        final int gen = ++generasi;
        List<File> sumber = semuaMedia;
        latar.execute(() -> {
            Map<String, File> peta = new LinkedHashMap<>();
            Map<String, Integer> hitungan = new HashMap<>();
            Map<String, Long> terbaru = new HashMap<>(), ukuran = new HashMap<>();
            boolean titik = sembunyiTitik();
            Set<String> sembunyi = tersembunyi();
            for (File f : sumber) {
                File induk = f.getParentFile();
                if (induk == null) continue;
                if (titik && jalurBertitik(f.getAbsolutePath())) continue;
                if (MesinDaftar.tersembunyiOlehPengguna(f.getAbsolutePath(), sembunyi)) continue;
                String kunci = induk.getAbsolutePath();
                if (!peta.containsKey(kunci)) peta.put(kunci, induk);
                hitungan.put(kunci, hitungan.getOrDefault(kunci, 0) + 1);
                if (f.lastModified() > terbaru.getOrDefault(kunci, 0L))
                    terbaru.put(kunci, f.lastModified());
                ukuran.put(kunci, ukuran.getOrDefault(kunci, 0L) + f.length());
            }
            List<File> folder = new ArrayList<>(peta.values());
            folder.sort((a, b) -> a.getName().toLowerCase(Locale.US)
                    .compareTo(b.getName().toLowerCase(Locale.US)));
            if (gen != generasi || isFinishing()) return;
            runOnUiThread(() -> {
                folderTerbaru.clear(); folderTerbaru.putAll(terbaru);
                folderUkuran.clear(); folderUkuran.putAll(ukuran);
                jumlahAnak.clear(); jumlahAnak.putAll(hitungan);
                butirKini = folder;
                halamanTampil = 1;
                gambarKepala();
                terapkanSaringKategori();
            });
        });
    }

    void muatFolderKategori(File dir) {
        folderKategori = dir;
        tutupModeTandai();
        cariKategori = "";
        kolomCari.setText("");
        gambarKepala();
        final int gen = ++generasi;
        latar.execute(() -> {
            boolean titik = sembunyiTitik();
            Set<String> sembunyi = tersembunyi();
            List<File> isi = new ArrayList<>();
            for (File f : semuaMedia) {
                File induk = f.getParentFile();
                if (induk == null || !induk.getAbsolutePath().equals(dir.getAbsolutePath()))
                    continue;
                if (titik && jalurBertitik(f.getAbsolutePath())) continue;
                if (MesinDaftar.tersembunyiOlehPengguna(f.getAbsolutePath(), sembunyi)) continue;
                isi.add(f);
            }
            if (gen != generasi || isFinishing()) return;
            runOnUiThread(() -> {
                butirKini = isi;
                jumlahAnak.clear();
                halamanTampil = 1;
                gambarKepala();
                terapkanSaringKategori();
            });
        });
    }

    void terapkanSaringKategori() {
        String q = cariKategori.toLowerCase(Locale.US);
        List<File> tersaring = new ArrayList<>();
        for (File f : butirKini)
            if (q.isEmpty() || f.getName().toLowerCase(Locale.US).contains(q))
                tersaring.add(f);
        if (folderKategori == null) {
            List<String> jalur = new ArrayList<>();
            Map<String, File> perJalur = new HashMap<>();
            for (File f : tersaring) {
                jalur.add(f.getAbsolutePath());
                perJalur.put(f.getAbsolutePath(), f);
            }
            MesinDaftar.urutkanFolderAsal(jalur, folderTerbaru, folderUkuran, modeUrut());
            butirTersaringKategori = new ArrayList<>();
            for (String p : jalur) butirTersaringKategori.add(perJalur.get(p));
        } else {
            MesinDaftar.urutkan(tersaring, modeUrut(), false);
            butirTersaringKategori = tersaring;
        }
        halamanTampil = 1;
        gambarDaftar();
    }

    void segarkanKategori() {
        tutupModeTandai();
        if (folderKategori != null) muatFolderKategori(folderKategori);
        else muatAkarKategori();
    }

    List<File> kueriSemuaMedia() {
        List<File> hasil = new ArrayList<>();
        try {
            Uri uri;
            Set<String> saringEkstensi = null;
            switch (kategori) {
                case "gambar": uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI; break;
                case "audio": uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; break;
                case "video": uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI; break;
                default:
                    uri = MediaStore.Files.getContentUri("external");
                    saringEkstensi = MesinDaftar.EKSTENSI_HALAMAN_DOKUMEN;
                    break;
            }
            boolean titik = sembunyiTitik();
            Set<String> sembunyi = tersembunyi();
            boolean adaRel = Build.VERSION.SDK_INT >= 29;
            List<String> proyeksi = new ArrayList<>(Arrays.asList(
                    MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.SIZE));
            if (adaRel) proyeksi.add(MediaStore.MediaColumns.RELATIVE_PATH);
            String seleksi = null;
            if (titik) {
                String nama = MediaStore.MediaColumns.DISPLAY_NAME;
                StringBuilder sb = new StringBuilder(
                        "(" + nama + " IS NULL OR " + nama + " NOT LIKE '.%')");
                if (adaRel) {
                    String rel = MediaStore.MediaColumns.RELATIVE_PATH;
                    sb.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                            .append(" NOT LIKE '.%')");
                    sb.append(" AND (").append(rel).append(" IS NULL OR ").append(rel)
                            .append(" NOT LIKE '%/.%')");
                } else {
                    String data = MediaStore.MediaColumns.DATA;
                    sb.append(" AND (").append(data).append(" IS NULL OR ").append(data)
                            .append(" NOT LIKE '%/.%')");
                }
                seleksi = sb.toString();
            }
            try (Cursor c = getContentResolver().query(uri,
                    proyeksi.toArray(new String[0]), seleksi, null, null)) {
                if (c != null) {
                    int idxData = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                    int idxNama = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
                    int idxUkuran = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
                    int idxRel = adaRel ? c.getColumnIndex(
                            MediaStore.MediaColumns.RELATIVE_PATH) : -1;
                    while (c.moveToNext()) {
                        String path = idxData >= 0 ? c.getString(idxData) : null;
                        long ukuran = idxUkuran >= 0 ? c.getLong(idxUkuran) : 0;
                        if (path == null || path.isEmpty() || ukuran <= 0) continue;
                        String nama = idxNama >= 0 ? c.getString(idxNama) : "";
                        if (saringEkstensi != null
                                && !saringEkstensi.contains(
                                        MesinDaftar.ekstensiNama(nama))) continue;
                        if (MesinPenyimpanan.jalurAplikasiDikecualikan(path)) continue;
                        String rel = idxRel >= 0 ? c.getString(idxRel) : null;
                        if (titik && MesinPenyimpanan.barisTersembunyi(nama, rel, path))
                            continue;
                        if (MesinDaftar.tersembunyiOlehPengguna(path, sembunyi)) continue;
                        hasil.add(new File(path));
                    }
                }
            }
        } catch (Exception ignored) {}
        hasil.removeIf(f -> !f.exists());
        return hasil;
    }

    // ===== Urutkan / Segarkan / Buat Baru =====

    void dialogUrutkan() {
        String[] opsi = {"Nama (A-Z)", "Nama (Z-A)", "Tanggal (Terbaru)",
                "Tanggal (Terlama)", "Ukuran (Terbesar)", "Ukuran (Terkecil)"};
        new AlertDialog.Builder(this)
                .setTitle(kategoriMode() ? "Urutkan" : "Sortir Berdasarkan")
                .setSingleChoiceItems(opsi, modeUrut(), (d, w) -> {
                    Ui.prefs(this).edit().putInt("sort_mode", w).apply();
                    if (kategoriMode()) terapkanSaringKategori();
                    else segarkanDaftarPenjelajah();
                    d.dismiss();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void segarkanDariTombol() {
        btnSegarkan.setEnabled(false);
        tutupModeTandai();
        if (kategoriMode()) {
            latar.execute(() -> {
                try {
                    int sebelum = semuaMedia.size();
                    Ui.pindaiUlangMedia(this);
                    String awalan = kategori + "|";
                    cacheMedia.keySet().removeIf(k -> k.startsWith(awalan));
                    List<File> segar = kueriSemuaMedia();
                    cacheMedia.put(kunciCacheMedia(), segar);
                    runOnUiThread(() -> {
                        semuaMedia = segar;
                        if (folderKategori != null) muatFolderKategori(folderKategori);
                        else bangunAkarKategori();
                        int ditambah = segar.size() - sebelum;
                        Ui.toast(this, ditambah > 0
                                ? "Disegarkan — " + ditambah + " berkas baru ditemukan"
                                : "Disegarkan");
                        Ui.nadaSelesai(this);
                    });
                } finally {
                    runOnUiThread(() -> btnSegarkan.setEnabled(true));
                }
            });
        } else {
            File dir = folderKini;
            latar.execute(() -> {
                try {
                    int sebelum = semuaBerkas.size();
                    Ui.pindaiUlangMedia(this);
                    cacheJalur = null;
                    cacheButir = new ArrayList<>();
                    cacheHitungan = new HashMap<>();
                    int jumlahSegar = daftarIsiFolder(dir).size();
                    runOnUiThread(() -> {
                        muatFolder(dir);
                        int ditambah = jumlahSegar - sebelum;
                        Ui.toast(this, ditambah > 0
                                ? "Disegarkan — " + ditambah + " berkas baru ditemukan"
                                : "Disegarkan");
                        Ui.nadaSelesai(this);
                    });
                } finally {
                    runOnUiThread(() -> btnSegarkan.setEnabled(true));
                }
            });
        }
    }

    void dialogBuatBaru() {
        EditText masukan = new EditText(this);
        masukan.setHint("Nama folder / file.kt");
        masukan.setTextSize(14);
        new AlertDialog.Builder(this).setTitle("Buat Baru").setView(masukan)
                .setPositiveButton("Buat", (d, w) -> {
                    String path = masukan.getText().toString().trim();
                    if (path.isEmpty()) return;
                    latar.execute(() -> {
                        buatJalurCerdas(folderKini, path);
                        runOnUiThread(() -> {
                            muatFolder(folderKini);
                            Ui.toast(this, "Dibuat: " + path);
                            Ui.nadaSelesai(this);
                        });
                    });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    static File buatJalurCerdas(File dasar, String path) {
        String bersih = path.trim();
        while (bersih.startsWith("/")) bersih = bersih.substring(1);
        while (bersih.endsWith("/")) bersih = bersih.substring(0, bersih.length() - 1);
        if (bersih.isEmpty()) return dasar;
        File tujuan = new File(dasar, bersih);
        if (tujuan.getParentFile() != null && !tujuan.getParentFile().exists())
            tujuan.getParentFile().mkdirs();
        if (!tujuan.exists()) {
            try {
                if (path.endsWith("/")) tujuan.mkdirs();
                else tujuan.createNewFile();
            } catch (Exception ignored) {}
        }
        return tujuan;
    }

    // ===== Buka butir =====

    void bukaButir(File f) {
        if (kategoriMode()) bukaKategori(f);
        else bukaPenjelajah(f);
    }

    void bukaPenjelajah(File f) {
        if (f.isDirectory()) {
            tumpukanNav.addLast(folderKini);
            tutupModeTandai();
            muatFolder(f);
            return;
        }
        String ext = ekstensi(f);
        if (ext.equals("pdf")) {
            startActivity(new Intent(this, PdfReaderActivity.class)
                    .putExtra("path", f.getAbsolutePath()));
        } else if (TeksActivity.EKSTENSI_TEKS.contains(ext) || EXT_KODE.contains(ext)) {
            startActivity(new Intent(this, TeksActivity.class)
                    .putExtra("path", f.getAbsolutePath()));
        } else if (EXT_AUDIO.contains(ext)) {
            putarLewatMini(f);
        } else {
            bukaDenganPenjelajah(f);
        }
    }

    void bukaKategori(File f) {
        if (f.isDirectory()) { muatFolderKategori(f); return; }
        String ext = ekstensi(f);
        if (EXT_AUDIO.contains(ext)) {
            putarLewatMini(f);
        } else if (EXT_GAMBAR.contains(ext)) {
            bukaEditor(EditorFotoActivity.class, f);
        } else if (ext.equals("pdf")) {
            startActivity(new Intent(this, PdfReaderActivity.class)
                    .putExtra("path", f.getAbsolutePath()));
        } else {
            bukaEksternalKategori(f);
        }
    }

    void bukaEditor(Class<?> tujuan, File f) {
        Intent i = new Intent(this, tujuan);
        i.putExtra("file_path", f.getAbsolutePath());
        i.putExtra("path", f.getAbsolutePath());
        startActivity(i);
    }

    void bukaDenganPenjelajah(File f) {
        try {
            Uri uri = Ui.uriBerkas(this, f);
            String mime = MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(ekstensi(f));
            if (mime == null) mime = "*/*";
            if (mime.equals("*/*") && ekstensi(f).equals("apk"))
                mime = "application/vnd.android.package-archive";
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Buka dengan"));
        } catch (Exception e) {
            Ui.toast(this, "Tidak ada aplikasi untuk membuka file ini");
        }
    }

    void bukaEksternalKategori(File f) {
        try {
            Uri uri = Ui.uriBerkas(this, f);
            String mime = MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(ekstensi(f));
            if (mime == null) mime = "*/*";
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Buka dengan"));
        } catch (Exception e) {
            Ui.toast(this, "Gagal buka file");
        }
    }

    // ===== Mini player =====

    List<String> daftarAudioKini() {
        List<String> hasil = new ArrayList<>();
        if (kategoriMode()) {
            List<File> urut = new ArrayList<>(butirKini);
            MesinDaftar.urutkan(urut, modeUrut(), false);
            for (File f : urut)
                if (f.isFile() && EXT_AUDIO.contains(ekstensi(f)))
                    hasil.add(f.getAbsolutePath());
        } else {
            for (File f : berkasTerurutKini)
                if (f.isFile() && EXT_AUDIO.contains(ekstensi(f)))
                    hasil.add(f.getAbsolutePath());
        }
        return hasil;
    }

    void putarLewatMini(File f) {
        List<String> antrean = MesinDaftar.rotasiAntrean(
                daftarAudioKini(), f.getAbsolutePath());
        if (antrean.isEmpty()) antrean.add(f.getAbsolutePath());
        PemutarService.putarDaftar(this, antrean, 0, 0);
        bilahMini.postDelayed(this::perbaruiMini, 500);
    }

    void perbaruiMini() {
        if (bilahMini == null) return;
        String path = PemutarService.berkasKini;
        if (path != null && (PemutarService.berbunyi || PemutarService.posisiMs() > 0)) {
            bilahMini.setVisibility(View.VISIBLE);
            miniJudul.setText(new File(path).getName());
            String label = PemutarService.berbunyi ? "Jeda" : "Putar";
            miniPutar.setText(label);
            miniPutar.setContentDescription(label);
        } else {
            bilahMini.setVisibility(View.GONE);
        }
    }

    void bukaPemutarPenuhDariMini() {
        String path = PemutarService.berkasKini;
        if (path == null) return;
        new Thread(() -> {
            PemutarService.HasilPulih pulih = null;
            try { pulih = PemutarService.pulihkanAntrean(this, path); }
            catch (Exception ignored) {}
            List<String> antrean = pulih != null ? pulih.antrean
                    : Collections.singletonList(path);
            int indeks = pulih != null ? pulih.indeks : 0;
            runOnUiThread(() -> {
                Intent i = new Intent(this, PemutarActivity.class);
                i.putStringArrayListExtra("file_paths", new ArrayList<>(antrean));
                i.putExtra("start_path", path);
                i.putExtra("start_index", indeks);
                startActivity(i);
            });
        }).start();
    }

    // ===== Menu per jenis persis FileMenuHelper lama =====

    List<String> opsiMenu(File f) {
        String ext = ekstensi(f);
        List<String> opsi = new ArrayList<>();
        if (f.isDirectory()) {
            opsi.addAll(Arrays.asList("Buka", "Ganti Nama", "Salin", "Pindah",
                    "Sembunyikan", "Hapus", "Jadikan ZIP",
                    "Buat Pintasan Layar Beranda"));
        } else if (EXT_AUDIO.contains(ext)) {
            opsi.addAll(Arrays.asList("Putar Musik", "Bagikan", "Edit Audio",
                    "Ganti Nama", "Salin", "Pindah", "Sembunyikan", "Hapus",
                    "Jadikan ZIP"));
        } else {
            opsi.addAll(Arrays.asList("Buka", "Bagikan", "Ganti Nama", "Salin",
                    "Pindah", "Sembunyikan", "Hapus"));
            if (ext.equals("zip")) {
                opsi.add("Ekstrak ZIP");
                opsi.add("Lihat Isi ZIP");
            } else if (ext.equals("rar") || ext.equals("7z")
                    || ext.equals("tar") || ext.equals("gz")) {
                opsi.add("Ekstrak Arsip");
            } else if (EXT_GAMBAR.contains(ext)) {
                opsi.add("Edit Gambar");
            } else if (EXT_VIDEO.contains(ext)) {
                opsi.add("Edit Video");
            } else if (ext.equals("apk")) {
                opsi.add("Instal APK");
            } else if (EXT_KODE.contains(ext)) {
                opsi.add("Edit Kode/Teks");
            }
            if (Ui.prefs(this).getBoolean("tampil_txt_pdf", false)
                    && TeksActivity.EKSTENSI_TEKS.contains(ext))
                opsi.add("Ubah ke PDF");
            opsi.add("Jadikan ZIP");
        }
        return opsi;
    }

    void menuBerkas(File f) {
        List<String> opsi = opsiMenu(f);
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
        papanSalin.clear();
        papanSalin.add(f.getAbsolutePath());
        papanPindah = pindah;
        perbaruiBilahTempel();
        String awalan = pindah ? "Siap pindah: " : "Disalin: ";
        Ui.toast(this, kategoriMode()
                ? awalan + f.getName()
                        + ". Buka folder tujuan di Penjelajah Berkas, lalu ketuk Tempel."
                : awalan + f.getName());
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
            Ui.nadaSelesai(this);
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
            Ui.nadaSelesai(this);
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
            if (f.isFile() && TeksActivity.EKSTENSI_TEKS.contains(ekstensi(f))) berkasTeks.add(f);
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

    // ===== Ganti nama =====

    void pindaiJalur(String... jalur) {
        try { MediaScannerConnection.scanFile(this, jalur, null, null); }
        catch (Exception ignored) {}
    }

    void dialogGantiNamaPenjelajah(File f) {
        EditText masukan = new EditText(this);
        masukan.setText(f.getName());
        new AlertDialog.Builder(this).setTitle("Ganti Nama").setView(masukan)
                .setPositiveButton("OK", (d, w) -> {
                    File tujuan = new File(f.getParentFile(),
                            masukan.getText().toString());
                    if (f.renameTo(tujuan)) {
                        pindaiJalur(f.getAbsolutePath(), tujuan.getAbsolutePath());
                        Ui.nadaSelesai(this);
                        muatFolder(folderKini);
                    } else Ui.toast(this, "Gagal rename");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void dialogGantiNamaKategori(File f) {
        EditText masukan = new EditText(this);
        masukan.setText(f.getName());
        new AlertDialog.Builder(this).setTitle("Ganti Nama").setView(masukan)
                .setPositiveButton("Simpan", (d, w) -> {
                    String namaBaru = masukan.getText().toString().trim();
                    File tujuan = new File(f.getParentFile(), namaBaru);
                    if (!namaBaru.isEmpty() && f.renameTo(tujuan)) {
                        pindaiJalur(f.getAbsolutePath(), tujuan.getAbsolutePath());
                        Ui.toast(this, "Berhasil diganti");
                        Ui.nadaSelesai(this);
                        segarkanKategori();
                    } else Ui.toast(this, "Gagal mengganti nama");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ===== Hapus =====

    void dialogHapusPenjelajah(List<File> berkas) {
        CheckBox centang = new CheckBox(this);
        centang.setText("Pindah ke Sampah?");
        centang.setChecked(true);
        centang.setPadding(50, 20, 50, 20);
        centang.setContentDescription("Pindah ke Sampah?");
        new AlertDialog.Builder(this)
                .setTitle("Hapus " + berkas.size() + " item?")
                .setView(centang)
                .setPositiveButton("Hapus", (d, w) -> {
                    if (centang.isChecked()) hapusKeSampah(berkas);
                    else hapusPermanenPenjelajah(berkas);
                    tutupModeTandai();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void hapusKeSampah(List<File> berkas) {
        notifBerkas("Menghapus", "Memindah ke Sampah...", 3000);
        latar.execute(() -> {
            File folderSampah = new File(getFilesDir(), ".trash");
            folderSampah.mkdirs();
            Set<String> catatan = new HashSet<>(Ui.prefs(this)
                    .getStringSet("sampah_jalur", new HashSet<>()));
            Set<String> waktu = new HashSet<>(Ui.prefs(this)
                    .getStringSet("sampah_waktu", new HashSet<>()));
            for (File f : berkas) {
                long kini = System.currentTimeMillis();
                File tujuan = new File(folderSampah, kini + "_" + f.getName());
                pindahBerkas(f, tujuan);
                catatan.removeIf(s -> s.startsWith(tujuan.getName() + "\t"));
                catatan.add(tujuan.getName() + "\t" + f.getAbsolutePath());
                waktu.removeIf(s -> s.startsWith(tujuan.getName() + "\t"));
                waktu.add(tujuan.getName() + "\t" + kini);
            }
            Ui.prefs(this).edit()
                    .putStringSet("sampah_jalur", catatan)
                    .putStringSet("sampah_waktu", waktu)
                    .apply();
            runOnUiThread(() -> {
                muatFolder(folderKini);
                notifBerkas("Selesai", "Dipindah ke Sampah", 3000);
                Ui.nadaSelesai(this);
            });
        });
    }

    void hapusPermanenPenjelajah(List<File> berkas) {
        notifBerkas("Menghapus", "Menghapus permanen...", 3000);
        latar.execute(() -> {
            for (File f : berkas) hapusRekursif(f);
            runOnUiThread(() -> {
                muatFolder(folderKini);
                notifBerkas("Selesai", "Dihapus permanen", 3000);
                Ui.nadaSelesai(this);
            });
        });
    }

    void konfirmasiHapusKategori(List<File> berkas) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus " + berkas.size() + " file?")
                .setMessage("File akan dihapus permanen.")
                .setPositiveButton("HAPUS", (d, w) -> latar.execute(() -> {
                    for (File f : berkas) hapusRekursif(f);
                    runOnUiThread(() -> {
                        Ui.toast(this, berkas.size() + " file dihapus");
                        Ui.nadaSelesai(this);
                        segarkanKategori();
                    });
                }))
                .setNegativeButton("Batal", null)
                .show();
    }

    static void hapusRekursif(File f) {
        if (f.isDirectory()) {
            File[] anak = f.listFiles();
            if (anak != null) for (File a : anak) hapusRekursif(a);
        }
        f.delete();
    }

    static void pindahBerkas(File dari, File ke) {
        if (ke.getParentFile() != null) ke.getParentFile().mkdirs();
        if (dari.renameTo(ke)) return;
        salinRekursif(dari, ke);
        hapusRekursif(dari);
    }

    static void salinRekursif(File dari, File ke) {
        if (dari.isDirectory()) {
            ke.mkdirs();
            File[] anak = dari.listFiles();
            if (anak != null) for (File a : anak) salinRekursif(a, new File(ke, a.getName()));
        } else {
            if (ke.getParentFile() != null) ke.getParentFile().mkdirs();
            try (InputStream masuk = new FileInputStream(dari);
                 OutputStream keluar = new FileOutputStream(ke)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = masuk.read(buf)) > 0) keluar.write(buf, 0, n);
            } catch (Exception ignored) {}
        }
    }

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
            if (pindah && !transferBerhenti && transferGagal == 0) {
                papanSalin.clear();
                papanPindah = false;
            }
            perbaruiBilahTempel();
            if (kategoriMode()) segarkanKategori();
            else muatFolder(folderKini);
        });
    }

    // ===== Mesin transfer (FileTransferManager lama) =====

    static volatile boolean transferBerjalan = false;
    static volatile boolean transferBerhenti = false;
    static volatile int transferGagal = 0;
    static WeakReference<BerkasActivity> tuanTransfer;
    static AlertDialog dialogProses;
    static TextView teksProses;
    static ProgressBar bilahProses;
    static volatile boolean dialogProsesTampil = false;
    static int tonggakTerakhir = 0;
    static Boolean keputusanSemua = null; // true ganti nama, false lewati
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
            if (selesai != null) selesai.run();
            return;
        }
        String jalurTujuan = folderTujuan.getAbsolutePath();
        for (File f : ada) {
            if (f.isDirectory() && (jalurTujuan.equals(f.getAbsolutePath())
                    || jalurTujuan.startsWith(f.getAbsolutePath() + "/"))) {
                Ui.toastPanjang(this, "Folder tujuan berada di dalam folder yang disalin.");
                transferBerhenti = false;
                transferGagal = ada.size();
                if (selesai != null) selesai.run();
                return;
            }
        }
        tuanTransfer = new WeakReference<>(this);
        transferPindahKini = pindah;
        transferBerjalan = true;
        transferBerhenti = false;
        tonggakTerakhir = 0;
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
                boolean sedangTampil = dialogProsesTampil;
                tutupDialogProses();
                selesaiTransferUi(akhir, pindah, sedangTampil);
                if (selesai != null) selesai.run();
            });
        }).start();
    }

    int[] jalankanTransfer(List<File> sumber, File folderTujuan, boolean pindah) {
        List<File> berkasDatar = new ArrayList<>();
        List<String> jalurRelatif = new ArrayList<>();
        List<String> folderDibuat = new ArrayList<>();
        for (File src : sumber) {
            if (src.isDirectory()) {
                folderDibuat.add(src.getName());
                kumpulkanDatar(src, src.getParentFile(), berkasDatar,
                        jalurRelatif, folderDibuat);
            } else {
                berkasDatar.add(src);
                jalurRelatif.add(src.getName());
            }
        }
        long totalByte = 0;
        for (File f : berkasDatar) totalByte += f.length();
        String labelDari = labelPenyimpanan(
                sumber.get(0).getParentFile() != null
                        ? sumber.get(0).getParentFile() : sumber.get(0));
        String labelKe = labelPenyimpanan(folderTujuan);
        for (String rel : folderDibuat) new File(folderTujuan, rel).mkdirs();

        int selesai = 0, dilewati = 0, gagal = 0;
        long[] tersalin = {0};
        for (int i = 0; i < berkasDatar.size(); i++) {
            if (transferBerhenti) break;
            File src = berkasDatar.get(i);
            File tujuan = new File(folderTujuan, jalurRelatif.get(i));
            if (tujuan.exists()) {
                Boolean keputusan = keputusanSemua != null ? keputusanSemua
                        : tanyaKonflik(src.getName());
                if (keputusan == null || !keputusan) {
                    dilewati++;
                    tersalin[0] += src.length();
                    continue;
                }
                tujuan = namaUnik(tujuan);
            }
            final int indeks = i + 1;
            perbaruiProses(indeks, berkasDatar.size(), src.getName(),
                    labelDari, labelKe, tersalin[0], totalByte, true);
            File tujuanAkhir = tujuan;
            boolean ok = salinSatu(src, tujuanAkhir, n -> {
                tersalin[0] += n;
                perbaruiProses(indeks, berkasDatar.size(), src.getName(),
                        labelDari, labelKe, tersalin[0], totalByte, false);
            });
            if (transferBerhenti) {
                try { tujuanAkhir.delete(); } catch (Exception ignored) {}
                break;
            }
            if (ok) {
                selesai++;
                if (pindah) try { src.delete(); } catch (Exception ignored) {}
            } else {
                gagal++;
                try { tujuanAkhir.delete(); } catch (Exception ignored) {}
            }
        }
        if (pindah && !transferBerhenti) {
            for (File src : sumber) if (src.isDirectory()) hapusFolderKosong(src);
        }
        return new int[]{selesai, dilewati, gagal};
    }

    void kumpulkanDatar(File dir, File induk, List<File> berkas,
                        List<String> relatif, List<String> folder) {
        File[] anak = dir.listFiles();
        if (anak == null) return;
        for (File a : anak) {
            String rel = induk == null ? a.getName()
                    : a.getAbsolutePath().substring(induk.getAbsolutePath().length() + 1);
            if (a.isDirectory()) {
                folder.add(rel);
                kumpulkanDatar(a, induk, berkas, relatif, folder);
            } else {
                berkas.add(a);
                relatif.add(rel);
            }
        }
    }

    void hapusFolderKosong(File dir) {
        File[] anak = dir.listFiles();
        if (anak != null) for (File a : anak)
            if (a.isDirectory()) hapusFolderKosong(a);
        try { dir.delete(); } catch (Exception ignored) {}
    }

    interface KemajuanPotongan { void maju(int byteCount); }

    boolean salinSatu(File src, File tujuan, KemajuanPotongan kemajuan) {
        try {
            if (tujuan.getParentFile() != null) tujuan.getParentFile().mkdirs();
            try (InputStream masuk = new FileInputStream(src);
                 OutputStream keluar = new FileOutputStream(tujuan)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while (true) {
                    if (transferBerhenti) return false;
                    n = masuk.read(buf);
                    if (n <= 0) break;
                    keluar.write(buf, 0, n);
                    kemajuan.maju(n);
                }
                keluar.flush();
            }
            try { tujuan.setLastModified(src.lastModified()); }
            catch (Exception ignored) {}
            return tujuan.length() == src.length();
        } catch (Exception e) {
            return false;
        }
    }

    static File namaUnik(File tujuan) {
        File induk = tujuan.getParentFile();
        String nama = tujuan.getName();
        String dasar = namaTanpaEkstensi(nama);
        String ext = MesinDaftar.ekstensiNama(nama);
        int n = 1;
        while (true) {
            File calon = new File(induk,
                    ext.isEmpty() ? dasar + " (" + n + ")"
                            : dasar + " (" + n + ")." + ext);
            if (!calon.exists()) return calon;
            n++;
        }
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
        });
        try { tunggu.await(); } catch (Exception ignored) {}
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
            Ui.nadaSelesai(this);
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
