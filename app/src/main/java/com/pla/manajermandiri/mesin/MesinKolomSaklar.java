package com.pla.manajermandiri.mesin;

/** Logika murni kolom angka, saklar tampil Beranda, dan izin awal.
 * Tanpa Android supaya bisa diuji mesin: layar hanya membaca prefs/
 * status sistem lalu menanyakan keputusannya ke sini. */
public final class MesinKolomSaklar {
    private MesinKolomSaklar() {}

    // ===== kolom angka =====

    /** Baca ketikan kolom. Kosong, tanda minus saja, titik saja, huruf,
     * "NaN", "Infinity", dan angka raksasa yang meluap jadi tak hingga
     * semuanya TIDAK sah (null): nilai sah terakhir tetap dipakai,
     * bukan diganti nol/NaN yang membuat pratinjau kosong atau crash.
     * Koma desimal Indonesia diterima. */
    public static Double parseKolom(String teks) {
        if (teks == null) return null;
        String s = teks.trim().replace(',', '.');
        if (s.isEmpty()) return null;
        boolean adaAngka = false, adaTitik = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') adaAngka = true;
            else if (c == '.' && !adaTitik) adaTitik = true;
            else if ((c == '-' || c == '+') && i == 0) { /* tanda di depan */ }
            else return null;
        }
        if (!adaAngka) return null;
        try {
            double v = Double.parseDouble(s);
            return Double.isFinite(v) ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Jepit yang aman dari NaN/tak hingga: NaN memakai cadangan
     * (dijepit juga), tak hingga berhenti di batasnya. */
    public static double jepitAman(double v, double bawah, double atas,
                                   double cadangan) {
        if (Double.isNaN(v)) v = cadangan;
        if (Double.isNaN(v)) v = bawah;
        return Math.max(bawah, Math.min(atas, v));
    }

    public static int jepitIntAman(double v, int bawah, int atas,
                                   int cadangan) {
        return (int) Math.round(jepitAman(v, bawah, atas, cadangan));
    }

    // ===== saklar tampil Beranda (pola equalizer/pemisah) =====

    /** Keputusan tampil tombol Beranda: kunci tampil mandiri menang;
     * belum ada -> kunci tampil lama; belum ada juga -> ikut keadaan
     * layanan lama (migrasi, tombol tidak hilang sendiri). Keadaan
     * layanan TIDAK menentukan tampil sesudah kunci mandiri ada:
     * mematikan layanan di dalam menu tidak menghilangkan tombol. */
    public static boolean tampilKartu(boolean adaKunciBaru, boolean nilaiBaru,
                                      boolean adaKunciLama, boolean nilaiLama,
                                      boolean layananAktif) {
        if (adaKunciBaru) return nilaiBaru;
        if (adaKunciLama) return nilaiLama;
        return layananAktif;
    }

    // ===== izin awal =====

    /** Daftar izin terkumpul di halaman Izin Aplikasi, urutan persis
     * lama, disaring menurut versi Android. Tiga pertama runtime
     * (dialog sistem), tiga terakhir akses khusus (halaman sistem). */
    public static String[] daftarIzin(int sdk) {
        java.util.List<String> d = new java.util.ArrayList<>();
        d.add("media");
        if (sdk >= 33) d.add("notifikasi");
        if (sdk >= 31) d.add("bluetooth");
        if (sdk >= 30) d.add("semua_berkas");
        if (sdk >= 26) d.add("pasang_apk");
        d.add("nada-dering");
        return d.toArray(new String[0]);
    }

    /** Instal baru persis lama: waktu instal sama dengan waktu update. */
    public static boolean instalBaru(long waktuInstal, long waktuUpdate) {
        return waktuInstal > 0 && waktuInstal == waktuUpdate;
    }

    /** Halaman izin tampil otomatis sekali: instal baru selalu sekali;
     * pemasangan lama yang naik versi hanya bila izin runtime
     * terkumpulnya belum semua diberikan (penanda lama terhabiskan
     * diam-diam saat update, jadi tanpa ini izin baru muncul telat
     * di tengah pemakaian, misalnya Bluetooth saat membuka pemutar).
     * Penanda selesai = tidak tampil lagi; bisa dibuka dari Pengaturan. */
    public static boolean tampilIzinAwal(boolean penandaSelesai,
                                         boolean instalBaru,
                                         boolean semuaRuntimeDiberikan) {
        if (penandaSelesai) return false;
        return instalBaru || !semuaRuntimeDiberikan;
    }
}
