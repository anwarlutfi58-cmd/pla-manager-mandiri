package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Dekoder BZip2 tulisan sendiri dari nol untuk penyandi 7z BZip2
 * (id 04 02 02): aliran bzip2 utuh termasuk kepala "BZh[1-9]",
 * banyak blok/aliran, CRC blok dan gabungan diperiksa. Blok acak
 * (randomised) bzip2 sangat lama (sebelum 0.9.5) juga dibuka:
 * bit terendah byte RLE1 yang dibalik encoder pada jarak tabel
 * baku dibalik kembali di sini (lihat TabelAcakBzip2).
 */
public final class MesinBzip2 {

    private MesinBzip2() {
    }

    private static final long AJAIB_BLOK = 0x314159265359L;
    private static final long AJAIB_AKHIR = 0x177245385090L;

    // Tabel CRC-32 MSB-dulu (polinom 0x04C11DB7), dibangun saat muat.
    private static final int[] TABEL_CRC = buatTabelCrc();

    private static int[] buatTabelCrc() {
        int[] tabel = new int[256];
        for (int i = 0; i < 256; i++) {
            int crc = i << 24;
            for (int k = 0; k < 8; k++)
                crc = (crc & 0x80000000) != 0
                        ? (crc << 1) ^ 0x04C11DB7 : crc << 1;
            tabel[i] = crc;
        }
        return tabel;
    }

    /** Pembaca bit MSB-dulu dari aliran masuk terbatas. */
    private static final class PembacaBit {
        private final InputStream masuk;
        private long sisaMasuk; // -1 bila tidak diketahui
        private int tampung;
        private int jumlahBit;
        private int intip = -2; // byte berikutnya yang sudah dibaca

        PembacaBit(InputStream masuk, long ukuranMasuk) {
            this.masuk = masuk;
            this.sisaMasuk = ukuranMasuk;
        }

        private int byteMentah() throws IOException {
            if (intip != -2) {
                int b = intip;
                intip = -2;
                return b;
            }
            if (sisaMasuk == 0) return -1;
            int b = masuk.read();
            if (b >= 0 && sisaMasuk > 0) sisaMasuk--;
            return b;
        }

        boolean adaByteLagi() throws IOException {
            sejajarByte();
            if (intip == -2) intip = byteMentah();
            return intip >= 0;
        }

        void sejajarByte() {
            jumlahBit = 0;
            tampung = 0;
        }

        int bit() throws IOException {
            if (jumlahBit == 0) {
                int b = byteMentah();
                if (b < 0)
                    throw new IOException("Aliran BZip2 terpotong.");
                tampung = b;
                jumlahBit = 8;
            }
            jumlahBit--;
            return (tampung >>> jumlahBit) & 1;
        }

        int bit(int n) throws IOException {
            int hasil = 0;
            for (int i = 0; i < n; i++) hasil = (hasil << 1) | bit();
            return hasil;
        }

        long bit48() throws IOException {
            long hasil = 0;
            for (int i = 0; i < 6; i++) hasil = (hasil << 8) | bit(8);
            return hasil;
        }
    }

    /** Tabel Huffman kanonis bzip2 (panjang kode 1..20). */
    private static final class Huffman {
        private final int[] batas = new int[21];
        private final int[] dasar = new int[21];
        private final int[] perm;
        private final int panjangMin;
        private final int panjangMaks;

        Huffman(int[] panjang) throws IOException {
            int min = 20;
            int maks = 0;
            int[] jumlah = new int[21];
            for (int p : panjang) {
                if (p < 1 || p > 20)
                    throw new IOException("Aliran BZip2 rusak "
                            + "(panjang kode Huffman).");
                jumlah[p]++;
                if (p < min) min = p;
                if (p > maks) maks = p;
            }
            panjangMin = min;
            panjangMaks = maks;
            // Periksa tidak kelebihan kode (Kraft).
            int sisa = 1;
            for (int len = 1; len <= 20; len++) {
                sisa <<= 1;
                sisa -= jumlah[len];
                if (sisa < 0)
                    throw new IOException("Aliran BZip2 rusak "
                            + "(kode Huffman kelebihan).");
            }
            perm = new int[panjang.length];
            int isi = 0;
            for (int len = 1; len <= 20; len++)
                for (int s = 0; s < panjang.length; s++)
                    if (panjang[s] == len) perm[isi++] = s;
            int kode = 0;
            int indeks = 0;
            for (int len = 1; len <= 20; len++) {
                kode += jumlah[len];
                batas[len] = kode - 1;
                // dasar: perm[nilaiKode - dasar[len]] memberi simbol,
                // kode pertama panjang ini mulai di perm[indeks].
                dasar[len] = (kode - jumlah[len]) - indeks;
                indeks += jumlah[len];
                kode <<= 1;
            }
        }

