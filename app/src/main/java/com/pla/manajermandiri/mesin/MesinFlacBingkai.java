package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Bagian MesinFlac: bingkai dan subframe FLAC.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinFlac, bukan kelas tersendiri. */
abstract class MesinFlacBingkai extends MesinFlacCrc {

    static byte[] enkodeFrameFlac(int[] kiri, int[] kanan, int awal, int n,
                                  int fs, int bit, int tingkat) {
        return enkodeFrameFlac(kiri, kanan, awal, awal, n, fs, bit, tingkat);
    }

    static byte[] enkodeFrameFlac(int[] kiri, int[] kanan, int awal,
                                  long nomorSampel, int n,
                                  int fs, int bit, int tingkat) {
        PenulisBit w = new PenulisBit();
        w.tulis(0x3FFE, 14);      // sync
        w.tulis(0, 1);            // reserved
        w.tulis(1, 1);            // blocking strategy: variabel, nomor sampel
        // Kode blocksize.
        int kodeBlok = kodeBlocksize(n);
        w.tulis(kodeBlok, 4);
        // Kode sample rate.
        int kodeFs = kodeSampleRate(fs);
        w.tulis(kodeFs, 4);
        w.tulis(1, 4);            // kanal: 2 kanal kiri/kanan mandiri
        w.tulis(bit == 16 ? 4 : 6, 3); // ukuran sampel
        w.tulis(0, 1);            // reserved
        tulisNomorUtf8(w, nomorSampel);  // nomor sampel pertama frame ini
        if (kodeBlok == 6) w.tulis(n - 1, 8);
        else if (kodeBlok == 7) w.tulis(n - 1, 16);
        if (kodeFs == 12) w.tulis(fs / 1000, 8);
        else if (kodeFs == 13) w.tulis(fs, 16);
        else if (kodeFs == 14) w.tulis(fs / 10, 16);
        // CRC-8 atas byte header sebelum CRC ini.
        byte[] header = w.sampaiKini();
        w.tulis(crc8(header, header.length), 8);

        tulisSubframe(w, kiri, awal, n, bit, tingkat);
        tulisSubframe(w, kanan, awal, n, bit, tingkat);

        w.sejajarkan();
        byte[] isi = w.sampaiKini();
        int crc = crc16(isi, isi.length);
        w.tulis(crc, 16);
        return w.selesai();
    }

    static int kodeBlocksize(int n) {
        if (n == 192) return 1;
        int[] tabel = {576, 1152, 2304, 4608};
        for (int i = 0; i < tabel.length; i++) if (n == tabel[i]) return 2 + i;
        for (int i = 0; i < 8; i++) if (n == (256 << i)) return 8 + i;
        if (n - 1 <= 0xFF) return 6;
        return 7;
    }

    static int kodeSampleRate(int fs) {
        int[] tabel = {88200, 176400, 192000, 8000, 16000, 22050, 24000,
                       32000, 44100, 48000, 96000};
        for (int i = 0; i < tabel.length; i++) if (fs == tabel[i]) return 1 + i;
        if (fs % 1000 == 0 && fs / 1000 <= 0xFF) return 12;
        if (fs <= 0xFFFF) return 13;
        if (fs % 10 == 0 && fs / 10 <= 0xFFFF) return 14;
        return 0; // ambil dari STREAMINFO
    }

    /** Nomor gaya UTF-8 FLAC (bisa sampai 36 bit). */
    static void tulisNomorUtf8(PenulisBit w, long nilai) {
        if (nilai < 0x80) { w.tulis(nilai, 8); return; }
        int bitPerlu = 64 - Long.numberOfLeadingZeros(nilai);
        // Jumlah byte lanjutan: kapasitas 7,11,16,21,26,31,36 bit.
        int[] kapasitas = {7, 11, 16, 21, 26, 31, 36};
        int byteTotal = 2;
        while (kapasitas[byteTotal - 1] < bitPerlu) byteTotal++;
        int lanjutan = byteTotal - 1;
        int bitKepala = kapasitas[byteTotal - 1] - 6 * lanjutan;
        long sisa = nilai;
        // Byte kepala: lanjutan+1 bit satu, satu bit nol, lalu bit teratas.
        int pola = (0xFF << (8 - (lanjutan + 1))) & 0xFF;
        long kepala = sisa >> (6 * lanjutan);
        w.tulis(pola | (kepala & ((1L << bitKepala) - 1)), 8);
        for (int i = lanjutan - 1; i >= 0; i--)
            w.tulis(0x80 | ((sisa >> (6 * i)) & 0x3F), 8);
    }

