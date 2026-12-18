package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Dekoder blok DSD WavPack tulisan sendiri: sub-blok 0x0E
 * mode 0 mentah, mode 1 cepat (range coder per byte dengan
 * bin riwayat), dan mode 3 tinggi (range coder per bit
 * dengan prediktor adaptif). Hasil byte DSD diperiksa CRC
 * bloknya, lalu diubah ke PCM dengan saringan lolos-rendah
 * jendela sinc dan desimasi ke laju dasar blok. Konversi
 * DSD ke PCM ini bukan lossless PCM; ia disebut apa adanya
 * di nama format oleh pemanggil.
 */
final class MesinDekodeWavpackDsd {
    private MesinDekodeWavpackDsd() {}

    static final class Hasil {
        float[] apung;
        int kanal, fs, frame;
        long maskKanal;
    }

    static Hasil dekodeBlok(byte[] b, int mulai, int akhir,
                            int sampelByte, int flags, int crc,
                            int[] laju) throws IOException {
        boolean mono = (flags & 4) != 0;
        boolean palsu = (flags & 0x40000000) != 0;
        int kanalKode = mono || palsu ? 1 : 2;
        int indeksLaju = (flags >> 23) & 0xF;
        int fs = indeksLaju < 15 ? laju[indeksLaju] : 0;
        byte[] dsd = null;
        int dsdMulai = 0, dsdPanjang = 0;
        long maskKanal = 0;
        int pos = mulai;
        while (pos + 2 <= akhir) {
            int idByte = b[pos] & 0xFF;
            int id = idByte & 0x3F;
            boolean ganjil = (idByte & 0x40) != 0;
            boolean besar = (idByte & 0x80) != 0;
            int kepala = besar ? 4 : 2;
            if (pos + kepala > akhir) break;
            int kata = besar
                    ? (b[pos + 1] & 0xFF) | ((b[pos + 2] & 0xFF) << 8)
                            | ((b[pos + 3] & 0xFF) << 16)
                    : b[pos + 1] & 0xFF;
            int panjang = kata * 2 - (ganjil ? 1 : 0);
            int isi = pos + kepala;
            if (panjang < 0 || isi + panjang > akhir)
                throw new IOException("Sub-blok WavPack DSD terpotong");
            if (id == 0x0E) {
                dsd = b;
                dsdMulai = isi;
                dsdPanjang = panjang;
            } else if (id == 0x27 && panjang >= 3) {
                fs = (b[isi] & 0xFF) | ((b[isi + 1] & 0xFF) << 8)
                        | ((b[isi + 2] & 0xFF) << 16);
                if (panjang >= 4) fs |= (b[isi + 3] & 0x7F) << 24;
            } else if (id == 0x0D && panjang >= 6) {
                maskKanal = (b[isi + 3] & 0xFFL)
                        | ((b[isi + 4] & 0xFFL) << 8)
                        | ((b[isi + 5] & 0xFFL) << 16);
                if (panjang >= 7)
                    maskKanal |= (b[isi + 6] & 0xFFL) << 24;
            }
            pos = isi + kata * 2;
        }
        if (dsd == null || dsdPanjang < 2 || fs <= 0)
            throw new IOException("Blok WavPack DSD tidak lengkap");
        int geserLaju = dsd[dsdMulai] & 0xFF;
        int mode = dsd[dsdMulai + 1] & 0xFF;
        if (geserLaju > 10)
            throw new IOException("Geser laju WavPack DSD "
                    + geserLaju + " tidak masuk akal");
        byte[][] perKanal = new byte[kanalKode][sampelByte];
        if (mode == 0) {
            if (dsdPanjang - 2 != sampelByte * kanalKode)
                throw new IOException("Data mentah WavPack DSD "
                        + "tidak sejajar bloknya");
            for (int i = 0; i < sampelByte; i++)
                for (int c = 0; c < kanalKode; c++)
                    perKanal[c][i] = dsd[dsdMulai + 2
                            + i * kanalKode + c];
        } else if (mode == 1) {
            dekodeCepat(dsd, dsdMulai + 2, dsdPanjang - 2,
                    perKanal, sampelByte, kanalKode);
        } else if (mode == 3) {
            dekodeTinggi(dsd, dsdMulai + 2, dsdPanjang - 2,
                    perKanal, sampelByte, kanalKode);
        } else {
            throw new IOException("Mode WavPack DSD " + mode
                    + " tidak dikenal");
        }
        int crcHitung = 0xFFFFFFFF;
        for (int i = 0; i < sampelByte; i++)
            for (int c = 0; c < kanalKode; c++)
                crcHitung = crcHitung * 3 + (perKanal[c][i] & 0xFF);
        if (crcHitung != crc)
            throw new IOException("Blok WavPack DSD rusak "
                    + "(CRC tidak cocok)");
        int kanalKeluar = palsu ? 2 : kanalKode;
        int bytePerFrame = 1 << geserLaju;
        int frame = sampelByte / bytePerFrame;
        if (frame <= 0)
            throw new IOException("Blok WavPack DSD terlalu pendek");
        float[] apung = new float[frame * kanalKeluar];
        for (int c = 0; c < kanalKode; c++) {
            float[] pcm = kePcm(perKanal[c], bytePerFrame, frame);
            for (int i = 0; i < frame; i++)
                apung[i * kanalKeluar + c] = pcm[i];
        }
        if (palsu)
            for (int i = 0; i < frame; i++)
                apung[i * 2 + 1] = apung[i * 2];
        Hasil hasil = new Hasil();
        hasil.apung = apung;
        hasil.kanal = kanalKeluar;
        hasil.fs = fs;
        hasil.frame = frame;
        hasil.maskKanal = maskKanal;
        return hasil;
    }