        int dekode(PembacaBit pb) throws IOException {
            int len = panjangMin;
            int kode = pb.bit(len);
            while (kode > batas[len]) {
                if (len >= panjangMaks)
                    throw new IOException("Aliran BZip2 rusak "
                            + "(kode Huffman).");
                kode = (kode << 1) | pb.bit();
                len++;
            }
            int indeks = kode - dasar[len];
            if (indeks < 0 || indeks >= perm.length)
                throw new IOException("Aliran BZip2 rusak "
                        + "(kode Huffman).");
            return perm[indeks];
        }
    }

    /** Penulis keluaran berpenyangga dengan CRC blok dan batas ukuran. */
    private static final class Penulis {
        private final OutputStream keluar;
        private final long ukuranKeluar;
        private final byte[] tampung = new byte[8192];
        private int isi;
        long total;
        int crcBlok;

        Penulis(OutputStream keluar, long ukuranKeluar) {
            this.keluar = keluar;
            this.ukuranKeluar = ukuranKeluar;
        }

        void mulaiBlok() {
            crcBlok = 0xFFFFFFFF;
        }

        void byteKeluar(int b) throws IOException {
            if (ukuranKeluar >= 0 && total >= ukuranKeluar)
                throw new IOException("Aliran BZip2 rusak (keluaran "
                        + "melebihi ukuran yang dinyatakan).");
            crcBlok = (crcBlok << 8)
                    ^ TABEL_CRC[((crcBlok >>> 24) ^ b) & 0xFF];
            tampung[isi++] = (byte) b;
            total++;
            if (isi == tampung.length) siram();
        }

        void siram() throws IOException {
            if (isi > 0) {
                keluar.write(tampung, 0, isi);
                isi = 0;
            }
        }
    }

