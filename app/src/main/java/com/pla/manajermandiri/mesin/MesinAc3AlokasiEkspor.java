package com.pla.manajermandiri.mesin;

/**
 * Model alokasi bit AC-3 persis seperti yang dijalankan
 * dekoder: eksponen dipetakan ke PSD log, PSD diintegrasikan
 * per pita 1/6 oktaf dengan log-addition, kurva eksitasi
 * dihitung dengan bocoran cepat/lambat dan kompensasi
 * frekuensi rendah, lalu masker dibandingkan dengan ambang
 * pendengaran. Parameter yang dipakai enkoder tetap:
 * sdcyc 0, fdcyc 0, sgain 3, dbpbc 0, floor 7, fgain 7.
 * Tabel pita/ambang/log-addition/bap adalah konstanta baku
 * format AC-3; ketepatannya dibuktikan dengan dekode ffmpeg
 * (mantissa yang ditulis menurut bap ini sejajar persis,
 * termasuk bitrate di bawah 384 kbps dan lebar pita penuh).
 */
final class MesinAc3AlokasiEkspor {
    private MesinAc3AlokasiEkspor() {}

    /** Bin awal tiap pita kritis, ditambah bin akhir 253. */
    static final int[] AWAL_PITA = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14,
            15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27,
            28, 31, 34, 37, 40, 43, 46, 49, 55, 61, 67, 73, 79,
            85, 97, 109, 121, 133, 157, 181, 205, 229, 253};
    /** Ambang pendengaran per laju (48/44,1/32 kHz) dan pita. */
    private static final int[][] HTH = {
            {0x4d0, 0x4d0, 0x440, 0x400, 0x3e0, 0x3c0, 0x3b0,
             0x3b0, 0x3a0, 0x3a0, 0x3a0, 0x3a0, 0x3a0, 0x390,
             0x390, 0x390, 0x380, 0x380, 0x370, 0x370, 0x360,
             0x360, 0x350, 0x350, 0x340, 0x340, 0x330, 0x320,
             0x310, 0x300, 0x2f0, 0x2f0, 0x2f0, 0x2f0, 0x300,
             0x310, 0x340, 0x390, 0x3e0, 0x420, 0x460, 0x490,
             0x4a0, 0x460, 0x440, 0x440, 0x520, 0x800, 0x840,
             0x840},
            {0x4f0, 0x4f0, 0x460, 0x410, 0x3e0, 0x3d0, 0x3c0,
             0x3b0, 0x3b0, 0x3a0, 0x3a0, 0x3a0, 0x3a0, 0x3a0,
             0x390, 0x390, 0x390, 0x380, 0x380, 0x380, 0x370,
             0x370, 0x360, 0x360, 0x350, 0x350, 0x340, 0x340,
             0x320, 0x310, 0x300, 0x2f0, 0x2f0, 0x2f0, 0x2f0,
             0x300, 0x320, 0x350, 0x390, 0x3e0, 0x420, 0x450,
             0x4a0, 0x490, 0x460, 0x440, 0x480, 0x630, 0x840,
             0x840},
            {0x580, 0x580, 0x4b0, 0x450, 0x420, 0x3f0, 0x3e0,
             0x3d0, 0x3c0, 0x3b0, 0x3b0, 0x3b0, 0x3a0, 0x3a0,
             0x3a0, 0x3a0, 0x3a0, 0x3a0, 0x3a0, 0x3a0, 0x390,
             0x390, 0x390, 0x390, 0x380, 0x380, 0x380, 0x370,
             0x360, 0x350, 0x340, 0x330, 0x320, 0x310, 0x300,
             0x2f0, 0x2f0, 0x2f0, 0x300, 0x310, 0x330, 0x350,
             0x3c0, 0x410, 0x470, 0x4a0, 0x460, 0x440, 0x450,
             0x4e0}};
    /** Tabel log-addition baku format. */
    private static final int[] LATAB = {
            0x40, 0x3f, 0x3e, 0x3d, 0x3c, 0x3b, 0x3a, 0x39, 0x38, 0x37,
            0x36, 0x35, 0x34, 0x34, 0x33, 0x32, 0x31, 0x30, 0x2f, 0x2f,
            0x2e, 0x2d, 0x2c, 0x2c, 0x2b, 0x2a, 0x29, 0x29, 0x28, 0x27,
            0x26, 0x26, 0x25, 0x24, 0x24, 0x23, 0x23, 0x22, 0x21, 0x21,
            0x20, 0x20, 0x1f, 0x1e, 0x1e, 0x1d, 0x1d, 0x1c, 0x1c, 0x1b,
            0x1b, 0x1a, 0x1a, 0x19, 0x19, 0x18, 0x18, 0x17, 0x17, 0x16,
            0x16, 0x15, 0x15, 0x15, 0x14, 0x14, 0x13, 0x13, 0x13, 0x12,
            0x12, 0x12, 0x11, 0x11, 0x11, 0x10, 0x10, 0x10, 0x0f, 0x0f,
            0x0f, 0x0e, 0x0e, 0x0e, 0x0d, 0x0d, 0x0d, 0x0d, 0x0c, 0x0c,
            0x0c, 0x0c, 0x0b, 0x0b, 0x0b, 0x0b, 0x0a, 0x0a, 0x0a, 0x0a,
            0x0a, 0x09, 0x09, 0x09, 0x09, 0x09, 0x08, 0x08, 0x08, 0x08,
            0x08, 0x08, 0x07, 0x07, 0x07, 0x07, 0x07, 0x07, 0x06, 0x06,
            0x06, 0x06, 0x06, 0x06, 0x06, 0x06, 0x05, 0x05, 0x05, 0x05,
            0x05, 0x05, 0x05, 0x05, 0x04, 0x04, 0x04, 0x04, 0x04, 0x04,
            0x04, 0x04, 0x04, 0x04, 0x04, 0x03, 0x03, 0x03, 0x03, 0x03,
            0x03, 0x03, 0x03, 0x03, 0x03, 0x03, 0x03, 0x03, 0x03, 0x02,
            0x02, 0x02, 0x02, 0x02, 0x02, 0x02, 0x02, 0x02, 0x02, 0x02,
            0x02, 0x02, 0x02, 0x02, 0x02, 0x02, 0x02, 0x02, 0x01, 0x01,
            0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01,
            0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01,
            0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0};
    /** Tabel penunjuk alokasi bit baku format. */
    private static final int[] BAPTAB = {
            0, 1, 1, 1, 1, 1, 2, 2, 3, 3, 3, 4, 4, 5, 5, 6,
            6, 6, 6, 7, 7, 7, 7, 8, 8, 8, 8, 9, 9, 9, 9, 10,
            10, 10, 10, 11, 11, 11, 11, 12, 12, 12, 12, 13, 13,
            13, 13, 14, 14, 14, 14, 14, 14, 14, 14, 15, 15, 15,
            15, 15, 15, 15, 15, 15};
    /** Bit mantissa per bap (bap berkelompok dihitung terpisah). */
    static final int[] BIT_BAP = {0, 0, 0, 3, 0, 4, 5, 6, 7, 8,
            9, 10, 11, 12, 14, 16};

    private static int logAdd(int a, int b) {
        int c = a - b;
        int alamat = Math.min(Math.abs(c) >> 1, 255);
        return (c >= 0 ? a : b) + LATAB[alamat];
    }

    private static int lowcomp(int a, int b0, int b1, int bin) {
        if (bin < 7) {
            if (b0 + 256 == b1) a = 384;
            else if (b0 > b1) a = Math.max(0, a - 64);
        } else if (bin < 20) {
            if (b0 + 256 == b1) a = 320;
            else if (b0 > b1) a = Math.max(0, a - 64);
        } else {
            a = Math.max(0, a - 128);
        }
        return a;
    }

    /**
     * Kurva masker per pita untuk eksponen 253 bin, dengan
     * parameter tetap enkoder ini. Masker pita di bawah lebar
     * pita mana pun tidak bergantung lebar pita itu selama
     * batasnya sejajar awal pita, jadi satu perhitungan ini
     * dipakai untuk semua calon lebar pita.
     */
    static int[] masker(int[] exp, int idxFs) {
        int[] psd = new int[253];
        for (int i = 0; i < 253; i++) psd[i] = 3072 - (exp[i] << 7);
        int[] bndpsd = new int[50];
        for (int pita = 0; pita < 50; pita++) {
            int nilai = psd[AWAL_PITA[pita]];
            for (int i = AWAL_PITA[pita] + 1;
                 i < AWAL_PITA[pita + 1]; i++)
                nilai = logAdd(nilai, psd[i]);
            bndpsd[pita] = nilai;
        }
        int fgain = 1024, sgain = 1040;
        int[] excite = new int[50];
        int low = 0;
        low = lowcomp(low, bndpsd[0], bndpsd[1], 0);
        excite[0] = bndpsd[0] - fgain - low;
        low = lowcomp(low, bndpsd[1], bndpsd[2], 1);
        excite[1] = bndpsd[1] - fgain - low;
        int begin = 7;
        int fastleak = 0, slowleak = 0;
        for (int bin = 2; bin < 7; bin++) {
            low = lowcomp(low, bndpsd[bin], bndpsd[bin + 1], bin);
            fastleak = bndpsd[bin] - fgain;
            slowleak = bndpsd[bin] - sgain;
            excite[bin] = fastleak - low;
            if (bndpsd[bin] <= bndpsd[bin + 1]) {
                begin = bin + 1;
                break;
            }
        }
        for (int bin = begin; bin < Math.min(50, 22); bin++) {
            low = lowcomp(low, bndpsd[bin],
                    bndpsd[Math.min(49, bin + 1)], bin);
            fastleak -= 63;
            fastleak = Math.max(fastleak, bndpsd[bin] - fgain);
            slowleak -= 15;
            slowleak = Math.max(slowleak, bndpsd[bin] - sgain);
            excite[bin] = Math.max(fastleak - low, slowleak);
        }
        for (int bin = Math.max(begin, 22); bin < 50; bin++) {
            fastleak -= 63;
            fastleak = Math.max(fastleak, bndpsd[bin] - fgain);
            slowleak -= 15;
            slowleak = Math.max(slowleak, bndpsd[bin] - sgain);
            excite[bin] = Math.max(fastleak, slowleak);
        }
        int[] mask = new int[50];
        for (int bin = 0; bin < 50; bin++)
            mask[bin] = Math.max(excite[bin], HTH[idxFs][bin]);
        return mask;
    }

    /**
     * Bap per bin dari masker, eksponen, dan offset SNR
     * ((csnroffst-15)<<4 + fsnroffst) << 2. Floor tetap -2048.
     */
    static int[] bap(int[] mask, int[] exp, int akhir,
                     int snroffset) {
        return bap(mask, exp, akhir, snroffset, null);
    }

    /** Bap dengan penyesuaian masker delta per pita (satuan
     *  PSD, 128 = 6 dB) dari delta bit allocation. */
    static int[] bap(int[] mask, int[] exp, int akhir,
                     int snroffset, int[] deltaMask) {
        int[] hasil = new int[akhir];
        int pita = 0;
        for (int i = 0; i < akhir; i++) {
            while (i >= AWAL_PITA[pita + 1]) pita++;
            int m = mask[pita] + (deltaMask == null ? 0
                    : deltaMask[pita]) - snroffset + 2048;
            if (m < 0) m = 0;
            m = (m & 0x1FE0) - 2048;
            int alamat = ((3072 - (exp[i] << 7)) - m) >> 5;
            alamat = Math.max(0, Math.min(63, alamat));
            hasil[i] = BAPTAB[alamat];
        }
        return hasil;
    }

    /** Total bit mantissa satu blok untuk bap kedua kanal. */
    static int bitMantissa(int[][] bapBlok) {
        int total = 0;
        int[] hitung = new int[16];
        for (int[] perKanal : bapBlok)
            for (int b : perKanal) {
                hitung[b]++;
                total += BIT_BAP[b];
            }
        total += (hitung[1] + 2) / 3 * 5;
        total += (hitung[2] + 2) / 3 * 7;
        total += (hitung[4] + 1) / 2 * 7;
        return total;
    }
    private static final int[] LEVEL = {0, 3, 5, 7, 11, 15};

    /** Kode mantissa; nilai hasil kuantisasi ditulis ke nilai[0]. */
    static int kodeMantissa(double koef, int exp, int bap,
                                    double[] nilai) {
        // Tanda mantissa berlawanan MDCT (terbukti ffmpeg).
        double m = -koef * Math.pow(2, exp);
        if (bap == 0) { nilai[0] = 0; return 0; }
        if (bap <= 5) {
            int level = LEVEL[bap];
            double langkah = 2.0 / level;
            int kode = (int) Math.round(m / langkah)
                    + (level - 1) / 2;
            kode = Math.max(0, Math.min(level - 1, kode));
            nilai[0] = (kode - (level - 1) / 2) * langkah;
            return kode;
        }
        int bit = BIT_BAP[bap];
        int skala = 1 << (bit - 1);
        long v = Math.round(m * skala);
        v = Math.max(-skala, Math.min(skala - 1, v));
        nilai[0] = v / (double) skala;
        return (int) (v & ((1 << bit) - 1));
    }

    /** Tulis mantissa satu blok, grup bap 1/2/4 lintas kanal. */
    static void tulisMantissa(MesinEksporBantu.BitMsb w, double[][] koef,
                                      int[][] exp, int[][] bapBlok,
                                      int akhir) {
        int[][] kode = new int[2][akhir];
        double[] nilai = new double[1];
        for (int ch = 0; ch < 2; ch++)
            for (int k = 0; k < akhir; k++)
                kode[ch][k] = kodeMantissa(koef[ch][k], exp[ch][k],
                        bapBlok[ch][k], nilai);
        // Kode grup ditulis di posisi mantissa pertama grupnya.
        int[][] grupKode = new int[2][akhir];
        int[][] grupBit = new int[2][akhir];
        for (int bap : new int[]{1, 2, 4}) {
            int ukuran = bap == 4 ? 2 : 3;
            int nol = (LEVEL[bap] - 1) / 2;
            int[] antre = new int[ukuran];
            int isi = 0, chAwal = 0, kAwal = 0;
            for (int ch = 0; ch < 2; ch++)
                for (int k = 0; k < akhir; k++) {
                    if (bapBlok[ch][k] != bap) continue;
                    if (isi == 0) { chAwal = ch; kAwal = k; }
                    antre[isi++] = kode[ch][k];
                    if (isi == ukuran) {
                        grupKode[chAwal][kAwal] = gabungGrup(
                                bap, antre);
                        grupBit[chAwal][kAwal] = bap == 1 ? 5 : 7;
                        isi = 0;
                    }
                }
            if (isi > 0) {
                while (isi < ukuran) antre[isi++] = nol;
                grupKode[chAwal][kAwal] = gabungGrup(bap, antre);
                grupBit[chAwal][kAwal] = bap == 1 ? 5 : 7;
            }
        }
        for (int ch = 0; ch < 2; ch++)
            for (int k = 0; k < akhir; k++) {
                int bap = bapBlok[ch][k];
                if (bap == 1 || bap == 2 || bap == 4) {
                    if (grupBit[ch][k] > 0)
                        w.tulis(grupKode[ch][k], grupBit[ch][k]);
                } else if (bap > 0) {
                    w.tulis(kode[ch][k],
                            BIT_BAP[bap]);
                }
            }
    }

    private static int gabungGrup(int bap, int[] a) {
        if (bap == 1) return 9 * a[0] + 3 * a[1] + a[2];
        if (bap == 2) return 25 * a[0] + 5 * a[1] + a[2];
        return 11 * a[0] + a[1];
    }
    /** CRC-16 polinom 0x8005, awal 0, MSB dulu, tanpa syncword. */
    private static int crc(byte[] b, int awalByte, int akhirByte) {
        int reg = 0;
        for (int i = awalByte; i < akhirByte; i++)
            for (int bit = 7; bit >= 0; bit--) {
                int masuk = ((b[i] >> bit) & 1)
                        ^ ((reg >> 15) & 1);
                reg = ((reg << 1) & 0xFFFF)
                        ^ (masuk != 0 ? 0x8005 : 0);
            }
        return reg;
    }

    /**
     * Isi crc1 agar register nol sesudah 5/8 frame dan crc2 agar
     * nol di akhir frame, lewat penyelesaian linear GF(2).
     */
    static void isiCrc(byte[] b) {
        int kata = b.length / 2;
        int batas58 = ((kata >> 1) + (kata >> 3)) * 2;
        int crc1 = pecahkan(b, 2, 2, batas58);
        b[2] = (byte) (crc1 >> 8);
        b[3] = (byte) crc1;
        int crc2 = pecahkan(b, b.length - 2, 2, b.length);
        b[b.length - 2] = (byte) (crc2 >> 8);
        b[b.length - 1] = (byte) crc2;
    }

    /** Cari 16 bit di posisi pos agar CRC [awal,akhir) nol. */
    private static int pecahkan(byte[] b, int pos, int awal,
                                int akhir) {
        b[pos] = 0; b[pos + 1] = 0;
        int dasar = crc(b, awal, akhir);
        int[] kolom = new int[16];
        for (int i = 0; i < 16; i++) {
            b[pos] = (byte) ((1 << i) >> 8);
            b[pos + 1] = (byte) (1 << i);
            kolom[i] = crc(b, awal, akhir) ^ dasar;
        }
        b[pos] = 0; b[pos + 1] = 0;
        // Eliminasi Gauss GF(2): jumlah x_i*kolom[i] = dasar.
        int[] baris = new int[16];
        for (int r = 0; r < 16; r++) {
            for (int i = 0; i < 16; i++)
                if (((kolom[i] >> r) & 1) != 0) baris[r] |= 1 << i;
            if (((dasar >> r) & 1) != 0) baris[r] |= 1 << 16;
        }
        int[] pivot = new int[16];
        java.util.Arrays.fill(pivot, -1);
        int r = 0;
        for (int c = 0; c < 16 && r < 16; c++) {
            int pilih = -1;
            for (int i = r; i < 16; i++)
                if (((baris[i] >> c) & 1) != 0) { pilih = i; break; }
            if (pilih < 0) continue;
            int t = baris[r]; baris[r] = baris[pilih];
            baris[pilih] = t;
            pivot[c] = r;
            for (int i = 0; i < 16; i++)
                if (i != r && ((baris[i] >> c) & 1) != 0)
                    baris[i] ^= baris[r];
            r++;
        }
        int hasil = 0;
        for (int c = 0; c < 16; c++)
            if (pivot[c] >= 0 && ((baris[pivot[c]] >> 16) & 1) != 0)
                hasil |= 1 << c;
        return hasil;
    }
}
