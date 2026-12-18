package com.pla.manajermandiri.mesin;

import java.io.IOException;

/**
 * Pembaca entropi WavPack tulisan sendiri: tiga median adaptif
 * per kanal, hitungan unary berpasangan (holding_one/zero),
 * lolos gamma pada 16 satu, kode biner terpotong, deretan nol,
 * dan mode hibrida (batas galat; bila aliran koreksi .wvc
 * diberikan, selisih residu persisnya dibaca dari sana).
 * Bit dibaca dari ujung kecil (LSB) tiap byte.
 */
final class MesinEntropiWavpack {
    private static final int[] BAGI = {128, 64, 32};

    private final byte[] b;
    private final int mulai, akhir;
    private int posisi;
    private final int kanal;
    private final long[][] median;      // tak bertanda 32-bit
    private boolean tahanSatu, tahanNol;
    private int sisaNol;
    private boolean sesudahDeretNol;

    // Mode hibrida.
    private final boolean hibrida, bitrate, seimbang;
    private final long[] levelLambat;   // tak bertanda 32-bit
    private final int[] bitrateAcc, bitrateDelta, batasGalat;
    private final byte[] koreksi;
    private final int koreksiMulai, koreksiAkhir;
    private int koreksiPosisi;
    private int koreksiTerakhir;

    MesinEntropiWavpack(byte[] b, int mulai, int panjang, int kanal,
                        byte[] vars, int varsMulai, int varsPanjang,
                        boolean hibrida, boolean bitrate,
                        boolean seimbang, byte[] profil,
                        int profilMulai, int profilPanjang,
                        byte[] koreksi, int koreksiMulai,
                        int koreksiPanjang) throws IOException {
        this.koreksi = koreksi;
        this.koreksiMulai = koreksiMulai;
        this.koreksiAkhir = koreksiMulai + koreksiPanjang;
        this.b = b;
        this.mulai = mulai;
        this.akhir = mulai + panjang;
        this.kanal = kanal;
        this.hibrida = hibrida;
        this.bitrate = bitrate;
        this.seimbang = seimbang;
        if (varsPanjang != kanal * 6)
            throw new IOException("Median entropi WavPack tidak lengkap");
        median = new long[kanal][3];
        for (int c = 0; c < kanal; c++)
            for (int i = 0; i < 3; i++)
                median[c][i] = exp2s(MesinDekodePcm.le16(
                        vars, varsMulai + c * 6 + i * 2)) & 0xFFFFFFFFL;
        levelLambat = new long[kanal];
        bitrateAcc = new int[kanal];
        bitrateDelta = new int[kanal];
        batasGalat = new int[kanal];
        if (hibrida) {
            if (profil == null)
                throw new IOException("Profil hibrida WavPack hilang");
            int p = profilMulai, sisa = profilPanjang;
            if (bitrate) {
                if (sisa < kanal * 2) throw profilRusak();
                for (int c = 0; c < kanal; c++)
                    levelLambat[c] = exp2s(MesinDekodePcm.le16(
                            profil, p + c * 2)) & 0xFFFFFFFFL;
                p += kanal * 2;
                sisa -= kanal * 2;
            }
            if (sisa < kanal * 2) throw profilRusak();
            for (int c = 0; c < kanal; c++)
                bitrateAcc[c] = MesinDekodePcm.le16(profil, p + c * 2)
                        << 16;
            p += kanal * 2;
            sisa -= kanal * 2;
            if (sisa >= kanal * 2) {
                for (int c = 0; c < kanal; c++)
                    bitrateDelta[c] = exp2s((short) MesinDekodePcm.le16(
                            profil, p + c * 2));
                sisa -= kanal * 2;
            }
            if (sisa != 0) throw profilRusak();
        }
    }

    private static IOException profilRusak() {
        return new IOException("Profil hibrida WavPack rusak");
    }

    /** Bentuk logaritma 16-bit WavPack menjadi nilai utuh. */
    static int exp2s(int log) {
        if (log < 0) return -exp2s(-log);
        int v = (int) Math.round(256.0 * Math.pow(2.0, (log & 255) / 256.0));
        int e = log >> 8;
        return e <= 9 ? v >> (9 - e) : v << ((e - 9) & 31);
    }

