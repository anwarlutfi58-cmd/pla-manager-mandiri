package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder Deflate64 (Enhanced Deflate, metode ZIP 9) tulisan sendiri
 * dari nol untuk penyandi 7z Deflate64 (id 04 01 09, tanpa sifat).
 * Sama seperti DEFLATE (RFC 1951) dengan tiga perbedaan: jendela
 * riwayat 64 KiB, kode panjang 285 memakai 16 bit tambahan sehingga
 * panjang salinan 3..65538, dan kode jarak 30..31 sah untuk jarak
 * 32769..65536. Aliran mentah tanpa pembungkus zlib/gzip.
 * Tidak memakai java.util.zip.Inflater (yang menolak Deflate64).
 */
public final class MesinDeflate64 {

    private MesinDeflate64() {
    }

    // Panjang dasar kode panjang 257..285 dan bit tambahannya.
    // Kode 285 khusus Deflate64: panjang = 3 + 16 bit tambahan
    // (3..65538); entri terakhir kedua tabel ini tidak dipakai.
    private static final int[] PANJANG_DASAR = {
            3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31,
            35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258};
    private static final int[] PANJANG_BIT = {
            0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2,
            3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0};
    // Jarak dasar kode jarak 0..31 dan bit tambahannya. Kode 30..31
    // hanya sah di Deflate64 (di DEFLATE biasa dicadangkan).
    private static final int[] JARAK_DASAR = {
            1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193,
            257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145,
            8193, 12289, 16385, 24577, 32769, 49153};
    private static final int[] JARAK_BIT = {
            0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6,
            7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13, 14, 14};
    // Urutan panjang kode untuk kode panjang-kode dinamis.
    private static final int[] URUTAN_PANJANG = {
            16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2,
            14, 1, 15};

    /** Pembaca bit LSB-dulu dari aliran masuk terbatas. */
    private static final class PembacaBit {
        private final InputStream masuk;
        private long sisaMasuk; // -1 bila tidak diketahui
        private int tampung;
        private int jumlahBit;

        PembacaBit(InputStream masuk, long ukuranMasuk) {
            this.masuk = masuk;
            this.sisaMasuk = ukuranMasuk;
        }

        int bit() throws IOException {
            if (jumlahBit == 0) {
                if (sisaMasuk == 0)
                    throw new IOException("Aliran Deflate64 terpotong.");
                int b = masuk.read();
                if (b < 0)
                    throw new IOException("Aliran Deflate64 terpotong.");
                if (sisaMasuk > 0) sisaMasuk--;
                tampung = b;
                jumlahBit = 8;
            }
            int hasil = tampung & 1;
            tampung >>>= 1;
            jumlahBit--;
            return hasil;
        }

        int bit(int n) throws IOException {
            int hasil = 0;
            for (int i = 0; i < n; i++) hasil |= bit() << i;
            return hasil;
        }

        void sejajarByte() {
            jumlahBit = 0;
            tampung = 0;
        }

        int byteBerikut() throws IOException {
            sejajarByte();
            if (sisaMasuk == 0)
                throw new IOException("Aliran Deflate64 terpotong.");
            int b = masuk.read();
            if (b < 0)
                throw new IOException("Aliran Deflate64 terpotong.");
            if (sisaMasuk > 0) sisaMasuk--;
            return b;
        }
    }

    /** Tabel Huffman kanonis: jumlah kode per panjang + simbol terurut. */
    private static final class Huffman {
        private final int[] jumlah = new int[16];
        private final int[] simbol;
        private final int panjangMaks;

        /**
         * @param panjang panjang kode tiap simbol (0 = tidak dipakai)
         * @param bolehKosong benar bila tabel kosong diterima (kode jarak
         *        yang tidak pernah dipakai)
         */
        Huffman(int[] panjang, boolean bolehKosong) throws IOException {
            int maks = 0;
            int total = 0;
            for (int p : panjang) {
                if (p < 0 || p > 15)
                    throw new IOException("Aliran Deflate64 rusak "
                            + "(panjang kode Huffman).");
                jumlah[p]++;
                if (p > maks) maks = p;
                if (p > 0) total++;
            }
            panjangMaks = maks;
            jumlah[0] = 0;
            if (total == 0) {
                if (!bolehKosong)
                    throw new IOException("Aliran Deflate64 rusak "
                            + "(tabel Huffman kosong).");
                simbol = new int[0];
                return;
            }
            // Periksa kelengkapan: sisa < 0 kelebihan kode, sisa > 0 kurang.
            int sisa = 1;
            for (int len = 1; len <= 15; len++) {
                sisa <<= 1;
                sisa -= jumlah[len];
                if (sisa < 0)
                    throw new IOException("Aliran Deflate64 rusak "
                            + "(kode Huffman kelebihan).");
            }
            // Kode tidak lengkap hanya sah bila satu simbol 1 bit.
            if (sisa > 0 && !(total == 1 && maks == 1))
                throw new IOException("Aliran Deflate64 rusak "
                        + "(kode Huffman tidak lengkap).");
            int[] geser = new int[16];
            for (int len = 1; len < 15; len++)
                geser[len + 1] = geser[len] + jumlah[len];
            simbol = new int[total];
            for (int s = 0; s < panjang.length; s++)
                if (panjang[s] > 0) simbol[geser[panjang[s]]++] = s;
        }

