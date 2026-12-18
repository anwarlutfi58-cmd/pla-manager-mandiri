package com.pla.manajermandiri.mesin;

/**
 * Dekoder bingkai APE 3.80-3.92 tulisan sendiri. Entropinya
 * berubah tiga kali: Rice jendela 64 nilai (sebelum 3.86),
 * Rice overflow (3.86-3.89, di atas 3.88 overflow besar
 * menaikkan k), dan range coder (3.90-3.92, kanal stereo
 * berurutan dengan range coder dimulai ulang di kanal
 * kedua). Prediktornya bentuk lama: cepat satu koefisien
 * di level 1000, selain itu dua tahap adaptif (3 dan 2 tap)
 * didahului filter panjang di level 3000/4000. Aliran
 * stereo bersilang lalu direkonstruksi tengah/selisih.
 * Terbukti CRC cocok dan PCM persis lawan ffmpeg pada
 * bingkai utuh fixture resmi fate-suite mac380/388/389/
 * 391/392 (level 2000 dan 4000). Level 5000 sebelum 3.93
 * memang tidak ada; ditolak pemanggil.
 */
final class MesinApeLama {
    private MesinApeLama() {}

    private static final int[] AWAL_3970 = {0, 14824, 28224, 39348,
            47855, 53994, 58171, 60926, 62682, 63786, 64463, 64878,
            65126, 65276, 65365, 65419, 65450, 65469, 65480, 65487,
            65491, 65493};
    private static final int[] LEBAR_3970 = {14824, 13400, 11124,
            8507, 6139, 4177, 2755, 1756, 1104, 677, 415, 248, 150,
            89, 54, 31, 19, 11, 7, 4, 2};

    /** Pembaca bit MSB-dulu dari aliran yang sudah ditukar. */
    static final class PembacaBit {
        final byte[] data;
        long bitPos;
        boolean galat;
        PembacaBit(byte[] data, long bitPos) {
            this.data = data;
            this.bitPos = bitPos;
        }
        int bit() {
            long bytePos = bitPos / 8;
            int b = bytePos < data.length
                    ? data[(int) bytePos] & 0xFF : 0;
            if (bytePos >= data.length) galat = true;
            int v = (b >> (7 - (int) (bitPos % 8))) & 1;
            bitPos++;
            return v;
        }
        long bit(int jumlah) {
            long v = 0;
            for (int i = 0; i < jumlah; i++) v = (v << 1) | bit();
            return v;
        }
        int unary() {
            int n = 0;
            while (bit() == 0) {
                if (++n > 2_000_000) {
                    galat = true;
                    return n;
                }
            }
            return n;
        }
    }

    private static int tanda(long x) {
        return (int) (((x >> 1) ^ ((x & 1) - 1)) + 1);
    }

    private static int getK(int ksum) {
        return ksum == 0 ? 0
                : 32 - Integer.numberOfLeadingZeros(ksum);
    }

    /** Entropi sebelum 3.86: Rice dengan jendela 64 nilai. */
    private static boolean larik0000(PembacaBit baca, int[] keluar) {
        int jumlah = keluar.length;
        int ksum = 0;
        int i = 0;
        for (; i < Math.min(jumlah, 5); i++) {
            keluar[i] = (int) ((baca.unary() << 10) | baca.bit(10));
            ksum += keluar[i];
        }
        if (jumlah > 5) {
            int k = getK(Integer.divideUnsigned(ksum, 10));
            if (k >= 24) return false;
            for (; i < Math.min(jumlah, 64); i++) {
                keluar[i] = (int) ((baca.unary() << k)
                        | (k == 0 ? 0 : baca.bit(k)));
                ksum += keluar[i];
                k = getK(Integer.divideUnsigned(ksum, (i + 1) * 2));
                if (k >= 24) return false;
            }
        }
        if (jumlah > 64) {
            int k = getK(ksum >>> 7);
            long maks = 1L << (k + 7);
            long min = k == 0 ? 0 : 1L << (k + 6);
            for (; i < jumlah; i++) {
                keluar[i] = (int) ((baca.unary() << k)
                        | (k == 0 ? 0 : baca.bit(k)));
                ksum += keluar[i] - keluar[i - 64];
                while (Integer.toUnsignedLong(ksum) < min) {
                    k--;
                    min = k == 0 ? 0 : min >> 1;
                    maks >>= 1;
                }
                while (Integer.toUnsignedLong(ksum) >= maks) {
                    k++;
                    if (k > 24) return false;
                    maks <<= 1;
                    min = min != 0 ? min << 1 : 128;
                }
            }
        }
        for (i = 0; i < jumlah; i++)
            keluar[i] = tanda(Integer.toUnsignedLong(keluar[i]));
        return !baca.galat;
    }

