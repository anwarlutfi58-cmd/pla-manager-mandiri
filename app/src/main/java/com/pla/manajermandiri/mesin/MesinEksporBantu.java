package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Pembantu bersama enkoder ekspor tambahan (TTA, WavPack, APE,
 * ALAC, MP2, AC-3, DTS, MPC, WMA, MIDI): kuantisasi PCM yang sama
 * dengan WAV/FLAC (jepit -1..1, round(c*(2^(bit-1)-1))) dan
 * penulis bit/byte. Semua tulisan sendiri, tanpa pustaka lain.
 */
abstract class MesinEksporBantu {
    static void periksa(float[] pcm, int fs) {
        if (pcm == null) throw new IllegalArgumentException("PCM kosong");
        if (fs <= 0) throw new IllegalArgumentException(
                "Laju sampel tidak sah: " + fs);
    }

    static long kuantisasi(float v, int bit) {
        double c = Math.max(-1, Math.min(1, v));
        double skala = (double) ((1L << (bit - 1)) - 1);
        return Math.round(c * skala);
    }

    static int jumlahFrame(float[] pcmStereo) {
        return (pcmStereo.length + 1) / 2;
    }

    static float sampel(float[] pcmStereo, int indeks) {
        return indeks < pcmStereo.length ? pcmStereo[indeks] : 0f;
    }

    /** Penulis bit MSB dulu (MP2, ALAC, AC-3, DTS, MPC). */
    static final class BitMsb {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int acc = 0, n = 0;
        long totalBit = 0;

        void tulis(long nilai, int bit) {
            for (int i = bit - 1; i >= 0; i--) {
                acc = (acc << 1) | (int) ((nilai >> i) & 1);
                totalBit++;
                if (++n == 8) { out.write(acc); acc = 0; n = 0; }
            }
        }

        void sejajarkan() {
            if (n > 0) { out.write(acc << (8 - n)); acc = 0; n = 0; }
        }

        byte[] selesai() { sejajarkan(); return out.toByteArray(); }

        byte[] selesai(int totalByte) {
            sejajarkan();
            while (out.size() < totalByte) out.write(0);
            byte[] b = out.toByteArray();
            byte[] hasil = new byte[totalByte];
            System.arraycopy(b, 0, hasil, 0, Math.min(totalByte, b.length));
            return hasil;
        }
    }

    /** Penulis bit LSB dulu (TTA, WavPack). */
    static final class BitLsb {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int acc = 0, n = 0;
        long totalBit = 0;

        void tulis(long nilai, int bit) {
            for (int i = 0; i < bit; i++) {
                acc |= (int) ((nilai >> i) & 1) << n;
                totalBit++;
                if (++n == 8) { out.write(acc); acc = 0; n = 0; }
            }
        }

        void tulisSatu(int bit) { tulis(bit, 1); }

        byte[] selesai() {
            if (n > 0) { out.write(acc); acc = 0; n = 0; }
            return out.toByteArray();
        }
    }

    static void ascii(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        o.write(b, 0, b.length);
    }

    static void le16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF);
    }

    static void le32(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 4; i++) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    static void be16(ByteArrayOutputStream o, int v) {
        o.write((v >> 8) & 0xFF); o.write(v & 0xFF);
    }

    static void be32(ByteArrayOutputStream o, long v) {
        for (int i = 3; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }

    static void be64(ByteArrayOutputStream o, long v) {
        for (int i = 7; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }
}