    // ---------- subframe ----------

    static final class RencanaSub {
        int jenis;            // 0 constant, 1 verbatim, 2 fixed
        int orde;             // orde fixed predictor
        int ordePartisi;
        int[] parameter;      // parameter Rice per partisi
        int[] zigzag;         // residual ter-zigzag (untuk fixed)
        long totalBit;
    }

    static void tulisSubframe(PenulisBit w, int[] kanal, int awal, int n,
                              int bit, int tingkat) {
        RencanaSub r = rencanakanSubframe(kanal, awal, n, bit, tingkat);
        w.tulis(0, 1); // padding
        if (r.jenis == 0) {
            w.tulis(0, 6);
            w.tulis(0, 1); // tanpa wasted bits
            w.tulis(kanal[awal], bit);
        } else if (r.jenis == 1) {
            w.tulis(1, 6);
            w.tulis(0, 1);
            for (int i = 0; i < n; i++) w.tulis(kanal[awal + i], bit);
        } else {
            w.tulis(0x08 | r.orde, 6);
            w.tulis(0, 1);
            for (int i = 0; i < r.orde; i++) w.tulis(kanal[awal + i], bit);
            int bitParam = 4;
            for (int p : r.parameter) if (p > 14) bitParam = 5;
            w.tulis(bitParam == 4 ? 0 : 1, 2); // metode Rice 4/5-bit
            w.tulis(r.ordePartisi, 4);
            int ukuranPartisi = n >> r.ordePartisi;
            int pos = 0;
            for (int partisi = 0; partisi < r.parameter.length; partisi++) {
                int jumlah = ukuranPartisi - (partisi == 0 ? r.orde : 0);
                int param = r.parameter[partisi];
                w.tulis(param, bitParam);
                for (int i = 0; i < jumlah; i++) {
                    int u = r.zigzag[pos++];
                    w.tulisUnary(u >> param);
                    if (param > 0) w.tulis(u & ((1 << param) - 1), param);
                }
            }
        }
    }

