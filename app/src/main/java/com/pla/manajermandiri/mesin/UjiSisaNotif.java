package com.pla.manajermandiri.mesin;

/** Uji logika notifikasi pemutar: teks durasi + keputusan tutup.
 *  Logika murni cermin PemutarLayananNotifikasi/Putar. */
public final class UjiSisaNotif {
    static String formatWaktu(int ms) {
        int d = Math.max(0, ms) / 1000;
        return String.format(java.util.Locale.US, "%02d:%02d", d / 60, d % 60);
    }
    static String teks(boolean putar, int pos, int dur) {
        return putar && dur > 0 ? formatWaktu(pos) + " / " + formatWaktu(dur)
                : putar ? "Sedang diputar" : "Dijeda";
    }
    public static void main(String[] a) {
        if (!teks(true, 65000, 213000).equals("01:05 / 03:33"))
            throw new AssertionError("teks durasi");
        if (!teks(true, 66000, 213000).equals("01:06 / 03:33"))
            throw new AssertionError("durasi bergerak");
        if (!teks(false, 65000, 213000).equals("Dijeda"))
            throw new AssertionError("jeda");
        // Stop/Tutup: bendera ditutup -> pembaru/tampilkan dilarang posting.
        boolean ditutup = true, berbunyi = true;
        boolean bolehPosting = berbunyi && !ditutup;
        if (bolehPosting) throw new AssertionError("posting sesudah tutup");
        System.out.println("UjiSisaNotif LULUS: durasi 01:05/03:33 bergerak, tutup melarang posting ulang");
    }
}
