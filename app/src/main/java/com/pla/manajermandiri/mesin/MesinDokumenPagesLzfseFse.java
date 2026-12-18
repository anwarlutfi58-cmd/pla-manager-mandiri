package com.pla.manajermandiri.mesin;

/**
 * Dekoder blok FSE LZFSE bvx1/bvx2 tulisan sendiri.
 * Empat aliran tANS: panjang literal L (20 simbol/64
 * keadaan), panjang match M (20/64), jarak D (64/256), dan
 * literal (256/1024, empat keadaan berselang-seling).
 * Payload literal dan LMD terpisah; aliran bit dibaca dari
 * akhir payload ke awal, bit paling berarti dulu dalam tiap
 * byte, melewati bit bantalan di puncak byte terakhir
 * sebanyak -bits. Nilai L/M/D adalah basis simbol ditambah
 * bit ekstra; bit keadaan berada di bagian atas bidang yang
 * ditarik, bit nilai di bagian bawahnya. Eksekusi triplet:
 * salin L literal, lalu salin M byte dari jarak D (D=0
 * memakai jarak sebelumnya). Literal bantalan penutup
 * (jumlah literal dibulatkan ke kelipatan empat) tidak
 * dikeluarkan. Terbukti byte-per-byte lawan encoder LZFSE
 * nyata pada fixture uji.
 */
final class MesinDokumenPagesLzfseFse {
    private MesinDokumenPagesLzfseFse() {}

    private static final int[] BIT_L = bitNilai(16, 2, 3, 5, 8);
    private static final int[] BIT_M = bitNilai(16, 3, 5, 8, 11);
    private static final int[] BIT_D = bitJarak();

    private static int[] bitNilai(int nol, int... ekor) {
        int[] b = new int[nol + ekor.length];
        System.arraycopy(ekor, 0, b, nol, ekor.length);
        return b;
    }

    private static int[] bitJarak() {
        int[] b = new int[64];
        for (int s = 4; s < 64; s++) b[s] = 1 + (s - 4) / 4;
        return b;
    }

    private static int[] basis(int[] bit) {
        int[] hasil = new int[bit.length];
        int nilai = 0;
        for (int i = 0; i < bit.length; i++) {
            hasil[i] = nilai;
            nilai += 1 << bit[i];
        }
        return hasil;
    }

    /** Aliran bit mundur: byte terakhir ke pertama, MSB dulu. */
    private static final class Aliran {
        private final byte[] data;
        private final int mulai;
        private int indeksByte;
        private int indeksBit;

        Aliran(byte[] data, int mulai, int panjang, int bits) {
            this.data = data;
            this.mulai = mulai;
            this.indeksByte = mulai + panjang - 1;
            this.indeksBit = 7 + bits;
        }

        int tarik(int n) {
            int nilai = 0;
            for (int i = 0; i < n; i++) {
                int bit = 0;
                if (indeksByte >= mulai)
                    bit = (data[indeksByte] >> indeksBit) & 1;
                nilai = (nilai << 1) | bit;
                if (--indeksBit < 0) {
                    indeksBit = 7;
                    indeksByte--;
                }
            }
            return nilai;
        }
    }

    /** Tabel nilai: [keadaan] = {bitKeadaan, bitNilai, delta, basis}. */
    private static int[][] tabelNilai(int[] freq, int keadaan,
                                      int[] bit) throws Exception {
        int[] basis = basis(bit);
        int[][] tabel = new int[keadaan][];
        int s = 0;
        int clzKeadaan = Integer.numberOfLeadingZeros(keadaan);
        for (int simbol = 0; simbol < freq.length; simbol++) {
            int f = freq[simbol];
            if (f == 0) continue;
            int k = Integer.numberOfLeadingZeros(f) - clzKeadaan;
            int j0 = ((2 * keadaan) >> k) - f;
            for (int j = 0; j < f; j++) {
                if (s >= keadaan) throw rusak();
                if (j < j0)
                    tabel[s++] = new int[]{k, bit[simbol],
                            ((f + j) << k) - keadaan, basis[simbol]};
                else
                    tabel[s++] = new int[]{k - 1, bit[simbol],
                            (j - j0) << (k - 1), basis[simbol]};
            }
        }
        if (s != keadaan) throw rusak();
        return tabel;
    }

    /** Tabel literal: [keadaan] = {bitKeadaan, simbol, delta}. */
    private static int[][] tabelLiteral(int[] freq)
            throws Exception {
        int[][] tabel = new int[1024][];
        int s = 0;
        int clzKeadaan = Integer.numberOfLeadingZeros(1024);
        for (int simbol = 0; simbol < 256; simbol++) {
            int f = freq[simbol];
            if (f == 0) continue;
            int k = Integer.numberOfLeadingZeros(f) - clzKeadaan;
            int j0 = ((2 * 1024) >> k) - f;
            for (int j = 0; j < f; j++) {
                if (s >= 1024) throw rusak();
                if (j < j0)
                    tabel[s++] = new int[]{k, simbol,
                            ((f + j) << k) - 1024};
                else
                    tabel[s++] = new int[]{k - 1, simbol,
                            (j - j0) << (k - 1)};
            }
        }
        if (s != 1024) throw rusak();
        return tabel;
    }