    /**
     * Dekode aliran BZip2 utuh. ukuranMasuk/ukuranKeluar -1 bila
     * tidak diketahui; ukuranKeluar diperiksa persis. Keluar tidak
     * ditutup, hanya disiram.
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar) throws IOException {
        if (masuk == null || keluar == null)
            throw new IOException("Aliran BZip2 kosong.");
        if (ukuranMasuk == 0) {
            if (ukuranKeluar > 0)
                throw new IOException("Aliran BZip2 terpotong.");
            return;
        }
        PembacaBit pb = new PembacaBit(masuk, ukuranMasuk);
        Penulis penulis = new Penulis(keluar, ukuranKeluar);
        boolean aliranPertama = true;
        while (aliranPertama
                || (ukuranKeluar < 0 ? pb.adaByteLagi()
                        : penulis.total < ukuranKeluar)) {
            aliranPertama = false;
            dekodeSatuAliran(pb, penulis);
            pb.sejajarByte();
            if (ukuranKeluar >= 0 && penulis.total >= ukuranKeluar)
                break;
        }
        penulis.siram();
        keluar.flush();
        if (ukuranKeluar >= 0 && penulis.total != ukuranKeluar)
            throw new IOException("Aliran BZip2 terpotong (keluaran "
                    + penulis.total + " byte, seharusnya "
                    + ukuranKeluar + " byte).");
    }

    private static void dekodeSatuAliran(PembacaBit pb, Penulis penulis)
            throws IOException {
        // Kepala "BZh" + digit ukuran blok 1..9.
        if (pb.bit(8) != 'B' || pb.bit(8) != 'Z' || pb.bit(8) != 'h')
            throw new IOException("Aliran BZip2 rusak (kepala bukan BZh).");
        int digit = pb.bit(8) - '0';
        if (digit < 1 || digit > 9)
            throw new IOException("Aliran BZip2 rusak (ukuran blok).");
        int kapasitas = digit * 100000;
        byte[] blok = new byte[kapasitas];
        int crcGabungan = 0;
        while (true) {
            long ajaib = pb.bit48();
            if (ajaib == AJAIB_AKHIR) {
                int crcTersimpan = pb.bit(32);
                if (crcTersimpan != crcGabungan)
                    throw new IOException("CRC gabungan BZip2 tidak "
                            + "cocok; aliran rusak.");
                return;
            }
            if (ajaib != AJAIB_BLOK)
                throw new IOException("Aliran BZip2 rusak (tanda blok).");
            int crcBlokTersimpan = pb.bit(32);
            boolean acak = pb.bit() != 0;
            int asalPtr = pb.bit(24);
            int nBlok = dekodeIsiBlok(pb, blok, kapasitas);
            if (asalPtr < 0 || asalPtr >= Math.max(1, nBlok)
                    || (nBlok == 0 && asalPtr != 0))
                throw new IOException("Aliran BZip2 rusak (penunjuk "
                        + "asal blok).");
            penulis.mulaiBlok();
            keluarkanBlok(blok, nBlok, asalPtr, acak, penulis);
            int crcBlok = ~penulis.crcBlok;
            if (crcBlok != crcBlokTersimpan)
                throw new IOException("CRC blok BZip2 tidak cocok; "
                        + "aliran rusak.");
            crcGabungan = Integer.rotateLeft(crcGabungan, 1) ^ crcBlok;
        }
    }

    /** Dekode Huffman+MTF+RLE2 satu blok ke {@code blok}; hasil panjangnya. */
    private static int dekodeIsiBlok(PembacaBit pb, byte[] blok,
            int kapasitas) throws IOException {
        boolean[] dipakai16 = new boolean[16];
        for (int i = 0; i < 16; i++) dipakai16[i] = pb.bit() == 1;
        boolean[] dipakai = new boolean[256];
        int nDipakai = 0;
        for (int i = 0; i < 16; i++) {
            if (!dipakai16[i]) continue;
            for (int j = 0; j < 16; j++) {
                if (pb.bit() == 1) {
                    dipakai[i * 16 + j] = true;
                    nDipakai++;
                }
            }
        }
        if (nDipakai == 0)
            throw new IOException("Aliran BZip2 rusak (byte dipakai).");
        int ukuranAbjad = nDipakai + 2;
        int akhirBlok = nDipakai + 1;
        int nGrup = pb.bit(3);
        if (nGrup < 2 || nGrup > 6)
            throw new IOException("Aliran BZip2 rusak (grup Huffman).");
        int nPemilih = pb.bit(15);
        if (nPemilih < 1 || nPemilih > 18002)
            throw new IOException("Aliran BZip2 rusak (jumlah pemilih).");
        int[] pemilih = new int[nPemilih];
        int[] mtfGrup = new int[nGrup];
        for (int i = 0; i < nGrup; i++) mtfGrup[i] = i;
        for (int i = 0; i < nPemilih; i++) {
            int j = 0;
            while (pb.bit() == 1) {
                j++;
                if (j >= nGrup)
                    throw new IOException("Aliran BZip2 rusak "
                            + "(pemilih grup).");
            }
            int grup = mtfGrup[j];
            for (int k = j; k > 0; k--) mtfGrup[k] = mtfGrup[k - 1];
            mtfGrup[0] = grup;
            pemilih[i] = grup;
        }
        Huffman[] tabel = new Huffman[nGrup];
        for (int g = 0; g < nGrup; g++) {
            int[] panjang = new int[ukuranAbjad];
            int kini = pb.bit(5);
            for (int s = 0; s < ukuranAbjad; s++) {
                while (pb.bit() == 1) {
                    kini += pb.bit() == 0 ? 1 : -1;
                    if (kini < 1 || kini > 20)
                        throw new IOException("Aliran BZip2 rusak "
                                + "(panjang kode Huffman).");
                }
                panjang[s] = kini;
            }
            tabel[g] = new Huffman(panjang);
        }
        // Daftar MTF byte yang dipakai, urut naik.
        byte[] mtf = new byte[256];
        int isiMtf = 0;
        for (int i = 0; i < 256; i++)
            if (dipakai[i]) mtf[isiMtf++] = (byte) i;
        int nBlok = 0;
        int indeksPemilih = 0;
        int sisaGrup = 0;
        Huffman kini = null;
        long ulangan = 0;
        long pengali = 1;
        while (true) {
            if (sisaGrup == 0) {
                if (indeksPemilih >= nPemilih)
                    throw new IOException("Aliran BZip2 rusak (pemilih "
                            + "habis sebelum akhir blok).");
                kini = tabel[pemilih[indeksPemilih++]];
                sisaGrup = 50;
            }
            sisaGrup--;
            int simbol = kini.dekode(pb);
            if (simbol == akhirBlok) break;
            if (simbol == 0 || simbol == 1) { // RUNA / RUNB
                ulangan += (simbol == 0 ? 1 : 2) * pengali;
                pengali <<= 1;
                if (ulangan > kapasitas)
                    throw new IOException("Aliran BZip2 rusak "
                            + "(ulangan melebihi ukuran blok).");
                continue;
            }
            if (ulangan > 0) {
                nBlok = tulisUlangan(blok, nBlok, kapasitas, mtf[0],
                        ulangan);
                ulangan = 0;
                pengali = 1;
            }
            int indeks = simbol - 1;
            if (indeks < 1 || indeks >= nDipakai)
                throw new IOException("Aliran BZip2 rusak (simbol "
                        + simbol + ").");
            byte b = mtf[indeks];
            for (int k = indeks; k > 0; k--) mtf[k] = mtf[k - 1];
            mtf[0] = b;
            if (nBlok >= kapasitas)
                throw new IOException("Aliran BZip2 rusak (blok "
                        + "melebihi ukuran yang dinyatakan).");
            blok[nBlok++] = b;
        }
        if (ulangan > 0)
            nBlok = tulisUlangan(blok, nBlok, kapasitas, mtf[0],
                    ulangan);
        return nBlok;
    }

