package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Penulis aliran keluar sekaligus jendela geser Brotli. Keluaran
 * ditulis bertahap (streaming); jendela hanya menampung sebanyak
 * yang dibutuhkan sampai batas ukuran jendela dari kepala aliran.
 */
final class PenulisJendelaBrotli {
    private final OutputStream keluar;
    private final long batasKeluar; // -1 bila tidak diketahui
    private final int ukuranJendela;
    private final byte[] tampungKeluar = new byte[8192];
    private int isiTampung;
    private byte[] jendela;
    private long total;
    int p1; // byte terakhir
    int p2; // byte kedua terakhir

    PenulisJendelaBrotli(OutputStream keluar, long batasKeluar,
            int ukuranJendela) {
        this.keluar = keluar;
        this.batasKeluar = batasKeluar;
        this.ukuranJendela = ukuranJendela;
        this.jendela = new byte[Math.min(ukuranJendela, 8192)];
    }

    long total() {
        return total;
    }

    /** Jarak mundur terbesar yang masih menunjuk data lama. */
    long jarakMaks() {
        return Math.min(ukuranJendela, total);
    }

    private void pastikanJendela() {
        if (total < jendela.length || jendela.length >= ukuranJendela)
            return;
        int baru = (int) Math.min(ukuranJendela,
                Math.max(jendela.length * 2L, total + 1));
        byte[] pengganti = new byte[baru];
        long simpan = Math.min(total, jendela.length);
        for (long i = 0; i < simpan; i++) {
            long pos = total - simpan + i;
            pengganti[(int) (pos % baru)] =
                    jendela[(int) (pos % jendela.length)];
        }
        jendela = pengganti;
    }

    void tulis(int b) throws IOException {
        if (batasKeluar >= 0 && total >= batasKeluar)
            throw new IOException("Keluaran Brotli melebihi ukuran yang dinyatakan.");
        pastikanJendela();
        jendela[(int) (total % jendela.length)] = (byte) b;
        total++;
        p2 = p1;
        p1 = b;
        tampungKeluar[isiTampung++] = (byte) b;
        if (isiTampung == tampungKeluar.length) siram();
    }

    void tulis(byte[] data, int pos, int panjang) throws IOException {
        for (int i = 0; i < panjang; i++) tulis(data[pos + i] & 0xFF);
    }

    /** Salin panjang byte dari jarak mundur (boleh tumpang tindih). */
    void salinDariJarak(int jarak, int panjang) throws IOException {
        for (int i = 0; i < panjang; i++) {
            long pos = total - jarak;
            tulis(jendela[(int) (pos % jendela.length)] & 0xFF);
        }
    }

    void siram() throws IOException {
        if (isiTampung > 0) {
            keluar.write(tampungKeluar, 0, isiTampung);
            isiTampung = 0;
        }
    }

    void selesai() throws IOException {
        siram();
        if (batasKeluar >= 0 && total != batasKeluar)
            throw new IOException("Ukuran keluaran Brotli tidak cocok: "
                    + total + " != " + batasKeluar);
    }
}
