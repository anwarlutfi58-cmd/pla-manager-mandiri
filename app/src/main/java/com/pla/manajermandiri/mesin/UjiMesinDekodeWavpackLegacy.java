package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;

/**
 * Uji WavPack 1-3 legacy. Fixture resmi test suite WavPack
 * (1.0/2.0/3.0 fast+normal/3.97 high extreme+cross+joint dan
 * 3.97 hibrida + .wvc, masing-masing 1.255.050 frame) terlalu
 * besar ditanam di sini; dekoder dibuktikan PCM persis dan
 * CRC cocok terhadapnya di VM. Uji tertanam ini memakai
 * enkoder uji sendiri mengikuti aturan format legacy:
 * v1 nada stereo harus kembali persis, v3 fast senyap harus
 * senyap dengan CRC cocok, dan CRC v3 yang dirusak harus
 * ditolak jelas.
 */
final class UjiMesinDekodeWavpackLegacy {
    private UjiMesinDekodeWavpackLegacy() {}

    static void jalankan() throws Exception {
        ujiV1Nada();
        ujiV3FastSenyap();
    }

    /** Penulis bit LSB-dulu untuk enkoder uji. */
    private static final class PenulisBit {
        final ByteArrayOutputStream keluar = new ByteArrayOutputStream();
        int tampung, bit;
        void tulis(int nilai, int jumlah) {
            for (int i = 0; i < jumlah; i++) {
                tampung |= ((nilai >> i) & 1) << bit;
                if (++bit == 8) {
                    keluar.write(tampung);
                    tampung = 0;
                    bit = 0;
                }
            }
        }
        byte[] selesai() {
            if (bit > 0) keluar.write(tampung);
            return keluar.toByteArray();
        }
    }

    /** Enkoder kata2 (v1-2): dbits adaptif tanda bergantian. */
    private static final class EnkoderKata2 {
        final PenulisBit bit = new PenulisBit();
        int[] dbitsLalu = new int[2];
        int[] tandaLalu = new int[2];
        void kata(int chan, int nilai) {
            int mutlak = Math.abs(nilai);
            int dbits = mutlak == 0 ? 0
                    : 32 - Integer.numberOfLeadingZeros(mutlak);
            int delta = dbits - dbitsLalu[chan];
            int c;
            if (delta == 0) {
                c = 0;
            } else if (delta > 0) {
                c = tandaLalu[chan] <= 0 ? 2 * delta - 1 : 2 * delta;
                if ((c & 1) != 0) tandaLalu[chan] = delta;
            } else {
                c = tandaLalu[chan] > 0 ? -2 * delta - 1 : -2 * delta;
                if ((c & 1) != 0) tandaLalu[chan] = delta;
            }
            for (int i = 0; i < c / 2; i++) bit.tulis(1, 1);
            bit.tulis(0, 1);
            bit.tulis(c & 1, 1);
            if (dbits > 0) {
                int sisa = mutlak - (1 << (dbits - 1));
                bit.tulis(sisa, dbits - 1);
                bit.tulis(nilai < 0 ? 1 : 0, 1);
            }
            dbitsLalu[chan] = dbits;
        }
    }