    /** Range coder 32-bit bersama mode cepat dan tinggi. */
    private static final class Range {
        private final byte[] b;
        private int pos;
        private final int akhir;
        long low, high, nilai;

        Range(byte[] b, int mulai, int panjang) throws IOException {
            this.b = b;
            this.pos = mulai;
            this.akhir = mulai + panjang;
            low = 0;
            high = 0xFFFFFFFFL;
            nilai = 0;
            for (int i = 0; i < 4; i++)
                nilai = (nilai << 8) | byteBerikut();
        }

        int byteBerikut() throws IOException {
            if (pos >= akhir)
                throw new IOException("Aliran WavPack DSD terpotong");
            return b[pos++] & 0xFF;
        }

        void normalkan() throws IOException {
            while ((low >>> 24) == (high >>> 24)) {
                nilai = ((nilai << 8) | byteBerikut()) & 0xFFFFFFFFL;
                high = ((high << 8) | 0xFF) & 0xFFFFFFFFL;
                low = (low << 8) & 0xFFFFFFFFL;
            }
        }
    }

    private static void dekodeCepat(byte[] b, int mulai, int panjang,
                                    byte[][] perKanal, int sampelByte,
                                    int kanal) throws IOException {
        if (panjang < 6)
            throw new IOException("Blok WavPack DSD cepat terpotong");
        int bitRiwayat = b[mulai] & 0xFF;
        int maksPeluang = b[mulai + 1] & 0xFF;
        if (bitRiwayat > 5)
            throw new IOException("Bit riwayat WavPack DSD "
                    + bitRiwayat + " tidak masuk akal");
        int bin = 1 << bitRiwayat;
        int[][] peluang = new int[bin][256];
        int pos = mulai + 2;
        int akhir = mulai + panjang;
        if (maksPeluang == 0xFF) {
            if (pos + bin * 256 > akhir)
                throw new IOException("Tabel peluang WavPack DSD "
                        + "terpotong");
            for (int i = 0; i < bin; i++)
                for (int j = 0; j < 256; j++)
                    peluang[i][j] = b[pos++] & 0xFF;
        } else {
            int i = 0, j = 0;
            while (i < bin) {
                if (pos >= akhir)
                    throw new IOException("Tabel peluang WavPack "
                            + "DSD terpotong");
                int kode = b[pos++] & 0xFF;
                if (kode > maksPeluang) {
                    int nol = kode - maksPeluang;
                    while (nol-- > 0 && i < bin) {
                        peluang[i][j] = 0;
                        if (++j == 256) { j = 0; i++; }
                    }
                } else {
                    peluang[i][j] = kode;
                    if (++j == 256) { j = 0; i++; }
                }
            }
            if (pos >= akhir || b[pos++] != 0)
                throw new IOException("Tabel peluang WavPack DSD "
                        + "tidak ditutup nol");
        }
        int[] total = new int[bin];
        int[][] kumulatif = new int[bin][257];
        for (int i = 0; i < bin; i++) {
            for (int j = 0; j < 256; j++) {
                kumulatif[i][j + 1] = kumulatif[i][j] + peluang[i][j];
            }
            total[i] = kumulatif[i][256];
            // Bin yang tidak pernah dipakai boleh totalnya nol.
        }
        Range range = new Range(b, pos, akhir - pos);
        int[] sebelum = new int[kanal];
        int mask = bin - 1;
        for (int i = 0; i < sampelByte; i++) {
            for (int c = 0; c < kanal; c++) {
                int idxBin = sebelum[c] & mask;
                long t = total[idxBin];
                if (t <= 0)
                    throw new IOException("Total peluang WavPack "
                            + "DSD tidak masuk akal");
                long mult = (range.high - range.low) / t;
                if (mult == 0) {
                    range.nilai = 0;
                    for (int k = 0; k < 4; k++)
                        range.nilai = (range.nilai << 8)
                                | range.byteBerikut();
                    range.low = 0;
                    range.high = 0xFFFFFFFFL;
                    mult = range.high / t;
                }
                long indeks = (range.nilai - range.low) / mult;
                if (indeks >= t)
                    throw new IOException("Aliran WavPack DSD cepat "
                            + "rusak");
                int simbol = 0;
                while (kumulatif[idxBin][simbol + 1] <= indeks)
                    simbol++;
                range.low += kumulatif[idxBin][simbol] * mult;
                range.high = range.low
                        + (long) peluang[idxBin][simbol] * mult - 1;
                range.normalkan();
                perKanal[c][i] = (byte) simbol;
                sebelum[c] = simbol;
            }
        }
    }

