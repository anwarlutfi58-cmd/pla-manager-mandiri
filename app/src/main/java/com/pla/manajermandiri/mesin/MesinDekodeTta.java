package com.pla.manajermandiri.mesin;

import java.io.IOException;
import java.util.zip.CRC32;

/**
 * Dekoder TTA (True Audio, TTA1) tulisan sendiri dari nol:
 * Rice dua parameter per kanal, saringan hibrida adaptif 8 tap,
 * prediktor tetap orde satu, lalu kanal dibangun kembali dari
 * selisih antar kanal. Hasil PCM stereo float lewat
 * MesinDekodePcm.hasilStereo, sama seperti dekoder lain.
 *
 * Format 2 terenkripsi kata sandi: bobot awal saringan tiap
 * bingkai berasal dari CRC-64 kata sandi. Tanpa kata sandi
 * dilempar PerluKataSandiException supaya UI memintanya;
 * kata sandi salah tidak dapat dideteksi formatnya (CRC tetap
 * cocok) dan hasilnya derau, jadi UI harus menyebut itu.
 * Format 3 float: tiap float32 dipecah dua integer terkode.
 * Keanehan formatnya: tepat 1,0 dan -1,0 kembali 0 dan -0.
 * TTA2 belum didekode.
 */
final class MesinDekodeTta {
    private MesinDekodeTta() {}

    static MesinDekodePcm.Hasil dekode(byte[] b, int mulai,
            MesinDekodeOpsi opsi) throws IOException {
        int p = mulai;
        // Tag ID3v2 di depan dilewati (sebagian encoder memasangnya).
        if (MesinDekodePcm.teks(b, p, "ID3") && p + 10 <= b.length) {
            int ukuran = ((b[p + 6] & 0x7F) << 21)
                    | ((b[p + 7] & 0x7F) << 14)
                    | ((b[p + 8] & 0x7F) << 7) | (b[p + 9] & 0x7F);
            p += 10 + ukuran;
        }
        if (!MesinDekodePcm.teks(b, p, "TTA1") || p + 22 > b.length)
            throw new IOException("Bukan berkas TTA1");
        int format = MesinDekodePcm.le16(b, p + 4);
        int kanal = MesinDekodePcm.le16(b, p + 6);
        int bit = MesinDekodePcm.le16(b, p + 8);
        int fs = MesinDekodePcm.le32(b, p + 10);
        long sampel = MesinDekodePcm.le32u(b, p + 14);
        if (format < 0 || format > 3)
            throw new IOException("TTA format " + format + " tidak dikenal");
        boolean apung = format == 3;
        int[] bobotSandi = null;
        if (format == 2) {
            if (opsi == null || opsi.kataSandi == null)
                throw new MesinDekodeOpsi.PerluKataSandiException(
                        "TTA ini terenkripsi kata sandi. Masukkan "
                        + "kata sandinya untuk memutar atau "
                        + "mengeditnya. Kata sandi salah tidak bisa "
                        + "dideteksi berkasnya dan bunyinya derau.");
            bobotSandi = bobotKataSandi(opsi.kataSandi);
        }
        if (kanal < 1 || kanal > 64 || fs <= 0 || bit < 1 || bit > 32
                || (apung && bit != 32))
            throw new IOException("Kepala TTA tidak masuk akal: kanal "
                    + kanal + ", " + bit + "-bit, laju " + fs);
        if (sampel > 200_000_000L)
            throw new IOException("TTA terlalu besar untuk dimuat utuh");
        CRC32 crcKepala = new CRC32();
        crcKepala.update(b, p, 18);
        if (crcKepala.getValue() != MesinDekodePcm.le32u(b, p + 18))
            throw new IOException("Kepala TTA rusak (CRC tidak cocok)");
        int bytePer = (bit + 7) / 8;
        int geser = bytePer == 1 ? 10 : bytePer == 2 ? 9
                : bytePer == 3 ? 10 : 12;
        int kanalKode = apung ? kanal * 2 : kanal;
        long panjangBingkai = 256L * fs / 245;
        if (panjangBingkai <= 0) panjangBingkai = 1;
        int jumlahBingkai = sampel == 0 ? 0
                : (int) ((sampel + panjangBingkai - 1) / panjangBingkai);
        int pos = p + 22;
        if (pos + jumlahBingkai * 4 + 4 > b.length)
            throw new IOException("Tabel cari TTA terpotong");
        long[] ukuranBingkai = new long[jumlahBingkai];
        CRC32 crcTabel = new CRC32();
        for (int i = 0; i < jumlahBingkai; i++) {
            ukuranBingkai[i] = MesinDekodePcm.le32u(b, pos + i * 4);
            crcTabel.update(b, pos + i * 4, 4);
        }
        pos += jumlahBingkai * 4;
        if (crcTabel.getValue() != MesinDekodePcm.le32u(b, pos))
            throw new IOException("Tabel cari TTA rusak (CRC tidak cocok)");
        pos += 4;
        float[] antar = new float[(int) sampel * kanal];
        double skala = bytePer == 1 ? 128.0
                : bytePer == 2 ? 32768.0 : bytePer == 3
                        ? 8388608.0 : 2147483648.0;
        for (int f = 0; f < jumlahBingkai; f++) {
            long ukuran = ukuranBingkai[f];
            if (ukuran < 4 || pos + ukuran > b.length)
                throw new IOException("Bingkai TTA " + f + " terpotong");
            CRC32 crc = new CRC32();
            crc.update(b, pos, (int) ukuran - 4);
            if (crc.getValue()
                    != MesinDekodePcm.le32u(b, pos + (int) ukuran - 4))
                throw new IOException("Bingkai TTA " + f
                        + " rusak (CRC tidak cocok)");
            int n = (int) Math.min(panjangBingkai,
                    sampel - f * panjangBingkai);
            dekodeBingkai(b, pos, (int) ukuran - 4, n, kanal,
                    kanalKode, bit, geser, apung, bobotSandi, antar,
                    (int) (f * panjangBingkai), skala);
            pos += ukuran;
        }
        return MesinDekodePcm.hasilStereo(antar, kanal, fs,
                apung ? "TTA float 32-bit"
                        : "TTA " + bit + "-bit"
                                + (format == 2 ? " kata sandi" : ""),
                0);
    }