    private static Exception rusak() {
        return new Exception("tabel frekuensi FSE LZFSE rusak");
    }

    private static long u32le(byte[] d, int i) {
        return (d[i] & 0xFFL) | ((d[i + 1] & 0xFFL) << 8)
                | ((d[i + 2] & 0xFFL) << 16)
                | ((d[i + 3] & 0xFFL) << 24);
    }

    private static long u64le(byte[] d, int i) {
        return u32le(d, i) | (u32le(d, i + 4) << 32);
    }

    private static int u16le(byte[] d, int i) {
        return (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8);
    }

    /**
     * Dekode satu blok bvx1/bvx2 yang mulai di offset mulai
     * (tepat sesudah magic). Mengembalikan {byteTerpakai,
     * hasil...} tidak dipakai; hasil ditulis ke keluar dan
     * nilai kembali adalah jumlah byte blok termasuk magic.
     */
    static int dekodeBlok(byte[] data, int mulai, boolean v2,
                          java.io.ByteArrayOutputStream keluar)
            throws Exception {
        int nRaw, nLiteral, nMatch, nLiteralPayload, nLmdPayload;
        int bitLiteral, bitLmd;
        int[] keadaanLiteral = new int[4];
        int[] keadaanLmd = new int[3];
        int[] freq = new int[360];
        int ukuranKepala;
        if (v2) {
            if (mulai + 28 > data.length) throw terpotong();
            nRaw = (int) u32le(data, mulai);
            long v0 = u64le(data, mulai + 4);
            long v1 = u64le(data, mulai + 12);
            long v2f = u64le(data, mulai + 20);
            nLiteral = (int) (v0 & 0xFFFFF);
            nLiteralPayload = (int) ((v0 >> 20) & 0xFFFFF);
            nMatch = (int) ((v0 >> 40) & 0xFFFFF);
            bitLiteral = (int) (v0 >> 60) - 7;
            for (int i = 0; i < 4; i++)
                keadaanLiteral[i] = (int) ((v1 >> (10 * i)) & 0x3FF);
            nLmdPayload = (int) ((v1 >> 40) & 0xFFFFF);
            bitLmd = (int) (v1 >> 60) - 7;
            ukuranKepala = (int) (v2f & 0xFFFFFFFFL);
            keadaanLmd[0] = (int) ((v2f >> 32) & 0x3FF);
            keadaanLmd[1] = (int) ((v2f >> 42) & 0x3FF);
            keadaanLmd[2] = (int) ((v2f >> 52) & 0x3FF);
            if (ukuranKepala < 32
                    || mulai - 4 + ukuranKepala > data.length)
                throw terpotong();
            bacaFreqV2(data, mulai + 28,
                    mulai - 4 + ukuranKepala, freq);
        } else {
            ukuranKepala = 772;
            if (mulai - 4 + ukuranKepala > data.length)
                throw terpotong();
            nRaw = (int) u32le(data, mulai);
            nLiteral = (int) u32le(data, mulai + 8);
            nMatch = (int) u32le(data, mulai + 12);
            nLiteralPayload = (int) u32le(data, mulai + 16);
            nLmdPayload = (int) u32le(data, mulai + 20);
            bitLiteral = (int) u32le(data, mulai + 24);
            for (int i = 0; i < 4; i++)
                keadaanLiteral[i] = u16le(data, mulai + 28 + 2 * i);
            bitLmd = (int) u32le(data, mulai + 36);
            for (int i = 0; i < 3; i++)
                keadaanLmd[i] = u16le(data, mulai + 40 + 2 * i);
            for (int i = 0; i < 360; i++)
                freq[i] = u16le(data, mulai + 46 + 2 * i);
        }
        int payload = mulai - 4 + ukuranKepala;
        if (nRaw < 0 || nRaw > 128 * 1024 * 1024
                || nLiteral < 0 || nMatch < 0
                || nLiteralPayload < 0 || nLmdPayload < 0
                || payload + nLiteralPayload + nLmdPayload
                > data.length
                || bitLiteral < -7 || bitLiteral > 0
                || bitLmd < -7 || bitLmd > 0)
            throw terpotong();
        byte[] hasil = dekodeIsi(data, payload, nRaw, nLiteral,
                nMatch, nLiteralPayload, nLmdPayload, bitLiteral,
                bitLmd, keadaanLiteral, keadaanLmd, freq);
        keluar.write(hasil, 0, hasil.length);
        return ukuranKepala + nLiteralPayload + nLmdPayload;
    }

    private static Exception terpotong() {
        return new Exception("blok LZFSE FSE terpotong/rusak");
    }

