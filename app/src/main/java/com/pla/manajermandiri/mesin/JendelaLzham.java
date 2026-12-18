package com.pla.manajermandiri.mesin;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.zip.Adler32;

/**
 * Jendela keluaran dekoder LZHAM: hasil dialirkan ke keluaran,
 * riwayat match disimpan di ring paling banyak 8 MiB. Seed
 * delta (bila disediakan) menjadi riwayat awal sebelum hasil:
 * match dan literal delta boleh merujuk ke dalamnya, tetapi
 * seed tidak dikeluarkan dan tidak ikut Adler-32 hasil.
 * Match yang merujuk sebelum awal riwayat tanpa seed
 * melempar PerluKamusException format "LZHAM" supaya
 * antarmuka meminta berkas seed/delta-nya. Bila
 * kamus yang dinyatakan lebih besar dari itu, riwayat lengkap
 * ikut ditulis ke berkas
 * sementara (dihapus sesudah selesai) supaya match berjarak
 * lebih dari 8 MiB tetap bisa disalin di HP ber-RAM kecil.
 * Adler-32 hasil dihitung untuk diperiksa terhadap ekor aliran.
 */
final class JendelaLzham {
    private static final int BATAS_RING = 8 * 1024 * 1024;

    private final OutputStream keluar;
    private final long batasKeluar; // -1 bila tidak diketahui
    private final long ukuranKamus;
    private final byte[] ring;
    private final byte[] penyangga = new byte[8192];
    private final Adler32 adler = new Adler32();
    private int isiPenyangga;
    private long total;
    private final long panjangSeed;
    private File berkasSementara;
    private RandomAccessFile riwayatBerkas;
    private long posisiBerkas;

    JendelaLzham(OutputStream keluar, long batasKeluar,
            long ukuranKamus) throws IOException {
        this(keluar, batasKeluar, ukuranKamus, null);
    }

    JendelaLzham(OutputStream keluar, long batasKeluar,
            long ukuranKamus, byte[] seed) throws IOException {
        this.keluar = keluar;
        this.batasKeluar = batasKeluar;
        this.ukuranKamus = ukuranKamus;
        this.panjangSeed = seed == null ? 0 : seed.length;
        this.ring = new byte[(int) Math.min(ukuranKamus, BATAS_RING)];
        if (seed != null) {
            int mulai = Math.max(0, seed.length - ring.length);
            for (int i = mulai; i < seed.length; i++)
                ring[i % ring.length] = seed[i];
        }
        if (ukuranKamus > BATAS_RING) {
            berkasSementara = File.createTempFile("pla-lzham-",
                    ".tmp");
            riwayatBerkas = new RandomAccessFile(berkasSementara,
                    "rw");
            if (seed != null && seed.length > 0) {
                riwayatBerkas.write(seed);
                posisiBerkas = seed.length;
            }
        }
    }

    /** Posisi riwayat kini: seed ditambah hasil sejauh ini. */
    private long posisiRiwayat() {
        return panjangSeed + total;
    }

    long total() {
        return total;
    }

    long adler32() {
        return adler.getValue();
    }

    private void periksaBatas(long tambahan) throws IOException {
        if (batasKeluar >= 0 && total + tambahan > batasKeluar)
            throw new IOException("Aliran LZHAM rusak (keluaran "
                    + "melebihi ukuran yang dinyatakan).");
    }

    void tulisByte(int b) throws IOException {
        periksaBatas(1);
        ring[(int) (posisiRiwayat() % ring.length)] = (byte) b;
        penyangga[isiPenyangga++] = (byte) b;
        total++;
        if (isiPenyangga == penyangga.length) siram();
    }

    void tulis(byte[] data, int awal, int panjang)
            throws IOException {
        periksaBatas(panjang);
        int i = 0;
        while (i < panjang) {
            int tempat = (int) ((posisiRiwayat() + i) % ring.length);
            int ambil = Math.min(panjang - i, ring.length - tempat);
            System.arraycopy(data, awal + i, ring, tempat, ambil);
            i += ambil;
        }
        i = 0;
        while (i < panjang) {
            int ambil = Math.min(panjang - i,
                    penyangga.length - isiPenyangga);
            System.arraycopy(data, awal + i, penyangga,
                    isiPenyangga, ambil);
            isiPenyangga += ambil;
            i += ambil;
            if (isiPenyangga == penyangga.length) siram();
        }
        total += panjang;
    }

    /** Byte pada jarak {@code jarak} ke belakang posisi kini. */
    int byteJarak(long jarak) throws IOException {
        periksaJarak(jarak);
        byte[] satu = new byte[1];
        bacaRiwayat(posisiRiwayat() - jarak, satu, 1);
        return satu[0] & 0xFF;
    }

    private void periksaJarak(long jarak) throws IOException {
        if (jarak < 1 || jarak > ukuranKamus)
            throw new IOException("Aliran LZHAM rusak (jarak match "
                    + jarak + " di luar kamus " + ukuranKamus
                    + " byte).");
        if (jarak > posisiRiwayat())
            throw new MesinArsipRar7z.PerluKamusException(
                    "LZHAM", 0, "Aliran LZHAM delta merujuk "
                    + "seed sebelum awal hasil (jarak " + jarak
                    + ", riwayat tersedia " + posisiRiwayat()
                    + " byte); pilih berkas seed LZHAM itu "
                    + "untuk mengekstrak.");
    }

    /** Salin match berjarak {@code jarak}, boleh tumpang tindih. */
    void salin(long jarak, int panjang) throws IOException {
        periksaJarak(jarak);
        periksaBatas(panjang);
        byte[] potong = new byte[8192];
        int sisa = panjang;
        while (sisa > 0) {
            int ambil = (int) Math.min(
                    Math.min(sisa, potong.length), jarak);
            bacaRiwayat(posisiRiwayat() - jarak, potong, ambil);
            tulis(potong, 0, ambil);
            sisa -= ambil;
        }
    }

    private void bacaRiwayat(long posisi, byte[] tujuan, int panjang)
            throws IOException {
        int sudah = 0;
        while (sudah < panjang) {
            long tertuaDiRing = posisiRiwayat() - ring.length;
            if (posisi >= tertuaDiRing) {
                int tempat = (int) (posisi % ring.length);
                int ambil = Math.min(panjang - sudah,
                        ring.length - tempat);
                System.arraycopy(ring, tempat, tujuan, sudah, ambil);
                sudah += ambil;
                posisi += ambil;
            } else {
                if (riwayatBerkas == null)
                    throw new IOException("Aliran LZHAM rusak "
                            + "(match merujuk riwayat yang sudah "
                            + "tidak disimpan).");
                siram();
                int ambil = panjang - sudah;
                riwayatBerkas.seek(posisi);
                riwayatBerkas.readFully(tujuan, sudah, ambil);
                sudah += ambil;
                posisi += ambil;
            }
        }
    }

    void siram() throws IOException {
        if (isiPenyangga == 0) return;
        adler.update(penyangga, 0, isiPenyangga);
        keluar.write(penyangga, 0, isiPenyangga);
        if (riwayatBerkas != null) {
            riwayatBerkas.seek(posisiBerkas);
            riwayatBerkas.write(penyangga, 0, isiPenyangga);
            posisiBerkas += isiPenyangga;
        }
        isiPenyangga = 0;
    }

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