    private static int tulisUlangan(byte[] blok, int nBlok,
            int kapasitas, byte b, long ulangan) throws IOException {
        if (ulangan > kapasitas - nBlok)
            throw new IOException("Aliran BZip2 rusak (blok melebihi "
                    + "ukuran yang dinyatakan).");
        for (long i = 0; i < ulangan; i++) blok[nBlok++] = b;
        return nBlok;
    }

    /**
     * Balik kembali bit terendah yang dibalik blok acak lama:
     * penghitung mulai 0 per blok, mengambil jarak tabel
     * berikutnya (melilit sesudah entri terakhir) tiap habis,
     * dan byte dibalik saat penghitung sesudah dikurangi
     * menjadi 1. Byte jumlah RLE1 ikut dihitung.
     */
    private static void balikBitAcak(byte[] hasil, int nBlok) {
        int hitungMundur = 0;
        int posisiTabel = 0;
        for (int i = 0; i < nBlok; i++) {
            if (hitungMundur == 0) {
                hitungMundur = TabelAcakBzip2.JARAK[posisiTabel];
                posisiTabel = (posisiTabel + 1)
                        % TabelAcakBzip2.JARAK.length;
            }
            if (--hitungMundur == 1) hasil[i] ^= 1;
        }
    }

    /** Balik BWT lalu buka RLE1, tulis ke penulis. */
    private static void keluarkanBlok(byte[] blok, int nBlok, int asalPtr,
            boolean acak, Penulis penulis) throws IOException {
        if (nBlok == 0) return;
        // next[i] = baris yang rotasinya mulai satu byte lebih awal.
        int[] hitung = new int[256];
        for (int i = 0; i < nBlok; i++) hitung[blok[i] & 0xFF]++;
        int[] awal = new int[256];
        int jumlah = 0;
        for (int c = 0; c < 256; c++) {
            awal[c] = jumlah;
            jumlah += hitung[c];
        }
        int[] berikut = new int[nBlok];
        for (int i = 0; i < nBlok; i++)
            berikut[i] = awal[blok[i] & 0xFF]++;
        // Susun hasil RLE1: posisi n-2..0 dari rantai, terakhir L[asal].
        byte[] hasil = new byte[nBlok];
        int baris = asalPtr;
        for (int k = nBlok - 2; k >= 0; k--) {
            baris = berikut[baris];
            hasil[k] = blok[baris];
        }
        hasil[nBlok - 1] = blok[asalPtr];
        if (acak) balikBitAcak(hasil, nBlok);
        // Buka RLE1: 4 byte sama diikuti byte jumlah tambahan.
        int byteUlang = -1;
        int panjangUlang = 0;
        for (int i = 0; i < nBlok; i++) {
            int b = hasil[i] & 0xFF;
            if (panjangUlang == 4) {
                for (int k = 0; k < b; k++)
                    penulis.byteKeluar(byteUlang);
                byteUlang = -1;
                panjangUlang = 0;
                continue;
            }
            penulis.byteKeluar(b);
            if (b == byteUlang) {
                panjangUlang++;
            } else {
                byteUlang = b;
                panjangUlang = 1;
            }
        }
        if (panjangUlang == 4)
            throw new IOException("Aliran BZip2 rusak (ulangan RLE "
                    + "tanpa byte jumlah).");
    }
}
