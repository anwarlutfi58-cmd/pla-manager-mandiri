package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/**
 * Jendela geser keluaran satu bingkai Zstandard.
 *
 * Memori HP kecil dijaga: riwayat terbaru disimpan di ring buffer
 * paling banyak {@link #BATAS_JENDELA} byte dan keluaran langsung
 * dialirkan ke OutputStream. Bila jendela yang dinyatakan bingkai
 * lebih besar dari batas itu, keluaran juga ditulis ke berkas
 * sementara (streaming, dihapus sesudah bingkai selesai) supaya
 * match berjarak lebih dari 8 MiB tetap bisa disalin tanpa
 * menampung riwayat utuh di RAM. Isi kamus eksternal, bila ada,
 * menjadi riwayat awal sebelum posisi 0: boleh dirujuk match,
 * tidak dikeluarkan, tidak ikut checksum.
 */
final class JendelaZstd {
    /** Batas riwayat di RAM: 8 MiB, anjuran minimum RFC 8878. */
    static final int BATAS_JENDELA = 8 * 1024 * 1024;

    private final byte[] cincin;
    private final OutputStream keluar;
    private final MesinXxHash64 hash;
    private final long batasKeluaran; // -1 bila tidak diketahui
    private final KamusZstd kamus; // null bila tanpa kamus
    private final long idKamusBingkai; // ID dinyatakan bingkai, 0 bebas
    private final byte[] penyangga = new byte[8192];
    private int penyanggaIsi = 0;
    private long totalBingkai = 0;
    private File berkasSementara;
    private RandomAccessFile riwayatBerkas;
    private long posisiBerkas = 0;

    /**
     * @param ukuranJendela jendela yang dinyatakan bingkai (bisa
     *                      sangat besar; RAM dibatasi BATAS_JENDELA,
     *                      selebihnya berkas sementara)
     * @param batasKeluaran batas byte bingkai ini, -1 bebas
     * @param kamus kamus eksternal yang disediakan pemanggil, atau
     *              null; isinya menjadi riwayat awal
     * @param idKamusBingkai ID kamus yang dinyatakan bingkai (0 bila
     *                       tidak ada), untuk pesan kesalahan jelas
     */
    JendelaZstd(long ukuranJendela, OutputStream keluar,
                MesinXxHash64 hash, long batasKeluaran,
                KamusZstd kamus, long idKamusBingkai) throws IOException {
        int kapasitas = (int) Math.max(1,
                Math.min(ukuranJendela, BATAS_JENDELA));
        this.cincin = new byte[kapasitas];
        this.keluar = keluar;
        this.hash = hash;
        this.batasKeluaran = batasKeluaran;
        this.kamus = kamus;
        this.idKamusBingkai = idKamusBingkai;
        if (ukuranJendela > BATAS_JENDELA) {
            berkasSementara = File.createTempFile("pla-zstd-", ".tmp");
            riwayatBerkas = new RandomAccessFile(berkasSementara,
                    "rw");
        }
    }

    long totalBingkai() {
        return totalBingkai;
    }

    /** Byte riwayat kamus sebelum awal bingkai. */
    long riwayatAwal() {
        return kamus == null ? 0 : kamus.isiPanjang;
    }

    private void periksaBatas(long tambahan) throws IOException {
        if (batasKeluaran >= 0 && totalBingkai + tambahan > batasKeluaran) {
            throw new IOException("Keluaran Zstandard melebihi ukuran "
                    + "yang dinyatakan");
        }
    }

    void tulis(byte[] data, int awal, int panjang) throws IOException {
        periksaBatas(panjang);
        int i = 0;
        while (i < panjang) {
            int posisi = (int) ((totalBingkai + i) % cincin.length);
            int ambil = Math.min(panjang - i, cincin.length - posisi);
            System.arraycopy(data, awal + i, cincin, posisi, ambil);
            i += ambil;
        }
        i = 0;
        while (i < panjang) {
            int ambil = Math.min(panjang - i,
                    penyangga.length - penyanggaIsi);
            System.arraycopy(data, awal + i, penyangga, penyanggaIsi,
                    ambil);
            penyanggaIsi += ambil;
            i += ambil;
            if (penyanggaIsi == penyangga.length) {
                siram();
            }
        }
        totalBingkai += panjang;
    }