    static RencanaSub rencanakanSubframe(int[] kanal, int awal, int n,
                                         int bit, int tingkat) {
        RencanaSub terbaik = new RencanaSub();
        // Verbatim sebagai patokan awal.
        terbaik.jenis = 1;
        terbaik.totalBit = 8L + (long) n * bit;
        // Constant bila semua sampel sama.
        boolean sama = true;
        for (int i = 1; i < n; i++) if (kanal[awal + i] != kanal[awal]) { sama = false; break; }
        if (sama) {
            terbaik.jenis = 0;
            terbaik.totalBit = 8L + bit;
            return terbaik;
        }
        // Fixed predictor orde 0..4, mula-mula satu partisi.
        // Tingkat kompresi membatasi usaha: 0 = orde 0 saja,
        // 1-3 = sampai orde 2, 4-12 = orde penuh 0..4.
        int ordeMaks = Math.min(tingkat <= 0 ? 0 : tingkat <= 3 ? 2 : 4,
                n - 1);
        for (int orde = 0; orde <= ordeMaks; orde++) {
            int[] u = residualZigzag(kanal, awal, n, orde);
            int[] param = new int[1];
            long bitResidual = nilaiPartisi(u, 0, u.length, param, 0);
            int bitParam = param[0] > 14 ? 5 : 4;
            long total = 8L + (long) orde * bit + 2 + 4 + bitParam + bitResidual;
            if (total < terbaik.totalBit) {
                terbaik.jenis = 2;
                terbaik.orde = orde;
                terbaik.ordePartisi = 0;
                terbaik.parameter = param;
                terbaik.zigzag = u;
                terbaik.totalBit = total;
            }
        }
        if (terbaik.jenis != 2) return terbaik;
        // Haluskan orde terpilih dengan partisi residual.
        // Tingkat 0-1 tanpa partisi, 2-5 sampai orde partisi 3,
        // 6-12 penuh sampai 6.
        int partisiMaks = tingkat <= 1 ? 0 : tingkat <= 5 ? 3 : 6;
        for (int po = 1; po <= partisiMaks; po++) {
            if ((n & ((1 << po) - 1)) != 0) break;
            int ukuranPartisi = n >> po;
            if (ukuranPartisi <= terbaik.orde) break;
            int jumlahPartisi = 1 << po;
            int[] param = new int[jumlahPartisi];
            long bitResidual = 0;
            int pos = 0;
            int paramMaks = 0;
            for (int partisi = 0; partisi < jumlahPartisi; partisi++) {
                int jumlah = ukuranPartisi - (partisi == 0 ? terbaik.orde : 0);
                bitResidual += nilaiPartisi(terbaik.zigzag, pos, jumlah, param, partisi);
                paramMaks = Math.max(paramMaks, param[partisi]);
                pos += jumlah;
            }
            int bitParam = paramMaks > 14 ? 5 : 4;
            long total = 8L + (long) terbaik.orde * bit + 2 + 4
                    + (long) jumlahPartisi * bitParam + bitResidual;
            if (total < terbaik.totalBit) {
                terbaik.ordePartisi = po;
                terbaik.parameter = param;
                terbaik.totalBit = total;
            }
        }
        return terbaik;
    }

    /** Residual fixed predictor, langsung di-zigzag jadi tak bertanda. */
    static int[] residualZigzag(int[] kanal, int awal, int n, int orde) {
        // Koefisien binomial berganti tanda: r = sum (-1)^k C(orde,k) x[i-k].
        int[][] koef = {{1}, {1, -1}, {1, -2, 1}, {1, -3, 3, -1}, {1, -4, 6, -4, 1}};
        int[] k = koef[orde];
        int[] u = new int[n - orde];
        for (int i = orde; i < n; i++) {
            long r = 0;
            for (int j = 0; j <= orde; j++) r += (long) k[j] * kanal[awal + i - j];
            u[i - orde] = (int) (r >= 0 ? 2 * r : -2 * r - 1);
        }
        return u;
    }

    /**
     * Cari parameter Rice termurah untuk satu partisi dan kembalikan
     * jumlah bit residualnya (tanpa bit parameter itu sendiri).
     */
    static long nilaiPartisi(int[] u, int awal, int jumlah, int[] paramKeluar, int indeks) {
        if (jumlah <= 0) { paramKeluar[indeks] = 0; return 0; }
        long jumlahU = 0;
        for (int i = 0; i < jumlah; i++) jumlahU += u[awal + i] & 0xFFFFFFFFL;
        double rata = (double) jumlahU / jumlah;
        int tengah = rata <= 1 ? 0 : (int) Math.round(Math.log(rata) / Math.log(2));
        int dari = Math.max(0, tengah - 2), sampai = Math.min(30, tengah + 2);
        long[] biaya = new long[sampai - dari + 1];
        for (int i = 0; i < jumlah; i++) {
            long v = u[awal + i] & 0xFFFFFFFFL;
            for (int p = dari; p <= sampai; p++)
                biaya[p - dari] += (v >> p) + 1 + p;
        }
        int paramTerbaik = dari;
        for (int p = dari + 1; p <= sampai; p++)
            if (biaya[p - dari] < biaya[paramTerbaik - dari]) paramTerbaik = p;
        paramKeluar[indeks] = paramTerbaik;
        return biaya[paramTerbaik - dari];
    }
}
