package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Jendela geser (ring buffer) keluaran satu bingkai Zstandard.
 *
 * Hanya riwayat yang masih mungkin dirujuk match yang disimpan, dibatasi
 * {@link #BATAS_JENDELA} byte supaya HP RAM kecil aman; keluaran langsung
 * dialirkan ke OutputStream dalam potongan kecil, tidak ditampung semua.
 * Bila sebuah match merujuk lebih jauh dari batas itu, dekode berhenti
 * dengan pesan jelas (bukan kehabisan memori).
 */
final class JendelaZstd {
    /** Batas riwayat yang disimpan: 8 MiB, anjuran minimum RFC 8878. */
    static final int BATAS_JENDELA = 8 * 1024 * 1024;

    private final byte[] cincin;
    private final OutputStream keluar;
    private final MesinXxHash64 hash;
    private final long batasKeluaran; // -1 bila tidak diketahui
    private final byte[] penyangga = new byte[8192];
    private int penyanggaIsi = 0;
    private long totalBingkai = 0;

    /**
     * @param ukuranJendela jendela yang dinyatakan bingkai (bisa sangat
     *                      besar; yang disimpan dibatasi BATAS_JENDELA)
     * @param batasKeluaran batas byte bingkai ini (ukuran konten dan/atau
     *                       sisa ukuran keluar yang diharapkan), -1 bebas
     */
    JendelaZstd(long ukuranJendela, OutputStream keluar,
                MesinXxHash64 hash, long batasKeluaran) {
        int kapasitas = (int) Math.max(1,
                Math.min(ukuranJendela, BATAS_JENDELA));
        this.cincin = new byte[kapasitas];
        this.keluar = keluar;
        this.hash = hash;
        this.batasKeluaran = batasKeluaran;
    }

    long totalBingkai() {
        return totalBingkai;
    }

    private void periksaBatas(long tambahan) throws IOException {
        if (batasKeluaran >= 0 && totalBingkai + tambahan > batasKeluaran) {
            throw new IOException("Keluaran Zstandard melebihi ukuran "
                    + "yang dinyatakan");
        }
    }

    private void keluarkanSatu(byte b) throws IOException {
        cincin[(int) (totalBingkai % cincin.length)] = b;
        totalBingkai++;
        penyangga[penyanggaIsi++] = b;
        if (penyanggaIsi == penyangga.length) {
            siram();
        }
    }

    void tulis(byte[] data, int awal, int panjang) throws IOException {
        periksaBatas(panjang);
        for (int i = 0; i < panjang; i++) {
            keluarkanSatu(data[awal + i]);
        }
    }

    void tulisUlang(byte b, int panjang) throws IOException {
        periksaBatas(panjang);
        for (int i = 0; i < panjang; i++) {
            keluarkanSatu(b);
        }
    }

    /**
     * Salin match: panjang byte dari offset byte ke belakang posisi
     * sekarang. Tumpang tindih (offset < panjang) diizinkan dan berarti
     * pola berulang, sesuai format.
     */
    void salinMatch(long offset, int panjang) throws IOException {
        if (offset < 1) {
            throw new IOException("Offset match Zstandard rusak: " + offset);
        }
        if (offset > totalBingkai) {
            throw new IOException("Offset match Zstandard " + offset
                    + " merujuk sebelum awal bingkai");
        }
        if (offset > cincin.length) {
            throw new IOException("Jendela Zstandard terlalu besar untuk "
                    + "perangkat ini: match merujuk " + offset
                    + " byte ke belakang, batas yang disimpan "
                    + cincin.length + " byte");
        }
        periksaBatas(panjang);
        for (int i = 0; i < panjang; i++) {
            long posisiSumber = totalBingkai - offset;
            byte b = cincin[(int) (posisiSumber % cincin.length)];
            keluarkanSatu(b);
        }
    }

    void siram() throws IOException {
        if (penyanggaIsi > 0) {
            hash.perbarui(penyangga, 0, penyanggaIsi);
            keluar.write(penyangga, 0, penyanggaIsi);
            penyanggaIsi = 0;
        }
    }
}
