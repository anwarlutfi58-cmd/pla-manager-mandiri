package com.pla.manajermandiri.mesin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Daftar bertahap tulisan sendiri: daftar ribuan lagu tidak pernah
 * dibuatkan tombolnya sekaligus (itu yang membuat aplikasi terhenti
 * saat membuka Beranda Audio). Layar hanya menggambar satu halaman,
 * tombol "Muat berikutnya" menambah halaman sesudahnya.
 *
 * Di sini juga logika murni daftar berkas persis pla-Manager lama:
 * urutan bersama sortMode 0-5, urutan folder asal kategori (tanggal =
 * berkas terbaru di dalamnya, ukuran = total isi), rotasi antrean
 * mulai lagu pilihan, pengenalan dokumen (ekstensi ATAU MIME),
 * folder Download di akar volume mana pun, dan saringan
 * tersembunyi-oleh-pengguna (awalan jalur).
 */
public final class MesinDaftar {
    private MesinDaftar() {}
    public static final int UKURAN_HALAMAN = 200;

    /** Potongan halaman ke-`halaman` (0-based) dari daftar penuh. */
    public static <T> List<T> halaman(List<T> daftar, int halaman) {
        if (daftar == null || halaman < 0) return new ArrayList<>();
        int mulai = halaman * UKURAN_HALAMAN;
        if (mulai >= daftar.size()) return new ArrayList<>();
        int akhir = Math.min(daftar.size(), mulai + UKURAN_HALAMAN);
        return new ArrayList<>(daftar.subList(mulai, akhir));
    }

    /** Berapa entri sudah tampil sesudah `halamanTampil` halaman. */
    public static int sudahTampil(int total, int halamanTampil) {
        return Math.min(total, Math.max(0, halamanTampil) * UKURAN_HALAMAN);
    }

    public static boolean masihAda(int total, int halamanTampil) {
        return sudahTampil(total, halamanTampil) < total;
    }

    // ===== Urutan bersama sortMode 0-5 (satu preferensi semua halaman) =====
    // 0 Nama A-Z, 1 Nama Z-A, 2 Tanggal Terbaru, 3 Tanggal Terlama,
    // 4 Ukuran Terbesar, 5 Ukuran Terkecil.

    /** Urutkan berkas; folderDiDepan untuk penjelajah, tidak untuk kategori. */
    public static void urutkan(List<File> daftar, int mode, boolean folderDiDepan) {
        if (daftar == null) return;
        // Kunci dihitung SEKALI per berkas, bukan tiap perbandingan.
        final java.util.Map<File, Long> kunci = new java.util.HashMap<>();
        final java.util.Map<File, Boolean> dir = new java.util.HashMap<>();
        for (File f : daftar) {
            dir.put(f, f.isDirectory());
            kunci.put(f, mode >= 4 ? f.length() : mode >= 2 ? f.lastModified() : 0L);
        }
        daftar.sort((a, b) -> {
            if (folderDiDepan) {
                boolean da = dir.get(a), db = dir.get(b);
                if (da != db) return da ? -1 : 1;
            }
            if (mode >= 2) {
                int cmp = (mode == 2 || mode == 4)
                        ? Long.compare(kunci.get(b), kunci.get(a))
                        : Long.compare(kunci.get(a), kunci.get(b));
                if (cmp != 0) return cmp;
            }
            int nama = a.getName().toLowerCase(Locale.US)
                    .compareTo(b.getName().toLowerCase(Locale.US));
            return mode == 1 ? -nama : nama;
        });
    }

    /**
     * Urutkan folder asal kategori: nama mengikuti nama folder;
     * tanggal memakai berkas TERBARU di dalamnya (bukan tanggal
     * foldernya); ukuran memakai TOTAL ukuran isinya.
     */
    public static void urutkanFolderAsal(List<String> jalurFolder,
                                         Map<String, Long> terbaruDiDalam,
                                         Map<String, Long> totalUkuran,
                                         int mode) {
        if (jalurFolder == null) return;
        jalurFolder.sort((a, b) -> {
            if (mode == 2 || mode == 3) {
                long ka = nilai(terbaruDiDalam, a, new File(a).lastModified());
                long kb = nilai(terbaruDiDalam, b, new File(b).lastModified());
                int cmp = mode == 2 ? Long.compare(kb, ka) : Long.compare(ka, kb);
                if (cmp != 0) return cmp;
            } else if (mode == 4 || mode == 5) {
                long ka = nilai(totalUkuran, a, 0L);
                long kb = nilai(totalUkuran, b, 0L);
                int cmp = mode == 4 ? Long.compare(kb, ka) : Long.compare(ka, kb);
                if (cmp != 0) return cmp;
            }
            int nama = new File(a).getName().toLowerCase(Locale.US)
                    .compareTo(new File(b).getName().toLowerCase(Locale.US));
            if (nama == 0) nama = a.compareToIgnoreCase(b);
            return mode == 1 ? -nama : nama;
        });
    }

