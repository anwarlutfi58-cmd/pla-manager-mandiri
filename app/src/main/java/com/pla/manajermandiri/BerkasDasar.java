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

/** Bagian dasar layar Berkas: field/keadaan bersama dan kerangka layar
 * (kepala, bilah atas/pilihan/tempel, mini player). Kelas induk BerkasActivity,
 * bukan layar tersendiri. Judul/label/nilai awal bagian ini di berkas ini. */
abstract class BerkasDasar extends Activity {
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
}
