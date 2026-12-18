package com.pla.manajermandiri.mesin;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder BCJ2 7z (penyandi 03 03 01 1B), ditulis dari nol dari
 * spesifikasi BCJ2. Empat aliran masuk, satu aliran keluar:
 *   masuk[0] aliran utama: semua byte, kecuali alamat 4 byte sesudah
 *            E8 (CALL), E9 (JMP), dan 0F 80..8F (lompat bersyarat)
 *            yang diubah;
 *   masuk[1] alamat CALL yang diubah, 4 byte big-endian per alamat;
 *   masuk[2] alamat JMP dan lompat bersyarat yang diubah, sama;
 *   masuk[3] aliran range coder: satu bit per calon instruksi di
 *            aliran utama (1 = alamat diubah, 0 = byte biasa).
 * Aliran utama dipindai byte demi byte, jadi E8/E9/0F di dalam alamat
 * yang tidak diubah pun ikut diputuskan. Peluang bit dipilih menurut
 * jenis instruksi: CALL menurut byte keluaran sebelumnya (256 model),
 * JMP satu model, lompat bersyarat satu model. Alamat yang disimpan
 * adalah alamat tujuan mutlak; yang ditulis adalah selisihnya
 * terhadap posisi sesudah instruksi, little-endian.
 */
public final class MesinBcj2 {
    private MesinBcj2() { }

    /** Dekode BCJ2. Ukuran tiap aliran masuk dan ukuran keluar diketahui
     *  dari kepala folder 7z. Data rusak dilempar sebagai IOException. */
    public static void dekode(InputStream[] masuk, long[] ukuranMasuk,
            long ukuranKeluar, OutputStream keluar) throws IOException {
        if (masuk == null || masuk.length != 4 || ukuranMasuk == null
                || ukuranMasuk.length != 4)
            throw new IOException("BCJ2 membutuhkan empat aliran masuk.");
        for (int i = 0; i < 4; i++)
            if (masuk[i] == null || ukuranMasuk[i] < 0)
                throw new IOException("Aliran masuk BCJ2 tidak sah.");
        if (ukuranKeluar < 0)
            throw new IOException("Ukuran keluar BCJ2 tidak sah.");
        if ((ukuranMasuk[1] & 3) != 0 || (ukuranMasuk[2] & 3) != 0)
            throw new IOException("Arsip 7z rusak (ukuran aliran alamat "
                    + "BCJ2 bukan kelipatan 4).");

        Pembaca utama = new Pembaca(masuk[0], ukuranMasuk[0], "utama");
        Pembaca panggilan = new Pembaca(masuk[1], ukuranMasuk[1], "CALL");
        Pembaca lompatan = new Pembaca(masuk[2], ukuranMasuk[2], "JMP");
        RangeCoder rc = new RangeCoder(masuk[3], ukuranMasuk[3]);
        OutputStream out = new BufferedOutputStream(keluar, 65536);

        // Peluang bit tidak-ubah, skala 2048: [0..255] CALL menurut
        // byte sebelumnya, [256] JMP, [257] lompat bersyarat.
        int[] peluang = new int[258];
        java.util.Arrays.fill(peluang, 1024);

        long pos = 0;
        int sebelumnya = 0;
        byte[] alamat = new byte[4];
        while (pos < ukuranKeluar) {
            int b = utama.baca();
            int jenis = -1; // 0 CALL, 1 JMP, 2 lompat bersyarat
            int panjang = 5;
            int byteKedua = -1;
            if (b == 0xE8) {
                jenis = 0;
            } else if (b == 0xE9) {
                jenis = 1;
            } else if (b == 0x0F && pos + 6 <= ukuranKeluar) {
                byteKedua = utama.intip();
                if (byteKedua >= 0x80 && byteKedua <= 0x8F) {
                    jenis = 2;
                    panjang = 6;
                }
            }
            if (jenis >= 0 && pos + panjang <= ukuranKeluar) {
                int indeks = (jenis == 0) ? sebelumnya
                        : (jenis == 1) ? 256 : 257;
                if (rc.bit(peluang, indeks) == 1) {
                    Pembaca sumber = (jenis == 0) ? panggilan : lompatan;
                    sumber.bacaTepat(alamat);
                    long tujuan = ((alamat[0] & 0xFFL) << 24)
                            | ((alamat[1] & 0xFFL) << 16)
                            | ((alamat[2] & 0xFFL) << 8)
                            | (alamat[3] & 0xFFL);
                    long relatif = tujuan - (pos + panjang);
                    out.write(b);
                    if (jenis == 2) out.write(utama.baca());
                    out.write((int) relatif);
                    out.write((int) (relatif >> 8));
                    out.write((int) (relatif >> 16));
                    out.write((int) (relatif >> 24));
                    sebelumnya = (int) (relatif >> 24) & 0xFF;
                    pos += panjang;
                    continue;
                }
            }
            out.write(b);
            sebelumnya = b;
            pos++;
        }
        out.flush();
        if (utama.sisa != 0 || panggilan.sisa != 0 || lompatan.sisa != 0)
            throw new IOException("Arsip 7z rusak (aliran BCJ2 tidak "
                    + "habis tepat pada akhir keluaran).");
        rc.selesai();
    }