    /** Kebalikan exp2s untuk nilai tak bertanda (level hibrida). */
    static int log2s(long x) {
        x = (x + (x >> 9)) & 0xFFFFFFFFL;
        int d = 64 - Long.numberOfLeadingZeros(x);
        long geser = x < 256 ? (x << (9 - d)) & 255
                : (x >> (d - 9)) & 255;
        int tabel = (int) Math.round(256.0
                * (Math.log(1.0 + geser / 256.0) / Math.log(2.0)));
        return (d << 8) + tabel;
    }

    private int bit() throws IOException {
        int bytePos = mulai + posisi / 8;
        if (bytePos >= akhir)
            throw new IOException("Aliran WavPack kehabisan data");
        int v = (b[bytePos] >> (posisi % 8)) & 1;
        posisi++;
        return v;
    }

    private long bit(int jumlah) throws IOException {
        long v = 0;
        for (int i = 0; i < jumlah; i++) v |= (long) bit() << i;
        return v;
    }

    private int bitKoreksi() throws IOException {
        int bytePos = koreksiMulai + koreksiPosisi / 8;
        if (koreksi == null || bytePos >= koreksiAkhir)
            throw new IOException("Aliran koreksi WavPack (.wvc) "
                    + "kehabisan data");
        int v = (koreksi[bytePos] >> (koreksiPosisi % 8)) & 1;
        koreksiPosisi++;
        return v;
    }

    /** Selisih residu persis dari .wvc untuk nilai terakhir. */
    int koreksiTerakhir() {
        return koreksiTerakhir;
    }

    private int gamma() throws IOException {
        int cbit = 0;
        while (bit() == 1) {
            if (++cbit > 32)
                throw new IOException("Aliran WavPack rusak (gamma)");
        }
        if (cbit < 2) return cbit;
        return (1 << (cbit - 1)) + (int) bit(cbit - 1);
    }

    private long med(int c, int n) {
        return (median[c][n] >> 4) + 1;
    }

    private void naik(int c, int n) {
        median[c][n] = (median[c][n]
                + ((median[c][n] + BAGI[n]) / BAGI[n]) * 5)
                & 0xFFFFFFFFL;
    }

    private void turun(int c, int n) {
        median[c][n] = (median[c][n]
                - ((median[c][n] + BAGI[n] - 2) / BAGI[n]) * 2)
                & 0xFFFFFFFFL;
    }

    /** Hitung ulang batas galat hibrida sebelum kanal pertama. */
    private void hitungBatas() {
        int[] br = new int[kanal];
        int[] lambat = new int[kanal];
        for (int c = 0; c < kanal; c++) {
            bitrateAcc[c] += bitrateDelta[c];
            br[c] = bitrateAcc[c] >> 16;
            lambat[c] = (int) ((levelLambat[c] + 128) >> 8);
        }
        if (kanal == 2 && bitrate && seimbang) {
            int seimbangNilai = (lambat[1] - lambat[0] + br[1] + 1) >> 1;
            if (seimbangNilai > br[0]) {
                br[1] = br[0] * 2;
                br[0] = 0;
            } else if (-seimbangNilai > br[0]) {
                br[0] = br[0] * 2;
                br[1] = 0;
            } else {
                br[1] = br[0] + seimbangNilai;
                br[0] = br[0] - seimbangNilai;
            }
        }
        for (int c = 0; c < kanal; c++) {
            if (!bitrate) {
                batasGalat[c] = exp2s(br[c]);
            } else {
                int selisih = lambat[c] - br[c];
                batasGalat[c] = selisih > -256
                        ? exp2s(selisih + 256) : 0;
            }
        }
    }