    /** Hasil susunan daftar AWAL kategori: folder asal yang sudah
     * terurut menurut mode pilihan, beserta hitungan anak, berkas
     * terbaru di dalam tiap folder, dan total ukuran isinya. */
    public static final class AwalKategori {
        public final List<File> folder;
        public final Map<String, Integer> jumlahAnak;
        public final Map<String, Long> terbaruDiDalam, totalUkuran;

        AwalKategori(List<File> folder, Map<String, Integer> jumlahAnak,
                     Map<String, Long> terbaruDiDalam,
                     Map<String, Long> totalUkuran) {
            this.folder = folder;
            this.jumlahAnak = jumlahAnak;
            this.terbaruDiDalam = terbaruDiDalam;
            this.totalUkuran = totalUkuran;
        }
    }

    /**
     * Susun daftar AWAL kategori (Audio/Gambar/Video/Dokumen) dari
     * berkas-berkasnya: kelompokkan per folder asal, lalu urutkan
     * foldernya SEKETIKA menurut mode pilihan tersimpan (sortMode
     * 0-5) — bukan nama tetap. Jadi daftar yang pertama tampil saat
     * kategori dibuka/dibuka kembali sudah mengikuti pilihan
     * (mis. waktu terbaru di atas), sama seperti isi foldernya.
     * Tanggal folder = berkas terbaru di dalamnya, ukuran = total
     * isi, persis pla-Manager lama.
     */
    public static AwalKategori susunAwalKategori(List<File> berkas, int mode) {
        Map<String, File> peta = new LinkedHashMap<>();
        Map<String, Integer> hitungan = new HashMap<>();
        Map<String, Long> terbaru = new HashMap<>(), ukuran = new HashMap<>();
        if (berkas != null) for (File f : berkas) {
            if (f == null) continue;
            File induk = f.getParentFile();
            if (induk == null) continue;
            String kunci = induk.getAbsolutePath();
            if (!peta.containsKey(kunci)) peta.put(kunci, induk);
            hitungan.put(kunci, hitungan.getOrDefault(kunci, 0) + 1);
            if (f.lastModified() > terbaru.getOrDefault(kunci, 0L))
                terbaru.put(kunci, f.lastModified());
            ukuran.put(kunci, ukuran.getOrDefault(kunci, 0L) + f.length());
        }
        List<String> jalur = new ArrayList<>(peta.keySet());
        urutkanFolderAsal(jalur, terbaru, ukuran, mode);
        List<File> folder = new ArrayList<>();
        for (String p : jalur) folder.add(peta.get(p));
        return new AwalKategori(folder, hitungan, terbaru, ukuran);
    }

    private static long nilai(Map<String, Long> peta, String kunci, long bawaan) {
        if (peta == null) return bawaan;
        Long v = peta.get(kunci);
        return v == null ? bawaan : v;
    }

    /**
     * Antrean putar DIMULAI dari lagu pilihan: daftar dirotasi supaya
     * lagu pilihan menjadi nomor 1, berikutnya 2, 3, ... urutan tampil.
     */
    public static List<String> rotasiAntrean(List<String> daftar, String dipilih) {
        List<String> hasil = new ArrayList<>();
        if (daftar == null || daftar.isEmpty()) return hasil;
        int idx = dipilih == null ? -1 : daftar.indexOf(dipilih);
        if (idx <= 0) { hasil.addAll(daftar); return hasil; }
        hasil.addAll(daftar.subList(idx, daftar.size()));
        hasil.addAll(daftar.subList(0, idx));
        return hasil;
    }

    /** Indeks berikutnya: acak boleh mengenai lagu mana pun (termasuk kini). */
    public static int indeksBerikutnya(int jumlah, int kini, boolean acak, Random rnd) {
        if (jumlah <= 0) return 0;
        if (acak) return (rnd == null ? new Random() : rnd).nextInt(jumlah);
        return kini < jumlah - 1 ? kini + 1 : 0;
    }

    /**
     * Keputusan lagu selesai: indeks yang diputar sesudahnya, atau
     * -1 berhenti. modeUlangi 2 = lagu ini lagi, 1 = semua melingkar,
     * 0 = mati: berurutan berhenti di lagu terakhir antrean, tetapi
     * acak tidak punya "terakhir" (urutan acak tak tercatat), jadi
     * acak lanjut terus ke lagu lain, tidak pernah lagu yang sama
     * dua kali beruntun dan tidak berhenti hanya karena kebetulan
     * mendarat di indeks terakhir. Satu lagu + ulangi mati = -1.
     */
    public static int keputusanSelesai(int jumlah, int kini,
                                       int modeUlangi, boolean acak,
                                       Random rnd) {
        if (jumlah <= 0) return -1;
        int k = Math.max(0, Math.min(kini, jumlah - 1));
        if (modeUlangi == 2) return k;
        if (modeUlangi == 1) return indeksBerikutnya(jumlah, k, acak, rnd);
        if (!acak) return k < jumlah - 1 ? k + 1 : -1;
        if (jumlah == 1) return -1;
        int r = (rnd == null ? new Random() : rnd).nextInt(jumlah - 1);
        return r >= k ? r + 1 : r;
    }

