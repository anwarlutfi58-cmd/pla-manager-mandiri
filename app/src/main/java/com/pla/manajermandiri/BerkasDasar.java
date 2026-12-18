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
    // ---------- jembatan antar-bagian (isi di berkas bagiannya) ----------
    abstract void bukaPencarian();
    abstract void tutupPencarian();
    abstract List<File> berkasDitandai();
    abstract void tandaiSemua();
    abstract void tutupModeTandai();
    abstract void muatFolder(File dir);
    abstract void segarkanDaftarPenjelajah();
    abstract void dialogUrutkan();
    abstract void segarkanDariTombol();
    abstract void dialogBuatBaru();
    abstract void bukaButir(File f);
    abstract String kunciCacheMedia();
    abstract void muatAkarKategori();
    abstract void bangunAkarKategori();
    abstract void muatFolderKategori(File dir);
    abstract void terapkanSaringKategori();
    abstract List<File> kueriSemuaMedia();
    abstract void bukaKategori(File f);
    abstract void putarLewatMini(File f);
    abstract void perbaruiMini();
    abstract void bukaPemutarPenuhDariMini();
    abstract void menuBerkas(File f);
    abstract void menuBanyak(List<File> berkas);
    abstract void dialogGantiNamaPenjelajah(File f);
    abstract void dialogGantiNamaKategori(File f);
    abstract void dialogHapusPenjelajah(List<File> berkas);
    abstract void konfirmasiHapusKategori(List<File> berkas);
    abstract void jadikanZipSatu(File f);
    abstract void jadikanZipBersama(List<File> berkas);
    abstract void ekstrakSatu(File f, boolean arsip);
    abstract void lihatIsiZip(File f);
    abstract void salinKePapan(List<File> berkas, boolean pindah);
    abstract void gambarDaftar();
    abstract void tempelDiSini();
    abstract void mulaiTransfer(List<File> sumber, File folderTujuan, boolean pindah, Runnable selesai);
    abstract void notifBerkas(String judul, String pesan, long sembunyiMs);
    abstract void tanganiKembali();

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

    /** Baris yang sedang tampil, per jalur: menandai/menghapus tanda
     * hanya memperbarui baris ini + bilah jumlah, TIDAK menggambar
     * ulang seluruh daftar (itu sebab lemot/delay tiap tanda). */
    static final class BarisTanda {
        android.view.View baris;
        CheckBox centang;
        LinearLayout teksBaris;
        String labelDasar;
    }

    final Map<String, BarisTanda> barisTanda = new HashMap<>();

    boolean modeTandai = false, resumePertama = true, sembunyiTitikTerakhir;

    Set<String> tersembunyiTerakhir = new HashSet<>();

    int halamanTampil = 1;

    final ExecutorService latar = Executors.newSingleThreadExecutor();

    /** Hapus berkas ditandai antre sendiri, tidak menunggu
     * pemindaian folder/MediaStore di utas latar bersama. */
    final ExecutorService latarHapus = Executors.newSingleThreadExecutor();

    volatile int generasi = 0;

    static final List<String> papanSalin = new ArrayList<>();

    static boolean papanPindah = false;

    static String cacheJalur = null;

    static List<File> cacheButir = new ArrayList<>();

    static Map<String, Integer> cacheHitungan = new HashMap<>();

    static final Map<String, List<File>> cacheMedia = new HashMap<>();

    // Antrean pemutar per ekstensi; menu Putar/Edit dari isi berkas.
    static final Set<String> EXT_AUDIO = MesinFormatAudio.BISA_PUTAR_EDIT;

    // Kemampuan buka/edit (MesinFormat lapis 2), melebihi daftar menu
    // lama: gif/heic/avif/tiff/tga/dll, 3gp/flv/ts/mpg/wmv/dll, dan
    // puluhan teks/kode. Pengenalan KATEGORI tidak berubah: kategori
    // Gambar/Audio/Video dari MediaStore, Dokumen 12 ekstensi lama.
    static final Set<String> EXT_GAMBAR = MesinFormat.GAMBAR_BISA_EDIT;

    static final Set<String> EXT_VIDEO = MesinFormat.VIDEO_BISA_EDIT;

    static final Set<String> EXT_KODE = MesinFormat.TEKS_BISA_EDIT;

    boolean kategoriMode() { return kategori != null; }

    int modeUrut() { return Ui.prefs(this).getInt("sort_mode", 0); }

    boolean sembunyiTitik() { return Ui.prefs(this).getBoolean("sembunyi_titik", true); }

    Set<String> tersembunyi() {
        return Ui.prefs(this).getStringSet("tersembunyi", new HashSet<>()); }

    static String ekstensi(File f) { return MesinDaftar.ekstensiNama(f.getName()); }

    // Gerbang Putar/Edit dari isi berkas, bukan ekstensi saja.
    boolean audioBisaPutar(File f) {
        return MesinFormatAudio.bisaPutarIsi(f.getName(), kepalaBerkas(f)); }
    boolean audioBisaEdit(File f) {
        return MesinFormatAudio.bisaEditIsi(f.getName(), kepalaBerkas(f)); }
    private byte[] kepalaBerkas(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] k = new byte[262144]; int n = 0, r;
            while (n < k.length && (r = in.read(k, n, k.length - n)) > 0) n += r;
            return n == k.length ? k : Arrays.copyOf(k, n);
        } catch (Exception e) { return null; }
    }

    // ===== Kerangka layar =====
    void bangunLayar() {
        LinearLayout kolom = new LinearLayout(this);
        kolom.setOrientation(LinearLayout.VERTICAL);
        // Kepala lama: padding 4dp (penjelajah) / 8dp (kategori).
        wadahKepala = wadahVertikal(Ui.dp(this, 4), Ui.dp(this, 4));
        kolom.addView(wadahKepala);
        wadahAtas = wadahVertikal(0, 0);
        kolom.addView(wadahAtas);
        bangunAtas();
        // Daftar lama tanpa padding wadah; tiap baris padding 8dp
        // sendiri (item_file.xml). Ruang bawah tidak perlu: mini
        // player dan bilah tandai berada DI BAWAH daftar dalam
        // kolom yang sama (bukan melayang menutupi baris terakhir),
        // persis activity_file_manager/media_manager lama.
        wadahDaftar = wadahVertikal(0, 0);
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
        // Bilah atas/bawah lama: tombol ikon 40dp, teks 11-12sp.
        // Di sini teksnya tetap terlihat (label tidak berubah),
        // ukurannya disamakan: 12sp, tinggi minimum 40dp.
        b.setTextSize(12);
        b.setAllCaps(false);
        b.setMinHeight(Ui.dp(this, 40));
        b.setMinimumHeight(Ui.dp(this, 40));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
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
        teksJumlahTandai.setTextSize(12);
        teksJumlahTandai.setTypeface(teksJumlahTandai.getTypeface(),
                android.graphics.Typeface.BOLD);
        teksJumlahTandai.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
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
        // Baris cari lama: margin 8dp, kolom padding 12dp.
        int padCari = Ui.dp(this, 8);
        wadahCari.setPadding(padCari, padCari, padCari, padCari);
        kolomCari = new EditText(this);
        kolomCari.setTextSize(14);
        kolomCari.setMinHeight(Ui.dp(this, 48));
        kolomCari.setPadding(Ui.dp(this, 12), Ui.dp(this, 8),
                Ui.dp(this, 12), Ui.dp(this, 8));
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
        Ui.rapikanTombol(this, tutupCari);
        tutupCari.setOnClickListener(v -> tutupPencarian());
        wadahCari.addView(tutupCari);
        wadahAtas.addView(wadahCari);
    }

    /**
     * Mini player PERSIS lama (activity_file_manager.xml dan
     * activity_media_manager.xml): bilah mendatar setinggi 56dp di
     * bawah daftar, padding 8dp, judul 14sp satu baris mengambil
     * sisa lebar, tombol Putar/Jeda dan Tutup Pemutar di KANAN
     * setinggi 40dp (lama tombol ikon 40dp; di sini teksnya tetap
     * terlihat, labelnya sama). Bilah ini di dalam kolom layar di
     * atas bilah tandai (bilahPilihan ditambahkan sesudahnya),
     * jadi tidak menutupi baris terakhir daftar dan tidak dobel
     * dengan bilah tandai — urutan lama: daftar, mini, tandai.
     * Isinya hanya judul, Putar, Tutup; ketuk judul membuka
     * pemutar penuh lagu dan nomor yang sama.
     */
    void bangunMini() {
        bilahMini = new LinearLayout(this);
        bilahMini.setOrientation(LinearLayout.HORIZONTAL);
        bilahMini.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 8);
        bilahMini.setPadding(pad, pad, pad, pad);
        bilahMini.setVisibility(View.GONE);
        miniJudul = new TextView(this);
        miniJudul.setTextSize(14);
        miniJudul.setMaxLines(1);
        miniJudul.setEllipsize(android.text.TextUtils.TruncateAt.END);
        miniJudul.setOnClickListener(v -> bukaPemutarPenuhDariMini());
        bilahMini.addView(miniJudul, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        miniPutar = tombolMini("Putar atau Jeda", v -> {
            PemutarService.perintah(this, "putar_jeda");
            miniPutar.postDelayed(this::perbaruiMini, 300);
        });
        tombolMini("Tutup Pemutar", v -> {
            PemutarService.perintah(this, "tutup");
            bilahMini.setVisibility(View.GONE);
        });
        wadahBawah.addView(bilahMini, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
    }

    Button tombolMini(String label, View.OnClickListener klik) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        WarnaAksen.terapkan(this, b);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setMinHeight(Ui.dp(this, 40));
        b.setMinimumHeight(Ui.dp(this, 40));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        b.setOnClickListener(klik);
        bilahMini.addView(b, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    void bangunBilahPilihan() {
        bilahPilihan = new LinearLayout(this);
        bilahPilihan.setOrientation(LinearLayout.HORIZONTAL);
        // Bilah tandai lama: padding 8dp, label 11sp di bawah ikon
        // 24dp; teks saja di sini, ukuran label disamakan di bawah.
        int padPilihan = Ui.dp(this, 8);
        bilahPilihan.setPadding(padPilihan, padPilihan, padPilihan, padPilihan);
        bilahPilihan.setVisibility(View.GONE);
        // Salin/Pindah bilah tandai masuk papan salinan (satu,
        // banyak, folder sama saja): sesudahnya pengguna pergi
        // memilih tujuan Memori Telepon/Kartu SD dan foldernya,
        // bilah Tempel menunggu di bawah. Mode tandai ditutup
        // supaya bilah tandai tidak tertutup bilah Tempel.
        tombolBaris(bilahPilihan, "Salin", v -> {
            List<File> f = berkasDitandai();
            if (f.isEmpty()) return;
            salinKePapan(f, false);
            tutupModeTandai();
            gambarDaftar();
        });
        tombolBaris(bilahPilihan, kategoriMode() ? "Pindah" : "Pindahkan", v -> {
            List<File> f = berkasDitandai();
            if (f.isEmpty()) return;
            salinKePapan(f, true);
            tutupModeTandai();
            gambarDaftar();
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
        // Opsi lainnya HANYA di sini: bilah bawah sebelah Hapus,
        // saat menandai. Menu berkas lama tetap terjangkau lewat
        // tombol ini (satu tanda = menu berkas, banyak = menu banyak).
        tombolBaris(bilahPilihan, "Opsi lainnya", v -> {
            List<File> f = berkasDitandai();
            if (f.size() == 1) menuBerkas(f.get(0));
            else if (f.size() > 1) menuBanyak(f);
        });
        for (int i = 0; i < bilahPilihan.getChildCount(); i++) {
            View anak = bilahPilihan.getChildAt(i);
            if (anak instanceof Button) ((Button) anak).setTextSize(11);
        }
        wadahBawah.addView(bilahPilihan);
    }

    void bangunBilahTempel(FrameLayout akar) {
        bilahTempel = new LinearLayout(this);
        bilahTempel.setOrientation(LinearLayout.HORIZONTAL);
        int padTempel = Ui.dp(this, 8);
        bilahTempel.setPadding(padTempel, padTempel, padTempel, padTempel);
        bilahTempel.setVisibility(View.GONE);
        btnTempel = new Button(this);
        btnTempel.setText("Tempel");
        WarnaAksen.terapkan(this, btnTempel);
        Ui.rapikanTombol(this, btnTempel);
        btnTempel.setOnClickListener(v -> tempelDiSini());
        bilahTempel.addView(btnTempel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button batal = new Button(this);
        batal.setText("Batalkan");
        batal.setContentDescription("Batalkan salinan yang menunggu");
        WarnaAksen.terapkan(this, batal);
        Ui.rapikanTombol(this, batal);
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
        // Bilah Tempel tidak hilang sendiri: selama papan salinan
        // terisi ia tampil di layar Berkas mana pun (penjelajah
        // Memori Telepon/Kartu SD folder mana pun, kategori),
        // sampai ditempel berhasil atau Batalkan diketuk.
        boolean tampil = !papanSalin.isEmpty();
        bilahTempel.setVisibility(tampil ? View.VISIBLE : View.GONE);
        if (tampil) {
            String label = "Tempel (" + papanSalin.size() + " berkas)";
            btnTempel.setText(label);
            btnTempel.setContentDescription(kategoriMode()
                    && folderKategori == null
                    ? label + ", pilih folder tujuan dulu"
                    : label + " di folder ini");
        }
    }
}
