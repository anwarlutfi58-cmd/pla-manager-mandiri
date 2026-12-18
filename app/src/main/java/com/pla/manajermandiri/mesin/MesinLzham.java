package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * Dekoder LZHAM tulisan sendiri dari nol, untuk penyandi 7z
 * LZHAM (id 04 F7 10 01). Nol pustaka orang lain.
 *
 * Aliran LZHAM adalah rangkaian blok 2 bit: 0 sinkronisasi
 * (atur ulang laju/semua tabel, sejajar byte, penanda 0000 FFFF),
 * 1 terkompresi, 2 mentah (panjang 24 bit + byte periksa XOR,
 * sejajar byte, byte apa adanya), 3 akhir (sejajar byte lalu
 * Adler-32 hasil 32 bit). Blok terkompresi dimulai arithmetic
 * coder (4 byte nilai awal) dan 2 bit jenis flush; isinya
 * simbol LZ dengan keadaan 0..11: bit "match" dari arithmetic
 * coder adaptif per keadaan, literal Huffman adaptif (keadaan
 * 7..11 literal delta: simbol di-XOR byte pada jarak match
 * terakhir), match ulang (rep0 satu byte / rep0 / rep1 / rep2 /
 * rep3) dengan panjang dari tabel Huffman, dan match biasa
 * dengan simbol utama (2 simbol khusus akhir blok dan reset
 * keadaan sebagian, selebihnya slot jarak gaya LZX dan kelas
 * panjang 2..9; panjang 9 dilanjutkan tabel panjang besar,
 * 258 berarti panjang raksasa berkode awalan). Bit ekstra jarak
 * dibaca mentah, 4 bit terbawahnya lewat tabel Huffman bila
 * bit ekstranya 3 atau lebih.
 *
 * Sifat penyandi 7z 5 byte: versi (0x10), log2 ukuran kamus
 * (0 berarti 26), level, bendera enkoder, dan byte kelima:
 * 0 berarti table update-rate bawaan (8), 1..20 menyatakan
 * update-rate non-bawaan aliran itu (interval maksimum dan
 * laju adaptasi tabel Huffman mengikuti tabel update-rate
 * LZHAM), di atas 20 ditolak. Level dan bendera tidak
 * mengubah format dekode. Seed delta tidak dinyatakan sifat:
 * byte seed disediakan pemanggil (kamus pilihan format
 * "LZHAM" di folder 7z) dan menjadi riwayat awal; aliran
 * yang merujuk seed tanpa seed disediakan melempar
 * PerluKamusException format "LZHAM".
 */
public final class MesinLzham {
    private MesinLzham() {}

    private static final int[] SLOT_PER_DICT = {
            30, 32, 34, 36, 38, 40, 42, 44, 46, 48, 50, 52, 54,
            58, 66};
    private static final int[] KEADAAN_LITERAL_BERIKUT = {
            0, 0, 0, 0, 1, 2, 3, 4, 5, 6, 4, 5};
    private static final int[] DASAR_RAKSASA = {
            258, 514, 1538, 5634};
    private static final int[] BIT_RAKSASA = {8, 10, 12, 16};

    /** Tabel update-rate LZHAM 1..20: {interval maks, laju}. */
    private static final int[][] UPDATE_RATE = {
            {4, 32}, {5, 33}, {6, 34}, {7, 35}, {8, 36},
            {16, 48}, {32, 72}, {64, 64}, {98, 80}, {128, 96},
            {192, 112}, {256, 128}, {512, 160}, {1024, 192},
            {2048, 224}, {2048, 256}, {2048, 288}, {2048, 320},
            {2048, 352}, {2048, 384}};

    /** Keadaan model satu aliran LZHAM. */
    private static final class Keadaan {
        final LzhamHuffman literal;
        final LzhamHuffman delta;
        final LzhamHuffman utama;
        final LzhamHuffman[] panjangRep;
        final LzhamHuffman[] panjangBesar;
        final LzhamHuffman lsbJarak;
        final int[] probMatch = new int[12];
        final int[] probRep = new int[12];
        final int[] probRep0 = new int[12];
        final int[] probRep0Satu = new int[12];
        final int[] probRep1 = new int[12];
        final int[] probRep2 = new int[12];
        final long[] riwayatJarak = {1, 1, 1, 1};
        int keadaan;

