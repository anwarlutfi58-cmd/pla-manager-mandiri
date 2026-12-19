package com.pla.manajermandiri.mesin;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Enkoder APE (Monkey's Audio) versi 3980 tingkat Fast (1000),
 * ditulis sendiri dari nol: deskriptor + kepala + tabel cari,
 * bingkai 8192 blok, ubah stereo Y=R-L dan X=L+Y/2, peramal
 * tahap kedua, dan penyandi rentang dengan tabel hitungan baku
 * format. Tanpa pustaka orang lain. Hasil lossless: PCM yang
 * didekode sama persis dengan PCM masukan (16/24 bit).
 */
public final class MesinApe extends MesinEksporBantu {
    private MesinApe() { }

    private static final int BLOK_PER_BINGKAI = 8192;
    /** Lebar simbol luapan 0..63, jumlahnya 65536 (baku format). */
    private static final int[] LEBAR = {
        14824, 13400, 11124, 8507, 6139, 4177, 2755, 1756, 1104, 677,
        415, 248, 150, 89, 54, 31, 19, 11, 7, 4, 2,
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1
    };
    private static final int[] KUMULATIF = new int[64];

    static {
        int s = 0;
        for (int i = 0; i < 64; i++) { KUMULATIF[i] = s; s += LEBAR[i]; }
    }

    public static byte[] enkode(float[] pcmStereo, int fs, int bit) {
        periksa(pcmStereo, fs);
        if (bit != 16 && bit != 24) throw new IllegalArgumentException(
                "Kedalaman bit APE harus 16 atau 24: " + bit);
        int jumlah = Math.max(1, jumlahFrame(pcmStereo));
        int[] kiri = new int[jumlah];
        int[] kanan = new int[jumlah];
        for (int i = 0; i < jumlah; i++) {
            kiri[i] = (int) kuantisasi(sampel(pcmStereo, 2 * i), bit);
            kanan[i] = (int) kuantisasi(sampel(pcmStereo, 2 * i + 1), bit);
        }
        List<byte[]> bingkai = new ArrayList<>();
        for (int awal = 0; awal < jumlah; awal += BLOK_PER_BINGKAI) {
            int akhir = Math.min(jumlah, awal + BLOK_PER_BINGKAI);
            bingkai.add(enkodeBingkai(kiri, kanan, awal, akhir, bit));
        }
        int nBingkai = bingkai.size();
        int blokTerakhir = jumlah - (nBingkai - 1) * BLOK_PER_BINGKAI;
        ByteArrayOutputStream aliran = new ByteArrayOutputStream();
        for (byte[] b : bingkai) aliran.write(b, 0, b.length);
        while (aliran.size() % 4 != 0) aliran.write(0);
        byte[] mentah = aliran.toByteArray();
        // Aliran dipak ke kata 32 bit; tiap kelompok 4 byte dibalik.
        byte[] tertukar = new byte[mentah.length];
        for (int i = 0; i < mentah.length; i += 4) {
            for (int j = 0; j < 4; j++) tertukar[i + j] = mentah[i + 3 - j];
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ascii(o, "MAC ");
        le16(o, 3980);              // versi format
        le16(o, 0);                 // bantalan
        le32(o, 52);                // byte deskriptor
        le32(o, 24);                // byte kepala
        le32(o, 4L * nBingkai);     // byte tabel cari
        le32(o, 0);                 // byte data kepala WAV (tidak ada)
        le32(o, mentah.length);     // byte data bingkai APE
        le32(o, 0);                 // byte data akhir
        le32(o, 0);                 // bendera
        for (int i = 0; i < 16; i++) o.write(0); // MD5 kosong
        le16(o, 1000);              // tingkat Fast
        le16(o, 32);                // bendera: tanpa kepala WAV
        le32(o, BLOK_PER_BINGKAI);
        le32(o, blokTerakhir);
        le32(o, nBingkai);
        le16(o, bit);
        le16(o, 2);                 // kanal stereo
        le32(o, fs);
        long pos = 52 + 24 + 4L * nBingkai;
        for (byte[] b : bingkai) { le32(o, pos); pos += b.length; }
        o.write(tertukar, 0, tertukar.length);
        return o.toByteArray();
    }

    private static byte[] enkodeBingkai(int[] kiri, int[] kanan,
            int awal, int akhir, int bit) {
        PenyandiRentang enc = new PenyandiRentang();
        Kanal cy = new Kanal();
        Kanal cx = new Kanal();
        int prevX = 0;
        for (int i = awal; i < akhir; i++) {
            int y = kanan[i] - kiri[i];
            int x = kiri[i] + y / 2;
            tulisNilai(enc, cy, cy.sisa(y, prevX));
            tulisNilai(enc, cx, cx.sisa(x, y));
            prevX = x;
        }
        byte[] data = enc.selesai();
        long crc = crc32(kiri, kanan, awal, akhir, bit);
        long tersimpan = ((~crc) & 0xFFFFFFFFL) >> 1;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        be32(o, tersimpan);
        o.write(data, 0, data.length);
        return o.toByteArray();
    }

    /** CRC32 IEEE atas byte little-endian sampel selang-seling. */
    private static long crc32(int[] kiri, int[] kanan,
            int awal, int akhir, int bit) {
        int crc = 0xFFFFFFFF;
        int bytePer = bit / 8;
        for (int i = awal; i < akhir; i++) {
            for (int s = 0; s < 2; s++) {
                int v = s == 0 ? kiri[i] : kanan[i];
                for (int b = 0; b < bytePer; b++) {
                    crc ^= (v >> (8 * b)) & 0xFF;
                    for (int k = 0; k < 8; k++) {
                        crc = (crc >>> 1) ^ (0xEDB88320 & -(crc & 1));
                    }
                }
            }
        }
        return (crc ^ 0xFFFFFFFF) & 0xFFFFFFFFL;
    }

    private static void tulisNilai(PenyandiRentang enc, Kanal kan, int a) {
        long x = a > 0 ? 2L * a - 1 : -2L * a;
        int tmpk = Math.max(kan.k - 1, 0);
        long luapan = tmpk == 0 ? x : x >> tmpk;
        if (luapan > 62) {
            enc.enkode(KUMULATIF[63], LEBAR[63], 65536);
            tmpk = Math.max(1, 64 - Long.numberOfLeadingZeros(x));
            enc.enkode(tmpk, 1, 32);
            tulisBitRendah(enc, x, tmpk);
        } else {
            enc.enkode(KUMULATIF[(int) luapan], LEBAR[(int) luapan], 65536);
            if (tmpk > 0) tulisBitRendah(enc, x & ((1L << tmpk) - 1), tmpk);
        }
        int batas = kan.k == 0 ? 0 : 1 << (kan.k + 4);
        kan.ksum += (int) ((x + 1) / 2) - ((kan.ksum + 16) >> 5);
        if (kan.ksum < batas) kan.k--;
        else if (kan.ksum >= (1 << (kan.k + 5)) && kan.k < 24) kan.k++;
    }

    private static void tulisBitRendah(PenyandiRentang enc, long nilai,
            int bit) {
        if (bit > 16) {
            // 16 bit rendah dulu, baru sisanya (baku format;
            // terbukti lewat derau penuh ffmpeg).
            enc.enkode(nilai & 0xFFFF, 1, 65536);
            enc.enkode(nilai >> 16, 1, 1 << (bit - 16));
        } else {
            enc.enkode(nilai, 1, 1 << bit);
        }
    }

    /** Keadaan peramal satu kanal (Y atau X). */
    private static final class Kanal {
        int terakhir, prevA0, prevA1, prevA2;
        int prevBMentah, prevB0, prevB1, prevB2, prevB3;
        final int[] koefA = {360, 317, -109, 98};
        final int[] koefB = new int[5];
        int prevKeluar;
        int k = 10, ksum = 16384;

        int sisa(int sasaran, int b) {
            int hasil = sasaran - ((prevKeluar * 31) >> 5);
            int[] a = {terakhir, terakhir - prevA0, prevA1, prevA2};
            int b0 = b - ((prevBMentah * 31) >> 5);
            int[] bb = {b0, b0 - prevB0, prevB1, prevB2, prevB3};
            // Aritmetika int 32 bit membungkus, persis seperti
            // peramal dekoder (penting saat derau 24 bit membuat
            // koefisien dan riwayat besar).
            int jumlahA = 0, jumlahB = 0;
            for (int i = 0; i < 4; i++) jumlahA += a[i] * koefA[i];
            for (int i = 0; i < 5; i++) jumlahB += bb[i] * koefB[i];
            int ramal = (jumlahA + (jumlahB >> 1)) >> 10;
            int sisa = hasil - ramal;
            int s = sisa == 0 ? 0 : (sisa > 0 ? -1 : 1);
            for (int i = 0; i < 4; i++) koefA[i] += sesuaikan(a[i]) * s;
            for (int i = 0; i < 5; i++) koefB[i] += sesuaikan(bb[i]) * s;
            prevA2 = prevA1; prevA1 = a[1]; prevA0 = a[0];
            terakhir = hasil;
            prevB3 = prevB2; prevB2 = prevB1; prevB1 = bb[1]; prevB0 = bb[0];
            prevBMentah = b;
            prevKeluar = sasaran;
            return sisa;
        }

        private static int sesuaikan(int v) {
            return v == 0 ? 0 : (v < 0 ? 1 : -1);
        }
    }

    /** Penyandi rentang baku format APE. */
    private static final class PenyandiRentang {
        private long rendah = 0;
        private long rentang = 1L << 31;
        private int simpan = 0;
        private int ukuranSimpan = 1;
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        void enkode(long kumulatif, long lebar, long total) {
            rentang /= total;
            rendah += kumulatif * rentang;
            rentang *= lebar;
            while (rentang <= (1L << 23)) {
                rentang <<= 8;
                geserRendah();
            }
        }

        private void geserRendah() {
            if (rendah < 0x7F800000L || (rendah >> 31) != 0) {
                long bawa = rendah >> 31;
                out.write((int) ((simpan + bawa) & 0xFF));
                for (int i = 0; i < ukuranSimpan - 1; i++) {
                    out.write((int) ((0xFF + bawa) & 0xFF));
                }
                simpan = (int) ((rendah >> 23) & 0xFF);
                ukuranSimpan = 0;
            }
            ukuranSimpan++;
            rendah = (rendah << 8) & 0x7FFFFFFFL;
        }

        byte[] selesai() {
            for (int i = 0; i < 5; i++) geserRendah();
            return out.toByteArray();
        }
    }

    /** Enkode APE bertahap: bingkai 8192 blok ditulis ke berkas
     *  sementara (ditukar per kata 32-bit), kepala+tabel cari
     *  ditulis sesudah ukuran bingkai diketahui, lalu disalin
     *  mengalir. Memori tetap kecil berapa pun panjang lagu. */
    public static void enkodeAliran(MesinSumberPcm.Sumber sumber, int fs,
            int bit, File tujuan, MesinSumberPcm.Kemajuan kemajuan)
            throws IOException {
        periksa(sumber, fs);
        if (bit != 16 && bit != 24) throw new IllegalArgumentException(
                "Kedalaman bit APE harus 16 atau 24: " + bit);
        long jumlah = Math.max(1, sumber.totalFrame());
        File sementara = new File(tujuan.getParentFile(),
                tujuan.getName() + ".bingkai");
        java.util.List<Long> ukuran = new java.util.ArrayList<>();
        long totalMentah = 0;
        try {
            try (OutputStream o = new BufferedOutputStream(
                    new FileOutputStream(sementara), 65536)) {
                float[] buf = new float[BLOK_PER_BINGKAI * 2];
                int[] kiri = new int[BLOK_PER_BINGKAI];
                int[] kanan = new int[BLOK_PER_BINGKAI];
                long pos = 0;
                byte[] grup = new byte[4];
                int grupIsi = 0;
                while (pos < jumlah) {
                    int n = (int) Math.min(BLOK_PER_BINGKAI, jumlah - pos);
                    int dapat = sumber.baca(pos, buf, n);
                    for (int i = 0; i < n; i++) {
                        kiri[i] = (int) kuantisasi(
                                i < dapat ? buf[i * 2] : 0, bit);
                        kanan[i] = (int) kuantisasi(
                                i < dapat ? buf[i * 2 + 1] : 0, bit);
                    }
                    byte[] b = enkodeBingkai(kiri, kanan, 0, n, bit);
                    // Tukar tiap kelompok 4 byte persis penulis
                    // lama: kelompok melintasi batas bingkai,
                    // sisa byte dibawa ke bingkai berikutnya,
                    // bantalan nol hanya di akhir aliran.
                    for (byte nilai : b) {
                        grup[grupIsi++] = nilai;
                        if (grupIsi == 4) {
                            for (int j = 3; j >= 0; j--) o.write(grup[j]);
                            grupIsi = 0;
                        }
                    }
                    ukuran.add((long) b.length);
                    totalMentah += b.length;
                    pos += n;
                    if (kemajuan != null)
                        kemajuan.lapor((int) (pos * 100 / jumlah));
                }
                if (grupIsi > 0) {
                    for (int j = 3; j >= 0; j--)
                        o.write(j < grupIsi ? grup[j] : 0);
                    totalMentah += 4 - grupIsi;
                }
            }
            int nBingkai = ukuran.size();
            long blokTerakhir = jumlah - (long) (nBingkai - 1) * BLOK_PER_BINGKAI;
            try (OutputStream o = new BufferedOutputStream(
                    new FileOutputStream(tujuan), 65536)) {
                ByteArrayOutputStream kepala = new ByteArrayOutputStream();
                ascii(kepala, "MAC ");
                le16(kepala, 3980); le16(kepala, 0);
                le32(kepala, 52); le32(kepala, 24);
                le32(kepala, 4L * nBingkai);
                le32(kepala, 0);
                le32(kepala, totalMentah);
                le32(kepala, 0); le32(kepala, 0);
                for (int i = 0; i < 16; i++) kepala.write(0);
                le16(kepala, 1000); le16(kepala, 32);
                le32(kepala, BLOK_PER_BINGKAI);
                le32(kepala, blokTerakhir);
                le32(kepala, nBingkai);
                le16(kepala, bit); le16(kepala, 2);
                le32(kepala, fs);
                long posTabel = 52 + 24 + 4L * nBingkai;
                for (long u : ukuran) {
                    le32(kepala, posTabel);
                    posTabel += u;
                }
                o.write(kepala.toByteArray());
                try (java.io.InputStream in = new java.io.BufferedInputStream(
                        new FileInputStream(sementara), 65536)) {
                    byte[] salin = new byte[65536]; int n;
                    while ((n = in.read(salin)) > 0) o.write(salin, 0, n);
                }
            }
        } finally {
            if (sementara.exists() && !sementara.delete())
                sementara.deleteOnExit();
        }
    }
}
