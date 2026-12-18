package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.util.zip.CRC32;

/**
 * Uji APE 3.80-3.92. Fixture resmi fate-suite (mac380
 * level 2000/4000, mac388, mac389, mac391, mac392 level
 * 2000/4000, mac394) terlalu besar ditanam; di VM dekoder
 * dibuktikan CRC cocok di semua bingkai utuhnya (15
 * bingkai untuk bingkai 9216 sampel, 2 untuk 73728) dan
 * PCM persis lawan ffmpeg. Uji tertanam ini memakai
 * enkoder uji sendiri mengikuti aturan format lama:
 * senyap 3.80 lewat entropi Rice jendela + tabel bit +
 * CRC penuh, senyap 3.88 lewat Rice overflow, dan senyap
 * 3.92 lewat bendera bingkai.
 */
final class UjiMesinDekodeApeLama {
    private UjiMesinDekodeApeLama() {}

    static void jalankan() throws Exception {
        ujiSenyap(3800, false);
        ujiSenyap(3880, false);
        ujiSenyap(3920, true);
    }

    /** Penulis bit MSB-dulu untuk enkoder uji. */
    private static final class PenulisBit {
        final ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int tampung, bit;
        void tulis(long nilai, int jumlah) {
            for (int i = jumlah - 1; i >= 0; i--) {
                tampung = (tampung << 1) | (int) ((nilai >> i) & 1);
                if (++bit == 8) {
                    keluar.write(tampung);
                    tampung = 0;
                    bit = 0;
                }
            }
        }
        byte[] selesai() {
            if (bit > 0) keluar.write(tampung << (8 - bit));
            return keluar.toByteArray();
        }
    }

    private static void tulis16(byte[] b, int pos, int nilai) {
        b[pos] = (byte) nilai;
        b[pos + 1] = (byte) (nilai >> 8);
    }

    private static void tulis32(byte[] b, int pos, long nilai) {
        for (int i = 0; i < 4; i++)
            b[pos + i] = (byte) (nilai >> (8 * i));
    }

    private static void ujiSenyap(int versi, boolean benderaSenyap)
            throws Exception {
        int blok = 256;
        CRC32 crc = new CRC32();
        crc.update(new byte[blok * 2 * 2]);
        PenulisBit aliran = new PenulisBit();
        if (versi <= 3820) {
            aliran.tulis(crc.getValue(), 32);
        } else {
            long simpan = (crc.getValue() >>> 1) & 0x7FFFFFFFL;
            if (benderaSenyap) simpan |= 0x80000000L;
            aliran.tulis(simpan, 32);
            if (benderaSenyap) aliran.tulis(3, 32);
        }
        if (versi >= 3900) aliran.tulis(0, 8);
        if (!benderaSenyap && versi < 3860) {
            for (int c = 0; c < 2; c++) {
                for (int i = 0; i < blok; i++) {
                    aliran.tulis(1, 1);
                    if (i < 5) aliran.tulis(0, 10);
                }
            }
        } else if (!benderaSenyap) {
            for (int c = 0; c < 2; c++) {
                int k = 10;
                int ksum = 16384;
                for (int i = 0; i < blok; i++) {
                    aliran.tulis(1, 1);
                    if (k > 0) aliran.tulis(0, k);
                    ksum += -((ksum + 8) >> 4);
                    if (ksum < (k != 0 ? 1 << (k + 4) : 0)) k--;
                    else if (ksum >= (1 << (k + 5)) && k < 24) k++;
                }
            }
        }
        byte[] stream = aliran.selesai();
        int panjangStream = (stream.length + 3) / 4 * 4;
        // Kepala lama: 32 byte + jumlah seek + tabel seek
        // (+ tabel bit 1 byte sebelum 3.81). Bendera 48 =
        // ada jumlah seek, WAV dibuat dekoder.
        int awal = 32 + 4 + 4 + (versi < 3810 ? 1 : 0);
        byte[] berkas = new byte[awal + panjangStream];
        System.arraycopy("MAC ".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, berkas, 0, 4);
        tulis16(berkas, 4, versi);
        tulis16(berkas, 6, 2000);
        tulis16(berkas, 8, 48);
        tulis16(berkas, 10, 2);
        tulis32(berkas, 12, 44100);
        tulis32(berkas, 24, 1);
        tulis32(berkas, 28, blok);
        tulis32(berkas, 32, 1);
        tulis32(berkas, 36, awal);
        for (int i = 0; i < panjangStream; i += 4) {
            for (int j = 0; j < 4; j++) {
                int idx = i + 3 - j;
                berkas[awal + i + j] = idx < stream.length
                        ? stream[idx] : 0;
            }
        }
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas);
        boolean senyap = h.fs == 44100 && h.kanalAsli == 2
                && h.pcm.length == blok * 2;
        for (float v : h.pcm) senyap &= v == 0;
        UjiMesin.cek(senyap, "APE " + versi
                + " lama senyap CRC cocok (" + h.format + ")");
    }
}
