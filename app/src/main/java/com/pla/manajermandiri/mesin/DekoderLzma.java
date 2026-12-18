package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

// ================= Decoder LZMA (tulisan sendiri) =================

/**
 * Decoder LZMA1 dari spesifikasi format: range coder dengan
 * model probabilitas adaptif 11 bit, literal (termasuk literal
 * cocok sesudah match), match baru dengan slot posisi, dan rep
 * match (pendek/panjang, rep0..rep3). Kamus adalah jendela
 * geser yang tumbuh seperlunya sampai batas ukuran kamus.
 * Dipakai untuk penyandi LZMA 7z dan potongan LZMA di LZMA2
 * (keadaan/probabilitas/kamus bisa diatur ulang per potongan).
 */
final class DekoderLzma {
    private static final int JUMLAH_KEADAAN = 12;
    private static final int KEADAAN_PANJANG_POSISI = 4;
    private static final int BIT_SLOT_POSISI = 6;
    private static final int INDEKS_MODEL_POSISI_AWAL = 4;
    private static final int INDEKS_MODEL_POSISI_AKHIR = 14;
    private static final int BIT_PENYELARAS = 4;

    private InputStream masuk;
    OutputStream keluar; // diganti Arsip7zLzma seperlunya
    private int lc;
    private int lp;
    private int pb;
    private int topengPosisi;
    private int topengLiteralPosisi;

    private long batasKamus;
    private byte[] jendela = new byte[0];
    private long totalKeluar; // sejak kamus diatur ulang
    private int byteTerakhir;
    private final byte[] bufKeluar = new byte[65536];
    private int bufPos;

    private int rentang;
    private int kode;
    private int byteNolEkstra;

    private int keadaan;
    private int rep0;
    private int rep1;
    private int rep2;
    private int rep3;

    private int[] probLiteral;
    private final int[] probCocok = new int[JUMLAH_KEADAAN << 4];
    private final int[] probRep = new int[JUMLAH_KEADAAN];
    private final int[] probRepG0 = new int[JUMLAH_KEADAAN];
    private final int[] probRepG1 = new int[JUMLAH_KEADAAN];
    private final int[] probRepG2 = new int[JUMLAH_KEADAAN];
    private final int[] probRepPanjang = new int[JUMLAH_KEADAAN << 4];
    private final int[][] probSlotPosisi =
            new int[KEADAAN_PANJANG_POSISI][1 << BIT_SLOT_POSISI];
    private final int[] probPosisiKhusus = new int[128];
    private final int[] probPenyelaras = new int[1 << BIT_PENYELARAS];
    private final PengkodePanjang panjangMatch = new PengkodePanjang();
    private final PengkodePanjang panjangRep = new PengkodePanjang();

    static final class PengkodePanjang {
        int pilihan;
        int pilihan2;
        final int[][] rendah = new int[16][8];
        final int[][] tengah = new int[16][8];
        final int[] tinggi = new int[256];

        void aturUlang() {
            pilihan = pilihan2 = 1024;
            for (int i = 0; i < 16; i++) {
                java.util.Arrays.fill(rendah[i], 1024);
                java.util.Arrays.fill(tengah[i], 1024);
            }
            java.util.Arrays.fill(tinggi, 1024);
        }
    }

    void aturSifat(int lc, int lp, int pb) throws IOException {
        if (lc < 0 || lc > 4 || lp < 0 || lp > 4 || lc + lp > 4
                || pb < 0 || pb > 4)
            throw new IOException("Sifat LZMA tidak sah (lc=" + lc
                    + " lp=" + lp + " pb=" + pb + ").");
        this.lc = lc;
        this.lp = lp;
        this.pb = pb;
        topengPosisi = (1 << pb) - 1;
        topengLiteralPosisi = (1 << lp) - 1;
        probLiteral = new int[0x300 << (lc + lp)];
    }

    void aturKamus(long ukuranKamus) {
        batasKamus = Math.max(1L << 20,
                Math.min(ukuranKamus, 1L << 28));
    }

    void aturUlangKamus() {
        totalKeluar = 0;
        byteTerakhir = 0;
    }

    void aturUlangKeadaan() {
        keadaan = 0;
        rep0 = rep1 = rep2 = rep3 = 0;
    }

    void aturUlangProbabilitas() {
        java.util.Arrays.fill(probLiteral, 1024);
        java.util.Arrays.fill(probCocok, 1024);
        java.util.Arrays.fill(probRep, 1024);
        java.util.Arrays.fill(probRepG0, 1024);
        java.util.Arrays.fill(probRepG1, 1024);
        java.util.Arrays.fill(probRepG2, 1024);
        java.util.Arrays.fill(probRepPanjang, 1024);
        for (int i = 0; i < KEADAAN_PANJANG_POSISI; i++)
            java.util.Arrays.fill(probSlotPosisi[i], 1024);
        java.util.Arrays.fill(probPosisiKhusus, 1024);
        java.util.Arrays.fill(probPenyelaras, 1024);
        panjangMatch.aturUlang();
        panjangRep.aturUlang();
    }

