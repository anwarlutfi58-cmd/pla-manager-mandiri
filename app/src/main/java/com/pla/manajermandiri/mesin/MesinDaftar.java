package com.pla.manajermandiri.mesin;

import java.util.ArrayList;
import java.util.List;

/**
 * Daftar bertahap tulisan sendiri: daftar ribuan lagu tidak pernah
 * dibuatkan tombolnya sekaligus (itu yang membuat aplikasi terhenti
 * saat membuka Beranda Audio). Layar hanya menggambar satu halaman,
 * tombol "Muat berikutnya" menambah halaman sesudahnya.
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
}