        int dekode(PembacaBit pb) throws IOException {
            if (simbol.length == 0)
                throw new IOException("Aliran Deflate64 rusak "
                        + "(kode jarak kosong dipakai).");
            int kode = 0;
            int pertama = 0;
            int indeks = 0;
            for (int len = 1; len <= panjangMaks; len++) {
                kode |= pb.bit();
                int hitung = jumlah[len];
                if (kode - hitung < pertama)
                    return simbol[indeks + (kode - pertama)];
                indeks += hitung;
                pertama += hitung;
                pertama <<= 1;
                kode <<= 1;
            }
            throw new IOException("Aliran Deflate64 rusak (kode Huffman).");
        }
    }

    /** Penulis keluaran dengan jendela riwayat 64 KiB untuk salinan. */
    private static final class Penulis {
        private final OutputStream keluar;
        private final long ukuranKeluar; // -1 bila tidak diketahui
        private final byte[] jendela = new byte[65536];
        private final byte[] tampung = new byte[8192];
        private int isiTampung;
        long total;

        Penulis(OutputStream keluar, long ukuranKeluar) {
            this.keluar = keluar;
            this.ukuranKeluar = ukuranKeluar;
        }

        void byteKeluar(int b) throws IOException {
            if (ukuranKeluar >= 0 && total >= ukuranKeluar)
                throw new IOException("Aliran Deflate64 rusak (keluaran "
                        + "melebihi ukuran yang dinyatakan).");
            jendela[(int) (total & 65535)] = (byte) b;
            tampung[isiTampung++] = (byte) b;
            total++;
            if (isiTampung == tampung.length) siram();
        }

        void salin(int jarak, int panjang) throws IOException {
            if (jarak < 1 || jarak > 65536 || jarak > total)
                throw new IOException("Aliran Deflate64 rusak (jarak "
                        + "salinan melebihi data yang sudah keluar).");
            for (int i = 0; i < panjang; i++)
                byteKeluar(jendela[(int) ((total - jarak) & 65535)]
                        & 0xFF);
        }

        void siram() throws IOException {
            if (isiTampung > 0) {
                keluar.write(tampung, 0, isiTampung);
                isiTampung = 0;
            }
        }
    }

    private static Huffman tabelTetapLiteral() throws IOException {
        int[] panjang = new int[288];
        for (int i = 0; i < 144; i++) panjang[i] = 8;
        for (int i = 144; i < 256; i++) panjang[i] = 9;
        for (int i = 256; i < 280; i++) panjang[i] = 7;
        for (int i = 280; i < 288; i++) panjang[i] = 8;
        return new Huffman(panjang, false);
    }

    private static Huffman tabelTetapJarak() throws IOException {
        int[] panjang = new int[32];
        for (int i = 0; i < 32; i++) panjang[i] = 5;
        return new Huffman(panjang, false);
    }

    private static void blokTersimpan(PembacaBit pb, Penulis penulis)
            throws IOException {
        int len = pb.byteBerikut() | (pb.byteBerikut() << 8);
        int nlen = pb.byteBerikut() | (pb.byteBerikut() << 8);
        if (len != (~nlen & 0xFFFF))
            throw new IOException("Aliran Deflate64 rusak (panjang blok "
                    + "tersimpan tidak cocok dengan kebalikannya).");
        for (int i = 0; i < len; i++) penulis.byteKeluar(pb.byteBerikut());
    }

    private static void blokHuffman(PembacaBit pb, Penulis penulis,
            Huffman literal, Huffman jarak) throws IOException {
        while (true) {
            int simbol = literal.dekode(pb);
            if (simbol < 256) {
                penulis.byteKeluar(simbol);
            } else if (simbol == 256) {
                return;
            } else {
                if (simbol > 285)
                    throw new IOException("Aliran Deflate64 rusak (kode "
                            + "panjang " + simbol + ").");
                int i = simbol - 257;
                int panjang = simbol == 285 ? 3 + pb.bit(16)
                        : PANJANG_DASAR[i] + pb.bit(PANJANG_BIT[i]);
                int kodeJarak = jarak.dekode(pb);
                if (kodeJarak > 31)
                    throw new IOException("Aliran Deflate64 rusak (kode "
                            + "jarak " + kodeJarak + ").");
                int jarakSalin = JARAK_DASAR[kodeJarak]
                        + pb.bit(JARAK_BIT[kodeJarak]);
                penulis.salin(jarakSalin, panjang);
            }
        }
    }