    /** Mulai aliran LZMA baru: range coder diisi 5 byte pertama. */
    void mulaiAliran(InputStream masuk, OutputStream keluar)
            throws IOException {
        this.masuk = masuk;
        this.keluar = keluar;
        rentang = 0xFFFFFFFF;
        kode = 0;
        byteNolEkstra = 0;
        for (int i = 0; i < 5; i++)
            kode = (kode << 8) | bacaByteMasukan();
    }

    private int bacaByteMasukan() throws IOException {
        int b = masuk.read();
        if (b < 0) {
            // Encoder menulis byte siram di akhir; sedikit byte nol
            // tambahan wajar, lebih dari itu aliran terpotong.
            if (++byteNolEkstra > 8)
                throw new IOException("Aliran LZMA terpotong.");
            return 0;
        }
        return b;
    }

    private int dekodeBit(int[] prob, int indeks) throws IOException {
        int p = prob[indeks];
        int batas = (rentang >>> 11) * p;
        int bit;
        if (Integer.compareUnsigned(kode, batas) < 0) {
            rentang = batas;
            prob[indeks] = p + ((2048 - p) >> 5);
            bit = 0;
        } else {
            kode -= batas;
            rentang -= batas;
            prob[indeks] = p - (p >> 5);
            bit = 1;
        }
        if ((rentang & 0xFF000000) == 0) {
            rentang <<= 8;
            kode = (kode << 8) | bacaByteMasukan();
        }
        return bit;
    }

    private int dekodeBitLangsung(int jumlahBit) throws IOException {
        int nilai = 0;
        for (int i = 0; i < jumlahBit; i++) {
            rentang >>>= 1;
            nilai <<= 1;
            if (Integer.compareUnsigned(kode, rentang) >= 0) {
                kode -= rentang;
                nilai |= 1;
            }
            if ((rentang & 0xFF000000) == 0) {
                rentang <<= 8;
                kode = (kode << 8) | bacaByteMasukan();
            }
        }
        return nilai;
    }

    /** Pohon bit biasa (literal/panjang): hasil 0..(1<<bit)-1. */
    private int dekodePohon(int[] prob, int geser, int jumlahBit)
            throws IOException {
        int m = 1;
        for (int i = 0; i < jumlahBit; i++)
            m = (m << 1) | dekodeBit(prob, geser + m);
        return m - (1 << jumlahBit);
    }

    /** Pohon bit terbalik (jarak): bit pertama adalah bit terendah. */
    private int dekodePohonTerbalik(int[] prob, int geser, int jumlahBit)
            throws IOException {
        int m = 1;
        int nilai = 0;
        for (int i = 0; i < jumlahBit; i++) {
            int bit = dekodeBit(prob, geser + m);
            m = (m << 1) | bit;
            nilai |= bit << i;
        }
        return nilai;
    }

    private int dekodePanjang(PengkodePanjang pengkode, int keadaanPosisi)
            throws IOException {
        // Pilihan tunggal disimpan di larik kecil agar bisa diubah.
        int[] bungkus = {pengkode.pilihan};
        int bit = dekodeBit(bungkus, 0);
        pengkode.pilihan = bungkus[0];
        if (bit == 0)
            return dekodePohon(pengkode.rendah[keadaanPosisi], 0, 3);
        bungkus[0] = pengkode.pilihan2;
        bit = dekodeBit(bungkus, 0);
        pengkode.pilihan2 = bungkus[0];
        if (bit == 0)
            return 8 + dekodePohon(pengkode.tengah[keadaanPosisi], 0, 3);
        return 16 + dekodePohon(pengkode.tinggi, 0, 8);
    }

    private void tulisByte(int b) throws IOException {
        if (totalKeluar >= jendela.length
                && jendela.length < batasKamus) {
            int baru = (int) Math.min(batasKamus,
                    Math.max(1 << 16, jendela.length * 2L));
            byte[] tumbuh = new byte[baru];
            System.arraycopy(jendela, 0, tumbuh, 0, jendela.length);
            jendela = tumbuh;
        }
        if (jendela.length > 0)
            jendela[(int) (totalKeluar % jendela.length)] = (byte) b;
        totalKeluar++;
        byteTerakhir = b;
        bufKeluar[bufPos++] = (byte) b;
        if (bufPos == bufKeluar.length) siram();
    }

    /** Tulis byte mentah (potongan tak terkompresi LZMA2). */
    void tulisMentah(byte[] b, int off, int len) throws IOException {
        for (int i = 0; i < len; i++) tulisByte(b[off + i] & 0xFF);
    }

    private int byteKamus(int jarakMinusSatu) throws IOException {
        long jarak = (long) jarakMinusSatu + 1;
        if (jarak > totalKeluar || jarak > jendela.length)
            throw new IOException("Aliran LZMA rusak (jarak match "
                    + jarak + " melebihi kamus).");
        return jendela[(int) ((totalKeluar - jarak)
                % jendela.length)] & 0xFF;
    }