    /**
     * Baca satu residu kanal c. Nilai dipanggil bergantian antar
     * kanal, kanal 0 dulu untuk tiap posisi sampel.
     */
    int baca(int c) throws IOException {
        koreksiTerakhir = 0;
        if (sisaNol > 0) {
            sisaNol--;
            if (hibrida && bitrate) turunkanLevel(c);
            return 0;
        }
        if (hibrida && c == 0) hitungBatas();
        if (!sesudahDeretNol && !tahanSatu && !tahanNol
                && median[0][0] <= 1
                && (kanal == 1 || median[1][0] <= 1)) {
            int deret = gamma();
            if (deret > 0) {
                for (int i = 0; i < kanal; i++)
                    median[i][0] = median[i][1] = median[i][2] = 0;
                sisaNol = deret - 1;
                sesudahDeretNol = true;
                if (hibrida && bitrate) turunkanLevel(c);
                return 0;
            }
        }
        sesudahDeretNol = false;
        int satu;
        if (tahanNol) {
            satu = 0;
            tahanNol = false;
        } else {
            int hitung = 0;
            while (bit() == 1) {
                if (++hitung > 16)
                    throw new IOException("Aliran WavPack rusak (unary)");
            }
            if (hitung == 16) hitung += gamma();
            // Bit paritas hitungan menjadi tahanSatu berikutnya;
            // hitungan genap berarti nilai berikut pasti rentang
            // terendah (tahanNol), tanpa bit hitungan dibaca.
            satu = (hitung >> 1) + (tahanSatu ? 1 : 0);
            tahanSatu = (hitung & 1) != 0;
            tahanNol = !tahanSatu;
        }
        long rendah, tinggi;
        if (satu == 0) {
            rendah = 0;
            tinggi = med(c, 0) - 1;
            turun(c, 0);
        } else if (satu == 1) {
            rendah = med(c, 0);
            tinggi = rendah + med(c, 1) - 1;
            naik(c, 0);
            turun(c, 1);
        } else if (satu == 2) {
            rendah = med(c, 0) + med(c, 1);
            tinggi = rendah + med(c, 2) - 1;
            naik(c, 0);
            naik(c, 1);
            turun(c, 2);
        } else {
            rendah = med(c, 0) + med(c, 1) + (long) (satu - 2) * med(c, 2);
            tinggi = rendah + med(c, 2) - 1;
            naik(c, 0);
            naik(c, 1);
            naik(c, 2);
        }
        long nilai;
        long koreksiLo = 0, koreksiHi = 0;
        int batas = hibrida ? batasGalat[c] : 0;
        if (batas == 0) {
            nilai = rendah + binerTerpotong(tinggi - rendah, false);
        } else {
            long lo = rendah & 0x7FFFFFFFL;
            long hi = Math.max(lo, tinggi & 0x7FFFFFFFL);
            long tengah = (hi + lo + 1) >> 1;
            while (hi - lo > batas) {
                if (bit() == 1) lo = tengah;
                else hi = tengah - 1;
                tengah = (hi + lo + 1) >> 1;
            }
            nilai = tengah;
            koreksiLo = lo;
            koreksiHi = hi;
            if (bitrate) {
                turunkanLevel(c);
                levelLambat[c] = (levelLambat[c] + log2s(nilai))
                        & 0xFFFFFFFFL;
            }
        }
        int v = (int) nilai;
        boolean negatif = bit() == 1;
        if (batas != 0 && koreksi != null) {
            long persis = koreksiLo + binerTerpotong(
                    koreksiHi - koreksiLo, true);
            koreksiTerakhir = (int) (negatif
                    ? nilai - persis : persis - nilai);
        }
        return negatif ? ~v : v;
    }

    private void turunkanLevel(int c) {
        levelLambat[c] = (levelLambat[c]
                - ((levelLambat[c] + 128) >> 8)) & 0xFFFFFFFFL;
    }

    private long binerTerpotong(long maks, boolean aliranKoreksi)
            throws IOException {
        if (maks <= 0) return 0;
        if (maks == 1)
            return aliranKoreksi ? bitKoreksi() : bit();
        int bitJumlah = 64 - Long.numberOfLeadingZeros(maks);
        long ekstra = (1L << bitJumlah) - maks - 1;
        long v = 0;
        for (int i = 0; i < bitJumlah - 1; i++)
            v |= (long) (aliranKoreksi ? bitKoreksi() : bit()) << i;
        if (v < ekstra) return v;
        return v * 2 - ekstra
                + (aliranKoreksi ? bitKoreksi() : bit());
    }
}