    /** Keadaan Rice 3.86-3.92 satu kanal. */
    private static final class Rice {
        int k = 10;
        int ksum = 16384;
    }

    private static int nilai3860(PembacaBit baca, Rice rice,
            int versi) {
        int overflow = baca.unary();
        if (versi > 3880) {
            while (overflow >= 16) {
                overflow -= 16;
                rice.k += 4;
            }
        }
        if (rice.k > 32) {
            baca.galat = true;
            return 0;
        }
        long x = rice.k == 0 ? overflow
                : ((long) overflow << rice.k) | baca.bit(rice.k);
        x &= 0xFFFFFFFFL;
        rice.ksum = (int) (rice.ksum + x - ((rice.ksum + 8) >> 4));
        if (rice.ksum < (rice.k != 0 ? 1 << (rice.k + 4) : 0))
            rice.k--;
        else if (rice.ksum >= (1 << (rice.k + 5)) && rice.k < 24)
            rice.k++;
        return tanda(x);
    }

    /** Range coder byte 3.90-3.92. */
    private static final class RangeLama {
        final byte[] data;
        int ptr;
        int buffer;
        long low, range, help;
        boolean galat;
        RangeLama(byte[] data, int ptr) {
            this.data = data;
            this.ptr = ptr;
            mulai();
        }
        void mulai() {
            buffer = ptr < data.length ? data[ptr++] & 0xFF : 0;
            if (ptr > data.length) galat = true;
            low = buffer >> 1;
            range = 128;
        }
        void normalkan() {
            while (range <= (1L << 23)) {
                buffer <<= 8;
                if (ptr < data.length) buffer += data[ptr++] & 0xFF;
                else galat = true;
                low = ((low << 8) | ((buffer >> 1) & 0xFF))
                        & 0xFFFFFFFFL;
                range <<= 8;
            }
        }
        long culShift(int geser) {
            normalkan();
            help = range >> geser;
            if (help == 0) {
                galat = true;
                return 0;
            }
            return low / help;
        }
        void perbarui(long lebar, long awal) {
            low = (low - help * awal) & 0xFFFFFFFFL;
            range = help * lebar;
        }
        long bit(int jumlah) {
            long sym = culShift(jumlah);
            perbarui(1, sym);
            return sym;
        }
        int simbol() {
            long cf = culShift(16);
            if (cf > 65492) {
                perbarui(1, cf);
                if (cf > 65535) galat = true;
                return (int) (cf - 65535 + 63);
            }
            int sym = 0;
            while (AWAL_3970[sym + 1] <= cf) sym++;
            perbarui(LEBAR_3970[sym], AWAL_3970[sym]);
            return sym;
        }
        int nilai(Rice rice, int versi) {
            int overflow = simbol();
            int tmpk;
            if (overflow == 63) {
                tmpk = (int) bit(5);
                overflow = 0;
            } else {
                tmpk = Math.max(0, rice.k - 1);
            }
            long x;
            if (tmpk <= 16 || versi < 3910) {
                if (tmpk > 23) {
                    galat = true;
                    return 0;
                }
                x = tmpk == 0 ? 0 : bit(tmpk);
            } else if (tmpk <= 31) {
                x = bit(16) | (bit(tmpk - 16) << 16);
            } else {
                galat = true;
                return 0;
            }
            x = (x + ((long) overflow << tmpk)) & 0xFFFFFFFFL;
            int lim = rice.k == 0 ? 0 : 1 << (rice.k + 4);
            rice.ksum += (int) ((x + 1) / 2)
                    - ((rice.ksum + 16) >> 5);
            if (rice.ksum < lim) rice.k--;
            else if (rice.ksum >= (1 << (rice.k + 5))
                    && rice.k < 24) rice.k++;
            return tanda(x);
        }
    }