    void siram() throws IOException {
        if (bufPos > 0) {
            keluar.write(bufKeluar, 0, bufPos);
            bufPos = 0;
        }
    }

    /**
     * Dekode sampai {@code ukuranBongkar} byte dihasilkan atau
     * penanda akhir aliran ditemui. Mengembalikan jumlah byte
     * yang dihasilkan pada panggilan ini.
     */
    long dekode(long ukuranBongkar) throws IOException {
        long awal = totalKeluar;
        while (totalKeluar - awal < ukuranBongkar) {
            int keadaanPosisi = (int) (totalKeluar & topengPosisi);
            if (dekodeBit(probCocok,
                    (keadaan << 4) + keadaanPosisi) == 0) {
                // Literal
                int konteks = (int) ((totalKeluar
                        & topengLiteralPosisi) << lc)
                        + (lc == 0 ? 0 : byteTerakhir >> (8 - lc));
                int geser = 0x300 * konteks;
                int simbol;
                if (keadaan >= 7) {
                    // Literal cocok: bit dibandingkan byte match.
                    int byteCocok = byteKamus(rep0);
                    simbol = 1;
                    while (true) {
                        int bitCocok = (byteCocok >> 7) & 1;
                        byteCocok <<= 1;
                        int bit = dekodeBit(probLiteral,
                                geser + 0x100 + (bitCocok << 8) + simbol);
                        simbol = (simbol << 1) | bit;
                        if (bitCocok != bit) break;
                        if (simbol >= 0x100) break;
                    }
                    while (simbol < 0x100)
                        simbol = (simbol << 1)
                                | dekodeBit(probLiteral, geser + simbol);
                    simbol -= 0x100;
                } else {
                    simbol = dekodePohon(probLiteral, geser, 8);
                }
                tulisByte(simbol);
                if (keadaan < 4) keadaan = 0;
                else if (keadaan < 10) keadaan -= 3;
                else keadaan -= 6;
                continue;
            }
            // Match: bit IsRep dulu, baru panjang dengan pengkode
            // panjang yang sesuai (RepLen untuk rep, Len untuk baru).
            int panjang;
            if (dekodeBit(probRep, keadaan) == 1) {
                // Rep match
                if (dekodeBit(probRepG0, keadaan) == 0) {
                    if (dekodeBit(probRepPanjang,
                            (keadaan << 4) + keadaanPosisi) == 0) {
                        // Rep pendek: satu byte dari rep0.
                        keadaan = keadaan < 7 ? 9 : 11;
                        tulisByte(byteKamus(rep0));
                        continue;
                    }
                    // rep0 tetap
                } else {
                    int jarak;
                    if (dekodeBit(probRepG1, keadaan) == 0) {
                        jarak = rep1;
                    } else {
                        if (dekodeBit(probRepG2, keadaan) == 0) {
                            jarak = rep2;
                        } else {
                            jarak = rep3;
                            rep3 = rep2;
                        }
                        rep2 = rep1;
                    }
                    rep1 = rep0;
                    rep0 = jarak;
                }
                panjang = dekodePanjang(panjangRep, keadaanPosisi);
                keadaan = keadaan < 7 ? 8 : 11;
            } else {
                // Match baru
                panjang = dekodePanjang(panjangMatch, keadaanPosisi);
                rep3 = rep2;
                rep2 = rep1;
                rep1 = rep0;
                int keadaanPanjang = Math.min(panjang,
                        KEADAAN_PANJANG_POSISI - 1);
                int slot = dekodePohon(
                        probSlotPosisi[keadaanPanjang], 0,
                        BIT_SLOT_POSISI);
                if (slot < INDEKS_MODEL_POSISI_AWAL) {
                    rep0 = slot;
                } else {
                    int bitLangsung = (slot >> 1) - 1;
                    rep0 = (2 | (slot & 1)) << bitLangsung;
                    if (slot >= INDEKS_MODEL_POSISI_AKHIR) {
                        rep0 += dekodeBitLangsung(
                                bitLangsung - BIT_PENYELARAS)
                                << BIT_PENYELARAS;
                        rep0 += dekodePohonTerbalik(probPenyelaras, 0,
                                BIT_PENYELARAS);
                        if (rep0 == -1) { // 0xFFFFFFFF: penanda akhir
                            siram();
                            return totalKeluar - awal;
                        }
                    } else {
                        rep0 += dekodePohonTerbalik(probPosisiKhusus,
                                rep0 - slot, bitLangsung);
                    }
                }
                keadaan = keadaan < 7 ? 7 : 10;
            }
            panjang += 2; // panjang match minimum
            if (panjang > ukuranBongkar - (totalKeluar - awal))
                throw new IOException("Aliran LZMA rusak (match "
                        + "melebihi ukuran bongkar).");
            for (int i = 0; i < panjang; i++)
                tulisByte(byteKamus(rep0));
        }
        siram();
        return totalKeluar - awal;
    }
}