    private static byte[] kepalaWav(int kanal, int fs, int bit,
            long dataUkuran) {
        byte[] h = new byte[44];
        System.arraycopy("RIFF".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII), 0, h, 0, 4);
        tulis32(h, 4, (int) (36 + dataUkuran));
        System.arraycopy("WAVEfmt ".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII), 0, h, 8, 8);
        tulis32(h, 16, 16);
        h[20] = 1;
        h[22] = (byte) kanal;
        tulis32(h, 24, fs);
        tulis32(h, 28, fs * kanal * (bit / 8));
        h[32] = (byte) (kanal * (bit / 8));
        h[34] = (byte) bit;
        System.arraycopy("data".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII), 0, h, 36, 4);
        tulis32(h, 40, (int) dataUkuran);
        return h;
    }

    private static void tulis32(byte[] b, int pos, int nilai) {
        b[pos] = (byte) nilai;
        b[pos + 1] = (byte) (nilai >> 8);
        b[pos + 2] = (byte) (nilai >> 16);
        b[pos + 3] = (byte) (nilai >> 24);
    }

    private static byte[] gabung(byte[]... bagian) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : bagian) o.write(b, 0, b.length);
        return o.toByteArray();
    }

    private static void ujiV1Nada() throws Exception {
        int frame = 512;
        int[] kiri = new int[frame];
        int[] kanan = new int[frame];
        for (int i = 0; i < frame; i++) {
            kiri[i] = (int) Math.round(0.5 * 32767
                    * Math.sin(2 * Math.PI * 440 * i / 8000.0));
            kanan[i] = (int) Math.round(0.3 * 32767
                    * Math.sin(2 * Math.PI * 660 * i / 8000.0 + 0.5));
        }
        EnkoderKata2 enk = new EnkoderKata2();
        int[] slopeL = {0, 0};
        int[] nilaiL = {0, 0};
        for (int i = 0; i < frame; i++) {
            int[] target = {kiri[i], kanan[i]};
            int[] residu = new int[2];
            for (int c = 0; c < 2; c++) {
                residu[c] = (target[c] - nilaiL[c]) - slopeL[c];
                slopeL[c] += residu[c];
                nilaiL[c] = target[c];
            }
            int jumlah = residu[0] + residu[1];
            int selisih = residu[0] - residu[1];
            enk.kata(0, (jumlah - (selisih & 1)) / 2);
            enk.kata(1, selisih);
        }
        byte[] kepalaWvpk = new byte[10];
        System.arraycopy("wvpk".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, kepalaWvpk, 0, 4);
        kepalaWvpk[4] = 2;
        kepalaWvpk[8] = 1;
        byte[] berkas = gabung(kepalaWav(2, 8000, 16, frame * 4L),
                kepalaWvpk, enk.bit.selesai());
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas);
        boolean persis = h.fs == 8000 && h.kanalAsli == 2
                && h.pcm.length == frame * 2;
        for (int i = 0; persis && i < frame; i++) {
            persis = Math.round(h.pcm[i * 2] * 32768) == kiri[i]
                    && Math.round(h.pcm[i * 2 + 1] * 32768) == kanan[i];
        }
        UjiMesin.cek(persis,
                "WavPack 1.x legacy nada stereo PCM persis ("
                        + h.format + ")");
    }

    private static void ujiV3FastSenyap() throws Exception {
        int frame = 256;
        byte[] kepalaWvpk = new byte[36];
        System.arraycopy("wvpk".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII),
                0, kepalaWvpk, 0, 4);
        kepalaWvpk[4] = 28;
        kepalaWvpk[8] = 3;
        kepalaWvpk[12] = 2; // FAST
        tulis32(kepalaWvpk, 16, frame);
        // Kata3 senyap: bit 0,1 per kata; dua kata per frame.
        byte[] aliran = new byte[frame / 2];
        java.util.Arrays.fill(aliran, (byte) 0xAA);
        byte[] berkas = gabung(kepalaWav(2, 44100, 16, frame * 4L),
                kepalaWvpk, aliran);
        MesinDekodePcm.Hasil h = MesinDekodePcm.dekode(berkas);
        boolean senyap = h.pcm.length == frame * 2;
        for (float v : h.pcm) senyap &= v == 0;
        UjiMesin.cek(senyap && h.format.contains("legacy"),
                "WavPack 3.x legacy fast senyap CRC cocok ("
                        + h.format + ")");

        kepalaWvpk[20] = 1; // CRC tersimpan dirusak
        String pesan = "";
        try {
            MesinDekodePcm.dekode(gabung(
                    kepalaWav(2, 44100, 16, frame * 4L),
                    kepalaWvpk, aliran));
        } catch (Exception e) {
            pesan = e.getMessage();
        }
        UjiMesin.cek(pesan.contains("CRC"),
                "WavPack legacy CRC rusak ditolak jelas: " + pesan);
    }
}