    /** Frekuensi bvx2: 360 nilai berkode bit dari LSB. */
    private static void bacaFreqV2(byte[] data, int mulai,
                                   int akhir, int[] freq)
            throws Exception {
        int[] nbitsTabel = {2, 3, 2, 5, 2, 3, 2, 8, 2, 3, 2, 5,
                2, 3, 2, 14, 2, 3, 2, 5, 2, 3, 2, 8,
                2, 3, 2, 5, 2, 3, 2, 14};
        int[] nilaiTabel = {0, 2, 1, 4, 0, 3, 1, -1, 0, 2, 1, 5,
                0, 3, 1, -1, 0, 2, 1, 6, 0, 3, 1, -1,
                0, 2, 1, 7, 0, 3, 1, -1};
        long accum = 0;
        int accumBit = 0;
        int pos = mulai;
        for (int i = 0; i < 360; i++) {
            while (accumBit < 14 && pos < akhir) {
                accum |= (long) (data[pos++] & 0xFF) << accumBit;
                accumBit += 8;
            }
            int indeks = (int) (accum & 31);
            int nbits = nbitsTabel[indeks];
            int nilai = nilaiTabel[indeks];
            if (nbits == 8) nilai = 8 + (int) ((accum >> 4) & 0xF);
            else if (nbits == 14)
                nilai = 24 + (int) ((accum >> 4) & 0x3FF);
            freq[i] = nilai;
            accum >>= nbits;
            accumBit -= nbits;
        }
        if (pos != akhir || accumBit < 0 || accumBit >= 8)
            throw rusak();
    }

    private static byte[] dekodeIsi(byte[] data, int payload,
            int nRaw, int nLiteral, int nMatch,
            int nLiteralPayload, int nLmdPayload, int bitLiteral,
            int bitLmd, int[] keadaanLiteral, int[] keadaanLmd,
            int[] freq) throws Exception {
        int[] freqL = java.util.Arrays.copyOfRange(freq, 0, 20);
        int[] freqM = java.util.Arrays.copyOfRange(freq, 20, 40);
        int[] freqD = java.util.Arrays.copyOfRange(freq, 40, 104);
        int[] freqU = java.util.Arrays.copyOfRange(freq, 104, 360);
        int[][] tabelL = tabelNilai(freqL, 64, BIT_L);
        int[][] tabelM = tabelNilai(freqM, 64, BIT_M);
        int[][] tabelD = tabelNilai(freqD, 256, BIT_D);
        int[][] tabelU = tabelLiteral(freqU);
        // Literal: empat keadaan berselang-seling per kelompok 4.
        byte[] literal = new byte[nLiteral];
        Aliran aliranLiteral = new Aliran(data, payload,
                nLiteralPayload, bitLiteral);
        int[] keadaan = keadaanLiteral.clone();
        for (int i = 0; i + 4 <= nLiteral; i += 4) {
            for (int j = 0; j < 4; j++) {
                if (keadaan[j] < 0 || keadaan[j] >= 1024)
                    throw rusak();
                int[] e = tabelU[keadaan[j]];
                keadaan[j] = e[2] + aliranLiteral.tarik(e[0]);
                literal[i + j] = (byte) e[1];
            }
        }
        // Triplet LMD lalu eksekusi salinan.
        Aliran aliranLmd = new Aliran(data,
                payload + nLiteralPayload, nLmdPayload, bitLmd);
        int[][][] tabel = {tabelL, tabelM, tabelD};
        int[] keadaanLmdKini = keadaanLmd.clone();
        byte[] hasil = new byte[nRaw];
        int keluar = 0;
        int posLiteral = 0;
        int jarakSebelumnya = 0;
        for (int m = 0; m < nMatch; m++) {
            int[] nilai = new int[3];
            for (int t = 0; t < 3; t++) {
                int batas = t == 2 ? 256 : 64;
                if (keadaanLmdKini[t] < 0
                        || keadaanLmdKini[t] >= batas) throw rusak();
                int[] e = tabel[t][keadaanLmdKini[t]];
                int bidang = aliranLmd.tarik(e[0] + e[1]);
                keadaanLmdKini[t] = e[2] + (bidang >> e[1]);
                nilai[t] = e[3] + (e[1] == 0 ? 0
                        : bidang & ((1 << e[1]) - 1));
            }
            int panjangLiteral = nilai[0];
            int panjangMatch = nilai[1];
            int jarak = nilai[2];
            if (posLiteral + panjangLiteral > nLiteral
                    || keluar + panjangLiteral > nRaw)
                throw rusak();
            System.arraycopy(literal, posLiteral, hasil, keluar,
                    panjangLiteral);
            posLiteral += panjangLiteral;
            keluar += panjangLiteral;
            if (jarak == 0) jarak = jarakSebelumnya;
            else jarakSebelumnya = jarak;
            if (panjangMatch > 0) {
                if (jarak <= 0 || jarak > keluar
                        || keluar + panjangMatch > nRaw)
                    throw rusak();
                for (int k = 0; k < panjangMatch; k++) {
                    hasil[keluar] = hasil[keluar - jarak];
                    keluar++;
                }
            }
        }
        if (keluar != nRaw) throw rusak();
        return hasil;
    }
}