    private static void dekodeTinggi(byte[] b, int mulai, int panjang,
                                     byte[][] perKanal, int sampelByte,
                                     int kanal) throws IOException {
        if (panjang < 2 + kanal * 7 + 4)
            throw new IOException("Blok WavPack DSD tinggi terpotong");
        int lajuI = b[mulai] & 0xFF;
        int lajuS = b[mulai + 1] & 0xFF;
        if (lajuS != 20)
            throw new IOException("Laju S WavPack DSD " + lajuS
                    + " tidak dikenal");
        long[] tabel = new long[256];
        long nilai = 0x808000L;
        long laju = lajuI * 256L;
        for (int i = 0; i < 128; i++) {
            long ulang = (laju + 128) >> 8;
            for (long k = 0; k < ulang; k++)
                nilai += (0x10000L - nilai) >> 8;
            tabel[i] = nilai;
            tabel[255 - i] = 0x100FFFFL - nilai;
            if (nilai > 0x10000L) {
                laju += (laju * lajuS + 128) >> 8;
                long ulang2 = (laju + 64) >> 7;
                for (long k = 0; k < ulang2; k++)
                    nilai += (0x10000L - nilai) >> 8;
            }
        }
        // Keadaan prediktor per kanal: f1..f6 dan faktor.
        long[][] f = new long[kanal][7];
        int[] faktor = new int[kanal];
        int pos = mulai + 2;
        for (int c = 0; c < kanal; c++) {
            for (int k = 1; k <= 5; k++)
                f[c][k] = (long) (b[pos + k - 1] & 0xFF) << 12;
            faktor[c] = (short) MesinDekodePcm.le16(b, pos + 5);
            pos += 7;
        }
        Range range = new Range(b, pos, mulai + panjang - pos);
        for (int i = 0; i < sampelByte; i++) {
            int[] byteKanal = new int[kanal];
            long[] p = new long[kanal];
            for (int c = 0; c < kanal; c++)
                p[c] = f[c][1] - f[c][5]
                        + ((f[c][6] * faktor[c]) >> 2);
            for (int bit = 7; bit >= 0; bit--) {
                for (int c = 0; c < kanal; c++) {
                    int idx = (int) ((p[c] >> 8) & 255);
                    long t = tabel[idx];
                    long pisah = range.low
                            + ((range.high - range.low) >> 8)
                                    * (t >> 16);
                    int bitNilai;
                    if (range.nilai <= pisah) {
                        bitNilai = 1;
                        range.high = pisah;
                        tabel[idx] = t + ((0x10000FEL - t) >> 8);
                    } else {
                        bitNilai = 0;
                        range.low = pisah + 1;
                        tabel[idx] = t + ((0x10000L - t) >> 8);
                    }
                    range.normalkan();
                    if (bitNilai == 1) byteKanal[c] |= 1 << bit;
                    p[c] += f[c][6] * 8;
                    // Faktor berubah hanya bila p dan p-16*f6
                    // berbeda tanda; naik bila bit berlawanan
                    // tanda ramalan p.
                    if ((p[c] < 0) != (p[c] - 16 * f[c][6] < 0)) {
                        if ((bitNilai == 1) == (p[c] < 0))
                            faktor[c]++;
                        else
                            faktor[c]--;
                    }
                    long besar = bitNilai == 1 ? 0x100000L : 0;
                    f[c][1] += (besar - f[c][1]) >> 6;
                    f[c][2] += (besar - f[c][2]) >> 4;
                    f[c][3] += (f[c][2] - f[c][3]) >> 4;
                    f[c][4] += (f[c][3] - f[c][4]) >> 4;
                    long d = (f[c][4] - f[c][5]) >> 4;
                    f[c][5] += d;
                    f[c][6] += (d - f[c][6]) >> 3;
                    p[c] = f[c][1] - f[c][5]
                            + ((f[c][6] * faktor[c]) >> 2);
                }
            }
            for (int c = 0; c < kanal; c++) {
                perKanal[c][i] = (byte) byteKanal[c];
                faktor[c] -= (faktor[c] + 512) >> 10;
            }
        }
    }

