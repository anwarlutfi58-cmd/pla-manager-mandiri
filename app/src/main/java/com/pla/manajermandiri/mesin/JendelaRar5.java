package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Jendela geser kamus RAR5. Isinya byte sebelum saringan, karena
 * kecocokan LZ membaca byte yang belum disaring. Kapasitas tumbuh
 * seperlunya sampai ukuran kamus, lalu berputar.
 */
final class JendelaRar5 {
    private static final int KAPASITAS_AWAL = 128 * 1024;
    private static final long KAPASITAS_MAKS = 128L * 1024 * 1024;

    private byte[] buf = new byte[KAPASITAS_AWAL];
    private long total;
    private long ukuranKamus = KAPASITAS_AWAL;

    void aturUlang(long kamus) {
        ukuranKamus = kamus;
        total = 0;
        if (buf.length < KAPASITAS_AWAL) buf = new byte[KAPASITAS_AWAL];
    }

    void aturKamus(long kamus) {
        ukuranKamus = kamus;
    }

    long total() {
        return total;
    }

    long ukuranKamus() {
        return ukuranKamus;
    }

    void tambah(byte b) throws IOException {
        if (total >= buf.length && buf.length < Math.min(ukuranKamus, KAPASITAS_MAKS)) {
            tumbuh();
        }
        buf[(int) (total % buf.length)] = b;
        total++;
    }

    byte padaJarak(long jarak) throws IOException {
        if (jarak < 1 || jarak > ukuranKamus || jarak > total) {
            throw new IOException("Data RAR5 rusak: jarak kecocokan di luar kamus");
        }
        if (jarak > buf.length) {
            throw new IOException("Kamus RAR5 terlalu besar untuk memori yang tersedia");
        }
        return buf[(int) ((total - jarak) % buf.length)];
    }

    private void tumbuh() {
        long baruLong = Math.min(
                Math.min(ukuranKamus, KAPASITAS_MAKS),
                Math.max((long) buf.length * 2, total + 1));
        int baru = (int) baruLong;
        if (baru <= buf.length) return;
        byte[] salin = new byte[baru];
        // Saat tumbuh, total belum melewati kapasitas lama, jadi seluruh
        // riwayat masih utuh berurutan dari indeks 0.
        System.arraycopy(buf, 0, salin, 0, (int) Math.min(total, buf.length));
        buf = salin;
    }
}