    private static void blokDinamis(PembacaBit pb, Penulis penulis)
            throws IOException {
        int hlit = pb.bit(5) + 257;
        int hdist = pb.bit(5) + 1;
        int hclen = pb.bit(4) + 4;
        if (hlit > 286 || hdist > 32)
            throw new IOException("Aliran Deflate64 rusak (jumlah kode "
                    + "dinamis).");
        int[] panjangKode = new int[19];
        for (int i = 0; i < hclen; i++)
            panjangKode[URUTAN_PANJANG[i]] = pb.bit(3);
        Huffman kodePanjang = new Huffman(panjangKode, false);
        int[] panjang = new int[hlit + hdist];
        int i = 0;
        while (i < panjang.length) {
            int simbol = kodePanjang.dekode(pb);
            if (simbol < 16) {
                panjang[i++] = simbol;
            } else if (simbol == 16) {
                if (i == 0)
                    throw new IOException("Aliran Deflate64 rusak "
                            + "(pengulangan panjang tanpa pendahulu).");
                int ulang = 3 + pb.bit(2);
                if (i + ulang > panjang.length)
                    throw new IOException("Aliran Deflate64 rusak "
                            + "(pengulangan panjang berlebih).");
                int nilai = panjang[i - 1];
                while (ulang-- > 0) panjang[i++] = nilai;
            } else if (simbol == 17) {
                int ulang = 3 + pb.bit(3);
                if (i + ulang > panjang.length)
                    throw new IOException("Aliran Deflate64 rusak "
                            + "(pengulangan nol berlebih).");
                i += ulang; // sudah nol
            } else if (simbol == 18) {
                int ulang = 11 + pb.bit(7);
                if (i + ulang > panjang.length)
                    throw new IOException("Aliran Deflate64 rusak "
                            + "(pengulangan nol berlebih).");
                i += ulang;
            } else {
                throw new IOException("Aliran Deflate64 rusak (simbol "
                        + "panjang kode " + simbol + ").");
            }
        }
        if (panjang[256] == 0)
            throw new IOException("Aliran Deflate64 rusak (kode akhir "
                    + "blok tidak ada).");
        int[] panjangLiteral = new int[hlit];
        System.arraycopy(panjang, 0, panjangLiteral, 0, hlit);
        int[] panjangJarak = new int[hdist];
        System.arraycopy(panjang, hlit, panjangJarak, 0, hdist);
        blokHuffman(pb, penulis, new Huffman(panjangLiteral, false),
                new Huffman(panjangJarak, true));
    }

    /**
     * Dekode aliran Deflate64 mentah.
     *
     * @param masuk aliran paket (boleh lebih panjang dari aliran
     *        deflate-nya; sisa byte bantalan tidak dibaca)
     * @param ukuranMasuk batas byte yang boleh dibaca dari {@code masuk},
     *        atau -1 bila tidak diketahui
     * @param ukuranKeluar ukuran hasil yang dinyatakan, diperiksa persis,
     *        atau -1 bila tidak diketahui
     * @param keluar tujuan hasil (tidak ditutup, hanya disiram)
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar) throws IOException {
        if (masuk == null || keluar == null)
            throw new IOException("Aliran Deflate64 kosong.");
        PembacaBit pb = new PembacaBit(masuk, ukuranMasuk);
        Penulis penulis = new Penulis(keluar, ukuranKeluar);
        boolean akhir;
        do {
            akhir = pb.bit() == 1;
            int jenis = pb.bit(2);
            if (jenis == 0) {
                blokTersimpan(pb, penulis);
            } else if (jenis == 1) {
                blokHuffman(pb, penulis, tabelTetapLiteral(),
                        tabelTetapJarak());
            } else if (jenis == 2) {
                blokDinamis(pb, penulis);
            } else {
                throw new IOException("Aliran Deflate64 rusak (jenis blok "
                        + "3 dicadangkan).");
            }
        } while (!akhir);
        penulis.siram();
        keluar.flush();
        if (ukuranKeluar >= 0 && penulis.total != ukuranKeluar)
            throw new IOException("Aliran Deflate64 terpotong (keluaran "
                    + penulis.total + " byte, seharusnya "
                    + ukuranKeluar + " byte).");
    }
}