    /** Indeks sebelumnya: acak berlaku juga untuk Sebelumnya. */
    public static int indeksSebelumnya(int jumlah, int kini, boolean acak, Random rnd) {
        if (jumlah <= 0) return 0;
        if (acak) return (rnd == null ? new Random() : rnd).nextInt(jumlah);
        return kini > 0 ? kini - 1 : jumlah - 1;
    }

    // ===== Dokumen: ekstensi ATAU MIME (definisi hitungan Beranda) =====

    public static final Set<String> EKSTENSI_DOKUMEN = new HashSet<>(
            java.util.Arrays.asList("pdf", "doc", "docx", "txt", "xls", "xlsx",
                    "ppt", "pptx", "csv", "epub", "rtf", "odt", "ods", "odp"));

    public static final Set<String> MIME_DOKUMEN = new HashSet<>(
            java.util.Arrays.asList("application/pdf", "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-powerpoint",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/vnd.oasis.opendocument.text",
                    "application/vnd.oasis.opendocument.spreadsheet",
                    "application/vnd.oasis.opendocument.presentation",
                    "application/epub+zip", "application/rtf",
                    "text/plain", "text/csv"));

    /** Ekstensi daftar halaman Dokumen lama (lebih sempit dari hitungan). */
    public static final Set<String> EKSTENSI_HALAMAN_DOKUMEN = new HashSet<>(
            java.util.Arrays.asList("pdf", "doc", "docx", "txt", "xls", "xlsx",
                    "ppt", "pptx", "csv", "epub", "rtf", "odt"));

    public static String ekstensiNama(String nama) {
        if (nama == null) return "";
        int titik = nama.lastIndexOf('.');
        if (titik < 0 || titik == nama.length() - 1) return "";
        return nama.substring(titik + 1).toLowerCase(Locale.US);
    }

    public static boolean dokumenDari(String nama, String mime) {
        if (mime != null && MIME_DOKUMEN.contains(mime)) return true;
        return EKSTENSI_DOKUMEN.contains(ekstensiNama(nama));
    }

    /**
     * true bila berkas di bawah folder Download/Downloads di AKAR
     * volume mana pun (/storage/emulated/0/Download/... internal,
     * /storage/<id-sd>/Download/... kartu SD), tidak peka huruf.
     * Folder Download bersarang lebih dalam tidak dihitung.
     */
    public static boolean diFolderUnduhanAkar(String path) {
        if (path == null || path.isEmpty()) return false;
        if (!path.toLowerCase(Locale.US).contains("/download")) return false;
        String[] segmen = path.replace('\\', '/').split("/");
        List<String> bersih = new ArrayList<>();
        for (String s : segmen) if (!s.isEmpty()) bersih.add(s);
        if (bersih.isEmpty() || !bersih.get(0).equals("storage")) return false;
        int idx = -1;
        for (int i = 0; i < bersih.size(); i++) {
            if (bersih.get(i).equalsIgnoreCase("Download")
                    || bersih.get(i).equalsIgnoreCase("Downloads")) { idx = i; break; }
        }
        // "storage" + 1 segmen volume (SD) -> indeks 2;
        // "storage" + "emulated" + "0" (internal) -> indeks 3.
        return idx == 2 || idx == 3;
    }

    /**
     * Jalur disembunyikan pengguna lewat tombol Sembunyikan: cocok
     * persis ATAU berada di dalam folder tersembunyi (awalan + "/").
     */
    public static boolean tersembunyiOlehPengguna(String path, Set<String> tersembunyi) {
        if (path == null || path.isEmpty() || tersembunyi == null
                || tersembunyi.isEmpty()) return false;
        String p = path.replace('\\', '/');
        for (String entri : tersembunyi) {
            if (entri == null) continue;
            String hp = entri.replace('\\', '/');
            while (hp.endsWith("/")) hp = hp.substring(0, hp.length() - 1);
            if (!hp.isEmpty() && (p.equals(hp) || p.startsWith(hp + "/"))) return true;
        }
        return false;
    }

    /** Alih satu tanda: O(1), tanpa menyentuh daftar lain.
     * Mengembalikan true bila kini ditandai. */
    public static boolean alihTanda(Set<String> ditandai, String jalur) {
        if (ditandai == null || jalur == null) return false;
        if (ditandai.remove(jalur)) return false;
        ditandai.add(jalur);
        return true;
    }

    /** Saklar Tandai Semua: semua terpilih -> kosong; selain itu semua. */
    public static Set<String> saklarTandaiSemua(List<String> semuaJalur,
                                                Set<String> ditandaiKini) {
        Set<String> hasil = new HashSet<>();
        if (semuaJalur == null || semuaJalur.isEmpty()) return hasil;
        boolean semua = ditandaiKini != null
                && ditandaiKini.size() == semuaJalur.size()
                && ditandaiKini.containsAll(semuaJalur);
        if (!semua) hasil.addAll(semuaJalur);
        return hasil;
    }
}