    private static void dekodeBingkai(byte[] b, int mulai, int panjang,
                                      int n, int kanal, int kanalKode,
                                      int bit, int geser, boolean apung,
                                      int[] bobotSandi, float[] antar,
                                      int frameMulai, double skala)
            throws IOException {
        PembacaBit bitBaca = new PembacaBit(b, mulai, panjang);
        Kanal[] keadaan = new Kanal[kanalKode];
        for (int c = 0; c < kanalKode; c++) {
            keadaan[c] = new Kanal();
            if (bobotSandi != null)
                System.arraycopy(bobotSandi, 0, keadaan[c].qm, 0, 8);
        }
        int[] nilai = new int[kanalKode];
        for (int i = 0; i < n; i++) {
            for (int c = 0; c < kanalKode; c++)
                nilai[c] = keadaan[c].langkah(bitBaca, bit, geser);
            if (apung) {
                for (int c = 0; c < kanal; c++)
                    antar[(frameMulai + i) * kanal + c] =
                            MesinDekodePcm.jepit(Float.intBitsToFloat(
                                    gabungFloat(nilai[c * 2],
                                            nilai[c * 2 + 1])));
                continue;
            }
            if (kanal > 1) {
                nilai[kanal - 1] += nilai[kanal - 2] / 2;
                for (int c = kanal - 2; c >= 0; c--)
                    nilai[c] = nilai[c + 1] - nilai[c];
            }
            for (int c = 0; c < kanal; c++)
                antar[(frameMulai + i) * kanal + c] =
                        (float) (nilai[c] / skala);
        }
    }

    /** Gabung dua integer TTA float menjadi bit float32. */
    private static int gabungFloat(int a, int b) {
        if (a == 0 && b == 0) return 0;
        int lo = Math.abs(b) - 1;
        int hi = a + 0x3F80;
        int tanda = b < 0 ? Integer.MIN_VALUE : 0;
        return tanda | (hi << 16) | balik16(lo & 0xFFFF);
    }

    private static int balik16(int v) {
        int hasil = 0;
        for (int i = 0; i < 16; i++)
            hasil = (hasil << 1) | ((v >> i) & 1);
        return hasil;
    }

    /** Bobot awal saringan dari CRC-64 kata sandi TTA. */
    private static int[] bobotKataSandi(char[] kataSandi) {
        long crc = -1L;
        byte[] byteSandi = new String(kataSandi)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (byte x : byteSandi) {
            crc ^= (long) (x & 0xFF) << 56;
            for (int i = 0; i < 8; i++)
                crc = (crc << 1) ^ ((crc >>> 63) != 0
                        ? 0x42F0E1EBA9EA3693L : 0);
        }
        crc ^= -1L;
        int[] bobot = new int[8];
        for (int i = 0; i < 8; i++)
            bobot[i] = (byte) (crc >>> (i * 8));
        return bobot;
    }