    void tulisUlang(byte b, int panjang) throws IOException {
        byte[] potong = new byte[Math.min(8192, Math.max(1, panjang))];
        java.util.Arrays.fill(potong, b);
        int sisa = panjang;
        while (sisa > 0) {
            int ambil = Math.min(potong.length, sisa);
            tulis(potong, 0, ambil);
            sisa -= ambil;
        }
    }

    /**
     * Salin match: panjang byte dari offset byte ke belakang posisi
     * sekarang. Tumpang tindih (offset < panjang) diizinkan dan
     * berarti pola berulang, sesuai format. Sumber boleh berada di
     * kamus, di ring buffer, atau di berkas sementara riwayat.
     */
    void salinMatch(long offset, int panjang) throws IOException {
        if (offset < 1) {
            throw new IOException("Offset match Zstandard rusak: "
                    + offset);
        }
        if (offset > totalBingkai + riwayatAwal()) {
            if (idKamusBingkai != 0) {
                throw new MesinArsipRar7z.PerluKamusException(
                        "Zstandard", idKamusBingkai,
                        "Bingkai Zstandard membutuhkan "
                        + "kamus eksternal (ID kamus "
                        + idKamusBingkai + ")"
                        + (kamus == null ? " yang tidak tersedia"
                                : ", kamus yang disediakan tidak "
                                        + "cocok/kurang panjang")
                        + "; match merujuk " + offset + " byte ke "
                        + "belakang, sebelum awal bingkai; pilih "
                        + "berkas kamus Zstandard itu untuk "
                        + "mengekstrak.");
            }
            throw new IOException("Offset match Zstandard " + offset
                    + " merujuk sebelum awal bingkai");
        }
        periksaBatas(panjang);
        if (riwayatBerkas != null) {
            siram(); // berkas riwayat lengkap sampai posisi sekarang
        }
        byte[] potong = new byte[65536];
        int sisa = panjang;
        while (sisa > 0) {
            // Potong tidak lebih dari offset: byte sumber potong ini
            // sudah final sebelum potong ditulis (tumpang tindih).
            int ambil = (int) Math.min(Math.min(sisa, potong.length),
                    offset);
            bacaRiwayat(totalBingkai - offset, potong, ambil);
            tulis(potong, 0, ambil);
            sisa -= ambil;
        }
    }

    /** Baca ambil byte riwayat mulai posisi (boleh negatif=kamus). */
    private void bacaRiwayat(long posisi, byte[] tujuan, int ambil)
            throws IOException {
        int sudah = 0;
        if (posisi < 0) {
            int dariKamus = (int) Math.min(ambil, -posisi);
            int awalKamus = kamus.isiAwal + kamus.isiPanjang
                    + (int) posisi;
            System.arraycopy(kamus.isi, awalKamus, tujuan, 0,
                    dariKamus);
            sudah += dariKamus;
            posisi += dariKamus;
        }
        while (sudah < ambil) {
            long tertuaDiCincin = totalBingkai - cincin.length;
            if (posisi >= tertuaDiCincin) {
                int tempat = (int) (posisi % cincin.length);
                int n = Math.min(ambil - sudah,
                        cincin.length - tempat);
                System.arraycopy(cincin, tempat, tujuan, sudah, n);
                sudah += n;
                posisi += n;
            } else if (riwayatBerkas != null) {
                int n = ambil - sudah;
                riwayatBerkas.seek(posisi);
                riwayatBerkas.readFully(tujuan, sudah, n);
                sudah += n;
                posisi += n;
            } else {
                throw new IOException("Offset match Zstandard "
                        + "merujuk riwayat yang sudah tidak disimpan");
            }
        }
    }

    void siram() throws IOException {
        if (penyanggaIsi > 0) {
            hash.perbarui(penyangga, 0, penyanggaIsi);
            keluar.write(penyangga, 0, penyanggaIsi);
            if (riwayatBerkas != null) {
                riwayatBerkas.seek(posisiBerkas);
                riwayatBerkas.write(penyangga, 0, penyanggaIsi);
                posisiBerkas += penyanggaIsi;
            }
            penyanggaIsi = 0;
        }
    }

    /** Tutup dan hapus berkas sementara riwayat, bila ada. */
    void tutup() {
        if (riwayatBerkas != null) {
            try {
                riwayatBerkas.close();
            } catch (IOException abaikan) {
            }
            riwayatBerkas = null;
        }
        if (berkasSementara != null) {
            berkasSementara.delete();
            berkasSementara = null;
        }
    }
}
