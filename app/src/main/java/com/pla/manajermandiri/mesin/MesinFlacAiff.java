package com.pla.manajermandiri.mesin;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Bagian MesinFlac: enkode AIFF/AIFC.
 * Ubah bagian ini hanya di berkas ini; bagian lain tidak ikut berubah.
 * Kelas induk MesinFlac, bukan kelas tersendiri. */
abstract class MesinFlacAiff extends MesinFlacEnkode {

    // ================= AIFF / AIFC =================

    /**
     * Enkode AIFF stereo big-endian. bit 8/16/24/32 PCM (8-bit signed),
     * bit -32 float32 dan -64 float64 sebagai AIFC fl32/fl64.
     */
    public static byte[] enkodeAiff(float[] pcmStereo, int fs, int bit) {
        if (bit != 8 && bit != 16 && bit != 24 && bit != 32 && bit != -32 && bit != -64)
            throw new IllegalArgumentException(
                    "AIFF hanya bit 8/16/24/32/-32/-64, bukan " + bit);
        if (fs <= 0)
            throw new IllegalArgumentException("Sample rate AIFF tidak sah: " + fs);
        boolean aifc = bit < 0;
        int bitNyata = Math.abs(bit);
        int totalFrame = jumlahFrame(pcmStereo);
        int bytePerSampel = bitNyata / 8;
        long panjangData = (long) totalFrame * 2 * bytePerSampel;

        // Isi COMM.
        ByteArrayOutputStream comm = new ByteArrayOutputStream();
        be16(comm, 2);                 // kanal
        be32(comm, totalFrame);        // jumlah frame sampel
        be16(comm, bitNyata);          // bit per sampel
        byte[] rate = extended80(fs);
        comm.write(rate, 0, 10);
        if (aifc) {
            String tipe = bit == -32 ? "fl32" : "fl64";
            String nama = bit == -32 ? "Float 32" : "Float 64";
            tulisAscii(comm, tipe);
            comm.write(nama.length()); // nama Pascal: panjang lalu isi
            tulisAscii(comm, nama);
            if ((1 + nama.length()) % 2 != 0) comm.write(0);
        }
        byte[] isiComm = comm.toByteArray();

        long ukuranForm = 4 // "AIFF"/"AIFC"
                + (aifc ? 8 + 4 : 0)              // FVER
                + 8 + isiComm.length              // COMM
                + 8 + 8 + panjangData             // SSND + offset/blockSize + data
                + (panjangData % 2);              // byte padding bila ganjil

        ByteArrayOutputStream o = new ByteArrayOutputStream();
        tulisAscii(o, "FORM");
        be32(o, ukuranForm);
        tulisAscii(o, aifc ? "AIFC" : "AIFF");
        if (aifc) {
            tulisAscii(o, "FVER");
            be32(o, 4);
            be32(o, 0xA2805140L); // versi AIFC 1
        }
        tulisAscii(o, "COMM");
        be32(o, isiComm.length);
        o.write(isiComm, 0, isiComm.length);
        tulisAscii(o, "SSND");
        be32(o, 8 + panjangData);
        be32(o, 0); // offset
        be32(o, 0); // blockSize
        for (int i = 0; i < totalFrame * 2; i++) {
            float v = sampel(pcmStereo, i);
            if (bit == -32) {
                double c = Math.max(-1, Math.min(1, v));
                be32(o, Float.floatToIntBits((float) c) & 0xFFFFFFFFL);
            } else if (bit == -64) {
                double c = Math.max(-1, Math.min(1, v));
                long l = Double.doubleToLongBits(c);
                for (int b = 7; b >= 0; b--) o.write((int) (l >> (8 * b)) & 0xFF);
            } else {
                long s = kuantisasi(v, bit);
                for (int b = bytePerSampel - 1; b >= 0; b--)
                    o.write((int) (s >> (8 * b)) & 0xFF);
            }
        }
        if (panjangData % 2 != 0) o.write(0);
        return o.toByteArray();
    }

    /** Sample rate sebagai extended float 80-bit big-endian. */
    static byte[] extended80(double nilai) {
        byte[] b = new byte[10];
        if (nilai == 0) return b;
        long bitDouble = Double.doubleToLongBits(nilai);
        int tanda = (int) (bitDouble >>> 63);
        int eksponen = (int) ((bitDouble >>> 52) & 0x7FF) - 1023 + 16383;
        long mantissa = (1L << 63) | ((bitDouble & 0xFFFFFFFFFFFFFL) << 11);
        b[0] = (byte) ((tanda << 7) | (eksponen >> 8));
        b[1] = (byte) eksponen;
        for (int i = 0; i < 8; i++) b[2 + i] = (byte) (mantissa >> (56 - 8 * i));
        return b;
    }

    static void tulisAscii(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        o.write(b, 0, b.length);
    }
    static void be16(ByteArrayOutputStream o, int v) {
        o.write((v >> 8) & 0xFF); o.write(v & 0xFF);
    }
    static void be32(ByteArrayOutputStream o, long v) {
        for (int i = 3; i >= 0; i--) o.write((int) (v >> (8 * i)) & 0xFF);
    }
}