        Keadaan(int jumlahSlot, int updateRate) {
            int[] atur = UPDATE_RATE[updateRate - 1];
            literal = new LzhamHuffman(256, atur[0], atur[1]);
            delta = new LzhamHuffman(256, atur[0], atur[1]);
            utama = new LzhamHuffman(2 + (jumlahSlot - 1) * 8,
                    atur[0], atur[1]);
            panjangRep = new LzhamHuffman[]{
                    new LzhamHuffman(257, atur[0], atur[1]),
                    new LzhamHuffman(257, atur[0], atur[1])};
            panjangBesar = new LzhamHuffman[]{
                    new LzhamHuffman(250, atur[0], atur[1]),
                    new LzhamHuffman(250, atur[0], atur[1])};
            lsbJarak = new LzhamHuffman(16, atur[0], atur[1]);
            resetArith();
        }

        void resetArith() {
            for (int[] prob : new int[][]{probMatch, probRep,
                    probRep0, probRep0Satu, probRep1, probRep2})
                Arrays.fill(prob, 1024);
        }

        void resetSemua() {
            literal.reset();
            delta.reset();
            utama.reset();
            for (LzhamHuffman tabel : panjangRep) tabel.reset();
            for (LzhamHuffman tabel : panjangBesar) tabel.reset();
            lsbJarak.reset();
            resetArith();
        }

        void resetLaju() {
            literal.resetLaju();
            delta.resetLaju();
            utama.resetLaju();
            for (LzhamHuffman tabel : panjangRep) tabel.resetLaju();
            for (LzhamHuffman tabel : panjangBesar)
                tabel.resetLaju();
            lsbJarak.resetLaju();
        }

        void geserRiwayat(long jarakBaru) {
            riwayatJarak[3] = riwayatJarak[2];
            riwayatJarak[2] = riwayatJarak[1];
            riwayatJarak[1] = riwayatJarak[0];
            riwayatJarak[0] = jarakBaru;
        }
    }