    /** Pembaca terbatas satu aliran masuk BCJ2, dengan intip satu byte. */
    private static final class Pembaca {
        private final InputStream in;
        long sisa;
        private final String nama;
        private int intipan = -2; // -2 kosong, -1 habis, 0..255 byte

        Pembaca(InputStream in, long ukuran, String nama) {
            this.in = new BufferedInputStream(in, 65536);
            this.sisa = ukuran;
            this.nama = nama;
        }

        int baca() throws IOException {
            if (intipan != -2) {
                int b = intipan;
                intipan = -2;
                if (b < 0) throw habis();
                sisa--;
                return b;
            }
            if (sisa <= 0) throw habis();
            int b = in.read();
            if (b < 0) throw terpotong();
            sisa--;
            return b;
        }

        /** Byte berikutnya tanpa menghabiskannya; -1 bila aliran habis. */
        int intip() throws IOException {
            if (intipan == -2) {
                if (sisa <= 0) {
                    intipan = -1;
                } else {
                    intipan = in.read();
                    if (intipan < 0) throw terpotong();
                }
            }
            return intipan;
        }

        void bacaTepat(byte[] tujuan) throws IOException {
            for (int i = 0; i < tujuan.length; i++)
                tujuan[i] = (byte) baca();
        }

        private IOException habis() {
            return new IOException("Arsip 7z rusak (aliran BCJ2 "
                    + nama + " habis sebelum keluaran selesai).");
        }

        private IOException terpotong() {
            return new IOException("Arsip 7z terpotong (aliran BCJ2 "
                    + nama + ").");
        }
    }

    /** Range coder BCJ2: peluang 11 bit, geser adaptasi 5. */
    private static final class RangeCoder {
        private final InputStream in;
        private long sisa;
        private long range = 0xFFFFFFFFL;
        private long code;

        RangeCoder(InputStream in, long ukuran) throws IOException {
            this.in = new BufferedInputStream(in, 65536);
            this.sisa = ukuran;
            for (int i = 0; i < 5; i++) code = (code << 8) | bacaByte();
        }

        private int bacaByte() throws IOException {
            if (sisa <= 0) return 0; // bantalan nol di ekor aliran
            int b = in.read();
            if (b < 0)
                throw new IOException("Arsip 7z terpotong (aliran range "
                        + "coder BCJ2).");
            sisa--;
            return b;
        }

        int bit(int[] peluang, int indeks) throws IOException {
            int prob = peluang[indeks];
            long batas = (range >>> 11) * prob;
            int bit;
            if (code < batas) {
                bit = 0;
                range = batas;
                peluang[indeks] = prob + ((2048 - prob) >> 5);
            } else {
                bit = 1;
                code -= batas;
                range -= batas;
                peluang[indeks] = prob - (prob >> 5);
            }
            while (range < (1L << 24)) {
                range = (range << 8) & 0xFFFFFFFFL;
                code = ((code << 8) | bacaByte()) & 0xFFFFFFFFL;
            }
            return bit;
        }

        void selesai() throws IOException {
            // Penyandi menulis tepat byte yang dibaca dekoder; sisa
            // lebih dari bantalan ekor berarti arsip tidak cocok.
            if (sisa > 5)
                throw new IOException("Arsip 7z rusak (aliran range "
                        + "coder BCJ2 bersisa " + sisa + " byte).");
        }
    }
}