    /** Filter panjang level 3000/4000, adaptasi tanda +-1. */
    private static void filterPanjang(int[] buf, int order,
            int geser) {
        if (order >= buf.length) return;
        int[] koef = new int[order];
        for (int i = order; i < buf.length; i++) {
            int dot = 0;
            int sign = buf[i] < 0 ? 1 : buf[i] > 0 ? -1 : 0;
            for (int j = 0; j < order; j++) {
                int delay = buf[i - order + j];
                dot += delay * koef[j];
                if (sign == 1) koef[j] += (delay >> 31) | 1;
                else if (sign == -1) koef[j] -= (delay >> 31) | 1;
            }
            buf[i] -= dot >> geser;
        }
    }

    /** Filter 8 tap pendahulu level 4000 dari 3.83. */
    private static void filterDelapan(int[] buf, int mulai) {
        int[] delay = new int[8];
        int[] koef = new int[8];
        for (int i = mulai; i < buf.length; i++) {
            int dot = 0;
            int sign = buf[i] < 0 ? 1 : buf[i] > 0 ? -1 : 0;
            for (int j = 7; j >= 0; j--) {
                dot += delay[j] * koef[j];
                koef[j] += ((delay[j] >> 31) | 1) * sign;
            }
            System.arraycopy(delay, 0, delay, 1, 7);
            delay[0] = buf[i];
            buf[i] -= dot >> 9;
        }
    }

    /** Prediktor lama satu aliran (filter 0 atau 1). */
    private static final class PrediktorLama {
        final int[] koefA;
        final int[] koefB = {740, 0};
        int lastA, lastA1, lastA2;
        int filterA, filterB, filterB1;
        PrediktorLama(boolean cepat) {
            koefA = cepat ? new int[]{375} : new int[]{64, 115, 64};
        }
        int cepat(int nilai, int posisi) {
            int hasil;
            if (posisi < 3) {
                hasil = nilai;
                filterA = nilai;
            } else {
                int prediksi = lastA * 2 - lastA1;
                int baru = nilai + ((prediksi * koefA[0]) >> 9);
                if ((nilai ^ prediksi) > 0) koefA[0]++;
                else koefA[0]--;
                filterA += baru;
                hasil = filterA;
                nilai = baru;
            }
            lastA2 = lastA1;
            lastA1 = lastA;
            lastA = nilai;
            return hasil;
        }
        int langkah(int nilai, int posisi, int start, int geser) {
            int lamaLastA = lastA;
            int lamaFilterB = filterB;
            int hasil;
            int baruLastA;
            if (posisi < start) {
                hasil = nilai + filterA;
                baruLastA = nilai;
                filterB = nilai;
                filterA = hasil;
            } else {
                int d2 = lastA;
                int d1 = (lastA - lastA1) * 2;
                int d0 = lastA + (lastA2 - lastA1) * 8;
                int d3 = filterB * 2 - filterB1;
                int d4 = filterB;
                int prediksiA = d0 * koefA[0] + d1 * koefA[1]
                        + d2 * koefA[2];
                int sign = nilai < 0 ? 1 : nilai > 0 ? -1 : 0;
                koefA[0] += (((d0 >> 30) & 2) - 1) * sign;
                koefA[1] += (((d1 >> 28) & 8) - 4) * sign;
                koefA[2] += (((d2 >> 28) & 8) - 4) * sign;
                int prediksiB = d3 * koefB[0] - d4 * koefB[1];
                baruLastA = nilai + (prediksiA >> 11);
                sign = baruLastA < 0 ? 1 : baruLastA > 0 ? -1 : 0;
                koefB[0] += (((d3 >> 29) & 4) - 2) * sign;
                koefB[1] -= (((d4 >> 30) & 2) - 1) * sign;
                filterB = baruLastA + (prediksiB >> geser);
                filterA = filterB + ((filterA * 31) >> 5);
                hasil = filterA;
            }
            lastA2 = lastA1;
            lastA1 = lamaLastA;
            lastA = baruLastA;
            filterB1 = lamaFilterB;
            return hasil;
        }
    }