    /**
     * Dekode aliran LZHAM penyandi 7z. {@code sifat} 5 byte
     * seperti di atas; ukuran masuk/keluar -1 bila tidak
     * diketahui, selain itu diperiksa persis. Aliran tidak
     * ditutup; keluaran hanya disiram.
     */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar, byte[] sifat)
            throws IOException {
        dekode(masuk, ukuranMasuk, ukuranKeluar, keluar, sifat,
                null);
    }

    /** Sama seperti di atas, dengan seed delta pilihan. */
    public static void dekode(InputStream masuk, long ukuranMasuk,
            long ukuranKeluar, OutputStream keluar, byte[] sifat,
            byte[] seed) throws IOException {
        if (sifat == null || sifat.length != 5)
            throw new IOException("Arsip 7z rusak (sifat LZHAM "
                    + (sifat == null ? 0 : sifat.length)
                    + " byte, seharusnya 5).");
        if ((sifat[0] & 0xFF) != 0x10)
            throw new IOException("Versi sifat LZHAM "
                    + (sifat[0] & 0xFF) + " belum bisa diekstrak "
                    + "mesin mandiri (yang dikenal versi 16).");
        int dictLog2 = sifat[1] & 0xFF;
        if (dictLog2 == 0) dictLog2 = 26;
        int updateRate = sifat[4] & 0xFF;
        if (updateRate > 20)
            throw new IOException("Arsip 7z rusak (sifat LZHAM: "
                    + "table update-rate " + updateRate
                    + " di luar 0..20).");
        dekodeDict(masuk, ukuranMasuk, ukuranKeluar, keluar,
                dictLog2, seed, updateRate);
    }

    /** Dekode aliran LZHAM mentah dengan log2 ukuran kamus. */
    public static void dekodeDict(InputStream masuk,
            long ukuranMasuk, long ukuranKeluar,
            OutputStream keluar, int dictLog2) throws IOException {
        dekodeDict(masuk, ukuranMasuk, ukuranKeluar, keluar,
                dictLog2, null, 0);
    }

    /**
     * Dekode aliran LZHAM mentah dengan seed delta (null =
     * tanpa seed; seed menjadi riwayat awal, tidak
     * dikeluarkan) dan table update-rate (0 = bawaan 8,
     * 1..20 non-bawaan).
     */
    public static void dekodeDict(InputStream masuk,
            long ukuranMasuk, long ukuranKeluar,
            OutputStream keluar, int dictLog2, byte[] seed,
            int updateRate) throws IOException {
        if (masuk == null || keluar == null)
            throw new IOException("Aliran LZHAM kosong.");
        if (dictLog2 < 15 || dictLog2 > 29)
            throw new IOException("Ukuran kamus LZHAM 2^" + dictLog2
                    + " di luar jangkauan format (2^15 sampai "
                    + "2^29).");
        if (updateRate < 0 || updateRate > 20)
            throw new IOException("Table update-rate LZHAM "
                    + updateRate + " di luar 0..20.");
        if (seed != null && seed.length > (1L << dictLog2))
            throw new IOException("Seed LZHAM " + seed.length
                    + " byte melebihi ukuran kamus 2^" + dictLog2
                    + ".");
        LzhamBit bit = new LzhamBit(masuk, ukuranMasuk);
        JendelaLzham jendela = new JendelaLzham(keluar,
                ukuranKeluar, 1L << dictLog2, seed);
        Keadaan k = new Keadaan(SLOT_PER_DICT[dictLog2 - 15],
                updateRate == 0 ? 8 : updateRate);
        try {
            boolean selesai = false;
            while (!selesai) {
                int jenisBlok = bit.ambil(2);
                if (jenisBlok == 0) {
                    blokSinkron(bit, k);
                } else if (jenisBlok == 2) {
                    blokMentah(bit, jendela);
                } else if (jenisBlok == 1) {
                    blokTerkompresi(bit, jendela, k);
                } else {
                    bit.sejajarkanByte();
                    long adler = ((long) bit.ambil(16) << 16)
                            | bit.ambil(16);
                    jendela.siram();
                    if (adler != jendela.adler32())
                        throw new IOException("Aliran LZHAM rusak "
                                + "(Adler-32 hasil tidak cocok).");
                    selesai = true;
                }
            }
            if (ukuranKeluar >= 0 && jendela.total() != ukuranKeluar)
                throw new IOException("Aliran LZHAM terpotong "
                        + "(keluaran " + jendela.total()
                        + " byte, seharusnya " + ukuranKeluar
                        + " byte).");
            if (ukuranMasuk >= 0 && bit.sisaBelumTerbaca() > 0)
                throw new IOException("Aliran LZHAM rusak ("
                        + bit.sisaBelumTerbaca() + " byte sisa "
                        + "sesudah blok akhir).");
            keluar.flush();
        } finally {
            jendela.tutup();
        }
    }

    private static void blokSinkron(LzhamBit bit, Keadaan k)
            throws IOException {
        int flush = bit.ambil(2);
        if (flush == 1) k.resetLaju();
        else if (flush == 2) k.resetSemua();
        bit.sejajarkanByte();
        if (bit.ambil(16) != 0 || bit.ambil(16) != 0xFFFF)
            throw new IOException("Aliran LZHAM rusak (penanda "
                    + "blok sinkronisasi tidak cocok).");
    }

    private static void blokMentah(LzhamBit bit,
            JendelaLzham jendela) throws IOException {
        int panjangKurangSatu = bit.ambil(24);
        int periksa = bit.ambil(8);
        int xor = (panjangKurangSatu & 0xFF)
                ^ ((panjangKurangSatu >> 8) & 0xFF)
                ^ ((panjangKurangSatu >> 16) & 0xFF);
        if (periksa != xor)
            throw new IOException("Aliran LZHAM rusak (byte "
                    + "periksa blok mentah tidak cocok).");
        long sisa = (long) panjangKurangSatu + 1;
        bit.sejajarkanByte();
        while (sisa > 0) {
            int b = bit.byteDariPenyangga();
            if (b < 0) break;
            jendela.tulisByte(b);
            sisa--;
        }
        byte[] potong = new byte[8192];
        while (sisa > 0) {
            int n = bit.bacaMentah(potong, 0,
                    (int) Math.min(potong.length, sisa));
            if (n < 0)
                throw new IOException("Aliran LZHAM terpotong "
                        + "(blok mentah kurang " + sisa + " byte).");
            jendela.tulis(potong, 0, n);
            sisa -= n;
        }
    }

    private static void blokTerkompresi(LzhamBit bit,
            JendelaLzham jendela, Keadaan k) throws IOException {
        bit.mulaiArith();
        Arrays.fill(k.riwayatJarak, 1);
        k.keadaan = 0;
        int flush = bit.ambil(2);
        if (flush == 1) k.resetLaju();
        else if (flush == 2) k.resetSemua();
        while (true) {
            int keadaan = k.keadaan;
            if (bit.bitArith(k.probMatch, keadaan) == 0) {
                int simbol;
                if (keadaan < 7) {
                    simbol = k.literal.dekode(bit);
                } else {
                    simbol = k.delta.dekode(bit)
                            ^ jendela.byteJarak(k.riwayatJarak[0]);
                }
                jendela.tulisByte(simbol);
                k.keadaan = KEADAAN_LITERAL_BERIKUT[keadaan];
                continue;
            }
            int panjang = dekodeMatch(bit, jendela, k);
            if (panjang < 0) break; // simbol akhir blok
            if (panjang == 0) continue; // reset keadaan sebagian
            jendela.salin(k.riwayatJarak[0], panjang);
        }
        bit.sejajarkanByte();
    }

    /**
     * Dekode satu match (keadaan dan riwayat jarak diperbarui);
     * mengembalikan panjangnya, atau -1 untuk akhir blok.
     */
    private static int dekodeMatch(LzhamBit bit,
            JendelaLzham jendela, Keadaan k) throws IOException {
        int keadaan = k.keadaan;
        boolean sesudahMatch = keadaan >= 7;
        if (bit.bitArith(k.probRep, keadaan) == 1) {
            if (bit.bitArith(k.probRep0, keadaan) == 1) {
                if (bit.bitArith(k.probRep0Satu, keadaan) == 1) {
                    k.keadaan = sesudahMatch ? 11 : 9;
                    return 1;
                }
                int panjang = panjangRep(bit, k, sesudahMatch);
                k.keadaan = sesudahMatch ? 11 : 8;
                return panjang;
            }
            int panjang = panjangRep(bit, k, sesudahMatch);
            if (bit.bitArith(k.probRep1, keadaan) == 1) {
                long tukar = k.riwayatJarak[1];
                k.riwayatJarak[1] = k.riwayatJarak[0];
                k.riwayatJarak[0] = tukar;
            } else if (bit.bitArith(k.probRep2, keadaan) == 1) {
                long tukar = k.riwayatJarak[2];
                k.riwayatJarak[2] = k.riwayatJarak[1];
                k.riwayatJarak[1] = k.riwayatJarak[0];
                k.riwayatJarak[0] = tukar;
            } else {
                long tukar = k.riwayatJarak[3];
                k.riwayatJarak[3] = k.riwayatJarak[2];
                k.riwayatJarak[2] = k.riwayatJarak[1];
                k.riwayatJarak[1] = k.riwayatJarak[0];
                k.riwayatJarak[0] = tukar;
            }
            k.keadaan = sesudahMatch ? 11 : 8;
            return panjang;
        }
        int simbol = k.utama.dekode(bit);
        if (simbol == 0) return -1;
        if (simbol == 1) {
            // Reset keadaan sebagian: riwayat dan keadaan awal,
            // tabel tidak diubah; bukan match, lanjutkan blok.
            Arrays.fill(k.riwayatJarak, 1);
            k.keadaan = 0;
            return 0;
        }
        int isi = simbol - 2;
        int panjang = (isi & 7) + 2;
        int slot = (isi >> 3) + 1;
        if (panjang == 9) {
            panjang += k.panjangBesar[sesudahMatch ? 1 : 0]
                    .dekode(bit);
            if (panjang == 258) panjang = panjangRaksasa(bit);
        }
        int jumlahBitEkstra = slot < 4 ? 0
                : Math.min(25, (slot - 2) / 2);
        int ekstra;
        if (jumlahBitEkstra < 3) {
            ekstra = bit.ambil(jumlahBitEkstra);
        } else {
            ekstra = 0;
            if (jumlahBitEkstra > 4)
                ekstra = bit.ambil(jumlahBitEkstra - 4) << 4;
            ekstra += k.lsbJarak.dekode(bit);
        }
        k.geserRiwayat(dasarSlot(slot) + ekstra);
        k.keadaan = sesudahMatch ? 10 : 7;
        return panjang;
    }

    private static int panjangRep(LzhamBit bit, Keadaan k,
            boolean sesudahMatch) throws IOException {
        int panjang = k.panjangRep[sesudahMatch ? 1 : 0].dekode(bit)
                + 2;
        return panjang == 258 ? panjangRaksasa(bit) : panjang;
    }

    /** Panjang raksasa sesudah penanda 258. */
    private static int panjangRaksasa(LzhamBit bit)
            throws IOException {
        int indeks = 0;
        while (indeks < 3 && bit.ambil(1) == 1) indeks++;
        return DASAR_RAKSASA[indeks] + bit.ambil(BIT_RAKSASA[indeks]);
    }

    /** Jarak dasar slot LZX: jumlah 2^bitEkstra slot sebelumnya. */
    private static long dasarSlot(int slot) {
        long dasar = 0;
        for (int i = 0; i < slot; i++) {
            int bitEkstra = i < 4 ? 0 : Math.min(25, (i - 2) / 2);
            dasar += 1L << bitEkstra;
        }
        return dasar;
    }
}