    /**
     * Saringan lolos-rendah sinc berjendela Hann lalu desimasi.
     * Satu frame PCM = bytePerFrame byte DSD = 8*bytePerFrame
     * bit; potong di 0,45 laju PCM supaya nada audio lolos dan
     * derau ultrasonik sigma-delta tertahan.
     */
    private static float[] kePcm(byte[] dsd, int bytePerFrame,
                                 int frame) {
        int bitPerFrame = bytePerFrame * 8;
        int setengah = bitPerFrame * 8;
        double[] kernel = new double[setengah * 2 + 1];
        double jumlah = 0;
        for (int i = -setengah; i <= setengah; i++) {
            double x = i / (double) bitPerFrame;
            double sinc = i == 0 ? 0.9
                    : Math.sin(Math.PI * 0.9 * x) / (Math.PI * x);
            double jendela = 0.5 + 0.5 * Math.cos(
                    Math.PI * i / setengah);
            kernel[i + setengah] = sinc * jendela;
            jumlah += kernel[i + setengah];
        }
        float[] out = new float[frame];
        int totalBit = dsd.length * 8;
        for (int i = 0; i < frame; i++) {
            int tengah = i * bitPerFrame + bitPerFrame / 2;
            double acc = 0;
            for (int k = -setengah; k <= setengah; k++) {
                int idx = tengah + k;
                double bit = idx < 0 || idx >= totalBit ? 0
                        : (((dsd[idx / 8] >> (7 - idx % 8)) & 1)
                                == 1 ? 1 : -1);
                acc += bit * kernel[k + setengah];
            }
            out[i] = MesinDekodePcm.jepit((float) (acc / jumlah));
        }
        return out;
    }
}