    /**
     * Dekode satu bingkai lama; null bila aliran rusak.
     * bitPos menunjuk sesudah CRC/bendera (dan byte lewati
     * untuk 3.90+ sudah dilewati pemanggil).
     */
    static int[][] dekode(byte[] aliran, long bitPos, int blok,
            int kanal, int level, int versi, int bendera) {
        boolean pseudo = kanal == 2 && (bendera & 4) != 0;
        int aliranKode = pseudo ? 1 : kanal;
        int[][] kode = new int[aliranKode][blok];
        if (versi < 3860) {
            PembacaBit baca = new PembacaBit(aliran, bitPos);
            for (int c = 0; c < aliranKode; c++)
                if (!larik0000(baca, kode[c])) return null;
        } else if (versi < 3900) {
            PembacaBit baca = new PembacaBit(aliran, bitPos);
            for (int c = 0; c < aliranKode; c++) {
                Rice rice = new Rice();
                for (int i = 0; i < blok; i++)
                    kode[c][i] = nilai3860(baca, rice, versi);
                if (baca.galat) return null;
            }
        } else {
            RangeLama range = new RangeLama(aliran,
                    (int) (bitPos / 8));
            for (int c = 0; c < aliranKode; c++) {
                if (c > 0) {
                    range.normalkan();
                    range.ptr -= 1;
                    range.mulai();
                }
                Rice rice = new Rice();
                for (int i = 0; i < blok; i++)
                    kode[c][i] = range.nilai(rice, versi);
                if (range.galat) return null;
            }
        }

        int start = 4;
        int geser = 10;
        if (level == 3000) {
            start = 16;
            for (int c = 0; c < aliranKode; c++)
                filterPanjang(kode[c], 16, 9);
        } else if (level == 4000) {
            int order = 128;
            int geserPanjang = 11;
            if (versi >= 3830) {
                order = 256;
                geser = 11;
                geserPanjang = 12;
                for (int c = 0; c < aliranKode; c++)
                    if (blok > order) filterDelapan(kode[c], order);
            }
            start = order;
            for (int c = 0; c < aliranKode; c++)
                filterPanjang(kode[c], order, geserPanjang);
        }

        PrediktorLama[] pred = new PrediktorLama[aliranKode];
        for (int c = 0; c < aliranKode; c++)
            pred[c] = new PrediktorLama(level == 1000);
        int[][] keluar = new int[kanal][blok];
        for (int i = 0; i < blok; i++) {
            if (aliranKode == 1) {
                int v = level == 1000
                        ? pred[0].cepat(kode[0][i], i)
                        : pred[0].langkah(kode[0][i], i, start, geser);
                keluar[0][i] = v;
                if (kanal == 2) keluar[1][i] = v;
            } else {
                int x = kode[0][i];
                int y = kode[1][i];
                int out0 = level == 1000
                        ? pred[0].cepat(y, i)
                        : pred[0].langkah(y, i, start, geser);
                int out1 = level == 1000
                        ? pred[1].cepat(x, i)
                        : pred[1].langkah(x, i, start, geser);
                int kiri = out1 - out0 / 2;
                keluar[0][i] = kiri;
                keluar[1][i] = kiri + out0;
            }
        }
        return keluar;
    }
}