    /** Keadaan satu kanal: Rice, saringan hibrida, prediktor. */
    private static final class Kanal {
        int k0 = 10, k1 = 10;
        long sum0 = 1 << 14, sum1 = 1 << 14;
        final int[] qm = new int[8];
        final int[] dl = new int[8];
        final int[] dx = new int[8];
        int err, sebelum;

        int langkah(PembacaBit bitBaca, int bit, int geser)
                throws IOException {
            int v = rice(bitBaca);
            if (err < 0) {
                for (int i = 0; i < 8; i++) qm[i] -= dx[i];
            } else if (err > 0) {
                for (int i = 0; i < 8; i++) qm[i] += dx[i];
            }
            int jumlah = 1 << (geser - 1);
            for (int i = 0; i < 8; i++) jumlah += dl[i] * qm[i];
            int[] dlLama = dl.clone();
            for (int i = 0; i < 4; i++) {
                dx[i] = dx[i + 1];
                dl[i] = dl[i + 1];
            }
            dx[4] = dlLama[4] >= 0 ? 1 : -1;
            dx[5] = dlLama[5] >= 0 ? 2 : -2;
            dx[6] = dlLama[6] >= 0 ? 2 : -2;
            dx[7] = dlLama[7] >= 0 ? 4 : -4;
            err = v;
            int y = v + (jumlah >> geser);
            if (bit > 24) {
                dl[4] = dl[5];
                dl[5] = dl[6];
                dl[6] = dl[7];
                dl[7] = y;
                int d = y + sebelum;
                sebelum = d;
                return d;
            }
            dl[4] = -dl[5];
            dl[5] = -dl[6];
            dl[6] = y - dl[7];
            dl[7] = y;
            dl[5] += dl[6];
            dl[4] += dl[5];
            int s = bit <= 8 ? 4 : 5;
            int d = y + (((sebelum << s) - sebelum) >> s);
            sebelum = d;
            return d;
        }

        private int rice(PembacaBit bitBaca) throws IOException {
            int hitung = 0;
            while (bitBaca.bit() == 1) {
                if (++hitung > 4_000_000)
                    throw new IOException("Aliran TTA rusak (Rice)");
            }
            long nilai;
            if (hitung == 0) {
                nilai = bitBaca.bit(k0);
                sum0 = perbarui(sum0, nilai, true);
            } else {
                nilai = ((long) (hitung - 1) << k1) + bitBaca.bit(k1);
                sum1 = perbarui(sum1, nilai, false);
                nilai = (nilai + geser1(k0)) & 0xFFFFFFFFL;
                sum0 = perbarui(sum0, nilai, true);
            }
            int v = (int) nilai;
            return 1 + ((v >>> 1) ^ ((v & 1) - 1));
        }

        private long perbarui(long sum, long nilai, boolean nol) {
            sum = (sum + nilai - (sum >> 4)) & 0xFFFFFFFFL;
            int k = nol ? k0 : k1;
            if (k > 0 && sum < geser1(k + 4)) k--;
            else if (sum > geser1(k + 5)) k++;
            if (nol) k0 = k; else k1 = k;
            return sum;
        }

        private static long geser1(int n) {
            if (n <= 31) return 1L << n;
            return n < 40 ? 0x80000000L : 0xFFFFFFFFL;
        }
    }

    /** Pembaca bit ujung kecil dulu (LSB) dalam satu bingkai. */
    private static final class PembacaBit {
        private final byte[] b;
        private final int mulai, akhir;
        private int posisi;

        PembacaBit(byte[] b, int mulai, int panjang) {
            this.b = b;
            this.mulai = mulai;
            this.akhir = mulai + panjang;
        }

        int bit() throws IOException {
            int bytePos = mulai + posisi / 8;
            if (bytePos >= akhir)
                throw new IOException("Bingkai TTA kehabisan data");
            int v = (b[bytePos] >> (posisi % 8)) & 1;
            posisi++;
            return v;
        }

        long bit(int jumlah) throws IOException {
            if (jumlah > 32)
                throw new IOException("Aliran TTA rusak (Rice lebar)");
            long v = 0;
            for (int i = 0; i < jumlah; i++) v |= (long) bit() << i;
            return v;
        }
    }
}
